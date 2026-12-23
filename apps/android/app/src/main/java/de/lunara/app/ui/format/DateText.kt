package de.lunara.app.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import de.lunara.app.R
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/** Within half a year nobody wonders which year is meant. */
private const val OBVIOUS_YEAR_DAYS = 183

/**
 * Dates the way people say them: "7. Dezember", "4. bis 9. Januar", "19:42".
 * The web app follows the same rules, see `apps/web/src/i18n/format.ts`.
 */
@Stable
class DateText(private val locale: Locale, private val today: LocalDate, private val zone: ZoneId = ZoneId.systemDefault()) {
    private val german = locale.language == "de"
    private val dayOnly = if (german) "d." else "d"

    /** "7. Dezember", with the year once it is no longer obvious. */
    fun day(date: LocalDate, short: Boolean = false): String =
        text(date, "$dayOnly ${month(short)}${if (yearIsObvious(date)) "" else " uuuu"}")

    /** Without the year, where a heading already names it. */
    fun dayInYear(date: LocalDate, short: Boolean = false): String = text(date, "$dayOnly ${month(short)}")

    /** "4. bis 9. Januar". The month is only repeated when it changes. */
    fun range(from: LocalDate, to: LocalDate, short: Boolean = false): String {
        if (from == to) return day(from, short)
        val pattern = when {
            YearMonth.from(from) == YearMonth.from(to) -> dayOnly
            from.year == to.year || yearIsObvious(from) -> "$dayOnly ${month(short)}"
            else -> "$dayOnly ${month(short)} uuuu"
        }
        return "${text(from, pattern)} ${if (german) "bis" else "to"} ${day(to, short)}"
    }

    fun range(dates: ClosedRange<LocalDate>, short: Boolean = false): String = range(dates.start, dates.endInclusive, short)

    /** "Dienstag, 22. Dezember" */
    fun weekday(date: LocalDate, year: Boolean = false): String =
        text(date, "EEEE${if (german) "," else ""} $dayOnly MMMM${if (year) " uuuu" else ""}")

    /** "Dezember 2026" */
    fun month(month: YearMonth): String = text(month.atDay(1), "LLLL uuuu")

    fun weekdayName(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL_STANDALONE, locale)

    fun weekdayInitials(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT_STANDALONE, locale).take(2)

    /** "19:42" today, "21. Dezember, 19:42" on any other day. In the time zone of this device. */
    fun moment(instant: Instant, now: Instant = Instant.now()): String {
        val moment = instant.atZone(zone)
        val time = DateTimeFormatter.ofPattern("HH:mm", locale).format(moment)
        val sameDay = moment.toLocalDate() == now.atZone(zone).toLocalDate()
        return if (sameDay) time else "${dayInYear(moment.toLocalDate())}, $time"
    }

    /** Half days appear when an even number of cycles has no single middle value. */
    fun number(value: Double): String =
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(value)

    private fun month(short: Boolean) = if (short) "MMM" else "MMMM"

    private fun yearIsObvious(date: LocalDate) = abs(ChronoUnit.DAYS.between(date, today)) <= OBVIOUS_YEAR_DAYS

    private fun text(date: LocalDate, pattern: String) = DateTimeFormatter.ofPattern(pattern, locale).format(date)
}

/** Follows the language of the texts around it, which can differ from the one of the device. */
@Composable
fun rememberDateText(today: LocalDate): DateText {
    val language = stringResource(R.string.language_tag)
    return remember(language, today) { DateText(Locale.forLanguageTag(language), today) }
}

/** The language the texts are in. A device can be set to one that Lunara does not speak. */
@Composable
fun shownLanguage(): String = Locale.forLanguageTag(stringResource(R.string.language_tag)).language
