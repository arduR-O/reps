package com.cutstepssync.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

data class SleepBarEntry(
    val dateKey: String = "",
    val dateLabel: String,
    val hours: Double,
    val windowLabel: String,
    val isAuto: Boolean,
)

private val BelowTargetBarColor = Color(0xFF4B566B)

/**
 * Borderless custom Compose Canvas bar chart for nightly sleep duration anchored flush on 0h,
 * with `TextMeasurer`-aligned bare numeric Y/X ticks (unit shown once in header), adaptive bar
 * widths, sticky touch scrubbing, and inline edit/expand controls.
 */
@Composable
fun SleepDurationBarChart(
    entries: List<SleepBarEntry>,
    modifier: Modifier = Modifier,
    targetHours: Double = 7.5,
    chartHeight: Dp = 248.dp,
    showHeader: Boolean = true,
    onEditEntry: ((SleepBarEntry) -> Unit)? = null,
    onExpand: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var selectedIndex by remember(entries) { mutableStateOf<Int?>(null) }

    if (entries.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(chartHeight),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "No sleep records in this range.",
                style = MaterialTheme.typography.bodyMedium,
                color = RepsColors.TextMuted,
            )
        }
        return
    }

    val (minHours, maxHours, hourSpan) = remember(entries, targetHours) {
        val minObs = entries.minOf { it.hours }
        val maxObs = entries.maxOf { it.hours }
        val lo = kotlin.math.floor((minOf(minObs, targetHours) - 1.0)).coerceIn(0.0, 4.0)
        val hi = maxOf(
            lo + 4.0,
            ceil((maxOf(maxObs, targetHours) + 0.5) / 1.0) * 1.0,
        ).coerceAtLeast(9.0)
        Triple(lo, hi, (hi - lo).coerceAtLeast(1.0))
    }
    val majorHourTicks = remember(minHours, maxHours) {
        val step = if (hourSpan <= 6.0) 1.0 else 2.0
        buildList {
            var h = maxHours
            while (h > minHours + 0.01) {
                add(h)
                h -= step
            }
            add(minHours)
        }
    }
    val active = selectedIndex?.let { entries.getOrNull(it) } ?: entries.last()

    val mutedAxisStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp,
        lineHeight = 12.sp,
        fontFeatureSettings = "tnum",
        color = RepsColors.TextMuted,
    )
    val targetAxisStyle = mutedAxisStyle.copy(
        fontWeight = FontWeight.SemiBold,
        color = RepsColors.Accent,
    )

    val majorTickLayouts = remember(majorHourTicks, mutedAxisStyle, density) {
        majorHourTicks.map { hrs ->
            hrs to textMeasurer.measure("${hrs.toInt()}", mutedAxisStyle, maxLines = 1)
        }
    }
    val targetTickLayout = remember(targetHours, targetAxisStyle, density) {
        textMeasurer.measure(String.format(Locale.US, "%.1fh", targetHours), targetAxisStyle, maxLines = 1)
    }

    val startXLabel = entries.first().dateLabel
    val endXLabel = entries.last().dateLabel
    val midXAnchor = remember(entries, startXLabel, endXLabel) {
        if (entries.size > 2) {
            val midIdx = entries.size / 2
            val label = entries[midIdx].dateLabel
            if (label == startXLabel || label == endXLabel) null
            else label to ((midIdx + 0.5f) / entries.size.toFloat())
        } else {
            null
        }
    }
    val startXLayout = remember(startXLabel, mutedAxisStyle, density) {
        textMeasurer.measure(startXLabel, mutedAxisStyle, maxLines = 1)
    }
    val endXLayout = remember(endXLabel, mutedAxisStyle, density) {
        textMeasurer.measure(endXLabel, mutedAxisStyle, maxLines = 1)
    }
    val midXLayout = remember(midXAnchor, mutedAxisStyle, density) {
        midXAnchor?.let { (label, frac) ->
            textMeasurer.measure(label, mutedAxisStyle, maxLines = 1) to frac
        }
    }

    val targetDashEffect = remember(density) {
        with(density) { PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()), 0f) }
    }
    val activeBarStroke = remember(density) { with(density) { Stroke(width = 1.25.dp.toPx()) } }
    val pillBorderStroke = remember(density) { with(density) { Stroke(width = 0.85.dp.toPx()) } }
    val yAxisGapPx = with(density) { 6.dp.toPx() }
    val padHorizontalPx = with(density) { 4.dp.toPx() }
    val targetPillPadHPx = with(density) { 5.dp.toPx() }
    val targetPillPadVPx = with(density) { 2.dp.toPx() }
    val targetPillWidthPx = targetTickLayout.size.width + targetPillPadHPx * 2f
    val rightTargetGutterPx = targetPillWidthPx + with(density) { 8.dp.toPx() }
    val maxTickWidthPx = majorTickLayouts.maxOfOrNull { it.second.size.width } ?: 14
    val maxTickHeightPx = maxOf(
        majorTickLayouts.maxOfOrNull { it.second.size.height } ?: 12,
        targetTickLayout.size.height,
    )
    val xLabelHeightPx = maxOf(startXLayout.size.height, endXLayout.size.height)
    val yAxisAreaPx = maxTickWidthPx + yAxisGapPx
    val yAxisAreaDp = with(density) { yAxisAreaPx.toDp() }
    val xAxisAreaDp = with(density) { (xLabelHeightPx + 14.dp.toPx()).toDp() }

    Column(modifier = modifier.fillMaxWidth()) {
        if (showHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .then(if (selectedIndex != null) Modifier.clickable { selectedIndex = null } else Modifier),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TabularText(
                            text = String.format(Locale.US, "%.1f h", active.hours),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = RepsColors.TextPrimary,
                        )
                        TabularText(
                            text = active.dateLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selectedIndex != null) RepsColors.Accent else RepsColors.TextSecondary,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                    if (active.windowLabel != "—") {
                        TabularText(
                            text = active.windowLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = RepsColors.TextSecondary,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onEditEntry != null) {
                        IconButton(
                            onClick = { onEditEntry(active) },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit selected night",
                                tint = RepsColors.TextSecondary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                    if (onExpand != null) {
                        IconButton(
                            onClick = onExpand,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = RepsIcons.OpenInFull,
                                contentDescription = "Expand sleep chart",
                                tint = RepsColors.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 24.dp)
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val windowPart = active.windowLabel.takeIf { it != "—" }?.let { " · $it" }.orEmpty()
                TabularText(
                    text = "${active.dateLabel} · ${String.format(Locale.US, "%.1f h", active.hours)}$windowPart",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (selectedIndex != null) RepsColors.Accent else RepsColors.TextSecondary,
                    modifier = Modifier
                        .weight(1f)
                        .then(if (selectedIndex != null) Modifier.clickable { selectedIndex = null } else Modifier),
                )
                if (onEditEntry != null) {
                    IconButton(
                        onClick = { onEditEntry(active) },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit selected night",
                            tint = RepsColors.Accent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        val gridBaseColor = RepsColors.BorderStrong
        val gridLineColor = RepsColors.Border
        val gainColor = RepsColors.Gain
        val nearTargetColor = RepsColors.ChartBlue
        val alertBarColor = RepsColors.Alert.copy(alpha = 0.80f)
        val activeOutlineColor = RepsColors.TextPrimary
        val accentColor = RepsColors.Accent
        val surfaceColor = RepsColors.Surface

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight + xAxisAreaDp)
                .pointerInput(entries, yAxisAreaPx, padHorizontalPx, rightTargetGutterPx) {
                    detectTapGestures { offset ->
                        val plotLeft = yAxisAreaPx + padHorizontalPx
                        val plotRight = (size.width - rightTargetGutterPx).coerceAtLeast(plotLeft + 1f)
                        val idx = barIndexInRange(offset.x, plotLeft, plotRight, entries.size)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedIndex = if (idx == selectedIndex) null else idx
                    }
                }
                .pointerInput(entries, yAxisAreaPx, padHorizontalPx, rightTargetGutterPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { start ->
                            val plotLeft = yAxisAreaPx + padHorizontalPx
                            val plotRight = (size.width - rightTargetGutterPx).coerceAtLeast(plotLeft + 1f)
                            val idx = barIndexInRange(start.x, plotLeft, plotRight, entries.size)
                            if (idx != selectedIndex) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedIndex = idx
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val plotLeft = yAxisAreaPx + padHorizontalPx
                            val plotRight = (size.width - rightTargetGutterPx).coerceAtLeast(plotLeft + 1f)
                            val idx = barIndexInRange(change.position.x, plotLeft, plotRight, entries.size)
                            if (idx != selectedIndex) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedIndex = idx
                            }
                        },
                    )
                },
        ) {
            val padTop = maxOf(10.dp.toPx(), maxTickHeightPx / 2f + 2.dp.toPx())
            val xAxisTopGap = 11.dp.toPx()
            val baselineY = (size.height - xLabelHeightPx - xAxisTopGap - 2.dp.toPx()).coerceAtLeast(padTop + 1f)
            val plotH = (baselineY - padTop).coerceAtLeast(1f)

            val gridStartX = yAxisAreaPx
            val plotLeft = gridStartX + padHorizontalPx
            val plotRight = (size.width - rightTargetGutterPx).coerceAtLeast(plotLeft + 1f)
            val plotW = (plotRight - plotLeft).coerceAtLeast(1f)

            fun yFor(hours: Double): Float =
                padTop + plotH * (1f - ((hours - minHours) / hourSpan).toFloat().coerceIn(0f, 1f))

            val targetY = yFor(targetHours)

            fun drawYTick(layout: androidx.compose.ui.text.TextLayoutResult, y: Float) {
                val x = (gridStartX - yAxisGapPx - layout.size.width).coerceAtLeast(0f)
                val top = (y - layout.size.height / 2f).coerceIn(0f, (baselineY - layout.size.height / 2f).coerceAtLeast(0f))
                drawText(layout, topLeft = Offset(x, top))
            }

            majorTickLayouts.forEach { (hrs, layout) ->
                val y = yFor(hrs)
                val isBase = abs(hrs - minHours) <= 0.001
                drawLine(
                    color = if (isBase) gridBaseColor else gridLineColor,
                    start = Offset(gridStartX, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                )
                drawYTick(layout, y)
            }

            val slotW = plotW / entries.size
            val barW = computeAdaptiveBarWidthPx(slotW, 24.dp.toPx(), fillRatio = 0.68f)
            val cornerPx = minOf(3.dp.toPx(), barW / 2f)
            val corner = CornerRadius(cornerPx, cornerPx)

            val activeBarIdx = selectedIndex ?: entries.lastIndex
            entries.forEachIndexed { idx, entry ->
                val frac = ((entry.hours - minHours) / hourSpan).toFloat().coerceIn(0.05f, 1f)
                val barH = plotH * frac
                val left = plotLeft + idx * slotW + (slotW - barW) / 2f
                val top = baselineY - barH
                val isSelected = selectedIndex == idx
                val isActive = activeBarIdx == idx
                val baseColor = when {
                    entry.hours >= targetHours -> gainColor
                    entry.hours >= targetHours - 0.5 -> nearTargetColor
                    else -> alertBarColor
                }
                val barColor = baseColor.copy(alpha = if (isActive) 0.98f else 0.64f)
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(left, top),
                    size = Size(barW, barH),
                    cornerRadius = corner,
                )
                if (isActive) {
                    drawRoundRect(
                        color = activeOutlineColor.copy(alpha = if (isSelected) 0.94f else 0.78f),
                        topLeft = Offset(left, top),
                        size = Size(barW, barH),
                        cornerRadius = corner,
                        style = activeBarStroke,
                    )
                }
            }

            // Target dashed reference line + clean right-gutter pill (never overlaps bars OR Y-axis ticks)
            val pillW = targetPillWidthPx
            val pillH = targetTickLayout.size.height + targetPillPadVPx * 2f
            val pillLeft = (size.width - pillW - 2.dp.toPx()).coerceAtLeast(plotRight + 3.dp.toPx())
            val pillTop = (targetY - pillH / 2f).coerceIn(0f, (baselineY - pillH).coerceAtLeast(0f))
            drawLine(
                color = accentColor.copy(alpha = 0.82f),
                start = Offset(gridStartX, targetY),
                end = Offset((pillLeft - 3.dp.toPx()).coerceAtLeast(gridStartX), targetY),
                strokeWidth = 1.25.dp.toPx(),
                pathEffect = targetDashEffect,
            )
            drawRoundRect(
                color = surfaceColor.copy(alpha = 0.94f),
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
            drawRoundRect(
                color = accentColor.copy(alpha = 0.55f),
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                style = pillBorderStroke,
            )
            drawText(
                targetTickLayout,
                topLeft = Offset(pillLeft + targetPillPadHPx, pillTop + targetPillPadVPx),
            )

            val xLabelY = baselineY + xAxisTopGap
            if (entries.size == 1) {
                val cx = (plotLeft + plotW / 2f - startXLayout.size.width / 2f)
                    .coerceIn(gridStartX, (size.width - startXLayout.size.width).coerceAtLeast(gridStartX))
                drawText(startXLayout, topLeft = Offset(cx, xLabelY))
            } else {
                val leftX = plotLeft
                val rightX = (plotRight - endXLayout.size.width).coerceAtLeast(gridStartX)
                drawText(startXLayout, topLeft = Offset(leftX, xLabelY))
                if (rightX > leftX + startXLayout.size.width + 6.dp.toPx()) {
                    drawText(endXLayout, topLeft = Offset(rightX, xLabelY))
                }
                midXLayout?.let { (midLayout, frac) ->
                    val minGap = 10.dp.toPx()
                    val leftLimit = leftX + startXLayout.size.width + minGap
                    val rightLimit = rightX - midLayout.size.width - minGap
                    if (rightLimit >= leftLimit) {
                        val idealX = (plotLeft + plotW * frac - midLayout.size.width / 2f)
                            .coerceIn(leftLimit, rightLimit)
                        drawText(midLayout, topLeft = Offset(idealX, xLabelY))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = yAxisAreaDp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val nearLow = (targetHours - 0.5).coerceAtLeast(0.0)
            val nearHigh = (targetHours - 0.1).coerceAtLeast(0.0)
            LegendSwatch(color = RepsColors.Gain.copy(alpha = 0.85f), label = "≥ ${String.format(Locale.US, "%.1f", targetHours)} h")
            LegendSwatch(color = RepsColors.ChartBlue.copy(alpha = 0.85f), label = "${String.format(Locale.US, "%.1f", nearLow)}–${String.format(Locale.US, "%.1f", nearHigh)} h")
            LegendSwatch(color = RepsColors.Alert.copy(alpha = 0.78f), label = "< ${String.format(Locale.US, "%.1f", nearLow)} h")
            LegendDash(color = RepsColors.Accent, label = "Target")
        }
    }
}

@Composable
private fun LegendSwatch(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color),
        )
        TabularText(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = RepsColors.TextMuted,
        )
    }
}

@Composable
private fun LegendDash(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(modifier = Modifier.width(12.dp).height(2.dp)) {
            drawLine(
                color = color,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()), 0f),
            )
        }
        TabularText(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = RepsColors.TextMuted,
        )
    }
}

private fun barIndexInRange(touchX: Float, plotLeft: Float, plotRight: Float, count: Int): Int {
    if (count <= 1) return 0
    val plotW = (plotRight - plotLeft).coerceAtLeast(1f)
    val rel = ((touchX - plotLeft) / plotW).coerceIn(0f, 0.9999f)
    return floor(rel * count).toInt().coerceIn(0, count - 1)
}
