package com.example.notifications

import com.example.R
import com.example.domain.AppLanguage
import com.example.domain.AppResourceStrings
import com.example.domain.LocaleFormatters

/**
 * Validated, non-guilting notification copy in EN, FR, and ES loaded strictly from
 * isolated Android string resources (`values/`, `values-fr/`, `values-es/`) with character caps:
 * - Title: max 35 characters
 * - Body:  max 90 characters
 * - Strict TCA Neutral Wellness Mode compliance (zero kcal/deficit/weight numbers).
 */
object NotificationCopy {

    const val MAX_TITLE_CHARS = 35
    const val MAX_BODY_CHARS = 90

    fun channelTitle(category: NotificationCategory, lang: AppLanguage): String =
        AppResourceStrings.getString(
            lang,
            when (category) {
                NotificationCategory.SAFETY_SYNC -> R.string.notif_ch_safety_title
                NotificationCategory.HABITS_CHECKIN -> R.string.notif_ch_habits_title
                NotificationCategory.INSIGHTS_TRENDS -> R.string.notif_ch_insights_title
                NotificationCategory.HYDRATION -> R.string.notif_ch_hydration_title
            }
        )

    fun channelDescription(category: NotificationCategory, lang: AppLanguage): String =
        AppResourceStrings.getString(
            lang,
            when (category) {
                NotificationCategory.SAFETY_SYNC -> R.string.notif_ch_safety_desc
                NotificationCategory.HABITS_CHECKIN -> R.string.notif_ch_habits_desc
                NotificationCategory.INSIGHTS_TRENDS -> R.string.notif_ch_insights_desc
                NotificationCategory.HYDRATION -> R.string.notif_ch_hydration_desc
            }
        )

    fun safetyAlertCopy(lang: AppLanguage, neutralMode: Boolean): NotificationMessage = if (neutralMode) {
        capped(
            title = AppResourceStrings.getString(lang, R.string.notif_safety_neutral_title),
            body = AppResourceStrings.getString(lang, R.string.notif_safety_neutral_body),
            destination = NotificationDestination.GOALS_PROFILE
        )
    } else {
        capped(
            title = AppResourceStrings.getString(lang, R.string.notif_safety_standard_title),
            body = AppResourceStrings.getString(lang, R.string.notif_safety_standard_body),
            destination = NotificationDestination.GOALS_PROFILE
        )
    }

    fun healthConnectPausedCopy(lang: AppLanguage, sourceLabel: String = "Samsung Health"): NotificationMessage {
        val cleanSource = sourceLabel.trim().ifEmpty { "Samsung Health" }.take(20)
        return capped(
            title = AppResourceStrings.getString(lang, R.string.notif_hc_paused_title),
            body = AppResourceStrings.getString(lang, R.string.notif_hc_paused_body, cleanSource),
            destination = NotificationDestination.SETTINGS_HEALTH_CONNECT
        )
    }

    fun offlineDraftsReadyCopy(lang: AppLanguage, count: Int): NotificationMessage {
        val safeCount = count.coerceAtLeast(1)
        val body = if (safeCount == 1) {
            AppResourceStrings.getString(lang, R.string.notif_drafts_body_one)
        } else {
            AppResourceStrings.getString(lang, R.string.notif_drafts_body_many, safeCount)
        }
        return capped(
            title = AppResourceStrings.getString(lang, R.string.notif_drafts_title),
            body = body,
            destination = NotificationDestination.MEALS_OFFLINE_DRAFTS
        )
    }

    fun ifThenReminderCopy(lang: AppLanguage, ruleText: String): NotificationMessage {
        val trimmedRule = ruleText.trim()
        val body = if (trimmedRule.isEmpty()) {
            AppResourceStrings.getString(lang, R.string.notif_ifthen_msg_empty)
        } else {
            AppResourceStrings.getString(lang, R.string.notif_ifthen_msg_rule, trimmedRule)
        }
        return capped(
            title = AppResourceStrings.getString(lang, R.string.notif_ifthen_msg_title),
            body = body,
            destination = NotificationDestination.HOME_IF_THEN
        )
    }

    fun dailyCheckInCopy(lang: AppLanguage): NotificationMessage = capped(
        title = AppResourceStrings.getString(lang, R.string.notif_checkin_msg_title),
        body = AppResourceStrings.getString(lang, R.string.notif_checkin_msg_body),
        destination = NotificationDestination.HOME
    )

    /**
     * Strictly returns null when TCA Neutral Wellness Mode is active.
     */
    fun adaptiveTrendCopy(
        lang: AppLanguage,
        windowDays: Int,
        deltaKcal: Int,
        neutralMode: Boolean
    ): NotificationMessage? {
        if (neutralMode) return null
        val signedDelta = if (deltaKcal >= 0) "+$deltaKcal" else "$deltaKcal"
        return capped(
            title = AppResourceStrings.getString(lang, R.string.notif_adaptive_msg_title, windowDays),
            body = AppResourceStrings.getString(lang, R.string.notif_adaptive_msg_body, signedDelta),
            destination = NotificationDestination.GOALS_PROFILE
        )
    }

    fun hydrationCopy(
        lang: AppLanguage,
        remainingMl: Int,
        neutralMode: Boolean
    ): NotificationMessage {
        val safeRem = remainingMl.coerceAtLeast(250)
        val formattedMl = LocaleFormatters.formatInt(safeRem, lang)
        val body = if (neutralMode) {
            AppResourceStrings.getString(lang, R.string.notif_hydration_msg_neutral)
        } else {
            AppResourceStrings.getString(lang, R.string.notif_hydration_msg_standard, formattedMl)
        }
        return capped(
            title = AppResourceStrings.getString(lang, R.string.notif_hydration_msg_title),
            body = body,
            destination = NotificationDestination.HOME_HYDRATION
        )
    }

    fun hydrationQuickActionLabel(lang: AppLanguage): String =
        AppResourceStrings.getString(lang, R.string.notif_hydration_action)

    fun weeklyReviewCopy(lang: AppLanguage, activeDays: Int): NotificationMessage {
        val safeDays = activeDays.coerceIn(1, 7)
        return capped(
            title = AppResourceStrings.getString(lang, R.string.notif_weekly_msg_title),
            body = AppResourceStrings.getString(lang, R.string.notif_weekly_msg_body, safeDays),
            destination = NotificationDestination.COACH
        )
    }

    fun localBackupCopy(lang: AppLanguage, historyDays: Int): NotificationMessage {
        val safeDays = historyDays.coerceAtLeast(1)
        return capped(
            title = AppResourceStrings.getString(lang, R.string.notif_backup_msg_title),
            body = AppResourceStrings.getString(lang, R.string.notif_backup_msg_body, safeDays),
            destination = NotificationDestination.SETTINGS_EXPORT
        )
    }

    private fun capped(
        title: String,
        body: String,
        destination: NotificationDestination
    ): NotificationMessage = NotificationMessage(
        title = truncateEllipsis(title, MAX_TITLE_CHARS),
        body = truncateEllipsis(body, MAX_BODY_CHARS),
        destination = destination
    )

    internal fun truncateEllipsis(text: String, maxChars: Int): String {
        val normalized = text.replace('\n', ' ').trim()
        if (normalized.length <= maxChars) return normalized
        return normalized.take((maxChars - 1).coerceAtLeast(1)).trimEnd() + "…"
    }
}
