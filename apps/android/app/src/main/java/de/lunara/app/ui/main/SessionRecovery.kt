package de.lunara.app.ui.main

import android.content.Intent
import androidx.activity.result.ActivityResult
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import de.lunara.app.R
import de.lunara.app.data.repository.ApiException
import de.lunara.app.data.repository.ConnectionRepository
import de.lunara.app.data.repository.SignInCancelledException
import de.lunara.app.data.sync.SessionRecoverySyncPolicy
import de.lunara.app.ui.shell.SessionActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Immutable
data class RecoveryState(
    val busy: Boolean = false,
    @param:StringRes val problem: Int? = null,
    val asksPassword: Boolean = false,
    val provider: String? = null,
)

/** Signs the same person in again after the server ended their session. Everything on the device stays. */
class SessionRecovery(
    private val connection: ConnectionRepository,
    private val browser: Visit<Intent, ActivityResult>,
    private val scope: CoroutineScope,
    private val messages: Messages,
) : SessionActions {
    private val _state = MutableStateFlow(RecoveryState())
    val state: StateFlow<RecoveryState> = _state.asStateFlow()

    override fun signInAgain() = work {
        val ways = connection.waysToSignInAgain()
        if (ways.password) {
            _state.update { it.copy(asksPassword = true, provider = ways.provider) }
        } else {
            throughProvider()
        }
    }

    override fun signIn(username: String, password: String) = work {
        connection.reauthenticateWithPassword(username, password)
        finish()
    }

    override fun useProvider() = work { throughProvider() }

    override fun cancelSignIn() = _state.update { if (it.busy) it else RecoveryState() }

    private suspend fun throughProvider() {
        val answer = browser.go(connection.reauthenticationIntent())
        connection.reauthenticateWithAuthentik(answer.data)
        finish()
    }

    private fun finish() {
        _state.value = RecoveryState()
        messages.show(R.string.signed_in_again)
    }

    private fun work(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, problem = null) }
        scope.attempt({ failure -> _state.update { it.copy(problem = recoveryProblem(failure)) } }) {
            try {
                block()
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }
}

/** Null if somebody only changed their mind. */
@StringRes
internal fun recoveryProblem(failure: Exception): Int? = when {
    failure is SignInCancelledException -> null
    failure is ApiException && failure.status == 409 -> R.string.other_account
    failure is ApiException && failure.status == 429 -> R.string.too_many_attempts
    SessionRecoverySyncPolicy.isOutage(failure) -> R.string.server_not_reachable
    else -> R.string.sign_in_failed
}
