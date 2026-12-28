package com.example.data.ai

import com.example.domain.AppLanguage
import com.example.domain.ParsedMealEstimate

/**
 * Pure-Kotlin, zero-Firebase compatibility facade delegating to [NutritionAiParser].
 * Kept so existing unit tests and callers referencing `GeminiNutritionService.*` static helpers
 * continue working seamlessly in the 100% FOSS build.
 */
object GeminiNutritionService {
    fun buildCoachSystemPromptText(dailyContext: CoachDailyContext?): String =
        NutritionAiParser.buildCoachSystemPromptText(dailyContext)

    fun sanitizeTcaNeutralText(text: String, lang: AppLanguage = AppLanguage.EN): String =
        NutritionAiParser.sanitizeTcaNeutralText(text, lang)

    fun containsTcaNumericLeak(text: String): Boolean =
        NutritionAiParser.containsTcaNumericLeak(text)

    fun sanitizeTcaNeutralReply(
        parsed: ParsedCoachReply,
        lang: AppLanguage = AppLanguage.EN
    ): ParsedCoachReply = NutritionAiParser.sanitizeTcaNeutralReply(parsed, lang)

    fun parseCoachReplyTags(raw: String): ParsedCoachReply =
        NutritionAiParser.parseCoachReplyTags(raw)

    fun extractCoachReplyAndActions(raw: String): Pair<String, List<String>> =
        NutritionAiParser.extractCoachReplyAndActions(raw)

    fun parseMealEstimateJson(
        rawJson: String,
        fallbackDescription: String = "",
        lang: AppLanguage = AppLanguage.EN
    ): ParsedMealEstimate = NutritionAiParser.parseMealEstimateJson(rawJson, fallbackDescription, lang)
}
