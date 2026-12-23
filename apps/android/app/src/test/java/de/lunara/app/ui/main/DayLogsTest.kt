package de.lunara.app.ui.main

import de.lunara.app.R
import de.lunara.app.data.local.DailyLogEntity
import de.lunara.app.data.remote.dto.SharingSettingsDto
import de.lunara.app.data.repository.DailyLogSyncConflictException
import de.lunara.app.ui.today.DayLog
import de.lunara.app.ui.today.FlowLevel
import de.lunara.app.ui.today.LogField
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DayLogsTest {
    private val store = FakeEntryStore()
    private val messages = Messages()
    private val log = DayLog(FlowLevel.LIGHT, pain = 3, mood = "calm", energy = 6, sleep = 7, symptoms = listOf("CRAMPS", "Tired eyes"), note = "A note")

    private fun TestScope.logs() = DayLogs("alex", store, backgroundScope, messages) { TODAY }.also { runCurrent() }

    @Test
    fun `what is saved comes back the same`() = runTest {
        val reader = Reader(messages, this)
        val logs = logs()

        logs.save(TODAY, DayLog(), log)

        assertEquals(listOf(R.string.log_saved), reader.texts)
        assertTrue(logs.progress.value.saved)
        assertEquals(mapOf(TODAY to log), logs.logs.value)
    }

    @Test
    fun `what another device wrote meanwhile stays`() = runTest {
        val logs = logs()
        logs.save(TODAY, DayLog(), log)
        runCurrent()

        // The page still shows the entry above when the other device adds to it.
        val elsewhere = log.copy(pain = 8, symptoms = listOf("CRAMPS", "HEADACHE"), note = "Written on the tablet")
        logs.save(TODAY, log, elsewhere)
        logs.begin()
        logs.save(TODAY, log, log.copy(mood = null, symptoms = listOf("CRAMPS", "Tired eyes", "Cold feet")))
        runCurrent()

        assertEquals(
            elsewhere.copy(mood = null, symptoms = listOf("CRAMPS", "HEADACHE", "Cold feet")),
            logs.logs.value!![TODAY],
        )
    }

    @Test
    fun `the page learns why an entry was not saved`() = runTest {
        val logs = logs()

        store.failure = DailyLogSyncConflictException()
        logs.save(TODAY, DayLog(), log)
        runCurrent()
        assertEquals(LogProgress(problem = R.string.entry_blocked), logs.progress.value)

        store.failure = IllegalStateException("disk full")
        logs.save(TODAY, DayLog(), log)
        runCurrent()
        assertEquals(LogProgress(problem = R.string.log_not_saved), logs.progress.value)
    }

    @Test
    fun `a page that opens knows nothing of the last one`() = runTest {
        val logs = logs()
        logs.save(TODAY, DayLog(), log)
        runCurrent()

        logs.begin()

        assertEquals(LogProgress(), logs.progress.value)
    }

    @Test
    fun `two taps save once`() = runTest {
        val reader = Reader(messages, this)
        val logs = logs()
        store.gate = Channel(Channel.UNLIMITED)

        logs.save(TODAY, DayLog(), log)
        logs.save(TODAY, DayLog(), log)
        repeat(2) { store.gate!!.send(Unit) }

        assertEquals(listOf(R.string.log_saved), reader.texts)
    }

    @Test
    fun `damaged symptoms do not take the rest of the day with them`() = runTest {
        val logs = logs()
        store.logs.value = listOf(
            DailyLogEntity("a", "alex", "2026-09-21", painLevel = 4, symptomsJson = "{broken", createdAt = "", updatedAt = ""),
            DailyLogEntity("b", "alex", "2026-09-20", symptomsJson = """["CRAMPS", 7, null]""", createdAt = "", updatedAt = ""),
        )
        runCurrent()

        assertEquals(DayLog(pain = 4), logs.logs.value!![TODAY])
        assertEquals(listOf("CRAMPS"), logs.logs.value!![TODAY.minusDays(1)]!!.symptoms)
    }

    @Test
    fun `the page names what the other person can read`() {
        val sharing = SharingSettingsDto(sharePain = true, shareNotes = true)

        assertEquals(setOf(LogField.PAIN, LogField.NOTE), sharing.sharedLogFields())
        assertTrue(sharing.copy(sharingPaused = true).sharedLogFields().isEmpty())
    }
}
