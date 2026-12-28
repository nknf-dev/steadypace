package com.example.data.ai

import com.example.domain.AppLanguage
import com.example.domain.LocaleFormatters
import com.example.domain.SafetyAlert

enum class LocalCoachFallbackReason {
    LOCAL_DEFAULT,
    OFFLINE,
    QUOTA_EXCEEDED,
    TIMEOUT_OR_TRANSIENT
}

/**
 * 100% local, deterministic EBM coach & safety guardrail synthesizer.
 * Serves as the primary built-in coach engine in the FOSS build (zero cloud calls required)
 * and as an automatic safety fallback when an optional BYOK provider is offline or rate-limited.
 */
object LocalCoachFallbackEngine {

    fun buildOfflineOrQuotaReply(
        dailyContext: CoachDailyContext?,
        safetyAlerts: List<SafetyAlert>,
        userMessage: String,
        reason: LocalCoachFallbackReason = LocalCoachFallbackReason.LOCAL_DEFAULT
    ): ParsedCoachReply {
        val lang = dailyContext?.locale ?: AppLanguage.FR
        val isEn = lang == AppLanguage.EN
        val neutralMode = dailyContext?.tcaNeutralMode == true

        val header = when (reason) {
            LocalCoachFallbackReason.LOCAL_DEFAULT -> if (isEn) {
                "**Local EBM Coach (on-device)** — Grounded in your Room history with zero cloud tracking."
            } else {
                "**Coach EBM local (hors-ligne)** — Synthèse appuyée uniquement sur vos données Room locales, sans aucun envoi cloud."
            }
            LocalCoachFallbackReason.OFFLINE -> if (isEn) {
                "**Local offline guidance** — External AI is currently unreachable; here is a deterministic check from your on-device Room data."
            } else {
                "**Repères locaux hors ligne** — L'IA externe est indisponible ; voici une synthèse déterministe issue uniquement de vos données Room locales."
            }
            LocalCoachFallbackReason.QUOTA_EXCEEDED -> if (isEn) {
                "**Local guidance (BYOK AI quota reached)** — Your safety guardrails, TCA mode, and 7-day Room trends remain 100% active on-device."
            } else {
                "**Repères locaux (quota IA BYOK atteint)** — Vos garde-fous de sécurité, le mode TCA et vos moyennes Room 7 j restent 100 % actifs localement."
            }
            LocalCoachFallbackReason.TIMEOUT_OR_TRANSIENT -> if (isEn) {
                "**Local guidance (temporary AI slowdown)** — Here is an immediate check from your on-device Room history."
            } else {
                "**Repères locaux (ralentissement temporaire de l'IA)** — Voici un point immédiat issu de votre historique Room local."
            }
        }

        val bullets = mutableListOf<String>()

        // 1. Surface any local deterministic safety alert first (honoring TCA neutral mode)
        val topAlert = safetyAlerts.firstOrNull()
        if (topAlert != null) {
            bullets.add("• **${topAlert.title}** : ${topAlert.message}")
        }

        val lowerMsg = userMessage.lowercase()
        val asksRecipeOrMeal = lowerMsg.contains("repas") ||
            lowerMsg.contains("dîner") ||
            lowerMsg.contains("diner") ||
            lowerMsg.contains("recette") ||
            lowerMsg.contains("protéin") ||
            lowerMsg.contains("protein") ||
            lowerMsg.contains("meal") ||
            lowerMsg.contains("dinner") ||
            lowerMsg.contains("snack") ||
            lowerMsg.contains("collation")
        val asksSleepOrStress = lowerMsg.contains("sommeil") ||
            lowerMsg.contains("sleep") ||
            lowerMsg.contains("fatigue") ||
            lowerMsg.contains("stress") ||
            lowerMsg.contains("faim") ||
            lowerMsg.contains("hunger") ||
            lowerMsg.contains("craving") ||
            lowerMsg.contains("grignot")
        val asksPlateau = lowerMsg.contains("plateau") ||
            lowerMsg.contains("stagne") ||
            lowerMsg.contains("poids") ||
            lowerMsg.contains("weight")

        // 2. Nutrition & satiety anchor from local Room state
        if (dailyContext != null) {
            val remProt = (dailyContext.targetProteinG - dailyContext.consumedProteinG).coerceAtLeast(0)
            if (neutralMode) {
                bullets.add(
                    if (isEn) {
                        "• **Satiety & anchors**: ${dailyContext.mealsCount} meal(s) logged, **${dailyContext.consumedProteinG} g protein**, ${dailyContext.consumedFiberG} g fiber, and ${dailyContext.waterMl} ml water today."
                    } else {
                        "• **Satiété & repères du jour** : ${dailyContext.mealsCount} repas, **${dailyContext.consumedProteinG} g de protéines**, ${dailyContext.consumedFiberG} g de fibres et ${dailyContext.waterMl} ml d'eau."
                    }
                )
            } else {
                val remKcal = (dailyContext.targetKcal - dailyContext.consumedKcal).coerceAtLeast(0)
                bullets.add(
                    if (isEn) {
                        "• **Today's balance**: ~**$remKcal kcal** and **$remProt g protein** remaining, hydration ${dailyContext.waterMl}/${dailyContext.targetWaterMl} ml."
                    } else {
                        "• **Repères du jour** : environ **$remKcal kcal** et **$remProt g de protéines** disponibles, hydratation ${dailyContext.waterMl}/${dailyContext.targetWaterMl} ml."
                    }
                )
            }

            // 3. 7-day rolling Room summary (steps, sleep, and weight trend only if non-neutral)
            val rolling = dailyContext.rolling7d
            if (rolling != null && rolling.hasAnyMetric) {
                val parts = mutableListOf<String>()
                rolling.avgSteps7d?.let { avgSteps ->
                    parts.add(if (isEn) "$avgSteps steps/d" else "$avgSteps pas/j")
                }
                rolling.avgSleepHours7d?.let { avgSleep ->
                    parts.add(
                        if (isEn) "${LocaleFormatters.format1(avgSleep, lang)} h sleep"
                        else "${LocaleFormatters.format1(avgSleep, lang)} h de sommeil"
                    )
                }
                if (!neutralMode && rolling.weightTrend7dKg != null) {
                    val sign = if (rolling.weightTrend7dKg >= 0) "+" else ""
                    parts.add(
                        if (isEn) "7d trend $sign${LocaleFormatters.format1(rolling.weightTrend7dKg, lang)} kg"
                        else "tendance 7 j $sign${LocaleFormatters.format1(rolling.weightTrend7dKg, lang)} kg"
                    )
                }
                if (parts.isNotEmpty()) {
                    bullets.add(
                        if (isEn) "• **7-day rolling averages (Room)**: ${parts.joinToString(" • ")}."
                        else "• **Moyennes glissantes 7 j (Room)** : ${parts.joinToString(" • ")}."
                    )
                }
            }
        }

        // 4. Contextual deterministic EBM guidance
        val contextualBullet = when {
            asksSleepOrStress -> if (isEn) {
                "• **Sleep, stress & hunger**: Sleeping under 7h raises hunger signals; prioritize a glass of water, a protein + fiber anchor, and zero guilt."
            } else {
                "• **Sommeil, stress & faim** : Sous 7 h de sommeil, les signaux de faim augmentent ; privilégiez hydratation, protéines + fibres et zéro culpabilité."
            }
            asksPlateau && !neutralMode -> if (isEn) {
                "• **Plateau check**: Evaluate over 14–21 days of EMA trend, double-check oils/sauces, and add +1,500 daily steps before lowering food intake."
            } else {
                "• **Point plateau** : Observez la tendance EMA sur 14–21 j, vérifiez les ajouts denses (huiles/sauces) et privilégiez +1 500 pas/j avant toute baisse."
            }
            asksRecipeOrMeal -> if (isEn) {
                "• **Balanced plate anchor**: Combine 25–35 g lean protein (poultry, fish, tofu, Greek yogurt), a fiber-rich side, and a measured healthy fat."
            } else {
                "• **Assiette équilibrée** : Associez 25–35 g de protéines (volaille, poisson, tofu, fromage blanc), une portion de fibres (légumes/légumineuses) et une matière grasse dosée."
            }
            else -> if (isEn) {
                "• **EBM anchor (OMS/ANSES/NICE/ISSN)**: Aim for regular protein + fiber meals, gentle daily movement, and zero punitive compensation."
            } else {
                "• **Repère EBM (ANSES/OMS/NICE/ISSN)** : Privilégiez régularité (protéines + fibres), mouvement doux et zéro compensation punitive."
            }
        }
        bullets.add(contextualBullet)

        val suggestedDraft = if (asksRecipeOrMeal) {
            if (isEn) "150 g grilled chicken or tofu, 150 g cooked quinoa, roasted vegetables, 1 tsp olive oil"
            else "150 g blanc de poulet ou tofu, 150 g quinoa cuit, légumes rôtis, 1 c. à café d'huile d'olive"
        } else null

        val quickActions = if (neutralMode) {
            if (isEn) listOf("Simple balanced meal idea", "Review my 7-day sleep & steps")
            else listOf("Idée repas simple et rassasiant", "Revoir mon sommeil et mes pas 7 j")
        } else {
            if (isEn) listOf("Simple high-protein meal idea", "Analyze my plateau & 7-day trend")
            else listOf("Idée repas simple riche en protéines", "Analyser mon plateau et mes 7 j")
        }

        val rawReply = ParsedCoachReply(
            cleanText = buildString {
                appendLine(header)
                bullets.take(3).forEach { appendLine(it) }
            }.trim(),
            quickActions = quickActions,
            suggestedMealDraft = suggestedDraft
        )

        return if (neutralMode) {
            NutritionAiParser.sanitizeTcaNeutralReply(rawReply, lang)
        } else {
            rawReply
        }
    }
}
