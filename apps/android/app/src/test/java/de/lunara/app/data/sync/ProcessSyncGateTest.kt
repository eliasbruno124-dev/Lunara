package de.lunara.app.data.sync

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProcessSyncGateTest {
    private val events = mutableListOf<String>()

    @Test
    fun `one sync run at a time`() = runTest {
        val answer = CompletableDeferred<Unit>()
        launch { ProcessSyncGate.syncing { events += "first"; answer.await(); events += "first done" } }
        launch { ProcessSyncGate.syncing { events += "second" } }

        runCurrent()
        assertEquals(listOf("first"), events)

        answer.complete(Unit)
        runCurrent()
        assertEquals(listOf("first", "first done", "second"), events)
    }

    @Test
    fun `an entry does not wait for a sync that waits for the server`() = runTest {
        val answer = CompletableDeferred<Unit>()
        launch { ProcessSyncGate.syncing { answer.await(); ProcessSyncGate.withEntries { events += "answer stored" } } }
        launch { ProcessSyncGate.withEntries { events += "entry saved" } }

        runCurrent()
        assertEquals(listOf("entry saved"), events)

        answer.complete(Unit)
        runCurrent()
        assertEquals(listOf("entry saved", "answer stored"), events)
    }

    @Test
    fun `deleting everything waits for the sync and keeps entries out`() = runTest {
        val answer = CompletableDeferred<Unit>()
        val deleted = CompletableDeferred<Unit>()
        launch { ProcessSyncGate.syncing { answer.await(); events += "sync done" } }
        launch { ProcessSyncGate.serialized { events += "deleting"; deleted.await(); events += "deleted" } }
        runCurrent()
        assertEquals(emptyList<String>(), events)

        answer.complete(Unit)
        runCurrent()
        launch { ProcessSyncGate.withEntries { events += "entry" } }
        runCurrent()
        assertEquals(listOf("sync done", "deleting"), events)

        deleted.complete(Unit)
        runCurrent()
        assertEquals(listOf("sync done", "deleting", "deleted", "entry"), events)
    }
}
