package de.lunara.app.ui.main

import de.lunara.app.core.model.UserRole
import de.lunara.app.core.network.NetworkMonitor
import de.lunara.app.data.backup.PortableLocalBackupRepository
import de.lunara.app.data.preferences.AppPreferences
import de.lunara.app.data.repository.CheckInRepository
import de.lunara.app.data.repository.ConnectionRepository
import de.lunara.app.data.repository.CycleRepository
import de.lunara.app.data.repository.HouseholdRepository
import de.lunara.app.data.repository.PartnerRepository
import de.lunara.app.data.repository.PeriodExportRepository
import de.lunara.app.data.repository.PeriodRepository
import de.lunara.app.data.repository.ServerAccountRepository
import de.lunara.app.data.repository.SessionBinding
import de.lunara.app.data.repository.SessionCredentialGate
import de.lunara.app.data.repository.SharingRepository
import de.lunara.app.data.repository.WishesRepository
import de.lunara.app.data.sync.SyncMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

/** Puts the parts together that a tracking person, a partner or somebody without a server needs. */
class AccountFactory @Inject constructor(
    private val preferences: AppPreferences,
    private val periods: PeriodRepository,
    private val cycles: CycleRepository,
    private val partner: PartnerRepository,
    private val household: HouseholdRepository,
    private val sharing: SharingRepository,
    private val wishes: WishesRepository,
    private val checkIns: CheckInRepository,
    private val account: ServerAccountRepository,
    private val connections: ConnectionRepository,
    private val files: PeriodExportRepository,
    private val backups: PortableLocalBackupRepository,
    private val gate: SessionCredentialGate,
    private val syncMonitor: SyncMonitor,
    private val network: NetworkMonitor,
) {
    /** @param scope ends with the session. */
    fun open(owner: SessionBinding, scope: CoroutineScope, messages: Messages, visits: Visits, day: StateFlow<LocalDate>): Account {
        val server = if (owner.withServer) serverSide(owner, scope, messages, visits) else null
        if (owner.role == UserRole.PARTNER) {
            return PartnerAccount(owner, checkNotNull(server), SharedView(owner, partner, day, scope, messages), day)
        }
        val forecasts = Forecasts(owner, cycles, entriesBehindForecast(owner, server), day, scope, messages)
        return TrackerAccount(
            owner = owner,
            server = server,
            periods = PeriodBook(owner.userId, periods, scope, messages),
            logs = DayLogs(owner.userId, periods, scope, messages),
            forecasts = forecasts,
            transfer = PeriodTransfer(owner, gate, files, periods, visits, scope, messages),
            backup = if (server == null) DeviceBackup(backups, visits, scope, messages, forecasts::reload) else null,
            partnership = server?.let {
                Partnership(owner, sharing, it.relationship, Invitations(owner, household, connections, scope, messages), scope, messages)
            },
            wishes = server?.let { WishList(owner, wishes, scope, messages) },
            cycles = cycles,
        )
    }

    private fun serverSide(owner: SessionBinding, scope: CoroutineScope, messages: Messages, visits: Visits): ServerSide {
        val synced = preferences.state.map { it.lastSyncAt }.distinctUntilChanged()
        return ServerSide(
            owner = owner,
            sync = SyncControl(periods, syncMonitor, network, synced, scope, messages),
            synced = synced,
            relationship = ServerValue { household.relationship(owner) },
            questions = Questions(owner, checkIns, scope, messages),
            access = AccountAccess(owner, account, connections, visits.browser, scope, messages),
            recovery = SessionRecovery(connections, visits.browser, scope, messages),
            household = household,
            account = account,
            connections = connections,
        )
    }

    /** A server only knows the periods that have reached it. On the device alone they are all there at once. */
    private fun entriesBehindForecast(owner: SessionBinding, server: ServerSide?) =
        if (server == null) {
            periods.observePeriods(owner.userId).map { false }
        } else {
            combine(server.synced, periods.observeUnsentPeriods()) { _, unsent -> unsent }
        }
}
