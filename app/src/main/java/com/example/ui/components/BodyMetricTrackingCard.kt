package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.LocalAppStrings
import com.example.domain.LocaleFormatters

data class BodyMetricHistoryItem(
    val key: String,
    val weightId: Long? = null,
    val waistId: Long? = null,
    val dateEpochDay: Long,
    val weightKg: Double? = null,
    val waistCm: Double? = null,
    val note: String = ""
)

/**
 * Fixed-geometry numeric input cell for side-by-side metrics (e.g. Weight & Waist).
 * Uses a single-line external label + fixed 56.dp OutlinedTextField with a persistent
 * trailing unit so paired cells always keep identical width, height, and visual format
 * whether empty or filled.
 */
@Composable
fun FixedMetricInputCell(
    label: String,
    unitLabel: String,
    value: String,
    onValueChange: (String) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    maxLength: Int = 6,
    keyboardType: KeyboardType = KeyboardType.Decimal,
    placeholderText: String = "—"
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        OutlinedTextField(
            value = value,
            onValueChange = { raw ->
                val filtered = if (keyboardType == KeyboardType.Number) {
                    raw.filter { c -> c.isDigit() }
                } else {
                    raw.filter { c -> c.isDigit() || c == '.' || c == ',' }
                }
                onValueChange(filtered.take(maxLength))
            },
            placeholder = {
                Text(
                    text = placeholderText,
                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    maxLines = 1,
                    softWrap = false
                )
            },
            trailingIcon = if (unitLabel.isNotBlank()) {
                {
                    Text(
                        text = unitLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            } else null,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag(testTag)
        )
    }
}

/**
 * Unified Weight & Waist tracking card with side-by-side fixed-geometry cells
 * (identical width, fixed 56.dp height, identical format whether empty or filled)
 * and a reserved-height history zone with Edit/Delete actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeightAndWaistTrackingCard(
    weightText: String,
    onWeightTextChange: (String) -> Unit,
    waistText: String,
    onWaistTextChange: (String) -> Unit,
    retentionTags: List<String>,
    selectedRetentionTag: String,
    onSelectRetentionTag: (String) -> Unit,
    onSave: (weightKg: Double?, waistCm: Double?) -> Unit,
    entries: List<BodyMetricHistoryItem>,
    onEditEntry: (BodyMetricHistoryItem) -> Unit,
    onDeleteEntry: (BodyMetricHistoryItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val parsedWeight = weightText.replace(',', '.').toDoubleOrNull()?.takeIf { it in 30.0..300.0 }
    val parsedWaist = waistText.replace(',', '.').toDoubleOrNull()?.takeIf { it in 40.0..220.0 }
    val canSave = parsedWeight != null || parsedWaist != null
    val recentEntries = remember(entries) { entries.takeLast(4).reversed() }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp)
            .testTag("suivi_weight_waist_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = s.weighInCardTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Twin side-by-side cells: exact same width (weight(1f)) & fixed height (56.dp)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                FixedMetricInputCell(
                    label = s.weightKgLabel,
                    unitLabel = "kg",
                    value = weightText,
                    onValueChange = onWeightTextChange,
                    testTag = "suivi_weight_input",
                    maxLength = 6,
                    modifier = Modifier.weight(1f)
                )
                FixedMetricInputCell(
                    label = s.waistCmOptionalLabel,
                    unitLabel = "cm",
                    value = waistText,
                    onValueChange = onWaistTextChange,
                    testTag = "suivi_waist_input",
                    maxLength = 6,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = s.hydrationContextPrompt,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                retentionTags.forEach { tag ->
                    FilterChip(
                        selected = selectedRetentionTag == tag,
                        onClick = { onSelectRetentionTag(tag) },
                        label = { Text(tag) }
                    )
                }
            }

            Button(
                onClick = {
                    if (canSave) {
                        onSave(parsedWeight, parsedWaist)
                    }
                },
                enabled = canSave,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("journal_save_weight_button")
            ) {
                Text(
                    text = s.saveWeighInBtn,
                    maxLines = 1,
                    softWrap = false
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = s.recentWeighInsTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (recentEntries.isEmpty()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 68.dp)
                            .testTag("suivi_weight_empty_state"),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 68.dp)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = s.emptyWeightsPlaceholder,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 68.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        recentEntries.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    val metricLine = buildList {
                                        add(formatEpochDayShort(entry.dateEpochDay, s.lang))
                                        entry.weightKg?.let { add("${LocaleFormatters.format1(it, s.lang)}\u00A0kg") }
                                        entry.waistCm?.let { add("${LocaleFormatters.format1(it, s.lang)}\u00A0cm") }
                                    }.joinToString(" • ")
                                    Text(
                                        text = metricLine,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (entry.note.isNotBlank()) {
                                        Text(
                                            text = entry.note,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onEditEntry(entry) },
                                        modifier = Modifier.testTag("suivi_metric_edit_${entry.key}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = s.editWeighInCd,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteEntry(entry) },
                                        modifier = Modifier.testTag("suivi_metric_delete_${entry.key}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = s.deleteWeighInCd,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp)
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditWeightEntryDialog(
    entry: BodyMetricHistoryItem,
    retentionTags: List<String>,
    noneTagLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (weightKg: Double?, waistCm: Double?, retentionNote: String) -> Unit
) {
    val s = LocalAppStrings.current
    val hasWeight = entry.weightId != null
    val hasWaist = entry.waistId != null

    var weightValueText by remember(entry.key, s.lang) {
        mutableStateOf(entry.weightKg?.let { LocaleFormatters.format1(it, s.lang) } ?: "")
    }
    var waistValueText by remember(entry.key, s.lang) {
        mutableStateOf(entry.waistCm?.let { LocaleFormatters.format1(it, s.lang) } ?: "")
    }
    var selectedTag by remember(entry.key, s.lang) {
        mutableStateOf(entry.note.ifBlank { noneTagLabel })
    }
    val parsedWeight = weightValueText.replace(',', '.').toDoubleOrNull()?.takeIf { it in 30.0..300.0 }
    val parsedWaist = waistValueText.replace(',', '.').toDoubleOrNull()?.takeIf { it in 40.0..220.0 }
    val isValid = (!hasWeight || parsedWeight != null) && (!hasWaist || parsedWaist != null)

    val dialogTitle = when {
        hasWeight && hasWaist -> s.editBodyMetricsTitle
        hasWeight -> s.editWeighInTitle
        else -> s.editWaistTitle
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = formatEpochDayShort(entry.dateEpochDay, s.lang),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hasWeight) {
                    FixedMetricInputCell(
                        label = s.weightKgLabel,
                        unitLabel = "kg",
                        value = weightValueText,
                        onValueChange = { weightValueText = it },
                        testTag = "edit_metric_weight_input",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (hasWaist) {
                    FixedMetricInputCell(
                        label = s.waistCmOptionalLabel,
                        unitLabel = "cm",
                        value = waistValueText,
                        onValueChange = { waistValueText = it },
                        testTag = "edit_metric_waist_input",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (hasWeight) {
                    Text(
                        text = s.hydrationContextPrompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        retentionTags.forEach { tag ->
                            FilterChip(
                                selected = selectedTag == tag,
                                onClick = { selectedTag = tag },
                                label = { Text(tag) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isValid) {
                        val cleanedNote = if (selectedTag == noneTagLabel) "" else selectedTag
                        onConfirm(
                            if (hasWeight) parsedWeight else null,
                            if (hasWaist) parsedWaist else null,
                            cleanedNote
                        )
                    }
                },
                enabled = isValid,
                modifier = Modifier.testTag("edit_metric_confirm_button")
            ) {
                Text(s.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(s.cancel)
            }
        }
    )
}
