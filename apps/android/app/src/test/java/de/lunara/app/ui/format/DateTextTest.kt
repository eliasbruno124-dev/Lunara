package de.lunara.app.ui.format

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/** The same cases as `format.test.ts` in the web app. */
class DateTextTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = day("2026-12-22")
    private val german = DateText(Locale.forLanguageTag("de-DE"), today, zone)
    private val english = DateText(Locale.forLanguageTag("en-GB"), today, zone)

    @Test
    fun `the year is left out while it is obvious`() {
        assertEquals("7. Dezember", german.day(day("2026-12-07")))
        assertEquals("4 January", english.day(day("2027-01-04")))
        assertEquals("7. März 2026", german.day(day("2026-03-07")))
        assertEquals("7. Nov.", german.day(day("2026-11-07"), short = true))
        assertEquals("7. März", german.dayInYear(day("2026-03-07")))
    }

    @Test
    fun `the month is named once unless it changes`() {
        assertEquals("4. bis 9. Januar", german.range(day("2027-01-04"), day("2027-01-09")))
        assertEquals("4 to 9 January", english.range(day("2027-01-04"), day("2027-01-09")))
        assertEquals("29. Dezember bis 2. Januar", german.range(day("2026-12-29"), day("2027-01-02")))
        assertEquals("4. Januar", german.range(day("2027-01-04"), day("2027-01-04")))
        assertEquals("29. Dezember 2025 bis 2. Januar 2026", german.range(day("2025-12-29"), day("2026-01-02")))
        assertEquals("27 February to 3 March 2026", english.range(day("2026-02-27"), day("2026-03-03")))
    }

    @Test
    fun `weekdays and months follow the language of the app`() {
        assertEquals("Dienstag, 22. Dezember", german.weekday(today))
        assertEquals("Tuesday 22 December 2026", english.weekday(today, year = true))
        assertEquals("Dezember 2026", german.month(YearMonth.of(2026, 12)))
        assertEquals(listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So"), DayOfWeek.entries.map(german::weekdayInitials))
        assertEquals("Sunday", english.weekdayName(DayOfWeek.SUNDAY))
    }

    @Test
    fun `a moment names its day only when it was not today`() {
        fun moment(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant()
        val now = moment("2026-12-22T20:00")
        assertEquals("19:42", german.moment(moment("2026-12-22T19:42"), now))
        assertEquals("21. Dezember, 07:05", german.moment(moment("2026-12-21T07:05"), now))
        assertEquals("23 December, 07:05", english.moment(moment("2026-12-23T07:05"), now))
    }

    @Test
    fun `numbers use the decimal sign of the language`() {
        assertEquals("28,5", german.number(28.5))
        assertEquals("28.5", english.number(28.5))
        assertEquals("29", german.number(29.0))
    }

    private fun day(text: String) = LocalDate.parse(text)
}
