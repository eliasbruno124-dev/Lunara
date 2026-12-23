package de.lunara.app.ui.main

import de.lunara.app.ui.settings.Remote
import de.lunara.app.ui.settings.Remote.Status
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** A list of words on a server. Every request waits for an answer of the test. */
@OptIn(ExperimentalCoroutinesApi::class)
class ServerValueTest {
    private val asked = mutableListOf<CompletableDeferred<List<String>>>()
    private val sent = mutableListOf<Pair<List<String>, CompletableDeferred<List<String>>>>()
    private val value = ServerValue { CompletableDeferred<List<String>>().also(asked::add).await() }

    private suspend fun add(word: String) = value.change({ it + word }) { _, after ->
        CompletableDeferred<List<String>>().also { sent += after to it }.await()
    }

    @Test
    fun `an answer replaces what was known before`() = runTest {
        value.remember(listOf("old"))
        backgroundScope.launch { value.refresh() }
        runCurrent()
        assertEquals(Remote.of(listOf("old")), value.state.value)

        asked.single().complete(listOf("new"))
        runCurrent()
        value.remember(listOf("old"))

        assertEquals(Remote.of(listOf("new")), value.state.value)
    }

    @Test
    fun `an outage only shows where nothing is known`() = runTest {
        backgroundScope.launch { value.refresh() }
        runCurrent()
        assertEquals(Status.LOADING, value.state.value.status)
        asked[0].completeExceptionally(IOException())
        runCurrent()
        assertEquals(Status.FAILED, value.state.value.status)

        value.remember(listOf("known"))
        backgroundScope.launch { value.refresh() }
        runCurrent()
        asked[1].completeExceptionally(IOException())
        runCurrent()
        assertEquals(Remote.of(listOf("known")), value.state.value)
    }

    @Test
    fun `an answer that was overtaken changes nothing`() = runTest {
        repeat(2) { backgroundScope.launch { value.refresh() } }
        runCurrent()

        asked[1].complete(listOf("second"))
        asked[0].complete(listOf("first"))
        runCurrent()

        assertEquals(listOf("second"), value.state.value.value)
    }

    @Test
    fun `changes show at once and are sent one after the other`() = runTest {
        value.remember(emptyList())
        backgroundScope.launch { add("a") }
        backgroundScope.launch { add("b") }
        runCurrent()
        assertEquals(Remote(listOf("a", "b"), Status.SAVING), value.state.value)
        assertEquals(listOf(listOf("a")), sent.map { it.first })

        sent[0].second.complete(listOf("a"))
        runCurrent()
        assertEquals(listOf("a", "b"), sent[1].first)
        assertEquals(Status.SAVING, value.state.value.status)

        sent[1].second.complete(listOf("a", "b"))
        runCurrent()
        assertEquals(Remote.of(listOf("a", "b")), value.state.value)
    }

    @Test
    fun `a refused change disappears, the one after it stays`() = runTest {
        value.remember(emptyList())
        val refused = backgroundScope.launch { runCatching { add("a") }.onSuccess { error("Not refused") } }
        backgroundScope.launch { add("b") }
        runCurrent()

        sent[0].second.completeExceptionally(IOException())
        runCurrent()

        assertTrue(refused.isCompleted)
        assertEquals(listOf("b"), value.state.value.value)
        assertEquals(listOf("b"), sent[1].first)
    }

    @Test
    fun `an answer from before a change does not undo it`() = runTest {
        value.remember(emptyList())
        backgroundScope.launch { value.refresh() }
        backgroundScope.launch { add("a") }
        runCurrent()

        asked.single().complete(emptyList())
        runCurrent()
        assertEquals(listOf("a"), value.state.value.value)

        backgroundScope.launch { value.refresh() }
        runCurrent()
        sent.single().second.complete(listOf("a"))
        runCurrent()
        asked[1].complete(emptyList())
        runCurrent()
        assertEquals(Remote.of(listOf("a")), value.state.value)
    }
}
