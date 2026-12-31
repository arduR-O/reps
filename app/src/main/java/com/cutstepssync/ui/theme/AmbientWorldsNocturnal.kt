package com.cutstepssync.ui.theme

import androidx.compose.ui.geometry.CornerRadius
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ============================================================================
// WORLD 1: KYOTO SAKURA (Cherry Bough · Swaying Chochin Lantern · Pagoda Pond)
// ============================================================================

private data class BlossomCluster(
    val xFrac: Float,
    val yFrac: Float,
    val rDp: Float,
    val tone: Int, // 0 = deep rose shadow, 1 = mid sakura, 2 = sunlit cream-pink
)

private data class SakuraPetalSeed(
    val spawnXFrac: Float,
    val spawnYFrac: Float,
    val sizeDp: Float,
    val depth: Float, // 0.55 far, 1.0 mid, 1.45 near
    val vyFracPerSec: Float,
    val flutterFreq: Float,
    val swayAmpDp: Float,
    val phaseOffset: Float,
    val primaryTint: Boolean,
    val ripplesPond: Boolean,
)

private val SAKURA_PETAL_SEEDS = List(30) { i ->
    val tier = i % 3
    val depth = when (tier) {
        0 -> 0.58f
        1 -> 1.0f
        else -> 1.38f
    }
    SakuraPetalSeed(
        spawnXFrac = 0.34f + hash01(i + 11, 2) * 0.72f,
        spawnYFrac = 0.44f + hash01(i + 29, 4) * 0.24f,
        sizeDp = (4.6f + tier * 1.9f),
        depth = depth,
        vyFracPerSec = 0.055f + tier * 0.024f,
        flutterFreq = 2.0f + (i % 5) * 0.32f,
        swayAmpDp = 9f + tier * 5f,
        phaseOffset = hash01(i + 43, 7) * 14f,
        primaryTint = i % 3 != 0,
        ripplesPond = tier >= 1 && i % 3 == 0,
    )
}

internal fun buildSakuraStaticCache(
    palette: RepsPalette,
    size: Size,
    density: Float,
    previewMode: Boolean,
    intensity: Float,
): StaticWorldCache {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val horizonY = if (previewMode) h * 0.64f else h * 0.77f
    val moonCenter = Offset(
        x = w * (if (previewMode) 0.56f else 0.24f),
        y = if (previewMode) h * 0.42f else h * 0.635f,
    )
    val moonRadius = w * (if (previewMode) 0.052f else 0.064f)

    val skyBrush = Brush.verticalGradient(
        0.0f to Color(0xFF100A19),
        0.48f to Color(0xFF1D112B),
        0.72f to Color(0xFF391C3E),
        1.0f to Color(0xFF140C1E),
    )
    val moonHaloBrush = Brush.radialGradient(
        colors = listOf(
            Color(0xFFFFDCEB).copy(alpha = (0.24f * intensity).coerceAtMost(0.32f)),
            Color(0xFFF296B5).copy(alpha = (0.09f * intensity).coerceAtMost(0.14f)),
            Color.Transparent,
        ),
        center = moonCenter,
        radius = moonRadius * 4.2f,
    )
    val pondBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF1B1028),
            Color(0xFF10091A),
            Color(0xFF0A0612),
        ),
        startY = horizonY,
        endY = h,
    )

    // Stepped misty Kyoto foothills
    val farHills = Path().apply {
        moveTo(0f, horizonY)
        cubicTo(w * 0.16f, horizonY - h * 0.065f, w * 0.34f, horizonY - h * 0.055f, w * 0.56f, horizonY - h * 0.015f)
        cubicTo(w * 0.74f, horizonY - h * 0.05f, w * 0.88f, horizonY - h * 0.045f, w, horizonY - h * 0.02f)
        lineTo(w, horizonY + 2f)
        lineTo(0f, horizonY + 2f)
        close()
    }
    val nearHills = Path().apply {
        moveTo(0f, horizonY)
        cubicTo(w * 0.12f, horizonY - h * 0.035f, w * 0.28f, horizonY - h * 0.038f, w * 0.44f, horizonY)
        lineTo(w * 0.62f, horizonY)
        cubicTo(w * 0.76f, horizonY - h * 0.032f, w * 0.90f, horizonY - h * 0.04f, w, horizonY - h * 0.015f)
        lineTo(w, horizonY + 2f)
        lineTo(0f, horizonY + 2f)
        close()
    }

    // Iconic 5-tier Kyoto Goju-no-to pagoda silhouette perched on far-left hill crest
    val pagodaX = w * 0.17f
    val pagodaBaseY = horizonY - h * 0.030f
    val pagodaScale = (if (previewMode) h * 0.22f else h * 0.115f)
    val pagodaPath = Path().apply {
        val tiers = 5
        for (tier in 0 until tiers) {
            val tFrac = tier / tiers.toFloat()
            val yBot = pagodaBaseY - tFrac * pagodaScale * 0.72f
            val tierH = pagodaScale * 0.145f
            val eaveHalfW = pagodaScale * (0.28f - tier * 0.034f)
            val bodyHalfW = eaveHalfW * 0.56f
            // Body block
            moveTo(pagodaX - bodyHalfW, yBot)
            lineTo(pagodaX - bodyHalfW, yBot - tierH * 0.62f)
            lineTo(pagodaX + bodyHalfW, yBot - tierH * 0.62f)
            lineTo(pagodaX + bodyHalfW, yBot)
            close()
            // Sweeping upturned roof eaves
            val eaveY = yBot - tierH * 0.58f
            moveTo(pagodaX - eaveHalfW, eaveY - tierH * 0.12f)
            quadraticTo(pagodaX - eaveHalfW * 0.55f, eaveY + tierH * 0.12f, pagodaX, eaveY - tierH * 0.42f)
            quadraticTo(pagodaX + eaveHalfW * 0.55f, eaveY + tierH * 0.12f, pagodaX + eaveHalfW, eaveY - tierH * 0.12f)
            lineTo(pagodaX + bodyHalfW * 1.15f, eaveY + tierH * 0.06f)
            lineTo(pagodaX - bodyHalfW * 1.15f, eaveY + tierH * 0.06f)
            close()
        }
        // Slender Sorin spire
        val topY = pagodaBaseY - pagodaScale * 0.76f
        moveTo(pagodaX - 1.1f * density, topY)
        lineTo(pagodaX, topY - pagodaScale * 0.24f)
        lineTo(pagodaX + 1.1f * density, topY)
        close()
    }

    // Gnarled sculpted dark-ink cherry blossom main bough arching gracefully from upper-right
    val boughTopY = if (previewMode) h * 0.14f else h * 0.52f
    val mainBough = Path().apply {
        // Thick tapered main limb curving inward from right edge
        moveTo(w * 1.02f, boughTopY - h * 0.025f)
        cubicTo(w * 0.88f, boughTopY + h * 0.015f, w * 0.70f, boughTopY + h * 0.065f, w * 0.50f, boughTopY + h * 0.088f)
        lineTo(w * 0.50f, boughTopY + h * 0.096f)
        cubicTo(w * 0.70f, boughTopY + h * 0.084f, w * 0.88f, boughTopY + h * 0.044f, w * 1.02f, boughTopY + h * 0.022f)
        close()
        // Upper fork twig reaching up-left
        moveTo(w * 0.82f, boughTopY + h * 0.036f)
        quadraticTo(w * 0.73f, boughTopY - h * 0.010f, w * 0.62f, boughTopY + h * 0.004f)
        lineTo(w * 0.62f, boughTopY + h * 0.010f)
        quadraticTo(w * 0.74f, boughTopY + h * 0.002f, w * 0.82f, boughTopY + h * 0.048f)
        close()
        // Drooping lower-right willow twig framing the lantern
        moveTo(w * 0.88f, boughTopY + h * 0.032f)
        quadraticTo(w * 0.81f, boughTopY + h * 0.090f, w * 0.74f, boughTopY + h * 0.105f)
        lineTo(w * 0.74f, boughTopY + h * 0.111f)
        quadraticTo(w * 0.82f, boughTopY + h * 0.098f, w * 0.89f, boughTopY + h * 0.042f)
        close()
    }

    // Subtle counter-framing twig peeking into the lower-left edge above the pond
    val leftTwig = Path().apply {
        val ly = horizonY - h * 0.012f
        moveTo(-2f, ly - h * 0.020f)
        quadraticTo(w * 0.08f, ly - h * 0.010f, w * 0.16f, ly + h * 0.004f)
        lineTo(w * 0.16f, ly + h * 0.008f)
        quadraticTo(w * 0.07f, ly - h * 0.002f, -2f, ly - h * 0.006f)
        close()
    }

    // Dense botanical 3-tone sakura blossom canopy anchored along the sculpted gnarled bough
    // (small-to-medium opaque-ish layered flower puffs read as real cherry foliage, not bokeh circles!)
    val scaleR = if (previewMode) 0.56f else 1.0f
    val backBlossoms = listOf(
        BlossomCluster(0.98f, 0.00f, 22f * scaleR, 0),
        BlossomCluster(0.92f, 0.02f, 20f * scaleR, 0),
        BlossomCluster(0.86f, 0.00f, 18f * scaleR, 0),
        BlossomCluster(0.81f, 0.04f, 19f * scaleR, 0),
        BlossomCluster(0.75f, 0.01f, 16f * scaleR, 0),
        BlossomCluster(0.69f, 0.00f, 15f * scaleR, 0),
        BlossomCluster(0.63f, 0.06f, 16f * scaleR, 0),
        BlossomCluster(0.57f, 0.08f, 14f * scaleR, 0),
        BlossomCluster(0.51f, 0.09f, 11f * scaleR, 0),
        BlossomCluster(0.93f, 0.07f, 17f * scaleR, 0),
        BlossomCluster(0.87f, 0.08f, 15f * scaleR, 0),
    )
    val frontBlossoms = listOf(
        // Mid lush sakura pink flower clusters
        BlossomCluster(0.97f, 0.01f, 15f * scaleR, 1),
        BlossomCluster(0.91f, 0.03f, 14f * scaleR, 1),
        BlossomCluster(0.85f, 0.01f, 13f * scaleR, 1),
        BlossomCluster(0.79f, 0.045f, 13f * scaleR, 1),
        BlossomCluster(0.74f, 0.00f, 12f * scaleR, 1),
        BlossomCluster(0.67f, 0.005f, 11f * scaleR, 1),
        BlossomCluster(0.62f, 0.068f, 11f * scaleR, 1),
        BlossomCluster(0.56f, 0.082f, 10f * scaleR, 1),
        BlossomCluster(0.49f, 0.090f, 8.5f * scaleR, 1),
        BlossomCluster(0.94f, 0.068f, 12f * scaleR, 1),
        BlossomCluster(0.88f, 0.088f, 10.5f * scaleR, 1),
        BlossomCluster(0.77f, 0.092f, 9f * scaleR, 1),
        // Moonlit pale-ivory pink petal tufts along upper branch edges
        BlossomCluster(0.95f, -0.006f, 8.5f * scaleR, 2),
        BlossomCluster(0.89f, 0.014f, 7.5f * scaleR, 2),
        BlossomCluster(0.83f, -0.008f, 7.0f * scaleR, 2),
        BlossomCluster(0.73f, -0.010f, 6.5f * scaleR, 2),
        BlossomCluster(0.66f, -0.004f, 6.0f * scaleR, 2),
        BlossomCluster(0.60f, 0.058f, 6.5f * scaleR, 2),
        BlossomCluster(0.54f, 0.074f, 5.5f * scaleR, 2),
        BlossomCluster(0.48f, 0.084f, 4.8f * scaleR, 2),
        BlossomCluster(0.91f, 0.058f, 6.5f * scaleR, 2),
        BlossomCluster(0.85f, 0.080f, 5.5f * scaleR, 2),
    )

    val deepRose = Color(0xFF6B284D).copy(alpha = 0.88f)
    val midSakura = Color(0xFFD9729C).copy(alpha = 0.82f)
    val tipBlush = Color(0xFFFFDCE9).copy(alpha = 0.72f)

    return StaticWorldCache.CustomDraw {
        drawRect(brush = skyBrush, size = size)
        drawRect(brush = moonHaloBrush, size = size)

        // Dreamy blush-pearl harvest moon + misty cloud ribbon (never clashes behind UI labels!)
        val moonAlpha = if (previewMode) 0.50f else (0.72f * intensity).coerceAtMost(0.78f)
        drawCircle(
            color = Color(0xFFFFE5EE).copy(alpha = moonAlpha),
            radius = moonRadius,
            center = moonCenter,
        )
        drawRoundRect(
            color = Color(0xFF28163A).copy(alpha = 0.58f),
            topLeft = Offset(moonCenter.x - moonRadius * 1.40f, moonCenter.y + moonRadius * 0.28f),
            size = Size(moonRadius * 2.55f, moonRadius * 0.26f),
            cornerRadius = CornerRadius(moonRadius * 0.13f, moonRadius * 0.13f),
        )

        // Far & near Kyoto foothills + 5-tier pagoda silhouette
        drawPath(farHills, color = Color(0xFF1E122E))
        drawPath(pagodaPath, color = Color(0xFF150C22))
        // Two warm glowing shoji windows inside lower pagoda tiers
        val winW = (2.2f * density).coerceAtLeast(2f)
        val winH = (3.0f * density).coerceAtLeast(2.5f)
        drawRect(
            color = Color(0xFFFFC875).copy(alpha = 0.85f),
            topLeft = Offset(pagodaX - winW * 0.5f, pagodaBaseY - pagodaScale * 0.11f),
            size = Size(winW, winH),
        )
        drawRect(
            color = Color(0xFFFFBA6B).copy(alpha = 0.72f),
            topLeft = Offset(pagodaX - winW * 0.45f, pagodaBaseY - pagodaScale * 0.26f),
            size = Size(winW * 0.9f, winH * 0.85f),
        )
        drawPath(nearHills, color = Color(0xFF140B20))

        // Garden reflection pond below horizon
        drawRect(
            brush = pondBrush,
            topLeft = Offset(0f, horizonY),
            size = Size(w, h - horizonY),
        )
        drawLine(
            color = Color(0xFFF296B5).copy(alpha = 0.18f),
            start = Offset(0f, horizonY),
            end = Offset(w, horizonY),
            strokeWidth = 0.9f * density,
        )

        // Back shadow foliage -> dark gnarled wood bough weaving through -> sunlit front blossom clusters!
        for (c in backBlossoms) {
            drawCircle(
                color = deepRose,
                radius = c.rDp * density,
                center = Offset(w * c.xFrac, boughTopY + h * c.yFrac),
            )
        }
        drawPath(mainBough, color = Color(0xFF14091E))
        drawPath(leftTwig, color = Color(0xFF14091E))
        for (c in frontBlossoms) {
            val col = if (c.tone == 1) midSakura else tipBlush
            val cx = w * c.xFrac
            val cy = boughTopY + h * c.yFrac
            val r = c.rDp * density
            // Multi-lobed scalloped flower puff (3 offset micro-lobes) eliminates flat round circle look!
            drawCircle(color = col, radius = r * 0.86f, center = Offset(cx - r * 0.34f, cy + r * 0.12f))
            drawCircle(color = col, radius = r * 0.82f, center = Offset(cx + r * 0.34f, cy - r * 0.08f))
            drawCircle(color = col, radius = r * 0.78f, center = Offset(cx, cy - r * 0.24f))
        }
        // Subtle blossom buds on lower-left counter-twig
        drawCircle(deepRose, radius = 8f * scaleR * density, center = Offset(w * 0.055f, horizonY - h * 0.014f))
        drawCircle(midSakura, radius = 6.5f * scaleR * density, center = Offset(w * 0.07f, horizonY - h * 0.016f))
        drawCircle(tipBlush, radius = 4.2f * scaleR * density, center = Offset(w * 0.12f, horizonY - h * 0.006f))
    }
}

internal fun DrawScope.drawSakuraDynamic(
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
    val horizonY = if (previewMode) h * 0.64f else h * 0.77f
    val boughTopY = if (previewMode) h * 0.14f else h * 0.52f
    val moonX = w * (if (previewMode) 0.56f else 0.24f)

    // 1. Shimmering broken moon-reflection column in the garden pond (handled continuously by AGSL on API 33+)
    val pondH = (h - horizonY).coerceAtLeast(1f)
    if (!hasGpuShader) {
        val moonSlices = if (previewMode) 6 else 10
        for (s in 0 until moonSlices) {
            val frac = (s + 0.5f) / moonSlices.toFloat()
            val ry = horizonY + pondH * (0.08f + frac * 0.72f)
            val sway = sin(elapsedSec * 1.9 + s * 1.25).toFloat() * (2.5f + frac * 5f) * density
            val rw = w * (0.14f * (1f - frac * 0.55f))
            val ra = ((0.30f - frac * 0.20f) * intensity).coerceIn(0.04f, 0.36f)
            drawLine(
                color = Color(0xFFFFE6F2).copy(alpha = ra),
                start = Offset(moonX - rw * 0.5f + sway, ry),
                end = Offset(moonX + rw * 0.5f + sway, ry),
                strokeWidth = (1.8f - frac * 0.8f) * density,
                cap = StrokeCap.Round,
            )
        }
    }

    // 2. Gently swaying warm red-amber Chochin paper lantern hung from cherry bough
    val anchorX = w * 0.77f
    val anchorY = boughTopY + h * 0.098f
    val cordLen = (if (previewMode) 10f else 18f) * density
    val lanternW = (if (previewMode) 9.5f else 14f) * density
    val lanternH = (if (previewMode) 13.5f else 19.5f) * density
    val swayDeg = sin(elapsedSec * 1.15).toFloat() * 4.2f
    val lanternPulse = 0.90f + 0.10f * sin(elapsedSec * 2.8).toFloat()

    if (brushes.lanternGlow != null) {
        drawRect(brush = brushes.lanternGlow, size = size, alpha = lanternPulse)
    }
    rotate(degrees = swayDeg, pivot = Offset(anchorX, anchorY)) {
        val bodyTop = anchorY + cordLen
        // Cord
        drawLine(
            color = Color(0xFF1A0D28),
            start = Offset(anchorX, anchorY),
            end = Offset(anchorX, bodyTop),
            strokeWidth = 1.0f * density,
        )
        // Glowing ribbed Chochin oval
        drawOval(
            color = Color(0xFFE86A54).copy(alpha = (0.90f * lanternPulse).coerceAtMost(0.98f)),
            topLeft = Offset(anchorX - lanternW * 0.5f, bodyTop),
            size = Size(lanternW, lanternH),
        )
        drawOval(
            color = Color(0xFFFFD88A).copy(alpha = (0.72f * lanternPulse).coerceAtMost(0.88f)),
            topLeft = Offset(anchorX - lanternW * 0.30f, bodyTop + lanternH * 0.16f),
            size = Size(lanternW * 0.60f, lanternH * 0.68f),
        )
        // Dark ink lantern caps + subtle rib rings
        drawRoundRect(
            color = Color(0xFF1A0C26),
            topLeft = Offset(anchorX - lanternW * 0.34f, bodyTop - 1.5f * density),
            size = Size(lanternW * 0.68f, 2.6f * density),
            cornerRadius = CornerRadius(1.2f * density, 1.2f * density),
        )
        drawRoundRect(
            color = Color(0xFF1A0C26),
            topLeft = Offset(anchorX - lanternW * 0.30f, bodyTop + lanternH - 1.2f * density),
            size = Size(lanternW * 0.60f, 2.4f * density),
            cornerRadius = CornerRadius(1.2f * density, 1.2f * density),
        )
        // Tiny tassel
        drawLine(
            color = Color(0xFFFFA966).copy(alpha = 0.72f),
            start = Offset(anchorX, bodyTop + lanternH + 1f * density),
            end = Offset(anchorX, bodyTop + lanternH + 5.5f * density),
            strokeWidth = 1.0f * density,
            cap = StrokeCap.Round,
        )
    }

    // Warm lantern shimmer reflected in the pond below (handled continuously by AGSL on API 33+)
    if (!hasGpuShader) {
        val lSlices = if (previewMode) 4 else 6
        for (s in 0 until lSlices) {
            val frac = (s + 0.5f) / lSlices.toFloat()
            val ry = horizonY + pondH * (0.10f + frac * 0.56f)
            val sway = sin(elapsedSec * 2.2 + s * 1.4).toFloat() * (2f + frac * 4f) * density
            val rw = lanternW * (1.2f - frac * 0.45f)
            drawLine(
                color = Color(0xFFFFB86B).copy(alpha = ((0.26f - frac * 0.16f) * intensity * lanternPulse).coerceIn(0.03f, 0.32f)),
                start = Offset(anchorX - rw * 0.5f + sway, ry),
                end = Offset(anchorX + rw * 0.5f + sway, ry),
                strokeWidth = (1.5f - frac * 0.6f) * density,
                cap = StrokeCap.Round,
            )
        }
    }

    // 3. Coherent wind-gust fluttering petals spawning from the cherry bough + pond splash ripples
    val activePetals = if (isVivid || previewMode) SAKURA_PETAL_SEEDS.size else 18
    val petalPath = scratch.path
    val omega1 = 2.0 * PI / 7.5
    val omega2 = 2.0 * PI / 13.1
    val wrapPad = 18f * density
    val spanX = w + wrapPad * 2f

    for (i in 0 until activePetals) {
        val seed = SAKURA_PETAL_SEEDS[i]
        val startY = if (previewMode) h * (0.12f + (seed.spawnYFrac - 0.44f) * 1.2f) else h * seed.spawnYFrac
        val landY = horizonY + pondH * (0.14f + hash01(i + 71, 5) * 0.68f)
        val fallDist = (landY - startY).coerceAtLeast(h * 0.18f)
        val vyPx = seed.vyFracPerSec * (if (previewMode) h * 1.7f else h)
        val fallSec = fallDist / vyPx
        val rippleSec = if (seed.ripplesPond) 0.95f else 0.15f
        val cycleSec = (fallSec + rippleSec).toDouble()

        val t = elapsedSec + seed.phaseOffset
        val cycle = floor(t / cycleSec).toInt()
        val u = (t - cycle * cycleSec).toFloat()

        // Anchor horizontal position at the exact water landing spot once the petal enters its pond ripple phase!
        val uPos = u.coerceAtMost(fallSec)
        val tPos = t - (u - uPos)
        val tLoc = tPos - seed.spawnYFrac * 1.1
        val gustX = (
            -16.0 * uPos +
                (18.0 / omega1) * (cos(omega1 * tLoc) - cos(omega1 * (tLoc - uPos))) +
                (11.0 / omega2) * (cos(omega2 * tLoc + 1.2) - cos(omega2 * (tLoc - uPos) + 1.2))
            ).toFloat() * density * seed.depth

        val rawX = w * seed.spawnXFrac + gustX + sin(seed.flutterFreq * tPos + seed.phaseOffset).toFloat() * seed.swayAmpDp * density
        val x = ((rawX + wrapPad) % spanX + spanX) % spanX - wrapPad

        if (u < fallSec) {
            val bobY = cos(2.0 * seed.flutterFreq * t + 2.0 * seed.phaseOffset).toFloat() * 3.5f * density
            val y = startY + vyPx * u + bobY
            val progress = (u / fallSec).coerceIn(0f, 1f)
            val edgeFade = when {
                progress < 0.08f -> progress / 0.08f
                progress > 0.88f -> (1f - progress) / 0.12f
                else -> 1f
            }.coerceIn(0f, 1f)
            val flutter = 0.30f + 0.70f * abs(cos(seed.flutterFreq * 0.85 * t + seed.phaseOffset).toFloat())
            val alpha = ((0.30f + seed.depth * 0.18f) * (0.82f + 0.18f * flutter) * edgeFade * intensity).coerceAtMost(0.76f)
            if (alpha < 0.02f) continue

            val len = seed.sizeDp * density * (if (previewMode) 0.65f else 1f)
            val halfW = len * 0.46f * flutter
            val angle = ((u * 82f + seed.phaseOffset * 57f) % 360f)
            val petalColor = (if (seed.primaryTint) palette.accent else Color(0xFFFFDCEB)).copy(alpha = alpha)

            petalPath.rewind()
            petalPath.moveTo(x, y + len * 0.48f)
            petalPath.cubicTo(x - halfW * 1.22f, y + len * 0.10f, x - halfW * 1.12f, y - len * 0.45f, x - halfW * 0.28f, y - len * 0.50f)
            petalPath.lineTo(x, y - len * 0.25f)
            petalPath.lineTo(x + halfW * 0.28f, y - len * 0.50f)
            petalPath.cubicTo(x + halfW * 1.12f, y - len * 0.45f, x + halfW * 1.22f, y + len * 0.10f, x, y + len * 0.48f)
            petalPath.close()

            rotate(degrees = angle, pivot = Offset(x, y)) {
                drawPath(petalPath, color = petalColor)
            }
        } else if (seed.ripplesPond && !previewMode) {
            // Tiny pink-silver ripple right where the petal landed on the pond
            val r = ((u - fallSec) / rippleSec).coerceIn(0f, 1f)
            val ease = 1f - (1f - r) * (1f - r)
            val rx = (3f + 16f * ease) * density
            val ry = rx * 0.26f
            val ra = ((1f - r) * (1f - r) * 0.34f * intensity).coerceIn(0f, 0.42f)
            drawOval(
                color = Color(0xFFFBD1E3).copy(alpha = ra),
                topLeft = Offset(x - rx, landY - ry),
                size = Size(rx * 2f, ry * 2f),
                style = scratch.rippleInnerStroke,
            )
        }
    }
}

// ============================================================================
// WORLD 2: TOKYO RAIN (Shinjuku Skyline · Volumetric Streetlamp · Real Rain)
// ============================================================================

private data class NeonSignSpec(
    val xFrac: Float,
    val topFromHorizonFrac: Float,
    val heightFrac: Float,
    val widthDp: Float,
    val color: Color,
)

private val TOKYO_NEON_SIGNS = listOf(
    NeonSignSpec(0.065f, 0.17f, 0.082f, 8.5f, Color(0xFFFF5D8F)),
    NeonSignSpec(0.245f, 0.14f, 0.065f, 7.5f, Color(0xFF4CC9F0)),
    NeonSignSpec(0.735f, 0.15f, 0.072f, 8.0f, Color(0xFFFFB86B)),
    NeonSignSpec(0.855f, 0.19f, 0.086f, 9.0f, Color(0xFF4CC9F0)),
    NeonSignSpec(0.935f, 0.12f, 0.062f, 7.0f, Color(0xFFFF5D8F)),
)

internal fun buildTokyoRainStaticCache(
    palette: RepsPalette,
    size: Size,
    density: Float,
    previewMode: Boolean,
    intensity: Float,
): StaticWorldCache {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val horizonY = if (previewMode) h * 0.64f else h * 0.75f
    val skyScale = if (previewMode) 1.55f else 1.0f

    val skyBrush = Brush.verticalGradient(
        0.0f to Color(0xFF050812),
        0.48f to Color(0xFF0B1226),
        0.72f to Color(0xFF182447),
        1.0f to Color(0xFF070A14),
    )
    val wetAsphaltBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0C1326),
            Color(0xFF080D1B),
            Color(0xFF050810),
        ),
        startY = horizonY,
        endY = h,
    )
    val leftNeonHaze = Brush.radialGradient(
        colors = listOf(Color(0xFFFF5D8F).copy(alpha = 0.10f * intensity), Color.Transparent),
        center = Offset(w * 0.14f, horizonY - h * 0.06f),
        radius = w * 0.42f,
    )
    val rightNeonHaze = Brush.radialGradient(
        colors = listOf(Color(0xFF4CC9F0).copy(alpha = 0.11f * intensity), Color.Transparent),
        center = Offset(w * 0.86f, horizonY - h * 0.07f),
        radius = w * 0.44f,
    )

    data class Building(val xFrac: Float, val wFrac: Float, val hFrac: Float, val near: Boolean)
    // Open misty canyon in center (0.35..0.64) flanked by layered Shinjuku skyscrapers
    val buildings = listOf(
        // Far hazy towers
        Building(0.00f, 0.15f, 0.21f, false),
        Building(0.14f, 0.14f, 0.25f, false),
        Building(0.27f, 0.12f, 0.16f, false),
        Building(0.41f, 0.09f, 0.11f, false),
        Building(0.51f, 0.10f, 0.13f, false),
        Building(0.62f, 0.13f, 0.19f, false),
        Building(0.74f, 0.13f, 0.26f, false),
        Building(0.86f, 0.15f, 0.22f, false),
        // Crisp foreground canyon blocks framing left & right
        Building(0.00f, 0.11f, 0.18f, true),
        Building(0.11f, 0.10f, 0.14f, true),
        Building(0.21f, 0.12f, 0.16f, true),
        Building(0.68f, 0.12f, 0.17f, true),
        Building(0.80f, 0.11f, 0.21f, true),
        Building(0.91f, 0.10f, 0.15f, true),
    )

    // Arched Japanese streetlamp on left curb (sits cleanly visible below cards in open canyon!)
    val lampBaseX = w * 0.12f
    val lampTopY = horizonY - h * 0.142f * skyScale
    val lampHeadX = w * 0.18f
    val lampPath = Path().apply {
        moveTo(lampBaseX, horizonY + 2f)
        lineTo(lampBaseX, lampTopY + 12f * density)
        quadraticTo(lampBaseX, lampTopY, lampHeadX, lampTopY + 3f * density)
    }
    // Sagging overhead Tokyo utility powerlines across upper canyon
    val wire1 = Path().apply {
        val wy = horizonY - h * 0.19f * skyScale
        moveTo(0f, wy)
        quadraticTo(w * 0.50f, wy + h * 0.042f * skyScale, w, wy - h * 0.01f)
    }
    val wire2 = Path().apply {
        val wy = horizonY - h * 0.165f * skyScale
        moveTo(0f, wy)
        quadraticTo(w * 0.48f, wy + h * 0.036f * skyScale, w, wy + h * 0.01f)
    }

    return StaticWorldCache.CustomDraw {
        drawRect(brush = skyBrush, size = size)
        drawRect(brush = leftNeonHaze, size = size)
        drawRect(brush = rightNeonHaze, size = size)

        // Far skyline + subtle cool windows
        for ((bIdx, b) in buildings.withIndex()) {
            val bx = w * b.xFrac
            val bw = w * b.wFrac
            val bh = (h * b.hFrac * skyScale).coerceAtMost(horizonY * 0.72f)
            val by = horizonY - bh
            val fillColor = if (b.near) Color(0xFF090E1D) else Color(0xFF101933)
            drawRect(color = fillColor, topLeft = Offset(bx, by), size = Size(bw + 1f, bh + 1f))

            // Subtle rooftop edge highlight & AC silhouette on near towers
            if (b.near) {
                drawLine(
                    color = Color(0xFF283B68).copy(alpha = 0.45f),
                    start = Offset(bx, by),
                    end = Offset(bx + bw, by),
                    strokeWidth = 0.8f * density,
                )
                drawRect(
                    color = fillColor,
                    topLeft = Offset(bx + bw * 0.24f, by - 4f * density),
                    size = Size(bw * 0.28f, 4f * density),
                )
            }

            // Sparse lit apartment windows (deterministic ~22% lit)
            val cols = ((bw / (6.5f * density)).toInt()).coerceIn(2, 5)
            val rows = ((bh / (8.5f * density)).toInt()).coerceIn(3, 12)
            val cellW = bw / (cols + 1)
            val cellH = bh / (rows + 1)
            for (r in 1..rows) {
                for (c in 1..cols) {
                    val hVal = hash01(bIdx * 97 + r * 13 + c, 19)
                    if (hVal > 0.23f) continue
                    val winColor = when {
                        hVal < 0.08f -> Color(0xFFFFCA7A).copy(alpha = if (b.near) 0.56f else 0.26f)
                        hVal < 0.16f -> Color(0xFF7DCFFF).copy(alpha = if (b.near) 0.44f else 0.22f)
                        else -> Color(0xFFE0ECFF).copy(alpha = if (b.near) 0.34f else 0.18f)
                    }
                    drawRect(
                        color = winColor,
                        topLeft = Offset(bx + c * cellW - 1.4f * density, by + r * cellH),
                        size = Size(2.8f * density, 3.6f * density),
                    )
                }
            }
        }

        // Glowing vertical Tokyo neon signboards (geometric bar-glyph rhythm)
        for (sign in TOKYO_NEON_SIGNS) {
            val sx = w * sign.xFrac
            val sh = (h * sign.heightFrac * skyScale).coerceAtMost(horizonY * 0.45f)
            val sy = horizonY - h * sign.topFromHorizonFrac * skyScale
            val sw = sign.widthDp * density * (if (previewMode) 0.72f else 1f)
            // Soft outer neon halo
            drawRoundRect(
                color = sign.color.copy(alpha = 0.20f * intensity),
                topLeft = Offset(sx - 3f * density, sy - 3f * density),
                size = Size(sw + 6f * density, sh + 6f * density),
                cornerRadius = CornerRadius(3f * density, 3f * density),
            )
            // Sign box + glowing border
            drawRoundRect(
                color = Color(0xFF0A0F20),
                topLeft = Offset(sx, sy),
                size = Size(sw, sh),
                cornerRadius = CornerRadius(1.8f * density, 1.8f * density),
            )
            drawRoundRect(
                color = sign.color.copy(alpha = 0.85f),
                topLeft = Offset(sx, sy),
                size = Size(sw, sh),
                cornerRadius = CornerRadius(1.8f * density, 1.8f * density),
                style = Stroke(width = 1.0f * density),
            )
            // Crisp vertical kanji-inspired bar glyphs inside the sign
            val bars = 4
            for (g in 0 until bars) {
                val gy = sy + sh * (0.16f + g * 0.20f)
                drawLine(
                    color = sign.color.copy(alpha = 0.90f),
                    start = Offset(sx + sw * 0.25f, gy),
                    end = Offset(sx + sw * 0.75f, gy),
                    strokeWidth = 1.2f * density,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Sagging Tokyo overhead utility wires
        drawPath(wire1, color = Color(0xFF080C18).copy(alpha = 0.75f), style = Stroke(width = 0.9f * density))
        drawPath(wire2, color = Color(0xFF080C18).copy(alpha = 0.55f), style = Stroke(width = 0.7f * density))

        // Glossy wet asphalt street below horizon + receding crosswalk stripes
        drawRect(
            brush = wetAsphaltBrush,
            topLeft = Offset(0f, horizonY),
            size = Size(w, h - horizonY),
        )
        drawLine(
            color = Color(0xFF3E5A94).copy(alpha = 0.30f),
            start = Offset(0f, horizonY),
            end = Offset(w, horizonY),
            strokeWidth = 1.0f * density,
        )
        if (!previewMode) {
            val streetH = (h - horizonY).coerceAtLeast(1f)
            // Subtle receding lane markings converging toward center horizon
            for (stripe in -2..2) {
                val topX = w * 0.50f + stripe * w * 0.042f
                val botX = w * 0.50f + stripe * w * 0.135f
                drawLine(
                    color = Color(0xFF5D76A8).copy(alpha = 0.10f),
                    start = Offset(topX, horizonY + streetH * 0.06f),
                    end = Offset(botX, horizonY + streetH * 0.42f),
                    strokeWidth = 2.6f * density,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Arched Japanese streetlamp silhouette + warm bulb head
        drawPath(lampPath, color = Color(0xFF060912), style = Stroke(width = 2.2f * density, cap = StrokeCap.Round))
        drawCircle(
            color = Color(0xFFFFE5B4).copy(alpha = 0.92f),
            radius = (if (previewMode) 2.4f else 3.2f) * density,
            center = Offset(lampHeadX, lampTopY + 3.5f * density),
        )
    }
}

internal fun DrawScope.drawTokyoRainDynamic(
    palette: RepsPalette,
    elapsedSec: Double,
    intensity: Float,
    isVivid: Boolean,
    previewMode: Boolean,
    scratch: DynamicSceneScratch,
    brushes: DynamicWorldBrushes,
) {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val horizonY = if (previewMode) h * 0.64f else h * 0.75f
    val skyScale = if (previewMode) 1.55f else 1.0f
    val streetH = (h - horizonY).coerceAtLeast(1f)
    val lampHeadX = w * 0.18f
    val lampHeadY = horizonY - h * 0.142f * skyScale + 3.5f * density

    // 1. Slow-blinking rooftop red aviation warning beacons
    val beaconPulse = (0.35f + 0.65f * (0.5f + 0.5f * sin(elapsedSec * 2.2).toFloat()))
    drawCircle(
        color = Color(0xFFFF4D6D).copy(alpha = 0.85f * beaconPulse),
        radius = (if (previewMode) 1.6f else 2.2f) * density,
        center = Offset(w * 0.21f, horizonY - h * 0.25f * skyScale),
    )
    drawCircle(
        color = Color(0xFFFF4D6D).copy(alpha = 0.80f * (1f - beaconPulse * 0.6f)),
        radius = (if (previewMode) 1.6f else 2.2f) * density,
        center = Offset(w * 0.80f, horizonY - h * 0.26f * skyScale),
    )

    // 2. Soft angled volumetric amber streetlamp cone (brightens raindrops passing through it!)
    val conePath = scratch.path
    val coneBottomY = horizonY + streetH * 0.24f
    val coneHalfSpread = w * (if (previewMode) 0.12f else 0.15f)
    conePath.rewind()
    conePath.moveTo(lampHeadX - 2f * density, lampHeadY)
    conePath.lineTo(lampHeadX + 2f * density, lampHeadY)
    conePath.lineTo(lampHeadX + coneHalfSpread * 1.15f, coneBottomY)
    conePath.lineTo(lampHeadX - coneHalfSpread * 0.85f, coneBottomY)
    conePath.close()
    if (brushes.lampCone != null) {
        drawPath(conePath, brush = brushes.lampCone)
    }

    // 3. Shimmering broken vertical neon reflections in wet asphalt under every signboard + streetlamp
    val reflSlices = if (previewMode) 6 else 11
    for (idx in TOKYO_NEON_SIGNS.indices) {
        val sign = TOKYO_NEON_SIGNS[idx]
        val cx = w * sign.xFrac + sign.widthDp * density * 0.5f
        for (s in 0 until reflSlices) {
            val frac = (s + 0.5f) / reflSlices.toFloat()
            val ry = horizonY + streetH * (0.05f + frac * 0.82f)
            val wobble = sin(elapsedSec * 3.4 + s * 1.3 + idx * 1.7).toFloat() * (2.2f + frac * 6.5f) * density
            val rw = (sign.widthDp * 1.45f + frac * 11f) * density * (if (previewMode) 0.65f else 1f)
            val ra = ((0.30f - frac * 0.21f) * intensity).coerceIn(0.03f, 0.36f)
            drawLine(
                color = sign.color.copy(alpha = ra),
                start = Offset(cx - rw * 0.5f + wobble, ry),
                end = Offset(cx + rw * 0.5f + wobble, ry),
                strokeWidth = (2.1f - frac * 0.8f) * density,
                cap = StrokeCap.Round,
            )
        }
    }
    // Warm amber reflection ribbon under the streetlamp
    for (s in 0 until reflSlices) {
        val frac = (s + 0.5f) / reflSlices.toFloat()
        val ry = horizonY + streetH * (0.05f + frac * 0.72f)
        val wobble = sin(elapsedSec * 3.0 + s * 1.1).toFloat() * (2f + frac * 5f) * density
        val rw = (12f + frac * 10f) * density * (if (previewMode) 0.65f else 1f)
        drawLine(
            color = Color(0xFFFFCA7A).copy(alpha = ((0.26f - frac * 0.18f) * intensity).coerceIn(0.02f, 0.30f)),
            start = Offset(lampHeadX - rw * 0.5f + wobble, ry),
            end = Offset(lampHeadX + rw * 0.5f + wobble, ry),
            strokeWidth = (2.0f - frac * 0.8f) * density,
            cap = StrokeCap.Round,
        )
    }

    // 4. Mathematically velocity-aligned 3-tier rain + exact impact-coupled puddle ripples (zero per-frame allocs!)
    val topStartY = if (previewMode) 0f else h * 0.42f
    val dropCount = if (isVivid || previewMode) RainPhysics.SEEDS.size else 36
    val eval = scratch.dropEval

    for (i in 0 until dropCount) {
        val seed = RainPhysics.SEEDS[i]
        RainPhysics.evaluateDropInto(
            out = eval,
            seed = seed,
            elapsedSec = elapsedSec,
            width = w,
            height = h,
            topStartY = topStartY,
            waterLineY = horizonY,
            previewMode = previewMode,
        )

        if (eval.isFalling) {
            val midX = (eval.headX + eval.tailX) * 0.5f
            val midY = (eval.headY + eval.tailY) * 0.5f
            // Brighten drops passing directly inside the amber streetlamp cone!
            val inLampCone = midY in lampHeadY..coneBottomY &&
                abs(midX - lampHeadX) < coneHalfSpread * ((midY - lampHeadY) / (coneBottomY - lampHeadY).coerceAtLeast(1f)).coerceIn(0.15f, 1.0f)

            val baseAlpha = when (seed.tier) {
                0 -> 0.14f
                1 -> 0.25f
                else -> 0.38f
            }
            val atten = quietReadingZoneAtten(midX, midY, previewMode)
            val alpha = (baseAlpha * (if (inLampCone) 2.25f else 1f) * intensity * atten).coerceAtMost(0.82f)
            val strokeW = (0.55f + seed.tier * 0.36f) * density * (if (previewMode) 0.82f else 1f)
            val dropColor = when {
                inLampCone -> Color(0xFFFFE4B5)
                seed.primaryTint -> Color(0xFFC8E4FF)
                else -> palette.ambientPrimary
            }

            // Full subtle streak + brighter leading 35% head tip (zero per-frame Brush alloc)
            drawLine(
                color = dropColor.copy(alpha = alpha * 0.45f),
                start = Offset(eval.tailX, eval.tailY),
                end = Offset(eval.headX, eval.headY),
                strokeWidth = strokeW,
                cap = StrokeCap.Round,
            )
            val tipStartX = eval.tailX + (eval.headX - eval.tailX) * 0.62f
            val tipStartY = eval.tailY + (eval.headY - eval.tailY) * 0.62f
            drawLine(
                color = dropColor.copy(alpha = alpha),
                start = Offset(tipStartX, tipStartY),
                end = Offset(eval.headX, eval.headY),
                strokeWidth = strokeW * 1.08f,
                cap = StrokeCap.Round,
            )
        }

        if (eval.isSplashing) {
            val r = eval.splashProgress
            val ease = 1f - (1f - r) * (1f - r)
            val p = eval.groundPerspective
            val rx = (3.5f + 22f * ease) * (0.48f + 0.52f * p) * density * (if (previewMode) 0.55f else 1f)
            val ry = rx * (0.20f + 0.12f * p)
            val fade = (1f - r).pow(1.6f)
            val splashTint = when {
                eval.hitX < w * 0.22f -> Color(0xFFFFB86B)
                eval.hitX > w * 0.72f -> palette.ambientPrimary
                else -> Color(0xFFC8E0FF)
            }
            val ra = (fade * (0.34f + 0.24f * p) * intensity).coerceIn(0f, 0.60f)

            drawOval(
                color = splashTint.copy(alpha = ra),
                topLeft = Offset(eval.hitX - rx, eval.hitY - ry),
                size = Size(rx * 2f, ry * 2f),
                style = scratch.rippleOuterStroke,
            )
            if (r > 0.22f) {
                val r2 = (r - 0.22f) / 0.78f
                val rx2 = rx * (0.58f + 0.20f * r2)
                val ry2 = ry * (0.58f + 0.20f * r2)
                drawOval(
                    color = splashTint.copy(alpha = ra * 0.55f),
                    topLeft = Offset(eval.hitX - rx2, eval.hitY - ry2),
                    size = Size(rx2 * 2f, ry2 * 2f),
                    style = scratch.rippleInnerStroke,
                )
            }
            // Ballistic micro-crown ticks on near foreground hits
            if (seed.tier == 2 && r < 0.24f && !previewMode) {
                val s = r / 0.24f
                val archY = (1f - (2f * s - 1f) * (2f * s - 1f)) * 5.5f * density
                val spreadX = (2.2f + s * 4.5f) * density
                drawCircle(splashTint.copy(alpha = ra * 1.15f), radius = 1.05f * density, center = Offset(eval.hitX - spreadX, eval.hitY - archY))
                drawCircle(splashTint.copy(alpha = ra * 1.15f), radius = 1.05f * density, center = Offset(eval.hitX + spreadX, eval.hitY - archY * 0.85f))
            }
        }
    }
}

// ============================================================================
// WORLD 3: SYNTHWAVE (Neon Mesas · Swaying Palms · Center Highway · 1/z Grid)
// ============================================================================

internal fun buildSynthwaveStaticCache(
    palette: RepsPalette,
    size: Size,
    density: Float,
    previewMode: Boolean,
    intensity: Float,
): StaticWorldCache {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val horizonY = if (previewMode) h * 0.58f else h * 0.74f
    val sunRadius = if (previewMode) h * 0.24f else w * 0.255f
    val sunCenterX = w * 0.50f
    val sunCenterY = horizonY + sunRadius * 0.04f

    val skyBrush = Brush.verticalGradient(
        0.0f to Color(0xFF070412),
        0.46f to Color(0xFF190C34),
        0.64f to Color(0xFF4B1854),
        0.74f to Color(0xFF9C2E6B),
        0.76f to Color(0xFF150A28),
        1.0f to Color(0xFF080514),
    )
    val sunHaloBrush = Brush.radialGradient(
        colors = listOf(
            Color(0xFFFFCA68).copy(alpha = (0.34f * intensity).coerceAtMost(0.46f)),
            Color(0xFFFF5C94).copy(alpha = (0.18f * intensity).coerceAtMost(0.28f)),
            Color.Transparent,
        ),
        center = Offset(sunCenterX, horizonY - sunRadius * 0.16f),
        radius = sunRadius * 2.4f,
    )
    val sunBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFE58A),
            Color(0xFFFF9C5E),
            Color(0xFFFF4D8D),
        ),
        startY = horizonY - sunRadius,
        endY = horizonY,
    )

    // Jagged low-poly flanking desert mountains (keeps center valley clear around the sun!)
    val mountainH = if (previewMode) h * 0.22f else h * 0.11f
    val leftMesa = Path().apply {
        moveTo(0f, horizonY)
        lineTo(0f, horizonY - mountainH * 0.68f)
        lineTo(w * 0.11f, horizonY - mountainH * 0.96f)
        lineTo(w * 0.21f, horizonY - mountainH * 0.42f)
        lineTo(w * 0.30f, horizonY - mountainH * 0.72f)
        lineTo(w * 0.41f, horizonY)
        close()
    }
    val rightMesa = Path().apply {
        moveTo(w * 0.59f, horizonY)
        lineTo(w * 0.69f, horizonY - mountainH * 0.66f)
        lineTo(w * 0.78f, horizonY - mountainH * 0.36f)
        lineTo(w * 0.89f, horizonY - mountainH * 1.02f)
        lineTo(w, horizonY - mountainH * 0.58f)
        lineTo(w, horizonY)
        close()
    }

    // Center obsidian highway polygon receding cleanly to vanishing point
    val highwayPath = Path().apply {
        moveTo(sunCenterX - w * 0.036f, horizonY)
        lineTo(sunCenterX + w * 0.036f, horizonY)
        lineTo(sunCenterX + w * 0.21f, h)
        lineTo(sunCenterX - w * 0.21f, h)
        close()
    }
    val highwaySurface = Brush.verticalGradient(
        colors = listOf(Color(0xFF1D0D36), Color(0xFF0A0618)),
        startY = horizonY,
        endY = h,
    )

    // Sunlit reflection sheen running down the middle of the asphalt highway
    val sunRoadSheen = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFF7A9E).copy(alpha = 0.22f * intensity),
            Color(0xFFFFCA68).copy(alpha = 0.08f * intensity),
            Color.Transparent,
        ),
        startY = horizonY,
        endY = horizonY + (h - horizonY) * 0.58f,
    )

    return StaticWorldCache.CustomDraw {
        drawRect(brush = skyBrush, size = size)
        clipRect(left = 0f, top = 0f, right = w, bottom = horizonY) {
            drawRect(brush = sunHaloBrush, size = size)
            // Luminous chord-clipped 5-slice Outrun sun
            drawCircle(brush = sunBrush, radius = sunRadius, center = Offset(sunCenterX, sunCenterY))
            for (slice in 1..5) {
                val frac = slice / 6f
                val sliceY = horizonY - sunRadius * (0.09f + (1f - frac) * 0.44f)
                val sliceH = (0.9f + frac * 2.5f) * density * (if (previewMode) 0.72f else 1f)
                val dy = (sliceY + sliceH * 0.5f) - sunCenterY
                val halfChord = sqrt((sunRadius * sunRadius - dy * dy).coerceAtLeast(0f))
                if (halfChord > 1f) {
                    drawRect(
                        color = Color(0xFF180A2D).copy(alpha = 0.90f),
                        topLeft = Offset(sunCenterX - halfChord - 0.5f, sliceY),
                        size = Size(halfChord * 2f + 1f, sliceH),
                    )
                }
            }
        }

        // Flanking neon-rimmed low-poly mountain mesas
        drawPath(leftMesa, color = Color(0xFF0E0720))
        drawPath(rightMesa, color = Color(0xFF0E0720))
        val ridgeStroke = Stroke(width = 1.15f * density, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Neon magenta-cyan rim highlights on ridge crests
        drawLine(Color(0xFF4EE1F5).copy(alpha = 0.52f), Offset(0f, horizonY - mountainH * 0.68f), Offset(w * 0.11f, horizonY - mountainH * 0.96f), strokeWidth = 1.15f * density)
        drawLine(Color(0xFFFF669D).copy(alpha = 0.68f), Offset(w * 0.11f, horizonY - mountainH * 0.96f), Offset(w * 0.21f, horizonY - mountainH * 0.42f), strokeWidth = 1.15f * density)
        drawLine(Color(0xFFFF9C5E).copy(alpha = 0.62f), Offset(w * 0.30f, horizonY - mountainH * 0.72f), Offset(w * 0.41f, horizonY), strokeWidth = 1.15f * density)
        drawLine(Color(0xFFFF9C5E).copy(alpha = 0.62f), Offset(w * 0.59f, horizonY), Offset(w * 0.69f, horizonY - mountainH * 0.66f), strokeWidth = 1.15f * density)
        drawLine(Color(0xFFFF669D).copy(alpha = 0.68f), Offset(w * 0.78f, horizonY - mountainH * 0.36f), Offset(w * 0.89f, horizonY - mountainH * 1.02f), strokeWidth = 1.15f * density)
        drawLine(Color(0xFF4EE1F5).copy(alpha = 0.52f), Offset(w * 0.89f, horizonY - mountainH * 1.02f), Offset(w, horizonY - mountainH * 0.58f), strokeWidth = 1.15f * density)
        // Subtle interior facet ridge lines
        drawLine(Color(0xFF7C5CFF).copy(alpha = 0.32f), Offset(w * 0.11f, horizonY - mountainH * 0.96f), Offset(w * 0.15f, horizonY), strokeWidth = 0.8f * density)
        drawLine(Color(0xFF7C5CFF).copy(alpha = 0.32f), Offset(w * 0.89f, horizonY - mountainH * 1.02f), Offset(w * 0.83f, horizonY), strokeWidth = 0.8f * density)
        drawPath(leftMesa, color = Color(0xFF3A1D66).copy(alpha = 0.25f), style = ridgeStroke)

        // Ground plane + glossy center asphalt highway
        drawPath(highwayPath, brush = highwaySurface)
        drawPath(highwayPath, brush = sunRoadSheen)

        // Neon horizon bloom seam
        drawLine(palette.ambientPrimary.copy(alpha = 0.28f * intensity), Offset(0f, horizonY), Offset(w, horizonY), strokeWidth = 5.5f * density)
        drawLine(palette.ambientPrimary.copy(alpha = 0.72f * intensity), Offset(0f, horizonY), Offset(w, horizonY), strokeWidth = 1.35f * density)
    }
}

internal fun DrawScope.drawSynthwaveDynamic(
    palette: RepsPalette,
    elapsedSec: Double,
    intensity: Float,
    isVivid: Boolean,
    previewMode: Boolean,
    scratch: DynamicSceneScratch,
    brushes: DynamicWorldBrushes,
) {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val horizonY = if (previewMode) h * 0.58f else h * 0.74f
    val gridH = (h - horizonY).coerceAtLeast(1f)
    val cx = w * 0.50f

    // 1. Twinkling twilight zenith stars + gently drifting coral cirrus wisps
    if (!previewMode) {
        for (i in 0 until 12) {
            val sx = w * (0.06f + hash01(i + 5, 1) * 0.88f)
            val sy = h * (0.48f + hash01(i + 19, 2) * 0.17f)
            val twinkle = 0.50f + 0.50f * sin(elapsedSec * (1.8 + (i % 3) * 0.7) + i * 1.4).toFloat()
            val starTint = if (i % 2 == 0) Color(0xFF4EE1F5) else Color(0xFFFFF0D8)
            drawCircle(starTint.copy(alpha = (0.62f * twinkle * intensity).coerceAtMost(0.86f)), radius = (0.9f + (i % 2) * 0.45f) * density, center = Offset(sx, sy))
        }
    }

    // 2. True 1/z pinhole-perspective Outrun side grid
    val zNear = 1.0f
    val zFar = 14.0f
    val scrollSpeed = if (isVivid) 2.1 else 1.35
    val zShift = ((elapsedSec * scrollSpeed) % 1.0).toFloat()
    val lineColor = Color(0xFF9C5BFF)
    val baseAlpha = (0.42f * intensity).coerceAtMost(0.60f)

    // Converging side wireframe rails (skipping center highway corridor |j| <= 1)
    val yFar = horizonY + gridH * (zNear / zFar)
    val railStep = w * 0.145f
    for (j in -7..7) {
        if (j == 0) continue
        val xNear = cx + j * railStep
        val xFar = cx + j * railStep * (zNear / zFar)
        drawLine(
            color = lineColor.copy(alpha = baseAlpha * 0.72f),
            start = Offset(xFar, yFar),
            end = Offset(xNear, h),
            strokeWidth = 0.9f * density,
        )
    }

    // Horizontal perspective grid lines accelerating smoothly toward the viewer
    val hCount = if (previewMode) 8 else 14
    for (k in 0 until hCount) {
        val z = (zNear + k - zShift).coerceAtLeast(0.18f)
        val invZ = zNear / z
        val y = horizonY + gridH * invZ
        if (y > h + 2f * density) continue
        val depth = invZ.coerceIn(0f, 1f)
        val a = baseAlpha * depth.pow(0.75f)
        // Break horizontal grid lines across the asphalt highway so the road stays crisp!
        val roadHalfW = w * (0.036f + (0.21f - 0.036f) * depth)
        val sw = (0.65f + 1.15f * depth) * density
        drawLine(lineColor.copy(alpha = a), Offset(0f, y), Offset((cx - roadHalfW).coerceAtLeast(0f), y), strokeWidth = sw)
        drawLine(lineColor.copy(alpha = a), Offset((cx + roadHalfW).coerceAtMost(w), y), Offset(w, y), strokeWidth = sw)
    }

    // 3. Glowing cyan highway edge rails + rushing solar-gold dashed center divider!
    drawLine(Color(0xFF4EE1F5).copy(alpha = 0.72f * intensity), Offset(cx - w * 0.036f, horizonY), Offset(cx - w * 0.21f, h), strokeWidth = 1.6f * density)
    drawLine(Color(0xFF4EE1F5).copy(alpha = 0.72f * intensity), Offset(cx + w * 0.036f, horizonY), Offset(cx + w * 0.21f, h), strokeWidth = 1.6f * density)

    val dashShift = ((elapsedSec * scrollSpeed * 1.6) % 1.0).toFloat()
    for (d in 0 until 7) {
        val z1 = (zNear + d * 1.4f - dashShift * 1.4f).coerceAtLeast(0.20f)
        val z2 = z1 + 0.52f
        val y1 = horizonY + gridH * (zNear / z1)
        val y2 = horizonY + gridH * (zNear / z2)
        if (y2 > h + 4f) continue
        val depth = (zNear / z1).coerceIn(0f, 1f)
        drawLine(
            color = Color(0xFFFFD166).copy(alpha = (0.86f * depth.pow(0.65f) * intensity).coerceAtMost(0.95f)),
            start = Offset(cx, y2.coerceAtLeast(horizonY)),
            end = Offset(cx, y1.coerceAtMost(h)),
            strokeWidth = (1.1f + 2.2f * depth) * density,
            cap = StrokeCap.Round,
        )
    }

    if (brushes.horizonFog != null) {
        drawRect(brush = brushes.horizonFog, topLeft = Offset(0f, horizonY), size = Size(w, h * 0.05f))
    }

    // 4. Twin swaying California palm silhouettes flanking extreme left & right corners
    drawSwayingPalmSilhouette(
        baseX = w * 0.06f,
        baseY = horizonY + gridH * 0.08f,
        trunkHeight = (if (previewMode) h * 0.34f else h * 0.165f),
        leanDir = 1f,
        swayRad = sin(elapsedSec * 1.3).toFloat() * 0.045f,
        path = scratch.path,
        rimStroke = scratch.thinStroke,
        rimColor = Color(0xFFFF8570).copy(alpha = 0.55f),
    )
    drawSwayingPalmSilhouette(
        baseX = w * 0.94f,
        baseY = horizonY + gridH * 0.08f,
        trunkHeight = (if (previewMode) h * 0.34f else h * 0.165f),
        leanDir = -1f,
        swayRad = sin(elapsedSec * 1.3 + 1.1).toFloat() * 0.045f,
        path = scratch.path,
        rimStroke = scratch.thinStroke,
        rimColor = Color(0xFFFF8570).copy(alpha = 0.55f),
    )
}

private val PALM_FROND_ANGLES = floatArrayOf(-2.45f, -1.85f, -1.05f, -0.45f, 0.20f)

private fun DrawScope.drawSwayingPalmSilhouette(
    baseX: Float,
    baseY: Float,
    trunkHeight: Float,
    leanDir: Float,
    swayRad: Float,
    path: Path,
    rimStroke: Stroke,
    rimColor: Color,
) {
    val crownX = baseX + leanDir * trunkHeight * 0.24f + swayRad * trunkHeight * 0.32f
    val crownY = baseY - trunkHeight
    val darkInk = Color(0xFF070312)

    // Tapered curved palm trunk
    path.rewind()
    path.moveTo(baseX - 3.0f * density, baseY)
    path.quadraticTo(baseX + leanDir * trunkHeight * 0.06f, baseY - trunkHeight * 0.52f, crownX - 1.1f * density, crownY)
    path.lineTo(crownX + 1.1f * density, crownY)
    path.quadraticTo(baseX + leanDir * trunkHeight * 0.10f + 2.5f * density, baseY - trunkHeight * 0.52f, baseX + 3.0f * density, baseY)
    path.close()
    drawPath(path, color = darkInk)

    // 1px coral sunset rim light on the sun-facing trunk edge (reuses cached thinStroke!)
    path.rewind()
    path.moveTo(baseX + leanDir * 2.5f * density, baseY)
    path.quadraticTo(baseX + leanDir * trunkHeight * 0.09f, baseY - trunkHeight * 0.52f, crownX + leanDir * 1.0f * density, crownY)
    drawPath(path, color = rimColor, style = rimStroke)

    // 5 arching palm fronds radiating from crown (zero per-frame FloatArray or withIndex allocs!)
    val frondLen = trunkHeight * 0.44f
    for (idx in PALM_FROND_ANGLES.indices) {
        val baseAng = PALM_FROND_ANGLES[idx]
        val ang = baseAng + swayRad * (1.2f + (idx % 2) * 0.4f)
        val tipX = crownX + cos(ang.toDouble()).toFloat() * frondLen
        val tipY = crownY + sin(ang.toDouble()).toFloat() * frondLen * 0.72f + frondLen * 0.22f
        val ctrlX = crownX + cos(ang.toDouble()).toFloat() * frondLen * 0.55f
        val ctrlY = crownY + sin(ang.toDouble()).toFloat() * frondLen * 0.45f - frondLen * 0.16f
        path.rewind()
        path.moveTo(crownX, crownY)
        path.quadraticTo(ctrlX, ctrlY, tipX, tipY)
        path.quadraticTo(ctrlX, ctrlY + 4.0f * density, crownX, crownY + 1.4f * density)
        path.close()
        drawPath(path, color = darkInk)
    }
}

// ============================================================================
// WORLD 4: STARFIELD (Milky Way Band · Crescent Moon · Alpine Observatory)
// ============================================================================

private data class StarSeed(
    val xFrac: Float,
    val yFrac: Float,
    val sizeDp: Float,
    val tier: Int, // 0 = dust/dim, 1 = mid, 2 = 4-point hero
    val twinkleSpeed: Float,
    val phaseOffset: Float,
    val colorKind: Int, // 0 = ice white, 1 = periwinkle cyan, 2 = warm gold
)

private val OBSERVATORY_STARS = List(104) { i ->
    val isMilkyWayDust = i >= 68
    val xFrac: Float
    val yFrac: Float
    if (isMilkyWayDust) {
        // Concentrate 36 fine stars along the sweeping diagonal Milky Way ribbon!
        val t = hash01(i + 3, 11)
        val spread = (hash01(i + 41, 13) - 0.5f) * 0.18f
        xFrac = (0.04f + t * 0.92f).coerceIn(0.03f, 0.97f)
        yFrac = (0.76f - t * 0.42f + spread).coerceIn(0.08f, 0.74f)
    } else {
        val rawX = ((i * 37 + 7) % 97) / 101f + 0.02f
        xFrac = if (i % 13 == 0) rawX.coerceIn(0.08f, 0.92f) else rawX
        yFrac = (((i * 59 + 13) % 89) / 93f) * 0.74f + 0.03f
    }
    val tier = when {
        !isMilkyWayDust && i % 13 == 0 -> 2
        !isMilkyWayDust && i % 4 == 0 -> 1
        else -> 0
    }
    StarSeed(
        xFrac = xFrac,
        yFrac = yFrac,
        sizeDp = when (tier) {
            2 -> 2.0f
            1 -> 1.25f
            else -> 0.75f
        },
        tier = tier,
        twinkleSpeed = 1.1f + (i % 4) * 0.55f,
        phaseOffset = hash01(i + 77, 17) * 6.28f,
        colorKind = when {
            i % 7 == 0 -> 2
            i % 3 == 0 -> 1
            else -> 0
        },
    )
}

// Cassiopeia-inspired subtle constellation nodes cleanly unobstructed in open alpine night sky
private val CONSTELLATION_NODES = listOf(
    Offset(0.42f, 0.635f),
    Offset(0.50f, 0.672f),
    Offset(0.58f, 0.628f),
    Offset(0.66f, 0.680f),
    Offset(0.74f, 0.642f),
)

internal fun buildStarfieldStaticCache(
    palette: RepsPalette,
    size: Size,
    density: Float,
    previewMode: Boolean,
    intensity: Float,
): StaticWorldCache {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val horizonY = if (previewMode) h * 0.68f else h * 0.79f

    val cosmosBrush = Brush.verticalGradient(
        0.0f to Color(0xFF03050C),
        0.55f to Color(0xFF080D1F),
        0.78f to Color(0xFF131D3D),
        1.0f to Color(0xFF050812),
    )

    // Sweeping diagonal Milky Way galactic dust clouds (bottom-left -> upper-right)
    val nebula1 = Brush.radialGradient(
        colors = listOf(Color(0xFF5D4EA8).copy(alpha = 0.22f * intensity), Color.Transparent),
        center = Offset(w * 0.28f, horizonY - h * 0.14f),
        radius = w * 0.44f,
    )
    val nebula2 = Brush.radialGradient(
        colors = listOf(Color(0xFF3E68B8).copy(alpha = 0.20f * intensity), Color.Transparent),
        center = Offset(w * 0.58f, horizonY - h * 0.24f),
        radius = w * 0.48f,
    )
    val nebula3 = Brush.radialGradient(
        colors = listOf(Color(0xFF7B57B8).copy(alpha = 0.16f * intensity), Color.Transparent),
        center = Offset(w * 0.84f, horizonY - h * 0.34f),
        radius = w * 0.38f,
    )

    // Crisp alpine mountain silhouettes dipping into a stargazer valley
    val peakH = if (previewMode) h * 0.24f else h * 0.115f
    val farAlpine = Path().apply {
        moveTo(0f, h)
        lineTo(0f, horizonY - peakH * 0.55f)
        lineTo(w * 0.15f, horizonY - peakH * 0.92f)
        lineTo(w * 0.34f, horizonY - peakH * 0.25f)
        lineTo(w * 0.52f, horizonY - peakH * 0.48f)
        lineTo(w * 0.72f, horizonY - peakH * 0.86f)
        lineTo(w * 0.88f, horizonY - peakH * 0.52f)
        lineTo(w, horizonY - peakH * 0.74f)
        lineTo(w, h)
        close()
    }
    val nearAlpine = Path().apply {
        moveTo(0f, h)
        lineTo(0f, horizonY - peakH * 0.34f)
        lineTo(w * 0.18f, horizonY - peakH * 0.56f)
        lineTo(w * 0.40f, horizonY + peakH * 0.04f)
        lineTo(w * 0.64f, horizonY - peakH * 0.20f)
        lineTo(w * 0.77f, horizonY - peakH * 0.58f) // Observatory summit plateau!
        lineTo(w * 0.84f, horizonY - peakH * 0.58f)
        lineTo(w, horizonY - peakH * 0.28f)
        lineTo(w, h)
        close()
    }

    // Crisp carved crescent moon using Path.combine (unobstructed below cards in full-screen!)
    val moonCenter = Offset(w * 0.175f, if (previewMode) h * 0.30f else h * 0.648f)
    val moonR = (if (previewMode) 8.5f else 14.0f) * density
    val moonOuter = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(moonCenter.x - moonR, moonCenter.y - moonR, moonCenter.x + moonR, moonCenter.y + moonR))
    }
    val moonCutout = Path().apply {
        val cutOffset = Offset(moonCenter.x + moonR * 0.42f, moonCenter.y - moonR * 0.24f)
        val cutR = moonR * 0.90f
        addOval(androidx.compose.ui.geometry.Rect(cutOffset.x - cutR, cutOffset.y - cutR, cutOffset.x + cutR, cutOffset.y + cutR))
    }
    val crescentPath = Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, moonOuter, moonCutout)

    // Tiny alpine pine silhouettes framing the bottom-left ridge
    val pines = Path().apply {
        val baseY = horizonY - peakH * 0.28f
        val xs = floatArrayOf(0.04f, 0.08f, 0.12f, 0.16f, 0.21f)
        for ((idx, xf) in xs.withIndex()) {
            val px = w * xf
            val ph = (10f + (idx % 3) * 4.5f) * density * (if (previewMode) 0.6f else 1f)
            val py = baseY + (idx * 2.5f) * density
            moveTo(px, py - ph)
            lineTo(px - ph * 0.34f, py)
            lineTo(px + ph * 0.34f, py)
            close()
        }
    }

    // Astronomical Observatory dome perched on right-shoulder summit plateau
    val obsX = w * 0.805f
    val obsBaseY = horizonY - peakH * 0.58f + 1.5f * density
    val domeR = (if (previewMode) 7.5f else 11.5f) * density
    val moonGlowBrush = Brush.radialGradient(
        colors = listOf(
            Color(0xFFC4D4FF).copy(alpha = 0.24f * intensity),
            Color(0xFF8196E8).copy(alpha = 0.08f * intensity),
            Color.Transparent,
        ),
        center = moonCenter,
        radius = moonR * 3.1f,
    )

    return StaticWorldCache.CustomDraw {
        drawRect(brush = cosmosBrush, size = size)
        drawRect(brush = nebula1, size = size)
        drawRect(brush = nebula2, size = size)
        drawRect(brush = nebula3, size = size)

        // Soft radial earthshine halo + razor-crisp carved crescent moon (zero flat circle edge!)
        drawCircle(
            brush = moonGlowBrush,
            radius = moonR * 3.1f,
            center = moonCenter,
        )
        drawPath(crescentPath, color = Color(0xFFF6F4E8).copy(alpha = 0.92f))

        // Layered alpine silhouettes + subtle starlight ridge rims + pine treeline
        drawPath(farAlpine, color = Color(0xFF101938))
        drawPath(nearAlpine, color = Color(0xFF080D1D))
        // Crisp moonlit ridge rim highlights so the lower alpine valley has sculptural OLED depth
        drawLine(Color(0xFF4A62A8).copy(alpha = 0.34f), Offset(0f, horizonY - peakH * 0.34f), Offset(w * 0.18f, horizonY - peakH * 0.56f), strokeWidth = 1.0f * density)
        drawLine(Color(0xFF3A4E8C).copy(alpha = 0.28f), Offset(w * 0.64f, horizonY - peakH * 0.20f), Offset(w * 0.77f, horizonY - peakH * 0.58f), strokeWidth = 1.0f * density)
        drawPath(pines, color = Color(0xFF060914))

        // Astronomical Observatory dome silhouette + subtle silver rim + warm doorway light
        drawRect(
            color = Color(0xFF070B18),
            topLeft = Offset(obsX - domeR * 0.96f, obsBaseY - domeR * 0.52f),
            size = Size(domeR * 1.92f, domeR * 0.60f),
        )
        drawArc(
            color = Color(0xFF0B1124),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(obsX - domeR, obsBaseY - domeR * 1.48f),
            size = Size(domeR * 2f, domeR * 2f),
        )
        // Moonlight silver rim on left of observatory dome
        drawArc(
            color = Color(0xFFD6E2FF).copy(alpha = 0.55f),
            startAngle = 188f,
            sweepAngle = 86f,
            useCenter = false,
            topLeft = Offset(obsX - domeR, obsBaseY - domeR * 1.48f),
            size = Size(domeR * 2f, domeR * 2f),
            style = Stroke(width = 1.0f * density, cap = StrokeCap.Round),
        )
        // Subtle telescope slit + pinpoint warm golden doorway light (instant human scale!)
        drawLine(
            color = Color(0xFF94A0FF).copy(alpha = 0.45f),
            start = Offset(obsX - domeR * 0.16f, obsBaseY - domeR * 1.42f),
            end = Offset(obsX + domeR * 0.08f, obsBaseY - domeR * 0.64f),
            strokeWidth = 1.35f * density,
            cap = StrokeCap.Round,
        )
        drawRect(
            color = Color(0xFFFFD166).copy(alpha = 0.92f),
            topLeft = Offset(obsX - 1.5f * density, obsBaseY - 3.6f * density),
            size = Size(3.0f * density, 3.6f * density),
        )
    }
}

internal fun DrawScope.drawStarfieldDynamic(
    palette: RepsPalette,
    elapsedSec: Double,
    intensity: Float,
    isVivid: Boolean,
    previewMode: Boolean,
    scratch: DynamicSceneScratch,
) {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val horizonY = if (previewMode) h * 0.68f else h * 0.79f
    val topBarMaskY = if (previewMode) 0f else h * 0.095f
    val activeStars = if (isVivid || previewMode) OBSERVATORY_STARS.size else 76

    clipRect(left = 0f, top = topBarMaskY, right = w, bottom = horizonY) {
        // 1. Multi-tier lively twinkling starfield + Milky Way dust cluster (masked out of top app bar!)
        for (i in 0 until activeStars) {
            val seed = OBSERVATORY_STARS[i]
            val sx = w * seed.xFrac
            val sy = if (previewMode) h * seed.yFrac * 0.85f else h * seed.yFrac
            if (sy < topBarMaskY + 3f * density || sy > horizonY - 4f * density) continue
            val atten = quietReadingZoneAtten(sx, sy, previewMode)
            val twinkleWave = 0.5f + 0.5f * sin(elapsedSec * seed.twinkleSpeed * 1.45 + seed.phaseOffset).toFloat()
            val twinkle = 0.24f + 0.76f * twinkleWave
            val tint = when (seed.colorKind) {
                2 -> Color(0xFFFFE7B3)
                1 -> Color(0xFF9AC5FF)
                else -> Color(0xFFF2F6FF)
            }
            val baseA = when (seed.tier) {
                2 -> 0.92f
                1 -> 0.64f
                else -> 0.38f
            }
            val alpha = (baseA * twinkle * intensity * atten).coerceAtMost(0.96f)
            if (alpha < 0.03f) continue
            val r = seed.sizeDp * density * (if (previewMode) 0.72f else 1f) * (0.82f + 0.30f * twinkleWave)
            if (seed.tier == 2) {
                drawCircle(tint.copy(alpha = alpha * 0.26f), radius = r * 2.5f, center = Offset(sx, sy))
                val arm = r * (2.4f + 1.3f * twinkleWave)
                drawLine(tint.copy(alpha = alpha * 0.78f), Offset(sx - arm, sy), Offset(sx + arm, sy), strokeWidth = 0.8f * density, cap = StrokeCap.Round)
                drawLine(tint.copy(alpha = alpha * 0.78f), Offset(sx, sy - arm), Offset(sx, sy + arm), strokeWidth = 0.8f * density, cap = StrokeCap.Round)
            }
            drawCircle(tint.copy(alpha = alpha), radius = r, center = Offset(sx, sy))
        }

        // 2. Whisper-thin pulsing Cassiopeia constellation lines + lively breathing star anchors
        if (!previewMode) {
            val constPulse = 0.16f + 0.16f * (0.5f + 0.5f * sin(elapsedSec * 1.35).toFloat())
            for (k in 0 until CONSTELLATION_NODES.lastIndex) {
                val p1 = Offset(w * CONSTELLATION_NODES[k].x, h * CONSTELLATION_NODES[k].y)
                val p2 = Offset(w * CONSTELLATION_NODES[k + 1].x, h * CONSTELLATION_NODES[k + 1].y)
                drawLine(
                    color = palette.ambientPrimary.copy(alpha = (constPulse * intensity).coerceAtMost(0.36f)),
                    start = p1,
                    end = p2,
                    strokeWidth = 0.75f * density,
                )
            }
            for (idx in CONSTELLATION_NODES.indices) {
                val node = CONSTELLATION_NODES[idx]
                val p = Offset(w * node.x, h * node.y)
                val nodePulse = 0.65f + 0.35f * sin(elapsedSec * 1.8 + idx * 0.9).toFloat()
                drawCircle(palette.ambientPrimary.copy(alpha = 0.25f * nodePulse), radius = 3.6f * density, center = p)
                drawCircle(Color(0xFFF5F8FF).copy(alpha = 0.88f * nodePulse), radius = 1.75f * density, center = p)
            }

            // Subtle breathing starlight pulse radiating softly up from the Observatory telescope slit
            val peakH = h * 0.115f
            val obsX = w * 0.805f
            val obsTopY = horizonY - peakH * 0.58f - 10f * density
            val obsPulse = 0.45f + 0.55f * sin(elapsedSec * 1.2).toFloat()
            val beamPath = scratch.path
            beamPath.rewind()
            beamPath.moveTo(obsX - 2f * density, obsTopY)
            beamPath.lineTo(obsX + 2f * density, obsTopY)
            beamPath.lineTo(obsX - w * 0.08f, obsTopY - h * 0.11f)
            beamPath.lineTo(obsX - w * 0.13f, obsTopY - h * 0.09f)
            beamPath.close()
            drawPath(beamPath, color = Color(0xFF9AC5FF).copy(alpha = 0.055f * obsPulse * intensity))
        }

        // 3. Frequent crisp diagonal shooting stars (alternating 2 meteor lanes every 3.2s so Vivid feels genuinely alive!)
        val meteorCycle = 3.2
        val mIndex = floor((elapsedSec + 1.1) / meteorCycle).toInt()
        val mPhase = ((elapsedSec + 1.1) % meteorCycle).toFloat()
        val mDur = 0.72f
        if (mPhase < mDur) {
            val t = mPhase / mDur
            val alt = (mIndex % 2) == 0
            val startX = w * (if (alt) 0.24f else 0.76f)
            val startY = if (previewMode) h * 0.16f else h * (if (alt) 0.58f else 0.59f)
            val dx = w * (if (alt) 0.46f else -0.44f)
            val dy = if (previewMode) h * 0.24f else h * 0.11f
            val headX = startX + dx * t
            val headY = startY + dy * t
            val tailLen = 0.28f
            val tailX = headX - dx * tailLen
            val tailY = headY - dy * tailLen
            val env = sin(t * PI).toFloat()
            val alpha = (0.86f * env * intensity).coerceAtMost(0.96f)
            drawLine(palette.ambientSecondary.copy(alpha = alpha * 0.48f), Offset(tailX, tailY), Offset(headX, headY), strokeWidth = 1.45f * density, cap = StrokeCap.Round)
            drawLine(Color.White.copy(alpha = alpha), Offset(headX - dx * 0.09f, headY - dy * 0.09f), Offset(headX, headY), strokeWidth = 2.0f * density, cap = StrokeCap.Round)
        }
    }
}
