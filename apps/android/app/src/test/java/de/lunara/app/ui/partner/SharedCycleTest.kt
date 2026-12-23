package de.lunara.app.ui.partner

import de.lunara.app.data.remote.dto.FertilityEstimateDto
import de.lunara.app.data.remote.dto.PartnerCalendarAccessDto
import de.lunara.app.data.remote.dto.PartnerDashboardDto
import de.lunara.app.data.remote.dto.PredictionDto
import de.lunara.app.data.remote.dto.SharedDailyLogDto
import de.lunara.app.data.remote.dto.SharedPeriodDto
import de.lunara.app.ui.today.CyclePhase
import de.lunara.app.ui.today.DayLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SharedCycleTest {
    private val shared = PartnerDashboardDto(
        calendarAccess = PartnerCalendarAccessDto(periodDates = true, fertileWindow = true),
        periodDates = listOf(SharedPeriodDto("2026-09-10", "2026-09-12")),
        prediction = PredictionDto(
            available = true,
            confidence = "LOW",
            fertilityEstimate = FertilityEstimateDto(true, true, true, "AVAILABLE", 6, true, true),
            fertileWindowFrom = "2026-09-18",
            fertileWindowTo = "2026-09-24",
        ),
        phase = "LUTEAL_ESTIMATE",
        todayLog = SharedDailyLogDto(localDate = "2026-09-15", painLevel = 4, customSymptoms = listOf("CRAMPS")),
    )

    private fun noticesFor(dashboard: PartnerDashboardDto?) = SharedCycle.of(dashboard, loadedToday = true).notices

    @Test
    fun `takes over what is shared`() {
        val cycle = SharedCycle.of(shared, loadedToday = true)

        assertEquals(LocalDate.of(2026, 9, 12), cycle.periods.single().end)
        assertEquals(CyclePhase.LUTEAL_ESTIMATE, cycle.phase)
        assertEquals(DayLog(pain = 4, symptoms = listOf("CRAMPS")), cycle.log)
        assertTrue(cycle.notices.isEmpty())
    }

    @Test
    fun `an older answer says nothing about today`() {
        val cycle = SharedCycle.of(shared, loadedToday = false)

        assertNull(cycle.phase)
        assertTrue(cycle.log.isEmpty)
        assertEquals(1, cycle.periods.size)
    }

    @Test
    fun `nothing is left while sharing is paused`() {
        assertEquals(
            SharedCycle(sharingPaused = true, notices = listOf(CalendarNotice.SHARING_PAUSED)),
            SharedCycle.of(shared.copy(sharingPaused = true), loadedToday = true),
        )
    }

    @Test
    fun `never exceeds the permission, even if the answer does`() {
        val cycle = SharedCycle.of(shared.copy(calendarAccess = PartnerCalendarAccessDto(false, false)), loadedToday = true)

        assertTrue(cycle.periods.isEmpty())
        assertNull(cycle.prediction?.fertileWindowFrom)
        assertNull(cycle.prediction?.fertilityEstimate)
        assertEquals(listOf(CalendarNotice.PERIODS_NOT_SHARED, CalendarNotice.FERTILITY_NOT_SHARED), cycle.notices)
    }

    @Test
    fun `tells allowed but empty apart from not shared`() {
        val empty = PartnerDashboardDto(calendarAccess = PartnerCalendarAccessDto(true, true))

        assertEquals(listOf(CalendarNotice.NO_PERIODS, CalendarNotice.NO_FERTILITY), noticesFor(empty))
    }

    @Test
    fun `an older server without permissions is not called a refusal`() {
        assertEquals(listOf(CalendarNotice.NO_DATA), noticesFor(null))
        assertEquals(listOf(CalendarNotice.NO_DATA), noticesFor(PartnerDashboardDto()))
        assertTrue(noticesFor(shared.copy(calendarAccess = null)).isEmpty())
    }
}
