package com.example.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

data class AtwaterCheckResult(
    val atwaterKcal: Int,
    val enteredKcal: Int,
    val absDiffKcal: Int,
    val deviationPercent: Int,
    val isInconsistent: Boolean
)

/**
 * Pure deterministic calculation engine for BMR, Adaptive TDEE, measurable deficit difficulty,
 * EMA weight smoothing, safety guardrails, Atwater consistency checks, and trend analysis.
 */
object ScientificEngine {

    private const val KCAL_PER_KG_TISSUE = 7700.0
    private const val MAX_CUSTOM_DEFICIT_KCAL = 900
    private const val FEMALE_NEUTRAL_FLOOR_KCAL = 1200
    private const val MALE_FLOOR_KCAL = 1500
    private const val DEFAULT_EMA_ALPHA = 0.25
    const val RAPID_WEIGHT_LOSS_THRESHOLD_PCT = 1.0
    const val MIN_VALID_INTAKE_BMR_RATIO = 0.50
    const val MAX_VALID_INTAKE_BMR_RATIO = 4.0
    const val ATWATER_TOLERANCE_PERCENT = 15.0
    const val PLATEAU_WINDOW_DAYS = 21
    const val PLATEAU_MIN_SPAN_DAYS = 14L
    const val PLATEAU_MIN_LOGGED_MEAL_DAYS = 7
    const val PLATEAU_MIN_ADHERENCE_PERCENT = 70

    fun minValidDailyIntakeKcal(bmrKcal: Int): Int =
        (bmrKcal * MIN_VALID_INTAKE_BMR_RATIO).roundToInt().coerceAtLeast(500)

    fun maxValidDailyIntakeKcal(bmrKcal: Int): Int =
        (bmrKcal * MAX_VALID_INTAKE_BMR_RATIO).roundToInt()

    /**
     * Deterministic Atwater consistency check: 4*P + 4*C + 9*F vs entered/estimated kcal.
     * Flags discrepancies exceeding [tolerancePercent] (default 15%) when the absolute gap is >= 15 kcal
     * (or when macros sum to 0 kcal while entered energy is >= 30 kcal).
     */
    fun checkAtwaterConsistency(
        caloriesKcal: Int,
        proteinG: Double,
        carbsG: Double,
        fatG: Double,
        tolerancePercent: Double = ATWATER_TOLERANCE_PERCENT
    ): AtwaterCheckResult {
        val safeKcal = max(0, caloriesKcal)
        val safeP = proteinG.coerceAtLeast(0.0)
        val safeC = carbsG.coerceAtLeast(0.0)
        val safeF = fatG.coerceAtLeast(0.0)
        val atwaterKcal = (4.0 * safeP + 4.0 * safeC + 9.0 * safeF).roundToInt()
        val absDiff = abs(safeKcal - atwaterKcal)
        val deviationPct = when {
            atwaterKcal > 0 -> ((absDiff.toDouble() / atwaterKcal.toDouble()) * 100.0).roundToInt()
            safeKcal > 0 -> 100
            else -> 0
        }
        val isInconsistent = when {
            atwaterKcal > 0 -> deviationPct > tolerancePercent && absDiff >= 15
            safeKcal >= 30 -> true
            else -> false
        }
        return AtwaterCheckResult(
            atwaterKcal = atwaterKcal,
            enteredKcal = safeKcal,
            absDiffKcal = absDiff,
            deviationPercent = deviationPct,
            isInconsistent = isInconsistent
        )
    }

    fun classifyDeficitDifficulty(deficitKcal: Int): DeficitDifficulty = when {
        deficitKcal <= 0 -> DeficitDifficulty.MAINTENANCE
        deficitKcal <= 350 -> DeficitDifficulty.EASY_SUSTAINABLE
        deficitKcal <= 550 -> DeficitDifficulty.MODERATE
        deficitKcal <= 750 -> DeficitDifficulty.DIFFICULT
        else -> DeficitDifficulty.VERY_STRICT
    }

    fun estimatedWeeklyLossKg(deficitKcal: Int): Double {
        if (deficitKcal <= 0) return 0.0
        val raw = (deficitKcal * 7.0) / KCAL_PER_KG_TISSUE
        return (raw * 100.0).roundToInt() / 100.0
    }

    fun effectivePalMultiplier(activityLevel: ActivityLevel, weeklyWorkoutSessions: Int): Double {
        val sessionsBonus = weeklyWorkoutSessions.coerceIn(0, 7) * 0.03
        return (activityLevel.palMultiplier + sessionsBonus).coerceIn(1.15, 2.15)
    }

    fun calculateBmrMifflinStJeor(
        weightKg: Double,
        heightCm: Double,
        age: Int,
        sex: BiologicalSex
    ): BmrEstimate {
        val safeWeight = weightKg.coerceIn(30.0, 300.0)
        val safeHeight = heightCm.coerceIn(120.0, 230.0)
        val safeAge = age.coerceIn(18, 100)

        val sexConstant = when (sex) {
            BiologicalSex.MALE -> 5.0
            BiologicalSex.FEMALE -> -161.0
            BiologicalSex.NEUTRAL -> -78.0
        }
        val rawBmr = (10.0 * safeWeight) + (6.25 * safeHeight) - (5.0 * safeAge) + sexConstant
        val bmr = max(850, rawBmr.roundToInt())
        val marginPct = if (sex == BiologicalSex.NEUTRAL) 12 else 10
        val low = (bmr * (1.0 - marginPct / 100.0)).roundToInt()
        val high = (bmr * (1.0 + marginPct / 100.0)).roundToInt()
        return BmrEstimate(bmrKcal = bmr, lowKcal = low, highKcal = high, marginPercent = marginPct)
    }

    fun calculateBmi(weightKg: Double, heightCm: Double): Double {
        val heightM = (heightCm.coerceIn(120.0, 230.0)) / 100.0
        return weightKg.coerceIn(30.0, 300.0) / heightM.pow(2)
    }

    fun calculateSmoothedWeights(
        entries: List<WeightEntry>,
        alpha: Double = DEFAULT_EMA_ALPHA
    ): List<SmoothedWeightPoint> {
        if (entries.isEmpty()) return emptyList()
        val clampedAlpha = alpha.coerceIn(0.05, 0.9)
        val sortedByDay = entries
            .groupBy { it.dateEpochDay }
            .mapValues { (_, list) -> list.maxBy { it.timestampMs } }
            .values
            .sortedBy { it.dateEpochDay }

        val result = mutableListOf<SmoothedWeightPoint>()
        var currentEma = sortedByDay.first().weightKg

        for (index in sortedByDay.indices) {
            val item = sortedByDay[index]
            currentEma = if (index == 0) {
                item.weightKg
            } else {
                val deltaDays = (item.dateEpochDay - sortedByDay[index - 1].dateEpochDay).coerceIn(1L, 14L)
                val effectiveAlpha = 1.0 - (1.0 - clampedAlpha).pow(deltaDays.toDouble())
                effectiveAlpha * item.weightKg + (1.0 - effectiveAlpha) * currentEma
            }
            val windowStartDay = item.dateEpochDay - 6L
            val windowWeights = sortedByDay
                .filter { it.dateEpochDay in windowStartDay..item.dateEpochDay }
                .map { it.weightKg }
            val sevenDayAvg = if (windowWeights.isNotEmpty()) windowWeights.average() else item.weightKg
            result.add(
                SmoothedWeightPoint(
                    dateEpochDay = item.dateEpochDay,
                    rawWeightKg = item.weightKg,
                    emaWeightKg = round1(currentEma),
                    sevenDayAvgKg = round1(sevenDayAvg)
                )
            )
        }
        return result
    }

    fun calculateAdaptiveTdee(
        profile: UserProfile,
        weights: List<WeightEntry>,
        meals: List<MealEntry>
    ): AdaptiveTDEEState {
        val smoothed = calculateSmoothedWeights(weights)
        val latestWeight = smoothed.lastOrNull()?.emaWeightKg ?: profile.currentWeightKg
        val bmr = calculateBmrMifflinStJeor(
            weightKg = latestWeight,
            heightCm = profile.heightCm,
            age = profile.age,
            sex = profile.biologicalSex
        )
        val pal = effectivePalMultiplier(profile.activityLevel, profile.weeklyWorkoutSessions)
        val baselineTdee = (bmr.bmrKcal * pal).roundToInt()

        // Exclude clearly incomplete days (< 50% BMR) and implausible entry spikes (> 4x BMR)
        val minValidIntakeKcal = minValidDailyIntakeKcal(bmr.bmrKcal)
        val maxValidIntakeKcal = maxValidDailyIntakeKcal(bmr.bmrKcal)
        val dailyKcalMap = meals
            .groupBy { it.dateEpochDay }
            .mapValues { (_, dayMeals) -> dayMeals.sumOf { it.caloriesKcal } }
            .filterValues { it in minValidIntakeKcal..maxValidIntakeKcal }

        val isEn = profile.appLanguage == AppLanguage.EN
        var estimatedTdee = baselineTdee
        var confidence = TdeeConfidence.ESTIMATED_EQUATION
        var uncertaintyPct = if (profile.biologicalSex == BiologicalSex.NEUTRAL) 14 else 12
        var dataDaysUsed = dailyKcalMap.size
        var methodExplanation = if (isEn) {
            "Mifflin-St Jeor × activity (${profile.activityLevel.label(profile.appLanguage)}, ${profile.weeklyWorkoutSessions} workout(s)/wk)."
        } else {
            "Mifflin-St Jeor × activité (${profile.activityLevel.label(profile.appLanguage)}, ${profile.weeklyWorkoutSessions} séance(s)/sem)."
        }

        if (smoothed.size >= 2 && dailyKcalMap.size >= 7) {
            val latestPoint = smoothed.last()
            val windowEnd = latestPoint.dateEpochDay
            val windowStart = windowEnd - 28L
            val windowWeights = smoothed.filter { it.dateEpochDay in windowStart..windowEnd }
            val firstPoint = windowWeights.firstOrNull()
            val spanDays = if (firstPoint != null) (latestPoint.dateEpochDay - firstPoint.dateEpochDay) else 0L

            val windowIntakeDays = dailyKcalMap.filterKeys { it in (firstPoint?.dateEpochDay ?: windowStart)..windowEnd }
            dataDaysUsed = windowIntakeDays.size

            if (firstPoint != null && spanDays >= 7L && windowIntakeDays.size >= 7) {
                val avgIntake = windowIntakeDays.values.average()
                val deltaWeightKg = latestPoint.emaWeightKg - firstPoint.emaWeightKg
                val retroactiveRaw = avgIntake - ((deltaWeightKg * KCAL_PER_KG_TISSUE) / spanDays.toDouble())
                val clampedRetro = retroactiveRaw.coerceIn(bmr.bmrKcal * 1.05, bmr.bmrKcal * 2.50)

                val blendWeight = min(0.85, windowIntakeDays.size.toDouble() / 21.0)
                estimatedTdee = ((1.0 - blendWeight) * baselineTdee + blendWeight * clampedRetro).roundToInt()

                if (windowIntakeDays.size >= 21 && spanDays >= 18) {
                    confidence = TdeeConfidence.ADAPTIVE_CALIBRATED
                    uncertaintyPct = 6
                    methodExplanation = if (isEn) {
                        "Calibrated on ${windowIntakeDays.size} meal days and $spanDays EMA days (${LocaleFormatters.formatSigned1(deltaWeightKg, profile.appLanguage)} kg)."
                    } else {
                        "Calibré sur ${windowIntakeDays.size} jours de repas et $spanDays jours EMA (${LocaleFormatters.formatSigned1(deltaWeightKg, profile.appLanguage)} kg)."
                    }
                } else {
                    confidence = TdeeConfidence.CALIBRATING
                    uncertaintyPct = 9
                    methodExplanation = if (isEn) {
                        "Hybrid calibration (${(blendWeight * 100).roundToInt()}% real data over ${windowIntakeDays.size}d)."
                    } else {
                        "Calibration hybride (${(blendWeight * 100).roundToInt()} % données réelles sur ${windowIntakeDays.size} j)."
                    }
                }
            }
        }

        val lowTdee = (estimatedTdee * (1.0 - uncertaintyPct / 100.0)).roundToInt()
        val highTdee = (estimatedTdee * (1.0 + uncertaintyPct / 100.0)).roundToInt()

        val bmi = calculateBmi(latestWeight, profile.heightCm)
        val effectiveNeutral = profile.neutralWellnessMode || profile.goalType == GoalType.WELLNESS_NEUTRAL
        val sexFloorKcal = when (profile.biologicalSex) {
            BiologicalSex.MALE -> MALE_FLOOR_KCAL
            BiologicalSex.FEMALE, BiologicalSex.NEUTRAL -> FEMALE_NEUTRAL_FLOOR_KCAL
        }
        val bmrMinGuard = (bmr.bmrKcal * 0.90).roundToInt()
        val absoluteFloor = max(sexFloorKcal, bmrMinGuard)

        var safetyFloorApplied = false
        var safetyFloorReason: String? = null
        val targetKcal: Int
        val plannedDeficit: Int

        val desiredDeficit = when {
            effectiveNeutral || bmi < 18.5 || profile.goalType == GoalType.MAINTENANCE -> 0
            else -> profile.customDeficitKcal.coerceIn(0, MAX_CUSTOM_DEFICIT_KCAL)
        }

        when {
            effectiveNeutral -> {
                targetKcal = estimatedTdee
                plannedDeficit = 0
                safetyFloorApplied = true
                safetyFloorReason = if (isEn) {
                    "Neutral wellness mode active: no calorie deficit is imposed."
                } else {
                    "Mode bien-être neutre actif : aucun déficit calorique imposé."
                }
            }
            bmi < 18.5 -> {
                targetKcal = max(estimatedTdee, sexFloorKcal)
                plannedDeficit = 0
                safetyFloorApplied = true
                safetyFloorReason = if (isEn) {
                    "BMI < 18.5: calorie deficit disabled for safety. Clinical advice recommended."
                } else {
                    "IMC < 18,5 : déficit désactivé par sécurité. Avis médical recommandé."
                }
            }
            desiredDeficit == 0 -> {
                targetKcal = max(estimatedTdee, sexFloorKcal)
                plannedDeficit = 0
            }
            else -> {
                val proposedTarget = estimatedTdee - desiredDeficit

                if (proposedTarget < absoluteFloor) {
                    targetKcal = absoluteFloor
                    plannedDeficit = max(0, estimatedTdee - targetKcal)
                    safetyFloorApplied = true
                    safetyFloorReason = if (isEn) {
                        "Safety floor applied ($absoluteFloor kcal/day) to avoid excessive restriction."
                    } else {
                        "Plancher de sécurité appliqué ($absoluteFloor kcal/j) pour éviter une restriction excessive."
                    }
                } else {
                    targetKcal = proposedTarget
                    plannedDeficit = desiredDeficit
                }
            }
        }

        val heightM = profile.heightCm.coerceIn(120.0, 230.0) / 100.0
        val idealRefWeight = 24.9 * heightM * heightM
        val referenceWeightForProtein = if (bmi >= 30.0) {
            idealRefWeight + 0.4 * (latestWeight - idealRefWeight)
        } else {
            latestWeight
        }

        val inDeficit = plannedDeficit > 0
        val proteinLow = (referenceWeightForProtein * if (inDeficit) 1.5 else 1.2).roundToInt().coerceIn(55, 210)
        val proteinTarget = (referenceWeightForProtein * if (inDeficit) 1.75 else 1.4).roundToInt().coerceIn(60, 230)
        val proteinHigh = (referenceWeightForProtein * if (inDeficit) 2.0 else 1.6).roundToInt().coerceIn(70, 250)

        val fiberTarget = ((targetKcal / 1000.0) * 14.0).roundToInt().coerceIn(25, 45)
        val waterTarget = (((latestWeight * 32.0) / 250.0).roundToInt() * 250).coerceIn(1750, 3500)

        return AdaptiveTDEEState(
            bmrEstimate = bmr,
            baselineTdeeKcal = baselineTdee,
            estimatedTdeeKcal = estimatedTdee,
            uncertaintyLowKcal = lowTdee,
            uncertaintyHighKcal = highTdee,
            uncertaintyPercent = uncertaintyPct,
            confidence = confidence,
            dataDaysUsed = dataDaysUsed,
            methodExplanation = methodExplanation,
            recommendedTargetKcal = targetKcal,
            plannedDeficitKcal = plannedDeficit,
            estimatedWeeklyLossKg = estimatedWeeklyLossKg(plannedDeficit),
            deficitDifficulty = classifyDeficitDifficulty(plannedDeficit),
            safetyFloorApplied = safetyFloorApplied,
            safetyFloorReason = safetyFloorReason,
            safetyFloorKcal = absoluteFloor,
            proteinTargetG = proteinTarget,
            proteinRangeLowG = proteinLow,
            proteinRangeHighG = proteinHigh,
            fiberTargetG = fiberTarget,
            waterTargetMl = waterTarget,
            stepsTarget = profile.activityLevel.defaultSteps
        )
    }

    fun evaluateSafetyGuardrails(
        profile: UserProfile,
        smoothedWeights: List<SmoothedWeightPoint>,
        adaptiveState: AdaptiveTDEEState
    ): List<SafetyAlert> {
        val alerts = mutableListOf<SafetyAlert>()
        val isEn = profile.appLanguage == AppLanguage.EN
        val latestWeight = smoothedWeights.lastOrNull()?.emaWeightKg ?: profile.currentWeightKg
        val bmi = calculateBmi(latestWeight, profile.heightCm)

        if (profile.neutralWellnessMode) {
            alerts.add(
                SafetyAlert(
                    severity = AlertSeverity.INFO,
                    title = if (isEn) "Neutral wellness mode active" else "Mode bien-être neutre activé",
                    message = if (isEn) "Calorie deficit and scale pressure are hidden." else "Le déficit calorique et la pression de la balance sont masqués.",
                    recommendation = if (isEn) "Focus on regular meals, sleep, and gentle movement." else "Privilégiez régularité, sommeil et mouvement doux."
                )
            )
        } else if (profile.hasEatingDisorderHistory) {
            alerts.add(
                SafetyAlert(
                    severity = AlertSeverity.INFO,
                    title = if (isEn) "ED history noted — neutral mode available" else "Antécédent TCA conservé — mode neutre disponible",
                    message = if (isEn) {
                        "Calorie and weight figures are shown following your confirmation. Your ED history remains recorded for safety."
                    } else {
                        "Les chiffres de calories et de poids sont affichés suite à votre confirmation. Votre antécédent TCA reste enregistré par sécurité."
                    },
                    recommendation = if (isEn) {
                        "Re-enable Neutral Wellness Mode anytime in Goals & Profile, and consult a clinician if numbers feel stressful."
                    } else {
                        "Réactivez le Mode bien-être neutre à tout moment dans Objectifs & Profil, et consultez un professionnel si les chiffres deviennent pesants."
                    }
                )
            )
        }

        val isNeutralMode = profile.neutralWellnessMode
        if (bmi < 18.5) {
            alerts.add(
                if (isNeutralMode) {
                    SafetyAlert(
                        severity = AlertSeverity.CRITICAL,
                        title = if (isEn) "Important health check" else "Repère santé important",
                        message = if (isEn) {
                            "Your profile suggests seeking supportive medical guidance before making dietary changes."
                        } else {
                            "Votre profil indique un besoin de suivi médical attentif avant tout changement alimentaire."
                        },
                        recommendation = if (isEn) {
                            "Consult a physician or registered dietitian for personalized care."
                        } else {
                            "Consultez un médecin ou un diététicien pour un accompagnement bienveillant."
                        }
                    )
                } else {
                    SafetyAlert(
                        severity = AlertSeverity.CRITICAL,
                        title = if (isEn) {
                            "BMI below 18.5 (${LocaleFormatters.format1(bmi, profile.appLanguage)})"
                        } else {
                            "IMC inférieur à 18,5 (${LocaleFormatters.formatFr1(bmi)})"
                        },
                        message = if (isEn) "Weight loss is not recommended at this BMI." else "Une perte de poids n'est pas recommandée à ce niveau d'IMC.",
                        recommendation = if (isEn) "Consult a physician or registered dietitian for personalized guidance." else "Consultez un médecin ou un diététicien pour un bilan personnalisé."
                    )
                }
            )
        }
        if (!isNeutralMode && smoothedWeights.size >= 2) {
            val latest = smoothedWeights.last()
            val ref = smoothedWeights.firstOrNull { latest.dateEpochDay - it.dateEpochDay >= 14L }
                ?: smoothedWeights.first()
            val spanDays = (latest.dateEpochDay - ref.dateEpochDay).coerceAtLeast(1L)
            if (spanDays >= 14L) {
                val deltaKg = latest.emaWeightKg - ref.emaWeightKg
                if (deltaKg < 0) {
                    val weeklyLossKg = abs(deltaKg) / (spanDays / 7.0)
                    val weeklyLossPct = (weeklyLossKg / ref.emaWeightKg) * 100.0
                    if (weeklyLossPct > RAPID_WEIGHT_LOSS_THRESHOLD_PCT) {
                        val strings = if (isEn) EnglishStrings else FrenchStrings
                        alerts.add(
                            SafetyAlert(
                                severity = AlertSeverity.WARNING,
                                title = strings.rapidLossAlertTitle(weeklyLossPct),
                                message = strings.rapidLossAlertMessage(RAPID_WEIGHT_LOSS_THRESHOLD_PCT),
                                recommendation = strings.rapidLossAlertRecommendation
                            )
                        )
                    }
                }
            }
        }

        if (adaptiveState.safetyFloorApplied && !isNeutralMode && bmi >= 18.5 && adaptiveState.safetyFloorReason != null) {
            alerts.add(
                SafetyAlert(
                    severity = AlertSeverity.INFO,
                    title = if (isEn) "Calorie safety floor active" else "Plancher calorique de sécurité actif",
                    message = adaptiveState.safetyFloorReason,
                    recommendation = if (isEn) {
                        "Prefer increasing daily steps (NEAT) rather than cutting food further."
                    } else {
                        "Augmentez plutôt les pas quotidiens (NEAT) que de réduire davantage l'assiette."
                    }
                )
            )
        }

        return alerts
    }

    fun analyzeTrendsAndPlateau(
        profile: UserProfile,
        weights: List<WeightEntry>,
        meals: List<MealEntry>,
        dailyLogs: List<DailyLog>,
        adaptiveState: AdaptiveTDEEState,
        windowDays: Int,
        todayEpochDay: Long,
        plateauWindowDays: Int = PLATEAU_WINDOW_DAYS
    ): PlateauAnalysis {
        val startDay = todayEpochDay - windowDays.toLong() + 1L
        val smoothedAll = calculateSmoothedWeights(weights)
        val windowWeights = smoothedAll.filter { it.dateEpochDay in startDay..todayEpochDay }

        val mealsByDay = meals
            .filter { it.dateEpochDay in startDay..todayEpochDay }
            .groupBy { it.dateEpochDay }

        val minValidIntakeKcal = minValidDailyIntakeKcal(adaptiveState.bmrEstimate.bmrKcal)
        val maxValidIntakeKcal = maxValidDailyIntakeKcal(adaptiveState.bmrEstimate.bmrKcal)

        val validIntakeDays = mealsByDay.values
            .map { dayMeals -> dayMeals.sumOf { it.caloriesKcal } to dayMeals.sumOf { it.proteinG } }
            .filter { it.first in minValidIntakeKcal..maxValidIntakeKcal }

        val avgKcal = if (validIntakeDays.isNotEmpty()) validIntakeDays.map { it.first }.average().roundToInt() else null
        val avgProtein = if (validIntakeDays.isNotEmpty()) round1(validIntakeDays.map { it.second }.average()) else null

        val targetKcal = adaptiveState.recommendedTargetKcal
        val adherenceToleranceKcal = max(150, (targetKcal * 0.12).roundToInt())
        val adherentDays = validIntakeDays.count { (kcal, _) ->
            abs(kcal - targetKcal) <= adherenceToleranceKcal
        }
        val adherencePct = if (validIntakeDays.isNotEmpty()) {
            ((adherentDays.toDouble() / validIntakeDays.size.toDouble()) * 100.0).roundToInt()
        } else null

        val windowLogs = dailyLogs.filter { it.dateEpochDay in startDay..todayEpochDay }
        val sleepValues = windowLogs.mapNotNull { it.sleepHours }
        val avgSleep = if (sleepValues.isNotEmpty()) round1(sleepValues.average()) else null
        val stepValues = windowLogs.map { it.steps }.filter { it > 0 }
        val avgSteps = if (stepValues.isNotEmpty()) stepValues.average().roundToInt() else null

        val emaDelta = if (windowWeights.size >= 2) {
            round1(windowWeights.last().emaWeightKg - windowWeights.first().emaWeightKg)
        } else null

        val weeklyRatePct = if (windowWeights.size >= 2 && emaDelta != null) {
            val span = (windowWeights.last().dateEpochDay - windowWeights.first().dateEpochDay).coerceAtLeast(1L)
            val weeks = span / 7.0
            if (weeks >= 0.5) {
                round1(((emaDelta / weeks) / windowWeights.first().emaWeightKg) * 100.0)
            } else null
        } else null

        // Dedicated fixed rolling window (14..21 days) strictly decoupled from chart windowDays
        val effectivePlateauWindow = plateauWindowDays.coerceIn(PLATEAU_MIN_SPAN_DAYS.toInt(), PLATEAU_WINDOW_DAYS)
        val plateauStartDay = todayEpochDay - effectivePlateauWindow.toLong() + 1L
        val plateauWeights = smoothedAll.filter { it.dateEpochDay in plateauStartDay..todayEpochDay }
        val plateauSpanWeightDays = if (plateauWeights.size >= 2) {
            plateauWeights.last().dateEpochDay - plateauWeights.first().dateEpochDay
        } else 0L
        val plateauEmaDelta = if (plateauWeights.size >= 2) {
            round1(plateauWeights.last().emaWeightKg - plateauWeights.first().emaWeightKg)
        } else null

        val plateauValidIntakeDays = meals
            .filter { it.dateEpochDay in plateauStartDay..todayEpochDay }
            .groupBy { it.dateEpochDay }
            .values
            .map { dayMeals -> dayMeals.sumOf { it.caloriesKcal } }
            .filter { it in minValidIntakeKcal..maxValidIntakeKcal }

        val plateauAdherencePct = if (plateauValidIntakeDays.isNotEmpty()) {
            val plateauAdherent = plateauValidIntakeDays.count { kcal ->
                abs(kcal - targetKcal) <= adherenceToleranceKcal
            }
            ((plateauAdherent.toDouble() / plateauValidIntakeDays.size.toDouble()) * 100.0).roundToInt()
        } else null

        val plateauLogs = dailyLogs.filter { it.dateEpochDay in plateauStartDay..todayEpochDay }
        val plateauSleepValues = plateauLogs.mapNotNull { it.sleepHours }
        val plateauAvgSleep = if (plateauSleepValues.isNotEmpty()) round1(plateauSleepValues.average()) else avgSleep
        val plateauStepValues = plateauLogs.map { it.steps }.filter { it > 0 }
        val plateauAvgSteps = if (plateauStepValues.isNotEmpty()) plateauStepValues.average().roundToInt() else avgSteps

        val isNeutralMode = profile.neutralWellnessMode
        val intendsDeficit = adaptiveState.plannedDeficitKcal >= 200 && !isNeutralMode
        val hasFlatTrendOverPlateauWindow = intendsDeficit &&
            plateauSpanWeightDays >= PLATEAU_MIN_SPAN_DAYS &&
            plateauValidIntakeDays.size >= PLATEAU_MIN_LOGGED_MEAL_DAYS &&
            plateauEmaDelta != null &&
            abs(plateauEmaDelta) <= 0.25

        val isPlateau = hasFlatTrendOverPlateauWindow &&
            plateauAdherencePct != null &&
            plateauAdherencePct >= PLATEAU_MIN_ADHERENCE_PERCENT

        val isEn = profile.appLanguage == AppLanguage.EN
        val hypotheses = mutableListOf<String>()
        val adjustments = mutableListOf<String>()

        if (isPlateau) {
            hypotheses.add(
                if (isEn) "Energy-dense items (oils, dressings, drinks) are often underestimated by 15–30%."
                else "Portions denses (huiles, sauces, boissons) parfois sous-estimées de 15–30 %."
            )
            if (plateauAvgSteps != null && plateauAvgSteps < adaptiveState.stepsTarget) {
                hypotheses.add(
                    if (isEn) "Lower daily movement (NEAT): $plateauAvgSteps steps/day avg (target ${adaptiveState.stepsTarget})."
                    else "Baisse du NEAT : $plateauAvgSteps pas/j en moyenne (cible ${adaptiveState.stepsTarget})."
                )
            } else {
                hypotheses.add(
                    if (isEn) "Natural adaptation in everyday movement (NEAT)."
                    else "Adaptation spontanée du mouvement quotidien (NEAT)."
                )
            }
            if (plateauAvgSleep != null && plateauAvgSleep < 7.0) {
                val sleepStr = LocaleFormatters.format1(plateauAvgSleep, profile.appLanguage)
                hypotheses.add(
                    if (isEn) "Short sleep (${sleepStr}h/night): water retention and stronger hunger cues."
                    else "Sommeil court ($sleepStr h/nuit) : rétention d'eau et faim accrue."
                )
            } else {
                hypotheses.add(
                    if (isEn) "Temporary water retention (sodium, workouts, hormonal shifts)."
                    else "Rétention hydrique transitoire (sel, sport, cycle hormonal)."
                )
            }
            adjustments.add(
                if (isEn) "Measure 3 energy-dense items accurately for 4 days."
                else "Recalibrez 3 aliments denses pendant 4 jours."
            )
            adjustments.add(
                if (isEn) "Add +1,500 daily steps before lowering calories further."
                else "Ajoutez +1 500 pas/j avant de baisser les calories."
            )
        } else if (hasFlatTrendOverPlateauWindow && plateauAdherencePct != null && plateauAdherencePct < PLATEAU_MIN_ADHERENCE_PERCENT) {
            hypotheses.add(
                if (isEn) "Recent adherence ($plateauAdherencePct% over ${effectivePlateauWindow}d) is below the $PLATEAU_MIN_ADHERENCE_PERCENT% threshold needed to confirm a true plateau."
                else "L'adhérence récente ($plateauAdherencePct % sur $effectivePlateauWindow j) reste sous le seuil de $PLATEAU_MIN_ADHERENCE_PERCENT % requis pour confirmer un vrai plateau."
            )
            adjustments.add(
                if (isEn) "Aim for steady, relaxed consistency over the next 7–10 days before adjusting your energy target."
                else "Visez une régularité simple sur les 7 à 10 prochains jours avant d'ajuster votre repère énergétique."
            )
        } else if (validIntakeDays.size < 5) {
            hypotheses.add(
                if (isEn) "Limited data over the last ${windowDays}d (${validIntakeDays.size} logged meal day(s))."
                else "Encore peu de données sur $windowDays j (${validIntakeDays.size} j de repas)."
            )
            adjustments.add(
                if (isEn) "Log main meals and 3–4 weigh-ins per week to refine your TDEE."
                else "Notez vos repas principaux et 3–4 pesées/semaine pour affiner le TDEE."
            )
        } else {
            hypotheses.add(
                if (isEn) "The EMA curve smooths out normal water fluctuations (±0.5 to 1.5 kg)."
                else "La courbe EMA lisse les variations normales d'eau (±0,5 à 1,5 kg)."
            )
            if (avgProtein != null && avgProtein < adaptiveState.proteinRangeLowG) {
                adjustments.add(
                    if (isEn) "Avg protein (${avgProtein.roundToInt()} g) is below target (${adaptiveState.proteinRangeLowG}–${adaptiveState.proteinRangeHighG} g)."
                    else "Protéines moy. (${avgProtein.roundToInt()} g) sous la cible (${adaptiveState.proteinRangeLowG}–${adaptiveState.proteinRangeHighG} g)."
                )
            }
            if (avgSleep != null && avgSleep < 7.0) {
                val sleepStr = LocaleFormatters.format1(avgSleep, profile.appLanguage)
                adjustments.add(
                    if (isEn) "Average sleep is ${sleepStr}h: aiming for 7–8h supports satiety."
                    else "Sommeil moyen de $sleepStr h : viser 7–8 h améliore la satiété."
                )
            }
            if (adjustments.isEmpty()) {
                adjustments.add(
                    if (isEn) "Steady, sustainable pace — keep going with flexibility."
                    else "Trajectoire cohérente et durable : poursuivez avec souplesse."
                )
            }
        }

        return PlateauAnalysis(
            windowDays = windowDays,
            loggedMealDays = validIntakeDays.size,
            loggedWeightCount = windowWeights.size,
            avgDailyCalories = avgKcal,
            avgDailyProteinG = avgProtein,
            avgSleepHours = avgSleep,
            avgSteps = avgSteps,
            adherencePercent = adherencePct,
            emaDeltaKg = emaDelta,
            weeklyRatePercent = weeklyRatePct,
            isPlateauDetected = isPlateau,
            factualHypotheses = hypotheses,
            actionableAdjustments = adjustments
        )
    }

    fun computeNextBestAction(
        profile: UserProfile,
        todayLog: DailyLog?,
        todayMeals: List<MealEntry>,
        adaptiveState: AdaptiveTDEEState
    ): NextBestAction? {
        val isEn = profile.appLanguage == AppLanguage.EN
        val totalProtein = todayMeals.sumOf { it.proteinG }
        val totalFiber = todayMeals.sumOf { it.fiberG }
        val isNeutralMode = profile.neutralWellnessMode
        val waterMl = todayLog?.waterMl ?: 0
        val steps = todayLog?.steps ?: 0
        val sleep = todayLog?.sleepHours

        return when {
            waterMl < (adaptiveState.waterTargetMl * 0.45).roundToInt() -> NextBestAction(
                title = if (isEn) "Drink a full glass of water (+250 ml)" else "Boire un grand verre d'eau (+250 ml)",
                subtitle = if (isEn) "Hydration supports satiety and steady energy." else "L'hydratation soutient la satiété et l'énergie.",
                tag = if (isEn) "Hydration" else "Hydratation",
                targetTabIndex = 2
            )
            todayMeals.isNotEmpty() && !isNeutralMode && totalProtein < adaptiveState.proteinRangeLowG * 0.55 -> NextBestAction(
                title = if (isEn) "Add a protein source" else "Ajouter une source de protéines",
                subtitle = if (isEn) "Aim for 25–35 g at your next meal for satiety." else "Visez 25–35 g au prochain repas pour la satiété.",
                tag = if (isEn) "Protein" else "Protéines",
                targetTabIndex = 1
            )
            todayMeals.isNotEmpty() && totalFiber < adaptiveState.fiberTargetG * 0.45 -> NextBestAction(
                title = if (isEn) "Add a serving of fiber" else "Ajouter une portion de fibres",
                subtitle = if (isEn) "Vegetables, whole fruit, or legumes." else "Légumes, fruits entiers ou légumineuses.",
                tag = if (isEn) "Fiber" else "Fibres",
                targetTabIndex = 1
            )
            steps < (adaptiveState.stepsTarget * 0.5).roundToInt() -> NextBestAction(
                title = if (isEn) "Take a short 10–15 min walk" else "Marche courte de 10–15 min",
                subtitle = if (isEn) "Everyday movement (NEAT) gently boosts energy balance." else "Le mouvement quotidien (NEAT) booste la dépense.",
                tag = "NEAT",
                targetTabIndex = 2
            )
            sleep == null -> NextBestAction(
                title = if (isEn) "Log your sleep duration" else "Noter votre durée de sommeil",
                subtitle = if (isEn) "Sleeping under 7h increases hunger cues the next day." else "Un sommeil < 7 h augmente la faim le lendemain.",
                tag = if (isEn) "Sleep" else "Sommeil",
                targetTabIndex = 2
            )
            else -> null
        }
    }

    fun resolveDailyChecklist(
        profile: UserProfile,
        todayLog: DailyLog,
        todayMeals: List<MealEntry>,
        weighedToday: Boolean,
        adaptiveState: AdaptiveTDEEState
    ): List<ResolvedChecklistItem> {
        val neutralMode = profile.neutralWellnessMode
        val isEn = profile.appLanguage == AppLanguage.EN
        val todayKcal = todayMeals.sumOf { it.caloriesKcal }
        val targetKcal = adaptiveState.recommendedTargetKcal

        val visibleHabits = if (neutralMode) {
            listOf(ChecklistHabit.WATER, ChecklistHabit.STEPS_ACTIVITY)
        } else {
            ChecklistHabit.entries
        }

        return visibleHabits.map { habit ->
            val (autoSatisfied, hint) = when (habit) {
                ChecklistHabit.WATER -> {
                    val ok = todayLog.waterMl >= adaptiveState.waterTargetMl
                    ok to "${todayLog.waterMl} / ${adaptiveState.waterTargetMl}\u00A0ml"
                }
                ChecklistHabit.CALORIE_BUDGET -> {
                    val ok = todayKcal > 0 && todayKcal <= targetKcal + 150
                    val label = if (todayKcal == 0) {
                        if (isEn) "No meals logged yet" else "Aucun repas noté"
                    } else {
                        "$todayKcal / $targetKcal\u00A0kcal"
                    }
                    ok to label
                }
                ChecklistHabit.STEPS_ACTIVITY -> {
                    val ok = todayLog.steps >= adaptiveState.stepsTarget ||
                        todayLog.cardioMinutes >= 20 ||
                        todayLog.resistanceTrainingDone
                    val stepsUnit = if (isEn) "steps" else "pas"
                    val label = when {
                        todayLog.steps > 0 -> "${todayLog.steps} / ${adaptiveState.stepsTarget}\u00A0$stepsUnit"
                        todayLog.cardioMinutes > 0 -> if (isEn) "${todayLog.cardioMinutes} min cardio" else "${todayLog.cardioMinutes} min sport"
                        todayLog.resistanceTrainingDone -> if (isEn) "Strength done" else "Renforcement validé"
                        else -> "0 / ${adaptiveState.stepsTarget}\u00A0$stepsUnit"
                    }
                    ok to label
                }
                ChecklistHabit.MORNING_WEIGH_IN -> {
                    weighedToday to when {
                        weighedToday && isEn -> "Logged today"
                        weighedToday -> "Enregistrée aujourd'hui"
                        isEn -> "Pending this morning"
                        else -> "À faire ce matin"
                    }
                }
            }
            val (checked, source) = todayLog.resolveHabit(habit, autoSatisfied)
            ResolvedChecklistItem(
                habit = habit,
                checked = checked,
                autoSatisfied = autoSatisfied,
                source = source,
                progressHint = hint
            )
        }
    }

    private fun round1(value: Double): Double = (value * 10.0).roundToInt() / 10.0
}
