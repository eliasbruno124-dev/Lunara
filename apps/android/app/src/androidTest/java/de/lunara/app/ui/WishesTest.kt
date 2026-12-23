package de.lunara.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import de.lunara.app.R
import de.lunara.app.data.remote.dto.CarePreferencesDto
import de.lunara.app.ui.settings.Remote
import de.lunara.app.ui.settings.Wish
import de.lunara.app.ui.settings.WishesPage
import de.lunara.app.ui.settings.WishesState
import org.junit.Assert.assertEquals
import org.junit.Test

class WishesTest : ScreenTest() {
    private val calls = mutableListOf<String>()
    private val wish = Wish("wish", "No plans for the evening", "Some days every decision is one too many.", "Choose the food and order it.")
    private var state by mutableStateOf(WishesState("Sam", Remote.of(CarePreferencesDto(likesWarmth = true)), Remote.of(listOf(wish))))

    private fun page() = show { WishesPage(state, recorder(calls), onBack = {}) }

    @Test
    fun aKindOfHelpIsChosenWithOneTap() {
        page()
        compose.onNodeWithText(text(R.string.care_warmth)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.care_space)).performScrollTo().performClick()
        assertEquals(listOf("change(WARMTH, false)", "change(SPACE, true)"), calls)
    }

    @Test
    fun aWishNeedsAllThreeParts() {
        state = state.copy(writing = true)
        page()
        compose.onNodeWithTag("wish-title").performScrollTo().performTextInput("  Quiet, please ")
        compose.onNodeWithTag("wish-reason").performScrollTo().performTextInput("I get headaches.")
        compose.onNodeWithTag("wish-save").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("wish-action").performScrollTo().performTextInput("Turn the music down.")
        compose.onNodeWithTag("wish-save").performScrollTo().performClick()
        assertEquals(listOf("saveWish(Quiet, please, I get headaches., Turn the music down.)"), calls)
    }

    @Test
    fun aFailedAttemptKeepsTheWords() {
        state = state.copy(writing = true)
        page()
        compose.onNodeWithTag("wish-title").performTextInput("Quiet, please")
        compose.runOnIdle { state = state.copy(problem = true) }
        compose.onNodeWithText(text(R.string.change_not_saved)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("wish-title").assertTextContains("Quiet, please")
    }

    @Test
    fun removingAWishTakesASecondThought() {
        page()
        compose.onNodeWithText(text(R.string.remove_value)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.wish_remove_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.keep)).performClick()
        assertEquals(emptyList<String>(), calls)

        compose.onNodeWithText(text(R.string.remove_value)).performScrollTo().performClick()
        compose.onNode(hasText(text(R.string.remove_value)) and !hasAnyAncestor(hasTestTag("wishes"))).performClick()
        assertEquals(listOf("removeWish(wish)"), calls)
    }

    @Test
    fun wishesNeedTheServer() {
        page()
        compose.onNodeWithTag("wish-add").performScrollTo().assertIsEnabled()
        compose.runOnIdle { state = state.copy(online = false) }
        compose.onNodeWithTag("wish-add").assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.settings_need_connection)).performScrollTo().assertIsDisplayed()
    }
}
