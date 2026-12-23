package de.lunara.app.ui.main

import com.google.gson.Gson
import de.lunara.app.core.model.UserRole
import de.lunara.app.data.local.DailyLogEntity
import de.lunara.app.data.local.PeriodEntity
import de.lunara.app.data.preferences.AppMode
import de.lunara.app.data.repository.DayEntry
import de.lunara.app.data.repository.Edit
import de.lunara.app.data.repository.EntryStore
import de.lunara.app.data.repository.PeriodDates
import de.lunara.app.data.repository.SessionBinding
import de.lunara.app.data.repository.appliedTo
import de.lunara.app.data.repository.toEntry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import java.time.LocalDate

internal val TODAY: LocalDate = LocalDate.of(2026, 9, 21)
internal val TRACKER = SessionBinding("alex", UserRole.TRACKER, AppMode.SERVER, "https://lunara.example/")
internal val PARTNER = SessionBinding("sam", UserRole.PARTNER, AppMode.SERVER, "https://lunara.example/")

/** What people got to read, in its order. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class Reader(messages: Messages, private val test: TestScope) {
    private val read = mutableListOf<Message>()

    init {
        test.backgroundScope.launch { messages.all.collect { read += it } }
    }

    val texts: List<Int> get() = test.runCurrent().let { read.map { it.text } }
    val last: Message get() = test.runCurrent().let { read.last() }
}

/** Keeps entries in memory, by the same rules about ids as the database. */
internal class FakeEntryStore : EntryStore {
    val periods = MutableStateFlow<List<PeriodEntity>>(emptyList())
    val logs = MutableStateFlow<List<DailyLogEntity>>(emptyList())

    /** Thrown by the next change instead of making it. */
    var failure: Exception? = null

    /** Holds a change up until something arrives here. */
    var gate: Channel<Unit>? = null
    private var ids = 0
    private val gson = Gson()

    val dates: List<Pair<String, String?>> get() = periods.value.map { it.startDate to it.endDate }

    override fun observePeriods(userId: String): Flow<List<PeriodEntity>> = periods
    override fun observeDailyLogs(userId: String): Flow<List<DailyLogEntity>> = logs

    override suspend fun createPeriod(userId: String, startDate: LocalDate, endDate: LocalDate?, today: LocalDate): String {
        check()
        val id = "period-${++ids}"
        periods.update { it + PeriodEntity(id, userId, "$startDate", endDate?.toString(), createdAt = "", updatedAt = "") }
        return id
    }

    override suspend fun endPeriod(userId: String, periodId: String, endDate: LocalDate, today: LocalDate): Boolean {
        check()
        if (periods.value.single { it.id == periodId }.endDate != null) return false
        change(periodId) { it.copy(endDate = "$endDate") }
        return true
    }

    override suspend fun updatePeriodDates(userId: String, periodId: String, edit: Edit<PeriodDates>, today: LocalDate) {
        check()
        change(periodId) {
            val now = PeriodDates(LocalDate.parse(it.startDate), it.endDate?.let(LocalDate::parse))
            val (start, end) = edit.appliedTo(now)
            it.copy(startDate = "$start", endDate = end?.toString())
        }
    }

    override suspend fun deletePeriod(userId: String, periodId: String) {
        check()
        periods.update { all -> all.filterNot { it.id == periodId } }
    }

    override suspend fun logDay(userId: String, date: LocalDate, edit: Edit<DayEntry>, today: LocalDate) {
        check()
        val stored = logs.value.find { it.localDate == "$date" }
        val entry = edit.appliedTo(stored?.toEntry(gson) ?: DayEntry())
        logs.update { all ->
            all.filterNot { it.localDate == "$date" } + DailyLogEntity(
                "log-$date", userId, "$date", entry.flowLevel, entry.painLevel, entry.mood, entry.energy, entry.sleepQuality,
                symptomsJson = gson.toJson(entry.symptoms), encryptedNote = entry.note, createdAt = "", updatedAt = "",
            )
        }
    }

    private suspend fun check() {
        gate?.receive()
        failure?.let { failure = null; throw it }
    }

    private fun change(id: String, change: (PeriodEntity) -> PeriodEntity) =
        periods.update { all -> all.map { if (it.id == id) change(it) else it } }
}
