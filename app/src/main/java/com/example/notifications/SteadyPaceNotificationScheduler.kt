package com.example.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Schedules and cancels WorkManager tasks for SteadyPace notifications without requiring
 * restricted exact alarms or boot receivers.
 */
object SteadyPaceNotificationScheduler {

    private const val PERIODIC_REMINDERS_WORK_NAME = "steadypace_periodic_reminders"
    private const val OFFLINE_DRAFTS_WORK_NAME = "steadypace_offline_drafts_ready"

    fun syncPeriodicReminders(context: Context, prefs: NotificationPreferences) {
        val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        if (!prefs.hasAnyExternalPushEnabled) {
            wm.cancelUniqueWork(PERIODIC_REMINDERS_WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<PeriodicReminderWorker>(1, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(
            PERIODIC_REMINDERS_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun syncOfflineDraftsWatcher(context: Context, hasPendingDrafts: Boolean, enabled: Boolean) {
        val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        if (!hasPendingDrafts || !enabled) {
            wm.cancelUniqueWork(OFFLINE_DRAFTS_WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<OfflineDraftsReadyWorker>()
            .setConstraints(constraints)
            .setInitialDelay(5, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniqueWork(
            OFFLINE_DRAFTS_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun cancelAll(context: Context) {
        val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        wm.cancelUniqueWork(PERIODIC_REMINDERS_WORK_NAME)
        wm.cancelUniqueWork(OFFLINE_DRAFTS_WORK_NAME)
    }
}
