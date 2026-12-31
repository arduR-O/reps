package com.cutstepssync.ui.theme

import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.InfiniteAnimationPolicy
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class ParticleSeed(
    val xFrac: Float,
    val yFrac: Float,
    val sizeDp: Float,
    val speed: Float,
    val phaseOffset: Float,
    val swayAmpDp: Float,
    val primaryTint: Boolean,
    val tier: Int = 0,
)

private data class AnchorSpec(
    val xFrac: Float,
    val yFrac: Float,
    val param: Float,
)

private val SAKURA_SEEDS = List(30) { i ->
    ParticleSeed(
        xFrac = ((i * 37 + 11) % 94) / 100f + 0.03f,
        yFrac = ((i * 53 + 7) % 100) / 100f,
        sizeDp = 5.4f + (i % 4) * 1.7f,
        speed = 0.55f + (i % 4) * 0.22f,
        phaseOffset = (i * 0.137f) % 1f,
        swayAmpDp = 12f + (i % 4) * 5.5f,
        primaryTint = i % 3 != 0,
        tier = i % 3,
    )
}

private val SAKURA_BOKEH = listOf(
    AnchorSpec(0.14f, 0.78f, 26f),
    AnchorSpec(0.84f, 0.84f, 34f),
    AnchorSpec(0.62f, 0.72f, 18f),
    AnchorSpec(0.35f, 0.88f, 20f),
)

private val EMBER_SEEDS = List(38) { i ->
    ParticleSeed(
        xFrac = ((i * 41 + 7) % 92) / 100f + 0.04f,
        yFrac = ((i * 61 + 13) % 100) / 100f,
        sizeDp = 1.4f + (i % 4) * 0.65f,
        speed = 0.70f + (i % 4) * 0.28f,
        phaseOffset = (i * 0.097f) % 1f,
        swayAmpDp = 6f + (i % 3) * 4.5f,
        primaryTint = i % 2 == 0,
        tier = i % 3,
    )
}

private val STAR_SEEDS = List(92) { i ->
    ParticleSeed(
        xFrac = ((i * 37 + 7) % 97) / 101f + 0.02f,
        yFrac = ((i * 59 + 13) % 89) / 93f + 0.03f,
        sizeDp = when {
            i % 13 == 0 -> 2.15f
            i % 4 == 0 -> 1.4f
            else -> 0.85f
        },
        speed = 1f + (i % 3),
        phaseOffset = (i * 0.173f) % 1f,
        swayAmpDp = 0f,
        primaryTint = i % 5 != 0,
        tier = when {
            i % 13 == 0 -> 2
            i % 4 == 0 -> 1
            else -> 0
        },
    )
}

private val SYNTHWAVE_STARS = listOf(
    AnchorSpec(0.12f, 0.56f, 1.35f),
    AnchorSpec(0.23f, 0.63f, 1.05f),
    AnchorSpec(0.34f, 0.53f, 1.15f),
    AnchorSpec(0.70f, 0.54f, 1.15f),
    AnchorSpec(0.82f, 0.58f, 1.45f),
    AnchorSpec(0.90f, 0.65f, 1.0f),
    AnchorSpec(0.18f, 0.50f, 0.9f),
    AnchorSpec(0.77f, 0.63f, 1.0f),
)

private val RAIN_SEEDS = List(48) { i ->
    ParticleSeed(
        xFrac = ((i * 37 + 13) % 97) / 101f + 0.02f,
        yFrac = ((i * 53 + 5) % 89) / 93f + 0.02f,
        sizeDp = 15f + (i % 3) * 9f,
        speed = 1.6f + (i % 3) * 0.7f,
        phaseOffset = (i * 0.137f) % 1f,
        swayAmpDp = 0f,
        primaryTint = i % 3 != 0,
        tier = i % 3,
    )
}

private val TOKYO_RIPPLES = listOf(
    AnchorSpec(0.20f, 0.79f, 0.14f),
    AnchorSpec(0.62f, 0.83f, 0.42f),
    AnchorSpec(0.82f, 0.78f, 0.68f),
    AnchorSpec(0.39f, 0.85f, 0.88f),
)

private val TOKYO_BOKEH = listOf(
    AnchorSpec(0.16f, 0.64f, 22f),
    AnchorSpec(0.80f, 0.68f, 28f),
    AnchorSpec(0.48f, 0.73f, 18f),
)

private val ASCII_GLYPHS = listOf("·", ":", "-", "=", "+", "*")

private const val CYCLE_DURATION_NS = 24_000_000_000L

/**
 * Frame-paced infinite clock shared by ambient theme backdrops and gym companions.
 *
 * Sleeps between ticks (`delay(frameStepMs)`) instead of polling Choreographer at 120Hz so
 * Android 15 LTPO OLED panels drop refresh rate cleanly during long gym sessions, while
 * honoring Compose's `InfiniteAnimationPolicy` so UI tests and Roborazzi snapshots idle instantly.
 */
internal suspend fun runPacedAmbientClock(
    frameStepMs: Long,
    cycleDurationNs: Long,
    initialPhase: Float,
    onPhase: (Float) -> Unit,
) {
    if (currentCoroutineContext()[InfiniteAnimationPolicy] != null) {
        onPhase(initialPhase)
        return
    }
    var startNanos = -1L
    while (currentCoroutineContext().isActive) {
        withFrameNanos { now ->
            if (startNanos < 0L) {
                startNanos = now
            }
            val elapsed = (now - startNanos).coerceAtLeast(0L) % cycleDurationNs
            onPhase((initialPhase + elapsed.toFloat() / cycleDurationNs.toFloat()) % 1f)
        }
        delay(frameStepMs)
    }
}

/** Read Android's system Reduce Motion flag once per lifecycle resume (hoisted at app root). */
@Composable
fun rememberSystemReduceMotion(): Boolean {
    val context = LocalContext.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return remember(context, lifecycleState == Lifecycle.State.RESUMED) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

/**
 * Battery-friendly, zero-allocation generative-art ambient backdrop rendered behind app content.
 *
 * - Uses frame-paced `withFrameNanos` instead of unthrottled 120Hz clocks (`24fps` Subtle,
 *   `32fps` Vivid, `12fps` ASCII, static `0fps` on Daylight Paper) so Android 15 LTPO OLED
 *   panels step down refresh rate cleanly during 90-minute gym sessions.
 * - Pre-allocates all brushes, strokes, and monospace glyph layouts inside `drawWithCache` and
 *   uses `path.rewind()` so steady-state drawing produces zero GC churn.
 * - `ThemeMotionLevel.OFF` ("Still") renders a composed static postcard frame identically in
 *   both the live app and Theme Studio preview.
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

    val phaseState = remember(style) { mutableFloatStateOf(0.31f) }
    LaunchedEffect(animate, style, motionLevel) {
        if (!animate) {
            phaseState.floatValue = 0.31f
            return@LaunchedEffect
        }
        val frameStepMs = when {
            style == AmbientThemeStyle.ASCII -> 83L // ~12fps terminal shader cadence
            motionLevel == ThemeMotionLevel.VIVID -> 31L // ~32fps fluid vivid drift
            else -> 42L // ~24fps calm cinema drift
        }
        runPacedAmbientClock(
            frameStepMs = frameStepMs,
            cycleDurationNs = CYCLE_DURATION_NS,
            initialPhase = 0.31f,
            onPhase = { phaseState.floatValue = it },
        )
    }

    val isVivid = motionLevel == ThemeMotionLevel.VIVID
    val intensityScale = when {
        previewMode -> if (isVivid) 1.38f else 1.16f
        motionLevel == ThemeMotionLevel.OFF -> 0.90f
        isVivid -> 1.38f
        else -> 1.02f
    }

    val textMeasurer = rememberTextMeasurer()
    val asciiFontSize = if (previewMode) 8.sp else 11.5.sp
    val asciiPrimaryLayouts = remember(style, palette.ambientPrimary, asciiFontSize) {
        if (style != AmbientThemeStyle.ASCII) {
            emptyList()
        } else {
            ASCII_GLYPHS.mapIndexed { idx, glyph ->
                val a = (0.22f + idx * 0.095f).coerceAtMost(0.72f)
                textMeasurer.measure(
                    text = glyph,
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (idx >= 3) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = asciiFontSize,
                        color = palette.ambientPrimary.copy(alpha = a),
                    ),
                )
            }
        }
    }

    Box(
        modifier = modifier
            .then(if (animate) Modifier.graphicsLayer { } else Modifier)
            .drawWithCache {
                val reusablePath = Path()
                val topSafeY = if (previewMode) 0f else 54f * density

                // Pre-allocated strokes (zero per-frame heap churn)
                val topoMajorStroke = Stroke(width = 1.2f * density)
                val topoMinorStroke = Stroke(width = 0.8f * density)
                val rippleOuterStroke = Stroke(width = 1.0f * density)
                val rippleInnerStroke = Stroke(width = 0.72f * density)
                val ripplePreviewStroke = Stroke(width = 0.85f * density)

                val topAtmosphereBrush = when (style) {
                    AmbientThemeStyle.SAKURA -> Brush.verticalGradient(
                        colors = listOf(
                            palette.ambientPrimary.copy(alpha = (0.14f * intensityScale).coerceAtMost(0.24f)),
                            palette.ambientSecondary.copy(alpha = (0.045f * intensityScale).coerceAtMost(0.10f)),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = if (previewMode) size.height else size.height * 0.44f,
                    )
                    AmbientThemeStyle.EMBER -> Brush.verticalGradient(
                        colors = listOf(
                            palette.ambientPrimary.copy(alpha = (0.08f * intensityScale).coerceAtMost(0.15f)),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = if (previewMode) size.height * 0.45f else size.height * 0.28f,
                    )
                    AmbientThemeStyle.STARFIELD -> Brush.linearGradient(
                        colors = listOf(
                            palette.ambientSecondary.copy(alpha = (0.18f * intensityScale).coerceAtMost(0.28f)),
                            Color(0xFF4C3399).copy(alpha = (0.10f * intensityScale).coerceAtMost(0.18f)),
                            Color.Transparent,
                            palette.ambientSecondary.copy(alpha = (0.15f * intensityScale).coerceAtMost(0.24f)),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height),
                    )
                    AmbientThemeStyle.SYNTHWAVE -> Brush.verticalGradient(
                        colors = listOf(
                            palette.ambientSecondary.copy(alpha = (0.15f * intensityScale).coerceAtMost(0.24f)),
                            Color(0xFF28124D).copy(alpha = (0.12f * intensityScale).coerceAtMost(0.20f)),
                            palette.ambientPrimary.copy(alpha = (0.18f * intensityScale).coerceAtMost(0.28f)),
                        ),
                        startY = 0f,
                        endY = size.height,
                    )
                    AmbientThemeStyle.TOKYO_RAIN -> Brush.verticalGradient(
                        colors = listOf(
                            palette.ambientPrimary.copy(alpha = (0.11f * intensityScale).coerceAtMost(0.19f)),
                            Color.Transparent,
                            palette.ambientSecondary.copy(alpha = (0.055f * intensityScale).coerceAtMost(0.10f)),
                            palette.ambientSecondary.copy(alpha = (0.13f * intensityScale).coerceAtMost(0.21f)),
                        ),
                        startY = 0f,
                        endY = size.height,
                    )
                    AmbientThemeStyle.ASCII -> Brush.radialGradient(
                        colors = listOf(
                            palette.ambientPrimary.copy(alpha = (0.13f * intensityScale).coerceAtMost(0.22f)),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.78f),
                        radius = size.width * 0.90f,
                    )
                    AmbientThemeStyle.TOPO -> Brush.radialGradient(
                        colors = listOf(
                            palette.ambientPrimary.copy(alpha = (0.10f * intensityScale).coerceAtMost(0.17f)),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.80f, size.height * 0.80f),
                        radius = size.width * 0.85f,
                    )
                    AmbientThemeStyle.SUNLIGHT -> Brush.radialGradient(
                        colors = listOf(
                            palette.ambientPrimary.copy(alpha = (0.14f * intensityScale).coerceAtMost(0.20f)),
                            palette.ambientSecondary.copy(alpha = (0.05f * intensityScale).coerceAtMost(0.09f)),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.88f, size.height * 0.04f),
                        radius = size.width * 1.05f,
                    )
                    else -> null
                }

                val bottomAtmosphereBrush = when (style) {
                    AmbientThemeStyle.SAKURA -> Brush.radialGradient(
                        colors = listOf(
                            palette.ambientPrimary.copy(alpha = (0.12f * intensityScale).coerceAtMost(0.21f)),
                            palette.ambientSecondary.copy(alpha = (0.045f * intensityScale).coerceAtMost(0.09f)),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.82f, size.height * 0.88f),
                        radius = size.width * 0.82f,
                    )
                    AmbientThemeStyle.EMBER -> Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            palette.ambientPrimary.copy(alpha = (0.13f * intensityScale).coerceAtMost(0.24f)),
                            palette.prAccent.copy(alpha = (0.26f * intensityScale).coerceAtMost(0.40f)),
                        ),
                        startY = if (previewMode) 0f else size.height * 0.52f,
                        endY = size.height,
                    )
                    AmbientThemeStyle.AURORA -> Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            palette.ambientSecondary.copy(alpha = (0.08f * intensityScale).coerceAtMost(0.14f)),
                            palette.ambientPrimary.copy(alpha = (0.11f * intensityScale).coerceAtMost(0.19f)),
                        ),
                        startY = size.height * 0.58f,
                        endY = size.height,
                    )
                    AmbientThemeStyle.STARFIELD -> Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF4F46E5).copy(alpha = (0.15f * intensityScale).coerceAtMost(0.24f)),
                            Color(0xFF7C3AED).copy(alpha = (0.06f * intensityScale).coerceAtMost(0.11f)),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.72f, size.height * 0.76f),
                        radius = size.width * 0.78f,
                    )
                    AmbientThemeStyle.SUNLIGHT -> Brush.radialGradient(
                        colors = listOf(
                            palette.ambientPrimary.copy(alpha = (0.09f * intensityScale).coerceAtMost(0.14f)),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.14f, size.height * 0.88f),
                        radius = size.width * 0.76f,
                    )
                    else -> null
                }

                val auroraUpperBrushes = if (style == AmbientThemeStyle.AURORA) {
                    val bandH = if (previewMode) size.height * 0.96f else size.height * 0.48f
                    List(3) { layer ->
                        val color = when (layer) {
                            0 -> palette.ambientPrimary
                            1 -> palette.ambientSecondary
                            else -> palette.gain
                        }
                        val a = ((0.16f - layer * 0.025f) * intensityScale).coerceAtMost(0.30f)
                        Brush.verticalGradient(
                            colors = listOf(
                                color.copy(alpha = a),
                                color.copy(alpha = a * 0.52f),
                                Color.Transparent,
                            ),
                            startY = 0f,
                            endY = bandH,
                        )
                    }
                } else {
                    emptyList()
                }

                val auroraLowerBrushes = if (style == AmbientThemeStyle.AURORA && !previewMode) {
                    listOf(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                palette.ambientPrimary.copy(alpha = (0.14f * intensityScale).coerceAtMost(0.24f)),
                                palette.ambientPrimary.copy(alpha = (0.05f * intensityScale).coerceAtMost(0.10f)),
                                Color.Transparent,
                            ),
                            startY = size.height * 0.60f,
                            endY = size.height * 0.96f,
                        ),
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                palette.ambientSecondary.copy(alpha = (0.14f * intensityScale).coerceAtMost(0.23f)),
                                palette.ambientSecondary.copy(alpha = (0.04f * intensityScale).coerceAtMost(0.09f)),
                                Color.Transparent,
                            ),
                            startY = size.height * 0.66f,
                            endY = size.height * 0.98f,
                        ),
                    )
                } else {
                    emptyList()
                }

                val synthHorizonY = if (previewMode) size.height * 0.62f else size.height * 0.72f
                val synthSunRadius = if (previewMode) size.height * 0.34f else size.width * 0.25f
                val synthSunBrush = if (style == AmbientThemeStyle.SYNTHWAVE) {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFE57F).copy(alpha = (0.64f * intensityScale).coerceAtMost(0.84f)),
                            Color(0xFFFF7A59).copy(alpha = (0.56f * intensityScale).coerceAtMost(0.74f)),
                            palette.ambientPrimary.copy(alpha = (0.44f * intensityScale).coerceAtMost(0.62f)),
                        ),
                        startY = synthHorizonY - synthSunRadius,
                        endY = synthHorizonY,
                    )
                } else {
                    null
                }
                val synthSolarHaloBrush = if (style == AmbientThemeStyle.SYNTHWAVE) {
                    Brush.radialGradient(
                        colors = listOf(
                            palette.ambientPrimary.copy(alpha = (0.30f * intensityScale).coerceAtMost(0.44f)),
                            palette.prAccent.copy(alpha = (0.14f * intensityScale).coerceAtMost(0.22f)),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.50f, synthHorizonY - synthSunRadius * 0.12f),
                        radius = synthSunRadius * 2.15f,
                    )
                } else {
                    null
                }

                val topoCenters = if (style == AmbientThemeStyle.TOPO) {
                    if (previewMode) {
                        listOf(Offset(size.width * 0.78f, size.height * 0.65f))
                    } else {
                        listOf(
                            Offset(size.width * 0.86f, size.height * 0.82f),
                            Offset(size.width * 0.12f, size.height * 0.64f),
                        )
                    }
                } else {
                    emptyList()
                }

                onDrawBehind {
                    val phase = phaseState.value
                    when (style) {
                        AmbientThemeStyle.SAKURA -> drawSakuraScene(
                            palette = palette,
                            phase = phase,
                            intensity = intensityScale,
                            isVivid = isVivid,
                            previewMode = previewMode,
                            topSafeY = topSafeY,
                            topWash = topAtmosphereBrush,
                            bottomGlow = bottomAtmosphereBrush,
                            petalPath = reusablePath,
                        )
                        AmbientThemeStyle.AURORA -> drawAuroraScene(
                            palette = palette,
                            phase = phase,
                            intensity = intensityScale,
                            previewMode = previewMode,
                            upperBrushes = auroraUpperBrushes,
                            lowerBrushes = auroraLowerBrushes,
                            bottomWash = bottomAtmosphereBrush,
                            path = reusablePath,
                        )
                        AmbientThemeStyle.ASCII -> drawAsciiWaveScene(
                            palette = palette,
                            phase = phase,
                            intensity = intensityScale,
                            previewMode = previewMode,
                            topSafeY = topSafeY,
                            washBrush = topAtmosphereBrush,
                            glyphLayouts = asciiPrimaryLayouts,
                        )
                        AmbientThemeStyle.SYNTHWAVE -> drawSynthwaveScene(
                            palette = palette,
                            phase = phase,
                            intensity = intensityScale,
                            previewMode = previewMode,
                            horizonY = synthHorizonY,
                            sunRadius = synthSunRadius,
                            skyBrush = topAtmosphereBrush,
                            solarHaloBrush = synthSolarHaloBrush,
                            sunBrush = synthSunBrush,
                        )
                        AmbientThemeStyle.TOPO -> drawTopoContourScene(
                            palette = palette,
                            phase = phase,
                            intensity = intensityScale,
                            previewMode = previewMode,
                            topSafeY = topSafeY,
                            washBrush = topAtmosphereBrush,
                            centers = topoCenters,
                            majorStroke = topoMajorStroke,
                            minorStroke = topoMinorStroke,
                            path = reusablePath,
                        )
                        AmbientThemeStyle.TOKYO_RAIN -> drawTokyoRainScene(
                            palette = palette,
                            phase = phase,
                            intensity = intensityScale,
                            isVivid = isVivid,
                            previewMode = previewMode,
                            topSafeY = topSafeY,
                            washBrush = topAtmosphereBrush,
                            outerRippleStroke = rippleOuterStroke,
                            innerRippleStroke = rippleInnerStroke,
                            previewRippleStroke = ripplePreviewStroke,
                        )
                        AmbientThemeStyle.EMBER -> drawEmberScene(
                            palette = palette,
                            phase = phase,
                            intensity = intensityScale,
                            isVivid = isVivid,
                            previewMode = previewMode,
                            topSafeY = topSafeY,
                            topWash = topAtmosphereBrush,
                            bottomGlow = bottomAtmosphereBrush,
                        )
                        AmbientThemeStyle.STARFIELD -> drawStarfieldScene(
                            palette = palette,
                            phase = phase,
                            intensity = intensityScale,
                            isVivid = isVivid,
                            previewMode = previewMode,
                            topSafeY = topSafeY,
                            nebulaBrush = topAtmosphereBrush,
                            lowerNebulaBrush = bottomAtmosphereBrush,
                        )
                        AmbientThemeStyle.SUNLIGHT -> drawSunlightPaperScene(
                            topWash = topAtmosphereBrush,
                            bottomWash = bottomAtmosphereBrush,
                        )
                        AmbientThemeStyle.NONE -> Unit
                    }
                }
            },
    )
}

/**
 * Quiet reading-zone attenuation: dims particles gently across the upper-center input & card
 * header zone on live screens so zero petals, raindrops, or sparks obscure text or borders.
 */
private fun DrawScope.readingZoneAttenuation(x: Float, y: Float, previewMode: Boolean): Float {
    if (previewMode) return 1f
    val yMin = 50f * density
    val yMax = 290f * density
    if (y !in yMin..yMax) return 1f
    val xFrac = x / size.width.coerceAtLeast(1f)
    return if (xFrac in 0.08f..0.92f) 0.12f else 0.55f
}

private fun DrawScope.drawSakuraScene(
    palette: RepsPalette,
    phase: Float,
    intensity: Float,
    isVivid: Boolean,
    previewMode: Boolean,
    topSafeY: Float,
    topWash: Brush?,
    bottomGlow: Brush?,
    petalPath: Path,
) {
    if (topWash != null) drawRect(brush = topWash, size = size)
    if (bottomGlow != null) drawRect(brush = bottomGlow, size = size)

    // Soft dreamy bokeh orbs in quiet open lower canvas (matches Theme Studio thumbnail faithfully)
    for (idx in SAKURA_BOKEH.indices) {
        val spec = SAKURA_BOKEH[idx]
        val drift = sin((phase * 2.0 * PI + idx * 2.1)).toFloat() * 8f * density
        val radiusPx = spec.param * density * (if (previewMode) 0.48f else 1f)
        drawCircle(
            color = palette.ambientPrimary.copy(alpha = (0.068f * intensity).coerceAtMost(0.13f)),
            radius = radiusPx,
            center = Offset(size.width * spec.xFrac + drift, size.height * spec.yFrac),
        )
    }

    // Multi-depth 3D-fluttering notched cherry blossoms drifting organically across the frame
    val activeCount = if (isVivid || previewMode) SAKURA_SEEDS.size else 18
    val wrapMargin = 20f * density
    val spanX = size.width + wrapMargin * 2f

    clipRect(left = 0f, top = topSafeY, right = size.width, bottom = size.height) {
        for (i in 0 until activeCount) {
            val seed = SAKURA_SEEDS[i]
            val progress = (phase * seed.speed + seed.phaseOffset) % 1f
            val travelH = (size.height - topSafeY).coerceAtLeast(1f)
            val y = topSafeY - 12f * density + progress * (travelH + 24f * density)
            val swayPx = sin((progress * 2.0 * PI + seed.phaseOffset * 6.0)).toFloat() * seed.swayAmpDp * density
            val driftX = progress * size.width * 0.24f + swayPx
            val x = ((seed.xFrac * size.width + driftX) % spanX + spanX) % spanX - wrapMargin
            val edgeFade = when {
                progress < 0.10f -> progress / 0.10f
                progress > 0.86f -> (1f - progress) / 0.14f
                else -> 1f
            }.coerceIn(0f, 1f)
            val zoneAtten = readingZoneAttenuation(x, y, previewMode)
            val baseAlpha = when (seed.tier) {
                2 -> 0.46f
                1 -> 0.34f
                else -> 0.22f
            }
            val alpha = (baseAlpha * intensity * edgeFade * zoneAtten).coerceAtMost(0.60f)
            if (alpha < 0.02f) continue

            val len = seed.sizeDp * density * (if (previewMode) 0.72f else 1f)
            val flutter = 0.55f + 0.45f * abs(cos((progress * 4.0 * PI + seed.phaseOffset * 8.0)).toFloat())
            val halfW = len * 0.44f * flutter
            val angle = (progress * 200f + seed.phaseOffset * 360f) % 360f
            val color = (if (seed.primaryTint) palette.ambientPrimary else palette.ambientSecondary).copy(alpha = alpha)

            petalPath.rewind()
            petalPath.moveTo(x, y + len * 0.48f)
            petalPath.cubicTo(
                x - halfW * 1.25f, y + len * 0.10f,
                x - halfW * 1.15f, y - len * 0.45f,
                x - halfW * 0.28f, y - len * 0.50f,
            )
            petalPath.lineTo(x, y - len * 0.26f)
            petalPath.lineTo(x + halfW * 0.28f, y - len * 0.50f)
            petalPath.cubicTo(
                x + halfW * 1.15f, y - len * 0.45f,
                x + halfW * 1.25f, y + len * 0.10f,
                x, y + len * 0.48f,
            )
            petalPath.close()

            rotate(degrees = angle, pivot = Offset(x, y)) {
                drawPath(path = petalPath, color = color)
            }
        }
    }
}

/**
 * Feathered translucent northern-light curtains undulating across both upper sky and lower horizon
 * reflection, with soft scattered arctic stars (zero opaque hill shapes or harsh barcode stripes).
 */
private fun DrawScope.drawAuroraScene(
    palette: RepsPalette,
    phase: Float,
    intensity: Float,
    previewMode: Boolean,
    upperBrushes: List<Brush>,
    lowerBrushes: List<Brush>,
    bottomWash: Brush?,
    path: Path,
) {
    if (bottomWash != null) drawRect(brush = bottomWash, size = size)

    val bandHeight = if (previewMode) size.height * 0.96f else size.height * 0.48f
    val theta = phase * 2f * PI.toFloat()

    // Crisp scattered arctic stars
    val starCount = if (previewMode) 12 else 28
    for (i in 0 until starCount) {
        val seed = STAR_SEEDS[i]
        val twinkle = 0.42f + 0.58f * sin(2.0 * PI * (phase * 2f + seed.phaseOffset)).toFloat()
        val sx = seed.xFrac * size.width
        val sy = ((seed.yFrac * 0.88f + (i % 5) * 0.023f) % 0.90f + 0.05f) * size.height
        val atten = readingZoneAttenuation(sx, sy, previewMode)
        drawCircle(
            color = palette.textPrimary.copy(alpha = (0.26f * intensity * twinkle * atten).coerceAtMost(0.46f)),
            radius = (0.85f + (i % 2) * 0.42f) * density,
            center = Offset(sx, sy),
        )
    }

    // 3 flowing silk aurora curtains in upper sky (feathered vertical gradient brushes)
    val steps = 22
    for (layer in 0 until upperBrushes.size) {
        path.rewind()
        val baseY = bandHeight * (0.26f + layer * 0.22f)
        val amp = bandHeight * (0.14f - layer * 0.02f)
        val freq = 1.5f + layer * 0.55f
        val layerPhase = theta * (if (layer % 2 == 0) 1f else -1f) + layer * 1.4f

        path.moveTo(0f, 0f)
        for (s in 0..steps) {
            val frac = s / steps.toFloat()
            val x = frac * size.width
            val wave = sin((frac * freq * PI + layerPhase).toDouble()).toFloat() * amp +
                cos((frac * 2.4f * PI - layerPhase * 0.7f).toDouble()).toFloat() * (amp * 0.35f)
            path.lineTo(x, (baseY + wave).coerceIn(0f, bandHeight))
        }
        path.lineTo(size.width, 0f)
        path.close()
        drawPath(path = path, brush = upperBrushes[layer])
    }

    // Luminous feathered northern-lights reflection ribbons across open lower sky (transparent at top & bottom)
    if (!previewMode && lowerBrushes.size >= 2) {
        val lowerAmp = size.height * 0.042f
        val ribbonConfigs = 2
        for (r in 0 until ribbonConfigs) {
            path.rewind()
            val centerY = size.height * (0.71f + r * 0.065f)
            val thickness = size.height * (0.13f - r * 0.02f)
            val dir = if (r == 0) -1f else 1f
            for (s in 0..steps) {
                val frac = s / steps.toFloat()
                val x = frac * size.width
                val wave = sin((frac * (1.7 + r * 0.45) * PI + dir * theta + r * 1.3).toDouble()).toFloat() * lowerAmp +
                    cos((frac * 2.9 * PI - dir * theta * 0.7).toDouble()).toFloat() * (lowerAmp * 0.38f)
                val yTop = centerY - thickness * 0.5f + wave
                if (s == 0) path.moveTo(x, yTop) else path.lineTo(x, yTop)
            }
            for (s in steps downTo 0) {
                val frac = s / steps.toFloat()
                val x = frac * size.width
                val wave = sin((frac * (1.7 + r * 0.45) * PI + dir * theta + r * 1.3).toDouble()).toFloat() * lowerAmp * 0.7f
                val yBot = centerY + thickness * 0.65f + wave
                path.lineTo(x, yBot)
            }
            path.close()
            drawPath(path = path, brush = lowerBrushes[r])
        }
    }
}

/**
 * Live generative monospace ASCII wave field (`· : - = + *`) undulating across a generous
 * open lower horizon, inspired by classic terminal shaders. Zero per-frame layout allocations.
 */
private fun DrawScope.drawAsciiWaveScene(
    palette: RepsPalette,
    phase: Float,
    intensity: Float,
    previewMode: Boolean,
    topSafeY: Float,
    washBrush: Brush?,
    glyphLayouts: List<TextLayoutResult>,
) {
    if (washBrush != null) drawRect(brush = washBrush, size = size)
    if (glyphLayouts.isEmpty()) return

    val cols = if (previewMode) 14 else 18
    val rows = if (previewMode) 5 else 13
    val cellW = size.width / cols.toFloat()
    val startY = if (previewMode) size.height * 0.08f else size.height * 0.46f
    val regionH = (size.height - startY).coerceAtLeast(1f)
    val cellH = regionH / rows.toFloat()
    val t = phase * 2.0 * PI

    // Faint horizontal CRT scanlines
    for (row in 0 until rows) {
        val y = startY + row * cellH
        drawLine(
            color = palette.ambientPrimary.copy(alpha = (0.04f * intensity).coerceAtMost(0.075f)),
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 0.6f * density,
        )
    }

    clipRect(left = 0f, top = topSafeY, right = size.width, bottom = size.height) {
        for (row in 0 until rows) {
            val ny = row / rows.toFloat()
            val y = startY + row * cellH
            for (col in 0 until cols) {
                val nx = col / cols.toFloat()
                val x = col * cellW + cellW * 0.2f
                val wave1 = sin(nx * 2.4 * PI + t + ny * 1.8)
                val wave2 = cos(nx * 4.2 * PI - t * 2.0 + ny * 3.1) * 0.55
                val combined = ((wave1 + wave2) / 1.55 + 1.0) * 0.5
                val verticalEnvelope = if (previewMode) {
                    1f
                } else {
                    (0.45f + 0.55f * sin(ny * PI).toFloat()).coerceIn(0.45f, 1f)
                }
                val level = (combined * verticalEnvelope * (intensity / 1.12f)).coerceIn(0.0, 0.999)
                val glyphIdx = (level * glyphLayouts.size).toInt().coerceIn(0, glyphLayouts.lastIndex)
                val layout = glyphLayouts[glyphIdx]
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(x, y),
                )
            }
        }
    }
}

/** Outrun dusk horizon: radiant glowing sliced sunset + twilight stars + scrolling perspective grid. */
private fun DrawScope.drawSynthwaveScene(
    palette: RepsPalette,
    phase: Float,
    intensity: Float,
    previewMode: Boolean,
    horizonY: Float,
    sunRadius: Float,
    skyBrush: Brush?,
    solarHaloBrush: Brush?,
    sunBrush: Brush?,
) {
    if (skyBrush != null) drawRect(brush = skyBrush, size = size)

    val sunCenterX = size.width * 0.50f

    // Crisp twilight retro stars above the sunset horizon
    if (!previewMode) {
        for (idx in SYNTHWAVE_STARS.indices) {
            val star = SYNTHWAVE_STARS[idx]
            val twinkle = 0.55f + 0.45f * sin((phase * 4.0 * PI + idx * 1.3)).toFloat()
            val tint = if (idx % 2 == 0) palette.gain else Color(0xFFFFF0D8)
            drawCircle(
                color = tint.copy(alpha = (0.58f * intensity * twinkle).coerceAtMost(0.84f)),
                radius = star.param * density,
                center = Offset(size.width * star.xFrac, size.height * star.yFrac),
            )
        }
    }

    // Luminous radial solar bloom behind the sliced sun
    if (solarHaloBrush != null) {
        clipRect(left = 0f, top = 0f, right = size.width, bottom = horizonY) {
            drawRect(brush = solarHaloBrush, size = size)
        }
    }

    // Glowing sliced retro sun behind horizon (each scanline clipped tightly to the sun's circular chord)
    if (sunBrush != null) {
        val sunCenterY = horizonY + sunRadius * 0.06f
        clipRect(left = 0f, top = 0f, right = size.width, bottom = horizonY) {
            drawCircle(
                brush = sunBrush,
                radius = sunRadius,
                center = Offset(sunCenterX, sunCenterY),
            )
            for (slice in 1..4) {
                val sliceY = horizonY - sunRadius * (0.12f * slice)
                val sliceH = (1.0f + (5 - slice) * 0.52f) * density
                val dy = (sliceY + sliceH * 0.5f) - sunCenterY
                val halfChord = sqrt((sunRadius * sunRadius - dy * dy).coerceAtLeast(0f))
                if (halfChord > 1f) {
                    drawRect(
                        color = palette.canvas.copy(alpha = 0.86f),
                        topLeft = Offset(sunCenterX - halfChord - 0.5f, sliceY),
                        size = Size(halfChord * 2f + 1f, sliceH),
                    )
                }
            }
        }
    }

    // Neon horizon bloom seam
    drawLine(
        color = palette.ambientPrimary.copy(alpha = (0.24f * intensity).coerceAtMost(0.40f)),
        start = Offset(0f, horizonY),
        end = Offset(size.width, horizonY),
        strokeWidth = 6.0f * density,
    )
    drawLine(
        color = palette.ambientPrimary.copy(alpha = (0.58f * intensity).coerceAtMost(0.82f)),
        start = Offset(0f, horizonY),
        end = Offset(size.width, horizonY),
        strokeWidth = 1.3f * density,
    )

    // Perspective wireframe grid rushing softly forward
    val gridH = (size.height - horizonY).coerceAtLeast(1f)
    val lineColor = palette.ambientSecondary.copy(alpha = (0.30f * intensity).coerceAtMost(0.48f))
    val hLines = if (previewMode) 5 else 8
    val scrollOffset = (phase * 4f) % 1f
    for (i in 0 until hLines) {
        val raw = (i + scrollOffset) / hLines.toFloat()
        val persp = raw * raw
        val y = horizonY + persp * gridH
        drawLine(
            color = lineColor.copy(alpha = lineColor.alpha * (0.38f + 0.62f * raw)),
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = (0.75f + 0.5f * raw) * density,
        )
    }

    val vLines = if (previewMode) 9 else 13
    for (j in -vLines / 2..vLines / 2) {
        val topX = sunCenterX + j * (size.width * 0.045f)
        val botX = sunCenterX + j * (size.width * 0.19f)
        drawLine(
            color = lineColor.copy(alpha = lineColor.alpha * 0.85f),
            start = Offset(topX, horizonY),
            end = Offset(botX, size.height),
            strokeWidth = 0.85f * density,
        )
    }
}

/** Everforest alpine cartography: slow-breathing hair-thin topographic elevation rings. */
private fun DrawScope.drawTopoContourScene(
    palette: RepsPalette,
    phase: Float,
    intensity: Float,
    previewMode: Boolean,
    topSafeY: Float,
    washBrush: Brush?,
    centers: List<Offset>,
    majorStroke: Stroke,
    minorStroke: Stroke,
    path: Path,
) {
    if (washBrush != null) drawRect(brush = washBrush, size = size)

    val theta = phase * 2.0 * PI
    val rings = if (previewMode) 5 else 8
    val steps = 36

    clipRect(left = 0f, top = topSafeY, right = size.width, bottom = size.height) {
        for (cIdx in centers.indices) {
            val center = centers[cIdx]
            val maxR = if (previewMode) size.width * 0.62f else size.width * 0.68f
            for (r in 1..rings) {
                val baseR = maxR * (r / rings.toFloat())
                path.rewind()
                for (s in 0..steps) {
                    val a = (s / steps.toFloat()) * 2.0 * PI
                    val wobble = sin(a * 3.0 + theta + r * 0.45 + cIdx) * (baseR * 0.085) +
                        cos(a * 2.0 - theta * 0.5 + r * 0.3) * (baseR * 0.06)
                    val rad = baseR + wobble.toFloat()
                    val px = center.x + cos(a).toFloat() * rad
                    val py = center.y + sin(a).toFloat() * rad * 0.82f
                    if (s == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                val ringColor = if (r % 3 == 0) palette.ambientSecondary else palette.ambientPrimary
                val ringAlpha = ((0.20f - r * 0.015f) * intensity).coerceIn(0.05f, 0.30f)
                drawPath(
                    path = path,
                    color = ringColor.copy(alpha = ringAlpha),
                    style = if (r % 3 == 0) majorStroke else minorStroke,
                )
            }
        }
    }
}

/** Tokyo Night parallax drizzle: feathered wet-asphalt reflection + slanted rain + puddle ripples. */
private fun DrawScope.drawTokyoRainScene(
    palette: RepsPalette,
    phase: Float,
    intensity: Float,
    isVivid: Boolean,
    previewMode: Boolean,
    topSafeY: Float,
    washBrush: Brush?,
    outerRippleStroke: Stroke,
    innerRippleStroke: Stroke,
    previewRippleStroke: Stroke,
) {
    // Seamless full-height vertical gradient (zero hard horizontal seam!)
    if (washBrush != null) drawRect(brush = washBrush, size = size)

    val activeDrops = if (isVivid || previewMode) RAIN_SEEDS.size else 28
    val slantX = -3.8f * density

    clipRect(left = 0f, top = topSafeY, right = size.width, bottom = size.height) {
        // Distant soft neon street-lantern bokeh reflections in open lower-middle sky
        if (!previewMode) {
            for (bIdx in TOKYO_BOKEH.indices) {
                val spec = TOKYO_BOKEH[bIdx]
                val pulse = 0.75f + 0.25f * sin(phase * 2.0 * PI + bIdx * 1.9).toFloat()
                val bokehColor = if (bIdx % 2 == 0) palette.ambientPrimary else palette.ambientSecondary
                drawCircle(
                    color = bokehColor.copy(alpha = (0.055f * intensity * pulse).coerceAtMost(0.10f)),
                    radius = spec.param * density,
                    center = Offset(size.width * spec.xFrac, size.height * spec.yFrac),
                )
            }
        }

        // Expanding concentric neon puddle ripples well inside the feathered wet-asphalt bottom zone
        if (!previewMode) {
            for (rIdx in TOKYO_RIPPLES.indices) {
                val anchor = TOKYO_RIPPLES[rIdx]
                val rt = ((phase * 3f + anchor.param) % 1f)
                val rw = (8f + rt * 32f) * density
                val rh = rw * 0.28f
                val ra = (0.34f * (1f - rt) * intensity).coerceIn(0f, 0.46f)
                val rippleColor = if (rIdx % 2 == 0) palette.ambientPrimary else palette.ambientSecondary
                val cx = size.width * anchor.xFrac
                val cy = size.height * anchor.yFrac
                drawOval(
                    color = rippleColor.copy(alpha = ra),
                    topLeft = Offset(cx - rw / 2f, cy - rh / 2f),
                    size = Size(rw, rh),
                    style = outerRippleStroke,
                )
                if (rt > 0.25f) {
                    val innerW = rw * 0.56f
                    val innerH = rh * 0.56f
                    drawOval(
                        color = rippleColor.copy(alpha = ra * 0.55f),
                        topLeft = Offset(cx - innerW / 2f, cy - innerH / 2f),
                        size = Size(innerW, innerH),
                        style = innerRippleStroke,
                    )
                }
            }
        }

        val splashY = size.height - 7f * density
        val openRegionStartY = if (previewMode) 0f else size.height * 0.52f
        for (i in 0 until activeDrops) {
            val seed = RAIN_SEEDS[i]
            val progress = (phase * seed.speed + seed.phaseOffset) % 1f
            val travelH = (size.height - topSafeY).coerceAtLeast(1f)
            val y = topSafeY + progress * travelH
            val x = ((seed.xFrac * size.width + progress * slantX * 12f) % size.width + size.width) % size.width
            // Extra soft behind upper card stack so rain reads as atmosphere, not scratches on borders
            val regionAtten = if (!previewMode && y < openRegionStartY) 0.16f else 1f
            val atten = minOf(readingZoneAttenuation(x, y, previewMode), regionAtten)
            val len = seed.sizeDp * density * (if (previewMode) 0.55f else 1f)
            val alpha = ((0.22f + seed.tier * 0.08f) * intensity * atten).coerceAtMost(0.46f)
            if (alpha < 0.02f) continue
            val color = (if (seed.primaryTint) palette.ambientPrimary else palette.ambientSecondary).copy(alpha = alpha)

            drawLine(
                color = color,
                start = Offset(x, y - len),
                end = Offset(x + slantX * 0.45f, y),
                strokeWidth = (0.75f + seed.tier * 0.25f) * density,
                cap = StrokeCap.Round,
            )

            if (previewMode && progress > 0.80f && i % 3 == 0) {
                val rt = (progress - 0.80f) / 0.20f
                val rw = (3f + rt * 11f) * density
                val rh = rw * 0.28f
                val ra = (0.34f * (1f - rt) * intensity).coerceIn(0f, 0.46f)
                drawOval(
                    color = palette.ambientPrimary.copy(alpha = ra),
                    topLeft = Offset(x - rw / 2f, splashY - rh / 2f),
                    size = Size(rw, rh),
                    style = previewRippleStroke,
                )
            }
        }
    }
}

private fun DrawScope.drawEmberScene(
    palette: RepsPalette,
    phase: Float,
    intensity: Float,
    isVivid: Boolean,
    previewMode: Boolean,
    topSafeY: Float,
    topWash: Brush?,
    bottomGlow: Brush?,
) {
    if (topWash != null) drawRect(brush = topWash, size = size)
    if (bottomGlow != null) drawRect(brush = bottomGlow, size = size)

    val riseHeight = if (previewMode) size.height else size.height * 0.56f
    val bottomY = size.height
    val edgePad = 10f * density
    val activeCount = if (isVivid || previewMode) EMBER_SEEDS.size else 24

    clipRect(left = 0f, top = topSafeY, right = size.width, bottom = size.height) {
        for (i in 0 until activeCount) {
            val seed = EMBER_SEEDS[i]
            val progress = (phase * seed.speed + seed.phaseOffset) % 1f
            val y = bottomY - progress * riseHeight
            val sway = sin((progress * 3.0 * PI + seed.phaseOffset * 9.0)).toFloat() * seed.swayAmpDp * density
            val x = (seed.xFrac * size.width + sway).coerceIn(edgePad, (size.width - edgePad).coerceAtLeast(edgePad))
            val fade = when {
                progress < 0.08f -> progress / 0.08f
                else -> (1f - progress) * (1f - progress)
            }.coerceIn(0f, 1f)
            val atten = readingZoneAttenuation(x, y, previewMode)
            val coreR = (seed.sizeDp * density * (1f - progress * 0.35f)).coerceAtLeast(0.95f * density)
            val baseColor = if (seed.primaryTint) palette.ambientPrimary else palette.prAccent

            // Crisp directional ember spark + glowing tapered heat trail (no stray smudgy orbs)
            val trailAlpha = (0.34f * intensity * fade * atten).coerceAtMost(0.54f)
            val coreAlpha = (0.82f * intensity * fade * atten).coerceAtMost(0.96f)
            drawCircle(color = baseColor.copy(alpha = trailAlpha * 0.55f), radius = coreR * 2.1f, center = Offset(x, y))
            drawLine(
                color = baseColor.copy(alpha = trailAlpha),
                start = Offset(x, y),
                end = Offset(x - sway * 0.14f, y + coreR * (5.2f + seed.tier * 2.2f)),
                strokeWidth = coreR * 0.85f,
                cap = StrokeCap.Round,
            )
            drawCircle(color = Color(0xFFFFF5D1).copy(alpha = coreAlpha), radius = coreR * 0.78f, center = Offset(x, y))
        }
    }
}

/**
 * Rich deep-cosmos starfield: 92 multi-tier twinkling stars with stellar color temperatures,
 * soft indigo/violet nebula clouds, 4-point hero sparkles, and a free-floating diagonal shooting star.
 */
private fun DrawScope.drawStarfieldScene(
    palette: RepsPalette,
    phase: Float,
    intensity: Float,
    isVivid: Boolean,
    previewMode: Boolean,
    topSafeY: Float,
    nebulaBrush: Brush?,
    lowerNebulaBrush: Brush?,
) {
    if (nebulaBrush != null) drawRect(brush = nebulaBrush, size = size)
    if (lowerNebulaBrush != null) drawRect(brush = lowerNebulaBrush, size = size)

    val twoPi = 2.0 * PI
    val activeStars = if (isVivid || previewMode) STAR_SEEDS.size else 64

    clipRect(left = 0f, top = topSafeY, right = size.width, bottom = size.height) {
        // 3 star tiers with natural stellar color temperature (ice-white, periwinkle, warm gold)
        for (idx in 0 until activeStars) {
            val seed = STAR_SEEDS[idx]
            val twinkle = 0.42f + 0.58f * sin(twoPi * (phase * seed.speed * 2f + seed.phaseOffset)).toFloat()
            val clampedXFrac = if (seed.tier == 2) seed.xFrac.coerceIn(0.08f, 0.92f) else seed.xFrac
            val x = clampedXFrac * size.width
            val y = if (previewMode) seed.yFrac * size.height else topSafeY + seed.yFrac * (size.height - topSafeY)
            val atten = readingZoneAttenuation(x, y, previewMode)
            val radius = seed.sizeDp * density * (0.85f + 0.25f * twinkle)
            val starTint = when {
                idx % 7 == 0 -> Color(0xFFFFE7B3)
                idx % 3 == 0 -> palette.ambientSecondary
                else -> Color(0xFFF2F6FF)
            }
            val baseAlpha = when (seed.tier) {
                2 -> 0.80f
                1 -> 0.54f
                else -> 0.34f
            }
            val alpha = (baseAlpha * intensity * twinkle * atten).coerceAtMost(0.92f)
            if (alpha < 0.03f) continue

            if (seed.tier == 2) {
                drawCircle(color = starTint.copy(alpha = alpha * 0.26f), radius = radius * 2.5f, center = Offset(x, y))
                val arm = radius * 3.0f
                drawLine(starTint.copy(alpha = alpha * 0.72f), Offset(x - arm, y), Offset(x + arm, y), strokeWidth = 0.85f * density, cap = StrokeCap.Round)
                drawLine(starTint.copy(alpha = alpha * 0.72f), Offset(x, y - arm), Offset(x, y + arm), strokeWidth = 0.85f * density, cap = StrokeCap.Round)
            }
            drawCircle(color = starTint.copy(alpha = alpha), radius = radius, center = Offset(x, y))
        }

        // Graceful free-floating diagonal shooting star in open lower-right cosmos
        val meteorProgress = (phase * 2f + 0.11f) % 1f
        if (meteorProgress < 0.26f) {
            val t = meteorProgress / 0.26f
            val baseStartY = if (previewMode) size.height * 0.18f else size.height * 0.67f
            val headX = size.width * (0.28f + t * 0.56f)
            val headY = baseStartY + (if (previewMode) size.height * 0.38f else size.height * 0.16f) * t
            val tailLen = size.width * 0.19f
            val meteorFade = sin(t * PI).toFloat()
            val alpha = (0.66f * intensity * meteorFade).coerceAtMost(0.86f)
            drawLine(
                color = palette.ambientPrimary.copy(alpha = alpha * 0.44f),
                start = Offset(headX - tailLen, headY - tailLen * 0.34f),
                end = Offset(headX, headY),
                strokeWidth = 1.45f * density,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color.White.copy(alpha = alpha),
                start = Offset(headX - tailLen * 0.32f, headY - tailLen * 0.11f),
                end = Offset(headX, headY),
                strokeWidth = 1.85f * density,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** Spotless Swiss Daylight Paper sunlight: static warm corner sunbeam washes with zero dust dots or 120Hz redraws. */
private fun DrawScope.drawSunlightPaperScene(
    topWash: Brush?,
    bottomWash: Brush?,
) {
    if (topWash != null) drawRect(brush = topWash, size = size)
    if (bottomWash != null) drawRect(brush = bottomWash, size = size)
}
