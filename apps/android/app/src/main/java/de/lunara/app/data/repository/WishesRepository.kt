package de.lunara.app.data.repository

import de.lunara.app.data.remote.dto.CarePreferencesDto
import de.lunara.app.data.remote.dto.CreatePersonalTipRequest
import de.lunara.app.data.remote.dto.PersonalTipDto
import de.lunara.app.data.remote.dto.UpdateCarePreferencesRequest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** What helps the tracking person: a few general answers and wishes in their own words. */
@Singleton
class WishesRepository @Inject constructor(private val api: SessionApi) {
    suspend fun care(owner: SessionBinding): CarePreferencesDto = api.call(owner, CARE) { carePreferences(it) }

    suspend fun changeCare(owner: SessionBinding, changes: UpdateCarePreferencesRequest): CarePreferencesDto =
        api.call(owner, CARE) { updateCarePreferences(it, changes) }

    suspend fun wishes(owner: SessionBinding): List<PersonalTipDto> = api.call(owner, WISHES) { personalTips(it) }

    suspend fun addWish(owner: SessionBinding, title: String, reason: String, action: String): PersonalTipDto {
        val wish = wishRequest(title, reason, action)
        return api.call(owner, WISHES) { createPersonalTip(it, wish) }
    }

    suspend fun removeWish(owner: SessionBinding, id: String) =
        api.send(owner, "$WISHES/${pathId(id)}") { disablePersonalTip(it) }

    private companion object {
        const val CARE = "api/v1/care-preferences"
        const val WISHES = "api/v1/tips/custom"
    }
}

/** The server takes one line per field and refuses line breaks. */
internal fun wishRequest(title: String, reason: String, action: String): CreatePersonalTipRequest {
    fun String.inOneLine() = trim().replace(Regex("\\s+"), " ")
    return CreatePersonalTipRequest(UUID.randomUUID().toString(), title.inOneLine(), reason.inOneLine(), action.inOneLine())
}

/** The answers as they will be once the server has accepted [change]. */
internal fun CarePreferencesDto.with(change: UpdateCarePreferencesRequest) = copy(
    likesWarmth = change.likesWarmth ?: likesWarmth,
    likesCuddling = change.likesCuddling ?: likesCuddling,
    likesSpace = change.likesSpace ?: likesSpace,
    likesSnacks = change.likesSnacks ?: likesSnacks,
    likesConversation = change.likesConversation ?: likesConversation,
    likesHouseholdHelp = change.likesHouseholdHelp ?: likesHouseholdHelp,
    likesReminders = change.likesReminders ?: likesReminders,
)
