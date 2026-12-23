package de.lunara.app.ui.main

import android.Manifest.permission.POST_NOTIFICATIONS
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.lunara.app.BuildConfig
import de.lunara.app.R
import de.lunara.app.core.locale.AppLanguage
import de.lunara.app.notifications.NotificationPreferences
import de.lunara.app.ui.format.rememberDateText
import de.lunara.app.ui.format.shownLanguage
import de.lunara.app.ui.onboarding.showIn
import de.lunara.app.ui.settings.AboutPage
import de.lunara.app.ui.settings.AccountPage
import de.lunara.app.ui.settings.AccountState
import de.lunara.app.ui.settings.ColorScheme
import de.lunara.app.ui.settings.CycleSettingsPage
import de.lunara.app.ui.settings.CycleSettingsState
import de.lunara.app.ui.settings.DataPage
import de.lunara.app.ui.settings.DataState
import de.lunara.app.ui.settings.DeviceData
import de.lunara.app.ui.settings.DisplaySettingsActions
import de.lunara.app.ui.settings.DisplaySettingsPage
import de.lunara.app.ui.settings.DisplaySettingsState
import de.lunara.app.ui.settings.LicensesPage
import de.lunara.app.ui.settings.PartnerPage
import de.lunara.app.ui.settings.PartnerState
import de.lunara.app.ui.settings.RemindersActions
import de.lunara.app.ui.settings.RemindersPage
import de.lunara.app.ui.settings.RemindersState
import de.lunara.app.ui.settings.SettingsSection
import de.lunara.app.ui.settings.SharedWithMePage
import de.lunara.app.ui.settings.SharedWithMeState
import de.lunara.app.ui.settings.WishesPage
import de.lunara.app.ui.settings.WishesState
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
internal fun SettingsRoute(section: SettingsSection, session: Session, day: LocalDate) {
    val account = session.account
    val onBack: () -> Unit = { session.navigator.backToSettings() }
    when (section) {
        SettingsSection.REMINDERS -> Reminders(session, onBack)
        SettingsSection.DISPLAY -> Display(session, onBack)
        SettingsSection.ABOUT -> About(session, onBack)
        SettingsSection.ACCOUNT -> account.server?.let { AccountSettings(session, it, onBack) }
        SettingsSection.SHARED_WITH_ME -> if (account is PartnerAccount) SharedWithMe(account, onBack)
        SettingsSection.CYCLE -> if (account is TrackerAccount) Cycle(account, onBack)
        SettingsSection.DATA, SettingsSection.DATA_ON_DEVICE -> if (account is TrackerAccount) Data(session, account, onBack)
        SettingsSection.PARTNER ->
            if (account is TrackerAccount) account.partnership?.let { Partner(session, account, it, day, onBack) }
        SettingsSection.WISHES -> if (account is TrackerAccount) account.wishes?.let { Wishes(account, it, onBack) }
    }
}

@Composable
private fun Cycle(account: TrackerAccount, onBack: () -> Unit) {
    val settings by account.forecasts.settings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    CycleSettingsPage(
        CycleSettingsState(settings, reachable = account.isOnline()),
        onChange = account.forecasts::change,
        onReload = { scope.launch { account.forecasts.reload() } },
        onBack = onBack,
    )
}

@Composable
private fun Partner(session: Session, account: TrackerAccount, partnership: Partnership, day: LocalDate, onBack: () -> Unit) {
    val sharing by partnership.sharing.collectAsStateWithLifecycle()
    val invitation by partnership.invitations.state.collectAsStateWithLifecycle()
    val cycle by account.forecasts.settings.state.collectAsStateWithLifecycle()
    val fertilityEstimated = cycle.value?.fertilityEstimated == true
    WhileVisible(partnership) { partnership.keepCurrent() }
    PartnerPage(
        PartnerState(
            relationship = account.relationship(),
            // The server stops sharing what it no longer estimates, without this page having asked for it.
            sharing = sharing.copy(value = sharing.value?.let { it.copy(shareFertileWindow = it.shareFertileWindow && fertilityEstimated) }),
            fertilityEstimated = fertilityEstimated,
            invitation = invitation.copy(accountName = session.preferences.session?.displayName.orEmpty()),
            online = account.isOnline(),
        ),
        partnership,
        rememberInvitationPlatform(partnership.invitations, session.model.messages),
        rememberDateText(day),
        onBack,
    )
}

@Composable
private fun Wishes(account: TrackerAccount, wishes: WishList, onBack: () -> Unit) {
    val care by wishes.care.collectAsStateWithLifecycle()
    val list by wishes.wishes.collectAsStateWithLifecycle()
    val form by wishes.form.collectAsStateWithLifecycle()
    WhileVisible(wishes) { wishes.refresh() }
    WishesPage(
        WishesState(
            partnerName = account.relationship().value?.peerName,
            care = care,
            wishes = list,
            writing = form.open,
            problem = form.failed,
            online = account.isOnline(),
        ),
        wishes,
        onBack,
    )
}

@Composable
private fun SharedWithMe(account: PartnerAccount, onBack: () -> Unit) {
    val shared by account.shared.state.collectAsStateWithLifecycle()
    val dashboard = shared.dashboard
    SharedWithMePage(
        SharedWithMeState(
            name = account.relationship().value?.peerName,
            paused = dashboard?.sharingPaused == true,
            periods = dashboard?.calendarAccess?.periodDates,
            fertileWindow = dashboard?.calendarAccess?.fertileWindow,
            questions = dashboard?.takeUnless { it.sharingPaused }?.checkInsEnabled,
        ),
        onBack,
    )
}

@Composable
private fun Data(session: Session, account: TrackerAccount, onBack: () -> Unit) {
    val transfer by account.transfer.state.collectAsStateWithLifecycle()
    val periods by account.periods.periods.collectAsStateWithLifecycle()
    DataPage(
        DataState(
            host = session.host,
            periodCount = periods.orEmpty().size,
            import = transfer.import,
            exporting = transfer.exporting,
        ),
        account.transfer,
        account.backup?.let { DeviceData(it.state.collectAsStateWithLifecycle().value, it, session.onErase) },
        onBack,
    )
}

@Composable
private fun AccountSettings(session: Session, server: ServerSide, onBack: () -> Unit) {
    val sync by server.sync.state.collectAsStateWithLifecycle()
    val access by server.access.state.collectAsStateWithLifecycle(AccessState())
    val person = session.preferences.session ?: return
    WhileVisible(server) { server.access.refresh() }
    AccountPage(
        AccountState(
            name = person.displayName,
            username = person.username,
            role = person.role,
            host = session.host.orEmpty(),
            unsent = sync?.let { it.waiting + it.refused.size } ?: 0,
            passwordLogin = access.passwordLogin,
            passwordChange = access.passwordChange,
            provider = access.provider,
            online = sync?.online != false,
        ),
        server.access,
        onSignOut = session.onErase,
        onBack = onBack,
    )
}

/** Named like in the address bar of a browser. Null without a server. */
private val Session.host: String?
    get() = preferences.baseUrl.takeIf { account.owner.withServer }?.toUri()?.authority

@Composable
private fun Reminders(session: Session, onBack: () -> Unit) {
    val context = LocalContext.current
    val account = session.account
    val allowed = notificationsAllowed()
    val permission = rememberLauncherForActivityResult(RequestPermission()) { allowed.value = it }
    val reminders = session.preferences.notifications
    val fertilityEstimated = if (account is TrackerAccount) {
        account.forecasts.settings.state.collectAsStateWithLifecycle().value.value?.fertilityEstimated == true
    } else {
        false
    }
    RemindersPage(
        RemindersState(account.owner.role, reminders, blocked = reminders.master && !allowed.value, fertilityEstimated),
        object : RemindersActions {
            override fun switchOn(on: Boolean) {
                session.model.changeReminders { it.copy(master = on) }
                if (on && !allowed.value && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permission.launch(POST_NOTIFICATIONS)
            }

            override fun change(change: (NotificationPreferences) -> NotificationPreferences) = session.model.changeReminders(change)

            override fun openSystemSettings() = context.open(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                session.model.messages,
            )
        },
        onBack,
    )
}

/** Can change in the system settings while this page waits in the background. */
@Composable
private fun notificationsAllowed(): MutableState<Boolean> {
    val notifications = NotificationManagerCompat.from(LocalContext.current)
    val allowed = remember { mutableStateOf(notifications.areNotificationsEnabled()) }
    LifecycleResumeEffect(Unit) {
        allowed.value = notifications.areNotificationsEnabled()
        onPauseOrDispose { }
    }
    return allowed
}

@Composable
private fun Display(session: Session, onBack: () -> Unit) {
    val activity = LocalActivity.current
    val preferences = session.preferences
    val colors = when {
        preferences.useSystemTheme -> ColorScheme.SYSTEM
        preferences.darkMode -> ColorScheme.DARK
        else -> ColorScheme.LIGHT
    }
    DisplaySettingsPage(
        DisplaySettingsState(german = shownLanguage() == AppLanguage.GERMAN, colors, preferences.privacyMode),
        object : DisplaySettingsActions {
            override fun useGerman(german: Boolean) {
                activity?.showIn(if (german) AppLanguage.GERMAN else AppLanguage.ENGLISH)
            }

            override fun useColors(colors: ColorScheme) = session.model.useColors(colors)
            override fun blockScreenshots(blocked: Boolean) = session.model.blockScreenshots(blocked)
        },
        onBack,
    )
}

@Composable
private fun About(session: Session, onBack: () -> Unit) = AboutPage(
    appVersion = BuildConfig.VERSION_NAME,
    serverVersion = session.preferences.serverVersion.takeIf { session.account.owner.withServer },
    donationUrl = stringResource(R.string.donation_url).ifBlank { null },
    onOpen = rememberLinks(session.model.messages),
    onLicenses = session.navigator::showLicenses,
    onBack = onBack,
)

@Composable
internal fun LicensesRoute(onBack: () -> Unit) {
    val resources = LocalResources.current
    val text = remember(resources) { resources.openRawResource(R.raw.licenses).bufferedReader().use { it.readText() } }
    LicensesPage(text, onBack)
}
