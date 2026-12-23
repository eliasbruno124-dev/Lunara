package de.lunara.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** What somebody changed on this device meets what another device wrote in the meantime. */
class EditTest {
    private val opened = DayEntry("LIGHT", 3, "calm", 6, 7, listOf("CRAMPS", "Tired eyes"), "A note")

    @Test
    fun `only what was changed replaces what is there now`() {
        val now = DayEntry("HEAVY", 5, "worn out", 2, 4, listOf("CRAMPS"), "Another note")

        assertEquals(now.copy(painLevel = 8), Edit(opened, opened.copy(painLevel = 8)).appliedTo(now))
        assertEquals(now.copy(note = null), Edit(opened, opened.copy(note = null)).appliedTo(now))
        assertEquals(now, Edit(opened, opened).appliedTo(now))
    }

    @Test
    fun `without another device the entry is what somebody saw`() {
        val changed = DayEntry(null, 0, "calm", 9, null, listOf("Cold feet"), null)

        assertEquals(changed, Edit(opened, changed).appliedTo(opened))
    }

    @Test
    fun `symptoms are added and taken away one by one`() {
        val edit = Edit(opened, opened.copy(symptoms = listOf("CRAMPS", "HEADACHE")))

        assertEquals(listOf("CRAMPS", "NAUSEA", "HEADACHE"), edit.appliedTo(opened.copy(symptoms = listOf("CRAMPS", "Tired eyes", "NAUSEA"))).symptoms)
        assertEquals(listOf("HEADACHE"), edit.appliedTo(opened.copy(symptoms = listOf("HEADACHE"))).symptoms)
    }

    @Test
    fun `two entries for the same day become one`() {
        val there = DayEntry("LIGHT", 2, null, null, 7, listOf("CRAMPS"), "Written there")
        val here = DayEntry(null, 5, "calm", null, null, listOf("CRAMPS", "HEADACHE"), "Written here")

        val both = DayEntry("LIGHT", 5, "calm", null, 7, listOf("CRAMPS", "HEADACHE"), "Written there\n\nWritten here")
        assertEquals(both, there.joinedBy(here))
        assertEquals(both, both.joinedBy(DayEntry()))
        assertEquals("Written there", there.joinedBy(here.copy(note = "Written there")).note)
        assertEquals(DayEntry(), DayEntry().joinedBy(DayEntry()))
    }

    @Test
    fun `an end from another device stays when only the start is changed`() {
        val open = PeriodDates(LocalDate.of(2026, 9, 14), null)
        val now = open.copy(end = LocalDate.of(2026, 9, 18))
        val edit = Edit(open, open.copy(start = LocalDate.of(2026, 9, 13)))

        val merged = edit.appliedTo(now)

        assertEquals(PeriodDates(LocalDate.of(2026, 9, 13), LocalDate.of(2026, 9, 18)), merged)
        assertEquals(now, edit.reversed().appliedTo(merged))
    }
}
