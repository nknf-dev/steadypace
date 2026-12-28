package com.example.data.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.changes.DeletionChange
import androidx.health.connect.client.changes.UpsertionChange
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.MealType as HcMealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ChangesTokenRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import com.example.BuildConfig
import com.example.data.local.HealthRepository
import com.example.domain.ActivityDataSource
import com.example.domain.ChecklistHabit
import com.example.domain.MealEntry
import com.example.domain.MealType
import com.example.domain.WeightEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.reflect.KClass

private const val TAG = "HealthConnectManager"
private const val HEALTH_CONNECT_PROVIDER_PACKAGE = "com.google.android.apps.healthdata"

enum class HealthConnectAvailability {
    CHECKING,
    AVAILABLE,
    UPDATE_OR_INSTALL_REQUIRED,
    UNAVAILABLE
}

enum class HealthConnectErrorCode {
    UNAVAILABLE,
    PERMISSIONS_MISSING
}

class HealthConnectException(val code: HealthConnectErrorCode) : IllegalStateException(code.name)

data class RawStepRecordSummary(
    val originPackage: String,
    val count: Long
)

data class RawEnergyRecordSummary(
    val originPackage: String,
    val kcal: Double
)

data class DeduplicatedStepsResult(
    val totalSteps: Int,
    val primaryOriginPackage: String?,
    val rawRecordCount: Int,
    val perOriginTotals: Map<String, Long>
)

data class HealthConnectWeightSample(
    val epochDay: Long,
    val weightKg: Double,
    val timestampMs: Long
)

data class HealthConnectDailyMetrics(
    val epochDay: Long,
    val steps: Int,
    val activeCaloriesKcal: Int,
    val cardioMinutes: Int,
    val strengthDone: Boolean,
    val sleepHours: Double? = null,
    val hydrationMl: Int = 0
)

data class HealthConnectSyncPayload(
    val todayEpochDay: Long,
    val todaySteps: Int,
    val todayActiveCaloriesKcal: Int,
    val todayCardioMinutes: Int,
    val todayStrengthDone: Boolean,
    val todaySleepHours: Double? = null,
    val todayHydrationMl: Int = 0,
    val primaryStepOriginPackage: String?,
    val rawStepsRecordCount: Int,
    val hasDataInWindow: Boolean,
    val hasHistoricalData: Boolean,
    val backfillDaysMetrics: List<HealthConnectDailyMetrics> = emptyList(),
    val recentWeights: List<HealthConnectWeightSample> = emptyList(),
    val syncedAtMs: Long = System.currentTimeMillis()
)

data class HealthConnectIncrementalSyncResult(
    val updatedDaysCount: Int,
    val importedWeightsCount: Int,
    val tokenRefreshed: Boolean
)

/**
 * Explicit, non-ambiguous state model separating availability, permissionGranted,
 * optional capabilities (write nutrition, background sync, extended history),
 * hasDataInWindow, hasHistoricalData, syncing/backfill progress, and lastSyncError.
 */
data class HealthConnectSyncState(
    val availability: HealthConnectAvailability = HealthConnectAvailability.CHECKING,
    val unavailableReason: String? = null,
    val canInstallFromPlayStore: Boolean = false,
    val permissionGranted: Boolean = false,
    val enabledByUser: Boolean = true,
    val writeNutritionGranted: Boolean = false,
    val writeNutritionEnabled: Boolean = false,
    val backgroundSyncGranted: Boolean = false,
    val backgroundSyncEnabled: Boolean = false,
    val historyReadGranted: Boolean = false,
    val isSyncing: Boolean = false,
    val isBackfilling: Boolean = false,
    val hasDataInWindow: Boolean = false,
    val hasHistoricalData: Boolean = true,
    val lastSyncedAtMs: Long? = null,
    val lastSyncedTimeShort: String? = null,
    val lastSyncError: String? = null,
    val todaySteps: Int = 0,
    val todayActiveKcal: Int = 0,
    val todayWorkoutMinutes: Int = 0,
    val todaySleepHours: Double? = null,
    val todayHydrationMl: Int = 0,
    val importedWeightCount: Int = 0,
    val primaryStepSourceLabel: String? = null,
    val rawStepsRecordCount: Int = 0,
    val backfillSummary: String? = null
) {
    val isConnectedAndActive: Boolean
        get() = availability == HealthConnectAvailability.AVAILABLE && permissionGranted && enabledByUser
}

/**
 * Manages synchronization with Samsung Health / Android Health Connect API:
 * - Graceful partial-permission reads (steps, active/total calories, exercise, weight, sleep, hydration)
 *   so denying optional records never blocks the app.
 * - Opt-in bidirectional write of SteadyPace meals as Health Connect `NutritionRecord`.
 * - Incremental background sync via `getChangesToken()` / `getChanges()` + WorkManager.
 * - Extended initial historical import window (up to 90 days when `READ_HEALTH_DATA_HISTORY` is granted,
 *   otherwise up to 30 days).
 */
object HealthConnectManager {

    private val SAMSUNG_HEALTH_PACKAGES = listOf(
        "com.sec.android.app.shealth",
        "com.samsung.android.app.shealth",
        "com.samsung.android.wear.shealth",
        "com.samsung.android.health"
    )

    val PERM_READ_STEPS: String = HealthPermission.getReadPermission(StepsRecord::class)
    val PERM_READ_ACTIVE_KCAL: String = HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
    val PERM_READ_EXERCISE: String = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
    val PERM_READ_WEIGHT: String = HealthPermission.getReadPermission(WeightRecord::class)
    val PERM_READ_SLEEP: String = HealthPermission.getReadPermission(SleepSessionRecord::class)
    val PERM_READ_HYDRATION: String = HealthPermission.getReadPermission(HydrationRecord::class)
    val PERM_WRITE_NUTRITION: String = HealthPermission.getWritePermission(NutritionRecord::class)
    val PERM_READ_BACKGROUND: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND
    val PERM_READ_HISTORY: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY

    /**
     * Full set of read permissions requested on initial Health Connect onboarding.
     * Any subset granted by the user is honored without blocking the app.
     */
    val READ_PERMISSIONS: Set<String> = setOf(
        PERM_READ_STEPS,
        PERM_READ_ACTIVE_KCAL,
        PERM_READ_EXERCISE,
        PERM_READ_WEIGHT,
        PERM_READ_SLEEP,
        PERM_READ_HYDRATION
    )

    val OPTIONAL_ADVANCED_PERMISSIONS: Set<String> = setOf(
        PERM_WRITE_NUTRITION,
        PERM_READ_BACKGROUND,
        PERM_READ_HISTORY
    )

    fun checkAvailability(context: Context): HealthConnectAvailability {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return HealthConnectAvailability.UNAVAILABLE
        }
        return try {
            when (HealthConnectClient.getSdkStatus(context, HEALTH_CONNECT_PROVIDER_PACKAGE)) {
                HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
                HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                    HealthConnectAvailability.UPDATE_OR_INSTALL_REQUIRED
                else -> HealthConnectAvailability.UNAVAILABLE
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query Health Connect availability", e)
            HealthConnectAvailability.UNAVAILABLE
        }
    }

    fun getClientOrNull(context: Context): HealthConnectClient? {
        if (checkAvailability(context) != HealthConnectAvailability.AVAILABLE) return null
        return try {
            HealthConnectClient.getOrCreate(context)
        } catch (e: Exception) {
            Log.w(TAG, "HealthConnectClient.getOrCreate failed", e)
            null
        }
    }

    suspend fun getGrantedPermissions(context: Context): Set<String> = withContext(Dispatchers.IO) {
        val client = getClientOrNull(context) ?: return@withContext emptySet()
        runCatching { client.permissionController.getGrantedPermissions() }
            .onFailure { Log.w(TAG, "Failed checking granted Health Connect permissions", it) }
            .getOrDefault(emptySet())
    }

    /**
     * Returns true when at least one SteadyPace read permission is granted so optional
     * refusals (e.g. weight, sleep, hydration) never lock out step or workout sync.
     */
    suspend fun hasAnyReadPermission(context: Context): Boolean {
        val granted = getGrantedPermissions(context)
        return granted.any { it in READ_PERMISSIONS }
    }

    suspend fun hasAllPermissions(context: Context): Boolean = hasAnyReadPermission(context)

    fun isBackgroundReadSupported(client: HealthConnectClient): Boolean = runCatching {
        client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    }.getOrDefault(false)

    fun isHistoryReadSupported(client: HealthConnectClient): Boolean = runCatching {
        client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    }.getOrDefault(false)

    /**
     * Deduplicates raw StepsRecord entries by originApp package name.
     * Priority: Samsung Health / Samsung Watch first, then highest single-source total,
     * falling back to Health Connect's native aggregate when available.
     */
    internal fun deduplicateStepsByOrigin(
        records: List<RawStepRecordSummary>,
        aggregateFallbackTotal: Long? = null
    ): DeduplicatedStepsResult {
        if (records.isEmpty()) {
            val fallback = (aggregateFallbackTotal ?: 0L).toInt().coerceIn(0, 100_000)
            return DeduplicatedStepsResult(
                totalSteps = fallback,
                primaryOriginPackage = null,
                rawRecordCount = 0,
                perOriginTotals = emptyMap()
            )
        }

        val perOrigin = linkedMapOf<String, Long>()
        for (rec in records) {
            val pkg = rec.originPackage.ifBlank { "unknown" }
            perOrigin[pkg] = (perOrigin[pkg] ?: 0L) + rec.count.coerceAtLeast(0L)
        }

        val samsungMatch = SAMSUNG_HEALTH_PACKAGES.firstOrNull { pkg ->
            (perOrigin[pkg] ?: 0L) > 0L
        } ?: perOrigin.keys.firstOrNull { pkg ->
            pkg.contains("samsung", ignoreCase = true) || pkg.contains("shealth", ignoreCase = true)
        }

        val chosenOrigin = samsungMatch ?: perOrigin.maxByOrNull { it.value }?.key
        val chosenTotal = chosenOrigin?.let { perOrigin[it] } ?: 0L

        val finalSteps = if (chosenTotal > 0L) chosenTotal else (aggregateFallbackTotal ?: 0L)
        return DeduplicatedStepsResult(
            totalSteps = finalSteps.toInt().coerceIn(0, 100_000),
            primaryOriginPackage = chosenOrigin,
            rawRecordCount = records.size,
            perOriginTotals = perOrigin
        )
    }

    /**
     * Deduplicates raw ActiveCaloriesBurnedRecord entries by originApp package name
     * using the same Samsung Health priority as step deduplication.
     */
    internal fun deduplicateActiveKcalByOrigin(
        records: List<RawEnergyRecordSummary>,
        aggregateFallbackKcal: Double? = null
    ): Int {
        if (records.isEmpty()) {
            return (aggregateFallbackKcal ?: 0.0).roundToInt().coerceIn(0, 8_000)
        }
        val perOrigin = linkedMapOf<String, Double>()
        for (rec in records) {
            val pkg = rec.originPackage.ifBlank { "unknown" }
            perOrigin[pkg] = (perOrigin[pkg] ?: 0.0) + rec.kcal.coerceAtLeast(0.0)
        }
        val samsungMatch = SAMSUNG_HEALTH_PACKAGES.firstOrNull { pkg ->
            (perOrigin[pkg] ?: 0.0) > 0.0
        } ?: perOrigin.keys.firstOrNull { pkg ->
            pkg.contains("samsung", ignoreCase = true) || pkg.contains("shealth", ignoreCase = true)
        }
        val chosenTotal = samsungMatch?.let { perOrigin[it] } ?: perOrigin.values.maxOrNull() ?: 0.0
        val finalKcal = if (chosenTotal > 0.0) chosenTotal else (aggregateFallbackKcal ?: 0.0)
        return finalKcal.roundToInt().coerceIn(0, 8_000)
    }

    internal fun mapToHealthConnectMealType(mealType: MealType): Int = when (mealType) {
        MealType.BREAKFAST -> HcMealType.MEAL_TYPE_BREAKFAST
        MealType.LUNCH -> HcMealType.MEAL_TYPE_LUNCH
        MealType.DINNER -> HcMealType.MEAL_TYPE_DINNER
        MealType.SNACK -> HcMealType.MEAL_TYPE_SNACK
    }

    internal fun roundSleepHours(durationMinutes: Long): Double {
        val hours = (durationMinutes.coerceIn(0L, 1440L) / 60.0)
        return (hours * 2.0).roundToInt() / 2.0
    }

    fun formatOriginLabel(packageName: String?): String? {
        if (packageName.isNullOrBlank()) return null
        return when {
            packageName.contains("shealth", ignoreCase = true) ||
                packageName.contains("samsung", ignoreCase = true) -> "Samsung Health"
            packageName.contains("google.android.apps.fitness", ignoreCase = true) -> "Google Fit"
            packageName.contains("garmin", ignoreCase = true) -> "Garmin"
            packageName.contains("fitbit", ignoreCase = true) -> "Fitbit"
            else -> "Health Connect"
        }
    }

    /**
     * Opt-in bidirectional export: writes a logged SteadyPace meal to Health Connect as a
     * `NutritionRecord` when `WRITE_NUTRITION` permission is granted. Never throws on failure.
     */
    suspend fun writeNutritionMeal(
        context: Context,
        meal: MealEntry
    ): Boolean = withContext(Dispatchers.IO) {
        val client = getClientOrNull(context) ?: return@withContext false
        val granted = runCatching { client.permissionController.getGrantedPermissions() }
            .getOrDefault(emptySet())
        if (PERM_WRITE_NUTRITION !in granted) return@withContext false

        val zone = ZoneId.systemDefault()
        val endInstant = Instant.ofEpochMilli(meal.timestampMs.coerceAtLeast(1_000L))
        val startInstant = endInstant.minusSeconds(15 * 60L)
        val startOffset = zone.rules.getOffset(startInstant)
        val endOffset = zone.rules.getOffset(endInstant)

        val record = NutritionRecord(
            startTime = startInstant,
            startZoneOffset = startOffset,
            endTime = endInstant,
            endZoneOffset = endOffset,
            metadata = Metadata.manualEntry(
                clientRecordId = if (meal.id > 0L) "steadypace_meal_${meal.id}" else "steadypace_meal_${meal.timestampMs}"
            ),
            name = meal.name.take(120),
            mealType = mapToHealthConnectMealType(meal.mealType),
            energy = Energy.kilocalories(meal.caloriesKcal.toDouble().coerceAtLeast(0.0)),
            protein = Mass.grams(meal.proteinG.coerceAtLeast(0.0)),
            totalCarbohydrate = Mass.grams(meal.carbsG.coerceAtLeast(0.0)),
            totalFat = Mass.grams(meal.fatG.coerceAtLeast(0.0)),
            dietaryFiber = Mass.grams(meal.fiberG.coerceAtLeast(0.0))
        )

        runCatching {
            client.insertRecords(listOf(record))
            true
        }.onFailure { err ->
            Log.w(TAG, "Failed writing NutritionRecord to Health Connect", err)
        }.getOrDefault(false)
    }

    /**
     * Reads today's and optional historical metrics using only the permissions actually granted
     * by the user. Supports up to 90 days of history when `READ_HEALTH_DATA_HISTORY` is granted
     * (capped at 30 days otherwise).
     */
    suspend fun readTodayAndRecentMetrics(
        context: Context,
        backfillDays: Int = 0
    ): HealthConnectSyncPayload = withContext(Dispatchers.IO) {
        val client = getClientOrNull(context)
            ?: throw HealthConnectException(HealthConnectErrorCode.UNAVAILABLE)

        val granted = client.permissionController.getGrantedPermissions()
        if (granted.none { it in READ_PERMISSIONS }) {
            throw SecurityException(HealthConnectErrorCode.PERMISSIONS_MISSING.name)
        }

        val canSteps = PERM_READ_STEPS in granted
        val canActiveKcal = PERM_READ_ACTIVE_KCAL in granted
        val canExercise = PERM_READ_EXERCISE in granted
        val canWeight = PERM_READ_WEIGHT in granted
        val canSleep = PERM_READ_SLEEP in granted
        val canHydration = PERM_READ_HYDRATION in granted
        val canHistory = PERM_READ_HISTORY in granted

        val maxAllowedBackfill = if (canHistory) 90 else 30
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val todayEpochDay = today.toEpochDay()
        val startOfToday = today.atStartOfDay(zone).toInstant()
        val now = Instant.now()
        val safeBackfillDays = backfillDays.coerceIn(0, maxAllowedBackfill)

        // 1. Steps + Active Calories today
        val rawStepSummaries = if (canSteps) {
            runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = StepsRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(startOfToday, now)
                    )
                ).records.map {
                    RawStepRecordSummary(
                        originPackage = it.metadata.dataOrigin.packageName,
                        count = it.count
                    )
                }
            }.getOrDefault(emptyList())
        } else emptyList()

        val rawActiveKcalSummaries = if (canActiveKcal) {
            runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = ActiveCaloriesBurnedRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(startOfToday, now)
                    )
                ).records.map {
                    RawEnergyRecordSummary(
                        originPackage = it.metadata.dataOrigin.packageName,
                        kcal = it.energy.inKilocalories
                    )
                }
            }.getOrDefault(emptyList())
        } else emptyList()

        val aggregateMetrics = buildSet {
            if (canSteps) add(StepsRecord.COUNT_TOTAL)
            if (canActiveKcal) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            if (canHydration) add(HydrationRecord.VOLUME_TOTAL)
        }
        val aggregateToday = if (aggregateMetrics.isNotEmpty()) {
            runCatching {
                client.aggregate(
                    AggregateRequest(
                        metrics = aggregateMetrics,
                        timeRangeFilter = TimeRangeFilter.between(startOfToday, now)
                    )
                )
            }.getOrNull()
        } else null

        val aggregateStepsToday = if (canSteps) aggregateToday?.get(StepsRecord.COUNT_TOTAL) else null
        val deduplicatedSteps = deduplicateStepsByOrigin(rawStepSummaries, aggregateStepsToday)

        val aggregateActiveKcalToday = if (canActiveKcal) {
            aggregateToday?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories
        } else null
        val activeKcalToday = deduplicateActiveKcalByOrigin(rawActiveKcalSummaries, aggregateActiveKcalToday)

        // 2. Exercise sessions today
        var workoutMinutes = 0
        var strengthDone = false
        var exerciseRecordsCount = 0
        if (canExercise) {
            val sessions = runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = ExerciseSessionRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(startOfToday, now)
                    )
                ).records
            }.getOrDefault(emptyList())
            exerciseRecordsCount = sessions.size
            for (session in sessions) {
                val mins = Duration.between(session.startTime, session.endTime).toMinutes().toInt().coerceAtLeast(0)
                workoutMinutes += mins
                if (session.exerciseType in STRENGTH_EXERCISE_TYPES) {
                    strengthDone = true
                }
            }
        }

        // 3. Sleep sessions waking up today (query from yesterday 12:00 -> now to capture overnight sleep)
        val todaySleepHours: Double? = if (canSleep) {
            val sleepQueryStart = today.minusDays(1).atTime(12, 0).atZone(zone).toInstant()
            val sleepMinutesToday = runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = SleepSessionRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(sleepQueryStart, now)
                    )
                ).records
                    .filter { it.endTime.atZone(zone).toLocalDate().toEpochDay() == todayEpochDay }
                    .sumOf { Duration.between(it.startTime, it.endTime).toMinutes().coerceAtLeast(0L) }
            }.getOrDefault(0L)
            if (sleepMinutesToday >= 30L) roundSleepHours(sleepMinutesToday) else null
        } else null

        // 4. Hydration today
        val todayHydrationMl: Int = if (canHydration) {
            val aggMl = aggregateToday?.get(HydrationRecord.VOLUME_TOTAL)?.inMilliliters?.roundToInt()
            (aggMl ?: 0).coerceIn(0, 8_000)
        } else 0

        // 5. Historical check
        val historyCheckStart = today.minusDays(maxOf(7, safeBackfillDays).toLong()).atStartOfDay(zone).toInstant()
        val hasPastSteps = if (canSteps) {
            runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = StepsRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(historyCheckStart, startOfToday)
                    )
                ).records.isNotEmpty()
            }.getOrDefault(false)
        } else false

        // 6. Weight records (last 14 days, or backfillDays if larger)
        val weightsByDay = linkedMapOf<Long, HealthConnectWeightSample>()
        if (canWeight) {
            val weightWindowDays = maxOf(14, safeBackfillDays).toLong()
            val weightStart = today.minusDays(weightWindowDays).atStartOfDay(zone).toInstant()
            val weightRecords = runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = WeightRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(weightStart, now)
                    )
                ).records
            }.getOrDefault(emptyList())
            for (record in weightRecords.sortedBy { it.time }) {
                val kg = record.weight.inKilograms
                if (kg in 30.0..300.0) {
                    val day = record.time.atZone(zone).toLocalDate().toEpochDay()
                    weightsByDay[day] = HealthConnectWeightSample(
                        epochDay = day,
                        weightKg = (kg * 10.0).roundToInt() / 10.0,
                        timestampMs = record.time.toEpochMilli()
                    )
                }
            }
        }

        val hasHistoricalData = hasPastSteps || weightsByDay.keys.any { it < todayEpochDay }

        // 7. Optional backfill for past days (steps, active kcal, workouts, sleep, hydration)
        val backfillMetrics = mutableListOf<HealthConnectDailyMetrics>()
        if (safeBackfillDays > 0) {
            val backfillStart = today.minusDays(safeBackfillDays.toLong()).atStartOfDay(zone).toInstant()
            val pastSteps = if (canSteps) {
                runCatching {
                    client.readRecords(
                        ReadRecordsRequest(StepsRecord::class, TimeRangeFilter.between(backfillStart, startOfToday))
                    ).records.groupBy { it.startTime.atZone(zone).toLocalDate().toEpochDay() }
                }.getOrDefault(emptyMap())
            } else emptyMap()

            val pastActiveKcal = if (canActiveKcal) {
                runCatching {
                    client.readRecords(
                        ReadRecordsRequest(ActiveCaloriesBurnedRecord::class, TimeRangeFilter.between(backfillStart, startOfToday))
                    ).records.groupBy { it.startTime.atZone(zone).toLocalDate().toEpochDay() }
                }.getOrDefault(emptyMap())
            } else emptyMap()

            val pastExercises = if (canExercise) {
                runCatching {
                    client.readRecords(
                        ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.between(backfillStart, startOfToday))
                    ).records.groupBy { it.startTime.atZone(zone).toLocalDate().toEpochDay() }
                }.getOrDefault(emptyMap())
            } else emptyMap()

            val pastSleepByWakeDay = if (canSleep) {
                runCatching {
                    client.readRecords(
                        ReadRecordsRequest(SleepSessionRecord::class, TimeRangeFilter.between(backfillStart, startOfToday))
                    ).records.groupBy { it.endTime.atZone(zone).toLocalDate().toEpochDay() }
                }.getOrDefault(emptyMap())
            } else emptyMap()

            val pastHydrationByDay = if (canHydration) {
                runCatching {
                    client.readRecords(
                        ReadRecordsRequest(HydrationRecord::class, TimeRangeFilter.between(backfillStart, startOfToday))
                    ).records.groupBy { it.startTime.atZone(zone).toLocalDate().toEpochDay() }
                }.getOrDefault(emptyMap())
            } else emptyMap()

            val allDays = (
                pastSteps.keys + pastActiveKcal.keys + pastExercises.keys +
                    pastSleepByWakeDay.keys + pastHydrationByDay.keys
                ).filter { it < todayEpochDay }.sorted()

            for (day in allDays) {
                val daySteps = deduplicateStepsByOrigin(
                    pastSteps[day].orEmpty().map { RawStepRecordSummary(it.metadata.dataOrigin.packageName, it.count) }
                ).totalSteps
                val dayKcal = deduplicateActiveKcalByOrigin(
                    pastActiveKcal[day].orEmpty().map { RawEnergyRecordSummary(it.metadata.dataOrigin.packageName, it.energy.inKilocalories) }
                )
                val daySessions = pastExercises[day].orEmpty()
                val dayCardio = daySessions.sumOf {
                    Duration.between(it.startTime, it.endTime).toMinutes().toInt().coerceAtLeast(0)
                }.coerceIn(0, 360)
                val dayStrength = daySessions.any { it.exerciseType in STRENGTH_EXERCISE_TYPES }
                val sleepMins = pastSleepByWakeDay[day].orEmpty().sumOf {
                    Duration.between(it.startTime, it.endTime).toMinutes().coerceAtLeast(0L)
                }
                val daySleepHours = if (sleepMins >= 30L) roundSleepHours(sleepMins) else null
                val dayHydrationMl = pastHydrationByDay[day].orEmpty()
                    .sumOf { it.volume.inMilliliters }
                    .roundToInt()
                    .coerceIn(0, 8_000)

                if (daySteps > 0 || dayKcal > 0 || dayCardio > 0 || dayStrength || daySleepHours != null || dayHydrationMl > 0) {
                    backfillMetrics.add(
                        HealthConnectDailyMetrics(
                            epochDay = day,
                            steps = daySteps,
                            activeCaloriesKcal = dayKcal,
                            cardioMinutes = dayCardio,
                            strengthDone = dayStrength,
                            sleepHours = daySleepHours,
                            hydrationMl = dayHydrationMl
                        )
                    )
                }
            }
        }

        // Prime or refresh the changes token when absent or when granted permissions expanded/changed
        runCatching {
            val prefsStore = HealthConnectPreferencesStore(context)
            val recordTypes = grantedReadRecordTypes(granted)
            if (recordTypes.isNotEmpty()) {
                val permsSignature = computePermissionsSignature(recordTypes)
                val storedToken = prefsStore.getChangesToken()
                val storedSignature = prefsStore.getChangesTokenPermissionsSignature()
                if (storedToken == null || storedSignature != permsSignature) {
                    val token = client.getChangesToken(ChangesTokenRequest(recordTypes = recordTypes))
                    prefsStore.saveChangesToken(token, permsSignature)
                }
            }
        }

        val hasDataInWindow = deduplicatedSteps.totalSteps > 0 ||
            activeKcalToday > 0 ||
            workoutMinutes > 0 ||
            todaySleepHours != null ||
            todayHydrationMl > 0 ||
            weightsByDay.isNotEmpty() ||
            backfillMetrics.isNotEmpty()

        if (BuildConfig.DEBUG) {
            Log.d(
                TAG,
                "Actualisation Health Connect (${zone.id}) : " +
                    "pas=${deduplicatedSteps.totalSteps}, kcalActives=$activeKcalToday, " +
                    "séances=$exerciseRecordsCount ($workoutMinutes min), sommeil=${todaySleepHours ?: "-"}h, " +
                    "hydratation=${todayHydrationMl}ml, pesées=${weightsByDay.size}, backfill=${backfillMetrics.size}j"
            )
        }

        HealthConnectSyncPayload(
            todayEpochDay = todayEpochDay,
            todaySteps = deduplicatedSteps.totalSteps,
            todayActiveCaloriesKcal = activeKcalToday,
            todayCardioMinutes = workoutMinutes.coerceIn(0, 360),
            todayStrengthDone = strengthDone,
            todaySleepHours = todaySleepHours,
            todayHydrationMl = todayHydrationMl,
            primaryStepOriginPackage = deduplicatedSteps.primaryOriginPackage,
            rawStepsRecordCount = deduplicatedSteps.rawRecordCount,
            hasDataInWindow = hasDataInWindow,
            hasHistoricalData = hasHistoricalData,
            backfillDaysMetrics = backfillMetrics,
            recentWeights = weightsByDay.values.toList()
        )
    }

    internal fun computeIncrementalLookbackDays(
        affectedDays: Set<Long>,
        todayEpochDay: Long,
        maxDays: Int = 7
    ): Int {
        if (affectedDays.isEmpty()) return 0
        val oldestLookback = affectedDays.maxOfOrNull { (todayEpochDay - it).toInt().coerceAtLeast(0) } ?: 0
        return oldestLookback.coerceIn(0, maxDays.coerceAtLeast(0))
    }

    internal fun computePermissionsSignature(recordTypes: Set<KClass<out Record>>): String =
        recordTypes.mapNotNull { it.qualifiedName ?: it.simpleName }.sorted().joinToString("|")

    /**
     * Lightweight incremental sync using Health Connect `getChangesToken()` / `getChanges()`
     * designed for periodic WorkManager execution with `READ_HEALTH_DATA_IN_BACKGROUND`.
     */
    suspend fun syncIncrementalChanges(
        context: Context,
        repository: HealthRepository
    ): HealthConnectIncrementalSyncResult = withContext(Dispatchers.IO) {
        val client = getClientOrNull(context)
            ?: return@withContext HealthConnectIncrementalSyncResult(0, 0, false)
        val granted = runCatching { client.permissionController.getGrantedPermissions() }
            .getOrDefault(emptySet())
        val recordTypes = grantedReadRecordTypes(granted)
        if (recordTypes.isEmpty()) {
            return@withContext HealthConnectIncrementalSyncResult(0, 0, false)
        }

        val prefsStore = HealthConnectPreferencesStore(context)
        val permsSignature = computePermissionsSignature(recordTypes)
        val existingToken = prefsStore.getChangesToken()
        val storedSignature = prefsStore.getChangesTokenPermissionsSignature()

        if (existingToken == null || storedSignature != permsSignature) {
            val newToken = client.getChangesToken(ChangesTokenRequest(recordTypes = recordTypes))
            val payload = readTodayAndRecentMetrics(context, backfillDays = 0)
            val importedWeights = applyPayloadToRepository(payload, repository)
            // Persist the new changes token only after read & Room write succeeded
            prefsStore.saveChangesToken(newToken, permsSignature)
            prefsStore.setLastBackgroundSyncMs(System.currentTimeMillis())
            return@withContext HealthConnectIncrementalSyncResult(
                updatedDaysCount = if (payload.hasDataInWindow) 1 else 0,
                importedWeightsCount = importedWeights,
                tokenRefreshed = true
            )
        }

        val zone = ZoneId.systemDefault()
        val affectedDays = mutableSetOf<Long>()
        val changedWeights = mutableListOf<HealthConnectWeightSample>()
        var hasDeletionChange = false
        var currentToken: String = existingToken
        var tokenExpired = false
        var pageCount = 0

        do {
            val response = client.getChanges(currentToken)
            if (response.changesTokenExpired) {
                tokenExpired = true
                break
            }
            for (change in response.changes) {
                when (change) {
                    is UpsertionChange -> {
                        when (val rec = change.record) {
                            is StepsRecord -> affectedDays.add(rec.startTime.atZone(zone).toLocalDate().toEpochDay())
                            is ActiveCaloriesBurnedRecord -> affectedDays.add(rec.startTime.atZone(zone).toLocalDate().toEpochDay())
                            is ExerciseSessionRecord -> affectedDays.add(rec.startTime.atZone(zone).toLocalDate().toEpochDay())
                            is SleepSessionRecord -> affectedDays.add(rec.endTime.atZone(zone).toLocalDate().toEpochDay())
                            is HydrationRecord -> affectedDays.add(rec.startTime.atZone(zone).toLocalDate().toEpochDay())
                            is WeightRecord -> {
                                val kg = rec.weight.inKilograms
                                if (kg in 30.0..300.0) {
                                    val day = rec.time.atZone(zone).toLocalDate().toEpochDay()
                                    affectedDays.add(day)
                                    changedWeights.add(
                                        HealthConnectWeightSample(
                                            epochDay = day,
                                            weightKg = (kg * 10.0).roundToInt() / 10.0,
                                            timestampMs = rec.time.toEpochMilli()
                                        )
                                    )
                                }
                            }
                        }
                    }
                    is DeletionChange -> {
                        hasDeletionChange = true
                    }
                }
            }
            currentToken = response.nextChangesToken
            pageCount++
        } while (response.hasMore && pageCount < 10)

        if (tokenExpired) {
            val refreshedToken = client.getChangesToken(ChangesTokenRequest(recordTypes = recordTypes))
            val payload = readTodayAndRecentMetrics(context, backfillDays = 0)
            val importedWeights = applyPayloadToRepository(payload, repository)
            prefsStore.saveChangesToken(refreshedToken, permsSignature)
            prefsStore.setLastBackgroundSyncMs(System.currentTimeMillis())
            return@withContext HealthConnectIncrementalSyncResult(
                updatedDaysCount = if (payload.hasDataInWindow) 1 else 0,
                importedWeightsCount = importedWeights,
                tokenRefreshed = true
            )
        }

        var importedWeights = 0
        if (affectedDays.isNotEmpty() || hasDeletionChange) {
            val todayEpochDay = LocalDate.now(zone).toEpochDay()
            val maxLookback = if (affectedDays.isNotEmpty()) {
                computeIncrementalLookbackDays(affectedDays, todayEpochDay, maxDays = 7)
            } else {
                1
            }
            val payload = readTodayAndRecentMetrics(context, backfillDays = maxLookback)
            importedWeights = applyPayloadToRepository(payload, repository)
        } else if (changedWeights.isNotEmpty()) {
            importedWeights = importWeightSamples(changedWeights, repository, LocalDate.now(zone).toEpochDay())
        }

        // Advance the changes token only after Health Connect reads & Room writes succeed
        prefsStore.saveChangesToken(currentToken, permsSignature)
        prefsStore.setLastBackgroundSyncMs(System.currentTimeMillis())
        HealthConnectIncrementalSyncResult(
            updatedDaysCount = if (affectedDays.isNotEmpty()) affectedDays.size else if (hasDeletionChange) 1 else 0,
            importedWeightsCount = importedWeights,
            tokenRefreshed = false
        )
    }

    suspend fun applyPayloadToRepository(
        payload: HealthConnectSyncPayload,
        repository: HealthRepository
    ): Int {
        val today = payload.todayEpochDay
        repository.updateDailyLog(today) { log ->
            val hasHcActivity = payload.todaySteps > 0 || payload.todayActiveCaloriesKcal > 0 ||
                payload.todayCardioMinutes > 0 || payload.todayStrengthDone
            var updated = log.copy(
                steps = if (payload.todaySteps > 0) payload.todaySteps else log.steps,
                activeCaloriesBurned = if (payload.todayActiveCaloriesKcal > 0) payload.todayActiveCaloriesKcal else log.activeCaloriesBurned,
                cardioMinutes = max(log.cardioMinutes, payload.todayCardioMinutes),
                resistanceTrainingDone = log.resistanceTrainingDone || payload.todayStrengthDone,
                sleepHours = payload.todaySleepHours ?: log.sleepHours,
                waterMl = max(log.waterMl, payload.todayHydrationMl),
                activitySource = if (hasHcActivity) ActivityDataSource.HEALTH_CONNECT else log.activitySource
            )
            if (hasHcActivity) updated = updated.clearHabitDismissed(ChecklistHabit.STEPS_ACTIVITY)
            if (payload.todayHydrationMl > 0) updated = updated.clearHabitDismissed(ChecklistHabit.WATER)
            updated
        }

        for (dayMetric in payload.backfillDaysMetrics) {
            repository.updateDailyLog(dayMetric.epochDay) { log ->
                log.copy(
                    steps = max(log.steps, dayMetric.steps),
                    activeCaloriesBurned = max(log.activeCaloriesBurned, dayMetric.activeCaloriesKcal),
                    cardioMinutes = max(log.cardioMinutes, dayMetric.cardioMinutes),
                    resistanceTrainingDone = log.resistanceTrainingDone || dayMetric.strengthDone,
                    sleepHours = log.sleepHours ?: dayMetric.sleepHours,
                    waterMl = max(log.waterMl, dayMetric.hydrationMl),
                    activitySource = if (dayMetric.steps > 0 || dayMetric.activeCaloriesKcal > 0) {
                        ActivityDataSource.HEALTH_CONNECT
                    } else log.activitySource
                )
            }
        }

        return importWeightSamples(payload.recentWeights, repository, today)
    }

    private suspend fun importWeightSamples(
        samples: List<HealthConnectWeightSample>,
        repository: HealthRepository,
        todayEpochDay: Long
    ): Int {
        if (samples.isEmpty()) return 0
        val existingWeights = repository.weightsFlow.first()
        var importedWeights = 0
        var importedTodayWeight = false
        for (sample in samples) {
            val alreadyLogged = existingWeights.any {
                it.dateEpochDay == sample.epochDay && abs(it.weightKg - sample.weightKg) < 0.05
            }
            if (!alreadyLogged) {
                repository.addWeight(
                    WeightEntry(
                        dateEpochDay = sample.epochDay,
                        weightKg = sample.weightKg,
                        retentionNote = "Health Connect",
                        timestampMs = sample.timestampMs
                    )
                )
                importedWeights++
                if (sample.epochDay == todayEpochDay) importedTodayWeight = true
            }
        }
        if (importedTodayWeight) {
            repository.updateDailyLog(todayEpochDay) { it.clearHabitDismissed(ChecklistHabit.MORNING_WEIGH_IN) }
        }
        return importedWeights
    }

    private fun grantedReadRecordTypes(granted: Set<String>): Set<KClass<out Record>> = buildSet {
        if (PERM_READ_STEPS in granted) add(StepsRecord::class)
        if (PERM_READ_ACTIVE_KCAL in granted) add(ActiveCaloriesBurnedRecord::class)
        if (PERM_READ_EXERCISE in granted) add(ExerciseSessionRecord::class)
        if (PERM_READ_WEIGHT in granted) add(WeightRecord::class)
        if (PERM_READ_SLEEP in granted) add(SleepSessionRecord::class)
        if (PERM_READ_HYDRATION in granted) add(HydrationRecord::class)
    }

    fun buildInstallPlayStoreIntent(context: Context): Intent = Intent(Intent.ACTION_VIEW).apply {
        setPackage("com.android.vending")
        data = Uri.parse("market://details?id=$HEALTH_CONNECT_PROVIDER_PACKAGE&url=healthconnect%3A%2F%2Fonboarding")
        putExtra("overlay", true)
        putExtra("callerId", context.packageName)
    }

    fun buildOpenHealthConnectSettingsIntent(): Intent =
        Intent("androidx.health.ACTION_HEALTH_CONNECT_SETTINGS")

    private val STRENGTH_EXERCISE_TYPES = setOf(
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING,
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
        ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS,
        ExerciseSessionRecord.EXERCISE_TYPE_BOOT_CAMP,
        ExerciseSessionRecord.EXERCISE_TYPE_PILATES
    )
}
