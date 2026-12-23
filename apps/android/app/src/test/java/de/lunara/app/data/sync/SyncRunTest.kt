package de.lunara.app.data.sync

import de.lunara.app.core.model.RefusalReason
import de.lunara.app.data.local.MutationEntity
import de.lunara.app.data.remote.dto.SyncResponseDto
import de.lunara.app.data.remote.dto.SyncResultDto
import de.lunara.app.data.repository.ApiException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class SyncRunTest {
    private val store = FakeStore()
    private val monitor = SyncMonitor()
    private val asked = mutableListOf<String>()
    private var answer: (cursor: String, change: MutationEntity?) -> SyncResponseDto = { _, change -> confirmation(change) }

    @Test
    fun `asks for news when nothing waits`() = runTest {
        assertEquals(SyncOutcome.DONE, run())
        assertEquals(listOf("news"), asked)
    }

    @Test
    fun `sends one change after the other, their answers bring the news`() = runTest {
        store.waiting += listOf(change("a"), change("b"))

        assertEquals(SyncOutcome.DONE, run())
        assertEquals(listOf("a", "b"), asked)
        assertEquals(listOf("a", "b"), store.accepted)
    }

    @Test
    fun `a refused change does not hold up the ones behind it`() = runTest {
        store.waiting += listOf(change("a"), change("b"))
        answer = { _, change -> if (change?.id == "a") throw ApiException(409, REFUSED) else confirmation(change) }

        assertEquals(SyncOutcome.DONE, run())
        assertEquals(mapOf("a" to Refusal(RefusalReason.CHANGED, 5)), store.refused)
        assertEquals(listOf("b"), store.accepted)
        assertEquals(listOf("a", "b"), asked)
    }

    /** They may settle it, for example if another device recorded the same. */
    @Test
    fun `asks for news before a refusal counts`() = runTest {
        store.waiting += listOf(change("a"), change("b"))
        answer = { _, change ->
            assertTrue(store.refused.isEmpty())
            if (change?.id == "b") throw ApiException(409, REFUSED) else confirmation(change)
        }

        assertEquals(SyncOutcome.DONE, run())
        assertEquals(listOf("a", "b", "news"), asked)
        assertEquals(setOf("b"), store.refused.keys)
    }

    @Test
    fun `without the news a refusal is asked about again`() = runTest {
        store.waiting += change("a")
        answer = { _, change -> if (change != null) throw ApiException(409, REFUSED) else throw IOException("no route") }

        assertTrue(runCatching { run() }.exceptionOrNull() is IOException)
        assertTrue(store.refused.isEmpty() && store.givenUp.isEmpty() && store.postponed.isEmpty())
    }

    @Test
    fun `an error postpones the change and goes on, the last attempt gives up`() = runTest {
        store.waiting += listOf(change("new"), change("tired", attempts = 7), change("good"))
        answer = { _, change -> if (change?.id == "good") confirmation(change) else throw ApiException(400) }

        assertEquals(SyncOutcome.LATER, run())
        assertEquals(listOf("new"), store.postponed)
        assertEquals(listOf("tired"), store.givenUp)
        assertEquals(listOf("good"), store.accepted)
    }

    @Test
    fun `what waits for its next attempt is not forgotten`() = runTest {
        store.postponed += "from an earlier run"

        assertEquals(SyncOutcome.LATER, run())
        assertEquals(listOf("news"), asked)
    }

    @Test
    fun `an entry that another device has deleted needs a decision`() = runTest {
        store.waiting += change("a")
        answer = { _, change -> if (change != null) throw ApiException(404, "Period entry not found") else confirmation(null) }

        assertEquals(SyncOutcome.DONE, run())
        assertEquals(mapOf("a" to Refusal(RefusalReason.DELETED)), store.refused)
    }

    @Test
    fun `an outage ends the run and is not held against the change`() = runTest {
        store.waiting += listOf(change("a", attempts = 7), change("b"))
        answer = { _, _ -> throw IOException("no route") }

        val failure = runCatching { run() }.exceptionOrNull()

        assertTrue(failure is IOException)
        assertEquals(listOf("a"), asked)
        assertTrue(store.postponed.isEmpty() && store.givenUp.isEmpty() && store.refused.isEmpty())
    }

    @Test
    fun `an ended session ends the run`() = runTest {
        store.waiting += change("a")
        answer = { _, _ -> throw ApiException(401) }

        val failure = runCatching { run() }.exceptionOrNull()

        assertEquals(401, (failure as ApiException).status)
        assertTrue(store.givenUp.isEmpty() && store.postponed.isEmpty())
    }

    @Test
    fun `follows the pages of an answer`() = runTest {
        answer = { cursor, _ -> SyncResponseDto(cursor = (cursor.toInt() + 1).toString(), hasMore = cursor.toInt() < 3) }

        assertEquals(SyncOutcome.DONE, run())
        assertEquals("4", store.cursor())
        assertEquals(4, asked.size)
    }

    @Test
    fun `does not turn in circles`() = runTest {
        answer = { cursor, _ -> SyncResponseDto(cursor = cursor, hasMore = true) }

        assertTrue(runCatching { run() }.exceptionOrNull() is IllegalStateException)
        assertEquals(1, asked.size)
    }

    @Test
    fun `an answer that does not mention the change is not taken over`() = runTest {
        store.waiting += change("a")
        answer = { _, change -> if (change == null) confirmation(null) else SyncResponseDto(cursor = "9") }

        assertEquals(SyncOutcome.LATER, run())
        assertEquals(listOf("a"), store.postponed)
        assertEquals(emptyList<String>(), store.accepted)
        // This one comes from the news that were asked for afterwards.
        assertEquals("1", store.cursor())
    }

    @Test
    fun `a long queue is split into several runs`() = runTest {
        repeat(SyncRun.MOST_CHANGES + 1) { store.waiting += change("change-$it") }

        assertEquals(SyncOutcome.MORE, run())
        assertEquals(1, store.waiting.size)
    }

    @Test
    fun `every answer shows that the server is there`() = runTest {
        monitor.failed(IOException())
        assertFalse(monitor.activity.value.serverReachable)

        run()

        assertTrue(monitor.activity.value.serverReachable)
    }

    private suspend fun run(): SyncOutcome = SyncRun(store, monitor) { cursor, change ->
        asked += change?.id ?: "news"
        answer(cursor, change)
    }.run()

    private fun confirmation(change: MutationEntity?) = SyncResponseDto(
        cursor = "1",
        results = listOfNotNull(change?.let { SyncResultDto(clientMutationId = it.clientMutationId) }),
    )

    private fun change(id: String, attempts: Int = 0) = MutationEntity(
        id = id,
        clientMutationId = "client-$id",
        entityType = "PERIOD",
        entityId = "period-$id",
        operation = "UPSERT",
        payloadJson = "{}",
        baseVersion = 0,
        createdAt = "2026-12-22T10:00:00.000000000Z",
        attemptCount = attempts,
        nextAttemptAt = "2026-12-22T10:00:00.000000000Z",
    )

    private class FakeStore : SyncStore {
        val waiting = ArrayDeque<MutationEntity>()
        val accepted = mutableListOf<String>()
        val refused = mutableMapOf<String, Refusal>()
        val givenUp = mutableListOf<String>()
        val postponed = mutableListOf<String>()
        private var position = "0"

        override suspend fun releaseInterrupted() = Unit
        override suspend fun claimNext(): MutationEntity? = waiting.removeFirstOrNull()
        override suspend fun cursor(): String = position

        override suspend fun accept(answer: SyncResponseDto, sent: MutationEntity?, askedAt: Instant) {
            position = answer.cursor
            sent?.let { accepted += it.id }
        }

        override suspend fun refuse(change: MutationEntity, refusal: Refusal) {
            refused[change.id] = refusal
        }

        override suspend fun giveUp(change: MutationEntity, refusal: Refusal) {
            givenUp += change.id
        }

        override suspend fun postpone(change: MutationEntity, reason: String) {
            postponed += change.id
        }

        override suspend fun hasPostponed(): Boolean = postponed.isNotEmpty()
    }

    private companion object {
        const val REFUSED = """{"statusCode":409,"reason":"CHANGED","message":"Changed on another device","currentVersion":5}"""
    }
}
