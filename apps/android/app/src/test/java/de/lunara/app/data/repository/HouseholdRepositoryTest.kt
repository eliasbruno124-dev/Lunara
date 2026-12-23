package de.lunara.app.data.repository

import com.google.gson.Gson
import de.lunara.app.core.model.UserRole
import de.lunara.app.core.security.InMemorySecretStore
import de.lunara.app.data.preferences.AppMode
import de.lunara.app.data.remote.dto.InvitationDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import retrofit2.Response
import kotlin.time.Duration.Companion.milliseconds

class HouseholdRepositoryTest {
    private val owner = SessionBinding("alex", UserRole.TRACKER, AppMode.SERVER, "https://lunara.example/")
    private val created = InvitationDto("invitation", code = "ABCDEFGH2345", assignedRole = "PARTNER")

    @Test
    fun `an answer from before an invitation existed does not take it away again`() = runTest {
        var open = emptyList<InvitationDto>()
        val asked = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<Unit>()
        val repository = repository { call ->
            when (call.name) {
                "openInvitations" -> open.let { known ->
                    asked.complete(Unit)
                    answer.await()
                    Response.success(known)
                }
                else -> Response.success(created).also { open = listOf(created.copy(code = null)) }
            }
        }

        val looking = async { repository.openInvitation(owner) }
        asked.await()
        val creating = async { repository.createInvitation(owner) }
        withContext(Dispatchers.Default) { delay(50.milliseconds) }
        assertFalse("The new invitation did not wait for the older answer", creating.isCompleted)
        answer.complete(Unit)
        looking.await()

        assertEquals(created, creating.await())
        // The server does not repeat the code, only this phone can still show it.
        assertEquals(created.code, repository.openInvitation(owner)?.code)
    }

    private fun repository(answer: suspend (Call) -> Response<*>) = HouseholdRepository(
        fakeSessionApi(owner, answer), SessionGuard(SessionCredentialGate()) { owner }, SessionSecrets(InMemorySecretStore()), Gson(),
    )
}
