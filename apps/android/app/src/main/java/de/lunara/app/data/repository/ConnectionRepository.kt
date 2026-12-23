package de.lunara.app.data.repository

import android.content.Intent
import android.os.Build
import androidx.room.withTransaction
import de.lunara.app.core.model.AppSession
import de.lunara.app.core.model.UserRole
import de.lunara.app.core.network.ParsedServerAddress
import de.lunara.app.core.security.SecureCookieJar
import de.lunara.app.data.preferences.AppPreferences
import de.lunara.app.data.remote.ApiClientFactory
import de.lunara.app.data.remote.dto.AuthResponseDto
import de.lunara.app.data.remote.dto.AcceptInvitationRequest
import de.lunara.app.data.remote.dto.JoinRequest
import de.lunara.app.data.remote.dto.LoginRequest
import de.lunara.app.data.remote.dto.MetaDto
import de.lunara.app.data.remote.dto.OidcLinkRequest
import de.lunara.app.data.remote.dto.OidcLoginRequest
import de.lunara.app.data.remote.dto.OidcMetaDto
import de.lunara.app.data.remote.dto.OidcStatusDto
import de.lunara.app.data.remote.dto.RefreshRequest
import de.lunara.app.data.remote.dto.RegisterRequest
import de.lunara.app.data.remote.dto.SetupRequest
import de.lunara.app.data.sync.SyncScheduler
import de.lunara.app.data.sync.ProcessSyncGate
import de.lunara.app.data.sync.MutationTimestampPolicy
import de.lunara.app.data.sync.SessionRecoverySyncPolicy
import de.lunara.app.data.local.LunaraDatabase
import de.lunara.app.security.AuthentikAuthManager
import de.lunara.app.security.PendingAuthentikSession
import de.lunara.app.security.DurableSessionRenewal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.openid.appauth.AuthorizationException
import retrofit2.Response
import java.util.Locale
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AuthentikLoginResult {
    data class SignedIn(val session: AppSession) : AuthentikLoginResult
    /** The provider's account already tracks a cycle here. Only an explicit second action may change its role. */
    data class InvitationConfirmationRequired(val displayName: String) : AuthentikLoginResult
    /** Compatibility path for older gateways that cannot provision through OIDC yet. */
    data object LegacyGatewayPrepared : AuthentikLoginResult
}

/** How somebody whose session has ended can prove who they are. */
data class SignInWays(val provider: String?, val password: Boolean)

@Singleton
class ConnectionRepository @Inject constructor(
    private val preferences: AppPreferences,
    private val secrets: SessionSecrets,
    private val apiFactory: ApiClientFactory,
    private val cookieJar: SecureCookieJar,
    private val accountRepository: AccountRepository,
    private val syncScheduler: SyncScheduler,
    private val credentialGate: SessionCredentialGate,
    private val authentik: AuthentikAuthManager,
    private val database: LunaraDatabase,
) {
    private val refreshMutex = Mutex()
    private val sessionRenewal = DurableSessionRenewal(refreshMutex)
    private val metadataMutex = Mutex()
    private val metadata = mutableMapOf<String, MetaDto>()
    private data class RecoveryAttempt(val identity: RecoveryIdentity, val generation: Long)
    private val pendingRecovery = AtomicReference<RecoveryAttempt?>(null)

    private suspend fun publicMetadata(base: String): MetaDto = metadataMutex.withLock {
        val key = SessionRecoveryPolicy.normalizedBaseUrl(base) ?: throw ApiException(400, "server_not_configured")
        metadata[key] ?: apiFactory.create(base, secrets.gatewayCredentials, null, useStoredAuthentik = false)
            .meta(endpoint(base, "api/v1/meta")).requireBody().also { metadata[key] = it }
    }

    /** The server may have been updated or renamed since this device connected to it. */
    suspend fun updateServerDetails(owner: SessionBinding) {
        val base = owner.baseUrl.takeIf { owner.withServer } ?: return
        val meta = publicMetadata(base)
        preferences.updateServerDetails(base, meta.name, meta.version)
    }

    private suspend fun recoveryAttempt(): RecoveryAttempt {
        val generation = credentialGate.snapshot()
        val identity = SessionRecoveryPolicy.identity(preferences.state.first())
            ?: throw ApiException(401, "not_authenticated")
        return RecoveryAttempt(identity, generation)
    }

    suspend fun waysToSignInAgain(): SignInWays {
        val meta = publicMetadata(recoveryAttempt().identity.baseUrl)
        return SignInWays(
            provider = meta.oidc?.providerName,
            // Behind a gateway that signs people in itself, a password would not even reach Lunara.
            password = meta.oidc == null || meta.primaryAuthenticationMethod != "OIDC",
        )
    }

    /** Launching the browser saves only an in-memory proof of the existing vault's identity. */
    suspend fun reauthenticationIntent(): Intent {
        val attempt = recoveryAttempt()
        val oidc = publicMetadata(attempt.identity.baseUrl).oidc ?: throw ApiException(404, "oidc_disabled")
        val intent = authentik.authorizationIntent(oidc)
        requireCurrentRecovery(attempt)
        pendingRecovery.set(attempt)
        return intent
    }

    suspend fun reauthenticateWithAuthentik(result: Intent?): AppSession {
        val attempt = pendingRecovery.getAndSet(null)
            ?: throw CredentialGenerationChangedException()
        requireAnswer(result)
        requireCurrentRecovery(attempt)
        val pending = authentik.completeAuthorization(result)
        return recoverSession(attempt, pending) { base, api ->
            api.oidcLogin(
                endpoint(base, "api/v1/auth/oidc/login"),
                OidcLoginRequest(accessToken = pending.accessToken, deviceName = deviceName(), createIfMissing = false),
            ).requireBody()
        }
    }

    suspend fun reauthenticateWithPassword(username: String, password: String): AppSession =
        recoverSession(recoveryAttempt()) { base, api ->
            api.login(endpoint(base, "api/v1/auth/login"), LoginRequest(username.trim(), password, deviceName()))
                .requireBody()
        }

    private suspend fun requireCurrentRecovery(attempt: RecoveryAttempt) {
        currentCoroutineContext().ensureActive()
        if (!SessionRecoveryPolicy.canCommit(attempt.identity,
                SessionRecoveryPolicy.identity(preferences.state.first()), attempt.identity,
                attempt.generation, credentialGate.snapshot())) {
            throw CredentialGenerationChangedException()
        }
    }

    private suspend fun recoverSession(
        attempt: RecoveryAttempt,
        pendingAuthentik: PendingAuthentikSession? = null,
        call: suspend (String, de.lunara.app.data.remote.LunaraApi) -> AuthResponseDto,
    ): AppSession = ProcessSyncGate.serialized {
        // Same ordering as a worker and the local wiper. No WorkManager cancellation while
        // holding this gate: an active worker may need it to finish cancellation.
        refreshMutex.withLock {
            requireCurrentRecovery(attempt)
            val base = attempt.identity.baseUrl
            val auth = call(base, apiFactory.create(base, secrets.gatewayCredentials, null,
                outerBearerOverride = pendingAuthentik?.accessToken, useStoredAuthentik = false))
            val role = runCatching { UserRole.valueOf(auth.user.role) }.getOrNull()
                ?: throw ApiException(409, "recovery_identity_mismatch")
            if (auth.user.id != attempt.identity.userId || role != attempt.identity.role) {
                throw ApiException(409, "recovery_identity_mismatch")
            }
            require(auth.refreshToken.isNotBlank() && auth.accessToken.isNotBlank()) { "Authentication returned empty credentials" }
            currentCoroutineContext().ensureActive()
            val committed = credentialGate.commitIfCurrent(attempt.generation) {
                val current = preferences.state.first()
                if (!SessionRecoveryPolicy.canCommit(attempt.identity, SessionRecoveryPolicy.identity(current),
                        RecoveryIdentity(base, auth.user.id, role), attempt.generation, credentialGate.snapshot())) {
                    return@commitIfCurrent false
                }
                currentCoroutineContext().ensureActive()
                // Once the verified commit starts, finish its small durable writes even if
                // the activity closes. Neither cancelled nor rejected logins enter this block.
                withContext(NonCancellable) {
                    secrets.refreshToken = auth.refreshToken
                    secrets.accessToken = auth.accessToken
                    secrets.clearRefreshRequestId()
                    if (pendingAuthentik != null) {
                        authentik.commit(base, pendingAuthentik)
                        secrets.gatewayCredentials = null
                    } else {
                        // A successful explicit password login must not retain a rejected
                        // provider session that would block every subsequent request.
                        authentik.clear()
                    }
                    val now = MutationTimestampPolicy.format(Instant.now())
                    database.withTransaction {
                        val retryable = database.mutationDao().recoveryCandidates(SessionRecoverySyncPolicy.recoverableStates)
                        database.mutationDao().updateRecoveryRetries(retryable.map {
                            SessionRecoverySyncPolicy.afterRecovery(it, now)
                        })
                    }
                    preferences.setReauthenticationRequired(base, auth.user.id, role, false)
                    // Invalidate browser attempts and failures captured before this replacement.
                    credentialGate.invalidate()
                    syncScheduler.schedulePeriodic()
                    syncScheduler.requestImmediate()
                    syncScheduler.requestManual()
                }
                true
            }
            if (!committed) throw CredentialGenerationChangedException()
            preferences.state.first().session ?: throw CredentialGenerationChangedException()
        }
    }

    suspend fun recordAuthenticationFailure(
        failure: Throwable,
        expectedBaseUrl: String,
        expectedUserId: String,
        expectedAccessToken: String? = null,
        expectedGeneration: Long = credentialGate.snapshot(),
    ): Boolean {
        if (!SessionRecoverySyncPolicy.requiresReauthentication(failure)) return false
        return credentialGate.commitIfCurrent(expectedGeneration) {
            val current = preferences.state.first()
            val identity = SessionRecoveryPolicy.identity(current) ?: return@commitIfCurrent false
            if (identity.baseUrl != SessionRecoveryPolicy.normalizedBaseUrl(expectedBaseUrl) ||
                identity.userId != expectedUserId ||
                !SessionRecoverySyncPolicy.canMarkAuthenticationFailure(expectedAccessToken, secrets.accessToken,
                    expectedGeneration, credentialGate.snapshot())) {
                return@commitIfCurrent false
            }
            preferences.setReauthenticationRequired(identity.baseUrl, identity.userId, identity.role, true)
        }
    }

    suspend fun startLocalMode(): AppSession {
        check(preferences.state.first().session == null) { "An active account must be removed first" }
        // A connection test may already have stored gateway state. Entering local mode starts
        // from a cryptographically fresh, empty local vault and never carries server credentials.
        accountRepository.eraseLocalAccount()
        return preferences.activateLocalMode()
    }

    /** Checks that a server the app understands answers, and remembers it for the sign-in that follows. */
    suspend fun testAndSaveConnection(address: ParsedServerAddress): MetaDto {
        val requestGeneration = credentialGate.snapshot()
        val before = preferences.state.first()
        check(before.session == null) { "An active account must be removed first" }

        // Anonymous proxy redirects can leave a cookie even when URL and credentials
        // have not changed. Every explicit connection test starts clean so "try again" can never
        // reuse a rejected gateway session. The personal header credentials are still attached
        // to every request and are stored separately only after this test succeeds.
        cookieJar.clear()
        val api = apiFactory.create(address.baseUrl, address.gatewayCredentials, null)
        val answer = api.meta(endpoint(address.baseUrl, "api/v1/meta"))
        // Whoever gave it, at this point every answer says something about the address.
        if (!answer.isSuccessful) throw ApiException(answer.code())
        val meta = answer.requireBody()
        if (meta.apiVersion != SUPPORTED_API_VERSION || meta.name.isBlank()) {
            throw ApiException(426, "unsupported_api_version")
        }
        val switchingServer = before.baseUrl != null && before.baseUrl != address.baseUrl
        // Nobody is signed in, so only the gateway login and cookies of the previous server are at stake.
        if (switchingServer) accountRepository.eraseLocalAccount()
        val commitGeneration = if (switchingServer) credentialGate.snapshot() else requestGeneration
        val committed = credentialGate.commitIfCurrent(commitGeneration) {
            secrets.gatewayCredentials = address.gatewayCredentials
            preferences.saveConnection(address.baseUrl, meta.name, meta.version)
            true
        }
        if (!committed) throw CredentialGenerationChangedException()
        return meta
    }

    suspend fun login(username: String, password: String): AppSession = authenticate { base, api ->
        api.login(
            endpoint(base, "api/v1/auth/login"),
            LoginRequest(username.trim(), password, deviceName()),
        ).requireBody()
    }

    suspend fun setup(
        bootstrapToken: String,
        username: String,
        displayName: String,
        password: String,
        language: String,
    ): AppSession = authenticate { base, api ->
        api.setup(
            endpoint(base, "api/v1/setup"),
            SetupRequest(
                bootstrapToken = bootstrapToken.trim(),
                username = username.trim(),
                displayName = displayName.trim(),
                password = password,
                preferredLanguage = language.uppercase(Locale.ROOT),
                deviceName = deviceName(),
            ),
        ).requireBody()
    }

    suspend fun register(
        username: String,
        displayName: String,
        password: String,
        language: String,
    ): AppSession = authenticate { base, api ->
        api.registerTracker(
            endpoint(base, "api/v1/auth/register"),
            RegisterRequest(
                username = username.trim(),
                displayName = displayName.trim(),
                password = password,
                preferredLanguage = language.uppercase(Locale.ROOT),
                deviceName = deviceName(),
            ),
        ).requireBody()
    }

    suspend fun join(
        invitationCode: String,
        username: String,
        displayName: String,
        password: String,
        language: String,
    ): AppSession = authenticate { base, api ->
        api.join(
            endpoint(base, "api/v1/household/join"),
            JoinRequest(
                invitationCode = invitationCode.trim().uppercase(Locale.ROOT),
                username = username.trim(),
                displayName = displayName.trim(),
                password = password,
                preferredLanguage = language.uppercase(Locale.ROOT),
                deviceName = deviceName(),
            ),
        ).requireBody()
    }

    suspend fun authentikAuthorizationIntent(meta: OidcMetaDto): Intent {
        preferences.state.first().baseUrl ?: throw ApiException(400, "server_not_configured")
        return authentik.authorizationIntent(meta)
    }

    fun rememberPendingInvitation(invitationCode: String) {
        secrets.pendingInvitationCode = invitationCode.trim().uppercase(Locale.ROOT)
    }

    fun pendingInvitationCode(): String? = secrets.pendingInvitationCode

    fun clearPendingInvitation() {
        secrets.pendingInvitationCode = null
    }

    suspend fun hasAuthentikGatewaySession(): Boolean {
        val base = preferences.state.first().baseUrl ?: return false
        val accessToken = authentik.freshAccessTokenFor(base) ?: return false
        return gatewayBearerAccepted(base, accessToken)
    }

    /** For an account that is already signed in and adds the provider. */
    suspend fun authentikLinkIntent(): Intent {
        val base = preferences.state.first().baseUrl ?: throw ApiException(400, "server_not_configured")
        val oidc = publicMetadata(base).oidc ?: throw ApiException(404, "oidc_disabled")
        return authentik.authorizationIntent(oidc)
    }

    suspend fun authentikLogin(
        result: Intent?,
        invitationCode: String? = null,
        preferredLanguage: String? = null,
        createIfMissing: Boolean? = null,
        allowLegacyGatewayPreparation: Boolean = true,
    ): AuthentikLoginResult {
        requireAnswer(result)
        val pending = authentik.completeAuthorization(result)
        val generation = credentialGate.snapshot()
        val base = preferences.state.first().baseUrl ?: throw ApiException(400, "server_not_configured")
        try {
            // An account that tracks a cycle becomes a partner's only after another yes. Until then nobody is signed in.
            fun signsIn(role: UserRole) = invitationCode == null || createIfMissing == true || role == UserRole.PARTNER
            val session = authenticate(
                    outerBearerOverride = pending.accessToken,
                    onCommitted = {
                        authentik.commit(base, pending)
                        // A personal OIDC session supersedes the legacy shared gateway credential.
                        secrets.gatewayCredentials = null
                    },
                    signsIn = ::signsIn,
                ) { requestBase, api ->
                    api.oidcLogin(
                        endpoint(requestBase, "api/v1/auth/oidc/login"),
                        OidcLoginRequest(
                            accessToken = pending.accessToken,
                            deviceName = deviceName(),
                            invitationCode = invitationCode
                                ?.trim()
                                ?.uppercase(Locale.ROOT)
                                ?.takeIf(String::isNotBlank),
                            preferredLanguage = preferredLanguage
                                ?.trim()
                                ?.uppercase(Locale.ROOT)
                                ?.takeIf(String::isNotBlank),
                            createIfMissing = createIfMissing,
                        ),
                    ).requireBody()
                }
            if (!signsIn(session.role)) return AuthentikLoginResult.InvitationConfirmationRequired(session.displayName)
            if (invitationCode != null) secrets.pendingInvitationCode = null
            return AuthentikLoginResult.SignedIn(session)
        } catch (error: ApiException) {
            if (
                allowLegacyGatewayPreparation &&
                error.status == 401 &&
                gatewayBearerAccepted(base, pending.accessToken)
            ) {
                // The proxy already accepted this personal Authentik token, but the
                // older inner API cannot provision it yet. Retain only the outer
                // session for the legacy password-based invitation path. A current
                // Authentik-primary server never enables this branch: its OIDC token
                // and optional invitation are accepted or rejected as one operation.
                val committed = credentialGate.commitIfCurrent(generation) {
                    val current = preferences.state.first()
                    if (current.baseUrl != base || current.session != null) {
                        return@commitIfCurrent false
                    }
                    authentik.commit(base, pending)
                    secrets.gatewayCredentials = null
                    true
                }
                if (!committed) throw CredentialGenerationChangedException()
                return AuthentikLoginResult.LegacyGatewayPrepared
            }
            throw error
        }
    }

    private suspend fun gatewayBearerAccepted(base: String, accessToken: String): Boolean =
        runCatching {
            val api = apiFactory.create(base, null, null, accessToken)
            val health = api.health(endpoint(base, "health"))
            if (!health.isSuccessful) return@runCatching false
            val meta = api.meta(endpoint(base, "api/v1/meta"))
            if (!meta.isSuccessful) return@runCatching false
            gatewayProbeAccepted(
                statusCode = health.code(),
                healthStatus = health.body()?.status,
                gatewayMode = meta.body()?.gatewayMode,
            )
        }.getOrDefault(false)

    /**
     * Redeems an invitation only after the UI has shown its explicit confirmation. The new role ends the
     * screen that asked for it, so this must not stop half way when that screen goes away.
     */
    suspend fun acceptInvitation(invitationCode: String) = withContext(NonCancellable) {
        // An ordinary sync goes on if it is clear already that nothing will come of it.
        requireNothingUnsent()
        // Workers must be cancelled before acquiring the process gate because an active worker
        // may already be waiting to finish while it holds that same gate.
        syncScheduler.cancelAllAndWait()
        apiFactory.cancelAll()
        try {
            // From here until the new role is stored nobody writes an entry that would have no owner any more.
            ProcessSyncGate.serialized {
                requireNothingUnsent()
                val generation = credentialGate.snapshot()
                val base = preferences.state.first().baseUrl ?: throw ApiException(400, "server_not_configured")
                // Asked first. Once the invitation is redeemed, nothing may depend on a second answer.
                val account = withRenewal { token ->
                    apiFactory.create(base, secrets.gatewayCredentials, token).me(endpoint(base, "api/v1/me"))
                }.requireBody()
                val answer = withRenewal { token ->
                    apiFactory.create(base, secrets.gatewayCredentials, token).acceptInvitation(
                        endpoint(base, "api/v1/household/invitations/accept"),
                        AcceptInvitationRequest(invitationCode.trim().uppercase(Locale.ROOT)),
                    )
                }
                if (!answer.isSuccessful) throw answer.failure()
                val committed = credentialGate.commitIfCurrent(generation) {
                    val current = preferences.state.first()
                    if (current.baseUrl != base || current.session?.let { it.userId != account.id } == true) return@commitIfCurrent false
                    saveAsPartner(account.id, account.username, account.displayName)
                    true
                }
                if (!committed) throw CredentialGenerationChangedException()
                secrets.pendingInvitationCode = null
            }
        } finally {
            // If only the answer got lost, the next sync finds out.
            syncScheduler.schedulePeriodic()
            syncScheduler.requestImmediate()
        }
    }

    /** Entries that are only on this device could not be sent by a partner any more. */
    private suspend fun requireNothingUnsent() {
        if (hasUnsentEntries()) throw ApiException(409, "pending_local_data")
    }

    private suspend fun hasUnsentEntries() = database.mutationDao().observeCount().first() > 0

    /**
     * The server answers [owner] like a partner: the account has accepted an invitation on another device.
     * Entries that still wait here come first. Somebody has to decide what becomes of them.
     */
    suspend fun becomePartner(owner: SessionBinding) = ProcessSyncGate.withEntries {
        credentialGate.exclusive {
            val current = preferences.state.first()
            val account = current.session
            if (account != null && SessionBinding.of(current) == owner && !hasUnsentEntries()) {
                saveAsPartner(account.userId, account.username, account.displayName)
            }
        }
    }

    /** What the tracking account left on this device must not mix with what the partner sees. */
    private suspend fun saveAsPartner(userId: String, username: String, displayName: String) {
        withContext(Dispatchers.IO) { database.clearAllTables() }
        preferences.clearLastSync()
        preferences.saveSession(userId, username, displayName, UserRole.PARTNER)
    }

    private suspend fun <T> withRenewal(request: suspend (accessToken: String) -> Response<T>): Response<T> {
        suspend fun attempt(): Pair<String, Response<T>> {
            val accessToken = secrets.accessToken ?: throw ApiException(401, "not_authenticated")
            return accessToken to request(accessToken)
        }
        val (rejectedToken, response) = attempt()
        return if (response.code() == 401 && renew(rejectedToken)) attempt().second else response
    }

    suspend fun linkAuthentik(result: Intent?, currentPassword: String): OidcStatusDto {
        requireAnswer(result)
        val pending = authentik.completeAuthorization(result)
        val generation = credentialGate.snapshot()
        val state = preferences.state.first()
        val base = state.baseUrl ?: throw ApiException(400, "server_not_configured")
        val status = withRenewal { accessToken ->
            apiFactory.create(base, secrets.gatewayCredentials, accessToken, outerBearerOverride = pending.accessToken)
                .linkOidc(endpoint(base, "api/v1/auth/oidc/link"), OidcLinkRequest(pending.accessToken, currentPassword))
        }.requireBody()
        val committed = credentialGate.commitIfCurrent(generation) {
            val current = preferences.state.first()
            if (current.baseUrl != base || current.session?.userId != state.session?.userId) {
                return@commitIfCurrent false
            }
            authentik.commit(base, pending)
            secrets.gatewayCredentials = null
            true
        }
        if (!committed) throw CredentialGenerationChangedException()
        return status
    }

    /**
     * Exchanges the refresh token for new credentials. Requests that were rejected together wait for
     * each other, and only the first one renews: every exchange uses up the old token.
     */
    suspend fun renew(rejectedToken: String?): Boolean = sessionRenewal.run {
        val generation = credentialGate.snapshot()
        val state = preferences.state.first()
        if (state.reauthenticationRequired) return@run false
        val base = state.baseUrl ?: return@run false
        val session = state.session ?: return@run false
        val originalAccess = secrets.accessToken
        if (rejectedToken != null && !originalAccess.isNullOrBlank() && originalAccess != rejectedToken) return@run true
        val refresh = secrets.refreshToken
        if (refresh.isNullOrBlank()) {
            recordAuthenticationFailure(ApiException(401), base, session.userId, originalAccess, generation)
            return@run false
        }
        val auth = try {
            val supportsReplay = publicMetadata(base).refreshIdempotencySupported
            val hasAuthentikSession = authentik.isConfiguredFor(base)
            val oidcAccessToken = if (hasAuthentikSession) authentik.freshAccessTokenFor(base) else null
            if (hasAuthentikSession && oidcAccessToken == null) return@run false
            var requestId: String? = null
            val requestStillCurrent = credentialGate.commitIfCurrent(generation) {
                if (SessionRecoveryPolicy.identity(preferences.state.first()) != SessionRecoveryPolicy.identity(state) ||
                    secrets.refreshToken != refresh) return@commitIfCurrent false
                if (supportsReplay) requestId = secrets.refreshRequestIdFor(refresh)
                true
            }
            if (!requestStillCurrent) return@run false
            apiFactory.create(base, secrets.gatewayCredentials, null).refresh(
                endpoint(base, "api/v1/auth/refresh"),
                RefreshRequest(refresh, oidcAccessToken, requestId),
            ).requireBody()
        } catch (failure: Throwable) {
            if (SessionRecoverySyncPolicy.requiresReauthentication(failure)) {
                recordAuthenticationFailure(failure, base, session.userId, originalAccess, generation)
                return@run false
            }
            // Transport uncertainty must keep the same persisted request UUID for replay.
            throw failure
        }
        if (auth.user.id != session.userId || auth.user.role != session.role.name ||
            auth.accessToken.isBlank() || auth.refreshToken.isBlank()) {
            recordAuthenticationFailure(ApiException(401), base, session.userId, originalAccess, generation)
            return@run false
        }
        // Refresh rotation is committed as one serialized operation. Other repositories cannot
        // race the same refresh token and accidentally overwrite the newer rotated credential.
        // Persist the rotated refresh credential first: after an interruption it can still mint
        // a fresh access token, whereas a new access token plus the invalidated old refresh token
        // would eventually strand the session.
        credentialGate.commitIfCurrent(generation) {
            val current = preferences.state.first()
            if (
                current.baseUrl != base ||
                SessionRecoveryPolicy.identity(current) != SessionRecoveryPolicy.identity(state) ||
                secrets.refreshToken != refresh
            ) {
                return@commitIfCurrent false
            }
            secrets.refreshToken = auth.refreshToken
            secrets.accessToken = auth.accessToken
            secrets.clearRefreshRequestId()
            true
        }
    }

    private suspend fun authenticate(
        outerBearerOverride: String? = null,
        onCommitted: (String) -> Unit = {},
        signsIn: (UserRole) -> Boolean = { true },
        call: suspend (baseUrl: String, api: de.lunara.app.data.remote.LunaraApi) -> AuthResponseDto,
    ): AppSession {
        val generation = credentialGate.snapshot()
        val state = preferences.state.first()
        val base = state.baseUrl ?: throw ApiException(400, "server_not_configured")
        val api = apiFactory.create(base, secrets.gatewayCredentials, null, outerBearerOverride)
        val auth = call(base, api)
        val rawRole = auth.user.role
        val role = runCatching { UserRole.valueOf(rawRole) }.getOrElse {
            throw ApiException(403, "unsupported_role")
        }
        val committed = credentialGate.commitIfCurrent(generation) {
            val current = preferences.state.first()
            if (current.baseUrl != base || current.session != null) {
                return@commitIfCurrent false
            }
            secrets.refreshToken = auth.refreshToken
            secrets.accessToken = auth.accessToken
            secrets.clearRefreshRequestId()
            onCommitted(base)
            if (signsIn(role)) {
                preferences.saveSession(auth.user.id, auth.user.username, auth.user.displayName, role)
                preferences.setReauthenticationRequired(base, auth.user.id, role, false)
            }
            true
        }
        if (!committed) throw CredentialGenerationChangedException()
        if (signsIn(role)) {
            syncScheduler.schedulePeriodic()
            syncScheduler.requestImmediate()
        }
        return AppSession(
            auth.user.id,
            auth.user.displayName,
            role,
            state.serverName ?: "Lunara",
            state.serverVersion.orEmpty(),
            auth.user.username,
        )
    }

    /** Somebody who closes the browser has changed their mind. Nothing went wrong. */
    private fun requireAnswer(result: Intent?) {
        val cancelled = AuthorizationException.GeneralErrors.USER_CANCELED_AUTH_FLOW
        val failure = result?.let(AuthorizationException::fromIntent)
        if (result == null || (failure?.type == cancelled.type && failure.code == cancelled.code)) throw SignInCancelledException()
    }

    private fun deviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(80)

    companion object { const val SUPPORTED_API_VERSION = "v1" }
}
