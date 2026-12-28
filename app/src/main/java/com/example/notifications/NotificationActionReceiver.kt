package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.AppDatabase
import com.example.data.local.HealthRepository
import com.example.ui.currentEpochDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Non-exported BroadcastReceiver handling direct notification quick actions
 * such as "+250 ml" from the gentle afternoon hydration reminder.
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != SteadyPaceNotificationManager.ACTION_QUICK_ADD_WATER) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = HealthRepository(AppDatabase.getInstance(appContext))
                val today = currentEpochDay()
                repo.updateDailyLog(today) { log ->
                    log.copy(waterMl = (log.waterMl + 250).coerceIn(0, 8000))
                }
                val store = NotificationPreferencesStore(appContext)
                store.recordNotificationOpened(NotificationType.HYDRATION_PAUSE)
                store.recordUserActivity(System.currentTimeMillis())
                SteadyPaceNotificationManager.cancel(appContext, NotificationType.HYDRATION_PAUSE)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
