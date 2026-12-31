package com.cutstepssync.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay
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
    paused: Boolean = false,
) {
    val staticStyle = palette.id.ambientStyle
    val dynamicStyle = staticStyle
    if (staticStyle == AmbientThemeStyle.NONE) return

    val reduceMotion = LocalReduceMotion.current
    val worldEvents = LocalWorldEventState.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val styleSupportsMotion = dynamicStyle != AmbientThemeStyle.SUNLIGHT && dynamicStyle != AmbientThemeStyle.NONE
    val animate = isResumed && !paused && styleSupportsMotion && !reduceMotion && motionLevel != ThemeMotionLevel.OFF

    // Strictly gate 3D gyroscope sensor so Still mode, Daylight Paper, and Settings draw 0 mW!
    val gyroEnabled = LocalGyroParallaxEnabled.current && animate && !previewMode
    val parallaxState = rememberGyroParallax(enabled = gyroEnabled)

    // Skip AGSL shader compilation on static ThemeSwatchCard thumbnails (previewMode + OFF)
    val shouldUseGpuShader = !previewMode || motionLevel != ThemeMotionLevel.OFF
    val shaderEffect = remember(dynamicStyle, shouldUseGpuShader) {
        if (shouldUseGpuShader) WorldShaderEffect.getOrCreate(dynamicStyle) else null
    }
    val hasGpuShader = shaderEffect != null
    val shaderIsOpaqueBase = shaderEffect?.isOpaqueBase == true

    // Event-driven 60fps temporary burst boost for smooth touch / PR ripples (steps right back down!)
    var isBurstBoosted by remember(dynamicStyle) { mutableStateOf(false) }
    LaunchedEffect(worldEvents.burstNonce, animate) {
        if (!animate) {
            isBurstBoosted = false
            return@LaunchedEffect
        }
        val remaining = worldEvents.remainingBurstDurationMs()
        if (remaining > 0L) {
            isBurstBoosted = true
            delay(remaining + 32L)
            isBurstBoosted = false
        } else {
            isBurstBoosted = false
        }
    }

    // Retain accumulated seconds across pause/resume so switching screens never snaps worlds back
    val elapsedState = remember(dynamicStyle) { mutableDoubleStateOf(INITIAL_AMBIENT_ELAPSED_SEC) }
    val targetFps = remember(dynamicStyle, motionLevel, animate, isBurstBoosted) {
        if (!animate) {
            0
        } else if (isBurstBoosted) {
            60
        } else {
            val isVivid = motionLevel == ThemeMotionLevel.VIVID
            when (dynamicStyle) {
                AmbientThemeStyle.TOKYO_RAIN, AmbientThemeStyle.SYNTHWAVE, AmbientThemeStyle.LIQUID_PRISM ->
                    if (isVivid) 60 else 30
                AmbientThemeStyle.STARFIELD -> if (isVivid) 30 else 24
                else -> if (isVivid) 40 else 30
            }
        }
    }

    LaunchedEffect(animate, dynamicStyle, targetFps) {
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

    // Cache static Layer 1 as a stable GPU texture on active animated worlds (no FBO thrash on pause/resume)
    val cacheLayer1Offscreen = !previewMode &&
        !IS_ROBOLECTRIC_HOST &&
        styleSupportsMotion &&
        motionLevel != ThemeMotionLevel.OFF &&
        !shaderIsOpaqueBase

    Box(modifier = modifier) {
        // LAYER 1: Isolated static illustrated world RenderNode (NEVER reads elapsedState!)
        if (staticStyle != AmbientThemeStyle.NONE && !shaderIsOpaqueBase) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        compositingStrategy = if (cacheLayer1Offscreen) {
                            CompositingStrategy.Offscreen
                        } else {
                            CompositingStrategy.Auto
                        }
                        if (gyroEnabled) {
                            val p = parallaxState.value
                            scaleX = 1.032f
                            scaleY = 1.032f
                            translationX = p.x * 4.5f * density
                            translationY = p.y * 3.5f * density
                        }
                    }
                    .drawWithCache {
                        val staticCache = buildStaticWorldCache(
                            style = staticStyle,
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
        }

        // LAYER 2: Dynamic physics, AGSL GPU shader optics, session-arc mood & PR world reactions
        if (styleSupportsMotion) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        if (gyroEnabled) {
                            val p = parallaxState.value
                            scaleX = 1.055f
                            scaleY = 1.055f
                            translationX = p.x * 10.5f * density
                            translationY = p.y * 8.0f * density
                        }
                    }
                    .drawWithCache {
                        val scratch = DynamicSceneScratch(density)
                        val dynamicBrushes = buildDynamicBrushes(dynamicStyle, palette, size, previewMode, intensityScale)
                        onDrawBehind {
                            val t = elapsedState.doubleValue
                            val burst = if (!animate) 0f else worldEvents.currentBurstStrength()
                            val progress = if (previewMode) 0f else worldEvents.sessionProgress
                            val touchFrac = worldEvents.touchOriginFrac
                            val scrollVel = if (!animate || previewMode) 0f else worldEvents.currentScrollVelocity()
                            val dayWarmth = worldEvents.circadianWarmth
                            val nightDepth = worldEvents.circadianNight
                            val weatherFloat = worldEvents.weatherAtmosphere.shaderFloat

                            // Opaque GPU-native worlds (Liquid Prism on API 33+) render base + ripples in 1 GPU draw!
                            var drewOpaqueGpu = false
                            if (shaderEffect != null && shaderEffect.isOpaqueBase) {
                                drewOpaqueGpu = shaderEffect.draw(
                                    scope = this,
                                    size = size,
                                    elapsedSec = t,
                                    intensity = intensityScale,
                                    burst = burst,
                                    sessionProgress = progress,
                                    touchFrac = touchFrac,
                                    previewMode = previewMode,
                                    scrollVel = scrollVel,
                                    dayWarmth = dayWarmth,
                                    nightDepth = nightDepth,
                                    weatherCode = weatherFloat,
                                )
                                if (!drewOpaqueGpu) {
                                    // Software-Canvas snapshot or runtime fallback: paint opaque obsidian base cleanly
                                    drawRect(color = palette.canvas, size = size)
                                }
                            }

                            if (!drewOpaqueGpu) {
                                when (dynamicStyle) {
                                    AmbientThemeStyle.SAKURA -> drawSakuraDynamic(
                                        palette = palette,
                                        elapsedSec = t,
                                        intensity = intensityScale,
                                        isVivid = isVivid,
                                        previewMode = previewMode,
                                        scratch = scratch,
                                        brushes = dynamicBrushes,
                                        hasGpuShader = hasGpuShader,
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
                                        hasGpuShader = hasGpuShader,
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
                                        hasGpuShader = hasGpuShader,
                                    )
                                    AmbientThemeStyle.AURORA_FJORD -> drawAuroraFjordDynamic(
                                        palette = palette,
                                        elapsedSec = t,
                                        intensity = intensityScale,
                                        isVivid = isVivid,
                                        previewMode = previewMode,
                                        scratch = scratch,
                                        burst = burst,
                                        hasGpuShader = hasGpuShader,
                                    )
                                    AmbientThemeStyle.LIQUID_PRISM -> drawLiquidPrismDynamic(
                                        palette = palette,
                                        elapsedSec = t,
                                        intensity = intensityScale,
                                        isVivid = isVivid,
                                        previewMode = previewMode,
                                        scratch = scratch,
                                        burst = burst,
                                        touchFrac = touchFrac,
                                    )
                                    AmbientThemeStyle.SUNLIGHT, AmbientThemeStyle.NONE -> Unit
                                }
                            }

                            // Feathered Session-Arc Sky Mood shift on API 28-32 / fallback (integrated in AGSL on API 33+)
                            if (!hasGpuShader && progress > 0.05f && !previewMode) {
                                dynamicBrushes.sessionWashBrush?.let { washBrush ->
                                    drawRect(brush = washBrush, size = size, alpha = progress.coerceIn(0f, 1f))
                                }
                            }

                            // Living Sanctuary Evolution (zero-guilt additive ambient richness from real training!)
                            if (!previewMode && (worldEvents.recentWorkoutDays14d > 0 || worldEvents.recentPrCount30d > 0)) {
                                drawWorldSanctuaryEvolution(
                                    style = dynamicStyle,
                                    elapsedSec = t,
                                    recentWorkoutDays14d = worldEvents.recentWorkoutDays14d,
                                    recentPrCount30d = worldEvents.recentPrCount30d,
                                    intensity = intensityScale,
                                )
                            }

                            // Real GPU AGSL translucent fragment shader optics on API 33+ hardware (0 allocs per frame!)
                            val drewTranslucentGpu = if (shaderEffect != null && !shaderEffect.isOpaqueBase) {
                                shaderEffect.draw(
                                    scope = this,
                                    size = size,
                                    elapsedSec = t,
                                    intensity = intensityScale,
                                    burst = burst,
                                    sessionProgress = progress,
                                    touchFrac = touchFrac,
                                    previewMode = previewMode,
                                    scrollVel = scrollVel,
                                    dayWarmth = dayWarmth,
                                    nightDepth = nightDepth,
                                    weatherCode = weatherFloat,
                                )
                            } else {
                                false
                            }
                            val gpuActiveThisFrame = drewOpaqueGpu || drewTranslucentGpu

                            // Soft feathered fallback circadian dawn/golden/midnight wash on API 28-32 / software fallback
                            if (!gpuActiveThisFrame && (dayWarmth > 0.05f || nightDepth > 0.15f)) {
                                if (dayWarmth > 0.05f) {
                                    dynamicBrushes.circadianWarmthBrush?.let { warmBrush ->
                                        drawRect(
                                            brush = warmBrush,
                                            size = size,
                                            alpha = (dayWarmth * intensityScale).coerceIn(0f, 1f),
                                        )
                                    }
                                }
                                if (nightDepth > 0.15f && !palette.isLight) {
                                    drawRect(
                                        color = Color(0xFF0A1024).copy(alpha = (nightDepth * 0.12f).coerceAtMost(0.14f)),
                                        size = size,
                                    )
                                }
                            }

                            // Crisp foreground particle bursts (and full fallback bursts on API 28-32 / Robolectric)
                            if (burst > 0.02f) {
                                drawWorldReactionBurst(
                                    style = dynamicStyle,
                                    palette = palette,
                                    burst = burst,
                                    touchFrac = touchFrac,
                                    previewMode = previewMode,
                                    scratch = scratch,
                                    hasGpuShader = hasGpuShader,
                                )
                            }
                        }
                    },
            )
        }
    }
}

/**
 * Zero-guilt Living Sanctuary evolution: trailing 14-day training consistency and 30-day PRs
 * quietly enrich the active world (golden PR constellation stars in Starfield, warm shore lanterns
 * & fireflies in Kyoto Sakura, cozy second cabin in Aurora Fjord, bioluminescent bloom in Abyssal,
 * warm neon skyline accents in Tokyo Rain) with zero allocations per frame.
 */
private fun DrawScope.drawWorldSanctuaryEvolution(
    style: AmbientThemeStyle,
    elapsedSec: Double,
    recentWorkoutDays14d: Int,
    recentPrCount30d: Int,
    intensity: Float,
) {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val activityNorm = (recentWorkoutDays14d / 8f).coerceIn(0f, 1f)
    when (style) {
        AmbientThemeStyle.STARFIELD -> {
            // Each recent PR (up to 10) pins a persistent twinkling golden star in the observatory sky!
            val count = recentPrCount30d.coerceIn(0, 10)
            for (i in 0 until count) {
                val sx = w * (0.10f + hash01(i + 41, 7) * 0.80f)
                val sy = h * (0.56f + hash01(i + 19, 13) * 0.16f)
                val tw = 0.55f + 0.45f * kotlin.math.sin(elapsedSec * (1.8 + i * 0.25) + i).toFloat()
                val r = (1.8f + (i % 2) * 0.8f) * density
                drawCircle(Color(0xFFFFE58A).copy(alpha = (0.28f * tw * intensity).coerceAtMost(0.42f)), radius = r * 2.4f, center = Offset(sx, sy))
                drawCircle(Color(0xFFFFF4C2).copy(alpha = (0.85f * tw * intensity).coerceAtMost(0.95f)), radius = r, center = Offset(sx, sy))
            }
        }
        AmbientThemeStyle.SAKURA -> {
            // Warm glowing fireflies & shore lanterns increase gently with weekly training rhythm!
            val fireflies = (recentWorkoutDays14d / 2).coerceIn(1, 5)
            for (i in 0 until fireflies) {
                val fx = w * (0.16f + hash01(i + 5, 23) * 0.68f) + kotlin.math.sin(elapsedSec * (0.9 + i * 0.15) + i).toFloat() * 14f * density
                val fy = h * (0.72f + hash01(i + 9, 31) * 0.14f) + kotlin.math.cos(elapsedSec * (1.1 + i * 0.1) + i).toFloat() * 6f * density
                val pulse = 0.45f + 0.55f * kotlin.math.sin(elapsedSec * 2.4 + i * 1.7).toFloat()
                drawCircle(Color(0xFFFFD884).copy(alpha = 0.24f * pulse * intensity), radius = 5.5f * density, center = Offset(fx, fy))
                drawCircle(Color(0xFFFFF2C2).copy(alpha = 0.78f * pulse * intensity), radius = 1.6f * density, center = Offset(fx, fy))
            }
        }
        AmbientThemeStyle.AURORA_FJORD -> {
            // Second cozy warm fjord cabin lights up across the glacial shore once 3+ sessions logged!
            if (recentWorkoutDays14d >= 3) {
                val cx = w * 0.78f
                val cy = h * 0.768f
                val flicker = 0.84f + 0.16f * kotlin.math.sin(elapsedSec * 2.1).toFloat()
                drawCircle(Color(0xFFFFC96E).copy(alpha = 0.22f * flicker * intensity), radius = 9f * density, center = Offset(cx, cy))
                drawRect(Color(0xFFFFDF94).copy(alpha = 0.88f * flicker), Offset(cx - 2.2f * density, cy - 2f * density), Size(4.4f * density, 3.6f * density))
            }
        }
        AmbientThemeStyle.ABYSSAL_DRIFT -> {
            // Extra drifting bioluminescent plankton motes scaled by recent training days
            val motes = (recentWorkoutDays14d).coerceIn(1, 6)
            for (i in 0 until motes) {
                val mx = w * (0.12f + hash01(i + 71, 3) * 0.76f)
                val my = h * (0.64f + hash01(i + 13, 19) * 0.24f) - ((elapsedSec * 4.0 + i * 17.0) % 28.0).toFloat() * density
                val a = (0.35f + 0.40f * activityNorm) * intensity
                drawCircle(Color(0xFF66FFF0).copy(alpha = a.coerceAtMost(0.75f)), radius = 1.6f * density, center = Offset(mx, my))
            }
        }
        AmbientThemeStyle.TOKYO_RAIN -> {
            // Subtle warm amber rooftop beacon glows softly on active training weeks
            if (recentWorkoutDays14d >= 2) {
                val bx = w * 0.82f
                val by = h * 0.675f
                val pulse = 0.55f + 0.45f * kotlin.math.sin(elapsedSec * 1.9).toFloat()
                drawCircle(Color(0xFFFF6E9C).copy(alpha = 0.22f * pulse * intensity), radius = 8f * density, center = Offset(bx, by))
                drawCircle(Color(0xFFFFB4CC).copy(alpha = 0.78f * pulse), radius = 1.8f * density, center = Offset(bx, by))
            }
        }
        else -> Unit
    }
}

private fun DrawScope.drawWorldReactionBurst(
    style: AmbientThemeStyle,
    palette: RepsPalette,
    burst: Float,
    touchFrac: Offset,
    previewMode: Boolean,
    scratch: DynamicSceneScratch,
    hasGpuShader: Boolean = false,
) {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val prog = 1f - burst
    when (style) {
        AmbientThemeStyle.TOKYO_RAIN -> {
            if (hasGpuShader) return
            // Brief distant silent skyline heat lightning illuminating upper rain mist
            val horizonY = if (previewMode) h * 0.64f else h * 0.75f
            drawRect(
                color = Color(0xFFB8DEFF).copy(alpha = (burst * 0.16f).coerceAtMost(0.20f)),
                topLeft = Offset(0f, if (previewMode) 0f else h * 0.44f),
                size = Size(w, (horizonY - (if (previewMode) 0f else h * 0.44f)).coerceAtLeast(1f)),
            )
        }
        AmbientThemeStyle.STARFIELD -> {
            // Twin golden PR meteors streaking across the observatory valley!
            val baseY = if (previewMode) h * 0.24f else h * 0.60f
            for (m in 0 until 2) {
                val sx = w * (0.18f + m * 0.24f) + prog * w * 0.44f
                val sy = baseY + m * h * 0.035f + prog * h * 0.09f
                drawLine(
                    color = Color(0xFFFFE59A).copy(alpha = (burst * 0.92f).coerceAtMost(0.95f)),
                    start = Offset(sx - 34f * density, sy - 9f * density),
                    end = Offset(sx, sy),
                    strokeWidth = 2.0f * density,
                    cap = StrokeCap.Round,
                )
            }
        }
        AmbientThemeStyle.ABYSSAL_DRIFT -> {
            if (hasGpuShader) return
            // Expanding bioluminescent cyan-gold pulse ring from tap/center
            val cx = w * touchFrac.x
            val cy = if (previewMode) h * 0.50f else h * touchFrac.y.coerceIn(0.48f, 0.84f)
            val rad = (18f + prog * w * 0.55f) * (if (previewMode) 0.55f else 1f)
            drawCircle(
                color = Color(0xFF54F5E6).copy(alpha = (burst * 0.58f).coerceAtMost(0.68f)),
                radius = rad,
                center = Offset(cx, cy),
                style = scratch.foamStroke,
            )
        }
        AmbientThemeStyle.SYNTHWAVE -> {
            if (hasGpuShader) return
            // Sunlit horizon warp flare
            val horizonY = if (previewMode) h * 0.58f else h * 0.74f
            drawLine(
                color = Color(0xFFFFE58A).copy(alpha = (burst * 0.75f).coerceAtMost(0.85f)),
                start = Offset(0f, horizonY),
                end = Offset(w, horizonY),
                strokeWidth = (3f + burst * 6f) * density,
            )
        }
        AmbientThemeStyle.SAKURA -> {
            // Golden moonlit petal sparkle gust sweeping across the garden
            for (k in 0 until 6) {
                val px = w * (0.86f - prog * 0.76f - k * 0.07f)
                val py = (if (previewMode) h * 0.30f else h * 0.62f) + (k % 3) * 18f * density + prog * 30f * density
                drawCircle(
                    color = Color(0xFFFFE29A).copy(alpha = (burst * 0.78f).coerceAtMost(0.85f)),
                    radius = (2.0f + (k % 2) * 1.1f) * density,
                    center = Offset(((px % w) + w) % w, py),
                )
            }
        }
        AmbientThemeStyle.SUNLIT_DUNES -> {
            if (hasGpuShader) return
            val sunCenter = Offset(w * 0.76f, if (previewMode) h * 0.30f else h * 0.625f)
            drawCircle(
                color = Color(0xFFFFF4CC).copy(alpha = (burst * 0.32f).coerceAtMost(0.40f)),
                radius = w * (0.08f + prog * 0.14f),
                center = sunCenter,
                style = scratch.foamStroke,
            )
        }
        AmbientThemeStyle.AERIAL_TIDE -> {
            if (hasGpuShader) return
            // Sparkling foam glint wave
            val sy = if (previewMode) h * 0.58f else h * 0.72f
            drawLine(
                color = Color.White.copy(alpha = (burst * 0.65f).coerceAtMost(0.75f)),
                start = Offset(0f, sy + h * 0.12f),
                end = Offset(w, sy - h * 0.08f),
                strokeWidth = (2.5f + burst * 3f) * density,
                cap = StrokeCap.Round,
            )
        }
        AmbientThemeStyle.AURORA_FJORD, AmbientThemeStyle.LIQUID_PRISM,
        AmbientThemeStyle.SUNLIGHT, AmbientThemeStyle.NONE -> Unit
    }
}

internal data class DynamicWorldBrushes(
    val lanternGlow: Brush? = null,
    val lampCone: Brush? = null,
    val jellyCyanHalo: Brush? = null,
    val jellyVioletHalo: Brush? = null,
    val horizonFog: Brush? = null,
    val abyssalRayBrush: Brush? = null,
    val sessionWashBrush: Brush? = null,
    val circadianWarmthBrush: Brush? = null,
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
    val circadianWarmth = Brush.verticalGradient(
        0.0f to Color.Transparent,
        0.38f to Color.Transparent,
        0.72f to Color(0xFFFF9E56).copy(alpha = 0.12f),
        1.0f to Color(0xFFFF8242).copy(alpha = 0.08f),
        startY = 0f,
        endY = h,
    )
    val washTint = when (style) {
        AmbientThemeStyle.SUNLIT_DUNES -> Color(0xFFE06E3A).copy(alpha = 0.10f * intensity)
        AmbientThemeStyle.SAKURA -> Color(0xFFFF88B8).copy(alpha = 0.07f * intensity)
        AmbientThemeStyle.STARFIELD, AmbientThemeStyle.AURORA_FJORD -> Color(0xFF5D7AFF).copy(alpha = 0.07f * intensity)
        AmbientThemeStyle.AERIAL_TIDE -> Color(0xFFFFD88A).copy(alpha = 0.06f * intensity)
        else -> null
    }
    // Smooth feathered gradient so session-arc tint NEVER produces a hard horizontal seam at 45% height!
    val sessionWash = washTint?.let { tint ->
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.40f to Color.Transparent,
            0.78f to tint,
            1.0f to tint.copy(alpha = tint.alpha * 0.85f),
            startY = 0f,
            endY = h,
        )
    }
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
                sessionWashBrush = sessionWash,
                circadianWarmthBrush = circadianWarmth,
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
                circadianWarmthBrush = circadianWarmth,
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
                circadianWarmthBrush = circadianWarmth,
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
            circadianWarmthBrush = circadianWarmth,
        )
        else -> DynamicWorldBrushes(sessionWashBrush = sessionWash, circadianWarmthBrush = circadianWarmth)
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
    AmbientThemeStyle.AURORA_FJORD -> buildAuroraFjordStaticCache(palette, size, density, previewMode, intensity)
    AmbientThemeStyle.LIQUID_PRISM -> buildLiquidPrismStaticCache(palette, size, density, previewMode, intensity)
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
