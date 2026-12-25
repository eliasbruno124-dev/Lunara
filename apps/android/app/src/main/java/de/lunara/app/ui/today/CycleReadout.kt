package de.lunara.app.ui.today

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.components.Label
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.QuietPanel
import de.lunara.app.ui.components.TextLink
import de.lunara.app.ui.components.Title
import de.lunara.app.ui.cycle.RecordedPeriod
import de.lunara.app.ui.cycle.cycleDayOf
import de.lunara.app.ui.cycle.daysSinceLastStart
import de.lunara.app.ui.cycle.ongoingPeriod
import de.lunara.app.ui.cycle.periodOn
import de.lunara.app.ui.format.DateText
import java.time.LocalDate

/** Today's briefing never changes its date; dates are explored in Calendar. */
@Composable
internal fun CycleReadout(
    today: LocalDate,
    periods: List<RecordedPeriod>,
    dates: DateText,
    onCalendar: () -> Unit,
    modifier: Modifier = Modifier,
    more: String? = null,
) {
    QuietPanel(modifier, spacing = 0.dp, topGap = 0.dp) {
        Label(dates.weekday(today), heading = false)
        Title(headline(periods, today, today), Modifier.padding(top = 2.dp, bottom = 6.dp).testTag("cycle-day"))
        Muted(lastPeriod(periods, today, dates))
        more?.let { Muted(it) }
        TextLink(stringResource(R.string.open_calendar), onCalendar, Modifier.padding(top = 8.dp).testTag("today-open-calendar"))
    }
}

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
