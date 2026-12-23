package de.lunara.app.data.repository

import de.lunara.app.data.remote.dto.CheckInDto
import de.lunara.app.data.remote.dto.CheckInResponseRequest
import de.lunara.app.data.remote.dto.CreateCheckInRequest
import javax.inject.Inject
import javax.inject.Singleton

/** Short questions between two people. They expire on the server and are never stored on this device. */
@Singleton
class CheckInRepository @Inject constructor(private val api: SessionApi) {
    suspend fun load(owner: SessionBinding): List<CheckInDto> = api.call(owner, PATH) { checkIns(it) }

    /** Without a [prompt] the server asks its default question in the language of the other person. */
    suspend fun ask(owner: SessionBinding, prompt: String?): CheckInDto =
        api.call(owner, PATH) { createCheckIn(it, CreateCheckInRequest(prompt)) }

    suspend fun answer(owner: SessionBinding, id: String, response: String): CheckInDto =
        api.call(owner, "$PATH/${pathId(id)}/respond") { answerCheckIn(it, CheckInResponseRequest(response)) }

    /** The other person does not learn about it. */
    suspend fun dismiss(owner: SessionBinding, id: String) =
        api.send(owner, "$PATH/${pathId(id)}/dismiss") { dismissCheckIn(it) }

    private companion object {
        const val PATH = "api/v1/check-ins"
    }
}
