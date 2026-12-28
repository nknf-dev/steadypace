package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.HealthRepository
import com.example.data.local.LocalExportManager
import com.example.domain.MealEntry
import com.example.domain.MealType
import com.example.domain.UserProfile
import com.example.domain.WaistEntry
import com.example.domain.WeightEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun readAppNameFromContext() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("SteadyPace: Gentle Meal Coach", appName)
    }

    @Test
    fun roomPersistence_weightDeleteSyncsProfileAndWipePurgesExportCacheAndDrafts() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = HealthRepository(db)
            repo.saveProfile(
                UserProfile(
                    displayName = "Camille",
                    startWeightKg = 80.0,
                    currentWeightKg = 80.0,
                    pinIfThenOnHome = true,
                    appLanguage = com.example.domain.AppLanguage.EN,
                    onboardingCompleted = true
                )
            )
            repo.addWeight(WeightEntry(dateEpochDay = 100L, weightKg = 79.2))
            repo.addWeight(WeightEntry(dateEpochDay = 101L, weightKg = 78.6))
            repo.addMeal(
                MealEntry(
                    dateEpochDay = 101L,
                    mealType = MealType.LUNCH,
                    name = "Lentilles et saumon",
                    portionGrams = 300.0,
                    caloriesKcal = 480,
                    proteinG = 36.0,
                    carbsG = 35.0,
                    fatG = 16.0,
                    fiberG = 11.0
                )
            )
            repo.addOfflineDraft(
                com.example.domain.OfflineMealDraft(
                    dateEpochDay = 101L,
                    mealType = MealType.DINNER,
                    promptText = "Bowl saumon avocat riz",
                    failureReason = "Offline"
                )
            )

            // Verify offline draft and new profile fields persisted
            assertEquals(1, repo.offlineDraftsFlow.first().size)
            assertEquals(com.example.domain.AppLanguage.EN, repo.profileFlow.first()?.appLanguage)
            assertTrue(repo.profileFlow.first()?.pinIfThenOnHome == true)

            // Editing and deleting weight syncs profile currentWeightKg
            val allWeights = repo.weightsFlow.first()
            assertEquals(2, allWeights.size)
            repo.updateWeight(allWeights.last().id, 78.4, "Salty meal")
            assertEquals(78.4, repo.profileFlow.first()?.currentWeightKg ?: 0.0, 0.01)
            repo.deleteWeight(allWeights.last().id)
            val updatedProfile = repo.profileFlow.first()
            assertEquals(79.2, updatedProfile?.currentWeightKg ?: 0.0, 0.01)

            // Standalone waist add / edit / delete syncs profile waistCm
            repo.addWaist(WaistEntry(dateEpochDay = 100L, waistCm = 86.0))
            repo.addWaist(WaistEntry(dateEpochDay = 101L, waistCm = 85.2))
            val allWaists = repo.waistsFlow.first()
            assertEquals(2, allWaists.size)
            repo.updateWaist(allWaists.last().id, 84.8)
            assertEquals(84.8, repo.profileFlow.first()?.waistCm ?: 0.0, 0.01)
            repo.deleteWaist(allWaists.last().id)
            assertEquals(86.0, repo.profileFlow.first()?.waistCm ?: 0.0, 0.01)

            // Exporting creates a cached file, and purgeExportCache deletes it cleanly
            val snapshot = repo.snapshotAllForExport()
            val exported = LocalExportManager.writeExportFile(context, snapshot, asCsv = true)
            val exportDir = File(context.cacheDir, "exports")
            assertTrue(exportDir.listFiles()?.any { it.name == exported.fileName } == true)

            LocalExportManager.purgeExportCache(context)
            assertTrue(exportDir.listFiles().orEmpty().isEmpty())

            // Full local wipe removes all user records including waists and offline drafts
            repo.deleteAllLocalData()
            assertNull(repo.profileFlow.first())
            assertTrue(repo.mealsFlow.first().isEmpty())
            assertTrue(repo.weightsFlow.first().isEmpty())
            assertTrue(repo.waistsFlow.first().isEmpty())
            assertTrue(repo.offlineDraftsFlow.first().isEmpty())
        } finally {
            db.close()
        }
    }
}
