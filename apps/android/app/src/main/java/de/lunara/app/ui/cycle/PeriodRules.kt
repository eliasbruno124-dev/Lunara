package de.lunara.app.ui.cycle

import de.lunara.app.core.model.PeriodEndPolicy
import java.time.LocalDate

enum class PeriodProblem { START_IN_FUTURE, END_BEFORE_START, END_IN_FUTURE, OVERLAP }

/** The same limits the server enforces, so a queued change is not refused days later. */
fun periodProblem(
    start: LocalDate,
    end: LocalDate?,
    periods: List<RecordedPeriod>,
    today: LocalDate,
    /** The period that is being changed. It does not get in its own way. */
    id: String? = null,
): PeriodProblem? = when {
    start.isAfter(today) -> PeriodProblem.START_IN_FUTURE
    end != null && end.isBefore(start) -> PeriodProblem.END_BEFORE_START
    end != null && end.isAfter(today) -> PeriodProblem.END_IN_FUTURE
    periods.any { it.id != id && it.overlaps(start, end) } -> PeriodProblem.OVERLAP
    else -> null
}

private fun RecordedPeriod.overlaps(otherStart: LocalDate, otherEnd: LocalDate?): Boolean =
    start <= PeriodEndPolicy.overlapEnd(otherStart, otherEnd) && otherStart <= PeriodEndPolicy.overlapEnd(start, end)

/** The period that still runs today, judged by its recorded or assumed end. */
fun ongoingPeriod(periods: List<RecordedPeriod>, today: LocalDate): RecordedPeriod? =
    periods.filter { it.spanOn(today)?.ongoing == true }.maxByOrNull { it.start }

/**
 * The latest period if nobody recorded its end and the five assumed days are
 * over. Older ones are left alone, asking about them would only annoy.
 */
fun periodWithAssumedEnd(periods: List<RecordedPeriod>, today: LocalDate): RecordedPeriod? =
    periods.filter { it.spanOn(today) != null }
        .maxByOrNull { it.start }
        ?.takeIf { it.spanOn(today)?.endAssumed == true }
