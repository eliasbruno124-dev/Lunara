package de.lunara.app.data.local

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class MutationQueueTest : DatabaseTest() {
    private val queue = database.mutationDao()

    private suspend fun ready(now: String = NOON) = queue.ready(now).map { it.id }

    @Test
    fun theChangesOfAnEntryGoOneAfterTheOther() = runTest {
        queue.enqueue(change("create"))
        queue.enqueue(change("delete", operation = "DELETE", at = LATER))
        queue.enqueue(change("other", entry = "log", type = "DAILY_LOG", at = LATER))
        assertEquals(listOf("create", "other"), ready())

        queue.claim(listOf("create"))
        assertEquals(listOf("other"), ready())

        queue.acknowledge(listOf("client-create"))
        assertEquals(listOf("delete", "other"), ready())
        assertEquals(1, queue.unresolvedCountForEntity("PERIOD", "period"))
    }

    @Test
    fun aPostponedChangeWaitsForItsTime() = runTest {
        queue.enqueue(change("a"))
        queue.retry(listOf("a"), nextAttemptAt = "2026-12-22T12:00:00.000000001Z", errorCode = "HttpException")
        assertEquals(emptyList<String>(), ready(NOON))

        assertEquals(1, queue.makePendingReady(NOON))
        val change = queue.ready(NOON).single()
        assertEquals(1, change.attemptCount)
    }

    @Test
    fun onlyWhatWaitsTooLongIsMadeReady() = runTest {
        queue.enqueue(change("soon", at = "2026-12-22T14:00:00.000000000Z"))
        queue.enqueue(change("next year", entry = "log", type = "DAILY_LOG", at = "2027-12-22T12:00:00.000000000Z"))
        assertEquals(1, queue.makePendingReady(NOON, latest = "2026-12-22T18:00:00.000000000Z"))
        assertEquals(listOf("next year"), ready(NOON))
    }

    @Test
    fun onlyAChangeThatWasNeverSentCanBeReplaced() = runTest {
        queue.enqueue(change("new"))
        queue.enqueue(change("sent", entry = "log", type = "DAILY_LOG", attempts = 1))
        assertEquals(1, queue.replaceUnattempted("new", "DELETE", "{}", baseVersion = 3, nextAttemptAt = NOON))
        assertEquals(0, queue.replaceUnattempted("sent", "DELETE", "{}", baseVersion = 3, nextAttemptAt = NOON))

        val expected = change("new").copy(operation = "DELETE", payloadJson = "{}", baseVersion = 3, nextAttemptAt = NOON)
        assertEquals(expected, queue.forEntity("PERIOD", "period").single())
        assertEquals("UPSERT", queue.forEntity("DAILY_LOG", "log").single().operation)
    }

    /** Nobody knows whether it has arrived, so it must go again exactly as it was. */
    @Test
    fun anInterruptedChangeCountsAsSent() = runTest {
        queue.enqueue(change("first"))
        queue.enqueue(change("again", entry = "log", type = "DAILY_LOG", attempts = 4))
        queue.claim(listOf("first", "again"))

        queue.releaseInterrupted()

        assertEquals(listOf("first" to 1, "again" to 4), queue.ready(NOON).sortedByDescending { it.id == "first" }.map { it.id to it.attemptCount })
        assertEquals(0, queue.replaceUnattempted("first", "DELETE", "{}", baseVersion = 0, nextAttemptAt = NOON))
    }

    @Test
    fun refusedChangesStayUntilSomebodyDecides() = runTest {
        queue.enqueue(change("conflict", state = "IN_FLIGHT"))
        queue.enqueue(change("failed", entry = "log", type = "DAILY_LOG", attempts = 7))
        assertEquals(1, queue.markConflicted("conflict", "CHANGED:2"))
        assertEquals("Only what is on its way can be refused", 0, queue.markConflicted("failed", "CHANGED:2"))
        queue.markFailed(listOf("failed"), "FUTURE_DATE")
        assertEquals(emptyList<String>(), ready())
        assertEquals(listOf("CHANGED:2", "FUTURE_DATE"), queue.observeAll().first().map { it.lastErrorCode })
        assertEquals(2, queue.observeCount().first())
        assertEquals(1, queue.observePeriodCount().first())

        assertEquals(1, queue.releaseRefused("DAILY_LOG", "log", NOON))
        assertEquals(listOf("failed" to 8), queue.ready(NOON).map { it.id to it.attemptCount })
        assertEquals(listOf("CONFLICT", "PENDING"), queue.observeAll().first().map { it.state })
    }

    @Test
    fun droppingAnEntrysChangesLeavesTheOthers() = runTest {
        queue.enqueue(change("conflict", state = "CONFLICT"))
        queue.enqueue(change("after", at = LATER))
        queue.enqueue(change("other", entry = "second"))
        queue.deleteForEntity("PERIOD", "period")
        assertEquals(listOf("other"), ready())
    }

    private companion object {
        const val LATER = "2026-12-22T10:00:00.000000001Z"
        const val NOON = "2026-12-22T12:00:00.000000000Z"
    }
}
