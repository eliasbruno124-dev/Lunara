package de.lunara.app.ui.onboarding

import de.lunara.app.core.network.InvitationLink
import de.lunara.app.security.isValidExistingPassword
import de.lunara.app.security.isValidNewAccountPassword

private val usernamePattern = Regex("^[\\p{L}\\p{N}][\\p{L}\\p{N}._-]*$")

/** The limits are the server's own, so a form that passes here is not refused for its spelling. */
internal fun validateOnboardingForm(state: OnboardingUiState): OnboardingError? {
    if (state.authMode == AuthMode.JOIN && InvitationLink.codeFor(state.serverUrl, state.invitationCode) == null) {
        return OnboardingError.INVITATION_CODE
    }
    if (!requiresLocalIdentityFields(state)) return null
    if (state.authMode == AuthMode.SETUP && normalizeBootstrapToken(state.bootstrapToken).length !in 20..256) {
        return OnboardingError.BOOTSTRAP_TOKEN
    }
    if (state.authMode == AuthMode.REGISTER && !registrationAvailable(state)) return OnboardingError.REGISTRATION_UNAVAILABLE

    val newAccount = state.authMode != AuthMode.LOGIN
    val username = state.username.trim()
    return when {
        newAccount && state.displayName.trim().length !in 1..120 -> OnboardingError.DISPLAY_NAME
        username.length !in 3..64 || !usernamePattern.matches(username) -> OnboardingError.USERNAME
        newAccount && !isValidNewAccountPassword(state.password) -> OnboardingError.PASSWORD
        !newAccount && !isValidExistingPassword(state.password) -> OnboardingError.PASSWORD_REQUIRED
        else -> null
    }
}

internal fun normalizeBootstrapToken(value: String): String = value.trim()

/**
 * Android can recreate the activity while the browser is open. The encrypted invitation proof then
 * decides over what the form still knows, so that the callback continues the invitation and never
 * falls through to an ordinary sign-in.
 */
internal fun invitationAfterBrowser(state: OnboardingUiState, pendingInvitationCode: String?): String? {
    InvitationLink.codeFor(state.serverUrl, pendingInvitationCode)?.let { return it }
    if (!usesPrimaryAuthentikIdentity(state.meta) || state.authMode != AuthMode.JOIN) return null
    return InvitationLink.codeFor(state.serverUrl, state.invitationCode)
}
