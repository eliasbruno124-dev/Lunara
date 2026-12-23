package de.lunara.app.ui.period

import de.lunara.app.ui.cycle.RecordedPeriod
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PeriodDraftTest {
    private fun day(day: Int) = LocalDate.of(2026, 12, day)

    @Test
    fun `two taps record a whole period`() {
        val draft = PeriodDraft.of(null).pick(day(7)).pick(day(11))

        assertEquals(PeriodDraft(day(7), day(11), Boundary.END), draft)
    }

    @Test
    fun `an entry opens with its last day up for change`() {
        val draft = PeriodDraft.of(RecordedPeriod("a", day(7), day(11)))

        assertEquals(PeriodDraft(day(7), day(12), Boundary.END), draft.pick(day(12)))
    }

    @Test
    fun `an earlier day moves the start and keeps the end`() {
        assertEquals(PeriodDraft(day(5), day(11), Boundary.END), PeriodDraft(day(7), day(11), Boundary.END).pick(day(5)))
        assertEquals(PeriodDraft(day(5), null, Boundary.END), PeriodDraft(null, null, Boundary.END).pick(day(5)))
    }

    @Test
    fun `a start after the end removes the end`() {
        assertEquals(PeriodDraft(day(14), null, Boundary.END), PeriodDraft(day(7), day(11), Boundary.START).pick(day(14)))
        assertEquals(PeriodDraft(day(9), day(11), Boundary.END), PeriodDraft(day(7), day(11), Boundary.START).pick(day(9)))
    }

    @Test
    fun `a period can last a single day`() {
        assertEquals(PeriodDraft(day(7), day(7), Boundary.END), PeriodDraft(day(7), null, Boundary.END).pick(day(7)))
    }

    @Test
    fun `removing the end leaves it to be chosen again`() {
        assertEquals(PeriodDraft(day(7), null, Boundary.END), PeriodDraft(day(7), day(11), Boundary.START).withoutEnd())
    }
}
