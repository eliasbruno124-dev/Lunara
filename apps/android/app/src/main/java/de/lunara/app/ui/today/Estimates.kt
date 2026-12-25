package de.lunara.app.ui.today

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import de.lunara.app.R
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.Label
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.cycle.Forecast
import de.lunara.app.ui.cycle.daysBetween
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.theme.LunaraType
import java.time.LocalDate

/**
 * The next expected start. [onSettings] is only set for the person who tracks,
 * they also learn why there is no estimate and what they can do about it.
 */
@Composable
internal fun ForecastFact(forecast: Forecast, today: LocalDate, dates: DateText, onSettings: (() -> Unit)?, modifier: Modifier = Modifier) {
    if (forecast == Forecast.None) return
    Column(modifier.fillMaxWidth().testTag("forecast")) {
        Label(stringResource(R.string.next_period))
        when (forecast) {
            is Forecast.Range -> {
                Muted(stringResource(R.string.estimate_label), style = LunaraType.small)
                Text(dates.range(forecast.start), style = LunaraType.value)
                Muted("${whenItStarts(forecast.start, today, dates)} ${basis(forecast)}")
            }
            Forecast.Recalculating -> Muted(stringResource(R.string.forecast_recalculating))
            Forecast.Overdue ->
                Muted(stringResource(if (onSettings == null) R.string.forecast_overdue_partner else R.string.forecast_overdue))
            Forecast.TooFewEntries -> {
                Muted(stringResource(R.string.forecast_too_few))
                onSettings?.let { LunaraButton(stringResource(R.string.enter_typical_length), it, kind = ButtonKind.QUIET) }
            }
            is Forecast.TooIrregular -> Muted(
                forecast.lengths?.let { stringResource(R.string.forecast_irregular, it.shortest, it.longest) }
                    ?: stringResource(R.string.forecast_irregular_short),
            )
            is Forecast.SwitchedOff -> {
                Muted(
                    forecast.mode?.let { stringResource(R.string.forecast_off_mode, stringResource(it.text)) }
                        ?: stringResource(R.string.forecast_off),
                )
                onSettings?.let { LunaraButton(stringResource(R.string.change_setting), it, kind = ButtonKind.QUIET) }
            }
            Forecast.None -> Unit
        }
    }
}

@Composable
private fun whenItStarts(start: ClosedRange<LocalDate>, today: LocalDate, dates: DateText): String {
    val from = daysBetween(today, start.start)
    val to = daysBetween(today, start.endInclusive)
    return when {
        to == 0 -> stringResource(R.string.can_start_last_day)
        from <= 0 -> stringResource(R.string.can_start_now, dates.day(start.endInclusive))
        from == to -> pluralStringResource(R.plurals.in_days, from, from)
        else -> stringResource(R.string.in_days_range, from, to)
    }
}

/** Names the basis, so that everybody can judge the estimate for themselves. */
@Composable
private fun basis(forecast: Forecast.Range): String {
    val (_, cycles, lengths, wide) = forecast
    val sentences = mutableListOf(
        when {
            cycles == 0 -> stringResource(R.string.basis_typical_length)
            lengths == null -> pluralStringResource(R.plurals.basis_cycles, cycles, cycles)
            lengths.shortest == lengths.longest ->
                pluralStringResource(R.plurals.basis_equal_cycles, cycles, cycles, lengths.longest.toString())
            else -> stringResource(R.string.basis_cycle_range, cycles, lengths.shortest, lengths.longest)
        },
    )
    if (cycles in 1..2) sentences += stringResource(R.string.basis_few_cycles)
    if (wide) sentences += stringResource(R.string.basis_wide)
    return sentences.joinToString(" ")
}

@Composable
internal fun FertilityFact(window: ClosedRange<LocalDate>, dates: DateText, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().testTag("fertile-window")) {
        Label(stringResource(R.string.fertile_window))
        Text(dates.range(window), style = LunaraType.valueSmall)
        Muted(stringResource(R.string.fertility_limits))
    }
}
