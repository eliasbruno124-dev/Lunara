package de.lunara.app.data.repository

import de.lunara.app.data.remote.dto.SharingSettingsDto
import de.lunara.app.data.remote.dto.UpdateSharingRequest
import javax.inject.Inject
import javax.inject.Singleton

/** What the tracking person lets the partner see. */
@Singleton
class SharingRepository @Inject constructor(private val api: SessionApi) {
    suspend fun load(owner: SessionBinding): SharingSettingsDto = api.call(owner, PATH) { sharing(it) }

    suspend fun change(owner: SessionBinding, changes: UpdateSharingRequest): SharingSettingsDto =
        api.call(owner, PATH) { updateSharing(it, changes) }

    private companion object {
        const val PATH = "api/v1/sharing"
    }
}

/** The settings as they will be once the server has accepted [change]. */
internal fun SharingSettingsDto.with(change: UpdateSharingRequest) = copy(
    sharePrediction = change.sharePrediction ?: sharePrediction,
    sharePeriodDates = change.sharePeriodDates ?: sharePeriodDates,
    sharePhase = change.sharePhase ?: sharePhase,
    shareFlow = change.shareFlow ?: shareFlow,
    sharePain = change.sharePain ?: sharePain,
    shareMood = change.shareMood ?: shareMood,
    shareEnergy = change.shareEnergy ?: shareEnergy,
    shareSleep = change.shareSleep ?: shareSleep,
    shareSymptoms = change.shareSymptoms ?: shareSymptoms,
    shareNotes = change.shareNotes ?: shareNotes,
    shareFertileWindow = change.shareFertileWindow ?: shareFertileWindow,
    allowSymptomBasedTips = change.allowSymptomBasedTips ?: allowSymptomBasedTips,
    tipsEnabled = change.tipsEnabled ?: tipsEnabled,
    checkInsEnabled = change.checkInsEnabled ?: checkInsEnabled,
    sharingPaused = change.sharingPaused ?: sharingPaused,
)
