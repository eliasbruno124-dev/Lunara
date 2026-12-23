package de.lunara.app.ui.main

import androidx.compose.runtime.Immutable
import de.lunara.app.R
import de.lunara.app.data.repository.PeriodExportRepository
import de.lunara.app.data.repository.PeriodFileException
import de.lunara.app.data.repository.PeriodFileFormat
import de.lunara.app.data.repository.PeriodImportDraft
import de.lunara.app.data.repository.PeriodRepository
import de.lunara.app.data.repository.PeriodTransferIdentity
import de.lunara.app.data.repository.SessionBinding
import de.lunara.app.data.repository.SessionCredentialGate
import de.lunara.app.ui.settings.ImportState
import de.lunara.app.ui.settings.TransferActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate

@Immutable
data class TransferState(val import: ImportState = ImportState(), val exporting: Boolean = false)

/** Periods from a file and into one. A file from another app is only read after somebody has seen what it would add. */
class PeriodTransfer(
    private val owner: SessionBinding,
    private val gate: SessionCredentialGate,
    private val files: PeriodExportRepository,
    private val periods: PeriodRepository,
    private val visits: Visits,
    private val scope: CoroutineScope,
    private val messages: Messages,
    private val today: () -> LocalDate = LocalDate::now,
) : TransferActions {
    private val _state = MutableStateFlow(TransferState())
    val state: StateFlow<TransferState> = _state.asStateFlow()

    private var draft: PeriodImportDraft? = null

    override fun export(format: PeriodFileFormat) {
        if (_state.value.exporting) return
        _state.update { it.copy(exporting = true) }
        scope.attempt({ messages.show(R.string.export_failed) }) {
            try {
                val identity = identity()
                val file = NewFile("lunara-periods-${today()}.${format.extension}", format.mimeType)
                val chosen = visits.newFile.go(file) ?: return@attempt
                files.exportTo(chosen, format, identity, today())
                messages.show(R.string.export_saved)
            } finally {
                _state.update { it.copy(exporting = false) }
            }
        }
    }

    override fun chooseImport() = import {
        val identity = identity()
        val chosen = visits.existingFile.go(ANY_FILE)
        if (chosen != null) draft = files.preview(chosen, identity, today())
        ImportState(preview = draft?.plan?.summary)
    }

    override fun confirmImport() = import {
        val count = draft?.let { periods.importPeriodRanges(it, today()) } ?: 0
        draft = null
        if (count > 0) messages.showCount(R.plurals.import_done, count)
        ImportState()
    }

    override fun discardImport() {
        if (_state.value.import.busy) return
        draft = null
        _state.update { it.copy(import = ImportState()) }
    }

    private fun import(work: suspend () -> ImportState) {
        if (_state.value.import.busy) return
        _state.update { it.copy(import = ImportState(busy = true, preview = it.import.preview)) }
        scope.attempt({ failure ->
            draft = null
            show(ImportState(refused = true, problem = (failure as? PeriodFileException)?.problem))
        }) { show(work()) }
    }

    private fun show(import: ImportState) = _state.update { it.copy(import = import) }

    /** Taken before the file is chosen. Whoever signs in meanwhile gets none of it. */
    private fun identity() = PeriodTransferIdentity(owner.userId, owner.mode, owner.baseUrl, gate.snapshot())
}
