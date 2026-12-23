package de.lunara.app.ui.main

import de.lunara.app.data.repository.ConnectionRepository
import de.lunara.app.data.repository.CycleRepository
import de.lunara.app.data.repository.HouseholdRepository
import de.lunara.app.data.repository.Relationship
import de.lunara.app.data.repository.ServerAccountRepository
import de.lunara.app.data.repository.SessionBinding
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Everything the screens of a signed-in person work with. It ends when they sign out or change their role. */
sealed interface Account {
    val owner: SessionBinding

    /** Null for somebody who uses Lunara without an account. */
    val server: ServerSide?

    /** Runs while somebody looks at the app. What fails here shows up as an old value, never as an error. */
    suspend fun keepCurrent(language: String)
}

class TrackerAccount(
    override val owner: SessionBinding,
    override val server: ServerSide?,
    val periods: PeriodBook,
    val logs: DayLogs,
    val forecasts: Forecasts,
    val transfer: PeriodTransfer,
    /** Only without a server, which would keep the entries otherwise. */
    val backup: DeviceBackup?,
    /** Only with a server, there is no partner without one. */
    val partnership: Partnership?,
    val wishes: WishList?,
    private val cycles: CycleRepository,
) : Account {
    override suspend fun keepCurrent(language: String): Unit = coroutineScope {
        launch { forecasts.keepCurrent() }
        // The server says what is due today, so it has to know what day it is here.
        launch { if (quietly { cycles.matchTimeZone(owner) } == true) forecasts.reload() }
        partnership?.let { launch { it.refresh() } }
        server?.let { launch { it.keepCurrent(language) } }
    }
}

class PartnerAccount(
    override val owner: SessionBinding,
    override val server: ServerSide,
    val shared: SharedView,
    private val day: Flow<LocalDate>,
) : Account {
    override suspend fun keepCurrent(language: String): Unit = coroutineScope {
        launch { server.keepCurrent(language, onNewLanguage = shared::refresh) }
        launch { combine(server.synced, day) { _, _ -> }.collectLatest { shared.refresh() } }
    }
}

/** What only a server can offer: another person, an account, and a second place for the entries. */
class ServerSide(
    private val owner: SessionBinding,
    val sync: SyncControl,
    /** Emits at once and after every sync, because then the other side may have something new. */
    val synced: Flow<String?>,
    val relationship: ServerValue<Relationship>,
    val questions: Questions,
    val access: AccountAccess,
    val recovery: SessionRecovery,
    private val household: HouseholdRepository,
    private val account: ServerAccountRepository,
    private val connections: ConnectionRepository,
) {
    suspend fun keepCurrent(language: String, onNewLanguage: suspend () -> Unit = {}): Unit = coroutineScope {
        quietly { household.cachedRelationship(owner) }?.let(relationship::remember)
        launch { quietly { connections.updateServerDetails(owner) } }
        launch {
            if (quietly { account.matchLanguage(owner, language) } == true) {
                questions.refresh()
                onNewLanguage()
            }
        }
        launch {
            synced.collectLatest {
                relationship.refresh()
                questions.refresh()
            }
        }
    }
}
