package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.HealthRepository
import com.example.data.local.RollingSevenDaySummary
import com.example.domain.AppLanguage
import com.example.domain.LocaleFormatters
import com.example.notifications.NotificationDestination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.time.LocalDate

data class WidgetDisplayModel(
    val title: String,
    val modeBadge: String,
    val leftLabel: String,
    val leftValue: String,
    val rightLabel: String,
    val rightValue: String,
    val quickMealLabel: String,
    val quickScanLabel: String
)

/**
 * Minimalist zero-dependency Android Home Screen widget displaying 7-day rolling trends
 * from Room (steps + weight trend, automatically hiding weight in TCA neutral wellness mode
 * and showing 7-day sleep average instead) plus 1-tap quick meal & barcode scan buttons.
 *
 * Uses standard Android `AppWidgetProvider` + `RemoteViews` so no extra Glance Gradle
 * dependency is invented outside `app/build.gradle.kts`.
 */
class SteadyPaceSummaryWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val model = withTimeout(WIDGET_LOAD_TIMEOUT_MS) {
                    val db = AppDatabase.getInstance(context.applicationContext)
                    val repo = HealthRepository(db)
                    val profile = repo.getProfileOnce()
                    val summary = repo.getSevenDayRollingSummary(LocalDate.now().toEpochDay())
                    val lang = profile?.appLanguage ?: AppLanguage.FR
                    val neutralMode = profile?.neutralWellnessMode == true
                    buildDisplayModel(summary, lang, neutralMode)
                }

                val views = buildRemoteViews(context.applicationContext, model)
                for (widgetId in appWidgetIds) {
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } catch (_: Exception) {
                // Keep widget resilient even if Room is mid-initialization
                val fallback = buildDisplayModel(RollingSevenDaySummary(), AppLanguage.FR, neutralMode = true)
                val views = buildRemoteViews(context.applicationContext, fallback)
                for (widgetId in appWidgetIds) {
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val WIDGET_LOAD_TIMEOUT_MS = 7_000L

        internal fun buildDisplayModel(
            summary: RollingSevenDaySummary,
            lang: AppLanguage,
            neutralMode: Boolean
        ): WidgetDisplayModel {
            val isEn = lang == AppLanguage.EN
            val stepsText = summary.avgSteps7d?.let {
                if (isEn) "$it /d" else "$it /j"
            } ?: "—"

            val rightLabel: String
            val rightValue: String
            if (neutralMode) {
                rightLabel = if (isEn) "Sleep (7d avg)" else "Sommeil (moy. 7 j)"
                rightValue = summary.avgSleepHours7d?.let {
                    "${LocaleFormatters.format1(it, lang)} h"
                } ?: "—"
            } else {
                rightLabel = if (isEn) "Weight (7d avg)" else "Poids (moy. 7 j)"
                rightValue = when {
                    summary.avgWeightKg7d != null && summary.weightTrend7dKg != null -> {
                        val sign = if (summary.weightTrend7dKg >= 0.0) "+" else ""
                        "${LocaleFormatters.format1(summary.avgWeightKg7d, lang)} kg ($sign${LocaleFormatters.format1(summary.weightTrend7dKg, lang)})"
                    }
                    summary.avgWeightKg7d != null -> "${LocaleFormatters.format1(summary.avgWeightKg7d, lang)} kg"
                    else -> "—"
                }
            }

            return WidgetDisplayModel(
                title = if (isEn) "SteadyPace · 7d" else "SteadyPace · 7 j",
                modeBadge = if (neutralMode) {
                    if (isEn) "Neutral" else "Mode neutre"
                } else "",
                leftLabel = if (isEn) "Steps (7d avg)" else "Pas (moy. 7 j)",
                leftValue = stepsText,
                rightLabel = rightLabel,
                rightValue = rightValue,
                quickMealLabel = if (isEn) "+ Quick meal" else "+ Repas",
                quickScanLabel = if (isEn) "Scan / Food" else "Scan / Ciqual"
            )
        }

        private fun buildRemoteViews(context: Context, model: WidgetDisplayModel): RemoteViews {
            return RemoteViews(context.packageName, R.layout.widget_steadypace_summary).apply {
                setTextViewText(R.id.widget_title, model.title)
                setTextViewText(R.id.widget_mode_badge, model.modeBadge)
                setTextViewText(R.id.widget_metric_left_label, model.leftLabel)
                setTextViewText(R.id.widget_metric_left_value, model.leftValue)
                setTextViewText(R.id.widget_metric_right_label, model.rightLabel)
                setTextViewText(R.id.widget_metric_right_value, model.rightValue)
                setTextViewText(R.id.widget_quick_meal_btn, model.quickMealLabel)
                setTextViewText(R.id.widget_quick_scan_btn, model.quickScanLabel)

                setOnClickPendingIntent(
                    R.id.widget_root,
                    buildDeepLinkPendingIntent(context, NotificationDestination.HOME, 4100)
                )
                setOnClickPendingIntent(
                    R.id.widget_quick_meal_btn,
                    buildDeepLinkPendingIntent(context, NotificationDestination.MEALS_QUICK_ADD, 4101)
                )
                setOnClickPendingIntent(
                    R.id.widget_quick_scan_btn,
                    buildDeepLinkPendingIntent(context, NotificationDestination.MEALS_SCAN, 4102)
                )
            }
        }

        private fun buildDeepLinkPendingIntent(
            context: Context,
            destination: NotificationDestination,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(destination.deepLinkUri)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun requestUpdate(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext)
                val component = ComponentName(appContext, SteadyPaceSummaryWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isNotEmpty()) {
                    val intent = Intent(appContext, SteadyPaceSummaryWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    appContext.sendBroadcast(intent)
                }
            }
        }
    }
}
