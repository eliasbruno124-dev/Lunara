package de.lunara.app.ui.shell

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.security.ACCOUNT_PASSWORD_MAX_LENGTH
import de.lunara.app.ui.components.Actions
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.ErrorText
import de.lunara.app.ui.components.Gutter
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraDialog
import de.lunara.app.ui.components.LunaraTextField
import de.lunara.app.ui.components.PageWidth
import de.lunara.app.ui.components.Rule
import de.lunara.app.ui.components.SecretField
import de.lunara.app.ui.components.announced
import de.lunara.app.ui.theme.LunaraTheme

/** The session has ended, for example because it was signed out on another device. */
@Immutable
data class EndedSession(
    val asPartner: Boolean,
    /** Whose entries are on this device. */
    val name: String = "",
    /** Empty for sign-ins made before the app remembered it. */
    val username: String = "",
    val busy: Boolean = false,
    @param:StringRes val problem: Int? = null,
    /** Open while the password is asked for. Where only a provider signs people in, the browser does that. */
    val asksPassword: Boolean = false,
    /** Signs in as well, if the server offers both. */
    val provider: String? = null,
)

interface SessionActions {
    fun signInAgain()
    fun signIn(username: String, password: String)
    fun useProvider()
    fun cancelSignIn()
}

@Composable
private fun EndedSession.problemText(): String? = problem?.let { stringResource(it, name) }

/** Everything on the device stays usable, so this only takes a strip above the screen. */
@Composable
internal fun SessionNotice(session: EndedSession, actions: SessionActions, modifier: Modifier = Modifier) {
    Column(modifier.background(LunaraTheme.colors.well).testTag("session-recovery-notice").announced()) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = PageWidth + Gutter * 2).fillMaxWidth().padding(horizontal = Gutter, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(if (session.asPartner) R.string.session_ended_partner else R.string.session_ended))
                if (!session.asksPassword) session.problemText()?.let { ErrorText(it) }
                LunaraButton(
                    stringResource(R.string.sign_in_again),
                    actions::signInAgain,
                    Modifier.testTag("session-recovery-action"),
                    busy = session.busy && !session.asksPassword,
                )
            }
        }
        Rule()
    }
    if (session.asksPassword) {
        LunaraDialog(stringResource(R.string.sign_in_again), actions::cancelSignIn, hasInput = true) { SignInAgain(session, actions) }
    }
}

/** The password stays in plain memory and is gone when the dialog closes. */
@Composable
internal fun SignInAgain(session: EndedSession, actions: SessionActions) {
    var username by remember { mutableStateOf(session.username) }
    var password by remember { mutableStateOf("") }
    val complete = username.isNotBlank() && password.isNotEmpty() && !session.busy
    val submit = { if (complete) actions.signIn(username.trim(), password) }
    LunaraTextField(
        label = stringResource(R.string.username),
        value = username,
        onValueChange = { username = it },
        modifier = Modifier.testTag("session-username"),
        enabled = !session.busy && session.username.isEmpty(),
        maxLength = LONGEST_USERNAME,
    )
    SecretField(
        label = stringResource(R.string.password),
        value = password,
        onValueChange = { password = it },
        modifier = Modifier.testTag("session-password"),
        error = session.problemText(),
        enabled = !session.busy,
        maxLength = ACCOUNT_PASSWORD_MAX_LENGTH,
        onDone = submit,
    )
    Actions {
        LunaraButton(
            stringResource(R.string.sign_in),
            submit,
            Modifier.testTag("session-sign-in"),
            ButtonKind.PRIMARY,
            enabled = complete || session.busy,
            busy = session.busy,
        )
        LunaraButton(stringResource(R.string.cancel), actions::cancelSignIn, kind = ButtonKind.QUIET, enabled = !session.busy)
    }
    session.provider?.let { provider ->
        LunaraButton(
            stringResource(R.string.provider_sign_in, provider),
            actions::useProvider,
            Modifier.fillMaxWidth().testTag("session-provider"),
            enabled = !session.busy,
        )
    }
}

private const val LONGEST_USERNAME = 64
