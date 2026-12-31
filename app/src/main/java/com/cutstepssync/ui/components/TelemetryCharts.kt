package com.cutstepssync.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cutstepssync.domain.analytics.DayOfWeekCount
import com.cutstepssync.domain.analytics.HeatmapDayCell
import com.cutstepssync.domain.analytics.PlateBreakdown
import com.cutstepssync.domain.analytics.RepRangeBucket
import com.cutstepssync.ui.theme.MuscleGroupColors
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

data class ChartPoint(
    val xLabel: String,
    val value: Double,
    val secondaryDotValue: Double? = null,
    val detailLabel: String = "",
    val epochDay: Long? = null,
)

data class TrendBarPoint(
    val xLabel: String,
    val value: Double,
    val detailLabel: String = "",
    val rangeLabel: String = xLabel,
    val epochDay: Long? = null,
)

data class BreakdownBarItem(
    val key: String,
    val label: String,
    val valueText: String,
    val sharePercent: Double,
    val color: Color,
)

internal data class NiceAxisTicks(
    val min: Double,
    val max: Double,
    val step: Double,
    val ticksDescending: List<Double>,
)

private fun nextNiceStep(rawStep: Double, minStep: Double): Double {
    val safeMin = if (minStep.isFinite() && minStep > 0.0) minStep else 0.1
    val safe = if (rawStep.isFinite()) rawStep.coerceAtLeast(safeMin.coerceAtLeast(0.01)) else safeMin
    val mag = 10.0.pow(floor(log10(safe)))
    val norm = safe / mag
    // Pure 1 / 2 / 5 / 10 ladder avoids 0.25/2.5 fractional ticks that round unevenly or truncate ints
    val step = when {
        norm <= 1.0 + 1e-9 -> 1.0 * mag
        norm <= 2.0 + 1e-9 -> 2.0 * mag
        norm <= 5.0 + 1e-9 -> 5.0 * mag
        else -> 10.0 * mag
    }
    return step.coerceAtLeast(safeMin)
}

private fun prevNiceStep(step: Double): Double {
    val mag = 10.0.pow(floor(log10(step)))
    val norm = step / mag
    return when {
        norm <= 1.0 + 1e-9 -> 0.5 * mag
        norm <= 2.0 + 1e-9 -> 1.0 * mag
        norm <= 5.0 + 1e-9 -> 2.0 * mag
        else -> 5.0 * mag
    }
}

private fun roundTick(v: Double): Double {
    if (!v.isFinite()) return 0.0
    val r = kotlin.math.round(v * 10_000.0) / 10_000.0
    return if (abs(r) < 1e-9) 0.0 else r
}

/**
 * Tight, honest Y-axis auto-scaler targeting 3–5 clean rounded steps (`1 / 2 / 5 / 10` ladder).
 * Guards against non-finite inputs, pads non-zero line bounds by 6% so data points never clip
 * top/bottom gridlines, and centers single-point readings inside a readable range.
 */
internal fun computeNiceAxisTicks(
    rawMin: Double,
    rawMax: Double,
    targetIntervals: Int = 4,
    forceZeroMin: Boolean = false,
    minStep: Double = 0.1,
    applyVisualMargin: Boolean = false,
): NiceAxisTicks {
    val cleanMin = if (rawMin.isFinite()) rawMin else 0.0
    val cleanMax = if (rawMax.isFinite()) rawMax else cleanMin + 1.0
    val orderedMin = minOf(cleanMin, cleanMax)
    val orderedMax = maxOf(cleanMin, cleanMax)
    val safeMin = if (forceZeroMin) 0.0 else orderedMin
    val rawSpan = (orderedMax - safeMin).coerceAtLeast(0.0)
    val isFlat = rawSpan < 0.001

    val boundMin = if (applyVisualMargin && !forceZeroMin && !isFlat) {
        (safeMin - rawSpan * 0.06).coerceAtLeast(0.0)
    } else {
        safeMin
    }
    val boundMax = if (applyVisualMargin && !isFlat) {
        orderedMax + rawSpan * 0.06
    } else {
        orderedMax
    }
    val effectiveSpan = (boundMax - boundMin).coerceAtLeast(0.0)

    var step = if (isFlat) {
        if (forceZeroMin) {
            nextNiceStep(maxOf(1.0, abs(orderedMax)) / targetIntervals.toDouble(), minStep)
        } else {
            maxOf(0.5, minStep)
        }
    } else {
        nextNiceStep(effectiveSpan / targetIntervals.toDouble(), minStep)
    }

    fun boundsFor(currentStep: Double): Pair<Double, Double> {
        var minY = if (forceZeroMin) 0.0 else (floor(boundMin / currentStep + 1e-9) * currentStep).coerceAtLeast(0.0)
        var maxY = ceil(boundMax / currentStep - 1e-9) * currentStep
        if (isFlat) {
            if (!forceZeroMin) {
                minY = (minY - currentStep).coerceAtLeast(0.0)
                maxY += currentStep
            } else if (maxY <= orderedMax + 1e-6) {
                maxY += currentStep
            }
        }
        if (maxY <= minY + 1e-6) {
            maxY = minY + currentStep * 2.0
        }
        return roundTick(minY) to roundTick(maxY)
    }

    var (minY, maxY) = boundsFor(step)
    var intervals = ((maxY - minY) / step).roundToInt().coerceAtLeast(2)
    val maxIntervals = if (targetIntervals >= 6) 6 else 5
    // Avoid excessive empty headroom (e.g. peak 84.8 snapping up to 90 on 5-kg steps) when one rung finer fits cleanly
    val headroomFraction = if (maxY > minY) (maxY - orderedMax) / (maxY - minY) else 0.0
    if (!isFlat && (intervals < 3 || headroomFraction > 0.28) && targetIntervals >= 4) {
        val candidate = roundTick(prevNiceStep(step))
        if (candidate >= minStep - 1e-9 && candidate > 0.0) {
            val (cMin, cMax) = boundsFor(candidate)
            val cIntervals = ((cMax - cMin) / candidate).roundToInt()
            if (cIntervals in 3..maxIntervals) {
                step = candidate
                minY = cMin
                maxY = cMax
                intervals = cIntervals
            }
        }
    }
    var guard = 0
    while (intervals > maxIntervals && guard < 12) {
        val nextStep = nextNiceStep(step * 1.25, minStep)
        step = if (nextStep > step + 1e-9) nextStep else step * 2.0
        val nextBounds = boundsFor(step)
        minY = nextBounds.first
        maxY = nextBounds.second
        intervals = ((maxY - minY) / step).roundToInt().coerceAtLeast(2)
        guard++
    }

    val ticks = (intervals downTo 0).map { i -> roundTick(minY + step * i) }
    return NiceAxisTicks(
        min = minY,
        max = roundTick(minY + step * intervals),
        step = step,
        ticksDescending = ticks,
    )
}

internal fun formatCompactAxisNumber(
    value: Double,
    step: Double,
    forceOneDecimal: Boolean = false,
): String {
    val clean = roundTick(value)
    return when {
        step < 0.1 -> String.format(Locale.US, "%.2f", clean)
        forceOneDecimal || step < 1.0 -> String.format(Locale.US, "%.1f", clean)
        abs(clean - clean.roundToInt()) < 0.001 -> clean.roundToInt().toString()
        else -> String.format(Locale.US, "%.1f", clean)
    }
}

internal fun computeAdaptiveBarWidthPx(slotWidthPx: Float, maxWidthPx: Float, fillRatio: Float = 0.68f): Float {
    if (slotWidthPx <= 0f) return 1f
    val desired = minOf(slotWidthPx * fillRatio, maxWidthPx)
    return desired.coerceAtLeast(minOf(1.5f, slotWidthPx * 0.90f)).coerceAtMost(slotWidthPx)
}

/**
 * Borderless, editorial custom Compose Canvas line chart with `TextMeasurer`-sized Y-axis
 * and X-axis labels (zero clipping or drift at any Android `fontScale`), compact unitless axis
 * ticks, linear time-proportional X positioning, sticky touch scrubbing, and fullscreen expand.
 */
@Composable
fun CleanLineChart(
    points: List<ChartPoint>,
    lineColor: Color,
    valueFormatter: (Double) -> String,
    modifier: Modifier = Modifier,
    axisFormatter: ((Double) -> String)? = null,
    minAxisStep: Double = 0.1,
    chartHeight: Dp = 264.dp,
    headlineTag: String? = null,
    deltaLabel: String? = null,
    deltaPositive: Boolean? = null,
    primaryLegendLabel: String? = null,
    secondaryLegendLabel: String? = null,
    secondaryDotColor: Color = RepsColors.TextSecondary.copy(alpha = 0.80f),
    emptyMessage: String = "No data yet.",
    showHeader: Boolean = true,
    onExpand: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }

    if (points.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(chartHeight),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = emptyMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = RepsColors.TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        return
    }

    val targetIntervals = when {
        chartHeight >= 300.dp -> 5
        chartHeight >= 210.dp -> 4
        else -> 3
    }
    val showSecondaryDots = points.size <= 90
    val axis = remember(points, targetIntervals, minAxisStep, showSecondaryDots) {
        val allValues = buildList {
            points.forEach {
                if (it.value.isFinite()) add(it.value)
                if (showSecondaryDots) {
                    it.secondaryDotValue?.takeIf { d -> d.isFinite() }?.let(::add)
                }
            }
        }
        computeNiceAxisTicks(
            rawMin = allValues.minOrNull() ?: 0.0,
            rawMax = allValues.maxOrNull() ?: 1.0,
            targetIntervals = targetIntervals,
            forceZeroMin = false,
            minStep = minAxisStep,
            applyVisualMargin = true,
        )
    }
    val yRange = (axis.max - axis.min).coerceAtLeast(0.001)
    val axisHasFraction = remember(axis.ticksDescending) {
        axis.ticksDescending.any { abs(it - it.roundToInt()) > 0.001 }
    }
    val tickLabelTexts = remember(axis.ticksDescending, axis.step, axisHasFraction, axisFormatter) {
        axis.ticksDescending.map { tick ->
            axisFormatter?.invoke(tick) ?: formatCompactAxisNumber(tick, axis.step, forceOneDecimal = axisHasFraction)
        }
    }

    val hasLinearTime = remember(points) {
        points.size >= 2 && points.all { it.epochDay != null } &&
            (points.maxOf { it.epochDay!! } > points.minOf { it.epochDay!! })
    }
    // Only drop day-of-month ("MMM 'yy") on genuinely long spans (> 90 days) so Dec–Jan 1M windows keep dates distinct
    val useMonthYearAxis = remember(points, hasLinearTime) {
        if (!hasLinearTime) false
        else {
            val minD = points.minOf { it.epochDay!! }
            val maxD = points.maxOf { it.epochDay!! }
            (maxD - minD) > 90L && LocalDate.ofEpochDay(minD).year != LocalDate.ofEpochDay(maxD).year
        }
    }
    val spansMultipleYears = remember(points, hasLinearTime) {
        if (!hasLinearTime) false
        else LocalDate.ofEpochDay(points.minOf { it.epochDay!! }).year !=
            LocalDate.ofEpochDay(points.maxOf { it.epochDay!! }).year
    }
    val xFractions = remember(points, hasLinearTime) {
        if (points.size <= 1) {
            listOf(0.5f)
        } else if (hasLinearTime) {
            val minDay = points.minOf { it.epochDay!! }
            val maxDay = points.maxOf { it.epochDay!! }
            val daySpan = (maxDay - minDay).coerceAtLeast(1L).toFloat()
            points.map { ((it.epochDay!! - minDay) / daySpan).coerceIn(0f, 1f) }
        } else {
            points.indices.map { it.toFloat() / (points.size - 1) }
        }
    }

    val axisDateFmt = remember(useMonthYearAxis) {
        DateTimeFormatter.ofPattern(if (useMonthYearAxis) "MMM ''yy" else "MMM d", Locale.US)
    }
    val readoutDateFmt = remember(spansMultipleYears) {
        DateTimeFormatter.ofPattern(if (spansMultipleYears) "MMM d, ''yy" else "MMM d", Locale.US)
    }

    val startXLabel = remember(points, hasLinearTime, axisDateFmt) {
        if (hasLinearTime) LocalDate.ofEpochDay(points.first().epochDay!!).format(axisDateFmt)
        else points.first().xLabel
    }
    val endXLabel = remember(points, hasLinearTime, axisDateFmt) {
        if (hasLinearTime) LocalDate.ofEpochDay(points.last().epochDay!!).format(axisDateFmt)
        else points.last().xLabel
    }
    val midDateAnchor = remember(points, hasLinearTime, xFractions, axisDateFmt) {
        if (points.size <= 2) {
            null
        } else if (hasLinearTime) {
            val minDay = points.minOf { it.epochDay!! }
            val maxDay = points.maxOf { it.epochDay!! }
            val midDay = (minDay + maxDay + 1L) / 2L
            val frac = ((midDay - minDay).toFloat() / (maxDay - minDay).coerceAtLeast(1L).toFloat()).coerceIn(0.25f, 0.75f)
            val label = LocalDate.ofEpochDay(midDay).format(axisDateFmt)
            if (label == startXLabel || label == endXLabel) null else (label to frac)
        } else {
            val midIdx = points.size / 2
            val label = points[midIdx].xLabel
            if (label == startXLabel || label == endXLabel) null else (label to xFractions[midIdx])
        }
    }

    val activePoint = selectedIndex?.let { points.getOrNull(it) } ?: points.last()
    val activeDateLabel = remember(activePoint, readoutDateFmt, spansMultipleYears) {
        if (spansMultipleYears && activePoint.epochDay != null) {
            LocalDate.ofEpochDay(activePoint.epochDay).format(readoutDateFmt)
        } else {
            activePoint.xLabel
        }
    }

    val axisLabelStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp,
        lineHeight = 12.sp,
        fontFeatureSettings = "tnum",
        color = RepsColors.TextMuted,
    )
    val tickLayouts = remember(tickLabelTexts, axisLabelStyle, density) {
        tickLabelTexts.map { label ->
            textMeasurer.measure(text = label, style = axisLabelStyle, maxLines = 1)
        }
    }
    val startXLayout = remember(startXLabel, axisLabelStyle, density) {
        textMeasurer.measure(text = startXLabel, style = axisLabelStyle, maxLines = 1)
    }
    val endXLayout = remember(endXLabel, axisLabelStyle, density) {
        textMeasurer.measure(text = endXLabel, style = axisLabelStyle, maxLines = 1)
    }
    val midXLayout = remember(midDateAnchor, axisLabelStyle, density) {
        midDateAnchor?.let { (label, frac) ->
            textMeasurer.measure(text = label, style = axisLabelStyle, maxLines = 1) to frac
        }
    }

    val yAxisGapPx = with(density) { 6.dp.toPx() }
    val padLeftPx = with(density) { 6.dp.toPx() }
    val padRightPx = with(density) { 10.dp.toPx() }
    val maxTickWidthPx = tickLayouts.maxOfOrNull { it.size.width } ?: 0
    val maxTickHeightPx = tickLayouts.maxOfOrNull { it.size.height } ?: 12
    val xLabelHeightPx = maxOf(startXLayout.size.height, endXLayout.size.height)
    val yAxisAreaPx = maxTickWidthPx + yAxisGapPx
    val yAxisAreaDp = with(density) { yAxisAreaPx.toDp() }
    val xAxisAreaDp = with(density) { (xLabelHeightPx + 8.dp.toPx()).toDp() }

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
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TabularText(
                            text = valueFormatter(activePoint.value),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = RepsColors.TextPrimary,
                        )
                        if (!headlineTag.isNullOrBlank()) {
                            Text(
                                text = headlineTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = lineColor,
                                modifier = Modifier.padding(bottom = 3.dp),
                            )
                        }
                        TabularText(
                            text = activeDateLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selectedIndex != null) lineColor else RepsColors.TextSecondary,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                    val rightSubtext = when {
                        selectedIndex != null && activePoint.detailLabel.isNotBlank() -> activePoint.detailLabel
                        !deltaLabel.isNullOrBlank() -> deltaLabel
                        activePoint.detailLabel.isNotBlank() -> activePoint.detailLabel
                        else -> ""
                    }
                    if (rightSubtext.isNotEmpty()) {
                        val subColor = when {
                            selectedIndex != null -> RepsColors.TextSecondary
                            !deltaLabel.isNullOrBlank() && deltaPositive == true -> RepsColors.Gain
                            !deltaLabel.isNullOrBlank() && deltaPositive == false -> RepsColors.Alert
                            else -> RepsColors.TextSecondary
                        }
                        TabularText(
                            text = rightSubtext,
                            style = MaterialTheme.typography.bodySmall,
                            color = subColor,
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
                            contentDescription = "Expand chart",
                            tint = RepsColors.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 24.dp)
                    .padding(bottom = 4.dp)
                    .then(if (selectedIndex != null) Modifier.clickable { selectedIndex = null } else Modifier),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectedIndex != null) {
                    val detailPart = activePoint.detailLabel.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                    TabularText(
                        text = "${valueFormatter(activePoint.value)} · $activeDateLabel$detailPart",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = lineColor,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TabularText(
                            text = "${valueFormatter(activePoint.value)} · $activeDateLabel",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = RepsColors.TextPrimary,
                        )
                        if (!deltaLabel.isNullOrBlank()) {
                            val subColor = when (deltaPositive) {
                                true -> RepsColors.Gain
                                false -> RepsColors.Alert
                                null -> RepsColors.TextSecondary
                            }
                            TabularText(
                                text = deltaLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = subColor,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        val lineGridBaseColor = RepsColors.BorderStrong
        val lineGridColor = RepsColors.Border
        val lineSurfaceColor = RepsColors.Surface
        val lineScrubColor = RepsColors.TextMuted

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight + xAxisAreaDp)
                .pointerInput(points, xFractions, yAxisAreaPx, padLeftPx, padRightPx) {
                    detectTapGestures { offset ->
                        val plotLeft = yAxisAreaPx + padLeftPx
                        val plotRight = (size.width - padRightPx).coerceAtLeast(plotLeft + 1f)
                        val idx = nearestPointIndexInRange(offset.x, plotLeft, plotRight, xFractions)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedIndex = if (idx == selectedIndex) null else idx
                    }
                }
                .pointerInput(points, xFractions, yAxisAreaPx, padLeftPx, padRightPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            val plotLeft = yAxisAreaPx + padLeftPx
                            val plotRight = (size.width - padRightPx).coerceAtLeast(plotLeft + 1f)
                            val idx = nearestPointIndexInRange(startOffset.x, plotLeft, plotRight, xFractions)
                            if (idx != selectedIndex) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedIndex = idx
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val plotLeft = yAxisAreaPx + padLeftPx
                            val plotRight = (size.width - padRightPx).coerceAtLeast(plotLeft + 1f)
                            val idx = nearestPointIndexInRange(change.position.x, plotLeft, plotRight, xFractions)
                            if (idx != selectedIndex) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedIndex = idx
                            }
                        },
                    )
                },
        ) {
            val padTop = maxOf(8.dp.toPx(), maxTickHeightPx / 2f + 2.dp.toPx())
            val xAxisTopGap = 6.dp.toPx()
            val baselineY = (size.height - xLabelHeightPx - xAxisTopGap - 2.dp.toPx()).coerceAtLeast(padTop + 1f)
            val plotHeight = (baselineY - padTop).coerceAtLeast(1f)

            val gridStartX = yAxisAreaPx
            val plotLeft = gridStartX + padLeftPx
            val plotRight = (size.width - padRightPx).coerceAtLeast(plotLeft + 1f)
            val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)
            val gridCount = (tickLayouts.size - 1).coerceAtLeast(1)

            tickLayouts.forEachIndexed { i, layout ->
                val y = padTop + plotHeight * (i.toFloat() / gridCount.toFloat())
                drawLine(
                    color = if (i == gridCount) lineGridBaseColor else lineGridColor,
                    start = Offset(gridStartX, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                )
                val labelX = (gridStartX - yAxisGapPx - layout.size.width).coerceAtLeast(0f)
                val labelY = (y - layout.size.height / 2f).coerceIn(0f, (baselineY - layout.size.height / 2f).coerceAtLeast(0f))
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(labelX, labelY),
                )
            }

            fun xForIndex(i: Int): Float = plotLeft + xFractions[i] * plotWidth

            fun yForValue(v: Double): Float {
                val safeV = if (v.isFinite()) v else axis.min
                val normalized = ((safeV - axis.min) / yRange).toFloat().coerceIn(0f, 1f)
                return padTop + plotHeight * (1f - normalized)
            }

            val coords = points.mapIndexed { idx, p ->
                Offset(xForIndex(idx), yForValue(p.value))
            }

            // Show daily scatter dots cleanly up to 90 readings; hide on multi-year All spans to prevent smudge
            if (showSecondaryDots) {
                val (secondaryRadiusPx, secondaryAlphaScale) = when {
                    points.size <= 45 -> 2.4.dp.toPx() to 0.95f
                    else -> 1.7.dp.toPx() to 0.65f
                }
                val dotColor = secondaryDotColor.copy(alpha = (secondaryDotColor.alpha * secondaryAlphaScale).coerceIn(0.15f, 1f))
                points.forEachIndexed { idx, point ->
                    val dotVal = point.secondaryDotValue?.takeIf { it.isFinite() } ?: return@forEachIndexed
                    drawCircle(
                        color = dotColor,
                        radius = secondaryRadiusPx,
                        center = Offset(xForIndex(idx), yForValue(dotVal)),
                    )
                }
            }

            if (coords.size >= 2) {
                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) {
                        lineTo(coords[i].x, coords[i].y)
                    }
                }
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(
                        width = 2.25.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }

            if (coords.size <= 36) {
                coords.forEach { pt ->
                    drawCircle(
                        color = lineSurfaceColor,
                        radius = 3.2.dp.toPx(),
                        center = pt,
                    )
                    drawCircle(
                        color = lineColor,
                        radius = 2.2.dp.toPx(),
                        center = pt,
                    )
                }
            }

            val activeIdx = selectedIndex ?: coords.lastIndex
            val activeCoord = coords[activeIdx]
            if (selectedIndex != null) {
                drawLine(
                    color = lineScrubColor,
                    start = Offset(activeCoord.x, padTop),
                    end = Offset(activeCoord.x, baselineY),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            drawCircle(
                color = lineSurfaceColor,
                radius = 5.5.dp.toPx(),
                center = activeCoord,
            )
            drawCircle(
                color = lineColor,
                radius = 3.8.dp.toPx(),
                center = activeCoord,
            )

            // X-axis date labels measured & collision-checked in Canvas coordinates
            val xLabelY = baselineY + xAxisTopGap
            if (points.size == 1) {
                val cx = (plotLeft + plotWidth / 2f - startXLayout.size.width / 2f)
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
                        val idealX = (plotLeft + plotWidth * frac - midLayout.size.width / 2f)
                            .coerceIn(leftLimit, rightLimit)
                        drawText(midLayout, topLeft = Offset(idealX, xLabelY))
                    }
                }
            }
        }

        if (!primaryLegendLabel.isNullOrBlank() || !secondaryLegendLabel.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = yAxisAreaDp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!primaryLegendLabel.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(12.dp)
                                .height(2.5.dp)
                                .background(lineColor, RoundedCornerShape(1.dp)),
                        )
                        Text(
                            text = primaryLegendLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = RepsColors.TextMuted,
                        )
                    }
                }
                if (!secondaryLegendLabel.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(secondaryDotColor),
                        )
                        Text(
                            text = secondaryLegendLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = RepsColors.TextMuted,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Borderless flat Canvas bar chart for weekly training telemetry anchored flush on the 0 baseline,
 * with `TextMeasurer`-aligned axis labels, slot-bounded adaptive bar widths (safe up to 156+ weeks),
 * and sticky touch scrubbing.
 */
@Composable
fun WeeklyTrendBarChart(
    points: List<TrendBarPoint>,
    barColor: Color,
    valueFormatter: (Double) -> String,
    modifier: Modifier = Modifier,
    axisFormatter: ((Double) -> String)? = null,
    minAxisStep: Double = 1.0,
    avgLegendPrefix: String = "Active week average",
    chartHeight: Dp = 248.dp,
    emptyMessage: String = "No sessions in this range.",
    showHeader: Boolean = true,
    onExpand: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }

    if (points.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(chartHeight),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = emptyMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = RepsColors.TextMuted,
            )
        }
        return
    }

    val targetIntervals = when {
        chartHeight >= 300.dp -> 5
        chartHeight >= 210.dp -> 4
        else -> 3
    }
    val axis = remember(points, targetIntervals, minAxisStep) {
        computeNiceAxisTicks(
            rawMin = 0.0,
            rawMax = points.mapNotNull { it.value.takeIf { v -> v.isFinite() } }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0,
            targetIntervals = targetIntervals,
            forceZeroMin = true,
            minStep = minAxisStep,
        )
    }
    val axisHasFraction = remember(axis.ticksDescending) {
        axis.ticksDescending.any { abs(it - it.roundToInt()) > 0.001 }
    }
    val tickLabelTexts = remember(axis.ticksDescending, axis.step, axisHasFraction, axisFormatter) {
        axis.ticksDescending.map { tick ->
            axisFormatter?.invoke(tick) ?: formatCompactAxisNumber(tick, axis.step, forceOneDecimal = axisHasFraction)
        }
    }
    val nonZeroValues = remember(points) { points.map { it.value }.filter { it.isFinite() && it > 0.0 } }
    val avgValue = remember(nonZeroValues) {
        if (nonZeroValues.isNotEmpty()) nonZeroValues.average() else null
    }
    val activePoint = selectedIndex?.let { points.getOrNull(it) } ?: points.last()

    val useMonthYearAxis = remember(points) {
        val days = points.mapNotNull { it.epochDay }
        if (days.size < 2) false
        else {
            val minD = days.min()
            val maxD = days.max()
            (maxD - minD) > 90L && LocalDate.ofEpochDay(minD).year != LocalDate.ofEpochDay(maxD).year
        }
    }
    val axisDateFmt = remember(useMonthYearAxis) {
        DateTimeFormatter.ofPattern(if (useMonthYearAxis) "MMM ''yy" else "MMM d", Locale.US)
    }
    fun xLabelFor(pt: TrendBarPoint): String =
        if (useMonthYearAxis && pt.epochDay != null) LocalDate.ofEpochDay(pt.epochDay).format(axisDateFmt) else pt.xLabel

    val startXLabel = remember(points, axisDateFmt) { xLabelFor(points.first()) }
    val endXLabel = remember(points, axisDateFmt) { xLabelFor(points.last()) }
    val midXAnchor = remember(points, axisDateFmt, startXLabel, endXLabel) {
        if (points.size > 2) {
            val midIdx = points.size / 2
            val label = xLabelFor(points[midIdx])
            if (label == startXLabel || label == endXLabel) null
            else label to ((midIdx + 0.5f) / points.size.toFloat())
        } else {
            null
        }
    }

    val axisLabelStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp,
        lineHeight = 12.sp,
        fontFeatureSettings = "tnum",
        color = RepsColors.TextMuted,
    )
    val tickLayouts = remember(tickLabelTexts, axisLabelStyle, density) {
        tickLabelTexts.map { label ->
            textMeasurer.measure(text = label, style = axisLabelStyle, maxLines = 1)
        }
    }
    val startXLayout = remember(startXLabel, axisLabelStyle, density) {
        textMeasurer.measure(text = startXLabel, style = axisLabelStyle, maxLines = 1)
    }
    val endXLayout = remember(endXLabel, axisLabelStyle, density) {
        textMeasurer.measure(text = endXLabel, style = axisLabelStyle, maxLines = 1)
    }
    val midXLayout = remember(midXAnchor, axisLabelStyle, density) {
        midXAnchor?.let { (label, frac) ->
            textMeasurer.measure(text = label, style = axisLabelStyle, maxLines = 1) to frac
        }
    }

    val yAxisGapPx = with(density) { 6.dp.toPx() }
    val padHorizontalPx = with(density) { 4.dp.toPx() }
    val maxTickWidthPx = tickLayouts.maxOfOrNull { it.size.width } ?: 0
    val maxTickHeightPx = tickLayouts.maxOfOrNull { it.size.height } ?: 12
    val xLabelHeightPx = maxOf(startXLayout.size.height, endXLayout.size.height)
    val yAxisAreaPx = maxTickWidthPx + yAxisGapPx
    val yAxisAreaDp = with(density) { yAxisAreaPx.toDp() }
    val xAxisAreaDp = with(density) { (xLabelHeightPx + 8.dp.toPx()).toDp() }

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
                            text = valueFormatter(activePoint.value),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = RepsColors.TextPrimary,
                        )
                        TabularText(
                            text = activePoint.rangeLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selectedIndex != null) barColor else RepsColors.TextSecondary,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                    if (activePoint.detailLabel.isNotBlank()) {
                        TabularText(
                            text = activePoint.detailLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = RepsColors.TextSecondary,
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
                            contentDescription = "Expand chart",
                            tint = RepsColors.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 24.dp)
                    .padding(bottom = 4.dp)
                    .then(if (selectedIndex != null) Modifier.clickable { selectedIndex = null } else Modifier),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val detail = activePoint.detailLabel.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                TabularText(
                    text = "${activePoint.rangeLabel} · ${valueFormatter(activePoint.value)}$detail",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (selectedIndex != null) barColor else RepsColors.TextSecondary,
                )
            }
        }

        val barGridBaseColor = RepsColors.BorderStrong
        val barGridColor = RepsColors.Border
        val barAvgColor = RepsColors.TextSecondary
        val barMarkerColor = RepsColors.TextPrimary

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight + xAxisAreaDp)
                .pointerInput(points, yAxisAreaPx, padHorizontalPx) {
                    detectTapGestures { offset ->
                        val plotLeft = yAxisAreaPx + padHorizontalPx
                        val plotRight = (size.width - padHorizontalPx).coerceAtLeast(plotLeft + 1f)
                        val idx = slotIndexInRange(offset.x, plotLeft, plotRight, points.size)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedIndex = if (idx == selectedIndex) null else idx
                    }
                }
                .pointerInput(points, yAxisAreaPx, padHorizontalPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { start ->
                            val plotLeft = yAxisAreaPx + padHorizontalPx
                            val plotRight = (size.width - padHorizontalPx).coerceAtLeast(plotLeft + 1f)
                            val idx = slotIndexInRange(start.x, plotLeft, plotRight, points.size)
                            if (idx != selectedIndex) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedIndex = idx
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val plotLeft = yAxisAreaPx + padHorizontalPx
                            val plotRight = (size.width - padHorizontalPx).coerceAtLeast(plotLeft + 1f)
                            val idx = slotIndexInRange(change.position.x, plotLeft, plotRight, points.size)
                            if (idx != selectedIndex) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedIndex = idx
                            }
                        },
                    )
                },
        ) {
            val padTop = maxOf(8.dp.toPx(), maxTickHeightPx / 2f + 2.dp.toPx())
            val xAxisTopGap = 6.dp.toPx()
            val baselineY = (size.height - xLabelHeightPx - xAxisTopGap - 2.dp.toPx()).coerceAtLeast(padTop + 1f)
            val plotH = (baselineY - padTop).coerceAtLeast(1f)

            val gridStartX = yAxisAreaPx
            val plotLeft = gridStartX + padHorizontalPx
            val plotRight = (size.width - padHorizontalPx).coerceAtLeast(plotLeft + 1f)
            val plotW = (plotRight - plotLeft).coerceAtLeast(1f)
            val gridCount = (tickLayouts.size - 1).coerceAtLeast(1)

            val avgY = if (avgValue != null && axis.max > 0.0) {
                padTop + plotH * (1f - (avgValue / axis.max).toFloat().coerceIn(0f, 1f))
            } else {
                null
            }
            val collisionThresholdPx = 10.dp.toPx()

            tickLayouts.forEachIndexed { i, layout ->
                val y = padTop + plotH * (i.toFloat() / gridCount.toFloat())
                val isBaseline = i == gridCount
                val nearAvg = !isBaseline && avgY != null && abs(y - avgY) < collisionThresholdPx
                drawLine(
                    color = when {
                        isBaseline -> barGridBaseColor
                        nearAvg -> barGridColor.copy(alpha = 0.55f)
                        else -> barGridColor
                    },
                    start = Offset(gridStartX, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                )
                val labelX = (gridStartX - yAxisGapPx - layout.size.width).coerceAtLeast(0f)
                val labelY = (y - layout.size.height / 2f).coerceIn(0f, (baselineY - layout.size.height / 2f).coerceAtLeast(0f))
                drawText(layout, topLeft = Offset(labelX, labelY))
            }

            if (avgY != null) {
                drawLine(
                    color = barAvgColor.copy(alpha = 0.60f),
                    start = Offset(gridStartX, avgY),
                    end = Offset(size.width, avgY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()), 0f),
                )
            }

            val slotW = plotW / points.size
            val barW = computeAdaptiveBarWidthPx(slotW, 28.dp.toPx(), fillRatio = 0.66f)
            val cornerRadiusPx = minOf(3.dp.toPx(), barW / 2f)
            val corner = CornerRadius(cornerRadiusPx, cornerRadiusPx)
            val activeIdx = selectedIndex ?: points.lastIndex

            points.forEachIndexed { idx, pt ->
                val safeVal = if (pt.value.isFinite()) pt.value else 0.0
                val frac = if (axis.max > 0.0) (safeVal / axis.max).toFloat().coerceIn(0f, 1f) else 0f
                val left = plotLeft + idx * slotW + (slotW - barW) / 2f
                val isActive = idx == activeIdx
                if (safeVal > 0.0) {
                    val barH = (plotH * frac).coerceAtLeast(3.dp.toPx())
                    val top = baselineY - barH
                    drawRoundRect(
                        color = if (isActive) barColor else barColor.copy(alpha = 0.60f),
                        topLeft = Offset(left, top),
                        size = Size(barW, barH),
                        cornerRadius = corner,
                    )
                    if (isActive && selectedIndex != null) {
                        drawLine(
                            color = barMarkerColor,
                            start = Offset(left, (top - 2.dp.toPx()).coerceAtLeast(padTop)),
                            end = Offset(left + barW, (top - 2.dp.toPx()).coerceAtLeast(padTop)),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                } else if (isActive && selectedIndex != null) {
                    // Subtle marker when scrubbing onto a 0-volume rest week/month
                    val cx = left + barW / 2f
                    drawLine(
                        color = barMarkerColor,
                        start = Offset(cx, baselineY - 8.dp.toPx()),
                        end = Offset(cx, baselineY),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            val xLabelY = baselineY + xAxisTopGap
            if (points.size == 1) {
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

        if (avgValue != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = yAxisAreaDp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Canvas(modifier = Modifier.width(12.dp).height(2.dp)) {
                    drawLine(
                        color = barAvgColor.copy(alpha = 0.70f),
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()), 0f),
                    )
                }
                TabularText(
                    text = "$avgLegendPrefix: ${valueFormatter(avgValue)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = RepsColors.TextMuted,
                )
            }
        }
    }
}

/**
 * Full-viewport modal dialog for enlarged chart inspection.
 * Uses [FullscreenChartContent] so production dialogs and JVM screenshot tests render identically.
 */
@Composable
fun FullscreenChartDialog(
    title: String,
    subtitle: String,
    kpis: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    controlsContent: (@Composable () -> Unit)? = null,
    footerContent: (@Composable () -> Unit)? = null,
    chartContent: @Composable (Dp) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val view = LocalView.current
        val isLightTheme = RepsColors.IsLight
        SideEffect {
            val dialogWindow = (view.parent as? DialogWindowProvider)?.window
            if (dialogWindow != null) {
                val controller = WindowCompat.getInsetsController(dialogWindow, view)
                controller.isAppearanceLightStatusBars = isLightTheme
                controller.isAppearanceLightNavigationBars = isLightTheme
            }
        }
        FullscreenChartContent(
            title = title,
            subtitle = subtitle,
            kpis = kpis,
            onDismiss = onDismiss,
            controlsContent = controlsContent,
            footerContent = footerContent,
            chartContent = chartContent,
        )
    }
}

/**
 * Edge-to-edge fullscreen chart layout with explicit title, compact stat bar, optional interactive
 * controls, well-proportioned Canvas plot, and optional scrollable session/reading footer.
 */
@Composable
fun FullscreenChartContent(
    title: String,
    subtitle: String,
    kpis: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    controlsContent: (@Composable () -> Unit)? = null,
    footerContent: (@Composable () -> Unit)? = null,
    chartContent: @Composable (Dp) -> Unit,
) {
    var dragDismissOffsetY by remember { mutableFloatStateOf(0f) }
    val dismissThresholdPx = with(LocalDensity.current) { 96.dp.toPx() }
    val haptic = LocalHapticFeedback.current

    Surface(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { translationY = dragDismissOffsetY.coerceAtLeast(0f) },
        color = RepsColors.Canvas,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            // Drag-down pill + header lets users dismiss fullscreen charts smoothly with a thumb swipe down
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, dragAmount ->
                                if (dragAmount > 0f || dragDismissOffsetY > 0f) {
                                    change.consume()
                                    dragDismissOffsetY = (dragDismissOffsetY + dragAmount).coerceAtLeast(0f)
                                }
                            },
                            onDragEnd = {
                                if (dragDismissOffsetY >= dismissThresholdPx) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDismiss()
                                }
                                dragDismissOffsetY = 0f
                            },
                            onDragCancel = { dragDismissOffsetY = 0f },
                        )
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(RepsColors.BorderStrong),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = RepsColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = RepsColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close fullscreen chart",
                            tint = RepsColors.TextPrimary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
            Spacer(modifier = Modifier.height(10.dp))

            if (controlsContent != null) {
                controlsContent()
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (kpis.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(RepsColors.Surface)
                        .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    kpis.forEach { (label, value) ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.Start,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = RepsColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            TabularText(
                                text = value,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = RepsColors.TextPrimary,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                val isCompactHeight = maxHeight < 260.dp
                val plotHeight = if (footerContent != null && !isCompactHeight) {
                    (maxHeight * 0.50f).coerceIn(180.dp, 340.dp)
                } else {
                    (maxHeight - 76.dp).coerceIn(136.dp, 500.dp)
                }
                val contentMod = if (isCompactHeight) {
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                } else {
                    Modifier.fillMaxSize()
                }
                Column(
                    modifier = contentMod,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(RepsColors.Surface)
                            .border(1.dp, RepsColors.Border, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                    ) {
                        chartContent(plotHeight)
                    }

                    if (footerContent != null && !isCompactHeight) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        ) {
                            footerContent()
                        }
                    }
                }
            }
        }
    }
}

private fun nearestPointIndexInRange(
    touchX: Float,
    plotLeft: Float,
    plotRight: Float,
    xFractions: List<Float>,
): Int {
    if (xFractions.size <= 1) return 0
    val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)
    val rel = ((touchX - plotLeft) / plotWidth).coerceIn(0f, 1f)
    var bestIdx = 0
    var bestDist = Float.MAX_VALUE
    xFractions.forEachIndexed { idx, frac ->
        val d = abs(frac - rel)
        if (d < bestDist) {
            bestDist = d
            bestIdx = idx
        }
    }
    return bestIdx
}

private fun slotIndexInRange(touchX: Float, plotLeft: Float, plotRight: Float, count: Int): Int {
    if (count <= 1) return 0
    val plotW = (plotRight - plotLeft).coerceAtLeast(1f)
    val rel = ((touchX - plotLeft) / plotW).coerceIn(0f, 0.9999f)
    return floor(rel * count).toInt().coerceIn(0, count - 1)
}

/**
 * Interactive 16-week consistency grid with tap-to-inspect readout bar,
 * weekday axis, clamped month markers, and OLED amber intensity ramp.
 */
@Composable
fun ConsistencyGridCanvas(
    cells: List<HeatmapDayCell>,
    modifier: Modifier = Modifier,
) {
    val weeks = 16
    val daysPerWeek = 7
    val haptic = LocalHapticFeedback.current
    var selectedCellIndex by remember(cells) { mutableStateOf<Int?>(null) }

    val accent = RepsColors.Accent
    val accentSubtle = RepsColors.AccentSubtle
    val emptyTile = RepsColors.SurfaceRaised
    val colors = remember(accent, accentSubtle, emptyTile) {
        listOf(
            emptyTile,
            accentSubtle,
            accent.copy(alpha = 0.56f),
            accent,
        )
    }

    val monthLabels = remember(cells) {
        val fmt = DateTimeFormatter.ofPattern("MMM", Locale.US)
        val result = mutableListOf<Pair<Int, String>>()
        var lastMonth = -1
        for (week in 0 until weeks) {
            val cell = cells.getOrNull(week * daysPerWeek) ?: continue
            val m = cell.date.monthValue
            if (m != lastMonth) {
                if (result.isEmpty() || week - result.last().first >= 2) {
                    result.add(week to cell.date.format(fmt))
                }
                lastMonth = m
            }
        }
        result
    }

    val activeDaysCount = remember(cells) { cells.count { it.setCount > 0 } }
    val selectedCell = selectedCellIndex?.let { cells.getOrNull(it) }
    val inspectDateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val readout = if (selectedCell != null) {
                val datePart = selectedCell.date.format(inspectDateFmt)
                if (selectedCell.setCount > 0) {
                    val setWord = if (selectedCell.setCount == 1) "1 set" else "${selectedCell.setCount} sets"
                    if (selectedCell.volumeKg > 0.0) {
                        "$datePart · $setWord · ${formatTonnageCompact(selectedCell.volumeKg)}"
                    } else {
                        "$datePart · $setWord"
                    }
                } else {
                    "$datePart · Rest day"
                }
            } else {
                "$activeDaysCount active days"
            }
            TabularText(
                text = readout,
                style = MaterialTheme.typography.bodySmall,
                color = if (selectedCell != null) RepsColors.Accent else RepsColors.TextSecondary,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, bottom = 4.dp)
                .heightIn(min = 16.dp),
        ) {
            val colWidth = maxWidth / weeks
            val maxOffset = (maxWidth - 32.dp).coerceAtLeast(0.dp)
            monthLabels.forEach { (weekIdx, label) ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = RepsColors.TextMuted,
                    maxLines = 1,
                    modifier = Modifier.offset(x = (colWidth * weekIdx).coerceAtMost(maxOffset)),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .width(20.dp)
                    .height(132.dp),
            ) {
                val step = maxHeight / daysPerWeek
                listOf(0 to "M", 2 to "W", 4 to "F").forEach { (rowIdx, dayLetter) ->
                    Text(
                        text = dayLetter,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = RepsColors.TextMuted,
                        maxLines = 1,
                        modifier = Modifier.offset(y = (step * rowIdx + 1.dp).coerceAtMost((maxHeight - 14.dp).coerceAtLeast(0.dp))),
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            val heatmapSelectedBorderColor = RepsColors.TextPrimary
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(132.dp)
                    .pointerInput(cells) {
                        detectTapGestures { offset ->
                            val week = ((offset.x / size.width.coerceAtLeast(1)) * weeks).toInt().coerceIn(0, weeks - 1)
                            val day = ((offset.y / size.height.coerceAtLeast(1)) * daysPerWeek).toInt().coerceIn(0, daysPerWeek - 1)
                            val idx = week * daysPerWeek + day
                            if (idx in cells.indices) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedCellIndex = if (selectedCellIndex == idx) null else idx
                            }
                        }
                    }
                    .pointerInput(cells) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                val week = ((offset.x / size.width.coerceAtLeast(1)) * weeks).toInt().coerceIn(0, weeks - 1)
                                val day = ((offset.y / size.height.coerceAtLeast(1)) * daysPerWeek).toInt().coerceIn(0, daysPerWeek - 1)
                                val idx = week * daysPerWeek + day
                                if (idx in cells.indices && idx != selectedCellIndex) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedCellIndex = idx
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val week = ((change.position.x / size.width.coerceAtLeast(1)) * weeks).toInt().coerceIn(0, weeks - 1)
                                val day = ((change.position.y / size.height.coerceAtLeast(1)) * daysPerWeek).toInt().coerceIn(0, daysPerWeek - 1)
                                val idx = week * daysPerWeek + day
                                if (idx in cells.indices && idx != selectedCellIndex) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedCellIndex = idx
                                }
                            },
                        )
                    },
            ) {
                val gap = 3.dp.toPx()
                val cellW = ((size.width - gap * (weeks - 1)) / weeks).coerceAtLeast(4f)
                val cellH = ((size.height - gap * (daysPerWeek - 1)) / daysPerWeek).coerceAtLeast(4f)
                val cellSize = minOf(cellW, cellH)
                val xStep = if (weeks > 1) (size.width - cellSize) / (weeks - 1) else 0f
                val yStep = if (daysPerWeek > 1) (size.height - cellSize) / (daysPerWeek - 1) else 0f
                val radius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())

                cells.forEachIndexed { idx, cell ->
                    val week = idx / daysPerWeek
                    val day = idx % daysPerWeek
                    if (week < weeks) {
                        val left = week * xStep
                        val top = day * yStep
                        drawRoundRect(
                            color = colors[cell.intensityLevel.coerceIn(0, 3)],
                            topLeft = Offset(left, top),
                            size = Size(cellSize, cellSize),
                            cornerRadius = radius,
                        )
                        if (selectedCellIndex == idx) {
                            drawRoundRect(
                                color = heatmapSelectedBorderColor,
                                topLeft = Offset(left, top),
                                size = Size(cellSize, cellSize),
                                cornerRadius = radius,
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Less",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = RepsColors.TextMuted,
            )
            Spacer(modifier = Modifier.width(5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                colors.forEach { swatch ->
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(swatch),
                    )
                }
            }
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "More",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = RepsColors.TextMuted,
            )
        }
    }
}

/**
 * Honest relative horizontal bar chart with count, `%` share, and optional tap-to-filter.
 */
@Composable
fun BreakdownBarList(
    items: List<BreakdownBarItem>,
    selectedKey: String? = null,
    onSelectKey: ((String) -> Unit)? = null,
    emptyMessage: String = "No data in this timeframe.",
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        Text(
            text = emptyMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = RepsColors.TextMuted,
        )
        return
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            val isSelected = selectedKey != null && selectedKey.equals(item.key, ignoreCase = true)
            val fraction = (item.sharePercent / 100.0).toFloat().coerceIn(0.03f, 1f)
            val rowMod = if (onSelectKey != null) {
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isSelected) RepsColors.SurfaceRaised else Color.Transparent)
                    .then(
                        if (isSelected) {
                            Modifier.border(1.dp, RepsColors.Accent.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onSelectKey(item.key) }
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
            }

            Column(modifier = rowMod, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isSelected) RepsColors.Accent else RepsColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TabularText(
                            text = item.valueText,
                            style = MaterialTheme.typography.labelLarge,
                            color = RepsColors.TextPrimary,
                        )
                        TabularText(
                            text = "${item.sharePercent.roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = RepsColors.TextMuted,
                            textAlign = TextAlign.End,
                            modifier = Modifier.widthIn(min = 38.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(RepsColors.InputSurface),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(7.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(item.color),
                    )
                }
            }
        }
    }
}

/** Compact Mon–Sun workout cadence vertical bar chart (scales cleanly with `fontScale`). */
@Composable
fun DayOfWeekBarChart(
    counts: List<DayOfWeekCount>,
    modifier: Modifier = Modifier,
) {
    val maxCount = counts.maxOfOrNull { it.workoutCount }?.coerceAtLeast(1) ?: 1
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        counts.forEach { day ->
            val frac = (day.workoutCount.toFloat() / maxCount.toFloat()).coerceIn(0f, 1f)
            val isPeak = day.workoutCount > 0 && day.workoutCount == maxCount
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                TabularText(
                    text = if (day.workoutCount > 0) day.workoutCount.toString() else " ",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (isPeak) RepsColors.Accent else RepsColors.TextSecondary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(76.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    val barHeight = if (day.workoutCount > 0) {
                        (76.dp * frac).coerceAtLeast(6.dp)
                    } else {
                        3.dp
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(barHeight)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(
                                when {
                                    day.workoutCount == 0 -> RepsColors.InputSurface
                                    isPeak -> RepsColors.Accent
                                    else -> RepsColors.ChartBlue.copy(alpha = 0.78f)
                                },
                            ),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = day.shortLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (isPeak) RepsColors.TextPrimary else RepsColors.TextMuted,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Proportional 3-bucket rep-range distribution bar (Strength / Hypertrophy / Endurance). */
@Composable
fun RepRangeDistributionVisual(
    buckets: List<RepRangeBucket>,
    modifier: Modifier = Modifier,
) {
    val totalSets = buckets.sumOf { it.setCount }
    if (totalSets == 0) {
        Text(
            text = "No rep-based sets in this timeframe.",
            style = MaterialTheme.typography.bodyMedium,
            color = RepsColors.TextMuted,
        )
        return
    }
    val bucketColors = listOf(RepsColors.Accent, RepsColors.ChartBlue, RepsColors.Gain)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(RepsColors.InputSurface),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            buckets.forEachIndexed { idx, bucket ->
                if (bucket.setCount > 0) {
                    Box(
                        modifier = Modifier
                            .weight(bucket.setCount.toFloat())
                            .height(12.dp)
                            .background(bucketColors.getOrElse(idx) { RepsColors.ChartBlue }),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            buckets.forEachIndexed { idx, bucket ->
                val color = bucketColors.getOrElse(idx) { RepsColors.ChartBlue }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(color),
                        )
                        Text(
                            text = bucket.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = RepsColors.TextSecondary,
                            maxLines = 1,
                        )
                    }
                    TabularText(
                        text = "${bucket.sharePercent.roundToInt()}% (${bucket.setCount})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = RepsColors.TextPrimary,
                    )
                    Text(
                        text = bucket.label.substringAfter(' '),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = RepsColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Flat horizontal bar chart for weekly working sets per muscle group. */
@Composable
fun MuscleVolumeBarList(
    volumeByCategory: List<Pair<String, Int>>,
    modifier: Modifier = Modifier,
) {
    val total = volumeByCategory.sumOf { it.second }.coerceAtLeast(1)
    BreakdownBarList(
        items = volumeByCategory.map { (cat, sets) ->
            BreakdownBarItem(
                key = cat,
                label = cat,
                valueText = if (sets == 1) "1 set" else "$sets sets",
                sharePercent = (sets * 100.0) / total,
                color = MuscleGroupColors.colorFor(cat),
            )
        },
        emptyMessage = "No sets in the last 7 days.",
        modifier = modifier,
    )
}

/** Tactile Olympic barbell sleeve diagram showing proportional IWF bumper plates per side (tap a plate to unload). */
@Composable
fun BarbellPlateVisual(
    breakdown: PlateBreakdown,
    onTapLoadedPlate: ((Double) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val plateStrokeColor = RepsColors.BorderStrong
    val labelPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
        }
    }
    // Cached horizontal hitboxes for tap-to-unload directly on the sleeve
    val plateHitBoxes = remember { mutableListOf<Triple<Float, Float, Double>>() }
    val latestOnTapLoadedPlate by androidx.compose.runtime.rememberUpdatedState(onTapLoadedPlate)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(108.dp)
                .then(
                    if (onTapLoadedPlate != null) {
                        Modifier.pointerInput(breakdown.platesPerSide) {
                            detectTapGestures { offset ->
                                val hit = plateHitBoxes.firstOrNull { (l, r, _) -> offset.x in l..r }
                                if (hit != null) {
                                    latestOnTapLoadedPlate?.invoke(hit.third)
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            plateHitBoxes.clear()
            val cy = size.height / 2f
            val barLeft = 8.dp.toPx()
            val collarX = size.width * 0.28f
            val sleeveEnd = size.width - 8.dp.toPx()

            // Knurled steel shaft with metallic top sheen
            drawRect(
                color = Color(0xFF64748B),
                topLeft = Offset(barLeft, cy - 3.5.dp.toPx()),
                size = Size(collarX - barLeft, 7.dp.toPx()),
            )
            drawRect(
                color = Color(0xFF94A3B8).copy(alpha = 0.55f),
                topLeft = Offset(barLeft, cy - 3.5.dp.toPx()),
                size = Size(collarX - barLeft, 2.dp.toPx()),
            )
            // Subtle knurl tick marks along the grip shaft
            val knurlStep = 5.dp.toPx()
            var kx = barLeft + 8.dp.toPx()
            while (kx < collarX - 8.dp.toPx()) {
                drawLine(
                    color = Color(0xFF334155).copy(alpha = 0.55f),
                    start = Offset(kx, cy - 3.dp.toPx()),
                    end = Offset(kx, cy + 3.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
                kx += knurlStep
            }

            // Machined inner collar + bevel
            drawRoundRect(
                color = Color(0xFF94A3B8),
                topLeft = Offset(collarX, cy - 14.dp.toPx()),
                size = Size(8.dp.toPx(), 28.dp.toPx()),
                cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
            )
            drawRect(
                color = Color(0xFFE2E8F0).copy(alpha = 0.55f),
                topLeft = Offset(collarX + 1.dp.toPx(), cy - 12.dp.toPx()),
                size = Size(2.dp.toPx(), 24.dp.toPx()),
            )

            // Rotating chrome sleeve
            drawRoundRect(
                color = Color(0xFF475569),
                topLeft = Offset(collarX + 8.dp.toPx(), cy - 5.dp.toPx()),
                size = Size(sleeveEnd - (collarX + 8.dp.toPx()), 10.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
            )
            drawRect(
                color = Color(0xFFCBD5E1).copy(alpha = 0.35f),
                topLeft = Offset(collarX + 8.dp.toPx(), cy - 4.dp.toPx()),
                size = Size(sleeveEnd - (collarX + 8.dp.toPx()), 2.5.dp.toPx()),
            )

            var cursorX = collarX + 11.dp.toPx()
            val gapPx = 2.5.dp.toPx()
            // Compress slightly if loading 8+ plates on a heavy squat/deadlift so every plate stays visible
            val totalRawW = breakdown.platesPerSide.sumOf { plateWidthDp(it).toDouble() }.toFloat().dp.toPx() +
                (breakdown.platesPerSide.size * gapPx)
            val availW = (sleeveEnd - cursorX - 6.dp.toPx()).coerceAtLeast(24f)
            val widthScale = if (totalRawW > availW) (availW / totalRawW).coerceAtLeast(0.55f) else 1f

            breakdown.platesPerSide.forEach { plateKg ->
                val plateColor = iwfPlateColorForKg(plateKg)
                val plateHeight = plateHeightDp(plateKg).dp.toPx()
                val plateWidth = (plateWidthDp(plateKg).dp.toPx() * widthScale).coerceAtLeast(6.dp.toPx())
                if (cursorX + plateWidth <= sleeveEnd - 2.dp.toPx()) {
                    val topY = cy - plateHeight / 2f
                    drawRoundRect(
                        color = plateColor,
                        topLeft = Offset(cursorX, topY),
                        size = Size(plateWidth, plateHeight),
                        cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                    )
                    // Subtle top/left chamfer glint for realistic bumper depth
                    drawRect(
                        color = Color.White.copy(alpha = 0.24f),
                        topLeft = Offset(cursorX + 1.dp.toPx(), topY + 2.dp.toPx()),
                        size = Size((plateWidth * 0.26f).coerceAtLeast(1.5.dp.toPx()), plateHeight - 4.dp.toPx()),
                    )
                    drawRoundRect(
                        color = plateStrokeColor.copy(alpha = 0.72f),
                        topLeft = Offset(cursorX, topY),
                        size = Size(plateWidth, plateHeight),
                        cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    if (plateWidth >= 11.dp.toPx()) {
                        labelPaint.color = if (plateKg == 15.0 || plateKg == 5.0) 0xFF111827.toInt() else 0xFFFFFFFF.toInt()
                        labelPaint.textSize = (if (plateKg >= 10.0) 8.5f else 7.5f).dp.toPx()
                        val tag = if (plateKg % 1.0 == 0.0) plateKg.toInt().toString() else ""
                        if (tag.isNotEmpty()) {
                            drawContext.canvas.nativeCanvas.drawText(
                                tag,
                                cursorX + plateWidth * 0.5f,
                                cy + labelPaint.textSize * 0.35f,
                                labelPaint,
                            )
                        }
                    }
                    plateHitBoxes.add(Triple(cursorX - gapPx * 0.5f, cursorX + plateWidth + gapPx * 0.5f, plateKg))
                    cursorX += plateWidth + gapPx
                }
            }
        }

        if (breakdown.platesPerSide.isEmpty()) {
            Text(
                text = "Bar only (${formatKgCompact(breakdown.barWeightKg)} kg)",
                style = MaterialTheme.typography.bodyMedium,
                color = RepsColors.TextSecondary,
            )
        } else {
            val grouped = breakdown.platesPerSide
                .groupingBy { it }
                .eachCount()
                .entries
                .joinToString("  +  ") { (kg, count) ->
                    "${count}×${formatKgCompact(kg)} kg"
                }
            TabularText(
                text = "Per side: $grouped",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = RepsColors.Accent,
                maxLines = 2,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (breakdown.remainderKg > 0.01) {
                Text(
                    text = "Remainder: ${formatKgCompact(breakdown.remainderKg)} kg",
                    style = MaterialTheme.typography.bodySmall,
                    color = RepsColors.TextMuted,
                )
            }
        }
    }
}

fun iwfPlateColorForKg(kg: Double): Color = when (kg) {
    25.0 -> Color(0xFFDC2626)
    20.0 -> Color(0xFF2563EB)
    15.0 -> Color(0xFFEAB308)
    10.0 -> Color(0xFF16A34A)
    5.0 -> Color(0xFFE2E8F0)
    2.5 -> Color(0xFFF97316)
    else -> Color(0xFFA855F7)
}

private fun plateHeightDp(kg: Double): Float = when (kg) {
    25.0 -> 86f
    20.0 -> 82f
    15.0 -> 74f
    10.0 -> 64f
    5.0 -> 52f
    2.5 -> 42f
    else -> 34f
}

private fun plateWidthDp(kg: Double): Float = when (kg) {
    25.0 -> 16f
    20.0 -> 14f
    15.0 -> 13f
    10.0 -> 11f
    5.0 -> 9f
    2.5 -> 8f
    else -> 7f
}

fun formatKgCompact(value: Double): String {
    val rounded = (value * 100.0).roundToInt() / 100.0
    return when {
        rounded % 1.0 == 0.0 -> rounded.toInt().toString()
        (rounded * 10.0) % 1.0 == 0.0 -> String.format(Locale.US, "%.1f", rounded)
        else -> String.format(Locale.US, "%.2f", rounded)
    }
}

fun formatKgOneDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)

fun formatDistanceCompact(value: Double): String {
    val rounded = (value * 100.0).roundToInt() / 100.0
    return when {
        rounded % 1.0 == 0.0 -> rounded.toInt().toString()
        (rounded * 10.0) % 1.0 == 0.0 -> String.format(Locale.US, "%.1f", rounded)
        else -> String.format(Locale.US, "%.2f", rounded)
    }
}
