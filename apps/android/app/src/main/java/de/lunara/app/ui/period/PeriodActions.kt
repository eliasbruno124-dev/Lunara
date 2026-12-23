package de.lunara.app.ui.period

import de.lunara.app.ui.cycle.RecordedPeriod
import java.time.LocalDate

/** The same everywhere periods are shown. */
interface PeriodActions {
    fun startPeriod(on: LocalDate)
    fun endPeriod(id: String, on: LocalDate)

    /** Opens the editor, without a [period] for a new entry. */
    fun editPeriod(period: RecordedPeriod?)
}
