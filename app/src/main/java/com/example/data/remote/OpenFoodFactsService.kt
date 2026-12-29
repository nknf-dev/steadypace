package com.example.data.remote

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.AppLanguage
import com.example.domain.FoodReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.text.Normalizer
import kotlin.math.roundToInt

data class OpenFoodFactsProduct(
    val code: String,
    val name: String,
    val brand: String,
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
    val fiberPer100g: Double,
    val servingGrams: Double,
    val servingLabel: String,
    val novaGroup: Int?,
    val nutriScore: String?,
    val imageSmallUrl: String? = null,
    val isLocalCiqual: Boolean = false,
    val isFromLocalCache: Boolean = false,
    val isUserLocal: Boolean = false
) {
    fun toFoodReference(): FoodReference = FoodReference(
        id = when {
            isLocalCiqual -> code
            isUserLocal -> "local_$code"
            else -> "off_$code"
        },
        name = if (brand.isNotBlank() && !isLocalCiqual && !isUserLocal) "$name ($brand)" else name,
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
        defaultPortionGrams = servingGrams,
        defaultMeasureLabel = servingLabel,
        isUltraProcessed = novaGroup == 4
    )
}

enum class BarcodeFormat {
    EAN_8,
    UPC_A,
    EAN_13,
    GTIN_14
}

sealed interface BarcodeValidationResult {
    val normalizedDigits: String

    data class Valid(
        override val normalizedDigits: String,
        val format: BarcodeFormat
    ) : BarcodeValidationResult

    data class InvalidLength(
        override val normalizedDigits: String
    ) : BarcodeValidationResult

    data class InvalidChecksum(
        override val normalizedDigits: String,
        val expectedCheckDigit: Int,
        val actualCheckDigit: Int
    ) : BarcodeValidationResult
}

/**
 * Pure GS1 GTIN validator enforcing exact length (EAN-8, UPC-A 12, EAN-13, GTIN-14)
 * and modulo-10 check digit before any Open Food Facts v2 HTTP call is made.
 */
object BarcodeValidator {
    fun sanitize(raw: String): String = raw.filter { it.isDigit() }.take(14)

    fun validate(raw: String): BarcodeValidationResult {
        val trimmed = raw.trim()
        // Reject arbitrary words/mixed strings containing letters
        if (trimmed.any { !it.isDigit() && it != ' ' && it != '-' }) {
            return BarcodeValidationResult.InvalidLength(sanitize(trimmed))
        }
        val digits = sanitize(trimmed)
        val format = when (digits.length) {
            8 -> BarcodeFormat.EAN_8
            12 -> BarcodeFormat.UPC_A
            13 -> BarcodeFormat.EAN_13
            14 -> BarcodeFormat.GTIN_14
            else -> return BarcodeValidationResult.InvalidLength(digits)
        }
        val expected = computeGs1CheckDigit(digits.dropLast(1))
        val actual = digits.last().digitToInt()
        return if (expected == actual) {
            BarcodeValidationResult.Valid(digits, format)
        } else {
            BarcodeValidationResult.InvalidChecksum(digits, expected, actual)
        }
    }

    fun isValid(raw: String): Boolean = validate(raw) is BarcodeValidationResult.Valid

    fun computeGs1CheckDigit(payloadDigits: String): Int {
        var sum = 0
        var weight = 3
        for (i in payloadDigits.length - 1 downTo 0) {
            sum += payloadDigits[i].digitToInt() * weight
            weight = if (weight == 3) 1 else 3
        }
        return (10 - (sum % 10)) % 10
    }
}

class OpenFoodFactsNetworkException(
    message: String,
    val isOfflineOrTimeout: Boolean,
    cause: Throwable? = null
) : IOException(message, cause)

/**
 * Online-only client for Open Food Facts:
 * - Free-text search uses https://fr.openfoodfacts.org/cgi/search.pl (more relevant French full-text index).
 * - Barcode lookup uses https://world.openfoodfacts.org/api/v2/product/{barcode}.json.
 * - Includes in-memory LRU cache, accent/case-insensitive relevance ranking, strict kcal filtering,
 *   custom User-Agent, and coroutine-cancellation-aware execution.
 */
object OpenFoodFactsService {
    private const val FR_CGI_SEARCH = "https://fr.openfoodfacts.org/cgi/search.pl"
    private const val WORLD_API_V2_PRODUCT = "https://world.openfoodfacts.org/api/v2/product"
    internal const val USER_AGENT = "SteadyPaceCoach/1.0 (Android; contact@steadypace.app)"
    private const val FIELDS = "code,product_name,product_name_en,product_name_fr,product_name_es,brands,nutriscore_grade,nutriments,image_small_url,serving_size,serving_quantity,nova_group"
    private const val CONNECT_TIMEOUT_MS = 9_000
    private const val READ_TIMEOUT_MS = 11_000
    internal const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024 // 2 MB hard safety cap
    private const val CACHE_MAX_ENTRIES = 60
    private const val SESSION_CACHE_MAX_ENTRIES = 40
    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private const val SESSION_CACHE_TTL_MS = 30 * 60 * 1000L
    private const val SESSION_PREFS_NAME = "steadypace_off_session_cache"
    private val BARCODE_REGEX = Regex("^\\d{8,14}$")
    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")

    private data class CacheEntry(
        val items: List<OpenFoodFactsProduct>,
        val timestampMs: Long
    )

    @Volatile
    private var sessionPrefs: SharedPreferences? = null

    private val queryCache = object : LinkedHashMap<String, CacheEntry>(CACHE_MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean {
            return size > CACHE_MAX_ENTRIES
        }
    }

    fun initSessionCache(context: Context) {
        sessionPrefs = context.applicationContext.getSharedPreferences(SESSION_PREFS_NAME, Context.MODE_PRIVATE)
    }

    internal fun clearCache() {
        synchronized(queryCache) { queryCache.clear() }
        sessionPrefs?.edit()?.clear()?.apply()
    }

    internal fun readFromSessionCache(cacheKey: String, nowMs: Long = System.currentTimeMillis()): List<OpenFoodFactsProduct>? {
        val prefs = sessionPrefs ?: return null
        val raw = prefs.getString(cacheKey, null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val savedAt = root.optLong("ts", 0L)
            if (nowMs - savedAt > SESSION_CACHE_TTL_MS) {
                prefs.edit().remove(cacheKey).apply()
                return null
            }
            val arr = root.optJSONArray("items") ?: return null
            if (arr.length() == 0) {
                prefs.edit().remove(cacheKey).apply()
                return null
            }
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        OpenFoodFactsProduct(
                            code = obj.optString("code"),
                            name = obj.optString("name"),
                            brand = obj.optString("brand"),
                            kcalPer100g = obj.optDouble("kcal", 0.0),
                            proteinPer100g = obj.optDouble("prot", 0.0),
                            carbsPer100g = obj.optDouble("carbs", 0.0),
                            fatPer100g = obj.optDouble("fat", 0.0),
                            fiberPer100g = obj.optDouble("fiber", 0.0),
                            servingGrams = obj.optDouble("servG", 100.0),
                            servingLabel = obj.optString("servLbl", "100 g"),
                            novaGroup = obj.optInt("nova", -1).takeIf { it in 1..4 },
                            nutriScore = obj.optString("nutri").takeIf { it.isNotBlank() },
                            imageSmallUrl = obj.optString("img").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    internal fun writeToSessionCache(cacheKey: String, items: List<OpenFoodFactsProduct>, nowMs: Long = System.currentTimeMillis()) {
        if (items.isEmpty()) return
        val prefs = sessionPrefs ?: return
        runCatching {
            val arr = JSONArray()
            for (p in items) {
                arr.put(
                    JSONObject().apply {
                        put("code", p.code)
                        put("name", p.name)
                        put("brand", p.brand)
                        put("kcal", p.kcalPer100g)
                        put("prot", p.proteinPer100g)
                        put("carbs", p.carbsPer100g)
                        put("fat", p.fatPer100g)
                        put("fiber", p.fiberPer100g)
                        put("servG", p.servingGrams)
                        put("servLbl", p.servingLabel)
                        p.novaGroup?.let { put("nova", it) }
                        p.nutriScore?.let { put("nutri", it) }
                        p.imageSmallUrl?.let { put("img", it) }
                    }
                )
            }
            val payload = JSONObject().apply {
                put("ts", nowMs)
                put("items", arr)
            }.toString()
            val editor = prefs.edit()
            val existingKeys = prefs.all.keys
            if (existingKeys.size >= SESSION_CACHE_MAX_ENTRIES && cacheKey !in existingKeys) {
                // Evict oldest entry when capped
                val oldestKey = existingKeys.minByOrNull { key ->
                    runCatching { JSONObject(prefs.getString(key, "") ?: "").optLong("ts", 0L) }.getOrDefault(0L)
                }
                if (oldestKey != null) editor.remove(oldestKey)
            }
            editor.putString(cacheKey, payload).apply()
        }
    }

    internal fun normalizeForSearch(input: String): String {
        val ligaturesExpanded = input.trim().lowercase()
            .replace("œ", "oe")
            .replace("æ", "ae")
        val decomposed = Normalizer.normalize(ligaturesExpanded, Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(decomposed, "").replace(Regex("\\s+"), " ")
    }

    internal fun buildFreeTextSearchUrl(query: String, pageSize: Int = 20): String {
        val encoded = URLEncoder.encode(query.trim().take(80), "UTF-8")
        val safePageSize = pageSize.coerceIn(5, 25)
        return "$FR_CGI_SEARCH?search_terms=$encoded&search_simple=1&action=process&json=1&page_size=$safePageSize&fields=$FIELDS"
    }

    internal fun buildBarcodeProductUrl(barcode: String): String {
        val cleanCode = barcode.filter { it.isDigit() }.take(14)
        return "$WORLD_API_V2_PRODUCT/$cleanCode.json?fields=$FIELDS"
    }

    suspend fun searchProducts(
        query: String,
        pageSize: Int = 20,
        lang: AppLanguage = AppLanguage.EN
    ): List<OpenFoodFactsProduct> =
        withContext(Dispatchers.IO) {
            val cleaned = query.trim().take(80)
            if (cleaned.length < 2) return@withContext emptyList()

            val cacheKey = "${lang.name}|${normalizeForSearch(cleaned)}|$pageSize"
            val now = System.currentTimeMillis()
            synchronized(queryCache) {
                val cached = queryCache[cacheKey]
                if (cached != null && now - cached.timestampMs <= CACHE_TTL_MS && cached.items.isNotEmpty()) {
                    return@withContext cached.items
                }
            }
            readFromSessionCache(cacheKey, now)?.let { sessionCached ->
                synchronized(queryCache) {
                    queryCache[cacheKey] = CacheEntry(sessionCached, now)
                }
                return@withContext sessionCached
            }

            currentCoroutineContext().ensureActive()

            val results = if (BARCODE_REGEX.matches(cleaned)) {
                fetchByBarcode(cleaned, lang)
            } else {
                val url = buildFreeTextSearchUrl(cleaned, pageSize)
                try {
                    val body = executeGetRequest(url, lang)
                    currentCoroutineContext().ensureActive()
                    rankAndFilterProducts(parseSearchJson(body, lang), cleaned)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    currentCoroutineContext().ensureActive()
                    throw mapUserFriendlyException(e, lang)
                }
            }

            if (results.isNotEmpty()) {
                val savedAt = System.currentTimeMillis()
                synchronized(queryCache) {
                    queryCache[cacheKey] = CacheEntry(results, savedAt)
                }
                writeToSessionCache(cacheKey, results, savedAt)
            }
            results
        }

    suspend fun fetchByBarcode(
        barcode: String,
        lang: AppLanguage = AppLanguage.EN
    ): List<OpenFoodFactsProduct> =
        withContext(Dispatchers.IO) {
            val validation = BarcodeValidator.validate(barcode)
            if (validation !is BarcodeValidationResult.Valid) return@withContext emptyList()
            val cleanCode = validation.normalizedDigits
            val url = buildBarcodeProductUrl(cleanCode)
            try {
                val body = executeGetRequest(url, lang)
                currentCoroutineContext().ensureActive()
                parseSingleProductJson(body, lang)?.let { listOf(it) } ?: emptyList()
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpStatusException) {
                if (e.statusCode == 404) return@withContext emptyList()
                throw mapUserFriendlyException(e, lang)
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                throw mapUserFriendlyException(e, lang)
            }
        }

    /**
     * Executes an HTTP GET request with AbortController-like cancellation semantics:
     * cancelling the calling coroutine immediately disconnects the active socket.
     */
    private suspend fun executeGetRequest(urlString: String, lang: AppLanguage): String {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
            setRequestProperty(
                "Accept-Language",
                when (lang) {
                    AppLanguage.EN -> "en-US,en;q=0.9,fr;q=0.7"
                    AppLanguage.FR -> "fr-FR,fr;q=0.9"
                    AppLanguage.ES -> "es-ES,es;q=0.9,en;q=0.7"
                }
            )
        }

        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                runCatching { connection.disconnect() }
            }
        }

        return try {
            currentCoroutineContext().ensureActive()
            val statusCode = connection.responseCode
            currentCoroutineContext().ensureActive()
            if (statusCode !in 200..299) {
                throw HttpStatusException(statusCode)
            }
            connection.inputStream.use { stream ->
                readStreamBounded(stream, MAX_RESPONSE_BYTES)
            }
        } finally {
            cancelHandle?.dispose()
            runCatching { connection.disconnect() }
        }
    }

    internal fun readStreamBounded(stream: InputStream, maxBytes: Int = MAX_RESPONSE_BYTES): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IOException("Open Food Facts response exceeded 2 MB limit.")
            }
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun mapUserFriendlyException(e: Exception, lang: AppLanguage): OpenFoodFactsNetworkException {
        return when (e) {
            is UnknownHostException -> OpenFoodFactsNetworkException(
                message = when (lang) {
                    AppLanguage.EN -> "No internet connection detected."
                    AppLanguage.FR -> "Aucune connexion internet détectée."
                    AppLanguage.ES -> "No se detectó conexión a internet."
                },
                isOfflineOrTimeout = true,
                cause = e
            )
            is SocketTimeoutException -> OpenFoodFactsNetworkException(
                message = when (lang) {
                    AppLanguage.EN -> "Open Food Facts took too long to respond."
                    AppLanguage.FR -> "Open Food Facts met trop de temps à répondre."
                    AppLanguage.ES -> "Open Food Facts tardó demasiado en responder."
                },
                isOfflineOrTimeout = true,
                cause = e
            )
            is HttpStatusException -> when (e.statusCode) {
                503, 502, 504 -> OpenFoodFactsNetworkException(
                    message = when (lang) {
                        AppLanguage.EN -> "Open Food Facts is temporarily unavailable (HTTP ${e.statusCode})."
                        AppLanguage.FR -> "Open Food Facts est momentanément indisponible (HTTP ${e.statusCode})."
                        AppLanguage.ES -> "Open Food Facts no está disponible temporalmente (HTTP ${e.statusCode})."
                    },
                    isOfflineOrTimeout = true,
                    cause = e
                )
                429 -> OpenFoodFactsNetworkException(
                    message = when (lang) {
                        AppLanguage.EN -> "Too many rapid requests to Open Food Facts. Please wait a moment."
                        AppLanguage.FR -> "Trop de requêtes rapides vers Open Food Facts. Patientez un instant."
                        AppLanguage.ES -> "Demasiadas solicitudes rápidas a Open Food Facts. Espera un momento."
                    },
                    isOfflineOrTimeout = false,
                    cause = e
                )
                else -> OpenFoodFactsNetworkException(
                    message = when (lang) {
                        AppLanguage.EN -> "Open Food Facts error (HTTP ${e.statusCode})."
                        AppLanguage.FR -> "Erreur Open Food Facts (HTTP ${e.statusCode})."
                        AppLanguage.ES -> "Error de Open Food Facts (HTTP ${e.statusCode})."
                    },
                    isOfflineOrTimeout = false,
                    cause = e
                )
            }
            is IOException -> OpenFoodFactsNetworkException(
                message = e.localizedMessage ?: when (lang) {
                    AppLanguage.EN -> "Open Food Facts network error."
                    AppLanguage.FR -> "Erreur réseau Open Food Facts."
                    AppLanguage.ES -> "Error de red de Open Food Facts."
                },
                isOfflineOrTimeout = true,
                cause = e
            )
            else -> OpenFoodFactsNetworkException(
                message = e.localizedMessage ?: when (lang) {
                    AppLanguage.EN -> "Open Food Facts network error."
                    AppLanguage.FR -> "Erreur réseau Open Food Facts."
                    AppLanguage.ES -> "Error de red de Open Food Facts."
                },
                isOfflineOrTimeout = false,
                cause = e
            )
        }
    }

    /**
     * Sorts products by accent/case/ligature-insensitive relevance to [query], boosting
     * frequently logged meals and shorter, cleaner food names over long compound descriptions:
     * 0 = exact product_name match
     * 1 = product_name startsWith query
     * 2 = product_name contains full query
     * 3 = all query tokens match product_name
     * 4 = product_name matches at least one token AND name+brand cover all tokens
     * 5 = product_name matches at least one query token
     * 6 = penalized brand-only match (query/tokens appear only in brands, not in product_name)
     * 7 = remaining fallback matches
     */
    internal fun rankAndFilterProducts(
        products: List<OpenFoodFactsProduct>,
        query: String,
        frequentNormalizedNames: Map<String, Int> = emptyMap()
    ): List<OpenFoodFactsProduct> {
        val normQuery = normalizeForSearch(query)
        if (normQuery.isBlank()) return products
        val tokens = normQuery.split(" ").filter { it.length >= 2 }

        fun mealFrequencyFor(normName: String): Int {
            if (frequentNormalizedNames.isEmpty()) return 0
            frequentNormalizedNames[normName]?.let { return it }
            return frequentNormalizedNames.entries
                .firstOrNull { (logged, _) ->
                    logged.length >= 3 && (logged == normName || logged.startsWith(normName) || normName.startsWith(logged))
                }?.value ?: 0
        }

        return products.sortedWith(
            compareBy<OpenFoodFactsProduct> { product ->
                val normName = normalizeForSearch(product.name)
                val normBrand = normalizeForSearch(product.brand)
                val combined = "$normName $normBrand"
                val nameHasAnyToken = tokens.isNotEmpty() && tokens.any { normName.contains(it) }
                val brandOnlyMatch = !normName.contains(normQuery) && !nameHasAnyToken &&
                    (normBrand.contains(normQuery) || (tokens.isNotEmpty() && tokens.any { normBrand.contains(it) }))

                when {
                    normName == normQuery -> 0
                    normName.startsWith(normQuery) -> 1
                    normName.contains(normQuery) -> 2
                    tokens.isNotEmpty() && tokens.all { normName.contains(it) } -> 3
                    nameHasAnyToken && tokens.all { combined.contains(it) } -> 4
                    nameHasAnyToken -> 5
                    brandOnlyMatch -> 6
                    else -> 7
                }
            }
                .thenByDescending { mealFrequencyFor(normalizeForSearch(it.name)) }
                .thenBy { normalizeForSearch(it.name).length }
                .thenBy { if (it.isUserLocal || it.isFromLocalCache) 0 else 1 }
        )
    }

    internal fun parseSingleProductJson(
        rawJson: String,
        lang: AppLanguage = AppLanguage.EN
    ): OpenFoodFactsProduct? {
        if (rawJson.isBlank()) return null
        val root = JSONObject(rawJson)
        if (root.optInt("status", 0) != 1) return null
        val item = root.optJSONObject("product") ?: return null
        return parseProductObject(item, fallbackIndex = 0, lang = lang)
    }

    internal fun parseSearchJson(
        rawJson: String,
        lang: AppLanguage = AppLanguage.EN
    ): List<OpenFoodFactsProduct> {
        if (rawJson.isBlank()) return emptyList()
        val root = JSONObject(rawJson)
        val productsArray = root.optJSONArray("products") ?: return emptyList()

        val parsed = mutableListOf<OpenFoodFactsProduct>()
        val seenKeys = HashSet<String>()

        for (i in 0 until productsArray.length()) {
            val item = productsArray.optJSONObject(i) ?: continue
            val product = parseProductObject(item, fallbackIndex = i, lang = lang) ?: continue
            val dedupeKey = "${normalizeForSearch(product.name)}|${normalizeForSearch(product.brand)}"
            if (seenKeys.add(dedupeKey)) {
                parsed.add(product)
            }
        }
        return parsed
    }

    private fun parseProductObject(
        item: JSONObject,
        fallbackIndex: Int,
        lang: AppLanguage = AppLanguage.EN
    ): OpenFoodFactsProduct? {
        val rawName = when (lang) {
            AppLanguage.EN -> item.optString("product_name_en")
                .ifBlank { item.optString("product_name") }
                .ifBlank { item.optString("product_name_fr") }
                .ifBlank { item.optString("product_name_es") }
            AppLanguage.FR -> item.optString("product_name_fr")
                .ifBlank { item.optString("product_name") }
                .ifBlank { item.optString("product_name_en") }
                .ifBlank { item.optString("product_name_es") }
            AppLanguage.ES -> item.optString("product_name_es")
                .ifBlank { item.optString("product_name") }
                .ifBlank { item.optString("product_name_en") }
                .ifBlank { item.optString("product_name_fr") }
        }.trim()
        if (rawName.isBlank()) return null

        val nutriments = item.optJSONObject("nutriments") ?: return null
        // Strict rule: discard products without energy-kcal_100g
        val kcal = extractStrictKcalPer100g(nutriments) ?: return null
        val protein = readSafeDouble(nutriments, "proteins_100g").coerceIn(0.0, 100.0)
        val carbs = readSafeDouble(nutriments, "carbohydrates_100g").coerceIn(0.0, 100.0)
        val fat = readSafeDouble(nutriments, "fat_100g").coerceIn(0.0, 100.0)
        val fiber = readSafeDouble(nutriments, "fiber_100g").coerceIn(0.0, 100.0)

        val brand = item.optString("brands").split(",").firstOrNull().orEmpty().trim().take(40)
        val servingQty = item.optDouble("serving_quantity", Double.NaN)
        val safeServing = if (!servingQty.isNaN() && servingQty in 5.0..1000.0) servingQty else 100.0
        val servingSizeText = item.optString("serving_size").trim().take(40)
        val servingLabel = servingSizeText.ifBlank { "${safeServing.roundToInt()} g" }

        val nova = item.optInt("nova_group", -1).takeIf { it in 1..4 }
        val nutriScore = item.optString("nutriscore_grade")
            .trim()
            .lowercase()
            .takeIf { it in listOf("a", "b", "c", "d", "e") }
            ?.uppercase()

        val imageUrl = item.optString("image_small_url").trim().takeIf { it.startsWith("https://") }
        val code = item.optString("code").ifBlank { "item_$fallbackIndex" }.take(32)
        return OpenFoodFactsProduct(
            code = code,
            name = rawName.take(90),
            brand = brand,
            kcalPer100g = round1(kcal.coerceIn(0.0, 950.0)),
            proteinPer100g = round1(protein),
            carbsPer100g = round1(carbs),
            fatPer100g = round1(fat),
            fiberPer100g = round1(fiber),
            servingGrams = safeServing,
            servingLabel = servingLabel,
            novaGroup = nova,
            nutriScore = nutriScore,
            imageSmallUrl = imageUrl
        )
    }

    private fun extractStrictKcalPer100g(nutriments: JSONObject): Double? {
        val kcalDirect = nutriments.optDouble("energy-kcal_100g", Double.NaN)
        if (!kcalDirect.isNaN() && kcalDirect >= 0.0) return kcalDirect
        return null
    }

    private fun readSafeDouble(obj: JSONObject, key: String): Double {
        val v = obj.optDouble(key, Double.NaN)
        return if (v.isNaN() || v < 0.0) 0.0 else v
    }

    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0

    private class HttpStatusException(val statusCode: Int) : IOException("HTTP $statusCode")
}
