package de.lunara.app.data.repository

import de.lunara.app.data.remote.dto.ChangePasswordRequest
import de.lunara.app.data.remote.dto.OidcStatusDto
import de.lunara.app.data.remote.dto.UpdateAccountRequest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** The account itself: how somebody signs in and which language the server uses for them. */
@Singleton
class ServerAccountRepository @Inject constructor(private val api: SessionApi) {
    /** The other devices are signed out by this. */
    suspend fun changePassword(owner: SessionBinding, current: String, new: String) =
        api.send(owner, "api/v1/auth/change-password") { changePassword(it, ChangePasswordRequest(current, new)) }

    suspend fun provider(owner: SessionBinding): OidcStatusDto = api.call(owner, "api/v1/auth/oidc/status") { oidcStatus(it) }

    /** Tips and questions arrive in the language of the account, not in that of the app. */
    suspend fun matchLanguage(owner: SessionBinding, language: String): Boolean {
        val wanted = language.uppercase(Locale.ROOT)
        if (api.call(owner, ME) { me(it) }.preferredLanguage == wanted) return false
        api.call(owner, ME) { updateAccount(it, UpdateAccountRequest(wanted)) }
        return true
    }

    private companion object {
        const val ME = "api/v1/me"
    }
}
