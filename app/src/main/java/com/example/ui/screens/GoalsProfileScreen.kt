package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ActivityLevel
import com.example.domain.DietaryPreference
import com.example.domain.GoalType
import com.example.domain.LocalAppStrings
import com.example.domain.LocaleFormatters
import com.example.domain.ScientificEngine
import com.example.domain.UserProfile
import com.example.domain.label
import com.example.ui.EquilibreUiState
import com.example.ui.components.ActivitySlidersCard
import com.example.ui.components.EnergyDeficitSliderCard
import com.example.ui.components.InfoTooltipIcon

/**
 * Dedicated "Objectifs & Profil / Goals & Profile" view opened from the Home summary card:
 * - Energy goal slider (deficit & pace, hidden in TCA Neutral Wellness Mode)
 * - Activity level (NEAT) & weekly workout sessions sliders
 * - Macros, hydration, steps benchmarks & dietary preference selector
 * - Wellness & Personalization toggles (TCA Neutral Wellness Mode & conditional Menstrual Cycle)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoalsProfileScreen(
    uiState: EquilibreUiState,
    onBack: () -> Unit,
    onUpdateDeficitSlider: (Int) -> Unit,
    onUpdateActivitySliders: (ActivityLevel, Int) -> Unit,
    onUpdateProfile: (UserProfile) -> Unit,
    onSetShowMenstrualCycle: (Boolean) -> Unit
) {
    val profile = uiState.profile ?: return
    val adaptive = uiState.adaptiveTdee
    val s = LocalAppStrings.current
    val neutralMode = profile.neutralWellnessMode
    var showTcaDisableConfirmDialog by remember { mutableStateOf(false) }

    val bmi = ScientificEngine.calculateBmi(
        uiState.smoothedWeights.lastOrNull()?.emaWeightKg ?: profile.currentWeightKg,
        profile.heightCm
    )

    BackHandler(onBack = onBack)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header with Back Button + Profile Baseline Summary
        item {
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("goals_profile_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.back)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = s.goalsProfileTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (neutralMode) {
                                s.settingsProfileSubNeutral(profile.displayName, profile.age)
                            } else {
                                s.settingsProfileSubStandard(
                                    profile.displayName,
                                    profile.age,
                                    profile.heightCm.toInt(),
                                    LocaleFormatters.format1(bmi, s.lang)
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (!neutralMode) {
                            InfoTooltipIcon(termKey = "IMC")
                        }
                    }
                }
            }
        }

        // 1. Energy Goal Slider & EBM Uncertainty Ranges (hidden in TCA Neutral Wellness Mode)
        if (adaptive != null && !neutralMode) {
            item {
                EnergyDeficitSliderCard(
                    currentDeficitKcal = profile.customDeficitKcal,
                    adaptive = adaptive,
                    onDeficitChanged = onUpdateDeficitSlider,
                    modifier = Modifier.widthIn(max = 680.dp)
                )
            }
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .testTag("goals_ebm_uncertainty_card"),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = s.ebmUncertaintyCardTitle,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UncertaintyRangeTile(
                                label = s.bmrShortLabel,
                                centerValue = "${adaptive.bmrEstimate.bmrKcal}\u00A0kcal",
                                rangeLine = s.uncertaintyRangeLine(
                                    lowKcal = adaptive.bmrEstimate.lowKcal,
                                    highKcal = adaptive.bmrEstimate.highKcal,
                                    marginPct = adaptive.bmrEstimate.marginPercent
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            UncertaintyRangeTile(
                                label = s.tdeeEstimateLabel,
                                centerValue = "${adaptive.estimatedTdeeKcal}\u00A0kcal",
                                rangeLine = s.uncertaintyRangeLine(
                                    lowKcal = adaptive.uncertaintyLowKcal,
                                    highKcal = adaptive.uncertaintyHighKcal,
                                    marginPct = adaptive.uncertaintyPercent
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = adaptive.methodExplanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2. Physical Activity (NEAT) & Weekly Workouts Sliders
        if (adaptive != null) {
            item {
                ActivitySlidersCard(
                    currentActivityLevel = profile.activityLevel,
                    currentWeeklyWorkouts = profile.weeklyWorkoutSessions,
                    estimatedTdeeKcal = adaptive.estimatedTdeeKcal,
                    recommendedTargetKcal = adaptive.recommendedTargetKcal,
                    onActivityUpdated = onUpdateActivitySliders,
                    neutralMode = neutralMode,
                    modifier = Modifier.widthIn(max = 680.dp)
                )
            }
        }

        // 3. Macros, Hydration, Steps & Dietary Preference Card
        if (adaptive != null) {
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Restaurant, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(s.goalsMacrosCardTitle, style = MaterialTheme.typography.titleMedium)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GoalBenchmarkChip(
                                label = s.proteinLabel,
                                value = "${adaptive.proteinTargetG}\u00A0g",
                                modifier = Modifier.weight(1f)
                            )
                            GoalBenchmarkChip(
                                label = s.fiberLabel,
                                value = "${adaptive.fiberTargetG}\u00A0g",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GoalBenchmarkChip(
                                label = s.hydrationLabel,
                                value = "${adaptive.waterTargetMl}\u00A0ml",
                                modifier = Modifier.weight(1f)
                            )
                            GoalBenchmarkChip(
                                label = s.goalsStepsTargetLabel,
                                value = "${adaptive.stepsTarget}",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text(
                            text = s.goalsMacrosCardSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        Text(
                            text = s.onboardingDietTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DietaryPreference.entries.forEach { pref ->
                                FilterChip(
                                    selected = profile.dietaryPreference == pref,
                                    onClick = { onUpdateProfile(profile.copy(dietaryPreference = pref)) },
                                    label = { Text(pref.label(s.lang)) },
                                    modifier = Modifier.testTag("goals_diet_${pref.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Wellness & Personalization Toggles (TCA Neutral Wellness Mode & Menstrual Cycle)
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(s.wellnessPersonalizationTitle, style = MaterialTheme.typography.titleMedium)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(s.tcaSwitchTitle, style = MaterialTheme.typography.titleSmall)
                                InfoTooltipIcon(termKey = "TCA")
                            }
                            Text(
                                text = s.tcaSwitchSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = neutralMode,
                            onCheckedChange = { enabled ->
                                if (!enabled && profile.hasEatingDisorderHistory) {
                                    showTcaDisableConfirmDialog = true
                                } else {
                                    onUpdateProfile(
                                        profile.copy(
                                            neutralWellnessMode = enabled,
                                            // Never erase hasEatingDisorderHistory when toggling neutral mode
                                            hasEatingDisorderHistory = profile.hasEatingDisorderHistory,
                                            goalType = if (enabled) GoalType.WELLNESS_NEUTRAL else GoalType.GENTLE_LOSS
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.testTag("profile_neutral_mode_switch")
                        )
                    }

                    if (profile.hasEatingDisorderHistory && !neutralMode) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tca_history_preserved_reminder"),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = s.tcaHistoryPreservedReminder,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(s.menstrualSwitchTitle, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = s.menstrualSwitchSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = profile.showMenstrualCycleContext,
                            onCheckedChange = onSetShowMenstrualCycle,
                            modifier = Modifier.testTag("settings_menstrual_cycle_switch")
                        )
                    }
                }
            }
        }
    }

    if (showTcaDisableConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showTcaDisableConfirmDialog = false },
            title = { Text(s.tcaDisableDialogTitle) },
            text = {
                Text(
                    text = s.tcaDisableDialogBody,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showTcaDisableConfirmDialog = false
                        onUpdateProfile(
                            profile.copy(
                                neutralWellnessMode = false,
                                // Explicitly preserve ED history flag for ongoing safety reminders
                                hasEatingDisorderHistory = true,
                                goalType = GoalType.GENTLE_LOSS
                            )
                        )
                    },
                    modifier = Modifier.testTag("tca_disable_confirm_button")
                ) {
                    Text(s.tcaDisableConfirmBtn)
                }
            },
            dismissButton = {
                Button(
                    onClick = { showTcaDisableConfirmDialog = false },
                    modifier = Modifier.testTag("tca_disable_keep_neutral_button")
                ) {
                    Text(s.tcaDisableKeepNeutralBtn)
                }
            }
        )
    }
}

@Composable
private fun GoalBenchmarkChip(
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
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun UncertaintyRangeTile(
    label: String,
    centerValue: String,
    rangeLine: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = centerValue,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = rangeLine,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
