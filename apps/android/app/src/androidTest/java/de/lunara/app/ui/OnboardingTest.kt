package de.lunara.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import de.lunara.app.R
import de.lunara.app.data.remote.dto.MetaDto
import de.lunara.app.data.remote.dto.OidcEnrollmentDto
import de.lunara.app.data.remote.dto.OidcMetaDto
import de.lunara.app.ui.onboarding.AuthMode
import de.lunara.app.ui.onboarding.OnboardingActions
import de.lunara.app.ui.onboarding.OnboardingError
import de.lunara.app.ui.onboarding.OnboardingPlatform
import de.lunara.app.ui.onboarding.OnboardingScreen
import de.lunara.app.ui.onboarding.OnboardingStage
import de.lunara.app.ui.onboarding.OnboardingUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class OnboardingTest : ScreenTest() {
    private val calls = mutableListOf<String>()
    private val server = MetaDto("Lunara", "1.7.0", "v1", setupRequired = false, registrationEnabled = false, serverTime = "2026-12-22T10:00:00Z")
    private val provider = OidcMetaDto("Authentik", "https://auth.example/", enrollment = OidcEnrollmentDto(true, true, false, true))
    private val providerOnly = server.copy(
        gatewayMode = "authentik", authenticationMethods = listOf("PASSWORD", "OIDC"), primaryAuthenticationMethod = "OIDC", oidc = provider,
    )
    private var state by mutableStateOf(OnboardingUiState())

    /** Fields only keep what somebody typed if it comes back to them. */
    private val actions = object : OnboardingActions by recorder<OnboardingActions>(calls) {
        override fun enterServer(address: String) { state = state.copy(serverUrl = address) }
        override fun enterUsername(username: String) { state = state.copy(username = username) }
        override fun enterPassword(password: String) { state = state.copy(password = password) }
        override fun enterInvitationCode(code: String) { state = state.copy(invitationCode = code) }
    }

    private fun screen(state: OnboardingUiState = this.state) {
        this.state = state
        show {
            OnboardingScreen(this.state, actions, OnboardingPlatform(useLanguage = { calls += "language $it" }, scan = { calls += "scan" }))
        }
    }

    private fun account(mode: AuthMode, meta: MetaDto = server) =
        OnboardingUiState(OnboardingStage.ACCOUNT, serverUrl = "https://lunara.example/", meta = meta, authMode = mode)

    private fun tap(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()

    @Test
    fun everyoneStartsWhereTheyBelong() {
        screen()
        tap("local-mode-start")
        tap("server-start")
        tap("invitation-start")
        compose.onNodeWithText("Deutsch").performScrollTo().performClick()
        assertEquals(listOf("chooseLocal()", "chooseServer(false)", "chooseServer(true)", "language de"), calls)
    }

    @Test
    fun startingHereSaysWhatThatMeans() {
        screen(OnboardingUiState(OnboardingStage.LOCAL))
        compose.onNodeWithText(text(R.string.local_loss)).performScrollTo().assertIsDisplayed()
        tap("local-mode-confirm")
        assertEquals(listOf("startLocally()"), calls)
    }

    @Test
    fun noServerIsSuggested() {
        screen(OnboardingUiState(OnboardingStage.SERVER))
        compose.onNodeWithTag("server-connect").assertIsNotEnabled()
        compose.onNodeWithTag("server-address").performTextInput("lunara.example")
        compose.onNodeWithTag("server-address").performImeAction()
        tap("server-connect")
        assertEquals(listOf("connect()", "connect()"), calls)
        assertEquals("lunara.example", state.serverUrl)

        compose.runOnIdle { state = state.copy(error = OnboardingError.DNS) }
        compose.onNodeWithText(text(R.string.server_unknown)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aPasswordInTheAddressStaysHidden() {
        screen(OnboardingUiState(OnboardingStage.SERVER, serverUrl = "https://alex:secret@lunara.example"))
        compose.onNodeWithTag("server-address").assertTextContains("https://alex:••••••@lunara.example")
    }

    @Test
    fun anInvitationIsScannedOrPasted() {
        screen(OnboardingUiState(OnboardingStage.SERVER, invited = true))
        compose.onNodeWithText(text(R.string.scan_code)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.invitation_link)).performScrollTo().assertIsDisplayed()
        assertEquals(listOf("scan"), calls)
    }

    @Test
    fun aPasswordOnlyGoesToTheServerOnTheScreen() {
        screen(account(AuthMode.LOGIN))
        compose.onNodeWithText("lunara.example").assertIsDisplayed()
        compose.onNode(hasSetTextAction() and hasText(text(R.string.username))).performScrollTo().performTextInput("alex")
        compose.onNode(hasSetTextAction() and hasText(text(R.string.password))).performScrollTo().performTextInput("secret")
        compose.onNode(hasSetTextAction() and hasText(text(R.string.password))).performImeAction()
        tap("account-submit")
        assertEquals("alex" to "secret", state.username to state.password)
        assertEquals(listOf("submit()", "submit()"), calls)
    }

    @Test
    fun aClosedServerOffersNoNewAccount() {
        screen(account(AuthMode.LOGIN))
        compose.onNodeWithText(text(R.string.new_account)).assertDoesNotExist()
        compose.runOnIdle { state = state.copy(meta = server.copy(registrationEnabled = true)) }
        compose.onNodeWithText(text(R.string.new_account)).performScrollTo().performClick()
        assertEquals(listOf("switchTo(REGISTER)"), calls)
    }

    @Test
    fun oneIdentityMeansOneSignIn() {
        screen(account(AuthMode.LOGIN, providerOnly))
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        tap("provider-sign-in")
        assertEquals(listOf("useProvider(false)"), calls)
    }

    @Test
    fun aPartnerJoinsWithTheirProvider() {
        screen(account(AuthMode.JOIN, providerOnly))
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(1)
        compose.onNodeWithTag("invitation-code").performScrollTo().performTextInput("K7QM2XHD")
        compose.onNodeWithContentDescription(text(R.string.scan_code)).performClick()
        tap("provider-join")
        assertEquals("K7QM2XHD", state.invitationCode)
        assertEquals(listOf("scan", "useProvider(false)"), calls)
    }

    @Test
    fun anExistingAccountAgreesToBecomeAPartner() {
        screen(account(AuthMode.JOIN, providerOnly).copy(invitationCode = "K7QM2XHD", confirmInvitationAs = "Sam"))
        compose.onNodeWithText(text(R.string.accept_help, "Sam")).assertIsDisplayed()
        tap("account-submit")
        compose.onNodeWithText(text(R.string.accept_discard)).performScrollTo().performClick()
        assertEquals(listOf("submit()", "switchTo(LOGIN)"), calls)
    }

    @Test
    fun aProblemIsShownAtItsField() {
        screen(account(AuthMode.SETUP, server.copy(setupRequired = true)).copy(error = OnboardingError.BOOTSTRAP_REJECTED))
        compose.onNodeWithText(text(R.string.setup_wrong_code)).performScrollTo().assertIsDisplayed()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(4)
        compose.runOnIdle { state = state.copy(error = OnboardingError.TOO_MANY_ATTEMPTS) }
        compose.onNodeWithText(text(R.string.setup_wrong_code)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.too_many_attempts)).performScrollTo().assertIsDisplayed()
    }
}
