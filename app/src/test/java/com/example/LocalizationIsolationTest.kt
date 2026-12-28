package com.example

import com.example.data.ai.ByokEndpointValidation
import com.example.data.ai.ByokEndpointValidator
import com.example.data.ai.ByokProvider
import com.example.data.ai.CoachDailyContext
import com.example.data.ai.LocalCoachFallbackEngine
import com.example.data.ai.LocalCoachFallbackReason
import com.example.data.ai.NutritionAiParser
import com.example.data.local.ExportSnapshot
import com.example.data.local.LocalExportManager
import com.example.data.local.RollingSevenDaySummary
import com.example.domain.AppLanguage
import com.example.domain.BiologicalSex
import com.example.domain.GoalType
import com.example.domain.ScientificEngine
import com.example.domain.UserProfile
import com.example.domain.stringsFor
import com.example.notifications.NotificationCategory
import com.example.notifications.NotificationCopy
import com.example.ui.components.FrenchGlossary
import com.example.ui.components.IfThenTemplates
import com.example.widget.SteadyPaceSummaryWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalizationIsolationTest {

    @Test
    fun languageSelectorOrder_isEnglishFrenchSpanish_withEnglishDefault() {
        assertEquals(
            listOf(AppLanguage.EN, AppLanguage.FR, AppLanguage.ES),
            AppLanguage.entries
        )
        assertEquals(
            listOf("English", "Français", "Español"),
            AppLanguage.entries.map { it.nativeLabel }
        )
        assertEquals(AppLanguage.EN, AppLanguage.fromCode(null))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode(""))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("de"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.FR, AppLanguage.fromCode("fr"))
        assertEquals(AppLanguage.ES, AppLanguage.fromCode("es"))
        assertEquals(AppLanguage.EN, UserProfile().appLanguage)
    }

    @Test
    fun stringResources_haveExactKeyParityAcrossDefaultEnFrAndEs() {
        val resRoot = listOf(
            File("src/main/res"),
            File("app/src/main/res")
        ).firstOrNull { it.exists() }
        requireNotNull(resRoot) { "Could not locate src/main/res directory" }

        val enKeys = parseStringNames(File(resRoot, "values/strings.xml"))
        val frKeys = parseStringNames(File(resRoot, "values-fr/strings.xml"))
        val esKeys = parseStringNames(File(resRoot, "values-es/strings.xml"))

        assertTrue("Expected > 300 localized keys in values/strings.xml", enKeys.size > 300)
        assertEquals("values-fr/strings.xml keys must match values/strings.xml exactly", enKeys, frKeys)
        assertEquals("values-es/strings.xml keys must match values/strings.xml exactly", enKeys, esKeys)
    }

    @Test
    fun appStringsAndGlossary_areStrictlyIsolatedAcrossAllThreeLanguages() {
        val en = stringsFor(AppLanguage.EN)
        val fr = stringsFor(AppLanguage.FR)
        val es = stringsFor(AppLanguage.ES)

        // Core navigation & UI headers must be distinct per language
        assertEquals("Home", en.tabHome)
        assertEquals("Accueil", fr.tabHome)
        assertEquals("Inicio", es.tabHome)

        assertEquals("Meals", en.tabMeals)
        assertEquals("Repas", fr.tabMeals)
        assertEquals("Comidas", es.tabMeals)

        assertEquals("Track", en.tabTracking)
        assertEquals("Suivi", fr.tabTracking)
        assertEquals("Seguimiento", es.tabTracking)

        assertNotEquals(en.onboardingHeadline, fr.onboardingHeadline)
        assertNotEquals(en.onboardingHeadline, es.onboardingHeadline)
        assertNotEquals(fr.onboardingHeadline, es.onboardingHeadline)

        // Glossary entries must resolve distinctly across EN, FR, ES
        val glossaryEn = FrenchGlossary.entriesFor(AppLanguage.EN)
        val glossaryFr = FrenchGlossary.entriesFor(AppLanguage.FR)
        val glossaryEs = FrenchGlossary.entriesFor(AppLanguage.ES)
        assertTrue(glossaryEn.isNotEmpty())
        assertEquals(glossaryEn.keys, glossaryFr.keys)
        assertEquals(glossaryEn.keys, glossaryEs.keys)
        glossaryEn.keys.forEach { key ->
            val gEn = requireNotNull(glossaryEn[key])
            val gFr = requireNotNull(glossaryFr[key])
            val gEs = requireNotNull(glossaryEs[key])
            assertTrue(
                gEn.shortDefinition.isNotBlank() &&
                    gFr.shortDefinition.isNotBlank() &&
                    gEs.shortDefinition.isNotBlank()
            )
            assertNotEquals("Glossary definition EN vs FR for $key", gEn.shortDefinition, gFr.shortDefinition)
            assertNotEquals("Glossary definition EN vs ES for $key", gEn.shortDefinition, gEs.shortDefinition)
            assertNotEquals("Glossary definition FR vs ES for $key", gFr.shortDefinition, gEs.shortDefinition)
        }

        // IF-THEN preset round-trip translation across EN -> FR -> ES -> EN
        val presetsEn = IfThenTemplates.presetsFor(AppLanguage.EN)
        val presetsFr = IfThenTemplates.presetsFor(AppLanguage.FR)
        val presetsEs = IfThenTemplates.presetsFor(AppLanguage.ES)
        assertEquals(presetsEn.size, presetsFr.size)
        assertEquals(presetsEn.size, presetsEs.size)
        for (i in presetsEn.indices) {
            assertEquals(presetsFr[i].fullRule, IfThenTemplates.translateIfPreset(presetsEn[i].fullRule, AppLanguage.FR))
            assertEquals(presetsEs[i].fullRule, IfThenTemplates.translateIfPreset(presetsFr[i].fullRule, AppLanguage.ES))
            assertEquals(presetsEn[i].fullRule, IfThenTemplates.translateIfPreset(presetsEs[i].fullRule, AppLanguage.EN))
        }
    }

    @Test
    fun notificationsWidgetCoachByokAndExports_supportEnFrAndEsWithoutLeakage() {
        // Notifications
        NotificationCategory.entries.forEach { cat ->
            val tEn = NotificationCopy.channelTitle(cat, AppLanguage.EN)
            val tFr = NotificationCopy.channelTitle(cat, AppLanguage.FR)
            val tEs = NotificationCopy.channelTitle(cat, AppLanguage.ES)
            assertNotEquals(tEn, tFr)
            assertNotEquals(tEn, tEs)
            assertNotEquals(tFr, tEs)
        }

        // Home screen widget
        val summary = RollingSevenDaySummary(avgSteps7d = 8400, avgSleepHours7d = 7.5, avgWeightKg7d = 72.4, weightTrend7dKg = -0.3)
        val wEn = SteadyPaceSummaryWidgetProvider.buildDisplayModel(summary, AppLanguage.EN, neutralMode = false)
        val wFr = SteadyPaceSummaryWidgetProvider.buildDisplayModel(summary, AppLanguage.FR, neutralMode = false)
        val wEs = SteadyPaceSummaryWidgetProvider.buildDisplayModel(summary, AppLanguage.ES, neutralMode = false)
        assertEquals("Steps (7d avg)", wEn.leftLabel)
        assertEquals("Pas (moy. 7 j)", wFr.leftLabel)
        assertEquals("Pasos (med. 7 d)", wEs.leftLabel)
        assertEquals("Weight (7d avg)", wEn.rightLabel)
        assertEquals("Poids (moy. 7 j)", wFr.rightLabel)
        assertEquals("Peso (med. 7 d)", wEs.rightLabel)

        // BYOK endpoint validation & provider labels
        val invalid = ByokEndpointValidator.validate("http://api.example.com/v1") as ByokEndpointValidation.Invalid
        assertNotEquals(invalid.message(AppLanguage.EN), invalid.message(AppLanguage.FR))
        assertNotEquals(invalid.message(AppLanguage.EN), invalid.message(AppLanguage.ES))
        assertNotEquals(invalid.message(AppLanguage.FR), invalid.message(AppLanguage.ES))
        assertNotEquals(
            ByokProvider.OPENAI_COMPATIBLE.label(AppLanguage.EN),
            ByokProvider.OPENAI_COMPATIBLE.label(AppLanguage.ES)
        )

        // Local EBM Coach & TCA redaction in Spanish
        val esProfile = UserProfile(
            age = 32,
            biologicalSex = BiologicalSex.FEMALE,
            heightCm = 166.0,
            currentWeightKg = 68.0,
            goalType = GoalType.GENTLE_LOSS,
            appLanguage = AppLanguage.ES
        )
        val esAdaptive = ScientificEngine.calculateAdaptiveTdee(esProfile, emptyList(), emptyList())
        assertTrue(esAdaptive.methodExplanation.contains("actividad", ignoreCase = true))

        val esContext = CoachDailyContext(
            dateIso = "2026-12-28",
            locale = AppLanguage.ES,
            tcaNeutralMode = false,
            targetKcal = 1750,
            targetProteinG = 110,
            targetFiberG = 28,
            targetWaterMl = 2200,
            targetSteps = 8000,
            consumedKcal = 900,
            consumedProteinG = 55,
            consumedCarbsG = 90,
            consumedFatG = 30,
            consumedFiberG = 14,
            mealsCount = 2,
            waterMl = 1250,
            sleepHours = 7.5,
            steps = 5200,
            activeKcal = 220,
            cardioMinutes = 20,
            strengthDone = false,
            activitySource = com.example.domain.ActivityDataSource.MANUAL,
            moodScore = 4,
            hungerScore = 3,
            stressScore = 2,
            latestWeightKg = 68.0,
            latestEmaKg = 68.0,
            deltaEmaKg = -0.2,
            activeIfThenRule = IfThenTemplates.presetsFor(AppLanguage.ES).first().fullRule
        )
        val esCoach = LocalCoachFallbackEngine.buildOfflineOrQuotaReply(
            dailyContext = esContext,
            safetyAlerts = emptyList(),
            userMessage = "Dame una idea de cena rica en proteína",
            reason = LocalCoachFallbackReason.LOCAL_DEFAULT
        )
        assertTrue(esCoach.cleanText.contains("Coach EBM local"))
        assertTrue(esCoach.suggestedMealDraft?.contains("pollo", ignoreCase = true) == true)

        val redactedEs = NutritionAiParser.sanitizeTcaNeutralText(
            "Come 1600 calorías/día y baja 2 kg/mes con IMC 22,4",
            AppLanguage.ES
        )
        assertTrue("Expected Spanish redaction placeholder, got: $redactedEs", redactedEs.contains("[valor oculto]"))
        assertTrue("Expected zero TCA numeric leaks after Spanish sanitization", !NutritionAiParser.containsTcaNumericLeak(redactedEs))

        // Local JSON & CSV export in Spanish
        val esJson = LocalExportManager.buildJsonContent(ExportSnapshot(profile = esProfile, meals = emptyList(), weights = emptyList(), dailyLogs = emptyList()))
        assertTrue(esJson.contains("Datos personales exportados localmente"))
    }

    private fun parseStringNames(xmlFile: File): Set<String> {
        val factory = DocumentBuilderFactory.newInstance()
        val doc = factory.newDocumentBuilder().parse(xmlFile)
        val nodes = doc.getElementsByTagName("string")
        val names = LinkedHashSet<String>(nodes.length)
        for (i in 0 until nodes.length) {
            val nameAttr = nodes.item(i).attributes?.getNamedItem("name")?.nodeValue
            if (!nameAttr.isNullOrBlank()) names.add(nameAttr)
        }
        return names
    }
}
