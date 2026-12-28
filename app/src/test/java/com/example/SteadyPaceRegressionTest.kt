package com.example

import com.example.data.ai.CoachDailyContext
import com.example.data.ai.GeminiNutritionService
import com.example.data.ai.MAX_COACH_CONTEXT_JSON_CHARS
import com.example.domain.ActivityDataSource
import com.example.domain.AppLanguage
import com.example.domain.ChecklistHabit
import com.example.domain.ChecklistResolutionSource
import com.example.domain.DailyLog
import com.example.domain.EnglishStrings
import com.example.domain.FrenchStrings
import com.example.domain.LocaleFormatters
import com.example.domain.OFFICIAL_APP_TITLE
import com.example.domain.ScientificEngine
import com.example.domain.UserProfile
import com.example.domain.WeightEntry
import android.content.Intent
import android.net.Uri
import androidx.room.Room
import com.example.data.health.HealthConnectManager
import com.example.data.health.RawEnergyRecordSummary
import com.example.data.local.AppDatabase
import com.example.data.local.HealthRepository
import com.example.domain.BiologicalSex
import com.example.domain.WaistEntry
import com.example.ui.components.FrenchGlossary
import com.example.ui.components.IfThenTemplates
import com.example.ui.isAllowedPhotoUri
import com.example.ui.localDateKey
import com.example.ui.mergeBodyMetricsByDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Regression suite covering SteadyPace edge states, checklist contradiction fix,
 * Coach IA context JSON size cap, [DRAFT:]/[ACTION:] tag parsing, hardened meal JSON parsing,
 * and strict FR/EN localization + English official title preservation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SteadyPaceRegressionTest {

    @Test
    fun emptyAndSingleWeighInStates_areSafeAndNeverTriggerFalsePlateau() {
        val profile = UserProfile(
            displayName = "Alex",
            currentWeightKg = 76.0,
            startWeightKg = 76.0,
            appLanguage = AppLanguage.EN
        )
        val singleWeight = listOf(WeightEntry(dateEpochDay = 20_000L, weightKg = 76.0))
        val smoothed = ScientificEngine.calculateSmoothedWeights(singleWeight)
        assertEquals(1, smoothed.size)
        assertEquals(76.0, smoothed.first().emaWeightKg, 0.01)

        val adaptive = ScientificEngine.calculateAdaptiveTdee(profile, singleWeight, emptyList())
        val plateau = ScientificEngine.analyzeTrendsAndPlateau(
            profile = profile,
            weights = singleWeight,
            meals = emptyList(),
            dailyLogs = listOf(DailyLog(dateEpochDay = 20_000L, steps = 0, waterMl = 0)),
            adaptiveState = adaptive,
            windowDays = 7,
            todayEpochDay = 20_000L
        )

        assertFalse(plateau.isPlateauDetected)
        assertEquals(0, plateau.loggedMealDays)
        assertNull(plateau.emaDeltaKg)
        assertNull(plateau.avgSteps)
    }

    @Test
    fun tcaNeutralMode_hidesCaloriesAndWeightAcrossChecklistAndCoachContext() {
        val profile = UserProfile(
            displayName = "Sam",
            neutralWellnessMode = true,
            appLanguage = AppLanguage.EN
        )
        val adaptive = ScientificEngine.calculateAdaptiveTdee(profile, emptyList(), emptyList())
        val todayLog = DailyLog(dateEpochDay = 20_000L, waterMl = 1000, steps = 4000)
        val checklist = ScientificEngine.resolveDailyChecklist(
            profile = profile,
            todayLog = todayLog,
            todayMeals = emptyList(),
            weighedToday = true,
            adaptiveState = adaptive
        )

        assertEquals(listOf(ChecklistHabit.WATER, ChecklistHabit.STEPS_ACTIVITY), checklist.map { it.habit })

        val context = CoachDailyContext.fromState(
            profile = profile,
            adaptive = adaptive,
            todayLog = todayLog,
            todayMeals = emptyList(),
            smoothedWeights = listOf(
                ScientificEngine.calculateSmoothedWeights(
                    listOf(WeightEntry(dateEpochDay = 20_000L, weightKg = 70.0))
                ).first()
            ),
            plateauAnalysis = null
        )
        val json = context.toCompactJson()
        assertTrue(json.contains("\"tcaNeutralMode\":true"))
        assertTrue(json.contains("\"locale\":\"en\""))
        assertFalse(json.contains("\"weight\""))
        assertFalse(json.contains("\"remaining\""))
        assertFalse(json.contains("\"kcal\""))
    }

    @Test
    fun checklistContradictionFix_realDataAlwaysWinsOverStaleDismissedMask() {
        val staleDismissed = DailyLog(
            dateEpochDay = 20_000L,
            checklistDismissedMask = ChecklistHabit.MORNING_WEIGH_IN.bitMask
        )
        // Even if a stale dismissed bit exists or a toggle-off is attempted, real data wins: zero contradiction!
        val (checkedWithStaleBit, sourceWithStaleBit) = staleDismissed.resolveHabit(
            ChecklistHabit.MORNING_WEIGH_IN,
            autoSatisfied = true
        )
        assertTrue(checkedWithStaleBit)
        assertEquals(ChecklistResolutionSource.AUTO, sourceWithStaleBit)

        val afterToggleOffAttempt = staleDismissed.withHabitToggled(
            habit = ChecklistHabit.MORNING_WEIGH_IN,
            targetChecked = false,
            autoSatisfied = true
        )
        val (checkedAfterAttempt, sourceAfterAttempt) = afterToggleOffAttempt.resolveHabit(
            ChecklistHabit.MORNING_WEIGH_IN,
            autoSatisfied = true
        )
        assertTrue(checkedAfterAttempt)
        assertEquals(ChecklistResolutionSource.AUTO, sourceAfterAttempt)

        // When real data has NOT satisfied the habit yet, manual check and clear still work cleanly
        val manuallyChecked = DailyLog(dateEpochDay = 20_000L).withHabitToggled(
            habit = ChecklistHabit.MORNING_WEIGH_IN,
            targetChecked = true,
            autoSatisfied = false
        )
        val (checkedManual, sourceManual) = manuallyChecked.resolveHabit(
            ChecklistHabit.MORNING_WEIGH_IN,
            autoSatisfied = false
        )
        assertTrue(checkedManual)
        assertEquals(ChecklistResolutionSource.MANUAL_CHECKED, sourceManual)

        val clearedManual = manuallyChecked.clearHabitManualChecked(ChecklistHabit.MORNING_WEIGH_IN)
        val (checkedAfterClear, sourceAfterClear) = clearedManual.resolveHabit(
            ChecklistHabit.MORNING_WEIGH_IN,
            autoSatisfied = false
        )
        assertFalse(checkedAfterClear)
        assertEquals(ChecklistResolutionSource.AUTO, sourceAfterClear)
    }

    @Test
    fun coachContextJson_strictlyRespects1200CharCap() {
        val hugeRule = "IF " + "very long repeated behavioral context ".repeat(40)
        val ctx = CoachDailyContext(
            dateIso = "2026-12-27",
            locale = AppLanguage.FR,
            tcaNeutralMode = false,
            targetKcal = 1850,
            targetProteinG = 135,
            targetFiberG = 30,
            targetWaterMl = 2500,
            targetSteps = 8000,
            consumedKcal = 1120,
            consumedProteinG = 85,
            consumedCarbsG = 110,
            consumedFatG = 32,
            consumedFiberG = 18,
            mealsCount = 2,
            waterMl = 1500,
            sleepHours = 7.5,
            steps = 6200,
            activeKcal = 310,
            cardioMinutes = 25,
            strengthDone = true,
            activitySource = ActivityDataSource.HEALTH_CONNECT,
            moodScore = 4,
            hungerScore = 3,
            stressScore = 2,
            latestWeightKg = 74.2,
            latestEmaKg = 74.4,
            deltaEmaKg = -0.3,
            activeIfThenRule = hugeRule
        )
        val json = ctx.toCompactJson()
        assertTrue("JSON length ${json.length} exceeded $MAX_COACH_CONTEXT_JSON_CHARS", json.length <= MAX_COACH_CONTEXT_JSON_CHARS)
        assertTrue(json.contains("\"locale\":\"fr\""))
    }

    @Test
    fun coachReplyTagParser_extractsActionsAndMealDraftCleanly() {
        val raw = """
            You have ~520 kcal and 40 g protein left tonight.
            • **Grilled salmon + quinoa + broccoli** hits your protein target calmly.
            • Add a squeeze of lemon instead of heavy sauce.
            [ACTION: Suggest a lighter option]
            [ACTION: Add an IF-THEN evening rule]
            [DRAFT: 150 g grilled salmon, 120 g cooked quinoa, 200 g steamed broccoli]
        """.trimIndent()

        val parsed = GeminiNutritionService.parseCoachReplyTags(raw)
        assertFalse(parsed.cleanText.contains("[ACTION:"))
        assertFalse(parsed.cleanText.contains("[DRAFT:"))
        assertEquals(2, parsed.quickActions.size)
        assertEquals("150 g grilled salmon, 120 g cooked quinoa, 200 g steamed broccoli", parsed.suggestedMealDraft)
    }

    @Test
    fun mealEstimateJsonParser_stripsMarkdownFencesAndGuardsDefaults() {
        val fenced = """
            ```json
            {
              "dishName": "Skyr bowl",
              "portionGrams": 250,
              "caloriesKcal": 280,
              "proteinG": 24.4,
              "carbsG": 28.0,
              "fatG": 6.2,
              "fiberG": 5.0
            }
            ```
        """.trimIndent()
        val parsed = GeminiNutritionService.parseMealEstimateJson(fenced, lang = AppLanguage.EN)
        assertEquals("Skyr bowl", parsed.dishName)
        assertEquals(280, parsed.caloriesKcal)
        assertTrue(parsed.caloriesMinKcal in 0..280)
        assertTrue(parsed.caloriesMaxKcal >= 280)
        assertNotNull(parsed.clarificationTip)
        assertTrue(parsed.assumptions.isNotEmpty())
    }

    @Test
    fun localizationAndOfficialIdentity_preservesEnglishAppTitleInBothLocales() {
        assertEquals("SteadyPace: Gentle Weight & Meal Coach", OFFICIAL_APP_TITLE)
        assertTrue(FrenchStrings.medicalNoticeTitle.contains(OFFICIAL_APP_TITLE))
        assertTrue(EnglishStrings.medicalNoticeTitle.contains(OFFICIAL_APP_TITLE))
        assertTrue(FrenchStrings.coachNeutralWelcome.contains(OFFICIAL_APP_TITLE))
        assertTrue(EnglishStrings.coachNeutralWelcome.contains(OFFICIAL_APP_TITLE))
        assertEquals("74,5", LocaleFormatters.format1(74.5, AppLanguage.FR))
        assertEquals("74.5", LocaleFormatters.format1(74.5, AppLanguage.EN))
    }

    @Test
    fun sharedHydrationSingleSourceOfTruth_persistsByLocalDateAndUpdatesChecklistImmediately() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()

        try {
            val repository = HealthRepository(db)
            val profile = UserProfile(currentWeightKg = 78.0)
            val adaptive = ScientificEngine.calculateAdaptiveTdee(profile, emptyList(), emptyList())
            assertEquals(2500, adaptive.waterTargetMl)

            val todayEpoch = 20_449L
            val yesterdayEpoch = 20_448L
            assertEquals("2025-12-27", localDateKey(todayEpoch))
            assertEquals("2025-12-26", localDateKey(yesterdayEpoch))

            // Simulate Accueil and Suivi incrementing the same Room-backed daily_logs entry
            repeat(10) {
                repository.updateDailyLog(todayEpoch) { log ->
                    log.copy(waterMl = (log.waterMl + 250).coerceIn(0, 8000))
                        .clearHabitDismissed(ChecklistHabit.WATER)
                }
            }

            // Re-read persisted logs and verify local YYYY-MM-DD map + immediate checklist auto-check
            val logsAfterAdd = repository.dailyLogsFlow.first()
            val hydrationByDate = logsAfterAdd.associate { localDateKey(it.dateEpochDay) to it.waterMl }
            assertEquals(2500, hydrationByDate["2025-12-27"])
            assertNull(hydrationByDate["2025-12-26"])

            val todayLogFull = logsAfterAdd.first { it.dateEpochDay == todayEpoch }
            val checklistFull = ScientificEngine.resolveDailyChecklist(profile, todayLogFull, emptyList(), false, adaptive)
            val waterFull = checklistFull.first { it.habit == ChecklistHabit.WATER }
            assertTrue(waterFull.checked)
            assertEquals(ChecklistResolutionSource.AUTO, waterFull.source)

            // Simulate -250 ml from Suivi: persists immediately and unchecks WATER habit
            repository.updateDailyLog(todayEpoch) { log ->
                log.copy(waterMl = (log.waterMl - 250).coerceIn(0, 8000))
            }
            val todayLogAfterMinus = repository.dailyLogsFlow.first().first { it.dateEpochDay == todayEpoch }
            assertEquals(2250, todayLogAfterMinus.waterMl)
            val waterAfterMinus = ScientificEngine.resolveDailyChecklist(
                profile, todayLogAfterMinus, emptyList(), false, adaptive
            ).first { it.habit == ChecklistHabit.WATER }
            assertFalse(waterAfterMinus.checked)

            // Decrementing an empty past day clamps cleanly at 0 ml
            repository.updateDailyLog(yesterdayEpoch) { log ->
                log.copy(waterMl = (log.waterMl - 250).coerceIn(0, 8000))
            }
            val yesterdayLog = repository.dailyLogsFlow.first().first { it.dateEpochDay == yesterdayEpoch }
            assertEquals(0, yesterdayLog.waterMl)
        } finally {
            db.close()
        }
    }

    @Test
    fun auditRegressions_safetyFloorPlateauGlossaryEnLocalizationUriGuardAndHealthConnectRationale() {
        // 1. Male clinical safety floor (>= 1500 kcal & >= 0.9 * BMR) exposed on AdaptiveTDEEState
        val maleProfile = UserProfile(
            age = 30,
            biologicalSex = BiologicalSex.MALE,
            heightCm = 185.0,
            currentWeightKg = 92.0,
            customDeficitKcal = 900,
            appLanguage = AppLanguage.EN
        )
        val adaptive = ScientificEngine.calculateAdaptiveTdee(maleProfile, emptyList(), emptyList())
        assertTrue("Expected safetyFloorKcal >= 1500, got ${adaptive.safetyFloorKcal}", adaptive.safetyFloorKcal >= 1500)
        assertTrue(adaptive.methodExplanation.contains("Mifflin-St Jeor × activity"))

        // 2. English localization for analyzeTrendsAndPlateau and computeNextBestAction
        val plateau = ScientificEngine.analyzeTrendsAndPlateau(
            profile = maleProfile,
            weights = emptyList(),
            meals = emptyList(),
            dailyLogs = emptyList(),
            adaptiveState = adaptive,
            windowDays = 7,
            todayEpochDay = 20_449L
        )
        assertTrue(plateau.factualHypotheses.first().contains("Limited data"))
        val nba = ScientificEngine.computeNextBestAction(maleProfile, DailyLog(20_449L), emptyList(), adaptive)
        assertNotNull(nba)
        assertTrue(nba!!.title.contains("Drink a full glass"))

        // 3. PLATEAU glossary entry exists in both FR and EN
        val plateauFr = FrenchGlossary.entryFor("PLATEAU", AppLanguage.FR)
        val plateauEn = FrenchGlossary.entryFor("PLATEAU", AppLanguage.EN)
        assertNotNull(plateauFr)
        assertNotNull(plateauEn)
        assertTrue(plateauFr!!.title.contains("Plateau"))
        assertTrue(plateauEn!!.title.contains("Plateau"))

        // 4. Photo URI scheme guard only allows content:// URIs
        assertTrue(isAllowedPhotoUri(Uri.parse("content://media/picker/0/photo/123")))
        assertFalse(isAllowedPhotoUri(Uri.parse("file:///data/data/com.example/databases/equilibre_ebm.db")))
        assertFalse(isAllowedPhotoUri(Uri.parse("https://example.com/image.jpg")))

        // 5. Health Connect rationale intent detection matches both Android <=13 and Android 14+ actions
        assertTrue(MainActivity.isHealthConnectRationaleIntent(Intent("androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE")))
        assertTrue(MainActivity.isHealthConnectRationaleIntent(Intent("android.intent.action.VIEW_PERMISSION_USAGE")))
        assertFalse(MainActivity.isHealthConnectRationaleIntent(Intent(Intent.ACTION_MAIN)))
    }

    @Test
    fun pass2Regressions_energySliderUnitHealthConnectActiveKcalDedupAndHistoricalNotice() {
        // 1. No "kg/ser" typo — always "kg/sem" in French
        val paceLabelFr = FrenchStrings.paceApproxLabel("0,4")
        assertTrue(paceLabelFr.contains("kg/sem"))
        assertFalse(paceLabelFr.contains("kg/ser"))

        // 2. Historical notice clearly states no prior history shared and mentions 7/30d manual backfill
        assertTrue(FrenchStrings.hcHistoricalNotice.contains("historique", ignoreCase = true))
        assertTrue(FrenchStrings.hcHistoricalNotice.contains("7"))
        assertTrue(FrenchStrings.hcHistoricalNotice.contains("30"))
        assertTrue(EnglishStrings.hcHistoricalNotice.contains("history", ignoreCase = true))
        assertTrue(EnglishStrings.hcHistoricalNotice.contains("7"))
        assertTrue(EnglishStrings.hcHistoricalNotice.contains("30"))

        // 3. Health Connect active kcal deduplication prioritizes Samsung Health over competing sources
        val mixedEnergy = listOf(
            RawEnergyRecordSummary("com.google.android.apps.fitness", 420.0),
            RawEnergyRecordSummary("com.sec.android.app.shealth", 180.0),
            RawEnergyRecordSummary("com.sec.android.app.shealth", 145.0)
        )
        assertEquals(325, HealthConnectManager.deduplicateActiveKcalByOrigin(mixedEnergy))

        // Without Samsung Health, falls back to the single highest-contributing origin (avoiding cross-app double counting)
        val nonSamsungEnergy = listOf(
            RawEnergyRecordSummary("com.google.android.apps.fitness", 260.0),
            RawEnergyRecordSummary("com.strava", 310.0)
        )
        assertEquals(310, HealthConnectManager.deduplicateActiveKcalByOrigin(nonSamsungEnergy))
    }

    @Test
    fun pass3Regressions_i18nLocaleFormattingIfThenTranslationTcaCompletenessAndEmptyStates() {
        // 1. Timezone-safe epoch-day short date formatting & signed decimal localization
        val dec27Epoch = 20_449L // 2025-12-27
        val frDate = LocaleFormatters.formatEpochDayShort(dec27Epoch, AppLanguage.FR)
        val enDate = LocaleFormatters.formatEpochDayShort(dec27Epoch, AppLanguage.EN)
        assertTrue("Expected FR date to include 27, got $frDate", frDate.contains("27"))
        assertTrue("Expected EN date to include 27, got $enDate", enDate.contains("27"))
        assertFalse("FR and EN short dates should follow distinct locale patterns", frDate == enDate)
        assertEquals("-0,4", LocaleFormatters.formatSigned1(-0.4, AppLanguage.FR))
        assertEquals("+0,4", LocaleFormatters.formatSigned1(0.4, AppLanguage.FR))
        assertEquals("-0.4", LocaleFormatters.formatSigned1(-0.4, AppLanguage.EN))
        assertEquals("+0.4", LocaleFormatters.formatSigned1(0.4, AppLanguage.EN))

        // 2. Built-in IF-THEN presets translate seamlessly FR <-> EN while custom user rules stay intact
        val frPreset = IfThenTemplates.presetsFor(AppLanguage.FR).first().fullRule
        val enPreset = IfThenTemplates.presetsFor(AppLanguage.EN).first().fullRule
        assertEquals(enPreset, IfThenTemplates.translateIfPreset(frPreset, AppLanguage.EN))
        assertEquals(frPreset, IfThenTemplates.translateIfPreset(enPreset, AppLanguage.FR))
        val customRule = "SI je rentre tard ALORS je prépare une soupe rapide."
        assertEquals(customRule, IfThenTemplates.translateIfPreset(customRule, AppLanguage.EN))

        // 3. Cross-tab TCA neutral mode strips activeKcal from Coach JSON & suppresses rapid-weight-loss kcal warnings
        val tcaProfile = UserProfile(
            displayName = "Camille",
            currentWeightKg = 68.0,
            startWeightKg = 74.0,
            neutralWellnessMode = true,
            appLanguage = AppLanguage.FR
        )
        val adaptive = ScientificEngine.calculateAdaptiveTdee(tcaProfile, emptyList(), emptyList())
        val activeLog = DailyLog(dateEpochDay = dec27Epoch, steps = 5400, activeCaloriesBurned = 410, waterMl = 1250)
        val tcaContextJson = CoachDailyContext.fromState(
            profile = tcaProfile,
            adaptive = adaptive,
            todayLog = activeLog,
            todayMeals = emptyList(),
            smoothedWeights = emptyList(),
            plateauAnalysis = null
        ).toCompactJson()
        assertFalse("TCA context must not leak activeKcal", tcaContextJson.contains("activeKcal"))
        assertFalse("TCA context must not leak kcal", tcaContextJson.contains("\"kcal\""))
        assertFalse("TCA context must not leak weight", tcaContextJson.contains("\"weight\""))

        val rapidDropSmoothed = ScientificEngine.calculateSmoothedWeights(
            listOf(
                WeightEntry(dateEpochDay = dec27Epoch - 14L, weightKg = 74.0),
                WeightEntry(dateEpochDay = dec27Epoch, weightKg = 70.0)
            )
        )
        val tcaAlerts = ScientificEngine.evaluateSafetyGuardrails(tcaProfile, rapidDropSmoothed, adaptive)
        assertTrue("TCA neutral mode should suppress rapid-weight-loss kcal alert", tcaAlerts.none { it.title.contains("Perte de poids") || it.title.contains("Rapid weight") })

        // 4. Localized Gemini examples & empty-state strings are distinct and non-blank in FR & EN
        assertTrue(FrenchStrings.geminiPlaceholder.isNotBlank() && EnglishStrings.geminiPlaceholder.isNotBlank())
        assertFalse(FrenchStrings.geminiPlaceholder == EnglishStrings.geminiPlaceholder)
        assertTrue(FrenchStrings.noMealsEmptyTitle.isNotBlank() && EnglishStrings.noMealsEmptyTitle.isNotBlank())
        assertTrue(FrenchStrings.zeroStepsEmptyHint.isNotBlank() && EnglishStrings.zeroStepsEmptyHint.isNotBlank())
        assertTrue(FrenchStrings.onboardingNeutralPlanSummary.isNotBlank() && EnglishStrings.onboardingNeutralPlanSummary.isNotBlank())

        // 5. Waist field labels never include "opt." / "optional" and onboarding uses 5 guided steps
        assertEquals("Tour de taille (cm)", FrenchStrings.waistCmOptionalLabel)
        assertEquals("Tour de taille (cm)", FrenchStrings.onboardingWaistLabel)
        assertEquals("Waist (cm)", EnglishStrings.waistCmOptionalLabel)
        assertEquals("Waist (cm)", EnglishStrings.onboardingWaistLabel)
        assertEquals("Étape 5 / 5", FrenchStrings.onboardingStepLabel(5))
        assertEquals("Step 5 / 5", EnglishStrings.onboardingStepLabel(5))
        assertEquals("Passer", FrenchStrings.onboardingSkipBtn)
        assertEquals("Skip", EnglishStrings.onboardingSkipBtn)
    }

    @Test
    fun mergedBodyMetricsByDate_preservesWaistOnlyWeightOnlyAndPairedEntries() {
        val weights = listOf(
            WeightEntry(id = 1L, dateEpochDay = 100L, weightKg = 75.0, retentionNote = "Repas salé", timestampMs = 1000L),
            WeightEntry(id = 2L, dateEpochDay = 102L, weightKg = 74.6, timestampMs = 2000L),
            WeightEntry(id = 3L, dateEpochDay = 102L, weightKg = 74.4, timestampMs = 3000L)
        )
        val waists = listOf(
            WaistEntry(id = 10L, dateEpochDay = 101L, waistCm = 84.5, timestampMs = 1500L), // waist-only day
            WaistEntry(id = 11L, dateEpochDay = 102L, waistCm = 84.0, timestampMs = 3500L)  // paired with latest weight on day 102
        )

        val merged = mergeBodyMetricsByDate(weights, waists)
        assertEquals(4, merged.size)

        // Day 100: weight-only
        assertEquals(100L, merged[0].dateEpochDay)
        assertEquals(1L, merged[0].weightId)
        assertNull(merged[0].waistId)
        assertEquals(75.0, merged[0].weightKg ?: 0.0, 0.01)
        assertNull(merged[0].waistCm)

        // Day 101: waist-only (must be visible with waistId wired for edit/delete)
        assertEquals(101L, merged[1].dateEpochDay)
        assertNull(merged[1].weightId)
        assertEquals(10L, merged[1].waistId)
        assertNull(merged[1].weightKg)
        assertEquals(84.5, merged[1].waistCm ?: 0.0, 0.01)

        // Day 102: earlier weight kept + latest weight paired with waist
        assertEquals(102L, merged[2].dateEpochDay)
        assertEquals(2L, merged[2].weightId)
        assertNull(merged[2].waistId)
        assertEquals(74.6, merged[2].weightKg ?: 0.0, 0.01)

        assertEquals(102L, merged[3].dateEpochDay)
        assertEquals(3L, merged[3].weightId)
        assertEquals(11L, merged[3].waistId)
        assertEquals(74.4, merged[3].weightKg ?: 0.0, 0.01)
        assertEquals(84.0, merged[3].waistCm ?: 0.0, 0.01)
    }

    @Test
    fun ebmTransparencyAndSources_coverBenchmarksAndLimitationsWithoutFabricatedDois() {
        val frRefs = FrenchStrings.sourcesReferencesBody
        val enRefs = EnglishStrings.sourcesReferencesBody
        val frLimits = FrenchStrings.sourcesLimitationsBody
        val enLimits = EnglishStrings.sourcesLimitationsBody

        // General public references present in both locales
        listOf("ANSES", "OMS", "NICE", "ISSN", "ACSM").forEach { org ->
            assertTrue("FR sources missing $org", frRefs.contains(org))
        }
        listOf("ANSES", "WHO", "NICE", "ISSN", "ACSM").forEach { org ->
            assertTrue("EN sources missing $org", enRefs.contains(org))
        }

        // Model limitations explicitly disclosed
        assertTrue(frLimits.contains("7 700"))
        assertTrue(frLimits.contains("grossesse", ignoreCase = true))
        assertTrue(frLimits.contains("photo", ignoreCase = true))
        assertTrue(enLimits.contains("7,700"))
        assertTrue(enLimits.contains("pregnancy", ignoreCase = true))
        assertTrue(enLimits.contains("photo", ignoreCase = true))

        // Zero fabricated DOIs
        val combined = "$frRefs $enRefs $frLimits $enLimits"
        assertFalse(combined.contains("doi.org", ignoreCase = true))
        assertFalse(combined.contains("10.10"))
        assertFalse(combined.contains("10.11"))

        // Uncertainty summary formats computed BMR & TDEE bounds
        val frSummary = FrenchStrings.dashboardUncertaintySummary(1850, 2250, 10, 1500, 1840)
        val enSummary = EnglishStrings.dashboardUncertaintySummary(1850, 2250, 10, 1500, 1840)
        assertTrue(frSummary.contains("1850–2250") && frSummary.contains("1500–1840"))
        assertTrue(enSummary.contains("1850–2250") && enSummary.contains("1500–1840"))
    }
}
