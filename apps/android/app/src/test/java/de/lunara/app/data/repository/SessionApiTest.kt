package de.lunara.app.data.repository

import de.lunara.app.core.model.UserRole
import de.lunara.app.data.preferences.AppMode
import de.lunara.app.data.sync.SessionRecoverySyncPolicy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class SessionApiTest {
    private val owner = SessionBinding("alex", UserRole.TRACKER, AppMode.SERVER, "https://lunara.example/")
    private val gate = SessionCredentialGate()
    private var signedIn: SessionBinding? = owner
    private var token = "old"
    private var renews = true
    private val sent = mutableListOf<Pair<String?, Call>>()
    private val reported = mutableListOf<Exception>()
    private var answer: suspend (token: String?) -> Response<*> = { Response.success(emptyList<Any>()) }

    private val api = SessionApi(
        guard = SessionGuard(gate) { signedIn },
        gate = gate,
        accessToken = { token },
        client = { _, token -> fakeApi { call -> sent += token to call; answer(token) } },
        renew = { rejected -> assertEquals(token, rejected); if (renews) token = "new"; renews },
        report = { failure, _, _, _, _ -> reported += failure },
    )

    private suspend fun ask(owner: SessionBinding = this.owner) = api.call(owner, "api/v1/check-ins") { checkIns(it) }
    private suspend fun failure(work: suspend () -> Unit) = runCatching { work() }.exceptionOrNull()

    @Test
    fun `asks the server of the account`() = runTest {
        ask()
        assertEquals("https://lunara.example/api/v1/check-ins", sent.single().second.url)
    }

    @Test
    fun `a token that ran out is renewed once`() = runTest {
        answer = { if (it == "old") refusal(401) else Response.success(emptyList<Any>()) }
        ask()
        assertEquals(listOf("old", "new"), sent.map { it.first })
        assertTrue(reported.isEmpty())
    }

    @Test
    fun `a session that cannot be renewed is reported`() = runTest {
        answer = { refusal(401) }
        renews = false
        assertEquals(401, (failure { ask() } as ApiException).status)
        assertEquals(1, sent.size)
        assertEquals(1, reported.size)
    }

    @Test
    fun `a page of the proxy is not an answer of Lunara`() = runTest {
        suspend fun status() = (failure { ask() } as ApiException).status
        listOf("404 page not found", "<html>{\"statusCode\":404}</html>", "").forEach { text ->
            answer = { page(404, text) }
            assertEquals(503, status())
        }
        answer = { page(409, "<html>Conflict</html>") }
        assertEquals(503, status())
        answer = { refusal(404) }
        assertEquals(404, status())
    }

    @Test
    fun `a proxy that lets nobody through is told apart from a refusal`() = runTest {
        answer = { page(403, "Access denied") }
        val blocked = failure { ask() } as ApiException
        assertEquals(403, blocked.status)
        assertTrue(blocked.fromProxy)
        assertTrue(SessionRecoverySyncPolicy.isOutage(blocked))

        answer = { refusal(403) }
        assertFalse(SessionRecoverySyncPolicy.isOutage(failure { ask() }!!))
    }

    @Test
    fun `an outage is passed on as it is`() = runTest {
        answer = { throw IOException("no route") }
        assertTrue(failure { ask() } is IOException)
        assertEquals(1, sent.size)
    }

    @Test
    fun `nothing is sent for somebody who signed out`() = runTest {
        signedIn = null
        assertTrue(failure { ask() } is SessionChangedException)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun `an answer that comes after the sign-out is dropped`() = runTest {
        val arrives = CompletableDeferred<Unit>()
        val asked = CompletableDeferred<Unit>()
        answer = { asked.complete(Unit); arrives.await(); Response.success(emptyList<Any>()) }
        val result = async { failure { ask() } }
        asked.await()

        signedIn = owner.copy(userId = "kim")
        arrives.complete(Unit)

        assertTrue(result.await() is SessionChangedException)
    }

    @Test
    fun `without a server nothing is sent`() = runTest {
        val local = SessionBinding("local", UserRole.TRACKER, AppMode.LOCAL)
        signedIn = local
        assertTrue(failure { ask(local) } is ApiException)
        assertTrue(sent.isEmpty())
    }
}
