package com.example

import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.records.MealType as HcMealType
import androidx.room.Room
import com.example.data.ai.CoachDailyContext
import com.example.data.ai.LocalCoachFallbackEngine
import com.example.data.ai.LocalCoachFallbackReason
import com.example.data.ai.MAX_COACH_CONTEXT_JSON_CHARS
import com.example.data.health.HealthConnectDailyMetrics
import com.example.data.health.HealthConnectManager
import com.example.data.health.HealthConnectPreferencesStore
import com.example.data.health.HealthConnectSyncPayload
import com.example.data.health.HealthConnectWeightSample
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.permission.HealthPermission
import com.example.data.local.AppDatabase
import com.example.data.local.HealthRepository
import com.example.data.local.LocalExportManager
import com.example.data.local.RollingSevenDaySummary
import com.example.domain.AlertSeverity
import com.example.domain.AppLanguage
import com.example.domain.DailyLog
import com.example.domain.GoalType
import com.example.domain.MealEntry
import com.example.domain.MealType
import com.example.domain.SafetyAlert
import com.example.domain.ScientificEngine
import com.example.domain.UserProfile
import com.example.domain.WaistEntry
import com.example.domain.WeightEntry
import com.example.notifications.NotificationDestination
import com.example.widget.SteadyPaceSummaryWidgetProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Verification suite for LOTS 2, 3, 4, and 5:
 * - LOT 2: Extended Health Connect permissions, sleep/hydration payload sync, NutritionRecord mapping.
 * - LOT 3: Room SQL 7-day rolling averages, enriched CoachDailyContext JSON, 100% local TCA-safe fallback coach.
 * - LOT 4: App Shortcut deep links, ACTION_SEND recipe parser, and TCA-aware Home Screen widget model.
 * - LOT 5: SAF JSON export/parse and Room merge/replace backup round-trip preserving Ciqual catalog & ED history.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SteadyPaceLots2To5Test {

    private lateinit var db: AppDatabase
    private lateinit var repository: HealthRepository

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = HealthRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun lot2_healthConnectPermissionsAndPayloadApply_includesSleepHydrationAndMealTypeMapping() = runBlocking {
        assertTrue(HealthConnectManager.PERM_READ_SLEEP in HealthConnectManager.READ_PERMISSIONS)
        val unusedTotalKcalPerm = HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class)
        assertFalse(
            "Unused READ_TOTAL_CALORIES_BURNED must not be requested (Play Store least-privilege)",
            unusedTotalKcalPerm in HealthConnectManager.READ_PERMISSIONS
        )
        assertTrue(HealthConnectManager.PERM_READ_HYDRATION in HealthConnectManager.READ_PERMISSIONS)
        assertTrue(HealthConnectManager.PERM_WRITE_NUTRITION in HealthConnectManager.OPTIONAL_ADVANCED_PERMISSIONS)
        assertTrue(HealthConnectManager.PERM_READ_BACKGROUND in HealthConnectManager.OPTIONAL_ADVANCED_PERMISSIONS)
        assertTrue(HealthConnectManager.PERM_READ_HISTORY in HealthConnectManager.OPTIONAL_ADVANCED_PERMISSIONS)

        assertEquals(HcMealType.MEAL_TYPE_BREAKFAST, HealthConnectManager.mapToHealthConnectMealType(MealType.BREAKFAST))
        assertEquals(HcMealType.MEAL_TYPE_DINNER, HealthConnectManager.mapToHealthConnectMealType(MealType.DINNER))
        assertEquals(7.5, HealthConnectManager.roundSleepHours(445L), 0.01)

        val today = 20100L
        val payload = HealthConnectSyncPayload(
            todayEpochDay = today,
            todaySteps = 8450,
            todayActiveCaloriesKcal = 340,
            todayCardioMinutes = 35,
            todayStrengthDone = true,
            todaySleepHours = 7.5,
            todayHydrationMl = 1600,
            primaryStepOriginPackage = "com.sec.android.app.shealth",
            rawStepsRecordCount = 5,
            hasDataInWindow = true,
            hasHistoricalData = true,
            backfillDaysMetrics = listOf(
                HealthConnectDailyMetrics(
                    epochDay = today - 1,
                    steps = 6200,
                    activeCaloriesKcal = 250,
                    cardioMinutes = 20,
                    strengthDone = false,
                    sleepHours = 8.0,
                    hydrationMl = 1400
                )
            ),
            recentWeights = listOf(
                HealthConnectWeightSample(epochDay = today, weightKg = 71.2, timestampMs = 1_700_000_000_000L)
            )
        )

        val importedWeights = HealthConnectManager.applyPayloadToRepository(payload, repository)
        assertEquals(1, importedWeights)

        val todayLog = db.dailyLogDao().getLogByDay(today)
        assertNotNull(todayLog)
        assertEquals(8450, todayLog!!.steps)
        assertEquals(7.5, todayLog.sleepHours!!, 0.01)
        assertEquals(1600, todayLog.waterMl)

        val yesterdayLog = db.dailyLogDao().getLogByDay(today - 1)
        assertNotNull(yesterdayLog)
        assertEquals(8.0, yesterdayLog!!.sleepHours!!, 0.01)
        assertEquals(1400, yesterdayLog.waterMl)
    }

    @Test
    fun lot3_roomSevenDayRollingSummary_andCoachContextAndOfflineFallback_strictlyHonorTcaMode() = runBlocking {
        val refDay = 20200L
        // Current 7 days: 3 logs + 2 weights
        repository.updateDailyLog(refDay) { it.copy(steps = 8000, sleepHours = 8.0, waterMl = 1500) }
        repository.updateDailyLog(refDay - 2) { it.copy(steps = 6000, sleepHours = 7.0, waterMl = 1200) }
        repository.updateDailyLog(refDay - 5) { it.copy(steps = 10000, sleepHours = 7.5, waterMl = 1800) }
        repository.addWeight(WeightEntry(dateEpochDay = refDay, weightKg = 70.0))
        repository.addWeight(WeightEntry(dateEpochDay = refDay - 3, weightKg = 70.4))
        // Previous 7 days weight baseline
        repository.addWeight(WeightEntry(dateEpochDay = refDay - 9, weightKg = 71.0))

        val rolling = repository.getSevenDayRollingSummary(refDay)
        assertEquals(8000, rolling.avgSteps7d)
        assertEquals(7.5, rolling.avgSleepHours7d!!, 0.01)
        assertEquals(70.2, rolling.avgWeightKg7d!!, 0.01)
        assertEquals(-0.8, rolling.weightTrend7dKg!!, 0.01)

        val standardProfile = UserProfile(
            displayName = "Alex",
            currentWeightKg = 70.0,
            startWeightKg = 72.0,
            heightCm = 172.0,
            goalType = GoalType.GENTLE_LOSS,
            neutralWellnessMode = false,
            appLanguage = AppLanguage.FR
        )
        val adaptive = ScientificEngine.calculateAdaptiveTdee(standardProfile, emptyList(), emptyList())
        val standardCtx = CoachDailyContext.fromState(
            profile = standardProfile,
            adaptive = adaptive,
            todayLog = DailyLog(dateEpochDay = refDay, steps = 8000, sleepHours = 8.0, waterMl = 1500),
            todayMeals = emptyList(),
            smoothedWeights = emptyList(),
            plateauAnalysis = null,
            rolling7d = rolling
        )
        val standardJson = standardCtx.toCompactJson()
        assertTrue(standardJson.length <= MAX_COACH_CONTEXT_JSON_CHARS)
        assertTrue(standardJson.contains("\"rolling7d\""))
        assertTrue(standardJson.contains("\"avgSteps\":8000"))
        assertTrue(standardJson.contains("\"weightTrendKg\":-0.8"))

        // TCA neutral mode: rolling7d keeps steps/sleep but NEVER exposes weight or kcal
        val neutralCtx = standardCtx.copy(tcaNeutralMode = true)
        val neutralJson = neutralCtx.toCompactJson()
        assertTrue(neutralJson.contains("\"avgSteps\":8000"))
        assertTrue(neutralJson.contains("\"avgSleepH\":7.5"))
        assertFalse("TCA neutral JSON must never expose avgWeightKg", neutralJson.contains("avgWeightKg"))
        assertFalse("TCA neutral JSON must never expose weightTrendKg", neutralJson.contains("weightTrendKg"))
        assertFalse("TCA neutral JSON must never expose kcal", neutralJson.contains("\"kcal\""))

        // Offline / Firebase Spark quota fallback stays 100% deterministic and TCA-safe
        val localAlert = SafetyAlert(
            severity = AlertSeverity.INFO,
            title = "Mode bien-être actif",
            message = "Restez centré sur votre satiété et votre repos.",
            recommendation = "Poursuivez vos repères doux sans pesée."
        )
        val offlineNeutralReply = LocalCoachFallbackEngine.buildOfflineOrQuotaReply(
            dailyContext = neutralCtx,
            safetyAlerts = listOf(localAlert),
            userMessage = "Idée de dîner simple ?",
            reason = LocalCoachFallbackReason.QUOTA_EXCEEDED
        )
        assertTrue(offlineNeutralReply.cleanText.contains("quota IA", ignoreCase = true))
        assertTrue(offlineNeutralReply.cleanText.contains("8000 pas/j"))
        assertFalse("Offline TCA reply must never leak kcal", offlineNeutralReply.cleanText.contains("kcal", ignoreCase = true))
        assertFalse("Offline TCA reply must never leak kg", offlineNeutralReply.cleanText.contains("kg", ignoreCase = true))
        assertNotNull("Meal question should propose a calm local draft", offlineNeutralReply.suggestedMealDraft)
    }

    @Test
    fun lot4_shortcutsDeepLinks_shareIntentParser_andTcaSafeHomeWidgetModel() {
        // App Shortcuts & Widget deep links
        assertEquals(NotificationDestination.MEALS_SCAN, NotificationDestination.fromUri(Uri.parse("steadypace://meals/scan")))
        assertEquals(NotificationDestination.MEALS_QUICK_ADD, NotificationDestination.fromUri(Uri.parse("steadypace://meals/quick-add")))
        assertEquals(NotificationDestination.COACH, NotificationDestination.fromUri(Uri.parse("steadypace://coach")))

        // Native ACTION_SEND recipe sharing
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Bowl saumon avocat")
            putExtra(Intent.EXTRA_TEXT, "https://exemple.fr/recette-saumon-riz")
        }
        val parsed = MainActivity.parseSharedRecipeOrMealText(shareIntent)
        assertNotNull(parsed)
        assertTrue(parsed!!.contains("Bowl saumon avocat"))
        assertTrue(parsed.contains("https://exemple.fr/recette-saumon-riz"))

        val imageIntent = Intent(Intent.ACTION_SEND).apply { type = "image/jpeg" }
        assertNull(MainActivity.parseSharedRecipeOrMealText(imageIntent))

        // Widget display model honors TCA neutral mode
        val summary = RollingSevenDaySummary(
            avgSteps7d = 7600,
            avgSleepHours7d = 7.5,
            avgWeightKg7d = 68.4,
            weightTrend7dKg = -0.3
        )
        val standardWidget = SteadyPaceSummaryWidgetProvider.buildDisplayModel(summary, AppLanguage.FR, neutralMode = false)
        assertEquals("7600 /j", standardWidget.leftValue)
        assertTrue(standardWidget.rightValue.contains("68,4 kg"))

        val neutralWidget = SteadyPaceSummaryWidgetProvider.buildDisplayModel(summary, AppLanguage.FR, neutralMode = true)
        assertEquals("Mode neutre", neutralWidget.modeBadge)
        assertFalse("TCA neutral widget must hide weight", neutralWidget.rightValue.contains("kg"))
        assertTrue("TCA neutral widget shows 7d sleep average instead", neutralWidget.rightValue.contains("7,5 h"))
    }

    @Test
    fun lot5_localJsonBackupExportAndImport_preservesTcaHistoryAndCiqualCatalog() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val ciqualCount = repository.ensureCiqualSeeded(context)
        assertTrue(ciqualCount >= 60)

        val originalProfile = UserProfile(
            displayName = "Camille",
            age = 34,
            heightCm = 167.0,
            startWeightKg = 71.0,
            currentWeightKg = 69.5,
            hasEatingDisorderHistory = true,
            neutralWellnessMode = true,
            appLanguage = AppLanguage.FR,
            onboardingCompleted = true
        )
        repository.saveProfile(originalProfile)
        repository.addMeal(
            MealEntry(
                dateEpochDay = 20210L,
                mealType = MealType.LUNCH,
                name = "Bol quinoa lentilles",
                portionGrams = 320.0,
                caloriesKcal = 480,
                proteinG = 22.0,
                carbsG = 62.0,
                fatG = 12.0,
                fiberG = 11.0
            )
        )
        repository.addWeight(WeightEntry(dateEpochDay = 20210L, weightKg = 69.5, retentionNote = "Matin"))
        repository.addWaist(WaistEntry(dateEpochDay = 20210L, waistCm = 79.0))
        repository.updateDailyLog(20210L) { it.copy(waterMl = 1800, steps = 7900, sleepHours = 7.5) }

        val snapshot = repository.snapshotAllForExport()
        val json = LocalExportManager.buildJsonContent(snapshot)
        val parsed = LocalExportManager.parseJsonBackup(json)

        assertNotNull(parsed.profile)
        assertTrue("Backup JSON must preserve ED history flag", parsed.profile!!.hasEatingDisorderHistory)
        assertTrue("Backup JSON must preserve neutral wellness mode", parsed.profile.neutralWellnessMode)
        assertEquals(1, parsed.meals.size)
        assertEquals(1, parsed.weights.size)
        assertEquals(1, parsed.waists.size)
        assertEquals(1, parsed.dailyLogs.size)

        // Wipe and restore via Replace mode; bundled Ciqual catalog must remain intact
        val restoredCount = repository.importBackup(parsed, replaceExisting = true)
        assertTrue(restoredCount >= 5)

        val restoredProfile = repository.getProfileOnce()
        assertNotNull(restoredProfile)
        assertEquals("Camille", restoredProfile!!.displayName)
        assertTrue(restoredProfile.hasEatingDisorderHistory)
        assertEquals(1, repository.mealsFlow.first().size)
        assertEquals(1, repository.waistsFlow.first().size)
        assertEquals(ciqualCount, repository.localFoodCatalogCounts().first)

        // Merging the same backup again must not duplicate meals/weights/waists
        repository.importBackup(parsed, replaceExisting = false)
        assertEquals(1, repository.mealsFlow.first().size)
        assertEquals(1, repository.weightsFlow.first().size)
        assertEquals(1, repository.waistsFlow.first().size)
    }

    @Test
    fun auditLot1_healthConnectIncrementalLookbackAndTokenPermissionsSignature() {
        val today = 20250L
        // When both today (0d) and past days (3d ago, 1d ago) changed, lookback must be MAX (3), never MIN (0)
        assertEquals(
            3,
            HealthConnectManager.computeIncrementalLookbackDays(
                affectedDays = setOf(today, today - 1L, today - 3L),
                todayEpochDay = today,
                maxDays = 7
            )
        )
        // Older changes are capped at maxDays
        assertEquals(
            7,
            HealthConnectManager.computeIncrementalLookbackDays(
                affectedDays = setOf(today - 20L, today),
                todayEpochDay = today,
                maxDays = 7
            )
        )
        assertEquals(0, HealthConnectManager.computeIncrementalLookbackDays(emptySet(), today))

        // Permissions signature changes whenever granted record types expand
        val stepsOnlySig = HealthConnectManager.computePermissionsSignature(setOf(StepsRecord::class))
        val stepsAndSleepSig = HealthConnectManager.computePermissionsSignature(setOf(StepsRecord::class, SleepSessionRecord::class))
        assertFalse("Expanding Health Connect permissions must change signature", stepsOnlySig == stepsAndSleepSig)

        val prefs = HealthConnectPreferencesStore(RuntimeEnvironment.getApplication())
        prefs.clearAll()
        prefs.saveChangesToken("token_v1", stepsOnlySig)
        assertEquals("token_v1", prefs.getChangesToken())
        assertEquals(stepsOnlySig, prefs.getChangesTokenPermissionsSignature())
        prefs.saveChangesToken(null)
        assertNull(prefs.getChangesToken())
        assertNull(prefs.getChangesTokenPermissionsSignature())
    }

    @Test
    fun auditLot2AndLot3_historicalWeightOrder_mergePreservesTcaProfile_andAppNamePlayPolicy() = runBlocking {
        // Lot 2a: Adding an older historical weight must NOT overwrite profile.currentWeightKg
        val today = 20260L
        repository.saveProfile(
            UserProfile(
                displayName = "Camille",
                startWeightKg = 74.0,
                currentWeightKg = 70.0,
                hasEatingDisorderHistory = true,
                neutralWellnessMode = true,
                onboardingCompleted = true
            )
        )
        repository.addWeight(WeightEntry(dateEpochDay = today, weightKg = 70.0, retentionNote = "Today"))
        repository.addWeight(WeightEntry(dateEpochDay = today - 15L, weightKg = 73.2, retentionNote = "HC Backfill"))

        val profileAfterBackfill = repository.getProfileOnce()!!
        assertEquals(
            "Historical weigh-in backfill must not overwrite latest currentWeightKg",
            70.0,
            profileAfterBackfill.currentWeightKg,
            0.01
        )

        // Lot 2b: SAF Merge import must preserve active local profile & TCA neutralWellnessMode
        val incomingNonNeutralBackup = LocalExportManager.parseJsonBackup(
            LocalExportManager.buildJsonContent(
                com.example.data.local.ExportSnapshot(
                    profile = UserProfile(
                        displayName = "OldExport",
                        startWeightKg = 75.0,
                        currentWeightKg = 75.0,
                        hasEatingDisorderHistory = false,
                        neutralWellnessMode = false,
                        onboardingCompleted = true
                    ),
                    meals = listOf(
                        MealEntry(
                            dateEpochDay = today - 1L,
                            mealType = MealType.DINNER,
                            name = "Soupe lentilles corail",
                            portionGrams = 300.0,
                            caloriesKcal = 340,
                            proteinG = 16.0,
                            carbsG = 48.0,
                            fatG = 8.0,
                            fiberG = 9.0
                        )
                    ),
                    weights = emptyList(),
                    dailyLogs = emptyList()
                )
            )
        )
        repository.importBackup(incomingNonNeutralBackup, replaceExisting = false)

        val profileAfterMerge = repository.getProfileOnce()!!
        assertEquals("Active displayName must be preserved on Merge", "Camille", profileAfterMerge.displayName)
        assertTrue("Active TCA neutralWellnessMode must never be disabled by Merge", profileAfterMerge.neutralWellnessMode)
        assertTrue("Active ED history must never be cleared by Merge", profileAfterMerge.hasEatingDisorderHistory)
        assertEquals("Merged meal should still be imported", 1, repository.mealsFlow.first().size)

        // Lot 3: Play Store title policy (app_name <= 30 characters)
        val appName = RuntimeEnvironment.getApplication().getString(R.string.app_name)
        assertTrue("app_name '$appName' must be <= 30 chars for Google Play", appName.length <= 30)
    }

    @Test
    fun fossByokPreferencesStore_defaultsDisabled_validatesUrls_andWipesCleanly() {
        val context = RuntimeEnvironment.getApplication()
        val store = com.example.data.ai.ByokPreferencesStore(context)
        store.clearAll()

        val defaultConfig = store.current()
        assertFalse("BYOK AI must be strictly opt-in (disabled by default)", defaultConfig.enabled)
        assertTrue("Default BYOK API key must be empty (zero embedded keys)", defaultConfig.apiKey.isBlank())
        assertFalse("Disabled BYOK config must never be ready for network calls", defaultConfig.isReadyForNetworkCalls)

        // Endpoint validator: HTTPS required for remote hosts, HTTP strictly allowed for loopback
        assertTrue(
            com.example.data.ai.ByokEndpointValidator.validate("https://generativelanguage.googleapis.com/v1beta") is
                com.example.data.ai.ByokEndpointValidation.Valid
        )
        assertTrue(
            com.example.data.ai.ByokEndpointValidator.validate("http://127.0.0.1:11434/v1") is
                com.example.data.ai.ByokEndpointValidation.Valid
        )
        assertTrue(
            com.example.data.ai.ByokEndpointValidator.validate("http://localhost:11434/v1") is
                com.example.data.ai.ByokEndpointValidation.Valid
        )
        assertTrue(
            "Remote HTTP cleartext endpoint must be rejected",
            com.example.data.ai.ByokEndpointValidator.validate("http://api.openai.com/v1") is
                com.example.data.ai.ByokEndpointValidation.Invalid
        )
        assertTrue(
            "Embedded credentials in URL must be rejected",
            com.example.data.ai.ByokEndpointValidator.validate("https://user:pass@api.openai.com/v1") is
                com.example.data.ai.ByokEndpointValidation.Invalid
        )
        assertTrue(
            "Non-HTTP(S) schemes must be rejected",
            com.example.data.ai.ByokEndpointValidator.validate("file:///etc/passwd") is
                com.example.data.ai.ByokEndpointValidation.Invalid
        )

        // Save Ollama local BYOK (no API key required)
        store.selectProvider(com.example.data.ai.ByokProvider.OLLAMA_LOCAL)
        store.update { it.copy(enabled = true) }
        assertTrue(
            "Enabled local Ollama BYOK with valid loopback URL should be ready without an API key",
            store.current().isReadyForNetworkCalls
        )

        // Save remote key then wipe cleanly
        store.selectProvider(com.example.data.ai.ByokProvider.GEMINI_REST)
        store.update { it.copy(apiKey = "test-user-only-key") }
        assertTrue(store.current().isReadyForNetworkCalls)
        store.clearAll()
        assertFalse(store.current().enabled)
        assertEquals("", store.current().apiKey)
    }

    @Test
    fun fossByokHttpClientHelpers_andLocalDefaultCoach_areDeterministicAndTcaSafe() {
        // Gemini REST URL builder (API key stays in x-goog-api-key header, never in URL)
        val geminiStreamUrl = com.example.data.ai.ByokHttpAiClient.buildGeminiUrl(
            baseEndpoint = "https://generativelanguage.googleapis.com/v1beta/",
            modelName = "models/gemini-2.5-flash",
            stream = true
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:streamGenerateContent?alt=sse",
            geminiStreamUrl
        )
        assertFalse("API key must never appear in URL query string", geminiStreamUrl.contains("key="))

        val openAiUrl = com.example.data.ai.ByokHttpAiClient.buildOpenAiChatUrl("http://127.0.0.1:11434/v1/")
        assertEquals("http://127.0.0.1:11434/v1/chat/completions", openAiUrl)

        val geminiJson = """{"candidates":[{"content":{"parts":[{"text":"Bonjour "},{"text":"calme."}]}}]}"""
        assertEquals("Bonjour calme.", com.example.data.ai.ByokHttpAiClient.extractGeminiResponseText(geminiJson))

        val openAiDelta = """{"choices":[{"delta":{"content":"Repas équilibré"}}]}"""
        assertEquals("Repas équilibré", com.example.data.ai.ByokHttpAiClient.extractOpenAiDeltaOrMessageText(openAiDelta))

        // LocalCoachFallbackEngine as first-class LOCAL_DEFAULT engine in TCA neutral mode
        val neutralCtx = com.example.data.ai.CoachDailyContext(
            dateIso = "2026-12-28",
            locale = AppLanguage.FR,
            tcaNeutralMode = true,
            targetKcal = 1900,
            targetProteinG = 110,
            targetFiberG = 30,
            targetWaterMl = 2200,
            targetSteps = 8000,
            consumedKcal = 1400,
            consumedProteinG = 72,
            consumedCarbsG = 150,
            consumedFatG = 45,
            consumedFiberG = 20,
            mealsCount = 2,
            waterMl = 1500,
            sleepHours = 5.5,
            steps = 7200,
            activeKcal = 300,
            cardioMinutes = 20,
            strengthDone = false,
            activitySource = com.example.domain.ActivityDataSource.MANUAL,
            moodScore = 3,
            hungerScore = 3,
            stressScore = 4,
            latestWeightKg = 68.0,
            latestEmaKg = 68.0,
            deltaEmaKg = 0.0,
            activeIfThenRule = ""
        )
        val localReply = com.example.data.ai.LocalCoachFallbackEngine.buildOfflineOrQuotaReply(
            userMessage = "J'ai mal dormi, quel dîner me conseilles-tu ?",
            dailyContext = neutralCtx,
            safetyAlerts = emptyList(),
            reason = com.example.data.ai.LocalCoachFallbackReason.LOCAL_DEFAULT
        )
        assertTrue(localReply.cleanText.isNotBlank())
        assertFalse(
            "Local default coach in TCA neutral mode must never expose kcal numbers",
            Regex("""\b\d+\s*kcal\b""", RegexOption.IGNORE_CASE).containsMatchIn(localReply.cleanText)
        )
        assertTrue("Local coach should offer actionable follow-up chips", localReply.quickActions.isNotEmpty())
    }

    @Test
    fun mealCameraPhotoUri_usesFileProviderMealPhotosCacheAndPrunesOldCaptures() {
        fun clearFileProviderCache() {
            runCatching {
                val cacheField = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
                cacheField.isAccessible = true
                (cacheField.get(null) as? MutableMap<*, *>)?.clear()
            }
        }
        // Robolectric assigns a fresh temp cacheDir per test method while FileProvider.sCache is static across the sandbox.
        clearFileProviderCache()
        try {
            val context = RuntimeEnvironment.getApplication()
            val mealPhotosDir = java.io.File(context.cacheDir, "meal_photos")
            mealPhotosDir.deleteRecursively()

            val uri = com.example.ui.screens.createMealCameraPhotoUri(context)
            assertEquals("content", uri.scheme)
            assertEquals("${context.packageName}.fileprovider", uri.authority)
            assertTrue(
                "URI path should be scoped to meal_photos cache directory",
                uri.path?.contains("meal_photos") == true
            )

            // Generate 12 captures and verify pruning keeps cache bounded (<= 11 files after latest creation)
            repeat(12) {
                com.example.ui.screens.createMealCameraPhotoUri(context)
            }
            val remainingCount = mealPhotosDir.listFiles()?.size ?: 0
            assertTrue("Expected bounded temporary meal_photos cache, got $remainingCount", remainingCount <= 11)
        } finally {
            clearFileProviderCache()
        }
    }
}
