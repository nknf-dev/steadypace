package com.example.data.ai

import android.graphics.Bitmap
import android.util.Base64
import com.example.domain.AppLanguage
import com.example.domain.ParsedMealEstimate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 100% FOSS OkHttp (Apache-2.0) BYOK AI client supporting:
 * - Gemini REST API (`generativelanguage.googleapis.com/v1beta`)
 * - OpenAI-compatible APIs (OpenAI, Mistral, Groq, OpenRouter, LiteLLM...)
 * - Local Ollama / self-hosted OpenAI-compatible servers (`http://127.0.0.1:11434/v1`)
 *
 * Strictly opt-in and disabled by default: zero API keys are embedded in the application.
 */
class ByokHttpAiClient(
    private val configProvider: () -> ByokAiConfig,
    private val httpClient: OkHttpClient = defaultOkHttpClient()
) : NutritionAiEngine {

    override fun currentConfig(): ByokAiConfig = configProvider()

    override suspend fun parseMeal(
        description: String,
        photo: Bitmap?,
        lang: AppLanguage,
        neutralMode: Boolean
    ): ParsedMealEstimate = withContext(Dispatchers.IO) {
        val config = requireReadyConfig(lang)
        val systemPrompt = NutritionAiParser.buildMealParserSystemPrompt(lang)
        val userPrompt = NutritionAiParser.buildMealUserPrompt(description, lang, neutralMode)
        val jpegBase64 = photo?.let { encodeBitmapToJpegBase64(it) }

        val rawJson = when (config.provider) {
            ByokProvider.GEMINI_REST -> executeGeminiMealParse(config, systemPrompt, userPrompt, jpegBase64, lang)
            ByokProvider.OPENAI_COMPATIBLE,
            ByokProvider.OLLAMA_LOCAL -> executeOpenAiMealParse(config, systemPrompt, userPrompt, jpegBase64, lang)
        }

        NutritionAiParser.parseMealEstimateJson(rawJson, description, lang)
    }

    override suspend fun streamCoachReply(
        history: List<CoachChatMessage>,
        userMessage: String,
        dailyContext: CoachDailyContext?,
        onChunk: (String) -> Unit
    ): ParsedCoachReply = withContext(Dispatchers.IO) {
        val lang = dailyContext?.locale ?: AppLanguage.FR
        val neutralMode = dailyContext?.tcaNeutralMode == true
        val config = requireReadyConfig(lang)
        val systemPrompt = NutritionAiParser.buildCoachSystemPromptText(dailyContext)
        val trimmedHistory = history.takeLast(10)

        val accumulated = StringBuilder()
        val emitDelta: (String) -> Unit = { delta ->
            if (delta.isNotEmpty()) {
                accumulated.append(delta)
                val parsedPartial = NutritionAiParser.parseCoachReplyTags(accumulated.toString())
                val visible = if (neutralMode) {
                    NutritionAiParser.sanitizeTcaNeutralText(parsedPartial.cleanText, lang)
                } else {
                    parsedPartial.cleanText
                }
                onChunk(visible)
            }
        }

        when (config.provider) {
            ByokProvider.GEMINI_REST -> streamGeminiChat(config, systemPrompt, trimmedHistory, userMessage, lang, emitDelta)
            ByokProvider.OPENAI_COMPATIBLE,
            ByokProvider.OLLAMA_LOCAL -> streamOpenAiChat(config, systemPrompt, trimmedHistory, userMessage, lang, emitDelta)
        }

        val fullReply = accumulated.toString()
        if (fullReply.isBlank()) {
            throw IllegalStateException(
                if (lang == AppLanguage.EN) "The AI provider returned an empty reply."
                else "Le fournisseur IA a renvoyé une réponse vide."
            )
        }

        val parsed = NutritionAiParser.parseCoachReplyTags(fullReply)
        if (neutralMode) NutritionAiParser.sanitizeTcaNeutralReply(parsed, lang) else parsed
    }

    override suspend fun testConnection(
        config: ByokAiConfig,
        lang: AppLanguage
    ): ByokConnectionTestResult = withContext(Dispatchers.IO) {
        val isEn = lang == AppLanguage.EN
        val endpointCheck = ByokEndpointValidator.validate(config.endpointUrl)
        if (endpointCheck is ByokEndpointValidation.Invalid) {
            return@withContext ByokConnectionTestResult(false, endpointCheck.message(lang))
        }
        if (config.modelName.isBlank()) {
            return@withContext ByokConnectionTestResult(
                false,
                if (isEn) "Specify a model name." else "Indiquez un nom de modèle."
            )
        }
        if (config.provider.requiresApiKey && config.apiKey.isBlank()) {
            return@withContext ByokConnectionTestResult(
                false,
                if (isEn) "Enter your personal API key." else "Saisissez votre clé API personnelle."
            )
        }

        try {
            val reply = when (config.provider) {
                ByokProvider.GEMINI_REST -> {
                    val url = buildGeminiUrl(config.endpointUrl, config.modelName, stream = false)
                    val body = JSONObject().apply {
                        put("contents", JSONArray().put(
                            JSONObject().apply {
                                put("role", "user")
                                put("parts", JSONArray().put(JSONObject().put("text", "Reply with OK.")))
                            }
                        ))
                        put("generationConfig", JSONObject().put("maxOutputTokens", 12))
                    }
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", USER_AGENT)
                        .header("x-goog-api-key", config.apiKey)
                        .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                        .build()
                    val text = executeForString(req, lang)
                    extractGeminiResponseText(text)
                }
                ByokProvider.OPENAI_COMPATIBLE,
                ByokProvider.OLLAMA_LOCAL -> {
                    val url = buildOpenAiChatUrl(config.endpointUrl)
                    val body = JSONObject().apply {
                        put("model", config.modelName.trim())
                        put("messages", JSONArray().put(
                            JSONObject().put("role", "user").put("content", "Reply with OK.")
                        ))
                        put("max_tokens", 12)
                        put("stream", false)
                    }
                    val reqBuilder = Request.Builder()
                        .url(url)
                        .header("User-Agent", USER_AGENT)
                        .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                    if (config.apiKey.isNotBlank()) {
                        reqBuilder.header("Authorization", "Bearer ${config.apiKey}")
                    }
                    val text = executeForString(reqBuilder.build(), lang)
                    extractOpenAiResponseText(text)
                }
            }
            if (reply.isNotBlank()) {
                ByokConnectionTestResult(
                    success = true,
                    message = if (isEn) {
                        "Connected to ${config.provider.label(lang)} (${config.modelName})."
                    } else {
                        "Connexion réussie vers ${config.provider.label(lang)} (${config.modelName})."
                    }
                )
            } else {
                ByokConnectionTestResult(
                    success = false,
                    message = if (isEn) "Connected, but the model returned an empty response."
                    else "Connexion établie, mais le modèle a renvoyé une réponse vide."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ByokConnectionTestResult(
                success = false,
                message = e.localizedMessage ?: if (isEn) "Connection failed." else "Échec de la connexion."
            )
        }
    }

    private fun requireReadyConfig(lang: AppLanguage): ByokAiConfig {
        val cfg = configProvider()
        val isEn = lang == AppLanguage.EN
        if (!cfg.enabled) {
            throw ByokNotConfiguredException(
                if (isEn) "External AI (BYOK) is disabled. Enable it in Settings → Optional AI (BYOK) with your own API key."
                else "L'IA externe (BYOK) est désactivée. Activez-la dans Paramètres → Assistant IA optionnel (BYOK) avec votre propre clé API."
            )
        }
        val endpointCheck = ByokEndpointValidator.validate(cfg.endpointUrl)
        if (endpointCheck is ByokEndpointValidation.Invalid) {
            throw ByokNotConfiguredException(endpointCheck.message(lang))
        }
        if (cfg.modelName.isBlank()) {
            throw ByokNotConfiguredException(
                if (isEn) "No AI model configured in BYOK settings." else "Aucun modèle IA configuré dans les paramètres BYOK."
            )
        }
        if (cfg.provider.requiresApiKey && cfg.apiKey.isBlank()) {
            throw ByokNotConfiguredException(
                if (isEn) "Missing personal API key in Settings → Optional AI (BYOK)."
                else "Clé API personnelle manquante dans Paramètres → Assistant IA optionnel (BYOK)."
            )
        }
        return cfg
    }

    private suspend fun executeGeminiMealParse(
        config: ByokAiConfig,
        systemPrompt: String,
        userPrompt: String,
        jpegBase64: String?,
        lang: AppLanguage
    ): String {
        val parts = JSONArray()
        if (jpegBase64 != null) {
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", jpegBase64)
                )
            )
        }
        parts.put(JSONObject().put("text", userPrompt))

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
            put(
                "contents",
                JSONArray().put(JSONObject().put("role", "user").put("parts", parts))
            )
            put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("maxOutputTokens", MEAL_PARSE_MAX_TOKENS)
            )
        }

        val request = Request.Builder()
            .url(buildGeminiUrl(config.endpointUrl, config.modelName, stream = false))
            .header("User-Agent", USER_AGENT)
            .header("x-goog-api-key", config.apiKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val rawResponse = executeForString(request, lang)
        return extractGeminiResponseText(rawResponse)
    }

    private suspend fun streamGeminiChat(
        config: ByokAiConfig,
        systemPrompt: String,
        history: List<CoachChatMessage>,
        userMessage: String,
        lang: AppLanguage,
        onDelta: (String) -> Unit
    ) {
        val contents = JSONArray()
        history.forEach { msg ->
            contents.put(
                JSONObject()
                    .put("role", if (msg.isUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
            )
        }
        contents.put(
            JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
        )

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
            put("contents", contents)
            put("generationConfig", JSONObject().put("maxOutputTokens", COACH_CHAT_MAX_TOKENS))
        }

        val request = Request.Builder()
            .url(buildGeminiUrl(config.endpointUrl, config.modelName, stream = true))
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/event-stream")
            .header("x-goog-api-key", config.apiKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        executeStreamingSse(request, lang) { dataJson ->
            val chunk = extractGeminiResponseText(dataJson)
            if (chunk.isNotEmpty()) onDelta(chunk)
        }
    }

    private suspend fun executeOpenAiMealParse(
        config: ByokAiConfig,
        systemPrompt: String,
        userPrompt: String,
        jpegBase64: String?,
        lang: AppLanguage
    ): String {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))

        if (jpegBase64 != null) {
            val contentParts = JSONArray().apply {
                put(JSONObject().put("type", "text").put("text", userPrompt))
                put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$jpegBase64"))
                )
            }
            messages.put(JSONObject().put("role", "user").put("content", contentParts))
        } else {
            messages.put(JSONObject().put("role", "user").put("content", userPrompt))
        }

        val payload = JSONObject().apply {
            put("model", config.modelName.trim())
            put("messages", messages)
            put("max_tokens", MEAL_PARSE_MAX_TOKENS)
            put("stream", false)
            put("response_format", JSONObject().put("type", "json_object"))
        }

        val reqBuilder = Request.Builder()
            .url(buildOpenAiChatUrl(config.endpointUrl))
            .header("User-Agent", USER_AGENT)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        if (config.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${config.apiKey}")
        }

        val rawResponse = executeForString(reqBuilder.build(), lang)
        return extractOpenAiResponseText(rawResponse)
    }

    private suspend fun streamOpenAiChat(
        config: ByokAiConfig,
        systemPrompt: String,
        history: List<CoachChatMessage>,
        userMessage: String,
        lang: AppLanguage,
        onDelta: (String) -> Unit
    ) {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        history.forEach { msg ->
            messages.put(
                JSONObject()
                    .put("role", if (msg.isUser) "user" else "assistant")
                    .put("content", msg.text)
            )
        }
        messages.put(JSONObject().put("role", "user").put("content", userMessage))

        val payload = JSONObject().apply {
            put("model", config.modelName.trim())
            put("messages", messages)
            put("max_tokens", COACH_CHAT_MAX_TOKENS)
            put("stream", true)
        }

        val reqBuilder = Request.Builder()
            .url(buildOpenAiChatUrl(config.endpointUrl))
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        if (config.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${config.apiKey}")
        }

        executeStreamingSse(reqBuilder.build(), lang) { dataJson ->
            val chunk = extractOpenAiDeltaOrMessageText(dataJson)
            if (chunk.isNotEmpty()) onDelta(chunk)
        }
    }

    private suspend fun executeForString(request: Request, lang: AppLanguage): String {
        val response = awaitCall(httpClient.newCall(request))
        response.use { res ->
            val bodyStr = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw mapHttpError(res.code, bodyStr, lang)
            }
            return bodyStr
        }
    }

    private suspend fun executeStreamingSse(
        request: Request,
        lang: AppLanguage,
        onDataJson: (String) -> Unit
    ) {
        val response = awaitCall(httpClient.newCall(request))
        response.use { res ->
            if (!res.isSuccessful) {
                val errBody = res.body?.string().orEmpty()
                throw mapHttpError(res.code, errBody, lang)
            }
            val body = res.body ?: return
            val contentType = res.header("Content-Type").orEmpty().lowercase()
            if (contentType.contains("application/json") && !contentType.contains("event-stream")) {
                val whole = body.string()
                if (whole.isNotBlank()) onDataJson(whole)
                return
            }

            val reader = body.charStream().buffered()
            val nonSseFallback = StringBuilder()
            var sawSseLine = false

            while (true) {
                currentCoroutineContext().ensureActive()
                val line = reader.readLine() ?: break
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith(":")) continue
                if (trimmed.startsWith("data:")) {
                    sawSseLine = true
                    val data = trimmed.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    if (data.startsWith("{")) {
                        onDataJson(data)
                    }
                } else if (!sawSseLine) {
                    nonSseFallback.append(trimmed)
                }
            }

            if (!sawSseLine && nonSseFallback.isNotBlank()) {
                onDataJson(nonSseFallback.toString())
            }
        }
    }

    private suspend fun awaitCall(call: Call): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { runCatching { call.cancel() } }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isCancelled) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isCancelled) {
                    response.close()
                } else {
                    cont.resume(response)
                }
            }
        })
    }

    private fun mapHttpError(code: Int, rawBody: String, lang: AppLanguage): IOException {
        val isEn = lang == AppLanguage.EN
        val detail = extractProviderErrorMessage(rawBody)
        return when (code) {
            429 -> AiQuotaExceededException(
                if (isEn) "AI provider rate limit or quota reached (HTTP 429)."
                else "Limite ou quota du fournisseur IA atteint (HTTP 429)."
            )
            401, 403 -> AiRemoteHttpException(
                code,
                if (isEn) "Authentication failed (HTTP $code). Check your personal API key."
                else "Authentification refusée (HTTP $code). Vérifiez votre clé API personnelle."
            )
            404 -> AiRemoteHttpException(
                code,
                if (isEn) "Endpoint or model not found (HTTP 404). Check URL and model name."
                else "Endpoint ou modèle introuvable (HTTP 404). Vérifiez l'URL et le nom du modèle."
            )
            else -> {
                val suffix = detail?.let { " ($it)" }.orEmpty()
                AiRemoteHttpException(
                    code,
                    if (isEn) "AI provider error HTTP $code$suffix."
                    else "Erreur du fournisseur IA HTTP $code$suffix."
                )
            }
        }
    }

    companion object {
        private const val USER_AGENT = "SteadyPaceCoach-FOSS/1.0 (Android)"
        private const val MEAL_PARSE_MAX_TOKENS = 900
        private const val COACH_CHAT_MAX_TOKENS = 450
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        internal fun buildGeminiUrl(baseEndpoint: String, modelName: String, stream: Boolean): String {
            val cleanBase = baseEndpoint.trim().trimEnd('/')
            val cleanModel = modelName.trim().removePrefix("models/")
            return if (stream) {
                "$cleanBase/models/$cleanModel:streamGenerateContent?alt=sse"
            } else {
                "$cleanBase/models/$cleanModel:generateContent"
            }
        }

        internal fun buildOpenAiChatUrl(baseEndpoint: String): String {
            val cleanBase = baseEndpoint.trim().trimEnd('/')
            return if (cleanBase.endsWith("/chat/completions")) {
                cleanBase
            } else {
                "$cleanBase/chat/completions"
            }
        }

        internal fun extractGeminiResponseText(rawJson: String): String = runCatching {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return ""
            val first = candidates.optJSONObject(0) ?: return ""
            val content = first.optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            buildString {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val text = part.optString("text", "")
                    if (text.isNotEmpty()) append(text)
                }
            }
        }.getOrDefault("")

        internal fun extractOpenAiResponseText(rawJson: String): String = runCatching {
            val root = JSONObject(rawJson)
            val choices = root.optJSONArray("choices") ?: return ""
            val first = choices.optJSONObject(0) ?: return ""
            val message = first.optJSONObject("message") ?: return ""
            message.optString("content", "")
        }.getOrDefault("")

        internal fun extractOpenAiDeltaOrMessageText(rawJson: String): String = runCatching {
            val root = JSONObject(rawJson)
            val choices = root.optJSONArray("choices") ?: return ""
            val first = choices.optJSONObject(0) ?: return ""
            val delta = first.optJSONObject("delta")
            if (delta != null && delta.has("content") && !delta.isNull("content")) {
                return delta.optString("content", "")
            }
            val message = first.optJSONObject("message")
            message?.optString("content", "") ?: ""
        }.getOrDefault("")

        private fun extractProviderErrorMessage(rawBody: String): String? = runCatching {
            if (rawBody.isBlank()) return null
            val obj = JSONObject(rawBody)
            val errObj = obj.optJSONObject("error")
            val msg = errObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
            msg?.take(120)
        }.getOrNull()

        private fun encodeBitmapToJpegBase64(bitmap: Bitmap): String {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }
    }
}
