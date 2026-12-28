package com.example

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import java.io.File
import com.example.data.ai.CoachDailyContext
import com.example.data.ai.GeminiNutritionService
import com.example.data.ai.ParsedCoachReply
import com.example.data.local.AppDatabase
import com.example.domain.AlertSeverity
import com.example.domain.AppLanguage
import com.example.domain.DailyLog
import com.example.domain.EnglishStrings
import com.example.domain.FrenchStrings
import com.example.domain.GoalType
import com.example.domain.ScientificEngine
import com.example.domain.UserProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Targeted tests for:
 * 1. Deterministic client-side TCA stream sanitization (kcal/kg/BMI redaction while keeping routine/hydration/protein advice).
 * 2. Preserving `hasEatingDisorderHistory` with a calm safety reminder when `neutralWellnessMode` is explicitly disabled.
 * 3. Room v5 schema export annotation and end-to-end non-destructive migration chain (v1 -> v5).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TcaAndRoomHardeningTest {

    @Test
    fun tcaStreamSanitizer_masksCaloriesWeightAndBmiInFrAndEn_whilePreservingNutritionAndHydration() {
        val rawFr = "Vise 1 800 kcal/j (ou -450 calories) pour passer de 72,5 kg à 68 kg (IMC 23,4). " +
            "Garde 30 g de protéines, 250 ml d'eau, 7,5 h de sommeil et 8 000 pas."
        val maskedFr = GeminiNutritionService.sanitizeTcaNeutralText(rawFr, AppLanguage.FR)

        assertFalse("kcal must be masked in FR", maskedFr.contains("1 800 kcal", ignoreCase = true))
        assertFalse("calories must be masked in FR", maskedFr.contains("450 calories", ignoreCase = true))
        assertFalse("kg must be masked in FR", maskedFr.contains("72,5 kg", ignoreCase = true))
        assertFalse("target kg must be masked in FR", maskedFr.contains("68 kg", ignoreCase = true))
        assertFalse("IMC must be masked in FR", maskedFr.contains("23,4"))
        assertTrue("FR placeholder must appear", maskedFr.contains("[valeur masquée]"))
        assertTrue("Protein grams must stay readable", maskedFr.contains("30 g de protéines"))
        assertTrue("Water ml must stay readable", maskedFr.contains("250 ml d'eau"))
        assertTrue("Sleep hours must stay readable", maskedFr.contains("7,5 h de sommeil"))
        assertTrue("Steps must stay readable", maskedFr.contains("8 000 pas"))

        val rawEn = "Aim for 2,100 kcal/day (-350 cal/day) to drop 1.5 lbs from 155 lbs (BMI: 22.1), " +
            "with 150 g salmon and 500 ml water."
        val maskedEn = GeminiNutritionService.sanitizeTcaNeutralText(rawEn, AppLanguage.EN)

        assertFalse("kcal must be masked in EN", maskedEn.contains("2,100 kcal", ignoreCase = true))
        assertFalse("cal/day must be masked in EN", maskedEn.contains("350 cal", ignoreCase = true))
        assertFalse("lbs must be masked in EN", maskedEn.contains("155 lbs", ignoreCase = true))
        assertFalse("BMI must be masked in EN", maskedEn.contains("22.1"))
        assertTrue("EN placeholder must appear", maskedEn.contains("[hidden value]"))
        assertTrue("Portion grams must stay readable", maskedEn.contains("150 g salmon"))
        assertTrue("Water ml must stay readable", maskedEn.contains("500 ml water"))

        // Streaming chunk-boundary simulation: split number and unit across chunks
        val streamBuffer = StringBuilder()
        val chunks = listOf("Prends un bol avec 30 g de protéines (~450 ", "kcal) et évite de vérifier tes 71,2 ", "kg ce soir.")
        var lastDisplayed = ""
        for (chunk in chunks) {
            streamBuffer.append(chunk)
            lastDisplayed = GeminiNutritionService.sanitizeTcaNeutralText(streamBuffer.toString(), AppLanguage.FR)
        }
        assertFalse("Split kcal leak must be masked", lastDisplayed.contains("450 kcal", ignoreCase = true))
        assertFalse("Split kg leak must be masked", lastDisplayed.contains("71,2 kg", ignoreCase = true))
        assertTrue("Protein cue remains intact", lastDisplayed.contains("30 g de protéines"))

        // Reply-level sanitization drops leaked quick actions and masks draft
        val parsed = ParsedCoachReply(
            cleanText = "Hydrate-toi bien (250 ml) sans viser 1600 kcal.",
            quickActions = listOf(
                "Viser 1600 kcal/j",
                "Boire un grand verre d'eau (250 ml)",
                "Perdre 0,5 kg cette semaine"
            ),
            suggestedMealDraft = "Bol riz saumon 520 kcal"
        )
        val sanitizedReply = GeminiNutritionService.sanitizeTcaNeutralReply(parsed, AppLanguage.FR)
        assertFalse(sanitizedReply.cleanText.contains("1600 kcal"))
        assertEquals(listOf("Boire un grand verre d'eau (250 ml)"), sanitizedReply.quickActions)
        assertFalse(sanitizedReply.suggestedMealDraft.orEmpty().contains("520 kcal"))
        assertTrue(sanitizedReply.suggestedMealDraft.orEmpty().contains("[valeur masquée]"))
    }

    @Test
    fun edHistoryPreservedAfterNeutralExitConfirmation_emitsSafetyReminderAndRespectsNeutralFlag() {
        val profileAfterConfirmFr = UserProfile(
            displayName = "Camille",
            currentWeightKg = 68.0,
            startWeightKg = 70.0,
            heightCm = 168.0,
            goalType = GoalType.GENTLE_LOSS,
            customDeficitKcal = 350,
            hasEatingDisorderHistory = true,
            neutralWellnessMode = false,
            appLanguage = AppLanguage.FR
        )

        val adaptive = ScientificEngine.calculateAdaptiveTdee(profileAfterConfirmFr, emptyList(), emptyList())
        assertTrue("Deficit should be active after explicit neutral exit confirmation", adaptive.plannedDeficitKcal > 0)

        val alertsFr = ScientificEngine.evaluateSafetyGuardrails(profileAfterConfirmFr, emptyList(), adaptive)
        val reminderFr = alertsFr.firstOrNull { it.title.contains("Antécédent TCA conservé") }
        assertNotNull("FR safety reminder must be emitted when ED history is preserved and neutral mode is off", reminderFr)
        assertEquals(AlertSeverity.INFO, reminderFr?.severity)
        assertTrue(FrenchStrings.tcaDisableDialogTitle.isNotBlank())
        assertTrue(FrenchStrings.tcaHistoryPreservedReminder.contains("antécédent TCA", ignoreCase = true))

        val profileAfterConfirmEn = profileAfterConfirmFr.copy(appLanguage = AppLanguage.EN)
        val alertsEn = ScientificEngine.evaluateSafetyGuardrails(profileAfterConfirmEn, emptyList(), adaptive)
        val reminderEn = alertsEn.firstOrNull { it.title.contains("ED history noted") }
        assertNotNull("EN safety reminder must be emitted when ED history is preserved and neutral mode is off", reminderEn)
        assertEquals(AlertSeverity.INFO, reminderEn?.severity)
        assertTrue(EnglishStrings.tcaDisableDialogTitle.isNotBlank())
        assertTrue(EnglishStrings.tcaHistoryPreservedReminder.contains("ED history preserved", ignoreCase = true))

        // Coach context honors neutralWellnessMode explicitly
        val ctxAfterExit = CoachDailyContext.fromState(
            profile = profileAfterConfirmFr,
            adaptive = adaptive,
            todayLog = DailyLog(dateEpochDay = 20000L, waterMl = 1000, steps = 5000),
            todayMeals = emptyList(),
            smoothedWeights = emptyList(),
            plateauAnalysis = null
        )
        assertFalse(ctxAfterExit.tcaNeutralMode)

        val ctxNeutralActive = CoachDailyContext.fromState(
            profile = profileAfterConfirmFr.copy(neutralWellnessMode = true),
            adaptive = adaptive,
            todayLog = DailyLog(dateEpochDay = 20000L, waterMl = 1000, steps = 5000, activeCaloriesBurned = 320),
            todayMeals = emptyList(),
            smoothedWeights = emptyList(),
            plateauAnalysis = null
        )
        assertTrue(ctxNeutralActive.tcaNeutralMode)
        val neutralJson = ctxNeutralActive.toCompactJson()
        assertFalse(neutralJson.contains("\"kcal\""))
        assertFalse(neutralJson.contains("activeKcal"))
    }

    @Test
    fun roomDatabase_exportSchemaIsEnabled_andMigrations1Through6PreserveUserData() = runBlocking {
        // Verify KSP exported the v6 schema snapshot under app/schemas/
        val schemaFile = listOf(
            File("schemas/com.example.data.local.AppDatabase/6.json"),
            File("app/schemas/com.example.data.local.AppDatabase/6.json")
        ).firstOrNull { it.exists() }
        assertNotNull("KSP must export Room schema 6.json under app/schemas/", schemaFile)
        val schemaText = schemaFile!!.readText()
        assertTrue("Exported schema must declare version 6", schemaText.contains("\"version\": 6"))
        assertTrue("Exported schema must include waist_entries", schemaText.contains("\"tableName\": \"waist_entries\""))
        assertTrue("Exported schema must include offline_meal_drafts", schemaText.contains("\"tableName\": \"offline_meal_drafts\""))
        assertTrue("Exported schema must include food_catalog_cache", schemaText.contains("\"tableName\": \"food_catalog_cache\""))

        // Seed a real SQLite v1 database on disk, then open it via Room v6 with MIGRATION_1_2..5_6
        val context = RuntimeEnvironment.getApplication()
        val dbName = "test_migration_v1_to_v6.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
            sqlite.execSQL(
                """
                CREATE TABLE user_profile (
                    id INTEGER NOT NULL PRIMARY KEY,
                    displayName TEXT NOT NULL,
                    age INTEGER NOT NULL,
                    biologicalSex TEXT NOT NULL,
                    heightCm REAL NOT NULL,
                    startWeightKg REAL NOT NULL,
                    currentWeightKg REAL NOT NULL,
                    targetWeightKg REAL,
                    waistCm REAL,
                    activityLevel TEXT NOT NULL,
                    goalType TEXT NOT NULL,
                    dietaryPreference TEXT NOT NULL,
                    hasEatingDisorderHistory INTEGER NOT NULL,
                    neutralWellnessMode INTEGER NOT NULL,
                    medicalConstraints TEXT NOT NULL,
                    ifThenPlan TEXT NOT NULL,
                    clinicalDisclaimerAccepted INTEGER NOT NULL,
                    themeMode TEXT NOT NULL,
                    onboardingCompleted INTEGER NOT NULL,
                    createdAtEpochDay INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE meal_entries (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    dateEpochDay INTEGER NOT NULL,
                    mealType TEXT NOT NULL,
                    name TEXT NOT NULL,
                    portionGrams REAL NOT NULL,
                    householdMeasure TEXT NOT NULL,
                    caloriesKcal INTEGER NOT NULL,
                    proteinG REAL NOT NULL,
                    carbsG REAL NOT NULL,
                    fatG REAL NOT NULL,
                    fiberG REAL NOT NULL,
                    isUltraProcessed INTEGER NOT NULL,
                    isFavorite INTEGER NOT NULL,
                    aiEstimated INTEGER NOT NULL,
                    confidenceScore REAL,
                    uncertaintyPercent INTEGER,
                    userVerified INTEGER NOT NULL,
                    timestampMs INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE weight_entries (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    dateEpochDay INTEGER NOT NULL,
                    weightKg REAL NOT NULL,
                    waistCm REAL,
                    retentionNote TEXT NOT NULL,
                    timestampMs INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE daily_logs (
                    dateEpochDay INTEGER NOT NULL PRIMARY KEY,
                    waterMl INTEGER NOT NULL,
                    sleepHours REAL,
                    steps INTEGER NOT NULL,
                    resistanceTrainingDone INTEGER NOT NULL,
                    cardioMinutes INTEGER NOT NULL,
                    moodScore INTEGER,
                    hungerScore INTEGER,
                    stressScore INTEGER,
                    notes TEXT NOT NULL
                )
                """.trimIndent()
            )

            // Seed v1 rows including a weight entry with waistCm (backfilled into waist_entries in v4->v5)
            sqlite.execSQL(
                """
                INSERT INTO user_profile (
                    id, displayName, age, biologicalSex, heightCm, startWeightKg, currentWeightKg,
                    targetWeightKg, waistCm, activityLevel, goalType, dietaryPreference,
                    hasEatingDisorderHistory, neutralWellnessMode, medicalConstraints, ifThenPlan,
                    clinicalDisclaimerAccepted, themeMode, onboardingCompleted, createdAtEpochDay
                ) VALUES (
                    1, 'Camille', 32, 'FEMALE', 168.0, 72.0, 70.5,
                    66.0, 82.0, 'LIGHT', 'GENTLE_LOSS', 'MEDITERRANEAN',
                    1, 1, '', 'SI fatigue ALORS marche 10 min',
                    1, 'DARK', 1, 20000
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO weight_entries (dateEpochDay, weightKg, waistCm, retentionNote, timestampMs)
                VALUES (20000, 70.5, 82.0, 'Matin', 1700000000000)
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO daily_logs (
                    dateEpochDay, waterMl, sleepHours, steps, resistanceTrainingDone,
                    cardioMinutes, moodScore, hungerScore, stressScore, notes
                ) VALUES (20000, 1750, 7.5, 6500, 1, 25, 4, 3, 2, 'Bonne journée')
                """.trimIndent()
            )
            sqlite.version = 1
        }

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6
            )
            .allowMainThreadQueries()
            .build()

        try {
            val profile = migratedDb.userProfileDao().getProfileOnce()
            assertNotNull("User profile must survive v1->v6 migration", profile)
            assertEquals("Camille", profile!!.displayName)
            assertTrue("ED history must be preserved across migrations", profile.hasEatingDisorderHistory)
            assertTrue("Neutral wellness mode must be preserved across migrations", profile.neutralWellnessMode)
            assertEquals("fr", profile.appLanguage)
            assertEquals(400, profile.customDeficitKcal)

            val log = migratedDb.dailyLogDao().getLogByDay(20000L)
            assertNotNull("Daily log must survive v1->v6 migration", log)
            assertEquals(1750, log!!.waterMl)
            assertEquals("MANUAL", log.activitySource)

            val waists = migratedDb.waistEntryDao().observeAllWaists().first()
            assertEquals("v4->v5 must backfill existing waistCm into waist_entries", 1, waists.size)
            assertEquals(82.0, waists.first().waistCm, 0.01)
            assertEquals(20000L, waists.first().dateEpochDay)

            // v5->v6 must create empty, queryable food_catalog_cache table
            assertEquals(0, migratedDb.foodCatalogDao().countBySource("CIQUAL_ANSES"))
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }
}
