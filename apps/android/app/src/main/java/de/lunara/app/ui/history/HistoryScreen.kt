package de.lunara.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.components.Actions
import de.lunara.app.ui.components.Label
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.Page
import de.lunara.app.ui.components.Section
import de.lunara.app.ui.components.QuietPanel
import de.lunara.app.ui.components.Title
import de.lunara.app.ui.cycle.CycleBars
import de.lunara.app.ui.cycle.DayReader
import de.lunara.app.ui.cycle.Legend
import de.lunara.app.ui.cycle.LengthSummary
import de.lunara.app.ui.cycle.RecordedPeriod
import de.lunara.app.ui.cycle.bleedingLengths
import de.lunara.app.ui.cycle.cycleLengths
import de.lunara.app.ui.cycle.recordedCycles
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.format.rememberDateText
import de.lunara.app.ui.theme.LunaraType
import java.time.LocalDate

@Immutable
data class HistoryState(val today: LocalDate, val periods: List<RecordedPeriod>)

/** @param onEdit null for a partner. Called without a period to record a new one. */
@Composable
internal fun HistoryScreen(state: HistoryState, onEdit: ((RecordedPeriod?) -> Unit)?, modifier: Modifier = Modifier) {
    val (today, periods) = state
    val dates = rememberDateText(today)
    val cycles = recordedCycles(periods, today)
    val lengths = cycleLengths(periods, today)
    val bleeding = bleedingLengths(periods, today)
    Page(modifier.testTag("history-screen")) {
        if (onEdit == null) {
            Title(stringResource(R.string.history))
        } else {
            Actions(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Title(stringResource(R.string.history))
                LunaraButton(stringResource(R.string.add_period), { onEdit(null) }, Modifier.testTag("period-add"))
            }
        }
        if (lengths != null || bleeding != null) {
            QuietPanel(spacing = 24.dp) {
                lengths?.let { Length(stringResource(R.string.cycle_length), it, dates) }
                bleeding?.let { Length(stringResource(R.string.bleeding_length), it, dates) }
            }
        }
        if (cycles.isEmpty()) {
            Muted(
                stringResource(if (onEdit != null) R.string.history_empty else R.string.history_empty_partner),
                Modifier.padding(top = 16.dp),
            )
        } else {
            Section {
                Label(stringResource(R.string.history_chart))
                Muted(stringResource(R.string.history_chart_help), style = LunaraType.small)
                Legend(DayReader(periods, null, today))
                if (onEdit != null) Muted(stringResource(R.string.history_edit_hint), style = LunaraType.small)
                CycleBars(cycles, lengths?.median, today, dates, onSelect = onEdit)
            }
            Muted(stringResource(R.string.history_help), Modifier.padding(top = 24.dp), LunaraType.small)
        }
    }
}

/** The middle value, because a single unusual cycle would distort an average. */
@Composable
private fun Length(label: String, summary: LengthSummary, dates: DateText) {
    val (count, median, shortest, longest) = summary
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Label(label)
        Text(typicalDays(median, dates), style = LunaraType.value)
        Muted(
            if (shortest == longest) {
                pluralStringResource(R.plurals.length_equal, count, count)
            } else {
                stringResource(R.string.length_range, count, shortest, longest)
            },
        )
    }
}

/** "28,5 Tage". Android chooses the plural by whole numbers, so only a single day counts as one. */
@Composable
internal fun typicalDays(days: Double, dates: DateText): String =
    pluralStringResource(R.plurals.typical_value, if (days == 1.0) 1 else 2, dates.number(days))
