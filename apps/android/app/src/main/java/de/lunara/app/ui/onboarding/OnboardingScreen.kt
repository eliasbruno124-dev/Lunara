package de.lunara.app.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.core.locale.AppLanguage
import de.lunara.app.ui.components.Brand
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.CheckRow
import de.lunara.app.ui.components.ErrorText
import de.lunara.app.ui.components.LinkRow
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraIcons
import de.lunara.app.ui.components.LunaraTextField
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.Page
import de.lunara.app.ui.components.Rule
import de.lunara.app.ui.components.SubPage
import de.lunara.app.ui.components.TextLink
import de.lunara.app.ui.components.Title
import de.lunara.app.ui.cycle.SampleStrip
import de.lunara.app.ui.theme.LunaraType

/** What needs the activity: its language, the camera and the browser. */
class OnboardingPlatform(
    /** Only development builds may talk to a server without encryption. */
    val offersHttp: Boolean = false,
    val useLanguage: (String) -> Unit = {},
    val scan: () -> Unit = {},
)

@Composable
fun OnboardingScreen(state: OnboardingUiState, actions: OnboardingActions, platform: OnboardingPlatform, modifier: Modifier = Modifier) {
    when (state.stage) {
        OnboardingStage.WELCOME -> WelcomePage(state.language, actions, platform.useLanguage, modifier)
        OnboardingStage.LOCAL -> LocalPage(state, actions, modifier)
        OnboardingStage.SERVER -> ServerPage(state, actions, platform, modifier)
        OnboardingStage.ACCOUNT -> AccountEntry(state, actions, platform.scan, modifier)
    }
}

@Composable
private fun WelcomePage(language: String, actions: OnboardingActions, onLanguage: (String) -> Unit, modifier: Modifier) {
    Page(modifier.testTag("welcome")) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Brand()
            val (other, name) = if (language == AppLanguage.GERMAN) AppLanguage.ENGLISH to "English" else AppLanguage.GERMAN to "Deutsch"
            TextLink(name, { onLanguage(other) })
        }
        SampleStrip(Modifier.padding(top = 24.dp, bottom = 32.dp))
        Title(stringResource(R.string.welcome_title))
        Text(stringResource(R.string.welcome_question), Modifier.padding(top = 24.dp, bottom = 12.dp), style = LunaraType.label)
        Column {
            Rule()
            LinkRow(
                stringResource(R.string.start_here), stringResource(R.string.start_here_help),
                actions::chooseLocal, Modifier.testTag("local-mode-start"),
            )
            Rule()
            LinkRow(
                stringResource(R.string.start_server), stringResource(R.string.start_server_help),
                { actions.chooseServer(invited = false) }, Modifier.testTag("server-start"),
            )
            Rule()
            LinkRow(
                stringResource(R.string.have_invitation), stringResource(R.string.start_invited_help),
                { actions.chooseServer(invited = true) }, Modifier.testTag("invitation-start"),
            )
            Rule()
        }
        Muted(stringResource(R.string.medical_limits), Modifier.padding(top = 24.dp), style = LunaraType.small)
    }
}

@Composable
private fun LocalPage(state: OnboardingUiState, actions: OnboardingActions, modifier: Modifier) {
    SubPage(stringResource(R.string.start_here), stringResource(R.string.back), actions::back, modifier) {
        Text(stringResource(R.string.local_storage), style = LunaraType.body)
        Text(stringResource(R.string.local_loss), style = LunaraType.body)
        Muted(stringResource(R.string.local_later))
        state.error?.let { ErrorText(stringResource(it.text)) }
        LunaraButton(
            stringResource(R.string.vault_create),
            actions::startLocally,
            Modifier.fillMaxWidth().testTag("local-mode-confirm"),
            ButtonKind.PRIMARY,
            busy = state.isBusy,
        )
    }
}

@Composable
private fun ServerPage(state: OnboardingUiState, actions: OnboardingActions, platform: OnboardingPlatform, modifier: Modifier) {
    val title = if (state.invited) R.string.accept_title else R.string.server_title
    SubPage(stringResource(title), stringResource(R.string.back), actions::back, modifier) {
        if (state.invited) {
            Muted(stringResource(R.string.invitation_scan_or_paste))
            LunaraButton(
                stringResource(R.string.scan_code), platform.scan, Modifier.fillMaxWidth(), ButtonKind.PRIMARY,
                enabled = !state.isBusy, icon = LunaraIcons.Scan,
            )
        }
        AddressField(state, actions)
        if (platform.offersHttp) {
            CheckRow(stringResource(R.string.server_without_encryption), state.allowInsecureHttp, actions::allowHttp)
        }
        state.generalProblem?.let { ErrorText(stringResource(it.text)) }
        LunaraButton(
            stringResource(R.string.go_on),
            actions::connect,
            Modifier.fillMaxWidth().testTag("server-connect"),
            if (state.invited) ButtonKind.SECONDARY else ButtonKind.PRIMARY,
            enabled = state.serverUrl.isNotBlank(),
            busy = state.isBusy,
        )
        if (!state.invited) GatewayHelp()
    }
}

/** The address of a server or the link of an invitation, which contains it. */
@Composable
private fun AddressField(state: OnboardingUiState, actions: OnboardingActions) {
    LunaraTextField(
        label = stringResource(if (state.invited) R.string.invitation_link else R.string.server_address),
        value = state.serverUrl,
        onValueChange = actions::enterServer,
        modifier = Modifier.testTag("server-address"),
        help = stringResource(if (state.invited) R.string.invitation_link_help else R.string.server_address_help),
        error = state.problemWith(OnboardingField.SERVER)?.let { stringResource(it.text) },
        placeholder = if (state.invited) "https://lunara.example/invite#…" else "https://lunara.example",
        enabled = !state.isBusy,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { actions.connect() }),
        visualTransformation = HiddenGatewayPassword,
    )
}

/** Dots for the password in `https://name:password@server`. The rest stays readable, so typos can be found. */
private object HiddenGatewayPassword : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val password = gatewayPassword(text.text) ?: return TransformedText(text, OffsetMapping.Identity)
        val hidden = text.text.replaceRange(password, "\u2022".repeat(password.count()))
        return TransformedText(AnnotatedString(hidden), OffsetMapping.Identity)
    }
}

internal fun gatewayPassword(address: String): IntRange? {
    val userInfo = address.indexOf("://").let { if (it < 0) 0 else it + 3 }
    val end = address.lastIndexOf('@')
    val start = address.indexOf(':', userInfo) + 1
    return (start until end).takeIf { start > 0 && start < end }
}

@Composable
private fun GatewayHelp() {
    var open by remember { mutableStateOf(false) }
    Column {
        TextLink(stringResource(R.string.server_extra_password), { open = !open }, style = LunaraType.small)
        if (open) Muted(stringResource(R.string.server_extra_password_help), style = LunaraType.small)
    }
}
