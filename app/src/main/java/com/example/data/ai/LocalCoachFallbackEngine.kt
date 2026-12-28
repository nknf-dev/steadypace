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
 * 100% local, deterministic EBM coach & safety guardrail synthesizer supporting EN, FR, and ES.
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
        val lang = dailyContext?.locale ?: AppLanguage.EN
        val neutralMode = dailyContext?.tcaNeutralMode == true

        val header = when (reason) {
            LocalCoachFallbackReason.LOCAL_DEFAULT -> when (lang) {
                AppLanguage.EN -> "**Local EBM Coach (on-device)** — Grounded in your Room history with zero cloud tracking."
                AppLanguage.FR -> "**Coach EBM local (hors-ligne)** — Synthèse appuyée uniquement sur vos données Room locales, sans aucun envoi cloud."
                AppLanguage.ES -> "**Coach EBM local (en el dispositivo)** — Basado únicamente en tu historial local de Room, sin rastreo en la nube."
            }
            LocalCoachFallbackReason.OFFLINE -> when (lang) {
                AppLanguage.EN -> "**Local offline guidance** — External AI is currently unreachable; here is a deterministic check from your on-device Room data."
                AppLanguage.FR -> "**Repères locaux hors ligne** — L'IA externe est indisponible ; voici une synthèse déterministe issue uniquement de vos données Room locales."
                AppLanguage.ES -> "**Guía local sin conexión** — La IA externa no está disponible; aquí tienes un resumen determinista de tus datos locales en Room."
            }
            LocalCoachFallbackReason.QUOTA_EXCEEDED -> when (lang) {
                AppLanguage.EN -> "**Local guidance (BYOK AI quota reached)** — Your safety guardrails, TCA mode, and 7-day Room trends remain 100% active on-device."
                AppLanguage.FR -> "**Repères locaux (quota IA BYOK atteint)** — Vos garde-fous de sécurité, le mode TCA et vos moyennes Room 7 j restent 100 % actifs localement."
                AppLanguage.ES -> "**Guía local (cuota IA BYOK alcanzada)** — Tus límites de seguridad, el modo TCA y tus medias Room de 7 d siguen 100 % activos localmente."
            }
            LocalCoachFallbackReason.TIMEOUT_OR_TRANSIENT -> when (lang) {
                AppLanguage.EN -> "**Local guidance (temporary AI slowdown)** — Here is an immediate check from your on-device Room history."
                AppLanguage.FR -> "**Repères locaux (ralentissement temporaire de l'IA)** — Voici un point immédiat issu de votre historique Room local."
                AppLanguage.ES -> "**Guía local (lentitud temporal de la IA)** — Aquí tienes una revisión inmediata desde tu historial local en Room."
            }
        }

        val bullets = mutableListOf<String>()

        // 1. Surface any local deterministic safety alert first (honoring TCA neutral mode)
        val topAlert = safetyAlerts.firstOrNull()
        if (topAlert != null) {
            val sep = if (lang == AppLanguage.FR) " : " else ": "
            bullets.add("• **${topAlert.title}**$sep${topAlert.message}")
        }

        val lowerMsg = userMessage.lowercase()
        val asksRecipeOrMeal = lowerMsg.contains("repas") ||
            lowerMsg.contains("dîner") ||
            lowerMsg.contains("diner") ||
            lowerMsg.contains("recette") ||
            lowerMsg.contains("protéin") ||
            lowerMsg.contains("protein") ||
            lowerMsg.contains("proteín") ||
            lowerMsg.contains("meal") ||
            lowerMsg.contains("dinner") ||
            lowerMsg.contains("snack") ||
            lowerMsg.contains("collation") ||
            lowerMsg.contains("comida") ||
            lowerMsg.contains("cena") ||
            lowerMsg.contains("receta") ||
            lowerMsg.contains("merienda") ||
            lowerMsg.contains("tentempié")
        val asksSleepOrStress = lowerMsg.contains("sommeil") ||
            lowerMsg.contains("sleep") ||
            lowerMsg.contains("sueño") ||
            lowerMsg.contains("fatigue") ||
            lowerMsg.contains("cansancio") ||
            lowerMsg.contains("stress") ||
            lowerMsg.contains("estrés") ||
            lowerMsg.contains("faim") ||
            lowerMsg.contains("hunger") ||
            lowerMsg.contains("hambre") ||
            lowerMsg.contains("craving") ||
            lowerMsg.contains("antojo") ||
            lowerMsg.contains("grignot") ||
            lowerMsg.contains("picoteo")
        val asksPlateau = lowerMsg.contains("plateau") ||
            lowerMsg.contains("stagne") ||
            lowerMsg.contains("poids") ||
            lowerMsg.contains("weight") ||
            lowerMsg.contains("meseta") ||
            lowerMsg.contains("estanc") ||
            lowerMsg.contains("peso")

        // 2. Nutrition & satiety anchor from local Room state
        if (dailyContext != null) {
            val remProt = (dailyContext.targetProteinG - dailyContext.consumedProteinG).coerceAtLeast(0)
            if (neutralMode) {
                bullets.add(
                    when (lang) {
                        AppLanguage.EN -> "• **Satiety & anchors**: ${dailyContext.mealsCount} meal(s) logged, **${dailyContext.consumedProteinG} g protein**, ${dailyContext.consumedFiberG} g fiber, and ${dailyContext.waterMl} ml water today."
                        AppLanguage.FR -> "• **Satiété & repères du jour** : ${dailyContext.mealsCount} repas, **${dailyContext.consumedProteinG} g de protéines**, ${dailyContext.consumedFiberG} g de fibres et ${dailyContext.waterMl} ml d'eau."
                        AppLanguage.ES -> "• **Saciedad y referencias de hoy**: ${dailyContext.mealsCount} comida(s), **${dailyContext.consumedProteinG} g de proteína**, ${dailyContext.consumedFiberG} g de fibra y ${dailyContext.waterMl} ml de agua."
                    }
                )
            } else {
                val remKcal = (dailyContext.targetKcal - dailyContext.consumedKcal).coerceAtLeast(0)
                bullets.add(
                    when (lang) {
                        AppLanguage.EN -> "• **Today's balance**: ~**$remKcal kcal** and **$remProt g protein** remaining, hydration ${dailyContext.waterMl}/${dailyContext.targetWaterMl} ml."
                        AppLanguage.FR -> "• **Repères du jour** : environ **$remKcal kcal** et **$remProt g de protéines** disponibles, hydratation ${dailyContext.waterMl}/${dailyContext.targetWaterMl} ml."
                        AppLanguage.ES -> "• **Balance de hoy**: ~**$remKcal kcal** y **$remProt g de proteína** disponibles, hidratación ${dailyContext.waterMl}/${dailyContext.targetWaterMl} ml."
                    }
                )
            }

            // 3. 7-day rolling Room summary (steps, sleep, and weight trend only if non-neutral)
            val rolling = dailyContext.rolling7d
            if (rolling != null && rolling.hasAnyMetric) {
                val parts = mutableListOf<String>()
                rolling.avgSteps7d?.let { avgSteps ->
                    parts.add(
                        when (lang) {
                            AppLanguage.EN -> "$avgSteps steps/d"
                            AppLanguage.FR -> "$avgSteps pas/j"
                            AppLanguage.ES -> "$avgSteps pasos/d"
                        }
                    )
                }
                rolling.avgSleepHours7d?.let { avgSleep ->
                    parts.add(
                        when (lang) {
                            AppLanguage.EN -> "${LocaleFormatters.format1(avgSleep, lang)} h sleep"
                            AppLanguage.FR -> "${LocaleFormatters.format1(avgSleep, lang)} h de sommeil"
                            AppLanguage.ES -> "${LocaleFormatters.format1(avgSleep, lang)} h de sueño"
                        }
                    )
                }
                if (!neutralMode && rolling.weightTrend7dKg != null) {
                    val sign = if (rolling.weightTrend7dKg >= 0) "+" else ""
                    parts.add(
                        when (lang) {
                            AppLanguage.EN -> "7d trend $sign${LocaleFormatters.format1(rolling.weightTrend7dKg, lang)} kg"
                            AppLanguage.FR -> "tendance 7 j $sign${LocaleFormatters.format1(rolling.weightTrend7dKg, lang)} kg"
                            AppLanguage.ES -> "tendencia 7 d $sign${LocaleFormatters.format1(rolling.weightTrend7dKg, lang)} kg"
                        }
                    )
                }
                if (parts.isNotEmpty()) {
                    bullets.add(
                        when (lang) {
                            AppLanguage.EN -> "• **7-day rolling averages (Room)**: ${parts.joinToString(" • ")}."
                            AppLanguage.FR -> "• **Moyennes glissantes 7 j (Room)** : ${parts.joinToString(" • ")}."
                            AppLanguage.ES -> "• **Medias móviles de 7 d (Room)**: ${parts.joinToString(" • ")}."
                        }
                    )
                }
            }
        }

        // 4. Contextual deterministic EBM guidance
        val contextualBullet = when {
            asksSleepOrStress -> when (lang) {
                AppLanguage.EN -> "• **Sleep, stress & hunger**: Sleeping under 7h raises hunger signals; prioritize a glass of water, a protein + fiber anchor, and zero guilt."
                AppLanguage.FR -> "• **Sommeil, stress & faim** : Sous 7 h de sommeil, les signaux de faim augmentent ; privilégiez hydratation, protéines + fibres et zéro culpabilité."
                AppLanguage.ES -> "• **Sueño, estrés y hambre**: Dormir menos de 7 h aumenta las señales de hambre; prioriza hidratación, proteínas + fibra y cero culpa."
            }
            asksPlateau && !neutralMode -> when (lang) {
                AppLanguage.EN -> "• **Plateau check**: Evaluate over 14–21 days of EMA trend, double-check oils/sauces, and add +1,500 daily steps before lowering food intake."
                AppLanguage.FR -> "• **Point plateau** : Observez la tendance EMA sur 14–21 j, vérifiez les ajouts denses (huiles/sauces) et privilégiez +1 500 pas/j avant toute baisse."
                AppLanguage.ES -> "• **Revisión de estancamiento**: Evalúa 14–21 días de tendencia EMA, revisa aceites/salsas y suma +1.500 pasos/d antes de bajar la ingesta."
            }
            asksRecipeOrMeal -> when (lang) {
                AppLanguage.EN -> "• **Balanced plate anchor**: Combine 25–35 g lean protein (poultry, fish, tofu, Greek yogurt), a fiber-rich side, and a measured healthy fat."
                AppLanguage.FR -> "• **Assiette équilibrée** : Associez 25–35 g de protéines (volaille, poisson, tofu, fromage blanc), une portion de fibres (légumes/légumineuses) et une matière grasse dosée."
                AppLanguage.ES -> "• **Plato equilibrado**: Combina 25–35 g de proteína magra (aves, pescado, tofu, yogur griego), una guarnición rica en fibra y una grasa saludable medida."
            }
            else -> when (lang) {
                AppLanguage.EN -> "• **EBM anchor (WHO/ANSES/NICE/ISSN)**: Aim for regular protein + fiber meals, gentle daily movement, and zero punitive compensation."
                AppLanguage.FR -> "• **Repère EBM (ANSES/OMS/NICE/ISSN)** : Privilégiez régularité (protéines + fibres), mouvement doux et zéro compensation punitive."
                AppLanguage.ES -> "• **Referencia EBM (OMS/ANSES/NICE/ISSN)**: Busca comidas regulares con proteína + fibra, movimiento diario suave y cero compensación punitiva."
            }
        }
        bullets.add(contextualBullet)

        val suggestedDraft = if (asksRecipeOrMeal) {
            when (lang) {
                AppLanguage.EN -> "150 g grilled chicken or tofu, 150 g cooked quinoa, roasted vegetables, 1 tsp olive oil"
                AppLanguage.FR -> "150 g blanc de poulet ou tofu, 150 g quinoa cuit, légumes rôtis, 1 c. à café d'huile d'olive"
                AppLanguage.ES -> "150 g de pollo a la plancha o tofu, 150 g de quinoa cocida, verduras asadas, 1 cdta. de aceite de oliva"
            }
        } else null

        val quickActions = if (neutralMode) {
            when (lang) {
                AppLanguage.EN -> listOf("Simple balanced meal idea", "Review my 7-day sleep & steps")
                AppLanguage.FR -> listOf("Idée repas simple et rassasiant", "Revoir mon sommeil et mes pas 7 j")
                AppLanguage.ES -> listOf("Idea de comida sencilla y saciante", "Revisar mi sueño y pasos de 7 d")
            }
        } else {
            when (lang) {
                AppLanguage.EN -> listOf("Simple high-protein meal idea", "Analyze my plateau & 7-day trend")
                AppLanguage.FR -> listOf("Idée repas simple riche en protéines", "Analyser mon plateau et mes 7 j")
                AppLanguage.ES -> listOf("Idea de comida sencilla rica en proteína", "Analizar mi estancamiento y tendencia 7 d")
            }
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
