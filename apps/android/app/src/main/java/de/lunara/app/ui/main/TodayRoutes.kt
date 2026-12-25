package de.lunara.app.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.lunara.app.ui.calendar.CalendarActions
import de.lunara.app.ui.calendar.CalendarScreen
import de.lunara.app.ui.calendar.CalendarState
import de.lunara.app.ui.cycle.LifePhase
import de.lunara.app.ui.history.HistoryScreen
import de.lunara.app.ui.history.HistoryState
import de.lunara.app.ui.period.PeriodActions
import de.lunara.app.ui.settings.SettingsSection
import de.lunara.app.ui.shell.Tab
import de.lunara.app.ui.today.DayLog
import de.lunara.app.ui.today.PartnerToday
import de.lunara.app.ui.today.PartnerTodayState
import de.lunara.app.ui.today.TrackerToday
import de.lunara.app.ui.today.TrackerTodayActions
import de.lunara.app.ui.today.TrackerTodayState
import java.time.LocalDate

/** The first three tabs. Until the entries are read from this device they stay empty, which is a matter of milliseconds. */
@Composable
internal fun TodayRoute(session: Session, day: LocalDate) = when (val account = session.account) {
    is TrackerAccount -> OwnToday(session, account, day)
    is PartnerAccount -> SharedToday(session, account, day)
}

@Composable
private fun OwnToday(session: Session, account: TrackerAccount, day: LocalDate) {
    val periods by account.periods.periods.collectAsStateWithLifecycle()
    val logs by account.logs.logs.collectAsStateWithLifecycle()
    val forecast by account.forecasts.state.collectAsStateWithLifecycle()
    val settings by account.forecasts.settings.state.collectAsStateWithLifecycle()
    val questions = account.questions()
    TrackerToday(
        TrackerTodayState(
            today = day,
            periods = periods ?: return,
            prediction = forecast.prediction,
            lifePhase = LifePhase.of(settings.value?.specialMode),
            pendingChanges = forecast.outdated,
            log = (logs ?: return)[day] ?: DayLog(),
            question = questions.received,
            partnerName = account.relationship().value?.peerName,
            online = account.isOnline(),
            busy = questions.busy,
            leftOpen = session.preferences.endLeftOpen,
            withoutServer = account.server == null,
        ),
        OwnTodayActions(session, account, day),
    )
}

private class OwnTodayActions(private val session: Session, private val account: TrackerAccount, private val day: LocalDate) :
    TrackerTodayActions, PeriodActions by account.periods {
    override fun leaveEndOpen(id: String) = session.model.leaveEndOpen(id)
    override fun editLog() = session.writeLog(account, day)
    override fun openCalendar() = session.navigator.show(Tab.CALENDAR)
    override fun openHistory() = session.navigator.show(Tab.HISTORY)
    override fun openCycleSettings() = session.navigator.show(SettingsSection.CYCLE)
    override fun openImport() = session.navigator.show(session.dataSection)

    override fun answer(question: String, text: String) {
        account.server?.questions?.answer(question, text)
    }

    override fun dismiss(question: String) {
        account.server?.questions?.dismiss(question)
    }
}

@Composable
private fun SharedToday(session: Session, account: PartnerAccount, day: LocalDate) {
    val shared by account.shared.state.collectAsStateWithLifecycle()
    val questions = account.questions()
    val cycle = shared.cycle
    PartnerToday(
        PartnerTodayState(
            today = day,
            name = account.relationship().value?.peerName,
            loaded = shared.dashboard != null,
            sharingPaused = cycle.sharingPaused,
            periods = cycle.periods,
            prediction = cycle.prediction,
            phase = cycle.phase,
            log = cycle.log,
            tip = shared.tip,
            canAsk = shared.dashboard?.checkInsEnabled == true,
            lastQuestion = questions.asked,
            online = account.isOnline(),
            reachable = account.isServerReachable(),
            busy = shared.busy || questions.busy,
        ),
        tips = account.shared,
        onOpenSource = rememberLinks(session.model.messages),
        onAsk = account.server.questions::ask,
        onOpenCalendar = { session.navigator.show(Tab.CALENDAR) },
    )
}

@Composable
internal fun CalendarRoute(session: Session, day: LocalDate) = when (val account = session.account) {
    is TrackerAccount -> OwnCalendar(session, account, day)
    is PartnerAccount -> {
        val shared by account.shared.state.collectAsStateWithLifecycle()
        val cycle = shared.cycle
        CalendarScreen(CalendarState(day, cycle.periods, cycle.prediction, notices = cycle.notices), actions = null)
    }
}

@Composable
private fun OwnCalendar(session: Session, account: TrackerAccount, day: LocalDate) {
    val periods by account.periods.periods.collectAsStateWithLifecycle()
    val logs by account.logs.logs.collectAsStateWithLifecycle()
    val forecast by account.forecasts.state.collectAsStateWithLifecycle()
    CalendarScreen(
        CalendarState(
            today = day,
            periods = periods ?: return,
            // Marks on days look more certain than a sentence. An outdated one has none.
            prediction = forecast.prediction.takeUnless { forecast.outdated },
            logs = logs ?: return,
        ),
        object : CalendarActions, PeriodActions by account.periods {
            override fun editLog(date: LocalDate) = session.writeLog(account, date)
        },
    )
}

@Composable
internal fun HistoryRoute(session: Session, day: LocalDate) = when (val account = session.account) {
    is TrackerAccount -> {
        val periods by account.periods.periods.collectAsStateWithLifecycle()
        periods?.let { HistoryScreen(HistoryState(day, it), account.periods::editPeriod) }
    }
    is PartnerAccount -> {
        val shared by account.shared.state.collectAsStateWithLifecycle()
        HistoryScreen(HistoryState(day, shared.cycle.periods), onEdit = null)
    }
}
