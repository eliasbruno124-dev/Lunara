package de.lunara.app.ui.onboarding

import com.google.gson.JsonParseException
import com.google.gson.stream.MalformedJsonException
import de.lunara.app.core.network.ServerAddressException
import de.lunara.app.data.remote.dto.MetaDto
import de.lunara.app.data.repository.ApiException
import java.io.IOException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

private val ApiException.isTemporary: Boolean get() = status >= 500 || status == 408

/** A gateway in front of Lunara answers with its own sign-in page or refuses. */
private val ApiException.comesFromGateway: Boolean get() = status in 300..399 || status == 401 || status == 403

/** Looking for a server under the address somebody entered. */
internal fun connectionProblem(failure: Throwable): OnboardingError = when (failure) {
    ServerAddressException.InvalidUrl -> OnboardingError.INVALID_URL
    ServerAddressException.HttpsRequired, ServerAddressException.CredentialsRequireHttps -> OnboardingError.HTTPS_REQUIRED
    ServerAddressException.IncompleteCredentials -> OnboardingError.INCOMPLETE_CREDENTIALS
    is UnknownHostException -> OnboardingError.DNS
    is SSLException -> OnboardingError.TLS
    // Something answers, but it does not speak Lunara.
    is JsonParseException, is MalformedJsonException -> OnboardingError.API
    is IOException -> OnboardingError.NOT_REACHABLE
    is ApiException -> when {
        failure.comesFromGateway -> OnboardingError.GATEWAY_AUTH
        failure.isTemporary -> OnboardingError.NOT_REACHABLE
        failure.status == 429 -> OnboardingError.TOO_MANY_ATTEMPTS
        else -> OnboardingError.API
    }
    else -> OnboardingError.GENERIC
}

/** Outages look the same everywhere, only refusals mean something different in every form. */
internal fun accountProblem(failure: Throwable, mode: AuthMode, meta: MetaDto?): OnboardingError {
    if (failure !is ApiException || failure.isTemporary || failure.status == 429) return connectionProblem(failure)
    val refusal = if (failure.fromProxy && mode != AuthMode.JOIN) null else when (mode) {
        AuthMode.LOGIN -> OnboardingError.INVALID_CREDENTIALS.takeIf { failure.status == 401 }
        AuthMode.SETUP -> when (failure.status) {
            401 -> OnboardingError.BOOTSTRAP_REJECTED
            409 -> OnboardingError.SETUP_COMPLETE
            else -> null
        }
        AuthMode.REGISTER -> when (failure.status) {
            403 -> OnboardingError.REGISTRATION_UNAVAILABLE
            409 -> OnboardingError.USERNAME_IN_USE
            else -> null
        }
        AuthMode.JOIN -> when (failure.status) {
            404 -> OnboardingError.INVITATION_INVALID
            409 -> if (failure.namesUsername) OnboardingError.USERNAME_IN_USE else OnboardingError.PARTNER_ALREADY_CONNECTED
            410 -> OnboardingError.INVITATION_UNAVAILABLE
            else -> gatewayJoinRecoveryError(mode, failure, authentikJoinPolicy(meta) != AuthentikJoinPolicy.NONE)
        }
    }
    return refusal ?: when {
        failure.status == 400 -> OnboardingError.INPUT_REJECTED
        failure.comesFromGateway -> OnboardingError.GATEWAY_AUTH
        else -> OnboardingError.GENERIC
    }
}

private val ApiException.namesUsername: Boolean get() = message?.contains("username", ignoreCase = true) == true

internal fun gatewayJoinRecoveryError(mode: AuthMode, failure: ApiException, gatewayOidcAvailable: Boolean): OnboardingError? =
    OnboardingError.GATEWAY_AUTH_JOIN.takeIf { mode == AuthMode.JOIN && gatewayOidcAvailable && failure.comesFromGateway }

/** The browser came back from the provider, but there is no session. */
internal fun providerProblem(failure: Throwable, mode: AuthMode, providerOwnsAccounts: Boolean): OnboardingError {
    if (failure !is ApiException) return OnboardingError.OIDC_FAILED
    if (failure.isTemporary || failure.status == 429) return connectionProblem(failure)
    if (providerOwnsAccounts && mode == AuthMode.JOIN) {
        when (failure.status) {
            404 -> return OnboardingError.INVITATION_INVALID
            409 -> return OnboardingError.PARTNER_ALREADY_CONNECTED
            410 -> return OnboardingError.INVITATION_UNAVAILABLE
        }
    }
    return when {
        providerOwnsAccounts && failure.status == 403 -> OnboardingError.REGISTRATION_UNAVAILABLE
        failure.status == 401 || failure.status == 404 -> OnboardingError.OIDC_NOT_LINKED
        else -> OnboardingError.OIDC_FAILED
    }
}

/** An account that already exists wanted to become a partner account. */
internal fun acceptanceProblem(failure: Throwable): OnboardingError = when ((failure as? ApiException)?.takeUnless { it.fromProxy }?.status) {
    404 -> OnboardingError.INVITATION_INVALID
    410 -> OnboardingError.INVITATION_UNAVAILABLE
    // The server does not say more on purpose: it would tell something about the other person.
    403, 409 -> OnboardingError.INVITATION_CONFLICT
    else -> connectionProblem(failure)
}

/** What a refused form keeps. Passwords have to be typed again. */
internal fun authenticationFailureState(state: OnboardingUiState, error: OnboardingError): OnboardingUiState {
    val refused = state.copy(isBusy = false, password = "", error = error)
    return when (error) {
        // The server knows better than what it said when the app connected.
        OnboardingError.SETUP_COMPLETE -> refused.copy(
            bootstrapToken = "",
            authMode = AuthMode.LOGIN,
            meta = state.meta?.copy(setupRequired = false),
        )
        OnboardingError.GATEWAY_AUTH_JOIN -> refused.copy(authentikGatewayReady = false)
        else -> refused
    }
}
