package com.example.data.local

import com.example.domain.AlertSeverity
import com.example.domain.BiologicalSex
import com.example.domain.GoalType
import com.example.domain.MealEntry
import com.example.domain.MealType
import com.example.domain.OFFICIAL_APP_TITLE
import com.example.domain.ScientificEngine
import com.example.domain.UserProfile
import com.example.domain.WeightEntry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalExportSecurityTest {

    @Test
    fun csvEscape_neutralizesSpreadsheetFormulaPayloads() {
        val payloads = listOf(
            "=HYPERLINK(\"https://evil.example\",\"Cliquez\")",
            "+SUM(A1:A10)",
            "-2+3*cmd|' /C calc'!A0",
            "@SUM(1+1)",
            "\t=1+1"
        )
        payloads.forEach { payload ->
            val escaped = LocalExportManager.csvEscape(payload)
            assertTrue("Expected formula neutralization for $payload, got $escaped", escaped.startsWith("\"'"))
        }
    }

    @Test
    fun csvBuild_sanitizesUntrustedMealAndRetentionFields() {
        val snapshot = ExportSnapshot(
            profile = null,
            meals = listOf(
                MealEntry(
                    dateEpochDay = 20000L,
                    mealType = MealType.LUNCH,
                    name = "=CMD|' /C calc'!A0",
                    portionGrams = 200.0,
                    caloriesKcal = 350,
                    proteinG = 25.0,
                    carbsG = 30.0,
                    fatG = 12.0,
                    fiberG = 6.0
                )
            ),
            weights = listOf(
                WeightEntry(
                    dateEpochDay = 20000L,
                    weightKg = 76.5,
                    retentionNote = "+HYPERLINK(\"https://example.org\")"
                )
            ),
            dailyLogs = emptyList()
        )
        val csv = LocalExportManager.buildCsvContent(snapshot)
        assertTrue(csv.contains("\"'+\"") || csv.contains("\"'+HYPERLINK"))
        assertFalse(csv.contains("\",+HYPERLINK"))
    }

    @Test
    fun safetyGuardrails_warnsOnRapidWeightLossAndAdjustsHighBmiProtein() {
        val profile = UserProfile(
            age = 38,
            biologicalSex = BiologicalSex.MALE,
            heightCm = 175.0,
            currentWeightKg = 110.0, // BMI ~35.9
            goalType = GoalType.MODERATE_LOSS
        )
        // Drop from 110 kg to 105 kg in 15 days (~2.1% / week > 1.2% threshold)
        val weights = listOf(
            WeightEntry(dateEpochDay = 100L, weightKg = 110.0),
            WeightEntry(dateEpochDay = 107L, weightKg = 107.0),
            WeightEntry(dateEpochDay = 115L, weightKg = 104.0)
        )
        val smoothed = ScientificEngine.calculateSmoothedWeights(weights)
        val adaptive = ScientificEngine.calculateAdaptiveTdee(profile, weights, emptyList())
        val alerts = ScientificEngine.evaluateSafetyGuardrails(profile, smoothed, adaptive)

        assertTrue(alerts.any { it.severity == AlertSeverity.WARNING && it.title.contains("Rapid", ignoreCase = true) })
        // Adjusted protein target for BMI >= 30 should stay sensible (< 210 g rather than raw 110 * 2.0 = 220+)
        assertTrue(adaptive.proteinTargetG in 130..190)
    }

    @Test
    fun exportConfinement_blocksTraversalFilenamesAndUsesOfficialAppTitle() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "steadypace_export_test").apply { mkdirs() }
        try {
            assertThrows(IllegalArgumentException::class.java) {
                LocalExportManager.resolveSafeExportFile(tempDir, "../escape.json")
            }
            assertThrows(IllegalArgumentException::class.java) {
                LocalExportManager.resolveSafeExportFile(tempDir, "nested/escape.csv")
            }
            val safe = LocalExportManager.resolveSafeExportFile(tempDir, "steadypace_export_20261227.json")
            assertTrue(safe.canonicalPath.startsWith(tempDir.canonicalPath + File.separator))

            val json = LocalExportManager.buildJsonContent(
                ExportSnapshot(profile = null, meals = emptyList(), weights = emptyList(), dailyLogs = emptyList())
            )
            assertTrue(json.contains(OFFICIAL_APP_TITLE))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
