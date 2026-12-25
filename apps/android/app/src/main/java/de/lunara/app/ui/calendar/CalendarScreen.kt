package de.lunara.app.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.data.remote.dto.PredictionDto
import de.lunara.app.ui.components.Actions
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.Label
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.Page
import de.lunara.app.ui.components.QuietPanel
import de.lunara.app.ui.cycle.DayMark
import de.lunara.app.ui.cycle.DayReader
import de.lunara.app.ui.cycle.DayStatus
import de.lunara.app.ui.cycle.Legend
import de.lunara.app.ui.cycle.MonthDays
import de.lunara.app.ui.cycle.MonthGrid
import de.lunara.app.ui.cycle.RecordedPeriod
import de.lunara.app.ui.cycle.cycleDayOf
import de.lunara.app.ui.cycle.ongoingPeriod
import de.lunara.app.ui.cycle.periodOn
import de.lunara.app.ui.cycle.periodProblem
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.format.rememberDateText
import de.lunara.app.ui.partner.CalendarNotice
import de.lunara.app.ui.period.PeriodActions
import de.lunara.app.ui.theme.LunaraType
import de.lunara.app.ui.today.DayLog
import de.lunara.app.ui.today.DayLogSection
import java.time.LocalDate
import java.time.YearMonth

/** Nothing is recorded or estimated further ahead than this. */
private const val MONTHS_AHEAD = 12L

@Immutable
data class CalendarState(
    val today: LocalDate,
    val periods: List<RecordedPeriod>,
    val prediction: PredictionDto?,
    /** Null for a partner, who never sees more than the entry of today. */
    val logs: Map<LocalDate, DayLog>? = null,
    val notices: List<CalendarNotice> = emptyList(),
) {
    /** A partner who sees no periods cannot tell whether there are none or whether they are not shared. */
    val knowsEveryPeriod: Boolean get() = logs != null || periods.isNotEmpty()
}

interface CalendarActions : PeriodActions {
    fun editLog(date: LocalDate)
}

/** @param actions null for a partner, who can look at everything here and change nothing. */
@Composable
internal fun CalendarScreen(state: CalendarState, actions: CalendarActions?, modifier: Modifier = Modifier) {
    val (today, periods, prediction) = state
    val dates = rememberDateText(today)
    val days = remember(state) { DayReader(periods, prediction, today) }
    val thisMonth = YearMonth.from(today)
    var shownMonth by rememberSaveable { mutableStateOf<String?>(null) }
    var chosenDay by rememberSaveable { mutableStateOf<String?>(null) }
    val month = shownMonth?.let(YearMonth::parse) ?: thisMonth
    val selected = chosenDay?.let(LocalDate::parse)
    val day = selected ?: today.takeIf { month == thisMonth }
    Page(modifier.testTag("calendar-screen")) {
        MonthGrid(
            month = month,
            lastMonth = thisMonth.plusMonths(MONTHS_AHEAD),
            today = today,
            dates = dates,
            days = MonthDays(
                mark = { days[it].mark },
                describe = { describe(it, state, days[it], dates) },
                selected = selected,
                onSelect = { chosenDay = it.toString() },
            ),
            onMonth = {
                shownMonth = it.takeUnless(thisMonth::equals)?.toString()
                chosenDay = null
            },
        )
        Legend(days, Modifier.padding(top = 16.dp))
        QuietPanel(Modifier.testTag("calendar-day"), spacing = 8.dp) {
            if (day == null) Muted(stringResource(R.string.choose_day)) else DayPanel(day, state, days[day], dates, actions)
            if (state.notices.isNotEmpty()) {
                Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.notices.forEach { Muted(stringResource(it.text), style = LunaraType.small) }
                }
            }
        }
        if (actions != null && state.logs != null && day != null && day <= today) {
            DayLogSection(state.logs[day] ?: DayLog(), onEdit = { actions.editLog(day) }, ofToday = day == today)
        }
    }
}

/** All that is known about a day. A recorded entry does not hide an overlapping estimate. */
@Composable
private fun DayStatus.texts(knowsEveryPeriod: Boolean): List<String> = listOfNotNull(
    when (bleeding) {
        DayMark.RECORDED -> stringResource(R.string.day_recorded)
        DayMark.ASSUMED -> stringResource(R.string.day_assumed)
        else -> null
    },
    if (expected) stringResource(R.string.day_expected) else null,
    if (fertile) stringResource(R.string.day_fertile) else null,
).ifEmpty { if (knowsEveryPeriod) listOf(stringResource(R.string.day_without_period)) else emptyList() }

@Composable
private fun describe(date: LocalDate, state: CalendarState, status: DayStatus, dates: DateText): String {
    val (today, periods) = state
    val cycleDay = cycleDayOf(periods, date)?.takeIf { date <= today }
    return listOfNotNull(
        dates.weekday(date, year = true),
        cycleDay?.let { stringResource(R.string.cycle_day, it) },
        *status.texts(state.knowsEveryPeriod).toTypedArray(),
        if (date == today) stringResource(R.string.today) else null,
    ).joinToString(", ")
}

@Composable
private fun DayPanel(date: LocalDate, state: CalendarState, status: DayStatus, dates: DateText, actions: CalendarActions?) {
    val (today, periods) = state
    val period = periodOn(periods, date, today)
    Label(dates.weekday(date, year = date.year != today.year))
    if (date <= today) {
        cycleDayOf(periods, date)?.let { Text(stringResource(R.string.cycle_day, it), style = LunaraType.value) }
    }
    status.texts(state.knowsEveryPeriod).forEach { Text(it) }
    if (period != null) {
        Muted(
            period.end?.let { stringResource(R.string.period_range, dates.range(period.start, it)) }
                ?: stringResource(R.string.period_open, dates.day(period.start)),
        )
    }
    if (status.fertile) Muted(stringResource(R.string.fertility_limits), Modifier.padding(top = 4.dp), LunaraType.small)
    if (actions != null && (period != null || periodProblem(date, null, periods, today) == null)) {
        DayActions(date, period, state, actions)
    }
}

@Composable
private fun DayActions(date: LocalDate, period: RecordedPeriod?, state: CalendarState, actions: CalendarActions) {
    val (today, periods) = state
    Actions(Modifier.padding(top = 16.dp)) {
        if (period == null) {
            LunaraButton(
                stringResource(if (date == today) R.string.period_starts_today else R.string.period_starts_here),
                { actions.startPeriod(date) },
                Modifier.testTag("calendar-start"),
                ButtonKind.PRIMARY,
            )
        } else {
            if (date == today && date > period.start && period.id == ongoingPeriod(periods, today)?.id) {
                LunaraButton(
                    stringResource(R.string.period_ends_today),
                    { actions.endPeriod(period.id, date) },
                    Modifier.testTag("calendar-end"),
                    ButtonKind.PRIMARY,
                )
            }
            LunaraButton(stringResource(R.string.edit_entry), { actions.editPeriod(period) }, Modifier.testTag("calendar-edit"))
        }
    }
}
