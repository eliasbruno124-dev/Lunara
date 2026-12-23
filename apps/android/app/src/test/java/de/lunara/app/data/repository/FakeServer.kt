package de.lunara.app.data.repository

import de.lunara.app.data.remote.LunaraApi
import kotlinx.coroutines.yield
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn

/** @param arguments of the function called [name] in [LunaraApi]. The first one is the address. */
internal data class Call(val name: String, val arguments: List<Any?>) {
    val url: String get() = arguments.first() as String
}

/** The API of the server, answered by a test. */
internal fun fakeApi(answer: suspend (Call) -> Response<*>): LunaraApi {
    val api = LunaraApi::class.java
    return Proxy.newProxyInstance(api.classLoader, arrayOf(api)) { _, method, arguments ->
        val call = Call(method.name, arguments.dropLast(1))
        val exchange: suspend () -> Any? = {
            // A proxy may not throw what the interface does not announce, so failures take the way of a real answer.
            yield()
            answer(call)
        }
        @Suppress("UNCHECKED_CAST")
        exchange.startCoroutineUninterceptedOrReturn(arguments.last() as Continuation<Any?>)
    } as LunaraApi
}

/** [SessionApi] for [owner], who stays signed in with a token that is always accepted. */
internal fun fakeSessionApi(owner: SessionBinding, answer: suspend (Call) -> Response<*>): SessionApi {
    val gate = SessionCredentialGate()
    return SessionApi(
        guard = SessionGuard(gate) { owner },
        gate = gate,
        accessToken = { "token" },
        client = { _, _ -> fakeApi(answer) },
        renew = { false },
        report = { _, _, _, _, _ -> },
    )
}

internal fun refusal(status: Int): Response<Any> = page(status, """{"statusCode":$status}""")

/** An answer that somebody in front of Lunara gives. */
internal fun page(status: Int, content: String): Response<Any> = Response.error(status, content.toResponseBody())
