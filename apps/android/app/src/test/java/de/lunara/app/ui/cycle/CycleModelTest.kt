package de.lunara.app.ui.cycle

import de.lunara.app.data.remote.dto.FertilityEstimateDto
import de.lunara.app.data.remote.dto.PredictionDto
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same cases as `cycle-model.test.ts` in the web app, so both show the same day the same way. */
class CycleModelTest {
    private val history = listOf(
        period("2026-12-07", "2026-12-11"),
        period("2026-11-07", "2026-11-11"),
        period("2026-10-09", "2026-10-14"),
    )
    private val today = day("2026-12-22")
    private val expectedStart = day("2027-01-04")..day("2027-01-09")

    @Test
    fun `without a recorded end five days count, also across months, years and clock changes`() {
        for ((start, fifth) in listOf(
            "2026-11-01" to "2026-11-05", "2026-12-29" to "2027-01-02", "2024-02-27" to "2024-03-02",
            "2026-03-27" to "2026-03-31", "2026-10-23" to "2026-10-27",
        )) {
            val open = period(start, null)
            for (offset in 0L..4L) {
                val today = day(start).plusDays(offset)
                assertEquals(PeriodSpan(today, ongoing = true, endAssumed = false), open.spanOn(today))
            }
            assertEquals(PeriodSpan(day(fifth), ongoing = false, endAssumed = true), open.spanOn(day(fifth).plusDays(1)))
        }
    }

    @Test
    fun `a recorded end stands, and what lies ahead or contradicts itself is no period`() {
        for (end in listOf("2026-11-01", "2026-11-05", "2026-11-16")) {
            assertEquals(PeriodSpan(day(end), ongoing = false, endAssumed = false), period("2026-11-01", end).spanOn(day("2026-12-01")))
        }
        assertNull(period("2026-11-02", null).spanOn(day("2026-11-01")))
        assertNull(period("2026-11-01", "2026-10-31").spanOn(day("2026-11-01")))
    }

    @Test
    fun `an open period never colors days after today`() {
        val open = listOf(period("2026-09-01", null))
        fun marks(today: String) = DayReader(open, null, day(today)).let { days ->
            List(7) { days[day("2026-09-01").plusDays(it.toLong())].mark }
        }
        val recorded = DayMark.RECORDED
        assertEquals(listOf(recorded, recorded, recorded, null, null, null, null), marks("2026-09-03"))
        assertEquals(List(5) { recorded } + listOf(null, null), marks("2026-09-05"))
        // From day six on the end is an assumption, so only the entered start counts as recorded.
        assertEquals(listOf(recorded) + List(4) { DayMark.ASSUMED } + listOf(null, null), marks("2026-09-06"))
        assertNull(open.single().end)
    }

    @Test
    fun `an entry is drawn over the estimates that it overlaps`() {
        val days = DayReader(
            listOf(period("2026-09-10", "2026-09-12")),
            prediction("2026-09-11", "2026-09-14", "2026-09-14", "2026-09-15", "2026-09-12", "2026-09-16"),
            day("2026-09-20"),
        )
        val recorded = days[day("2026-09-12")]
        assertEquals(DayStatus(bleeding = DayMark.RECORDED, expected = true, fertile = true), recorded)
        assertEquals(DayMark.RECORDED, recorded.mark)
        assertEquals(DayMark.EXPECTED, days[day("2026-09-15")].mark)
        assertTrue(days[day("2026-09-15")].fertile)
        assertEquals(DayMark.FERTILE, days[day("2026-09-16")].mark)
        assertNull(days[day("2026-09-17")].mark)
    }

    @Test
    fun `the expected period covers every possible day across the turn of the year`() {
        val days = DayReader(emptyList(), prediction, today)
        assertEquals(
            listOf(false, true, true, false),
            listOf("2027-01-03", "2027-01-04", "2027-01-13", "2027-01-14").map { days[day(it)].expected },
        )
    }

    @Test
    fun `an estimate that is withheld, incomplete or contradicts itself is not drawn`() {
        assertNull(expectedPeriod(null))
        assertNull(expectedPeriod(prediction.copy(available = false)))
        assertNull(expectedPeriod(prediction.copy(predictedEndTo = null)))
        assertNull(expectedPeriod(prediction.copy(predictedStartFrom = "not-a-date")))
        assertNull(expectedPeriod(prediction.copy(predictedStartTo = "2027-01-01")))
        assertNull(expectedPeriod(prediction.copy(predictedEndTo = "2027-01-05")))
        val unsafe = prediction.copy(fertilityEstimate = prediction.fertilityEstimate!!.copy(notContraception = false))
        assertFalse(DayReader(emptyList(), unsafe, today).hasFertile)
        assertTrue(DayReader(emptyList(), prediction, today).hasFertile)
    }

    @Test
    fun `the cycle day counts from the first day of bleeding`() {
        assertEquals(1, cycleDayOf(history, day("2026-12-07")))
        assertEquals(16, cycleDayOf(history, today))
        assertEquals(30, cycleDayOf(history, day("2026-12-06")))
    }

    @Test
    fun `there is no cycle day before the first entry or after a gap that is no cycle`() {
        assertNull(cycleDayOf(history, day("2026-10-08")))
        assertEquals(90, cycleDayOf(history, day("2027-03-06")))
        assertNull(cycleDayOf(history, day("2027-03-07")))
        assertNull(cycleDayOf(emptyList(), today))
        assertEquals(15, daysSinceLastStart(history, today))
    }

    @Test
    fun `the strip runs from the first day to the end of the expected start`() {
        val strip = currentCycle(history, prediction, today, expectedStart)!!
        assertEquals(34, strip.size)
        assertEquals(StripDay(day("2026-12-07"), 1, DayMark.RECORDED, DayPosition.PAST), strip.first())
        assertEquals(5, strip.count { it.mark == DayMark.RECORDED })
        assertEquals(10, strip.count { it.mark == DayMark.FERTILE })
        assertEquals(6, strip.count { it.mark == DayMark.EXPECTED })
        assertEquals(day("2027-01-04"), strip.first { it.mark == DayMark.EXPECTED }.date)
        assertEquals(16, strip.single { it.position == DayPosition.TODAY }.cycleDay)
    }

    @Test
    fun `the strip ends today without an estimate and once the expected start has passed`() {
        assertEquals(16, currentCycle(history, null, today, null)!!.size)
        assertEquals(37, currentCycle(history, prediction, day("2027-01-12"), expectedStart)!!.size)
    }

    @Test
    fun `there is no strip without a period or when the cycle got too long to draw`() {
        assertNull(currentCycle(emptyList(), prediction, today, expectedStart))
        assertEquals(60, currentCycle(history, null, day("2027-02-04"), null)!!.size)
        assertNull(currentCycle(history, null, day("2027-02-05"), null))
    }

    @Test
    fun `the history lists every period with the distance to the next one`() {
        assertEquals(
            listOf(Triple("2026-12-07", 5, null), Triple("2026-11-07", 5, 30), Triple("2026-10-09", 6, 29)),
            recordedCycles(history, today).map { Triple(it.period.start.toString(), it.bleedingDays, it.length) },
        )
    }

    @Test
    fun `an assumed end is marked and kept out of the statistics`() {
        val open = listOf(period("2026-12-07", null)) + history.drop(1)
        val assumed = recordedCycles(open, today).first()
        assertTrue(assumed.endAssumed)
        assertEquals(5, assumed.bleedingDays)
        val running = recordedCycles(open, day("2026-12-09")).first()
        assertFalse(running.endAssumed)
        assertEquals(3, running.bleedingDays)
        assertEquals(LengthSummary(count = 2, median = 5.5, shortest = 5, longest = 6), bleedingLengths(open, today))
    }

    @Test
    fun `cycle lengths summarize the last twelve usable intervals`() {
        assertEquals(LengthSummary(count = 2, median = 29.5, shortest = 29, longest = 30), cycleLengths(history, today))
        assertEquals(2, cycleLengths(history + period("2026-02-01", "2026-02-05"), today)?.count)
        assertNull(cycleLengths(history.take(1), today))
        val long = List(20) { index -> RecordedPeriod("$index", day("2025-01-01").plusDays(index * 28L), null) }
        assertEquals(12, cycleLengths(long, today)?.count)
    }

    @Test
    fun `the later of two overlapping periods answers for a day`() {
        val periods = listOf(period("2026-12-07", "2026-12-14"), period("2026-12-12", null))
        assertEquals("2026-12-12", periodOn(periods, day("2026-12-13"), today)?.id)
        assertEquals("2026-12-07", periodOn(periods, day("2026-12-11"), today)?.id)
        assertNull(periodOn(periods, day("2026-12-20"), today))
    }

    private val prediction
        get() = prediction("2027-01-04", "2027-01-09", "2027-01-08", "2027-01-13", "2026-12-15", "2026-12-24")
}

internal fun day(text: String): LocalDate = LocalDate.parse(text)

internal fun period(start: String, end: String?) = RecordedPeriod(start, day(start), end?.let(::day))

internal fun prediction(
    startFrom: String,
    startTo: String,
    endFrom: String,
    endTo: String,
    fertileFrom: String? = null,
    fertileTo: String? = null,
    cycles: Int = 2,
    confidence: String = "MEDIUM",
) = PredictionDto(
    available = true,
    predictedStartFrom = startFrom,
    predictedStartTo = startTo,
    predictedEndFrom = endFrom,
    predictedEndTo = endTo,
    fertileWindowFrom = fertileFrom,
    fertileWindowTo = fertileTo,
    fertilityEstimate = fertileFrom?.let {
        FertilityEstimateDto(
            enabled = true, available = true, estimated = true, reason = "AVAILABLE",
            notContraception = true, doesNotConfirmOvulation = true,
        )
    },
    confidence = confidence,
    basedOnCycleCount = cycles,
)
