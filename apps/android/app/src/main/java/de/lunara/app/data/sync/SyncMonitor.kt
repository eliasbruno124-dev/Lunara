package de.lunara.app.data.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

data class SyncActivity(
    val running: Boolean = false,
    /** False after the server did not answer, until it does again. */
    val serverReachable: Boolean = true,
)

/** What the background sync is doing, for whoever looks at the screen meanwhile. */
@Singleton
class SyncMonitor @Inject constructor() {
    private val current = MutableStateFlow(SyncActivity())
    val activity: StateFlow<SyncActivity> = current.asStateFlow()

    suspend fun <T> running(work: suspend () -> T): T {
        current.update { it.copy(running = true) }
        try {
            return work()
        } finally {
            current.update { it.copy(running = false) }
        }
    }

    fun answered() = current.update { it.copy(serverReachable = true) }

    /** A refusal is an answer too. Only an outage means that nobody is there. */
    fun failed(failure: Throwable) =
        current.update { it.copy(serverReachable = !SessionRecoverySyncPolicy.isOutage(failure)) }
}
