package de.lunara.app.ui.main

import de.lunara.app.R
import de.lunara.app.core.model.RefusedEntry
import de.lunara.app.core.network.NetworkMonitor
import de.lunara.app.data.repository.PeriodRepository
import de.lunara.app.data.sync.SyncMonitor
import de.lunara.app.ui.shell.SyncActions
import de.lunara.app.ui.shell.SyncState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant

/** Where the entries are: only here, on their way, or on the server. */
class SyncControl(
    private val periods: PeriodRepository,
    monitor: SyncMonitor,
    network: NetworkMonitor,
    lastSync: Flow<String?>,
    private val scope: CoroutineScope,
    private val messages: Messages,
) : SyncActions {
    /** Null until everything it consists of is known. */
    val state: StateFlow<SyncState?> = combine(
        network.online,
        monitor.activity,
        periods.observeUnsent(),
        lastSync,
    ) { online, activity, unsent, lastSync ->
        SyncState(
            online = online,
            serverReachable = activity.serverReachable,
            waiting = unsent.waiting,
            refused = unsent.refused,
            running = activity.running,
            lastSuccess = lastSync?.let { runCatching { Instant.parse(it) }.getOrNull() },
        )
    }.stateIn(scope, SharingStarted.WhileSubscribed(LINGER_MS), null)

    override fun syncNow() = work { periods.syncNow() }
    override fun sendAgain(entry: RefusedEntry) = work { periods.sendAgain(entry) }
    override fun discard(entry: RefusedEntry) = work { periods.discard(entry) }

    private fun work(change: suspend () -> Unit) {
        scope.attempt({ messages.show(R.string.change_not_saved) }, change)
    }
}
