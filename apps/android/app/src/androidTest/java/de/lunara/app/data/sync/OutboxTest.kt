package de.lunara.app.data.sync

import com.google.gson.Gson
import com.google.gson.JsonParser
import de.lunara.app.core.model.EntryKind.DAILY_LOG
import de.lunara.app.core.model.EntryKind.PERIOD
import de.lunara.app.core.model.RefusalReason
import de.lunara.app.core.model.RefusedEntry
import de.lunara.app.core.model.Unsent
import de.lunara.app.data.local.DailyLogEntity
import de.lunara.app.data.local.DatabaseTest
import de.lunara.app.data.local.MutationEntity
import de.lunara.app.data.local.SyncMetadataEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class OutboxTest : DatabaseTest() {
    private var now = Instant.parse("2026-12-22T10:00:00Z")
    private val queue = database.mutationDao()
    private val outbox = Outbox(database, clock = { now })
    private val payloads = EntryPayloads(Gson())

    private suspend fun waiting(id: String = "period", kind: String = "PERIOD") = queue.forEntity(kind, id)

    private suspend fun save(end: String?, id: String = "period", known: Long = 0) =
        outbox.save(PERIOD, id, known) { payloads.of(period(id).copy(endDate = end), it) }

    private fun MutationEntity.content() = JsonParser.parseString(payloadJson).asJsonObject

    private fun MutationEntity.end() = content()["endDate"].takeUnless { it.isJsonNull }?.asString

    /** Takes the next change along, like a sync run. */
    private suspend fun send(): MutationEntity = queue.ready("9999", limit = 1).single().also { queue.claim(listOf(it.id)) }

    private suspend fun refuse(change: MutationEntity, code: String) {
        queue.markConflicted(change.id, code)
        database.periodDao().setSyncState(change.entityId, "CONFLICT")
    }

    @Test
    fun whatWasNeverSentIsCorrectedInPlace() = runTest {
        save(end = null)
        save(end = null, id = "second")
        val first = waiting().single()

        now = now.plusSeconds(60)
        save(end = "2026-12-11")

        val corrected = waiting().single()
        assertEquals("2026-12-11", corrected.end())
        assertEquals("MANUAL", corrected.content()["source"].asString)
        assertEquals(first.copy(payloadJson = corrected.payloadJson, nextAttemptAt = corrected.nextAttemptAt), corrected)
        assertEquals(listOf("period", "second"), queue.ready("9999").map { it.entityId })
    }

    @Test
    fun whatWasSentIsFollowedByTheNextVersion() = runTest {
        save(end = null)
        send()
        save(end = "2026-12-11")
        save(end = "2026-12-12")

        val (create, edit) = waiting()
        assertNull(create.end())
        assertEquals(0L to 1L, create.baseVersion to edit.baseVersion)
        assertEquals("2026-12-12" to 1L, edit.end() to edit.content()["version"].asLong)
        assertFalse(edit.content().has("source"))
    }

    /** The server has taken nothing of the first try. Sending that once more would only be refused again. */
    @Test
    fun aCorrectionReplacesWhatTheServerRefused() = runTest {
        save(end = "2027-01-03", known = 4)
        val refused = send()
        queue.markFailed(listOf(refused.id), "FUTURE_DATE")

        save(end = "2026-12-11", known = 4)

        val corrected = waiting().single()
        assertEquals("2026-12-11" to 4L, corrected.end() to corrected.baseVersion)
        assertEquals("PENDING" to 0, corrected.state to corrected.attemptCount)
        assertNotEquals(refused.clientMutationId, corrected.clientMutationId)
    }

    @Test
    fun whatNeverLeftTheDeviceDoesNotHaveToBeDeletedOnTheServer() = runTest {
        save(end = null)
        assertFalse(outbox.delete(PERIOD, "period", known = 0))
        assertEquals(emptyList<MutationEntity>(), waiting())

        save(end = null, id = "refused")
        queue.markFailed(listOf(send().id), "OVERLAP")
        assertFalse(outbox.delete(PERIOD, "refused", known = 0))
        assertEquals(emptyList<MutationEntity>(), waiting("refused"))
    }

    @Test
    fun aDeletionFollowsWhatTheServerMayHave() = runTest {
        save(end = null)
        send()
        save(end = "2026-12-11")

        assertTrue(outbox.delete(PERIOD, "period", known = 0))

        val (create, delete) = waiting()
        assertEquals(listOf("UPSERT", "DELETE"), listOf(create.operation, delete.operation))
        assertEquals("""{"id":"period","version":1}""", delete.payloadJson)
        assertEquals(1L, delete.baseVersion)

        assertTrue(outbox.delete(PERIOD, "known", known = 3))
        assertEquals(3L, waiting("known").single().baseVersion)
    }

    @Test
    fun theOrderDoesNotDependOnTheClock() = runTest {
        save(end = null)
        send()
        now = now.minusSeconds(86_400)
        save(end = "2026-12-11")
        save(end = null, id = "second")

        assertEquals(listOf("period", "period", "second"), queue.observeAll().first().map { it.entityId })
        assertEquals(listOf(0L, 1L), waiting().map { it.baseVersion })
        // It may go right away, although its place is behind something from tomorrow.
        assertEquals("2026-12-21T10:00:00.000000000Z", waiting("second").single().nextAttemptAt)
    }

    @Test
    fun aRefusedEntryIsNamedWithItsReason() = runTest {
        val periods = database.periodDao()
        periods.insert(period("changed", start = "2026-11-07", version = 2, state = "PENDING").copy(endDate = "2026-11-11"))
        periods.insert(period("gone", start = "2026-10-09", state = "PENDING").copy(deletedAt = "2026-12-22T10:00:00Z"))
        periods.insert(period("fine", version = 0, state = "PENDING"))
        database.dailyLogDao().upsertAll(
            listOf(DailyLogEntity("log", USER, "2026-12-20", createdAt = "", updatedAt = "")),
        )
        queue.enqueue(change("a", "changed", baseVersion = 2, state = "CONFLICT").copy(lastErrorCode = "CHANGED:3"))
        queue.enqueue(change("b", "changed", baseVersion = 3, at = "2026-12-22T10:00:01.000000000Z"))
        queue.enqueue(change("c", "gone", operation = "DELETE", baseVersion = 1, state = "CONFLICT").copy(lastErrorCode = "CHANGED:2"))
        queue.enqueue(change("d", "log", "DAILY_LOG", state = "FAILED").copy(lastErrorCode = "ApiException"))
        queue.enqueue(change("e", "fine"))

        fun day(date: String) = LocalDate.parse(date)
        assertEquals(
            Unsent(
                waiting = 1,
                refused = listOf(
                    RefusedEntry(PERIOD, "changed", day("2026-11-07"), day("2026-11-11"), false, RefusalReason.CHANGED),
                    RefusedEntry(PERIOD, "gone", day("2026-10-09"), null, true, RefusalReason.CHANGED),
                    RefusedEntry(DAILY_LOG, "log", day("2026-12-20"), null, false, RefusalReason.UNKNOWN),
                ),
            ),
            outbox.observe().first(),
        )
    }

    @Test
    fun theOwnVersionFollowsTheOneOfAnotherDevice() = runTest {
        database.periodDao().insert(period(version = 0, state = "PENDING"))
        save(end = null)
        val create = send()
        save(end = "2026-12-11")
        // The first answer got lost, and another device has changed the entry twice since.
        refuse(create, "CHANGED:3")

        outbox.sendAgain(PERIOD, "period")

        val change = waiting().single()
        assertEquals("2026-12-11" to 3L, change.end() to change.content()["version"].asLong)
        assertFalse(change.content().has("source"))
        assertEquals(listOf(3L, "PENDING", 0, null), listOf(change.baseVersion, change.state, change.attemptCount, change.lastErrorCode))
        assertNotEquals(create.clientMutationId, change.clientMutationId)
        assertEquals("PENDING", database.periodDao().findById("period")!!.syncState)
    }

    @Test
    fun withoutANewerVersionTheSameChangeGoesAgain() = runTest {
        database.periodDao().insert(period(version = 0, state = "PENDING"))
        save(end = null)
        val create = send()
        refuse(create, "OVERLAP")

        outbox.sendAgain(PERIOD, "period")

        val change = waiting().single()
        assertEquals(create.clientMutationId to create.payloadJson, change.clientMutationId to change.payloadJson)
        assertEquals("PENDING", change.state)
        assertEquals("PENDING", database.periodDao().findById("period")!!.syncState)
    }

    @Test
    fun discardingOneEntryLeavesTheOthers() = runTest {
        database.syncMetadataDao().save(SyncMetadataEntity(cursor = "7"))
        for (id in listOf("period", "other")) {
            database.periodDao().insert(period(id, version = 2, state = "PENDING"))
            save(end = "2026-12-11", id = id, known = 2)
            refuse(send(), "CHANGED:3")
        }

        outbox.discard(PERIOD, "period")

        assertEquals(emptyList<MutationEntity>(), waiting())
        assertEquals("CONFLICT", waiting("other").single().state)
        assertEquals("RESOLVING" to "CONFLICT", database.periodDao().run { findById("period")!!.syncState to findById("other")!!.syncState })
        assertNull(database.syncMetadataDao().current())
    }
}
