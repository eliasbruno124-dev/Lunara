package de.lunara.app.ui.main

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class TodayTest {
    private var clock = TODAY.atTime(23, 58, 30)
    private val days = mutableListOf<LocalDate>()

    private fun TestScope.watch() {
        backgroundScope.launch { currentDay { clock.plus(Duration.ofMillis(currentTime)) }.collect { days += it } }
        runCurrent()
    }

    @Test
    fun `the day changes right after midnight and only once`() = runTest {
        watch()
        advanceTimeBy(89.seconds)
        assertEquals(listOf(TODAY), days)

        advanceTimeBy(2.seconds)
        assertEquals(listOf(TODAY, TODAY.plusDays(1)), days)

        advanceTimeBy(20.hours)
        assertEquals(2, days.size)
    }

    @Test
    fun `a trip across the date line is noticed within a minute`() = runTest {
        clock = LocalDateTime.of(TODAY, LocalTime.NOON)
        watch()
        clock = clock.minusDays(1)
        advanceTimeBy(1.minutes + 1.seconds)
        assertEquals(listOf(TODAY, TODAY.minusDays(1)), days)
    }
}
