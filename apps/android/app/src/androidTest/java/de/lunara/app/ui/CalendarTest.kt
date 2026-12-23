package de.lunara.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.calendar.CalendarActions
import de.lunara.app.ui.calendar.CalendarScreen
import de.lunara.app.ui.calendar.CalendarState
import de.lunara.app.ui.partner.CalendarNotice
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarTest : ScreenTest() {
    private val calls = mutableListOf<String>()
    private val state = CalendarState(TODAY, PERIODS, PREDICTION, logs = emptyMap())

    private fun calendar(state: CalendarState = this.state, actions: CalendarActions? = recorder(calls), textSize: Float = 1f) =
        show(textSize = textSize) { CalendarScreen(state, actions) }

    @Test
    fun aSwipeAndTheArrowsTurnThePages() {
        calendar()
        compose.onNodeWithTag("calendar-pager").performTouchInput { swipeRight() }
        compose.onNodeWithTag("day-2026-11-07").assertIsDisplayed()
        compose.onNodeWithTag("calendar-previous").performClick()
        compose.onNodeWithTag("day-2026-10-09").assertIsDisplayed()
        compose.onNodeWithTag("calendar-today").performClick()
        compose.onNodeWithTag("day-2026-12-22").assertIsDisplayed()
        compose.onNodeWithTag("calendar-pager").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("day-2027-01-04").assertIsDisplayed()
    }

    @Test
    fun aForgottenPeriodStartsOnTheDayThatWasTapped() {
        calendar(state.copy(periods = PERIODS.drop(2)))
        compose.onNodeWithTag("calendar-previous").performClick()
        compose.onNodeWithTag("day-2026-11-07").performClick()
        compose.onNodeWithTag("calendar-start").performScrollTo().performClick()
        assertEquals(listOf("startPeriod(2026-11-07)"), calls)
    }

    @Test
    fun aRecordedDayLeadsToItsEntry() {
        calendar()
        compose.onNodeWithTag("day-2026-12-09").performClick()
        compose.onNodeWithTag("calendar-start").assertDoesNotExist()
        compose.onNodeWithTag("calendar-edit").performScrollTo().performClick()
        assertEquals(listOf("editPeriod(${PERIODS.first()})"), calls)
    }

    @Test
    fun aDayInThePastHasRoomForNotes() {
        calendar(state.copy(logs = mapOf(TODAY.minusDays(3) to LOG)))
        compose.onNodeWithTag("day-2026-12-19").performClick()
        compose.onNodeWithText("Went for a walk.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.edit)).performScrollTo().performClick()
        assertEquals(listOf("editLog(2026-12-19)"), calls)
    }

    @Test
    fun aDayToComeOnlyShowsTheEstimate() {
        calendar()
        compose.onNodeWithTag("calendar-next").performClick()
        compose.onNodeWithTag("day-2027-01-05").performClick()
        compose.onNode(hasText(text(R.string.day_expected)) and hasAnyAncestor(hasTestTag("calendar-day"))).performScrollTo().assertIsDisplayed()
        listOf("calendar-start", "calendar-edit", "today-log").forEach { compose.onAllNodesWithTag(it).assertCountEquals(0) }
    }

    @Test
    fun aScreenReaderLearnsEverythingAboutADay() {
        calendar()
        compose.onNodeWithTag("day-2026-12-09").assertContentDescriptionContains(
            listOf(text(R.string.cycle_day, 3), text(R.string.day_recorded)).joinToString(", "), substring = true,
        )
        compose.onNodeWithTag("day-2026-12-22").assertContentDescriptionContains(
            listOf(text(R.string.cycle_day, 16), text(R.string.day_fertile), text(R.string.today)).joinToString(", "), substring = true,
        )
    }

    @Test
    fun aPartnerCanLookAndChangeNothing() {
        calendar(CalendarState(TODAY, PERIODS, null, notices = listOf(CalendarNotice.FERTILITY_NOT_SHARED)), actions = null)
        compose.onNodeWithTag("day-2026-12-09").performClick()
        compose.onNodeWithText(text(R.string.day_recorded)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(CalendarNotice.FERTILITY_NOT_SHARED.text)).performScrollTo().assertIsDisplayed()
        listOf("calendar-start", "calendar-end", "calendar-edit", "today-log").forEach { compose.onAllNodesWithTag(it).assertCountEquals(0) }
    }

    @Test
    fun aPartnerIsNotToldThatNothingWasRecordedWhenItIsNotShared() {
        calendar(CalendarState(TODAY, emptyList(), PREDICTION, notices = listOf(CalendarNotice.PERIODS_NOT_SHARED)), actions = null)
        compose.onNodeWithTag("day-2026-12-09").performClick()
        compose.onNodeWithText(text(CalendarNotice.PERIODS_NOT_SHARED.text)).performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText(text(R.string.day_without_period)).assertCountEquals(0)
        compose.onAllNodes(hasContentDescription(text(R.string.day_without_period), substring = true)).assertCountEquals(0)
        compose.onAllNodesWithText(text(R.string.legend_recorded)).assertCountEquals(0)
        compose.onNodeWithText(text(R.string.legend_expected)).assertExists()
    }

    @Test
    fun largeTextKeepsTheActionsInReach() {
        calendar(textSize = 2f)
        compose.onNodeWithTag("calendar-start").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(listOf("startPeriod(2026-12-22)"), calls)
    }

    @Test
    fun largeTextDoesNotBreakTheNameOfTheMonth() {
        show(textSize = 2f) { Box(Modifier.width(360.dp)) { CalendarScreen(state, recorder(calls)) } }
        compose.onNodeWithTag("calendar-previous").performClick()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("November 2026").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val lines = List(layout.lineCount) { "November 2026".substring(layout.getLineStart(it), layout.getLineEnd(it)).trim() }
        assertEquals("November 2026", lines.joinToString(" "))
    }
}
