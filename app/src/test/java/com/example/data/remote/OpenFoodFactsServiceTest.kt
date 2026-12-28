package com.example.data.remote

import androidx.compose.ui.text.font.FontWeight
import com.example.data.ai.CoachDailyContext
import com.example.data.ai.GeminiNutritionService
import com.example.data.health.HealthConnectManager
import com.example.data.health.RawStepRecordSummary
import com.example.domain.ActivityDataSource
import com.example.domain.ActivityLevel
import com.example.domain.ChecklistHabit
import com.example.domain.ChecklistResolutionSource
import com.example.domain.DailyLog
import com.example.domain.DeficitDifficulty
import com.example.domain.ScientificEngine
import com.example.domain.TdeeConfidence
import com.example.domain.UserProfile
import com.example.ui.components.FrenchGlossary
import com.example.ui.components.IfThenTemplates
import com.example.ui.screens.formatCoachMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OpenFoodFactsServiceTest {

    @Test
    fun buildUrls_usesCgiSearchForFreeTextAndApiV2ForBarcodes() {
        val textUrl = OpenFoodFactsService.buildFreeTextSearchUrl("skyr nature", 20)
        assertTrue(textUrl.startsWith("https://fr.openfoodfacts.org/cgi/search.pl?"))
        assertTrue(textUrl.contains("search_simple=1&action=process&json=1"))
        assertTrue(textUrl.contains("image_small_url"))

        val barcodeUrl = OpenFoodFactsService.buildBarcodeProductUrl("3017620422003")
        assertTrue(barcodeUrl.startsWith("https://world.openfoodfacts.org/api/v2/product/3017620422003.json"))
    }

    @Test
    fun parseSearchJson_strictlyRequiresNameAndEnergyKcal100g_andRanksByRelevance() {
        val sampleJson = """
            {
              "products": [
                {
                  "code": "1001",
                  "product_name_fr": "Biscuit au beurre",
                  "brands": "MarqueA",
                  "nutriscore_grade": "d",
                  "nutriments": { "energy-kcal_100g": 460, "proteins_100g": 6.0 }
                },
                {
                  "code": "1002",
                  "product_name_fr": "Pâtes complètes bio",
                  "brands": "Barilla",
                  "nutriscore_grade": "a",
                  "image_small_url": "https://images.openfoodfacts.org/sample.jpg",
                  "nutriments": { "energy-kcal_100g": 350, "proteins_100g": 13.0, "fiber_100g": 7.5 }
                },
                {
                  "code": "1003",
                  "product_name_fr": "Produit sans kcal_100g (kJ only)",
                  "brands": "MarqueB",
                  "nutriments": { "energy-kj_100g": 1200 }
                },
                {
                  "code": "1004",
                  "product_name_fr": "",
                  "nutriments": { "energy-kcal_100g": 100 }
                },
                {
                  "code": "1005",
                  "product_name": "Pates",
                  "brands": "Panzani",
                  "nutriments": { "energy-kcal_100g": 355, "proteins_100g": 12.0 }
                }
              ]
            }
        """.trimIndent()

        val parsed = OpenFoodFactsService.parseSearchJson(sampleJson)
        // Strict filter discards 1003 (no energy-kcal_100g) and 1004 (blank name)
        assertEquals(3, parsed.size)

        val ranked = OpenFoodFactsService.rankAndFilterProducts(parsed, "pates")
        assertEquals("Pates", ranked[0].name) // exact normalized match first
        assertEquals("Pâtes complètes bio", ranked[1].name) // accent-insensitive startsWith second
        assertEquals("https://images.openfoodfacts.org/sample.jpg", ranked[1].imageSmallUrl)
    }

    @Test
    fun rankAndFilterProducts_penalizesBrandOnlyMatchesBelowProductNameMatches() {
        val products = listOf(
            OpenFoodFactsProduct(
                code = "2001",
                name = "Dessert lacté vanille",
                brand = "Yaourt Grec Maison",
                kcalPer100g = 110.0,
                proteinPer100g = 4.0,
                carbsPer100g = 15.0,
                fatPer100g = 3.5,
                fiberPer100g = 0.0,
                servingGrams = 125.0,
                servingLabel = "125 g",
                novaGroup = 3,
                nutriScore = "C"
            ),
            OpenFoodFactsProduct(
                code = "2002",
                name = "Yaourt brassé nature",
                brand = "Yoplait",
                kcalPer100g = 62.0,
                proteinPer100g = 4.5,
                carbsPer100g = 5.0,
                fatPer100g = 2.6,
                fiberPer100g = 0.0,
                servingGrams = 125.0,
                servingLabel = "125 g",
                novaGroup = 1,
                nutriScore = "A"
            ),
            OpenFoodFactsProduct(
                code = "2003",
                name = "Yaourt nature à la grecque 0%",
                brand = "Danone",
                kcalPer100g = 58.0,
                proteinPer100g = 9.0,
                carbsPer100g = 4.0,
                fatPer100g = 0.2,
                fiberPer100g = 0.0,
                servingGrams = 150.0,
                servingLabel = "150 g",
                novaGroup = 1,
                nutriScore = "A"
            ),
            OpenFoodFactsProduct(
                code = "2004",
                name = "Yaourt grec nature",
                brand = "Fage",
                kcalPer100g = 95.0,
                proteinPer100g = 9.0,
                carbsPer100g = 3.5,
                fatPer100g = 5.0,
                fiberPer100g = 0.0,
                servingGrams = 150.0,
                servingLabel = "150 g",
                novaGroup = 1,
                nutriScore = "B"
            )
        )

        val rankedMulti = OpenFoodFactsService.rankAndFilterProducts(products, "yaourt grec")
        assertEquals("2004", rankedMulti[0].code) // prefix match in product_name
        assertEquals("2003", rankedMulti[1].code) // all tokens in product_name
        assertEquals("2002", rankedMulti[2].code) // partial token in product_name
        assertEquals("2001", rankedMulti[3].code) // brand-only match penalized below product-name matches

        val singleWordProducts = listOf(
            products[0].copy(code = "3001", name = "Boisson végétale nature", brand = "Avoine"),
            products[0].copy(code = "3002", name = "Flocons d'avoine complets", brand = "Bjorg")
        )
        val rankedSingle = OpenFoodFactsService.rankAndFilterProducts(singleWordProducts, "avoine")
        assertEquals("3002", rankedSingle[0].code)
        assertEquals("3001", rankedSingle[1].code)
    }

    @Test
    fun parseSingleProductJson_parsesBarcodeV2ResponseAndRejectsNotFound() {
        val foundJson = """
            {
              "status": 1,
              "product": {
                "code": "3017620422003",
                "product_name_fr": "Flocons d'avoine bio",
                "brands": "Bjorg",
                "serving_size": "40 g",
                "serving_quantity": 40,
                "nova_group": 1,
                "nutriscore_grade": "a",
                "nutriments": {
                  "energy-kcal_100g": 370,
                  "proteins_100g": 13.5,
                  "carbohydrates_100g": 59.0,
                  "fat_100g": 7.0,
                  "fiber_100g": 10.0
                }
              }
            }
        """.trimIndent()

        val product = OpenFoodFactsService.parseSingleProductJson(foundJson)
        assertNotNull(product)
        assertEquals("Flocons d'avoine bio", product!!.name)
        assertEquals(370.0, product.kcalPer100g, 0.1)

        val notFoundJson = """{"status": 0}"""
        assertNull(OpenFoodFactsService.parseSingleProductJson(notFoundJson))
        assertTrue(OpenFoodFactsService.USER_AGENT.contains("/"))
    }

    @Test
    fun healthConnect_deduplicatesStepsPrioritizingSamsungHealth() {
        val rawRecords = listOf(
            RawStepRecordSummary("com.google.android.apps.fitness", 4200L),
            RawStepRecordSummary("com.sec.android.app.shealth", 3100L),
            RawStepRecordSummary("com.sec.android.app.shealth", 2400L)
        )
        val result = HealthConnectManager.deduplicateStepsByOrigin(rawRecords, aggregateFallbackTotal = 5500L)
        assertEquals(5500, result.totalSteps)
        assertEquals("com.sec.android.app.shealth", result.primaryOriginPackage)
        assertEquals(3, result.rawRecordCount)
        assertEquals("Samsung Health", HealthConnectManager.formatOriginLabel(result.primaryOriginPackage))
    }

    @Test
    fun coachDailyContext_andActionParsing_enforceTcaNeutralMode() {
        val standardCtx = CoachDailyContext(
            dateIso = "2026-12-27",
            tcaNeutralMode = false,
            targetKcal = 1950,
            targetProteinG = 135,
            targetFiberG = 27,
            targetWaterMl = 2500,
            targetSteps = 7500,
            consumedKcal = 1200,
            consumedProteinG = 85,
            consumedCarbsG = 110,
            consumedFatG = 40,
            consumedFiberG = 18,
            mealsCount = 2,
            waterMl = 1500,
            sleepHours = 7.5,
            steps = 6000,
            activeKcal = 250,
            cardioMinutes = 20,
            strengthDone = false,
            activitySource = ActivityDataSource.HEALTH_CONNECT,
            moodScore = 4,
            hungerScore = 3,
            stressScore = 2,
            latestWeightKg = 78.0,
            latestEmaKg = 78.2,
            deltaEmaKg = -0.3,
            activeIfThenRule = "SI faim à 16h ALORS skyr"
        )
        val stdJson = standardCtx.toCompactJson()
        assertTrue(stdJson.contains("\"kcal\":1950"))
        assertTrue(stdJson.contains("\"weight\""))

        val tcaJson = standardCtx.copy(tcaNeutralMode = true).toCompactJson()
        assertFalse(tcaJson.contains("\"kcal\""))
        assertFalse(tcaJson.contains("\"weight\""))
        assertFalse(tcaJson.contains("\"remaining\""))
        assertTrue(tcaJson.contains("\"tcaNeutralMode\":true"))

        val rawReply = """
            Belle constance aujourd'hui !
            • Ajoutez **35 g de protéines** au dîner.
            [ACTION: Proposer un dîner 35 g prot. / 650 kcal]
            [ACTION: Ajuster demain sans compensation]
        """.trimIndent()
        val (cleanText, actions) = GeminiNutritionService.extractCoachReplyAndActions(rawReply)
        assertFalse(cleanText.contains("[ACTION:"))
        assertEquals(2, actions.size)
        assertEquals("Proposer un dîner 35 g prot. / 650 kcal", actions[0])
    }

    @Test
    fun waterTargetRounded_checklistAutoAndOverride_andGlossaryWork() {
        val profile = UserProfile(currentWeightKg = 78.0)
        val adaptive = ScientificEngine.calculateAdaptiveTdee(profile, emptyList(), emptyList())
        assertEquals(0, adaptive.waterTargetMl % 250)
        assertEquals(2500, adaptive.waterTargetMl)

        // Checklist auto-satisfies WATER when waterMl >= target with zero contradiction (real data wins)
        val hydratedLog = DailyLog(dateEpochDay = 20000L, waterMl = 2500, steps = 8000)
        val autoResolved = ScientificEngine.resolveDailyChecklist(profile, hydratedLog, emptyList(), true, adaptive)
        val waterItem = autoResolved.first { it.habit == ChecklistHabit.WATER }
        assertTrue(waterItem.checked)
        assertEquals(ChecklistResolutionSource.AUTO, waterItem.source)

        val dismissedAttempt = hydratedLog.withHabitToggled(ChecklistHabit.WATER, targetChecked = false, autoSatisfied = true)
        val afterAttemptResolved = ScientificEngine.resolveDailyChecklist(profile, dismissedAttempt, emptyList(), true, adaptive)
        val afterAttemptWater = afterAttemptResolved.first { it.habit == ChecklistHabit.WATER }
        assertTrue(afterAttemptWater.checked)
        assertEquals(ChecklistResolutionSource.AUTO, afterAttemptWater.source)

        // When waterMl < target, manual check still works as an explicit override
        val partialLog = DailyLog(dateEpochDay = 20000L, waterMl = 1000, steps = 8000)
            .withHabitToggled(ChecklistHabit.WATER, targetChecked = true, autoSatisfied = false)
        val manualWater = ScientificEngine.resolveDailyChecklist(profile, partialLog, emptyList(), true, adaptive)
            .first { it.habit == ChecklistHabit.WATER }
        assertTrue(manualWater.checked)
        assertEquals(ChecklistResolutionSource.MANUAL_CHECKED, manualWater.source)

        // TCA neutral mode hides CALORIE_BUDGET and MORNING_WEIGH_IN from checklist
        val neutralItems = ScientificEngine.resolveDailyChecklist(
            profile.copy(neutralWellnessMode = true),
            hydratedLog,
            emptyList(),
            true,
            adaptive
        )
        assertEquals(2, neutralItems.size)
        assertTrue(neutralItems.none { it.habit == ChecklistHabit.CALORIE_BUDGET || it.habit == ChecklistHabit.MORNING_WEIGH_IN })

        assertEquals(DeficitDifficulty.MODERATE, ScientificEngine.classifyDeficitDifficulty(500))
        assertEquals("", TdeeConfidence.ESTIMATED_EQUATION.labelFr)
        assertTrue(IfThenTemplates.presets.size >= 5)
        assertTrue(FrenchGlossary.entries.containsKey("HEALTH_CONNECT"))
        assertNull(FrenchGlossary.entries["EBM"])

        val formatted = formatCoachMarkdown("- **Test** gras")
        assertTrue(formatted.text.contains("• Test gras"))
        assertTrue(formatted.spanStyles.any { it.item.fontWeight == FontWeight.Bold })
    }

    @Test
    fun sessionCache_persistsRestoresExpiresAndClearsProducts() {
        OpenFoodFactsService.initSessionCache(RuntimeEnvironment.getApplication())
        OpenFoodFactsService.clearCache()

        val sample = listOf(
            OpenFoodFactsProduct(
                code = "5555",
                name = "Skyr nature 0%",
                brand = "Siggi's",
                kcalPer100g = 63.0,
                proteinPer100g = 10.6,
                carbsPer100g = 4.0,
                fatPer100g = 0.2,
                fiberPer100g = 0.0,
                servingGrams = 150.0,
                servingLabel = "150 g",
                novaGroup = 1,
                nutriScore = "A",
                imageSmallUrl = "https://images.openfoodfacts.org/skyr.jpg"
            )
        )

        val now = 1_700_000_000_000L
        OpenFoodFactsService.writeToSessionCache("text:skyr", sample, nowMs = now)

        val restored = OpenFoodFactsService.readFromSessionCache("text:skyr", nowMs = now + 60_000L)
        assertNotNull(restored)
        assertEquals(1, restored!!.size)
        assertEquals("Skyr nature 0%", restored[0].name)
        assertEquals(63.0, restored[0].kcalPer100g, 0.01)
        assertEquals("A", restored[0].nutriScore)
        assertEquals("https://images.openfoodfacts.org/skyr.jpg", restored[0].imageSmallUrl)

        // Expired after 30 min TTL
        val expired = OpenFoodFactsService.readFromSessionCache("text:skyr", nowMs = now + 31 * 60 * 1000L)
        assertNull(expired)

        // Clearing removes saved entries
        OpenFoodFactsService.writeToSessionCache("text:skyr", sample, nowMs = now)
        OpenFoodFactsService.clearCache()
        assertNull(OpenFoodFactsService.readFromSessionCache("text:skyr", nowMs = now + 1000L))
    }
}
