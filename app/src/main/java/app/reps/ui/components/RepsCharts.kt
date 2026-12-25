package app.reps.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.reps.domain.model.NumberFormatters
import app.reps.domain.model.SleepSource
import app.reps.ui.theme.RepsIcons
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** Represent a single time-series point for [TelemetryLineChart]. */
@Immutable
data class TelemetrySeriesPoint(
    val date: LocalDate,
    val primaryValue: Double,
    val secondaryValue: Double? = null,
    val subtitle: String = "",
)

/** Represent a nightly sleep duration bar for [SleepTrendBarChart]. */
@Immutable
data class SleepBarPoint(
    val date: LocalDate,
    val hours: Double,
    val source: SleepSource,
    val bedWakeLabel: String,
)

private val SHORT_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM")
private const val NBSP = "\u00A0"

/** Render a Canvas progression chart with touch scrubbing and TalkBack actions. */
@Composable
fun TelemetryLineChart(
    points: List<TelemetrySeriesPoint>,
    unitSuffix: String,
    primaryLabel: String,
    modifier: Modifier = Modifier,
    secondaryLabel: String? = null,
    chartHeight: Dp = 232.dp,
    allowFullscreen: Boolean = true,
) {
    var scrubbedIndex by remember(points) { mutableStateOf<Int?>(null) }
    var showFullscreen by remember { mutableStateOf(false) }

    if (points.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "No data points in selected timeframe.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val currentIndex = (scrubbedIndex ?: points.lastIndex).coerceIn(0, points.lastIndex)
    val activePoint = points[currentIndex]

    val primaryColor = if (secondaryLabel != null) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.secondary
    }
    val secondaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val crosshairColor = MaterialTheme.colorScheme.onSurface

    val primaryPath = remember { Path() }
    val secondaryPath = remember { Path() }
    val crosshairDash = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f)) }

    val axisBounds = remember(points) {
        val allValues = buildList {
            points.forEach {
                add(it.primaryValue)
                if (it.secondaryValue != null) add(it.secondaryValue)
            }
        }
        val rawMin = allValues.minOrNull() ?: 0.0
        val rawMax = allValues.maxOrNull() ?: 1.0
        computeCleanAxisBounds(rawMin, rawMax)
    }

    val readoutSummary = buildString {
        append(activePoint.date.format(SHORT_DATE_FMT))
        append(" · ")
        append("$primaryLabel: ${NumberFormatters.formatDecimal(activePoint.primaryValue, maxDecimals = 2)}$NBSP$unitSuffix")
        if (secondaryLabel != null && activePoint.secondaryValue != null) {
            append(" · $secondaryLabel: ${NumberFormatters.formatDecimal(activePoint.secondaryValue, maxDecimals = 2)}$NBSP$unitSuffix")
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = readoutSummary,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (activePoint.subtitle.isNotBlank()) {
                    Text(
                        text = activePoint.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (allowFullscreen) {
                IconButton(onClick = { showFullscreen = true }) {
                    Icon(
                        imageVector = RepsIcons.Expand,
                        contentDescription = "Expand chart fullscreen",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (secondaryLabel != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendLineItem(color = primaryColor, thickness = 2.dp, showDot = true, label = primaryLabel)
                LegendLineItem(color = secondaryColor, thickness = 3.dp, showDot = false, label = secondaryLabel)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .width(46.dp)
                    .height(chartHeight)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                val (yMin, yMax) = axisBounds
                for (step in 3 downTo 0) {
                    val tick = yMin + (yMax - yMin) * (step / 3.0)
                    Text(
                        text = NumberFormatters.formatDecimal(tick, maxDecimals = 1),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            val minDay = points.first().date
            val totalDaySpan = ChronoUnit.DAYS.between(minDay, points.last().date).coerceAtLeast(1L)

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(chartHeight)
                    .semantics {
                        contentDescription = "$primaryLabel chart, ${points.size} points. Selected $readoutSummary"
                        customActions = buildList {
                            if (currentIndex > 0) {
                                add(
                                    CustomAccessibilityAction("Previous data point") {
                                        scrubbedIndex = currentIndex - 1
                                        true
                                    },
                                )
                            }
                            if (currentIndex < points.lastIndex) {
                                add(
                                    CustomAccessibilityAction("Next data point") {
                                        scrubbedIndex = currentIndex + 1
                                        true
                                    },
                                )
                            }
                        }
                    }
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            scrubbedIndex = findNearestIndexByX(points, minDay, totalDaySpan, offset.x, size.width.toFloat())
                        }
                    }
                    .pointerInput(points) {
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                scrubbedIndex = findNearestIndexByX(
                                    points,
                                    minDay,
                                    totalDaySpan,
                                    change.position.x,
                                    size.width.toFloat(),
                                )
                            },
                        )
                    },
            ) {
                val padH = 10.dp.toPx()
                val padV = 10.dp.toPx()
                val plotW = (size.width - padH * 2f).coerceAtLeast(1f)
                val plotH = (size.height - padV * 2f).coerceAtLeast(1f)
                val (yMin, yMax) = axisBounds
                val ySpan = (yMax - yMin).coerceAtLeast(1e-6)

                fun xFor(d: LocalDate): Float {
                    if (points.size == 1) return size.width / 2f
                    val frac = ChronoUnit.DAYS.between(minDay, d).toFloat() / totalDaySpan.toFloat()
                    return padH + frac * plotW
                }

                fun yFor(v: Double): Float {
                    val frac = ((v - yMin) / ySpan).toFloat().coerceIn(0f, 1f)
                    return padV + plotH * (1f - frac)
                }

                for (step in 0..3) {
                    val gy = padV + plotH * (1f - step / 3f)
                    drawLine(
                        color = gridColor,
                        start = Offset(padH, gy),
                        end = Offset(size.width - padH, gy),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                if (points.size >= 2) {
                    primaryPath.rewind()
                    points.forEachIndexed { idx, pt ->
                        val px = xFor(pt.date)
                        val py = yFor(pt.primaryValue)
                        if (idx == 0) primaryPath.moveTo(px, py) else primaryPath.lineTo(px, py)
                    }
                    drawPath(
                        path = primaryPath,
                        color = primaryColor,
                        style = Stroke(
                            width = if (secondaryLabel != null) 1.5.dp.toPx() else 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                if (secondaryLabel != null) {
                    val secPoints = points.filter { it.secondaryValue != null }
                    if (secPoints.size >= 2) {
                        secondaryPath.rewind()
                        secPoints.forEachIndexed { idx, pt ->
                            val px = xFor(pt.date)
                            val py = yFor(pt.secondaryValue ?: pt.primaryValue)
                            if (idx == 0) secondaryPath.moveTo(px, py) else secondaryPath.lineTo(px, py)
                        }
                        drawPath(
                            path = secondaryPath,
                            color = secondaryColor,
                            style = Stroke(
                                width = 3.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    }
                }

                points.forEachIndexed { idx, pt ->
                    val px = xFor(pt.date)
                    val py = yFor(pt.primaryValue)
                    val isSelected = currentIndex == idx
                    drawCircle(
                        color = primaryColor,
                        radius = if (isSelected) 5.dp.toPx() else 3.dp.toPx(),
                        center = Offset(px, py),
                    )
                    if (secondaryLabel != null && pt.secondaryValue != null && isSelected) {
                        drawCircle(
                            color = secondaryColor,
                            radius = 5.5.dp.toPx(),
                            center = Offset(px, yFor(pt.secondaryValue)),
                        )
                    }
                }

                val cx = xFor(activePoint.date)
                drawLine(
                    color = crosshairColor.copy(alpha = 0.35f),
                    start = Offset(cx, padV),
                    end = Offset(cx, padV + plotH),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = crosshairDash,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 46.dp),
            horizontalArrangement = if (points.size == 1) Arrangement.Center else Arrangement.SpaceBetween,
        ) {
            Text(
                text = points.first().date.format(SHORT_DATE_FMT),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (points.size >= 3) {
                val midDate = points.first().date.plusDays(
                    ChronoUnit.DAYS.between(points.first().date, points.last().date) / 2,
                )
                Text(
                    text = midDate.format(SHORT_DATE_FMT),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (points.size >= 2) {
                Text(
                    text = points.last().date.format(SHORT_DATE_FMT),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showFullscreen) {
        FullScreenModal(onDismissRequest = { showFullscreen = false }) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$primaryLabel ($unitSuffix)",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    IconButton(onClick = { showFullscreen = false }) {
                        Icon(RepsIcons.Close, contentDescription = "Close fullscreen chart")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                TelemetryLineChart(
                    points = points,
                    unitSuffix = unitSuffix,
                    primaryLabel = primaryLabel,
                    secondaryLabel = secondaryLabel,
                    chartHeight = 420.dp,
                    allowFullscreen = false,
                )
            }
        }
    }
}

@Composable
private fun LegendLineItem(
    color: Color,
    thickness: Dp,
    showDot: Boolean,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .width(16.dp)
                    .height(thickness)
                    .background(color, RoundedCornerShape(2.dp)),
            )
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .background(color, CircleShape),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Render a 14-day or 30-day nightly sleep bar chart with Y-axis ticks and legend. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepTrendBarChart(
    bars: List<SleepBarPoint>,
    targetHours: Double,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 212.dp,
) {
    var selectedIdx by remember(bars) { mutableStateOf<Int?>(null) }

    if (bars.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(130.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "No sleep entries recorded yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val currentIndex = (selectedIdx ?: bars.lastIndex).coerceIn(0, bars.lastIndex)
    val active = bars[currentIndex]
    val metColor = MaterialTheme.colorScheme.tertiary
    val underAutoColor = MaterialTheme.colorScheme.secondary
    val manualColor = MaterialTheme.colorScheme.primary
    val manualOutlineColor = MaterialTheme.colorScheme.onSurface
    val targetLineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val targetDash = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f)) }

    val maxHours = ceil(maxOf(targetHours + 1.5, (bars.maxOfOrNull { it.hours } ?: 8.0) + 0.5, 10.0))
    val activeSummary = "${active.date.format(SHORT_DATE_FMT)} · " +
        "${NumberFormatters.formatDecimal(active.hours, minDecimals = 1, maxDecimals = 2)}${NBSP}h (${active.source.name})" +
        if (active.bedWakeLabel.isNotBlank()) " · ${active.bedWakeLabel}" else ""

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = activeSummary,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SleepLegendSwatch(fill = metColor, outlined = false, label = "Target Met")
            SleepLegendSwatch(fill = underAutoColor, outlined = false, label = "Auto (< Target)")
            SleepLegendSwatch(fill = manualColor, outlined = true, label = "Manual (Locked)")
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .width(34.dp)
                    .height(chartHeight)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${NumberFormatters.formatDecimal(maxHours, maxDecimals = 0)}h",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${NumberFormatters.formatDecimal(maxHours / 2.0, maxDecimals = 0)}h",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "0h",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(chartHeight)
                    .semantics {
                        contentDescription = "Nightly sleep chart, ${bars.size} nights. Selected $activeSummary"
                        customActions = buildList {
                            if (currentIndex > 0) {
                                add(
                                    CustomAccessibilityAction("Previous night") {
                                        selectedIdx = currentIndex - 1
                                        true
                                    },
                                )
                            }
                            if (currentIndex < bars.lastIndex) {
                                add(
                                    CustomAccessibilityAction("Next night") {
                                        selectedIdx = currentIndex + 1
                                        true
                                    },
                                )
                            }
                        }
                    }
                    .pointerInput(bars) {
                        detectTapGestures { offset ->
                            val slotWidth = size.width.toFloat() / bars.size.coerceAtLeast(1)
                            selectedIdx = (offset.x / slotWidth).toInt().coerceIn(0, bars.lastIndex)
                        }
                    }
                    .pointerInput(bars) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val slotWidth = size.width.toFloat() / bars.size.coerceAtLeast(1)
                            selectedIdx = (change.position.x / slotWidth).toInt().coerceIn(0, bars.lastIndex)
                        }
                    },
            ) {
                val padV = 8.dp.toPx()
                val plotH = (size.height - padV * 2f).coerceAtLeast(1f)
                fun yFor(h: Double): Float {
                    val frac = (h / maxHours).toFloat().coerceIn(0f, 1f)
                    return padV + plotH * (1f - frac)
                }

                for (h in listOf(0.0, maxHours / 2.0, maxHours)) {
                    val gy = yFor(h)
                    drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), 1.dp.toPx())
                }

                val slotW = size.width / bars.size.coerceAtLeast(1)
                val barW = (slotW * 0.66f).coerceAtMost(26.dp.toPx()).coerceAtLeast(4.dp.toPx())

                bars.forEachIndexed { idx, bar ->
                    val left = idx * slotW + (slotW - barW) / 2f
                    val top = yFor(bar.hours)
                    val bottom = padV + plotH
                    val barHeight = (bottom - top).coerceAtLeast(2.dp.toPx())
                    val isManual = bar.source == SleepSource.MANUAL
                    val barColor = when {
                        isManual -> manualColor
                        bar.hours + 0.01 >= targetHours -> metColor
                        else -> underAutoColor
                    }
                    val isSel = currentIndex == idx
                    drawRoundRect(
                        color = if (isSel) barColor else barColor.copy(alpha = 0.78f),
                        topLeft = Offset(left, top),
                        size = Size(barW, barHeight),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    )
                    if (isManual) {
                        drawRoundRect(
                            color = manualOutlineColor,
                            topLeft = Offset(left, top),
                            size = Size(barW, barHeight),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                            style = Stroke(width = 1.5.dp.toPx()),
                        )
                    }
                }

                val ty = yFor(targetHours)
                drawLine(
                    color = targetLineColor,
                    start = Offset(0f, ty),
                    end = Offset(size.width, ty),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = targetDash,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 34.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = bars.first().date.format(SHORT_DATE_FMT),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Target ${NumberFormatters.formatDecimal(targetHours, minDecimals = 1, maxDecimals = 2)}${NBSP}h",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            if (bars.size >= 2) {
                Text(
                    text = bars.last().date.format(SHORT_DATE_FMT),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SleepLegendSwatch(
    fill: Color,
    outlined: Boolean,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(fill, RoundedCornerShape(2.dp))
                .then(
                    if (outlined) {
                        Modifier.border(1.2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(2.dp))
                    } else {
                        Modifier
                    },
                ),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun findNearestIndexByX(
    points: List<TelemetrySeriesPoint>,
    minDay: LocalDate,
    totalDaySpan: Long,
    touchX: Float,
    widthPx: Float,
): Int {
    if (points.size <= 1 || widthPx <= 0f) return 0
    var bestIdx = 0
    var bestDist = Float.MAX_VALUE
    points.forEachIndexed { idx, pt ->
        val frac = ChronoUnit.DAYS.between(minDay, pt.date).toFloat() / totalDaySpan.toFloat()
        val px = frac * widthPx
        val dist = abs(px - touchX)
        if (dist < bestDist) {
            bestDist = dist
            bestIdx = idx
        }
    }
    return bestIdx
}

internal fun computeCleanAxisBounds(rawMin: Double, rawMax: Double): Pair<Double, Double> {
    if (!rawMin.isFinite() || !rawMax.isFinite()) return 0.0 to 10.0
    val span = (rawMax - rawMin).coerceAtLeast(0.0)
    if (span < 1e-4) {
        val pad = maxOf(abs(rawMax) * 0.05, 1.0)
        return (rawMin - pad).coerceAtLeast(0.0) to (rawMax + pad)
    }
    val step = when {
        span <= 3.0 -> 0.5
        span <= 12.0 -> 1.0
        span <= 30.0 -> 2.5
        span <= 90.0 -> 5.0
        span <= 300.0 -> 10.0
        else -> 50.0
    }
    val low = (floor((rawMin - span * 0.08) / step) * step).coerceAtLeast(0.0)
    val high = ceil((rawMax + span * 0.08) / step) * step
    return low to maxOf(high, low + step)
}
