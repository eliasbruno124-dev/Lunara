package de.lunara.app.data.repository

import de.lunara.app.data.remote.dto.PartnerDashboardDto
import de.lunara.app.data.remote.dto.SharedDailyLogDto
import de.lunara.app.data.remote.dto.SharedPeriodDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PartnerRefreshPolicyTest {
    private val shared = PartnerDashboardDto(periodDates = listOf(SharedPeriodDto("2026-08-01")))

    @Test
    fun `paused sharing keeps nothing, even if the answer contains more`() {
        val answer = shared.copy(sharingPaused = true, todayLog = SharedDailyLogDto(customSymptoms = listOf("cramps")), phase = "LUTEAL_ESTIMATE")
        assertEquals(PartnerDashboardDto(sharingPaused = true), PartnerRefreshPolicy.permitted(answer))
        assertEquals(shared, PartnerRefreshPolicy.permitted(shared))
    }

    private fun supersedes(askedAt: String, stored: String?, now: String = "2026-09-21T09:00:02Z") =
        PartnerRefreshPolicy.supersedes(Instant.parse(askedAt), stored, Instant.parse(now))

    @Test
    fun `an answer to an older question comes too late`() {
        val stored = "2026-09-21T09:00:00Z"
        assertFalse(supersedes("2026-09-21T08:59:59Z", stored))
        assertTrue(supersedes("2026-09-21T09:00:01Z", stored))
        assertTrue(supersedes(stored, stored))
        assertTrue(supersedes(stored, null))
        assertTrue(supersedes(stored, "yesterday"))
    }

    /** Otherwise it would show for weeks what the other person has stopped sharing long ago. */
    @Test
    fun `a clock that was ahead does not keep the old answer`() {
        assertTrue(supersedes("2026-09-21T09:00:00Z", stored = "2026-10-21T09:00:00Z"))
    }
}
