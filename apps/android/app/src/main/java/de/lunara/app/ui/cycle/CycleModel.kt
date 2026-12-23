package de.lunara.app.ui.cycle

import androidx.compose.runtime.Immutable
import de.lunara.app.core.model.PeriodEndPolicy
import de.lunara.app.data.prediction.FertilityWindowPolicy
import de.lunara.app.data.remote.dto.PredictionDto
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A period as the screens need it, whether it comes from this device or from the server. */
@Immutable
data class RecordedPeriod(val id: String, val start: LocalDate, val end: LocalDate?)

/** What a period without a recorded end means on a given day. The assumption is shown, never stored. */
data class PeriodSpan(val lastDay: LocalDate, val ongoing: Boolean, val endAssumed: Boolean)

/** Null for periods that have not started yet or contradict themselves. */
fun RecordedPeriod.spanOn(today: LocalDate): PeriodSpan? {
    val end = PeriodEndPolicy.overlapEnd(start, end)
    if (start.isAfter(today) || end.isBefore(start)) return null
    val over = today.isAfter(end)
    return PeriodSpan(
        // A missing end says nothing about the days to come.
        lastDay = minOf(today, end),
        ongoing = this.end == null && !over,
        endAssumed = this.end == null && over,
    )
}

fun periodOn(periods: List<RecordedPeriod>, date: LocalDate, today: LocalDate): RecordedPeriod? = periods
    .filter { period -> period.spanOn(today)?.let { date in period.start..it.lastDay } == true }
    .maxByOrNull { it.start }

/**
 * What a day shows. "Assumed" days belong to a period without a recorded end,
 * "expected" and "fertile" are estimates.
 */
enum class DayMark { RECORDED, ASSUMED, EXPECTED, FERTILE }

@Immutable
data class DayStatus(
    /** Recorded or assumed bleeding. */
    val bleeding: DayMark? = null,
    val expected: Boolean = false,
    val fertile: Boolean = false,
) {
    /** The one mark that is drawn. An entry wins over every estimate. */
    val mark: DayMark?
        get() = bleeding ?: DayMark.EXPECTED.takeIf { expected } ?: DayMark.FERTILE.takeIf { fertile }
}

/** The whole time in which the next period can lie, from its earliest start to its latest end. */
internal fun expectedPeriod(prediction: PredictionDto?): ClosedRange<LocalDate>? {
    if (prediction?.available != true) return null
    val startFrom = PeriodEndPolicy.parse(prediction.predictedStartFrom) ?: return null
    val startTo = PeriodEndPolicy.parse(prediction.predictedStartTo) ?: return null
    val endFrom = PeriodEndPolicy.parse(prediction.predictedEndFrom) ?: return null
    val endTo = PeriodEndPolicy.parse(prediction.predictedEndTo) ?: return null
    // An estimate that contradicts itself is not repaired, only left out.
    if (startTo < startFrom || endFrom < startFrom || endTo < endFrom || endTo < startTo) return null
    return startFrom..endTo
}

/** Answers what a day shows. Everything is worked out once, so asking for many days stays cheap. */
@Immutable
class DayReader(periods: List<RecordedPeriod>, prediction: PredictionDto?, today: LocalDate) {
    private data class Bleeding(val from: LocalDate, val to: LocalDate, val recordedTo: LocalDate)

    private val bleeding = periods.mapNotNull { period ->
        period.spanOn(today)?.let { span ->
            Bleeding(period.start, span.lastDay, if (span.endAssumed) period.start else span.lastDay)
        }
    }
    private val expected = expectedPeriod(prediction)
    private val fertile = FertilityWindowPolicy.validated(prediction)?.let { it.from..it.to }

    val hasRecorded: Boolean get() = bleeding.isNotEmpty()
    val hasExpected: Boolean get() = expected != null
    val hasFertile: Boolean get() = fertile != null
    val hasAssumed: Boolean = bleeding.any { it.recordedTo < it.to }

    operator fun get(date: LocalDate): DayStatus {
        val range = bleeding.firstOrNull { date in it.from..it.to }
        return DayStatus(
            bleeding = range?.let { if (date <= it.recordedTo) DayMark.RECORDED else DayMark.ASSUMED },
            expected = expected != null && date in expected,
            fertile = fertile != null && date in fertile,
        )
    }
}

/** Longer gaps are not one cycle but missing entries, a pregnancy or a pause. */
const val LONGEST_CYCLE = 90
private const val SHORTEST_CYCLE = 15

/** Beyond this the strip has no room for a visible cell per day. */
private const val LONGEST_STRIP = 60

private fun lastStart(periods: List<RecordedPeriod>, date: LocalDate): LocalDate? =
    periods.map(RecordedPeriod::start).filter { it <= date }.maxOrNull()

/** Day 1 is the first day of bleeding. Null where the entries do not say. */
fun cycleDayOf(periods: List<RecordedPeriod>, date: LocalDate): Int? =
    lastStart(periods, date)?.let { daysBetween(it, date) + 1 }?.takeIf { it <= LONGEST_CYCLE }

fun daysSinceLastStart(periods: List<RecordedPeriod>, today: LocalDate): Int? =
    lastStart(periods, today)?.let { daysBetween(it, today) }

enum class DayPosition { PAST, TODAY, AHEAD }

@Immutable
data class StripDay(val date: LocalDate, val cycleDay: Int, val mark: DayMark?, val position: DayPosition)

/**
 * The current cycle from its first day to today, or to the last day the next
 * period is expected to start. Only the start is an estimate here.
 */
fun currentCycle(
    periods: List<RecordedPeriod>,
    prediction: PredictionDto?,
    today: LocalDate,
    expectedStart: ClosedRange<LocalDate>?,
): List<StripDay>? {
    val start = lastStart(periods, today) ?: return null
    val end = maxOf(today, expectedStart?.endInclusive ?: today)
    val length = daysBetween(start, end) + 1
    if (length > LONGEST_STRIP) return null
    val days = DayReader(periods, prediction, today)
    return List(length) { index ->
        val date = start.plusDays(index.toLong())
        val status = days[date]
        val expected = expectedStart != null && date in expectedStart
        StripDay(
            date = date,
            cycleDay = index + 1,
            mark = status.bleeding ?: DayMark.EXPECTED.takeIf { expected } ?: DayMark.FERTILE.takeIf { status.fertile },
            position = when {
                date < today -> DayPosition.PAST
                date == today -> DayPosition.TODAY
                else -> DayPosition.AHEAD
            },
        )
    }
}

@Immutable
data class RecordedCycle(
    val period: RecordedPeriod,
    val bleedingDays: Int,
    /** Nobody recorded the end, so the number of bleeding days is an assumption. */
    val endAssumed: Boolean,
    /** Days until the next recorded start. Null for the cycle that still runs. */
    val length: Int?,
)

/** Newest first. Every period opens one cycle. */
fun recordedCycles(periods: List<RecordedPeriod>, today: LocalDate): List<RecordedCycle> {
    val started = periods
        .mapNotNull { period -> period.spanOn(today)?.let { period to it } }
        .sortedByDescending { (period) -> period.start }
    return started.mapIndexed { index, (period, span) ->
        RecordedCycle(
            period = period,
            bleedingDays = daysBetween(period.start, span.lastDay) + 1,
            endAssumed = span.endAssumed,
            length = started.getOrNull(index - 1)?.let { (next) -> daysBetween(period.start, next.start) },
        )
    }
}

@Immutable
data class LengthSummary(val count: Int, val median: Double, val shortest: Int, val longest: Int)

private const val CONSIDERED_CYCLES = 12
private const val LONGEST_BLEEDING = 30

/** Uses the same twelve intervals and limits as the forecast, see ALGORITHM.md. */
fun cycleLengths(periods: List<RecordedPeriod>, today: LocalDate): LengthSummary? =
    recordedCycles(periods, today)
        .mapNotNull(RecordedCycle::length)
        .take(CONSIDERED_CYCLES)
        .filter { it in SHORTEST_CYCLE..LONGEST_CYCLE }
        .summary()

/** Only recorded ends count. An assumed end would confirm itself. */
fun bleedingLengths(periods: List<RecordedPeriod>, today: LocalDate): LengthSummary? =
    recordedCycles(periods, today)
        .filter { it.period.end != null }
        .map(RecordedCycle::bleedingDays)
        .take(CONSIDERED_CYCLES)
        .filter { it <= LONGEST_BLEEDING }
        .summary()

private fun List<Int>.summary(): LengthSummary? {
    if (isEmpty()) return null
    val sorted = sorted()
    val middle = size / 2
    return LengthSummary(
        count = size,
        median = if (size % 2 == 1) sorted[middle].toDouble() else (sorted[middle - 1] + sorted[middle]) / 2.0,
        shortest = sorted.first(),
        longest = sorted.last(),
    )
}

internal fun daysBetween(from: LocalDate, to: LocalDate): Int = ChronoUnit.DAYS.between(from, to).toInt()
