package de.lunara.app.data.repository

import androidx.room.withTransaction
import com.google.gson.Gson
import de.lunara.app.core.model.EntryKind
import de.lunara.app.core.model.PeriodEndPolicy
import de.lunara.app.core.model.RefusedEntry
import de.lunara.app.core.model.Unsent
import de.lunara.app.core.model.UserRole
import de.lunara.app.data.local.DailyLogEntity
import de.lunara.app.data.local.LunaraDatabase
import de.lunara.app.data.local.PeriodEntity
import de.lunara.app.data.preferences.AppMode
import de.lunara.app.data.preferences.AppPreferences
import de.lunara.app.data.sync.EntryPayloads
import de.lunara.app.data.sync.MutationTimestampPolicy
import de.lunara.app.data.sync.Outbox
import de.lunara.app.data.sync.ProcessSyncGate
import de.lunara.app.data.sync.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** The entries of the tracking person, on this device and on their way to the server. */
@Singleton
class PeriodRepository @Inject constructor(
    private val database: LunaraDatabase,
    private val syncScheduler: SyncScheduler,
    private val gson: Gson,
    private val preferences: AppPreferences,
    private val credentialGate: SessionCredentialGate,
) : EntryStore {
    private val periods = database.periodDao()
    private val logs = database.dailyLogDao()
    private val payloads = EntryPayloads(gson)
    private val outbox = Outbox(database)

    override fun observePeriods(userId: String): Flow<List<PeriodEntity>> = periods.observeActive(userId)

    override fun observeDailyLogs(userId: String): Flow<List<DailyLogEntity>> = logs.observeActive(userId)

    /** An entry whose own version was given up counts as waiting until the one of the server has arrived. */
    fun observeUnsent(): Flow<Unsent> = combine(
        outbox.observe(),
        periods.observeResolvingCount(),
        logs.observeResolvingCount(),
        preferences.state,
    ) { unsent, resolvingPeriods, resolvingLogs, prefs ->
        if (prefs.appMode == AppMode.LOCAL) Unsent() else unsent.copy(waiting = unsent.waiting + resolvingPeriods + resolvingLogs)
    }

    /** While this is true, the forecast of the server is based on other periods than the ones on this device. */
    fun observeUnsentPeriods(): Flow<Boolean> = combine(
        database.mutationDao().observePeriodCount(),
        periods.observeResolvingCount(),
        preferences.state,
    ) { mutations, resolving, prefs -> prefs.appMode == AppMode.SERVER && mutations + resolving > 0 }

    /** Sends what waits now, even if its next attempt is only due later. */
    suspend fun syncNow() = ProcessSyncGate.withEntries {
        if (withoutServer()) return@withEntries
        database.mutationDao().makePendingReady(MutationTimestampPolicy.format(Instant.now()))
        syncScheduler.requestManual()
    }

    /** Gives a refused entry another chance, or lets it replace what another device has written. */
    suspend fun sendAgain(entry: RefusedEntry) = ProcessSyncGate.withEntries {
        if (withoutServer()) return@withEntries
        database.withTransaction { outbox.sendAgain(entry.kind, entry.id) }
        syncScheduler.requestManual()
    }

    /** Only called after somebody confirmed it. No sync may run meanwhile, it would keep its old position. */
    suspend fun discard(entry: RefusedEntry) = ProcessSyncGate.serialized {
        if (withoutServer()) return@serialized
        database.withTransaction { outbox.discard(entry.kind, entry.id) }
        syncScheduler.requestAfterMutation()
    }

    override suspend fun createPeriod(userId: String, startDate: LocalDate, endDate: LocalDate?, today: LocalDate): String =
        changing(userId) { local ->
            PeriodDatePolicy.requireValid(startDate, endDate, today)
            periods.findByStartDate(userId, startDate.toString())?.let { existing ->
                if (SyncEditPolicy.isBlocked(existing.syncState)) throw PeriodSyncConflictException()
                if (existing.endDate == endDate?.toString()) return@changing existing.id
                throw DuplicatePeriodDateException()
            }
            requireNoOverlap(userId, startDate, endDate, today)
            val now = Instant.now().toString()
            val period = PeriodEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                startDate = startDate.toString(),
                endDate = endDate?.toString(),
                createdAt = now,
                updatedAt = now,
                syncState = if (local) LOCAL else PENDING,
            )
            periods.insert(period)
            if (!local) outbox.save(EntryKind.PERIOD, period.id, known = 0) { payloads.of(period, it) }
            period.id
        }

    override suspend fun updatePeriodDates(userId: String, periodId: String, edit: Edit<PeriodDates>, today: LocalDate) =
        changing(userId) { local -> changeDates(editablePeriod(userId, periodId), edit, today, local) }

    override suspend fun endPeriod(userId: String, periodId: String, endDate: LocalDate, today: LocalDate): Boolean =
        changing(userId) { local ->
            val period = editablePeriod(userId, periodId)
            if (!PeriodMutationPolicy.canEnd(period)) return@changing false
            val open = period.dates()
            changeDates(period, Edit(open, open.copy(end = endDate)), today, local)
            true
        }

    private suspend fun changeDates(current: PeriodEntity, edit: Edit<PeriodDates>, today: LocalDate, local: Boolean) {
        val (startDate, endDate) = edit.appliedTo(current.dates())
        PeriodDatePolicy.requireValid(startDate, endDate, today)
        if (!PeriodMutationPolicy.datesChanged(current, startDate, endDate)) return
        val sameStart = periods.findByStartDate(current.userId, startDate.toString())
        if (sameStart != null && sameStart.id != current.id) throw DuplicatePeriodDateException()
        requireNoOverlap(current.userId, startDate, endDate, today, except = current.id)
        val changed = current.copy(startDate = startDate.toString(), endDate = endDate?.toString(), updatedAt = Instant.now().toString())
        if (local) {
            periods.upsertAll(listOf(changed.copy(version = current.version + 1, syncState = LOCAL)))
        } else {
            periods.upsertAll(listOf(changed.copy(syncState = PENDING)))
            outbox.save(EntryKind.PERIOD, current.id, current.version) { payloads.of(changed, it) }
        }
    }

    override suspend fun deletePeriod(userId: String, periodId: String) = changing(userId) { local ->
        val current = editablePeriod(userId, periodId)
        val now = Instant.now().toString()
        val deleted = current.copy(deletedAt = now, updatedAt = now)
        val state = when {
            local -> LOCAL
            outbox.delete(EntryKind.PERIOD, periodId, current.version) -> PENDING
            else -> SYNCED
        }
        periods.upsertAll(listOf(deleted.copy(version = if (local) current.version + 1 else current.version, syncState = state)))
    }

    override suspend fun logDay(userId: String, date: LocalDate, edit: Edit<DayEntry>, today: LocalDate) = changing(userId) { local ->
        if (date.isAfter(today)) throw DailyLogInFutureException()
        val now = Instant.now().toString()
        val existing = logs.findByDate(userId, date.toString())
        if (existing != null && SyncEditPolicy.isBlocked(existing.syncState)) throw DailyLogSyncConflictException()
        val current = existing
            ?: DailyLogEntity(id = UUID.randomUUID().toString(), userId = userId, localDate = date.toString(), createdAt = now, updatedAt = now)
        val log = current.with(edit.appliedTo(current.toEntry(gson)).sanitized(), gson).copy(updatedAt = now)
        if (local) {
            logs.upsertAll(listOf(log.copy(version = current.version + 1, syncState = LOCAL)))
        } else {
            logs.upsertAll(listOf(log.copy(syncState = PENDING)))
            outbox.save(EntryKind.DAILY_LOG, log.id, current.version) { payloads.of(log, it) }
        }
    }

    /** Checks the confirmed preview once more and adds all of its periods or none. Existing entries stay as they are. */
    suspend fun importPeriodRanges(draft: PeriodImportDraft, today: LocalDate = LocalDate.now()): Int = ProcessSyncGate.withEntries {
        val identity = draft.identity
        var inserted = 0
        val committed = credentialGate.commitIfCurrent(identity.generation) {
            inserted = commitPeriodImport(database, gson, draft, today = today) {
                if (!identity.matches(preferences.state.first(), credentialGate.snapshot())) throw PeriodFileException(PeriodFileProblem.ACCOUNT_CHANGED)
            }
            if (inserted > 0 && identity.mode == AppMode.SERVER) scheduleCommittedPeriodImport(syncScheduler::requestAfterMutation)
            true
        }
        if (!committed) throw PeriodFileException(PeriodFileProblem.ACCOUNT_CHANGED)
        inserted
    }

    private suspend fun withoutServer() = preferences.state.first().appMode == AppMode.LOCAL

    /** One change to the entries and to what has to be sent. Both are stored together or not at all. */
    private suspend fun <T> changing(userId: String, change: suspend (local: Boolean) -> T): T = ProcessSyncGate.withEntries {
        val state = preferences.state.first()
        val session = state.session
        if (session?.userId != userId || session.role != UserRole.TRACKER) throw SessionChangedException()
        val local = state.appMode == AppMode.LOCAL
        val result = database.withTransaction { change(local) }
        if (!local) syncScheduler.requestAfterMutation()
        result
    }

    private suspend fun editablePeriod(userId: String, periodId: String): PeriodEntity {
        val period = periods.findById(periodId) ?: throw PeriodNotFoundException()
        if (period.userId != userId || period.deletedAt != null) throw PeriodNotFoundException()
        if (SyncEditPolicy.isBlocked(period.syncState)) throw PeriodSyncConflictException()
        return period
    }

    private suspend fun requireNoOverlap(userId: String, start: LocalDate, end: LocalDate?, today: LocalDate, except: String? = null) {
        if (PeriodOverlapPolicy.hasOverlap(periods.activeForUser(userId), start, end, today, except)) throw OverlappingPeriodException()
    }

    private companion object {
        const val LOCAL = "LOCAL"
        const val PENDING = "PENDING"
        const val SYNCED = "SYNCED"
    }
}

/** The entries are safe on this device. If this fails, the next periodic sync sends them. */
internal fun scheduleCommittedPeriodImport(schedule: () -> Unit) {
    try {
        schedule()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // Saying that the import failed would be wrong.
    }
}

/** Everything of an import happens in one step, and only for the account that saw the preview. */
internal suspend fun commitPeriodImport(
    database: LunaraDatabase,
    gson: Gson,
    draft: PeriodImportDraft,
    now: () -> Instant = Instant::now,
    newId: () -> String = { UUID.randomUUID().toString() },
    today: LocalDate = LocalDate.now(),
    ensureIdentity: suspend () -> Unit,
): Int = database.withTransaction {
    ensureIdentity()
    val identity = draft.identity
    val current = PeriodExportFormat.ownedRanges(database.periodDao().activeForUser(identity.userId), identity)
    val plan = PeriodExportFormat.plan(draft.ranges, current, today)
    if (plan != draft.plan || plan.summary.conflictCount > 0) throw PeriodFileException(PeriodFileProblem.CHANGED)
    val outbox = Outbox(database, now, newId)
    val payloads = EntryPayloads(gson)
    val local = identity.mode == AppMode.LOCAL
    for (range in plan.additions) {
        ensureIdentity()
        val moment = now().toString()
        val period = PeriodEntity(
            id = newId(),
            userId = identity.userId,
            startDate = range.startDate,
            endDate = range.endDate,
            source = "IMPORT",
            createdAt = moment,
            updatedAt = moment,
            syncState = if (local) "LOCAL" else "PENDING",
        )
        database.periodDao().insert(period)
        if (!local) outbox.save(EntryKind.PERIOD, period.id, known = 0) { payloads.of(period, it) }
    }
    ensureIdentity()
    plan.additions.size
}

internal class SessionChangedException : IllegalStateException("Session changed while saving local data")
internal class PeriodNotFoundException : IllegalStateException("Period entry is unavailable")
internal class DuplicatePeriodDateException : IllegalArgumentException("A period already starts on this date")
internal class OverlappingPeriodException : IllegalArgumentException("Period ranges must not overlap")
internal class InvalidPeriodRangeException : IllegalArgumentException("The period end would precede its start")
internal class PeriodDateInFutureException : IllegalArgumentException("Period dates cannot be in the future")
internal class DailyLogInFutureException : IllegalArgumentException("A daily log cannot be in the future")
internal class PeriodSyncConflictException : IllegalStateException("Resolve the existing sync conflict first")
internal class DailyLogSyncConflictException : IllegalStateException("Resolve the existing sync conflict first")

internal object SyncEditPolicy {
    fun isBlocked(syncState: String): Boolean = syncState == "CONFLICT" || syncState == "RESOLVING"
}

internal object PeriodDatePolicy {
    fun requireValid(startDate: LocalDate, endDate: LocalDate?, today: LocalDate) {
        if (startDate.isAfter(today) || endDate?.isAfter(today) == true) {
            throw PeriodDateInFutureException()
        }
        if (endDate?.isBefore(startDate) == true) throw InvalidPeriodRangeException()
    }
}

internal object PeriodOverlapPolicy {
    /** Unconfirmed ends use five inclusive calendar days without changing persisted observations. */
    fun hasOverlap(
        periods: List<PeriodEntity>,
        startDate: LocalDate,
        endDate: LocalDate?,
        today: LocalDate,
        excludingId: String? = null,
    ): Boolean {
        val candidateEnd = PeriodEndPolicy.overlapEnd(startDate, endDate)
        return periods.asSequence()
            .filter { it.id != excludingId && it.deletedAt == null }
            .mapNotNull { period ->
                val existingStart = PeriodEndPolicy.parse(period.startDate)
                    ?: return@mapNotNull null
                val explicitEnd = if (period.endDate == null) null else PeriodEndPolicy.parse(period.endDate)
                    ?: return@mapNotNull null
                val existingEnd = PeriodEndPolicy.overlapEnd(existingStart, explicitEnd)
                existingStart to existingEnd
            }
            .any { (existingStart, existingEnd) ->
                !candidateEnd.isBefore(existingStart) && !existingEnd.isBefore(startDate)
            }
    }
}

private fun PeriodEntity.dates() = PeriodDates(LocalDate.parse(startDate), endDate?.let(LocalDate::parse))

internal object PeriodMutationPolicy {
    fun canEnd(current: PeriodEntity): Boolean = current.endDate == null

    fun datesChanged(current: PeriodEntity, startDate: LocalDate, endDate: LocalDate?): Boolean =
        current.startDate != startDate.toString() || current.endDate != endDate?.toString()
}

internal object ApiPayloadPolicy {
    const val MAX_MOOD_LENGTH = 64
    const val MAX_SYMPTOM_LENGTH = 80
    const val MAX_SYMPTOM_COUNT = 30
    const val MAX_NOTE_LENGTH = 4_000

    fun sanitizeMood(value: String?): String? = value
        ?.trim()
        ?.take(MAX_MOOD_LENGTH)
        ?.ifBlank { null }

    fun sanitizeNote(value: String?): String? = value
        ?.trim()
        ?.take(MAX_NOTE_LENGTH)
        ?.ifBlank { null }

    fun sanitizeSymptoms(values: List<String>): List<String> = values
        .map { it.trim().take(MAX_SYMPTOM_LENGTH) }
        .filter(String::isNotBlank)
        .distinct()
        .take(MAX_SYMPTOM_COUNT)
}
