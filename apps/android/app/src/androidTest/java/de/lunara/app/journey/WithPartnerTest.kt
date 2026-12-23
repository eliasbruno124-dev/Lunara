package de.lunara.app.journey

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import de.lunara.app.R
import de.lunara.app.core.model.UserRole
import de.lunara.app.ui.settings.SettingsSection
import de.lunara.app.ui.shell.Tab
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/**
 * Two people and a server between them. They take turns with the same phone, so this also shows that
 * nothing of the one is left when the other signs in.
 *
 * `-e server` names an empty server, `-e setupCode` the code for its first account.
 */
class WithPartnerTest : Journey("server") {
    private val server get() = argument("server").orEmpty()
    private val alex = Person("Alex", "alex", "Synthetic tracker password 1!")
    private val sam = Person("Sam", "sam", "Synthetic partner password 1!")

    private class Person(val name: String, val username: String, val password: String)

    @Test
    fun whatOnePersonSharesReachesTheOther() {
        assumeTrue("Needs an empty server", server.isNotEmpty())
        val code = setUpAndInvite()
        joinAndAsk(code)
        answer()
    }

    private fun setUpAndInvite(): String {
        connect("server-start")
        type(R.string.setup_code, argument("setupCode").orEmpty())
        picture("setup")
        createAccount(alex)
        see("tracker-dashboard")
        recordCycles()
        seeSynced()
        tap(Tab.TODAY.tag)
        seeCycleDay()
        see("forecast")
        picture("today")
        writeWithoutConnection()
        visit(SettingsSection.available(UserRole.TRACKER, withServer = true))

        open(SettingsSection.PARTNER)
        tap("invitation-create")
        see("invitation-revoke")
        picture("invitation")
        return invitationCode().also { signOut() }
    }

    private fun joinAndAsk(code: String) {
        connect("invitation-start")
        type(hasTestTag("invitation-code"), code)
        picture("join")
        createAccount(sam)
        see("partner-dashboard")
        see("forecast")
        see("partner-action-card")
        picture("partner-today")
        tap(Tab.CALENDAR.tag)
        see("calendar-screen")
        picture("partner-calendar")
        tap(Tab.HISTORY.tag)
        see("history-screen")
        visit(SettingsSection.available(UserRole.PARTNER, withServer = true))
        tap(Tab.TODAY.tag)
        tap("check-in-ask")
        see("check-in-waiting")
        picture("partner-asked")
        signOut()
    }

    private fun answer() {
        connect("server-start")
        type(R.string.username, alex.username)
        type(R.string.password, alex.password)
        picture("sign-in")
        tap("account-submit")
        see("check-in-question")
        seeCycleDay()
        picture("question")
        tapText(text(R.string.reply_fine))
        tap("check-in-send")
        see("check-in-answered")
        open(SettingsSection.PARTNER)
        see(hasText(sam.name, substring = true))
        picture("sharing")
        signOut()
    }

    /** Only builds for development may talk to a server without encryption, and only after a yes. */
    private fun connect(way: String) {
        see("welcome")
        tap(way)
        type(hasTestTag("server-address"), server)
        if (server.startsWith("http://")) tapText(text(R.string.server_without_encryption))
        tap("server-connect")
        see("account-entry")
    }

    private fun createAccount(person: Person) {
        type(R.string.your_name, person.name)
        type(R.string.username, person.username)
        type(R.string.password, person.password)
        tap("account-submit")
    }

    private fun seeSynced() = see(hasTestTag("sync-status") and hasText(text(R.string.sync_done)), within = 90.seconds)

    /** What is written on the train arrives later. */
    private fun writeWithoutConnection() {
        withoutConnection {
            see(hasTestTag("sync-status") and hasText(text(R.string.sync_offline)))
            tapText(text(R.string.day_log_add))
            choose("log-energy", "7")
            tap("today-log-save")
            see(hasText(text(R.string.out_of_ten, 7)))
            picture("offline")
        }
        seeSynced()
    }

    /** It is only shown, never stored anywhere the test could look it up. */
    private fun invitationCode(): String = compose.onAllNodes(hasAnyAncestor(hasTestTag("invitation"))).fetchSemanticsNodes()
        .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
        .map { it.text }
        .single { it.matches(Regex("[A-Z0-9]{8,12}")) }
}
