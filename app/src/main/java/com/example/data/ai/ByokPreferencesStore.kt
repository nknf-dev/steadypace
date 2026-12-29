package com.example.data.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.BuildConfig
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val BYOK_PREFS_NAME = "steadypace_byok_ai_prefs"
private const val KEY_ENABLED = "byok_enabled"
private const val KEY_PROVIDER = "byok_provider"
private const val KEY_ENDPOINT = "byok_endpoint_url"
private const val KEY_MODEL = "byok_model_name"
private const val KEY_API_KEY = "byok_api_key"
private const val KEY_CLOUD_CONSENT_ACCEPTED = "byok_cloud_consent_accepted"

internal const val BYOK_ENC_PREFIX = "enc:v1:"
private const val GCM_IV_LENGTH_BYTES = 12
private const val GCM_TAG_LENGTH_BITS = 128

/**
 * Abstraction for encrypting/decrypting the user's BYOK API key at rest so unit tests can
 * exercise real AES-256-GCM round-trips and keystore invalidation fallbacks deterministically.
 */
interface ByokKeyCipher {
    fun encrypt(plaintext: String): String?
    fun decrypt(encoded: String): String?
}

internal object AesGcmCodec {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun encrypt(secretKey: SecretKey, plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        require(iv.size == GCM_IV_LENGTH_BYTES) { "Unexpected GCM IV length: ${iv.size}" }
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return BYOK_ENC_PREFIX + Base64.getEncoder().encodeToString(combined)
    }

    fun decrypt(secretKey: SecretKey, encoded: String): String? {
        if (!encoded.startsWith(BYOK_ENC_PREFIX)) return null
        return runCatching {
            val payload = Base64.getDecoder().decode(encoded.removePrefix(BYOK_ENC_PREFIX))
            if (payload.size <= GCM_IV_LENGTH_BYTES) return null
            val iv = payload.copyOfRange(0, GCM_IV_LENGTH_BYTES)
            val ciphertext = payload.copyOfRange(GCM_IV_LENGTH_BYTES, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()
    }
}

/**
 * Hardware/OS-backed AES-256-GCM cipher using AndroidKeyStore (no third-party crypto SDK).
 */
class AndroidKeyStoreByokCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : ByokKeyCipher {

    override fun encrypt(plaintext: String): String? = runCatching {
        val key = getOrCreateSecretKey() ?: return null
        AesGcmCodec.encrypt(key, plaintext)
    }.getOrNull()

    override fun decrypt(encoded: String): String? = runCatching {
        val key = getExistingSecretKey() ?: return null
        AesGcmCodec.decrypt(key, encoded)
    }.getOrNull()

    private fun getExistingSecretKey(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val entry = ks.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry ?: return null
        return entry.secretKey
    }

    private fun getOrCreateSecretKey(): SecretKey? {
        getExistingSecretKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "steadypace_byok_aes_gcm_v1"
    }
}

/**
 * Strict URL validator for user-configured BYOK endpoints:
 * - Only `https://` is accepted for remote hosts.
 * - `http://` is strictly restricted to release loopback hosts (`localhost`, `127.0.0.1`)
 *   matching `res/xml/network_security_config.xml` (`10.0.2.2` is gated behind `BuildConfig.DEBUG`).
 */
object ByokEndpointValidator {
    private val RELEASE_LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1")
    private val DEBUG_LOOPBACK_HOSTS = RELEASE_LOOPBACK_HOSTS + setOf("10.0.2.2")

    internal fun allowedLoopbackHosts(isDebug: Boolean = BuildConfig.DEBUG): Set<String> =
        if (isDebug) DEBUG_LOOPBACK_HOSTS else RELEASE_LOOPBACK_HOSTS

    fun validate(rawUrl: String, isDebug: Boolean = BuildConfig.DEBUG): ByokEndpointValidation {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) {
            return ByokEndpointValidation.Invalid(R.string.byok_val_empty)
        }
        val parsed = trimmed.toHttpUrlOrNull()
            ?: return ByokEndpointValidation.Invalid(R.string.byok_val_invalid_format)

        val hostLower = parsed.host.lowercase()
        val isLoopback = hostLower in allowedLoopbackHosts(isDebug)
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
 * - Encrypts `byok_api_key` at rest via AndroidKeyStore AES-256-GCM (never persists plaintext).
 * - Automatically migrates legacy plaintext keys to encrypted format or wipes safely on failure.
 * - Never exported in JSON/CSV backups (`LocalExportManager` reads Room only).
 * - Cleared when the user wipes all local data.
 */
class ByokPreferencesStore(
    context: Context,
    private val keyCipher: ByokKeyCipher = AndroidKeyStoreByokCipher()
) {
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
        val decryptedKey = loadAndMigrateApiKey()
        return ByokAiConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            provider = provider,
            endpointUrl = prefs.getString(KEY_ENDPOINT, provider.defaultEndpointUrl) ?: provider.defaultEndpointUrl,
            modelName = prefs.getString(KEY_MODEL, provider.defaultModel) ?: provider.defaultModel,
            apiKey = decryptedKey,
            cloudConsentAccepted = prefs.getBoolean(KEY_CLOUD_CONSENT_ACCEPTED, false)
        )
    }

    private fun loadAndMigrateApiKey(): String {
        val stored = prefs.getString(KEY_API_KEY, null)?.trim().orEmpty()
        if (stored.isEmpty()) return ""

        if (stored.startsWith(BYOK_ENC_PREFIX)) {
            val decrypted = keyCipher.decrypt(stored)
            if (decrypted != null) return decrypted
            // Keystore invalidated or tampered ciphertext: wipe corrupted secret cleanly
            prefs.edit().remove(KEY_API_KEY).apply()
            return ""
        }

        // Legacy plaintext entry detected: migrate to AES-GCM ciphertext or wipe if keystore unavailable
        val migrated = keyCipher.encrypt(stored)
        return if (migrated != null) {
            prefs.edit().putString(KEY_API_KEY, migrated).apply()
            stored
        } else {
            prefs.edit().remove(KEY_API_KEY).apply()
            ""
        }
    }

    private fun save(cfg: ByokAiConfig) {
        val editor = prefs.edit()
            .putBoolean(KEY_ENABLED, cfg.enabled)
            .putString(KEY_PROVIDER, cfg.provider.id)
            .putString(KEY_ENDPOINT, cfg.endpointUrl)
            .putString(KEY_MODEL, cfg.modelName)
            .putBoolean(KEY_CLOUD_CONSENT_ACCEPTED, cfg.cloudConsentAccepted)

        if (cfg.apiKey.isBlank()) {
            editor.remove(KEY_API_KEY)
        } else {
            val encrypted = keyCipher.encrypt(cfg.apiKey)
            if (encrypted != null) {
                editor.putString(KEY_API_KEY, encrypted)
            } else {
                // Fail closed on disk: never persist plaintext API keys if keystore encryption fails
                editor.remove(KEY_API_KEY)
            }
        }
        editor.apply()
    }
}
