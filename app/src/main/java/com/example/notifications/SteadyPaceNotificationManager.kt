package com.example.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.AppLanguage

/**
 * Central Android Notification builder and dispatcher for SteadyPace: Gentle Weight & Meal Coach.
 * Manages localized channels, deep-link PendingIntents, quick actions (+250 ml water),
 * and permission checks cleanly without throwing on Android 13+.
 */
object SteadyPaceNotificationManager {

    const val EXTRA_NOTIFICATION_DESTINATION = "extra_steadypace_destination"
    const val EXTRA_NOTIFICATION_TYPE = "extra_steadypace_notification_type"
    const val ACTION_QUICK_ADD_WATER = "com.example.notifications.ACTION_QUICK_ADD_WATER"

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannels(context: Context, lang: AppLanguage) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        NotificationCategory.entries.forEach { category ->
            val importance = when (category) {
                NotificationCategory.SAFETY_SYNC -> NotificationManager.IMPORTANCE_DEFAULT
                NotificationCategory.HABITS_CHECKIN -> NotificationManager.IMPORTANCE_DEFAULT
                NotificationCategory.INSIGHTS_TRENDS -> NotificationManager.IMPORTANCE_LOW
                NotificationCategory.HYDRATION -> NotificationManager.IMPORTANCE_LOW
            }
            val channel = NotificationChannel(
                category.channelId,
                NotificationCopy.channelTitle(category, lang),
                importance
            ).apply {
                description = NotificationCopy.channelDescription(category, lang)
                setShowBadge(category == NotificationCategory.SAFETY_SYNC)
            }
            nm.createNotificationChannel(channel)
        }
    }

    @SuppressLint("MissingPermission")
    fun postNotification(
        context: Context,
        type: NotificationType,
        message: NotificationMessage,
        lang: AppLanguage,
        addHydrationQuickAction: Boolean = false
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context, lang)

        val contentIntent = buildDeepLinkPendingIntent(
            context = context,
            destination = message.destination,
            type = type,
            requestCode = type.notificationId
        )

        val builder = NotificationCompat.Builder(context, type.category.channelId)
            .setSmallIcon(R.drawable.ic_notif_steadypace)
            .setContentTitle(message.title)
            .setContentText(message.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.body))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(
                if (type.category == NotificationCategory.SAFETY_SYNC || type.category == NotificationCategory.HABITS_CHECKIN) {
                    NotificationCompat.PRIORITY_DEFAULT
                } else {
                    NotificationCompat.PRIORITY_LOW
                }
            )

        if (addHydrationQuickAction) {
            val actionIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_QUICK_ADD_WATER
                putExtra(EXTRA_NOTIFICATION_TYPE, type.name)
            }
            val actionPendingIntent = PendingIntent.getBroadcast(
                context,
                type.notificationId + 500,
                actionIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                0,
                NotificationCopy.hydrationQuickActionLabel(lang),
                actionPendingIntent
            )
        }

        return runCatching {
            NotificationManagerCompat.from(context).notify(type.notificationId, builder.build())
            true
        }.getOrDefault(false)
    }

    fun cancel(context: Context, type: NotificationType) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(type.notificationId)
        }
    }

    fun cancelAll(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancelAll()
        }
    }

    private fun buildDeepLinkPendingIntent(
        context: Context,
        destination: NotificationDestination,
        type: NotificationType,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(destination.deepLinkUri), context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_DESTINATION, destination.name)
            putExtra(EXTRA_NOTIFICATION_TYPE, type.name)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
