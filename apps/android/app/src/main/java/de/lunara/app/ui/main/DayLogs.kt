package de.lunara.app.ui.main

import androidx.compose.runtime.Immutable
import com.google.gson.Gson
import de.lunara.app.R
import de.lunara.app.core.model.PeriodEndPolicy
import de.lunara.app.data.local.DailyLogEntity
import de.lunara.app.data.repository.DailyLogSyncConflictException
import de.lunara.app.data.repository.DayEntry
import de.lunara.app.data.repository.Edit
import de.lunara.app.data.repository.EntryStore
import de.lunara.app.data.repository.toEntry
import de.lunara.app.ui.today.DayLog
import de.lunara.app.ui.today.FlowLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

/** How far the page for one day has come. */
@Immutable
data class LogProgress(val saving: Boolean = false, val saved: Boolean = false, val problem: Int? = null)

/** What the tracking person noted about their days. */
class DayLogs(
    private val userId: String,
    private val store: EntryStore,
    private val scope: CoroutineScope,
    private val messages: Messages,
    private val today: () -> LocalDate = LocalDate::now,
) {
    /** Null until they are read. */
    val logs: StateFlow<Map<LocalDate, DayLog>?> = store.observeDailyLogs(userId)
        .map { stored -> stored.mapNotNull { it.toDayLog() }.toMap() }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private val _progress = MutableStateFlow(LogProgress())
    val progress: StateFlow<LogProgress> = _progress.asStateFlow()

    /** Has to be called before a page opens, or it would see how the last one ended. */
    fun begin() {
        _progress.value = LogProgress()
    }

    /** Only what was changed since the page showed [opened] is saved. */
    fun save(date: LocalDate, opened: DayLog, log: DayLog) {
        if (_progress.value.saving) return
        _progress.value = LogProgress(saving = true)
        scope.attempt({ _progress.value = LogProgress(problem = problemOf(it)) }) {
            store.logDay(userId, date, Edit(opened.toEntry(), log.toEntry()), today())
            _progress.value = LogProgress(saved = true)
            messages.show(R.string.log_saved)
        }
    }
}

private fun problemOf(failure: Exception): Int =
    if (failure is DailyLogSyncConflictException) R.string.entry_blocked else R.string.log_not_saved

private val gson = Gson()

private fun DailyLogEntity.toDayLog(): Pair<LocalDate, DayLog>? {
    val date = PeriodEndPolicy.parse(localDate) ?: return null
    val entry = toEntry(gson)
    return date to DayLog(
        flow = FlowLevel.of(entry.flowLevel),
        pain = entry.painLevel,
        mood = entry.mood,
        energy = entry.energy,
        sleep = entry.sleepQuality,
        symptoms = entry.symptoms,
        note = entry.note,
    )
}

private fun DayLog.toEntry() = DayEntry(flow?.name, pain, mood, energy, sleep, symptoms, note)
