package de.lunara.app.data.repository

import de.lunara.app.data.remote.ApiClientFactory
import de.lunara.app.data.remote.LunaraApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Calls the server for one account. An access token that ran out is renewed once. After a sign-out
 * the request does not start any more, and an answer that is still on its way is dropped.
 */
@Singleton
class SessionApi internal constructor(
    private val guard: SessionGuard,
    private val gate: SessionCredentialGate,
    private val accessToken: () -> String?,
    private val client: (baseUrl: String, accessToken: String?) -> LunaraApi,
    private val renew: suspend (rejectedToken: String?) -> Boolean,
    private val report: suspend (failure: Exception, baseUrl: String, userId: String, sentToken: String?, generation: Long) -> Unit,
) {
    @Inject
    constructor(
        guard: SessionGuard,
        gate: SessionCredentialGate,
        secrets: SessionSecrets,
        clients: ApiClientFactory,
        connection: ConnectionRepository,
    ) : this(
        guard = guard,
        gate = gate,
        accessToken = { secrets.accessToken },
        client = { baseUrl, token -> clients.create(baseUrl, secrets.gatewayCredentials, token) },
        renew = connection::renew,
        report = { failure, baseUrl, userId, token, generation ->
            connection.recordAuthenticationFailure(failure, baseUrl, userId, token, generation)
        },
    )

    suspend fun <T> call(owner: SessionBinding, path: String, request: suspend LunaraApi.(url: String) -> Response<T>): T =
        exchange(owner, path, request) { it.requireBody() }

    /** For requests that are answered without content. */
    suspend fun send(owner: SessionBinding, path: String, request: suspend LunaraApi.(url: String) -> Response<Unit>) =
        exchange(owner, path, request) { if (!it.isSuccessful) throw it.failure() }

    private suspend fun <T, R> exchange(
        owner: SessionBinding,
        path: String,
        request: suspend LunaraApi.(url: String) -> Response<T>,
        read: (Response<T>) -> R,
    ): R = withContext(Dispatchers.IO) {
        val baseUrl = owner.baseUrl.takeIf { owner.withServer } ?: throw ApiException(400, "server_not_configured")
        val url = endpoint(baseUrl, path)
        val generation = gate.snapshot()
        var sentToken: String? = null
        suspend fun attempt(): Response<T> {
            val api = guard.whileSignedIn(owner) {
                sentToken = accessToken()
                client(baseUrl, sentToken)
            }
            return api.request(url)
        }
        try {
            var response = attempt()
            if (response.code() == 401 && renew(sentToken)) response = attempt()
            val result = read(response)
            guard.whileSignedIn(owner) { result }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            report(failure, baseUrl, owner.userId, sentToken, generation)
            throw failure
        }
    }
}
