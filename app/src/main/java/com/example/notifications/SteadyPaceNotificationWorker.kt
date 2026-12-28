package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.local.AppDatabase
import com.example.data.local.HealthRepository
import com.example.domain.ScientificEngine
import com.example.ui.currentEpochDay
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * Battery-friendly periodic WorkManager evaluator for SteadyPace local notifications.
 * Enforces opt-in flags, quiet hours, TCA Neutral Wellness Mode exclusions, recent-activity
 * cancellation, ignored-streak gentle backoff, and 60-minute cross-reminder coalescing.
 */
class PeriodicReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val store = NotificationPreferencesStore(context)
        val prefs = store.current()
        if (!prefs.hasAnyExternalPushEnabled) return Result.success()
        if (!SteadyPaceNotificationManager.hasNotificationPermission(context)) return Result.success()

        val now = ZonedDateTime.now()
        val nowMs = System.currentTimeMillis()
        val currentHour = now.hour

        if (NotificationPreferencesStore.isWithinQuietHours(currentHour, prefs.quietHoursStart, prefs.quietHoursEnd)) {
            return Result.success()
        }

        val repo = HealthRepository(AppDatabase.getInstance(context))
        val snapshot = repo.snapshotAllForExport()
        val profile = snapshot.profile ?: return Result.success()
        if (!profile.onboardingCompleted) return Result.success()

        val lang = profile.appLanguage
        val neutralMode = profile.neutralWellnessMode
        val today = currentEpochDay()
        val todayMeals = snapshot.meals.filter { it.dateEpochDay == today }
        val todayLog = snapshot.dailyLogs.firstOrNull { it.dateEpochDay == today }
        val adaptive = ScientificEngine.calculateAdaptiveTdee(profile, snapshot.weights, snapshot.meals)

        // 1. P0 — Prolonged Health Connect interruption (> 48h after recorded permission/sync failure)
        if (prefs.syncAndDraftsEnabled && profile.healthConnectEnabled) {
            val failedSince = store.healthConnectFailureSinceMs()
            if (failedSince > 0L && !store.isHealthConnectFailureNotified() && (nowMs - failedSince) >= HOURS_48_MS) {
                val msg = NotificationCopy.healthConnectPausedCopy(lang)
                if (SteadyPaceNotificationManager.postNotification(context, NotificationType.HEALTH_CONNECT_PAUSED, msg, lang)) {
                    store.markHealthConnectFailureNotified()
                    store.recordSent(NotificationType.HEALTH_CONNECT_PAUSED, nowMs, isReminder = false)
                }
                return Result.success()
            }
        }

        val lastAnyReminderMs = store.lastAnyReminderSentMs()
        val lastActivityMs = store.lastUserActivityMs()

        // 2. P1 — Chosen IF-THEN rule reminder (auto-paused after 7 ignored sends)
        if (prefs.ifThenEnabled &&
            currentHour == prefs.ifThenHour &&
            store.getIgnoredStreak(NotificationType.IF_THEN_REMINDER) < 7 &&
            (lastActivityMs == 0L || (nowMs - lastActivityMs) >= HOURS_2_MS) &&
            NotificationPreferencesStore.canSendNow(
                nowMs = nowMs,
                lastSentForTypeMs = store.lastSentMs(NotificationType.IF_THEN_REMINDER),
                minIntervalForTypeMs = HOURS_20_MS,
                lastAnyReminderMs = lastAnyReminderMs,
                enforceCoalescing = true
            )
        ) {
            val msg = NotificationCopy.ifThenReminderCopy(lang, profile.ifThenPlan)
            if (SteadyPaceNotificationManager.postNotification(context, NotificationType.IF_THEN_REMINDER, msg, lang)) {
                store.recordSent(NotificationType.IF_THEN_REMINDER, nowMs, isReminder = true)
            }
            return Result.success()
        }

        // 3. P1 — End-of-day gentle check-in (only if today has 0 meals and 0 wellness/water logs)
        val hasTodayProgress = todayMeals.isNotEmpty() ||
            (todayLog != null && (todayLog.waterMl > 0 || todayLog.sleepHours != null || todayLog.moodScore != null || todayLog.hungerScore != null))
        val dailyIgnored = store.getIgnoredStreak(NotificationType.DAILY_CHECKIN)
        val dailyMinIntervalMs = if (dailyIgnored >= 3) HOURS_48_MS else HOURS_20_MS
        if (prefs.dailyCheckInEnabled &&
            !hasTodayProgress &&
            currentHour == prefs.dailyCheckInHour &&
            (lastActivityMs == 0L || (nowMs - lastActivityMs) >= HOURS_3_MS) &&
            NotificationPreferencesStore.canSendNow(
                nowMs = nowMs,
                lastSentForTypeMs = store.lastSentMs(NotificationType.DAILY_CHECKIN),
                minIntervalForTypeMs = dailyMinIntervalMs,
                lastAnyReminderMs = lastAnyReminderMs,
                enforceCoalescing = true
            )
        ) {
            val msg = NotificationCopy.dailyCheckInCopy(lang)
            if (SteadyPaceNotificationManager.postNotification(context, NotificationType.DAILY_CHECKIN, msg, lang)) {
                store.recordSent(NotificationType.DAILY_CHECKIN, nowMs, isReminder = true)
            }
            return Result.success()
        }

        // 4. P1 — 14-day Adaptive TDEE recalibration (Sunday 9-11h, strictly disabled in TCA mode)
        val deltaKcal = adaptive.estimatedTdeeKcal - adaptive.baselineTdeeKcal
        if (prefs.adaptiveTrendEnabled &&
            !neutralMode &&
            now.dayOfWeek == DayOfWeek.SUNDAY &&
            currentHour in 9..11 &&
            adaptive.dataDaysUsed >= 14 &&
            abs(deltaKcal) >= 100 &&
            NotificationPreferencesStore.canSendNow(
                nowMs = nowMs,
                lastSentForTypeMs = store.lastSentMs(NotificationType.ADAPTIVE_TREND),
                minIntervalForTypeMs = DAYS_14_MS,
                lastAnyReminderMs = lastAnyReminderMs,
                enforceCoalescing = true
            )
        ) {
            val msg = NotificationCopy.adaptiveTrendCopy(
                lang = lang,
                windowDays = adaptive.dataDaysUsed.coerceAtMost(30),
                deltaKcal = deltaKcal,
                neutralMode = false
            )
            if (msg != null && SteadyPaceNotificationManager.postNotification(context, NotificationType.ADAPTIVE_TREND, msg, lang)) {
                store.recordSent(NotificationType.ADAPTIVE_TREND, nowMs, isReminder = true)
            }
            return Result.success()
        }

        // 5. P2 — Gentle afternoon hydration pause (< 40% target, paused after 3 ignored days)
        val waterGoal = adaptive.waterTargetMl.coerceAtLeast(1500)
        val currentWater = todayLog?.waterMl ?: 0
        if (prefs.hydrationEnabled &&
            currentHour == prefs.hydrationHour &&
            currentWater < (waterGoal * 0.40) &&
            store.getIgnoredStreak(NotificationType.HYDRATION_PAUSE) < 3 &&
            (lastActivityMs == 0L || (nowMs - lastActivityMs) >= HOURS_2_MS) &&
            NotificationPreferencesStore.canSendNow(
                nowMs = nowMs,
                lastSentForTypeMs = store.lastSentMs(NotificationType.HYDRATION_PAUSE),
                minIntervalForTypeMs = HOURS_20_MS,
                lastAnyReminderMs = lastAnyReminderMs,
                enforceCoalescing = true
            )
        ) {
            val remainingMl = (waterGoal - currentWater).coerceAtLeast(250)
            val msg = NotificationCopy.hydrationCopy(lang, remainingMl, neutralMode)
            if (SteadyPaceNotificationManager.postNotification(
                    context = context,
                    type = NotificationType.HYDRATION_PAUSE,
                    message = msg,
                    lang = lang,
                    addHydrationQuickAction = true
                )
            ) {
                store.recordSent(NotificationType.HYDRATION_PAUSE, nowMs, isReminder = true)
            }
            return Result.success()
        }

        // 6. P2 — Gentle weekly review & AI Coach (Sunday 18h, only if >= 2 active days in last 7 days)
        val activeDaysLast7 = countActiveDaysInRange(snapshot, today - 6L, today)
        if (prefs.weeklyReviewEnabled &&
            now.dayOfWeek == DayOfWeek.SUNDAY &&
            currentHour in 18..19 &&
            activeDaysLast7 >= 2 &&
            store.getIgnoredStreak(NotificationType.WEEKLY_COACH_REVIEW) < 2 &&
            NotificationPreferencesStore.canSendNow(
                nowMs = nowMs,
                lastSentForTypeMs = store.lastSentMs(NotificationType.WEEKLY_COACH_REVIEW),
                minIntervalForTypeMs = DAYS_6_MS,
                lastAnyReminderMs = lastAnyReminderMs,
                enforceCoalescing = true
            )
        ) {
            val msg = NotificationCopy.weeklyReviewCopy(lang, activeDaysLast7)
            if (SteadyPaceNotificationManager.postNotification(context, NotificationType.WEEKLY_COACH_REVIEW, msg, lang)) {
                store.recordSent(NotificationType.WEEKLY_COACH_REVIEW, nowMs, isReminder = true)
            }
        }

        return Result.success()
    }

    private fun countActiveDaysInRange(
        snapshot: com.example.data.local.ExportSnapshot,
        startDay: Long,
        endDay: Long
    ): Int {
        val days = mutableSetOf<Long>()
        snapshot.meals.forEach { if (it.dateEpochDay in startDay..endDay) days.add(it.dateEpochDay) }
        snapshot.weights.forEach { if (it.dateEpochDay in startDay..endDay) days.add(it.dateEpochDay) }
        snapshot.dailyLogs.forEach { log ->
            if (log.dateEpochDay in startDay..endDay &&
                (log.waterMl > 0 || log.steps > 0 || log.sleepHours != null || log.moodScore != null)
            ) {
                days.add(log.dateEpochDay)
            }
        }
        return days.size
    }

    companion object {
        private const val HOURS_2_MS = 2L * 60L * 60L * 1000L
        private const val HOURS_3_MS = 3L * 60L * 60L * 1000L
        private const val HOURS_20_MS = 20L * 60L * 60L * 1000L
        private const val HOURS_48_MS = 48L * 60L * 60L * 1000L
        private const val DAYS_6_MS = 6L * 24L * 60L * 60L * 1000L
        private const val DAYS_14_MS = 14L * 24L * 60L * 60L * 1000L
    }
}

/**
 * Network-constrained WorkManager task triggered 5 minutes after connectivity returns
 * when offline meal drafts are queued, sending one grouped P0 notification.
 */
class OfflineDraftsReadyWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val store = NotificationPreferencesStore(context)
        val prefs = store.current()
        if (!prefs.syncAndDraftsEnabled) return Result.success()
        if (!SteadyPaceNotificationManager.hasNotificationPermission(context)) return Result.success()

        val currentHour = ZonedDateTime.now().hour
        if (NotificationPreferencesStore.isWithinQuietHours(currentHour, prefs.quietHoursStart, prefs.quietHoursEnd)) {
            return Result.success()
        }

        val nowMs = System.currentTimeMillis()
        if (!NotificationPreferencesStore.canSendNow(
                nowMs = nowMs,
                lastSentForTypeMs = store.lastSentMs(NotificationType.OFFLINE_DRAFTS_READY),
                minIntervalForTypeMs = 24L * 60L * 60L * 1000L,
                lastAnyReminderMs = 0L,
                enforceCoalescing = false
            )
        ) {
            return Result.success()
        }

        val repo = HealthRepository(AppDatabase.getInstance(context))
        val drafts = repo.offlineDraftsFlow.first()
        if (drafts.isEmpty()) return Result.success()

        val profile = repo.profileFlow.first() ?: return Result.success()
        val lang = profile.appLanguage
        val msg = NotificationCopy.offlineDraftsReadyCopy(lang, drafts.size)
        if (SteadyPaceNotificationManager.postNotification(context, NotificationType.OFFLINE_DRAFTS_READY, msg, lang)) {
            store.recordSent(NotificationType.OFFLINE_DRAFTS_READY, nowMs, isReminder = false)
        }
        return Result.success()
    }
}
