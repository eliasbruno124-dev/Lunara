package de.lunara.app.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import de.lunara.app.R
import de.lunara.app.ui.today.DayLog
import de.lunara.app.ui.today.DayLogPage
import de.lunara.app.ui.today.DayLogState
import de.lunara.app.ui.today.FlowLevel
import de.lunara.app.ui.today.LogField
import de.lunara.app.ui.today.LogReaders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DayLogTest : ScreenTest() {
    private var saved: DayLog? = null
    private var closed = false

    private fun page(state: DayLogState) = show { DayLogPage(state, onSave = { _, log -> saved = log }, onClose = { closed = true }) }

    /** The numbers of a scale are only reachable by touch: for a screen reader the whole scale is one slider. */
    private fun tap(group: String, option: String) = compose.onNode(hasText(option) and hasAnyAncestor(hasTestTag(group)), useUnmergedTree = true)
        .performScrollTo().performClick()

    @Test
    fun aDayCanBeDescribed() {
        page(DayLogState(TODAY, TODAY, DayLog()))
        compose.onNodeWithTag("today-log-save").assertIsNotEnabled()
        tap("log-flow", text(FlowLevel.MEDIUM.text))
        tap("log-pain", "0")
        tap("log-energy", "8")
        tap("log-sleep", "10")
        compose.onNodeWithTag("log-symptom-other").performScrollTo().performTextInput("Cold feet")
        compose.onNodeWithTag("log-symptom-other").performImeAction()
        compose.onNodeWithTag("log-mood").performScrollTo().performTextInput("Calm")
        compose.onNodeWithTag("log-note").performScrollTo().performTextInput("First line\nSecond line")
        compose.onNodeWithTag("today-log-save").performClick()

        val expected = DayLog(FlowLevel.MEDIUM, pain = 0, mood = "Calm", energy = 8, sleep = 10, symptoms = listOf("Cold feet"), note = "First line\nSecond line")
        assertEquals(expected, saved)
    }

    /** Few people expect a word they typed to be lost because they did not add it to the others first. */
    @Test
    fun aTypedSymptomCountsWithoutBeingAdded() {
        page(DayLogState(TODAY, TODAY, DayLog(symptoms = listOf("Headache"))))
        compose.onNodeWithTag("log-symptom-other").performScrollTo().performTextInput("Cold feet")
        compose.onNodeWithContentDescription(text(R.string.close)).performScrollTo().performClick()
        compose.onNodeWithTag("day-log-discard").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.keep_editing)).performClick()

        compose.onNodeWithTag("today-log-save").performClick()
        assertEquals(DayLog(symptoms = listOf("Headache", "Cold feet")), saved)
    }

    @Test
    fun everythingCanBeTakenBack() {
        page(DayLogState(TODAY, TODAY, DayLog(FlowLevel.LIGHT, pain = 4, symptoms = listOf("Cold feet", "Headache"))))
        tap("log-flow", text(FlowLevel.LIGHT.text))
        tap("log-pain", text(R.string.remove_value))
        tap("log-symptoms", "Cold feet")
        compose.onNodeWithTag("today-log-save").performClick()
        assertEquals(DayLog(symptoms = listOf("Headache")), saved)
    }

    @Test
    fun aScreenReaderCanSetANumber() {
        page(DayLogState(TODAY, TODAY, DayLog()))
        val scale = compose.onNode(hasContentDescription(text(LogField.PAIN.text)) and hasAnyAncestor(hasTestTag("log-pain")))
        scale.assert(hasStateDescription(text(R.string.scale_empty)))
        scale.performSemanticsAction(SemanticsActions.SetProgress) { it(3f) }
        scale.assert(hasStateDescription(text(R.string.out_of_ten, 3)))
        compose.onNodeWithTag("today-log-save").performClick()
        assertEquals(DayLog(pain = 3), saved)
    }

    @Test
    fun nothingIsDroppedWithoutAsking() {
        page(DayLogState(TODAY, TODAY, LOG))
        tap("log-flow", text(FlowLevel.HEAVY.text))
        compose.onNodeWithContentDescription(text(R.string.close)).performScrollTo().performClick()
        compose.onNodeWithTag("day-log-discard").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.keep_editing)).performClick()
        assertEquals(false, closed)

        compose.onNodeWithContentDescription(text(R.string.close)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.discard_log)).performClick()
        assertTrue(closed)
        assertNull(saved)
    }

    @Test
    fun anUnchangedPageJustCloses() {
        page(DayLogState(TODAY, TODAY, LOG))
        compose.onNodeWithTag("today-log-save").assertIsNotEnabled()
        compose.onNodeWithContentDescription(text(R.string.close)).performClick()
        assertTrue(closed)
    }

    @Test
    fun thePageSaysWhoWillReadIt() {
        page(DayLogState(TODAY, TODAY, LOG, LogReaders("Sam", setOf(LogField.PAIN, LogField.MOOD))))
        val fields = "${text(LogField.PAIN.text)}, ${text(LogField.MOOD.text)}"
        compose.onNodeWithText(text(R.string.log_shared, "Sam", fields)).assertIsDisplayed()
    }

    @Test
    fun aProblemAppearsNextToTheButton() {
        page(DayLogState(TODAY, TODAY, LOG, problem = R.string.log_not_saved))
        compose.onNodeWithText(text(R.string.log_not_saved)).assertIsDisplayed()
    }
}
