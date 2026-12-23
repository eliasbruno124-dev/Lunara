package de.lunara.app.ui.main

import android.content.Intent
import androidx.activity.result.ActivityResult
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import de.lunara.app.R
import de.lunara.app.data.repository.ApiException
import de.lunara.app.data.repository.ConnectionRepository
import de.lunara.app.data.repository.ServerAccountRepository
import de.lunara.app.data.repository.SessionBinding
import de.lunara.app.data.repository.SignInCancelledException
import de.lunara.app.ui.settings.AccountActions
import de.lunara.app.ui.settings.PasswordChange
import de.lunara.app.ui.settings.ProviderState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

@Immutable
data class AccessState(
    val passwordLogin: Boolean = true,
    val passwordChange: PasswordChange? = null,
    /** Null unless the server offers another way to sign in. */
    val provider: ProviderState? = null,
)

/** How somebody gets into their account. */
class AccountAccess(
    private val owner: SessionBinding,
    private val account: ServerAccountRepository,
    private val connection: ConnectionRepository,
    private val browser: Visit<Intent, ActivityResult>,
    private val scope: CoroutineScope,
    private val messages: Messages,
) : AccountActions {
    private data class Linking(val asking: Boolean = false, val busy: Boolean = false, val failed: Boolean = false)

    private val provider = ServerValue { account.provider(owner) }
    private val passwordChange = MutableStateFlow<PasswordChange?>(null)
    private val linking = MutableStateFlow(Linking())

    val state: Flow<AccessState> = combine(provider.state, passwordChange, linking) { provider, passwordChange, linking ->
        val status = provider.value
        AccessState(
            passwordLogin = status?.passwordLoginEnabled != false,
            passwordChange = passwordChange,
            provider = status?.providerName?.takeIf { status.enabled }?.let { name ->
                ProviderState(name, status.linked, linking.asking, linking.busy, linking.failed)
            },
        )
    }

    /** A server without another way to sign in refuses the question, which means the same as no answer. */
    suspend fun refresh() = provider.refresh()

    override fun startPasswordChange() {
        passwordChange.value = PasswordChange()
    }

    override fun closePasswordChange() {
        if (passwordChange.value?.busy != true) passwordChange.value = null
    }

    override fun changePassword(current: String, new: String) {
        if (passwordChange.value?.busy != false) return
        passwordChange.value = PasswordChange(busy = true)
        scope.attempt({ passwordChange.value = PasswordChange(problem = passwordProblem(it)) }) {
            account.changePassword(owner, current, new)
            passwordChange.value = null
            messages.show(R.string.password_changed)
        }
    }

    override fun startProviderLink() {
        linking.value = Linking(asking = true)
    }

    override fun closeProviderLink() {
        if (!linking.value.busy) linking.value = Linking()
    }

    /** The password comes first, so that a phone left lying around cannot get a second key. */
    override fun linkProvider(password: String) {
        if (linking.value.busy) return
        linking.value = Linking(asking = true, busy = true)
        scope.attempt({ linking.value = if (it is SignInCancelledException) Linking() else Linking(asking = true, failed = true) }) {
            val answer = browser.go(connection.authentikLinkIntent())
            provider.change({ it }) { _, _ -> connection.linkAuthentik(answer.data, password) }
            linking.value = Linking()
        }
    }
}

@StringRes
internal fun passwordProblem(failure: Exception): Int =
    if (failure is ApiException && failure.status == 403) R.string.password_wrong else R.string.change_not_saved
