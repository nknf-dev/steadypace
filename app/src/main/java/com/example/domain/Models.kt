package com.example.domain

enum class BiologicalSex(val labelFr: String, val formulaNoteFr: String) {
    FEMALE("Femme", "Équation Mifflin-St Jeor (constante -161)"),
    MALE("Homme", "Équation Mifflin-St Jeor (constante +5)"),
    NEUTRAL("Neutre / Personnalisé", "Moyenne intermédiaire (-78) avec marge élargie")
}

enum class ActivityLevel(
    val labelFr: String,
    val descriptionFr: String,
    val palMultiplier: Double,
    val defaultSteps: Int
) {
    SEDENTARY("Sédentaire", "Travail assis, < 5 000 pas/j", 1.20, 6000),
    LIGHT("Légèrement actif", "5 000–7 500 pas/j, déplacements quotidiens", 1.35, 7500),
    MODERATE("Modérément actif", "7 500–10 000 pas/j, journée active", 1.50, 9000),
    ACTIVE("Très actif", "10 000–12 500 pas/j ou métier physique", 1.65, 10500),
    VERY_ACTIVE("Athlète", "> 12 500 pas/j + fort volume d'activité", 1.80, 12500)
}

enum class ActivityDataSource(val labelFr: String) {
    MANUAL("Manuel"),
    HEALTH_CONNECT("Health Connect")
}

enum class GoalType(val labelFr: String, val subtitleFr: String, val defaultDeficitKcal: Int) {
    GENTLE_LOSS("Perte douce", "Déficit durable (~300 kcal/j)", 300),
    MODERATE_LOSS("Perte modérée", "Déficit structuré (~500 kcal/j)", 500),
    MAINTENANCE("Maintien", "Équilibre énergétique (0 kcal/j)", 0),
    WELLNESS_NEUTRAL("Bien-être neutre", "Satiété, sommeil et mouvement sans déficit", 0)
}

enum class DeficitDifficulty(val labelFr: String, val shortHintFr: String) {
    MAINTENANCE("Maintien", "Équilibre calorique sans déficit"),
    EASY_SUSTAINABLE("Facile / Durable", "Rythme confortable et facile à tenir"),
    MODERATE("Modéré", "Bon compromis entre résultats et satiété"),
    DIFFICULT("Difficile", "Demande une grande régularité et beaucoup de protéines"),
    VERY_STRICT("Très strict", "Risque accru de fatigue — surveillez votre faim et votre récupération")
}

enum class ChecklistHabit(val bitIndex: Int, val labelFr: String, val shortHintFr: String) {
    WATER(0, "Atteindre l'objectif d'eau", "Hydratation du jour"),
    CALORIE_BUDGET(1, "Respecter le budget kcal", "Dans la cible du jour"),
    STEPS_ACTIVITY(2, "Objectif de pas / activité", "Mouvement quotidien (NEAT)"),
    MORNING_WEIGH_IN(3, "Pesée du matin", "Suivi régulier de la tendance");

    val bitMask: Int get() = 1 shl bitIndex
}

enum class ChecklistResolutionSource {
    AUTO,
    MANUAL_CHECKED
}

data class ResolvedChecklistItem(
    val habit: ChecklistHabit,
    val checked: Boolean,
    val autoSatisfied: Boolean,
    val source: ChecklistResolutionSource,
    val progressHint: String
)

enum class DietaryPreference(val labelFr: String) {
    OMNIVORE("Omnivore"),
    MEDITERRANEAN("Méditerranéen"),
    PESCATARIAN("Pescétarien"),
    VEGETARIAN("Végétarien"),
    VEGAN("Végétalien"),
    HIGH_PROTEIN("Riche en protéines")
}

enum class ThemeMode(val labelFr: String) {
    SYSTEM("Système"),
    LIGHT("Clair"),
    DARK("Sombre")
}

enum class MealType(val labelFr: String) {
    BREAKFAST("Petit-déjeuner"),
    LUNCH("Déjeuner"),
    DINNER("Dîner"),
    SNACK("Collation")
}

data class UserProfile(
    val id: Int = 1,
    val displayName: String = "",
    val age: Int = 34,
    val biologicalSex: BiologicalSex = BiologicalSex.NEUTRAL,
    val heightCm: Double = 170.0,
    val startWeightKg: Double = 78.0,
    val currentWeightKg: Double = 78.0,
    val targetWeightKg: Double? = 72.0,
    val waistCm: Double? = null,
    val activityLevel: ActivityLevel = ActivityLevel.LIGHT,
    val weeklyWorkoutSessions: Int = 2,
    val goalType: GoalType = GoalType.GENTLE_LOSS,
    val customDeficitKcal: Int = 400,
    val dietaryPreference: DietaryPreference = DietaryPreference.MEDITERRANEAN,
    val hasEatingDisorderHistory: Boolean = false,
    val neutralWellnessMode: Boolean = false,
    val showMenstrualCycleContext: Boolean = false,
    val medicalConstraints: String = "",
    val ifThenPlan: String = "IF I feel hungry around 4 PM, THEN I eat a high-protein yogurt and a whole piece of fruit.",
    val pinIfThenOnHome: Boolean = false,
    val clinicalDisclaimerAccepted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val appLanguage: AppLanguage = AppLanguage.EN,
    val healthConnectEnabled: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val createdAtEpochDay: Long = 0L
)

data class MealEntry(
    val id: Long = 0L,
    val dateEpochDay: Long,
    val mealType: MealType,
    val name: String,
    val portionGrams: Double,
    val householdMeasure: String = "",
    val caloriesKcal: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fiberG: Double,
    val isUltraProcessed: Boolean = false,
    val isFavorite: Boolean = false,
    val aiEstimated: Boolean = false,
    val confidenceScore: Double? = null,
    val uncertaintyPercent: Int? = null,
    val userVerified: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis()
)

data class WeightEntry(
    val id: Long = 0L,
    val dateEpochDay: Long,
    val weightKg: Double,
    val waistCm: Double? = null,
    val retentionNote: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

data class WaistEntry(
    val id: Long = 0L,
    val dateEpochDay: Long,
    val waistCm: Double,
    val timestampMs: Long = System.currentTimeMillis()
)

data class DailyLog(
    val dateEpochDay: Long,
    val waterMl: Int = 0,
    val sleepHours: Double? = null,
    val steps: Int = 0,
    val activeCaloriesBurned: Int = 0,
    val activitySource: ActivityDataSource = ActivityDataSource.MANUAL,
    val resistanceTrainingDone: Boolean = false,
    val cardioMinutes: Int = 0,
    val moodScore: Int? = null,
    val hungerScore: Int? = null,
    val stressScore: Int? = null,
    val checklistCompletedMask: Int = 0,
    val checklistDismissedMask: Int = 0,
    val notes: String = ""
) {
    fun isHabitManuallyChecked(habit: ChecklistHabit): Boolean =
        (checklistCompletedMask and habit.bitMask) != 0

    /**
     * Resolves a checklist habit directly from real daily data first:
     * when real data satisfies the habit (e.g., weigh-in logged today, water goal hit),
     * it always resolves as AUTO-checked so contradictory states ("Logged today" + "Ignored/Paused")
     * can never occur. When real data has not yet satisfied the habit, the user may optionally
     * apply a manual check override.
     */
    fun resolveHabit(habit: ChecklistHabit, autoSatisfied: Boolean): Pair<Boolean, ChecklistResolutionSource> = when {
        autoSatisfied -> true to ChecklistResolutionSource.AUTO
        isHabitManuallyChecked(habit) -> true to ChecklistResolutionSource.MANUAL_CHECKED
        else -> false to ChecklistResolutionSource.AUTO
    }

    fun withHabitToggled(habit: ChecklistHabit, targetChecked: Boolean, autoSatisfied: Boolean = false): DailyLog {
        if (autoSatisfied) {
            // Real data already satisfies this habit — clear any stale override bits so state stays consistent.
            return copy(
                checklistCompletedMask = checklistCompletedMask and habit.bitMask.inv(),
                checklistDismissedMask = checklistDismissedMask and habit.bitMask.inv()
            )
        }
        return if (targetChecked) {
            copy(
                checklistCompletedMask = checklistCompletedMask or habit.bitMask,
                checklistDismissedMask = checklistDismissedMask and habit.bitMask.inv()
            )
        } else {
            copy(
                checklistCompletedMask = checklistCompletedMask and habit.bitMask.inv(),
                checklistDismissedMask = checklistDismissedMask and habit.bitMask.inv()
            )
        }
    }

    /**
     * Clears any prior manual dismissal on a habit when fresh real data arrives for the day.
     */
    fun clearHabitDismissed(habit: ChecklistHabit): DailyLog = copy(
        checklistDismissedMask = checklistDismissedMask and habit.bitMask.inv()
    )

    /**
     * Clears any manual check override when real data drops below the target (e.g., -250 ml water).
     */
    fun clearHabitManualChecked(habit: ChecklistHabit): DailyLog = copy(
        checklistCompletedMask = checklistCompletedMask and habit.bitMask.inv()
    )
}

data class BmrEstimate(
    val bmrKcal: Int,
    val lowKcal: Int,
    val highKcal: Int,
    val marginPercent: Int
)

enum class TdeeConfidence(val labelFr: String) {
    ESTIMATED_EQUATION(""),
    CALIBRATING("Calibration en cours (7–20 j)"),
    ADAPTIVE_CALIBRATED("TDEE adaptatif calibré (21+ j)")
}

data class AdaptiveTDEEState(
    val bmrEstimate: BmrEstimate,
    val baselineTdeeKcal: Int,
    val estimatedTdeeKcal: Int,
    val uncertaintyLowKcal: Int,
    val uncertaintyHighKcal: Int,
    val uncertaintyPercent: Int,
    val confidence: TdeeConfidence,
    val dataDaysUsed: Int,
    val methodExplanation: String,
    val recommendedTargetKcal: Int,
    val plannedDeficitKcal: Int,
    val estimatedWeeklyLossKg: Double,
    val deficitDifficulty: DeficitDifficulty,
    val safetyFloorApplied: Boolean,
    val safetyFloorReason: String?,
    val safetyFloorKcal: Int = 1200,
    val proteinTargetG: Int,
    val proteinRangeLowG: Int,
    val proteinRangeHighG: Int,
    val fiberTargetG: Int,
    val waterTargetMl: Int,
    val stepsTarget: Int
)

data class SmoothedWeightPoint(
    val dateEpochDay: Long,
    val rawWeightKg: Double,
    val emaWeightKg: Double,
    val sevenDayAvgKg: Double
)

enum class AlertSeverity {
    INFO, WARNING, CRITICAL
}

data class SafetyAlert(
    val severity: AlertSeverity,
    val title: String,
    val message: String,
    val recommendation: String
)

data class PlateauAnalysis(
    val windowDays: Int,
    val loggedMealDays: Int,
    val loggedWeightCount: Int,
    val avgDailyCalories: Int?,
    val avgDailyProteinG: Double?,
    val avgSleepHours: Double?,
    val avgSteps: Int?,
    val adherencePercent: Int?,
    val emaDeltaKg: Double?,
    val weeklyRatePercent: Double?,
    val isPlateauDetected: Boolean,
    val factualHypotheses: List<String>,
    val actionableAdjustments: List<String>
)

data class NextBestAction(
    val title: String,
    val subtitle: String,
    val tag: String,
    val targetTabIndex: Int
)

data class FoodReference(
    val id: String,
    val name: String,
    val category: String,
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
    val fiberPer100g: Double,
    val defaultPortionGrams: Double,
    val defaultMeasureLabel: String,
    val isUltraProcessed: Boolean = false
)

data class ParsedMealEstimate(
    val dishName: String,
    val portionGrams: Double,
    val householdMeasure: String,
    val caloriesKcal: Int,
    val caloriesMinKcal: Int,
    val caloriesMaxKcal: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fiberG: Double,
    val isUltraProcessed: Boolean,
    val confidenceScore: Double,
    val uncertaintyPercent: Int,
    val assumptions: List<String>,
    val clarificationTip: String
)

data class OfflineMealDraft(
    val id: Long = 0L,
    val dateEpochDay: Long,
    val mealType: MealType,
    val promptText: String,
    val photoUriString: String? = null,
    val failureReason: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)
