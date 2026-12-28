package com.example.data.ai

import android.content.Context
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val BYOK_PREFS_NAME = "steadypace_byok_ai_prefs"
private const val KEY_ENABLED = "byok_enabled"
private const val KEY_PROVIDER = "byok_provider"
private const val KEY_ENDPOINT = "byok_endpoint_url"
private const val KEY_MODEL = "byok_model_name"
private const val KEY_API_KEY = "byok_api_key"

/**
 * Strict URL validator for user-configured BYOK endpoints:
 * - Only `https://` is accepted for remote hosts.
 * - `http://` is strictly restricted to local loopback hosts (`localhost`, `127.0.0.1`, `::1`, `10.0.2.2`)
 *   to support local Ollama instances without opening global cleartext traffic.
 */
object ByokEndpointValidator {
    private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1", "::1", "10.0.2.2")

    fun validate(rawUrl: String): ByokEndpointValidation {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) {
            return ByokEndpointValidation.Invalid(R.string.byok_val_empty)
        }
        val parsed = trimmed.toHttpUrlOrNull()
            ?: return ByokEndpointValidation.Invalid(R.string.byok_val_invalid_format)

        val hostLower = parsed.host.lowercase()
        val isLoopback = hostLower in LOOPBACK_HOSTS
        val scheme = parsed.scheme.lowercase()

        if (scheme == "http" && !isLoopback) {
            return ByokEndpointValidation.Invalid(R.string.byok_val_https_required)
        }
        if (scheme != "https" && scheme != "http") {
            return ByokEndpointValidation.Invalid(R.string.byok_val_scheme_unsupported)
        }
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            return ByokEndpointValidation.Invalid(R.string.byok_val_no_credentials)
        }
        return ByokEndpointValidation.Valid(
            normalizedBaseUrl = trimmed,
            isLoopback = isLoopback
        )
    }
}

/**
 * Local-only SharedPreferences store for optional BYOK AI configuration.
 * - Disabled by default with empty API key.
 * - Never exported in JSON/CSV backups (`LocalExportManager` reads Room only).
 * - Cleared when the user wipes all local data.
 */
class ByokPreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(BYOK_PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(load())
    val config: StateFlow<ByokAiConfig> = _config.asStateFlow()

    fun current(): ByokAiConfig = _config.value

    fun update(transform: (ByokAiConfig) -> ByokAiConfig): ByokAiConfig {
        val next = transform(_config.value).let { raw ->
            raw.copy(
                endpointUrl = raw.endpointUrl.trim().take(240),
                modelName = raw.modelName.trim().take(120),
                apiKey = raw.apiKey.trim().take(512)
            )
        }
        save(next)
        _config.value = next
        return next
    }

    fun selectProvider(provider: ByokProvider): ByokAiConfig = update { current ->
        current.copy(
            provider = provider,
            endpointUrl = provider.defaultEndpointUrl,
            modelName = provider.defaultModel
        )
    }

    fun clearApiKey(): ByokAiConfig = update { it.copy(apiKey = "") }

    fun clearAll() {
        prefs.edit().clear().apply()
        _config.value = ByokAiConfig()
    }

    private fun load(): ByokAiConfig {
        val provider = ByokProvider.fromId(prefs.getString(KEY_PROVIDER, null))
        return ByokAiConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            provider = provider,
            endpointUrl = prefs.getString(KEY_ENDPOINT, provider.defaultEndpointUrl) ?: provider.defaultEndpointUrl,
            modelName = prefs.getString(KEY_MODEL, provider.defaultModel) ?: provider.defaultModel,
            apiKey = prefs.getString(KEY_API_KEY, "") ?: ""
        )
    }

    private fun save(cfg: ByokAiConfig) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, cfg.enabled)
            .putString(KEY_PROVIDER, cfg.provider.id)
            .putString(KEY_ENDPOINT, cfg.endpointUrl)
            .putString(KEY_MODEL, cfg.modelName)
            .putString(KEY_API_KEY, cfg.apiKey)
            .apply()
    }
}
