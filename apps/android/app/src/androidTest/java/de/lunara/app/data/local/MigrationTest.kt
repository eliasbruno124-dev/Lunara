package de.lunara.app.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import de.lunara.app.core.security.DatabaseSecrets
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SQLiteDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** The file on the disk, encrypted as on every phone. What is in it is made up. */
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val file = context.getDatabasePath(NAME)
    private val passphrase = DatabaseSecrets.newPassphrase()

    @Before
    @After
    fun removeFile() {
        context.deleteDatabase(NAME)
    }

    /** Room compares the updated tables with those it expects and refuses to open them if anything differs. */
    @Test
    fun entriesSurviveTheUpdateToVersionTwo() = runBlocking {
        System.loadLibrary("sqlcipher")
        checkNotNull(file.parentFile).mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, passphrase, null, null).use { old ->
            // Until version 1.6.1 the app wrote with several connections.
            old.enableWriteAheadLogging()
            statementsOf(version = 1).forEach(old::execSQL)
            old.execSQL(
                """
                INSERT INTO period_events (id, userId, startDate, endDate, source, createdAt, updatedAt, version, syncState)
                VALUES ('period', 'user', '2026-12-07', NULL, 'MANUAL', '2026-12-07T08:00:00Z', '2026-12-07T08:00:00Z', 3, 'SYNCED')
                """,
            )
            old.version = 1
        }

        val expected = PeriodEntity(
            id = "period", userId = "user", startDate = "2026-12-07", source = "MANUAL",
            createdAt = "2026-12-07T08:00:00Z", updatedAt = "2026-12-07T08:00:00Z", version = 3, syncState = "SYNCED",
        )
        val database = LunaraDatabase.open(context, NAME, passphrase)
        try {
            assertEquals(listOf(expected), database.periodDao().activeForUser("user"))
        } finally {
            database.close()
        }
    }

    /** What Room wrote down when it made this version, see `schemas`. */
    private fun statementsOf(version: Int): List<String> {
        val schema = InstrumentationRegistry.getInstrumentation().context.assets
            .open("${LunaraDatabase::class.java.name}/$version.json").reader()
            .use { JsonParser.parseReader(it).asJsonObject.getAsJsonObject("database") }
        val tables = schema.getAsJsonArray("entities").map { it.asJsonObject }.flatMap { table ->
            val indices = table.getAsJsonArray("indices")?.map { it.asJsonObject }.orEmpty()
            (listOf(table) + indices).map { it.sql().replace("\${TABLE_NAME}", table["tableName"].asString) }
        }
        return tables + schema.getAsJsonArray("setupQueries").map { it.asString }
    }

    private fun JsonObject.sql(): String = get("createSql").asString

    private companion object {
        const val NAME = "migration-test.db"
    }
}
