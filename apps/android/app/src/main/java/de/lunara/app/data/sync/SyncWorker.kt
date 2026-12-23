package de.lunara.app.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.gson.Gson
import com.google.gson.JsonObject
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import de.lunara.app.core.model.UserRole
import de.lunara.app.data.local.LunaraDatabase
import de.lunara.app.data.local.MutationEntity
import de.lunara.app.data.preferences.AppPreferences
import de.lunara.app.data.remote.ApiClientFactory
import de.lunara.app.data.remote.LunaraApi
import de.lunara.app.data.remote.dto.SyncMutationDto
import de.lunara.app.data.remote.dto.SyncRequest
import de.lunara.app.data.remote.dto.SyncResponseDto
import de.lunara.app.data.repository.ApiException
import de.lunara.app.data.repository.ConnectionRepository
import de.lunara.app.data.repository.SessionBinding
import de.lunara.app.data.repository.SessionCredentialGate
import de.lunara.app.data.repository.SessionSecrets
import de.lunara.app.data.repository.endpoint
import de.lunara.app.data.repository.requireBody
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import retrofit2.Response
import java.time.Instant

/** Runs a [SyncRun] in the background and decides when the next one is due. */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val database: LunaraDatabase,
    private val preferences: AppPreferences,
    private val secrets: SessionSecrets,
    private val clients: ApiClientFactory,
    private val connection: ConnectionRepository,
    private val scheduler: SyncScheduler,
    private val gson: Gson,
    private val credentialGate: SessionCredentialGate,
    private val monitor: SyncMonitor,
) : CoroutineWorker(context, params) {
    private var sentToken: String? = null
    private var sentGeneration = NOTHING_SENT

    override suspend fun doWork(): Result = ProcessSyncGate.syncing {
        try {
            monitor.running { synchronize() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            monitor.failed(failure)
            when (SessionRecoverySyncPolicy.failureAction(failure, runAttemptCount)) {
                RecoveryFailureAction.PAUSE_AUTHENTICATION -> afterRejection(failure)
                RecoveryFailureAction.FAIL -> Result.failure()
                else -> Result.retry()
            }
        }
    }

    private suspend fun synchronize(): Result {
        val state = preferences.state.first()
        val owner = SessionBinding.of(state)?.takeIf { it.withServer } ?: return Result.success()
        val baseUrl = owner.baseUrl ?: return Result.success()
        if (state.reauthenticationRequired) return Result.success()
        when (SyncAuthenticationPolicy.decide(secrets.accessToken, secrets.refreshToken)) {
            SyncAuthenticationAction.SIGN_IN -> {
                connection.recordAuthenticationFailure(ApiException(401), baseUrl, owner.userId, secrets.accessToken)
                return Result.success()
            }
            SyncAuthenticationAction.RENEW -> if (!connection.renew(rejectedToken = null)) return retryUnlessSignedOut()
            SyncAuthenticationAction.SYNC -> Unit
        }
        val store = RoomSyncStore(database, gson, owner.userId)
        var asPartner = false
        val outcome = SyncRun(store, monitor) { cursor, change ->
            ask(baseUrl, cursor, change).also { asPartner = it.partnerDashboard != null }
        }.run()
        if (asPartner && owner.role == UserRole.TRACKER) connection.becomePartner(owner)
        preferences.setLastSync(Instant.now().toString())
        if (outcome == SyncOutcome.MORE) scheduler.requestContinuation()
        return if (outcome == SyncOutcome.LATER) Result.retry() else Result.success()
    }

    private suspend fun ask(baseUrl: String, cursor: String, change: MutationEntity?): SyncResponseDto {
        val url = endpoint(baseUrl, "api/v1/sync")
        if (change == null) {
            val news = authorized(baseUrl) { pullSync(url, cursor) }
            return SyncResponseDto(news.cursor, news.hasMore, changes = news.changes, partnerDashboard = news.partnerDashboard)
        }
        val payload = gson.fromJson(change.payloadJson, JsonObject::class.java)
        val mutation = SyncMutationDto(change.clientMutationId, change.entityType, change.operation, payload)
        return authorized(baseUrl) { sync(url, SyncRequest(cursor, listOf(mutation))) }
    }

    /** Remembers what was sent. Only that can be blamed if the server rejects it. */
    private suspend fun <T> authorized(baseUrl: String, request: suspend LunaraApi.() -> Response<T>): T {
        suspend fun attempt(): Response<T> {
            sentGeneration = credentialGate.snapshot()
            sentToken = secrets.accessToken
            return clients.create(baseUrl, secrets.gatewayCredentials, sentToken).request()
        }
        val response = attempt()
        return (if (response.code() == 401 && connection.renew(sentToken)) attempt() else response).requireBody()
    }

    /** The session has ended, or another request renewed it while this one was on its way. */
    private suspend fun afterRejection(failure: Exception): Result {
        val owner = SessionBinding.of(preferences.state.first())
        val ended = owner?.baseUrl != null &&
            connection.recordAuthenticationFailure(failure, owner.baseUrl, owner.userId, sentToken, sentGeneration)
        return if (ended) Result.success() else retryUnlessSignedOut()
    }

    private suspend fun retryUnlessSignedOut(): Result =
        if (preferences.state.first().reauthenticationRequired) Result.success() else Result.retry()

    private companion object {
        const val NOTHING_SENT = -1L
    }
}
