package de.lunara.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.lunara.app.R
import de.lunara.app.core.model.UserRole
import de.lunara.app.notifications.NotificationPreferences
import de.lunara.app.ui.settings.RemindersActions
import de.lunara.app.ui.settings.RemindersPage
import de.lunara.app.ui.settings.RemindersState
import org.junit.Assert.assertEquals
import org.junit.Test

class RemindersTest : ScreenTest() {
    private var state by mutableStateOf(RemindersState(UserRole.TRACKER, NotificationPreferences(master = true)))
    private var openedSystemSettings = false

    private val actions = object : RemindersActions {
        override fun switchOn(on: Boolean) = change { it.copy(master = on) }

        override fun change(change: (NotificationPreferences) -> NotificationPreferences) {
            state = state.copy(reminders = change(state.reminders))
        }

        override fun openSystemSettings() {
            openedSystemSettings = true
        }
    }

    private fun page(state: RemindersState = this.state) {
        this.state = state
        show { RemindersPage(this.state, actions, onBack = {}) }
    }

    @Test
    fun theRestAppearsOnceRemindersAreOn() {
        page(RemindersState(UserRole.TRACKER, NotificationPreferences()))
        compose.onNodeWithTag("notification-period-tomorrow").assertDoesNotExist()
        compose.onNodeWithTag("notifications-master").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithTag("notification-period-tomorrow").performScrollTo().assertIsOn()
        compose.onNodeWithTag("notification-hide").performScrollTo().assertIsOn()
    }

    @Test
    fun whenAndroidSaysNoThePageSaysWhereToChangeIt() {
        page(state.copy(blocked = true))
        compose.onNodeWithTag("notifications-master").assertIsOff()
        compose.onNodeWithTag("notification-period-tomorrow").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.open_system_settings)).performClick()
        assertEquals(true, openedSystemSettings)
    }

    @Test
    fun aTrackingPersonIsRemindedOfTheirDay() {
        page()
        compose.onNodeWithTag("notification-partner-tip").assertDoesNotExist()
        compose.onNodeWithTag("notification-fertile-tomorrow").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("notification-daily-log").performScrollTo().performClick()
        assertEquals(NotificationPreferences(master = true, dailyLogReminder = true), state.reminders)

        compose.runOnIdle { state = state.copy(fertilityEstimated = true) }
        compose.onNodeWithTag("notification-fertile-tomorrow").performScrollTo().assertIsEnabled()
    }

    @Test
    fun aPartnerIsRemindedOfTheTip() {
        page(state.copy(role = UserRole.PARTNER))
        compose.onNodeWithTag("notification-daily-log").assertDoesNotExist()
        compose.onNodeWithTag("notification-fertile-tomorrow").performScrollTo().assertIsEnabled()
        compose.onNodeWithTag("notification-partner-tip").performScrollTo().performClick()
        assertEquals(NotificationPreferences(master = true, partnerTip = true), state.reminders)
    }

    @Test
    fun aTimeIsChangedInADialog() {
        page()
        val time = compose.onNodeWithTag("notification-time").performScrollTo()
        time.assert(hasStateDescription("09:00")).performClick()
        compose.onNodeWithText(text(R.string.time_apply)).assertIsDisplayed().performClick()
        compose.onNodeWithText(text(R.string.time_apply)).assertDoesNotExist()

        compose.runOnIdle { state = state.copy(reminders = state.reminders.copy(reminderHour = 18, reminderMinute = 5)) }
        time.performScrollTo().assert(hasStateDescription("18:05"))
        compose.onNodeWithTag("notification-quiet-start").performScrollTo().assert(hasStateDescription("22:00"))
        compose.onNodeWithTag("notification-quiet-end").performScrollTo().assert(hasStateDescription("08:00"))
    }

    @Test
    fun nobodyIsAskedToReadMoreThanTheyWant() {
        page()
        compose.onNode(hasText("1") and hasAnyAncestor(hasTestTag("notification-max-per-day"))).performScrollTo().performClick()
        assertEquals(1, state.reminders.maxPerDay)
    }
}
