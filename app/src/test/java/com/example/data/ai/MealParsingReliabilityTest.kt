package com.example.data.ai

import com.example.domain.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unit tests for Gemini nutrition JSON parsing reliability:
 * - Explicit rejection of 0 kcal, negative, or missing calorie estimates (FR & EN).
 * - Preservation of valid positive estimates with calibrated min/max bounds.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MealParsingReliabilityTest {

    @Test
    fun parseMealEstimateJson_rejectsZeroKcalInFrAndEn() {
        val zeroKcalJson = """
            {
              "dishName": "Salade verte",
              "portionGrams": 150,
              "caloriesKcal": 0,
              "proteinG": 2.0,
              "carbsG": 4.0,
              "fatG": 0.5,
              "fiberG": 3.0
            }
        """.trimIndent()

        try {
            GeminiNutritionService.parseMealEstimateJson(zeroKcalJson, lang = AppLanguage.FR)
            fail("Expected IllegalArgumentException for 0 kcal JSON in FR")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains("0 kcal"))
        }

        try {
            GeminiNutritionService.parseMealEstimateJson(zeroKcalJson, lang = AppLanguage.EN)
            fail("Expected IllegalArgumentException for 0 kcal JSON in EN")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains("0 kcal"))
        }
    }

    @Test
    fun parseMealEstimateJson_rejectsMissingOrNegativeCalories() {
        val missingKcalJson = """
            {
              "dishName": "Bol mystère",
              "portionGrams": 300,
              "proteinG": 25.0,
              "carbsG": 40.0,
              "fatG": 10.0
            }
        """.trimIndent()
        try {
            GeminiNutritionService.parseMealEstimateJson(missingKcalJson, lang = AppLanguage.FR)
            fail("Expected IllegalArgumentException when caloriesKcal is missing")
        } catch (_: IllegalArgumentException) {
            // expected
        }

        val negativeKcalJson = """
            {
              "dishName": "Plat invalide",
              "caloriesKcal": -120,
              "proteinG": 10.0,
              "carbsG": 15.0,
              "fatG": 5.0
            }
        """.trimIndent()
        try {
            GeminiNutritionService.parseMealEstimateJson(negativeKcalJson, lang = AppLanguage.EN)
            fail("Expected IllegalArgumentException when caloriesKcal is negative")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun parseMealEstimateJson_acceptsPositiveEstimateWithPositiveMinBound() {
        val validJson = """
            {
              "dishName": "Omelette épinards",
              "portionGrams": 220,
              "caloriesKcal": 310,
              "proteinG": 22.0,
              "carbsG": 4.5,
              "fatG": 22.0,
              "fiberG": 2.5,
              "uncertaintyPercent": 15
            }
        """.trimIndent()

        val parsed = GeminiNutritionService.parseMealEstimateJson(validJson, lang = AppLanguage.FR)
        assertEquals("Omelette épinards", parsed.dishName)
        assertEquals(310, parsed.caloriesKcal)
        assertTrue("caloriesMinKcal must be >= 1", parsed.caloriesMinKcal in 1..310)
        assertTrue("caloriesMaxKcal must be >= caloriesKcal", parsed.caloriesMaxKcal >= 310)
        assertEquals(22.0, parsed.proteinG, 0.01)
        assertEquals(4.5, parsed.carbsG, 0.01)
        assertEquals(22.0, parsed.fatG, 0.01)
    }
}
