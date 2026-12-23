package de.lunara.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import de.lunara.app.R
import de.lunara.app.core.model.UserRole
import de.lunara.app.security.ACCOUNT_PASSWORD_MAX_LENGTH
import de.lunara.app.security.isValidNewAccountPassword
import de.lunara.app.ui.components.Actions
import de.lunara.app.ui.components.Block
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.ConfirmDialog
import de.lunara.app.ui.components.ErrorText
import de.lunara.app.ui.components.FactRows
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraDialog
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.SecretField

@Immutable
data class AccountState(
    val name: String,
    val username: String,
    val role: UserRole,
    val host: String,
    /** Changes that are only on this device. Signing out deletes them. */
    val unsent: Int = 0,
    val passwordLogin: Boolean = true,
    /** Null while no password is being changed. */
    val passwordChange: PasswordChange? = null,
    /** Another way to sign in that this server offers, for example Authentik. */
    val provider: ProviderState? = null,
    val online: Boolean = true,
)

@Immutable
data class PasswordChange(val busy: Boolean = false, @param:StringRes val problem: Int? = null)

@Immutable
data class ProviderState(
    val name: String,
    val linked: Boolean,
    /** Open while the Lunara password is asked for. */
    val linking: Boolean = false,
    val busy: Boolean = false,
    val failed: Boolean = false,
)

interface AccountActions {
    fun startPasswordChange()
    fun changePassword(current: String, new: String)
    fun closePasswordChange()
    fun startProviderLink()
    fun linkProvider(password: String)
    fun closeProviderLink()
}

@Composable
internal fun AccountPage(state: AccountState, actions: AccountActions, onSignOut: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    var leaving by rememberSaveable { mutableStateOf(false) }
    SettingsPage(stringResource(R.string.settings_account), onBack, modifier.testTag("account-settings")) {
        FactRows(
            listOf(
                stringResource(R.string.name) to state.name,
                stringResource(R.string.username) to state.username,
                stringResource(R.string.role) to stringResource(if (state.role == UserRole.TRACKER) R.string.role_tracker else R.string.role_partner),
                stringResource(R.string.server) to state.host,
            ).filter { (_, value) -> value.isNotBlank() },
        )
        state.provider?.let { ProviderSettings(it, state.online, actions) }
        if (state.passwordLogin) {
            Block(stringResource(R.string.password), stringResource(R.string.change_password_help)) {
                LunaraButton(
                    stringResource(R.string.change_password),
                    actions::startPasswordChange,
                    Modifier.testTag("password-change"),
                    enabled = state.online,
                )
            }
        }
        Block(
            title = null,
            text = if (state.unsent > 0) {
                pluralStringResource(R.plurals.sign_out_unsent, state.unsent, state.unsent)
            } else {
                stringResource(R.string.sign_out_clears)
            },
        ) {
            LunaraButton(
                stringResource(R.string.sign_out),
                { if (state.unsent > 0) leaving = true else onSignOut() },
                Modifier.testTag("sign-out"),
                if (state.unsent > 0) ButtonKind.DANGER else ButtonKind.SECONDARY,
            )
        }
    }
    // Everything may have been sent while the question was open. Then there is nothing left to ask.
    if (leaving && state.unsent > 0) {
        ConfirmDialog(
            stringResource(R.string.sign_out_title),
            pluralStringResource(R.plurals.sign_out_unsent, state.unsent, state.unsent),
            stringResource(R.string.sign_out_anyway),
            onConfirm = { leaving = false; onSignOut() },
            onDismiss = { leaving = false },
            Modifier.testTag("sign-out-dialog"),
        )
    }
    state.passwordChange?.let { change ->
        LunaraDialog(stringResource(R.string.change_password), actions::closePasswordChange, hasInput = true) { PasswordForm(change, actions) }
    }
    state.provider?.takeIf { it.linking }?.let { provider ->
        LunaraDialog(stringResource(R.string.provider_confirm_title, provider.name), actions::closeProviderLink, hasInput = true) {
            ProviderForm(provider, actions)
        }
    }
}

@Composable
private fun ProviderSettings(provider: ProviderState, online: Boolean, actions: AccountActions) {
    if (provider.linked) {
        Muted(stringResource(R.string.provider_linked, provider.name))
        return
    }
    Block(stringResource(R.string.provider_title, provider.name), stringResource(R.string.provider_help, provider.name)) {
        if (provider.failed && !provider.linking) ErrorText(stringResource(R.string.provider_link_failed, provider.name))
        LunaraButton(
            stringResource(R.string.provider_connect, provider.name),
            actions::startProviderLink,
            Modifier.testTag("provider-connect"),
            enabled = online && !provider.busy,
        )
    }
}

/** Passwords stay in plain memory and are gone when the dialog closes. */
@Composable
internal fun PasswordForm(change: PasswordChange, actions: AccountActions) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf(false) }
    val tooShort = !isValidNewAccountPassword(new)
    val unchanged = new == current
    val differs = new != repeated
    val save = {
        checked = true
        if (!tooShort && !unchanged && !differs) actions.changePassword(current, new)
    }
    SecretField(
        label = stringResource(R.string.current_password),
        value = current,
        onValueChange = { current = it; checked = false },
        modifier = Modifier.testTag("password-current"),
        error = change.problem?.takeIf { it == R.string.password_wrong && !checked }?.let { stringResource(it) },
        enabled = !change.busy,
        maxLength = ACCOUNT_PASSWORD_MAX_LENGTH,
    )
    SecretField(
        label = stringResource(R.string.new_password),
        value = new,
        onValueChange = { new = it; checked = false },
        modifier = Modifier.testTag("password-new"),
        help = stringResource(R.string.password_help),
        error = when {
            !checked -> null
            tooShort -> stringResource(R.string.password_help)
            unchanged -> stringResource(R.string.password_unchanged)
            else -> null
        },
        enabled = !change.busy,
        maxLength = ACCOUNT_PASSWORD_MAX_LENGTH,
    )
    SecretField(
        label = stringResource(R.string.repeat_password),
        value = repeated,
        onValueChange = { repeated = it; checked = false },
        modifier = Modifier.testTag("password-repeat"),
        error = if (checked && !tooShort && !unchanged && differs) stringResource(R.string.password_mismatch) else null,
        enabled = !change.busy,
        maxLength = ACCOUNT_PASSWORD_MAX_LENGTH,
        onDone = save,
    )
    change.problem?.takeIf { it != R.string.password_wrong }?.let { ErrorText(stringResource(it)) }
    Actions {
        LunaraButton(
            stringResource(R.string.change_password),
            save,
            Modifier.testTag("password-change-submit"),
            ButtonKind.PRIMARY,
            enabled = !change.busy && current.isNotEmpty() && new.isNotEmpty() && repeated.isNotEmpty(),
        )
        LunaraButton(stringResource(R.string.cancel), actions::closePasswordChange, kind = ButtonKind.QUIET, enabled = !change.busy)
    }
}

@Composable
internal fun ProviderForm(provider: ProviderState, actions: AccountActions) {
    var password by remember { mutableStateOf("") }
    val connect = { if (password.isNotEmpty() && !provider.busy) actions.linkProvider(password) }
    Text(stringResource(R.string.provider_confirm_help, provider.name))
    SecretField(
        label = stringResource(R.string.lunara_password),
        value = password,
        onValueChange = { password = it },
        modifier = Modifier.testTag("provider-password"),
        error = if (provider.failed) stringResource(R.string.provider_link_failed, provider.name) else null,
        enabled = !provider.busy,
        maxLength = ACCOUNT_PASSWORD_MAX_LENGTH,
        onDone = connect,
    )
    Actions {
        LunaraButton(stringResource(R.string.connect), connect, kind = ButtonKind.PRIMARY, enabled = password.isNotEmpty() && !provider.busy)
        LunaraButton(stringResource(R.string.cancel), actions::closeProviderLink, kind = ButtonKind.QUIET, enabled = !provider.busy)
    }
}
