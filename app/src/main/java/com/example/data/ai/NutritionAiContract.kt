package com.example.data.ai

import android.graphics.Bitmap
import androidx.annotation.StringRes
import com.example.R
import com.example.domain.ActivityDataSource
import com.example.domain.AdaptiveTDEEState
import com.example.domain.AppLanguage
import com.example.domain.AppResourceStrings
import com.example.domain.DailyLog
import com.example.domain.MealEntry
import com.example.domain.ParsedMealEstimate
import com.example.domain.PlateauAnalysis
import com.example.domain.SmoothedWeightPoint
import com.example.domain.UserProfile
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDate
import kotlin.math.roundToInt

const val MAX_COACH_CONTEXT_JSON_CHARS = 1200

/**
 * Supported optional BYOK (Bring Your Own Key) providers in the 100% FOSS build.
 * Disabled by default; users explicitly opt in and supply their own credentials/endpoint.
 */
enum class ByokProvider(
    val id: String,
    val defaultEndpointUrl: String,
    val defaultModel: String,
    val requiresApiKey: Boolean
) {
    GEMINI_REST(
        id = "gemini_rest",
        defaultEndpointUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModel = "gemini-2.5-flash-lite",
        requiresApiKey = true
    ),
    OPENAI_COMPATIBLE(
        id = "openai_compatible",
        defaultEndpointUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        requiresApiKey = true
    ),
    OLLAMA_LOCAL(
        id = "ollama_local",
        defaultEndpointUrl = "http://127.0.0.1:11434/v1",
        defaultModel = "llama3.2",
        requiresApiKey = false
    );

    fun label(lang: AppLanguage): String = AppResourceStrings.getString(
        lang,
        when (this) {
            GEMINI_REST -> R.string.byok_provider_gemini
            OPENAI_COMPATIBLE -> R.string.byok_provider_openai
            OLLAMA_LOCAL -> R.string.byok_provider_ollama
        }
    )

    companion object {
        fun fromId(raw: String?): ByokProvider =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: GEMINI_REST
    }
}

/**
 * Device-local BYOK configuration. Disabled by default (`enabled = false`) with zero bundled keys.
 */
data class ByokAiConfig(
    val enabled: Boolean = false,
    val provider: ByokProvider = ByokProvider.GEMINI_REST,
    val endpointUrl: String = ByokProvider.GEMINI_REST.defaultEndpointUrl,
    val modelName: String = ByokProvider.GEMINI_REST.defaultModel,
    val apiKey: String = "",
    val cloudConsentAccepted: Boolean = false
) {
    val isReadyForNetworkCalls: Boolean
        get() = enabled &&
            endpointUrl.isNotBlank() &&
            modelName.isNotBlank() &&
            (!provider.requiresApiKey || apiKey.isNotBlank()) &&
            ByokEndpointValidator.validate(endpointUrl) is ByokEndpointValidation.Valid
}

sealed interface ByokEndpointValidation {
    data class Valid(val normalizedBaseUrl: String, val isLoopback: Boolean) : ByokEndpointValidation
    data class Invalid(@StringRes val reasonResId: Int) : ByokEndpointValidation {
        fun message(lang: AppLanguage): String = AppResourceStrings.getString(lang, reasonResId)
    }
}

data class ByokConnectionTestResult(
    val success: Boolean,
    val message: String
)

class ByokNotConfiguredException(message: String) : IllegalStateException(message)
class AiQuotaExceededException(message: String) : IOException(message)
class AiRemoteHttpException(val statusCode: Int, message: String) : IOException(message)

data class CoachChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val quickActions: List<String> = emptyList(),
    val suggestedMealDraft: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ParsedCoachReply(
    val cleanText: String,
    val quickActions: List<String>,
    val suggestedMealDraft: String?
)

/**
 * Lightweight, anonymized daily snapshot injected as compact JSON (<= 1200 chars)
 * into the SteadyPace Coach system prompt when optional BYOK AI is enabled.
 */
data class CoachDailyContext(
    val dateIso: String,
    val locale: AppLanguage = AppLanguage.EN,
    val tcaNeutralMode: Boolean,
    val targetKcal: Int,
    val targetProteinG: Int,
    val targetFiberG: Int,
    val targetWaterMl: Int,
    val targetSteps: Int,
    val consumedKcal: Int,
    val consumedProteinG: Int,
    val consumedCarbsG: Int,
    val consumedFatG: Int,
    val consumedFiberG: Int,
    val mealsCount: Int,
    val waterMl: Int,
    val sleepHours: Double?,
    val steps: Int,
    val activeKcal: Int,
    val cardioMinutes: Int,
    val strengthDone: Boolean,
    val activitySource: ActivityDataSource,
    val moodScore: Int?,
    val hungerScore: Int?,
    val stressScore: Int?,
    val latestWeightKg: Double?,
    val latestEmaKg: Double?,
    val deltaEmaKg: Double?,
    val activeIfThenRule: String,
    val rolling7d: com.example.data.local.RollingSevenDaySummary? = null
) {
    fun toCompactJson(maxChars: Int = MAX_COACH_CONTEXT_JSON_CHARS): String {
        val root = JSONObject()
        root.put("date", dateIso)
        root.put("locale", locale.code)
        root.put("tcaNeutralMode", tcaNeutralMode)

        val targets = JSONObject().apply {
            if (!tcaNeutralMode) put("kcal", targetKcal)
            put("proteinG", targetProteinG)
            put("fiberG", targetFiberG)
            put("waterMl", targetWaterMl)
            put("steps", targetSteps)
        }
        root.put("targets", targets)

        val consumed = JSONObject().apply {
            if (!tcaNeutralMode) put("kcal", consumedKcal)
            put("proteinG", consumedProteinG)
            put("carbsG", consumedCarbsG)
            put("fatG", consumedFatG)
            put("fiberG", consumedFiberG)
            put("mealsCount", mealsCount)
        }
        root.put("consumed", consumed)

        if (!tcaNeutralMode) {
            val remaining = JSONObject().apply {
                put("kcal", (targetKcal - consumedKcal).coerceAtLeast(0))
                put("proteinG", (targetProteinG - consumedProteinG).coerceAtLeast(0))
            }
            root.put("remaining", remaining)
        }

        root.put("hydrationMl", waterMl)
        sleepHours?.let { root.put("sleepHours", it) }

        val activity = JSONObject().apply {
            put("steps", steps)
            if (!tcaNeutralMode) put("activeKcal", activeKcal)
            put("cardioMin", cardioMinutes)
            put("strengthDone", strengthDone)
            put("source", activitySource.name)
        }
        root.put("activity", activity)

        val wellbeing = JSONObject().apply {
            moodScore?.let { put("mood1to5", it) }
            hungerScore?.let { put("hunger1to5", it) }
            stressScore?.let { put("stress1to5", it) }
        }
        if (wellbeing.length() > 0) {
            root.put("wellbeing", wellbeing)
        }

        if (!tcaNeutralMode && latestWeightKg != null) {
            val weight = JSONObject().apply {
                put("latestKg", latestWeightKg)
                latestEmaKg?.let { put("emaKg", it) }
                deltaEmaKg?.let { put("deltaEmaKg", it) }
            }
            root.put("weight", weight)
        }

        if (rolling7d != null && rolling7d.hasAnyMetric) {
            val r7 = JSONObject().apply {
                rolling7d.avgSteps7d?.let { put("avgSteps", it) }
                rolling7d.avgSleepHours7d?.let { put("avgSleepH", it) }
                if (!tcaNeutralMode) {
                    rolling7d.avgWeightKg7d?.let { put("avgWeightKg", it) }
                    rolling7d.weightTrend7dKg?.let { put("weightTrendKg", it) }
                }
            }
            if (r7.length() > 0) {
                root.put("rolling7d", r7)
            }
        }

        if (activeIfThenRule.isNotBlank()) {
            root.put("activeIfThenRule", activeIfThenRule.take(140))
        }

        var json = root.toString()
        if (json.length > maxChars) {
            root.remove("activeIfThenRule")
            json = root.toString()
        }
        if (json.length > maxChars) {
            root.remove("wellbeing")
            json = root.toString()
        }
        return json
    }

    companion object {
        fun fromState(
            profile: UserProfile,
            adaptive: AdaptiveTDEEState,
            todayLog: DailyLog,
            todayMeals: List<MealEntry>,
            smoothedWeights: List<SmoothedWeightPoint>,
            plateauAnalysis: PlateauAnalysis?,
            rolling7d: com.example.data.local.RollingSevenDaySummary? = null
        ): CoachDailyContext {
            val neutral = profile.neutralWellnessMode
            val latestPt = smoothedWeights.lastOrNull()
            return CoachDailyContext(
                dateIso = LocalDate.now().toString(),
                locale = profile.appLanguage,
                tcaNeutralMode = neutral,
                targetKcal = adaptive.recommendedTargetKcal,
                targetProteinG = adaptive.proteinTargetG,
                targetFiberG = adaptive.fiberTargetG,
                targetWaterMl = adaptive.waterTargetMl,
                targetSteps = adaptive.stepsTarget,
                consumedKcal = todayMeals.sumOf { it.caloriesKcal },
                consumedProteinG = todayMeals.sumOf { it.proteinG }.roundToInt(),
                consumedCarbsG = todayMeals.sumOf { it.carbsG }.roundToInt(),
                consumedFatG = todayMeals.sumOf { it.fatG }.roundToInt(),
                consumedFiberG = todayMeals.sumOf { it.fiberG }.roundToInt(),
                mealsCount = todayMeals.size,
                waterMl = todayLog.waterMl,
                sleepHours = todayLog.sleepHours,
                steps = todayLog.steps,
                activeKcal = todayLog.activeCaloriesBurned,
                cardioMinutes = todayLog.cardioMinutes,
                strengthDone = todayLog.resistanceTrainingDone,
                activitySource = todayLog.activitySource,
                moodScore = todayLog.moodScore,
                hungerScore = todayLog.hungerScore,
                stressScore = todayLog.stressScore,
                latestWeightKg = latestPt?.rawWeightKg,
                latestEmaKg = latestPt?.emaWeightKg,
                deltaEmaKg = plateauAnalysis?.emaDeltaKg,
                activeIfThenRule = profile.ifThenPlan,
                rolling7d = rolling7d
            )
        }
    }
}

/**
 * Clean abstraction for optional external AI providers (BYOK) in the 100% FOSS architecture.
 * When BYOK is disabled (default), SteadyPace operates purely on-device via [LocalCoachFallbackEngine].
 */
interface NutritionAiEngine {
    fun currentConfig(): ByokAiConfig

    suspend fun parseMeal(
        description: String,
        photo: Bitmap?,
        lang: AppLanguage = AppLanguage.EN,
        neutralMode: Boolean = false
    ): ParsedMealEstimate

    suspend fun streamCoachReply(
        history: List<CoachChatMessage>,
        userMessage: String,
        dailyContext: CoachDailyContext?,
        onChunk: (String) -> Unit
    ): ParsedCoachReply

    suspend fun testConnection(
        config: ByokAiConfig,
        lang: AppLanguage = AppLanguage.EN
    ): ByokConnectionTestResult
}
