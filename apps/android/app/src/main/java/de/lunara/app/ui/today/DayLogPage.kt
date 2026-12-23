package de.lunara.app.ui.today

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.ConfirmDialog
import de.lunara.app.ui.components.ErrorText
import de.lunara.app.ui.components.Gutter
import de.lunara.app.ui.components.IconAction
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraIcons
import de.lunara.app.ui.components.Page
import de.lunara.app.ui.components.PageWidth
import de.lunara.app.ui.components.Rule
import de.lunara.app.ui.components.tighten
import de.lunara.app.ui.format.rememberDateText
import de.lunara.app.ui.theme.LunaraTheme
import java.time.LocalDate

@Immutable
data class DayLogState(
    val date: LocalDate,
    val today: LocalDate,
    /** What is on this device. */
    val saved: DayLog,
    val readers: LogReaders? = null,
    val saving: Boolean = false,
    @param:StringRes val problem: Int? = null,
)

/** What survives when Android restarts the screen in the middle of an entry. */
private val DayLogSaver = listSaver<DayLog, Any?>(
    save = { log -> listOf(log.flow?.name, log.pain, log.mood, log.energy, log.sleep, log.note, ArrayList(log.symptoms)) },
    restore = { saved ->
        DayLog(
            flow = FlowLevel.of(saved[0] as String?),
            pain = saved[1] as Int?,
            mood = saved[2] as String?,
            energy = saved[3] as Int?,
            sleep = saved[4] as Int?,
            note = saved[5] as String?,
            symptoms = (saved[6] as List<*>).map { it as String },
        )
    },
)

/**
 * One day on a page of its own. Saving stays in reach at the bottom, and nothing that was
 * entered is dropped without asking.
 */
@Composable
internal fun DayLogPage(
    state: DayLogState,
    onSave: (opened: DayLog, log: DayLog) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** Lets the system gesture for going back ask the same question. */
    onLeave: @Composable (leave: () -> Unit) -> Unit = {},
) {
    // Another device may write about the same day while this page is open. What it opened with
    // tells apart what was changed here.
    val opened by rememberSaveable(stateSaver = DayLogSaver) { mutableStateOf(state.saved) }
    var draft by rememberSaveable(stateSaver = DayLogSaver) { mutableStateOf(state.saved) }
    var symptom by rememberSaveable { mutableStateOf("") }
    var asking by rememberSaveable { mutableStateOf(false) }
    // A symptom somebody typed belongs to the entry, even if they never tapped "Add".
    val log = draft.withSymptom(symptom)
    val changed = log != opened
    val leave = { if (changed && !state.saving) asking = true else onClose() }
    onLeave(leave)

    Column(modifier.fillMaxSize().testTag("day-log")) {
        Page(Modifier.weight(1f)) {
            IconAction(LunaraIcons.Close, stringResource(R.string.close), leave, Modifier.offset(x = (-12).dp).tighten(12.dp))
            DayLogEditor(
                state.date,
                draft,
                { draft = it },
                symptom,
                { symptom = it },
                rememberDateText(state.today),
                Modifier.padding(top = 20.dp),
                state.readers,
            )
        }
        Rule()
        Box(Modifier.fillMaxWidth().background(LunaraTheme.colors.paper), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = PageWidth + Gutter * 2).padding(horizontal = Gutter, vertical = 12.dp)) {
                state.problem?.let { ErrorText(stringResource(it), Modifier.padding(bottom = 12.dp)) }
                LunaraButton(
                    stringResource(R.string.save),
                    { onSave(opened, log) },
                    Modifier.fillMaxWidth().testTag("today-log-save"),
                    ButtonKind.PRIMARY,
                    enabled = changed && !state.saving,
                )
            }
        }
    }
    if (asking) {
        ConfirmDialog(
            title = stringResource(R.string.discard_log_title),
            text = stringResource(R.string.discard_log_help),
            confirm = stringResource(R.string.discard_log),
            onConfirm = { asking = false; onClose() },
            onDismiss = { asking = false },
            modifier = Modifier.testTag("day-log-discard"),
            dismiss = stringResource(R.string.keep_editing),
        )
    }
}
