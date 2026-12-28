package com.example.ui.components

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.AppLanguage
import com.example.domain.LocalAppStrings
import com.example.notifications.InAppNotificationState
import com.example.notifications.NotificationCopy
import com.example.notifications.NotificationPreferences

/**
 * Technical Settings card for opt-in notifications, schedule hours, quiet hours,
 * Android 13+ permission handling, and TCA Neutral Wellness Mode guardrails.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationSettingsCard(
    prefs: NotificationPreferences,
    hasPermission: Boolean,
    neutralMode: Boolean,
    onRequestPermission: () -> Unit,
    onUpdatePreferences: ((NotificationPreferences) -> NotificationPreferences) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val isEn = s.lang == AppLanguage.EN
    val context = LocalContext.current

    fun toggleWithPermission(enable: Boolean, transform: (NotificationPreferences) -> NotificationPreferences) {
        onUpdatePreferences(transform)
        if (enable && !hasPermission) {
            onRequestPermission()
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp)
            .testTag("settings_notifications_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (isEn) "Notifications & gentle reminders" else "Notifications & rappels doux",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Text(
                text = if (isEn) {
                    "Opt-in only, zero guilt, automatic quiet hours (${formatHour(prefs.quietHoursStart, true)} – ${formatHour(prefs.quietHoursEnd, true)})."
                } else {
                    "Sur choix uniquement, sans culpabilisation, heures silencieuses automatiques (${formatHour(prefs.quietHoursStart, false)} – ${formatHour(prefs.quietHoursEnd, false)})."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isEn) {
                                    "Android notification permission is off."
                                } else {
                                    "L'autorisation de notifications Android est désactivée."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = onRequestPermission,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("notif_request_permission_btn")
                            ) {
                                Text(if (isEn) "Allow" else "Autoriser")
                            }
                            TextButton(
                                onClick = {
                                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                    runCatching { context.startActivity(intent) }
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(if (isEn) "Android settings" else "Paramètres Android")
                            }
                        }
                    }
                }
            }

            // P0 — Sync & offline drafts
            NotificationToggleRow(
                title = if (isEn) "Sync & offline meal drafts" else "Synchro & brouillons hors ligne",
                subtitle = if (isEn) {
                    "Alerts if Health Connect pauses (>48h) or when queued offline meals can be estimated."
                } else {
                    "Alerte si Health Connect est en pause (>48 h) ou quand vos brouillons repas sont prêts."
                },
                checked = prefs.syncAndDraftsEnabled,
                onCheckedChange = { enabled ->
                    toggleWithPermission(enabled) { it.copy(syncAndDraftsEnabled = enabled) }
                },
                testTag = "notif_toggle_sync_drafts"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // P1 — IF-THEN rule reminder
            NotificationToggleRow(
                title = if (isEn) "IF-THEN habit cue" else "Rappel de votre règle SI-ALORS",
                subtitle = if (isEn) {
                    "One calm cue at your chosen time (auto-pauses after 7 ignored days)."
                } else {
                    "Un repère discret à l'heure choisie (pause auto après 7 j sans ouverture)."
                },
                checked = prefs.ifThenEnabled,
                onCheckedChange = { enabled ->
                    toggleWithPermission(enabled) { it.copy(ifThenEnabled = enabled) }
                },
                testTag = "notif_toggle_if_then"
            )
            if (prefs.ifThenEnabled) {
                HourSelectorRow(
                    hours = listOf(12, 17, 19, 20),
                    selectedHour = prefs.ifThenHour,
                    isEn = isEn,
                    tagPrefix = "notif_ifthen_hour",
                    onSelect = { h -> onUpdatePreferences { it.copy(ifThenHour = h) } }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // P1 — Evening gentle check-in
            NotificationToggleRow(
                title = if (isEn) "Quick evening check-in" else "Point rapide du soir",
                subtitle = if (isEn) {
                    "Only sent if nothing was logged today — 30 seconds, zero pressure."
                } else {
                    "Envoyé uniquement si la journée est vide — 30 s, sans pression."
                },
                checked = prefs.dailyCheckInEnabled,
                onCheckedChange = { enabled ->
                    toggleWithPermission(enabled) { it.copy(dailyCheckInEnabled = enabled) }
                },
                testTag = "notif_toggle_daily_checkin"
            )
            if (prefs.dailyCheckInEnabled) {
                HourSelectorRow(
                    hours = listOf(19, 20, 21),
                    selectedHour = prefs.dailyCheckInHour,
                    isEn = isEn,
                    tagPrefix = "notif_checkin_hour",
                    onSelect = { h -> onUpdatePreferences { it.copy(dailyCheckInHour = h) } }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // P1 — Adaptive 14-day TDEE recalibration (blocked in TCA Neutral Wellness Mode)
            NotificationToggleRow(
                title = if (isEn) "14-day adaptive trend" else "Recalibrage tendance 14 j",
                subtitle = if (neutralMode) {
                    if (isEn) "Automatically disabled in neutral wellness mode."
                    else "Désactivé automatiquement en mode bien-être neutre (TCA)."
                } else {
                    if (isEn) "Notifies (max once per 14 days) when your estimated budget can adjust."
                    else "Prévient (max 1 fois / 14 j) lorsque votre budget estimé peut s'ajuster."
                },
                checked = if (neutralMode) false else prefs.adaptiveTrendEnabled,
                enabled = !neutralMode,
                onCheckedChange = { enabled ->
                    toggleWithPermission(enabled) { it.copy(adaptiveTrendEnabled = enabled) }
                },
                testTag = "notif_toggle_adaptive_trend"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // P2 — Gentle afternoon hydration pause
            NotificationToggleRow(
                title = if (isEn) "Gentle hydration pause" else "Pause hydratation douce",
                subtitle = if (isEn) {
                    "Only if water is below 40% of your target, with a 1-tap +250 ml action."
                } else {
                    "Uniquement si < 40 % de votre repère d'eau, avec action rapide +250 ml."
                },
                checked = prefs.hydrationEnabled,
                onCheckedChange = { enabled ->
                    toggleWithPermission(enabled) { it.copy(hydrationEnabled = enabled) }
                },
                testTag = "notif_toggle_hydration"
            )
            if (prefs.hydrationEnabled) {
                HourSelectorRow(
                    hours = listOf(11, 15, 16),
                    selectedHour = prefs.hydrationHour,
                    isEn = isEn,
                    tagPrefix = "notif_hydration_hour",
                    onSelect = { h -> onUpdatePreferences { it.copy(hydrationHour = h) } }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // P2 — Weekly gentle review & AI Coach
            NotificationToggleRow(
                title = if (isEn) "Weekly review & AI Coach" else "Bilan hebdo & Coach IA",
                subtitle = if (isEn) {
                    "Sunday at 6:00 PM when you logged at least 2 days during the week."
                } else {
                    "Le dimanche à 18h si vous avez suivi au moins 2 jours dans la semaine."
                },
                checked = prefs.weeklyReviewEnabled,
                onCheckedChange = { enabled ->
                    toggleWithPermission(enabled) { it.copy(weeklyReviewEnabled = enabled) }
                },
                testTag = "notif_toggle_weekly_review"
            )
        }
    }
}

@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HourSelectorRow(
    hours: List<Int>,
    selectedHour: Int,
    isEn: Boolean,
    tagPrefix: String,
    onSelect: (Int) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        hours.forEach { hour ->
            FilterChip(
                selected = selectedHour == hour,
                onClick = { onSelect(hour) },
                label = {
                    Text(
                        text = formatHour(hour, isEn),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        softWrap = false
                    )
                },
                modifier = Modifier.testTag("${tagPrefix}_$hour")
            )
        }
    }
}

private fun formatHour(hour24: Int, isEn: Boolean): String = if (isEn) {
    val h12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    val suffix = if (hour24 >= 12) "PM" else "AM"
    "$h12 $suffix"
} else {
    "${hour24}h00"
}

/**
 * Non-intrusive In-App notification banners rendered on DashboardScreen:
 * - P0: Health Connect sync paused
 * - P1: 14-day Adaptive TDEE recalibration (suppressed in TCA mode)
 * - P2: Local backup reminder (>= 30 history days & no export in 60 days)
 */
@Composable
fun InAppNotificationBanners(
    state: InAppNotificationState,
    neutralMode: Boolean,
    onOpenHealthConnectSettings: () -> Unit,
    onOpenGoalsProfile: () -> Unit,
    onSnoozeAdaptive: () -> Unit,
    onOpenExportSettings: () -> Unit,
    onSnoozeBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val isEn = s.lang == AppLanguage.EN

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (state.showHealthConnectPausedBanner) {
            val copy = NotificationCopy.healthConnectPausedCopy(s.lang, state.healthConnectSourceLabel)
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inapp_hc_paused_banner")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SyncProblem,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = copy.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = copy.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = onOpenHealthConnectSettings,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("inapp_hc_paused_action")
                    ) {
                        Text(if (isEn) "Open Health Connect" else "Ouvrir Health Connect")
                    }
                }
            }
        }

        val adaptiveDelta = state.adaptiveRecalibrationDeltaKcal
        if (!neutralMode && adaptiveDelta != null) {
            val copy = NotificationCopy.adaptiveTrendCopy(
                lang = s.lang,
                windowDays = state.adaptiveWindowDays,
                deltaKcal = adaptiveDelta,
                neutralMode = false
            )
            if (copy != null) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inapp_adaptive_trend_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoGraph,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = copy.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = copy.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = onOpenGoalsProfile,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("inapp_adaptive_open_btn")
                            ) {
                                Text(if (isEn) "Review budget" else "Voir l'ajustement")
                            }
                            TextButton(
                                onClick = onSnoozeAdaptive,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(if (isEn) "Later" else "Plus tard")
                            }
                        }
                    }
                }
            }
        }

        if (state.showLocalBackupReminder) {
            val copy = NotificationCopy.localBackupCopy(s.lang, state.localHistoryDaysCount)
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inapp_local_backup_banner")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SaveAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = copy.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = copy.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onOpenExportSettings,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("inapp_backup_export_btn")
                        ) {
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(if (isEn) "Export copy" else "Exporter une copie")
                        }
                        TextButton(
                            onClick = onSnoozeBackup,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("inapp_backup_later_btn")
                        ) {
                            Text(if (isEn) "Later" else "Plus tard")
                        }
                    }
                }
            }
        }
    }
}
