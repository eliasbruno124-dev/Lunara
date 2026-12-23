package de.lunara.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.data.repository.PeriodFileFormat
import de.lunara.app.data.repository.PeriodFileProblem
import de.lunara.app.data.repository.PeriodImportSummary
import de.lunara.app.ui.components.Actions
import de.lunara.app.ui.components.Block
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.CheckRow
import de.lunara.app.ui.components.ConfirmDialog
import de.lunara.app.ui.components.ErrorText
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.Notice
import de.lunara.app.ui.components.TextLink
import de.lunara.app.ui.components.announced
import de.lunara.app.ui.components.tighten

@Immutable
data class DataState(
    /** Where the entries are kept. Null if that is only this device. */
    val host: String?,
    val periodCount: Int,
    val import: ImportState = ImportState(),
    val exporting: Boolean = false,
)

@Immutable
data class ImportState(
    val busy: Boolean = false,
    /** What a chosen file would add. It waits for a yes. */
    val preview: PeriodImportSummary? = null,
    val refused: Boolean = false,
    val problem: PeriodFileProblem? = null,
)

interface TransferActions {
    fun chooseImport()
    fun confirmImport()
    fun discardImport()
    fun export(format: PeriodFileFormat)
}

/** What only somebody without a server needs: nothing else has a copy of their entries. */
@Immutable
class DeviceData(val backup: BackupState, val actions: BackupActions, val onErase: () -> Unit)

/** @param device null with a server, which keeps the entries. */
@Composable
internal fun DataPage(state: DataState, actions: TransferActions, device: DeviceData?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    SettingsPage(stringResource(R.string.settings_data), onBack, modifier.testTag("data-settings")) {
        Muted(state.host?.let { stringResource(R.string.data_kept_offline, it) } ?: stringResource(R.string.data_only_here))
        device?.let { BackupSettings(it.backup, it.actions) }
        Import(state.import, actions)
        Export(state, actions)
        device?.let { Erase(state.periodCount, it.onErase) }
    }
}

@Composable
private fun Import(state: ImportState, actions: TransferActions) {
    var showFormats by rememberSaveable { mutableStateOf(false) }
    Block(stringResource(R.string.import_title), stringResource(R.string.import_help)) {
        Column {
            TextLink(stringResource(R.string.import_formats), { showFormats = !showFormats }, Modifier.tighten(10.dp))
            if (showFormats) Muted(stringResource(R.string.import_formats_help))
        }
        if (state.refused) ErrorText(stringResource(state.problem.text()), Modifier.testTag("period-import-problem"))
        if (state.preview == null) {
            LunaraButton(
                stringResource(R.string.choose_file),
                actions::chooseImport,
                Modifier.testTag("period-import-file"),
                enabled = !state.busy,
            )
        } else {
            ImportPreview(state.preview, state.busy, actions)
        }
    }
}

@Composable
private fun ImportPreview(preview: PeriodImportSummary, busy: Boolean, actions: TransferActions) {
    val (added, duplicates, conflicts) = preview
    Notice(Modifier.testTag("period-import-preview").announced()) {
        Text(
            listOfNotNull(
                pluralStringResource(R.plurals.import_preview, added, added),
                pluralStringResource(R.plurals.import_duplicates, duplicates, duplicates).takeIf { duplicates > 0 },
            ).joinToString(" "),
        )
        if (conflicts > 0) ErrorText(pluralStringResource(R.plurals.import_conflicts, conflicts, conflicts))
        Actions {
            if (preview.canImport) {
                LunaraButton(
                    stringResource(R.string.import_confirm),
                    actions::confirmImport,
                    Modifier.testTag("period-import-confirm"),
                    ButtonKind.PRIMARY,
                    enabled = !busy,
                )
            }
            LunaraButton(stringResource(R.string.cancel), actions::discardImport, kind = ButtonKind.QUIET, enabled = !busy)
        }
    }
}

@StringRes
private fun PeriodFileProblem?.text(): Int = when (this) {
    PeriodFileProblem.INVALID_FORMAT -> R.string.import_problem_format
    PeriodFileProblem.INVALID_DATE -> R.string.import_problem_date
    PeriodFileProblem.AMBIGUOUS_DATE -> R.string.import_problem_ambiguous
    PeriodFileProblem.TOO_LARGE, PeriodFileProblem.TOO_MANY -> R.string.import_problem_size
    PeriodFileProblem.CHANGED -> R.string.import_problem_changed
    PeriodFileProblem.ACCOUNT_CHANGED, null -> R.string.import_problem_other
}

@Composable
private fun Export(state: DataState, actions: TransferActions) {
    var understood by rememberSaveable { mutableStateOf(false) }
    val enabled = understood && state.periodCount > 0 && !state.exporting
    Block(stringResource(R.string.export_title), stringResource(R.string.export_help)) {
        CheckRow(stringResource(R.string.export_understood), understood, { understood = it }, Modifier.testTag("period-export-understood"))
        Actions(arrangement = Arrangement.spacedBy(12.dp)) {
            LunaraButton(
                stringResource(R.string.export_csv),
                { actions.export(PeriodFileFormat.CSV) },
                Modifier.testTag("period-export-csv"),
                enabled = enabled,
            )
            LunaraButton(
                stringResource(R.string.export_json),
                { actions.export(PeriodFileFormat.JSON) },
                Modifier.testTag("period-export-json"),
                enabled = enabled,
            )
        }
    }
}

/** Without a server nothing can bring these entries back. */
@Composable
private fun Erase(periodCount: Int, onErase: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.erase_device_title)
    Block(title, stringResource(R.string.erase_device_hint)) {
        LunaraButton(stringResource(R.string.erase_confirm), { confirming = true }, Modifier.testTag("erase"), ButtonKind.DANGER)
    }
    if (confirming) {
        ConfirmDialog(
            title = title,
            text = pluralStringResource(R.plurals.erase_device_help, periodCount, periodCount),
            confirm = stringResource(R.string.erase_confirm),
            onConfirm = { confirming = false; onErase() },
            onDismiss = { confirming = false },
            modifier = Modifier.testTag("erase-confirm"),
            dismiss = stringResource(R.string.keep),
        )
    }
}
