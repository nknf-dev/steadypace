package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.health.HealthConnectSyncState
import com.example.domain.ActivityDataSource
import com.example.domain.LocalAppStrings
import com.example.domain.LocaleFormatters
import com.example.domain.label
import com.example.ui.EquilibreUiState
import com.example.ui.components.BodyMetricHistoryItem
import com.example.ui.components.EditWeightEntryDialog
import com.example.ui.components.EditorialThinSlider
import com.example.ui.components.HealthConnectStatusPill
import com.example.ui.components.InfoTooltipIcon
import com.example.ui.components.StatusDotText
import com.example.ui.components.WeightAndWaistTrackingCard
import com.example.ui.components.formatEpochDayShort
import com.example.ui.currentEpochDay
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Decluttered "Suivi / Track" tab (Daily tracking):
 * - DatePickerDialog on tapping the date header
 * - Weight & waist, sleek thin Sleep slider (+ direct -250/+250 ml hydration controls),
 *   Activity Journal with explicit Health Connect vs Manual duplicate-protection note,
 *   and collapsed Mood/Hunger/Stress accordion.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SuiviScreen(
    uiState: EquilibreUiState,
    healthConnectState: HealthConnectSyncState,
    onChangeDate: (Long) -> Unit,
    onSelectEpochDay: (Long) -> Unit,
    onAddWaterDelta: (Int) -> Unit,
    onUpdateSleep: (Double) -> Unit,
    onUpdateSteps: (Int) -> Unit,
    onUpdateActivity: (Boolean, Int) -> Unit,
    onUpdateMoodHungerStress: (Int?, Int?, Int?) -> Unit,
    onAddWeight: (Double, Double?, String) -> Unit,
    onUpdateWeight: (Long, Double, String) -> Unit,
    onDeleteWeight: (Long) -> Unit,
    onAddWaist: (Double) -> Unit,
    onUpdateWaist: (Long, Double) -> Unit,
    onDeleteWaist: (Long) -> Unit,
    onSyncSamsungHealthNow: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val profile = uiState.profile ?: return
    val adaptive = uiState.adaptiveTdee ?: return
    val s = LocalAppStrings.current
    val log = uiState.selectedDayLog
    val isToday = uiState.selectedDateEpochDay == currentEpochDay()
    val neutralMode = profile.neutralWellnessMode

    var wellbeingExpanded by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var editingWeightItem by remember { mutableStateOf<BodyMetricHistoryItem?>(null) }

    var sleepVal by remember(log.dateEpochDay, log.sleepHours) {
        mutableDoubleStateOf(log.sleepHours ?: 7.5)
    }
    var stepsText by remember(log.dateEpochDay, log.steps) {
        mutableStateOf(if (log.steps > 0) log.steps.toString() else "")
    }
    var cardioText by remember(log.dateEpochDay, log.cardioMinutes) {
        mutableStateOf(if (log.cardioMinutes > 0) log.cardioMinutes.toString() else "")
    }
    var weightText by remember(profile.currentWeightKg, s.lang) {
        mutableStateOf(
            LocaleFormatters.format1(
                uiState.smoothedWeights.lastOrNull()?.rawWeightKg ?: profile.currentWeightKg,
                s.lang
            )
        )
    }
    var waistText by remember { mutableStateOf("") }
    var retentionTag by remember(s.lang) { mutableStateOf(s.tagNone) }
    val retentionTags = remember(profile.showMenstrualCycleContext, s.lang) {
        buildList {
            add(s.tagNone)
            add(s.tagSaltyMeal)
            add(s.tagIntenseWorkout)
            if (profile.showMenstrualCycleContext) {
                add(s.tagMenstrualCycle)
            }
            add(s.tagShortSleep)
        }
    }
    val bodyMetricHistoryItems = uiState.bodyMetricHistory

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header + Date selector with DatePickerDialog
        item {
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onChangeDate(-1) }) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = s.prevDayCd)
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { showDatePicker = true }
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("tracking_date_picker_trigger")
                ) {
                    Text(text = s.trackingTitle, style = MaterialTheme.typography.titleLarge)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isToday) s.today else formatEpochDayShort(uiState.selectedDateEpochDay, s.lang),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = s.pickDateCd,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                IconButton(onClick = { onChangeDate(1) }, enabled = !isToday) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = s.nextDayCd)
                }
            }
        }

        // Discreet Health Connect Status Pill
        item {
            HealthConnectStatusPill(
                state = healthConnectState,
                onOpenDetails = onOpenSettings,
                onRefreshNow = onSyncSamsungHealthNow,
                modifier = Modifier.widthIn(max = 680.dp)
            )
        }

        // 1. Side-by-side Weight (kg) & Waist (cm) Card (hidden in TCA Neutral Wellness Mode)
        if (!neutralMode) {
            item {
                WeightAndWaistTrackingCard(
                    weightText = weightText,
                    onWeightTextChange = { weightText = it },
                    waistText = waistText,
                    onWaistTextChange = { waistText = it },
                    retentionTags = retentionTags,
                    selectedRetentionTag = retentionTag,
                    onSelectRetentionTag = { retentionTag = it },
                    onSave = { w, waist ->
                        if (w != null) {
                            onAddWeight(w, null, if (retentionTag == s.tagNone) "" else retentionTag)
                            if (waist != null) {
                                onAddWaist(waist)
                            }
                            waistText = ""
                        } else if (waist != null) {
                            onAddWaist(waist)
                            waistText = ""
                        }
                    },
                    entries = bodyMetricHistoryItems,
                    onEditEntry = { editingWeightItem = it },
                    onDeleteEntry = { item ->
                        item.weightId?.let(onDeleteWeight)
                        item.waistId?.let(onDeleteWaist)
                    }
                )
            }
        } else {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = s.neutralTrackingNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            // 2. Dense Sleep (EditorialThinSlider) + compact Hydration correction
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(s.sleepTitle, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${LocaleFormatters.format1(sleepVal, s.lang)}\u00A0h",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        EditorialThinSlider(
                            value = sleepVal.toFloat(),
                            onValueChange = { raw ->
                                sleepVal = ((raw * 2f).roundToInt() / 2.0).coerceIn(3.5, 11.0)
                            },
                            onValueChangeFinished = { onUpdateSleep(sleepVal) },
                            valueRange = 3.5f..11f,
                            tickCount = 8,
                            activeColor = MaterialTheme.colorScheme.primary,
                            contentDesc = "${s.sleepTitle}: ${LocaleFormatters.format1(sleepVal, s.lang)} h"
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        val selectedWaterMl = uiState.hydrationMlFor(uiState.selectedDateEpochDay)
                        val waterGoalMl = uiState.hydrationGoalMl
                        val waterProgress = (selectedWaterMl.toFloat() / waterGoalMl.coerceAtLeast(1)).coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = s.hydrationLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "$selectedWaterMl / $waterGoalMl\u00A0ml",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.testTag("suivi_hydration_value")
                                )
                            }

                            LinearProgressIndicator(
                                progress = { waterProgress },
                                color = MaterialTheme.colorScheme.tertiary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(MaterialTheme.shapes.small)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onAddWaterDelta(-250) },
                                    enabled = selectedWaterMl > 0,
                                    shape = MaterialTheme.shapes.medium,
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("suivi_water_minus_250_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Remove,
                                        contentDescription = s.removeWaterCd,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "250\u00A0ml",
                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { onAddWaterDelta(250) },
                                    shape = MaterialTheme.shapes.medium,
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("suivi_water_plus_250_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = s.addWaterCd,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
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
                }
            }

            // 3. Activity Journal with Source Indicator + Duplicate-Merge Rule Note
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(s.activityJournalTitle, style = MaterialTheme.typography.titleMedium)
                                InfoTooltipIcon(termKey = "NEAT")
                            }
                            val isHcSource = log.activitySource == ActivityDataSource.HEALTH_CONNECT
                            StatusDotText(
                                text = log.activitySource.label(s.lang),
                                dotColor = if (isHcSource) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textColor = if (isHcSource) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (!neutralMode) {
                            val impactNote = if (log.activeCaloriesBurned > 0) {
                                s.activeKcalDetectedNote(log.activeCaloriesBurned)
                            } else {
                                s.tdeeIntegratedNote(adaptive.estimatedTdeeKcal)
                            }
                            Text(
                                text = impactNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = s.activityMergeRuleNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                        )

                        if (log.steps == 0 && log.cardioMinutes == 0 && !log.resistanceTrainingDone) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth().testTag("suivi_zero_steps_hint")
                            ) {
                                Text(
                                    text = s.zeroStepsEmptyHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = stepsText,
                                onValueChange = {
                                    stepsText = it.filter { c -> c.isDigit() }.take(6)
                                    onUpdateSteps(stepsText.toIntOrNull() ?: 0)
                                },
                                label = { Text(s.dailyStepsLabel) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = cardioText,
                                onValueChange = {
                                    cardioText = it.filter { c -> c.isDigit() }.take(3)
                                    onUpdateActivity(log.resistanceTrainingDone, cardioText.toIntOrNull() ?: 0)
                                },
                                label = { Text(s.cardioMinLabel) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(s.strengthTrainingTitle, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = s.strengthTrainingSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = log.resistanceTrainingDone,
                                onCheckedChange = { onUpdateActivity(it, log.cardioMinutes) }
                            )
                        }
                    }
                }
            }

            // 4. Mood / Hunger / Stress — Collapsible Accordion (closed by default)
            item {
                val summaryLine = buildString {
                    val parts = mutableListOf<String>()
                    log.moodScore?.let { parts.add("${s.moodLabel} $it/5") }
                    log.hungerScore?.let { parts.add("${s.hungerLabel} $it/5") }
                    log.stressScore?.let { parts.add("${s.stressLabel} $it/5") }
                    append(if (parts.isEmpty()) s.wellbeingEmptyHint else parts.joinToString(" • "))
                }
                Card(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { wellbeingExpanded = !wellbeingExpanded }
                                .padding(horizontal = 18.dp, vertical = 14.dp)
                                .testTag("wellbeing_accordion_header"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(s.wellbeingTitle, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = summaryLine,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = if (wellbeingExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (wellbeingExpanded) s.collapseWellbeingCd else s.expandWellbeingCd,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AnimatedVisibility(visible = wellbeingExpanded) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                ScaleSelectorRow(s.moodLabel, log.moodScore) { onUpdateMoodHungerStress(it, null, null) }
                                ScaleSelectorRow(s.hungerLabel, log.hungerScore) { onUpdateMoodHungerStress(null, it, null) }
                                ScaleSelectorRow(s.stressLabel, log.stressScore) { onUpdateMoodHungerStress(null, null, it) }
                            }
                        }
                    }
                }
            }
    }

    if (showDatePicker) {
        val todayDay = currentEpochDay()
        val initialMillis = uiState.selectedDateEpochDay * TimeUnit.DAYS.toMillis(1)
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis / TimeUnit.DAYS.toMillis(1) <= todayDay
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            onSelectEpochDay(millis / TimeUnit.DAYS.toMillis(1))
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(s.understood)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(s.cancel)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    editingWeightItem?.let { item ->
        EditWeightEntryDialog(
            entry = item,
            retentionTags = retentionTags,
            noneTagLabel = s.tagNone,
            onDismiss = { editingWeightItem = null },
            onConfirm = { newWeight, newWaist, newNote ->
                if (item.weightId != null && newWeight != null) {
                    onUpdateWeight(item.weightId, newWeight, newNote)
                }
                if (item.waistId != null && newWaist != null) {
                    onUpdateWaist(item.waistId, newWaist)
                }
                editingWeightItem = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScaleSelectorRow(
    label: String,
    selected: Int?,
    onSelect: (Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            (1..5).forEach { score ->
                FilterChip(
                    selected = selected == score,
                    onClick = { onSelect(score) },
                    label = { Text("$score") }
                )
            }
        }
    }
}
