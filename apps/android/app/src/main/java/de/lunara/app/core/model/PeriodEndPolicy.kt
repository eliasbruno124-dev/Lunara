package de.lunara.app.core.model

import java.time.LocalDate

/** Derived bounds only: an assumed end must never replace a stored, unconfirmed null. */
object PeriodEndPolicy {
    private const val ASSUMED_DAYS = 5L
    private val datePattern = Regex("\\d{4}-\\d{2}-\\d{2}")

    fun parse(raw: String?): LocalDate? = raw?.takeIf(datePattern::matches)
        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun overlapEnd(start: LocalDate, end: LocalDate?): LocalDate =
        end ?: start.plusDays(ASSUMED_DAYS - 1)
}
