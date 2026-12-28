package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.AlertSeverity
import com.example.domain.AppLanguage
import com.example.domain.LocalAppStrings
import com.example.domain.LocaleFormatters
import com.example.domain.SafetyAlert
import com.example.domain.SmoothedWeightPoint
import kotlin.math.max
import kotlin.math.min

fun formatEpochDayShort(epochDay: Long, lang: AppLanguage = AppLanguage.FR): String =
    LocaleFormatters.formatEpochDayShort(epochDay, lang)

/**
 * Minimal editorial status indicator (6dp dot + clean label) replacing pill/badge inflation.
 */
@Composable
fun StatusDotText(
    text: String,
    dotColor: Color,
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CircularMetricRing(
    label: String,
    valueText: String,
    targetText: String,
    progress: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
    ringSize: Dp = 74.dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 600),
        label = "ring_$label"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier.size(ringSize),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 7.dp.toPx()
                    val inset = strokeWidth / 2f
                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = accentColor,
                        startAngle = -90f,
                        sweepAngle = 360f * animatedProgress,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = targetText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun WeightTrendChart(
    points: List<SmoothedWeightPoint>,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val isEn = s.lang == AppLanguage.EN
    val emaColor = MaterialTheme.colorScheme.primary
    val rawDotColor = MaterialTheme.colorScheme.secondary
    val avgColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    if (points.size < 2) {
        val singlePoint = points.firstOrNull()
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.50f)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (singlePoint == null) {
                            if (isEn) "EMA trend pending" else "Courbe EMA en attente"
                        } else {
                            val formatted = LocaleFormatters.format1(singlePoint.rawWeightKg, s.lang)
                            if (isEn) "Baseline: $formatted\u00A0kg" else "Point initial : $formatted\u00A0kg"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StatusDotText(
                        text = if (singlePoint == null) {
                            if (isEn) "0 / 2 weigh-ins" else "0 / 2 pesées"
                        } else {
                            if (isEn) "1 / 2 weigh-ins" else "1 / 2 pesées"
                        },
                        dotColor = MaterialTheme.colorScheme.tertiary,
                        textColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Pedagogical EMA preview canvas even with 0 or 1 weigh-in
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .semantics {
                            contentDescription = if (singlePoint != null) {
                                val w = LocaleFormatters.format1(singlePoint.rawWeightKg, s.lang)
                                if (isEn) "EMA chart preview with 1 baseline weigh-in at $w kg, awaiting a second point."
                                else "Aperçu de la courbe EMA avec 1 pesée initiale à $w kg, en attente d'un deuxième point."
                            } else {
                                if (isEn) "EMA chart preview awaiting your first weigh-in."
                                else "Aperçu pédagogique de la courbe EMA en attente de votre première pesée."
                            }
                        }
                ) {
                    val padX = 18.dp.toPx()
                    val midY = size.height * 0.52f
                    for (i in 0..2) {
                        val y = size.height * (0.2f + i * 0.3f)
                        drawLine(
                            color = gridColor.copy(alpha = 0.7f),
                            start = Offset(padX, y),
                            end = Offset(size.width - padX, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    drawLine(
                        color = emaColor.copy(alpha = 0.55f),
                        start = Offset(padX + 12.dp.toPx(), midY),
                        end = Offset(size.width - padX - 12.dp.toPx(), midY - 6.dp.toPx()),
                        strokeWidth = 2.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f),
                        cap = StrokeCap.Round
                    )
                    if (singlePoint != null) {
                        drawCircle(
                            color = emaColor.copy(alpha = 0.22f),
                            radius = 10.dp.toPx(),
                            center = Offset(padX + 12.dp.toPx(), midY)
                        )
                        drawCircle(
                            color = emaColor,
                            radius = 5.dp.toPx(),
                            center = Offset(padX + 12.dp.toPx(), midY)
                        )
                    } else {
                        drawCircle(
                            color = emaColor.copy(alpha = 0.65f),
                            radius = 5.dp.toPx(),
                            center = Offset(padX + 12.dp.toPx(), midY),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                    drawCircle(
                        color = rawDotColor.copy(alpha = 0.85f),
                        radius = 5.dp.toPx(),
                        center = Offset(size.width - padX - 12.dp.toPx(), midY - 6.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                val nextExpectedLabel = singlePoint?.let { formatEpochDayShort(it.dateEpochDay + 1L, s.lang) }
                Text(
                    text = if (singlePoint != null && nextExpectedLabel != null) {
                        if (isEn) {
                            "Awaiting a 2nd morning weigh-in (from $nextExpectedLabel) to plot your smoothed EMA trend."
                        } else {
                            "En attente d'un 2e point (dès le $nextExpectedLabel, à jeun au réveil) pour tracer la courbe lissée EMA."
                        }
                    } else {
                        s.weightChartEmpty
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val minWeight = points.minOf { min(it.rawWeightKg, it.emaWeightKg) } - 0.5
    val maxWeight = points.maxOf { max(it.rawWeightKg, it.emaWeightKg) } + 0.5
    val range = max(1.0, maxWeight - minWeight)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendDot(color = emaColor, label = s.weightChartLegendEma)
                LegendDot(color = rawDotColor, label = s.weightChartLegendRaw)
                LegendDot(color = avgColor, label = if (isEn) "7d avg" else "Moy. 7j")
            }
            Text(
                text = "${LocaleFormatters.format1(points.last().emaWeightKg, s.lang)}\u00A0kg",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = emaColor,
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
                .semantics {
                    val emaStr = LocaleFormatters.format1(points.last().emaWeightKg, s.lang)
                    val rawStr = LocaleFormatters.format1(points.last().rawWeightKg, s.lang)
                    contentDescription = if (isEn) {
                        "Weight trend chart: latest EMA $emaStr kg, latest raw weight $rawStr kg across ${points.size} weigh-ins."
                    } else {
                        "Graphique d'évolution du poids : dernière tendance lissée EMA $emaStr kg, dernier poids brut $rawStr kg sur ${points.size} pesées."
                    }
                }
        ) {
            val padLeft = 8.dp.toPx()
            val padRight = 8.dp.toPx()
            val padTop = 12.dp.toPx()
            val padBottom = 12.dp.toPx()
            val usableW = size.width - padLeft - padRight
            val usableH = size.height - padTop - padBottom

            for (i in 0..3) {
                val y = padTop + (usableH * i / 3f)
                drawLine(
                    color = gridColor,
                    start = Offset(padLeft, y),
                    end = Offset(size.width - padRight, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            fun xFor(index: Int): Float =
                padLeft + (usableW * index.toFloat() / (points.size - 1).coerceAtLeast(1).toFloat())

            fun yFor(weight: Double): Float {
                val ratio = ((weight - minWeight) / range).toFloat().coerceIn(0f, 1f)
                return padTop + usableH * (1f - ratio)
            }

            val avgPath = Path()
            points.forEachIndexed { idx, pt ->
                val x = xFor(idx)
                val y = yFor(pt.sevenDayAvgKg)
                if (idx == 0) avgPath.moveTo(x, y) else avgPath.lineTo(x, y)
            }
            drawPath(
                path = avgPath,
                color = avgColor.copy(alpha = 0.7f),
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                    cap = StrokeCap.Round
                )
            )

            val emaPath = Path()
            points.forEachIndexed { idx, pt ->
                val x = xFor(idx)
                val y = yFor(pt.emaWeightKg)
                if (idx == 0) emaPath.moveTo(x, y) else emaPath.lineTo(x, y)
            }
            drawPath(
                path = emaPath,
                color = emaColor,
                style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
            )

            points.forEachIndexed { idx, pt ->
                val x = xFor(idx)
                val yRaw = yFor(pt.rawWeightKg)
                drawCircle(
                    color = rawDotColor.copy(alpha = 0.85f),
                    radius = 4.dp.toPx(),
                    center = Offset(x, yRaw)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatEpochDayShort(points.first().dateEpochDay, s.lang),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "Min ${LocaleFormatters.format1(minWeight + 0.5, s.lang)} – Max ${LocaleFormatters.format1(maxWeight - 0.5, s.lang)}\u00A0kg",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = formatEpochDayShort(points.last().dateEpochDay, s.lang),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = s.weightChartSmoothingNote,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun CalorieAdherenceChart(
    dailyTotals: List<Pair<Long, Int>>,
    targetKcal: Int,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val isEn = s.lang == AppLanguage.EN
    val barColor = MaterialTheme.colorScheme.primary
    val overColor = MaterialTheme.colorScheme.secondary
    val targetLineColor = MaterialTheme.colorScheme.tertiary

    if (dailyTotals.isEmpty()) {
        Text(
            text = if (isEn) "Log meals to display daily calorie consistency." else "Journalisez vos repas pour visualiser l'adhérence calorique quotidienne.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
        )
        return
    }

    val maxVal = max(targetKcal + 400, (dailyTotals.maxOfOrNull { it.second } ?: targetKcal) + 200)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LegendDot(color = barColor, label = if (isEn) "On target (±12%)" else "Dans la cible (±12 %)")
            LegendDot(color = targetLineColor, label = if (isEn) "Target $targetKcal kcal" else "Cible $targetKcal kcal")
        }
        Spacer(modifier = Modifier.height(8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .semantics {
                    val avg = dailyTotals.map { it.second }.average().toInt()
                    contentDescription = if (isEn) {
                        "Calorie consistency chart over ${dailyTotals.size} days: average $avg kcal for a $targetKcal kcal target."
                    } else {
                        "Graphique d'adhérence calorique sur ${dailyTotals.size} jours : moyenne $avg kcal pour une cible de $targetKcal kcal."
                    }
                }
        ) {
            val count = dailyTotals.size.coerceAtLeast(1)
            val gap = 6.dp.toPx()
            val barW = ((size.width - gap * (count + 1)) / count).coerceIn(6.dp.toPx(), 28.dp.toPx())
            val startX = (size.width - (barW * count + gap * (count - 1))) / 2f

            dailyTotals.forEachIndexed { index, (_, kcal) ->
                val ratio = (kcal.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val barH = size.height * ratio
                val x = startX + index * (barW + gap)
                val isWithinBand = kotlin.math.abs(kcal - targetKcal) <= max(150, (targetKcal * 0.12).toInt())
                drawRoundRect(
                    color = if (isWithinBand) barColor else overColor.copy(alpha = 0.78f),
                    topLeft = Offset(x, size.height - barH),
                    size = Size(barW, barH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }

            val targetY = size.height * (1f - (targetKcal.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f))
            drawLine(
                color = targetLineColor,
                start = Offset(0f, targetY),
                end = Offset(size.width, targetY),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun SafetyBannerCard(
    alert: SafetyAlert,
    modifier: Modifier = Modifier
) {
    val containerColor = when (alert.severity) {
        AlertSeverity.CRITICAL -> MaterialTheme.colorScheme.errorContainer
        AlertSeverity.WARNING -> MaterialTheme.colorScheme.secondaryContainer
        AlertSeverity.INFO -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val contentColor = when (alert.severity) {
        AlertSeverity.CRITICAL -> MaterialTheme.colorScheme.onErrorContainer
        AlertSeverity.WARNING -> MaterialTheme.colorScheme.onSecondaryContainer
        AlertSeverity.INFO -> MaterialTheme.colorScheme.onTertiaryContainer
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (alert.severity == AlertSeverity.INFO) Icons.Rounded.Info else Icons.Rounded.WarningAmber,
                contentDescription = alert.title,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = alert.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = contentColor
                )
                Text(
                    text = alert.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor
                )
                Text(
                    text = alert.recommendation,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = contentColor
                )
            }
        }
    }
}

@Composable
fun PillTag(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
