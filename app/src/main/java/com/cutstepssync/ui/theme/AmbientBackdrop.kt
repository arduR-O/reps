package com.cutstepssync.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlin.math.floor
import kotlin.math.tan

/**
 * Stateless physical model for velocity-aligned slanted rain + impact-coupled splashes.
 * Exposed `internal` so unit tests verify collinearity, crossing time, and impact coupling.
 */
internal object RainPhysics {
    const val WIND_ANGLE_RAD: Double = -0.165 // ~-9.45 deg leftward slant
    val WIND_SLOPE: Float = tan(WIND_ANGLE_RAD).toFloat()

    data class RainSeed(
        val index: Int,
        val tier: Int, // 0 = far mist, 1 = mid, 2 = near foreground
        val speedFactor: Float, // screen heights per second
        val phaseOffsetSec: Double,
        val landFrac: Float, // [0, 1] inside tier's landing band
        val hasRipple: Boolean,
        val primaryTint: Boolean,
    )

    data class DropEvaluation(
        val isFalling: Boolean,
        val headX: Float,
        val headY: Float,
        val tailX: Float,
        val tailY: Float,
        val vxPxPerSec: Float,
        val vyPxPerSec: Float,
        val isSplashing: Boolean,
        val splashProgress: Float, // [0, 1]
        val hitX: Float,
        val hitY: Float,
        val groundPerspective: Float, // [0, 1] within wet street
    )

    internal class MutableDropEvaluation {
        var isFalling: Boolean = false
        var headX: Float = 0f
        var headY: Float = 0f
        var tailX: Float = 0f
        var tailY: Float = 0f
        var vxPxPerSec: Float = 0f
        var vyPxPerSec: Float = 0f
        var isSplashing: Boolean = false
        var splashProgress: Float = 0f
        var hitX: Float = 0f
        var hitY: Float = 0f
        var groundPerspective: Float = 0f
    }

    val SEEDS: List<RainSeed> = List(54) { i ->
        val tier = when {
            i < 18 -> 0 // far
            i < 38 -> 1 // mid
            else -> 2 // near foreground
        }
        val speedFactor = when (tier) {
            0 -> 0.92f + (i % 5) * 0.055f // ~0.92–1.14 H/s
            1 -> 1.32f + (i % 5) * 0.065f // ~1.32–1.58 H/s
            else -> 1.75f + (i % 4) * 0.11f // ~1.75–2.08 H/s (~0.48–0.57s cross)
        }
        RainSeed(
            index = i,
            tier = tier,
            speedFactor = speedFactor,
            phaseOffsetSec = hash01(i + 17, 3) * 3.7,
            landFrac = hash01(i + 53, 9),
            hasRipple = tier >= 1 && (i % 2 == 0),
            primaryTint = i % 3 != 0,
        )
    }

    /** Zero-allocation per-frame drop evaluator for the 60fps Canvas loop. */
    fun evaluateDropInto(
        out: MutableDropEvaluation,
        seed: RainSeed,
        elapsedSec: Double,
        width: Float,
        height: Float,
        topStartY: Float,
        waterLineY: Float,
        previewMode: Boolean,
    ) {
        val streetH = (height - waterLineY).coerceAtLeast(1f)
        val bandStart = when (seed.tier) {
            0 -> 0.04f
            1 -> 0.22f
            else -> 0.46f
        }
        val bandEnd = when (seed.tier) {
            0 -> 0.36f
            1 -> 0.68f
            else -> 0.94f
        }
        val groundPersp = (bandStart + seed.landFrac * (bandEnd - bandStart)).coerceIn(0.02f, 0.96f)
        val hitY = waterLineY + streetH * groundPersp
        val travelY = (hitY - topStartY).coerceAtLeast(1f)

        val effectiveH = if (previewMode) height * 2.1f else height
        val vy = (seed.speedFactor * effectiveH).coerceAtLeast(60f)
        val vx = vy * WIND_SLOPE
        val exposureSec = when (seed.tier) {
            0 -> 0.021f
            1 -> 0.024f
            else -> 0.027f
        }

        val fallSec = travelY / vy
        val splashSec = if (seed.hasRipple) 0.46f else 0.06f
        val cycleSec = (fallSec + splashSec).toDouble()

        val total = elapsedSec + seed.phaseOffsetSec
        val cycle = floor(total / cycleSec).toInt()
        val u = (total - cycle * cycleSec).toFloat()

        // Re-randomize landing X each cycle with SplitMix32 so impacts feel organic, never robotic
        val hitX = width * (0.04f + 0.92f * hash01(seed.index + 101, cycle))

        val dtHead = (fallSec - u).coerceAtLeast(0f)
        val dtTail = (fallSec - (u - exposureSec)).coerceIn(0f, fallSec)
        val isFalling = u < fallSec + exposureSec && (dtTail - dtHead) > 0.001f

        out.isFalling = isFalling
        out.headX = hitX - vx * dtHead
        out.headY = hitY - vy * dtHead
        out.tailX = hitX - vx * dtTail
        out.tailY = hitY - vy * dtTail
        out.vxPxPerSec = vx
        out.vyPxPerSec = vy
        out.isSplashing = seed.hasRipple && u >= fallSec && u <= fallSec + splashSec
        out.splashProgress = if (out.isSplashing) ((u - fallSec) / splashSec).coerceIn(0f, 1f) else 0f
        out.hitX = hitX
        out.hitY = hitY
        out.groundPerspective = groundPersp
    }

    fun evaluateDrop(
        seed: RainSeed,
        elapsedSec: Double,
        width: Float,
        height: Float,
        topStartY: Float,
        waterLineY: Float,
        previewMode: Boolean,
    ): DropEvaluation {
        val scratch = MutableDropEvaluation()
        evaluateDropInto(scratch, seed, elapsedSec, width, height, topStartY, waterLineY, previewMode)
        return DropEvaluation(
            isFalling = scratch.isFalling,
            headX = scratch.headX,
            headY = scratch.headY,
            tailX = scratch.tailX,
            tailY = scratch.tailY,
            vxPxPerSec = scratch.vxPxPerSec,
            vyPxPerSec = scratch.vyPxPerSec,
            isSplashing = scratch.isSplashing,
            splashProgress = scratch.splashProgress,
            hitX = scratch.hitX,
            hitY = scratch.hitY,
            groundPerspective = scratch.groundPerspective,
        )
    }
}

internal class DynamicSceneScratch(density: Float) {
    val path: Path = Path()
    val pathAux: Path = Path()
    val dropEval: RainPhysics.MutableDropEvaluation = RainPhysics.MutableDropEvaluation()
    val thinStroke: Stroke = Stroke(width = 0.85f * density, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val medStroke: Stroke = Stroke(width = 1.25f * density, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val rippleOuterStroke: Stroke = Stroke(width = 1.05f * density)
    val rippleInnerStroke: Stroke = Stroke(width = 0.72f * density)
    val tentacleStroke: Stroke = Stroke(width = 1.35f * density, cap = StrokeCap.Round)
    val kelpStroke: Stroke = Stroke(width = 3.0f * density, cap = StrokeCap.Round)
    val kelpPreviewStroke: Stroke = Stroke(width = 1.86f * density, cap = StrokeCap.Round)
    val foamStroke: Stroke = Stroke(width = 2.0f * density, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val wetSandStroke: Stroke = Stroke(width = 14f * density, cap = StrokeCap.Round)
    val pennantStroke: Stroke = Stroke(width = 1.15f * density, cap = StrokeCap.Round)
}

/**
 * Two-layer living-world ambient backdrop:
 * - Layer 1 isolates the static illustrated world (sky, moon/sun, sculpted cherry bough & pagoda,
 *   Tokyo skyline canyon & windows, neon mesas, observatory ridge, desert dunes, coastal sandbar)
 *   in its own HWUI RenderNode via `graphicsLayer {}` + `drawWithCache` (zero `Offscreen` FBO
 *   allocation churn and zero per-frame re-recording while Layer 2 animates).
 * - Layer 2 renders pure dynamic atmosphere (collinear fast rain + impact splashes, wind-gust
 *   petals + lantern sway, 1/z outrun highway, bioluminescent jellyfish, blowing dune sand,
 *   translucent top-down surf foam) driven by a phase-locked 120Hz-divisor monotonic clock.
 */
@Composable
fun AmbientThemeBackdrop(
    palette: RepsPalette,
    motionLevel: ThemeMotionLevel,
    modifier: Modifier = Modifier,
    previewMode: Boolean = false,
) {
    val style = palette.id.ambientStyle
    if (style == AmbientThemeStyle.NONE) return

    val reduceMotion = LocalReduceMotion.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val styleSupportsMotion = style != AmbientThemeStyle.SUNLIGHT
    val animate = isResumed && styleSupportsMotion && !reduceMotion && motionLevel != ThemeMotionLevel.OFF

    // Retain accumulated seconds across resume so switching apps never snaps rain/petals back
    val elapsedState = remember(style) { mutableDoubleStateOf(INITIAL_AMBIENT_ELAPSED_SEC) }
    val targetFps = remember(style, motionLevel, animate) {
        if (!animate) {
            0
        } else {
            val isVivid = motionLevel == ThemeMotionLevel.VIVID
            when (style) {
                AmbientThemeStyle.TOKYO_RAIN, AmbientThemeStyle.SYNTHWAVE -> if (isVivid) 60 else 30
                AmbientThemeStyle.STARFIELD -> if (isVivid) 30 else 24
                else -> if (isVivid) 40 else 30
            }
        }
    }

    LaunchedEffect(animate, style, targetFps) {
        if (!animate || targetFps <= 0) {
            if (!styleSupportsMotion || motionLevel == ThemeMotionLevel.OFF || reduceMotion) {
                elapsedState.doubleValue = INITIAL_AMBIENT_ELAPSED_SEC
            }
            return@LaunchedEffect
        }
        runPacedMonotonicClock(
            targetFps = targetFps,
            initialElapsedSec = elapsedState.doubleValue,
            onElapsedSec = { elapsedState.doubleValue = it },
        )
    }

    val isVivid = motionLevel == ThemeMotionLevel.VIVID
    val intensityScale = when {
        previewMode -> if (isVivid) 1.24f else 1.08f
        motionLevel == ThemeMotionLevel.OFF -> 0.94f
        isVivid -> 1.22f
        else -> 1.00f
    }

    Box(modifier = modifier) {
        // LAYER 1: Isolated static illustrated world RenderNode (NEVER reads elapsedState!)
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { }
                .drawWithCache {
                    val staticCache = buildStaticWorldCache(
                        style = style,
                        palette = palette,
                        size = size,
                        density = density,
                        previewMode = previewMode,
                        intensity = intensityScale,
                    )
                    onDrawBehind {
                        drawStaticWorldCache(staticCache)
                    }
                },
        )

        // LAYER 2: Lightweight dynamic physics & reflections isolated in its own GPU layer
        // Keep graphicsLayer unconditional so pause/resume never tears down the drawWithCache node.
        if (styleSupportsMotion) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { }
                    .drawWithCache {
                        val scratch = DynamicSceneScratch(density)
                        val dynamicBrushes = buildDynamicBrushes(style, palette, size, previewMode, intensityScale)
                        onDrawBehind {
                            val t = elapsedState.doubleValue
                            when (style) {
                                AmbientThemeStyle.SAKURA -> drawSakuraDynamic(
                                    palette = palette,
                                    elapsedSec = t,
                                    intensity = intensityScale,
                                    isVivid = isVivid,
                                    previewMode = previewMode,
                                    scratch = scratch,
                                    brushes = dynamicBrushes,
                                )
                                AmbientThemeStyle.TOKYO_RAIN -> drawTokyoRainDynamic(
                                    palette = palette,
                                    elapsedSec = t,
                                    intensity = intensityScale,
                                    isVivid = isVivid,
                                    previewMode = previewMode,
                                    scratch = scratch,
                                    brushes = dynamicBrushes,
                                )
                                AmbientThemeStyle.SYNTHWAVE -> drawSynthwaveDynamic(
                                    palette = palette,
                                    elapsedSec = t,
                                    intensity = intensityScale,
                                    isVivid = isVivid,
                                    previewMode = previewMode,
                                    scratch = scratch,
                                    brushes = dynamicBrushes,
                                )
                                AmbientThemeStyle.STARFIELD -> drawStarfieldDynamic(
                                    palette = palette,
                                    elapsedSec = t,
                                    intensity = intensityScale,
                                    isVivid = isVivid,
                                    previewMode = previewMode,
                                    scratch = scratch,
                                )
                                AmbientThemeStyle.ABYSSAL_DRIFT -> drawAbyssalDriftDynamic(
                                    palette = palette,
                                    elapsedSec = t,
                                    intensity = intensityScale,
                                    isVivid = isVivid,
                                    previewMode = previewMode,
                                    scratch = scratch,
                                    brushes = dynamicBrushes,
                                )
                                AmbientThemeStyle.SUNLIT_DUNES -> drawSunlitDunesDynamic(
                                    palette = palette,
                                    elapsedSec = t,
                                    intensity = intensityScale,
                                    isVivid = isVivid,
                                    previewMode = previewMode,
                                    scratch = scratch,
                                )
                                AmbientThemeStyle.AERIAL_TIDE -> drawAerialTideDynamic(
                                    palette = palette,
                                    elapsedSec = t,
                                    intensity = intensityScale,
                                    isVivid = isVivid,
                                    previewMode = previewMode,
                                    scratch = scratch,
                                )
                                AmbientThemeStyle.SUNLIGHT, AmbientThemeStyle.NONE -> Unit
                            }
                        }
                    },
            )
        }
    }
}

internal data class DynamicWorldBrushes(
    val lanternGlow: Brush? = null,
    val lampCone: Brush? = null,
    val jellyCyanHalo: Brush? = null,
    val jellyVioletHalo: Brush? = null,
    val horizonFog: Brush? = null,
    val abyssalRayBrush: Brush? = null,
)

private fun buildDynamicBrushes(
    style: AmbientThemeStyle,
    palette: RepsPalette,
    size: Size,
    previewMode: Boolean,
    intensity: Float,
): DynamicWorldBrushes {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    return when (style) {
        AmbientThemeStyle.SAKURA -> {
            val lx = if (previewMode) w * 0.78f else w * 0.77f
            val ly = if (previewMode) h * 0.48f else h * 0.65f
            DynamicWorldBrushes(
                lanternGlow = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFC875).copy(alpha = (0.34f * intensity).coerceAtMost(0.46f)),
                        Color(0xFFFF8C5A).copy(alpha = (0.14f * intensity).coerceAtMost(0.22f)),
                        Color.Transparent,
                    ),
                    center = Offset(lx, ly),
                    radius = w * (if (previewMode) 0.24f else 0.28f),
                ),
            )
        }
        AmbientThemeStyle.TOKYO_RAIN -> {
            val horizonY = if (previewMode) h * 0.64f else h * 0.75f
            val lampY = if (previewMode) h * 0.40f else h * 0.605f
            DynamicWorldBrushes(
                lampCone = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFD89B).copy(alpha = (0.20f * intensity).coerceAtMost(0.28f)),
                        Color(0xFFFFC16E).copy(alpha = (0.07f * intensity).coerceAtMost(0.11f)),
                        Color.Transparent,
                    ),
                    startY = lampY,
                    endY = horizonY + h * 0.08f,
                ),
            )
        }
        AmbientThemeStyle.SYNTHWAVE -> {
            val horizonY = if (previewMode) h * 0.58f else h * 0.74f
            DynamicWorldBrushes(
                horizonFog = Brush.verticalGradient(
                    colors = listOf(
                        palette.ambientPrimary.copy(alpha = 0.24f),
                        Color.Transparent,
                    ),
                    startY = horizonY,
                    endY = horizonY + h * 0.05f,
                ),
            )
        }
        AmbientThemeStyle.ABYSSAL_DRIFT -> DynamicWorldBrushes(
            jellyCyanHalo = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF54F5E6).copy(alpha = 0.28f),
                    Color(0xFF149EB0).copy(alpha = 0.08f),
                    Color.Transparent,
                ),
                center = Offset.Zero,
                radius = w * 0.16f,
            ),
            jellyVioletHalo = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFA0A4FF).copy(alpha = 0.24f),
                    Color(0xFF5B63D6).copy(alpha = 0.06f),
                    Color.Transparent,
                ),
                center = Offset.Zero,
                radius = w * 0.13f,
            ),
            abyssalRayBrush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0xFF2CD4C8).copy(alpha = 0.055f),
                    Color(0xFF54F5E6).copy(alpha = 0.085f),
                    Color(0xFF2CD4C8).copy(alpha = 0.055f),
                    Color.Transparent,
                ),
                startX = -w * 0.12f,
                endX = w * 0.12f,
            ),
        )
        else -> DynamicWorldBrushes()
    }
}

internal sealed class StaticWorldCache {
    data class DaylightPaper(val topWash: Brush, val bottomWash: Brush) : StaticWorldCache()
    data class CustomDraw(val draw: DrawScope.() -> Unit) : StaticWorldCache()
    data object Empty : StaticWorldCache()
}

private fun buildStaticWorldCache(
    style: AmbientThemeStyle,
    palette: RepsPalette,
    size: Size,
    density: Float,
    previewMode: Boolean,
    intensity: Float,
): StaticWorldCache = when (style) {
    AmbientThemeStyle.SAKURA -> buildSakuraStaticCache(palette, size, density, previewMode, intensity)
    AmbientThemeStyle.TOKYO_RAIN -> buildTokyoRainStaticCache(palette, size, density, previewMode, intensity)
    AmbientThemeStyle.SYNTHWAVE -> buildSynthwaveStaticCache(palette, size, density, previewMode, intensity)
    AmbientThemeStyle.STARFIELD -> buildStarfieldStaticCache(palette, size, density, previewMode, intensity)
    AmbientThemeStyle.ABYSSAL_DRIFT -> buildAbyssalDriftStaticCache(palette, size, density, previewMode, intensity)
    AmbientThemeStyle.SUNLIT_DUNES -> buildSunlitDunesStaticCache(palette, size, density, previewMode, intensity)
    AmbientThemeStyle.AERIAL_TIDE -> buildAerialTideStaticCache(palette, size, density, previewMode, intensity)
    AmbientThemeStyle.SUNLIGHT -> buildDaylightPaperStaticCache(palette, size, intensity)
    AmbientThemeStyle.NONE -> StaticWorldCache.Empty
}

private fun DrawScope.drawStaticWorldCache(cache: StaticWorldCache) {
    when (cache) {
        is StaticWorldCache.DaylightPaper -> {
            drawRect(brush = cache.topWash, size = size)
            drawRect(brush = cache.bottomWash, size = size)
        }
        is StaticWorldCache.CustomDraw -> cache.draw(this)
        StaticWorldCache.Empty -> Unit
    }
}

/** Gentle reading-zone dimming across the top card area so background particles never clash with numbers. */
internal fun DrawScope.quietReadingZoneAtten(x: Float, y: Float, previewMode: Boolean): Float {
    if (previewMode) return 1f
    val yMin = 48f * density
    val yMax = 290f * density
    if (y !in yMin..yMax) return 1f
    val xFrac = x / size.width.coerceAtLeast(1f)
    return if (xFrac in 0.06f..0.94f) 0.14f else 0.55f
}
