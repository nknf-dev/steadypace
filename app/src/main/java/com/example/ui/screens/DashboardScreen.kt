package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalDrink
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.health.HealthConnectSyncState
import com.example.domain.AppLanguage
import com.example.domain.ChecklistResolutionSource
import com.example.domain.LocalAppStrings
import com.example.domain.LocaleFormatters
import com.example.domain.ResolvedChecklistItem
import com.example.domain.label
import com.example.notifications.InAppNotificationState
import com.example.ui.EquilibreUiState
import com.example.ui.components.IfThenTemplates
import com.example.ui.components.InAppNotificationBanners
import com.example.ui.components.InfoTooltipIcon
import com.example.ui.components.SafetyBannerCard
import com.example.ui.components.StatusDotText
import com.example.ui.components.WeightTrendChart
import com.example.ui.currentEpochDay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Editorial Dark Home + Trends + Auto-linked Daily Checklist screen.
 * Borderless tonal elevation, crisp tabular numerals, non-truncating Hydration block,
 * optional pinned IF-THEN anchor, and strict transversal TCA Neutral Wellness Mode.
 */
@Composable
fun DashboardScreen(
    uiState: EquilibreUiState,
    healthConnectState: HealthConnectSyncState,
    onQuickAddWater: () -> Unit,
    onToggleChecklistHabit: (ResolvedChecklistItem) -> Unit,
    onSelectTrendWindow: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGoalsProfile: () -> Unit,
    onUpdateIfThenRule: (String) -> Unit,
    onRefreshSamsungHealth: () -> Unit,
    inAppNotificationState: InAppNotificationState = InAppNotificationState(),
    onSnoozeAdaptiveBanner: () -> Unit = {},
    onSnoozeBackupBanner: () -> Unit = {}
) {
    val profile = uiState.profile ?: return
    val adaptive = uiState.adaptiveTdee ?: return
    val plateau = uiState.plateauAnalysis
    val s = LocalAppStrings.current
    val neutralMode = profile.neutralWellnessMode
    var ifThenMenuExpanded by remember { mutableStateOf(false) }
    var showCustomIfThenDialog by remember { mutableStateOf(false) }
    var customIfThenDraft by remember(profile.ifThenPlan) { mutableStateOf(profile.ifThenPlan) }

    val today = currentEpochDay()
    val todayKcal = uiState.todayMeals.sumOf { it.caloriesKcal }
    val todayProtein = uiState.todayMeals.sumOf { it.proteinG }.roundToInt()
    val todayFiber = uiState.todayMeals.sumOf { it.fiberG }.roundToInt()
    val todayWater = uiState.hydrationMlFor(today)
    val waterGoalMl = uiState.hydrationGoalMl
    val todaySteps = uiState.todayLog.steps
    val activeBurned = uiState.todayLog.activeCaloriesBurned

    val targetKcal = adaptive.recommendedTargetKcal
    val remainingKcal = targetKcal - todayKcal
    val calorieProgress = (todayKcal.toFloat() / targetKcal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val waterProgress = (todayWater.toFloat() / waterGoalMl.coerceAtLeast(1)).coerceIn(0f, 1f)

    val checklistItems = uiState.resolvedChecklist
    val completedChecklistCount = checklistItems.count { it.checked }

    val trendStartDay = today - uiState.selectedTrendWindowDays.toLong() + 1L
    val windowWeights = remember(uiState.smoothedWeights, uiState.selectedTrendWindowDays) {
        uiState.smoothedWeights.filter { it.dateEpochDay >= trendStartDay }
    }

    val daySuffix = if (s.lang == AppLanguage.EN) "d" else "j"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Minimal Greeting Header + Settings Action
        item {
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val trimmedName = profile.displayName.trim()
                    Text(
                        text = if (trimmedName.isNotEmpty()) "${s.greetingPrefix}, $trimmedName" else s.greetingPrefix,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (neutralMode) {
                        StatusDotText(
                            text = s.neutralWellnessBadge,
                            dotColor = MaterialTheme.colorScheme.secondary,
                            textColor = MaterialTheme.colorScheme.secondary
                        )
                    } else if (healthConnectState.isConnectedAndActive) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onRefreshSamsungHealth() }
                                .padding(horizontal = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = buildString {
                                    append(healthConnectState.primaryStepSourceLabel ?: "Health Connect")
                                    healthConnectState.lastSyncedTimeShort?.let { append(" • $it") }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("home_open_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = s.settingsCd
                    )
                }
            }
        }

        // Safety alerts
        items(uiState.safetyAlerts.size) { idx ->
            SafetyBannerCard(
                alert = uiState.safetyAlerts[idx],
                modifier = Modifier.widthIn(max = 680.dp)
            )
        }

        // Non-intrusive In-App banners (Health Connect paused, Adaptive 14d recalibration, Local backup)
        val hasInAppBanner = inAppNotificationState.showHealthConnectPausedBanner ||
            (!neutralMode && inAppNotificationState.adaptiveRecalibrationDeltaKcal != null) ||
            inAppNotificationState.showLocalBackupReminder
        if (hasInAppBanner) {
            item {
                InAppNotificationBanners(
                    state = inAppNotificationState,
                    neutralMode = neutralMode,
                    onOpenHealthConnectSettings = onOpenSettings,
                    onOpenGoalsProfile = onOpenGoalsProfile,
                    onSnoozeAdaptive = onSnoozeAdaptiveBanner,
                    onOpenExportSettings = onOpenSettings,
                    onSnoozeBackup = onSnoozeBackupBanner
                )
            }
        }

        // Compact Personal Goals Summary Card (tap opens Goals & Profile screen)
        item {
            val kcalUnit = if (s.lang == AppLanguage.EN) "kcal/d" else "kcal/j"
            Card(
                onClick = onOpenGoalsProfile,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .testTag("home_goals_summary_card"),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                imageVector = Icons.Rounded.Flag,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = s.goalsSummaryTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = s.goalsSummaryEditLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = s.goalsSummaryOpenCd,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (!neutralMode) {
                        val deficitStr = if (adaptive.plannedDeficitKcal == 0) {
                            "0\u00A0kcal"
                        } else {
                            "-${adaptive.plannedDeficitKcal}\u00A0kcal"
                        }
                        Text(
                            text = "${adaptive.recommendedTargetKcal}\u00A0$kcalUnit • ${s.deficitLabel} $deficitStr",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = "${s.proteinLabel} ${adaptive.proteinTargetG}\u00A0g • ${s.fiberLabel} ${adaptive.fiberTargetG}\u00A0g • ${adaptive.waterTargetMl}\u00A0ml",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = "${profile.activityLevel.label(s.lang)} • ${s.workoutsPerWeek(profile.weeklyWorkoutSessions)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Compact SI-ALORS Behavioral Rule Dropdown Selector
        item {
            val presets = remember(s.lang) { IfThenTemplates.presetsFor(s.lang) }
            val activeRule = profile.ifThenPlan.trim()
            val matchedPreset = presets.firstOrNull { it.fullRule == activeRule }

            Card(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable { ifThenMenuExpanded = true }
                            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
                            .testTag("home_ifthen_dropdown"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Psychology,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = matchedPreset?.let { "${s.pinnedRuleTitle} · ${it.shortTitle}" }
                                    ?: s.pinnedRuleTitle,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeRule.ifBlank { s.ifThenDropdownEmpty },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (activeRule.isBlank()) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        InfoTooltipIcon(termKey = "SI_ALORS")
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = s.ifThenSelectRuleCd,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 6.dp).size(22.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = ifThenMenuExpanded,
                        onDismissRequest = { ifThenMenuExpanded = false },
                        modifier = Modifier.widthIn(max = 360.dp)
                    ) {
                        presets.forEach { preset ->
                            val isSelected = activeRule == preset.fullRule
                            DropdownMenuItem(
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = preset.shortTitle,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = preset.fullRule,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    ifThenMenuExpanded = false
                                    onUpdateIfThenRule(preset.fullRule)
                                }
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = s.ifThenCustomOption,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                ifThenMenuExpanded = false
                                customIfThenDraft = profile.ifThenPlan
                                showCustomIfThenDialog = true
                            },
                            modifier = Modifier.testTag("home_ifthen_custom_option")
                        )
                    }
                }
            }
        }

        // 1. TOP: Essential Daily Energy / Wellness Summary
        item {
            Card(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!neutralMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (remainingKcal >= 0) s.kcalRemaining else s.kcalOverToday,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${abs(remainingKcal)}\u00A0kcal",
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = if (remainingKcal >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "$todayKcal / $targetKcal",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = s.dailyKcalGoal,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { calorieProgress },
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.small)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = s.wellnessTodayTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = s.mealsLoggedCount(uiState.todayMeals.size),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactStatPill(
                            label = s.proteinLabel,
                            value = "$todayProtein / ${adaptive.proteinTargetG}\u00A0g",
                            modifier = Modifier.weight(1f)
                        )
                        CompactStatPill(
                            label = s.fiberLabel,
                            value = "$todayFiber / ${adaptive.fiberTargetG}\u00A0g",
                            modifier = Modifier.weight(1f)
                        )
                        if (!neutralMode && activeBurned > 0) {
                            CompactStatPill(
                                label = s.activeLabel,
                                value = "$activeBurned\u00A0kcal",
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            CompactStatPill(
                                label = s.stepsLabel,
                                value = "$todaySteps",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 2. TOP: Direct Hydration Block — stacked title + value to prevent "Hydratati..." truncation
        item {
            Card(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalDrink,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(10.dp).size(22.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = s.hydrationLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "$todayWater / $waterGoalMl\u00A0ml",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        LinearProgressIndicator(
                            progress = { waterProgress },
                            color = MaterialTheme.colorScheme.tertiary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.small)
                        )
                    }
                    FilledTonalButton(
                        onClick = onQuickAddWater,
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(48.dp).testTag("dashboard_quick_water_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = s.addWaterCd, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "250\u00A0ml",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 3. CENTER: Auto-linked Daily Checklist with calm typographic status (no contradictory "Ignoré")
        item {
            Card(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.checklistTitle,
                            style = MaterialTheme.typography.titleMedium
                        )
                        val allDone = checklistItems.isNotEmpty() && completedChecklistCount == checklistItems.size
                        StatusDotText(
                            text = "$completedChecklistCount / ${checklistItems.size}",
                            dotColor = if (allDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            textColor = if (allDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    checklistItems.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onToggleChecklistHabit(item) }
                                .padding(vertical = 10.dp, horizontal = 4.dp)
                                .testTag("checklist_item_${item.habit.name.lowercase()}"),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (item.checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = if (item.checked) s.checklistCompletedCd else s.checklistPendingCd,
                                tint = if (item.checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = item.habit.label(s.lang),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    color = if (item.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = item.progressHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val statusLabel = when {
                                item.checked && item.source == ChecklistResolutionSource.AUTO -> s.checklistAuto
                                item.source == ChecklistResolutionSource.MANUAL_CHECKED -> s.checklistManual
                                else -> null
                            }
                            if (statusLabel != null) {
                                StatusDotText(
                                    text = statusLabel,
                                    dotColor = if (item.source == ChecklistResolutionSource.AUTO) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    textColor = if (item.source == ChecklistResolutionSource.AUTO) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                        if (idx < checklistItems.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            }
        }

        // 4. BOTTOM: Compact Trends Preview (7 / 30 days) — Hidden completely in TCA Neutral Wellness Mode
        if (!neutralMode) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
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
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.TrendingDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = s.trendsTitle,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                InfoTooltipIcon(termKey = "EMA")
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(7, 30).forEach { days ->
                                    FilterChip(
                                        selected = uiState.selectedTrendWindowDays == days,
                                        onClick = { onSelectTrendWindow(days) },
                                        label = { Text("$days\u00A0$daySuffix", maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("home_trend_window_$days")
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val deltaStr = plateau?.emaDeltaKg?.let { d ->
                                val sign = if (d > 0) "+" else ""
                                "$sign${LocaleFormatters.format1(d, s.lang)}\u00A0kg"
                            } ?: "${windowWeights.size}/2\u00A0pts"

                            val adherenceStr = plateau?.adherencePercent?.let { "$it\u00A0%" }
                                ?: if (uiState.todayMeals.isNotEmpty()) s.day1Label else s.pendingLabel

                            CompactStatPill(
                                label = s.deltaEmaLabel,
                                value = deltaStr,
                                modifier = Modifier.weight(1f)
                            )
                            CompactStatPill(
                                label = s.adherenceLabel,
                                value = adherenceStr,
                                modifier = Modifier.weight(1f)
                            )
                            CompactStatPill(
                                label = "TDEE",
                                value = "${adaptive.estimatedTdeeKcal}\u00A0kcal",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text(
                            text = s.dashboardUncertaintySummary(
                                tdeeLow = adaptive.uncertaintyLowKcal,
                                tdeeHigh = adaptive.uncertaintyHighKcal,
                                tdeeMarginPct = adaptive.uncertaintyPercent,
                                bmrLow = adaptive.bmrEstimate.lowKcal,
                                bmrHigh = adaptive.bmrEstimate.highKcal
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("home_tdee_uncertainty_range")
                        )

                        WeightTrendChart(points = windowWeights)

                        if (plateau?.isPlateauDetected == true) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = s.plateauBanner,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    InfoTooltipIcon(
                                        termKey = "PLATEAU",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomIfThenDialog) {
        AlertDialog(
            onDismissRequest = { showCustomIfThenDialog = false },
            title = { Text(s.ifThenCustomDialogTitle, style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = customIfThenDraft,
                    onValueChange = { customIfThenDraft = it },
                    label = { Text(s.ifThenInputLabel) },
                    minLines = 3,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("home_ifthen_custom_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateIfThenRule(customIfThenDraft)
                        showCustomIfThenDialog = false
                    },
                    modifier = Modifier.testTag("home_ifthen_custom_save")
                ) {
                    Text(s.ifThenSaveBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomIfThenDialog = false }) {
                    Text(s.cancel)
                }
            }
        )
    }
}

@Composable
private fun CompactStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
