package de.lunara.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.data.backup.PortableBackupPassphrasePolicy
import de.lunara.app.ui.components.Actions
import de.lunara.app.ui.components.Block
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.ErrorText
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraDialog
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.SecretField

@Immutable
data class BackupState(
    val busy: Boolean = false,
    /** A backup file was chosen and waits for its passphrase. */
    val chosen: Boolean = false,
    @param:StringRes val problem: Int? = null,
)

interface BackupActions {
    /** Asks for a place and saves there. The passphrase is wiped afterwards. */
    fun saveBackup(passphrase: CharArray)
    fun chooseBackup()
    fun restoreBackup(passphrase: CharArray)
    fun discardBackup()
}

@Composable
internal fun BackupSettings(state: BackupState, actions: BackupActions) {
    // Not saveable: a passphrase must never end up in the saved state of the activity.
    var saving by remember { mutableStateOf(false) }
    Block(stringResource(R.string.backup_title), stringResource(R.string.backup_contents)) {
        if (state.problem != null && !state.chosen) ErrorText(stringResource(state.problem))
        Actions(arrangement = Arrangement.spacedBy(12.dp)) {
            LunaraButton(stringResource(R.string.backup_save), { saving = true }, Modifier.testTag("backup-save"), enabled = !state.busy)
            LunaraButton(stringResource(R.string.backup_restore), actions::chooseBackup, Modifier.testTag("backup-restore"), enabled = !state.busy)
        }
    }
    if (saving) {
        LunaraDialog(stringResource(R.string.backup_save), onDismiss = { saving = false }, hasInput = true) {
            NewPassphrase(onDismiss = { saving = false }) { passphrase ->
                saving = false
                actions.saveBackup(passphrase)
            }
        }
    }
    if (state.chosen) {
        LunaraDialog(stringResource(R.string.backup_restore), actions::discardBackup, hasInput = true) {
            KnownPassphrase(state, actions)
        }
    }
}

/** Asked for twice, because a slip here would lock everybody out of the backup. */
@Composable
internal fun NewPassphrase(onDismiss: () -> Unit, onSave: (CharArray) -> Unit) {
    var passphrase by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf(false) }
    val valid = PortableBackupPassphrasePolicy.isValid(passphrase)
    val matches = passphrase == repeated
    val save = {
        checked = true
        if (valid && matches) onSave(passphrase.toCharArray())
    }
    Muted(stringResource(R.string.backup_save_help))
    PassphraseField(
        label = stringResource(R.string.backup_passphrase),
        value = passphrase,
        onValueChange = { passphrase = it; checked = false },
        problem = checked && !valid,
        modifier = Modifier.testTag("backup-passphrase"),
    )
    SecretField(
        label = stringResource(R.string.passphrase_repeat),
        value = repeated,
        onValueChange = { repeated = it; checked = false },
        modifier = Modifier.testTag("backup-passphrase-repeat"),
        error = if (checked && valid && !matches) stringResource(R.string.passphrase_mismatch) else null,
        maxLength = PortableBackupPassphrasePolicy.MAX_UTF16_CODE_UNITS,
        onDone = save,
    )
    Actions {
        LunaraButton(
            stringResource(R.string.choose_destination),
            save,
            Modifier.testTag("backup-destination"),
            ButtonKind.PRIMARY,
            enabled = passphrase.isNotEmpty() && repeated.isNotEmpty(),
        )
        LunaraButton(stringResource(R.string.cancel), onDismiss, kind = ButtonKind.QUIET)
    }
}

@Composable
internal fun KnownPassphrase(state: BackupState, actions: BackupActions) {
    var passphrase by remember { mutableStateOf("") }
    val restore = { if (passphrase.isNotEmpty() && !state.busy) actions.restoreBackup(passphrase.toCharArray()) }
    Muted(stringResource(R.string.backup_restore_help))
    SecretField(
        label = stringResource(R.string.backup_passphrase),
        value = passphrase,
        onValueChange = { passphrase = it },
        modifier = Modifier.testTag("backup-passphrase"),
        error = state.problem?.let { stringResource(it) },
        enabled = !state.busy,
        maxLength = PortableBackupPassphrasePolicy.MAX_UTF16_CODE_UNITS,
        onDone = restore,
    )
    Actions {
        LunaraButton(
            stringResource(R.string.backup_restore),
            restore,
            Modifier.testTag("backup-restore-confirm"),
            ButtonKind.PRIMARY,
            enabled = passphrase.isNotEmpty() && !state.busy,
        )
        LunaraButton(stringResource(R.string.cancel), actions::discardBackup, kind = ButtonKind.QUIET, enabled = !state.busy)
    }
}

@Composable
private fun PassphraseField(label: String, value: String, onValueChange: (String) -> Unit, problem: Boolean, modifier: Modifier = Modifier) {
    val length = stringResource(R.string.passphrase_length)
    SecretField(
        label = label,
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        help = length,
        error = if (problem) length else null,
        maxLength = PortableBackupPassphrasePolicy.MAX_UTF16_CODE_UNITS,
    )
}
