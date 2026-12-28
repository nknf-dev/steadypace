package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.room.withTransaction
import com.example.data.remote.OpenFoodFactsService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.security.MessageDigest

private const val TAG = "CiqualLocalSeedLoader"
const val CIQUAL_ASSET_FILE = "ciqual_anses_fr.json"
private const val SEED_PREFS_NAME = "steadypace_ciqual_catalog_meta"
private const val KEY_CIQUAL_ASSET_SHA256 = "ciqual_asset_sha256"
private const val SEED_BATCH_SIZE = 250

data class CiqualSeedResult(
    val totalCiqualCount: Int,
    val wasSkippedUpToDate: Boolean,
    val catalogSha256: String
)

/**
 * Transactional, hash-versioned importer for the bundled French Ciqual / ANSES whole-food JSON
 * asset into Room (`food_catalog_cache`).
 *
 * - Runs strictly on [Dispatchers.IO] inside a Room transaction in chunked batches (250 rows/batch)
 *   so scaling to thousands of foods never blocks the UI thread or leaves partial state.
 * - Tracks the SHA-256 digest of `assets/ciqual_anses_fr.json` in [SharedPreferences]: re-seeds
 *   only when the asset changes or when the Ciqual rows are absent.
 * - Never overwrites or removes cached Open Food Facts or user-created local barcode products.
 */
object CiqualLocalSeedLoader {

    private val seedMutex = Mutex()

    suspend fun ensureSeeded(context: Context, database: AppDatabase): Int {
        return ensureSeededWithResult(context, database).totalCiqualCount
    }

    suspend fun ensureSeededWithResult(context: Context, database: AppDatabase): CiqualSeedResult {
        return seedMutex.withLock {
            withContext(Dispatchers.IO) {
                val rawJson = runCatching {
                    context.assets.open(CIQUAL_ASSET_FILE).bufferedReader(Charsets.UTF_8).use { it.readText() }
                }.onFailure { err ->
                    Log.e(TAG, "Unable to open $CIQUAL_ASSET_FILE from assets", err)
                }.getOrNull() ?: return@withContext CiqualSeedResult(0, wasSkippedUpToDate = true, catalogSha256 = "")

                val prefs = context.applicationContext.getSharedPreferences(SEED_PREFS_NAME, Context.MODE_PRIVATE)
                seedFromRawJsonLocked(database = database, rawJson = rawJson, prefs = prefs)
            }
        }
    }

    internal suspend fun seedFromRawJson(
        database: AppDatabase,
        rawJson: String,
        prefs: SharedPreferences
    ): CiqualSeedResult = seedMutex.withLock {
        withContext(Dispatchers.IO) {
            seedFromRawJsonLocked(database, rawJson, prefs)
        }
    }

    private suspend fun seedFromRawJsonLocked(
        database: AppDatabase,
        rawJson: String,
        prefs: SharedPreferences
    ): CiqualSeedResult {
        val dao = database.foodCatalogDao()
        val currentHash = computeSha256Hex(rawJson)
        val storedHash = prefs.getString(KEY_CIQUAL_ASSET_SHA256, null)
        val existingCount = dao.countBySource(FoodCatalogSource.CIQUAL_ANSES)

        if (existingCount > 0 && storedHash == currentHash) {
            return CiqualSeedResult(
                totalCiqualCount = existingCount,
                wasSkippedUpToDate = true,
                catalogSha256 = currentHash
            )
        }

        val entities = parseCiqualAssetsJson(rawJson)
        if (entities.isEmpty()) {
            return CiqualSeedResult(
                totalCiqualCount = existingCount,
                wasSkippedUpToDate = true,
                catalogSha256 = currentHash
            )
        }

        val incomingCodes = entities.mapTo(HashSet(entities.size)) { it.code }

        database.withTransaction {
            val existingCiqualCodes = dao.getCodesBySource(FoodCatalogSource.CIQUAL_ANSES)
            val obsoleteCodes = existingCiqualCodes.filter { it !in incomingCodes }
            if (obsoleteCodes.isNotEmpty()) {
                obsoleteCodes.chunked(SEED_BATCH_SIZE).forEach { batch ->
                    dao.deleteByCodes(batch)
                }
            }
            entities.chunked(SEED_BATCH_SIZE).forEach { batch ->
                dao.upsertAll(batch)
            }
        }

        prefs.edit().putString(KEY_CIQUAL_ASSET_SHA256, currentHash).apply()
        Log.i(TAG, "Seeded/updated ${entities.size} Ciqual / ANSES foods in Room transaction (sha256=${currentHash.take(12)}).")
        return CiqualSeedResult(
            totalCiqualCount = entities.size,
            wasSkippedUpToDate = false,
            catalogSha256 = currentHash
        )
    }

    internal fun computeSha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            for (byte in digest) {
                val unsigned = byte.toInt() and 0xFF
                append(HEX_CHARS[unsigned ushr 4])
                append(HEX_CHARS[unsigned and 0x0F])
            }
        }
    }

    private const val HEX_CHARS = "0123456789abcdef"

    internal fun parseCiqualAssetsJson(
        rawJson: String,
        seededAtMs: Long = System.currentTimeMillis()
    ): List<CachedFoodProductEntity> {
        if (rawJson.isBlank()) return emptyList()
        val array = JSONArray(rawJson)
        val result = ArrayList<CachedFoodProductEntity>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val code = obj.optString("code").trim()
            val name = obj.optString("name").trim()
            if (code.isBlank() || name.isBlank()) continue
            val kcal = obj.optDouble("kcal", Double.NaN)
            if (kcal.isNaN() || kcal < 0.0) continue

            val category = obj.optString("category", "Ciqual · ANSES").trim()
            val servingGrams = obj.optDouble("servingGrams", 100.0).coerceIn(5.0, 1000.0)
            val servingLabel = obj.optString("servingLabel").trim().ifBlank { "${servingGrams.toInt()} g" }

            result.add(
                CachedFoodProductEntity(
                    code = code,
                    source = FoodCatalogSource.CIQUAL_ANSES,
                    name = name,
                    normalizedName = OpenFoodFactsService.normalizeForSearch(name),
                    brand = "Ciqual · ANSES",
                    normalizedBrand = OpenFoodFactsService.normalizeForSearch("Ciqual ANSES $category"),
                    category = category,
                    kcalPer100g = kcal.coerceIn(0.0, 950.0),
                    proteinPer100g = obj.optDouble("protein", 0.0).coerceIn(0.0, 100.0),
                    carbsPer100g = obj.optDouble("carbs", 0.0).coerceIn(0.0, 100.0),
                    fatPer100g = obj.optDouble("fat", 0.0).coerceIn(0.0, 100.0),
                    fiberPer100g = obj.optDouble("fiber", 0.0).coerceIn(0.0, 100.0),
                    servingGrams = servingGrams,
                    servingLabel = servingLabel,
                    novaGroup = 1,
                    nutriScore = null,
                    imageSmallUrl = null,
                    cachedAtMs = seededAtMs
                )
            )
        }
        return result
    }
}
