package de.lunara.app.data.remote

import de.lunara.app.core.network.GatewayCredentials
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class CredentialHeaderTest {
    private val origin = GatewayOrigin.fromBaseUrl("https://lunara.example.de/instance/")
    private val header = CredentialHeader(origin, "Authorization") { "Bearer own" }

    @Test
    fun `requests to the server carry the credential without being asked`() {
        assertEquals("Bearer own", sent("https://lunara.example.de/api/v1/meta").header("Authorization"))
    }

    @Test
    fun `no other server ever sees it`() {
        val foreign = listOf(
            "https://authentik.example.de/api/v1/meta",
            "http://lunara.example.de/api/v1/meta",
            "https://lunara.example.de:8443/api/v1/meta",
        )
        foreign.forEach { assertNull(it, sent(it).header("Authorization")) }
    }

    @Test
    fun `a header that is already there stays`() {
        val sent = sent("https://lunara.example.de/api/v1/meta") { header("Authorization", "Bearer other") }
        assertEquals(listOf("Bearer other"), sent.headers("Authorization"))
    }

    @Test
    fun `without a credential the request goes out unchanged`() {
        val sent = sent("https://lunara.example.de/api/v1/meta", CredentialHeader(origin, "Authorization") { null })
        assertNull(sent.header("Authorization"))
    }

    @Test
    fun `an origin is the scheme, the host and the port`() {
        assertTrue(origin.matches("https://lunara.example.de:443/anything".toHttpUrl()))
        assertFalse(origin.matches("https://lunara.example.de.evil.example/".toHttpUrl()))
    }

    @Test
    fun `a personal sign-in at the gateway wins over the shared one`() {
        val shared = GatewayCredentials("legacy-app", "legacy-secret")
        assertEquals("Bearer personal-token", GatewayAuthorizationPolicy.value(shared, "personal-token"))
        assertTrue(GatewayAuthorizationPolicy.value(shared, "  ")!!.startsWith("Basic "))
        assertNull(GatewayAuthorizationPolicy.value(null, null))
    }

    /** What would go over the wire. */
    private fun sent(url: String, interceptor: Interceptor = header, change: Request.Builder.() -> Unit = {}): Request {
        val request = Request.Builder().url(url).apply(change).build()
        lateinit var sent: Request
        val chain = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Interceptor.Chain::class.java)) { _, method, arguments ->
            when (method.name) {
                "request" -> request
                "proceed" -> {
                    sent = arguments[0] as Request
                    Response.Builder().request(sent).protocol(Protocol.HTTP_1_1).code(200).message("OK").build()
                }
                else -> error("Not part of this test: ${method.name}")
            }
        } as Interceptor.Chain
        interceptor.intercept(chain)
        return sent
    }
}

class BlockingTokenBridgePolicyTest {
    @Test
    fun rejectsMainThreadBridging() {
        assertThrows(IllegalStateException::class.java) {
            BlockingTokenBridgePolicy.requireBackgroundThread(true)
        }
    }

    @Test
    fun permitsOkHttpWorkerThreadBridging() {
        BlockingTokenBridgePolicy.requireBackgroundThread(false)
    }
}
