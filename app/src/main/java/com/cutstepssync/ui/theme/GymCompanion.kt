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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class CompanionMood {
    IDLE,
    REST_DAY,
    LOGGED_SET,
    PR_CELEBRATION,
    TARGET_DONE,
}

/**
 * Compact, borderless animated gym companion drawn in pure Compose Canvas.
 * Uses a single draw-phase animation read inside an isolated GPU layer (zero per-frame
 * recomposition), springs gently on tap, and pauses cleanly when off-screen (`animate = false`).
 */
@Composable
fun GymCompanionBadge(
    companionId: GymCompanionId,
    mood: CompanionMood,
    modifier: Modifier = Modifier,
    width: Dp = 42.dp,
    height: Dp = 34.dp,
    animate: Boolean = true,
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
    var tapExcited by remember { mutableStateOf(false) }
    LaunchedEffect(tapNonce) {
        if (tapNonce > 0) {
            tapExcited = true
            delay(900L)
            tapExcited = false
        }
    }

    val effectiveMood = if (tapExcited && (mood == CompanionMood.IDLE || mood == CompanionMood.REST_DAY || mood == CompanionMood.TARGET_DONE)) {
        CompanionMood.LOGGED_SET
    } else {
        mood
    }

    // Frame-paced companion clock: 20fps idle/rest/done (saves LTPO battery), 50fps during active set/PR bursts
    val cycleState = remember(companionId) { mutableFloatStateOf(0.22f) }
    LaunchedEffect(shouldAnimate, companionId, effectiveMood) {
        if (!shouldAnimate) {
            cycleState.floatValue = 0.22f
            return@LaunchedEffect
        }
        val isBurst = effectiveMood == CompanionMood.LOGGED_SET || effectiveMood == CompanionMood.PR_CELEBRATION
        val cycleDurationNs = when (effectiveMood) {
            CompanionMood.PR_CELEBRATION -> 1_050_000_000L
            CompanionMood.LOGGED_SET -> 1_250_000_000L
            CompanionMood.REST_DAY -> 3_800_000_000L
            else -> 3_200_000_000L
        }
        val frameStepMs = if (isBurst) 20L else 50L
        runPacedAmbientClock(
            frameStepMs = frameStepMs,
            cycleDurationNs = cycleDurationNs,
            initialPhase = 0.22f,
            onPhase = { cycleState.floatValue = it },
        )
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed) 0.86f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "companion_press_scale",
    )

    Box(
        modifier = modifier
            .size(width = width, height = height)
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
            .graphicsLayer {
                val s = pressScaleState.value
                scaleX = s
                scaleY = s
            }
            .drawWithCache {
                val reusablePath = Path()
                val tailStroke = Stroke(width = size.width * 0.075f, cap = StrokeCap.Round)
                val rimStroke = Stroke(width = 0.85f * density)
                val mechRimStroke = Stroke(width = 1.0f * density)
                val koiOutlineStroke = Stroke(width = 0.85f * density, join = StrokeJoin.Round)
                val rippleStroke = Stroke(width = 1.05f * density)
                onDrawBehind {
                    val phase = cycleState.value
                    val isBurst = effectiveMood == CompanionMood.LOGGED_SET || effectiveMood == CompanionMood.PR_CELEBRATION
                    val bounce = if (isBurst) {
                        abs(sin(phase * 2.0 * PI)).toFloat()
                    } else {
                        (0.5f - 0.5f * cos(phase * 2.0 * PI)).toFloat()
                    }
                    when (companionId) {
                        GymCompanionId.IRON_CAT -> drawIronCat(palette, effectiveMood, phase, bounce, reusablePath, tailStroke, rimStroke)
                        GymCompanionId.PIXEL_SHIBA -> drawPixelShiba(palette, effectiveMood, phase, bounce, reusablePath)
                        GymCompanionId.MINI_MECH -> drawMiniMech(palette, effectiveMood, phase, bounce, mechRimStroke)
                        GymCompanionId.ZEN_KOI -> drawZenKoi(palette, effectiveMood, phase, bounce, reusablePath, koiOutlineStroke, rippleStroke)
                        GymCompanionId.NONE -> Unit
                    }
                }
            },
    )
}

private fun DrawScope.drawIronCat(
    palette: RepsPalette,
    mood: CompanionMood,
    phase: Float,
    bounce: Float,
    path: Path,
    tailStroke: Stroke,
    rimStroke: Stroke,
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.48f
    val bodyColor = if (palette.isLight) Color(0xFF2D303A) else Color(0xFF474D60)
    val rimColor = if (palette.isLight) Color(0xFF18181B) else Color(0xFF7B839E)
    val innerEar = palette.accent.copy(alpha = 0.85f)
    val eyeColor = if (mood == CompanionMood.PR_CELEBRATION) palette.prAccent else palette.accent
    val hopY = when (mood) {
        CompanionMood.PR_CELEBRATION -> -bounce * h * 0.12f
        CompanionMood.LOGGED_SET -> -bounce * h * 0.08f
        else -> -bounce * h * 0.02f
    }

    // Swaying curved tail
    val tailWag = sin(phase * 2.0 * PI).toFloat() * (if (mood == CompanionMood.PR_CELEBRATION) 0.12f else 0.06f)
    path.rewind()
    path.moveTo(cx + w * 0.15f, h * 0.74f + hopY)
    path.quadraticTo(
        cx + w * 0.34f,
        h * (0.62f + tailWag) + hopY,
        cx + w * (0.29f + tailWag * 0.4f),
        h * (0.43f + tailWag) + hopY,
    )
    drawPath(
        path = path,
        color = bodyColor,
        style = tailStroke,
    )

    // Compact body + crisp rim with comfortable bottom margin so paws never touch edges
    drawRoundRect(
        color = bodyColor,
        topLeft = Offset(cx - w * 0.19f, h * 0.50f + hopY),
        size = Size(w * 0.38f, h * 0.32f),
        cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
    )
    drawRoundRect(
        color = rimColor.copy(alpha = 0.58f),
        topLeft = Offset(cx - w * 0.19f, h * 0.50f + hopY),
        size = Size(w * 0.38f, h * 0.32f),
        cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
        style = rimStroke,
    )

    val headCy = h * 0.43f + hopY
    val headR = w * 0.175f
    path.rewind()
    path.moveTo(cx - headR * 0.92f, headCy - headR * 0.18f)
    path.lineTo(cx - headR * 0.68f, headCy - headR * 1.26f)
    path.lineTo(cx - headR * 0.12f, headCy - headR * 0.64f)
    path.close()
    drawPath(path, color = bodyColor)

    path.rewind()
    path.moveTo(cx + headR * 0.92f, headCy - headR * 0.18f)
    path.lineTo(cx + headR * 0.68f, headCy - headR * 1.26f)
    path.lineTo(cx + headR * 0.12f, headCy - headR * 0.64f)
    path.close()
    drawPath(path, color = bodyColor)

    drawCircle(color = innerEar, radius = headR * 0.17f, center = Offset(cx - headR * 0.56f, headCy - headR * 0.74f))
    drawCircle(color = innerEar, radius = headR * 0.17f, center = Offset(cx + headR * 0.56f, headCy - headR * 0.74f))

    drawCircle(color = bodyColor, radius = headR, center = Offset(cx, headCy))
    drawCircle(color = rimColor.copy(alpha = 0.58f), radius = headR, center = Offset(cx, headCy), style = rimStroke)

    val isBlinking = phase > 0.90f && phase < 0.95f
    val eyeY = headCy - headR * 0.04f
    val eyeDx = headR * 0.48f
    when {
        mood == CompanionMood.REST_DAY || isBlinking -> {
            val half = headR * 0.21f
            drawLine(eyeColor, Offset(cx - eyeDx - half, eyeY), Offset(cx - eyeDx + half, eyeY), strokeWidth = 1.35f * density, cap = StrokeCap.Round)
            drawLine(eyeColor, Offset(cx + eyeDx - half, eyeY), Offset(cx + eyeDx + half, eyeY), strokeWidth = 1.35f * density, cap = StrokeCap.Round)
        }
        mood == CompanionMood.TARGET_DONE -> {
            val half = headR * 0.21f
            val peak = headR * 0.17f
            drawLine(eyeColor, Offset(cx - eyeDx - half, eyeY + peak * 0.4f), Offset(cx - eyeDx, eyeY - peak), strokeWidth = 1.35f * density, cap = StrokeCap.Round)
            drawLine(eyeColor, Offset(cx - eyeDx, eyeY - peak), Offset(cx - eyeDx + half, eyeY + peak * 0.4f), strokeWidth = 1.35f * density, cap = StrokeCap.Round)
            drawLine(eyeColor, Offset(cx + eyeDx - half, eyeY + peak * 0.4f), Offset(cx + eyeDx, eyeY - peak), strokeWidth = 1.35f * density, cap = StrokeCap.Round)
            drawLine(eyeColor, Offset(cx + eyeDx, eyeY - peak), Offset(cx + eyeDx + half, eyeY + peak * 0.4f), strokeWidth = 1.35f * density, cap = StrokeCap.Round)
        }
        else -> {
            drawCircle(color = eyeColor, radius = headR * 0.18f, center = Offset(cx - eyeDx, eyeY))
            drawCircle(color = eyeColor, radius = headR * 0.18f, center = Offset(cx + eyeDx, eyeY))
        }
    }

    drawCircle(color = Color(0xFFF4F4F6).copy(alpha = 0.90f), radius = w * 0.046f, center = Offset(cx - w * 0.095f, h * 0.80f + hopY))
    drawCircle(color = Color(0xFFF4F4F6).copy(alpha = 0.90f), radius = w * 0.046f, center = Offset(cx + w * 0.095f, h * 0.80f + hopY))

    if (mood == CompanionMood.LOGGED_SET || mood == CompanionMood.PR_CELEBRATION) {
        drawMiniBarbell(cx = cx, y = h * 0.16f + hopY * 1.1f, halfWidth = w * 0.32f, barColor = palette.textPrimary, plateColor = palette.accent)
    }
    if (mood == CompanionMood.PR_CELEBRATION) {
        drawPrSparks(cx = cx, cy = h * 0.15f + hopY, spread = w * 0.36f, phase = phase, color = palette.prAccent)
    } else if (mood == CompanionMood.REST_DAY) {
        drawSleepDots(cx = cx + w * 0.26f, baseY = h * 0.28f, phase = phase, color = palette.textMuted)
    }
}

private fun DrawScope.drawPixelShiba(
    palette: RepsPalette,
    mood: CompanionMood,
    phase: Float,
    bounce: Float,
    path: Path,
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.48f
    val coat = Color(0xFFDFA052)
    val cream = Color(0xFFFAF0DF)
    val dark = Color(0xFF1F1A17)
    val hopY = when (mood) {
        CompanionMood.PR_CELEBRATION -> -bounce * h * 0.12f
        CompanionMood.LOGGED_SET -> -bounce * h * 0.08f
        else -> -bounce * h * 0.02f
    }

    val wag = sin(phase * 4.0 * PI).toFloat() * (if (mood == CompanionMood.REST_DAY) 0.02f else 0.07f)
    drawCircle(
        color = coat,
        radius = w * 0.082f,
        center = Offset(cx + w * (0.23f + wag * 0.3f), h * (0.57f + wag) + hopY),
    )

    drawRoundRect(
        color = coat,
        topLeft = Offset(cx - w * 0.18f, h * 0.50f + hopY),
        size = Size(w * 0.36f, h * 0.32f),
        cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
    )
    drawOval(
        color = cream,
        topLeft = Offset(cx - w * 0.105f, h * 0.56f + hopY),
        size = Size(w * 0.21f, h * 0.21f),
    )

    val headCy = h * 0.42f + hopY
    val headR = w * 0.18f
    path.rewind()
    path.moveTo(cx - headR * 0.90f, headCy - headR * 0.24f)
    path.lineTo(cx - headR * 0.65f, headCy - headR * 1.24f)
    path.lineTo(cx - headR * 0.10f, headCy - headR * 0.64f)
    path.close()
    drawPath(path, color = coat)

    path.rewind()
    path.moveTo(cx + headR * 0.90f, headCy - headR * 0.24f)
    path.lineTo(cx + headR * 0.65f, headCy - headR * 1.24f)
    path.lineTo(cx + headR * 0.10f, headCy - headR * 0.64f)
    path.close()
    drawPath(path, color = coat)

    drawCircle(color = coat, radius = headR, center = Offset(cx, headCy))
    drawOval(
        color = cream,
        topLeft = Offset(cx - headR * 0.84f, headCy - headR * 0.12f),
        size = Size(headR * 1.68f, headR * 1.00f),
    )

    val isBlinking = phase > 0.90f && phase < 0.95f
    val eyeY = headCy - headR * 0.12f
    val eyeDx = headR * 0.42f
    if (mood == CompanionMood.REST_DAY || isBlinking) {
        drawLine(dark, Offset(cx - eyeDx - 2f * density, eyeY), Offset(cx - eyeDx + 2f * density, eyeY), strokeWidth = 1.4f * density, cap = StrokeCap.Round)
        drawLine(dark, Offset(cx + eyeDx - 2f * density, eyeY), Offset(cx + eyeDx + 2f * density, eyeY), strokeWidth = 1.4f * density, cap = StrokeCap.Round)
    } else {
        drawCircle(color = dark, radius = headR * 0.15f, center = Offset(cx - eyeDx, eyeY))
        drawCircle(color = dark, radius = headR * 0.15f, center = Offset(cx + eyeDx, eyeY))
    }
    drawCircle(color = dark, radius = headR * 0.13f, center = Offset(cx, headCy + headR * 0.21f))

    if (mood == CompanionMood.LOGGED_SET || mood == CompanionMood.PR_CELEBRATION) {
        drawMiniBarbell(cx = cx, y = h * 0.15f + hopY * 1.1f, halfWidth = w * 0.32f, barColor = palette.textPrimary, plateColor = palette.accent)
    }
    if (mood == CompanionMood.PR_CELEBRATION) {
        drawPrSparks(cx = cx, cy = h * 0.15f + hopY, spread = w * 0.36f, phase = phase, color = palette.prAccent)
    } else if (mood == CompanionMood.REST_DAY) {
        drawSleepDots(cx = cx + w * 0.26f, baseY = h * 0.28f, phase = phase, color = palette.textMuted)
    }
}

private fun DrawScope.drawMiniMech(
    palette: RepsPalette,
    mood: CompanionMood,
    phase: Float,
    bounce: Float,
    rimStroke: Stroke,
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.50f
    val chassis = if (palette.isLight) Color(0xFF333A48) else Color(0xFF353D4D)
    val rim = if (palette.isLight) Color(0xFF525B6D) else Color(0xFF63708A)
    val visorColor = if (mood == CompanionMood.PR_CELEBRATION) palette.prAccent else palette.accent
    val bobY = -bounce * h * (if (mood == CompanionMood.PR_CELEBRATION) 0.10f else 0.025f)

    // Antenna with generous headroom so it never clips top
    drawLine(
        color = rim,
        start = Offset(cx, h * 0.29f + bobY),
        end = Offset(cx, h * 0.16f + bobY),
        strokeWidth = 1.4f * density,
        cap = StrokeCap.Round,
    )
    val pulseAlpha = 0.55f + 0.45f * sin(phase * 2.0 * PI).toFloat()
    drawCircle(color = visorColor.copy(alpha = pulseAlpha), radius = 2.0f * density, center = Offset(cx, h * 0.15f + bobY))

    drawRoundRect(
        color = chassis,
        topLeft = Offset(cx - w * 0.195f, h * 0.28f + bobY),
        size = Size(w * 0.39f, h * 0.29f),
        cornerRadius = CornerRadius(4f * density, 4f * density),
    )
    drawRoundRect(
        color = rim,
        topLeft = Offset(cx - w * 0.195f, h * 0.28f + bobY),
        size = Size(w * 0.39f, h * 0.29f),
        cornerRadius = CornerRadius(4f * density, 4f * density),
        style = rimStroke,
    )

    val visorLeft = cx - w * 0.135f
    val visorW = w * 0.27f
    drawRoundRect(
        color = Color(0xFF0A0D12),
        topLeft = Offset(visorLeft, h * 0.36f + bobY),
        size = Size(visorW, h * 0.12f),
        cornerRadius = CornerRadius(2.5f * density, 2.5f * density),
    )
    if (mood != CompanionMood.REST_DAY) {
        val scanFrac = 0.5f + 0.34f * sin(phase * 2.0 * PI).toFloat()
        drawCircle(
            color = visorColor,
            radius = 2.0f * density,
            center = Offset(visorLeft + visorW * scanFrac, h * 0.42f + bobY),
        )
    } else {
        drawLine(
            color = visorColor.copy(alpha = 0.50f),
            start = Offset(visorLeft + 3f * density, h * 0.42f + bobY),
            end = Offset(visorLeft + visorW - 3f * density, h * 0.42f + bobY),
            strokeWidth = 1.2f * density,
        )
    }

    drawRoundRect(
        color = chassis,
        topLeft = Offset(cx - w * 0.16f, h * 0.60f + bobY),
        size = Size(w * 0.32f, h * 0.24f),
        cornerRadius = CornerRadius(3.5f * density, 3.5f * density),
    )

    val curlRaise = if (mood == CompanionMood.LOGGED_SET || mood == CompanionMood.PR_CELEBRATION) bounce * h * 0.18f else 0f
    drawCircle(color = visorColor, radius = 2.1f * density, center = Offset(cx - w * 0.24f, h * 0.68f - curlRaise + bobY))
    drawCircle(color = visorColor, radius = 2.1f * density, center = Offset(cx + w * 0.24f, h * 0.68f - curlRaise + bobY))

    if (mood == CompanionMood.PR_CELEBRATION) {
        drawPrSparks(cx = cx, cy = h * 0.16f + bobY, spread = w * 0.36f, phase = phase, color = palette.prAccent)
    }
}

/**
 * Borderless Kohaku Koi floating over a whisper-soft water sheen (matches sibling pet silhouettes).
 */
private fun DrawScope.drawZenKoi(
    palette: RepsPalette,
    mood: CompanionMood,
    phase: Float,
    bounce: Float,
    path: Path,
    koiOutlineStroke: Stroke,
    rippleStroke: Stroke,
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.50f
    val cy = h * 0.50f
    val pondRadius = minOf(w, h) * 0.45f

    val pondHalo = if (palette.isLight) Color(0xFF93B8DB).copy(alpha = 0.20f) else palette.chartBlue.copy(alpha = 0.15f)
    drawCircle(color = pondHalo, radius = pondRadius, center = Offset(cx, cy))

    val theta = phase * 2.0 * PI
    val fx = cx + pondRadius * 0.25f * sin(theta).toFloat()
    val fy = cy + pondRadius * 0.19f * sin(2.0 * theta).toFloat()
    val vx = pondRadius * 0.25f * cos(theta).toFloat()
    val vy = pondRadius * 0.38f * cos(2.0 * theta).toFloat()
    val angleDeg = (atan2(vy.toDouble(), vx.toDouble()) * 180.0 / PI).toFloat()

    if (mood == CompanionMood.LOGGED_SET || mood == CompanionMood.PR_CELEBRATION) {
        val rippleR = pondRadius * 0.35f + bounce * pondRadius * 0.55f
        val rippleAlpha = (0.55f * (1f - bounce)).coerceIn(0.08f, 0.55f)
        drawCircle(
            color = (if (mood == CompanionMood.PR_CELEBRATION) palette.prAccent else palette.accent).copy(alpha = rippleAlpha),
            radius = rippleR,
            center = Offset(fx, fy),
            style = rippleStroke,
        )
    }

    val koiCream = if (palette.isLight) Color(0xFFFFFDF9) else Color(0xFFF6F5F0)
    val koiVermilion = Color(0xFFE85D32)
    val koiOutline = if (palette.isLight) Color(0xFF334155).copy(alpha = 0.65f) else Color(0xFF0F172A).copy(alpha = 0.65f)
    val finTint = Color(0xFFF28B5B).copy(alpha = 0.85f)

    rotate(degrees = angleDeg, pivot = Offset(fx, fy)) {
        val len = pondRadius * 1.18f
        val bodyH = pondRadius * 0.52f
        val tailFlick = sin(phase * 6.0 * PI).toFloat() * bodyH * 0.28f

        path.rewind()
        path.moveTo(fx + len * 0.04f, fy - bodyH * 0.36f)
        path.quadraticTo(fx - len * 0.10f, fy - bodyH * 0.95f, fx - len * 0.26f, fy - bodyH * 0.55f)
        path.close()
        drawPath(path, color = finTint)

        path.rewind()
        path.moveTo(fx + len * 0.04f, fy + bodyH * 0.36f)
        path.quadraticTo(fx - len * 0.10f, fy + bodyH * 0.95f, fx - len * 0.26f, fy + bodyH * 0.55f)
        path.close()
        drawPath(path, color = finTint)

        path.rewind()
        path.moveTo(fx - len * 0.36f, fy)
        path.quadraticTo(fx - len * 0.58f, fy - bodyH * 0.42f + tailFlick, fx - len * 0.72f, fy - bodyH * 0.58f + tailFlick)
        path.lineTo(fx - len * 0.56f, fy + tailFlick * 0.5f)
        path.lineTo(fx - len * 0.72f, fy + bodyH * 0.58f + tailFlick)
        path.quadraticTo(fx - len * 0.58f, fy + bodyH * 0.42f + tailFlick, fx - len * 0.36f, fy)
        path.close()
        drawPath(path, color = finTint)

        path.rewind()
        path.moveTo(fx + len * 0.48f, fy)
        path.cubicTo(
            fx + len * 0.38f, fy - bodyH * 0.56f,
            fx - len * 0.12f, fy - bodyH * 0.48f,
            fx - len * 0.42f, fy,
        )
        path.cubicTo(
            fx - len * 0.12f, fy + bodyH * 0.48f,
            fx + len * 0.38f, fy + bodyH * 0.56f,
            fx + len * 0.48f, fy,
        )
        path.close()
        drawPath(path, color = koiCream)

        drawCircle(color = koiVermilion, radius = bodyH * 0.26f, center = Offset(fx + len * 0.20f, fy - bodyH * 0.04f))
        drawOval(
            color = koiVermilion,
            topLeft = Offset(fx - len * 0.16f, fy - bodyH * 0.24f),
            size = Size(len * 0.24f, bodyH * 0.48f),
        )
        drawPath(path, color = koiOutline, style = koiOutlineStroke)

        drawCircle(color = Color(0xFF0F172A), radius = bodyH * 0.11f, center = Offset(fx + len * 0.34f, fy - bodyH * 0.17f))
        drawCircle(color = Color(0xFF0F172A), radius = bodyH * 0.11f, center = Offset(fx + len * 0.34f, fy + bodyH * 0.17f))
    }
}

private fun DrawScope.drawMiniBarbell(
    cx: Float,
    y: Float,
    halfWidth: Float,
    barColor: Color,
    plateColor: Color,
) {
    drawLine(
        color = barColor,
        start = Offset(cx - halfWidth, y),
        end = Offset(cx + halfWidth, y),
        strokeWidth = 1.4f * density,
        cap = StrokeCap.Round,
    )
    val plateW = 2.4f * density
    val plateH = 6.2f * density
    drawRoundRect(
        color = plateColor,
        topLeft = Offset(cx - halfWidth + 1.5f * density, y - plateH / 2f),
        size = Size(plateW, plateH),
        cornerRadius = CornerRadius(1f * density, 1f * density),
    )
    drawRoundRect(
        color = plateColor,
        topLeft = Offset(cx + halfWidth - plateW - 1.5f * density, y - plateH / 2f),
        size = Size(plateW, plateH),
        cornerRadius = CornerRadius(1f * density, 1f * density),
    )
}

private fun DrawScope.drawPrSparks(
    cx: Float,
    cy: Float,
    spread: Float,
    phase: Float,
    color: Color,
) {
    val alpha = 0.55f + 0.45f * sin(phase * 4.0 * PI).toFloat()
    drawCircle(color = color.copy(alpha = alpha), radius = 1.6f * density, center = Offset(cx - spread * 0.85f, cy - 2f * density))
    drawCircle(color = color.copy(alpha = alpha), radius = 1.6f * density, center = Offset(cx + spread * 0.85f, cy - 2f * density))
    drawCircle(color = color.copy(alpha = alpha), radius = 1.6f * density, center = Offset(cx, cy - 5f * density))
}

private fun DrawScope.drawSleepDots(
    cx: Float,
    baseY: Float,
    phase: Float,
    color: Color,
) {
    for (i in 0..2) {
        val p = (phase + i * 0.33f) % 1f
        val y = baseY - p * 8f * density
        val x = cx + i * 2.4f * density
        val a = (1f - p).coerceIn(0f, 0.75f)
        drawCircle(color = color.copy(alpha = a), radius = (1.0f + i * 0.25f) * density, center = Offset(x, y))
    }
}
