package com.example.notifications

import android.net.Uri
import com.example.domain.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationEngineTest {

    @Test
    fun allNotificationCopyRespectsCharacterLimitsInAllSupportedLanguages() {
        val languages = AppLanguage.entries
        for (lang in languages) {
            val messages = listOfNotNull(
                NotificationCopy.safetyAlertCopy(lang, neutralMode = false),
                NotificationCopy.safetyAlertCopy(lang, neutralMode = true),
                NotificationCopy.healthConnectPausedCopy(lang, "Samsung Health"),
                NotificationCopy.offlineDraftsReadyCopy(lang, 1),
                NotificationCopy.offlineDraftsReadyCopy(lang, 4),
                NotificationCopy.ifThenReminderCopy(
                    lang,
                    "SI j'ai faim vers 16h, ALORS je prends un yaourt riche en protéines et un fruit entier très rassasiant."
                ),
                NotificationCopy.dailyCheckInCopy(lang),
                NotificationCopy.adaptiveTrendCopy(lang, 14, +120, neutralMode = false),
                NotificationCopy.adaptiveTrendCopy(lang, 14, -150, neutralMode = false),
                NotificationCopy.hydrationCopy(lang, 1250, neutralMode = false),
                NotificationCopy.hydrationCopy(lang, 1250, neutralMode = true),
                NotificationCopy.weeklyReviewCopy(lang, 5),
                NotificationCopy.localBackupCopy(lang, 45)
            )
            messages.forEach { msg ->
                assertTrue(
                    "Title exceeds 35 chars (${msg.title.length}): ${msg.title}",
                    msg.title.length <= NotificationCopy.MAX_TITLE_CHARS
                )
                assertTrue(
                    "Body exceeds 90 chars (${msg.body.length}): ${msg.body}",
                    msg.body.length <= NotificationCopy.MAX_BODY_CHARS
                )
                assertTrue("Title must not be blank", msg.title.isNotBlank())
                assertTrue("Body must not be blank", msg.body.isNotBlank())
            }
        }
    }

    @Test
    fun tcaNeutralWellnessModeBlocksAdaptiveTrendAndStripsNumbersFromHydration() {
        for (lang in AppLanguage.entries) {
            assertNull(NotificationCopy.adaptiveTrendCopy(lang, 14, -120, neutralMode = true))
            val hydrationNeutral = NotificationCopy.hydrationCopy(lang, 1500, neutralMode = true)
            assertFalse(hydrationNeutral.body.contains("1500"))
            assertFalse(hydrationNeutral.body.contains("1 500"))
            assertFalse(hydrationNeutral.body.contains("1.500"))
            assertFalse(hydrationNeutral.body.contains("1,500"))
            assertFalse(hydrationNeutral.body.contains("ml"))
        }
    }

    @Test
    fun quietHoursCrossingMidnightAreEnforced() {
        assertFalse(NotificationPreferencesStore.isWithinQuietHours(20, 21, 8))
        assertTrue(NotificationPreferencesStore.isWithinQuietHours(21, 21, 8))
        assertTrue(NotificationPreferencesStore.isWithinQuietHours(0, 21, 8))
        assertTrue(NotificationPreferencesStore.isWithinQuietHours(7, 21, 8))
        assertFalse(NotificationPreferencesStore.isWithinQuietHours(8, 21, 8))
        assertFalse(NotificationPreferencesStore.isWithinQuietHours(15, 21, 8))
    }

    @Test
    fun antiSpamIntervalAnd60MinuteCoalescingWorkCorrectly() {
        val now = 1_000_000_000L
        val thirtyMinAgo = now - (30L * 60L * 1000L)
        val twoHoursAgo = now - (2L * 60L * 60L * 1000L)
        val oneDayMs = 24L * 60L * 60L * 1000L

        // Blocked by 60-minute coalescing window when another reminder just fired
        assertFalse(
            NotificationPreferencesStore.canSendNow(
                nowMs = now,
                lastSentForTypeMs = 0L,
                minIntervalForTypeMs = oneDayMs,
                lastAnyReminderMs = thirtyMinAgo,
                enforceCoalescing = true
            )
        )

        // Allowed once 60-minute window has elapsed
        assertTrue(
            NotificationPreferencesStore.canSendNow(
                nowMs = now,
                lastSentForTypeMs = 0L,
                minIntervalForTypeMs = oneDayMs,
                lastAnyReminderMs = twoHoursAgo,
                enforceCoalescing = true
            )
        )

        // Blocked by per-type 24h cap
        assertFalse(
            NotificationPreferencesStore.canSendNow(
                nowMs = now,
                lastSentForTypeMs = twoHoursAgo,
                minIntervalForTypeMs = oneDayMs,
                lastAnyReminderMs = twoHoursAgo,
                enforceCoalescing = true
            )
        )
    }

    @Test
    fun deepLinkUrisMapToExactDestinations() {
        NotificationDestination.entries.forEach { expected ->
            val parsed = NotificationDestination.fromUri(Uri.parse(expected.deepLinkUri))
            assertNotNull("Failed to parse ${expected.deepLinkUri}", parsed)
            assertEquals(expected, parsed)
        }
    }
}
