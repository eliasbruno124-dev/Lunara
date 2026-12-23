package de.lunara.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class PeriodEndPolicyTest {
    private val start = LocalDate.of(2026, 11, 1)

    @Test
    fun `without a recorded end a period takes five days`() {
        assertEquals(LocalDate.of(2026, 11, 5), PeriodEndPolicy.overlapEnd(start, null))
        assertEquals(start, PeriodEndPolicy.overlapEnd(start, start))
        assertEquals(LocalDate.of(2026, 11, 16), PeriodEndPolicy.overlapEnd(start, LocalDate.of(2026, 11, 16)))
    }

    @Test
    fun `only a complete and existing date is one`() {
        assertEquals(start, PeriodEndPolicy.parse("2026-11-01"))
        for (raw in listOf(null, "", "bad", "2026-2-01", "2026-02-29", "2026-11-01T00:00:00Z")) assertNull(PeriodEndPolicy.parse(raw))
    }
}
