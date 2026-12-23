package de.lunara.app.ui.main

import de.lunara.app.R
import de.lunara.app.data.local.PeriodEntity
import de.lunara.app.data.repository.PeriodSyncConflictException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PeriodBookTest {
    private val store = FakeEntryStore()
    private val messages = Messages()
    private val yesterday = TODAY.minusDays(1)

    private fun TestScope.book() = PeriodBook("alex", store, backgroundScope, messages) { TODAY }.also { runCurrent() }

    @Test
    fun `an entry of today can be taken back`() = runTest {
        val reader = Reader(messages, this)
        val book = book()

        book.startPeriod(TODAY)
        assertEquals(listOf(R.string.period_saved), reader.texts)
        assertEquals(listOf("2026-09-21" to null), store.dates)

        reader.last.undo!!()
        runCurrent()
        assertTrue(store.dates.isEmpty())
    }

    @Test
    fun `a recorded end can be taken back`() = runTest {
        val reader = Reader(messages, this)
        val book = book()
        store.createPeriod("alex", yesterday, null, TODAY)
        runCurrent()

        book.endPeriod(book.periods.value!!.single().id, TODAY)
        runCurrent()
        assertEquals(listOf("2026-09-20" to "2026-09-21"), store.dates)

        reader.last.undo!!()
        runCurrent()
        assertEquals(listOf("2026-09-20" to null), store.dates)
    }

    @Test
    fun `an end from another device stays`() = runTest {
        val reader = Reader(messages, this)
        val book = book()
        store.createPeriod("alex", yesterday, null, TODAY)
        runCurrent()
        val id = book.periods.value!!.single().id
        store.gate = Channel(1)

        book.endPeriod(id, TODAY)
        runCurrent()
        store.periods.value = store.periods.value.map { it.copy(endDate = "2026-09-20") }
        store.gate!!.send(Unit)
        runCurrent()

        assertEquals(listOf("2026-09-20" to "2026-09-20"), store.dates)
        assertTrue(reader.texts.isEmpty())
    }

    @Test
    fun `a changed entry can be changed back`() = runTest {
        val reader = Reader(messages, this)
        val book = book()
        store.createPeriod("alex", yesterday, null, TODAY)
        runCurrent()

        book.editPeriod(book.periods.value!!.single())
        book.save(yesterday.minusDays(2), TODAY)
        runCurrent()
        assertNull(book.edited.value)
        assertEquals(listOf("2026-09-18" to "2026-09-21"), store.dates)

        reader.last.undo!!()
        runCurrent()
        assertEquals(listOf("2026-09-20" to null), store.dates)
    }

    @Test
    fun `an end recorded elsewhere survives a changed start`() = runTest {
        val reader = Reader(messages, this)
        val book = book()
        store.createPeriod("alex", yesterday, null, TODAY)
        runCurrent()

        book.editPeriod(book.periods.value!!.single())
        store.periods.value = store.periods.value.map { it.copy(endDate = "2026-09-21") }
        book.save(yesterday.minusDays(2), null)
        runCurrent()
        assertEquals(listOf("2026-09-18" to "2026-09-21"), store.dates)

        reader.last.undo!!()
        runCurrent()
        assertEquals(listOf("2026-09-20" to "2026-09-21"), store.dates)
    }

    @Test
    fun `a deleted entry comes back with its dates`() = runTest {
        val reader = Reader(messages, this)
        val book = book()
        store.createPeriod("alex", yesterday, TODAY, TODAY)
        runCurrent()

        book.editPeriod(book.periods.value!!.single())
        book.delete()
        assertEquals(listOf(R.string.period_deleted), reader.texts)
        assertTrue(store.dates.isEmpty())

        reader.last.undo!!()
        runCurrent()
        assertEquals(listOf("2026-09-20" to "2026-09-21"), store.dates)
    }

    @Test
    fun `the editor stays open and says what is wrong`() = runTest {
        val reader = Reader(messages, this)
        val book = book()
        book.editPeriod(null)

        store.failure = PeriodSyncConflictException()
        book.save(TODAY, null)
        runCurrent()
        assertEquals(R.string.entry_blocked, book.edited.value?.problem)
        assertFalse(book.edited.value!!.busy)

        store.failure = IllegalStateException("disk full")
        book.save(TODAY, null)
        runCurrent()
        assertEquals(R.string.period_not_saved, book.edited.value?.problem)
        assertTrue(reader.texts.isEmpty())
    }

    @Test
    fun `without the editor a message says what is wrong`() = runTest {
        val reader = Reader(messages, this)
        val book = book()
        store.failure = PeriodSyncConflictException()

        book.startPeriod(TODAY)

        assertEquals(listOf(R.string.entry_blocked), reader.texts)
    }

    @Test
    fun `an entry on its way to the disk is neither sent twice nor closed`() = runTest {
        val book = book()
        store.gate = Channel(Channel.UNLIMITED)
        book.editPeriod(null)

        book.save(TODAY, null)
        book.save(TODAY, null)
        book.closeEditor()
        runCurrent()
        assertNotNull(book.edited.value)

        repeat(2) { store.gate!!.send(Unit) }
        runCurrent()
        assertNull(book.edited.value)
        assertEquals(1, store.dates.size)
    }

    @Test
    fun `an unreadable entry does not hide the others`() = runTest {
        val book = book()
        store.createPeriod("alex", TODAY, null, TODAY)
        store.periods.value += PeriodEntity("broken", "alex", "21.09.2026", createdAt = "", updatedAt = "")
        runCurrent()

        assertEquals(listOf(TODAY), book.periods.value!!.map { it.start })
    }
}
