package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import com.example.domain.LocaleFormatters
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.health.HealthConnectAvailability
import com.example.data.health.HealthConnectManager
import com.example.data.health.HealthConnectSyncState
import com.example.domain.AppLanguage
import com.example.domain.LocalAppStrings

/**
 * Discreet compact status strip displayed at the top of SuiviScreen.
 * Tap opens Health Connect details in Settings; refresh icon triggers immediate sync.
 */
@Composable
fun HealthConnectStatusPill(
    state: HealthConnectSyncState,
    onOpenDetails: () -> Unit,
    onRefreshNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val stepsUnit = if (s.lang == AppLanguage.EN) "steps" else "pas"
    val label = when {
        state.availability == HealthConnectAvailability.CHECKING -> s.hcChecking
        state.availability != HealthConnectAvailability.AVAILABLE -> s.hcUnavailable
        state.isSyncing -> s.hcSyncing
        state.isConnectedAndActive -> buildString {
            append(state.primaryStepSourceLabel ?: "Health Connect")
            state.lastSyncedTimeShort?.let { append(" • $it") }
        }
        state.permissionGranted -> s.hcPaused
        else -> s.hcConnectCta
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onOpenDetails)
                .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                .testTag("suivi_health_connect_pill"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = if (state.isConnectedAndActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (state.isConnectedAndActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.isConnectedAndActive && state.todaySteps > 0) {
                    Text(
                        text = "• ${state.todaySteps}\u00A0$stepsUnit",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (state.isConnectedAndActive) {
                IconButton(
                    onClick = onRefreshNow,
                    enabled = !state.isSyncing && !state.isBackfilling,
                    modifier = Modifier.testTag("suivi_health_connect_quick_refresh")
                ) {
                    if (state.isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = s.hcRefreshCd,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full technical Samsung Health / Health Connect card (lives in Settings).
 * Distinguishes permissionGranted, hasDataInWindow, hasHistoricalData, and lastSyncError,
 * never re-prompts permissions once granted, and offers opt-in 7-day / 30-day backfill.
 */
@Composable
fun SamsungHealthCard(
    state: HealthConnectSyncState,
    onRequestConnect: () -> Unit,
    onSyncNow: () -> Unit,
    onBackfillDays: (Int) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
    neutralMode: Boolean = false,
    onToggleWriteMeals: (Boolean) -> Unit = {},
    onToggleBackgroundSync: (Boolean) -> Unit = {},
    onRequestExtendedHistory: () -> Unit = {}
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val isEn = s.lang == AppLanguage.EN

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (isEn) "Health Connect (Activity & Weight)" else "Health Connect (Activité & Poids)",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    InfoTooltipIcon(termKey = "HEALTH_CONNECT")
                }
            }

            when (state.availability) {
                HealthConnectAvailability.CHECKING -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = s.hcChecking,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HealthConnectAvailability.UNAVAILABLE,
                HealthConnectAvailability.UPDATE_OR_INSTALL_REQUIRED -> {
                    Text(
                        text = state.unavailableReason ?: s.hcUnavailable,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (state.canInstallFromPlayStore) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(HealthConnectManager.buildInstallPlayStoreIntent(context))
                                }
                            },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.hcInstallPlayStore)
                        }
                    }
                }

                HealthConnectAvailability.AVAILABLE -> {
                    if (!state.permissionGranted) {
                        Text(
                            text = s.hcConnectDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        state.lastSyncError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Button(
                            onClick = onRequestConnect,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("connect_samsung_health_button")
                        ) {
                            Text(s.hcConnectCta)
                        }
                    } else if (!state.enabledByUser) {
                        Text(
                            text = s.hcAlreadyGrantedPaused,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onSyncNow,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reactivate_samsung_health_button")
                        ) {
                            Text(s.hcReactivateBtn)
                        }
                    } else {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = buildString {
                                        append(s.hcConnectedPrefix)
                                        state.lastSyncedTimeShort?.let { append(" • ${s.hcSyncedAt(it)}") }
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                state.primaryStepSourceLabel?.let { src ->
                                    Text(
                                        text = src,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        if (state.hasDataInWindow) {
                            val stepsUnit = if (isEn) "steps" else "pas"
                            val kcalUnit = if (isEn) "active kcal" else "kcal actives"
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${state.todaySteps}\u00A0$stepsUnit",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (!neutralMode) {
                                        Text(
                                            text = "${state.todayActiveKcal}\u00A0$kcalUnit",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    if (state.todayWorkoutMinutes > 0) {
                                        Text(
                                            text = "${state.todayWorkoutMinutes}\u00A0min",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.secondary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    state.todaySleepHours?.let { sleepH ->
                                        Text(
                                            text = "${LocaleFormatters.format1(sleepH, s.lang)}\u00A0h",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.tertiary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        } else if (!state.isSyncing && state.lastSyncError == null) {
                            Text(
                                text = s.hcNoDataToday,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (!state.hasHistoricalData && state.lastSyncedAtMs != null) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = s.hcHistoricalNotice,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        state.backfillSummary?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        state.lastSyncError?.let { err ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.fillMaxWidth().padding(10.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onSyncNow,
                                enabled = !state.isSyncing && !state.isBackfilling,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("refresh_samsung_health_button")
                            ) {
                                if (state.isSyncing) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(s.hcRefreshingBtn, maxLines = 1, softWrap = false)
                                } else {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(s.hcRefreshBtn, maxLines = 1, softWrap = false)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(HealthConnectManager.buildOpenHealthConnectSettingsIntent())
                                    }
                                },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.height(48.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = s.hcOpenSettingsCd, modifier = Modifier.size(18.dp))
                            }
                            OutlinedButton(
                                onClick = onDisconnect,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.height(48.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp)
                            ) {
                                Icon(Icons.Rounded.LinkOff, contentDescription = s.hcPauseCd, modifier = Modifier.size(18.dp))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onBackfillDays(7) },
                                enabled = !state.isBackfilling && !state.isSyncing,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("backfill_7d_button"),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                if (state.isBackfilling) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(s.hcImport7d, maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = { onBackfillDays(30) },
                                enabled = !state.isBackfilling && !state.isSyncing,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("backfill_30d_button"),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(s.hcImport30d, maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = onRequestExtendedHistory,
                                enabled = !state.isBackfilling && !state.isSyncing,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("backfill_90d_button"),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text(if (isEn) "90d" else "90 j", maxLines = 1, softWrap = false)
                            }
                        }

                        // Optional bidirectional meal write (NutritionRecord) + incremental background sync
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = if (isEn) "Export meals to Health Connect" else "Écrire les repas (NutritionRecord)",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        Text(
                                            text = if (isEn) "Optional bidirectional NutritionRecord sync" else "Écriture optionnelle vers Health Connect",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = state.writeNutritionEnabled,
                                        onCheckedChange = onToggleWriteMeals,
                                        modifier = Modifier.testTag("hc_write_nutrition_switch")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = if (isEn) "Background incremental sync" else "Synchro arrière-plan (WorkManager)",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        Text(
                                            text = if (isEn) "Periodic lightweight sync via ChangesToken" else "Mises à jour périodiques légères (ChangesToken)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = state.backgroundSyncEnabled,
                                        onCheckedChange = onToggleBackgroundSync,
                                        modifier = Modifier.testTag("hc_background_sync_switch")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
