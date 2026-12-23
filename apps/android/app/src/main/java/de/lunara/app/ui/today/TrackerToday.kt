package de.lunara.app.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.core.model.PeriodEndPolicy
import de.lunara.app.data.remote.dto.PredictionDto
import de.lunara.app.ui.components.Actions
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.Label
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.Notice
import de.lunara.app.ui.components.Page
import de.lunara.app.ui.components.Section
import de.lunara.app.ui.components.SectionHead
import de.lunara.app.ui.components.TextLink
import de.lunara.app.ui.components.Title
import de.lunara.app.ui.components.tighten
import de.lunara.app.ui.cycle.CycleBars
import de.lunara.app.ui.cycle.Forecast
import de.lunara.app.ui.cycle.LifePhase
import de.lunara.app.ui.cycle.RecordedPeriod
import de.lunara.app.ui.cycle.currentFertileWindow
import de.lunara.app.ui.cycle.cycleLengths
import de.lunara.app.ui.cycle.forecastOf
import de.lunara.app.ui.cycle.ongoingPeriod
import de.lunara.app.ui.cycle.periodOn
import de.lunara.app.ui.cycle.periodProblem
import de.lunara.app.ui.cycle.periodWithAssumedEnd
import de.lunara.app.ui.cycle.recordedCycles
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.format.rememberDateText
import de.lunara.app.ui.period.PeriodActions
import de.lunara.app.ui.theme.LunaraType
import java.time.LocalDate

private const val RECENT_CYCLES = 6

@Immutable
data class TrackerTodayState(
    val today: LocalDate,
    val periods: List<RecordedPeriod>,
    val prediction: PredictionDto?,
    val lifePhase: LifePhase? = null,
    /** Changes the server does not know yet, so its estimate would be out of date. */
    val pendingChanges: Boolean = false,
    val log: DayLog = DayLog(),
    val question: CheckIn? = null,
    val partnerName: String? = null,
    val online: Boolean = true,
    val busy: Boolean = false,
    /** The period whose missing end was left open on purpose. */
    val leftOpen: String? = null,
    /** Without a server, a backup may be waiting to be opened. */
    val withoutServer: Boolean = false,
)

interface TrackerTodayActions : PeriodActions {
    fun leaveEndOpen(id: String)
    fun editLog()
    fun answer(question: String, text: String)
    fun dismiss(question: String)
    fun openHistory()
    fun openCycleSettings()
    fun openImport()
}

@Composable
internal fun TrackerToday(state: TrackerTodayState, actions: TrackerTodayActions, modifier: Modifier = Modifier) {
    val dates = rememberDateText(state.today)
    Page(modifier.testTag("tracker-dashboard")) {
        state.question?.let { question ->
            ReceivedQuestion(
                question,
                state.partnerName,
                dates,
                state.online,
                state.busy,
                onAnswer = { actions.answer(question.id, it) },
                onDismiss = { actions.dismiss(question.id) },
                Modifier.padding(bottom = 28.dp),
            )
        }
        if (state.periods.any { it.start <= state.today }) {
            Cycle(state, dates, actions)
        } else {
            FirstEntry(state, dates, actions)
        }
    }
}

@Composable
private fun Cycle(state: TrackerTodayState, dates: DateText, actions: TrackerTodayActions) {
    val (today, periods, prediction) = state
    val forecast = forecastOf(prediction, periods, today, state.pendingChanges, state.lifePhase)
    CycleReadout(today, periods, prediction, (forecast as? Forecast.Range)?.start, dates)
    periodWithAssumedEnd(periods, today)?.takeIf { it.id != state.leftOpen }?.let { period ->
        OpenEnd(period, dates, actions, Modifier.padding(top = 24.dp))
    }
    TodayActions(periods, today, actions, Modifier.padding(top = 20.dp))
    val fertile = currentFertileWindow(prediction, today, state.pendingChanges)
    if (forecast != Forecast.None || fertile != null) {
        Section(spacing = 24.dp) {
            ForecastFact(forecast, today, dates, onSettings = actions::openCycleSettings)
            fertile?.let { FertilityFact(it, dates) }
        }
    }
    DayLogSection(state.log, actions::editLog)
    RecentCycles(periods, today, dates, actions)
    Muted(stringResource(R.string.forecast_limits), Modifier.padding(top = 28.dp), LunaraType.small)
}

@Composable
private fun FirstEntry(state: TrackerTodayState, dates: DateText, actions: TrackerTodayActions) {
    Label(dates.weekday(state.today), heading = false)
    Title(stringResource(R.string.no_periods), Modifier.padding(top = 2.dp, bottom = 10.dp))
    Muted(stringResource(R.string.no_periods_help))
    Actions(Modifier.padding(top = 20.dp)) {
        LunaraButton(
            stringResource(R.string.period_starts_today),
            { actions.startPeriod(state.today) },
            Modifier.testTag("period-start"),
            ButtonKind.PRIMARY,
        )
        LunaraButton(stringResource(R.string.another_day), { actions.editPeriod(null) }, kind = ButtonKind.QUIET)
    }
    Column(Modifier.padding(top = 20.dp)) {
        Muted(stringResource(if (state.withoutServer) R.string.import_hint_local else R.string.import_hint))
        TextLink(stringResource(R.string.import_hint_link), actions::openImport, Modifier.tighten(8.dp))
    }
    DayLogSection(state.log, actions::editLog)
}

/** The one entry that makes sense today comes first, everything else opens the editor. */
@Composable
private fun TodayActions(periods: List<RecordedPeriod>, today: LocalDate, actions: TrackerTodayActions, modifier: Modifier) {
    val ongoing = ongoingPeriod(periods, today)
    val current = ongoing ?: periodOn(periods, today, today)
    Actions(modifier) {
        if (current == null) {
            LunaraButton(
                stringResource(R.string.period_starts_today),
                { actions.startPeriod(today) },
                Modifier.testTag("period-start"),
                ButtonKind.PRIMARY,
                enabled = periodProblem(today, null, periods, today) == null,
            )
            LunaraButton(stringResource(R.string.another_day), { actions.editPeriod(null) }, kind = ButtonKind.QUIET)
        } else {
            val canEnd = current === ongoing && current.start < today
            if (canEnd) {
                LunaraButton(
                    stringResource(R.string.period_ends_today),
                    { actions.endPeriod(current.id, today) },
                    Modifier.testTag("period-end"),
                    ButtonKind.PRIMARY,
                )
            }
            LunaraButton(
                stringResource(R.string.edit_entry),
                { actions.editPeriod(current) },
                Modifier.testTag("period-edit"),
                if (canEnd) ButtonKind.QUIET else ButtonKind.SECONDARY,
            )
        }
    }
}

/** Without a recorded end five days are assumed. One tap turns the assumption into an entry. */
@Composable
private fun OpenEnd(period: RecordedPeriod, dates: DateText, actions: TrackerTodayActions, modifier: Modifier) {
    val assumedEnd = PeriodEndPolicy.overlapEnd(period.start, null)
    Notice(modifier.testTag("period-open-end")) {
        Text(stringResource(R.string.open_end_question, dates.day(assumedEnd)))
        Actions {
            LunaraButton(stringResource(R.string.open_end_yes), { actions.endPeriod(period.id, assumedEnd) })
            LunaraButton(stringResource(R.string.another_day), { actions.editPeriod(period) })
            LunaraButton(stringResource(R.string.open_end_leave), { actions.leaveEndOpen(period.id) }, kind = ButtonKind.QUIET)
        }
    }
}

/** What was noted about a day, or the invitation to do so. */
@Composable
internal fun DayLogSection(log: DayLog, onEdit: () -> Unit, modifier: Modifier = Modifier, ofToday: Boolean = true) {
    Section(modifier.testTag("today-log"), spacing = if (log.isEmpty) 12.dp else 4.dp) {
        if (log.isEmpty) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Label(stringResource(R.string.day_log))
                Muted(stringResource(if (ofToday) R.string.day_log_empty else R.string.day_log_empty_past))
            }
            LunaraButton(stringResource(R.string.day_log_add), onEdit)
        } else {
            SectionHead(stringResource(R.string.day_log), stringResource(R.string.edit), onEdit)
            DayLogRows(log, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun RecentCycles(periods: List<RecordedPeriod>, today: LocalDate, dates: DateText, actions: TrackerTodayActions) {
    val cycles = recordedCycles(periods, today).take(RECENT_CYCLES)
    if (cycles.size < 2) return
    Section(spacing = 12.dp) {
        SectionHead(stringResource(R.string.recent_cycles), stringResource(R.string.show_all), actions::openHistory)
        CycleBars(cycles, cycleLengths(periods, today)?.median, today, dates, onSelect = actions::editPeriod)
    }
}
