package de.lunara.app.notifications

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.test.platform.app.InstrumentationRegistry
import de.lunara.app.R
import de.lunara.app.core.locale.AppLanguage
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LunaraNotificationManagerTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val system = context.getSystemService(NotificationManager::class.java)
    private val notifications = LunaraNotificationManager(context)
    private val candidate = NotificationCandidate(NotificationType.PERIOD_WINDOW_STARTS_TOMORROW, LocalDate.now().plusDays(1))

    @Before
    fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, POST_NOTIFICATIONS)
        }
    }

    @After
    fun clear() = notifications.cancelAll()

    @Test
    fun aHiddenReasonIsNowhereInTheNotification() {
        val shown = publish(hideSensitiveContent = true)
        assertEquals(text(R.string.notification_generic_title), shown.title())
        assertEquals(text(R.string.notification_generic_body), shown.body())
        assertEquals(null, shown.publicVersion)
    }

    @Test
    fun otherwiseAndroidDecidesWhatTheLockScreenShows() {
        val shown = publish(hideSensitiveContent = false)
        assertEquals(text(R.string.notification_period_title), shown.title())
        assertEquals(text(R.string.notification_period_body), shown.body())
        assertEquals(Notification.VISIBILITY_PRIVATE, shown.visibility)
        assertEquals(text(R.string.notification_generic_title), shown.publicVersion.title())
        assertEquals(text(R.string.notification_generic_body), shown.publicVersion.body())
    }

    private fun publish(hideSensitiveContent: Boolean): Notification {
        assertTrue(notifications.publish(candidate, hideSensitiveContent))
        val end = System.currentTimeMillis() + 5_000
        while (system.activeNotifications.isEmpty() && System.currentTimeMillis() < end) Thread.sleep(50)
        return system.activeNotifications.single().notification
    }

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    private fun Notification.body() = extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()

    private fun text(@StringRes id: Int) = AppLanguage.wrap(context).getString(id)
}
