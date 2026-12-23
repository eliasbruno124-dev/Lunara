package de.lunara.app.ui.main

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VisitTest {
    private val late = mutableListOf<String>()
    private val visit = Visit<String, String>(onLate = late::add)
    private val opened = mutableListOf<String>()

    @Test
    fun `waits for a screen and then for the answer`() = runTest {
        val answer = async { visit.go("a file") }
        runCurrent()
        assertTrue(opened.isEmpty())

        backgroundScope.launch { visit.serve { opened += it } }
        runCurrent()
        assertEquals(listOf("a file"), opened)

        visit.back("chosen")
        assertEquals("chosen", answer.await())
        assertTrue(late.isEmpty())
    }

    @Test
    fun `a second visit takes the place of the first`() = runTest {
        backgroundScope.launch { visit.serve { opened += it } }
        val first = async { visit.go("first") }
        runCurrent()
        val second = async { visit.go("second") }
        runCurrent()

        visit.back("chosen")

        assertTrue(first.isCancelled)
        assertEquals("chosen", second.await())
    }

    @Test
    fun `an answer from before a restart does not pass for a new one`() = runTest {
        visit.back("late")
        backgroundScope.launch { visit.serve { opened += it } }
        val answer = async { visit.go("a file") }
        runCurrent()
        assertTrue(answer.isActive)
        visit.back("chosen")
        assertEquals("chosen", answer.await())
        assertEquals(listOf("late"), late)
    }

    @Test
    fun `an answer comes too late once whoever asked is gone`() = runTest {
        backgroundScope.launch { visit.serve { opened += it } }
        val asking = launch { visit.go("a file") }
        runCurrent()
        asking.cancelAndJoin()
        visit.back("chosen")
        assertEquals(listOf("chosen"), late)
    }
}
