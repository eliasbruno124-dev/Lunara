package de.lunara.app.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.lunara.app.R
import de.lunara.app.core.model.UserRole
import de.lunara.app.ui.settings.AboutPage
import de.lunara.app.ui.settings.ColorScheme
import de.lunara.app.ui.settings.DisplaySettingsPage
import de.lunara.app.ui.settings.DisplaySettingsState
import de.lunara.app.ui.settings.SOURCE_URL
import de.lunara.app.ui.settings.SettingsList
import de.lunara.app.ui.settings.SettingsSection
import de.lunara.app.ui.settings.SharedWithMePage
import de.lunara.app.ui.settings.SharedWithMeState
import org.junit.Assert.assertEquals
import org.junit.Test

/** The list and the pages that only show something or change this device. */
class SettingsTest : ScreenTest() {
    private val calls = mutableListOf<String>()

    @Test
    fun everyoneFindsWhatTheyCanUse() {
        val sections = SettingsSection.available(UserRole.PARTNER, withServer = true)
        show { SettingsList(sections, onOpen = { calls += it.name }) }
        sections.forEach { compose.onNodeWithTag("settings-section-${it.name.lowercase()}").performScrollTo().performClick() }
        assertEquals(sections.map { it.name }, calls)
        compose.onNodeWithText(text(R.string.settings_cycle)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.settings_wishes)).assertDoesNotExist()
    }

    @Test
    fun theLookOfTheAppChangesAtOnce() {
        show { DisplaySettingsPage(DisplaySettingsState(german = true, ColorScheme.SYSTEM, screenshotsBlocked = true), recorder(calls), onBack = { calls += "back" }) }
        compose.onNodeWithText("Deutsch").assertIsSelected()
        compose.onNodeWithText("English").performClick()
        compose.onNodeWithText(text(R.string.theme_dark)).performClick()
        compose.onNodeWithTag("block-screenshots").performClick()
        compose.onNodeWithTag("back").performClick()
        assertEquals(listOf("useGerman(false)", "useColors(DARK)", "blockScreenshots(false)", "back"), calls)
    }

    @Test
    fun aLinkSaysWhereItLeads() {
        val donation = "https://donations.example/lunara"
        show { AboutPage("1.7.0", serverVersion = null, donation, onOpen = { calls += it }, onLicenses = { calls += "licenses" }, onBack = {}) }
        compose.onNodeWithText("1.7.0").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.version_server)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.source_code)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.licenses)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.support_link)).performScrollTo().performClick()
        assertEquals(listOf(SOURCE_URL, "licenses"), calls)

        compose.onNodeWithText(donation).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.support_open)).performClick()
        assertEquals(donation, calls.last())
    }

    @Test
    fun aPartnerSeesWhatIsShared() {
        show { SharedWithMePage(SharedWithMeState("Alex", periods = true, fertileWindow = false, questions = false), onBack = {}) }
        compose.onAllNodesWithText(text(R.string.is_shared)).assertCountEquals(1)
        compose.onAllNodesWithText(text(R.string.is_not_shared)).assertCountEquals(1)
        compose.onAllNodesWithText(text(R.string.is_switched_off)).assertCountEquals(1)
    }

    @Test
    fun whatAnOlderServerLeavesOutIsNotGuessed() {
        show { SharedWithMePage(SharedWithMeState("Alex"), onBack = {}) }
        listOf(R.string.is_shared, R.string.is_not_shared, R.string.is_possible, R.string.is_switched_off).forEach {
            compose.onNodeWithText(text(it)).assertDoesNotExist()
        }
    }
}
