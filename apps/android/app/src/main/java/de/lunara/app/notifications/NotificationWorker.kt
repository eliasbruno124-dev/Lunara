package de.lunara.app.notifications

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import de.lunara.app.core.model.UserRole
import de.lunara.app.data.local.LunaraDatabase
import de.lunara.app.data.preferences.AppPreferences
import de.lunara.app.data.preferences.AppMode
import de.lunara.app.data.remote.dto.PartnerDashboardDto
import de.lunara.app.data.remote.dto.PredictionDto
import de.lunara.app.data.repository.CycleRepository
import de.lunara.app.data.repository.PartnerRepository
import de.lunara.app.data.repository.PredictionOutdatedException
import de.lunara.app.data.repository.SessionBinding
import de.lunara.app.data.repository.hasUnsentPeriods
import de.lunara.app.data.sync.ProcessSyncGate
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

@HiltWorker
class NotificationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParameters: WorkerParameters,
    private val preferences: AppPreferences,
    private val cycleRepository: CycleRepository,
    private val partnerRepository: PartnerRepository,
    private val database: LunaraDatabase,
    private val notificationManager: LunaraNotificationManager,
    private val deliveryStore: NotificationDeliveryStore,
    private val notificationScheduler: NotificationScheduler,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        val state = preferences.state.first()
        val owner = SessionBinding.of(state) ?: return Result.success()
        val settings = state.notifications
        if (!settings.master) return Result.success()
        if (!notificationManager.notificationsAllowed()) {
            return scheduleIfCurrent(owner.userId, deferUntilQuietEnd = false)
        }
        if (NotificationPolicy.isQuietTime(LocalTime.now(), settings)) {
            return scheduleIfCurrent(owner.userId, deferUntilQuietEnd = true)
        }

        return try {
            performNotificationCheck(owner, settings)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            if (runAttemptCount < MAX_ATTEMPTS) {
                Result.retry()
            } else {
                scheduleIfCurrent(owner.userId, deferUntilQuietEnd = false)
            }
        }
    }

    private suspend fun performNotificationCheck(owner: SessionBinding, settings: NotificationPreferences): Result {
        val (userId, role) = owner
        var prediction: PredictionDto? = null
        var partnerDashboard: PartnerDashboardDto? = null
        var remoteUnavailable = false
        // Settings changed during the request: the cached estimate predates them, so do not use it.
        var predictionOutdated = false
        when (role) {
            UserRole.TRACKER -> {
                if (settings.periodTomorrow || settings.fertileTomorrow) {
                    try {
                        prediction = cycleRepository.prediction(owner, LocalDate.now())
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: PredictionOutdatedException) {
                        remoteUnavailable = true
                        predictionOutdated = true
                    } catch (_: Throwable) {
                        remoteUnavailable = true
                    }
                }
            }
            UserRole.PARTNER -> {
                if (settings.periodTomorrow || settings.fertileTomorrow || settings.partnerTip) {
                    try {
                        // Never the stored answer: the other person may have stopped sharing since then.
                        partnerDashboard = partnerRepository.refresh(owner)
                        // Without a tip there is still everything the other reminders need.
                        if (settings.partnerTip) partnerDashboard = partnerDashboard.copy(tip = partnerRepository.tip(owner))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Throwable) {
                        remoteUnavailable = true
                    }
                }
            }
        }

        // Repository network work stays outside the process gate. Everything that reads or writes
        // local health state, publishes, commits delivery, or appends work is serialized with wipe.
        return ProcessSyncGate.withEntries {
            val currentState = preferences.state.first()
            if (SessionBinding.of(currentState) != owner) return@withEntries Result.success()
            val currentSettings = currentState.notifications
            if (!currentSettings.master) return@withEntries Result.success()
            if (!notificationManager.notificationsAllowed()) {
                return@withEntries finishAndScheduleNext(currentSettings)
            }
            if (NotificationPolicy.isQuietTime(LocalTime.now(), currentSettings)) {
                return@withEntries finishAfterQuietTime(currentSettings)
            }

            val today = LocalDate.now()
            val effectivePrediction = if (
                role == UserRole.TRACKER && prediction == null && remoteUnavailable && !predictionOutdated
            ) {
                // One that lacks an entry could announce a period that has already started.
                cycleRepository.cachedForecast(owner)?.takeUnless { it.outdated }?.prediction
            } else {
                prediction
            }
            val hasDailyLog = if (role == UserRole.TRACKER && currentSettings.dailyLogReminder) {
                database.dailyLogDao().findByDate(userId, today.toString()) != null
            } else {
                false
            }
            val pendingTrackerChanges = role == UserRole.TRACKER && currentState.appMode == AppMode.SERVER && database.hasUnsentPeriods()
            val candidates = NotificationPolicy.candidates(
                role = role,
                today = today,
                preferences = currentSettings,
                prediction = effectivePrediction,
                partnerDashboard = partnerDashboard,
                hasDailyLogToday = hasDailyLog,
                pendingTrackerChanges = pendingTrackerChanges,
            )
            var publicationFailed = false
            candidates.forEach { candidate ->
                val occurrenceKey = "${candidate.type.name}:${candidate.eventDate}"
                val reservation = deliveryStore.reserve(
                    type = candidate.type,
                    occurrenceKey = occurrenceKey,
                    localDate = today.toString(),
                    maxPerDay = currentSettings.maxPerDay,
                ) ?: return@forEach
                var published = false
                try {
                    published = notificationManager.publish(candidate, currentSettings.hideSensitiveContent)
                    if (!published) publicationFailed = true
                } finally {
                    deliveryStore.complete(reservation, published)
                }
            }
            if ((remoteUnavailable || publicationFailed) && runAttemptCount < MAX_ATTEMPTS) {
                Result.retry()
            } else {
                finishAndScheduleNext(currentSettings)
            }
        }
    }

    private suspend fun scheduleIfCurrent(
        expectedUserId: String,
        deferUntilQuietEnd: Boolean,
    ): Result = ProcessSyncGate.withEntries {
        val currentState = preferences.state.first()
        if (currentState.session?.userId != expectedUserId || !currentState.notifications.master) {
            return@withEntries Result.success()
        }
        if (
            deferUntilQuietEnd &&
            NotificationPolicy.isQuietTime(LocalTime.now(), currentState.notifications)
        ) {
            finishAfterQuietTime(currentState.notifications)
        } else {
            finishAndScheduleNext(currentState.notifications)
        }
    }

    private fun finishAndScheduleNext(settings: NotificationPreferences): Result {
        notificationScheduler.scheduleNext(settings)
        return Result.success()
    }

    private fun finishAfterQuietTime(settings: NotificationPreferences): Result {
        notificationScheduler.scheduleAfterQuietTime(settings)
        return Result.success()
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
    }
}
