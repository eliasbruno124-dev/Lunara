package de.lunara.app.ui.main

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import de.lunara.app.R
import de.lunara.app.data.preferences.AppPreferencesState
import de.lunara.app.ui.components.LunaraIcons
import de.lunara.app.ui.format.rememberDateText
import de.lunara.app.ui.format.shownLanguage
import de.lunara.app.ui.period.PeriodEditor
import de.lunara.app.ui.settings.SettingsList
import de.lunara.app.ui.settings.SettingsSection
import de.lunara.app.ui.shell.AppFrame
import de.lunara.app.ui.shell.EndedSession
import de.lunara.app.ui.shell.SessionNotice
import de.lunara.app.ui.shell.StatusAction
import de.lunara.app.ui.shell.SyncDialog
import de.lunara.app.ui.shell.SyncStatus
import de.lunara.app.ui.shell.Tab
import java.time.LocalDate

/** Long enough to see that something changed, short enough not to wait for it. */
private const val FADE_MS = 120

/**
 * Everything behind the sign-in.
 *
 * @param onErase deletes what is on this device and signs out.
 */
@Composable
fun MainRoute(preferences: AppPreferencesState, onErase: () -> Unit, model: MainViewModel = hiltViewModel()) {
    val account by model.account.collectAsStateWithLifecycle()
    OpenVisits(model.visits)
    val open = account ?: return
    // Another person or another role starts over. The key is the same after Android has restarted the app.
    key(open.owner.userId, open.owner.role.name) { SignedIn(Session(open, preferences, model, rememberNavigator(), onErase)) }
}

/** What every screen needs of the person who uses the app. */
internal class Session(
    val account: Account,
    val preferences: AppPreferencesState,
    val model: MainViewModel,
    val navigator: Navigator,
    val onErase: () -> Unit,
) {
    val sections = SettingsSection.available(account.owner.role, account.owner.withServer)

    /** With a server it is one page, without one another: only then there are backups. */
    val dataSection = if (account.owner.withServer) SettingsSection.DATA else SettingsSection.DATA_ON_DEVICE

    fun writeLog(account: TrackerAccount, day: LocalDate) {
        account.logs.begin()
        navigator.showLog(day)
    }
}

@Composable
private fun SignedIn(session: Session) {
    val account = session.account
    val day by session.model.day.collectAsStateWithLifecycle()
    val toasts = rememberToasts(session.model.messages)
    val language = shownLanguage()
    WhileVisible(account, language) { account.keepCurrent(language) }
    Screens(session.navigator.screens, Route.TABS) {
        composable(Route.TABS) { Tabs(session, day, toasts) }
        composable(Route.LOG) { entry ->
            val date = entry.arguments?.getString(Route.DATE)?.let(LocalDate::parse)
            if (account is TrackerAccount && date != null) DayLogRoute(account, date, day, session.navigator::closeLog)
        }
    }
    if (account is TrackerAccount) PeriodDialog(account.periods, day)
}

@Composable
private fun Screens(controller: NavHostController, start: String, builder: NavGraphBuilder.() -> Unit) = NavHost(
    controller,
    start,
    enterTransition = { fadeIn(tween(FADE_MS)) },
    exitTransition = { fadeOut(tween(FADE_MS)) },
    builder = builder,
)

@Composable
private fun Tabs(session: Session, day: LocalDate, toasts: SnackbarHostState) {
    val navigator = session.navigator
    AppFrame(
        tab = navigator.tab,
        onTab = navigator::show,
        toasts = toasts,
        status = { Status(session, day) },
        notice = { session.account.server?.let { Ended(session, it.recovery) } },
    ) {
        Screens(navigator.pages, Route.of(Tab.TODAY)) {
            composable(Route.of(Tab.TODAY)) { Pane(stringResource(R.string.today)) { TodayRoute(session, day) } }
            composable(Route.of(Tab.CALENDAR)) { Pane(stringResource(R.string.calendar)) { CalendarRoute(session, day) } }
            composable(Route.of(Tab.HISTORY)) { Pane(stringResource(R.string.history)) { HistoryRoute(session, day) } }
            composable(Route.of(Tab.SETTINGS)) {
                Pane(stringResource(R.string.settings)) { SettingsList(session.sections, navigator::show) }
            }
            composable(Route.SECTION) { entry ->
                val name = entry.arguments?.getString(Route.NAME)
                session.sections.find { it.name == name }?.let { section ->
                    Pane(stringResource(section.title)) { SettingsRoute(section, session, day) }
                }
            }
            composable(Route.LICENSES) {
                Pane(stringResource(R.string.licenses)) { LicensesRoute(onBack = { navigator.backToAbout() }) }
            }
        }
    }
}

/** Screen readers say its name when it appears. */
@Composable
private fun Pane(title: String, content: @Composable () -> Unit) {
    Box(Modifier.semantics { paneTitle = title }) { content() }
}

/** Where the entries are. After the session has ended the notice below says everything there is to say. */
@Composable
private fun Status(session: Session, day: LocalDate) {
    val sync = session.account.server?.sync
    if (sync == null) {
        StatusAction(LunaraIcons.Device, stringResource(R.string.start_here), { session.navigator.show(session.dataSection) })
        return
    }
    val state by sync.state.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf(false) }
    val shown = state?.takeUnless { session.preferences.reauthenticationRequired } ?: return
    SyncStatus(shown, onOpen = { open = true })
    if (open) SyncDialog(shown, sync, rememberDateText(day), onDismiss = { open = false })
}

@Composable
private fun Ended(session: Session, recovery: SessionRecovery) {
    if (!session.preferences.reauthenticationRequired) return
    val state by recovery.state.collectAsStateWithLifecycle()
    val person = session.preferences.session
    SessionNotice(
        EndedSession(
            asPartner = session.account is PartnerAccount,
            name = person?.displayName.orEmpty(),
            username = person?.username.orEmpty(),
            busy = state.busy,
            problem = state.problem,
            asksPassword = state.asksPassword,
            provider = state.provider,
        ),
        recovery,
    )
}

/** Opens from several screens, so it lies above all of them. */
@Composable
private fun PeriodDialog(book: PeriodBook, day: LocalDate) {
    val edited by book.edited.collectAsStateWithLifecycle()
    val periods by book.periods.collectAsStateWithLifecycle()
    edited?.let {
        PeriodEditor(it.period, periods.orEmpty(), day, it.busy, it.problem, book::save, book::delete, book::closeEditor)
    }
}
