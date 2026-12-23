package de.lunara.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import de.lunara.app.R
import de.lunara.app.ui.components.Actions
import de.lunara.app.ui.components.Block
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.ConfirmDialog
import de.lunara.app.ui.components.ErrorText
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraIcons
import de.lunara.app.ui.components.LunaraTextField
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.Notice
import de.lunara.app.ui.components.QrCode
import de.lunara.app.ui.components.SubHeading
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.theme.LunaraType
import java.time.Instant
import java.time.ZoneId

/** A pasted link is longer than the code in it. */
private const val LONGEST_INVITATION = 512

@Immutable
data class Invitation(
    val id: String,
    /** Only the device that made the invitation knows its code. The server keeps a hash. */
    val code: String?,
    /** Leads to the server of this account. Null if that would not be safe. */
    val link: String?,
    val createdAt: Instant?,
    val expiresAt: Instant?,
)

@Immutable
data class InvitationState(
    /** The signed-in person, who would turn into a partner by accepting. */
    val accountName: String = "",
    val open: Invitation? = null,
    val busy: Boolean = false,
    @param:StringRes val problem: Int? = null,
    /** A code that was entered and is well formed. It waits for a yes. */
    val entered: String? = null,
    val entryInvalid: Boolean = false,
)

interface InvitationActions {
    fun createInvitation()
    fun revokeInvitation(id: String)
    fun enterCode(text: String)
    fun acceptInvitation()
    fun discardCode()
}

/** The ways of a code from one phone to the other. */
@Immutable
class InvitationPlatform(
    val share: (link: String) -> Unit,
    val copy: (code: String) -> Unit,
    /** Opens the camera. What it finds goes the same way as a typed code. */
    val scan: () -> Unit,
)

/** Nobody is connected yet. Invite somebody, or follow an invitation. */
@Composable
internal fun ColumnScope.InvitationSettings(
    state: InvitationState,
    actions: InvitationActions,
    platform: InvitationPlatform,
    dates: DateText,
    online: Boolean,
) {
    val enabled = online && !state.busy
    Muted(stringResource(R.string.invite_help))
    state.open?.let { OpenInvitation(it, actions, platform, dates, enabled) }
    if (state.problem != null && state.entered == null) ErrorText(stringResource(state.problem))
    if (state.open?.code == null) {
        LunaraButton(
            stringResource(R.string.create_invitation),
            actions::createInvitation,
            Modifier.testTag("invitation-create"),
            ButtonKind.PRIMARY,
            enabled,
        )
    }
    EnterCode(state, actions, platform, enabled)
    if (state.entered != null) {
        ConfirmDialog(
            title = stringResource(R.string.accept_title),
            text = stringResource(R.string.accept_help, state.accountName),
            confirm = stringResource(R.string.accept_confirm),
            onConfirm = actions::acceptInvitation,
            onDismiss = actions::discardCode,
            kind = ButtonKind.PRIMARY,
            enabled = enabled,
            problem = state.problem?.let { stringResource(it) },
        )
    }
}

@Composable
private fun OpenInvitation(
    invitation: Invitation,
    actions: InvitationActions,
    platform: InvitationPlatform,
    dates: DateText,
    enabled: Boolean,
) {
    Notice(Modifier.testTag("invitation"), spacing = 16.dp) {
        if (invitation.code == null) {
            val created = invitation.createdAt?.atZone(ZoneId.systemDefault())?.toLocalDate()
            Text(stringResource(R.string.invite_open, created?.let { dates.day(it) }.orEmpty()))
        } else {
            SubHeading(stringResource(R.string.invite_ready))
            Text(stringResource(R.string.invite_scan))
            QrCode(invitation.link ?: invitation.code, stringResource(R.string.invite_qr))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Muted(stringResource(R.string.invite_code))
                SelectionContainer { Text(invitation.code, style = LunaraType.value.copy(letterSpacing = 0.08.em)) }
                Muted(
                    invitation.expiresAt?.let { stringResource(R.string.invite_expires, dates.moment(it)) }
                        ?: stringResource(R.string.invite_never_expires),
                    style = LunaraType.small,
                )
            }
        }
        Actions {
            if (invitation.code != null) {
                invitation.link?.let { link -> LunaraButton(stringResource(R.string.share_link), { platform.share(link) }) }
                LunaraButton(stringResource(R.string.copy_code), { platform.copy(invitation.code) }, kind = ButtonKind.QUIET)
            }
            LunaraButton(
                stringResource(R.string.revoke_invitation),
                { actions.revokeInvitation(invitation.id) },
                Modifier.testTag("invitation-revoke"),
                if (invitation.code == null) ButtonKind.SECONDARY else ButtonKind.QUIET_DANGER,
                enabled,
            )
        }
    }
}

@Composable
private fun EnterCode(state: InvitationState, actions: InvitationActions, platform: InvitationPlatform, enabled: Boolean) {
    var text by rememberSaveable { mutableStateOf("") }
    Block(stringResource(R.string.enter_code_title), stringResource(R.string.enter_code_help)) {
        LunaraTextField(
            label = stringResource(R.string.invitation_code),
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.testTag("invitation-code"),
            placeholder = stringResource(R.string.invitation_code_length),
            error = if (state.entryInvalid) stringResource(R.string.invitation_invalid) else null,
            enabled = enabled,
            maxLength = LONGEST_INVITATION,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { actions.enterCode(text) }),
        )
        Actions {
            LunaraButton(stringResource(R.string.go_on), { actions.enterCode(text) }, enabled = enabled && text.isNotBlank())
            LunaraButton(stringResource(R.string.scan_code), platform.scan, kind = ButtonKind.SECONDARY, enabled = enabled, icon = LunaraIcons.Scan)
        }
    }
}
