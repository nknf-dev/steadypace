package com.example.notifications

import android.net.Uri

/**
 * Type-safe deep-link destinations for SteadyPace notifications and In-App cards.
 */
enum class NotificationDestination(val deepLinkUri: String) {
    HOME("steadypace://home"),
    HOME_HYDRATION("steadypace://home#hydration"),
    HOME_IF_THEN("steadypace://home#if-then"),
    MEALS_OFFLINE_DRAFTS("steadypace://meals/offline-drafts"),
    MEALS_SCAN("steadypace://meals/scan"),
    MEALS_QUICK_ADD("steadypace://meals/quick-add"),
    GOALS_PROFILE("steadypace://goals-profile"),
    COACH("steadypace://coach"),
    SETTINGS_HEALTH_CONNECT("steadypace://settings/health-connect"),
    SETTINGS_EXPORT("steadypace://settings/export");

    companion object {
        fun fromUri(uri: Uri?): NotificationDestination? {
            if (uri == null || !uri.scheme.equals("steadypace", ignoreCase = true)) return null
            val host = uri.host?.lowercase().orEmpty()
            val path = uri.path?.lowercase().orEmpty()
            val fragment = uri.fragment?.lowercase().orEmpty()
            return when {
                host == "home" && fragment == "hydration" -> HOME_HYDRATION
                host == "home" && fragment == "if-then" -> HOME_IF_THEN
                host == "home" -> HOME
                host == "meals" && path.contains("scan") -> MEALS_SCAN
                host == "meals" && path.contains("quick-add") -> MEALS_QUICK_ADD
                host == "meals" && path.contains("offline-drafts") -> MEALS_OFFLINE_DRAFTS
                host == "meals" -> MEALS_OFFLINE_DRAFTS
                host == "goals-profile" -> GOALS_PROFILE
                host == "coach" -> COACH
                host == "settings" && path.contains("health-connect") -> SETTINGS_HEALTH_CONNECT
                host == "settings" && path.contains("export") -> SETTINGS_EXPORT
                else -> HOME
            }
        }

        fun fromRawString(raw: String?): NotificationDestination? {
            if (raw.isNullOrBlank()) return null
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }?.let { return it }
            return runCatching { fromUri(Uri.parse(raw)) }.getOrNull()
        }
    }
}

/**
 * Android notification channels aligned with product opt-in categories.
 */
enum class NotificationCategory(val channelId: String) {
    SAFETY_SYNC("steadypace_sync_drafts"),
    HABITS_CHECKIN("steadypace_habits_checkin"),
    INSIGHTS_TRENDS("steadypace_insights_trends"),
    HYDRATION("steadypace_hydration")
}

/**
 * Distinct notification types used for anti-spam frequency caps and coalescing.
 */
enum class NotificationType(val key: String, val notificationId: Int, val category: NotificationCategory) {
    HEALTH_CONNECT_PAUSED("hc_paused", 1001, NotificationCategory.SAFETY_SYNC),
    OFFLINE_DRAFTS_READY("offline_drafts", 1002, NotificationCategory.SAFETY_SYNC),
    IF_THEN_REMINDER("if_then", 2001, NotificationCategory.HABITS_CHECKIN),
    DAILY_CHECKIN("daily_checkin", 2002, NotificationCategory.HABITS_CHECKIN),
    ADAPTIVE_TREND("adaptive_trend", 2003, NotificationCategory.INSIGHTS_TRENDS),
    HYDRATION_PAUSE("hydration_pause", 3001, NotificationCategory.HYDRATION),
    WEEKLY_COACH_REVIEW("weekly_review", 3002, NotificationCategory.INSIGHTS_TRENDS)
}

/**
 * User-configurable notification opt-in preferences (strict opt-in by default for P1/P2).
 */
data class NotificationPreferences(
    val syncAndDraftsEnabled: Boolean = true,
    val ifThenEnabled: Boolean = false,
    val ifThenHour: Int = 17,
    val dailyCheckInEnabled: Boolean = false,
    val dailyCheckInHour: Int = 20,
    val adaptiveTrendEnabled: Boolean = false,
    val hydrationEnabled: Boolean = false,
    val hydrationHour: Int = 15,
    val weeklyReviewEnabled: Boolean = false,
    val quietHoursStart: Int = 21,
    val quietHoursEnd: Int = 8
) {
    val hasAnyExternalPushEnabled: Boolean
        get() = syncAndDraftsEnabled ||
            ifThenEnabled ||
            dailyCheckInEnabled ||
            adaptiveTrendEnabled ||
            hydrationEnabled ||
            weeklyReviewEnabled
}

/**
 * Rendered, character-capped notification copy (Title <= 35 chars, Body <= 90 chars).
 */
data class NotificationMessage(
    val title: String,
    val body: String,
    val destination: NotificationDestination
)

/**
 * In-App non-intrusive card states derived from local state & anti-spam snooze windows.
 */
data class InAppNotificationState(
    val showHealthConnectPausedBanner: Boolean = false,
    val healthConnectSourceLabel: String = "Samsung Health",
    val adaptiveRecalibrationDeltaKcal: Int? = null,
    val adaptiveWindowDays: Int = 14,
    val showLocalBackupReminder: Boolean = false,
    val localHistoryDaysCount: Int = 0
)
