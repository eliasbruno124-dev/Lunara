package de.lunara.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import de.lunara.app.R
import de.lunara.app.ui.today.PartnerToday
import de.lunara.app.ui.today.PartnerTodayState
import org.junit.Assert.assertEquals
import org.junit.Test

class PartnerTodayTest : ScreenTest() {
    private val calls = mutableListOf<String>()
    private val shared = PartnerTodayState(TODAY, "Alex", loaded = true, periods = PERIODS, prediction = PREDICTION, log = LOG, tip = TIP, canAsk = true)
    private var state by mutableStateOf(shared)

    private fun today(state: PartnerTodayState = shared) {
        this.state = state
        show { PartnerToday(this.state, recorder(calls), onOpenSource = { calls += "open $it" }, onAsk = { calls += "ask $it" }) }
    }

    @Test
    fun showsWhatIsSharedAndNoWayToChangeIt() {
        today()
        compose.onNodeWithText(text(R.string.cycle_day, 16)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.shared_today, "Alex")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("forecast").performScrollTo().assertIsDisplayed()
        listOf("period-start", "period-end", "period-edit", "period-open-end", "today-log").forEach { compose.onAllNodesWithTag(it).assertCountEquals(0) }
    }

    @Test
    fun claimsNothingBeforeThereIsAnAnswer() {
        today(PartnerTodayState(TODAY, name = null, loaded = false))
        compose.onNodeWithText(text(R.string.today)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.loading)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.nothing_shared)).assertDoesNotExist()

        compose.runOnIdle { state = state.copy(reachable = false) }
        compose.onNodeWithText(text(R.string.not_loaded_yet)).assertIsDisplayed()

        compose.runOnIdle { state = PartnerTodayState(TODAY, "Alex", loaded = true) }
        compose.onNodeWithText(text(R.string.nothing_shared)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.nothing_shared_help, "Alex")).assertIsDisplayed()
    }

    @Test
    fun aPauseSaysWhoPausedIt() {
        today(PartnerTodayState(TODAY, "Alex", loaded = true, sharingPaused = true))
        compose.onNodeWithText(text(R.string.sharing_is_paused)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.sharing_is_paused_help, "Alex")).assertIsDisplayed()
        compose.onNodeWithTag("partner-action-card").assertDoesNotExist()
    }

    @Test
    fun aTipCanBeReplacedPraisedOrRefused() {
        today()
        listOf(R.string.tip_next, R.string.tip_helpful, R.string.tip_reject).forEach {
            compose.onNodeWithText(text(it)).performScrollTo().performClick()
        }
        assertEquals(listOf("next()", "rate()", "reject()"), calls)

        compose.runOnIdle { state = state.copy(tip = TIP.copy(rated = true)) }
        compose.onNodeWithText(text(R.string.tip_helpful)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.tip_rated)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aSourceOpensOnlyWhenSomebodyWantsToReadIt() {
        today()
        compose.onNodeWithText("Period pain (NHS)").performScrollTo().performClick()
        assertEquals(listOf("open https://www.nhs.uk/symptoms/period-pain/"), calls)
    }

    @Test
    fun aWishSaysWhoseItIs() {
        today(shared.copy(tip = TIP.copy(personal = true, source = null)))
        compose.onNodeWithText(text(R.string.tip_personal, "Alex")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("tip-source").assertDoesNotExist()
    }

    @Test
    fun asksInOwnWordsOrInThoseOfLunara() {
        today()
        compose.onNodeWithTag("check-in-ask").performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.ask_default)).performScrollTo().performTextInput(" Tea? ")
        compose.onNodeWithTag("check-in-ask").performScrollTo().performClick()
        assertEquals(listOf("ask null", "ask Tea?"), calls)
    }

    @Test
    fun oneQuestionAtATime() {
        today(shared.copy(lastQuestion = question(received = false)))
        compose.onNodeWithTag("check-in-waiting").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("check-in-ask").assertDoesNotExist()

        compose.runOnIdle { state = state.copy(lastQuestion = question(received = false, response = "Bread, please.")) }
        compose.onNodeWithText("Bread, please.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("check-in-ask").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun nothingCanBeSentWithoutAConnection() {
        today(shared.copy(online = false))
        compose.onNodeWithText(text(R.string.tip_helpful)).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("check-in-ask").performScrollTo().assertIsNotEnabled()
    }
}
