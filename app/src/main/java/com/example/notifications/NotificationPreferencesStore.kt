package com.example.notifications

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local SharedPreferences store for notification opt-in preferences, quiet hours,
 * anti-spam frequency caps, 60-minute coalescing window, and In-App snooze timestamps.
 */
class NotificationPreferencesStore(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _preferences = MutableStateFlow(readPreferences())
    val preferences: StateFlow<NotificationPreferences> = _preferences.asStateFlow()

    fun current(): NotificationPreferences = _preferences.value

    fun update(transform: (NotificationPreferences) -> NotificationPreferences): NotificationPreferences {
        val updated = transform(_preferences.value)
        writePreferences(updated)
        _preferences.value = updated
        return updated
    }

    fun lastSentMs(type: NotificationType): Long =
        prefs.getLong(KEY_LAST_SENT_PREFIX + type.key, 0L)

    fun lastAnyReminderSentMs(): Long =
        prefs.getLong(KEY_LAST_ANY_REMINDER_MS, 0L)

    fun recordSent(type: NotificationType, nowMs: Long, isReminder: Boolean) {
        val editor = prefs.edit()
            .putLong(KEY_LAST_SENT_PREFIX + type.key, nowMs)
        if (isReminder) {
            editor.putLong(KEY_LAST_ANY_REMINDER_MS, nowMs)
            val ignored = getIgnoredStreak(type) + 1
            editor.putInt(KEY_IGNORED_PREFIX + type.key, ignored)
        }
        editor.apply()
    }

    fun recordNotificationOpened(type: NotificationType?) {
        if (type == null) return
        prefs.edit()
            .putInt(KEY_IGNORED_PREFIX + type.key, 0)
            .apply()
    }

    fun getIgnoredStreak(type: NotificationType): Int =
        prefs.getInt(KEY_IGNORED_PREFIX + type.key, 0)

    fun recordUserActivity(nowMs: Long) {
        prefs.edit().putLong(KEY_LAST_USER_ACTIVITY_MS, nowMs).apply()
    }

    fun lastUserActivityMs(): Long =
        prefs.getLong(KEY_LAST_USER_ACTIVITY_MS, 0L)

    fun recordHealthConnectFailure(nowMs: Long) {
        if (prefs.getLong(KEY_HC_FAILURE_SINCE_MS, 0L) == 0L) {
            prefs.edit().putLong(KEY_HC_FAILURE_SINCE_MS, nowMs).apply()
        }
    }

    fun clearHealthConnectFailure() {
        prefs.edit()
            .remove(KEY_HC_FAILURE_SINCE_MS)
            .putBoolean(KEY_HC_FAILURE_NOTIFIED, false)
            .apply()
    }

    fun healthConnectFailureSinceMs(): Long =
        prefs.getLong(KEY_HC_FAILURE_SINCE_MS, 0L)

    fun isHealthConnectFailureNotified(): Boolean =
        prefs.getBoolean(KEY_HC_FAILURE_NOTIFIED, false)

    fun markHealthConnectFailureNotified() {
        prefs.edit().putBoolean(KEY_HC_FAILURE_NOTIFIED, true).apply()
    }

    fun recordExportCompleted(todayEpochDay: Long) {
        prefs.edit()
            .putLong(KEY_LAST_EXPORT_EPOCH_DAY, todayEpochDay)
            .putLong(KEY_BACKUP_SNOOZE_UNTIL_DAY, todayEpochDay + 60L)
            .apply()
    }

    fun lastExportEpochDay(): Long =
        prefs.getLong(KEY_LAST_EXPORT_EPOCH_DAY, 0L)

    fun snoozeBackupReminder(todayEpochDay: Long, days: Long = 30L) {
        prefs.edit()
            .putLong(KEY_BACKUP_SNOOZE_UNTIL_DAY, todayEpochDay + days)
            .apply()
    }

    fun backupReminderSnoozeUntilDay(): Long =
        prefs.getLong(KEY_BACKUP_SNOOZE_UNTIL_DAY, 0L)

    fun snoozeAdaptiveBanner(todayEpochDay: Long, days: Long = 14L) {
        prefs.edit()
            .putLong(KEY_ADAPTIVE_SNOOZE_UNTIL_DAY, todayEpochDay + days)
            .apply()
    }

    fun adaptiveBannerSnoozeUntilDay(): Long =
        prefs.getLong(KEY_ADAPTIVE_SNOOZE_UNTIL_DAY, 0L)

    fun clearAll() {
        prefs.edit().clear().apply()
        _preferences.value = NotificationPreferences()
    }

    private fun readPreferences(): NotificationPreferences = NotificationPreferences(
        syncAndDraftsEnabled = prefs.getBoolean(KEY_SYNC_DRAFTS, true),
        ifThenEnabled = prefs.getBoolean(KEY_IF_THEN_ENABLED, false),
        ifThenHour = prefs.getInt(KEY_IF_THEN_HOUR, 17).coerceIn(8, 21),
        dailyCheckInEnabled = prefs.getBoolean(KEY_DAILY_CHECKIN_ENABLED, false),
        dailyCheckInHour = prefs.getInt(KEY_DAILY_CHECKIN_HOUR, 20).coerceIn(17, 21),
        adaptiveTrendEnabled = prefs.getBoolean(KEY_ADAPTIVE_TREND_ENABLED, false),
        hydrationEnabled = prefs.getBoolean(KEY_HYDRATION_ENABLED, false),
        hydrationHour = prefs.getInt(KEY_HYDRATION_HOUR, 15).coerceIn(9, 19),
        weeklyReviewEnabled = prefs.getBoolean(KEY_WEEKLY_REVIEW_ENABLED, false),
        quietHoursStart = prefs.getInt(KEY_QUIET_START, 21),
        quietHoursEnd = prefs.getInt(KEY_QUIET_END, 8)
    )

    private fun writePreferences(p: NotificationPreferences) {
        prefs.edit()
            .putBoolean(KEY_SYNC_DRAFTS, p.syncAndDraftsEnabled)
            .putBoolean(KEY_IF_THEN_ENABLED, p.ifThenEnabled)
            .putInt(KEY_IF_THEN_HOUR, p.ifThenHour)
            .putBoolean(KEY_DAILY_CHECKIN_ENABLED, p.dailyCheckInEnabled)
            .putInt(KEY_DAILY_CHECKIN_HOUR, p.dailyCheckInHour)
            .putBoolean(KEY_ADAPTIVE_TREND_ENABLED, p.adaptiveTrendEnabled)
            .putBoolean(KEY_HYDRATION_ENABLED, p.hydrationEnabled)
            .putInt(KEY_HYDRATION_HOUR, p.hydrationHour)
            .putBoolean(KEY_WEEKLY_REVIEW_ENABLED, p.weeklyReviewEnabled)
            .putInt(KEY_QUIET_START, p.quietHoursStart)
            .putInt(KEY_QUIET_END, p.quietHoursEnd)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "steadypace_notification_prefs"

        private const val KEY_SYNC_DRAFTS = "sync_drafts_enabled"
        private const val KEY_IF_THEN_ENABLED = "if_then_enabled"
        private const val KEY_IF_THEN_HOUR = "if_then_hour"
        private const val KEY_DAILY_CHECKIN_ENABLED = "daily_checkin_enabled"
        private const val KEY_DAILY_CHECKIN_HOUR = "daily_checkin_hour"
        private const val KEY_ADAPTIVE_TREND_ENABLED = "adaptive_trend_enabled"
        private const val KEY_HYDRATION_ENABLED = "hydration_enabled"
        private const val KEY_HYDRATION_HOUR = "hydration_hour"
        private const val KEY_WEEKLY_REVIEW_ENABLED = "weekly_review_enabled"
        private const val KEY_QUIET_START = "quiet_start"
        private const val KEY_QUIET_END = "quiet_end"

        private const val KEY_LAST_SENT_PREFIX = "last_sent_"
        private const val KEY_IGNORED_PREFIX = "ignored_streak_"
        private const val KEY_LAST_ANY_REMINDER_MS = "last_any_reminder_ms"
        private const val KEY_LAST_USER_ACTIVITY_MS = "last_user_activity_ms"
        private const val KEY_HC_FAILURE_SINCE_MS = "hc_failure_since_ms"
        private const val KEY_HC_FAILURE_NOTIFIED = "hc_failure_notified"
        private const val KEY_LAST_EXPORT_EPOCH_DAY = "last_export_epoch_day"
        private const val KEY_BACKUP_SNOOZE_UNTIL_DAY = "backup_snooze_until_day"
        private const val KEY_ADAPTIVE_SNOOZE_UNTIL_DAY = "adaptive_snooze_until_day"

        const val COALESCING_WINDOW_MS = 60L * 60L * 1000L

        /**
         * Returns true when [hourOfDay] (0..23) falls within quiet hours [startHour, endHour).
         * Supports crossing midnight (e.g., 21..8).
         */
        fun isWithinQuietHours(hourOfDay: Int, startHour: Int, endHour: Int): Boolean {
            val h = hourOfDay.coerceIn(0, 23)
            return if (startHour > endHour) {
                h >= startHour || h < endHour
            } else {
                h in startHour until endHour
            }
        }

        /**
         * Enforces both per-type minimum interval and 60-minute cross-reminder coalescing.
         */
        fun canSendNow(
            nowMs: Long,
            lastSentForTypeMs: Long,
            minIntervalForTypeMs: Long,
            lastAnyReminderMs: Long,
            enforceCoalescing: Boolean
        ): Boolean {
            if (lastSentForTypeMs > 0L && (nowMs - lastSentForTypeMs) < minIntervalForTypeMs) {
                return false
            }
            if (enforceCoalescing && lastAnyReminderMs > 0L && (nowMs - lastAnyReminderMs) < COALESCING_WINDOW_MS) {
                return false
            }
            return true
        }
    }
}
