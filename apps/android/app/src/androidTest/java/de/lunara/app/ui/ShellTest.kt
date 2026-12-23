package de.lunara.app.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import de.lunara.app.R
import de.lunara.app.core.model.EntryKind
import de.lunara.app.core.model.RefusalReason
import de.lunara.app.core.model.RefusedEntry
import de.lunara.app.ui.format.rememberDateText
import de.lunara.app.ui.shell.AppFrame
import de.lunara.app.ui.shell.EndedSession
import de.lunara.app.ui.shell.SessionNotice
import de.lunara.app.ui.shell.SyncDialog
import de.lunara.app.ui.shell.SyncState
import de.lunara.app.ui.shell.SyncStatus
import de.lunara.app.ui.shell.Tab
import org.junit.Assert.assertEquals
import org.junit.Test

/** What surrounds every screen: the tabs, where the entries are, and a session that has ended. */
class ShellTest : ScreenTest() {
    private val calls = mutableListOf<String>()
    private var tab by mutableStateOf(Tab.TODAY)
    private var sync by mutableStateOf(SyncState())
    private var session by mutableStateOf(EndedSession(asPartner = false, name = "Alex", username = "alex"))

    @Test
    fun everyTabLeadsSomewhere() {
        show { AppFrame(tab, onTab = { tab = it }, SnackbarHostState()) { Text("screen ${tab.name}") } }
        Tab.entries.forEach {
            compose.onNodeWithTag(it.tag).performClick().assertIsSelected()
            compose.onNodeWithText("screen ${it.name}").assertIsDisplayed()
        }
    }

    @Test
    fun theStatusSaysWhereTheEntriesAre() {
        show { SyncStatus(sync, onOpen = { calls += "open" }) }
        fun expect(text: String, state: SyncState) {
            compose.runOnIdle { sync = state }
            compose.onNodeWithTag("sync-status").assertTextContains(text)
        }
        expect(text(R.string.sync_done), SyncState())
        expect(counted(R.plurals.sync_waiting, 1), SyncState(waiting = 1))
        expect(text(R.string.sync_running), SyncState(waiting = 1, running = true))
        expect(text(R.string.sync_offline), SyncState(online = false, waiting = 1))
        expect(text(R.string.sync_unreachable), SyncState(serverReachable = false))
        expect(text(R.string.sync_refused), SyncState(online = false, refused = listOf(refused(RefusalReason.CHANGED))))
        compose.onNodeWithTag("sync-status").performClick()
        assertEquals(listOf("open"), calls)
    }

    private fun refused(reason: RefusalReason, deletes: Boolean = false) =
        RefusedEntry(EntryKind.PERIOD, reason.name, TODAY.minusDays(15), TODAY.minusDays(11), deletes, reason)

    private fun of(entry: RefusedEntry, tag: String) = compose.onNode(hasTestTag(tag) and hasAnyAncestor(hasTestTag("refused-${entry.id}")))

    @Test
    fun everyRefusedEntryNeedsItsOwnDecision() {
        val changed = refused(RefusalReason.CHANGED)
        val overlap = refused(RefusalReason.OVERLAP)
        sync = SyncState(refused = listOf(changed, overlap))
        show { SyncDialog(sync, recorder(calls), rememberDateText(TODAY), onDismiss = {}) }
        compose.onNodeWithText(counted(R.plurals.sync_help_refused, 2)).assertIsDisplayed()
        compose.onNodeWithTag("sync-now").assertDoesNotExist()

        compose.onNodeWithText(text(R.string.refused_changed)).performScrollTo().assertIsDisplayed()
        of(changed, "sync-again").performScrollTo().assert(hasText(text(R.string.send_anyway))).performClick()
        compose.onNodeWithText(text(R.string.refused_overlap)).performScrollTo().assertIsDisplayed()
        of(overlap, "sync-again").performScrollTo().assert(hasText(text(R.string.send_again))).performClick()
        assertEquals(listOf("sendAgain($changed)", "sendAgain($overlap)"), calls)
    }

    @Test
    fun discardingAsksFirst() {
        val gone = refused(RefusalReason.DELETED)
        sync = SyncState(refused = listOf(gone))
        show { SyncDialog(sync, recorder(calls), rememberDateText(TODAY), onDismiss = {}) }
        of(gone, "sync-again").assertDoesNotExist()

        of(gone, "sync-discard").performScrollTo().performClick()
        compose.onNodeWithTag("sync-dialog").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.cancel)).performClick()
        assertEquals(emptyList<String>(), calls)

        of(gone, "sync-discard").performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.discard_changes)).performClick()
        assertEquals(listOf("discard($gone)"), calls)
        compose.runOnIdle { sync = SyncState() }
        compose.onNodeWithText(text(R.string.sync_help_done)).assertIsDisplayed()
    }

    @Test
    fun aDeletionIsNamedAsOne() {
        sync = SyncState(online = false, refused = listOf(refused(RefusalReason.CHANGED, deletes = true)))
        lateinit var range: String
        show {
            val dates = rememberDateText(TODAY)
            range = dates.range(TODAY.minusDays(15), TODAY.minusDays(11))
            SyncDialog(sync, recorder(calls), dates, onDismiss = {})
        }
        val period = text(R.string.period_range, range)
        compose.onNodeWithText(text(R.string.refused_deletion, period)).assertIsDisplayed()
        compose.onNodeWithTag("sync-discard").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun waitingChangesCanBeSentNow() {
        sync = SyncState(waiting = 2)
        show { SyncDialog(sync, recorder(calls), rememberDateText(TODAY), onDismiss = {}) }
        compose.onNodeWithText(counted(R.plurals.sync_help_waiting, 2)).assertIsDisplayed()
        compose.onNodeWithTag("sync-now").performClick()
        assertEquals(listOf("syncNow()"), calls)
        compose.runOnIdle { sync = SyncState(online = false, waiting = 2) }
        compose.onNodeWithTag("sync-now").assertIsNotEnabled()
    }

    @Test
    fun signingInAgainOnlyTakesThePassword() {
        show { SessionNotice(session, recorder(calls)) }
        compose.onNodeWithTag("session-recovery-action").performClick()
        compose.runOnIdle { session = session.copy(asksPassword = true) }
        compose.onNodeWithTag("session-username").assertTextContains("alex").assertIsNotEnabled()
        compose.onNodeWithTag("session-sign-in").assertIsNotEnabled()
        compose.onNodeWithTag("session-password").performTextInput("Synthetic tracker password 1!")
        compose.onNodeWithTag("session-password").performImeAction()
        assertEquals(listOf("signInAgain()", "signIn(alex, Synthetic tracker password 1!)"), calls)
    }

    @Test
    fun anOldSignInAsksForTheUsernameToo() {
        session = EndedSession(asPartner = true, name = "Sam", asksPassword = true, provider = "Authentik")
        show { SessionNotice(session, recorder(calls)) }
        compose.onNodeWithTag("session-username").performTextInput("sam")
        compose.onNodeWithTag("session-password").performTextInput("Synthetic partner password 1!")
        compose.onNodeWithTag("session-sign-in").performClick()
        compose.onNodeWithTag("session-provider").performClick()
        assertEquals(listOf("signIn(sam, Synthetic partner password 1!)", "useProvider()"), calls)
    }

    @Test
    fun somebodyElsesAccountIsNotLetIn() {
        session = session.copy(problem = R.string.other_account)
        show { SessionNotice(session, recorder(calls)) }
        compose.onNodeWithText(text(R.string.other_account, "Alex")).assertIsDisplayed()
    }
}
