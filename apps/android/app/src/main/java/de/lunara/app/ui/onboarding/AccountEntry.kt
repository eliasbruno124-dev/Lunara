package de.lunara.app.ui.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import de.lunara.app.R
import de.lunara.app.security.ACCOUNT_PASSWORD_MAX_LENGTH
import de.lunara.app.ui.components.Alternative
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.Credential
import de.lunara.app.ui.components.ErrorText
import de.lunara.app.ui.components.IconAction
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraIcons
import de.lunara.app.ui.components.LunaraTextField
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.Notice
import de.lunara.app.ui.components.SecretField
import de.lunara.app.ui.components.SubPage
import de.lunara.app.ui.components.holds
import de.lunara.app.ui.theme.LunaraType

/** Signing in on a server, or one of the three ways to get an account there. */
@Composable
internal fun AccountEntry(state: OnboardingUiState, actions: OnboardingActions, onScan: () -> Unit, modifier: Modifier = Modifier) {
    val title = when {
        state.confirmInvitationAs != null -> R.string.accept_title
        state.authMode == AuthMode.LOGIN -> R.string.sign_in
        state.authMode == AuthMode.SETUP -> R.string.setup_title
        state.authMode == AuthMode.JOIN -> R.string.join_title
        else -> R.string.new_account
    }
    SubPage(
        title = stringResource(title),
        back = stringResource(R.string.back),
        onBack = actions::back,
        modifier = modifier.testTag("account-entry"),
        // Says where the password goes before anybody types it.
        subtitle = state.serverUrl.substringAfter("://").trimEnd('/'),
    ) {
        when {
            state.confirmInvitationAs != null -> ConfirmInvitation(state, state.confirmInvitationAs, actions)
            state.authMode == AuthMode.LOGIN -> SignIn(state, actions)
            state.authMode == AuthMode.SETUP -> Setup(state, actions)
            state.authMode == AuthMode.JOIN -> Join(state, actions, onScan)
            else -> Register(state, actions)
        }
    }
}

@Composable
private fun ColumnScope.SignIn(state: OnboardingUiState, actions: OnboardingActions) {
    val provider = state.meta?.oidc?.providerName
    val providerFirst = state.meta?.primaryAuthenticationMethod == "OIDC"
    val withPassword = requiresLocalIdentityFields(state)
    Problem(state)
    if (provider != null && providerFirst) {
        ProviderSignIn(provider, state, actions, ButtonKind.PRIMARY)
        if (withPassword) Alternative(stringResource(R.string.or_password))
    }
    if (withPassword) {
        UsernameField(state, actions)
        PasswordField(state, actions)
        SubmitButton(R.string.sign_in, state, actions, if (provider != null && providerFirst) ButtonKind.SECONDARY else ButtonKind.PRIMARY)
    }
    if (provider != null && !providerFirst) ProviderSignIn(provider, state, actions, ButtonKind.SECONDARY)
    Column {
        OtherWay(R.string.have_invitation, AuthMode.JOIN, actions)
        if (registrationAvailable(state) && withPassword) OtherWay(R.string.new_account, AuthMode.REGISTER, actions)
    }
}

@Composable
private fun ProviderSignIn(provider: String, state: OnboardingUiState, actions: OnboardingActions, kind: ButtonKind) {
    LunaraButton(
        stringResource(R.string.provider_sign_in, provider), { actions.useProvider(newAccount = false) },
        Modifier.fillMaxWidth().testTag("provider-sign-in"), kind, busy = state.isBusy,
    )
    if (!offersProviderRegistration(state.meta)) return
    LunaraButton(
        stringResource(R.string.provider_new_account, provider), { actions.useProvider(newAccount = true) },
        Modifier.fillMaxWidth(), enabled = !state.isBusy,
    )
    Muted(stringResource(R.string.provider_new_account_help, provider), style = LunaraType.small)
}

/** The first account on a new server. */
@Composable
private fun ColumnScope.Setup(state: OnboardingUiState, actions: OnboardingActions) {
    Muted(stringResource(R.string.setup_help))
    LunaraTextField(
        label = stringResource(R.string.setup_code),
        value = state.bootstrapToken,
        onValueChange = actions::enterSetupCode,
        help = stringResource(R.string.setup_code_help) + " docker compose logs lunara",
        error = state.problemWith(OnboardingField.SETUP_CODE)?.let { stringResource(it.text) },
        maxLength = 256,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
    )
    AccountFields(state, actions)
    Problem(state)
    SubmitButton(R.string.setup_submit, state, actions)
}

@Composable
private fun ColumnScope.Register(state: OnboardingUiState, actions: OnboardingActions) {
    Muted(stringResource(R.string.register_help))
    AccountFields(state, actions)
    Problem(state)
    SubmitButton(R.string.setup_submit, state, actions)
    OtherWay(R.string.have_account, AuthMode.LOGIN, actions)
}

/** A partner account. The invitation connects it with the person who sent it. */
@Composable
private fun ColumnScope.Join(state: OnboardingUiState, actions: OnboardingActions, onScan: () -> Unit) {
    Muted(stringResource(R.string.join_help))
    LunaraTextField(
        label = stringResource(R.string.invitation_code),
        value = state.invitationCode,
        onValueChange = actions::enterInvitationCode,
        modifier = Modifier.testTag("invitation-code"),
        error = state.problemWith(OnboardingField.INVITATION_CODE)?.let { stringResource(it.text) },
        placeholder = stringResource(R.string.invitation_code_length),
        maxLength = 512,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Next,
        ),
        trailing = { IconAction(LunaraIcons.Scan, stringResource(R.string.scan_code), onScan) },
    )
    val provider = state.meta?.oidc?.providerName
    if (!requiresLocalIdentityFields(state)) {
        Problem(state)
        LunaraButton(
            stringResource(R.string.provider_join, provider.orEmpty()), { actions.useProvider(newAccount = false) },
            Modifier.fillMaxWidth().testTag("provider-join"), ButtonKind.PRIMARY, busy = state.isBusy,
        )
    } else {
        if (provider != null) GatewayStep(provider, state, actions)
        AccountFields(state, actions)
        Problem(state)
        SubmitButton(R.string.join_submit, state, actions)
    }
    OtherWay(R.string.have_account, AuthMode.LOGIN, actions)
}

/** Older servers cannot redeem an invitation at the provider. Its gateway has to let the app through first. */
@Composable
private fun GatewayStep(provider: String, state: OnboardingUiState, actions: OnboardingActions) {
    val policy = authentikJoinPolicy(state.meta)
    if (policy == AuthentikJoinPolicy.NONE) return
    Notice {
        val text = when {
            state.authentikGatewayReady -> R.string.provider_gate_open
            policy == AuthentikJoinPolicy.REQUIRED -> R.string.provider_gate
            else -> R.string.provider_gate_maybe
        }
        Text(stringResource(text, provider), style = LunaraType.body)
        if (!state.authentikGatewayReady) {
            LunaraButton(stringResource(R.string.provider_sign_in, provider), { actions.useProvider(newAccount = false) }, busy = state.isBusy)
        }
    }
}

/** An existing account changes its role, so it has to be confirmed once more. */
@Composable
private fun ColumnScope.ConfirmInvitation(state: OnboardingUiState, name: String, actions: OnboardingActions) {
    Text(stringResource(R.string.accept_help, name), style = LunaraType.body)
    Muted(stringResource(R.string.invite_code) + " " + state.invitationCode)
    state.error?.let { ErrorText(stringResource(it.text)) }
    SubmitButton(R.string.accept_confirm, state, actions)
    OtherWay(R.string.accept_discard, AuthMode.LOGIN, actions)
}

/** The three fields every new account needs. */
@Composable
private fun AccountFields(state: OnboardingUiState, actions: OnboardingActions) {
    LunaraTextField(
        label = stringResource(R.string.your_name),
        value = state.displayName,
        onValueChange = actions::enterName,
        help = stringResource(R.string.your_name_help),
        error = state.problemWith(OnboardingField.NAME)?.let { stringResource(it.text) },
        maxLength = 120,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
    )
    UsernameField(state, actions, stringResource(R.string.username_help))
    PasswordField(state, actions, stringResource(R.string.password_help))
}

@Composable
private fun UsernameField(state: OnboardingUiState, actions: OnboardingActions, help: String? = null) {
    LunaraTextField(
        label = stringResource(R.string.username),
        value = state.username,
        onValueChange = actions::enterUsername,
        modifier = Modifier.holds(if (help == null) Credential.USERNAME else Credential.NEW_USERNAME),
        help = help,
        error = state.problemWith(OnboardingField.USERNAME)?.let { stringResource(it.text) },
        maxLength = 64,
        // The keyboard for addresses neither capitalizes nor corrects.
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
    )
}

@Composable
private fun PasswordField(state: OnboardingUiState, actions: OnboardingActions, help: String? = null) {
    SecretField(
        label = stringResource(R.string.password),
        value = state.password,
        onValueChange = actions::enterPassword,
        modifier = Modifier.holds(if (help == null) Credential.PASSWORD else Credential.NEW_PASSWORD),
        help = help,
        error = state.problemWith(OnboardingField.PASSWORD)?.let { stringResource(it.text) },
        // Characters outside the basic plane count once for the server but twice here.
        maxLength = ACCOUNT_PASSWORD_MAX_LENGTH * 2,
        onDone = actions::submit,
    )
}

@Composable
private fun SubmitButton(text: Int, state: OnboardingUiState, actions: OnboardingActions, kind: ButtonKind = ButtonKind.PRIMARY) {
    LunaraButton(stringResource(text), actions::submit, Modifier.fillMaxWidth().testTag("account-submit"), kind, busy = state.isBusy)
}

@Composable
private fun Problem(state: OnboardingUiState) {
    state.generalProblem?.let { ErrorText(stringResource(it.text)) }
}

@Composable
private fun OtherWay(text: Int, mode: AuthMode, actions: OnboardingActions) {
    LunaraButton(stringResource(text), { actions.switchTo(mode) }, kind = ButtonKind.QUIET)
}
