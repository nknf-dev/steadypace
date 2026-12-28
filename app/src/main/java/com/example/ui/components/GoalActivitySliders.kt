package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ActivityLevel
import com.example.domain.AdaptiveTDEEState
import com.example.domain.AppLanguage
import com.example.domain.DeficitDifficulty
import com.example.domain.LocalAppStrings
import com.example.domain.LocaleFormatters
import com.example.domain.ScientificEngine
import com.example.domain.description
import com.example.domain.label
import com.example.domain.shortHint
import com.example.ui.theme.AmberCaution
import com.example.ui.theme.AmberCautionDark
import com.example.ui.theme.AmberCautionLight
import com.example.ui.theme.AmberCautionStrictLight
import com.example.ui.theme.TealModerateDark
import com.example.ui.theme.TealModerateLight
import kotlin.math.roundToInt

/**
 * Custom thin-track graduated editorial slider (48dp touch height, 4dp crisp track,
 * subtle tick marks, clean luminous thumb without heavy Material 3 stop-dots).
 */
@Composable
fun EditorialThinSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    tickCount: Int,
    activeColor: Color,
    modifier: Modifier = Modifier,
    contentDesc: String? = null
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val trackBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val tickInactive = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.30f)
    val thumbHalo = activeColor.copy(alpha = 0.18f)
    val thumbCore = MaterialTheme.colorScheme.surface

    var widthPx by remember { mutableFloatStateOf(1f) }
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)

    fun updateFromX(xPx: Float) {
        val pad = 20f
        val usable = (widthPx - pad * 2f).coerceAtLeast(1f)
        val frac = ((xPx - pad) / usable).coerceIn(0f, 1f)
        latestOnChange(valueRange.start + frac * span)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .semantics {
                if (contentDesc != null) {
                    contentDescription = contentDesc
                }
                setProgress { target ->
                    latestOnChange(target.coerceIn(valueRange.start, valueRange.endInclusive))
                    latestOnFinished()
                    true
                }
            }
            .pointerInput(valueRange) {
                detectTapGestures { offset ->
                    updateFromX(offset.x)
                    latestOnFinished()
                }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> updateFromX(offset.x) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        updateFromX(change.position.x)
                    },
                    onDragEnd = { latestOnFinished() },
                    onDragCancel = { latestOnFinished() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
            val pad = 12.dp.toPx()
            val y = size.height / 2f
            val trackStart = pad
            val trackEnd = size.width - pad
            val usableW = (trackEnd - trackStart).coerceAtLeast(1f)
            val thumbX = trackStart + usableW * fraction

            // Inactive hairline track
            drawLine(
                color = trackBg,
                start = Offset(trackStart, y),
                end = Offset(trackEnd, y),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Active progress track
            drawLine(
                color = activeColor,
                start = Offset(trackStart, y),
                end = Offset(thumbX, y),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Subtle vertical graduation ticks below track
            if (tickCount >= 2) {
                val tickTop = y + 6.dp.toPx()
                val tickBottom = y + 9.5.dp.toPx()
                for (i in 0 until tickCount) {
                    val f = i.toFloat() / (tickCount - 1).toFloat()
                    val x = trackStart + usableW * f
                    drawLine(
                        color = if (f <= fraction + 0.001f) activeColor.copy(alpha = 0.65f) else tickInactive,
                        start = Offset(x, tickTop),
                        end = Offset(x, tickBottom),
                        strokeWidth = 1.25.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Soft thumb halo + crisp ring
            drawCircle(color = thumbHalo, radius = 11.5.dp.toPx(), center = Offset(thumbX, y))
            drawCircle(color = activeColor, radius = 7.dp.toPx(), center = Offset(thumbX, y))
            drawCircle(color = thumbCore, radius = 2.6.dp.toPx(), center = Offset(thumbX, y))
        }
    }
}

@Composable
fun EnergyDeficitSliderCard(
    currentDeficitKcal: Int,
    adaptive: AdaptiveTDEEState,
    onDeficitChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    var sliderVal by remember(currentDeficitKcal) {
        mutableFloatStateOf(currentDeficitKcal.coerceIn(0, 900).toFloat())
    }
    val steppedDeficit = ((sliderVal / 50f).roundToInt() * 50).coerceIn(0, 900)
    val difficulty = ScientificEngine.classifyDeficitDifficulty(steppedDeficit)
    val previewTargetKcal = (adaptive.estimatedTdeeKcal - steppedDeficit).coerceAtLeast(adaptive.safetyFloorKcal)
    val effectiveDeficit = (adaptive.estimatedTdeeKcal - previewTargetKcal).coerceAtLeast(0)
    val weeklyLoss = ScientificEngine.estimatedWeeklyLossKg(effectiveDeficit)
    val accent = difficultyAccentColor(difficulty)
    val kcalUnit = if (s.lang == AppLanguage.EN) "kcal/day" else "kcal/j"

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
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.energyGoalTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    InfoTooltipIcon(termKey = "TDEE")
                }
                StatusDotText(
                    text = difficulty.label(s.lang),
                    dotColor = accent,
                    textColor = accent
                )
            }

            // Explicit formula strip: TDEE - Deficit = Budget kcal/day (clean typographic readout, no nested pill)
            Text(
                text = "${s.formulaLine(adaptive.estimatedTdeeKcal, effectiveDeficit, previewTargetKcal)}\u00A0$kcalUnit",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )

            // Measurable 3-column summary (extra width for weekly pace so "~ -0,4 kg/sem" never clips)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricBox(
                    label = s.budgetPerDayLabel,
                    value = "$previewTargetKcal\u00A0kcal",
                    highlight = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(0.95f)
                )
                MetricBox(
                    label = s.deficitLabel,
                    value = if (effectiveDeficit == 0) "0\u00A0kcal" else "-$effectiveDeficit\u00A0kcal",
                    highlight = accent,
                    modifier = Modifier.weight(0.85f)
                )
                MetricBox(
                    label = s.estimatedPaceLabel,
                    value = if (weeklyLoss <= 0.01) {
                        s.paceZeroLabel
                    } else {
                        s.paceApproxLabel(LocaleFormatters.format1(weeklyLoss, s.lang))
                    },
                    highlight = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1.20f)
                )
            }

            // Sleek thin graduated slider: 0 kcal (left) -> -900 kcal (right)
            EditorialThinSlider(
                value = sliderVal,
                onValueChange = { raw ->
                    sliderVal = (((raw / 50f).roundToInt() * 50).coerceIn(0, 900)).toFloat()
                },
                onValueChangeFinished = {
                    val snapped = ((sliderVal / 50f).roundToInt() * 50).coerceIn(0, 900)
                    onDeficitChanged(snapped)
                },
                valueRange = 0f..900f,
                tickCount = 7,
                activeColor = accent,
                contentDesc = "${s.energyGoalTitle}: -$effectiveDeficit kcal",
                modifier = Modifier.testTag("energy_deficit_slider")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(s.maintenanceMark, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("-300", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("-500", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("-750", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("-900", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            val colonSep = if (s.lang == AppLanguage.EN) ": " else " : "
            Text(
                text = difficulty.shortHint(s.lang) +
                    if (effectiveDeficit < steppedDeficit) " (${s.safetyFloorAppliedShort}$colonSep$previewTargetKcal\u00A0$kcalUnit)" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ActivitySlidersCard(
    currentActivityLevel: ActivityLevel,
    currentWeeklyWorkouts: Int,
    estimatedTdeeKcal: Int,
    recommendedTargetKcal: Int,
    onActivityUpdated: (ActivityLevel, Int) -> Unit,
    modifier: Modifier = Modifier,
    neutralMode: Boolean = false
) {
    val s = LocalAppStrings.current
    var levelIdx by remember(currentActivityLevel) {
        mutableFloatStateOf(currentActivityLevel.ordinal.toFloat())
    }
    var workoutsVal by remember(currentWeeklyWorkouts) {
        mutableFloatStateOf(currentWeeklyWorkouts.coerceIn(0, 7).toFloat())
    }

    val selectedLevel = ActivityLevel.entries[levelIdx.roundToInt().coerceIn(0, ActivityLevel.entries.lastIndex)]
    val selectedWorkouts = workoutsVal.roundToInt().coerceIn(0, 7)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Spacious editorial header: title never collides with TDEE readout; zero wrapping on "2010 kcal/j"
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.activityLevelCardTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        InfoTooltipIcon(termKey = "NEAT")
                    }
                    if (!neutralMode) {
                        Text(
                            text = s.tdeeEstCompact(estimatedTdeeKcal),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }

            // Daily movement slider (NEAT)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.dailyActivityLabel,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Text(
                    text = selectedLevel.label(s.lang),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
            EditorialThinSlider(
                value = levelIdx,
                onValueChange = { levelIdx = it.roundToInt().coerceIn(0, ActivityLevel.entries.lastIndex).toFloat() },
                onValueChangeFinished = {
                    val lvl = ActivityLevel.entries[levelIdx.roundToInt().coerceIn(0, ActivityLevel.entries.lastIndex)]
                    onActivityUpdated(lvl, selectedWorkouts)
                },
                valueRange = 0f..(ActivityLevel.entries.lastIndex.toFloat()),
                tickCount = ActivityLevel.entries.size,
                activeColor = MaterialTheme.colorScheme.primary,
                contentDesc = "${s.dailyActivityLabel}: ${selectedLevel.label(s.lang)}",
                modifier = Modifier.testTag("activity_level_slider")
            )
            Text(
                text = selectedLevel.description(s.lang),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Weekly workouts slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.weeklyWorkoutsLabel,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Text(
                    text = s.workoutUnit(selectedWorkouts),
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
                value = workoutsVal,
                onValueChange = { workoutsVal = it.roundToInt().coerceIn(0, 7).toFloat() },
                onValueChangeFinished = {
                    onActivityUpdated(selectedLevel, workoutsVal.roundToInt().coerceIn(0, 7))
                },
                valueRange = 0f..7f,
                tickCount = 8,
                activeColor = MaterialTheme.colorScheme.primary,
                contentDesc = "${s.weeklyWorkoutsLabel}: ${s.workoutUnit(selectedWorkouts)}",
                modifier = Modifier.testTag("weekly_workouts_slider")
            )

            Text(
                text = if (neutralMode) s.activityNeutralFooter else s.activityBudgetFooter(recommendedTargetKcal),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MetricBox(
    label: String,
    value: String,
    highlight: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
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
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = highlight,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun difficultyAccentColor(difficulty: DeficitDifficulty): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return when (difficulty) {
        DeficitDifficulty.MAINTENANCE -> MaterialTheme.colorScheme.tertiary
        DeficitDifficulty.EASY_SUSTAINABLE -> MaterialTheme.colorScheme.primary
        DeficitDifficulty.MODERATE -> if (isDark) TealModerateDark else TealModerateLight
        DeficitDifficulty.DIFFICULT -> if (isDark) AmberCautionDark else AmberCautionLight
        DeficitDifficulty.VERY_STRICT -> if (isDark) AmberCaution else AmberCautionStrictLight
    }
}
