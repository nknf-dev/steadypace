package com.example.domain

import com.example.R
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

        val lang = profile.appLanguage
        var estimatedTdee = baselineTdee
        var confidence = TdeeConfidence.ESTIMATED_EQUATION
        var uncertaintyPct = if (profile.biologicalSex == BiologicalSex.NEUTRAL) 14 else 12
        var dataDaysUsed = dailyKcalMap.size
        var methodExplanation = AppResourceStrings.getString(
            lang,
            R.string.sci_method_equation,
            profile.activityLevel.label(lang),
            profile.weeklyWorkoutSessions
        )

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
                    methodExplanation = AppResourceStrings.getString(
                        lang,
                        R.string.sci_method_calibrated,
                        windowIntakeDays.size,
                        spanDays,
                        LocaleFormatters.formatSigned1(deltaWeightKg, lang)
                    )
                } else {
                    confidence = TdeeConfidence.CALIBRATING
                    uncertaintyPct = 9
                    methodExplanation = AppResourceStrings.getString(
                        lang,
                        R.string.sci_method_hybrid,
                        (blendWeight * 100).roundToInt(),
                        windowIntakeDays.size
                    )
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
                safetyFloorReason = AppResourceStrings.getString(lang, R.string.sci_floor_neutral)
            }
            bmi < 18.5 -> {
                targetKcal = max(estimatedTdee, sexFloorKcal)
                plannedDeficit = 0
                safetyFloorApplied = true
                safetyFloorReason = AppResourceStrings.getString(lang, R.string.sci_floor_bmi)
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
                    safetyFloorReason = AppResourceStrings.getString(lang, R.string.sci_floor_applied, absoluteFloor)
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
        val lang = profile.appLanguage
        val latestWeight = smoothedWeights.lastOrNull()?.emaWeightKg ?: profile.currentWeightKg
        val bmi = calculateBmi(latestWeight, profile.heightCm)

        if (profile.neutralWellnessMode) {
            alerts.add(
                SafetyAlert(
                    severity = AlertSeverity.INFO,
                    title = AppResourceStrings.getString(lang, R.string.sci_alert_neutral_title),
                    message = AppResourceStrings.getString(lang, R.string.sci_alert_neutral_msg),
                    recommendation = AppResourceStrings.getString(lang, R.string.sci_alert_neutral_rec)
                )
            )
        } else if (profile.hasEatingDisorderHistory) {
            alerts.add(
                SafetyAlert(
                    severity = AlertSeverity.INFO,
                    title = AppResourceStrings.getString(lang, R.string.sci_alert_ed_title),
                    message = AppResourceStrings.getString(lang, R.string.sci_alert_ed_msg),
                    recommendation = AppResourceStrings.getString(lang, R.string.sci_alert_ed_rec)
                )
            )
        }

        val isNeutralMode = profile.neutralWellnessMode
        if (bmi < 18.5) {
            alerts.add(
                if (isNeutralMode) {
                    SafetyAlert(
                        severity = AlertSeverity.CRITICAL,
                        title = AppResourceStrings.getString(lang, R.string.sci_alert_bmi_neutral_title),
                        message = AppResourceStrings.getString(lang, R.string.sci_alert_bmi_neutral_msg),
                        recommendation = AppResourceStrings.getString(lang, R.string.sci_alert_bmi_neutral_rec)
                    )
                } else {
                    SafetyAlert(
                        severity = AlertSeverity.CRITICAL,
                        title = AppResourceStrings.getString(
                            lang,
                            R.string.sci_alert_bmi_title,
                            LocaleFormatters.format1(bmi, lang)
                        ),
                        message = AppResourceStrings.getString(lang, R.string.sci_alert_bmi_msg),
                        recommendation = AppResourceStrings.getString(lang, R.string.sci_alert_bmi_rec)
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
                        val strings = stringsFor(lang)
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
                    title = AppResourceStrings.getString(lang, R.string.sci_alert_floor_title),
                    message = adaptiveState.safetyFloorReason,
                    recommendation = AppResourceStrings.getString(lang, R.string.sci_alert_floor_rec)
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

        val lang = profile.appLanguage
        val hypotheses = mutableListOf<String>()
        val adjustments = mutableListOf<String>()

        if (isPlateau) {
            hypotheses.add(AppResourceStrings.getString(lang, R.string.sci_plateau_hyp_dense))
            if (plateauAvgSteps != null && plateauAvgSteps < adaptiveState.stepsTarget) {
                hypotheses.add(
                    AppResourceStrings.getString(
                        lang,
                        R.string.sci_plateau_hyp_neat_low,
                        plateauAvgSteps,
                        adaptiveState.stepsTarget
                    )
                )
            } else {
                hypotheses.add(AppResourceStrings.getString(lang, R.string.sci_plateau_hyp_neat_adapt))
            }
            if (plateauAvgSleep != null && plateauAvgSleep < 7.0) {
                val sleepStr = LocaleFormatters.format1(plateauAvgSleep, lang)
                hypotheses.add(AppResourceStrings.getString(lang, R.string.sci_plateau_hyp_sleep, sleepStr))
            } else {
                hypotheses.add(AppResourceStrings.getString(lang, R.string.sci_plateau_hyp_water))
            }
            adjustments.add(AppResourceStrings.getString(lang, R.string.sci_plateau_adj_dense))
            adjustments.add(AppResourceStrings.getString(lang, R.string.sci_plateau_adj_steps))
        } else if (hasFlatTrendOverPlateauWindow && plateauAdherencePct != null && plateauAdherencePct < PLATEAU_MIN_ADHERENCE_PERCENT) {
            hypotheses.add(
                AppResourceStrings.getString(
                    lang,
                    R.string.sci_plateau_low_adherence,
                    plateauAdherencePct,
                    effectivePlateauWindow,
                    PLATEAU_MIN_ADHERENCE_PERCENT
                )
            )
            adjustments.add(AppResourceStrings.getString(lang, R.string.sci_plateau_adj_consistency))
        } else if (validIntakeDays.size < 5) {
            hypotheses.add(
                AppResourceStrings.getString(
                    lang,
                    R.string.sci_plateau_limited_data,
                    windowDays,
                    validIntakeDays.size
                )
            )
            adjustments.add(AppResourceStrings.getString(lang, R.string.sci_plateau_adj_log_more))
        } else {
            hypotheses.add(AppResourceStrings.getString(lang, R.string.sci_plateau_ema_note))
            if (avgProtein != null && avgProtein < adaptiveState.proteinRangeLowG) {
                adjustments.add(
                    AppResourceStrings.getString(
                        lang,
                        R.string.sci_plateau_adj_protein,
                        avgProtein.roundToInt(),
                        adaptiveState.proteinRangeLowG,
                        adaptiveState.proteinRangeHighG
                    )
                )
            }
            if (avgSleep != null && avgSleep < 7.0) {
                val sleepStr = LocaleFormatters.format1(avgSleep, lang)
                adjustments.add(AppResourceStrings.getString(lang, R.string.sci_plateau_adj_sleep, sleepStr))
            }
            if (adjustments.isEmpty()) {
                adjustments.add(AppResourceStrings.getString(lang, R.string.sci_plateau_adj_steady))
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
        val lang = profile.appLanguage
        val s = stringsFor(lang)
        val totalProtein = todayMeals.sumOf { it.proteinG }
        val totalFiber = todayMeals.sumOf { it.fiberG }
        val isNeutralMode = profile.neutralWellnessMode
        val waterMl = todayLog?.waterMl ?: 0
        val steps = todayLog?.steps ?: 0
        val sleep = todayLog?.sleepHours

        return when {
            waterMl < (adaptiveState.waterTargetMl * 0.45).roundToInt() -> NextBestAction(
                title = AppResourceStrings.getString(lang, R.string.sci_nba_water_title),
                subtitle = AppResourceStrings.getString(lang, R.string.sci_nba_water_sub),
                tag = s.hydrationLabel,
                targetTabIndex = 2
            )
            todayMeals.isNotEmpty() && !isNeutralMode && totalProtein < adaptiveState.proteinRangeLowG * 0.55 -> NextBestAction(
                title = AppResourceStrings.getString(lang, R.string.sci_nba_protein_title),
                subtitle = AppResourceStrings.getString(lang, R.string.sci_nba_protein_sub),
                tag = s.proteinLabel,
                targetTabIndex = 1
            )
            todayMeals.isNotEmpty() && totalFiber < adaptiveState.fiberTargetG * 0.45 -> NextBestAction(
                title = AppResourceStrings.getString(lang, R.string.sci_nba_fiber_title),
                subtitle = AppResourceStrings.getString(lang, R.string.sci_nba_fiber_sub),
                tag = s.fiberLabel,
                targetTabIndex = 1
            )
            steps < (adaptiveState.stepsTarget * 0.5).roundToInt() -> NextBestAction(
                title = AppResourceStrings.getString(lang, R.string.sci_nba_walk_title),
                subtitle = AppResourceStrings.getString(lang, R.string.sci_nba_walk_sub),
                tag = "NEAT",
                targetTabIndex = 2
            )
            sleep == null -> NextBestAction(
                title = AppResourceStrings.getString(lang, R.string.sci_nba_sleep_title),
                subtitle = AppResourceStrings.getString(lang, R.string.sci_nba_sleep_sub),
                tag = AppResourceStrings.getString(lang, R.string.sci_nba_sleep_tag),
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
        val lang = profile.appLanguage
        val s = stringsFor(lang)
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
                        s.noMealsEmptyTitle
                    } else {
                        "$todayKcal / $targetKcal\u00A0kcal"
                    }
                    ok to label
                }
                ChecklistHabit.STEPS_ACTIVITY -> {
                    val ok = todayLog.steps >= adaptiveState.stepsTarget ||
                        todayLog.cardioMinutes >= 20 ||
                        todayLog.resistanceTrainingDone
                    val stepsUnit = s.stepsUnit
                    val label = when {
                        todayLog.steps > 0 -> "${todayLog.steps} / ${adaptiveState.stepsTarget}\u00A0$stepsUnit"
                        todayLog.cardioMinutes > 0 -> AppResourceStrings.getString(lang, R.string.sci_check_cardio, todayLog.cardioMinutes)
                        todayLog.resistanceTrainingDone -> AppResourceStrings.getString(lang, R.string.sci_check_strength_done)
                        else -> "0 / ${adaptiveState.stepsTarget}\u00A0$stepsUnit"
                    }
                    ok to label
                }
                ChecklistHabit.MORNING_WEIGH_IN -> {
                    weighedToday to if (weighedToday) {
                        AppResourceStrings.getString(lang, R.string.sci_check_weighed_today)
                    } else {
                        AppResourceStrings.getString(lang, R.string.sci_check_weigh_pending)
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
