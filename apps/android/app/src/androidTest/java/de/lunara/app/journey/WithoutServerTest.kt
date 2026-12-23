package de.lunara.app.journey

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import de.lunara.app.R
import de.lunara.app.core.model.UserRole
import de.lunara.app.ui.settings.SettingsSection
import de.lunara.app.ui.shell.Tab
import de.lunara.app.ui.today.Symptom
import org.junit.Assert.assertTrue
import org.junit.Test

/** One person and one phone, from the first start until everything is erased. */
class WithoutServerTest : Journey("local") {
    @Test
    fun everythingStaysOnThePhone() {
        start()
        recordCycles()
        picture("history")
        lookAtToday()
        describeToday()
        lookIntoTheCalendar()
        allowNotifications()
        visit(SettingsSection.available(UserRole.TRACKER, withServer = false))
        turnOnReminders()
        changeTheDisplay()
        changeTheLanguage()
        eraseEverything()
    }

    private fun start() {
        see("welcome")
        assertTrue("Nobody can take pictures until somebody allows it", screenshotsBlocked)
        picture("welcome")
        tap("local-mode-start")
        see("local-mode-confirm")
        picture("start-here")
        tap("local-mode-confirm")
        see("tracker-dashboard")
        picture("first-entry")
    }

    private fun lookAtToday() {
        tap(Tab.TODAY.tag)
        seeCycleDay()
        see("forecast")
        picture("today")
        // A tap too many is taken back where it happened.
        tap("period-start")
        tapText(text(R.string.undo))
        seeCycleDay()
    }

    private fun describeToday() {
        val german = language == "de"
        val note = if (german) "Der Spaziergang hat gutgetan." else "The walk did me good."
        val ownWord = if (german) "Kalte Füße" else "Cold feet"
        tapText(text(R.string.day_log_add))
        see("day-log")
        choose("log-pain", "2")
        choose("log-symptoms", Symptom.FATIGUE.text(german))
        // It counts although nobody adds it to the others first.
        type(hasTestTag("log-symptom-other"), ownWord)
        type(hasTestTag("log-note"), note)
        picture("day-log")
        onItsSide { see(hasTestTag("log-note")).assertTextContains(note) }
        tap("today-log-save")
        see(hasText(note))
        see(hasText(ownWord, substring = true))
        picture("today-described")
        onItsSide {
            seeCycleDay()
            picture("today-landscape")
        }
    }

    private fun lookIntoTheCalendar() {
        tap(Tab.CALENDAR.tag)
        see("calendar-screen")
        picture("calendar")
        tap("calendar-previous")
        see("calendar-today")
        picture("calendar-earlier")
        tap("calendar-today")
        seeGone("calendar-today")
        tap("day-$today")
        see(hasText(text(R.string.cycle_day, CYCLE_DAY)) and hasAnyAncestor(hasTestTag("calendar-day")))
    }

    private fun turnOnReminders() {
        open(SettingsSection.REMINDERS)
        tap("notifications-master")
        see("notification-time")
        picture("reminders")
    }

    private fun changeTheDisplay() {
        open(SettingsSection.DISPLAY)
        // Off, on and off again. The pictures have switched it off for the moment.
        tap("block-screenshots")
        tap("block-screenshots")
        wait("Screenshots are still allowed") { screenshotsBlocked }
        tap("block-screenshots")
        wait("Screenshots are still blocked") { !screenshotsBlocked }

        tapText(text(R.string.theme_dark))
        tap(Tab.TODAY.tag)
        picture("today-dark")
        tap(Tab.CALENDAR.tag)
        picture("calendar-dark")
        open(SettingsSection.DISPLAY)
        tapText(text(R.string.theme_system))
    }

    /** The page stays where it is and speaks another language. */
    private fun changeTheLanguage() {
        val names = mapOf("de" to "Deutsch", "en" to "English")
        val first = language
        (names.keys - first + first).forEach { next ->
            tapText(names.getValue(next))
            wait("The app does not speak $next") { language == next }
            seePage(SettingsSection.DISPLAY)
        }
    }

    private fun eraseEverything() {
        open(SettingsSection.DATA_ON_DEVICE)
        tap("erase")
        see("erase-confirm")
        picture("erase")
        tap(hasText(text(R.string.erase_confirm)) and hasClickAction() and hasAnyAncestor(hasTestTag("erase-confirm")))
        see("welcome")
        wait("The new start allows screenshots") { screenshotsBlocked }
    }
}
