package de.lunara.app.ui.cycle

import de.lunara.app.data.remote.dto.PredictionDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForecastTest {
    private val today = day("2026-12-22")
    private val periods = listOf(
        period("2026-12-07", "2026-12-11"),
        period("2026-11-07", "2026-11-11"),
        period("2026-10-09", "2026-10-14"),
    )
    private val prediction = prediction("2027-01-04", "2027-01-09", "2027-01-08", "2027-01-13", "2026-12-15", "2026-12-24")

    @Test
    fun `the range names its basis`() {
        val forecast = forecastOf(prediction, periods, today) as Forecast.Range
        assertEquals(day("2027-01-04")..day("2027-01-09"), forecast.start)
        assertEquals(2, forecast.cycles)
        assertEquals(29.5, forecast.lengths!!.median, 0.0)
        assertEquals(false, forecast.wide)
    }

    @Test
    fun `lengths are left out when they belong to another number of cycles`() {
        assertNull((forecastOf(prediction.copy(basedOnCycleCount = 9), periods, today) as Forecast.Range).lengths)
    }

    @Test
    fun `many but irregular cycles are named as the reason for a wide range`() {
        val irregular = prediction.copy(basedOnCycleCount = 5, confidence = "LOW")
        assertTrue((forecastOf(irregular, periods, today) as Forecast.Range).wide)
        assertEquals(false, (forecastOf(irregular.copy(basedOnCycleCount = 2), periods, today) as Forecast.Range).wide)
    }

    @Test
    fun `the last possible day still counts, the day after is overdue`() {
        assertTrue(forecastOf(prediction, periods, day("2027-01-09")) is Forecast.Range)
        assertEquals(Forecast.Overdue, forecastOf(prediction, periods, day("2027-01-10")))
        assertEquals(Forecast.Overdue, forecastOf(unavailable("STALE_HISTORY"), periods, today))
    }

    @Test
    fun `changes that are not sent yet hide the old estimate`() {
        assertEquals(Forecast.Recalculating, forecastOf(prediction, periods, today, pendingChanges = true))
        assertEquals(Forecast.Recalculating, forecastOf(unavailable("INSUFFICIENT_DATA"), periods, today, pendingChanges = true))
        assertNull(currentFertileWindow(prediction, today, pendingChanges = true))
    }

    @Test
    fun `every reason leads to its own explanation`() {
        assertEquals(Forecast.TooFewEntries, forecastOf(unavailable("INSUFFICIENT_DATA"), periods, today))
        assertEquals(29, (forecastOf(unavailable("UNRELIABLE_RANGE"), periods, today) as Forecast.TooIrregular).lengths?.shortest)
        assertEquals(
            Forecast.SwitchedOff(LifePhase.PREGNANCY),
            forecastOf(unavailable("SPECIAL_MODE"), periods, today, mode = LifePhase.PREGNANCY),
        )
        assertEquals(Forecast.SwitchedOff(null), forecastOf(unavailable("PREDICTION_PAUSED"), periods, today, mode = LifePhase.PREGNANCY))
    }

    @Test
    fun `a partner learns nothing from a missing estimate`() {
        assertEquals(Forecast.None, forecastOf(unavailable("UNAVAILABLE"), periods, today))
        assertEquals(Forecast.None, forecastOf(null, periods, today))
        assertEquals(Forecast.None, forecastOf(prediction.copy(predictedStartTo = "2027-01-01"), periods, today))
    }

    @Test
    fun `the fertile window disappears after its last day`() {
        assertEquals(day("2026-12-15")..day("2026-12-24"), currentFertileWindow(prediction, day("2026-12-24"), false))
        assertNull(currentFertileWindow(prediction, day("2026-12-25"), false))
    }

    private fun unavailable(reason: String) = PredictionDto(available = false, confidence = "NONE", reason = reason)
}
