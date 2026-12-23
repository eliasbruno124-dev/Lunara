package de.lunara.app.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.lunara.app.R
import de.lunara.app.ui.history.HistoryScreen
import de.lunara.app.ui.history.HistoryState
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryTest : ScreenTest() {
    private val calls = mutableListOf<String>()

    @Test
    fun everyCycleLeadsToItsEntry() {
        show { HistoryScreen(HistoryState(TODAY, PERIODS), onEdit = { calls += "edit ${it?.id}" }) }
        compose.onNodeWithText(text(R.string.length_range, 5, 27, 30)).assertIsDisplayed()
        compose.onNodeWithTag("cycle-2026-10-09").performScrollTo().performClick()
        compose.onNodeWithTag("period-add").performScrollTo().performClick()
        assertEquals(listOf("edit 2026-10-09", "edit null"), calls)
    }

    @Test
    fun aPartnerCanOnlyLook() {
        show { HistoryScreen(HistoryState(TODAY, PERIODS), onEdit = null) }
        compose.onNodeWithTag("cycle-2026-10-09").performScrollTo().assertIsDisplayed().assertHasNoClickAction()
        compose.onAllNodesWithTag("period-add").assertCountEquals(0)
    }

    @Test
    fun anEmptyHistorySaysHowItFills() {
        show { HistoryScreen(HistoryState(TODAY, emptyList()), onEdit = {}) }
        compose.onNodeWithText(text(R.string.history_empty)).assertIsDisplayed()
    }
}
