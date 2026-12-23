package de.lunara.app.ui.main

import de.lunara.app.R
import de.lunara.app.data.remote.dto.PredictionDto
import de.lunara.app.data.repository.CachedForecast
import de.lunara.app.data.repository.CycleSettings
import de.lunara.app.data.repository.ForecastSource
import de.lunara.app.data.repository.SessionBinding
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class ForecastsTest {
    private val source = Source()
    private val entries = MutableStateFlow(false)
    private val day = MutableStateFlow(TODAY)
    private val messages = Messages()

    private fun TestScope.forecasts() = Forecasts(TRACKER, source, entries, day, backgroundScope, messages).also {
        backgroundScope.launch { it.keepCurrent() }
        runCurrent()
    }

    @Test
    fun `shows the last known forecast until there is a new one`() = runTest {
        source.cached = CachedForecast(forecast("2026-10-01"), outdated = false)
        source.answer = { awaitCancellation() }
        assertEquals("2026-10-01", forecasts().state.value.prediction?.predictedStartFrom)

        source.answer = { forecast("2026-10-03") }
        assertEquals("2026-10-03", forecasts().state.value.prediction?.predictedStartFrom)
    }

    @Test
    fun `an outage keeps the last forecast`() = runTest {
        val forecasts = forecasts()
        source.answer = { throw IOException() }
        day.value = TODAY.plusDays(1)
        runCurrent()

        assertEquals(listOf(TODAY, TODAY.plusDays(1)), source.asked)
        assertEquals("2026-10-02", forecasts.state.value.prediction?.predictedStartFrom)
    }

    /** Another device has recorded a period, and then the server is gone. */
    @Test
    fun `an outage after new entries makes the forecast outdated`() = runTest {
        val forecasts = forecasts()
        source.answer = { throw IOException() }
        source.cached = CachedForecast(forecast("2026-10-02"), outdated = true)
        day.value = TODAY.plusDays(1)
        runCurrent()

        assertEquals(ForecastState(forecast("2026-10-02"), outdated = true), forecasts.state.value)
    }

    @Test
    fun `a period the server does not know yet makes the forecast outdated`() = runTest {
        val forecasts = forecasts()
        assertFalse(forecasts.state.value.outdated)

        source.answer = { awaitCancellation() }
        entries.value = true
        runCurrent()
        assertTrue(forecasts.state.value.outdated)

        source.answer = { forecast("2026-10-04") }
        entries.value = false
        runCurrent()
        assertEquals(ForecastState(forecast("2026-10-04")), forecasts.state.value)
    }

    @Test
    fun `the fertility estimate disappears with its switch`() = runTest {
        val reader = Reader(messages, this)
        source.settings = CycleSettings(fertilityEstimated = true)
        source.answer = { forecast("2026-10-02").copy(fertileWindowFrom = "2026-09-15", fertileWindowTo = "2026-09-20") }
        val forecasts = forecasts()

        source.answer = { awaitCancellation() }
        forecasts.change { it.copy(fertilityEstimated = false) }

        assertEquals(listOf(R.string.change_saved), reader.texts)
        assertEquals("2026-10-02", forecasts.state.value.prediction?.predictedStartFrom)
        assertNull(forecasts.state.value.prediction?.fertileWindowFrom)
    }

    @Test
    fun `a pause ends the forecast at once`() = runTest {
        val forecasts = forecasts()
        source.answer = { awaitCancellation() }

        forecasts.change { it.copy(predictionPaused = true) }
        runCurrent()
        assertEquals("PREDICTION_PAUSED", forecasts.state.value.prediction?.reason)

        forecasts.change { it.copy(predictionPaused = false, specialMode = "PREGNANCY") }
        runCurrent()
        assertEquals("SPECIAL_MODE", forecasts.state.value.prediction?.reason)
        assertFalse(forecasts.state.value.prediction!!.available)
    }

    @Test
    fun `a refused setting goes back and leaves the forecast alone`() = runTest {
        val reader = Reader(messages, this)
        val forecasts = forecasts()
        source.refuses = true

        forecasts.change { it.copy(predictionPaused = true) }

        assertEquals(listOf(R.string.change_not_saved), reader.texts)
        assertFalse(forecasts.settings.state.value.value!!.predictionPaused)
        assertTrue(forecasts.state.value.prediction!!.available)
    }

    private class Source : ForecastSource {
        var cached: CachedForecast? = null
        var settings = CycleSettings()
        var refuses = false
        var answer: suspend () -> PredictionDto = { forecast("2026-10-02") }
        val asked = mutableListOf<LocalDate>()

        override suspend fun cachedForecast(owner: SessionBinding) = cached
        override suspend fun settings(owner: SessionBinding) = settings
        override suspend fun prediction(owner: SessionBinding, today: LocalDate): PredictionDto {
            asked += today
            return answer()
        }

        override suspend fun change(owner: SessionBinding, before: CycleSettings, after: CycleSettings): CycleSettings {
            if (refuses) throw IOException()
            return after.also { settings = it }
        }
    }
}

private fun forecast(from: String) = PredictionDto(available = true, confidence = "HIGH", predictedStartFrom = from)
