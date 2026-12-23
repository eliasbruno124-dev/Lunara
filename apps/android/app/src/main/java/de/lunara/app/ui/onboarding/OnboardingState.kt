package de.lunara.app.ui.onboarding

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import de.lunara.app.R
import de.lunara.app.core.locale.AppLanguage
import de.lunara.app.data.remote.dto.MetaDto

enum class OnboardingStage { WELCOME, LOCAL, SERVER, ACCOUNT }

enum class AuthMode { LOGIN, SETUP, REGISTER, JOIN }

enum class OnboardingField { SERVER, NAME, USERNAME, PASSWORD, SETUP_CODE, INVITATION_CODE }

/** What went wrong. A problem with a field is shown below that field. */
enum class OnboardingError(@param:StringRes val text: Int, val field: OnboardingField? = null) {
    INVALID_URL(R.string.server_invalid, OnboardingField.SERVER),
    HTTPS_REQUIRED(R.string.server_needs_https, OnboardingField.SERVER),
    INCOMPLETE_CREDENTIALS(R.string.server_login_incomplete, OnboardingField.SERVER),
    DNS(R.string.server_unknown, OnboardingField.SERVER),
    TLS(R.string.server_bad_certificate, OnboardingField.SERVER),
    GATEWAY_AUTH(R.string.server_refused, OnboardingField.SERVER),
    API(R.string.server_not_lunara, OnboardingField.SERVER),
    NOT_REACHABLE(R.string.server_not_reachable),
    QR_CREDENTIALS(R.string.scan_with_password),
    QR_UNKNOWN(R.string.scan_unknown),
    QR_CAMERA(R.string.camera_blocked),
    DISPLAY_NAME(R.string.name_missing, OnboardingField.NAME),
    USERNAME(R.string.username_invalid, OnboardingField.USERNAME),
    USERNAME_IN_USE(R.string.username_taken, OnboardingField.USERNAME),
    PASSWORD_REQUIRED(R.string.password_missing, OnboardingField.PASSWORD),
    PASSWORD(R.string.password_help, OnboardingField.PASSWORD),
    BOOTSTRAP_TOKEN(R.string.setup_code_incomplete, OnboardingField.SETUP_CODE),
    BOOTSTRAP_REJECTED(R.string.setup_wrong_code, OnboardingField.SETUP_CODE),
    INVITATION_CODE(R.string.invitation_invalid, OnboardingField.INVITATION_CODE),
    INVITATION_INVALID(R.string.invitation_unknown, OnboardingField.INVITATION_CODE),
    INVITATION_UNAVAILABLE(R.string.invitation_used, OnboardingField.INVITATION_CODE),
    INVITATION_CONFLICT(R.string.invitation_conflict),
    PARTNER_ALREADY_CONNECTED(R.string.invitation_taken),
    SETUP_COMPLETE(R.string.setup_already_done),
    INVALID_CREDENTIALS(R.string.sign_in_failed),
    TOO_MANY_ATTEMPTS(R.string.too_many_attempts),
    INPUT_REJECTED(R.string.check_input),
    REGISTRATION_UNAVAILABLE(R.string.registration_closed),
    OIDC_FAILED(R.string.provider_sign_in_failed),
    OIDC_NOT_LINKED(R.string.provider_without_account),
    GATEWAY_AUTH_JOIN(R.string.provider_gate_closed),
    GENERIC(R.string.something_failed),
}

@Immutable
data class OnboardingUiState(
    val stage: OnboardingStage = OnboardingStage.WELCOME,
    /** What the screens are shown in. New accounts start with it. */
    val language: String = AppLanguage.DEFAULT,
    /** Came with an invitation, so the partner account is what they are here for. */
    val invited: Boolean = false,
    /** Blank on purpose: a build of the app must never point to somebody's server. */
    val serverUrl: String = "",
    val allowInsecureHttp: Boolean = false,
    val isBusy: Boolean = false,
    val meta: MetaDto? = null,
    val authMode: AuthMode = AuthMode.LOGIN,
    val username: String = "",
    val password: String = "",
    val displayName: String = "",
    val bootstrapToken: String = "",
    val invitationCode: String = "",
    /** Signed in at the provider as this person. Their account changes its role only after they agreed. */
    val confirmInvitationAs: String? = null,
    /** An old server's gateway has let this device through, the Lunara account is still missing. */
    val authentikGatewayReady: Boolean = false,
    val error: OnboardingError? = null,
) {
    fun problemWith(field: OnboardingField): OnboardingError? = error?.takeIf { it.field == field }

    /** Problems that no field on the page explains. */
    val generalProblem: OnboardingError? get() = error?.takeIf { it.field == null }
}

interface OnboardingActions {
    fun chooseLocal()
    fun chooseServer(invited: Boolean)
    fun back()

    fun startLocally()

    fun enterServer(address: String)
    fun allowHttp(allow: Boolean)
    fun connect()

    fun switchTo(mode: AuthMode)
    fun enterName(name: String)
    fun enterUsername(username: String)
    fun enterPassword(password: String)
    fun enterSetupCode(code: String)
    fun enterInvitationCode(code: String)
    fun submit()

    /** Leaves for the sign-in page of the provider, for example Authentik. */
    fun useProvider(newAccount: Boolean)
}
