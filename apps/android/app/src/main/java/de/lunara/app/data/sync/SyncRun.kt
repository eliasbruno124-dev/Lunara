package de.lunara.app.data.sync

import de.lunara.app.data.local.MutationEntity
import de.lunara.app.data.remote.dto.SyncResponseDto
import kotlinx.coroutines.CancellationException
import java.time.Instant

internal enum class SyncOutcome {
    DONE,

    /** Enough for one run. The rest follows in the next one, without a break. */
    MORE,

    /** Something still waits for its next attempt. */
    LATER,
}

/** What a sync run reads and changes on this device. */
internal interface SyncStore {
    /** Takes back changes that were on their way when an earlier run stopped. */
    suspend fun releaseInterrupted()

    /** The oldest change that may go now. The changes of one entry go one after the other. */
    suspend fun claimNext(): MutationEntity?

    suspend fun cursor(): String

    /** Takes over an answer. It confirms [sent] and tells what has changed elsewhere. */
    suspend fun accept(answer: SyncResponseDto, sent: MutationEntity?, askedAt: Instant)

    /** The server has something else than this change expects. Somebody has to decide between the two. */
    suspend fun refuse(change: MutationEntity, refusal: Refusal)

    suspend fun giveUp(change: MutationEntity, refusal: Refusal)

    suspend fun postpone(change: MutationEntity, reason: String)

    /** True if a change waits for its next attempt. */
    suspend fun hasPostponed(): Boolean
}

/**
 * One visit to the server. It sends the waiting changes one by one, and each answer brings the news.
 * A change that is not accepted steps aside, so that it does not hold up the ones behind it.
 */
internal class SyncRun(
    private val store: SyncStore,
    private val monitor: SyncMonitor,
    private val ask: suspend (cursor: String, change: MutationEntity?) -> SyncResponseDto,
) {
    private val refused = mutableListOf<Pair<MutationEntity, Refusal>>()

    /** False until an answer has brought the news, and again after a refusal, which may have to do with them. */
    private var upToDate = false

    /** An outage and an ended session end the run with an exception. What was sent stays sent. */
    suspend fun run(): SyncOutcome {
        store.releaseInterrupted()
        var sent = 0
        while (sent < MOST_CHANGES) {
            val change = store.claimNext() ?: break
            sent += 1
            try {
                exchange(change)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                settle(change, failure)
            }
            monitor.answered()
        }
        if (!upToDate) exchange(null)
        // Only now. The news may have settled it, for example if both devices recorded the same.
        refused.forEach { (change, refusal) -> store.refuse(change, refusal) }
        monitor.answered()
        return when {
            sent == MOST_CHANGES -> SyncOutcome.MORE
            store.hasPostponed() -> SyncOutcome.LATER
            else -> SyncOutcome.DONE
        }
    }

    private suspend fun settle(change: MutationEntity, failure: Exception) {
        val action = SessionRecoverySyncPolicy.failureAction(failure, change.attemptCount)
        when {
            // It is not about this change, and the next one would not get any further.
            action == RecoveryFailureAction.PAUSE_AUTHENTICATION || SessionRecoverySyncPolicy.isOutage(failure) -> throw failure
            SyncConflictPolicy.isRefusal(failure) -> {
                refused += change to Refusal.of(failure)
                upToDate = false
            }
            action == RecoveryFailureAction.FAIL -> store.giveUp(change, Refusal.of(failure))
            else -> store.postpone(change, failure.javaClass.simpleName.take(64))
        }
    }

    /** One question and its answer, which may have several pages. */
    private suspend fun exchange(change: MutationEntity?) {
        var cursor = store.cursor()
        var sent = change
        repeat(MOST_PAGES) {
            val askedAt = Instant.now()
            val answer = ask(cursor, sent)
            check(sent == null || answer.results.any { it.clientMutationId == sent?.clientMutationId }) {
                "The answer does not confirm the change"
            }
            store.accept(answer, sent, askedAt)
            upToDate = !answer.hasMore
            if (upToDate) return
            check(answer.cursor != cursor) { "The next page is the same one again" }
            cursor = answer.cursor
            sent = null
        }
        error("The answer does not come to an end")
    }

    companion object {
        /** Keeps a long queue from running into the time limit of a background job. */
        const val MOST_CHANGES = 100

        /** A page holds up to 500 changes. The limit is only there for a server that never stops. */
        const val MOST_PAGES = 100
    }
}
