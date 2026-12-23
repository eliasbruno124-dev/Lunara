package de.lunara.app.ui.partner

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import de.lunara.app.R
import de.lunara.app.core.model.PeriodEndPolicy
import de.lunara.app.data.prediction.FertilityWindowPolicy
import de.lunara.app.data.remote.dto.PartnerDashboardDto
import de.lunara.app.data.remote.dto.PredictionDto
import de.lunara.app.data.remote.dto.SharedDailyLogDto
import de.lunara.app.ui.cycle.RecordedPeriod
import de.lunara.app.ui.cycle.withoutFertility
import de.lunara.app.ui.today.CyclePhase
import de.lunara.app.ui.today.DayLog
import de.lunara.app.ui.today.FlowLevel
import java.time.LocalDate

/** Explains to a partner why the calendar shows less than it could. */
enum class CalendarNotice(@param:StringRes val text: Int) {
    SHARING_PAUSED(R.string.calendar_sharing_paused),
    NO_DATA(R.string.calendar_data_unavailable),
    PERIODS_NOT_SHARED(R.string.calendar_periods_not_shared),
    NO_PERIODS(R.string.calendar_periods_unavailable),
    FERTILITY_NOT_SHARED(R.string.calendar_fertility_not_shared),
    NO_FERTILITY(R.string.calendar_fertility_unavailable),
}

/** What the other person shares. Never more than the server allows, even if its answer contains more. */
@Immutable
data class SharedCycle(
    val periods: List<RecordedPeriod> = emptyList(),
    val prediction: PredictionDto? = null,
    val phase: CyclePhase? = null,
    val log: DayLog = DayLog(),
    val sharingPaused: Boolean = false,
    val notices: List<CalendarNotice> = emptyList(),
) {
    companion object {
        /** @param loadedToday false for an older answer: what it says about its own day is over. */
        fun of(dashboard: PartnerDashboardDto?, loadedToday: Boolean): SharedCycle {
            if (dashboard == null) return SharedCycle(notices = listOf(CalendarNotice.NO_DATA))
            if (dashboard.sharingPaused) return SharedCycle(sharingPaused = true, notices = listOf(CalendarNotice.SHARING_PAUSED))
            val access = dashboard.calendarAccess
            val prediction = if (access?.fertileWindow == false) dashboard.prediction?.withoutFertility() else dashboard.prediction
            return SharedCycle(
                periods = if (access?.periodDates == false) emptyList() else dashboard.periods(),
                prediction = prediction,
                phase = CyclePhase.of(dashboard.phase).takeIf { loadedToday },
                log = dashboard.todayLog?.takeIf { loadedToday }?.toDayLog() ?: DayLog(),
                notices = noticesFor(dashboard),
            )
        }
    }
}

private fun noticesFor(dashboard: PartnerDashboardDto): List<CalendarNotice> {
    val hasPeriods = dashboard.periodDates.isNotEmpty()
    val hasFertility = FertilityWindowPolicy.validated(dashboard.prediction) != null
    val access = dashboard.calendarAccess
    if (access == null) {
        // Older servers do not report permissions. Missing records cannot prove a refusal.
        val hasForecast = dashboard.prediction?.let { it.available && it.predictedStartFrom != null && it.predictedStartTo != null } == true
        return if (hasPeriods || hasForecast || hasFertility) emptyList() else listOf(CalendarNotice.NO_DATA)
    }
    return listOfNotNull(
        when (access.periodDates) {
            false -> CalendarNotice.PERIODS_NOT_SHARED
            true -> CalendarNotice.NO_PERIODS.takeUnless { hasPeriods }
            null -> null
        },
        when (access.fertileWindow) {
            false -> CalendarNotice.FERTILITY_NOT_SHARED
            true -> CalendarNotice.NO_FERTILITY.takeUnless { hasFertility }
            null -> null
        },
    )
}

/** Partners get no ids. The first day identifies a period just as well. */
private fun PartnerDashboardDto.periods(): List<RecordedPeriod> = periodDates.mapNotNull { period ->
    val start: LocalDate = PeriodEndPolicy.parse(period.startDate) ?: return@mapNotNull null
    RecordedPeriod(period.startDate, start, PeriodEndPolicy.parse(period.endDate))
}

private fun SharedDailyLogDto.toDayLog() = DayLog(
    flow = FlowLevel.of(flowLevel),
    pain = painLevel,
    mood = mood,
    energy = energy,
    sleep = sleepQuality,
    symptoms = customSymptoms.orEmpty(),
    note = note,
)
