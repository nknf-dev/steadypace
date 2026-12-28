package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.remote.OpenFoodFactsProduct
import com.example.data.remote.OpenFoodFactsService
import com.example.domain.ActivityDataSource
import com.example.domain.ActivityLevel
import com.example.domain.AppLanguage
import com.example.domain.BiologicalSex
import com.example.domain.DailyLog
import com.example.domain.DietaryPreference
import com.example.domain.GoalType
import com.example.domain.MealEntry
import com.example.domain.MealType
import com.example.domain.OfflineMealDraft
import com.example.domain.ThemeMode
import com.example.domain.UserProfile
import com.example.domain.WaistEntry
import com.example.domain.WeightEntry

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val displayName: String,
    val age: Int,
    val biologicalSex: String,
    val heightCm: Double,
    val startWeightKg: Double,
    val currentWeightKg: Double,
    val targetWeightKg: Double?,
    val waistCm: Double?,
    val activityLevel: String,
    val weeklyWorkoutSessions: Int = 2,
    val goalType: String,
    val customDeficitKcal: Int = 400,
    val dietaryPreference: String,
    val hasEatingDisorderHistory: Boolean,
    val neutralWellnessMode: Boolean,
    val showMenstrualCycleContext: Boolean = false,
    val medicalConstraints: String,
    val ifThenPlan: String,
    val pinIfThenOnHome: Boolean = false,
    val clinicalDisclaimerAccepted: Boolean,
    val themeMode: String,
    val appLanguage: String = "en",
    val healthConnectEnabled: Boolean = false,
    val onboardingCompleted: Boolean,
    val createdAtEpochDay: Long
)

@Entity(tableName = "meal_entries")
data class MealEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dateEpochDay: Long,
    val mealType: String,
    val name: String,
    val portionGrams: Double,
    val householdMeasure: String,
    val caloriesKcal: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fiberG: Double,
    val isUltraProcessed: Boolean,
    val isFavorite: Boolean,
    val aiEstimated: Boolean,
    val confidenceScore: Double?,
    val uncertaintyPercent: Int?,
    val userVerified: Boolean,
    val timestampMs: Long
)

@Entity(tableName = "weight_entries")
data class WeightEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dateEpochDay: Long,
    val weightKg: Double,
    val waistCm: Double?,
    val retentionNote: String,
    val timestampMs: Long
)

@Entity(tableName = "waist_entries")
data class WaistEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dateEpochDay: Long,
    val waistCm: Double,
    val timestampMs: Long
)

@Entity(tableName = "daily_logs")
data class DailyLogEntity(
    @PrimaryKey val dateEpochDay: Long,
    val waterMl: Int,
    val sleepHours: Double?,
    val steps: Int,
    val activeCaloriesBurned: Int = 0,
    val activitySource: String = "MANUAL",
    val resistanceTrainingDone: Boolean,
    val cardioMinutes: Int,
    val moodScore: Int?,
    val hungerScore: Int?,
    val stressScore: Int?,
    val checklistCompletedMask: Int = 0,
    val checklistDismissedMask: Int = 0,
    val notes: String
)

@Entity(tableName = "offline_meal_drafts")
data class OfflineMealDraftEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dateEpochDay: Long,
    val mealType: String,
    val promptText: String,
    val photoUriString: String? = null,
    val failureReason: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

object FoodCatalogSource {
    const val CIQUAL_ANSES = "CIQUAL_ANSES"
    const val OPEN_FOOD_FACTS = "OPEN_FOOD_FACTS"
    const val USER_LOCAL = "USER_LOCAL"
}

@Entity(
    tableName = "food_catalog_cache",
    indices = [
        Index(value = ["normalizedName"]),
        Index(value = ["source"])
    ]
)
data class CachedFoodProductEntity(
    @PrimaryKey val code: String,
    val source: String,
    val name: String,
    val normalizedName: String,
    val brand: String,
    val normalizedBrand: String,
    val category: String,
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
    val fiberPer100g: Double,
    val servingGrams: Double,
    val servingLabel: String,
    val novaGroup: Int?,
    val nutriScore: String?,
    val imageSmallUrl: String?,
    val cachedAtMs: Long
)

fun UserProfileEntity.toDomain(): UserProfile = UserProfile(
    id = id,
    displayName = displayName,
    age = age,
    biologicalSex = runCatching { BiologicalSex.valueOf(biologicalSex) }.getOrDefault(BiologicalSex.NEUTRAL),
    heightCm = heightCm,
    startWeightKg = startWeightKg,
    currentWeightKg = currentWeightKg,
    targetWeightKg = targetWeightKg,
    waistCm = waistCm,
    activityLevel = runCatching { ActivityLevel.valueOf(activityLevel) }.getOrDefault(ActivityLevel.LIGHT),
    weeklyWorkoutSessions = weeklyWorkoutSessions.coerceIn(0, 7),
    goalType = runCatching { GoalType.valueOf(goalType) }.getOrDefault(GoalType.GENTLE_LOSS),
    customDeficitKcal = customDeficitKcal.coerceIn(0, 900),
    dietaryPreference = runCatching { DietaryPreference.valueOf(dietaryPreference) }.getOrDefault(DietaryPreference.MEDITERRANEAN),
    hasEatingDisorderHistory = hasEatingDisorderHistory,
    neutralWellnessMode = neutralWellnessMode,
    showMenstrualCycleContext = showMenstrualCycleContext,
    medicalConstraints = medicalConstraints,
    ifThenPlan = ifThenPlan,
    pinIfThenOnHome = pinIfThenOnHome,
    clinicalDisclaimerAccepted = clinicalDisclaimerAccepted,
    themeMode = runCatching { ThemeMode.valueOf(themeMode) }.getOrDefault(ThemeMode.DARK),
    appLanguage = AppLanguage.fromCode(appLanguage),
    healthConnectEnabled = healthConnectEnabled,
    onboardingCompleted = onboardingCompleted,
    createdAtEpochDay = createdAtEpochDay
)

fun UserProfile.toEntity(): UserProfileEntity = UserProfileEntity(
    id = id,
    displayName = displayName,
    age = age,
    biologicalSex = biologicalSex.name,
    heightCm = heightCm,
    startWeightKg = startWeightKg,
    currentWeightKg = currentWeightKg,
    targetWeightKg = targetWeightKg,
    waistCm = waistCm,
    activityLevel = activityLevel.name,
    weeklyWorkoutSessions = weeklyWorkoutSessions.coerceIn(0, 7),
    goalType = goalType.name,
    customDeficitKcal = customDeficitKcal.coerceIn(0, 900),
    dietaryPreference = dietaryPreference.name,
    hasEatingDisorderHistory = hasEatingDisorderHistory,
    neutralWellnessMode = neutralWellnessMode,
    showMenstrualCycleContext = showMenstrualCycleContext,
    medicalConstraints = medicalConstraints,
    ifThenPlan = ifThenPlan,
    pinIfThenOnHome = pinIfThenOnHome,
    clinicalDisclaimerAccepted = clinicalDisclaimerAccepted,
    themeMode = themeMode.name,
    appLanguage = appLanguage.code,
    healthConnectEnabled = healthConnectEnabled,
    onboardingCompleted = onboardingCompleted,
    createdAtEpochDay = createdAtEpochDay
)

fun MealEntryEntity.toDomain(): MealEntry = MealEntry(
    id = id,
    dateEpochDay = dateEpochDay,
    mealType = runCatching { MealType.valueOf(mealType) }.getOrDefault(MealType.LUNCH),
    name = name,
    portionGrams = portionGrams,
    householdMeasure = householdMeasure,
    caloriesKcal = caloriesKcal,
    proteinG = proteinG,
    carbsG = carbsG,
    fatG = fatG,
    fiberG = fiberG,
    isUltraProcessed = isUltraProcessed,
    isFavorite = isFavorite,
    aiEstimated = aiEstimated,
    confidenceScore = confidenceScore,
    uncertaintyPercent = uncertaintyPercent,
    userVerified = userVerified,
    timestampMs = timestampMs
)

fun MealEntry.toEntity(): MealEntryEntity = MealEntryEntity(
    id = id,
    dateEpochDay = dateEpochDay,
    mealType = mealType.name,
    name = name,
    portionGrams = portionGrams,
    householdMeasure = householdMeasure,
    caloriesKcal = caloriesKcal,
    proteinG = proteinG,
    carbsG = carbsG,
    fatG = fatG,
    fiberG = fiberG,
    isUltraProcessed = isUltraProcessed,
    isFavorite = isFavorite,
    aiEstimated = aiEstimated,
    confidenceScore = confidenceScore,
    uncertaintyPercent = uncertaintyPercent,
    userVerified = userVerified,
    timestampMs = timestampMs
)

fun WeightEntryEntity.toDomain(): WeightEntry = WeightEntry(
    id = id,
    dateEpochDay = dateEpochDay,
    weightKg = weightKg,
    waistCm = waistCm,
    retentionNote = retentionNote,
    timestampMs = timestampMs
)

fun WeightEntry.toEntity(): WeightEntryEntity = WeightEntryEntity(
    id = id,
    dateEpochDay = dateEpochDay,
    weightKg = weightKg,
    waistCm = waistCm,
    retentionNote = retentionNote,
    timestampMs = timestampMs
)

fun WaistEntryEntity.toDomain(): WaistEntry = WaistEntry(
    id = id,
    dateEpochDay = dateEpochDay,
    waistCm = waistCm,
    timestampMs = timestampMs
)

fun WaistEntry.toEntity(): WaistEntryEntity = WaistEntryEntity(
    id = id,
    dateEpochDay = dateEpochDay,
    waistCm = waistCm,
    timestampMs = timestampMs
)

fun DailyLogEntity.toDomain(): DailyLog = DailyLog(
    dateEpochDay = dateEpochDay,
    waterMl = waterMl,
    sleepHours = sleepHours,
    steps = steps,
    activeCaloriesBurned = activeCaloriesBurned,
    activitySource = runCatching { ActivityDataSource.valueOf(activitySource) }.getOrDefault(ActivityDataSource.MANUAL),
    resistanceTrainingDone = resistanceTrainingDone,
    cardioMinutes = cardioMinutes,
    moodScore = moodScore,
    hungerScore = hungerScore,
    stressScore = stressScore,
    checklistCompletedMask = checklistCompletedMask,
    checklistDismissedMask = checklistDismissedMask,
    notes = notes
)

fun DailyLog.toEntity(): DailyLogEntity = DailyLogEntity(
    dateEpochDay = dateEpochDay,
    waterMl = waterMl,
    sleepHours = sleepHours,
    steps = steps,
    activeCaloriesBurned = activeCaloriesBurned,
    activitySource = activitySource.name,
    resistanceTrainingDone = resistanceTrainingDone,
    cardioMinutes = cardioMinutes,
    moodScore = moodScore,
    hungerScore = hungerScore,
    stressScore = stressScore,
    checklistCompletedMask = checklistCompletedMask,
    checklistDismissedMask = checklistDismissedMask,
    notes = notes
)

fun OfflineMealDraftEntity.toDomain(): OfflineMealDraft = OfflineMealDraft(
    id = id,
    dateEpochDay = dateEpochDay,
    mealType = runCatching { MealType.valueOf(mealType) }.getOrDefault(MealType.LUNCH),
    promptText = promptText,
    photoUriString = photoUriString,
    failureReason = failureReason,
    createdAtMs = createdAtMs
)

fun OfflineMealDraft.toEntity(): OfflineMealDraftEntity = OfflineMealDraftEntity(
    id = id,
    dateEpochDay = dateEpochDay,
    mealType = mealType.name,
    promptText = promptText,
    photoUriString = photoUriString,
    failureReason = failureReason,
    createdAtMs = createdAtMs
)

fun CachedFoodProductEntity.toOpenFoodFactsProduct(): OpenFoodFactsProduct = OpenFoodFactsProduct(
    code = code,
    name = name,
    brand = brand,
    kcalPer100g = kcalPer100g,
    proteinPer100g = proteinPer100g,
    carbsPer100g = carbsPer100g,
    fatPer100g = fatPer100g,
    fiberPer100g = fiberPer100g,
    servingGrams = servingGrams,
    servingLabel = servingLabel,
    novaGroup = novaGroup,
    nutriScore = nutriScore,
    imageSmallUrl = imageSmallUrl,
    isLocalCiqual = source == FoodCatalogSource.CIQUAL_ANSES,
    isFromLocalCache = true,
    isUserLocal = source == FoodCatalogSource.USER_LOCAL
)

fun OpenFoodFactsProduct.toCachedEntity(
    cachedAtMs: Long = System.currentTimeMillis()
): CachedFoodProductEntity = CachedFoodProductEntity(
    code = code.trim(),
    source = when {
        isLocalCiqual -> FoodCatalogSource.CIQUAL_ANSES
        isUserLocal -> FoodCatalogSource.USER_LOCAL
        else -> FoodCatalogSource.OPEN_FOOD_FACTS
    },
    name = name,
    normalizedName = OpenFoodFactsService.normalizeForSearch(name),
    brand = brand,
    normalizedBrand = OpenFoodFactsService.normalizeForSearch(brand),
    category = when {
        isLocalCiqual -> "Ciqual · ANSES"
        isUserLocal -> "Fiche locale"
        else -> "Open Food Facts"
    },
    kcalPer100g = kcalPer100g,
    proteinPer100g = proteinPer100g,
    carbsPer100g = carbsPer100g,
    fatPer100g = fatPer100g,
    fiberPer100g = fiberPer100g,
    servingGrams = servingGrams,
    servingLabel = servingLabel,
    novaGroup = novaGroup,
    nutriScore = nutriScore,
    imageSmallUrl = imageSmallUrl,
    cachedAtMs = cachedAtMs
)
