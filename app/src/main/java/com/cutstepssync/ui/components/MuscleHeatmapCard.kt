package com.cutstepssync.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutstepssync.domain.analytics.MuscleBreakdownRow
import com.cutstepssync.ui.theme.MuscleGroupColors
import com.cutstepssync.ui.theme.RepsColors
import kotlin.math.abs

private data class FigureLayout(
    val frontCx: Float,
    val backCx: Float,
    val topY: Float,
    val figH: Float,
    val halfW: Float,
) {
    fun x(cx: Float, u: Float): Float = cx + u * halfW
    fun y(v: Float): Float = topY + v * figH
}

private fun computeFigureLayout(w: Float, h: Float): FigureLayout {
    val figH = h * 0.96f
    val halfW = minOf(figH * 0.275f, w * 0.215f)
    return FigureLayout(
        frontCx = w * 0.265f,
        backCx = w * 0.735f,
        topY = h * 0.02f,
        figH = figH,
        halfW = halfW,
    )
}

private data class HitBox(
    val category: String,
    val isBack: Boolean,
    val uAbsMin: Float,
    val uAbsMax: Float,
    val vMin: Float,
    val vMax: Float,
)

private val ANATOMY_HIT_BOXES: List<HitBox> = listOf(
    // FRONT
    HitBox("Chest", false, 0.00f, 0.42f, 0.205f, 0.34f),
    HitBox("Shoulders", false, 0.34f, 0.62f, 0.185f, 0.32f),
    HitBox("Biceps", false, 0.43f, 0.65f, 0.305f, 0.46f),
    HitBox("Abs", false, 0.00f, 0.30f, 0.34f, 0.54f),
    HitBox("Legs", false, 0.02f, 0.40f, 0.54f, 0.96f),
    // BACK
    HitBox("Shoulders", true, 0.00f, 0.62f, 0.16f, 0.27f),
    HitBox("Shoulders", true, 0.36f, 0.62f, 0.20f, 0.315f),
    HitBox("Back", true, 0.00f, 0.44f, 0.25f, 0.485f),
    HitBox("Triceps", true, 0.43f, 0.65f, 0.30f, 0.46f),
    HitBox("Legs", true, 0.00f, 0.40f, 0.485f, 0.96f),
)

private data class SculptedMusclePaths(
    val frontBase: Path,
    val backBase: Path,
    val regions: List<Pair<String, Path>>,
    val frontAbsEtch: Path,
    val backSpineEtch: Path,
)

internal fun computeMuscleHeatLevels(rows: List<MuscleBreakdownRow>): Map<String, Float> {
    if (rows.isEmpty()) return emptyMap()
    val maxSets = rows.maxOf { it.sets }.coerceAtLeast(1).toFloat()
    val out = LinkedHashMap<String, Float>()
    rows.forEach { row ->
        val norm = (row.sets / maxSets).coerceIn(0.22f, 1f)
        out[normalizeMuscleRegion(row.category)] = maxOf(out[normalizeMuscleRegion(row.category)] ?: 0f, norm)
    }
    return out
}

internal fun normalizeMuscleRegion(category: String): String =
    com.cutstepssync.domain.analytics.WorkoutAnalytics.normalizeMuscleRegion(category)

/**
 * Interactive anatomical muscle heatmap (`Front` & `Back`) sculpted with aspect-ratio-locked
 * athletic vector `Path` silhouettes shaded by working set volume. Tap any muscle or legend pill
 * to filter exercises below.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MuscleHeatmapCard(
    rows: List<MuscleBreakdownRow>,
    selectedCategory: String?,
    onSelectCategory: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val heatByRegion = remember(rows) { computeMuscleHeatLevels(rows) }
    val setsByRegion = remember(rows) {
        rows.groupBy { normalizeMuscleRegion(it.category) }
            .mapValues { (_, list) -> list.sumOf { it.sets } to list.first().category }
    }
    val neutralFill = RepsColors.SurfaceRaised
    val baseBodyFill = RepsColors.Canvas.copy(alpha = 0.52f)
    val borderBase = RepsColors.BorderStrong
    val accent = RepsColors.Accent
    val selectedRegion = selectedCategory?.let(::normalizeMuscleRegion)
    val regionColors = mapOf(
        "Chest" to MuscleGroupColors.colorFor("Chest"),
        "Back" to MuscleGroupColors.colorFor("Back"),
        "Shoulders" to MuscleGroupColors.colorFor("Shoulders"),
        "Biceps" to MuscleGroupColors.colorFor("Biceps"),
        "Triceps" to MuscleGroupColors.colorFor("Triceps"),
        "Legs" to MuscleGroupColors.colorFor("Legs"),
        "Abs" to MuscleGroupColors.colorFor("Abs"),
    )

    FlatCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Muscle Heatmap",
                style = MaterialTheme.typography.titleMedium,
                color = RepsColors.TextPrimary,
            )
            if (selectedCategory != null) {
                Text(
                    text = "Clear filter",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = RepsColors.Accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { onSelectCategory(null) }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            } else {
                Text(
                    text = "Tap region to filter",
                    style = MaterialTheme.typography.labelSmall,
                    color = RepsColors.TextMuted,
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            Text("FRONT", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp), color = RepsColors.TextMuted)
            Text("BACK", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp), color = RepsColors.TextMuted)
        }
        Spacer(modifier = Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(218.dp)
                .pointerInput(setsByRegion, selectedCategory) {
                    detectTapGestures { offset ->
                        val layout = computeFigureLayout(size.width.toFloat(), size.height.toFloat())
                        val isBack = offset.x >= size.width * 0.5f
                        val cx = if (isBack) layout.backCx else layout.frontCx
                        val uAbs = abs((offset.x - cx) / layout.halfW.coerceAtLeast(1f))
                        val v = (offset.y - layout.topY) / layout.figH.coerceAtLeast(1f)
                        val hit = ANATOMY_HIT_BOXES.firstOrNull { box ->
                            box.isBack == isBack &&
                                uAbs in (box.uAbsMin - 0.03f)..(box.uAbsMax + 0.04f) &&
                                v in (box.vMin - 0.015f)..(box.vMax + 0.015f)
                        }
                        if (hit != null) {
                            val next = if (selectedRegion.equals(hit.category, ignoreCase = true)) null else hit.category
                            onSelectCategory(next)
                        }
                    }
                }
                .drawWithCache {
                    val layout = computeFigureLayout(size.width, size.height)
                    val paths = buildSculptedAnatomy(layout)
                    val baseStroke = Stroke(width = 1.15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val regionStroke = Stroke(width = 0.95.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val selectedStroke = Stroke(width = 1.85.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val etchStroke = Stroke(width = 0.8.dp.toPx(), cap = StrokeCap.Round)
                    onDrawBehind {
                        // 1. Sleek unified human athlete silhouettes (head, neck, forearms, hands, knees, ankles)
                        drawPath(paths.frontBase, color = baseBodyFill)
                        drawPath(paths.frontBase, color = borderBase.copy(alpha = 0.48f), style = baseStroke)
                        drawPath(paths.backBase, color = baseBodyFill)
                        drawPath(paths.backBase, color = borderBase.copy(alpha = 0.48f), style = baseStroke)

                        // 2. Sculpted anterior & posterior muscle groups shaded by relative set volume
                        paths.regions.forEach { (category, path) ->
                            val heat = heatByRegion[category] ?: 0f
                            val isSelected = selectedRegion == category
                            val baseColor = regionColors[category] ?: accent
                            val fillColor = when {
                                heat <= 0f -> neutralFill.copy(alpha = 0.85f)
                                selectedRegion != null && !isSelected -> baseColor.copy(alpha = 0.13f + heat * 0.08f)
                                else -> baseColor.copy(alpha = (0.30f + heat * 0.66f).coerceAtMost(0.96f))
                            }
                            val strokeColor = when {
                                isSelected -> accent
                                selectedRegion != null && !isSelected -> borderBase.copy(alpha = 0.34f)
                                heat > 0f -> baseColor.copy(alpha = 0.92f)
                                else -> borderBase.copy(alpha = 0.52f)
                            }
                            drawPath(path = path, color = fillColor)
                            drawPath(
                                path = path,
                                color = strokeColor,
                                style = if (isSelected) selectedStroke else regionStroke,
                            )
                        }

                        // 3. Subtle anatomical detail etchings (anterior abs midline & posterior spine groove)
                        val etchAlpha = if (selectedRegion != null) 0.16f else 0.28f
                        drawPath(paths.frontAbsEtch, color = borderBase.copy(alpha = etchAlpha), style = etchStroke)
                        drawPath(paths.backSpineEtch, color = borderBase.copy(alpha = etchAlpha), style = etchStroke)
                    }
                },
        )

        if (setsByRegion.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                setsByRegion.entries
                    .sortedByDescending { it.value.first }
                    .forEach { (regionName, pair) ->
                        val (sets, rawCat) = pair
                        val isSel = selectedRegion == regionName
                        val dotColor = MuscleGroupColors.colorFor(regionName)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSel) RepsColors.AccentSubtle else RepsColors.Canvas)
                                .border(
                                    width = 1.dp,
                                    color = if (isSel) RepsColors.Accent else RepsColors.Border,
                                    shape = RoundedCornerShape(6.dp),
                                )
                                .clickable {
                                    onSelectCategory(if (isSel) null else rawCat)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                            TabularText(
                                text = "$regionName · $sets",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = if (isSel) RepsColors.Accent else RepsColors.TextPrimary,
                            )
                        }
                    }
            }
        }
    }
}

private fun buildSculptedAnatomy(layout: FigureLayout): SculptedMusclePaths {
    val fCx = layout.frontCx
    val bCx = layout.backCx

    val frontBase = buildBaseSilhouette(layout, fCx)
    val backBase = buildBaseSilhouette(layout, bCx)

    val regions = buildList {
        // --- FRONT ANTERIOR MUSCLES ---
        add("Shoulders" to buildFrontDeltsPath(layout, fCx))
        add("Chest" to buildChestPath(layout, fCx))
        add("Biceps" to buildBicepsPath(layout, fCx))
        add("Abs" to buildAbsPath(layout, fCx))
        add("Legs" to buildFrontLegsPath(layout, fCx))

        // --- BACK POSTERIOR MUSCLES (distinct posterior yoke, V-lats, triceps, glutes/hams/calves) ---
        add("Shoulders" to buildBackTrapsAndRearDeltsPath(layout, bCx))
        add("Back" to buildBackLatsPath(layout, bCx))
        add("Triceps" to buildTricepsPath(layout, bCx))
        add("Legs" to buildBackLegsPath(layout, bCx))
    }

    val frontAbsEtch = Path().apply {
        moveTo(layout.x(fCx, 0f), layout.y(0.355f))
        lineTo(layout.x(fCx, 0f), layout.y(0.515f))
        moveTo(layout.x(fCx, -0.14f), layout.y(0.405f))
        lineTo(layout.x(fCx, 0.14f), layout.y(0.405f))
        moveTo(layout.x(fCx, -0.12f), layout.y(0.455f))
        lineTo(layout.x(fCx, 0.12f), layout.y(0.455f))
    }

    val backSpineEtch = Path().apply {
        moveTo(layout.x(bCx, 0f), layout.y(0.285f))
        lineTo(layout.x(bCx, 0f), layout.y(0.472f))
    }

    return SculptedMusclePaths(
        frontBase = frontBase,
        backBase = backBase,
        regions = regions,
        frontAbsEtch = frontAbsEtch,
        backSpineEtch = backSpineEtch,
    )
}

/** Smooth symmetrical human athletic mannequin outline (head, neck, arms+forearms, torso, legs+feet). */
private fun buildBaseSilhouette(l: FigureLayout, cx: Float): Path = Path().apply {
    // Head & Jaw
    moveTo(l.x(cx, 0f), l.y(0.012f))
    cubicTo(l.x(cx, 0.155f), l.y(0.012f), l.x(cx, 0.17f), l.y(0.075f), l.x(cx, 0.125f), l.y(0.118f))
    quadraticTo(l.x(cx, 0.08f), l.y(0.142f), l.x(cx, 0f), l.y(0.145f))
    quadraticTo(l.x(cx, -0.08f), l.y(0.142f), l.x(cx, -0.125f), l.y(0.118f))
    cubicTo(l.x(cx, -0.17f), l.y(0.075f), l.x(cx, -0.155f), l.y(0.012f), l.x(cx, 0f), l.y(0.012f))
    close()

    // Full symmetric torso + arms + forearms + hands + legs + calves + feet
    moveTo(l.x(cx, 0f), l.y(0.142f))
    // Right neck -> trap -> shoulder -> arm -> forearm -> hand -> torso -> leg -> foot
    lineTo(l.x(cx, 0.105f), l.y(0.144f))
    quadraticTo(l.x(cx, 0.115f), l.y(0.175f), l.x(cx, 0.34f), l.y(0.194f))
    cubicTo(l.x(cx, 0.52f), l.y(0.205f), l.x(cx, 0.605f), l.y(0.24f), l.x(cx, 0.605f), l.y(0.32f))
    cubicTo(l.x(cx, 0.61f), l.y(0.385f), l.x(cx, 0.64f), l.y(0.435f), l.x(cx, 0.68f), l.y(0.495f))
    quadraticTo(l.x(cx, 0.705f), l.y(0.545f), l.x(cx, 0.695f), l.y(0.585f))
    quadraticTo(l.x(cx, 0.64f), l.y(0.605f), l.x(cx, 0.585f), l.y(0.582f))
    quadraticTo(l.x(cx, 0.555f), l.y(0.545f), l.x(cx, 0.545f), l.y(0.505f))
    cubicTo(l.x(cx, 0.515f), l.y(0.455f), l.x(cx, 0.475f), l.y(0.405f), l.x(cx, 0.425f), l.y(0.315f))
    // Torso taper -> hip -> outer thigh -> outer knee -> outer calf -> ankle -> foot
    cubicTo(l.x(cx, 0.39f), l.y(0.38f), l.x(cx, 0.315f), l.y(0.44f), l.x(cx, 0.325f), l.y(0.49f))
    cubicTo(l.x(cx, 0.385f), l.y(0.54f), l.x(cx, 0.40f), l.y(0.635f), l.x(cx, 0.325f), l.y(0.735f))
    quadraticTo(l.x(cx, 0.285f), l.y(0.775f), l.x(cx, 0.315f), l.y(0.835f))
    cubicTo(l.x(cx, 0.325f), l.y(0.885f), l.x(cx, 0.255f), l.y(0.925f), l.x(cx, 0.235f), l.y(0.962f))
    quadraticTo(l.x(cx, 0.275f), l.y(0.992f), l.x(cx, 0.165f), l.y(0.992f))
    quadraticTo(l.x(cx, 0.115f), l.y(0.985f), l.x(cx, 0.125f), l.y(0.952f))
    // Inner calf -> inner knee -> inner thigh -> pelvis center
    cubicTo(l.x(cx, 0.125f), l.y(0.91f), l.x(cx, 0.088f), l.y(0.855f), l.x(cx, 0.105f), l.y(0.785f))
    quadraticTo(l.x(cx, 0.105f), l.y(0.75f), l.x(cx, 0.085f), l.y(0.71f))
    cubicTo(l.x(cx, 0.055f), l.y(0.64f), l.x(cx, 0.045f), l.y(0.565f), l.x(cx, 0f), l.y(0.558f))
    // Mirror exact left half back up to neck
    cubicTo(l.x(cx, -0.045f), l.y(0.565f), l.x(cx, -0.055f), l.y(0.64f), l.x(cx, -0.085f), l.y(0.71f))
    quadraticTo(l.x(cx, -0.105f), l.y(0.75f), l.x(cx, -0.105f), l.y(0.785f))
    cubicTo(l.x(cx, -0.088f), l.y(0.855f), l.x(cx, -0.125f), l.y(0.91f), l.x(cx, -0.125f), l.y(0.952f))
    quadraticTo(l.x(cx, -0.115f), l.y(0.985f), l.x(cx, -0.165f), l.y(0.992f))
    quadraticTo(l.x(cx, -0.275f), l.y(0.992f), l.x(cx, -0.235f), l.y(0.962f))
    cubicTo(l.x(cx, -0.255f), l.y(0.925f), l.x(cx, -0.325f), l.y(0.885f), l.x(cx, -0.315f), l.y(0.835f))
    quadraticTo(l.x(cx, -0.285f), l.y(0.775f), l.x(cx, -0.325f), l.y(0.735f))
    cubicTo(l.x(cx, -0.40f), l.y(0.635f), l.x(cx, -0.385f), l.y(0.54f), l.x(cx, -0.325f), l.y(0.49f))
    cubicTo(l.x(cx, -0.315f), l.y(0.44f), l.x(cx, -0.39f), l.y(0.38f), l.x(cx, -0.425f), l.y(0.315f))
    cubicTo(l.x(cx, -0.475f), l.y(0.405f), l.x(cx, -0.515f), l.y(0.455f), l.x(cx, -0.545f), l.y(0.505f))
    quadraticTo(l.x(cx, -0.555f), l.y(0.545f), l.x(cx, -0.585f), l.y(0.582f))
    quadraticTo(l.x(cx, -0.64f), l.y(0.605f), l.x(cx, -0.695f), l.y(0.585f))
    quadraticTo(l.x(cx, -0.705f), l.y(0.545f), l.x(cx, -0.68f), l.y(0.495f))
    cubicTo(l.x(cx, -0.64f), l.y(0.435f), l.x(cx, -0.61f), l.y(0.385f), l.x(cx, -0.605f), l.y(0.32f))
    cubicTo(l.x(cx, -0.605f), l.y(0.24f), l.x(cx, -0.52f), l.y(0.205f), l.x(cx, -0.34f), l.y(0.194f))
    quadraticTo(l.x(cx, -0.115f), l.y(0.175f), l.x(cx, -0.105f), l.y(0.144f))
    close()
}

private fun buildChestPath(l: FigureLayout, cx: Float): Path = Path().apply {
    for (s in listOf(-1f, 1f)) {
        moveTo(l.x(cx, s * 0.03f), l.y(0.214f))
        quadraticTo(l.x(cx, s * 0.23f), l.y(0.202f), l.x(cx, s * 0.39f), l.y(0.232f))
        cubicTo(l.x(cx, s * 0.415f), l.y(0.27f), l.x(cx, s * 0.385f), l.y(0.315f), l.x(cx, s * 0.305f), l.y(0.332f))
        quadraticTo(l.x(cx, s * 0.16f), l.y(0.342f), l.x(cx, s * 0.032f), l.y(0.316f))
        close()
    }
}

private fun buildFrontDeltsPath(l: FigureLayout, cx: Float): Path = Path().apply {
    for (s in listOf(-1f, 1f)) {
        moveTo(l.x(cx, s * 0.37f), l.y(0.196f))
        cubicTo(l.x(cx, s * 0.54f), l.y(0.205f), l.x(cx, s * 0.60f), l.y(0.245f), l.x(cx, s * 0.585f), l.y(0.312f))
        quadraticTo(l.x(cx, s * 0.525f), l.y(0.332f), l.x(cx, s * 0.465f), l.y(0.302f))
        quadraticTo(l.x(cx, s * 0.415f), l.y(0.265f), l.x(cx, s * 0.37f), l.y(0.196f))
        close()
    }
}

private fun buildBicepsPath(l: FigureLayout, cx: Float): Path = Path().apply {
    for (s in listOf(-1f, 1f)) {
        moveTo(l.x(cx, s * 0.455f), l.y(0.316f))
        quadraticTo(l.x(cx, s * 0.53f), l.y(0.322f), l.x(cx, s * 0.58f), l.y(0.326f))
        cubicTo(l.x(cx, s * 0.62f), l.y(0.375f), l.x(cx, s * 0.62f), l.y(0.425f), l.x(cx, s * 0.575f), l.y(0.452f))
        quadraticTo(l.x(cx, s * 0.52f), l.y(0.458f), l.x(cx, s * 0.485f), l.y(0.425f))
        cubicTo(l.x(cx, s * 0.445f), l.y(0.388f), l.x(cx, s * 0.435f), l.y(0.348f), l.x(cx, s * 0.455f), l.y(0.316f))
        close()
    }
}

private fun buildAbsPath(l: FigureLayout, cx: Float): Path = Path().apply {
    moveTo(l.x(cx, 0f), l.y(0.338f))
    quadraticTo(l.x(cx, 0.16f), l.y(0.352f), l.x(cx, 0.27f), l.y(0.348f))
    cubicTo(l.x(cx, 0.285f), l.y(0.415f), l.x(cx, 0.265f), l.y(0.465f), l.x(cx, 0.215f), l.y(0.505f))
    quadraticTo(l.x(cx, 0.115f), l.y(0.542f), l.x(cx, 0f), l.y(0.545f))
    quadraticTo(l.x(cx, -0.115f), l.y(0.542f), l.x(cx, -0.215f), l.y(0.505f))
    cubicTo(l.x(cx, -0.265f), l.y(0.465f), l.x(cx, -0.285f), l.y(0.415f), l.x(cx, -0.27f), l.y(0.348f))
    quadraticTo(l.x(cx, -0.16f), l.y(0.352f), l.x(cx, 0f), l.y(0.338f))
    close()
}

private fun buildFrontLegsPath(l: FigureLayout, cx: Float): Path = Path().apply {
    for (s in listOf(-1f, 1f)) {
        // Sweeping Quadriceps (outer vastus lateralis -> inner vastus medialis teardrop above knee)
        moveTo(l.x(cx, s * 0.085f), l.y(0.556f))
        quadraticTo(l.x(cx, s * 0.24f), l.y(0.525f), l.x(cx, s * 0.345f), l.y(0.552f))
        cubicTo(l.x(cx, s * 0.39f), l.y(0.625f), l.x(cx, s * 0.365f), l.y(0.705f), l.x(cx, s * 0.265f), l.y(0.752f))
        quadraticTo(l.x(cx, s * 0.18f), l.y(0.768f), l.x(cx, s * 0.115f), l.y(0.742f))
        cubicTo(l.x(cx, s * 0.075f), l.y(0.685f), l.x(cx, s * 0.06f), l.y(0.615f), l.x(cx, s * 0.085f), l.y(0.556f))
        close()

        // Anterior Shins / Lower Legs
        moveTo(l.x(cx, s * 0.135f), l.y(0.788f))
        quadraticTo(l.x(cx, s * 0.22f), l.y(0.778f), l.x(cx, s * 0.275f), l.y(0.798f))
        cubicTo(l.x(cx, s * 0.305f), l.y(0.845f), l.x(cx, s * 0.275f), l.y(0.905f), l.x(cx, s * 0.215f), l.y(0.945f))
        quadraticTo(l.x(cx, s * 0.165f), l.y(0.952f), l.x(cx, s * 0.14f), l.y(0.938f))
        cubicTo(l.x(cx, s * 0.12f), l.y(0.885f), l.x(cx, s * 0.11f), l.y(0.835f), l.x(cx, s * 0.135f), l.y(0.788f))
        close()
    }
}

private fun buildBackTrapsAndRearDeltsPath(l: FigureLayout, cx: Float): Path = Path().apply {
    // Upper Trapezius diamond yoke (unmistakably identifies BACK view)
    moveTo(l.x(cx, 0f), l.y(0.162f))
    lineTo(l.x(cx, 0.12f), l.y(0.168f))
    quadraticTo(l.x(cx, 0.25f), l.y(0.19f), l.x(cx, 0.365f), l.y(0.206f))
    quadraticTo(l.x(cx, 0.24f), l.y(0.248f), l.x(cx, 0f), l.y(0.286f))
    quadraticTo(l.x(cx, -0.24f), l.y(0.248f), l.x(cx, -0.365f), l.y(0.206f))
    quadraticTo(l.x(cx, -0.25f), l.y(0.19f), l.x(cx, -0.12f), l.y(0.168f))
    close()

    // Sculpted Rear Deltoid caps
    for (s in listOf(-1f, 1f)) {
        moveTo(l.x(cx, s * 0.38f), l.y(0.204f))
        cubicTo(l.x(cx, s * 0.545f), l.y(0.208f), l.x(cx, s * 0.60f), l.y(0.248f), l.x(cx, s * 0.585f), l.y(0.308f))
        quadraticTo(l.x(cx, s * 0.515f), l.y(0.324f), l.x(cx, s * 0.445f), l.y(0.292f))
        quadraticTo(l.x(cx, s * 0.405f), l.y(0.255f), l.x(cx, s * 0.38f), l.y(0.204f))
        close()
    }
}

private fun buildBackLatsPath(l: FigureLayout, cx: Float): Path = Path().apply {
    // Iconic athletic V-taper Latissimus Dorsi + Rhomboids wings
    for (s in listOf(-1f, 1f)) {
        moveTo(l.x(cx, s * 0.03f), l.y(0.288f))
        quadraticTo(l.x(cx, s * 0.24f), l.y(0.255f), l.x(cx, s * 0.395f), l.y(0.278f))
        cubicTo(l.x(cx, s * 0.425f), l.y(0.335f), l.x(cx, s * 0.375f), l.y(0.415f), l.x(cx, s * 0.265f), l.y(0.472f))
        quadraticTo(l.x(cx, s * 0.145f), l.y(0.486f), l.x(cx, s * 0.032f), l.y(0.475f))
        close()
    }
}

private fun buildTricepsPath(l: FigureLayout, cx: Float): Path = Path().apply {
    for (s in listOf(-1f, 1f)) {
        moveTo(l.x(cx, s * 0.445f), l.y(0.308f))
        quadraticTo(l.x(cx, s * 0.525f), l.y(0.318f), l.x(cx, s * 0.585f), l.y(0.32f))
        cubicTo(l.x(cx, s * 0.625f), l.y(0.37f), l.x(cx, s * 0.625f), l.y(0.425f), l.x(cx, s * 0.57f), l.y(0.452f))
        quadraticTo(l.x(cx, s * 0.515f), l.y(0.456f), l.x(cx, s * 0.478f), l.y(0.418f))
        cubicTo(l.x(cx, s * 0.44f), l.y(0.382f), l.x(cx, s * 0.43f), l.y(0.342f), l.x(cx, s * 0.445f), l.y(0.308f))
        close()
    }
}

private fun buildBackLegsPath(l: FigureLayout, cx: Float): Path = Path().apply {
    for (s in listOf(-1f, 1f)) {
        // Sculpted Glutes (rounded twin posterior contours)
        moveTo(l.x(cx, s * 0.028f), l.y(0.492f))
        quadraticTo(l.x(cx, s * 0.21f), l.y(0.482f), l.x(cx, s * 0.325f), l.y(0.506f))
        cubicTo(l.x(cx, s * 0.385f), l.y(0.542f), l.x(cx, s * 0.375f), l.y(0.592f), l.x(cx, s * 0.275f), l.y(0.602f))
        quadraticTo(l.x(cx, s * 0.135f), l.y(0.608f), l.x(cx, s * 0.03f), l.y(0.578f))
        close()

        // Hamstrings (sleek posterior thigh bellies below gluteal fold)
        moveTo(l.x(cx, s * 0.075f), l.y(0.614f))
        quadraticTo(l.x(cx, s * 0.22f), l.y(0.618f), l.x(cx, s * 0.345f), l.y(0.614f))
        cubicTo(l.x(cx, s * 0.365f), l.y(0.675f), l.x(cx, s * 0.335f), l.y(0.725f), l.x(cx, s * 0.255f), l.y(0.752f))
        quadraticTo(l.x(cx, s * 0.175f), l.y(0.762f), l.x(cx, s * 0.115f), l.y(0.742f))
        cubicTo(l.x(cx, s * 0.075f), l.y(0.70f), l.x(cx, s * 0.06f), l.y(0.655f), l.x(cx, s * 0.075f), l.y(0.614f))
        close()

        // Gastrocnemius Calves (unmistakable wide upper diamond -> narrow Achilles taper)
        moveTo(l.x(cx, s * 0.125f), l.y(0.786f))
        quadraticTo(l.x(cx, s * 0.21f), l.y(0.774f), l.x(cx, s * 0.285f), l.y(0.794f))
        cubicTo(l.x(cx, s * 0.325f), l.y(0.835f), l.x(cx, s * 0.305f), l.y(0.878f), l.x(cx, s * 0.215f), l.y(0.942f))
        quadraticTo(l.x(cx, s * 0.175f), l.y(0.95f), l.x(cx, s * 0.145f), l.y(0.935f))
        cubicTo(l.x(cx, s * 0.105f), l.y(0.875f), l.x(cx, s * 0.095f), l.y(0.825f), l.x(cx, s * 0.125f), l.y(0.786f))
        close()
    }
}
