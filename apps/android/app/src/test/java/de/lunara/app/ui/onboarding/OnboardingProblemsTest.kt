package de.lunara.app.ui.onboarding

import com.google.gson.JsonParseException
import com.google.gson.stream.MalformedJsonException
import de.lunara.app.core.network.ServerAddressException
import de.lunara.app.data.repository.ApiException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.ConnectException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class OnboardingProblemsTest {
    @Test
    fun `an address that leads nowhere says why`() {
        mapOf(
            ServerAddressException.InvalidUrl to OnboardingError.INVALID_URL,
            ServerAddressException.HttpsRequired to OnboardingError.HTTPS_REQUIRED,
            ServerAddressException.IncompleteCredentials to OnboardingError.INCOMPLETE_CREDENTIALS,
            UnknownHostException() to OnboardingError.DNS,
            SSLHandshakeException("expired") to OnboardingError.TLS,
            ConnectException() to OnboardingError.NOT_REACHABLE,
            ApiException(502) to OnboardingError.NOT_REACHABLE,
            ApiException(302) to OnboardingError.GATEWAY_AUTH,
            ApiException(404) to OnboardingError.API,
            ApiException(429) to OnboardingError.TOO_MANY_ATTEMPTS,
            JsonParseException("<html>") to OnboardingError.API,
            MalformedJsonException("<html>") to OnboardingError.API,
        ).forEach { (failure, problem) -> assertEquals("$failure", problem, connectionProblem(failure)) }
    }

    @Test
    fun `the same refusal means something else in every form`() {
        assertEquals(OnboardingError.INVALID_CREDENTIALS, accountProblem(ApiException(401), AuthMode.LOGIN, meta = null))
        assertEquals(OnboardingError.BOOTSTRAP_REJECTED, accountProblem(ApiException(401), AuthMode.SETUP, meta = null))
        assertEquals(OnboardingError.SETUP_COMPLETE, accountProblem(ApiException(409), AuthMode.SETUP, meta = null))
        assertEquals(OnboardingError.USERNAME_IN_USE, accountProblem(ApiException(409), AuthMode.REGISTER, meta = null))
        assertEquals(OnboardingError.REGISTRATION_UNAVAILABLE, accountProblem(ApiException(403), AuthMode.REGISTER, meta = null))
        assertEquals(OnboardingError.INPUT_REJECTED, accountProblem(ApiException(400), AuthMode.REGISTER, meta = null))
    }

    @Test
    fun `joining tells a used invitation from a taken name`() {
        fun problem(status: Int, message: String = "refused") = accountProblem(ApiException(status, message), AuthMode.JOIN, meta = null)
        assertEquals(OnboardingError.INVITATION_INVALID, problem(404))
        assertEquals(OnboardingError.INVITATION_UNAVAILABLE, problem(410))
        assertEquals(OnboardingError.USERNAME_IN_USE, problem(409, "Username is already in use"))
        assertEquals(OnboardingError.PARTNER_ALREADY_CONNECTED, problem(409, "A partner is already connected"))
    }

    @Test
    fun `a gateway that refuses says nothing about the account`() {
        fun blocked(status: Int) = ApiException(status, "<html>", fromProxy = true)
        assertEquals(OnboardingError.GATEWAY_AUTH, accountProblem(blocked(401), AuthMode.LOGIN, meta = null))
        assertEquals(OnboardingError.GATEWAY_AUTH, accountProblem(blocked(403), AuthMode.REGISTER, meta = null))
        assertEquals(OnboardingError.GATEWAY_AUTH, acceptanceProblem(blocked(403)))
    }

    @Test
    fun `an outage is never blamed on what somebody typed`() {
        AuthMode.entries.forEach { mode ->
            assertEquals(OnboardingError.NOT_REACHABLE, accountProblem(ApiException(503), mode, meta = null))
            assertEquals(OnboardingError.NOT_REACHABLE, accountProblem(ConnectException(), mode, meta = null))
            assertEquals(OnboardingError.TOO_MANY_ATTEMPTS, accountProblem(ApiException(429), mode, meta = null))
        }
    }

    @Test
    fun `coming back from the provider without a session`() {
        fun problem(failure: Throwable, mode: AuthMode = AuthMode.LOGIN, ownsAccounts: Boolean = true) =
            providerProblem(failure, mode, ownsAccounts)
        assertEquals(OnboardingError.OIDC_NOT_LINKED, problem(ApiException(401)))
        assertEquals(OnboardingError.REGISTRATION_UNAVAILABLE, problem(ApiException(403)))
        assertEquals(OnboardingError.OIDC_FAILED, problem(ApiException(403), ownsAccounts = false))
        assertEquals(OnboardingError.INVITATION_UNAVAILABLE, problem(ApiException(410), AuthMode.JOIN))
        assertEquals(OnboardingError.OIDC_FAILED, problem(IllegalStateException("cancelled")))
    }

    @Test
    fun `an account that cannot become a partner account does not learn more than that`() {
        assertEquals(OnboardingError.INVITATION_CONFLICT, acceptanceProblem(ApiException(409)))
        assertEquals(OnboardingError.INVITATION_CONFLICT, acceptanceProblem(ApiException(403)))
        assertEquals(OnboardingError.INVITATION_INVALID, acceptanceProblem(ApiException(404)))
        assertEquals(OnboardingError.NOT_REACHABLE, acceptanceProblem(ConnectException()))
    }
}
