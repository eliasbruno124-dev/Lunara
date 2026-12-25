package de.lunara.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.lunara.app.R
import de.lunara.app.ui.today.TrackerToday
import de.lunara.app.ui.today.TrackerTodayState
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TrackerTodayTest : ScreenTest() {
    private val calls = mutableListOf<String>()
    private val state = TrackerTodayState(TODAY, PERIODS, PREDICTION)
    private val open = period("2026-12-10", null)

    private fun today(state: TrackerTodayState, textSize: Float = 1f) = show(textSize = textSize) { TrackerToday(state, recorder(calls)) }

    @Test
    fun startsAPeriodWithOneTap() {
        today(state)
        compose.onNodeWithTag("forecast").assertIsDisplayed()
        compose.onNodeWithTag("cycle-strip").assertDoesNotExist()
        compose.onNodeWithTag("today-open-calendar").assertIsDisplayed().performClick()
        compose.onNodeWithTag("period-start").assertIsDisplayed().performClick()
        assertEquals(listOf("openCalendar()", "startPeriod(2026-12-22)"), calls)
    }

    @Test
    fun largeTextKeepsEverythingInReach() {
        today(state.copy(log = LOG), textSize = 2f)
        compose.onNodeWithTag("period-start").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText(text(R.string.edit)).performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText(text(R.string.open_history)).performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText(text(R.string.forecast_limits)).performScrollTo().assertIsDisplayed()
        assertEquals(listOf("startPeriod(2026-12-22)", "editLog()", "openHistory()"), calls)
    }

    @Test
    fun aPeriodEndsWithOneTapUntilFiveDaysAreOver() {
        var day by mutableStateOf(LocalDate.parse("2026-12-14"))
        show { TrackerToday(TrackerTodayState(day, listOf(open), null), recorder(calls)) }
        compose.onNodeWithTag("period-end").assertIsDisplayed().performClick()
        assertEquals(listOf("endPeriod(2026-12-10, 2026-12-14)"), calls)

        compose.runOnIdle { day = day.plusDays(1) }
        compose.onNodeWithTag("period-end").assertDoesNotExist()
        compose.onNodeWithTag("period-open-end").assertIsDisplayed()
        compose.onNodeWithTag("period-start").performScrollTo().assertIsEnabled()
    }

    @Test
    fun aMissingEndCanBeConfirmedCorrectedOrLeftOpen() {
        today(state.copy(periods = listOf(open)))
        listOf(R.string.open_end_yes, R.string.another_day, R.string.open_end_leave).forEach { answer ->
            compose.onNode(hasText(text(answer)) and hasAnyAncestor(hasTestTag("period-open-end"))).performScrollTo().performClick()
        }
        assertEquals(listOf("endPeriod(2026-12-10, 2026-12-14)", "editPeriod($open)", "leaveEndOpen(2026-12-10)"), calls)
    }

    @Test
    fun anEndLeftOpenIsNotAskedForAgain() {
        today(state.copy(periods = listOf(open), leftOpen = open.id))
        compose.onNodeWithTag("period-open-end").assertDoesNotExist()
    }

    @Test
    fun anOutdatedForecastSaysSo() {
        today(state.copy(pendingChanges = true))
        compose.onNodeWithText(text(R.string.forecast_recalculating)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("fertile-window").assertDoesNotExist()
    }

    @Test
    fun theFirstEntryNeedsNoExplanation() {
        today(TrackerTodayState(TODAY, emptyList(), null))
        compose.onNodeWithTag("period-start").assertIsDisplayed().performClick()
        compose.onNodeWithText(text(R.string.another_day)).performClick()
        compose.onNodeWithText(text(R.string.import_hint_link)).performScrollTo().performClick()
        assertEquals(listOf("startPeriod(2026-12-22)", "editPeriod(null)", "openImport()"), calls)
    }

    @Test
    fun aQuestionTakesTwoTapsToAnswer() {
        today(state.copy(question = question(received = true), partnerName = "Sam"))
        compose.onNodeWithText(text(R.string.check_in_asks, "Sam")).assertIsDisplayed()
        compose.onNodeWithTag("check-in-send").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.reply_rest)).performScrollTo().performClick()
        compose.onNodeWithTag("check-in-send").performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithTag("check-in-dismiss").performScrollTo().performClick()
        assertEquals(listOf("answer(question, ${text(R.string.reply_rest)})", "dismiss(question)"), calls)
    }

    @Test
    fun anAnswerNeedsAConnection() {
        today(state.copy(question = question(received = true), online = false))
        compose.onNodeWithText(text(R.string.reply_rest)).performScrollTo().performClick()
        compose.onNodeWithTag("check-in-send").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("check-in-dismiss").performScrollTo().assertIsNotEnabled()
    }
}
