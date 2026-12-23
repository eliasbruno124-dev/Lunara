package de.lunara.app.data.local

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The settings of a restored backup wait here until they are applied, even if Android stops the app in between. */
class PendingImportTest : DatabaseTest() {
    @Test
    fun itStaysUntilItIsCompleted() = runTest {
        val journal = database.portableImportJournalDao()
        val row = PortableImportJournalEntity(userId = USER, settingsJson = "{}", createdAt = "2026-12-22T10:00:00Z")
        journal.save(row)
        assertEquals(row, journal.pending())
        assertEquals(1, journal.complete(row.id))
        assertNull(journal.pending())
    }
}
