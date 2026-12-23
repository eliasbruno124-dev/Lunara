package de.lunara.app.ui.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeriodRulesTest {
    private val today = day("2026-12-22")
    private val periods = listOf(period("2026-12-07", "2026-12-11"), period("2026-11-07", null))

    private fun problem(start: String, end: String? = null, id: String? = null) =
        periodProblem(day(start), end?.let(::day), periods, today, id)

    @Test
    fun `a period lies in the past and ends after it starts`() {
        assertEquals(PeriodProblem.START_IN_FUTURE, problem("2026-12-23"))
        assertEquals(PeriodProblem.END_BEFORE_START, problem("2026-12-20", "2026-12-19"))
        assertEquals(PeriodProblem.END_IN_FUTURE, problem("2026-12-20", "2026-12-23"))
        assertNull(problem("2026-12-20", "2026-12-20"))
        assertNull(problem("2026-12-22"))
    }

    @Test
    fun `periods never overlap, an open one counts with five days`() {
        assertEquals(PeriodProblem.OVERLAP, problem("2026-12-11"))
        assertEquals(PeriodProblem.OVERLAP, problem("2026-12-03"))
        assertNull(problem("2026-12-02"))
        assertEquals(PeriodProblem.OVERLAP, problem("2026-11-11", "2026-11-12"))
        assertNull(problem("2026-11-12", "2026-11-14"))
    }

    @Test
    fun `a period does not get in its own way`() {
        assertNull(problem("2026-12-06", "2026-12-12", id = "2026-12-07"))
    }

    @Test
    fun `an open period runs for five days, then its end is assumed`() {
        val open = listOf(period("2026-12-18", null))
        assertEquals("2026-12-18", ongoingPeriod(open, today)?.id)
        assertNull(periodWithAssumedEnd(open, today))
        assertNull(ongoingPeriod(open, day("2026-12-23")))
        assertEquals("2026-12-18", periodWithAssumedEnd(open, day("2026-12-23"))?.id)
    }

    @Test
    fun `only the latest period is asked about`() {
        assertNull(periodWithAssumedEnd(periods, today))
        assertNull(ongoingPeriod(listOf(period("2026-12-20", "2026-12-22")), today))
    }
}
