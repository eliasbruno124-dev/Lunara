package de.lunara.app.data.sync

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import de.lunara.app.core.model.EntryKind
import de.lunara.app.core.model.PeriodEndPolicy
import de.lunara.app.core.model.RefusedEntry
import de.lunara.app.core.model.Unsent
import de.lunara.app.data.local.LunaraDatabase
import de.lunara.app.data.local.MutationEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.util.UUID

/**
 * What this device still has to tell the server. The changes of one entry go one after the other, each
 * of them based on the version that the one before it leaves behind. Whoever changes an entry calls
 * this in the same transaction.
 */
internal class Outbox(
    private val database: LunaraDatabase,
    private val clock: () -> Instant = Instant::now,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    private val queue = database.mutationDao()

    fun observe(): Flow<Unsent> = queue.observeAll().map { changes ->
        val refused = changes.groupBy { it.entityType to it.entityId }.values
            .filter { entry -> entry.any { it.isRefused } }
            .mapNotNull { entry -> describe(entry)?.let { entry.size to it } }
        Unsent(waiting = changes.size - refused.sumOf { it.first }, refused = refused.map { it.second })
    }

    /** [known] is the version the server has confirmed. [content] is the whole entry as the successor of another one. */
    suspend fun save(kind: EntryKind, id: String, known: Long, content: (version: Long) -> String) {
        val queued = queue.forEntity(kind.name, id)
        val refused = queued.firstOrNull()?.takeIf { it.isRefused }
        val last = queued.lastOrNull()
        when {
            // The server has taken nothing of it, so the corrected entry takes its place.
            refused != null -> {
                queue.deleteForEntity(kind.name, id)
                add(kind, id, UPSERT, content(refused.baseVersion), refused.baseVersion)
            }
            last != null && last.neverSent -> check(
                queue.replaceUnattempted(last.id, UPSERT, content(last.baseVersion), last.baseVersion, now()) == 1,
            ) { "The waiting change is on its way already" }
            else -> versionAfter(known, queued).let { add(kind, id, UPSERT, content(it), it) }
        }
    }

    /** Returns false if the server has never heard of the entry. Then it does not have to hear of it now. */
    suspend fun delete(kind: EntryKind, id: String, known: Long): Boolean {
        val queued = queue.forEntity(kind.name, id)
        val refused = queued.firstOrNull()?.takeIf { it.isRefused }
        val sent = if (refused == null) queued.filterNot { it.neverSent } else emptyList()
        queue.delete((queued - sent.toSet()).map { it.id })
        val version = refused?.baseVersion ?: versionAfter(known, sent)
        if (version == 0L) return false
        val content = JsonObject().apply { addProperty("id", id); addProperty(EntryPayloads.VERSION, version) }
        add(kind, id, DELETE, content.toString(), version)
        return true
    }

    /** If another device has changed the entry, this version becomes the next one after it. */
    suspend fun sendAgain(kind: EntryKind, id: String) {
        val queued = queue.forEntity(kind.name, id)
        val refused = queued.firstOrNull { it.isRefused } ?: return
        val version = Refusal.parse(refused.lastErrorCode).currentVersion
        if (version == null) {
            queue.releaseRefused(kind.name, id, now())
        } else {
            val last = queued.last()
            queue.deleteForEntity(kind.name, id)
            add(kind, id, last.operation, last.contentAfter(version), version)
        }
        setSyncState(kind, id, PENDING)
    }

    /**
     * Gives up everything about this entry that has not reached the server. It stays visible until the
     * server has sent its version, for which everything is asked for again.
     */
    suspend fun discard(kind: EntryKind, id: String) {
        queue.deleteForEntity(kind.name, id)
        when (kind) {
            EntryKind.PERIOD -> database.periodDao().prepareServerReload(id)
            EntryKind.DAILY_LOG -> database.dailyLogDao().prepareServerReload(id)
        }
        database.syncMetadataDao().clear()
    }

    private suspend fun setSyncState(kind: EntryKind, id: String, state: String) = when (kind) {
        EntryKind.PERIOD -> database.periodDao().setSyncState(id, state)
        EntryKind.DAILY_LOG -> database.dailyLogDao().setSyncState(id, state)
    }

    private suspend fun add(kind: EntryKind, id: String, operation: String, content: String, version: Long) {
        val change = MutationEntity(
            id = newId(),
            clientMutationId = newId(),
            entityType = kind.name,
            entityId = id,
            operation = operation,
            payloadJson = content,
            baseVersion = version,
            createdAt = nextPlace(),
            nextAttemptAt = now(),
        )
        check(queue.enqueue(change) != -1L) { "Mutation ID collision" }
    }

    /** Behind everything that waits already, even if the clock of the phone was set back in between. */
    private suspend fun nextPlace(): String {
        val behind = queue.latest()?.let { MutationTimestampPolicy.format(Instant.parse(it).plusNanos(1)) }
        return maxOf(now(), behind.orEmpty())
    }

    private fun now() = MutationTimestampPolicy.format(clock())

    private suspend fun describe(changes: List<MutationEntity>): RefusedEntry? {
        val refused = changes.first { it.isRefused }
        val id = refused.entityId
        val kind = EntryKind.entries.find { it.name == refused.entityType }
        val (start, end) = when (kind) {
            EntryKind.PERIOD -> database.periodDao().findById(id)?.let { it.startDate to it.endDate }
            EntryKind.DAILY_LOG -> database.dailyLogDao().findById(id)?.let { it.localDate to null }
            null -> null
        } ?: return null
        return RefusedEntry(
            kind = kind ?: return null,
            id = id,
            start = PeriodEndPolicy.parse(start) ?: return null,
            end = PeriodEndPolicy.parse(end),
            deletes = changes.last().operation == DELETE,
            reason = Refusal.parse(refused.lastErrorCode).reason,
        )
    }

    private companion object {
        const val UPSERT = "UPSERT"
        const val DELETE = "DELETE"
        const val PENDING = "PENDING"

        /** The version the server has once all of these have arrived. */
        fun versionAfter(known: Long, sent: List<MutationEntity>): Long = sent.fold(known) { version, change -> maxOf(version, change.baseVersion + 1) }

        val MutationEntity.neverSent get() = state == PENDING && attemptCount == 0

        val MutationEntity.isRefused get() = state == "CONFLICT" || state == "FAILED"

        fun MutationEntity.contentAfter(version: Long): String = JsonParser.parseString(payloadJson).asJsonObject.apply {
            addProperty(EntryPayloads.VERSION, version)
            remove(EntryPayloads.SOURCE)
        }.toString()
    }
}
