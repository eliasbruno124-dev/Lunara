package de.lunara.app.ui.onboarding

import de.lunara.app.data.remote.dto.MetaDto

/** The server lets people create accounts with their own password. */
internal fun registrationAvailable(state: OnboardingUiState): Boolean =
    state.meta?.let { !it.setupRequired && it.registrationEnabled } == true

/**
 * A current Authentik gateway owns the visible identity. Lunara must then not ask for a second
 * username, name or password. Missing or older metadata keeps the form with a password.
 */
internal fun usesPrimaryAuthentikIdentity(meta: MetaDto?): Boolean =
    meta?.oidc != null &&
        meta.gatewayMode == "authentik" &&
        meta.primaryAuthenticationMethod == "OIDC" &&
        meta.oidc.enrollment?.createIfMissingRequired == true &&
        meta.oidc.enrollment.localPasswordRequired == false

internal fun requiresLocalIdentityFields(state: OnboardingUiState): Boolean =
    !usesPrimaryAuthentikIdentity(state.meta) ||
        state.authMode !in setOf(AuthMode.LOGIN, AuthMode.JOIN)

/** Signing in never creates an account by itself. This is offered as a choice of its own. */
internal fun offersProviderRegistration(meta: MetaDto?): Boolean =
    usesPrimaryAuthentikIdentity(meta) && meta?.registrationEnabled == true && meta.oidc?.enrollment?.registration == true

/** How an invitation gets past a gateway with its own sign-in. */
internal enum class AuthentikJoinPolicy { NONE, LEGACY_OPTIONAL, REQUIRED }

internal fun authentikJoinPolicy(meta: MetaDto?): AuthentikJoinPolicy {
    if (meta?.oidc == null) return AuthentikJoinPolicy.NONE
    return when (meta.gatewayMode) {
        "authentik" -> AuthentikJoinPolicy.REQUIRED
        null -> AuthentikJoinPolicy.LEGACY_OPTIONAL
        else -> AuthentikJoinPolicy.NONE
    }
}
