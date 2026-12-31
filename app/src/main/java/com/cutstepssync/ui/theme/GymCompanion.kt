package com.cutstepssync.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

enum class CompanionMood {
    IDLE,
    REST_DAY,
    LOGGED_SET,
    PR_CELEBRATION,
    TARGET_DONE,
}

/**
 * Crisp integer-scaled `20×20` pixel-art gym companion rendered via pre-baked `ImageBitmap`
 * (`FilterQuality.None`, ~10 KB/pet, 1 GPU blit per frame).
 *
 * Features:
 * - Organic hash-jittered blinking & occasional double-blink
 * - Expressive 5-state animations (Idle, Set Logged, PR Celebration, Rest Day, Tap-to-Pet hearts)
 * - Grounded contact shadow + squash-and-stretch physics
 * - Delightful world-reactive pixel accessories (vinyl umbrella in Tokyo Rain, outrun visor in
 *   Synthwave, brass bubble helmet in Abyssal Drift, fluttering scarlet scarf in Sunlit Dunes,
 *   drifting blossom petal in Kyoto Sakura, beach sparkle in Aerial Tide, orbiting star in Starfield)
 */
@Composable
fun GymCompanionBadge(
    companionId: GymCompanionId,
    mood: CompanionMood,
    modifier: Modifier = Modifier,
    width: Dp = 48.dp,
    height: Dp = 48.dp,
    animate: Boolean = true,
    showThemeAccessory: Boolean = true,
    clickable: Boolean = true,
    onTap: (() -> Unit)? = null,
) {
    if (companionId == GymCompanionId.NONE) return

    val palette = LocalRepsPalette.current
    val motionLevel = LocalThemeMotionLevel.current
    val reduceMotion = LocalReduceMotion.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val shouldAnimate = animate && isResumed && !reduceMotion && motionLevel != ThemeMotionLevel.OFF
    val haptic = LocalHapticFeedback.current

    var tapNonce by remember { mutableIntStateOf(0) }
    var tapPetting by remember { mutableStateOf(false) }
    LaunchedEffect(tapNonce) {
        if (tapNonce > 0) {
            tapPetting = true
            delay(950L)
            tapPetting = false
        }
    }

    val isBurst = tapPetting || mood == CompanionMood.LOGGED_SET || mood == CompanionMood.PR_CELEBRATION
    val elapsedState = remember(companionId) { mutableDoubleStateOf(1.25) }
    LaunchedEffect(shouldAnimate, animate, reduceMotion, motionLevel, companionId, isBurst) {
        if (!animate || reduceMotion || motionLevel == ThemeMotionLevel.OFF) {
            elapsedState.doubleValue = 1.25
            return@LaunchedEffect
        }
        if (!shouldAnimate) {
            // Preserve phase across background pause instead of snapping back on resume!
            return@LaunchedEffect
        }
        val fps = if (isBurst) 30 else 12
        runPacedMonotonicClock(
            targetFps = fps,
            initialElapsedSec = elapsedState.doubleValue,
            onElapsedSec = { elapsedState.doubleValue = it },
        )
    }

    val atlas = remember(companionId, palette.id) {
        PixelPetSprites.bakeAtlas(companionId, palette)
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed) 0.84f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "companion_press_scale",
    )

    Box(
        modifier = modifier
            .size(width = width, height = height)
            .then(
                if (clickable) {
                    Modifier
                        .semantics {
                            contentDescription = "${companionId.label} companion"
                            role = Role.Button
                        }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            tapNonce++
                            onTap?.invoke()
                        }
                } else {
                    Modifier
                },
            )
            .graphicsLayer {
                val s = pressScaleState.value
                scaleX = s
                scaleY = s
            }
            .drawWithCache {
                val helmetStroke = Stroke(width = 1.15f * density)
                val umbrellaStroke = Stroke(width = 1.1f * density, cap = StrokeCap.Round)
                val scarfPath = Path()
                onDrawBehind {
                    val t = elapsedState.doubleValue
                    val pose = resolveSpritePose(mood, tapPetting, t)
                    val frameBitmap = atlas.frames[pose] ?: atlas.frames[PetSpritePose.IDLE_A] ?: return@onDrawBehind

                    val scalePx = minOf(size.width / atlas.gridW, size.height / atlas.gridH)
                        .toInt()
                        .coerceAtLeast(1)
                    val dstW = atlas.gridW * scalePx
                    val dstH = atlas.gridH * scalePx
                    val dstX = ((size.width - dstW) * 0.5f).toInt()
                    val dstY = (size.height - dstH).toInt()

                    // Organic squash-and-stretch + hop for active lifts, PR jumps, and tap petting
                    val hopWave = when {
                        mood == CompanionMood.PR_CELEBRATION -> abs(sin(t * 7.2)).toFloat()
                        mood == CompanionMood.LOGGED_SET -> abs(sin(t * 5.8)).toFloat()
                        tapPetting -> abs(sin(t * 8.0)).toFloat()
                        companionId == GymCompanionId.ZEN_KOI -> (0.5f + 0.5f * sin(t * 2.2).toFloat()) * 0.35f
                        else -> 0f
                    }
                    val hopOffsetPx = -(hopWave * scalePx * 2.2f).toInt()
                    val squashX = 1f - hopWave * 0.06f
                    val squashY = 1f + hopWave * 0.07f

                    // Grounded elliptical contact shadow directly beneath paws/body
                    val shadowAlpha = if (palette.isLight) 0.14f else 0.30f
                    val shadowW = dstW * (0.64f - hopWave * 0.14f)
                    val shadowH = (scalePx * 1.4f).coerceAtLeast(2f)
                    drawOval(
                        color = Color.Black.copy(alpha = shadowAlpha),
                        topLeft = Offset((size.width - shadowW) * 0.5f, size.height - shadowH * 1.15f),
                        size = Size(shadowW, shadowH),
                    )

                    // Draw crisp pixel-art sprite frame (1 GPU blit, zero blur!)
                    scale(scaleX = squashX, scaleY = squashY, pivot = Offset(size.width * 0.5f, size.height)) {
                        drawImage(
                            image = frameBitmap,
                            dstOffset = IntOffset(dstX, dstY + hopOffsetPx),
                            dstSize = IntSize(dstW, dstH),
                            filterQuality = FilterQuality.None,
                        )

                        // Theme-reactive micro-accessories (pure crisp pixel coordinates!)
                        if (showThemeAccessory && mood != CompanionMood.REST_DAY) {
                            drawWorldReactiveAccessory(
                                style = palette.id.ambientStyle,
                                companionId = companionId,
                                palette = palette,
                                t = t,
                                dstX = dstX.toFloat(),
                                dstY = (dstY + hopOffsetPx).toFloat(),
                                px = scalePx.toFloat(),
                                helmetStroke = helmetStroke,
                                umbrellaStroke = umbrellaStroke,
                                scarfPath = scarfPath,
                            )
                        }
                    }

                    // Crisp micro-VFX overlays (hearts on pet, sparkles on PR, sweat on lift, zZz on sleep)
                    when {
                        tapPetting -> drawFloatingPixelHearts(size, scalePx.toFloat(), t, Color(0xFFFF7A9E))
                        mood == CompanionMood.PR_CELEBRATION -> drawPixelPrSparkles(size, scalePx.toFloat(), t, palette.prAccent)
                        mood == CompanionMood.LOGGED_SET -> drawPixelEffortGlint(size, scalePx.toFloat(), t, palette.accent)
                        mood == CompanionMood.TARGET_DONE -> drawPixelDoneSpark(size, scalePx.toFloat(), t, palette.gain)
                        mood == CompanionMood.REST_DAY -> drawFloatingPixelZzz(size, scalePx.toFloat(), t, palette.textMuted)
                    }
                }
            },
    )
}

private fun resolveSpritePose(mood: CompanionMood, tapPetting: Boolean, t: Double): PetSpritePose {
    if (tapPetting) return PetSpritePose.HAPPY
    return when (mood) {
        CompanionMood.PR_CELEBRATION -> PetSpritePose.PR
        CompanionMood.LOGGED_SET -> if ((floor(t * 5.0).toInt() % 2) == 0) PetSpritePose.LIFT_A else PetSpritePose.LIFT_B
        CompanionMood.REST_DAY -> if ((floor(t * 1.1).toInt() % 2) == 0) PetSpritePose.SLEEP_A else PetSpritePose.SLEEP_B
        CompanionMood.TARGET_DONE -> if ((floor(t * 2.0).toInt() % 2) == 0) PetSpritePose.HAPPY else PetSpritePose.IDLE_A
        CompanionMood.IDLE -> {
            // Organic hash-jittered blinking + 20% double-blink chance per 4.2s window!
            val win = floor(t / 4.2).toInt()
            val local = (t - win * 4.2).toFloat()
            val blinkAt = 0.55f + hash01(win, 11) * 2.8f
            val doubleBlink = hash01(win, 29) < 0.22f
            val isBlinking = (local in blinkAt..(blinkAt + 0.14f)) ||
                (doubleBlink && local in (blinkAt + 0.24f)..(blinkAt + 0.37f))
            when {
                isBlinking -> PetSpritePose.BLINK
                (floor(t * 2.2).toInt() % 2) == 0 -> PetSpritePose.IDLE_A
                else -> PetSpritePose.IDLE_B
            }
        }
    }
}

private fun DrawScope.drawWorldReactiveAccessory(
    style: AmbientThemeStyle,
    companionId: GymCompanionId,
    palette: RepsPalette,
    t: Double,
    dstX: Float,
    dstY: Float,
    px: Float,
    helmetStroke: Stroke,
    umbrellaStroke: Stroke,
    scarfPath: Path,
) {
    when (style) {
        AmbientThemeStyle.TOKYO_RAIN -> {
            // Tiny translucent clear Japanese vinyl umbrella perched over the companion!
            val ux = dstX + px * 11f
            val uy = dstY + px * 3.6f
            val r = px * 5.8f
            drawArc(
                color = Color(0xFFB8E2FF).copy(alpha = 0.34f),
                startAngle = 185f,
                sweepAngle = 170f,
                useCenter = true,
                topLeft = Offset(ux - r, uy - r * 0.65f),
                size = Size(r * 2f, r * 1.3f),
            )
            drawArc(
                color = Color(0xFFE0F4FF).copy(alpha = 0.80f),
                startAngle = 185f,
                sweepAngle = 170f,
                useCenter = false,
                topLeft = Offset(ux - r, uy - r * 0.65f),
                size = Size(r * 2f, r * 1.3f),
                style = umbrellaStroke,
            )
            // Umbrella handle stem
            drawLine(
                color = Color(0xFFC8D8F0).copy(alpha = 0.82f),
                start = Offset(ux, uy),
                end = Offset(ux, uy + px * 4.2f),
                strokeWidth = (px * 0.55f).coerceAtLeast(1f),
                cap = StrokeCap.Round,
            )
        }
        AmbientThemeStyle.SYNTHWAVE -> {
            if (companionId != GymCompanionId.ZEN_KOI) {
                // Glowing neon magenta outrun visor bar across eye line!
                val vy = dstY + px * (if (companionId == GymCompanionId.CAPY_BRO) 8.0f else 7.0f)
                drawRect(
                    color = Color(0xFFFF4D94).copy(alpha = 0.86f),
                    topLeft = Offset(dstX + px * 5.2f, vy),
                    size = Size(px * 9.6f, px * 1.65f),
                )
                drawRect(
                    color = Color(0xFF4EE1F5).copy(alpha = 0.72f),
                    topLeft = Offset(dstX + px * 6.0f, vy + px * 0.25f),
                    size = Size(px * 3.0f, px * 0.55f),
                )
            }
        }
        AmbientThemeStyle.ABYSSAL_DRIFT -> {
            if (companionId == GymCompanionId.ZEN_KOI) {
                // Koi swims free in the deep with extra glowing bioluminescent bubbles!
                val rise = ((t * 0.9) % 1.0).toFloat()
                drawCircle(
                    color = Color(0xFF54F5E6).copy(alpha = (1f - rise) * 0.75f),
                    radius = px * 0.85f,
                    center = Offset(dstX + px * 15f, dstY + px * (10f - rise * 7f)),
                )
            } else {
                // Shimmering retro brass & glass deep-sea bubble helmet!
                val cx = dstX + px * 10f
                val cy = dstY + px * 8.2f
                val r = px * 6.6f
                drawCircle(color = Color(0xFF54F5E6).copy(alpha = 0.14f), radius = r, center = Offset(cx, cy))
                drawCircle(color = Color(0xFF9EFFF6).copy(alpha = 0.62f), radius = r, center = Offset(cx, cy), style = helmetStroke)
                // Tiny specular glint arc on helmet glass
                drawArc(
                    color = Color.White.copy(alpha = 0.70f),
                    startAngle = 210f,
                    sweepAngle = 48f,
                    useCenter = false,
                    topLeft = Offset(cx - r * 0.74f, cy - r * 0.74f),
                    size = Size(r * 1.48f, r * 1.48f),
                    style = helmetStroke,
                )
            }
        }
        AmbientThemeStyle.SUNLIT_DUNES -> {
            // Fluttering red Journey scarf trailing off the companion's collar!
            val sx = dstX + px * 13.5f
            val sy = dstY + px * 11.2f
            val w1 = sin(t * 6.0).toFloat() * px * 1.2f
            val w2 = sin(t * 6.0 - 1.4).toFloat() * px * 1.8f
            scarfPath.rewind()
            scarfPath.moveTo(sx, sy)
            scarfPath.lineTo(sx + px * 3.0f, sy + w1 * 0.5f)
            scarfPath.lineTo(sx + px * 5.6f, sy + w2)
            scarfPath.lineTo(sx + px * 5.4f, sy + w2 + px * 1.3f)
            scarfPath.lineTo(sx + px * 2.8f, sy + w1 * 0.5f + px * 1.4f)
            scarfPath.lineTo(sx, sy + px * 1.5f)
            scarfPath.close()
            drawPath(scarfPath, color = Color(0xFFC83426).copy(alpha = 0.90f))
        }
        AmbientThemeStyle.SAKURA -> {
            // Cute stray pink cherry blossom petal resting right on top of the head/ear!
            val px0 = dstX + px * 6.5f
            val py0 = dstY + px * 4.0f
            drawRect(Color(0xFFF6A5C2), topLeft = Offset(px0, py0), size = Size(px * 2.1f, px * 1.3f))
            drawRect(Color(0xFFFFDCEB), topLeft = Offset(px0 + px * 0.5f, py0 - px * 0.5f), size = Size(px * 1.1f, px * 0.8f))
        }
        AmbientThemeStyle.STARFIELD -> {
            // Tiny golden pixel star orbiting quietly above the companion!
            val orbitX = dstX + px * (10f + sin(t * 1.8).toFloat() * 7.2f)
            val orbitY = dstY + px * (2.6f + sin(t * 3.6).toFloat() * 0.9f)
            drawRect(Color(0xFFFFE58A), topLeft = Offset(orbitX, orbitY), size = Size(px * 1.3f, px * 1.3f))
        }
        AmbientThemeStyle.AERIAL_TIDE -> {
            // Crisp sunlit turquoise sea-glint sparkle near the companion!
            val pulse = 0.45f + 0.55f * sin(t * 3.2).toFloat()
            val sx = dstX + px * 15.5f
            val sy = dstY + px * 3.5f
            drawRect(Color(0xFF149EB0).copy(alpha = pulse), topLeft = Offset(sx, sy), size = Size(px * 1.2f, px * 1.2f))
        }
        AmbientThemeStyle.SUNLIGHT, AmbientThemeStyle.NONE -> Unit
    }
}

private fun DrawScope.drawFloatingPixelHearts(size: Size, px: Float, t: Double, color: Color) {
    for (i in 0 until 2) {
        val p = ((t * 1.5 + i * 0.48) % 1.0).toFloat()
        val hx = size.width * (0.24f + i * 0.52f)
        val hy = size.height * (0.34f - p * 0.30f)
        val a = ((1f - p) * 0.95f).coerceIn(0f, 1f)
        val c = color.copy(alpha = a)
        // Tiny 3x3 pixel heart
        drawRect(c, topLeft = Offset(hx - px, hy), size = Size(px, px))
        drawRect(c, topLeft = Offset(hx + px, hy), size = Size(px, px))
        drawRect(c, topLeft = Offset(hx - px, hy + px), size = Size(px * 3f, px))
        drawRect(c, topLeft = Offset(hx, hy + px * 2f), size = Size(px, px))
    }
}

private fun DrawScope.drawPixelPrSparkles(size: Size, px: Float, t: Double, color: Color) {
    val p = ((t * 1.8) % 1.0).toFloat()
    val alpha = (1f - p * 0.65f).coerceIn(0.2f, 1f)
    val c = color.copy(alpha = alpha)
    drawSparkleCross(size.width * 0.14f, size.height * (0.26f - p * 0.16f), px, c)
    drawSparkleCross(size.width * 0.84f, size.height * (0.22f - p * 0.14f), px, c)
    drawSparkleCross(size.width * 0.50f, size.height * (0.08f - p * 0.06f), px, c)
}

private fun DrawScope.drawSparkleCross(x: Float, y: Float, px: Float, c: Color) {
    drawRect(c, topLeft = Offset(x, y - px), size = Size(px, px * 3f))
    drawRect(c, topLeft = Offset(x - px, y), size = Size(px * 3f, px))
}

private fun DrawScope.drawPixelEffortGlint(size: Size, px: Float, t: Double, color: Color) {
    val p = ((t * 2.2) % 1.0).toFloat()
    val a = (1f - p).coerceIn(0f, 0.9f)
    // Tiny crisp cyan-accent effort droplet flying off to top-right
    drawRect(color.copy(alpha = a), topLeft = Offset(size.width * 0.82f, size.height * (0.24f - p * 0.12f)), size = Size(px * 1.1f, px * 1.6f))
}

private fun DrawScope.drawPixelDoneSpark(size: Size, px: Float, t: Double, color: Color) {
    val a = (0.45f + 0.50f * sin(t * 2.8).toFloat()).coerceIn(0.2f, 0.95f)
    val sx = size.width * 0.84f
    val sy = size.height * 0.18f
    drawRect(color.copy(alpha = a), topLeft = Offset(sx, sy), size = Size(px * 1.2f, px * 1.2f))
}

private fun DrawScope.drawFloatingPixelZzz(size: Size, px: Float, t: Double, color: Color) {
    for (i in 0 until 2) {
        val p = ((t * 0.45 + i * 0.5) % 1.0).toFloat()
        val zx = size.width * (0.68f + p * 0.14f)
        val zy = size.height * (0.36f - p * 0.30f)
        val a = (sin(p * PI).toFloat() * 0.85f).coerceIn(0f, 0.85f)
        val s = (if (i == 0) px * 0.9f else px * 1.15f)
        val c = color.copy(alpha = a)
        // Tiny crisp pixel 'z' glyph (top bar + diagonal + bottom bar)
        drawRect(c, topLeft = Offset(zx, zy), size = Size(s * 2.4f, s * 0.7f))
        drawRect(c, topLeft = Offset(zx + s * 0.7f, zy + s * 0.7f), size = Size(s * 0.9f, s * 0.7f))
        drawRect(c, topLeft = Offset(zx, zy + s * 1.4f), size = Size(s * 2.4f, s * 0.7f))
    }
}
