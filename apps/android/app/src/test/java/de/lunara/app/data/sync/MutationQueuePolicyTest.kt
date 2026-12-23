package de.lunara.app.data.sync

import de.lunara.app.data.repository.ApiException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class MutationQueuePolicyTest {
    @Test
    fun `backoff grows and is capped`() {
        assertEquals(15_000L, MutationQueuePolicy.nextDelayMillis(0))
        assertTrue(MutationQueuePolicy.nextDelayMillis(3) > MutationQueuePolicy.nextDelayMillis(2))
        assertEquals(3_840_000L, MutationQueuePolicy.nextDelayMillis(20))
    }

    @Test
    fun `eighth failed mutation attempt becomes terminal`() {
        assertTrue(!MutationQueuePolicy.isTerminalAfterNextFailure(6))
        assertTrue(MutationQueuePolicy.isTerminalAfterNextFailure(7))
        assertTrue(MutationQueuePolicy.isTerminalAfterNextFailure(20))
    }

    @Test
    fun `sync authentication never permits an unauthenticated request`() {
        assertEquals(SyncAuthenticationAction.SIGN_IN, SyncAuthenticationPolicy.decide(null, null))
        assertEquals(SyncAuthenticationAction.SIGN_IN, SyncAuthenticationPolicy.decide(" ", ""))
        assertEquals(SyncAuthenticationAction.RENEW, SyncAuthenticationPolicy.decide(null, "refresh"))
        assertEquals(SyncAuthenticationAction.SYNC, SyncAuthenticationPolicy.decide("access", null))
    }

    @Test
    fun `only an in-progress idempotency reservation is a transient 409`() {
        assertTrue(
            SyncConflictPolicy.isTransientReservation(
                409,
                "{\"message\":\"This mutation is already being processed; retry shortly\"}",
            ),
        )
        assertFalse(SyncConflictPolicy.isTransientReservation(409, "Daily log changed on another device"))
        assertFalse(SyncConflictPolicy.isTransientReservation(500, "already being processed"))
    }

    @Test
    fun `sending again is pointless once Lunara has said no`() {
        assertFalse(SyncConflictPolicy.isRefusal(ApiException(409, "This mutation is already being processed")))
        assertTrue(SyncConflictPolicy.isRefusal(ApiException(409, "Daily log changed on another device")))
        assertTrue(SyncConflictPolicy.isRefusal(ApiException(404, "Period entry not found")))
        assertTrue(SyncConflictPolicy.isRefusal(ApiException(403, "This account does not have permission for this action")))
        assertFalse(SyncConflictPolicy.isRefusal(ApiException(403, "Access denied", fromProxy = true)))
        assertFalse(SyncConflictPolicy.isRefusal(ApiException(400)))
    }

    @Test
    fun `pending and conflicted rows stay protected until explicitly resolved`() {
        assertTrue(SyncAcknowledgementPolicy.protectsLocalState("PENDING"))
        assertTrue(SyncAcknowledgementPolicy.protectsLocalState("CONFLICT"))
        assertFalse(SyncAcknowledgementPolicy.protectsLocalState("SYNCED"))
        assertFalse(SyncAcknowledgementPolicy.protectsLocalState("RESOLVING"))
        assertFalse(SyncAcknowledgementPolicy.protectsLocalState(null))
    }

    @Test
    fun `an accepted change advances exactly one version`() {
        assertEquals(1L, SyncAcknowledgementPolicy.completedVersion("UPSERT", 0))
        assertEquals(8L, SyncAcknowledgementPolicy.completedVersion("UPSERT", 7))
        assertEquals(8L, SyncAcknowledgementPolicy.completedVersion("DELETE", 7))
        assertThrows(IllegalArgumentException::class.java) {
            SyncAcknowledgementPolicy.completedVersion("DELETE", 0)
        }
    }

    @Test
    fun `stale create echo cannot resurrect an acknowledged delete`() {
        assertFalse(SyncAcknowledgementPolicy.shouldApplyRemoteUpsert(localVersion = 2, incomingVersion = 1))
        assertFalse(SyncAcknowledgementPolicy.shouldApplyRemoteUpsert(localVersion = 2, incomingVersion = 2))
        assertTrue(SyncAcknowledgementPolicy.shouldApplyRemoteDelete(localVersion = 2, incomingVersion = 2))
    }
}
