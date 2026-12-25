package de.lunara.app.ui.today

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.data.remote.dto.PredictionDto
import de.lunara.app.ui.components.Label
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.QuietPanel
import de.lunara.app.ui.components.TextLink
import de.lunara.app.ui.components.Title
import de.lunara.app.ui.components.tighten
import de.lunara.app.ui.cycle.CycleStrip
import de.lunara.app.ui.cycle.DayMark
import de.lunara.app.ui.cycle.DayPosition
import de.lunara.app.ui.cycle.RecordedPeriod
import de.lunara.app.ui.cycle.currentCycle
import de.lunara.app.ui.cycle.cycleDayOf
import de.lunara.app.ui.cycle.daysSinceLastStart
import de.lunara.app.ui.cycle.ongoingPeriod
import de.lunara.app.ui.cycle.periodOn
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.theme.LunaraType
import java.time.LocalDate

/**
 * The headline of the day and the strip below it. While somebody explores the
 * strip, the headline shows the chosen day instead of today.
 */
@Composable
internal fun CycleReadout(
    today: LocalDate,
    periods: List<RecordedPeriod>,
    prediction: PredictionDto?,
    expectedStart: ClosedRange<LocalDate>?,
    dates: DateText,
    modifier: Modifier = Modifier,
    /** One more line about today, for example the estimated phase. */
    more: String? = null,
) {
    var explored by rememberSaveable { mutableStateOf<String?>(null) }
    val strip = currentCycle(periods, prediction, today, expectedStart)?.takeIf { it.size > 1 }
    val chosen = strip?.firstOrNull { it.date.toString() == explored && it.position != DayPosition.TODAY }
    val date = chosen?.date ?: today
    QuietPanel(modifier, spacing = 0.dp, topGap = 0.dp) {
        Row(Modifier.fillMaxWidth()) {
            Label(dates.weekday(date), Modifier.weight(1f).alignByBaseline(), heading = false)
            if (chosen != null) {
                TextLink(
                    stringResource(R.string.today),
                    { explored = null },
                    Modifier.alignByBaseline().tighten(12.dp).testTag("strip-today"),
                )
            }
        }
        Title(headline(periods, date, today), Modifier.padding(top = 2.dp, bottom = 6.dp).testTag("cycle-day"))
        // Two lines are always kept free, so that the strip stays under the finger that moves along it.
        Column(Modifier.heightIn(min = if (strip == null) 0.dp else twoLines())) {
            if (chosen == null) {
                Muted(lastPeriod(periods, today, dates))
                more?.let { Muted(it) }
            } else {
                Muted(stringResource(chosen.mark.text()))
            }
        }
        if (strip != null) {
            CycleStrip(
                days = strip,
                shown = strip.indexOfFirst { it.date == date },
                dates = dates,
                describe = { day ->
                    "${dates.weekday(day.date)}, ${stringResource(R.string.cycle_day, day.cycleDay)}, ${stringResource(day.mark.text())}"
                },
                onShow = { explored = strip[it].date.toString() },
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun twoLines() = with(LocalDensity.current) { (LunaraType.body.lineHeight * 2).toDp() }

@Composable
private fun headline(periods: List<RecordedPeriod>, date: LocalDate, today: LocalDate): String {
    val day = cycleDayOf(periods, date)
    if (day != null) return stringResource(R.string.cycle_day, day)
    val since = daysSinceLastStart(periods, today) ?: 0
    return pluralStringResource(R.plurals.days_since_period, since, since)
}

@Composable
private fun lastPeriod(periods: List<RecordedPeriod>, today: LocalDate, dates: DateText): String {
    ongoingPeriod(periods, today)?.let { ongoing ->
        return if (ongoing.start == today) {
            stringResource(R.string.period_started_today)
        } else {
            stringResource(R.string.period_since, dates.weekday(ongoing.start))
        }
    }
    val latest = periodOn(periods, today, today) ?: periods.filter { it.start <= today }.maxBy { it.start }
    val end = latest.end ?: return stringResource(R.string.last_period_start, dates.day(latest.start))
    return stringResource(R.string.last_period_range, dates.range(latest.start, end))
}

@StringRes
private fun DayMark?.text(): Int = when (this) {
    DayMark.RECORDED -> R.string.day_recorded
    DayMark.ASSUMED -> R.string.day_assumed
    DayMark.EXPECTED -> R.string.day_start_possible
    DayMark.FERTILE -> R.string.day_fertile
    null -> R.string.day_without_period
}
