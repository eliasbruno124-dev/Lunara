package de.lunara.app.data.repository

import com.google.gson.Gson
import com.google.gson.JsonParser
import de.lunara.app.data.local.DatabaseTest
import de.lunara.app.data.preferences.AppMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeriodImportTest : DatabaseTest() {
    private val file = listOf(PeriodDateRange("2025-01-02", "2025-01-05"), PeriodDateRange("2025-02-02", null))

    private fun draft(mode: AppMode, ranges: List<PeriodDateRange> = file, existing: List<PeriodDateRange> = emptyList()) =
        PeriodImportDraft(PeriodTransferIdentity(USER, mode, null, 0), ranges, PeriodExportFormat.plan(ranges, existing))

    private suspend fun commit(draft: PeriodImportDraft, ensureIdentity: suspend () -> Unit = {}) =
        commitPeriodImport(database, Gson(), draft, ensureIdentity = ensureIdentity)

    private suspend fun problemWith(work: suspend () -> Unit) = (runCatching { work() }.exceptionOrNull() as PeriodFileException).problem

    private suspend fun stored() = database.periodDao().activeForUser(USER)

    private suspend fun waiting() = database.mutationDao().observeCount().first()

    @Test
    fun aSecondImportOfTheSameFileAddsNothing() = runTest {
        assertEquals(2, commit(draft(AppMode.LOCAL)))
        val first = stored()
        assertTrue(first.all { it.syncState == "LOCAL" && it.source == "IMPORT" && it.version == 0L })

        assertEquals(0, commit(draft(AppMode.LOCAL, existing = file)))
        assertEquals(first, stored())
        assertEquals(0, waiting())
    }

    @Test
    fun withAServerEveryPeriodIsSent() = runTest {
        assertEquals(2, commit(draft(AppMode.SERVER)))
        for (period in stored()) {
            assertEquals("PENDING", period.syncState)
            val change = database.mutationDao().forEntity("PERIOD", period.id).single()
            assertEquals("UPSERT" to 0L, change.operation to change.baseVersion)
            val sent = JsonParser.parseString(change.payloadJson).asJsonObject
            assertEquals("IMPORT", sent["source"].asString)
            assertEquals(period.startDate, sent["startDate"].asString)
            assertEquals(period.endDate == null, sent["endDate"].isJsonNull)
        }
    }

    @Test
    fun whatChangedSinceThePreviewIsNotImported() = runTest {
        commit(draft(AppMode.LOCAL))
        val before = stored()
        val overlapping = draft(AppMode.LOCAL, listOf(PeriodDateRange("2025-01-05", "2025-01-08")), file)
        val outdated = draft(AppMode.LOCAL)
        for (draft in listOf(overlapping, outdated)) {
            assertEquals(PeriodFileProblem.CHANGED, problemWith { commit(draft) })
            assertEquals(before, stored())
        }
    }

    @Test
    fun anImportHappensCompletelyOrNotAtAll() = runTest {
        val ids = listOf("period-a", "change-a", "client", "period-b", "change-b", "client").iterator()
        val failure = runCatching { commitPeriodImport(database, Gson(), draft(AppMode.SERVER), newId = ids::next) {} }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertEquals(0, stored().size)
        assertEquals(0, waiting())
    }

    @Test
    fun somebodyElsesAccountGetsNothing() = runTest {
        // Before the second period, and after the last one.
        for (moment in listOf(3, 4)) {
            var checks = 0
            val problem = problemWith {
                commit(draft(AppMode.SERVER)) { if (++checks == moment) throw PeriodFileException(PeriodFileProblem.ACCOUNT_CHANGED) }
            }
            assertEquals(PeriodFileProblem.ACCOUNT_CHANGED, problem)
            assertEquals(0, stored().size)
            assertEquals(0, waiting())
        }
    }
}
