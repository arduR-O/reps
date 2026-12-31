package com.cutstepssync.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

// ============================================================================
// WORLD 5: ABYSSAL DRIFT (Zero-Horizon Bioluminescent Deep · Jellyfish · OLED)
// ============================================================================

private data class JellyfishSpec(
    val xFrac: Float,
    val baseYFrac: Float,
    val bellRadiusDp: Float,
    val pulseFreq: Float,
    val phaseOffset: Float,
    val isCyan: Boolean,
)

private val ABYSSAL_JELLIES = listOf(
    JellyfishSpec(0.30f, 0.67f, 20f, 1.35f, 0.0f, true),
    JellyfishSpec(0.74f, 0.72f, 16f, 1.55f, 2.2f, false),
    JellyfishSpec(0.54f, 0.80f, 11.5f, 1.75f, 4.1f, true),
)

private val ABYSSAL_RAY_TOPS = floatArrayOf(0.20f, 0.50f, 0.79f)
private val ABYSSAL_RAY_WIDTHS = floatArrayOf(0.11f, 0.14f, 0.11f)
private val ABYSSAL_KELP_X = floatArrayOf(0.065f, 0.135f, 0.875f, 0.945f)
private val ABYSSAL_KELP_H = floatArrayOf(0.27f, 0.19f, 0.21f, 0.30f)
private val ABYSSAL_KELP_PHASE = floatArrayOf(0.0f, 1.3f, 2.4f, 3.6f)

internal fun buildAbyssalDriftStaticCache(
    palette: RepsPalette,
    size: Size,
    density: Float,
    previewMode: Boolean,
    intensity: Float,
): StaticWorldCache {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)

    // True pitch-OLED oceanic depth gradient — zero horizon line!
    val trenchBrush = Brush.verticalGradient(
        0.0f to Color(0xFF04141F),
        0.24f to Color(0xFF010A12),
        0.65f to Color(0xFF00050A),
        1.0f to Color(0xFF000205),
    )
    // Faint sunlit ocean surface caustic sheen right at the top bezel
    val surfaceShimmer = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF38E8D6).copy(alpha = (0.14f * intensity).coerceAtMost(0.20f)),
            Color.Transparent,
        ),
        startY = 0f,
        endY = h * 0.14f,
    )

    return StaticWorldCache.CustomDraw {
        drawRect(brush = trenchBrush, size = size)
        drawRect(brush = surfaceShimmer, size = size)
    }
}

internal fun DrawScope.drawAbyssalDriftDynamic(
    palette: RepsPalette,
    elapsedSec: Double,
    intensity: Float,
    isVivid: Boolean,
    previewMode: Boolean,
    scratch: DynamicSceneScratch,
    brushes: DynamicWorldBrushes,
    hasGpuShader: Boolean = false,
) {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val path = scratch.path

    // 1. Soft feathered turquoise volumetric god-rays (rendered via AGSL volumetric shafts on API 33+)
    val rayBrush = if (hasGpuShader) null else brushes.abyssalRayBrush
    if (rayBrush != null) {
        val rayEndY = h * (if (previewMode) 0.90f else 0.80f)
        for (idx in ABYSSAL_RAY_TOPS.indices) {
            val breathe = 0.55f + 0.45f * sin(elapsedSec * 0.55 + idx * 1.9).toFloat()
            val drift = sin(elapsedSec * 0.35 + idx * 2.1).toFloat() * w * 0.025f
            val centerX = w * ABYSSAL_RAY_TOPS[idx] + drift
            val halfW = w * ABYSSAL_RAY_WIDTHS[idx]
            val sx = (halfW / (w * 0.12f)).coerceIn(0.4f, 1.8f)
            translate(left = centerX, top = 0f) {
                rotate(degrees = 7.5f, pivot = Offset.Zero) {
                    scale(scaleX = sx, scaleY = 1f, pivot = Offset.Zero) {
                        drawRect(
                            brush = rayBrush,
                            topLeft = Offset(-w * 0.12f, 0f),
                            size = Size(w * 0.24f, rayEndY),
                            alpha = (breathe * intensity).coerceIn(0f, 1f),
                        )
                    }
                }
            }
        }
    }

    // 2. Swaying silhouetted giant kelp fronds with organic curved ribbon blades (zero per-frame allocs!)
    val leafPath = scratch.pathAux
    val kelpStroke = if (previewMode) scratch.kelpPreviewStroke else scratch.kelpStroke
    val sc = if (previewMode) 0.62f else 1f
    for (idx in ABYSSAL_KELP_X.indices) {
        val baseX = w * ABYSSAL_KELP_X[idx]
        val stemH = h * ABYSSAL_KELP_H[idx] * (if (previewMode) 1.50f else 1.0f)
        val phaseOff = ABYSSAL_KELP_PHASE[idx]
        val topY = h - stemH
        val sway = sin(elapsedSec * 0.95 + phaseOff).toFloat() * 14f * density
        path.rewind()
        path.moveTo(baseX, h)
        path.cubicTo(
            baseX + sway * 0.4f,
            h - stemH * 0.38f,
            baseX - sway * 0.5f,
            h - stemH * 0.72f,
            baseX + sway,
            topY,
        )
        drawPath(
            path = path,
            color = Color(0xFF0A2A38).copy(alpha = 0.80f),
            style = kelpStroke,
        )
        // Organic curved kelp blades flowing upward along the swaying stalk
        for (leaf in 1..5) {
            val lf = leaf / 6f
            val ly = h - stemH * lf
            val lx = baseX + sway * lf * lf
            val dir = if (leaf % 2 == 0) 1f else -1f
            val bladeLen = (15f + (5 - leaf) * 3.0f) * density * sc
            val bladeW = (4.2f + (5 - leaf) * 0.5f) * density * sc
            val bladeFlutter = sin(elapsedSec * 1.45 + phaseOff + leaf * 0.9).toFloat() * 3.0f * density * sc
            val tipX = lx + dir * bladeLen + bladeFlutter
            val tipY = ly - bladeLen * 0.52f
            leafPath.rewind()
            leafPath.moveTo(lx, ly)
            leafPath.quadraticTo(
                lx + dir * bladeLen * 0.48f,
                ly - bladeLen * 0.48f - bladeW,
                tipX,
                tipY,
            )
            leafPath.quadraticTo(
                lx + dir * bladeLen * 0.54f,
                ly - bladeLen * 0.08f + bladeW * 0.45f,
                lx,
                ly + 1.5f * density * sc,
            )
            leafPath.close()
            drawPath(
                path = leafPath,
                color = Color(0xFF103F52).copy(alpha = 0.66f),
            )
        }
    }

    // 3. Drifting bioluminescent marine snow & rising silver micro-bubbles
    val bubbleCount = if (isVivid || previewMode) 26 else 16
    val travel = h * 0.52f
    for (i in 0 until bubbleCount) {
        val bxBase = w * (0.06f + hash01(i + 13, 2) * 0.88f)
        val riseSpeed = (0.032f + (i % 4) * 0.012f) * h
        val progress = (((elapsedSec * riseSpeed + hash01(i + 5, 8) * travel) % travel) / travel).toFloat()
        val by = h - progress * travel
        val bx = bxBase + sin(elapsedSec * 1.4 + i * 0.9).toFloat() * 6f * density
        val fade = sin(progress * PI).toFloat()
        val tint = if (i % 3 == 0) palette.ambientSecondary else palette.ambientPrimary
        val r = (0.9f + (i % 3) * 0.55f) * density * (if (previewMode) 0.72f else 1f)
        drawCircle(
            color = tint.copy(alpha = (0.44f * fade * intensity).coerceAtMost(0.65f)),
            radius = r,
            center = Offset(bx, by),
        )
    }

    // 4. Translucent bioluminescent moon jellyfish pulsing with rhythmic propulsion & sine tentacles!
    val jellyCount = if (previewMode) 2 else ABYSSAL_JELLIES.size
    for (jIdx in 0 until jellyCount) {
        val spec = ABYSSAL_JELLIES[jIdx]
        val cycle = elapsedSec * spec.pulseFreq + spec.phaseOffset
        val contract = sin(cycle).toFloat() // +1 = narrow thrust, -1 = relaxed flare
        val glideY = sin(cycle - 0.75).toFloat() * (if (previewMode) 5f else 10f) * density
        val driftX = cos(elapsedSec * 0.35 + spec.phaseOffset).toFloat() * (if (previewMode) 6f else 14f) * density
        val jx = w * spec.xFrac + driftX
        val jy = (if (previewMode) h * (0.46f + jIdx * 0.16f) else h * spec.baseYFrac) + glideY

        val baseR = spec.bellRadiusDp * density * (if (previewMode) 0.60f else 1f)
        val bellRx = baseR * (1.0f - 0.14f * contract)
        val bellRy = baseR * (0.72f + 0.15f * contract)
        val coreColor = if (spec.isCyan) Color(0xFF4CF4E6) else Color(0xFF9EA2FF)
        val rimColor = if (spec.isCyan) Color(0xFFA8FFF8) else Color(0xFFD6D8FF)
        val pulseGlow = (0.72f + 0.28f * (0.5f + 0.5f * contract)) * intensity

        // Soft feathered radial bioluminescent aura (scaled to match cached gradient 100% -> 0% falloff!)
        val haloBrush = if (spec.isCyan) brushes.jellyCyanHalo else brushes.jellyVioletHalo
        if (haloBrush != null) {
            val cachedR = if (spec.isCyan) w * 0.16f else w * 0.13f
            val targetR = baseR * 3.1f
            val s = (targetR / cachedR).coerceIn(0.35f, 2.2f)
            translate(left = jx, top = jy) {
                scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
                    drawCircle(
                        brush = haloBrush,
                        radius = cachedR,
                        center = Offset.Zero,
                        alpha = pulseGlow.coerceIn(0f, 1f),
                    )
                }
            }
        }

        // Trailing flowing silk-thin sine tentacles behind the bell
        val tentacleCount = 5
        val tentLen = baseR * 2.45f
        for (tIdx in 0 until tentacleCount) {
            val spread = ((tIdx / (tentacleCount - 1f)) - 0.5f) * 1.35f
            val sx = jx + spread * bellRx
            val sy = jy + bellRy * 0.15f
            val segs = 7
            path.rewind()
            path.moveTo(sx, sy)
            for (seg in 1..segs) {
                val sf = seg / segs.toFloat()
                val wave = sin(cycle * 1.2 - sf * 3.8 + tIdx * 0.85).toFloat() * (4.5f + sf * 7.5f) * density * (if (previewMode) 0.6f else 1f)
                path.lineTo(sx + spread * sf * 3f * density + wave, sy + sf * tentLen)
            }
            drawPath(
                path = path,
                color = coreColor.copy(alpha = (0.44f * (1f - abs(spread) * 0.25f) * intensity).coerceAtMost(0.60f)),
                style = scratch.tentacleStroke,
            )
        }

        // Translucent umbrella bell dome + delicate radial ribs + glowing inner core
        path.rewind()
        path.moveTo(jx - bellRx, jy + bellRy * 0.12f)
        path.cubicTo(
            jx - bellRx * 0.96f,
            jy - bellRy * 1.18f,
            jx + bellRx * 0.96f,
            jy - bellRy * 1.18f,
            jx + bellRx,
            jy + bellRy * 0.12f,
        )
        path.quadraticTo(jx, jy + bellRy * 0.34f, jx - bellRx, jy + bellRy * 0.12f)
        path.close()

        drawPath(path, color = coreColor.copy(alpha = (0.28f * intensity).coerceAtMost(0.40f)))
        drawPath(path, color = rimColor.copy(alpha = (0.76f * intensity).coerceAtMost(0.90f)), style = scratch.medStroke)
        // Bright glowing inner bell crown + 2 unrolled delicate bioluminescent ribs (zero listOf alloc!)
        drawOval(
            color = rimColor.copy(alpha = (0.48f * intensity).coerceAtMost(0.64f)),
            topLeft = Offset(jx - bellRx * 0.42f, jy - bellRy * 0.54f),
            size = Size(bellRx * 0.84f, bellRy * 0.48f),
        )
        val ribColor = rimColor.copy(alpha = (0.32f * intensity).coerceAtMost(0.44f))
        drawLine(ribColor, Offset(jx, jy - bellRy * 0.72f), Offset(jx - bellRx * 0.42f, jy + bellRy * 0.12f), strokeWidth = 0.8f * density, cap = StrokeCap.Round)
        drawLine(ribColor, Offset(jx, jy - bellRy * 0.72f), Offset(jx + bellRx * 0.42f, jy + bellRy * 0.12f), strokeWidth = 0.8f * density, cap = StrokeCap.Round)
    }
}

// ============================================================================
// WORLD 6: SUNLIT DUNES (Journey x Alto Daylight · Monolith · Scarlet Pennant)
// ============================================================================

internal fun buildSunlitDunesStaticCache(
    palette: RepsPalette,
    size: Size,
    density: Float,
    previewMode: Boolean,
    intensity: Float,
): StaticWorldCache {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val ridgeBaseY = if (previewMode) h * 0.56f else h * 0.72f

    // Warm sunlit daylight sky: dusty cerulean zenith -> bone apricot -> glowing desert gold
    val skyBrush = Brush.verticalGradient(
        0.0f to Color(0xFFE7EFF2),
        0.44f to Color(0xFFF6E9DB),
        0.68f to Color(0xFFF8D7B2),
        1.0f to Color(0xFFE8B480),
    )
    val sunCenter = Offset(w * 0.76f, if (previewMode) h * 0.30f else h * 0.625f)
    val sunR = w * (if (previewMode) 0.068f else 0.066f)
    val sunHalo = Brush.radialGradient(
        colors = listOf(
            Color(0xFFFFFCF2).copy(alpha = 0.76f),
            Color(0xFFFFDDA6).copy(alpha = 0.36f),
            Color.Transparent,
        ),
        center = sunCenter,
        radius = sunR * 3.6f,
    )

    // Sweeping S-curve Journey-style dunes (zero sharp triangular spikes — smooth sinuous slip-faces!)
    val duneFar = Path().apply {
        moveTo(0f, h)
        lineTo(0f, ridgeBaseY + h * 0.015f)
        cubicTo(w * 0.24f, ridgeBaseY - h * 0.055f, w * 0.54f, ridgeBaseY + h * 0.022f, w, ridgeBaseY - h * 0.032f)
        lineTo(w, h)
        close()
    }
    val duneMidLit = Path().apply {
        val y = ridgeBaseY + h * 0.052f
        moveTo(0f, h)
        lineTo(0f, y - h * 0.018f)
        cubicTo(w * 0.22f, y + h * 0.026f, w * 0.46f, y - h * 0.062f, w * 0.70f, y - h * 0.028f)
        cubicTo(w * 0.84f, y - h * 0.008f, w * 0.93f, y + h * 0.012f, w, y + h * 0.020f)
        lineTo(w, h)
        close()
    }
    // Smooth curving leeward shadow slope following the mid-dune crest gently toward bottom-left
    val duneMidSlipFace = Path().apply {
        val y = ridgeBaseY + h * 0.052f
        moveTo(w * 0.62f, y - h * 0.038f)
        cubicTo(w * 0.46f, y - h * 0.012f, w * 0.28f, y + h * 0.032f, 0f, y + h * 0.075f)
        lineTo(0f, h)
        lineTo(w * 0.72f, h)
        cubicTo(w * 0.68f, y + h * 0.08f, w * 0.65f, y + h * 0.01f, w * 0.62f, y - h * 0.038f)
        close()
    }
    val duneForeLit = Path().apply {
        val y = ridgeBaseY + h * 0.120f
        moveTo(0f, h)
        lineTo(0f, y - h * 0.036f)
        cubicTo(w * 0.26f, y - h * 0.072f, w * 0.58f, y + h * 0.032f, w, y - h * 0.008f)
        lineTo(w, h)
        close()
    }
    // Warm sunlit ridge crest highlight ribbon along foreground dune
    val duneForeCrest = Path().apply {
        val y = ridgeBaseY + h * 0.120f
        moveTo(0f, y - h * 0.036f)
        cubicTo(w * 0.26f, y - h * 0.072f, w * 0.58f, y + h * 0.032f, w, y - h * 0.008f)
    }
    // Deep foreground trough wave sweeping softly at the very base
    val duneBottom = Path().apply {
        val y = ridgeBaseY + h * 0.185f
        moveTo(0f, h)
        lineTo(0f, y + h * 0.015f)
        cubicTo(w * 0.34f, y - h * 0.038f, w * 0.68f, y + h * 0.025f, w, y - h * 0.028f)
        lineTo(w, h)
        close()
    }

    // Solitary weathered sandstone monolith embedded behind the foreground dune + directional ground shadow
    val monoX = w * 0.31f
    val monoBaseY = ridgeBaseY + h * 0.088f // Buried deep beneath the foreground dune crest so base is never floating!
    val monoH = (if (previewMode) h * 0.26f else h * 0.125f)
    val monoW = monoH * 0.19f
    val monolithLeft = Path().apply {
        moveTo(monoX - monoW * 0.62f, monoBaseY)
        lineTo(monoX - monoW * 0.40f, monoBaseY - monoH * 0.94f)
        lineTo(monoX, monoBaseY - monoH)
        lineTo(monoX, monoBaseY)
        close()
    }
    val monolithRight = Path().apply {
        moveTo(monoX, monoBaseY)
        lineTo(monoX, monoBaseY - monoH)
        lineTo(monoX + monoW * 0.46f, monoBaseY - monoH * 0.88f)
        lineTo(monoX + monoW * 0.58f, monoBaseY)
        close()
    }
    // Warm burnt-sienna cast shadow stretching down-left away from the upper-right desert sun
    val monolithShadow = Path().apply {
        val shadowY = ridgeBaseY + h * 0.072f
        moveTo(monoX - monoW * 0.52f, shadowY)
        lineTo(monoX + monoW * 0.45f, shadowY)
        lineTo(monoX - w * 0.16f, shadowY + h * 0.032f)
        lineTo(monoX - w * 0.20f, shadowY + h * 0.014f)
        close()
    }

    val farBrush = Brush.verticalGradient(listOf(Color(0xFFE9BA8A), Color(0xFFD99B68)), startY = ridgeBaseY - h * 0.06f, endY = h)
    val midBrush = Brush.verticalGradient(listOf(Color(0xFFEDA96A), Color(0xFFD08048)), startY = ridgeBaseY, endY = h)
    val slipBrush = Brush.horizontalGradient(
        colors = listOf(Color(0xFFB56035).copy(alpha = 0.28f), Color(0xFFB56035).copy(alpha = 0.14f), Color.Transparent),
        startX = 0f,
        endX = w * 0.72f,
    )
    val foreBrush = Brush.verticalGradient(listOf(Color(0xFFE29352), Color(0xFFC26A38)), startY = ridgeBaseY + h * 0.04f, endY = h)
    val bottomBrush = Brush.verticalGradient(listOf(Color(0xFFC86F3B), Color(0xFF9F4E29)), startY = ridgeBaseY + h * 0.14f, endY = h)

    return StaticWorldCache.CustomDraw {
        drawRect(brush = skyBrush, size = size)
        drawRect(brush = sunHalo, size = size)
        drawCircle(color = Color(0xFFFFFBF0).copy(alpha = 0.94f), radius = sunR, center = sunCenter)

        // Sweeping layered S-curve dunes
        drawPath(duneFar, brush = farBrush)
        drawPath(duneMidLit, brush = midBrush)
        drawPath(duneMidSlipFace, brush = slipBrush)

        // Directional sand shadow + weathered sandstone monolith rooted behind the foreground dune!
        drawPath(monolithShadow, color = Color(0xFF9C4E2C).copy(alpha = 0.24f))
        drawPath(monolithLeft, color = Color(0xFF7D3F2A))
        drawPath(monolithRight, color = Color(0xFFD88B52))

        // Foreground dune + sunlit golden rim + warm deep foreground trough
        drawPath(duneForeLit, brush = foreBrush)
        drawPath(
            duneForeCrest,
            color = Color(0xFFFFE0B2).copy(alpha = 0.55f),
            style = Stroke(width = 1.4f * density, cap = StrokeCap.Round),
        )
        drawPath(duneBottom, brush = bottomBrush)
    }
}

internal fun DrawScope.drawSunlitDunesDynamic(
    palette: RepsPalette,
    elapsedSec: Double,
    intensity: Float,
    isVivid: Boolean,
    previewMode: Boolean,
    scratch: DynamicSceneScratch,
) {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val ridgeBaseY = if (previewMode) h * 0.56f else h * 0.72f
    val path = scratch.path

    // 1. Long Journey-style scarlet cloth pennant snapping in the desert wind from the monolith!
    val monoX = w * 0.31f
    val monoBaseY = ridgeBaseY + h * 0.088f
    val monoH = if (previewMode) h * 0.26f else h * 0.125f
    val anchorX = monoX + monoH * 0.04f
    val anchorY = monoBaseY - monoH * 0.90f
    val bannerLen = (if (previewMode) 28f else 48f) * density
    val bannerBaseW = (if (previewMode) 4.2f else 6.0f) * density
    val segs = 10

    path.rewind()
    path.moveTo(anchorX, anchorY - bannerBaseW * 0.5f)
    for (s in 1..segs) {
        val f = s / segs.toFloat()
        val wave = sin(elapsedSec * 5.8 - f * 5.2).toFloat() * (1.5f + f * 6.5f) * density * (if (previewMode) 0.6f else 1f)
        val halfThick = bannerBaseW * 0.5f * (1f - f * 0.75f)
        path.lineTo(anchorX + f * bannerLen, anchorY + wave - halfThick + f * 2.5f * density)
    }
    for (s in segs downTo 0) {
        val f = s / segs.toFloat()
        val wave = sin(elapsedSec * 5.8 - f * 5.2).toFloat() * (1.5f + f * 6.5f) * density * (if (previewMode) 0.6f else 1f)
        val halfThick = bannerBaseW * 0.5f * (1f - f * 0.75f)
        path.lineTo(anchorX + f * bannerLen, anchorY + wave + halfThick + f * 2.5f * density)
    }
    path.close()
    drawPath(path, color = Color(0xFFC23225).copy(alpha = 0.94f))

    // 2. Silky horizontal sand-veil ribbons shearing smoothly off the golden dune crests!
    val veilCount = if (isVivid || previewMode) 18 else 12
    val windSpeed = (if (isVivid) 0.24 else 0.16) * w
    for (i in 0 until veilCount) {
        val baseY = ridgeBaseY + h * (-0.01f + hash01(i + 7, 3) * 0.18f)
        val offset = hash01(i + 23, 5) * w
        val x = ((offset + elapsedSec * windSpeed * (0.75 + (i % 3) * 0.22)) % (w * 1.25f)).toFloat() - w * 0.12f
        val len = (24f + (i % 4) * 14f) * density * (if (previewMode) 0.6f else 1f)
        val lift = sin(elapsedSec * 2.4 + i * 1.3).toFloat() * 3.5f * density
        val alpha = ((0.24f + (i % 3) * 0.08f) * intensity).coerceAtMost(0.42f)
        drawLine(
            color = Color(0xFFFFF0D4).copy(alpha = alpha),
            start = Offset(x, baseY + lift),
            end = Offset(x + len, baseY + lift - 2.2f * density),
            strokeWidth = (1.0f + (i % 2) * 0.45f) * density,
            cap = StrokeCap.Round,
        )
    }

    // 3. Two tiny distant desert swifts gliding effortlessly on a thermal above the dunes
    if (!previewMode) {
        for (b in 0 until 2) {
            val cycle = ((elapsedSec * (0.045 + b * 0.008) + b * 0.42) % 1.0).toFloat()
            val bx = w * (0.08f + cycle * 0.84f)
            val by = h * (0.56f + b * 0.035f) + sin(elapsedSec * 1.2 + b * 2.0).toFloat() * 5f * density
            val wing = sin(elapsedSec * 5.2 + b * 1.8).toFloat() * 2.2f * density
            val span = (4.2f - b * 0.6f) * density
            val birdColor = Color(0xFF5D3426).copy(alpha = 0.58f)
            drawLine(birdColor, Offset(bx - span, by - wing), Offset(bx, by), strokeWidth = 1.0f * density, cap = StrokeCap.Round)
            drawLine(birdColor, Offset(bx, by), Offset(bx + span, by - wing), strokeWidth = 1.0f * density, cap = StrokeCap.Round)
        }
    }
}

// ============================================================================
// WORLD 7: AERIAL TIDE (90-Degree Top-Down Coastal Drone · Turquoise & Surf)
// ============================================================================

internal fun buildAerialTideStaticCache(
    palette: RepsPalette,
    size: Size,
    density: Float,
    previewMode: Boolean,
    intensity: Float,
): StaticWorldCache {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)

    // 90-degree top-down Aegean sea gradient (deep sapphire-teal top-left -> crystal turquoise shallows)
    val waterBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFCDE9ED), // Soft sea-glass top for ultra-clean frosted card legibility
            Color(0xFF7BD3DF),
            Color(0xFF28AFC2),
            Color(0xFF198EA3),
        ),
        start = Offset(0f, 0f),
        end = Offset(w * 0.65f, h * 0.78f),
    )

    // Warm champagne-gold curved sandbar sweeping across the lower-right corner!
    val sandStartY = if (previewMode) h * 0.54f else h * 0.72f
    val sandbarPath = Path().apply {
        moveTo(0f, h)
        lineTo(0f, sandStartY + h * 0.14f)
        cubicTo(w * 0.34f, sandStartY + h * 0.10f, w * 0.62f, sandStartY - h * 0.04f, w, sandStartY - h * 0.08f)
        lineTo(w, h)
        close()
    }
    val sandBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFE7C796),
            Color(0xFFF2DAB2),
            Color(0xFFF7E5C8),
        ),
        start = Offset(w * 0.25f, sandStartY),
        end = Offset(w, h),
    )

    return StaticWorldCache.CustomDraw {
        drawRect(brush = waterBrush, size = size)
        drawPath(sandbarPath, brush = sandBrush)
    }
}

internal fun DrawScope.drawAerialTideDynamic(
    palette: RepsPalette,
    elapsedSec: Double,
    intensity: Float,
    isVivid: Boolean,
    previewMode: Boolean,
    scratch: DynamicSceneScratch,
    hasGpuShader: Boolean = false,
) {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val sandStartY = if (previewMode) h * 0.54f else h * 0.72f
    val path = scratch.path

    // 1. Sunlit caustic glints (rendered natively via Voronoi AGSL shader on API 33+)
    if (!hasGpuShader) {
        val causticCount = if (isVivid || previewMode) 16 else 10
        for (i in 0 until causticCount) {
            val cx = w * (0.08f + hash01(i + 15, 2) * 0.78f)
            val cy = (if (previewMode) h * (0.14f + hash01(i + 29, 3) * 0.42f) else h * (0.50f + hash01(i + 29, 3) * 0.22f))
            val shimmer = 0.35f + 0.65f * sin(elapsedSec * (1.8 + (i % 3) * 0.5) + i * 1.4).toFloat()
            val rx = (8f + (i % 4) * 5f) * density * (if (previewMode) 0.55f else 1f)
            val ry = rx * 0.42f
            drawOval(
                color = Color.White.copy(alpha = (0.16f * shimmer * intensity).coerceAtMost(0.24f)),
                topLeft = Offset(cx - rx * 0.5f, cy - ry * 0.5f),
                size = Size(rx, ry),
                style = scratch.thinStroke,
            )
        }
    }

    // 2. Graceful deep-seabed manta ray shadow gliding slowly across the turquoise shallows!
    if (!previewMode) {
        val mantaCycle = 20.0
        val mt = ((elapsedSec + 11.4) % mantaCycle).toFloat() / mantaCycle.toFloat()
        val mx = w * (-0.10f + mt * 1.20f)
        val my = h * (0.695f - mt * 0.085f) + sin(elapsedSec * 0.8).toFloat() * 4.5f * density
        val wingFlap = sin(elapsedSec * 2.1).toFloat() * 4.0f * density
        val ms = 21f * density
        path.rewind()
        path.moveTo(mx + ms * 0.95f, my) // head
        path.quadraticTo(mx + ms * 0.25f, my - ms * 1.15f + wingFlap, mx - ms * 0.35f, my - ms * 0.45f)
        path.lineTo(mx - ms * 1.65f, my) // graceful whip tail
        path.lineTo(mx - ms * 0.35f, my + ms * 0.45f)
        path.quadraticTo(mx + ms * 0.25f, my + ms * 1.15f - wingFlap, mx + ms * 0.95f, my)
        path.close()
        rotate(degrees = -16f, pivot = Offset(mx, my)) {
            drawPath(path, color = Color(0xFF064454).copy(alpha = 0.26f))
        }
    }

    // 3. Multi-layer translucent scalloped surf waves washing over golden sandbar & leaving wet sheen!
    val waveCycles = 2
    val wavePeriod = 5.4
    for (wIdx in 0 until waveCycles) {
        val raw = ((elapsedSec / wavePeriod + wIdx * 0.5) % 1.0).toFloat()
        // Cubic rapid surge forward (0..0.38), smooth slow recession (0.38..1.0)
        val reach = if (raw < 0.38f) {
            val s = raw / 0.38f
            1f - (1f - s).pow(3f)
        } else {
            val r = (raw - 0.38f) / 0.62f
            (1f - r).pow(1.4f)
        }
        val pushPx = reach * (if (previewMode) h * 0.22f else h * 0.085f)
        val foamAlpha = (0.38f + 0.54f * sin(raw * PI).toFloat()).coerceIn(0.18f, 0.94f)

        // Darker glistening wet-sand evaporation zone just ahead of the wave tongue (zero per-frame Stroke alloc!)
        if (wIdx == 0) {
            val wetPush = (0.85f * (if (previewMode) h * 0.22f else h * 0.085f))
            buildSurfWavePath(path, w, h, sandStartY, wetPush + 7f * density, elapsedSec * 0.4, closedBottom = false)
            drawPath(
                path = path,
                color = Color(0xFFC29A63).copy(alpha = (0.28f * (0.4f + 0.6f * reach)).coerceAtMost(0.36f)),
                style = scratch.wetSandStroke,
            )
        }

        // Build curved shoreline once and reuse for both translucent surf sheet & crisp seafoam crest!
        buildSurfWavePath(path, w, h, sandStartY, pushPx, elapsedSec + wIdx * 1.9, closedBottom = false)
        val fillPath = scratch.pathAux
        fillPath.rewind()
        fillPath.addPath(path)
        fillPath.lineTo(w, 0f)
        fillPath.lineTo(0f, 0f)
        fillPath.close()
        drawPath(
            path = fillPath,
            color = Color(0xFF2CB9CC).copy(alpha = (0.32f + wIdx * 0.10f) * (0.55f + 0.45f * reach)),
        )

        // Crisp lacy white seafoam crest tracing the curved scalloped shoreline!
        drawPath(
            path = path,
            color = Color.White.copy(alpha = (foamAlpha * 0.88f).coerceAtMost(0.94f)),
            style = scratch.foamStroke,
        )
        // Secondary delicate trailing foam lace + tiny cellular seafoam pearls behind the crest
        buildSurfWavePath(path, w, h, sandStartY, (pushPx - 8f * density).coerceAtLeast(0f), elapsedSec + wIdx * 1.9 + 0.7, closedBottom = false)
        drawPath(
            path = path,
            color = Color.White.copy(alpha = (foamAlpha * 0.36f).coerceAtMost(0.48f)),
            style = scratch.medStroke,
        )
        if (!previewMode) {
            for (bubble in 0 until 12) {
                val bf = (bubble + 0.35f) / 12f
                val bx = bf * w
                val baseY = (sandStartY + h * 0.14f) * (1f - bf) + (sandStartY - h * 0.08f) * bf - sin(bf * PI).toFloat() * h * 0.025f
                val scallop = sin(bf * 5.0 * PI + (elapsedSec + wIdx * 1.9) * 1.4).toFloat() * h * 0.009f
                val by = baseY + pushPx + scallop - (4f + (bubble % 3) * 5f) * density
                drawCircle(
                    color = Color.White.copy(alpha = (foamAlpha * 0.42f).coerceAtMost(0.55f)),
                    radius = (1.1f + (bubble % 3) * 0.55f) * density,
                    center = Offset(bx, by),
                )
            }
        }
    }
}

private fun buildSurfWavePath(
    path: Path,
    w: Float,
    h: Float,
    sandStartY: Float,
    pushPx: Float,
    t: Double,
    closedBottom: Boolean,
) {
    path.rewind()
    val steps = 20
    for (s in 0..steps) {
        val f = s / steps.toFloat()
        val x = f * w
        // Follows the exact curved diagonal sandbar shoreline + gentle scalloped surf undulation
        val baseY = (sandStartY + h * 0.14f) * (1f - f) + (sandStartY - h * 0.08f) * f - sin(f * PI).toFloat() * h * 0.025f
        val scallop = sin(f * 5.0 * PI + t * 1.4).toFloat() * h * 0.009f
        val y = baseY + pushPx + scallop
        if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    if (closedBottom) {
        path.lineTo(w, 0f)
        path.lineTo(0f, 0f)
        path.close()
    }
}

// ============================================================================
// WORLD 8: AURORA FJORD (Volumetric Nordic Curtains · Glacial Mirror Lake)
// ============================================================================

private val FJORD_STAR_X = floatArrayOf(0.09f, 0.21f, 0.34f, 0.47f, 0.62f, 0.74f, 0.86f, 0.93f, 0.15f, 0.56f, 0.79f, 0.39f)
private val FJORD_STAR_Y = floatArrayOf(0.54f, 0.58f, 0.52f, 0.56f, 0.51f, 0.59f, 0.53f, 0.57f, 0.63f, 0.61f, 0.64f, 0.60f)

internal fun buildAuroraFjordStaticCache(
    palette: RepsPalette,
    size: Size,
    density: Float,
    previewMode: Boolean,
    intensity: Float,
): StaticWorldCache {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val horizonY = if (previewMode) h * 0.66f else h * 0.77f
    val peakH = if (previewMode) h * 0.24f else h * 0.11f

    val skyBrush = Brush.verticalGradient(
        0.0f to Color(0xFF02060E),
        0.48f to Color(0xFF061322),
        0.74f to Color(0xFF0B2536),
        1.0f to Color(0xFF030A14),
    )
    val lakeBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF081B2C), Color(0xFF040D18), Color(0xFF02050B)),
        startY = horizonY,
        endY = h,
    )

    // Steep jagged Norwegian fjord walls flanking a deep glacial channel
    val farFjord = Path().apply {
        moveTo(0f, horizonY)
        lineTo(0f, horizonY - peakH * 0.88f)
        lineTo(w * 0.14f, horizonY - peakH * 1.05f)
        lineTo(w * 0.29f, horizonY - peakH * 0.34f)
        lineTo(w * 0.44f, horizonY - peakH * 0.52f)
        lineTo(w * 0.58f, horizonY - peakH * 0.20f)
        lineTo(w * 0.74f, horizonY - peakH * 0.94f)
        lineTo(w * 0.89f, horizonY - peakH * 0.66f)
        lineTo(w, horizonY - peakH * 0.82f)
        lineTo(w, horizonY + 2f)
        close()
    }
    val nearFjord = Path().apply {
        moveTo(0f, horizonY)
        lineTo(0f, horizonY - peakH * 0.48f)
        lineTo(w * 0.22f, horizonY - peakH * 0.62f)
        lineTo(w * 0.42f, horizonY + 2f)
        lineTo(w * 0.62f, horizonY + 2f)
        lineTo(w * 0.78f, horizonY - peakH * 0.54f)
        lineTo(w, horizonY - peakH * 0.32f)
        lineTo(w, horizonY + 2f)
        close()
    }

    // Soft atmospheric glacial fjord mist blending the mountains seamlessly into the mirror lake
    val mistHalfH = (if (previewMode) h * 0.08f else h * 0.055f).coerceAtLeast(12f * density)
    val horizonMistBrush = Brush.verticalGradient(
        0.0f to Color.Transparent,
        0.46f to Color(0xFF1A5A5E).copy(alpha = 0.24f * intensity),
        0.54f to Color(0xFF2B7A78).copy(alpha = 0.18f * intensity),
        1.0f to Color.Transparent,
        startY = horizonY - mistHalfH,
        endY = horizonY + mistHalfH,
    )

    return StaticWorldCache.CustomDraw {
        drawRect(brush = skyBrush, size = size)
        drawPath(farFjord, color = Color(0xFF0B1C2D))
        drawPath(nearFjord, color = Color(0xFF060F1A))
        // Soft glacial snow-ridge edge highlight catching emerald & violet aurora
        drawLine(Color(0xFF4FF2B8).copy(alpha = 0.24f * intensity), Offset(0f, horizonY - peakH * 0.48f), Offset(w * 0.22f, horizonY - peakH * 0.62f), strokeWidth = 1.0f * density)
        drawLine(Color(0xFF9C7DFF).copy(alpha = 0.22f * intensity), Offset(w * 0.78f, horizonY - peakH * 0.54f), Offset(w, horizonY - peakH * 0.32f), strokeWidth = 1.0f * density)

        // Glacial mirror lake below horizon + mist veil softening the shoreline seam
        drawRect(brush = lakeBrush, topLeft = Offset(0f, horizonY), size = Size(w, h - horizonY))
        drawRect(
            brush = horizonMistBrush,
            topLeft = Offset(0f, horizonY - mistHalfH),
            size = Size(w, mistHalfH * 2f),
        )
    }
}

internal fun DrawScope.drawAuroraFjordDynamic(
    palette: RepsPalette,
    elapsedSec: Double,
    intensity: Float,
    isVivid: Boolean,
    previewMode: Boolean,
    scratch: DynamicSceneScratch,
    burst: Float = 0f,
    hasGpuShader: Boolean = false,
) {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val horizonY = if (previewMode) h * 0.66f else h * 0.77f
    val lakeH = (h - horizonY).coerceAtLeast(1f)
    val path = scratch.path

    // 1. Subtle crisp Nordic arctic stars above the fjord
    for (i in FJORD_STAR_X.indices) {
        val sx = w * FJORD_STAR_X[i]
        val sy = if (previewMode) h * (0.14f + (i % 5) * 0.08f) else h * FJORD_STAR_Y[i]
        val tw = 0.35f + 0.65f * (0.5f + 0.5f * sin(elapsedSec * (1.4 + (i % 3) * 0.5) + i * 1.7).toFloat())
        drawCircle(Color(0xFFE4F6FF).copy(alpha = (0.68f * tw * intensity).coerceAtMost(0.85f)), radius = 1.1f * density, center = Offset(sx, sy))
    }

    // 2. Layered undulating vertical-ray solar curtains & aurora lake ripples (rendered on GPU via AGSL on API 33+)
    if (!hasGpuShader) {
        val curtainCount = 2
        val steps = 18
        for (cIdx in 0 until curtainCount) {
            val baseY = horizonY - h * (if (previewMode) 0.22f + cIdx * 0.10f else 0.115f + cIdx * 0.048f)
            val rayH = h * (if (previewMode) 0.26f else 0.105f) * (1f + burst * 0.35f)
            val tint = when {
                burst > 0.25f && cIdx == 1 -> Color(0xFFFFCA6E)
                cIdx == 0 -> palette.ambientPrimary
                else -> palette.ambientSecondary
            }
            path.rewind()
            for (s in 0..steps) {
                val f = s / steps.toFloat()
                val x = f * w
                val wave = sin(f * 5.2 + elapsedSec * (0.65 + cIdx * 0.25) + cIdx * 1.8).toFloat() * h * (if (previewMode) 0.055f else 0.024f)
                val fold = cos(f * 9.5 - elapsedSec * 0.9 + cIdx).toFloat() * h * 0.010f
                val y = baseY + wave + fold
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            for (s in steps downTo 0) {
                val f = s / steps.toFloat()
                val x = f * w
                val wave = sin(f * 5.2 + elapsedSec * (0.65 + cIdx * 0.25) + cIdx * 1.8).toFloat() * h * (if (previewMode) 0.055f else 0.024f)
                val fold = cos(f * 9.5 - elapsedSec * 0.9 + cIdx).toFloat() * h * 0.010f
                val yTop = baseY + wave + fold - rayH * (0.65f + 0.35f * sin(f * 6.0 + elapsedSec).toFloat())
                path.lineTo(x, yTop)
            }
            path.close()
            drawPath(path, color = tint.copy(alpha = ((0.18f + cIdx * 0.05f + burst * 0.14f) * intensity).coerceAtMost(0.42f)))

            // Crisp luminous lower curtain edge ribbon
            path.rewind()
            for (s in 0..steps) {
                val f = s / steps.toFloat()
                val x = f * w
                val wave = sin(f * 5.2 + elapsedSec * (0.65 + cIdx * 0.25) + cIdx * 1.8).toFloat() * h * (if (previewMode) 0.055f else 0.024f)
                val fold = cos(f * 9.5 - elapsedSec * 0.9 + cIdx).toFloat() * h * 0.010f
                val y = baseY + wave + fold
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = tint.copy(alpha = ((0.55f + burst * 0.25f) * intensity).coerceAtMost(0.86f)), style = scratch.medStroke)
        }

        val reflSlices = if (previewMode) 5 else 9
        for (s in 0 until reflSlices) {
            val frac = (s + 0.5f) / reflSlices.toFloat()
            val ry = horizonY + lakeH * (0.08f + frac * 0.78f)
            val wobble = sin(elapsedSec * 2.1 + s * 1.4).toFloat() * (4f + frac * 8f) * density
            val rw = w * (0.28f + frac * 0.26f)
            val col = if (s % 2 == 0) palette.ambientPrimary else palette.ambientSecondary
            drawLine(
                color = col.copy(alpha = ((0.20f - frac * 0.14f) * intensity).coerceIn(0.02f, 0.28f)),
                start = Offset(w * 0.52f - rw * 0.5f + wobble, ry),
                end = Offset(w * 0.52f + rw * 0.5f + wobble, ry),
                strokeWidth = (2.0f - frac * 0.7f) * density,
                cap = StrokeCap.Round,
            )
        }
    }
}

// ============================================================================
// WORLD 9: LIQUID PRISM (OLED Iridescent Ferrofluid · Touch-Reactive Ripples)
// ============================================================================

internal fun buildLiquidPrismStaticCache(
    palette: RepsPalette,
    size: Size,
    density: Float,
    previewMode: Boolean,
    intensity: Float,
): StaticWorldCache {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val baseBrush = Brush.verticalGradient(
        0.0f to Color(0xFF010104),
        0.52f to Color(0xFF04050D),
        0.82f to Color(0xFF090B1A),
        1.0f to Color(0xFF020206),
    )
    val sheenGlow = Brush.radialGradient(
        colors = listOf(
            Color(0xFF6CE0FF).copy(alpha = 0.14f * intensity),
            Color(0xFFE07BFF).copy(alpha = 0.08f * intensity),
            Color.Transparent,
        ),
        center = Offset(w * 0.54f, if (previewMode) h * 0.54f else h * 0.74f),
        radius = w * 0.62f,
    )
    return StaticWorldCache.CustomDraw {
        drawRect(brush = baseBrush, size = size)
        drawRect(brush = sheenGlow, size = size)
    }
}

internal fun DrawScope.drawLiquidPrismDynamic(
    palette: RepsPalette,
    elapsedSec: Double,
    intensity: Float,
    isVivid: Boolean,
    previewMode: Boolean,
    scratch: DynamicSceneScratch,
    burst: Float = 0f,
    touchFrac: Offset = Offset(0.5f, 0.72f),
) {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val path = scratch.path
    val ribbons = if (isVivid || previewMode) 6 else 4
    val baseStageY = if (previewMode) h * 0.36f else h * 0.60f
    val stageSpan = if (previewMode) h * 0.58f else h * 0.32f
    val steps = 18

    // Sculpted obsidian ferrofluid crests with thin-film iridescent cyan/violet/copper edge glints
    for (rIdx in 0 until ribbons) {
        val rf = rIdx / ribbons.toFloat()
        val cy = baseStageY + rf * stageSpan
        val amp = (if (previewMode) 12f else 18f) * density * (0.75f + 0.35f * rf)
        val tint = when (rIdx % 3) {
            0 -> Color(0xFF6CE0FF)
            1 -> Color(0xFFE07BFF)
            else -> Color(0xFFF8B862)
        }
        path.rewind()
        for (s in 0..steps) {
            val f = s / steps.toFloat()
            val x = f * w
            val w1 = sin(f * 4.8 + elapsedSec * (0.75 + rIdx * 0.14) + rIdx * 1.1).toFloat()
            val w2 = cos(f * 8.2 - elapsedSec * 0.55 + rIdx * 1.9).toFloat() * 0.45f
            val y = cy + (w1 + w2) * amp
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        // Soft glossy dark fluid body fill beneath crest
        val fillPath = scratch.pathAux
        fillPath.rewind()
        fillPath.addPath(path)
        fillPath.lineTo(w, h)
        fillPath.lineTo(0f, h)
        fillPath.close()
        drawPath(fillPath, color = Color(0xFF060712).copy(alpha = 0.58f))

        // Glowing thin-film specular rim highlight + soft molten metallic sheen ribbon along crest
        val rimAlpha = ((0.42f + 0.18f * sin(elapsedSec * 1.6 + rIdx).toFloat() + burst * 0.28f) * intensity).coerceIn(0.12f, 0.86f)
        drawPath(path, color = tint.copy(alpha = rimAlpha * 0.22f), style = scratch.wetSandStroke)
        drawPath(path, color = tint.copy(alpha = rimAlpha * 0.42f), style = scratch.kelpStroke)
        drawPath(path, color = tint.copy(alpha = rimAlpha), style = scratch.medStroke)
    }

    // Expanding iridescent interference ripple radiating from the user's Save/PR tap!
    if (burst > 0.02f) {
        val cx = w * touchFrac.x
        val cy = (if (previewMode) h * 0.52f else h * touchFrac.y.coerceIn(0.45f, 0.86f))
        val prog = 1f - burst
        val radius = (22f + prog * w * 0.65f) * (if (previewMode) 0.55f else 1f)
        drawCircle(
            color = Color(0xFFF8B862).copy(alpha = (burst * 0.65f).coerceAtMost(0.75f)),
            radius = radius,
            center = Offset(cx, cy),
            style = scratch.foamStroke,
        )
        drawCircle(
            color = Color(0xFF6CE0FF).copy(alpha = (burst * 0.45f).coerceAtMost(0.55f)),
            radius = radius * 0.68f,
            center = Offset(cx, cy),
            style = scratch.medStroke,
        )
    }
}

// ============================================================================
// DAYLIGHT PAPER (Static Warm Editorial Sunlight Wash · 0 FPS)
// ============================================================================

internal fun buildDaylightPaperStaticCache(
    palette: RepsPalette,
    size: Size,
    intensity: Float,
): StaticWorldCache {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    return StaticWorldCache.DaylightPaper(
        topWash = Brush.radialGradient(
            colors = listOf(
                Color(0xFFF6C47B).copy(alpha = (0.20f * intensity).coerceAtMost(0.28f)),
                Color(0xFFF3B169).copy(alpha = (0.06f * intensity).coerceAtMost(0.10f)),
                Color.Transparent,
            ),
            center = Offset(w * 0.90f, h * 0.05f),
            radius = w * 1.05f,
        ),
        bottomWash = Brush.radialGradient(
            colors = listOf(
                palette.ambientSecondary.copy(alpha = (0.065f * intensity).coerceAtMost(0.10f)),
                Color.Transparent,
            ),
            center = Offset(w * 0.12f, h * 0.92f),
            radius = w * 0.72f,
        ),
    )
}
