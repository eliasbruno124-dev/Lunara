package de.lunara.api.apis

import de.lunara.api.infrastructure.CollectionFormats.*
import retrofit2.http.*
import retrofit2.Response
import okhttp3.RequestBody
import com.squareup.moshi.Json

import de.lunara.api.models.CheckInDto
import de.lunara.api.models.CreateCheckInDto
import de.lunara.api.models.RespondCheckInDto

interface CheckInsApi {
    /**
     * POST api/v1/check-ins
     *
     *
     * Responses:
     *  - 201:
     *
     * @param createCheckInDto
     * @return [CheckInDto]
     */
    @POST("api/v1/check-ins")
    suspend fun checkInsCreate(@Body createCheckInDto: CreateCheckInDto): Response<CheckInDto>

    /**
     * POST api/v1/check-ins/{id}/dismiss
     *
     *
     * Responses:
     *  - 204:
     *
     * @param id
     * @return [Unit]
     */
    @POST("api/v1/check-ins/{id}/dismiss")
    suspend fun checkInsDismiss(@Path("id") id: kotlin.String): Response<Unit>

    /**
     * GET api/v1/check-ins
     *
     *
     * Responses:
     *  - 200:
     *
     * @return [kotlin.collections.List<CheckInDto>]
     */
    @GET("api/v1/check-ins")
    suspend fun checkInsList(): Response<kotlin.collections.List<CheckInDto>>

    /**
     * POST api/v1/check-ins/{id}/respond
     *
     *
     * Responses:
     *  - 201:
     *
     * @param id
     * @param respondCheckInDto
     * @return [CheckInDto]
     */
    @POST("api/v1/check-ins/{id}/respond")
    suspend fun checkInsRespond(@Path("id") id: kotlin.String, @Body respondCheckInDto: RespondCheckInDto): Response<CheckInDto>

}
