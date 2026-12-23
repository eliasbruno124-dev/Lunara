package de.lunara.app.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import de.lunara.app.R
import de.lunara.app.data.repository.PeriodFileProblem
import de.lunara.app.data.repository.PeriodImportSummary
import de.lunara.app.ui.settings.BackupActions
import de.lunara.app.ui.settings.BackupState
import de.lunara.app.ui.settings.DataPage
import de.lunara.app.ui.settings.DataState
import de.lunara.app.ui.settings.DeviceData
import de.lunara.app.ui.settings.ImportState
import org.junit.Assert.assertEquals
import org.junit.Test

class DataTest : ScreenTest() {
    private val calls = mutableListOf<String>()
    private var state by mutableStateOf(DataState(host = null, periodCount = 7))
    private var backup by mutableStateOf(BackupState())

    private val backupActions = object : BackupActions {
        override fun saveBackup(passphrase: CharArray) {
            calls += "save ${passphrase.concatToString()}"
        }

        override fun chooseBackup() {
            calls += "choose"
        }

        override fun restoreBackup(passphrase: CharArray) {
            calls += "restore ${passphrase.concatToString()}"
        }

        override fun discardBackup() {
            calls += "discard"
        }
    }

    private fun page(withServer: Boolean = false) = show {
        val device = if (withServer) null else DeviceData(backup, backupActions, onErase = { calls += "erase" })
        DataPage(state, recorder(calls), device, onBack = {})
    }

    private fun tap(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()

    private fun inTheDialog(@StringRes text: Int) = compose.onNode(hasText(text(text)) and !hasAnyAncestor(hasTestTag("data-settings")))

    @Test
    fun aReadableExportNeedsAYes() {
        page()
        compose.onNodeWithTag("period-export-csv").performScrollTo().assertIsNotEnabled()
        tap("period-export-understood")
        tap("period-export-csv")
        tap("period-export-json")
        assertEquals(listOf("export(CSV)", "export(JSON)"), calls)
    }

    @Test
    fun nothingRecordedMeansNothingToExport() {
        state = state.copy(periodCount = 0)
        page()
        tap("period-export-understood")
        compose.onNodeWithTag("period-export-csv").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun anImportSaysWhatItWouldAdd() {
        page()
        tap("period-import-file")
        compose.runOnIdle { state = state.copy(import = ImportState(preview = PeriodImportSummary(12, 1, 0))) }
        compose.onNodeWithText(counted(R.plurals.import_preview, 12), substring = true).performScrollTo().assertIsDisplayed()
            .assertTextContains(counted(R.plurals.import_duplicates, 1), substring = true)
        tap("period-import-confirm")
        assertEquals(listOf("chooseImport()", "confirmImport()"), calls)

        compose.runOnIdle { state = state.copy(import = state.import.copy(busy = true)) }
        compose.onNodeWithTag("period-import-confirm").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun anImportNeverReplacesAnEntry() {
        state = state.copy(import = ImportState(preview = PeriodImportSummary(3, 0, 2)))
        page()
        compose.onNodeWithText(counted(R.plurals.import_conflicts, 2)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("period-import-confirm").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.cancel)).performScrollTo().performClick()
        assertEquals(listOf("discardImport()"), calls)
    }

    @Test
    fun aRefusedFileSaysWhatIsWrong() {
        state = state.copy(import = ImportState(refused = true, problem = PeriodFileProblem.AMBIGUOUS_DATE))
        page()
        compose.onNodeWithText(text(R.string.import_problem_ambiguous)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("period-import-file").performScrollTo().assertIsEnabled()
    }

    @Test
    fun aPassphraseIsTypedTwice() {
        page()
        tap("backup-save")
        compose.onNodeWithTag("backup-passphrase").performTextInput("too short")
        compose.onNodeWithTag("backup-passphrase-repeat").performTextInput("too short")
        compose.onNodeWithTag("backup-destination").performClick()
        compose.onNodeWithTag("backup-passphrase").performTextReplacement("correct horse battery")
        compose.onNodeWithTag("backup-destination").performClick()
        compose.onNodeWithText(text(R.string.passphrase_mismatch)).assertIsDisplayed()
        assertEquals(emptyList<String>(), calls)

        compose.onNodeWithTag("backup-passphrase-repeat").performTextReplacement("correct horse battery")
        compose.onNodeWithTag("backup-destination").performClick()
        assertEquals(listOf("save correct horse battery"), calls)
        compose.onNodeWithTag("backup-destination").assertDoesNotExist()
    }

    @Test
    fun aBackupOpensWithItsPassphrase() {
        backup = BackupState(chosen = true)
        page()
        compose.onNodeWithTag("backup-restore-confirm").assertIsNotEnabled()
        compose.onNodeWithTag("backup-passphrase").performTextInput("correct horse battery")
        compose.onNodeWithTag("backup-restore-confirm").performClick()
        compose.runOnIdle { backup = backup.copy(problem = R.string.backup_wrong_passphrase) }
        compose.onNodeWithText(text(R.string.backup_wrong_passphrase)).assertIsDisplayed()
        inTheDialog(R.string.cancel).performClick()
        assertEquals(listOf("restore correct horse battery", "discard"), calls)
    }

    @Test
    fun erasingEverythingSaysHowMuchThatIs() {
        page()
        tap("erase")
        compose.onNodeWithText(counted(R.plurals.erase_device_help, 7)).assertIsDisplayed()
        inTheDialog(R.string.keep).performClick()
        assertEquals(emptyList<String>(), calls)

        tap("erase")
        inTheDialog(R.string.erase_confirm).performClick()
        assertEquals(listOf("erase"), calls)
    }

    @Test
    fun aServerKeepsItsOwnBackups() {
        state = state.copy(host = "lunara.example")
        page(withServer = true)
        compose.onNodeWithText(text(R.string.data_kept_offline, "lunara.example")).assertIsDisplayed()
        listOf("backup-save", "backup-restore", "erase").forEach { compose.onNodeWithTag(it).assertDoesNotExist() }
    }
}
