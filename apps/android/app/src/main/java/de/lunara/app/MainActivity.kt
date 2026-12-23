package de.lunara.app

import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import de.lunara.app.core.locale.AppLanguage
import de.lunara.app.data.preferences.AppMode
import de.lunara.app.data.preferences.AppPreferences
import de.lunara.app.data.sync.SyncScheduler
import de.lunara.app.notifications.NotificationScheduleEmissionPolicy
import de.lunara.app.notifications.NotificationScheduleUpdate
import de.lunara.app.notifications.NotificationScheduler
import de.lunara.app.ui.LunaraApp
import de.lunara.app.ui.RootViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var preferences: AppPreferences
    @Inject lateinit var syncScheduler: SyncScheduler
    @Inject lateinit var notificationScheduler: NotificationScheduler
    private val root: RootViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { root.preferences.value == null }
        super.onCreate(savedInstanceState)
        // Until the setting is known, the stricter answer counts.
        blockScreenshots(true)
        lifecycleScope.launch {
            preferences.state.map { it.privacyMode }.distinctUntilChanged().collect(::blockScreenshots)
        }
        lifecycleScope.launch { keepRemindersScheduled() }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { syncWhileOpen() } }
        setContent { LunaraApp(root) }
    }

    private fun blockScreenshots(block: Boolean) {
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        window.setFlags(if (block) flag else 0, flag)
    }

    /** In the background the sync has its own rhythm. While the app is open, changes of the other person show up within a minute. */
    private suspend fun syncWhileOpen() {
        while (true) {
            val state = preferences.state.first()
            if (state.session != null && state.appMode == AppMode.SERVER && !state.reauthenticationRequired) {
                syncScheduler.schedulePeriodic()
                syncScheduler.requestImmediate()
            }
            delay(SYNC_INTERVAL_MS)
        }
    }

    private suspend fun keepRemindersScheduled() {
        val emissions = NotificationScheduleEmissionPolicy()
        preferences.state.map { it.session?.userId to it.notifications }.distinctUntilChanged().collect { (userId, reminders) ->
            when (emissions.next()) {
                NotificationScheduleUpdate.ENSURE -> notificationScheduler.ensureScheduled(userId != null, reminders)
                NotificationScheduleUpdate.REPLACE -> notificationScheduler.apply(userId != null, reminders)
            }
        }
    }

    private companion object {
        const val SYNC_INTERVAL_MS = 60_000L
    }
}
