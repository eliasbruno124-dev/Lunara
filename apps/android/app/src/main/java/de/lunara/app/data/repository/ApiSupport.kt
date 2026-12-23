package de.lunara.app.data.repository

import com.google.gson.JsonParser
import retrofit2.Response
import java.util.UUID

/** @param fromProxy not Lunara has answered, but something in front of it. */
class ApiException(
    val status: Int,
    message: String = "api_error_$status",
    val fromProxy: Boolean = false,
) : Exception(message)

fun <T> Response<T>.requireBody(): T {
    if (!isSuccessful) throw failure()
    return body() ?: throw ApiException(code(), "empty_response")
}

/**
 * Lunara explains every refusal. A proxy has pages of its own, for example while the server behind it
 * restarts. They say nothing about what was asked for, unless it wants a sign-in or lets nobody through.
 */
fun Response<*>.failure(): ApiException {
    val answer = runCatching { errorBody()?.string() }.getOrNull().orEmpty()
    val fromProxy = !answer.isFromLunara()
    val status = if (fromProxy && code() in 400..499 && code() != 401 && code() != 403) 503 else code()
    return ApiException(status, answer.take(512).ifBlank { "api_error_$status" }, fromProxy)
}

private fun String.isFromLunara(): Boolean = runCatching { JsonParser.parseString(this).asJsonObject.has("statusCode") }.getOrDefault(false)

fun endpoint(baseUrl: String, path: String): String = baseUrl.trimEnd('/') + "/" + path.trimStart('/')

/** Ids come from the server. Nothing but a UUID becomes part of an address. */
fun pathId(id: String): String = UUID.fromString(id).toString()

internal fun gatewayProbeAccepted(
    statusCode: Int,
    healthStatus: String?,
    gatewayMode: String?,
): Boolean = statusCode in 200..299 &&
    healthStatus == "ok" &&
    (gatewayMode == null || gatewayMode == "authentik")
