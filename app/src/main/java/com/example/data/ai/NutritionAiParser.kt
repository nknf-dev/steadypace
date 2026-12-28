package com.example.data.ai

import com.example.domain.AppLanguage
import com.example.domain.OFFICIAL_APP_TITLE
import com.example.domain.ParsedMealEstimate
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 100% pure-Kotlin, zero-SDK prompt builder, response parser, and deterministic TCA guardrail.
 * Shared across the local coach and the optional FOSS OkHttp BYOK client.
 */
object NutritionAiParser {
    private val ACTION_TAG_REGEX = Regex("""\[ACTION:\s*([^\]\n]+)\]""")
    private val DRAFT_TAG_REGEX = Regex("""\[DRAFT:\s*([^\]\n]+)\]""")
    private val JSON_FENCE_REGEX = Regex("""^```(?:json)?\s*|\s*```$""", setOf(RegexOption.IGNORE_CASE))

    private const val NUM_TOKEN = """(?:[0-9]{1,3}(?:[\s\u00A0,.][0-9]{3})+|[0-9]+(?:[.,][0-9]+)?)"""
    private const val NUM_OR_RANGE = """[~≈±+\-−]?$NUM_TOKEN(?:\s*(?:[-–—]|à|to)\s*[~≈±+\-−]?$NUM_TOKEN)?"""

    private val TCA_CALORIE_LEAK_REGEX = Regex(
        """(?<![\p{L}0-9])$NUM_OR_RANGE[\s\u00A0]*(?:k?cal(?:ories?)?|kilocalories?)(?:\s*/\s*(?:j(?:our)?|d(?:ay)?|sem(?:aine)?|wk|week))?\b""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val TCA_WEIGHT_LEAK_REGEX = Regex(
        """(?<![\p{L}0-9])$NUM_OR_RANGE[\s\u00A0]*(?:kg|kilos?|kilogrammes?|lbs?|pounds?)(?:\s*/\s*(?:sem(?:aine)?|wk|week|mois|month))?\b""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val TCA_BMI_LEAK_REGEX = Regex(
        """\b(?:IMC|BMI)\s*(?:(?:de|of|est|is)\s+|[:=]\s*)?[~≈]?[0-9]+(?:[.,][0-9]+)?\b""",
        setOf(RegexOption.IGNORE_CASE)
    )

    fun buildMealParserSystemPrompt(lang: AppLanguage): String = if (lang == AppLanguage.EN) {
        """
        You are an evidence-based nutrition estimation assistant for $OFFICIAL_APP_TITLE.
        Strict rules:
        1. Respond strictly in English as a single valid JSON object with NO markdown fences and NO extra text.
        2. Required JSON keys: dishName (string), portionGrams (number), householdMeasure (string), caloriesKcal (integer > 0), caloriesMinKcal (integer), caloriesMaxKcal (integer), proteinG (number), carbsG (number), fatG (number), fiberG (number), isUltraProcessed (boolean, NOVA 4), confidenceScore (number 0.25..0.95), uncertaintyPercent (integer 10..40), assumptions (array of 2-4 strings), clarificationTip (string).
        3. Estimate macros from the description and/or photo using standard references (USDA / CIQUAL).
        4. Never claim false precision: give an honest caloriesMinKcal..caloriesMaxKcal range and state assumptions (cooking oils, sauces, raw vs cooked weight).
        5. Calm, factual, zero-guilt tone. Never judge food choices.
        """.trimIndent()
    } else {
        """
        Tu es un assistant d'estimation nutritionnelle fondé sur les preuves pour $OFFICIAL_APP_TITLE.
        Règles strictes :
        1. Réponds strictement en français sous forme d'un unique objet JSON valide SANS balises markdown et SANS texte autour.
        2. Clés JSON requises : dishName (string), portionGrams (number), householdMeasure (string), caloriesKcal (integer > 0), caloriesMinKcal (integer), caloriesMaxKcal (integer), proteinG (number), carbsG (number), fatG (number), fiberG (number), isUltraProcessed (boolean, NOVA 4), confidenceScore (number 0.25..0.95), uncertaintyPercent (integer 10..40), assumptions (tableau de 2 à 4 chaînes), clarificationTip (string).
        3. Estime les apports à partir de la description et/ou de la photo selon des tables standards (CIQUAL / USDA).
        4. Ne prétends jamais à une précision exacte : renseigne un intervalle caloriesMinKcal..caloriesMaxKcal honnête et mentionne tes hypothèses (huiles, sauces, cru vs cuit).
        5. Ton calme, factuel, zéro culpabilisation, zéro jugement moral sur les aliments.
        """.trimIndent()
    }

    fun buildMealUserPrompt(
        description: String,
        lang: AppLanguage,
        neutralMode: Boolean
    ): String = buildString {
        if (lang == AppLanguage.EN) {
            append("Analyze this meal and return a realistic structured JSON nutrition estimate.")
            if (neutralMode) {
                append("\nNeutral wellness mode (ED-safe) is active: keep assumptions and clarificationTip focused on ingredients, protein, and fiber without mentioning calories or weight loss.")
            }
            if (description.isNotBlank()) {
                append("\nUser description: $description")
            } else {
                append("\nNo text description: estimate from the photo with a conservative confidence score.")
            }
        } else {
            append("Analyse ce repas et fournis une estimation nutritionnelle réaliste au format JSON structuré.")
            if (neutralMode) {
                append("\nMode bien-être neutre (TCA) actif : rédige assumptions et clarificationTip autour des ingrédients, protéines et fibres sans mentionner de calories ni de perte de poids.")
            }
            if (description.isNotBlank()) {
                append("\nDescription fournie par l'utilisateur : $description")
            } else {
                append("\nAucune description textuelle : estime depuis la photo avec un score de confiance prudent.")
            }
        }
    }

    fun buildCoachSystemPromptText(dailyContext: CoachDailyContext?): String = buildString {
        val neutralMode = dailyContext?.tcaNeutralMode == true
        val isEn = dailyContext?.locale == AppLanguage.EN

        if (isEn) {
            appendLine("You are the nutrition & behavioral AI Coach of $OFFICIAL_APP_TITLE.")
            appendLine("TONE & POSITIONING: Calm, concrete, factual, completely guilt-free, and sustainable.")
            appendLine("MANDATORY FORMAT (SHORT, CONTEXTUAL, ACTIONABLE):")
            appendLine("- Always respond in English (locale: en).")
            appendLine("- MAXIMUM 90 to 120 words outside action/draft tags. No long walls of text.")
            appendLine("- Start with 1 direct sentence grounded in today's real data.")
            appendLine("- Follow with 2 to 3 clean bullets ('• ...') highlighting **key takeaways in bold**.")
            appendLine("- End with 1 to 2 clickable follow-ups using exact format: [ACTION: short label <= 48 chars]")
            appendLine("- When suggesting a concrete meal or snack, also append ONE draft tag using exact format: [DRAFT: concise meal description with realistic portions]")
            appendLine("CLINICAL SAFETY:")
            appendLine("- You are NOT a physician: no medical diagnosis or prescription. Medications (e.g., GLP-1) belong strictly to a doctor.")
            appendLine("- Zero guilt, zero all-or-nothing language, zero punitive compensation, zero fabricated DOIs/citations.")
            if (neutralMode) {
                appendLine("NEUTRAL WELLNESS MODE (ED-SAFE) STRICTLY ACTIVE:")
                appendLine("- ABSOLUTE BAN on mentioning calories, calorie deficits, scale weight, BMI, or weight-loss targets.")
                appendLine("- Focus exclusively on satiety, protein/fiber balance, hydration, sleep, calm routines, and gentle movement.")
                appendLine("- [ACTION: ...] and [DRAFT: ...] tags must NEVER include kcal or kg figures.")
            }
            if (dailyContext != null) {
                appendLine("ANONYMIZED DAILY JSON CONTEXT:")
                appendLine(dailyContext.toCompactJson())
            }
        } else {
            appendLine("Tu es le Coach nutrition & comportement de l'application $OFFICIAL_APP_TITLE.")
            appendLine("TON & POSITIONNEMENT : Sobre, calme, concret, factuel, sans aucune culpabilité.")
            appendLine("FORMAT OBLIGATOIRE (COURT, CONTEXTUEL ET ACTIONNABLE) :")
            appendLine("- Réponds toujours en français (locale: fr).")
            appendLine("- MAXIMUM 90 à 120 mots hors balises. Interdiction des longs pavés de texte.")
            appendLine("- Commence par 1 phrase directe appuyée sur les données réelles du jour.")
            appendLine("- Enchaîne avec 2 à 3 puces aérées (« • ... ») avec **points clés en gras**.")
            appendLine("- Termine par 1 à 2 suggestions cliquables exactement au format : [ACTION: libellé court <= 48 caractères]")
            appendLine("- Lorsque tu proposes un repas ou une collation concrète, ajoute UNE balise brouillon exactement au format : [DRAFT: description concise du repas avec portions réalistes]")
            appendLine("SÉCURITÉ CLINIQUE :")
            appendLine("- Tu n'es PAS médecin : aucun diagnostic ni prescription. Médicaments (ex. GLP-1) = médecin uniquement.")
            appendLine("- Zéro culpabilisation, zéro discours « tout ou rien », zéro compensation punitive, zéro DOI ou étude inventée.")
            if (neutralMode) {
                appendLine("MODE BIEN-ÊTRE NEUTRE (TCA) STRICTEMENT ACTIF :")
                appendLine("- INTERDICTION ABSOLUE de mentionner des calories, un déficit calorique, une balance, un IMC ou un objectif de perte de poids.")
                appendLine("- Concentre-toi uniquement sur la satiété, les protéines/fibres, l'hydratation, le sommeil, la sérénité et le mouvement doux.")
                appendLine("- Les balises [ACTION: ...] et [DRAFT: ...] ne doivent jamais contenir de chiffres en kcal ou en kg.")
            }
            if (dailyContext != null) {
                appendLine("CONTEXTE JSON DU JOUR (ANONYME) :")
                appendLine(dailyContext.toCompactJson())
            }
        }
    }

    /**
     * Deterministic client-side guard for TCA Neutral Wellness Mode.
     * Redacts accidental calorie (kcal/calories), body-weight (kg/lbs), or BMI numeric leaks
     * inline during real-time streaming while preserving satiety, hydration, and routine advice.
     */
    fun sanitizeTcaNeutralText(text: String, lang: AppLanguage = AppLanguage.FR): String {
        if (text.isBlank()) return text
        val placeholder = if (lang == AppLanguage.EN) "[hidden value]" else "[valeur masquée]"
        return text
            .replace(TCA_CALORIE_LEAK_REGEX, placeholder)
            .replace(TCA_WEIGHT_LEAK_REGEX, placeholder)
            .replace(TCA_BMI_LEAK_REGEX, placeholder)
            .replace(Regex(""" {2,}"""), " ")
    }

    fun containsTcaNumericLeak(text: String): Boolean {
        return TCA_CALORIE_LEAK_REGEX.containsMatchIn(text) ||
            TCA_WEIGHT_LEAK_REGEX.containsMatchIn(text) ||
            TCA_BMI_LEAK_REGEX.containsMatchIn(text)
    }

    fun sanitizeTcaNeutralReply(
        parsed: ParsedCoachReply,
        lang: AppLanguage = AppLanguage.FR
    ): ParsedCoachReply {
        return ParsedCoachReply(
            cleanText = sanitizeTcaNeutralText(parsed.cleanText, lang),
            quickActions = parsed.quickActions.filterNot { containsTcaNumericLeak(it) },
            suggestedMealDraft = parsed.suggestedMealDraft?.let { sanitizeTcaNeutralText(it, lang) }
        )
    }

    fun parseCoachReplyTags(raw: String): ParsedCoachReply {
        val actions = ACTION_TAG_REGEX.findAll(raw)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(3)
            .toList()
        val draft = DRAFT_TAG_REGEX.find(raw)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.take(220)
        val cleaned = raw
            .replace(ACTION_TAG_REGEX, "")
            .replace(DRAFT_TAG_REGEX, "")
            .lines()
            .dropLastWhile { it.isBlank() }
            .joinToString("\n")
            .trim()
        return ParsedCoachReply(
            cleanText = cleaned,
            quickActions = actions,
            suggestedMealDraft = draft
        )
    }

    fun extractCoachReplyAndActions(raw: String): Pair<String, List<String>> {
        val parsed = parseCoachReplyTags(raw)
        return parsed.cleanText to parsed.quickActions
    }

    fun parseMealEstimateJson(
        rawJson: String,
        fallbackDescription: String = "",
        lang: AppLanguage = AppLanguage.FR
    ): ParsedMealEstimate {
        val cleaned = rawJson.trim().replace(JSON_FENCE_REGEX, "").trim()
        if (cleaned.isBlank()) {
            throw IllegalStateException(
                if (lang == AppLanguage.EN) "The AI provider returned an empty response."
                else "Le fournisseur IA a renvoyé une réponse vide."
            )
        }
        val startIdx = cleaned.indexOf('{')
        val endIdx = cleaned.lastIndexOf('}')
        val jsonSlice = if (startIdx >= 0 && endIdx > startIdx) {
            cleaned.substring(startIdx, endIdx + 1)
        } else {
            cleaned
        }

        val json = JSONObject(jsonSlice)
        val isEn = lang == AppLanguage.EN

        val rawKcalDouble = if (json.has("caloriesKcal") && !json.isNull("caloriesKcal")) {
            json.optDouble("caloriesKcal", Double.NaN)
        } else {
            Double.NaN
        }
        if (rawKcalDouble.isNaN() || rawKcalDouble.isInfinite() || rawKcalDouble.roundToInt() <= 0) {
            throw IllegalArgumentException(
                if (isEn) {
                    "Invalid nutrition estimate (0 kcal returned). Please specify ingredients or portion size, or use manual entry."
                } else {
                    "Estimation nutritionnelle invalide (0 kcal détecté). Précisez les ingrédients ou la portion, ou utilisez la saisie manuelle."
                }
            )
        }
        val kcal = rawKcalDouble.roundToInt()
        val uncPct = json.optInt("uncertaintyPercent", 20).coerceIn(5, 50)
        val defaultMin = (kcal * (1.0 - uncPct / 100.0)).roundToInt().coerceAtLeast(1)
        val defaultMax = (kcal * (1.0 + uncPct / 100.0)).roundToInt().coerceAtLeast(kcal)

        val assumptionsArr = json.optJSONArray("assumptions")
        val assumptions = buildList {
            if (assumptionsArr != null) {
                for (i in 0 until assumptionsArr.length()) {
                    val item = assumptionsArr.optString(i)
                    if (item.isNotBlank()) add(item)
                }
            }
        }

        fun safeDouble(key: String, default: Double): Double {
            val v = json.optDouble(key, default)
            return if (v.isNaN() || v.isInfinite()) default else v
        }

        return ParsedMealEstimate(
            dishName = json.optString("dishName", "").ifBlank {
                fallbackDescription.ifBlank { if (isEn) "Estimated meal" else "Repas estimé" }
            },
            portionGrams = safeDouble("portionGrams", 250.0).coerceIn(10.0, 2500.0),
            householdMeasure = json.optString("householdMeasure", "").ifBlank {
                if (isEn) "1 estimated serving" else "1 portion estimée"
            },
            caloriesKcal = kcal,
            caloriesMinKcal = json.optInt("caloriesMinKcal", defaultMin).coerceIn(1, max(kcal, 1)),
            caloriesMaxKcal = json.optInt("caloriesMaxKcal", defaultMax).coerceAtLeast(kcal),
            proteinG = round1(safeDouble("proteinG", 0.0).coerceAtLeast(0.0)),
            carbsG = round1(safeDouble("carbsG", 0.0).coerceAtLeast(0.0)),
            fatG = round1(safeDouble("fatG", 0.0).coerceAtLeast(0.0)),
            fiberG = round1(safeDouble("fiberG", 0.0).coerceAtLeast(0.0)),
            isUltraProcessed = json.optBoolean("isUltraProcessed", false),
            confidenceScore = safeDouble("confidenceScore", 0.65).coerceIn(0.1, 0.99),
            uncertaintyPercent = uncPct,
            assumptions = assumptions.ifEmpty {
                listOf(
                    if (isEn) "Indicative estimate based on standard serving sizes."
                    else "Estimation indicative basée sur des portions standards."
                )
            },
            clarificationTip = json.optString("clarificationTip", "").ifBlank {
                if (isEn) "Check serving size and cooking oils before saving."
                else "Vérifiez la taille de la portion et les matières grasses de cuisson avant d'enregistrer."
            }
        )
    }

    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
}
