package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScientificEngineTest {

    @Test
    fun mifflinStJeor_calculatesExpectedBaselineAndUncertainty() {
        // Male, 80 kg, 180 cm, 30 yrs: 10*80 + 6.25*180 - 5*30 + 5 = 800 + 1125 - 150 + 5 = 1780
        val male = ScientificEngine.calculateBmrMifflinStJeor(80.0, 180.0, 30, BiologicalSex.MALE)
        assertEquals(1780, male.bmrKcal)
        assertEquals(10, male.marginPercent)
        assertTrue(male.lowKcal < male.bmrKcal && male.highKcal > male.bmrKcal)

        // Female, 65 kg, 165 cm, 35 yrs: 650 + 1031.25 - 175 - 161 = 1345.25 -> 1345
        val female = ScientificEngine.calculateBmrMifflinStJeor(65.0, 165.0, 35, BiologicalSex.FEMALE)
        assertEquals(1345, female.bmrKcal)

        // Neutral widens margin to 12%
        val neutral = ScientificEngine.calculateBmrMifflinStJeor(70.0, 170.0, 35, BiologicalSex.NEUTRAL)
        assertEquals(12, neutral.marginPercent)
    }

    @Test
    fun emaSmoothing_filtersSingleDayWaterSpike() {
        val weights = listOf(
            WeightEntry(dateEpochDay = 100, weightKg = 80.0),
            WeightEntry(dateEpochDay = 101, weightKg = 80.0),
            WeightEntry(dateEpochDay = 102, weightKg = 81.6) // +1.6 kg water spike
        )
        val smoothed = ScientificEngine.calculateSmoothedWeights(weights, alpha = 0.25)
        assertEquals(3, smoothed.size)
        // EMA on day 102: 0.25 * 81.6 + 0.75 * 80.0 = 80.4
        assertEquals(80.4, smoothed.last().emaWeightKg, 0.05)
        assertTrue(smoothed.last().emaWeightKg < smoothed.last().rawWeightKg)
    }

    @Test
    fun safetyFloor_enforcedForLowBmiAndEatingDisorderHistory() {
        val tcaProfile = UserProfile(
            age = 28,
            biologicalSex = BiologicalSex.FEMALE,
            heightCm = 165.0,
            currentWeightKg = 68.0,
            goalType = GoalType.MODERATE_LOSS,
            hasEatingDisorderHistory = true,
            neutralWellnessMode = true
        )
        val tcaState = ScientificEngine.calculateAdaptiveTdee(tcaProfile, emptyList(), emptyList())
        assertEquals(0, tcaState.plannedDeficitKcal)
        assertTrue(tcaState.safetyFloorApplied)

        val lowBmiProfile = UserProfile(
            age = 25,
            biologicalSex = BiologicalSex.FEMALE,
            heightCm = 170.0,
            currentWeightKg = 50.0, // BMI ~17.3
            goalType = GoalType.MODERATE_LOSS
        )
        val lowBmiState = ScientificEngine.calculateAdaptiveTdee(lowBmiProfile, emptyList(), emptyList())
        assertEquals(0, lowBmiState.plannedDeficitKcal)
        val alerts = ScientificEngine.evaluateSafetyGuardrails(lowBmiProfile, emptyList(), lowBmiState)
        assertTrue(alerts.any { it.severity == AlertSeverity.CRITICAL })
    }

    @Test
    fun adaptiveTdee_calibratesFromRealIntakeAndWeightTrend() {
        val profile = UserProfile(
            age = 35,
            biologicalSex = BiologicalSex.MALE,
            heightCm = 178.0,
            currentWeightKg = 85.0,
            activityLevel = ActivityLevel.LIGHT,
            goalType = GoalType.MODERATE_LOSS
        )
        // 22 days of eating 2000 kcal/day and losing 1.5 kg total (EMA ~1.1-1.3 kg)
        // Expected retroactive TDEE > 2350 kcal
        val weights = (0L..21L).map { day ->
            WeightEntry(dateEpochDay = 1000L + day, weightKg = 85.0 - (day * 0.07))
        }
        val meals = (0L..21L).map { day ->
            MealEntry(
                dateEpochDay = 1000L + day,
                mealType = MealType.LUNCH,
                name = "Repas test",
                portionGrams = 500.0,
                caloriesKcal = 2000,
                proteinG = 140.0,
                carbsG = 180.0,
                fatG = 70.0,
                fiberG = 30.0
            )
        }
        val state = ScientificEngine.calculateAdaptiveTdee(profile, weights, meals)
        assertEquals(TdeeConfidence.ADAPTIVE_CALIBRATED, state.confidence)
        assertEquals(6, state.uncertaintyPercent)
        assertTrue(state.estimatedTdeeKcal in 2100..2800)
        assertTrue(state.recommendedTargetKcal >= 1500)
    }

    @Test
    fun plateauDetection_flagsFlatTrendWithFactualHypotheses_evenWhenChartWindowIs7Days() {
        val profile = UserProfile(
            age = 40,
            biologicalSex = BiologicalSex.FEMALE,
            heightCm = 165.0,
            currentWeightKg = 74.0,
            activityLevel = ActivityLevel.MODERATE,
            goalType = GoalType.MODERATE_LOSS
        )
        val weights = (0L..16L).map { day ->
            WeightEntry(dateEpochDay = 500L + day, weightKg = 74.0 + if (day % 2L == 0L) 0.1 else -0.1)
        }
        // Compute adaptive target first, then log adherent daily intakes near targetKcal
        val baselineMeals = (0L..16L).map { day ->
            MealEntry(
                dateEpochDay = 500L + day,
                mealType = MealType.DINNER,
                name = "Journal",
                portionGrams = 400.0,
                caloriesKcal = 1750,
                proteinG = 110.0,
                carbsG = 150.0,
                fatG = 50.0,
                fiberG = 28.0
            )
        }
        val adaptive = ScientificEngine.calculateAdaptiveTdee(profile, weights, baselineMeals)
        val adherentMeals = (0L..16L).map { day ->
            MealEntry(
                dateEpochDay = 500L + day,
                mealType = MealType.DINNER,
                name = "Journal adhérent",
                portionGrams = 400.0,
                caloriesKcal = adaptive.recommendedTargetKcal + if (day % 2L == 0L) 40 else -40,
                proteinG = 110.0,
                carbsG = 150.0,
                fatG = 50.0,
                fiberG = 28.0
            )
        }
        val logs = (0L..16L).map { day ->
            DailyLog(dateEpochDay = 500L + day, waterMl = 2000, sleepHours = 6.2, steps = 4800)
        }
        // Pass windowDays = 7 (default Home chart filter): plateau must STILL be detected on the dedicated 21d window
        val analysis = ScientificEngine.analyzeTrendsAndPlateau(
            profile = profile,
            weights = weights,
            meals = adherentMeals,
            dailyLogs = logs,
            adaptiveState = adaptive,
            windowDays = 7,
            todayEpochDay = 516L
        )
        assertTrue("Expected plateau detected even when chart windowDays == 7", analysis.isPlateauDetected)
        assertEquals(7, analysis.windowDays)
        assertTrue(analysis.factualHypotheses.size >= 3)
        assertNotNull(analysis.avgDailyCalories)
        assertFalse(analysis.actionableAdjustments.isEmpty())
    }

    @Test
    fun plateauDetection_rejectsFlatTrendWhenAdherenceBelowThreshold() {
        val profile = UserProfile(
            age = 40,
            biologicalSex = BiologicalSex.FEMALE,
            heightCm = 165.0,
            currentWeightKg = 74.0,
            activityLevel = ActivityLevel.MODERATE,
            goalType = GoalType.MODERATE_LOSS,
            appLanguage = AppLanguage.FR
        )
        val weights = (0L..16L).map { day ->
            WeightEntry(dateEpochDay = 500L + day, weightKg = 74.0 + if (day % 2L == 0L) 0.1 else -0.1)
        }
        val probeAdaptive = ScientificEngine.calculateAdaptiveTdee(profile, weights, emptyList())
        // Only 5 out of 17 days (~29%) are within target tolerance; remaining 12 days are +450 kcal above target
        val lowAdherenceMeals = (0L..16L).map { day ->
            val kcal = if (day < 5L) probeAdaptive.recommendedTargetKcal else probeAdaptive.recommendedTargetKcal + 450
            MealEntry(
                dateEpochDay = 500L + day,
                mealType = MealType.DINNER,
                name = "Journal irrégulier",
                portionGrams = 450.0,
                caloriesKcal = kcal,
                proteinG = 100.0,
                carbsG = 180.0,
                fatG = 60.0,
                fiberG = 22.0
            )
        }
        val adaptive = ScientificEngine.calculateAdaptiveTdee(profile, weights, lowAdherenceMeals)
        val analysis = ScientificEngine.analyzeTrendsAndPlateau(
            profile = profile,
            weights = weights,
            meals = lowAdherenceMeals,
            dailyLogs = emptyList(),
            adaptiveState = adaptive,
            windowDays = 30,
            todayEpochDay = 516L
        )
        assertFalse("Low adherence must not trigger a false plateau", analysis.isPlateauDetected)
        assertTrue((analysis.adherencePercent ?: 100) < ScientificEngine.PLATEAU_MIN_ADHERENCE_PERCENT)
        assertTrue(analysis.factualHypotheses.any { it.contains("adhérence", ignoreCase = true) })
    }

    @Test
    fun plateauDetection_rejectsShortWeightSpanOrInsufficientLoggedMealDays() {
        val profile = UserProfile(
            age = 34,
            biologicalSex = BiologicalSex.MALE,
            heightCm = 178.0,
            currentWeightKg = 84.0,
            activityLevel = ActivityLevel.MODERATE,
            goalType = GoalType.MODERATE_LOSS,
            appLanguage = AppLanguage.EN
        )
        val adaptive = ScientificEngine.calculateAdaptiveTdee(profile, emptyList(), emptyList())

        // Case 1: Only 10-day weight span (< 14 days minimum) with 100% adherence -> no plateau
        val shortWeights = (0L..10L).map { day ->
            WeightEntry(dateEpochDay = 600L + day, weightKg = 84.0)
        }
        val adherentShortMeals = (0L..10L).map { day ->
            MealEntry(
                dateEpochDay = 600L + day,
                mealType = MealType.LUNCH,
                name = "Adherent meal",
                portionGrams = 400.0,
                caloriesKcal = adaptive.recommendedTargetKcal,
                proteinG = 140.0,
                carbsG = 180.0,
                fatG = 60.0,
                fiberG = 30.0
            )
        }
        val shortSpanAnalysis = ScientificEngine.analyzeTrendsAndPlateau(
            profile = profile,
            weights = shortWeights,
            meals = adherentShortMeals,
            dailyLogs = emptyList(),
            adaptiveState = adaptive,
            windowDays = 30,
            todayEpochDay = 610L
        )
        assertFalse("Weight span < 14 days must not flag plateau", shortSpanAnalysis.isPlateauDetected)

        // Case 2: 17-day weight span, 100% adherence on only 5 meal days (< 7 days minimum) -> no plateau
        val fullWeights = (0L..16L).map { day ->
            WeightEntry(dateEpochDay = 700L + day, weightKg = 84.0)
        }
        val sparseMeals = (0L..4L).map { day ->
            MealEntry(
                dateEpochDay = 712L + day,
                mealType = MealType.LUNCH,
                name = "Sparse meal",
                portionGrams = 400.0,
                caloriesKcal = adaptive.recommendedTargetKcal,
                proteinG = 140.0,
                carbsG = 180.0,
                fatG = 60.0,
                fiberG = 30.0
            )
        }
        val sparseMealsAnalysis = ScientificEngine.analyzeTrendsAndPlateau(
            profile = profile,
            weights = fullWeights,
            meals = sparseMeals,
            dailyLogs = emptyList(),
            adaptiveState = adaptive,
            windowDays = 30,
            todayEpochDay = 716L
        )
        assertFalse("< 7 logged meal days must not flag plateau", sparseMealsAnalysis.isPlateauDetected)
    }

    @Test
    fun adaptiveTdee_excludesIncompleteDaysBelowHalfBmrAndImplausibleSpikes() {
        val profile = UserProfile(
            age = 30,
            biologicalSex = BiologicalSex.MALE,
            heightCm = 180.0,
            currentWeightKg = 80.0, // BMR = 1780 kcal -> minValid = 890 kcal, maxValid = 7120 kcal
            activityLevel = ActivityLevel.LIGHT,
            goalType = GoalType.MODERATE_LOSS
        )
        assertEquals(890, ScientificEngine.minValidDailyIntakeKcal(1780))
        assertEquals(7120, ScientificEngine.maxValidDailyIntakeKcal(1780))

        val weights = (0L..16L).map { day ->
            WeightEntry(dateEpochDay = 2000L + day, weightKg = 80.0 - (day * 0.04))
        }
        val completeMeals = (0L..9L).map { day ->
            MealEntry(
                dateEpochDay = 2000L + day,
                mealType = MealType.LUNCH,
                name = "Journée complète",
                portionGrams = 500.0,
                caloriesKcal = 2000,
                proteinG = 140.0,
                carbsG = 190.0,
                fatG = 65.0,
                fiberG = 28.0
            )
        }
        // 6 incomplete days at 700 kcal (< 50% BMR, previously slipped past >= 600) + 1 typo spike at 9500 kcal
        val noisyMeals = completeMeals + (10L..15L).map { day ->
            MealEntry(
                dateEpochDay = 2000L + day,
                mealType = MealType.BREAKFAST,
                name = "Journée incomplète",
                portionGrams = 200.0,
                caloriesKcal = 700,
                proteinG = 35.0,
                carbsG = 80.0,
                fatG = 20.0,
                fiberG = 8.0
            )
        } + MealEntry(
            dateEpochDay = 2016L,
            mealType = MealType.DINNER,
            name = "Erreur de saisie",
            portionGrams = 500.0,
            caloriesKcal = 9500,
            proteinG = 100.0,
            carbsG = 200.0,
            fatG = 80.0,
            fiberG = 10.0
        )

        val cleanState = ScientificEngine.calculateAdaptiveTdee(profile, weights, completeMeals)
        val noisyState = ScientificEngine.calculateAdaptiveTdee(profile, weights, noisyMeals)

        assertEquals(10, noisyState.dataDaysUsed)
        assertEquals(
            "Incomplete days (< 50% BMR) and spikes (> 4x BMR) must not skew adaptive TDEE",
            cleanState.estimatedTdeeKcal,
            noisyState.estimatedTdeeKcal
        )
    }

    @Test
    fun rapidWeightLossAlert_thresholdMatchesMessageInFrAndEn() {
        val profileFr = UserProfile(
            age = 32,
            biologicalSex = BiologicalSex.FEMALE,
            heightCm = 168.0,
            currentWeightKg = 70.0,
            goalType = GoalType.MODERATE_LOSS,
            appLanguage = AppLanguage.FR
        )
        val adaptiveFr = ScientificEngine.calculateAdaptiveTdee(profileFr, emptyList(), emptyList())

        // 1.1% / week over 14 days (above aligned 1.0% threshold, below old 1.2% mismatch)
        val rapidSmoothed = listOf(
            SmoothedWeightPoint(dateEpochDay = 1000L, rawWeightKg = 70.0, emaWeightKg = 70.0, sevenDayAvgKg = 70.0),
            SmoothedWeightPoint(dateEpochDay = 1014L, rawWeightKg = 68.46, emaWeightKg = 68.46, sevenDayAvgKg = 68.46)
        )
        val frAlerts = ScientificEngine.evaluateSafetyGuardrails(profileFr, rapidSmoothed, adaptiveFr)
        val frRapid = frAlerts.firstOrNull { it.severity == AlertSeverity.WARNING && it.title.contains("Perte rapide") }
        assertNotNull("Pace > 1.0%/wk must trigger FR rapid weight loss warning", frRapid)
        assertTrue("FR alert message must reference 1,0 %/sem", frRapid!!.message.contains("1,0 %/sem"))

        val profileEn = profileFr.copy(appLanguage = AppLanguage.EN)
        val enAlerts = ScientificEngine.evaluateSafetyGuardrails(profileEn, rapidSmoothed, adaptiveFr)
        val enRapid = enAlerts.firstOrNull { it.severity == AlertSeverity.WARNING && it.title.contains("Rapid weight loss") }
        assertNotNull("Pace > 1.0%/wk must trigger EN rapid weight loss warning", enRapid)
        assertTrue("EN alert message must reference 1.0%/week", enRapid!!.message.contains("1.0%/week"))

        val profileEs = profileFr.copy(appLanguage = AppLanguage.ES)
        val esAlerts = ScientificEngine.evaluateSafetyGuardrails(profileEs, rapidSmoothed, adaptiveFr)
        val esRapid = esAlerts.firstOrNull { it.severity == AlertSeverity.WARNING && it.title.contains("Pérdida rápida") }
        assertNotNull("Pace > 1.0%/wk must trigger ES rapid weight loss warning", esRapid)
        assertTrue("ES alert message must reference 1,0%/semana", esRapid!!.message.contains("1,0%/semana"))

        // 0.85% / week over 14 days (below 1.0% threshold) -> no warning
        val safeSmoothed = listOf(
            SmoothedWeightPoint(dateEpochDay = 1000L, rawWeightKg = 70.0, emaWeightKg = 70.0, sevenDayAvgKg = 70.0),
            SmoothedWeightPoint(dateEpochDay = 1014L, rawWeightKg = 68.81, emaWeightKg = 68.81, sevenDayAvgKg = 68.81)
        )
        val safeAlerts = ScientificEngine.evaluateSafetyGuardrails(profileFr, safeSmoothed, adaptiveFr)
        assertTrue(
            "Pace <= 1.0%/wk must not trigger rapid weight loss warning",
            safeAlerts.none { it.title.contains("Perte rapide") }
        )
    }

    @Test
    fun atwaterConsistencyCheck_flagsDeviationAbove15PercentAndAcceptsAlignedMacros() {
        // 4*30 + 4*40 + 9*15 = 120 + 160 + 135 = 415 kcal
        val aligned = ScientificEngine.checkAtwaterConsistency(
            caloriesKcal = 420,
            proteinG = 30.0,
            carbsG = 40.0,
            fatG = 15.0
        )
        assertEquals(415, aligned.atwaterKcal)
        assertFalse("1% deviation should be accepted", aligned.isInconsistent)

        // 4*30 + 4*50 + 9*20 = 120 + 200 + 180 = 500 kcal vs 350 kcal -> 30% deviation
        val mismatched = ScientificEngine.checkAtwaterConsistency(
            caloriesKcal = 350,
            proteinG = 30.0,
            carbsG = 50.0,
            fatG = 20.0
        )
        assertEquals(500, mismatched.atwaterKcal)
        assertEquals(30, mismatched.deviationPercent)
        assertTrue("> 15% deviation must be flagged for recalculation", mismatched.isInconsistent)

        // All-zero macros with 200 kcal entered -> flagged
        val zeroMacros = ScientificEngine.checkAtwaterConsistency(
            caloriesKcal = 200,
            proteinG = 0.0,
            carbsG = 0.0,
            fatG = 0.0
        )
        assertEquals(0, zeroMacros.atwaterKcal)
        assertTrue("Non-trivial kcal with 0g macros must be flagged", zeroMacros.isInconsistent)
    }

    @Test
    fun plateauAnalysis_honorsConfirmedNeutralExitAndExcludesIncompleteDaysBelowHalfBmr() {
        val profile = UserProfile(
            age = 30,
            biologicalSex = BiologicalSex.MALE,
            heightCm = 180.0,
            currentWeightKg = 80.0, // BMR = 1780 -> minValid = 890 kcal
            activityLevel = ActivityLevel.MODERATE,
            goalType = GoalType.MODERATE_LOSS,
            hasEatingDisorderHistory = true,
            neutralWellnessMode = false // explicitly confirmed exit
        )
        val weights = (0L..16L).map { day ->
            WeightEntry(dateEpochDay = 900L + day, weightKg = 80.0)
        }
        val baseAdaptive = ScientificEngine.calculateAdaptiveTdee(profile, weights, emptyList())
        // 10 complete adherent days + 7 incomplete days at 700 kcal (< 50% BMR = 890 kcal)
        val meals = (0L..9L).map { day ->
            MealEntry(
                dateEpochDay = 900L + day,
                mealType = MealType.DINNER,
                name = "Complet adhérent",
                portionGrams = 500.0,
                caloriesKcal = baseAdaptive.recommendedTargetKcal,
                proteinG = 140.0,
                carbsG = 180.0,
                fatG = 60.0,
                fiberG = 30.0
            )
        } + (10L..16L).map { day ->
            MealEntry(
                dateEpochDay = 900L + day,
                mealType = MealType.BREAKFAST,
                name = "Journée incomplète",
                portionGrams = 200.0,
                caloriesKcal = 700,
                proteinG = 30.0,
                carbsG = 80.0,
                fatG = 20.0,
                fiberG = 8.0
            )
        }
        val adaptive = ScientificEngine.calculateAdaptiveTdee(profile, weights, meals)
        val analysis = ScientificEngine.analyzeTrendsAndPlateau(
            profile = profile,
            weights = weights,
            meals = meals,
            dailyLogs = emptyList(),
            adaptiveState = adaptive,
            windowDays = 21,
            todayEpochDay = 916L
        )

        assertTrue(
            "Plateau must be evaluated when neutralWellnessMode is false even if hasEatingDisorderHistory is preserved",
            analysis.isPlateauDetected
        )
        assertEquals(
            "Incomplete 700 kcal days (< 50% BMR) must be excluded from avgDailyCalories",
            baseAdaptive.recommendedTargetKcal,
            analysis.avgDailyCalories
        )
    }
}
