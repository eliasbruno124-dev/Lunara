package de.lunara.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.lunara.app.R
import de.lunara.app.data.remote.dto.SharingSettingsDto
import de.lunara.app.data.remote.dto.UpdateSharingRequest
import de.lunara.app.data.repository.Relationship
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.format.DateText

@Immutable
data class PartnerState(
    val relationship: Remote<Relationship>,
    val sharing: Remote<SharingSettingsDto> = Remote(),
    /** The fertile window can only be shared while Lunara estimates one. */
    val fertilityEstimated: Boolean = false,
    val invitation: InvitationState = InvitationState(),
    val online: Boolean = true,
)

interface PartnerActions {
    val invitations: InvitationActions
    fun reload()
    fun changeSharing(change: UpdateSharingRequest)
}

/** The tracking person's side: who is connected and what they get to see. */
@Composable
internal fun PartnerPage(
    state: PartnerState,
    actions: PartnerActions,
    platform: InvitationPlatform,
    dates: DateText,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsPage(stringResource(R.string.settings_partner), onBack, modifier.testTag("partner-settings")) {
        val relationship = state.relationship.value
        when {
            relationship == null -> NotLoaded(state.relationship.failed, actions::reload)
            !relationship.connected -> InvitationSettings(state.invitation, actions.invitations, platform, dates, state.online)
            state.sharing.value == null -> NotLoaded(state.sharing.failed, actions::reload)
            else -> SharingSwitches(
                sharing = state.sharing.value,
                name = relationship.peerName ?: stringResource(R.string.the_other_person),
                fertilityEstimated = state.fertilityEstimated,
                enabled = state.online,
                onChange = actions::changeSharing,
            )
        }
        if (relationship != null && !state.online) Muted(stringResource(R.string.settings_need_connection))
    }
}

private class SharingSwitch(
    val tag: String,
    @param:StringRes val label: Int,
    val isOn: (SharingSettingsDto) -> Boolean,
    @param:StringRes val help: Int? = null,
    val change: (Boolean) -> UpdateSharingRequest,
)

private val CycleSwitches = listOf(
    SharingSwitch("share-periods", R.string.share_periods, { it.sharePeriodDates }) { UpdateSharingRequest(sharePeriodDates = it) },
    SharingSwitch("share-forecast", R.string.share_forecast, { it.sharePrediction }) { UpdateSharingRequest(sharePrediction = it) },
    SharingSwitch("share-phase", R.string.share_phase, { it.sharePhase }, R.string.share_phase_help) { UpdateSharingRequest(sharePhase = it) },
)

private val LogSwitches = listOf(
    SharingSwitch("share-flow", R.string.log_flow, { it.shareFlow }) { UpdateSharingRequest(shareFlow = it) },
    SharingSwitch("share-pain", R.string.log_pain, { it.sharePain }) { UpdateSharingRequest(sharePain = it) },
    SharingSwitch("share-mood", R.string.log_mood, { it.shareMood }) { UpdateSharingRequest(shareMood = it) },
    SharingSwitch("share-energy", R.string.log_energy, { it.shareEnergy }) { UpdateSharingRequest(shareEnergy = it) },
    SharingSwitch("share-sleep", R.string.log_sleep, { it.shareSleep }) { UpdateSharingRequest(shareSleep = it) },
    SharingSwitch("share-symptoms", R.string.log_symptoms, { it.shareSymptoms }) { UpdateSharingRequest(shareSymptoms = it) },
    SharingSwitch("share-note", R.string.log_note, { it.shareNotes }) { UpdateSharingRequest(shareNotes = it) },
)

@Composable
private fun SharingSwitches(
    sharing: SharingSettingsDto,
    name: String,
    fertilityEstimated: Boolean,
    enabled: Boolean,
    onChange: (UpdateSharingRequest) -> Unit,
) {
    @Composable
    fun SharingSwitch.item() = SwitchItem(stringResource(label), isOn(sharing), help?.let { stringResource(it) }, enabled, tag) { onChange(change(it)) }

    /** Something that depends on another setting can always be switched off, but not always on. */
    @Composable
    fun dependent(tag: String, @StringRes label: Int, isOn: Boolean, possible: Boolean, @StringRes help: Int?, change: (Boolean) -> UpdateSharingRequest) =
        SwitchItem(stringResource(label), isOn, help?.let { stringResource(it) }, enabled && (possible || isOn), tag) { onChange(change(it)) }

    Muted(stringResource(R.string.sharing_help, name))
    Switches(
        listOf(
            SwitchItem(stringResource(R.string.share_pause), sharing.sharingPaused, stringResource(R.string.share_pause_help, name), enabled, "share-pause") {
                onChange(UpdateSharingRequest(sharingPaused = it))
            },
        ),
    )
    Switches(
        title = stringResource(R.string.share_cycle),
        items = CycleSwitches.map { it.item() } + dependent(
            tag = "share-fertility",
            label = R.string.share_fertility,
            isOn = sharing.shareFertileWindow,
            possible = fertilityEstimated,
            help = if (fertilityEstimated) null else R.string.share_fertility_help,
        ) { UpdateSharingRequest(shareFertileWindow = it) },
    )
    Switches(
        title = stringResource(R.string.share_logs),
        text = stringResource(R.string.share_logs_today),
        items = LogSwitches.map { it.item() },
    )
    Switches(
        title = stringResource(R.string.share_companion),
        items = listOf(
            SwitchItem(stringResource(R.string.share_tips), sharing.tipsEnabled, stringResource(R.string.share_tips_help, name), enabled, "share-tips") {
                onChange(UpdateSharingRequest(tipsEnabled = it))
            },
            dependent(
                tag = "share-symptom-tips",
                label = R.string.share_symptom_tips,
                isOn = sharing.allowSymptomBasedTips,
                possible = sharing.shareSymptoms,
                help = R.string.share_symptom_tips_help,
            ) { UpdateSharingRequest(allowSymptomBasedTips = it) },
            SwitchItem(
                stringResource(R.string.share_check_ins),
                sharing.checkInsEnabled,
                stringResource(R.string.share_check_ins_help, name),
                enabled,
                "share-questions",
            ) { onChange(UpdateSharingRequest(checkInsEnabled = it)) },
        ),
    )
}
