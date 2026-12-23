package de.lunara.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.junit.After

/** Starts with an empty database in memory. What is in it is made up. */
abstract class DatabaseTest {
    protected val database: LunaraDatabase = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        LunaraDatabase::class.java,
    ).build()

    @After
    fun closeDatabase() = database.close()

    protected fun change(
        id: String,
        entry: String = "period",
        type: String = "PERIOD",
        operation: String = "UPSERT",
        baseVersion: Long = 0,
        at: String = "2026-12-22T10:00:00.000000000Z",
        state: String = "PENDING",
        attempts: Int = 0,
    ) = MutationEntity(
        id = id,
        clientMutationId = "client-$id",
        entityType = type,
        entityId = entry,
        operation = operation,
        payloadJson = """{"id":"$entry"}""",
        baseVersion = baseVersion,
        createdAt = at,
        attemptCount = attempts,
        nextAttemptAt = at,
        state = state,
    )

    protected fun period(id: String = "period", start: String = "2026-12-07", version: Long = 1, state: String = "SYNCED") = PeriodEntity(
        id = id,
        userId = USER,
        startDate = start,
        createdAt = "2026-12-07T08:00:00Z",
        updatedAt = "2026-12-07T08:00:00Z",
        version = version,
        syncState = state,
    )

    protected companion object {
        const val USER = "5c5b0a4e-6f0f-4c53-9b1e-0f1f7b6f4a11"
    }
}
