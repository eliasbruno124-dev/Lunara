package de.lunara.app.data.sync

import androidx.room.withTransaction
import com.google.gson.Gson
import de.lunara.app.core.model.EntryKind
import de.lunara.app.core.model.RefusalReason
import de.lunara.app.data.local.DailyLogEntity
import de.lunara.app.data.local.LunaraDatabase
import de.lunara.app.data.local.MutationEntity
import de.lunara.app.data.local.PeriodEntity
import de.lunara.app.data.local.SyncMetadataEntity
import de.lunara.app.data.remote.dto.SyncChangeDto
import de.lunara.app.data.remote.dto.SyncResponseDto
import de.lunara.app.data.repository.joinedBy
import de.lunara.app.data.repository.keepNewestDashboard
import de.lunara.app.data.repository.toEntry
import de.lunara.app.data.repository.with
import java.time.Instant

/** The entries of one account and the queue of their changes. */
internal class RoomSyncStore(
    private val database: LunaraDatabase,
    private val gson: Gson,
    private val userId: String,
) : SyncStore {
    private val queue = database.mutationDao()
    private val outbox = Outbox(database)
    private val payloads = EntryPayloads(gson)
    private val periods = PeriodTable()
    private val logs = LogTable()

    override suspend fun releaseInterrupted() = inOneStep {
        queue.releaseInterrupted()
        // No change waits this long, unless the clock of the phone was ahead when it was postponed.
        val now = Instant.now()
        val latest = now.plusMillis(MutationQueuePolicy.LONGEST_DELAY_MS)
        queue.makePendingReady(MutationTimestampPolicy.format(now), MutationTimestampPolicy.format(latest))
        Unit
    }

    override suspend fun claimNext(): MutationEntity? = inOneStep {
        queue.ready(MutationTimestampPolicy.format(Instant.now()), limit = 1).firstOrNull()?.also { change ->
            check(queue.claim(listOf(change.id)) == 1) { "The change is on its way already" }
        }
    }

    override suspend fun cursor(): String = database.syncMetadataDao().current()?.cursor ?: START

    override suspend fun accept(answer: SyncResponseDto, sent: MutationEntity?, askedAt: Instant) = inOneStep {
        val now = Instant.now().toString()
        queue.acknowledge(answer.results.map { it.clientMutationId })
        if (sent != null) confirm(sent, now)
        answer.changes.forEach { apply(it, now) }
        answer.partnerDashboard?.let { database.keepNewestDashboard(it, askedAt, gson) }
        if (!answer.hasMore) {
            // Somebody chose the version of the server for these entries, and it has none.
            database.periodDao().deleteUnmatchedResolving(userId)
            database.dailyLogDao().deleteUnmatchedResolving(userId)
        }
        database.syncMetadataDao().save(SyncMetadataEntity(cursor = answer.cursor, lastSuccessAt = now))
    }

    override suspend fun refuse(change: MutationEntity, refusal: Refusal) = inOneStep {
        val stillThere = queue.markConflicted(change.id, refusal.code) > 0
        if (stillThere && !settledByDeletion(change, refusal)) tableOf(change.entityType)?.markConflicted(change.entityId)
    }

    override suspend fun giveUp(change: MutationEntity, refusal: Refusal) = inOneStep {
        queue.markFailed(listOf(change.id), refusal.code)
        settledByDeletion(change, refusal)
        Unit
    }

    /** Somebody has deleted the entry here, and the server does not have it either. */
    private suspend fun settledByDeletion(change: MutationEntity, refusal: Refusal): Boolean {
        val table = tableOf(change.entityType) ?: return false
        val entry = table.find(change.entityId)
        val deletedAt = entry?.deletedAt ?: return false
        val unknownToServer = change.baseVersion == 0L && refusal.reason in neverStored
        if (!unknownToServer && refusal.reason != RefusalReason.DELETED) return false
        queue.deleteForEntity(change.entityType, change.entityId)
        table.delete(change.entityId, deletedAt, deletedAt, entry.version)
        return true
    }

    override suspend fun postpone(change: MutationEntity, reason: String) = inOneStep {
        val next = Instant.now().plusMillis(MutationQueuePolicy.nextDelayMillis(change.attemptCount))
        queue.retry(listOf(change.id), MutationTimestampPolicy.format(next), reason)
    }

    override suspend fun hasPostponed(): Boolean = queue.ready(now = NEVER, limit = 1).isNotEmpty()

    private suspend fun confirm(sent: MutationEntity, now: String) {
        // The entry was changed again meanwhile. It stays as it is until that change is confirmed too.
        if (queue.unresolvedCountForEntity(sent.entityType, sent.entityId) > 0) return
        val table = tableOf(sent.entityType) ?: return
        val version = SyncAcknowledgementPolicy.completedVersion(sent.operation, sent.baseVersion)
        if (sent.operation == DELETE) {
            table.find(sent.entityId)?.let { table.delete(sent.entityId, it.deletedAt ?: now, now, version) }
        } else {
            table.markSynced(sent.entityId, version)
        }
    }

    private suspend fun apply(change: SyncChangeDto, now: String) {
        val table = tableOf(change.entityType) ?: return
        val id = change.entityId ?: change.entity.string("id") ?: return
        val local = table.find(id)
        if (SyncAcknowledgementPolicy.protectsLocalState(local?.syncState)) return
        val entity = change.entity
        val occurredAt = change.occurredAt ?: now
        if (change.operation == DELETE || entity == null) {
            val version = entity.long("version") ?: change.entityVersion
            if (local != null && SyncAcknowledgementPolicy.shouldApplyRemoteDelete(local.version, version)) {
                table.delete(id, entity.string("deletedAt") ?: occurredAt, occurredAt, change.entityVersion ?: local.version)
            }
        } else {
            val version = entity.long("version") ?: change.entityVersion ?: 1
            if (SyncAcknowledgementPolicy.shouldApplyRemoteUpsert(local?.version, version)) {
                table.save(id, version, entity, occurredAt)
            }
        }
    }

    private fun tableOf(entityType: String): Table? = when (entityType) {
        "PERIOD", "PeriodEvent" -> periods
        "DAILY_LOG", "DailyLog" -> logs
        else -> null
    }

    /** A run stops in the middle at any time. What belongs together is written together. */
    private suspend fun <T> inOneStep(work: suspend () -> T): T =
        ProcessSyncGate.withEntries { database.withTransaction { work() } }

    private class Row(val version: Long, val syncState: String, val deletedAt: String?)

    /** What a sync does to an entry, whatever it contains. */
    private interface Table {
        suspend fun find(id: String): Row?
        suspend fun save(id: String, version: Long, entity: Map<String, Any?>, occurredAt: String)
        suspend fun delete(id: String, deletedAt: String, updatedAt: String, version: Long)
        suspend fun markSynced(id: String, version: Long)
        suspend fun markConflicted(id: String)
    }

    private inner class PeriodTable : Table {
        private val dao = database.periodDao()

        override suspend fun find(id: String) = dao.findById(id)?.let { Row(it.version, it.syncState, it.deletedAt) }

        override suspend fun save(id: String, version: Long, entity: Map<String, Any?>, occurredAt: String) {
            val period = PeriodEntity(
                id = id,
                userId = userId,
                startDate = entity.string("startDate") ?: return,
                endDate = entity.string("endDate"),
                source = entity.string("source") ?: "SYNC",
                createdAt = entity.string("createdAt") ?: occurredAt,
                updatedAt = entity.string("updatedAt") ?: occurredAt,
                deletedAt = entity.string("deletedAt"),
                version = version,
                syncState = SYNCED,
            )
            dao.upsertAll(listOf(period))
            settleTwin(period)
        }

        /** Two devices recorded the same period. Only if both know a different end, somebody has to decide. */
        private suspend fun settleTwin(theirs: PeriodEntity) {
            if (theirs.deletedAt != null) return
            val own = dao.findUnsentTwin(theirs.id, userId, theirs.startDate) ?: return
            if (own.endDate != null && theirs.endDate != null && own.endDate != theirs.endDate) return
            queue.deleteForEntity(EntryKind.PERIOD.name, own.id)
            dao.delete(own.id)
            if (own.endDate == theirs.endDate || own.endDate == null) return
            val ended = theirs.copy(endDate = own.endDate, updatedAt = own.updatedAt, syncState = PENDING)
            dao.upsertAll(listOf(ended))
            outbox.save(EntryKind.PERIOD, ended.id, ended.version) { payloads.of(ended, it) }
        }

        override suspend fun delete(id: String, deletedAt: String, updatedAt: String, version: Long) =
            dao.applyDelete(id, deletedAt, updatedAt, version)

        override suspend fun markSynced(id: String, version: Long) = dao.markSynced(id, SYNCED, version)

        override suspend fun markConflicted(id: String) = dao.setSyncState(id, CONFLICT)
    }

    private inner class LogTable : Table {
        private val dao = database.dailyLogDao()

        override suspend fun find(id: String) = dao.findById(id)?.let { Row(it.version, it.syncState, it.deletedAt) }

        override suspend fun save(id: String, version: Long, entity: Map<String, Any?>, occurredAt: String) {
            val date = entity.string("localDate") ?: return
            val own = dao.findByDate(userId, date)
                ?.takeIf { it.id != id && SyncAcknowledgementPolicy.protectsLocalState(it.syncState) }
            val log = DailyLogEntity(
                id = id,
                userId = userId,
                localDate = date,
                flowLevel = entity.string("flowLevel"),
                painLevel = entity.long("painLevel")?.toInt(),
                mood = entity.string("mood"),
                energy = entity.long("energy")?.toInt(),
                sleepQuality = entity.long("sleepQuality")?.toInt(),
                bodyTemperature = (entity["bodyTemperature"] as? Number)?.toDouble(),
                symptomsJson = gson.toJson(entity["customSymptoms"] ?: emptyList<String>()),
                encryptedNote = entity.string("note"),
                createdAt = entity.string("createdAt") ?: occurredAt,
                updatedAt = entity.string("updatedAt") ?: occurredAt,
                deletedAt = entity.string("deletedAt"),
                version = version,
                syncState = SYNCED,
            )
            if (own == null) dao.upsertAll(listOf(log)) else join(log, own)
        }

        /** Two devices wrote something for the same day. A day has one entry, so both go into the one the server has. */
        private suspend fun join(theirs: DailyLogEntity, own: DailyLogEntity) {
            queue.deleteForEntity(EntryKind.DAILY_LOG.name, own.id)
            dao.delete(own.id)
            val before = theirs.toEntry(gson)
            val both = before.joinedBy(own.toEntry(gson))
            if (both == before) return dao.upsertAll(listOf(theirs))
            val joined = theirs.with(both, gson).copy(updatedAt = own.updatedAt, syncState = PENDING)
            dao.upsertAll(listOf(joined))
            outbox.save(EntryKind.DAILY_LOG, joined.id, joined.version) { payloads.of(joined, it) }
        }

        override suspend fun delete(id: String, deletedAt: String, updatedAt: String, version: Long) =
            dao.applyDelete(id, deletedAt, updatedAt, version)

        override suspend fun markSynced(id: String, version: Long) = dao.markSynced(id, SYNCED, version)

        override suspend fun markConflicted(id: String) = dao.setSyncState(id, CONFLICT)
    }

    private companion object {
        /** With these answers the server has not even stored a new entry. */
        val neverStored = setOf(RefusalReason.SAME_DATE, RefusalReason.OVERLAP, RefusalReason.FUTURE_DATE)

        /** Asks for everything the account has ever stored. */
        const val START = "0"

        /** Later than every next attempt. */
        const val NEVER = "9999"
        const val DELETE = "DELETE"
        const val PENDING = "PENDING"
        const val SYNCED = "SYNCED"
        const val CONFLICT = "CONFLICT"
    }
}

private fun Map<String, Any?>?.string(key: String): String? = this?.get(key) as? String

private fun Map<String, Any?>?.long(key: String): Long? = (this?.get(key) as? Number)?.toLong()
