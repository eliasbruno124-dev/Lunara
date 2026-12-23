package de.lunara.app.ui.main

import android.net.Uri
import androidx.annotation.StringRes
import de.lunara.app.R
import de.lunara.app.data.backup.IncorrectBackupPassphraseException
import de.lunara.app.data.backup.InvalidPortableBackupException
import de.lunara.app.data.backup.PortableLocalBackupRepository
import de.lunara.app.ui.settings.BackupActions
import de.lunara.app.ui.settings.BackupState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/** One encrypted file with everything on this device. Without a server nothing else has a copy. */
class DeviceBackup(
    private val backups: PortableLocalBackupRepository,
    private val visits: Visits,
    private val scope: CoroutineScope,
    private val messages: Messages,
    /** The restored entries are there, now everything calculated from them is outdated. */
    private val onRestored: suspend () -> Unit,
) : BackupActions {
    private val _state = MutableStateFlow(BackupState())
    val state: StateFlow<BackupState> = _state.asStateFlow()

    private var file: Uri? = null

    override fun saveBackup(passphrase: CharArray) = work({ BackupState(problem = R.string.backup_not_saved) }, passphrase) {
        val chosen = visits.newFile.go(NewFile("lunara-${LocalDate.now()}.lunarabackup", "application/octet-stream"))
        if (chosen != null) {
            backups.exportTo(chosen, passphrase)
            messages.show(R.string.backup_saved)
        }
        BackupState()
    }

    override fun chooseBackup() = work({ BackupState(problem = R.string.backup_not_restored) }) {
        file = visits.existingFile.go(ANY_FILE)
        BackupState(chosen = file != null)
    }

    override fun restoreBackup(passphrase: CharArray) = work({ BackupState(chosen = true, problem = restoreProblem(it)) }, passphrase) {
        backups.importFrom(checkNotNull(file), passphrase)
        file = null
        messages.show(R.string.backup_restored)
        onRestored()
        BackupState()
    }

    override fun discardBackup() {
        if (_state.value.busy) return
        file = null
        _state.value = BackupState()
    }

    /** The passphrase is overwritten on every way out of here. */
    private fun work(problem: (Exception) -> BackupState, passphrase: CharArray? = null, block: suspend () -> BackupState) {
        if (_state.value.busy) {
            passphrase?.fill('\u0000')
            return
        }
        _state.value = BackupState(busy = true, chosen = _state.value.chosen)
        scope.attempt({ _state.value = problem(it) }) { _state.value = block() }
            .invokeOnCompletion { passphrase?.fill('\u0000') }
    }
}

@StringRes
internal fun restoreProblem(failure: Exception): Int = when (failure) {
    // A passphrase that is too short for any backup is refused before it is tried.
    is IncorrectBackupPassphraseException, is IllegalArgumentException -> R.string.backup_wrong_passphrase
    is InvalidPortableBackupException -> R.string.backup_unreadable
    else -> R.string.backup_not_restored
}
