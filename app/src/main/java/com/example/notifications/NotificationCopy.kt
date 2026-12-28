package com.example.notifications

import com.example.domain.AppLanguage
import java.text.NumberFormat
import java.util.Locale

/**
 * Validated, non-guilting notification copy in FR and EN with strict character caps:
 * - Title: max 35 characters
 * - Body:  max 90 characters
 * - Strict TCA Neutral Wellness Mode compliance (zero kcal/deficit/weight numbers).
 */
object NotificationCopy {

    const val MAX_TITLE_CHARS = 35
    const val MAX_BODY_CHARS = 90

    fun channelTitle(category: NotificationCategory, lang: AppLanguage): String = when (lang) {
        AppLanguage.FR -> when (category) {
            NotificationCategory.SAFETY_SYNC -> "Synchronisation & brouillons"
            NotificationCategory.HABITS_CHECKIN -> "Règle SI-ALORS & bilan du soir"
            NotificationCategory.INSIGHTS_TRENDS -> "Bilans & tendances"
            NotificationCategory.HYDRATION -> "Pause hydratation douce"
        }
        AppLanguage.EN -> when (category) {
            NotificationCategory.SAFETY_SYNC -> "Sync & offline drafts"
            NotificationCategory.HABITS_CHECKIN -> "IF-THEN cue & daily check-in"
            NotificationCategory.INSIGHTS_TRENDS -> "Insights & weekly review"
            NotificationCategory.HYDRATION -> "Gentle hydration pause"
        }
    }

    fun channelDescription(category: NotificationCategory, lang: AppLanguage): String = when (lang) {
        AppLanguage.FR -> when (category) {
            NotificationCategory.SAFETY_SYNC -> "Alertes Health Connect et brouillons repas hors ligne prêts à valider."
            NotificationCategory.HABITS_CHECKIN -> "Rappel de votre règle SI-ALORS choisie et point rapide du soir."
            NotificationCategory.INSIGHTS_TRENDS -> "Recalibrage de tendance 14 j et bilan hebdomadaire avec le Coach IA."
            NotificationCategory.HYDRATION -> "Un rappel discret en après-midi pour boire un verre d'eau."
        }
        AppLanguage.EN -> when (category) {
            NotificationCategory.SAFETY_SYNC -> "Health Connect sync interruptions and queued offline meal drafts."
            NotificationCategory.HABITS_CHECKIN -> "Your chosen IF-THEN habit cue and optional evening check-in."
            NotificationCategory.INSIGHTS_TRENDS -> "14-day adaptive trend recalibration and gentle weekly AI Coach review."
            NotificationCategory.HYDRATION -> "One gentle afternoon reminder to drink a glass of water."
        }
    }

    fun safetyAlertCopy(lang: AppLanguage, neutralMode: Boolean): NotificationMessage = when {
        neutralMode && lang == AppLanguage.FR -> capped(
            title = "Prenons soin de votre équilibre",
            body = "Votre rythme semble intense ces derniers jours. Faites le point à votre cadence.",
            destination = NotificationDestination.GOALS_PROFILE
        )
        neutralMode && lang == AppLanguage.EN -> capped(
            title = "Take care of your balance",
            body = "Your recent pace looks intense. Check in gently at your own rhythm.",
            destination = NotificationDestination.GOALS_PROFILE
        )
        lang == AppLanguage.FR -> capped(
            title = "Rythme trop soutenu détecté",
            body = "Votre rythme dépasse la zone confortable. Ajustons votre objectif en douceur.",
            destination = NotificationDestination.GOALS_PROFILE
        )
        else -> capped(
            title = "Pace feels too fast right now",
            body = "Your pace is beyond the comfortable range. Let's ease your target gently.",
            destination = NotificationDestination.GOALS_PROFILE
        )
    }

    fun healthConnectPausedCopy(lang: AppLanguage, sourceLabel: String = "Samsung Health"): NotificationMessage {
        val cleanSource = sourceLabel.trim().ifEmpty { "Samsung Health" }.take(20)
        return when (lang) {
            AppLanguage.FR -> capped(
                title = "Synchro Health Connect en pause",
                body = "L'accès $cleanSource a été interrompu. Réactivez-le pour reprendre la synchro.",
                destination = NotificationDestination.SETTINGS_HEALTH_CONNECT
            )
            AppLanguage.EN -> capped(
                title = "Health Connect sync paused",
                body = "$cleanSource access was paused. Re-enable it to resume automatic syncing.",
                destination = NotificationDestination.SETTINGS_HEALTH_CONNECT
            )
        }
    }

    fun offlineDraftsReadyCopy(lang: AppLanguage, count: Int): NotificationMessage {
        val safeCount = count.coerceAtLeast(1)
        return when (lang) {
            AppLanguage.FR -> {
                val body = if (safeCount == 1) {
                    "Connexion rétablie : 1 brouillon prêt à valider dans votre journal."
                } else {
                    "Connexion rétablie : $safeCount brouillons prêts à valider dans votre journal."
                }
                capped(
                    title = "Repas en attente prêts à estimer",
                    body = body,
                    destination = NotificationDestination.MEALS_OFFLINE_DRAFTS
                )
            }
            AppLanguage.EN -> {
                val body = if (safeCount == 1) {
                    "Back online: 1 draft ready to review in your meal journal."
                } else {
                    "Back online: $safeCount drafts ready to review in your meal journal."
                }
                capped(
                    title = "Queued meals ready to estimate",
                    body = body,
                    destination = NotificationDestination.MEALS_OFFLINE_DRAFTS
                )
            }
        }
    }

    fun ifThenReminderCopy(lang: AppLanguage, ruleText: String): NotificationMessage {
        val trimmedRule = ruleText.trim()
        return when (lang) {
            AppLanguage.FR -> {
                val body = if (trimmedRule.isEmpty()) {
                    "Un petit geste suffit pour garder votre repère choisi aujourd'hui."
                } else {
                    "Repère choisi : $trimmedRule"
                }
                capped(
                    title = "Votre repère du moment",
                    body = body,
                    destination = NotificationDestination.HOME_IF_THEN
                )
            }
            AppLanguage.EN -> {
                val body = if (trimmedRule.isEmpty()) {
                    "One small step is enough to support your chosen habit today."
                } else {
                    "Your cue: $trimmedRule"
                }
                capped(
                    title = "Your chosen cue for now",
                    body = body,
                    destination = NotificationDestination.HOME_IF_THEN
                )
            }
        }
    }

    fun dailyCheckInCopy(lang: AppLanguage): NotificationMessage = when (lang) {
        AppLanguage.FR -> capped(
            title = "Un point rapide sur la journée ?",
            body = "Notez un repas, votre eau ou votre ressenti du jour en 30 s, sans pression.",
            destination = NotificationDestination.HOME
        )
        AppLanguage.EN -> capped(
            title = "Quick check-in for today?",
            body = "Log a meal, water, or how you feel today in 30s, with zero pressure.",
            destination = NotificationDestination.HOME
        )
    }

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
        return when (lang) {
            AppLanguage.FR -> capped(
                title = "Bilan $windowDays j disponible",
                body = "Votre budget peut s'ajuster ($signedDelta kcal/j) selon vos données récentes.",
                destination = NotificationDestination.GOALS_PROFILE
            )
            AppLanguage.EN -> capped(
                title = "$windowDays-day trend ready",
                body = "Your budget can adjust ($signedDelta kcal/d) based on your recent data.",
                destination = NotificationDestination.GOALS_PROFILE
            )
        }
    }

    fun hydrationCopy(
        lang: AppLanguage,
        remainingMl: Int,
        neutralMode: Boolean
    ): NotificationMessage {
        val safeRem = remainingMl.coerceAtLeast(250)
        val locale = if (lang == AppLanguage.FR) Locale.FRANCE else Locale.US
        val formattedMl = NumberFormat.getIntegerInstance(locale).format(safeRem)
        return when {
            neutralMode && lang == AppLanguage.FR -> capped(
                title = "Petite pause hydratation",
                body = "Un grand verre d'eau maintenant pour garder votre énergie cet après-midi ?",
                destination = NotificationDestination.HOME_HYDRATION
            )
            neutralMode && lang == AppLanguage.EN -> capped(
                title = "Gentle hydration pause",
                body = "How about a refreshing glass of water to keep your afternoon energy steady?",
                destination = NotificationDestination.HOME_HYDRATION
            )
            lang == AppLanguage.FR -> capped(
                title = "Petite pause hydratation",
                body = "Un verre d'eau ? Il reste $formattedMl ml vers votre repère du jour.",
                destination = NotificationDestination.HOME_HYDRATION
            )
            else -> capped(
                title = "Gentle hydration pause",
                body = "Time for a glass of water? $formattedMl ml left toward today's target.",
                destination = NotificationDestination.HOME_HYDRATION
            )
        }
    }

    fun hydrationQuickActionLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.FR -> "+250 ml d'eau"
        AppLanguage.EN -> "+250 ml water"
    }

    fun weeklyReviewCopy(lang: AppLanguage, activeDays: Int): NotificationMessage {
        val safeDays = activeDays.coerceIn(1, 7)
        return when (lang) {
            AppLanguage.FR -> capped(
                title = "Votre semaine en un coup d'œil",
                body = "$safeDays jours suivis cette semaine. Faites un point calme avec votre Coach IA.",
                destination = NotificationDestination.COACH
            )
            AppLanguage.EN -> capped(
                title = "Your week at a gentle glance",
                body = "$safeDays days logged this week. Take a calm moment with your AI Coach.",
                destination = NotificationDestination.COACH
            )
        }
    }

    fun localBackupCopy(lang: AppLanguage, historyDays: Int): NotificationMessage {
        val safeDays = historyDays.coerceAtLeast(1)
        return when (lang) {
            AppLanguage.FR -> capped(
                title = "Protégez votre historique local",
                body = "$safeDays jours sur cet appareil. Exportez une copie locale en 1 geste.",
                destination = NotificationDestination.SETTINGS_EXPORT
            )
            AppLanguage.EN -> capped(
                title = "Back up your local history",
                body = "$safeDays days stored on this device. Export a local copy in 1 tap.",
                destination = NotificationDestination.SETTINGS_EXPORT
            )
        }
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
