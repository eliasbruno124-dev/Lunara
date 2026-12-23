package de.lunara.app.data.repository

import de.lunara.app.core.model.UserRole
import de.lunara.app.data.preferences.AppMode
import de.lunara.app.data.preferences.AppPreferences
import de.lunara.app.data.preferences.AppPreferencesState
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** The account something is loaded or saved for. Another role or server makes it another account. */
data class SessionBinding(
    val userId: String,
    val role: UserRole,
    val mode: AppMode,
    val baseUrl: String? = null,
) {
    val withServer: Boolean get() = mode == AppMode.SERVER

    companion object {
        fun of(state: AppPreferencesState): SessionBinding? =
            state.session?.let { SessionBinding(it.userId, it.role, state.appMode, state.baseUrl) }
    }
}

/** Keeps the data of one account away from the next one. */
@Singleton
class SessionGuard internal constructor(
    private val gate: SessionCredentialGate,
    private val current: suspend () -> SessionBinding?,
) {
    @Inject
    constructor(gate: SessionCredentialGate, preferences: AppPreferences) :
        this(gate, { SessionBinding.of(preferences.state.first()) })

    /** Runs [work] while [owner] is signed in. Signing out waits for it, and it never runs afterwards. */
    suspend fun <T> whileSignedIn(owner: SessionBinding, work: suspend () -> T): T = gate.exclusive {
        if (current() != owner) throw SessionChangedException()
        work()
    }
}
