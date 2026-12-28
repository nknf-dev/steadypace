package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    suspend fun getProfileOnce(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UserProfileEntity)

    @Query("DELETE FROM user_profile")
    suspend fun clearAll()
}

data class MealNameFrequency(
    val name: String,
    val freq: Int
)

@Dao
interface MealEntryDao {
    @Query("SELECT * FROM meal_entries ORDER BY dateEpochDay DESC, timestampMs DESC")
    fun observeAllMeals(): Flow<List<MealEntryEntity>>

    @Query("SELECT * FROM meal_entries ORDER BY dateEpochDay DESC, timestampMs DESC")
    suspend fun getAllOnce(): List<MealEntryEntity>

    @Query(
        """
        SELECT name, COUNT(*) AS freq FROM meal_entries
        GROUP BY LOWER(name)
        ORDER BY freq DESC, MAX(timestampMs) DESC
        LIMIT :limit
        """
    )
    suspend fun getTopLoggedMealNames(limit: Int = 50): List<MealNameFrequency>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeal(meal: MealEntryEntity): Long

    @Query("DELETE FROM meal_entries WHERE id = :id")
    suspend fun deleteMealById(id: Long)

    @Query("DELETE FROM meal_entries")
    suspend fun clearAll()
}

@Dao
interface WeightEntryDao {
    @Query("SELECT * FROM weight_entries ORDER BY dateEpochDay ASC, timestampMs ASC")
    fun observeAllWeights(): Flow<List<WeightEntryEntity>>

    @Query("SELECT * FROM weight_entries ORDER BY dateEpochDay ASC, timestampMs ASC")
    suspend fun getAllOnce(): List<WeightEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWeight(entry: WeightEntryEntity): Long

    @Query("UPDATE weight_entries SET weightKg = :weightKg, retentionNote = :retentionNote WHERE id = :id")
    suspend fun updateWeight(id: Long, weightKg: Double, retentionNote: String)

    @Query("DELETE FROM weight_entries WHERE id = :id")
    suspend fun deleteWeightById(id: Long)

    @Query("DELETE FROM weight_entries")
    suspend fun clearAll()

    @Query(
        """
        SELECT AVG(weightKg) FROM weight_entries
        WHERE dateEpochDay BETWEEN :startEpochDay AND :endEpochDay
        """
    )
    suspend fun getAverageWeightBetween(startEpochDay: Long, endEpochDay: Long): Double?
}

@Dao
interface WaistEntryDao {
    @Query("SELECT * FROM waist_entries ORDER BY dateEpochDay ASC, timestampMs ASC")
    fun observeAllWaists(): Flow<List<WaistEntryEntity>>

    @Query("SELECT * FROM waist_entries ORDER BY dateEpochDay ASC, timestampMs ASC")
    suspend fun getAllOnce(): List<WaistEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWaist(entry: WaistEntryEntity): Long

    @Query("UPDATE waist_entries SET waistCm = :waistCm WHERE id = :id")
    suspend fun updateWaist(id: Long, waistCm: Double)

    @Query("DELETE FROM waist_entries WHERE id = :id")
    suspend fun deleteWaistById(id: Long)

    @Query("DELETE FROM waist_entries")
    suspend fun clearAll()
}

data class DailyLogRollingAverages(
    val avgSteps: Double?,
    val avgSleepHours: Double?,
    val stepsDaysCount: Int,
    val sleepDaysCount: Int
)

@Dao
interface DailyLogDao {
    @Query("SELECT * FROM daily_logs ORDER BY dateEpochDay DESC")
    fun observeAllLogs(): Flow<List<DailyLogEntity>>

    @Query("SELECT * FROM daily_logs WHERE dateEpochDay = :dateEpochDay LIMIT 1")
    suspend fun getLogByDay(dateEpochDay: Long): DailyLogEntity?

    @Query("SELECT * FROM daily_logs ORDER BY dateEpochDay DESC")
    suspend fun getAllOnce(): List<DailyLogEntity>

    @Query(
        """
        SELECT
            AVG(CASE WHEN steps > 0 THEN steps ELSE NULL END) AS avgSteps,
            AVG(sleepHours) AS avgSleepHours,
            SUM(CASE WHEN steps > 0 THEN 1 ELSE 0 END) AS stepsDaysCount,
            SUM(CASE WHEN sleepHours IS NOT NULL THEN 1 ELSE 0 END) AS sleepDaysCount
        FROM daily_logs
        WHERE dateEpochDay BETWEEN :startEpochDay AND :endEpochDay
        """
    )
    suspend fun getRollingAveragesBetween(startEpochDay: Long, endEpochDay: Long): DailyLogRollingAverages

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLog(log: DailyLogEntity)

    @Query("DELETE FROM daily_logs")
    suspend fun clearAll()
}

@Dao
interface OfflineMealDraftDao {
    @Query("SELECT * FROM offline_meal_drafts ORDER BY createdAtMs DESC")
    fun observeAllDrafts(): Flow<List<OfflineMealDraftEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDraft(draft: OfflineMealDraftEntity): Long

    @Query("DELETE FROM offline_meal_drafts WHERE id = :id")
    suspend fun deleteDraftById(id: Long)

    @Query("DELETE FROM offline_meal_drafts")
    suspend fun clearAll()
}

@Dao
interface FoodCatalogDao {
    @Query("SELECT * FROM food_catalog_cache WHERE code = :code LIMIT 1")
    suspend fun findByCode(code: String): CachedFoodProductEntity?

    @Query(
        """
        SELECT * FROM food_catalog_cache
        WHERE normalizedName LIKE '%' || :normalizedQuery || '%'
           OR normalizedBrand LIKE '%' || :normalizedQuery || '%'
           OR code = :normalizedQuery
        ORDER BY
            CASE WHEN normalizedName = :normalizedQuery THEN 0
                 WHEN normalizedName LIKE :normalizedQuery || '%' THEN 1
                 ELSE 2 END,
            LENGTH(normalizedName) ASC,
            CASE WHEN source = 'USER_LOCAL' THEN 0
                 WHEN source = 'OPEN_FOOD_FACTS' THEN 1
                 ELSE 2 END,
            cachedAtMs DESC
        LIMIT :limit
        """
    )
    suspend fun searchLocal(normalizedQuery: String, limit: Int = 40): List<CachedFoodProductEntity>

    @Query(
        """
        SELECT * FROM food_catalog_cache
        WHERE source IN ('OPEN_FOOD_FACTS', 'USER_LOCAL')
        ORDER BY cachedAtMs DESC
        LIMIT :limit
        """
    )
    fun observeRecentCachedBarcodeProducts(limit: Int = 8): Flow<List<CachedFoodProductEntity>>

    @Query(
        """
        SELECT * FROM food_catalog_cache
        WHERE source IN ('OPEN_FOOD_FACTS', 'USER_LOCAL')
        ORDER BY cachedAtMs DESC
        LIMIT :limit
        """
    )
    suspend fun getRecentCachedBarcodeProducts(limit: Int = 8): List<CachedFoodProductEntity>

    @Query("SELECT * FROM food_catalog_cache")
    suspend fun getAllOnce(): List<CachedFoodProductEntity>

    @Query("SELECT code FROM food_catalog_cache WHERE source = :source")
    suspend fun getCodesBySource(source: String): List<String>

    @Query("SELECT COUNT(*) FROM food_catalog_cache WHERE source = :source")
    suspend fun countBySource(source: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedFoodProductEntity>)

    @Query("DELETE FROM food_catalog_cache WHERE code IN (:codes)")
    suspend fun deleteByCodes(codes: List<String>)

    @Query(
        """
        DELETE FROM food_catalog_cache
        WHERE source = 'OPEN_FOOD_FACTS'
          AND code NOT IN (
              SELECT code FROM food_catalog_cache
              WHERE source = 'OPEN_FOOD_FACTS'
              ORDER BY cachedAtMs DESC
              LIMIT :maxKeep
          )
        """
    )
    suspend fun pruneOldOpenFoodFactsCache(maxKeep: Int = 300)

    @Query("DELETE FROM food_catalog_cache WHERE source = 'OPEN_FOOD_FACTS'")
    suspend fun clearOpenFoodFactsCache()

    @Query("DELETE FROM food_catalog_cache WHERE source != 'CIQUAL_ANSES'")
    suspend fun clearNonCiqualCache()
}
