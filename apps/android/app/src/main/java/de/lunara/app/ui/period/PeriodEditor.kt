package de.lunara.app.ui.period

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.components.Actions
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.ConfirmDialog
import de.lunara.app.ui.components.ErrorText
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraDialog
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.TextLink
import de.lunara.app.ui.components.hasLargeText
import de.lunara.app.ui.components.tighten
import de.lunara.app.ui.cycle.DayMark
import de.lunara.app.ui.cycle.DayReader
import de.lunara.app.ui.cycle.MonthDays
import de.lunara.app.ui.cycle.MonthGrid
import de.lunara.app.ui.cycle.PeriodProblem
import de.lunara.app.ui.cycle.RecordedPeriod
import de.lunara.app.ui.cycle.periodOn
import de.lunara.app.ui.cycle.periodProblem
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.format.rememberDateText
import de.lunara.app.ui.theme.ControlShape
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType
import java.time.LocalDate
import java.time.YearMonth

private val DraftSaver = listSaver<PeriodDraft, String>(
    save = { listOf(it.start?.toString().orEmpty(), it.end?.toString().orEmpty(), it.choosing.name) },
    restore = { (start, end, choosing) -> PeriodDraft(start.toDate(), end.toDate(), Boundary.valueOf(choosing)) },
)

private fun String.toDate(): LocalDate? = ifEmpty { null }?.let(LocalDate::parse)

/** Records a period from any day, corrects it or removes it. */
@Composable
internal fun PeriodEditor(
    /** Null for a new entry. */
    period: RecordedPeriod?,
    periods: List<RecordedPeriod>,
    today: LocalDate,
    busy: Boolean,
    /** Why the entry could not be saved or deleted. */
    @StringRes problem: Int?,
    onSave: (start: LocalDate, end: LocalDate?) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    if (period != null && confirming) {
        ConfirmDialog(
            title = stringResource(R.string.delete_period_title),
            text = stringResource(R.string.delete_period_help),
            confirm = stringResource(R.string.delete),
            onConfirm = onDelete,
            onDismiss = { confirming = false },
            dismiss = stringResource(R.string.keep),
            enabled = !busy,
            problem = problem?.let { stringResource(it) },
        )
        return
    }
    var draft by rememberSaveable(period?.id, stateSaver = DraftSaver) { mutableStateOf(PeriodDraft.of(period)) }
    LunaraDialog(
        title = stringResource(if (period == null) R.string.add_period else R.string.edit_period),
        onDismiss = onDismiss,
        modifier = Modifier.testTag("period-editor"),
        hasInput = draft != PeriodDraft.of(period),
    ) {
        PeriodForm(
            draft = draft,
            onChange = { draft = it },
            others = periods.filter { it.id != period?.id },
            today = today,
            busy = busy,
            onSave = onSave,
            onDelete = { confirming = true }.takeIf { period != null },
            refusal = problem?.let { stringResource(it) },
        )
    }
}

@Composable
internal fun PeriodForm(
    draft: PeriodDraft,
    onChange: (PeriodDraft) -> Unit,
    others: List<RecordedPeriod>,
    today: LocalDate,
    busy: Boolean,
    onSave: (start: LocalDate, end: LocalDate?) -> Unit,
    onDelete: (() -> Unit)?,
    refusal: String? = null,
) {
    val dates = rememberDateText(today)
    val problem = draft.start?.let { periodProblem(it, draft.end, others, today) }
    Boundaries(draft, dates) { onChange(draft.copy(choosing = it)) }
    DayPicker(draft, onChange, others, today, dates)
    if (draft.start != null && draft.end == null) {
        Muted(stringResource(R.string.last_day_help), style = LunaraType.small)
    } else if (draft.end != null) {
        TextLink(
            stringResource(R.string.clear_last_day),
            { onChange(draft.withoutEnd()) },
            Modifier.tighten(10.dp).testTag("period-end-clear"),
            style = LunaraType.small,
        )
    }
    (problem?.let { stringResource(it.text()) } ?: refusal)?.let { ErrorText(it) }
    Actions {
        LunaraButton(
            stringResource(R.string.save),
            { draft.start?.let { onSave(it, draft.end) } },
            Modifier.testTag("period-save"),
            ButtonKind.PRIMARY,
            enabled = draft.start != null && problem == null && !busy,
        )
        onDelete?.let {
            LunaraButton(stringResource(R.string.delete_period), it, Modifier.testTag("period-delete"), ButtonKind.QUIET_DANGER, enabled = !busy)
        }
    }
}

/** First and last day next to each other. The framed one is set by the next tap in the calendar. */
@Composable
private fun Boundaries(draft: PeriodDraft, dates: DateText, onChoose: (Boundary) -> Unit) {
    val fields = listOf(
        Triple(Boundary.START, R.string.first_day, draft.start?.let { dates.day(it, short = true) } ?: stringResource(R.string.pick_day)),
        Triple(Boundary.END, R.string.last_day, draft.end?.let { dates.day(it, short = true) } ?: stringResource(R.string.end_open)),
    )
    if (hasLargeText()) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            fields.forEach { (boundary, label, value) -> BoundaryField(label, value, draft.choosing == boundary) { onChoose(boundary) } }
        }
    } else {
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            fields.forEach { (boundary, label, value) ->
                BoundaryField(label, value, draft.choosing == boundary, Modifier.weight(1f)) { onChoose(boundary) }
            }
        }
    }
}

@Composable
private fun BoundaryField(@StringRes label: Int, value: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = LunaraTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .clip(ControlShape)
            .selectable(active, role = Role.RadioButton, onClick = onClick)
            .background(colors.raised)
            .border(if (active) 2.dp else 1.dp, if (active) colors.ink else colors.edge, ControlShape)
            .heightIn(min = 60.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Muted(stringResource(label), style = LunaraType.small)
        Text(value, style = LunaraType.strong)
    }
}

@Composable
private fun DayPicker(draft: PeriodDraft, onChange: (PeriodDraft) -> Unit, others: List<RecordedPeriod>, today: LocalDate, dates: DateText) {
    val thisMonth = YearMonth.from(today)
    var shownMonth by rememberSaveable { mutableStateOf((draft.start?.let(YearMonth::from) ?: thisMonth).toString()) }
    val chosen = draft.start?.let { RecordedPeriod("", it, draft.end) }
    val reader = remember(chosen, others, today) { DayReader(others + listOfNotNull(chosen), null, today) }
    MonthGrid(
        month = YearMonth.parse(shownMonth),
        lastMonth = thisMonth,
        today = today,
        dates = dates,
        days = MonthDays(
            mark = { reader[it].mark },
            describe = { day ->
                listOfNotNull(
                    dates.weekday(day, year = true),
                    when (reader[day].mark) {
                        DayMark.RECORDED -> stringResource(R.string.day_recorded)
                        DayMark.ASSUMED -> stringResource(R.string.day_assumed)
                        else -> null
                    },
                ).joinToString(", ")
            },
            selected = if (draft.choosing == Boundary.START) draft.start else draft.end,
            enabled = { day -> day <= today && periodOn(others, day, today) == null },
            onSelect = { onChange(draft.pick(it)) },
        ),
        onMonth = { shownMonth = it.toString() },
    )
}

@StringRes
private fun PeriodProblem.text(): Int = when (this) {
    PeriodProblem.START_IN_FUTURE -> R.string.problem_start_in_future
    PeriodProblem.END_BEFORE_START -> R.string.problem_end_before_start
    PeriodProblem.END_IN_FUTURE -> R.string.problem_end_in_future
    PeriodProblem.OVERLAP -> R.string.problem_overlap
}
