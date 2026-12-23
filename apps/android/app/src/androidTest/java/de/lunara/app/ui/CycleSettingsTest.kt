package de.lunara.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher.Companion.keyIsDefined
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import de.lunara.app.R
import de.lunara.app.data.repository.CycleSettings
import de.lunara.app.ui.cycle.LifePhase
import de.lunara.app.ui.settings.CycleSettingsPage
import de.lunara.app.ui.settings.CycleSettingsState
import de.lunara.app.ui.settings.Remote
import org.junit.Assert.assertEquals
import org.junit.Test

class CycleSettingsTest : ScreenTest() {
    private var settings by mutableStateOf(CycleSettings())
    private var reloads = 0

    private fun page(loaded: Remote<CycleSettings>? = null, reachable: Boolean = true) = show {
        CycleSettingsPage(
            CycleSettingsState(loaded ?: Remote.of(settings), reachable),
            onChange = { change -> settings = change(settings) },
            onReload = { reloads += 1 },
            onBack = {},
        )
    }

    /** The field itself. While it is switched off, nothing can be written into it. */
    private fun length(tag: String) = compose.onNode(keyIsDefined(SemanticsProperties.EditableText) and hasAnyAncestor(hasTestTag(tag)))

    @Test
    fun aLifePhaseIsPickedFromAList() {
        page()
        compose.onNode(hasClickAction() and hasAnyAncestor(hasTestTag("life-phase"))).performScrollTo().performClick()
        compose.onNodeWithText(text(LifePhase.PREGNANCY.text)).performScrollTo().performClick()
        assertEquals(CycleSettings(specialMode = "PREGNANCY"), settings)
        compose.onNodeWithText(text(R.string.life_phase_active)).assertIsDisplayed()
    }

    @Test
    fun aLengthIsSavedOnItsOwn() {
        settings = CycleSettings(predictionPaused = true)
        page()
        length("typical-cycle").performScrollTo().performTextInput("2x8")
        compose.onNode(hasText(text(R.string.save)) and hasAnyAncestor(hasTestTag("typical-cycle"))).performScrollTo().performClick()
        length("typical-period").performScrollTo().performTextInput("5")
        length("typical-period").performImeAction()
        assertEquals(CycleSettings(typicalCycleLength = 28, typicalPeriodLength = 5, predictionPaused = true), settings)

        length("typical-cycle").performScrollTo().performTextClearance()
        length("typical-cycle").performImeAction()
        assertEquals(null, settings.typicalCycleLength)
    }

    @Test
    fun anImpossibleLengthIsRefused() {
        settings = CycleSettings(typicalCycleLength = 28)
        page()
        length("typical-cycle").performScrollTo().performTextReplacement("8")
        length("typical-cycle").performImeAction()
        compose.onNodeWithText(text(R.string.days_between, 15, 90)).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText(text(R.string.save)) and hasAnyAncestor(hasTestTag("typical-cycle"))).assertIsNotEnabled()
        assertEquals(28, settings.typicalCycleLength)
    }

    @Test
    fun estimatesAreAChoice() {
        page()
        compose.onNodeWithTag("forecast-enabled").performScrollTo().assertIsOn().performClick().assertIsOff()
        compose.onNodeWithTag("fertility-enabled").performScrollTo().assertIsOff().performClick().assertIsOn()
        assertEquals(CycleSettings(predictionPaused = true, fertilityEstimated = true), settings)
    }

    @Test
    fun withoutTheServerNothingCanBeChanged() {
        page(reachable = false)
        compose.onNodeWithText(text(R.string.settings_need_connection)).performScrollTo().assertIsDisplayed()
        listOf("forecast-enabled", "fertility-enabled").forEach { compose.onNodeWithTag(it).assertIsNotEnabled() }
        length("typical-cycle").assertIsNotEnabled()
    }

    @Test
    fun settingsThatDidNotArriveCanBeAskedForAgain() {
        page(loaded = Remote(status = Remote.Status.FAILED))
        compose.onNodeWithText(text(R.string.settings_not_loaded)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.try_again)).performClick()
        assertEquals(1, reloads)
    }
}
