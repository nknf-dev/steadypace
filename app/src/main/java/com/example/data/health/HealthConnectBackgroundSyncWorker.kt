package com.example.data.health

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.AppDatabase
import com.example.data.local.HealthRepository
import com.example.widget.SteadyPaceSummaryWidgetProvider
import java.util.concurrent.TimeUnit

private const val TAG = "HcBgSyncWorker"

/**
 * Periodic lightweight WorkManager worker performing incremental Health Connect
 * synchronization via `getChangesToken()` when `READ_HEALTH_DATA_IN_BACKGROUND` is granted.
 */
class HealthConnectBackgroundSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val prefs = HealthConnectPreferencesStore(ctx)
        if (!prefs.isBackgroundSyncEnabled()) return Result.success()
        if (HealthConnectManager.checkAvailability(ctx) != HealthConnectAvailability.AVAILABLE) {
            return Result.success()
        }

        val granted = HealthConnectManager.getGrantedPermissions(ctx)
        if (HealthConnectManager.PERM_READ_BACKGROUND !in granted) {
            return Result.success()
        }

        val db = AppDatabase.getInstance(ctx)
        val repository = HealthRepository(db)
        val profile = repository.getProfileOnce()
        if (profile == null || !profile.healthConnectEnabled) return Result.success()

        return try {
            val outcome = HealthConnectManager.syncIncrementalChanges(ctx, repository)
            if (outcome.updatedDaysCount > 0 || outcome.importedWeightsCount > 0) {
                SteadyPaceSummaryWidgetProvider.requestUpdate(ctx)
            }
            Result.success()
        } catch (e: SecurityException) {
            Log.w(TAG, "Health Connect background permission revoked", e)
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Transient error during Health Connect incremental background sync", e)
            Result.retry()
        }
    }
}

object HealthConnectSyncScheduler {
    private const val PERIODIC_HC_SYNC_WORK_NAME = "steadypace_hc_incremental_sync"

    fun syncPeriodicBackgroundWork(context: Context, enabled: Boolean) {
        val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        if (!enabled) {
            wm.cancelUniqueWork(PERIODIC_HC_SYNC_WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<HealthConnectBackgroundSyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(
            PERIODIC_HC_SYNC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancel(context: Context) {
        val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        wm.cancelUniqueWork(PERIODIC_HC_SYNC_WORK_NAME)
    }
}
