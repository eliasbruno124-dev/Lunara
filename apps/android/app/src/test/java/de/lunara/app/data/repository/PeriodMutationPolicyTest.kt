package de.lunara.app.data.repository

import de.lunara.app.data.local.PeriodEntity
import de.lunara.app.data.sync.MutationTimestampPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class PeriodMutationPolicyTest {
    @Test
    fun `only an open period can be ended by the primary action`() {
        assertTrue(PeriodMutationPolicy.canEnd(period("open", "2026-08-10", null)))
        assertEquals(
            false,
            PeriodMutationPolicy.canEnd(period("closed", "2026-08-10", "2026-08-12")),
        )
    }

    @Test
    fun `an end-only edit is treated as a real period change`() {
        val current = PeriodEntity(
            id = "period",
            userId = "tracker",
            startDate = "2026-08-10",
            endDate = null,
            createdAt = "",
            updatedAt = "",
        )

        assertTrue(
            PeriodMutationPolicy.datesChanged(
                current,
                LocalDate.parse("2026-08-10"),
                LocalDate.parse("2026-08-12"),
            ),
        )
        assertEquals(
            false,
            PeriodMutationPolicy.datesChanged(current, LocalDate.parse("2026-08-10"), null),
        )
    }

    @Test
    fun `conflicted and resolving records remain read only until explicit resolution completes`() {
        assertEquals(true, SyncEditPolicy.isBlocked("CONFLICT"))
        assertEquals(true, SyncEditPolicy.isBlocked("RESOLVING"))
        assertEquals(false, SyncEditPolicy.isBlocked("PENDING"))
        assertEquals(false, SyncEditPolicy.isBlocked("SYNCED"))
    }

    @Test
    fun `fixed width mutation timestamps sort chronologically across nanoseconds and seconds`() {
        val millisecond = MutationTimestampPolicy.format(Instant.parse("2026-08-13T10:00:00.123Z"))
        val nextNanosecond = MutationTimestampPolicy.format(Instant.parse("2026-08-13T10:00:00.123000001Z"))
        val finalNanosecond = MutationTimestampPolicy.format(Instant.parse("2026-08-13T10:00:00.999999999Z"))
        val nextSecond = MutationTimestampPolicy.format(Instant.parse("2026-08-13T10:00:01Z"))

        assertEquals("2026-08-13T10:00:00.123000000Z", millisecond)
        assertEquals("2026-08-13T10:00:00.123000001Z", nextNanosecond)
        assertEquals("2026-08-13T10:00:00.999999999Z", finalNanosecond)
        assertEquals("2026-08-13T10:00:01.000000000Z", nextSecond)
        assertEquals(
            listOf(millisecond, nextNanosecond, finalNanosecond, nextSecond),
            listOf(nextSecond, nextNanosecond, finalNanosecond, millisecond).sorted(),
        )
    }

    @Test
    fun `repository date policy rejects future and reversed periods`() {
        val today = LocalDate.parse("2026-08-13")

        PeriodDatePolicy.requireValid(LocalDate.parse("2026-08-10"), null, today)
        PeriodDatePolicy.requireValid(
            LocalDate.parse("2026-08-10"),
            LocalDate.parse("2026-08-13"),
            today,
        )
        assertThrows(PeriodDateInFutureException::class.java) {
            PeriodDatePolicy.requireValid(
                LocalDate.parse("2026-08-10"),
                LocalDate.parse("2026-08-14"),
                today,
            )
        }
        assertThrows(InvalidPeriodRangeException::class.java) {
            PeriodDatePolicy.requireValid(
                LocalDate.parse("2026-08-10"),
                LocalDate.parse("2026-08-09"),
                today,
            )
        }
    }

    @Test
    fun `period overlap policy accepts adjacent closed ranges but rejects shared boundary days`() {
        val existing = period("existing", "2026-07-10", "2026-07-14")
        val today = LocalDate.parse("2026-08-16")

        assertEquals(
            false,
            PeriodOverlapPolicy.hasOverlap(
                listOf(existing),
                LocalDate.parse("2026-07-15"),
                LocalDate.parse("2026-07-18"),
                today,
            ),
        )
        assertTrue(
            PeriodOverlapPolicy.hasOverlap(
                listOf(existing),
                LocalDate.parse("2026-07-14"),
                LocalDate.parse("2026-07-18"),
                today,
            ),
        )
    }

    @Test
    fun `unconfirmed periods overlap for five days and allow a subsequent period`() {
        val existing = period("open", "2026-08-10", null)
        val today = LocalDate.parse("2026-08-16")

        assertFalse(PeriodOverlapPolicy.hasOverlap(listOf(existing), LocalDate.parse("2026-08-15"), null, today))
        assertTrue(PeriodOverlapPolicy.hasOverlap(listOf(existing), LocalDate.parse("2026-08-14"), null, today))
        assertFalse(PeriodOverlapPolicy.hasOverlap(listOf(existing), LocalDate.parse("2026-08-05"), null, today))
        assertTrue(PeriodOverlapPolicy.hasOverlap(listOf(existing), LocalDate.parse("2026-08-06"), null, today))

        // The assumption never removes the late manual correction capability.
        assertTrue(PeriodMutationPolicy.canEnd(existing))
        assertFalse(PeriodOverlapPolicy.hasOverlap(listOf(existing), LocalDate.parse("2026-08-10"), LocalDate.parse("2026-08-16"), today, "open"))
        val next = period("next", "2026-08-15", null)
        assertTrue(PeriodOverlapPolicy.hasOverlap(listOf(existing, next), LocalDate.parse("2026-08-10"), LocalDate.parse("2026-08-16"), today, "open"))

        assertTrue(
            PeriodOverlapPolicy.hasOverlap(
                listOf(existing),
                LocalDate.parse("2026-08-12"),
                null,
                today,
            ),
        )
        assertEquals(
            false,
            PeriodOverlapPolicy.hasOverlap(
                listOf(existing),
                LocalDate.parse("2026-07-01"),
                LocalDate.parse("2026-07-05"),
                today,
            ),
        )
    }

    @Test
    fun `period overlap policy excludes the edited record and ignores invalid or deleted data`() {
        val current = period("current", "2026-08-10", null)
        val malformed = period("malformed", "not-a-date", null)
        val deleted = period("deleted", "2026-08-12", null).copy(deletedAt = "2026-08-13T00:00:00Z")
        val today = LocalDate.parse("2026-08-16")

        assertEquals(
            false,
            PeriodOverlapPolicy.hasOverlap(
                listOf(current, malformed, deleted),
                LocalDate.parse("2026-08-10"),
                null,
                today,
                excludingId = "current",
            ),
        )
    }

    private fun period(id: String, startDate: String, endDate: String?) = PeriodEntity(
        id = id,
        userId = "tracker",
        startDate = startDate,
        endDate = endDate,
        createdAt = "",
        updatedAt = "",
        syncState = "SYNCED",
    )
}
