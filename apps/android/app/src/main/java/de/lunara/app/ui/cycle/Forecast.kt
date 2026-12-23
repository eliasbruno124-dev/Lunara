package de.lunara.app.ui.cycle

import androidx.compose.runtime.Immutable
import de.lunara.app.core.model.PeriodEndPolicy
import de.lunara.app.data.prediction.FertilityWindowPolicy
import de.lunara.app.data.remote.dto.PredictionDto
import java.time.LocalDate

/** What Lunara can say about the next period, and if nothing, why. */
@Immutable
sealed interface Forecast {
    data class Range(
        val start: ClosedRange<LocalDate>,
        val cycles: Int,
        val lengths: LengthSummary?,
        /** Enough cycles, but they differ so much that the range is wide. */
        val wide: Boolean,
    ) : Forecast

    /** Changes that are not sent yet would alter the result, the old one would mislead. */
    data object Recalculating : Forecast
    data object Overdue : Forecast
    data object TooFewEntries : Forecast
    data class TooIrregular(val lengths: LengthSummary?) : Forecast

    /** By a special mode, or by hand if [mode] is null. */
    data class SwitchedOff(val mode: LifePhase?) : Forecast

    /** Nothing is known, or a partner is not told more. */
    data object None : Forecast
}

fun forecastOf(
    prediction: PredictionDto?,
    periods: List<RecordedPeriod>,
    today: LocalDate,
    pendingChanges: Boolean = false,
    mode: LifePhase? = null,
): Forecast {
    val lengths = cycleLengths(periods, today)
    val start = expectedStart(prediction)
    val overdue = start != null && start.endInclusive < today
    if (start != null && !overdue && !pendingChanges) {
        val cycles = prediction?.basedOnCycleCount ?: 0
        return Forecast.Range(
            start = start,
            cycles = cycles,
            // Older entries may be missing here, then the numbers would contradict each other.
            lengths = lengths?.takeIf { it.count == cycles },
            wide = prediction?.confidence == "LOW" && cycles >= 3,
        )
    }
    if (pendingChanges) return Forecast.Recalculating
    if (overdue) return Forecast.Overdue
    return when (prediction?.takeUnless { it.available }?.reason) {
        "STALE_HISTORY" -> Forecast.Overdue
        "INSUFFICIENT_DATA" -> Forecast.TooFewEntries
        "UNRELIABLE_RANGE" -> Forecast.TooIrregular(lengths)
        "SPECIAL_MODE" -> Forecast.SwitchedOff(mode?.takeUnless { it == LifePhase.NONE })
        "PREDICTION_PAUSED" -> Forecast.SwitchedOff(mode = null)
        else -> Forecast.None
    }
}

/** The days on which the next period may start. */
private fun expectedStart(prediction: PredictionDto?): ClosedRange<LocalDate>? {
    if (prediction?.available != true) return null
    val from = PeriodEndPolicy.parse(prediction.predictedStartFrom) ?: return null
    val to = PeriodEndPolicy.parse(prediction.predictedStartTo) ?: return null
    return (from..to).takeUnless { it.isEmpty() }
}

/** Null once it is over. The calendar keeps showing the days it covered. */
fun currentFertileWindow(prediction: PredictionDto?, today: LocalDate, pendingChanges: Boolean): ClosedRange<LocalDate>? =
    FertilityWindowPolicy.current(prediction, today, pendingChanges)?.let { it.from..it.to }

/** For a partner who is not told about the fertile days, and for somebody who switched them off. */
internal fun PredictionDto.withoutFertility(): PredictionDto =
    copy(fertileWindowFrom = null, fertileWindowTo = null, fertilityEstimate = null)
