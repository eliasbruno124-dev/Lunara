package de.lunara.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.lunara.app.R
import de.lunara.app.ui.cycle.RecordedPeriod
import de.lunara.app.ui.period.PeriodEditor
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodEditorTest : ScreenTest() {
    private val calls = mutableListOf<String>()
    private var busy by mutableStateOf(false)
    private var problem by mutableStateOf<Int?>(null)

    private fun editor(period: RecordedPeriod?, periods: List<RecordedPeriod> = PERIODS) = show {
        PeriodEditor(
            period, periods, TODAY, busy, problem,
            onSave = { start, end -> calls += "save $start $end" },
            onDelete = { calls += "delete" },
            onDismiss = { calls += "dismiss" },
        )
    }

    private fun pick(day: String) = compose.onNodeWithTag("day-$day").performScrollTo().performClick()

    @Test
    fun aPeriodCanReachIntoTheNextMonth() {
        editor(null, PERIODS.drop(1))
        compose.onNodeWithTag("period-save").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("calendar-previous").performScrollTo().performClick()
        pick("2026-11-29")
        compose.onNodeWithTag("calendar-next").performScrollTo().performClick()
        pick("2026-12-02")
        compose.onNodeWithTag("period-save").performScrollTo().performClick()
        assertEquals(listOf("save 2026-11-29 2026-12-02"), calls)
    }

    @Test
    fun anEntryWithoutAnEndIsFine() {
        editor(null)
        pick("2026-12-21")
        compose.onNodeWithText(text(R.string.last_day_help)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("period-save").performScrollTo().performClick()
        assertEquals(listOf("save 2026-12-21 null"), calls)
    }

    @Test
    fun anEndCanBeTakenBack() {
        editor(PERIODS.first())
        compose.onNodeWithTag("period-end-clear").performScrollTo().performClick()
        compose.onNodeWithTag("period-save").performScrollTo().performClick()
        assertEquals(listOf("save 2026-12-07 null"), calls)
    }

    @Test
    fun twoPeriodsNeverShareADay() {
        editor(null)
        compose.onNodeWithTag("day-2026-12-09").assertIsNotEnabled()
        pick("2026-12-05")
        pick("2026-12-13")
        compose.onNodeWithText(text(R.string.problem_overlap)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("period-save").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun nobodyCanRecordTomorrow() {
        editor(null)
        compose.onNodeWithTag("day-2026-12-22").assertIsEnabled()
        compose.onNodeWithTag("day-2026-12-23").assertIsNotEnabled()
        compose.onNodeWithTag("calendar-next").assertIsNotEnabled()
    }

    @Test
    fun deletingTakesASecondThought() {
        editor(PERIODS.first())
        compose.onNodeWithTag("period-delete").performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.delete_period_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.keep)).performClick()
        assertEquals(emptyList<String>(), calls)

        compose.onNodeWithTag("period-delete").performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.delete)).performClick()
        assertEquals(listOf("delete"), calls)
    }

    @Test
    fun aFailedAttemptLosesNothing() {
        editor(null)
        pick("2026-12-19")
        pick("2026-12-21")
        compose.runOnIdle { busy = true }
        compose.onNodeWithTag("period-save").performScrollTo().assertIsNotEnabled()

        compose.runOnIdle { busy = false; problem = R.string.period_not_saved }
        compose.onNodeWithText(text(R.string.period_not_saved)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("period-save").performScrollTo().performClick()
        assertEquals(listOf("save 2026-12-19 2026-12-21"), calls)
    }
}
