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
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import com.example.domain.AppLanguage
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Central Android Notification builder and dispatcher for SteadyPace: Gentle Weight & Meal Coach.
 * Manages localized channels, deep-link PendingIntents, quick actions (+250 ml water),
 * and permission checks cleanly without throwing on Android 13+.
 */
object SteadyPaceNotificationManager {

    const val EXTRA_NOTIFICATION_DESTINATION = "extra_steadypace_destination"
    const val EXTRA_NOTIFICATION_TYPE = "extra_steadypace_notification_type"
    const val EXTRA_INTERNAL_TOKEN = "extra_steadypace_internal_token"
    const val ACTION_QUICK_ADD_WATER = "${BuildConfig.APPLICATION_ID}.ACTION_QUICK_ADD_WATER"
    const val ACTION_INTERNAL_NOTIFICATION_OPEN = "${BuildConfig.APPLICATION_ID}.ACTION_INTERNAL_NOTIFICATION_OPEN"
    private const val INTERNAL_GUARD_PREFS = "steadypace_internal_intent_guard"
    private const val KEY_INTERNAL_TOKEN = "internal_notification_token"

    internal fun getOrCreateInternalToken(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(INTERNAL_GUARD_PREFS, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_INTERNAL_TOKEN, null)
        if (!existing.isNullOrBlank()) return existing
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val generated = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        prefs.edit().putString(KEY_INTERNAL_TOKEN, generated).apply()
        return generated
    }

    internal fun isTrustedInternalNotificationIntent(context: Context, intent: Intent?): Boolean {
        if (intent == null) return false
        if (intent.action != ACTION_INTERNAL_NOTIFICATION_OPEN) return false
        val provided = intent.getStringExtra(EXTRA_INTERNAL_TOKEN) ?: return false
        val expected = context.applicationContext
            .getSharedPreferences(INTERNAL_GUARD_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_INTERNAL_TOKEN, null)
            ?: return false
        return MessageDigest.isEqual(
            provided.toByteArray(Charsets.UTF_8),
            expected.toByteArray(Charsets.UTF_8)
        )
    }

    fun clearInternalToken(context: Context) {
        context.applicationContext
            .getSharedPreferences(INTERNAL_GUARD_PREFS, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }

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

    internal fun buildDeepLinkIntent(
        context: Context,
        destination: NotificationDestination,
        type: NotificationType
    ): Intent = Intent(context, MainActivity::class.java).apply {
        action = ACTION_INTERNAL_NOTIFICATION_OPEN
        data = Uri.parse(destination.deepLinkUri)
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_INTERNAL_TOKEN, getOrCreateInternalToken(context))
        putExtra(EXTRA_NOTIFICATION_DESTINATION, destination.name)
        putExtra(EXTRA_NOTIFICATION_TYPE, type.name)
    }

    private fun buildDeepLinkPendingIntent(
        context: Context,
        destination: NotificationDestination,
        type: NotificationType,
        requestCode: Int
    ): PendingIntent {
        val intent = buildDeepLinkIntent(context, destination, type)
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
