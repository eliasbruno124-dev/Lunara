package de.lunara.app.ui.main

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

private val LOOK_AGAIN: Duration = Duration.ofMinutes(1)

/** How long something keeps running that nobody looks at. Turning the phone takes less. */
internal const val LINGER_MS = 5_000L

/** The date on this device. It changes at midnight, but also on a trip or when somebody sets the clock. */
internal fun currentDay(now: () -> LocalDateTime = LocalDateTime::now): Flow<LocalDate> = flow {
    while (true) {
        val moment = now()
        emit(moment.toLocalDate())
        val midnight = moment.toLocalDate().plusDays(1).atStartOfDay()
        delay(minOf(Duration.between(moment, midnight), LOOK_AGAIN).toMillis() + 1)
    }
}.distinctUntilChanged()
