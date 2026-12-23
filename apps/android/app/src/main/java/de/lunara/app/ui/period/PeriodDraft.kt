package de.lunara.app.ui.period

import androidx.compose.runtime.Immutable
import de.lunara.app.ui.cycle.RecordedPeriod
import java.time.LocalDate

/** Which day the next tap in the calendar sets. */
enum class Boundary { START, END }

/** The dates of an entry while they are being chosen. */
@Immutable
data class PeriodDraft(val start: LocalDate?, val end: LocalDate?, val choosing: Boundary) {
    fun pick(day: LocalDate): PeriodDraft = when {
        // The first day usually comes first, so the last one is up next.
        choosing == Boundary.START -> PeriodDraft(day, end?.takeIf { it >= day }, Boundary.END)
        // Nothing ends before it starts. Somebody who taps an earlier day means the start.
        start == null || day < start -> copy(start = day)
        else -> copy(end = day)
    }

    fun withoutEnd(): PeriodDraft = copy(end = null, choosing = Boundary.END)

    companion object {
        fun of(period: RecordedPeriod?): PeriodDraft =
            PeriodDraft(period?.start, period?.end, if (period == null) Boundary.START else Boundary.END)
    }
}
