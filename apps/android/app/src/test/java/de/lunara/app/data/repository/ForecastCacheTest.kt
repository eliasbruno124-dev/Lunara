package de.lunara.app.data.repository

import com.google.gson.Gson
import de.lunara.app.core.security.InMemorySecretStore
import de.lunara.app.data.local.PeriodEntity
import de.lunara.app.data.remote.dto.PredictionDto
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForecastCacheTest {
    private val secrets = InMemorySecretStore()
    private val prediction = PredictionDto(predictedStartFrom = "2026-08-15", predictedStartTo = "2026-08-17", confidence = "LOW")

    private fun cache(later: Duration = Duration.ZERO) =
        ForecastCache(secrets, Gson(), Clock.fixed(Instant.parse("2026-08-14T08:00:00Z") + later, ZoneOffset.UTC))

    @Test
    fun `belongs to one account and lasts two weeks`() {
        cache().save("tracker-a", prediction, basis = 1)

        assertEquals(CachedForecast(prediction, outdated = false), cache(later = Duration.ofDays(14)).read("tracker-a", basis = 1))
        assertNull(cache().read("tracker-b", basis = 1))
        assertNull(cache(later = Duration.ofDays(15)).read("tracker-a", basis = 1))
        assertNull("The clock was wrong once", cache(later = Duration.ofMinutes(-1)).read("tracker-a", basis = 1))
    }

    @Test
    fun `is outdated as soon as the periods are others`() {
        val before = listOf(period("2026-07-18", "2026-07-22"))
        val after = before + period("2026-08-13", null)
        cache().save("tracker-a", prediction, before.basis())

        assertEquals(false, cache().read("tracker-a", before.basis())?.outdated)
        assertEquals(true, cache().read("tracker-a", after.basis())?.outdated)
        assertNotEquals(after.basis(), listOf(after[0], after[1].copy(endDate = "2026-08-17")).basis())
    }

    /** The server had not received everything when it calculated this one, or an older version of the app stored it. */
    @Test
    fun `is outdated if it lacked an entry from the start`() {
        cache().save("tracker-a", prediction, basis = null)
        assertEquals(CachedForecast(prediction, outdated = true), cache().read("tracker-a", basis = 1))
    }

    @Test
    fun `nothing is left after clearing, and damage counts as nothing`() {
        cache().save("tracker-a", prediction, basis = 1)
        cache().clear()
        assertNull(cache().read("tracker-a", basis = 1))

        secrets.putString("notifications.tracker-prediction.v1", "not-json")
        assertNull(cache().read("tracker-a", basis = 1))
    }

    private fun period(start: String, end: String?) = PeriodEntity(
        id = start, userId = "tracker-a", startDate = start, endDate = end, source = "MANUAL",
        createdAt = "2026-08-14T08:00:00Z", updatedAt = "2026-08-14T08:00:00Z",
    )
}
