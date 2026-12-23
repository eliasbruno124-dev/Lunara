package de.lunara.app.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import de.lunara.app.R
import de.lunara.app.data.remote.dto.SharingSettingsDto
import de.lunara.app.data.remote.dto.UpdateSharingRequest
import de.lunara.app.data.repository.Relationship
import de.lunara.app.ui.format.rememberDateText
import de.lunara.app.ui.settings.Invitation
import de.lunara.app.ui.settings.InvitationPlatform
import de.lunara.app.ui.settings.InvitationState
import de.lunara.app.ui.settings.PartnerPage
import de.lunara.app.ui.settings.PartnerState
import de.lunara.app.ui.settings.Remote
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class PartnerSettingsTest : ScreenTest() {
    private val calls = mutableListOf<String>()
    private val connected = PartnerState(Remote.of(Relationship(true, "Sam")), Remote.of(SharingSettingsDto()))
    private val alone = PartnerState(Remote.of(Relationship(false)), invitation = InvitationState("Alex"))
    private val invitation = Invitation(
        id = "invitation",
        code = "K7QM2XHD",
        link = "https://lunara.example/invite#invite=K7QM2XHD",
        createdAt = Instant.parse("2026-12-22T10:00:00Z"),
        expiresAt = null,
    )

    private fun page(state: PartnerState) = show {
        val platform = InvitationPlatform(share = { calls += "share $it" }, copy = { calls += "copy $it" }, scan = { calls += "scan" })
        PartnerPage(state, recorder(calls), platform, rememberDateText(TODAY), onBack = {})
    }

    private fun tap(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()

    @Test
    fun everySwitchChangesOneThing() {
        page(connected.copy(sharing = Remote.of(SharingSettingsDto(shareMood = true))))
        tap("share-pause")
        tap("share-periods")
        tap("share-mood")
        val expected = listOf(UpdateSharingRequest(sharingPaused = true), UpdateSharingRequest(sharePeriodDates = true), UpdateSharingRequest(shareMood = false))
        assertEquals(expected.map { "changeSharing($it)" }, calls)
    }

    @Test
    fun whatDependsOnSomethingElseWaitsForIt() {
        page(connected)
        compose.onNodeWithTag("share-fertility").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("share-symptom-tips").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.share_fertility_help)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun switchingOffIsAlwaysPossible() {
        page(connected.copy(sharing = Remote.of(SharingSettingsDto(shareFertileWindow = true, allowSymptomBasedTips = true))))
        compose.onNodeWithTag("share-fertility").performScrollTo().assertIsEnabled().assertIsOn().performClick()
        compose.onNodeWithTag("share-symptom-tips").performScrollTo().assertIsEnabled().performClick()
        val expected = listOf(UpdateSharingRequest(shareFertileWindow = false), UpdateSharingRequest(allowSymptomBasedTips = false))
        assertEquals(expected.map { "changeSharing($it)" }, calls)
    }

    @Test
    fun sharingNeedsTheServer() {
        page(connected.copy(online = false))
        compose.onNodeWithText(text(R.string.settings_need_connection)).performScrollTo().assertIsDisplayed()
        val switches = compose.onAllNodes(isToggleable())
        repeat(switches.fetchSemanticsNodes().size) { switches[it].assertIsNotEnabled() }
    }

    @Test
    fun nothingIsClaimedBeforeTheServerAnswered() {
        page(PartnerState(Remote()))
        compose.onNodeWithText(text(R.string.loading)).assertIsDisplayed()
        compose.onNodeWithTag("invitation-create").assertDoesNotExist()
        compose.onAllNodes(isToggleable()).assertCountEquals(0)
    }

    @Test
    fun anInvitationCanBePassedOnAndTakenBack() {
        page(alone.copy(invitation = InvitationState("Alex", invitation)))
        compose.onNodeWithText("K7QM2XHD").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.invite_qr)).assertExists()
        compose.onNodeWithText(text(R.string.share_link)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.copy_code)).performScrollTo().performClick()
        tap("invitation-revoke")
        assertEquals(listOf("share ${invitation.link}", "copy K7QM2XHD", "revokeInvitation(invitation)"), calls)
        compose.onNodeWithTag("invitation-create").assertDoesNotExist()
    }

    @Test
    fun aCodeMadeElsewhereCannotBeShownAgain() {
        page(alone.copy(invitation = InvitationState("Alex", invitation.copy(code = null, link = null))))
        compose.onNodeWithText(text(R.string.share_link)).assertDoesNotExist()
        compose.onNodeWithTag("invitation-revoke").performScrollTo().assertIsEnabled()
        tap("invitation-create")
        assertEquals(listOf("createInvitation()"), calls)
    }

    @Test
    fun anInvitationCanBeTypedPastedOrScanned() {
        page(alone)
        compose.onNodeWithTag("invitation-code").performScrollTo().performTextInput("k7qm-2xhd")
        compose.onNodeWithText(text(R.string.go_on)).performScrollTo().performClick()
        compose.onNodeWithTag("invitation-code").performImeAction()
        compose.onNodeWithText(text(R.string.scan_code)).performScrollTo().performClick()
        assertEquals(listOf("enterCode(k7qm-2xhd)", "enterCode(k7qm-2xhd)", "scan"), calls)
    }

    @Test
    fun acceptingSaysWhatChangesAndForWhom() {
        page(alone.copy(invitation = InvitationState("Alex", entered = "K7QM2XHD")))
        compose.onNodeWithText(text(R.string.accept_help, "Alex")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.accept_confirm)).performClick()
        compose.onNodeWithText(text(R.string.cancel)).performClick()
        assertEquals(listOf("acceptInvitation()", "discardCode()"), calls)
    }

    @Test
    fun invitingNeedsTheServer() {
        page(alone.copy(online = false))
        compose.onNodeWithTag("invitation-create").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("invitation-code").assertIsNotEnabled()
    }
}
