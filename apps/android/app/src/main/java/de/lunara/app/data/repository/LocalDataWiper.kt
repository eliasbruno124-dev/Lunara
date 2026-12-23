package de.lunara.app.data.repository

import de.lunara.app.core.security.DatabaseSecrets
import de.lunara.app.core.security.SecretStore
import de.lunara.app.core.security.SecureCookieJar
import de.lunara.app.core.security.SecureWipeCoordinator
import de.lunara.app.data.local.LunaraDatabase
import de.lunara.app.data.preferences.AppPreferences
import de.lunara.app.data.remote.ApiClientFactory
import de.lunara.app.data.sync.SyncScheduler
import de.lunara.app.data.sync.ProcessSyncGate
import de.lunara.app.notifications.LunaraNotificationManager
import de.lunara.app.notifications.NotificationDeliveryStore
import de.lunara.app.notifications.NotificationScheduler
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class LocalDataWiper @Inject constructor(
    private val database: LunaraDatabase,
    private val preferences: AppPreferences,
    private val cookieJar: SecureCookieJar,
    private val secretStore: SecretStore,
    private val syncScheduler: SyncScheduler,
    private val apiFactory: ApiClientFactory,
    private val credentialGate: SessionCredentialGate,
    private val sessionSecrets: SessionSecrets,
    private val notificationScheduler: NotificationScheduler,
    private val notificationManager: LunaraNotificationManager,
    private val forecastCache: ForecastCache,
    private val notificationDeliveryStore: NotificationDeliveryStore,
) {
    suspend fun wipe() = withContext(Dispatchers.IO) {
        credentialGate.invalidate()
        apiFactory.cancelAll()
        // Request cancellation before waiting for an active worker to leave the process-wide
        // gate. The second cancellation is tracked as a secure-wipe step if the first failed.
        runCatching { syncScheduler.cancelAllAndWait() }
        runCatching { notificationScheduler.cancelAllAndWait() }
        ProcessSyncGate.serialized {
            credentialGate.exclusive {
                SecureWipeCoordinator.execute(
                    localSteps = listOf(
                        { syncScheduler.cancelAllAndWait() },
                        { notificationScheduler.cancelAllAndWait() },
                        { notificationManager.cancelAll() },
                        { forecastCache.clear() },
                        { notificationDeliveryStore.clear() },
                        { clearEncryptedDatabase() },
                        { cookieJar.clear() },
                        // Tokens and gateway credentials must be removed even if the
                        // empty database cannot get a new key afterwards.
                        { sessionSecrets.clearAccountSecrets() },
                        { replaceKeys() },
                        // Clear DataStore last so the UI cannot expose onboarding before the wipe finished.
                        { preferences.clearAll() },
                        // Remove a trigger that may have been enqueued while the local wipe ran.
                        { syncScheduler.cancelAllAndWait() },
                        { notificationScheduler.cancelAllAndWait() },
                    ),
                )
            }
        }
    }

    private fun clearEncryptedDatabase() {
        // Room empties every table and lets SQLite rewrite the file, so that nothing stays in unused pages.
        database.clearAllTables()
    }

    /**
     * Whatever remains of old files on the storage stays unreadable, because the key for it is gone. If the app
     * is stopped halfway there is no stored key at all, and the next start begins with a new, empty file.
     */
    private suspend fun replaceKeys() {
        val old = secretStore.getBytes(DatabaseSecrets.PASSPHRASE_KEY)
        val new = DatabaseSecrets.newPassphrase()
        secretStore.clear()
        val failure = runCatching { database.changePassphrase(new) }.exceptionOrNull()
        secretStore.putBytes(DatabaseSecrets.PASSPHRASE_KEY, if (failure == null) new.copyOf() else old)
        failure?.let { throw it }
    }
}
