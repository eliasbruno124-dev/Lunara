package de.lunara.app.data.sync

import de.lunara.app.data.repository.ApiException
import java.time.Instant
import java.time.format.DateTimeFormatterBuilder
import kotlin.math.min

object MutationQueuePolicy {
    const val MAX_ATTEMPTS = 8

    fun isTerminalAfterNextFailure(attemptCount: Int): Boolean =
        attemptCount + 1 >= MAX_ATTEMPTS

    fun nextDelayMillis(attempt: Int): Long {
        val bounded = attempt.coerceIn(0, MAX_ATTEMPTS)
        return min(LONGEST_DELAY_MS, 15_000L * (1L shl bounded))
    }

    const val LONGEST_DELAY_MS = 6L * 60L * 60L * 1_000L
}

internal object MutationTimestampPolicy {
    private val formatter = DateTimeFormatterBuilder().appendInstant(9).toFormatter()

    /** Always equally long, so that the database sorts the texts by time. */
    fun format(value: Instant): String = formatter.format(value)
}

internal object SyncConflictPolicy {
    /** The same change arrived twice at once. The first request is still being worked on. */
    fun isTransientReservation(status: Int, responseDetails: String?): Boolean =
        status == 409 && responseDetails?.contains("already being processed", ignoreCase = true) == true

    /**
     * The entry has been changed or deleted on the server meanwhile, or the account has become a partner's.
     * Sending the same again changes nothing.
     */
    fun isRefusal(failure: Throwable): Boolean = failure is ApiException && !failure.fromProxy &&
        (failure.status == 403 || failure.status == 404 || failure.status == 409 && !isTransientReservation(failure.status, failure.message))
}

internal object SyncAcknowledgementPolicy {
    /** What still waits here, or needs a decision, is not overwritten by what the server has. */
    fun protectsLocalState(syncState: String?): Boolean =
        syncState == "PENDING" || syncState == "CONFLICT"

    /**
     * An accepted change adds one to the version it was based on, and a new entry starts at one. The
     * answer may name a later version: if the first answer got lost, another device can have changed the
     * entry before the same change was sent again. Its version would hide what that device wrote.
     */
    fun completedVersion(operation: String, baseVersion: Long): Long {
        require(operation != "DELETE" || baseVersion > 0L) { "Nothing can be deleted that the server never had" }
        return baseVersion + 1L
    }

    fun shouldApplyRemoteUpsert(localVersion: Long?, incomingVersion: Long): Boolean =
        localVersion == null || incomingVersion > localVersion

    fun shouldApplyRemoteDelete(localVersion: Long?, incomingVersion: Long?): Boolean =
        localVersion == null || incomingVersion == null || incomingVersion >= localVersion
}

internal enum class SyncAuthenticationAction { SIGN_IN, RENEW, SYNC }

/** Nothing is sent without an access token. */
internal object SyncAuthenticationPolicy {
    fun decide(accessToken: String?, refreshToken: String?): SyncAuthenticationAction = when {
        !accessToken.isNullOrBlank() -> SyncAuthenticationAction.SYNC
        !refreshToken.isNullOrBlank() -> SyncAuthenticationAction.RENEW
        else -> SyncAuthenticationAction.SIGN_IN
    }
}
