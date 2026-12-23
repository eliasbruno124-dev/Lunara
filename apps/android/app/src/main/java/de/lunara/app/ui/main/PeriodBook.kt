package de.lunara.app.ui.main

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import de.lunara.app.R
import de.lunara.app.core.model.PeriodEndPolicy
import de.lunara.app.data.local.PeriodEntity
import de.lunara.app.data.repository.Edit
import de.lunara.app.data.repository.EntryStore
import de.lunara.app.data.repository.PeriodDates
import de.lunara.app.data.repository.PeriodNotFoundException
import de.lunara.app.data.repository.PeriodSyncConflictException
import de.lunara.app.ui.cycle.RecordedPeriod
import de.lunara.app.ui.period.PeriodActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate

/** The entry in the editor, a new one without a [period]. */
@Immutable
data class EditedPeriod(
    val period: RecordedPeriod?,
    val busy: Boolean = false,
    /** Shown in the editor, which would cover a message below it. */
    @param:StringRes val problem: Int? = null,
)

private typealias WayBack = suspend () -> Unit

/** The periods of the tracking person. Everything done to them can be taken back. */
class PeriodBook(
    private val userId: String,
    private val store: EntryStore,
    private val scope: CoroutineScope,
    private val messages: Messages,
    private val today: () -> LocalDate = LocalDate::now,
) : PeriodActions {
    /** Null until they are read. An empty screen would look as if they were gone. */
    val periods: StateFlow<List<RecordedPeriod>?> = store.observePeriods(userId)
        .map { stored -> stored.mapNotNull { it.toRecorded() } }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private val _edited = MutableStateFlow<EditedPeriod?>(null)
    val edited: StateFlow<EditedPeriod?> = _edited.asStateFlow()

    override fun startPeriod(on: LocalDate) = change { add(on, null) }

    override fun endPeriod(id: String, on: LocalDate) = change {
        val open = periods.value?.find { it.id == id } ?: throw PeriodNotFoundException()
        // Another device may have recorded an end meanwhile. That one stays, so there is nothing to take back.
        wayBack(id, Edit(open.dates, open.dates.copy(end = on))).takeIf { store.endPeriod(userId, id, on, today()) }
    }

    override fun editPeriod(period: RecordedPeriod?) {
        _edited.value = EditedPeriod(period)
    }

    fun closeEditor() {
        _edited.update { open -> open?.takeIf { it.busy } }
    }

    fun save(start: LocalDate, end: LocalDate?) = changeInEditor(R.string.period_saved) { period ->
        if (period == null) {
            add(start, end)
        } else {
            val edit = Edit(period.dates, PeriodDates(start, end))
            store.updatePeriodDates(userId, period.id, edit, today())
            wayBack(period.id, edit)
        }
    }

    fun delete() = changeInEditor(R.string.period_deleted) { period ->
        checkNotNull(period)
        store.deletePeriod(userId, period.id)
        wayBackFor(period)
    }

    private suspend fun add(start: LocalDate, end: LocalDate?): WayBack {
        val id = store.createPeriod(userId, start, end, today())
        return { store.deletePeriod(userId, id) }
    }

    private fun wayBack(id: String, edit: Edit<PeriodDates>): WayBack =
        { store.updatePeriodDates(userId, id, edit.reversed(), today()) }

    private fun wayBackFor(deleted: RecordedPeriod): WayBack = { store.createPeriod(userId, deleted.start, deleted.end, today()) }

    private fun change(work: suspend () -> WayBack?) {
        scope.attempt({ messages.show(problemOf(it)) }) { work()?.let { announce(R.string.period_saved, it) } }
    }

    private fun changeInEditor(@StringRes done: Int, work: suspend (RecordedPeriod?) -> WayBack) {
        val open = _edited.value?.takeUnless { it.busy } ?: return
        _edited.value = open.copy(busy = true, problem = null)
        scope.attempt({ _edited.value = open.copy(problem = problemOf(it)) }) {
            val wayBack = work(open.period)
            _edited.value = null
            announce(done, wayBack)
        }
    }

    private fun announce(@StringRes done: Int, wayBack: WayBack) =
        messages.show(done) { scope.attempt({ messages.show(problemOf(it)) }, wayBack) }
}

private val RecordedPeriod.dates get() = PeriodDates(start, end)

@StringRes
private fun problemOf(failure: Exception): Int =
    if (failure is PeriodSyncConflictException) R.string.entry_blocked else R.string.period_not_saved

private fun PeriodEntity.toRecorded(): RecordedPeriod? =
    PeriodEndPolicy.parse(startDate)?.let { start -> RecordedPeriod(id, start, PeriodEndPolicy.parse(endDate)) }
