package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AesGcmCodec
import com.example.data.ai.BYOK_ENC_PREFIX
import com.example.data.ai.ByokEndpointValidation
import com.example.data.ai.ByokEndpointValidator
import com.example.data.ai.ByokHttpAiClient
import com.example.data.ai.ByokKeyCipher
import com.example.data.ai.ByokPreferencesStore
import com.example.data.local.LocalExportManager
import com.example.data.remote.OpenFoodFactsService
import com.example.notifications.NotificationDestination
import com.example.notifications.NotificationType
import com.example.notifications.SteadyPaceNotificationManager
import com.example.ui.EquilibreViewModel
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityHardeningTest {

    private fun generateAes256Key(): SecretKey {
        val gen = KeyGenerator.getInstance("AES")
        gen.init(256)
        return gen.generateKey()
    }

    private fun softwareAesGcmCipher(key: SecretKey): ByokKeyCipher = object : ByokKeyCipher {
        override fun encrypt(plaintext: String): String? = runCatching {
            AesGcmCodec.encrypt(key, plaintext)
        }.getOrNull()

        override fun decrypt(encoded: String): String? = AesGcmCodec.decrypt(key, encoded)
    }

    private val failingCipher: ByokKeyCipher = object : ByokKeyCipher {
        override fun encrypt(plaintext: String): String? = null
        override fun decrypt(encoded: String): String? = null
    }

    @Test
    fun byokPreferencesStore_encryptsApiKeyAtRestWithAes256Gcm_andRoundTrips() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val rawPrefs = context.getSharedPreferences("steadypace_byok_ai_prefs", Context.MODE_PRIVATE)
        rawPrefs.edit().clear().commit()

        val key = generateAes256Key()
        val cipher = softwareAesGcmCipher(key)
        val secret = "sk-test-super-secret-key-987654"

        val store1 = ByokPreferencesStore(context, keyCipher = cipher)
        store1.update { it.copy(enabled = true, apiKey = secret, cloudConsentAccepted = true) }

        val persistedRaw = rawPrefs.getString("byok_api_key", null)
        assertNotNull("Encrypted key must be persisted", persistedRaw)
        assertTrue("Persisted value must carry versioned enc prefix", persistedRaw!!.startsWith(BYOK_ENC_PREFIX))
        assertFalse("Plaintext API key must never appear in SharedPreferences", persistedRaw.contains(secret))

        // Re-open store from disk with same key
        val store2 = ByokPreferencesStore(context, keyCipher = cipher)
        assertEquals(secret, store2.current().apiKey)
        assertTrue(store2.current().cloudConsentAccepted)
    }

    @Test
    fun byokPreferencesStore_migratesLegacyPlaintextKey_toEncryptedFormat() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val rawPrefs = context.getSharedPreferences("steadypace_byok_ai_prefs", Context.MODE_PRIVATE)
        val legacyPlain = "AIzaLegacyPlaintextKey12345"
        rawPrefs.edit().clear().putString("byok_api_key", legacyPlain).commit()

        val cipher = softwareAesGcmCipher(generateAes256Key())
        val store = ByokPreferencesStore(context, keyCipher = cipher)

        assertEquals(legacyPlain, store.current().apiKey)
        val migratedRaw = rawPrefs.getString("byok_api_key", null)
        assertNotNull(migratedRaw)
        assertTrue("Legacy key must be migrated to encrypted format", migratedRaw!!.startsWith(BYOK_ENC_PREFIX))
        assertNotEquals(legacyPlain, migratedRaw)
    }

    @Test
    fun byokPreferencesStore_wipesCorruptedOrInvalidatedKeyGracefully() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val rawPrefs = context.getSharedPreferences("steadypace_byok_ai_prefs", Context.MODE_PRIVATE)
        rawPrefs.edit().clear().commit()

        val originalCipher = softwareAesGcmCipher(generateAes256Key())
        val rotatedCipher = softwareAesGcmCipher(generateAes256Key())

        ByokPreferencesStore(context, keyCipher = originalCipher).update {
            it.copy(apiKey = "sk-key-before-invalidation")
        }

        // Simulate keystore invalidation / different key
        val reloaded = ByokPreferencesStore(context, keyCipher = rotatedCipher)
        assertEquals("", reloaded.current().apiKey)
        assertNull("Unreadable ciphertext must be wiped from prefs", rawPrefs.getString("byok_api_key", null))

        // Simulate tampered base64 ciphertext
        rawPrefs.edit().putString("byok_api_key", "${BYOK_ENC_PREFIX}not-valid-base64!!!").commit()
        val afterTamper = ByokPreferencesStore(context, keyCipher = rotatedCipher)
        assertEquals("", afterTamper.current().apiKey)
        assertNull(rawPrefs.getString("byok_api_key", null))
    }

    @Test
    fun byokPreferencesStore_failsClosedOnDisk_whenEncryptionFails() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val rawPrefs = context.getSharedPreferences("steadypace_byok_ai_prefs", Context.MODE_PRIVATE)
        rawPrefs.edit().clear().commit()

        val store = ByokPreferencesStore(context, keyCipher = failingCipher)
        store.update { it.copy(apiKey = "sk-must-not-be-written-plaintext") }

        assertNull(
            "Plaintext API key must never be persisted if encryption fails",
            rawPrefs.getString("byok_api_key", null)
        )
    }

    @Test
    fun byokHttpClient_disablesRedirects_andValidatesGeminiModelAndEndpoints() {
        val client = ByokHttpAiClient.defaultOkHttpClient()
        assertFalse("HTTP redirects must be disabled", client.followRedirects)
        assertFalse("HTTPS redirects must be disabled", client.followSslRedirects)

        // Release loopback alignment with network_security_config.xml
        assertTrue(ByokEndpointValidator.validate("http://127.0.0.1:11434/v1", isDebug = false) is ByokEndpointValidation.Valid)
        assertTrue(ByokEndpointValidator.validate("http://localhost:11434/v1", isDebug = false) is ByokEndpointValidation.Valid)
        assertTrue(ByokEndpointValidator.validate("http://10.0.2.2:11434/v1", isDebug = false) is ByokEndpointValidation.Invalid)
        assertTrue(ByokEndpointValidator.validate("http://[::1]:11434/v1", isDebug = false) is ByokEndpointValidation.Invalid)
        assertTrue(ByokEndpointValidator.validate("http://10.0.2.2:11434/v1", isDebug = true) is ByokEndpointValidation.Valid)

        // Valid Gemini model URLs
        val validUrl = ByokHttpAiClient.buildGeminiUrl(
            "https://generativelanguage.googleapis.com/v1beta",
            "gemini-2.5-flash",
            stream = true
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:streamGenerateContent?alt=sse",
            validUrl
        )
        val prefixedUrl = ByokHttpAiClient.buildGeminiUrl(
            "https://generativelanguage.googleapis.com/v1beta",
            "models/gemini-2.5-flash",
            stream = false
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent",
            prefixedUrl
        )

        // Injection / path-traversal model names must be rejected
        val maliciousModels = listOf(
            "../admin",
            "gemini-2.5-flash?key=stolen",
            "gemini-2.5-flash#fragment",
            "gemini 2.5 flash",
            "models//evil",
            ""
        )
        for (bad in maliciousModels) {
            assertFalse("Model '$bad' must be rejected", ByokHttpAiClient.isValidModelName(bad))
            try {
                ByokHttpAiClient.buildGeminiUrl("https://generativelanguage.googleapis.com/v1beta", bad, stream = false)
                fail("Expected IllegalArgumentException for malicious model '$bad'")
            } catch (_: IllegalArgumentException) {
                // expected
            }
        }
    }

    @Test
    fun boundedMemoryReads_abortEarlyOnOversizedPayloads() {
        // 1. LocalExportManager.readUtf8Bounded
        val validJson = """{"profile":{"displayName":"Test"}}"""
        assertEquals(
            validJson,
            LocalExportManager.readUtf8Bounded(ByteArrayInputStream(validJson.toByteArray()), maxBytes = 1024)
        )

        var bytesPulled = 0
        val infiniteStream = object : InputStream() {
            override fun read(): Int {
                bytesPulled += 1
                return 'a'.code
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val chunk = len.coerceAtMost(4096)
                b.fill('a'.code.toByte(), off, off + chunk)
                bytesPulled += chunk
                return chunk
            }
        }
        try {
            LocalExportManager.readUtf8Bounded(infiniteStream, maxBytes = 10_000)
            fail("Expected IllegalArgumentException for oversized backup stream")
        } catch (_: IllegalArgumentException) {
            assertTrue("Stream reader must abort early without unbounded reads (pulled=$bytesPulled)", bytesPulled <= 20_000)
        }

        // 2. OpenFoodFactsService.readStreamBounded
        val okBytes = """{"status":1}""".toByteArray()
        assertEquals(
            """{"status":1}""",
            OpenFoodFactsService.readStreamBounded(ByteArrayInputStream(okBytes), maxBytes = 128)
        )
        try {
            OpenFoodFactsService.readStreamBounded(ByteArrayInputStream(ByteArray(256) { 'x'.code.toByte() }), maxBytes = 128)
            fail("Expected IOException when OFF payload exceeds cap")
        } catch (_: IOException) {
            // expected
        }

        // 3. ByokHttpAiClient.readBoundedBody
        val smallBody = """{"ok":true}""".toResponseBody("application/json".toMediaType())
        assertEquals("""{"ok":true}""", ByokHttpAiClient.readBoundedBody(smallBody, maxBytes = 128))
        val largeBody = ByteArray(256) { 'y'.code.toByte() }.toResponseBody("application/json".toMediaType())
        try {
            ByokHttpAiClient.readBoundedBody(largeBody, maxBytes = 128)
            fail("Expected IOException when AI body exceeds cap")
        } catch (_: IOException) {
            // expected
        }
    }

    @Test
    fun notificationIntents_blockSpoofedExtras_acceptTrustedInternalIntents_andSanitizeSharedText() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        SteadyPaceNotificationManager.clearInternalToken(context)

        // Package-qualified quick action
        assertTrue(
            SteadyPaceNotificationManager.ACTION_QUICK_ADD_WATER.startsWith(BuildConfig.APPLICATION_ID)
        )

        // Spoofed external ACTION_VIEW carrying internal notification extras (without valid internal token)
        val spoofedView = Intent(Intent.ACTION_VIEW, Uri.parse("steadypace://coach")).apply {
            putExtra(SteadyPaceNotificationManager.EXTRA_NOTIFICATION_DESTINATION, NotificationDestination.SETTINGS_EXPORT.name)
            putExtra(SteadyPaceNotificationManager.EXTRA_NOTIFICATION_TYPE, NotificationType.WEEKLY_COACH_REVIEW.name)
        }
        val parsedSpoofed = MainActivity.parseNotificationDeepLink(spoofedView, context)
        assertNotNull(parsedSpoofed)
        assertEquals(
            "Untrusted ACTION_VIEW must resolve URI only and ignore spoofed destination extra",
            NotificationDestination.COACH,
            parsedSpoofed!!.first
        )
        assertNull("Untrusted ACTION_VIEW must drop spoofed notification telemetry type", parsedSpoofed.second)

        // Spoofed internal action with wrong token must be completely ignored
        val spoofedInternal = Intent(SteadyPaceNotificationManager.ACTION_INTERNAL_NOTIFICATION_OPEN).apply {
            putExtra(SteadyPaceNotificationManager.EXTRA_INTERNAL_TOKEN, "forged-token")
            putExtra(SteadyPaceNotificationManager.EXTRA_NOTIFICATION_DESTINATION, NotificationDestination.MEALS_QUICK_ADD.name)
            putExtra(SteadyPaceNotificationManager.EXTRA_NOTIFICATION_TYPE, NotificationType.HYDRATION_PAUSE.name)
        }
        assertNull(MainActivity.parseNotificationDeepLink(spoofedInternal, context))

        // Trusted intent created by SteadyPaceNotificationManager must succeed with exact destination + type
        val trusted = SteadyPaceNotificationManager.buildDeepLinkIntent(
            context = context,
            destination = NotificationDestination.GOALS_PROFILE,
            type = NotificationType.WEEKLY_COACH_REVIEW
        )
        val parsedTrusted = MainActivity.parseNotificationDeepLink(trusted, context)
        assertEquals(NotificationDestination.GOALS_PROFILE to NotificationType.WEEKLY_COACH_REVIEW, parsedTrusted)

        // Shared ACTION_SEND text sanitization & 2,000-char cap
        val longWithControls = "Pasta\u0000\u0007\u001B bowl\n" + "x".repeat(3000)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, longWithControls)
        }
        val sanitized = MainActivity.parseSharedRecipeOrMealText(shareIntent)
        assertNotNull(sanitized)
        assertEquals(2000, sanitized!!.length)
        assertFalse(sanitized.contains('\u0000'))
        assertFalse(sanitized.contains('\u0007'))
        assertFalse(sanitized.contains('\u001B'))
        assertTrue(sanitized.startsWith("Pasta bowl\n"))
    }

    @Test
    fun purgeAllSensitiveLocalCaches_deletesExportsMealPhotosCoilCacheAndCiqualMeta() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val exportsFile = File(File(context.cacheDir, "exports").apply { mkdirs() }, "backup.json").apply {
            writeText("{}")
        }
        val mealPhoto = File(File(context.cacheDir, "meal_photos").apply { mkdirs() }, "lunch.jpg").apply {
            writeBytes(byteArrayOf(1, 2, 3))
        }
        val coilCacheFile = File(File(context.cacheDir, "image_cache").apply { mkdirs() }, "thumb.bin").apply {
            writeBytes(byteArrayOf(4, 5, 6))
        }
        val ciqualPrefs = context.getSharedPreferences("steadypace_ciqual_catalog_meta", Context.MODE_PRIVATE)
        ciqualPrefs.edit().putInt("seed_version", 3).commit()

        assertTrue(exportsFile.exists())
        assertTrue(mealPhoto.exists())
        assertTrue(coilCacheFile.exists())
        assertEquals(3, ciqualPrefs.getInt("seed_version", 0))

        EquilibreViewModel.purgeAllSensitiveLocalCaches(context)

        assertFalse("Export cache file must be deleted", exportsFile.exists())
        assertFalse("Meal photos cache must be recursively deleted", mealPhoto.exists())
        assertFalse("Coil disk cache directory must be deleted", coilCacheFile.exists())
        assertEquals("CIQUAL metadata prefs must be cleared", 0, ciqualPrefs.getInt("seed_version", 0))
    }
}
