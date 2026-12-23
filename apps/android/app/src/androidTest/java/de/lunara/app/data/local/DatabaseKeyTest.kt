package de.lunara.app.data.local

import android.content.Context
import android.database.SQLException
import androidx.test.core.app.ApplicationProvider
import de.lunara.app.core.security.DatabaseSecrets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

/** The encryption of the file, which only works on a device. */
class DatabaseKeyTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val first = DatabaseSecrets.newPassphrase()
    private val second = DatabaseSecrets.newPassphrase()

    @Before
    @After
    fun removeFile() {
        context.deleteDatabase(NAME)
    }

    @Test
    fun theFileOnlyOpensWithItsPassphrase() = runBlocking {
        with(first) { it.periodDao().insert(PERIOD) }

        assertFalse("SQLite format 3" in context.getDatabasePath(NAME).readBytes().decodeToString())
        assertUnreadable(second)
        assertEquals(listOf(PERIOD), with(first) { it.periodDao().activeForUser("user") })
    }

    /** Whoever signs out goes on with the same database, in the same process and perhaps with other queries running. */
    @Test
    fun everythingGoesOnWithANewPassphrase() = runBlocking {
        with(first) { database ->
            val screen = launch(Dispatchers.IO) { while (true) database.periodDao().activeForUser("user") }
            database.clearAllTables()
            database.changePassphrase(second)
            screen.cancel()

            database.periodDao().insert(PERIOD)
            val answers = List(12) { async(Dispatchers.IO) { database.periodDao().activeForUser("user") } }.awaitAll()
            assertEquals(List(12) { listOf(PERIOD) }, answers)
        }

        assertUnreadable(first)
        assertEquals(listOf(PERIOD), with(second) { it.periodDao().activeForUser("user") })
    }

    private suspend fun <T> with(passphrase: ByteArray, work: suspend (LunaraDatabase) -> T): T {
        val database = LunaraDatabase.open(context, NAME, passphrase.copyOf())
        return try {
            work(database)
        } finally {
            database.close()
        }
    }

    private fun assertUnreadable(passphrase: ByteArray) {
        assertThrows(SQLException::class.java) { runBlocking { with(passphrase) { it.periodDao().activeForUser("user") } } }
    }

    private companion object {
        const val NAME = "key-test.db"
        val PERIOD = PeriodEntity(
            id = "period", userId = "user", startDate = "2026-12-07", source = "MANUAL",
            createdAt = "2026-12-07T08:00:00Z", updatedAt = "2026-12-07T08:00:00Z", syncState = "SYNCED",
        )
    }
}
