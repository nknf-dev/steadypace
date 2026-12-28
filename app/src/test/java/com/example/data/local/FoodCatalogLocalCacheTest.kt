package com.example.data.local

import android.content.Context
import android.content.Intent
import androidx.room.Room
import com.example.data.remote.BarcodeFormat
import com.example.data.remote.BarcodeValidationResult
import com.example.data.remote.BarcodeValidator
import com.example.data.remote.OpenFoodFactsProduct
import com.example.data.remote.OpenFoodFactsService
import com.example.domain.MealEntry
import com.example.domain.MealType
import com.example.ui.components.StandardAndroidBarcodeBridge
import com.example.ui.mergeAndRankFoodCatalogResults
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Unit & Robolectric verification for Ciqual/ANSES seed robustness, ranked normalized search,
 * Room local barcode cache, custom local entries, and GS1 EAN-8 / EAN-13 checksum validation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FoodCatalogLocalCacheTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: HealthRepository

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("steadypace_ciqual_catalog_meta", Context.MODE_PRIVATE)
            .edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = HealthRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun ciqualAssetSeed_isIdempotent_andSupportsFrenchAccentsAndLigatures() = runBlocking {
        val context = RuntimeEnvironment.getApplication()

        val first = CiqualLocalSeedLoader.ensureSeededWithResult(context, db)
        val second = CiqualLocalSeedLoader.ensureSeededWithResult(context, db)

        assertTrue("Ciqual seed should load at least 60 whole foods", first.totalCiqualCount >= 60)
        assertFalse("First seed run should write into Room", first.wasSkippedUpToDate)
        assertTrue("Second seed run with same JSON hash must skip rewriting", second.wasSkippedUpToDate)
        assertEquals("Ciqual seed must be idempotent on repeated calls", first.totalCiqualCount, second.totalCiqualCount)

        // Ligature normalization: "oeuf" matches "Œuf de poule, dur ou mollet"
        val eggHits = repository.searchLocalFoodCatalog("oeuf")
        assertTrue("Search for 'oeuf' must match bundled Ciqual egg entry", eggHits.any { it.isLocalCiqual && it.name.contains("Œuf", ignoreCase = true) })

        // Multi-token search: "poulet cuit" matches "Blanc de poulet, cuit sans peau"
        val chickenHits = repository.searchLocalFoodCatalog("poulet cuit")
        assertTrue("Multi-token search must match cooked chicken breast", chickenHits.any { it.isLocalCiqual && it.name.contains("poulet", ignoreCase = true) })

        // Diacritic-insensitive search: "pates" matches "Pâtes..."
        val pastaHits = repository.searchLocalFoodCatalog("pates")
        assertTrue("Accent-insensitive search must match pasta", pastaHits.any { it.isLocalCiqual && it.name.contains("Pâtes", ignoreCase = true) })
    }

    @Test
    fun ciqualSeed_reSeedsTransactionallyWhenJsonChanges_withoutOverwritingCachedProducts() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("test_ciqual_hash_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val v1Json = """
            [
              {"code":"ciqual_1","name":"Pomme crue","category":"Fruits","kcal":52,"protein":0.3,"carbs":11.6,"fat":0.2,"fiber":2.4,"servingGrams":150,"servingLabel":"1 pomme"},
              {"code":"ciqual_obsolete","name":"Ancien aliment","category":"Test","kcal":100,"protein":5,"carbs":10,"fat":2,"fiber":1,"servingGrams":100,"servingLabel":"100 g"}
            ]
        """.trimIndent()
        val v2Json = """
            [
              {"code":"ciqual_1","name":"Pomme crue","category":"Fruits","kcal":54,"protein":0.3,"carbs":12.0,"fat":0.2,"fiber":2.4,"servingGrams":150,"servingLabel":"1 pomme"},
              {"code":"ciqual_2","name":"Cœur de laitue","category":"Légumes","kcal":15,"protein":1.3,"carbs":2.0,"fat":0.2,"fiber":1.2,"servingGrams":80,"servingLabel":"1 bol"}
            ]
        """.trimIndent()

        val res1 = CiqualLocalSeedLoader.seedFromRawJson(db, v1Json, prefs)
        assertFalse(res1.wasSkippedUpToDate)
        assertEquals(2, res1.totalCiqualCount)

        // Add cached Open Food Facts & custom user-local barcode products
        val cachedOff = OpenFoodFactsProduct(
            code = "3017620422003",
            name = "Pâte à tartiner",
            brand = "Ferrero",
            kcalPer100g = 539.0,
            proteinPer100g = 6.3,
            carbsPer100g = 57.5,
            fatPer100g = 30.9,
            fiberPer100g = 0.0,
            servingGrams = 15.0,
            servingLabel = "15 g",
            novaGroup = 4,
            nutriScore = "E"
        )
        repository.cacheOpenFoodFactsProducts(listOf(cachedOff))

        val userLocal = OpenFoodFactsProduct(
            code = "96385074",
            name = "Pain artisanal boulangerie",
            brand = "Quartier",
            kcalPer100g = 265.0,
            proteinPer100g = 8.5,
            carbsPer100g = 51.0,
            fatPer100g = 1.5,
            fiberPer100g = 3.8,
            servingGrams = 60.0,
            servingLabel = "60 g",
            novaGroup = 1,
            nutriScore = null,
            isUserLocal = true
        )
        repository.saveLocalBarcodeProduct(userLocal)

        // Re-running with identical v1 JSON must be a fast no-op
        val res1Repeat = CiqualLocalSeedLoader.seedFromRawJson(db, v1Json, prefs)
        assertTrue(res1Repeat.wasSkippedUpToDate)

        // Updating to v2 JSON must re-seed transactionally, drop obsolete Ciqual code, update ciqual_1, and preserve OFF + userLocal
        val res2 = CiqualLocalSeedLoader.seedFromRawJson(db, v2Json, prefs)
        assertFalse(res2.wasSkippedUpToDate)
        assertEquals(2, res2.totalCiqualCount)

        val updatedApple = db.foodCatalogDao().findByCode("ciqual_1")
        assertNotNull(updatedApple)
        assertEquals(54.0, updatedApple!!.kcalPer100g, 0.01)
        assertNull("Obsolete Ciqual code should be pruned on catalog version change", db.foodCatalogDao().findByCode("ciqual_obsolete"))
        assertNotNull("New Ciqual entry must be present", db.foodCatalogDao().findByCode("ciqual_2"))

        // Cached OFF & user-local entries must NOT be overwritten or deleted
        val preservedOff = repository.findCachedProductByBarcode("3017620422003")
        assertNotNull("Cached Open Food Facts product must survive Ciqual re-seed", preservedOff)
        val preservedLocal = repository.findCachedProductByBarcode("96385074")
        assertNotNull("User local barcode entry must survive Ciqual re-seed", preservedLocal)
        assertTrue(preservedLocal!!.isUserLocal)

        // Check ligature search on newly seeded Ciqual entry ("coeur" -> "Cœur de laitue")
        val ligatureHits = repository.searchLocalFoodCatalog("coeur")
        assertTrue(ligatureHits.any { it.code == "ciqual_2" })
    }

    @Test
    fun normalizedSearch_prioritizesShortAndFrequentlyConsumedFoods_andExpandsAeLigature() = runBlocking {
        assertEquals("caesar", OpenFoodFactsService.normalizeForSearch("Cæsar"))
        assertEquals("oeuf", OpenFoodFactsService.normalizeForSearch("Œuf"))

        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("test_rank_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val json = """
            [
              {"code":"c1","name":"Yaourt nature entier brassé très long","category":"Laitages","kcal":65,"protein":4,"carbs":5,"fat":3.5,"fiber":0,"servingGrams":125,"servingLabel":"125 g"},
              {"code":"c2","name":"Yaourt grec","category":"Laitages","kcal":95,"protein":9,"carbs":4,"fat":5,"fiber":0,"servingGrams":150,"servingLabel":"150 g"},
              {"code":"c3","name":"Yaourt nature","category":"Laitages","kcal":55,"protein":4.5,"carbs":5,"fat":1.5,"fiber":0,"servingGrams":125,"servingLabel":"125 g"}
            ]
        """.trimIndent()
        CiqualLocalSeedLoader.seedFromRawJson(db, json, prefs)

        // Without meal history, shorter prefix match "Yaourt grec" (11 chars) beats "Yaourt nature" (13 chars) & long name
        val initialHits = repository.searchLocalFoodCatalog("yaourt")
        assertEquals("c2", initialHits.first().code)

        // Log "Yaourt nature" 3 times -> must now rank #1 ahead of unlogged "Yaourt grec"
        repeat(3) { idx ->
            repository.addMeal(
                MealEntry(
                    dateEpochDay = 20_100L + idx,
                    mealType = MealType.SNACK,
                    name = "Yaourt nature",
                    portionGrams = 125.0,
                    householdMeasure = "1 pot",
                    caloriesKcal = 69,
                    proteinG = 5.6,
                    carbsG = 6.2,
                    fatG = 1.9,
                    fiberG = 0.0
                )
            )
        }

        val boostedHits = repository.searchLocalFoodCatalog("yaourt")
        assertEquals("Frequently consumed food should rank first", "c3", boostedHits.first().code)
    }

    @Test
    fun openFoodFactsRoomCache_supportsOfflineBarcodeAndTextSearch_andPreservesCiqualOnReset() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val seededCiqual = repository.ensureCiqualSeeded(context)
        assertTrue(seededCiqual > 0)

        val skyr = OpenFoodFactsProduct(
            code = "3017620422003",
            name = "Skyr nature 0%",
            brand = "Danone",
            kcalPer100g = 62.0,
            proteinPer100g = 10.0,
            carbsPer100g = 3.8,
            fatPer100g = 0.2,
            fiberPer100g = 0.0,
            servingGrams = 150.0,
            servingLabel = "1 pot (150 g)",
            novaGroup = 1,
            nutriScore = "A",
            imageSmallUrl = null
        )
        repository.cacheOpenFoodFactsProducts(listOf(skyr))

        // Offline barcode hit from Room
        val byBarcode = repository.findCachedProductByBarcode("3017620422003")
        assertNotNull("Cached product must be retrievable offline by barcode", byBarcode)
        assertEquals("Skyr nature 0%", byBarcode!!.name)
        assertTrue("Returned Room cache item must be flagged isFromLocalCache", byBarcode.isFromLocalCache)

        // Quick-access recent cache list includes it
        val recent = repository.getRecentCachedBarcodeProducts(limit = 6)
        assertTrue(recent.any { it.code == "3017620422003" })

        // Offline search by text or barcode
        val searchByCode = repository.searchLocalFoodCatalog("3017620422003")
        assertEquals(1, searchByCode.size)
        assertEquals("3017620422003", searchByCode.first().code)

        val searchByName = repository.searchLocalFoodCatalog("skyr danone")
        assertTrue(searchByName.any { it.code == "3017620422003" })

        val (ciqualBefore, offBefore) = repository.localFoodCatalogCounts()
        assertEquals(seededCiqual, ciqualBefore)
        assertEquals(1, offBefore)

        // Resetting user data clears cached Open Food Facts products while preserving bundled Ciqual
        repository.deleteAllLocalData()
        val (ciqualAfter, offAfter) = repository.localFoodCatalogCounts()
        assertEquals("Ciqual reference catalog must stay available after local data reset", seededCiqual, ciqualAfter)
        assertEquals("Cached Open Food Facts products should be cleared on local data reset", 0, offAfter)
        assertNull(repository.findCachedProductByBarcode("3017620422003"))
    }

    @Test
    fun mergeAndRankFoodCatalogResults_deduplicatesByCodeAndPrioritizesCiqualAndFreshRemote() {
        val ciqualBanane = OpenFoodFactsProduct(
            code = "ciqual_13005",
            name = "Banane fraîche",
            brand = "Ciqual · ANSES",
            kcalPer100g = 90.0,
            proteinPer100g = 1.1,
            carbsPer100g = 20.5,
            fatPer100g = 0.2,
            fiberPer100g = 2.6,
            servingGrams = 120.0,
            servingLabel = "1 banane (120 g)",
            novaGroup = 1,
            nutriScore = null,
            imageSmallUrl = null,
            isLocalCiqual = true,
            isFromLocalCache = true
        )
        val cachedOff = OpenFoodFactsProduct(
            code = "3228857000166",
            name = "Compote pomme banane",
            brand = "Andros",
            kcalPer100g = 74.0,
            proteinPer100g = 0.4,
            carbsPer100g = 17.0,
            fatPer100g = 0.2,
            fiberPer100g = 1.6,
            servingGrams = 100.0,
            servingLabel = "1 pot (100 g)",
            novaGroup = 3,
            nutriScore = "A",
            imageSmallUrl = null,
            isFromLocalCache = true
        )
        val freshRemoteOff = cachedOff.copy(kcalPer100g = 75.0, isFromLocalCache = false)

        val merged = mergeAndRankFoodCatalogResults(
            local = listOf(ciqualBanane, cachedOff),
            remote = listOf(freshRemoteOff),
            query = "banane"
        )

        assertEquals("Duplicate barcode should be collapsed into 1 entry", 2, merged.size)
        assertEquals("Ciqual exact match should rank first", "ciqual_13005", merged.first().code)
        val andros = merged.first { it.code == "3228857000166" }
        assertEquals("Fresh remote OFF data should supersede older cached copy", 75.0, andros.kcalPer100g, 0.01)
    }

    @Test
    fun barcodeValidator_validatesEan8Ean13UpcChecksums_andRejectsTypos() {
        // Valid EAN-13 (Nutella)
        val ean13 = BarcodeValidator.validate("3017620422003")
        assertTrue(ean13 is BarcodeValidationResult.Valid)
        assertEquals(BarcodeFormat.EAN_13, (ean13 as BarcodeValidationResult.Valid).format)

        // Valid EAN-8
        val ean8 = BarcodeValidator.validate("96385074")
        assertTrue(ean8 is BarcodeValidationResult.Valid)
        assertEquals(BarcodeFormat.EAN_8, (ean8 as BarcodeValidationResult.Valid).format)

        // Valid UPC-A (12 digits)
        val upc = BarcodeValidator.validate("036000291452")
        assertTrue(upc is BarcodeValidationResult.Valid)
        assertEquals(BarcodeFormat.UPC_A, (upc as BarcodeValidationResult.Valid).format)

        // Typo on EAN-13 check digit (3 -> 4)
        val badEan13 = BarcodeValidator.validate("3017620422004")
        assertTrue(badEan13 is BarcodeValidationResult.InvalidChecksum)
        badEan13 as BarcodeValidationResult.InvalidChecksum
        assertEquals(3, badEan13.expectedCheckDigit)
        assertEquals(4, badEan13.actualCheckDigit)

        // Typo on EAN-8 check digit (4 -> 5)
        val badEan8 = BarcodeValidator.validate("96385075")
        assertTrue(badEan8 is BarcodeValidationResult.InvalidChecksum)

        // Wrong lengths
        assertTrue(BarcodeValidator.validate("12345") is BarcodeValidationResult.InvalidLength)
        assertTrue(BarcodeValidator.validate("123456789") is BarcodeValidationResult.InvalidLength)
        assertFalse(BarcodeValidator.isValid("3017620422004"))
    }

    @Test
    fun standardAndroidBarcodeBridge_extractsValidChecksumEan_andRejectsTyposAndNoise() {
        val validIntent = Intent().putExtra("SCAN_RESULT", "3017620422003")
        assertEquals("3017620422003", StandardAndroidBarcodeBridge.extractBarcode(validIntent))

        val formattedIntent = Intent().putExtra("SCAN_RESULT", "3017 6204-22003")
        assertEquals("3017620422003", StandardAndroidBarcodeBridge.extractBarcode(formattedIntent))

        val badChecksumIntent = Intent().putExtra("SCAN_RESULT", "3017620422004")
        assertNull("Invalid EAN checksum from scanner intent must be rejected", StandardAndroidBarcodeBridge.extractBarcode(badChecksumIntent))

        val shortIntent = Intent().putExtra("SCAN_RESULT", "12345")
        assertNull(StandardAndroidBarcodeBridge.extractBarcode(shortIntent))
        assertNull(StandardAndroidBarcodeBridge.extractBarcode(null))
    }
}
