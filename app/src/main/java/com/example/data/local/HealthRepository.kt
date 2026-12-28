package com.example.data.local

import android.content.Context
import androidx.room.withTransaction
import com.example.data.remote.OpenFoodFactsProduct
import com.example.data.remote.OpenFoodFactsService
import com.example.domain.DailyLog
import com.example.domain.MealEntry
import com.example.domain.OfflineMealDraft
import com.example.domain.UserProfile
import com.example.domain.WaistEntry
import com.example.domain.WeightEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class HealthRepository(private val database: AppDatabase) {
    private val profileDao = database.userProfileDao()
    private val mealDao = database.mealEntryDao()
    private val weightDao = database.weightEntryDao()
    private val waistDao = database.waistEntryDao()
    private val dailyLogDao = database.dailyLogDao()
    private val offlineDraftDao = database.offlineMealDraftDao()
    private val foodCatalogDao = database.foodCatalogDao()
    private val dailyLogMutex = Mutex()

    val profileFlow: Flow<UserProfile?> = profileDao.observeProfile().map { it?.toDomain() }
    val mealsFlow: Flow<List<MealEntry>> = mealDao.observeAllMeals().map { list -> list.map { it.toDomain() } }
    val weightsFlow: Flow<List<WeightEntry>> = weightDao.observeAllWeights().map { list -> list.map { it.toDomain() } }
    val waistsFlow: Flow<List<WaistEntry>> = waistDao.observeAllWaists().map { list -> list.map { it.toDomain() } }
    val dailyLogsFlow: Flow<List<DailyLog>> = dailyLogDao.observeAllLogs().map { list -> list.map { it.toDomain() } }
    val offlineDraftsFlow: Flow<List<OfflineMealDraft>> = offlineDraftDao.observeAllDrafts().map { list -> list.map { it.toDomain() } }
    val recentCachedBarcodeProductsFlow: Flow<List<OpenFoodFactsProduct>> =
        foodCatalogDao.observeRecentCachedBarcodeProducts(limit = 6).map { list ->
            list.map { it.toOpenFoodFactsProduct() }
        }

    suspend fun saveProfile(profile: UserProfile) {
        profileDao.upsertProfile(profile.toEntity())
    }

    suspend fun addMeal(meal: MealEntry): Long = mealDao.insertMeal(meal.toEntity())

    suspend fun deleteMeal(id: Long) {
        mealDao.deleteMealById(id)
    }

    suspend fun addWeight(entry: WeightEntry) {
        database.withTransaction {
            weightDao.insertWeight(entry.toEntity())
            val existing = profileDao.getProfileOnce() ?: return@withTransaction
            val allWeights = weightDao.getAllOnce()
            val latestEntry = allWeights.lastOrNull()
            val latestWeightKg = latestEntry?.weightKg ?: entry.weightKg
            val isLatestOrSameDay = latestEntry == null || entry.dateEpochDay >= latestEntry.dateEpochDay
            val updatedWaistCm = when {
                entry.waistCm != null && (isLatestOrSameDay || existing.waistCm == null) -> entry.waistCm
                else -> existing.waistCm
            }
            profileDao.upsertProfile(
                existing.copy(
                    currentWeightKg = latestWeightKg,
                    waistCm = updatedWaistCm
                )
            )
        }
    }

    suspend fun updateWeight(id: Long, weightKg: Double, retentionNote: String) {
        weightDao.updateWeight(id, weightKg, retentionNote)
        val existing = profileDao.getProfileOnce() ?: return
        val latestWeight = weightDao.getAllOnce().lastOrNull()?.weightKg ?: existing.startWeightKg
        profileDao.upsertProfile(existing.copy(currentWeightKg = latestWeight))
    }

    suspend fun deleteWeight(id: Long) {
        weightDao.deleteWeightById(id)
        val existing = profileDao.getProfileOnce() ?: return
        val remaining = weightDao.getAllOnce()
        val latestWeight = remaining.lastOrNull()?.weightKg ?: existing.startWeightKg
        profileDao.upsertProfile(existing.copy(currentWeightKg = latestWeight))
    }

    suspend fun addWaist(entry: WaistEntry) {
        waistDao.insertWaist(entry.toEntity())
        val existing = profileDao.getProfileOnce() ?: return
        val latestWaist = waistDao.getAllOnce().lastOrNull()?.waistCm ?: entry.waistCm
        profileDao.upsertProfile(existing.copy(waistCm = latestWaist))
    }

    suspend fun updateWaist(id: Long, waistCm: Double) {
        waistDao.updateWaist(id, waistCm)
        val existing = profileDao.getProfileOnce() ?: return
        val latestWaist = waistDao.getAllOnce().lastOrNull()?.waistCm
        profileDao.upsertProfile(existing.copy(waistCm = latestWaist))
    }

    suspend fun deleteWaist(id: Long) {
        waistDao.deleteWaistById(id)
        val existing = profileDao.getProfileOnce() ?: return
        val latestWaist = waistDao.getAllOnce().lastOrNull()?.waistCm
        profileDao.upsertProfile(existing.copy(waistCm = latestWaist))
    }

    suspend fun updateDailyLog(dateEpochDay: Long, transform: (DailyLog) -> DailyLog) {
        dailyLogMutex.withLock {
            val current = dailyLogDao.getLogByDay(dateEpochDay)?.toDomain() ?: DailyLog(dateEpochDay = dateEpochDay)
            dailyLogDao.upsertLog(transform(current).toEntity())
        }
    }

    suspend fun snapshotAllForExport(): ExportSnapshot {
        return ExportSnapshot(
            profile = profileDao.getProfileOnce()?.toDomain(),
            meals = mealDao.getAllOnce().map { it.toDomain() },
            weights = weightDao.getAllOnce().map { it.toDomain() },
            waists = waistDao.getAllOnce().map { it.toDomain() },
            dailyLogs = dailyLogDao.getAllOnce().map { it.toDomain() }
        )
    }

    suspend fun addOfflineDraft(draft: OfflineMealDraft): Long {
        return offlineDraftDao.insertDraft(draft.toEntity())
    }

    suspend fun deleteOfflineDraft(id: Long) {
        offlineDraftDao.deleteDraftById(id)
    }

    suspend fun ensureCiqualSeeded(context: Context): Int {
        return CiqualLocalSeedLoader.ensureSeeded(context, database)
    }

    suspend fun findCachedProductByBarcode(barcode: String): OpenFoodFactsProduct? {
        val cleanCode = barcode.filter { it.isDigit() }.take(14)
        if (cleanCode.length < 8) return null
        return foodCatalogDao.findByCode(cleanCode)?.toOpenFoodFactsProduct()
    }

    suspend fun getRecentCachedBarcodeProducts(limit: Int = 6): List<OpenFoodFactsProduct> {
        return foodCatalogDao.getRecentCachedBarcodeProducts(limit).map { it.toOpenFoodFactsProduct() }
    }

    suspend fun getTopLoggedMealFrequencies(limit: Int = 50): Map<String, Int> {
        return mealDao.getTopLoggedMealNames(limit).associate { row ->
            OpenFoodFactsService.normalizeForSearch(row.name) to row.freq
        }
    }

    suspend fun searchLocalFoodCatalog(query: String, limit: Int = 25): List<OpenFoodFactsProduct> {
        val norm = OpenFoodFactsService.normalizeForSearch(query)
        if (norm.length < 2) return emptyList()
        val digitsOnly = query.trim().filter { it.isDigit() }
        if (digitsOnly.length in 8..14 && digitsOnly == query.trim()) {
            val byCode = foodCatalogDao.findByCode(digitsOnly)?.toOpenFoodFactsProduct()
            return if (byCode != null) listOf(byCode) else emptyList()
        }

        val candidateLimit = (limit * 2).coerceAtLeast(40)
        val directMatches = foodCatalogDao.searchLocal(norm, candidateLimit)
        val tokens = norm.split(" ").filter { it.length >= 2 }
        val candidates = if (directMatches.isNotEmpty() || tokens.size <= 1) {
            directMatches
        } else {
            // Multi-word fallback (e.g., "poulet cuit" matching "Blanc de poulet, cuit sans peau")
            foodCatalogDao.searchLocal(tokens.first(), candidateLimit * 2).filter { entity ->
                val haystack = "${entity.normalizedName} ${entity.normalizedBrand}"
                tokens.all { token -> haystack.contains(token) }
            }
        }
        val frequentMeals = getTopLoggedMealFrequencies(limit = 50)
        return OpenFoodFactsService.rankAndFilterProducts(
            products = candidates.map { it.toOpenFoodFactsProduct() },
            query = query,
            frequentNormalizedNames = frequentMeals
        ).take(limit)
    }

    suspend fun cacheOpenFoodFactsProducts(products: List<OpenFoodFactsProduct>) {
        val valid = products
            .filter { !it.isLocalCiqual && !it.isUserLocal && it.code.isNotBlank() && !it.code.startsWith("item_") }
        if (valid.isEmpty()) return
        val now = System.currentTimeMillis()
        foodCatalogDao.upsertAll(valid.map { it.toCachedEntity(cachedAtMs = now) })
        foodCatalogDao.pruneOldOpenFoodFactsCache(maxKeep = 300)
    }

    suspend fun saveLocalBarcodeProduct(product: OpenFoodFactsProduct): OpenFoodFactsProduct {
        val cleanCode = product.code.filter { it.isDigit() }.take(14)
        val normalizedProduct = product.copy(
            code = cleanCode,
            isLocalCiqual = false,
            isFromLocalCache = true,
            isUserLocal = true
        )
        foodCatalogDao.upsertAll(listOf(normalizedProduct.toCachedEntity(cachedAtMs = System.currentTimeMillis())))
        return normalizedProduct
    }

    suspend fun getProfileOnce(): UserProfile? = profileDao.getProfileOnce()?.toDomain()

    /**
     * Computes 7-day rolling averages directly in Room SQL (weight, steps, sleep)
     * plus the 7-day vs previous-7-day weight delta to smooth out daily fluctuations.
     */
    suspend fun getSevenDayRollingSummary(referenceEpochDay: Long): RollingSevenDaySummary {
        val currentStart = referenceEpochDay - 6L
        val prevStart = referenceEpochDay - 13L
        val prevEnd = referenceEpochDay - 7L

        val logAvgs = dailyLogDao.getRollingAveragesBetween(currentStart, referenceEpochDay)
        val currentWeightAvg = weightDao.getAverageWeightBetween(currentStart, referenceEpochDay)
        val previousWeightAvg = weightDao.getAverageWeightBetween(prevStart, prevEnd)

        val roundedWeight = currentWeightAvg?.let { kotlin.math.round(it * 10.0) / 10.0 }
        val roundedPrevWeight = previousWeightAvg?.let { kotlin.math.round(it * 10.0) / 10.0 }
        val deltaWeight = if (roundedWeight != null && roundedPrevWeight != null) {
            kotlin.math.round((roundedWeight - roundedPrevWeight) * 10.0) / 10.0
        } else null

        val roundedSleep = logAvgs.avgSleepHours?.let { kotlin.math.round(it * 10.0) / 10.0 }
        val roundedSteps = logAvgs.avgSteps?.let { kotlin.math.round(it).toInt() }

        return RollingSevenDaySummary(
            avgSteps7d = roundedSteps,
            avgSleepHours7d = roundedSleep,
            avgWeightKg7d = roundedWeight,
            weightTrend7dKg = deltaWeight,
            stepsDaysCount = logAvgs.stepsDaysCount,
            sleepDaysCount = logAvgs.sleepDaysCount
        )
    }

    /**
     * Imports a parsed local JSON backup into Room inside a single atomic transaction.
     * - When `replaceExisting` is true, clears personal user tables first while keeping
     *   the bundled Ciqual / ANSES food catalog intact.
     * - When `replaceExisting` is false (Merge), preserves the active local profile
     *   (including `neutralWellnessMode` and `hasEatingDisorderHistory`) if one already exists.
     */
    suspend fun importBackup(payload: ImportedBackupPayload, replaceExisting: Boolean): Int =
        database.withTransaction {
            if (replaceExisting) {
                mealDao.clearAll()
                weightDao.clearAll()
                waistDao.clearAll()
                dailyLogDao.clearAll()
                offlineDraftDao.clearAll()
            }
            var importedCount = 0
            val existingProfile = if (replaceExisting) null else profileDao.getProfileOnce()
            payload.profile?.let { profile ->
                if (replaceExisting || existingProfile == null) {
                    profileDao.upsertProfile(profile.toEntity())
                    importedCount++
                }
            }
            val existingMeals = if (replaceExisting) emptyList() else mealDao.getAllOnce()
            for (meal in payload.meals) {
                val duplicate = existingMeals.any {
                    it.dateEpochDay == meal.dateEpochDay &&
                        it.name.equals(meal.name, ignoreCase = true) &&
                        it.caloriesKcal == meal.caloriesKcal &&
                        it.mealType == meal.mealType.name
                }
                if (!duplicate) {
                    mealDao.insertMeal(meal.toEntity())
                    importedCount++
                }
            }
            val existingWeights = if (replaceExisting) emptyList() else weightDao.getAllOnce()
            var weightsInserted = 0
            for (weight in payload.weights) {
                val duplicate = existingWeights.any {
                    it.dateEpochDay == weight.dateEpochDay && kotlin.math.abs(it.weightKg - weight.weightKg) < 0.05
                }
                if (!duplicate) {
                    weightDao.insertWeight(weight.toEntity())
                    importedCount++
                    weightsInserted++
                }
            }
            if (weightsInserted > 0) {
                val activeProfile = profileDao.getProfileOnce()
                val latestWeight = weightDao.getAllOnce().lastOrNull()?.weightKg
                if (activeProfile != null && latestWeight != null && activeProfile.currentWeightKg != latestWeight) {
                    profileDao.upsertProfile(activeProfile.copy(currentWeightKg = latestWeight))
                }
            }
            val existingWaists = if (replaceExisting) emptyList() else waistDao.getAllOnce()
            for (waist in payload.waists) {
                val duplicate = existingWaists.any {
                    it.dateEpochDay == waist.dateEpochDay && kotlin.math.abs(it.waistCm - waist.waistCm) < 0.1
                }
                if (!duplicate) {
                    waistDao.insertWaist(waist.toEntity())
                    importedCount++
                }
            }
            for (log in payload.dailyLogs) {
                if (replaceExisting || dailyLogDao.getLogByDay(log.dateEpochDay) == null) {
                    dailyLogDao.upsertLog(log.toEntity())
                    importedCount++
                }
            }
            importedCount
        }

    suspend fun localFoodCatalogCounts(): Pair<Int, Int> {
        val ciqual = foodCatalogDao.countBySource(FoodCatalogSource.CIQUAL_ANSES)
        val offAndUserCache = foodCatalogDao.countBySource(FoodCatalogSource.OPEN_FOOD_FACTS) +
            foodCatalogDao.countBySource(FoodCatalogSource.USER_LOCAL)
        return ciqual to offAndUserCache
    }

    suspend fun deleteAllLocalData() {
        database.withTransaction {
            mealDao.clearAll()
            weightDao.clearAll()
            waistDao.clearAll()
            dailyLogDao.clearAll()
            offlineDraftDao.clearAll()
            foodCatalogDao.clearNonCiqualCache()
            profileDao.clearAll()
        }
    }
}

data class RollingSevenDaySummary(
    val avgSteps7d: Int? = null,
    val avgSleepHours7d: Double? = null,
    val avgWeightKg7d: Double? = null,
    val weightTrend7dKg: Double? = null,
    val stepsDaysCount: Int = 0,
    val sleepDaysCount: Int = 0
) {
    val hasAnyMetric: Boolean
        get() = avgSteps7d != null || avgSleepHours7d != null || avgWeightKg7d != null
}

data class ExportSnapshot(
    val profile: UserProfile?,
    val meals: List<MealEntry>,
    val weights: List<WeightEntry>,
    val dailyLogs: List<DailyLog>,
    val waists: List<WaistEntry> = emptyList()
)
