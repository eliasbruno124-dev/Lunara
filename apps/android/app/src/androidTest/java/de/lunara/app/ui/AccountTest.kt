package de.lunara.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import de.lunara.app.R
import de.lunara.app.core.model.UserRole
import de.lunara.app.ui.settings.AccountPage
import de.lunara.app.ui.settings.AccountState
import de.lunara.app.ui.settings.PasswordChange
import de.lunara.app.ui.settings.ProviderState
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountTest : ScreenTest() {
    private val calls = mutableListOf<String>()
    private var state by mutableStateOf(AccountState("Alex", "alex", UserRole.TRACKER, "lunara.example"))

    private fun page() = show { AccountPage(state, recorder(calls), onSignOut = { calls += "sign out" }, onBack = {}) }

    @Test
    fun theAccountSaysWhereItLives() {
        page()
        listOf("Alex", "alex", "lunara.example", text(R.string.role_tracker)).forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithTag("provider-connect").assertDoesNotExist()
    }

    @Test
    fun aNewPasswordIsCheckedBeforeItLeavesTheDevice() {
        state = state.copy(passwordChange = PasswordChange())
        page()
        compose.onNodeWithTag("password-current").performTextInput("Synthetic tracker password 1!")
        compose.onNodeWithTag("password-new").performTextInput("Synthetic tracker password 1!")
        compose.onNodeWithTag("password-repeat").performTextInput("something else")
        compose.onNodeWithTag("password-change-submit").performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.password_unchanged)).performScrollTo().assertIsDisplayed()

        compose.onNodeWithTag("password-new").performTextReplacement("Synthetic tracker password 2!")
        compose.onNodeWithTag("password-change-submit").performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.password_mismatch)).performScrollTo().assertIsDisplayed()
        assertEquals(emptyList<String>(), calls)

        compose.onNodeWithTag("password-repeat").performTextReplacement("Synthetic tracker password 2!")
        compose.onNodeWithTag("password-repeat").performImeAction()
        assertEquals(listOf("changePassword(Synthetic tracker password 1!, Synthetic tracker password 2!)"), calls)
    }

    @Test
    fun aWrongPasswordIsShownAtItsField() {
        state = state.copy(passwordChange = PasswordChange(problem = R.string.password_wrong))
        page()
        compose.onNodeWithText(text(R.string.password_wrong)).assertIsDisplayed()
        compose.onNodeWithTag("password-current").performTextInput("x")
        compose.onNodeWithText(text(R.string.cancel)).performScrollTo().performClick()
        assertEquals(listOf("closePasswordChange()"), calls)
    }

    @Test
    fun signingOutSaysWhatWouldBeLost() {
        page()
        compose.onNodeWithText(text(R.string.sign_out_clears)).performScrollTo().assertIsDisplayed()
        compose.runOnIdle { state = state.copy(unsent = 2, online = false) }
        compose.onNodeWithText(counted(R.plurals.sign_out_unsent, 2)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("password-change").performScrollTo().assertIsNotEnabled()

        compose.onNodeWithTag("sign-out").performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText(text(R.string.cancel)).performClick()
        assertEquals(emptyList<String>(), calls)
        compose.onNodeWithTag("sign-out").performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.sign_out_anyway)).performClick()
        assertEquals(listOf("sign out"), calls)
    }

    @Test
    fun signingOutIsSimpleWhenEverythingIsOnTheServer() {
        page()
        compose.onNodeWithTag("sign-out").performScrollTo().performClick()
        assertEquals(listOf("sign out"), calls)
    }

    @Test
    fun aProviderIsConnectedWithThePasswordOfLunara() {
        state = state.copy(provider = ProviderState("Authentik", linked = false))
        page()
        compose.onNodeWithTag("provider-connect").performScrollTo().performClick()
        compose.runOnIdle { state = state.copy(provider = ProviderState("Authentik", linked = false, linking = true)) }
        compose.onNodeWithText(text(R.string.connect)).assertIsNotEnabled()
        compose.onNodeWithTag("provider-password").performTextInput("Synthetic tracker password 1!")
        compose.onNodeWithText(text(R.string.connect)).performClick()
        assertEquals(listOf("startProviderLink()", "linkProvider(Synthetic tracker password 1!)"), calls)

        compose.runOnIdle { state = state.copy(provider = ProviderState("Authentik", linked = true)) }
        compose.onNodeWithText(text(R.string.provider_linked, "Authentik")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("provider-connect").assertDoesNotExist()
    }

    @Test
    fun withoutAPasswordThereIsNoneToChange() {
        state = state.copy(passwordLogin = false, role = UserRole.PARTNER)
        page()
        compose.onNodeWithTag("password-change").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.role_partner)).assertIsDisplayed()
    }
}
