package com.cutstepssync.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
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
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

enum class CompanionMood {
    IDLE,
    REST_DAY,
    LOGGED_SET,
    PR_CELEBRATION,
    TARGET_DONE,
}

enum class CompanionExerciseStyle {
    OVERHEAD,
    BENCH,
    SQUAT,
    ROW,
    CURL,
    ;

    companion object {
        fun fromExercise(category: String?, name: String?): CompanionExerciseStyle {
            val n = (name ?: "").lowercase()
            val c = (category ?: "").lowercase()
            return when {
                n.contains("squat") || n.contains("leg press") || n.contains("lunge") ||
                    n.contains("bulgarian") || n.contains("deadlift") || n.contains("rdl") ||
                    n.contains("calf") || c == "legs" -> SQUAT
                n.contains("bench") || n.contains("chest") || n.contains("fly") ||
                    n.contains("pec") || n.contains("push-up") || n.contains("pushup") ||
                    n.contains("dip") || c == "chest" -> BENCH
                n.contains("row") || n.contains("pull-up") || n.contains("pullup") ||
                    n.contains("pulldown") || n.contains("lat") || n.contains("chin") ||
                    c == "back" -> ROW
                n.contains("curl") || n.contains("tricep") || n.contains("pushdown") ||
                    n.contains("extension") || n.contains("skull") ||
                    c == "arms" || c == "biceps" || c == "triceps" -> CURL
                else -> OVERHEAD
            }
        }
    }
}

internal enum class CompanionRestActivity {
    NONE,
    WATER_SIP,
    TOWEL_WIPE,
    DROWSY,
}

private fun resolveRestActivity(nowMs: Long, lastSetTimestampMs: Long?): CompanionRestActivity {
    if (lastSetTimestampMs == null || lastSetTimestampMs <= 0L) return CompanionRestActivity.NONE
    val elapsedSec = ((nowMs - lastSetTimestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        elapsedSec < 35L -> CompanionRestActivity.NONE
        elapsedSec < 110L -> CompanionRestActivity.WATER_SIP
        elapsedSec < 185L -> CompanionRestActivity.TOWEL_WIPE
        elapsedSec >= 300L -> CompanionRestActivity.DROWSY
        else -> CompanionRestActivity.NONE
    }
}

/**
 * Crisp integer-scaled `24×24` living pixel-art gym companion rendered via pre-baked `ImageBitmap`
 * (`FilterQuality.None`) with 5 completely distinct species mechanics:
 * - **Bento** (Tuxedo Acrobat Cat): parkour pounce, particle-batting hunter, cardboard box on import
 * - **Kip** (Pocket Winged Dragon): airborne hover over detached shadow, mini plate hoard, PR flame breath
 * - **Byte** (Hovering Retro CRT Bot): live `10×6` dynamic OLED telemetry face, tractor beam, thrusters
 * - **Sora** (World-Chameleon Spirit Koi): 9-world palette morph, sine ribbon wake, Dragon Gate PR leap
 * - **Yuzu** (Deadpan Capybara): cruiser skateboard, spring-physics session stacker, Deal-With-It shades & onsen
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
    exerciseStyle: CompanionExerciseStyle = CompanionExerciseStyle.OVERHEAD,
    lastSetTimestampMs: Long? = null,
    cosmeticId: CompanionCosmeticId = LocalCompanionCosmetic.current,
    wanderRange: Dp = 0.dp,
    forceWalkingPreview: Boolean = false,
    registerAsInlineAnchor: Boolean = true,
    onTap: (() -> Unit)? = null,
) {
    if (companionId == GymCompanionId.NONE) return

    val context = LocalContext.current
    val palette = LocalRepsPalette.current
    val worldStyle = palette.id.ambientStyle
    val motionLevel = LocalThemeMotionLevel.current
    val reduceMotion = LocalReduceMotion.current
    val director = LocalCompanionDirector.current
    val worldEvents = LocalWorldEventState.current
    val circadian = LocalCircadianState.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val shouldAnimate = animate && isResumed && !reduceMotion && motionLevel != ThemeMotionLevel.OFF

    // Claim single-companion ownership so BottomEdgeCompanionStage smoothly ducks while this badge is live
    if (registerAsInlineAnchor && animate) {
        DisposableEffect(director, companionId) {
            director.registerInlineBadge()
            onDispose { director.unregisterInlineBadge() }
        }
    }

    var tapNonce by remember { mutableIntStateOf(0) }
    var tapPetting by remember { mutableStateOf(false) }
    LaunchedEffect(tapNonce) {
        if (tapNonce > 0) {
            tapPetting = true
            delay(1050L)
            tapPetting = false
        }
    }

    // Event-driven between-set life scheduler (wakes only at threshold boundaries — zero polling!)
    var restActivity by remember { mutableStateOf(CompanionRestActivity.NONE) }
    LaunchedEffect(lastSetTimestampMs, mood, animate, isResumed) {
        if (!animate || !isResumed || mood != CompanionMood.IDLE || lastSetTimestampMs == null || lastSetTimestampMs <= 0L) {
            restActivity = CompanionRestActivity.NONE
            return@LaunchedEffect
        }
        while (true) {
            val now = System.currentTimeMillis()
            restActivity = resolveRestActivity(now, lastSetTimestampMs)
            val elapsedSec = ((now - lastSetTimestampMs) / 1000L).coerceAtLeast(0L)
            val nextBoundary = REST_THRESHOLDS_SEC.firstOrNull { it > elapsedSec } ?: break
            delay(((nextBoundary - elapsedSec) * 1000L + 250L).coerceAtMost(300_000L))
        }
    }

    // Optional gentle curious stroll on wide open stages (EmptyDayState / Theme Studio preview)
    val wanderOffsetAnim = remember(companionId) { Animatable(0f) }
    var isWandering by remember(companionId) { mutableStateOf(false) }
    var wanderFacingLeft by remember(companionId) { mutableStateOf(false) }
    LaunchedEffect(shouldAnimate, wanderRange, forceWalkingPreview, mood, companionId) {
        val maxSpanDp = wanderRange.value
        if (!shouldAnimate || (maxSpanDp <= 1f && !forceWalkingPreview) || mood == CompanionMood.REST_DAY) {
            isWandering = false
            wanderOffsetAnim.snapTo(0f)
            return@LaunchedEffect
        }
        val halfSpan = if (maxSpanDp > 1f) maxSpanDp * 0.45f else 18f
        if (forceWalkingPreview) {
            isWandering = true
            wanderFacingLeft = true
            wanderOffsetAnim.animateTo(-halfSpan, tween(420, easing = FastOutSlowInEasing))
            wanderFacingLeft = false
            wanderOffsetAnim.animateTo(halfSpan, tween(760, easing = FastOutSlowInEasing))
            wanderFacingLeft = true
            wanderOffsetAnim.animateTo(0f, tween(420, easing = FastOutSlowInEasing))
            wanderFacingLeft = false
            isWandering = false
            return@LaunchedEffect
        }
        var stepSeed = 1
        while (true) {
            delay(5200L + (hash01(stepSeed, 31) * 4200L).toLong())
            if (mood != CompanionMood.IDLE || tapPetting) continue
            val target = (hash01(stepSeed, 73) * 2f - 1f) * halfSpan
            if (abs(target - wanderOffsetAnim.value) < 4f) {
                stepSeed++
                continue
            }
            wanderFacingLeft = target < wanderOffsetAnim.value
            isWandering = true
            val dist = abs(target - wanderOffsetAnim.value)
            val durMs = ((dist / 26f) * 1000f).toInt().coerceIn(420, 1400)
            wanderOffsetAnim.animateTo(target, tween(durMs, easing = FastOutSlowInEasing))
            isWandering = false
            stepSeed++
        }
    }

    val isBurst = tapPetting || isWandering || forceWalkingPreview ||
        mood == CompanionMood.LOGGED_SET || mood == CompanionMood.PR_CELEBRATION
    val elapsedState = remember(companionId) { mutableDoubleStateOf(1.25) }
    LaunchedEffect(shouldAnimate, animate, reduceMotion, motionLevel, companionId, isBurst) {
        if (!animate || reduceMotion || motionLevel == ThemeMotionLevel.OFF) {
            elapsedState.doubleValue = 1.25
            return@LaunchedEffect
        }
        if (!shouldAnimate) return@LaunchedEffect
        val fps = if (isBurst) 30 else 15
        runPacedMonotonicClock(
            targetFps = fps,
            initialElapsedSec = elapsedState.doubleValue,
            onElapsedSec = { elapsedState.doubleValue = it },
        )
    }

    val atlas = remember(companionId, palette.id, worldStyle, palette.accent, palette.prAccent, palette.isLight) {
        PixelPetSprites.bakeAtlas(companionId, palette, worldStyle)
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
    // Seamless single-companion handoff: stay faded while bottom promenade pet walks to Log tab
    val awaitingArrival = registerAsInlineAnchor &&
        animate &&
        (director.isPromenadeWalking || director.activeTabIndex != 0)
    val inlineHandoffAlpha = animateFloatAsState(
        targetValue = if (awaitingArrival) 0f else 1f,
        animationSpec = tween(durationMillis = 170),
        label = "companion_inline_handoff",
    )

    val totalWidth = if (wanderRange > 0.dp) width + wanderRange else width

    Box(
        modifier = modifier
            .size(width = totalWidth, height = height)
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
                            RepsHaptics.performPetTap(context)
                            director.emit(CompanionEventKind.PETTED, worldEvents = worldEvents)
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
                alpha = inlineHandoffAlpha.value
            }
            .drawWithCache {
                val helmetStroke = Stroke(width = 1.15f * density)
                val umbrellaStroke = Stroke(width = 1.1f * density, cap = StrokeCap.Round)
                val scarfPath = Path()
                onDrawBehind {
                    val t = elapsedState.doubleValue
                    val boxW = width.toPx()
                    val boxH = height.toPx()
                    val baseOriginX = (size.width - boxW) * 0.5f + wanderOffsetAnim.value.dp.toPx()
                    val directorAction = if (animate) director.resolveActiveEvent() else ResolvedCompanionAction(CompanionEventKind.NONE, 0f, PetEmoteKind.NONE)

                    drawLivingCompanion(
                        companionId = companionId,
                        atlas = atlas,
                        palette = palette,
                        worldStyle = worldStyle,
                        cosmeticId = cosmeticId,
                        mood = mood,
                        activeAction = directorAction,
                        exerciseStyle = exerciseStyle,
                        restActivity = if (tapPetting || mood != CompanionMood.IDLE) CompanionRestActivity.NONE else restActivity,
                        t = t,
                        originX = baseOriginX,
                        originY = 0f,
                        boxW = boxW,
                        boxH = boxH,
                        facingLeft = wanderFacingLeft,
                        isWalking = isWandering || forceWalkingPreview,
                        tapPetting = tapPetting,
                        showThemeAccessory = showThemeAccessory,
                        todaySetsCount = director.todaySetsCount,
                        hasWeighInToday = director.hasWeighInToday,
                        hasPrToday = director.hasPrToday || mood == CompanionMood.PR_CELEBRATION,
                        activeTabIndex = director.activeTabIndex,
                        sessionProgress = worldEvents.sessionProgress,
                        externalSquash = 0f,
                        detachedShadowY = null,
                        isLateNight = circadian.isLateNight,
                        helmetStroke = helmetStroke,
                        umbrellaStroke = umbrellaStroke,
                        scarfPath = scarfPath,
                    )
                }
            },
    )
}

/**
 * Single-source-of-truth zero-allocation renderer shared by inline [GymCompanionBadge] AND the
 * global [BottomEdgeCompanionStage] so all 5 species look and behave identically everywhere.
 */
internal fun DrawScope.drawLivingCompanion(
    companionId: GymCompanionId,
    atlas: BakedPetAtlas,
    palette: RepsPalette,
    worldStyle: AmbientThemeStyle,
    cosmeticId: CompanionCosmeticId,
    mood: CompanionMood,
    activeAction: ResolvedCompanionAction,
    exerciseStyle: CompanionExerciseStyle,
    restActivity: CompanionRestActivity,
    t: Double,
    originX: Float,
    originY: Float,
    boxW: Float,
    boxH: Float,
    facingLeft: Boolean,
    isWalking: Boolean,
    tapPetting: Boolean,
    showThemeAccessory: Boolean,
    todaySetsCount: Int,
    hasWeighInToday: Boolean,
    hasPrToday: Boolean,
    activeTabIndex: Int,
    sessionProgress: Float,
    externalSquash: Float,
    detachedShadowY: Float?,
    isLateNight: Boolean = false,
    helmetStroke: Stroke,
    umbrellaStroke: Stroke,
    scarfPath: Path,
) {
    val effectiveKind = activeAction.kind
    val isCelebrate = mood == CompanionMood.PR_CELEBRATION ||
        effectiveKind == CompanionEventKind.PR_HIT ||
        effectiveKind == CompanionEventKind.WORKOUT_FINISHED ||
        effectiveKind == CompanionEventKind.IMPORT_SUCCEEDED ||
        effectiveKind == CompanionEventKind.EXPORT_SUCCEEDED ||
        effectiveKind == CompanionEventKind.POSTER_SHARED
    val isSurprised = effectiveKind == CompanionEventKind.SYNC_FAILED || effectiveKind == CompanionEventKind.ITEM_DELETED
    val isWorking = effectiveKind == CompanionEventKind.SYNC_STARTED || effectiveKind == CompanionEventKind.IMPORT_STARTED
    val isLift = mood == CompanionMood.LOGGED_SET || effectiveKind == CompanionEventKind.SET_LOGGED
    val isSleep = mood == CompanionMood.REST_DAY ||
        restActivity == CompanionRestActivity.DROWSY ||
        effectiveKind == CompanionEventKind.SLEEP_LOGGED

    val pose = resolveSpritePose(
        mood = mood,
        tapPetting = tapPetting,
        isWalking = isWalking,
        isCelebrate = isCelebrate,
        isSurprised = isSurprised,
        isWorking = isWorking,
        isLift = isLift,
        isSleep = isSleep,
        t = t,
    )
    val frameBitmap = atlas.frames[pose] ?: atlas.frames[PetSpritePose.IDLE_A] ?: return

    val scalePx = minOf(boxW / atlas.gridW, boxH / atlas.gridH).toInt().coerceAtLeast(1)
    val px = scalePx.toFloat()
    val dstW = atlas.gridW * scalePx
    val dstH = atlas.gridH * scalePx
    val dstX = (originX + (boxW - dstW) * 0.5f).toInt()
    val dstY = (originY + (boxH - dstH)).toInt()
    val anchors = PixelPetSprites.anchorsFor(companionId, isSleeping = isSleep)

    // Species-authentic vertical kinematics (no generic identical bounce!)
    val isSquatLift = isLift && exerciseStyle == CompanionExerciseStyle.SQUAT && companionId == GymCompanionId.IRON_CAT
    val squatDip = if (isSquatLift) (0.5f + 0.5f * sin(t * 5.6).toFloat()) else 0f
    val hoverPx = when {
        isSleep -> 0f
        companionId == GymCompanionId.EMBER_DRAKE -> (2.2f + sin(t * 4.4).toFloat() * 1.1f) * px
        companionId == GymCompanionId.MINI_MECH -> (1.1f + sin(t * 3.4).toFloat() * 0.55f) * px
        companionId == GymCompanionId.ZEN_KOI -> sin(t * 3.2).toFloat() * 1.5f * px
        else -> 0f
    }
    val hopWave = when {
        isCelebrate && companionId == GymCompanionId.CAPY_BRO -> 0f // Yuzu stays deadpan unbothered!
        isCelebrate -> abs(sin(t * 7.0)).toFloat()
        isLift && !isSquatLift && companionId != GymCompanionId.CAPY_BRO -> abs(sin(t * 5.6)).toFloat() * 0.7f
        tapPetting -> abs(sin(t * 7.8)).toFloat() * 0.85f
        isSurprised -> (1f - activeAction.progress) * 0.55f
        isWalking && companionId == GymCompanionId.IRON_CAT -> abs(sin(t * 11.0)).toFloat() * 0.55f
        else -> 0f
    }
    val hopOffsetPx = if (isSquatLift) {
        (squatDip * px * 1.1f).toInt()
    } else {
        -(hoverPx + hopWave * px * 2.1f).toInt()
    }

    val squashX = when {
        externalSquash > 0.01f -> 1f + externalSquash * 0.12f
        companionId == GymCompanionId.MINI_MECH || companionId == GymCompanionId.CAPY_BRO -> 1f
        isSquatLift -> 1f + squatDip * 0.10f
        else -> 1f - hopWave * 0.055f
    }
    val squashY = when {
        externalSquash > 0.01f -> 1f - externalSquash * 0.12f
        companionId == GymCompanionId.MINI_MECH || companionId == GymCompanionId.CAPY_BRO -> 1f
        isSquatLift -> 1f - squatDip * 0.12f
        else -> 1f + hopWave * 0.065f
    }

    // 1. Grounded contact shadow (detached cleanly under airborne Kip or leaping Sora!)
    val shadowAlpha = if (palette.isLight) 0.15f else 0.34f
    val elevationNorm = ((hoverPx / (px * 4f)) + hopWave * 0.45f).coerceIn(0f, 1f)
    val shadowW = dstW * (0.62f - elevationNorm * 0.18f + squatDip * 0.08f)
    val shadowH = (px * 1.35f).coerceAtLeast(2f)
    val shadowCenterY = (detachedShadowY ?: (originY + boxH)) - shadowH * 0.7f
    drawOval(
        color = Color.Black.copy(alpha = shadowAlpha),
        topLeft = Offset(originX + (boxW - shadowW) * 0.5f, shadowCenterY - shadowH * 0.5f),
        size = Size(shadowW, shadowH),
    )

    // 2. Species back-layer ground props (Sora's Dragon Gate ring on PR/celebration)
    if (companionId == GymCompanionId.ZEN_KOI && isCelebrate) {
        drawSoraDragonGateRing(
            cx = originX + boxW * 0.5f,
            cy = originY + boxH * 0.52f,
            px = px,
            t = t,
            outerStroke = helmetStroke,
            innerStroke = umbrellaStroke,
        )
    }

    // 3. Draw crisp 24x24 pixel sprite + attached species overlays inside integer-aligned transform
    val spriteTopY = (dstY + hopOffsetPx).toFloat()
    val pivot = Offset(dstX + dstW * 0.5f, dstY + dstH.toFloat())
    val flipX = if (facingLeft) -squashX else squashX
    val needsTransform = facingLeft || abs(squashX - 1f) > 0.002f || abs(squashY - 1f) > 0.002f

    fun DrawScope.drawSpriteAndAttachments() {
        // Sora's sinusoidal water/stardust wake trail behind tail
        if (companionId == GymCompanionId.ZEN_KOI && !isSleep) {
            drawSoraWakeTrail(dstX.toFloat(), spriteTopY, px, worldStyle, t)
        }

        drawImage(
            image = frameBitmap,
            dstOffset = IntOffset(dstX, dstY + hopOffsetPx),
            dstSize = IntSize(dstW, dstH),
            filterQuality = FilterQuality.None,
        )

        // Byte's LIVE programmable 10x6 OLED screen overlay (Radar, Equalizer, Progress bar, Scale, BSOD, DVD!)
        if (companionId == GymCompanionId.MINI_MECH) {
            drawByteLiveCrtOverlay(
                dstX = dstX.toFloat(),
                dstY = spriteTopY,
                px = px,
                palette = palette,
                worldStyle = worldStyle,
                actionKind = effectiveKind,
                isCelebrate = isCelebrate,
                isWorking = isWorking,
                isSurprised = isSurprised,
                isSleep = isSleep,
                activeTabIndex = activeTabIndex,
                t = t,
                radarStroke = umbrellaStroke,
            )
        }

        // Kip's live session tail flame boost + PR pixel flame breath cone (steaming in Tokyo Rain!)
        if (companionId == GymCompanionId.EMBER_DRAKE) {
            drawKipFireAndSteam(
                dstX = dstX.toFloat(),
                dstY = spriteTopY,
                px = px,
                worldStyle = worldStyle,
                isCelebrate = isCelebrate,
                isLift = isLift,
                isSleep = isSleep,
                sessionProgress = sessionProgress,
                t = t,
            )
        }

        // Yuzu's progressive daily session head stack (towel, mini plate, rubber ducky!) + Cedar Onsen tub!
        if (companionId == GymCompanionId.CAPY_BRO) {
            drawYuzuStackAndOnsen(
                dstX = dstX.toFloat(),
                dstY = spriteTopY,
                px = px,
                worldStyle = worldStyle,
                todaySetsCount = todaySetsCount,
                hasWeighInToday = hasWeighInToday,
                isWorkoutFinished = effectiveKind == CompanionEventKind.WORKOUT_FINISHED,
                isWalking = isWalking,
                isSurprised = isSurprised,
                isSleep = isSleep,
                t = t,
            )
        }

        // Bento's mischievous OLED laser-dot / world-particle batting play!
        if (companionId == GymCompanionId.IRON_CAT && !isSleep && !isLift && !isWalking) {
            drawBentoHunterPlay(
                dstX = dstX.toFloat(),
                dstY = spriteTopY,
                px = px,
                palette = palette,
                worldStyle = worldStyle,
                isImportPop = effectiveKind == CompanionEventKind.IMPORT_SUCCEEDED,
                t = t,
            )
        }

        // Pose-anchored earned milestone cosmetic (automatically skips floating headgear while sleeping!)
        if (cosmeticId != CompanionCosmeticId.NONE) {
            drawMilestoneCosmetic(
                cosmeticId = cosmeticId,
                companionId = companionId,
                anchors = anchors,
                isSleep = isSleep,
                dstX = dstX.toFloat(),
                dstY = spriteTopY,
                px = px,
                t = t,
                isActiveLift = isLift || isCelebrate,
            )
        }

        // Single-source-of-truth exercise equipment (dark-outlined, zero double barbells!)
        if (isLift) {
            drawSpeciesLiftEquipment(
                companionId = companionId,
                style = exerciseStyle,
                palette = palette,
                anchors = anchors,
                dstX = dstX.toFloat(),
                dstY = spriteTopY,
                px = px,
                t = t,
            )
            // Leg-day knee sleeves on bipedal companions during squats (zero guilt, subtle lift-memory craft!)
            if (exerciseStyle == CompanionExerciseStyle.SQUAT &&
                (companionId == GymCompanionId.IRON_CAT || companionId == GymCompanionId.EMBER_DRAKE || companionId == GymCompanionId.CAPY_BRO)
            ) {
                val kneeY = spriteTopY + px * 19.2f
                drawRect(palette.accent, Offset(dstX + px * 7.2f, kneeY), Size(px * 2.4f, px * 1.3f))
                drawRect(palette.accent, Offset(dstX + px * 13.6f, kneeY), Size(px * 2.4f, px * 1.3f))
            }
            // Late-night session warm brow headlamp glint (22:00–04:30)
            if (isLateNight && companionId != GymCompanionId.ZEN_KOI) {
                val lampX = dstX + 13.5f * px
                val lampY = spriteTopY + (anchors.headTopY + 1.8f) * px
                drawRect(Color(0xFFFFF2B2).copy(alpha = 0.92f), Offset(lampX, lampY), Size(px * 1.5f, px * 1.2f))
                drawRect(Color(0xFFFFE58A).copy(alpha = 0.24f), Offset(lampX + px * 1.4f, lampY - px * 0.4f), Size(px * 3.8f, px * 2.0f))
            }
        }

        // Ambient between-set life prop (dark-outlined water bottle / gym towel — zero timer UI)
        if (restActivity == CompanionRestActivity.WATER_SIP || restActivity == CompanionRestActivity.TOWEL_WIPE) {
            drawRestActivityProp(
                activity = restActivity,
                dstX = dstX.toFloat(),
                dstY = spriteTopY,
                px = px,
                t = t,
            )
        }

        // Theme-reactive pose-anchored world accessories across all 9 living worlds
        if (showThemeAccessory && !isSleep) {
            drawWorldReactiveAccessory(
                style = worldStyle,
                companionId = companionId,
                cosmeticId = cosmeticId,
                anchors = anchors,
                t = t,
                dstX = dstX.toFloat(),
                dstY = spriteTopY,
                px = px,
                helmetStroke = helmetStroke,
                umbrellaStroke = umbrellaStroke,
                scarfPath = scarfPath,
            )
        }
    }

    if (needsTransform) {
        scale(scaleX = flipX, scaleY = squashY, pivot = pivot) {
            drawSpriteAndAttachments()
        }
    } else {
        drawSpriteAndAttachments()
    }

    // 4. Crisp 11x10 pixel speech emote bubble (drawn unflipped so glyphs never mirror!)
    val emoteKind = when {
        tapPetting -> PetEmoteKind.HEART
        activeAction.emote != PetEmoteKind.NONE -> activeAction.emote
        mood == CompanionMood.PR_CELEBRATION -> PetEmoteKind.STAR
        mood == CompanionMood.TARGET_DONE -> PetEmoteKind.CHECK
        else -> PetEmoteKind.NONE
    }
    if (emoteKind != PetEmoteKind.NONE) {
        val emoteBmp = PixelEmoteSprites.getBitmap(emoteKind, palette.accent)
        if (emoteBmp != null) {
            val emoteScale = (scalePx * 0.72f).toInt().coerceAtLeast(1)
            val ew = PixelEmoteSprites.W * emoteScale
            val eh = PixelEmoteSprites.H * emoteScale
            val bob = (sin(t * 5.0).toFloat() * px * 0.55f).toInt()
            val ex = (dstX + (anchors.emoteCenterX + 1.5f) * px - ew * 0.5f).toInt()
                .coerceIn(originX.toInt(), (originX + boxW - ew).toInt().coerceAtLeast(originX.toInt()))
            val ey = (spriteTopY + (anchors.emoteBottomY - 1.5f) * px - eh + bob).toInt()
                .coerceAtLeast(originY.toInt())
            drawImage(
                image = emoteBmp,
                dstOffset = IntOffset(ex, ey),
                dstSize = IntSize(ew, eh),
                filterQuality = FilterQuality.None,
            )
        }
    }

    // 5. Crisp micro-VFX overlays (confetti on finish/import, sparkles on PR, hearts on tap, zZz on sleep)
    when {
        effectiveKind == CompanionEventKind.WORKOUT_FINISHED || effectiveKind == CompanionEventKind.IMPORT_SUCCEEDED ->
            drawPixelConfettiBurst(originX, originY, boxW, boxH, px, t)
        tapPetting -> drawFloatingPixelHearts(originX, originY, boxW, boxH, px, t, Color(0xFFFF6E96))
        isCelebrate -> drawPixelPrSparkles(originX, originY, boxW, boxH, px, t, palette.prAccent)
        isLift -> drawPixelEffortGlint(originX, originY, boxW, boxH, px, t, palette.accent)
        isSleep -> drawFloatingPixelZzz(originX, originY, boxW, boxH, px, t, palette.textMuted)
    }
}

private fun resolveSpritePose(
    mood: CompanionMood,
    tapPetting: Boolean,
    isWalking: Boolean,
    isCelebrate: Boolean,
    isSurprised: Boolean,
    isWorking: Boolean,
    isLift: Boolean,
    isSleep: Boolean,
    t: Double,
): PetSpritePose = when {
    isCelebrate -> if ((floor(t * 6.0).toInt() % 2) == 0) PetSpritePose.CELEBRATE_A else PetSpritePose.CELEBRATE_B
    isSurprised -> PetSpritePose.SURPRISED
    tapPetting -> PetSpritePose.HAPPY
    isLift -> if ((floor(t * 5.2).toInt() % 2) == 0) PetSpritePose.LIFT_A else PetSpritePose.LIFT_B
    isWorking -> if ((floor(t * 3.6).toInt() % 2) == 0) PetSpritePose.WORKING_A else PetSpritePose.WORKING_B
    isWalking -> if ((floor(t * 6.8).toInt() % 2) == 0) PetSpritePose.WALK_A else PetSpritePose.WALK_B
    isSleep -> if ((floor(t * 1.1).toInt() % 2) == 0) PetSpritePose.SLEEP_A else PetSpritePose.SLEEP_B
    mood == CompanionMood.TARGET_DONE -> if ((floor(t * 2.0).toInt() % 2) == 0) PetSpritePose.HAPPY else PetSpritePose.IDLE_A
    else -> {
        val win = floor(t / 4.2).toInt()
        val local = (t - win * 4.2).toFloat()
        val blinkAt = 0.55f + hash01(win, 11) * 2.8f
        val doubleBlink = hash01(win, 29) < 0.22f
        val isBlinking = (local in blinkAt..(blinkAt + 0.14f)) ||
            (doubleBlink && local in (blinkAt + 0.24f)..(blinkAt + 0.37f))
        when {
            isBlinking -> PetSpritePose.BLINK
            (floor(t * 2.0).toInt() % 2) == 0 -> PetSpritePose.IDLE_A
            else -> PetSpritePose.IDLE_B
        }
    }
}

// ============================================================================
// SPECIES-SPECIFIC SIGNATURE RENDERERS (Zero Per-Frame Allocations)
// ============================================================================

private fun DrawScope.drawByteLiveCrtOverlay(
    dstX: Float,
    dstY: Float,
    px: Float,
    palette: RepsPalette,
    worldStyle: AmbientThemeStyle,
    actionKind: CompanionEventKind,
    isCelebrate: Boolean,
    isWorking: Boolean,
    isSurprised: Boolean,
    isSleep: Boolean,
    activeTabIndex: Int,
    t: Double,
    radarStroke: Stroke,
) {
    // Byte's recessed 8x6 live OLED screen sits at cols 8..15, rows 8..13
    val sx = dstX + px * 8f
    val sy = dstY + px * 8f
    val screenBg = if (palette.isLight && worldStyle == AmbientThemeStyle.SUNLIGHT) Color(0xFF8FA368) else Color(0xFF131B2B)
    val fg = if (palette.isLight && worldStyle == AmbientThemeStyle.SUNLIGHT) Color(0xFF1F3019) else palette.accent
    val hi = if (palette.isLight && worldStyle == AmbientThemeStyle.SUNLIGHT) Color(0xFF2D4822) else Color(0xFF66F0FF)

    when {
        isWorking -> {
            // Live Sync Radar / Import 6-segment retro progress bar!
            drawRect(screenBg, Offset(sx, sy), Size(px * 8f, px * 6f))
            if (actionKind == CompanionEventKind.IMPORT_STARTED) {
                val filled = ((floor(t * 4.5).toInt() % 6) + 1)
                drawRect(fg.copy(alpha = 0.35f), Offset(sx + px * 1f, sy + px * 2f), Size(px * 6f, px * 2f))
                drawRect(hi, Offset(sx + px * 1f, sy + px * 2f), Size(px * filled.toFloat(), px * 2f))
            } else {
                // Rotating radar sweep dot + pulsing antenna rings
                val sweep = (floor(t * 7.0).toInt() % 6)
                drawRect(hi, Offset(sx + px * (1f + sweep), sy + px * 2f), Size(px * 1.5f, px * 2f))
                drawRect(fg.copy(alpha = 0.55f), Offset(sx + px * (1f + ((sweep + 4) % 6)), sy + px * 3f), Size(px, px))
            }
            // Pulsing radar arc off roof antenna!
            val ringP = ((t * 1.8) % 1.0).toFloat()
            drawCircle(
                color = hi.copy(alpha = (1f - ringP) * 0.72f),
                radius = px * (2.5f + ringP * 5.0f),
                center = Offset(dstX + px * 11.5f, dstY + px * 2.2f),
                style = radarStroke,
            )
        }
        isCelebrate || activeTabIndex == 2 -> {
            // Live 4-bar audio/PR equalizer dancing inside CRT!
            if (isCelebrate || worldStyle == AmbientThemeStyle.SYNTHWAVE) {
                drawRect(screenBg, Offset(sx, sy), Size(px * 8f, px * 6f))
                for (bar in 0 until 4) {
                    val h = (1 + ((sin(t * 9.0 + bar * 1.7) * 0.5 + 0.5) * 4.5).toInt()).coerceIn(1, 5)
                    val col = if (isCelebrate && bar % 2 == 0) palette.prAccent else fg
                    drawRect(col, Offset(sx + px * (0.5f + bar * 2f), sy + px * (5.5f - h)), Size(px * 1.3f, px * h.toFloat()))
                }
            }
        }
        isSurprised -> {
            // Brief classic CRT static scanline flicker
            val glitchY = sy + px * ((floor(t * 18.0).toInt() % 5).toFloat())
            drawRect(Color(0xFFFF6B8A).copy(alpha = 0.65f), Offset(sx, glitchY), Size(px * 8f, px * 1.0f))
        }
        actionKind == CompanionEventKind.WEIGHT_LOGGED -> {
            // Analog scale dial needle sweeping to dead-center!
            drawRect(screenBg, Offset(sx, sy), Size(px * 8f, px * 6f))
            drawRect(fg.copy(alpha = 0.4f), Offset(sx + px, sy + px * 4f), Size(px * 6f, px))
            val nx = 3.5f + sin(t * 8.0).toFloat() * 1.6f
            drawRect(hi, Offset(sx + px * nx, sy + px * 1.2f), Size(px, px * 3f))
        }
        actionKind == CompanionEventKind.POSTER_SHARED -> {
            // Crisp [◉] camera shutter glint
            drawRect(Color.White.copy(alpha = 0.72f), Offset(sx, sy), Size(px * 8f, px * 6f))
            drawRect(screenBg, Offset(sx + px * 2f, sy + px * 1.5f), Size(px * 4f, px * 3f))
            drawRect(hi, Offset(sx + px * 3f, sy + px * 2.2f), Size(px * 2f, px * 1.6f))
        }
        isSleep -> {
            // Classic dimmed amber bouncing DVD-corner pixel screensaver!
            val bx = abs(((t * 1.4) % 2.0) - 1.0).toFloat() * 5.5f
            val by = abs(((t * 1.1) % 2.0) - 1.0).toFloat() * 3.5f
            drawRect(Color(0xFFFFB84D).copy(alpha = 0.80f), Offset(sx + px * (0.8f + bx), sy + px * (1.0f + by)), Size(px * 1.4f, px * 1.2f))
        }
        else -> Unit
    }
}

private fun DrawScope.drawKipFireAndSteam(
    dstX: Float,
    dstY: Float,
    px: Float,
    worldStyle: AmbientThemeStyle,
    isCelebrate: Boolean,
    isLift: Boolean,
    isSleep: Boolean,
    sessionProgress: Float,
    t: Double,
) {
    val flameCore = when (worldStyle) {
        AmbientThemeStyle.ABYSSAL_DRIFT -> Color(0xFF7CFDF4)
        AmbientThemeStyle.SYNTHWAVE -> Color(0xFF56F0FF)
        AmbientThemeStyle.LIQUID_PRISM -> Color(0xFF5CEAF5)
        else -> Color(0xFFFFE57A)
    }
    val flameOuter = when (worldStyle) {
        AmbientThemeStyle.ABYSSAL_DRIFT -> Color(0xFF28B8E8)
        AmbientThemeStyle.SYNTHWAVE -> Color(0xFFFF4D94)
        AmbientThemeStyle.LIQUID_PRISM -> Color(0xFFFF7EB8)
        else -> Color(0xFFFF6B2B)
    }

    // Live session-scaled tail flame glow + Tokyo Rain hiss steam!
    if (!isSleep) {
        val tailX = dstX + px * 21.0f
        val tailY = dstY + px * (12.0f + sin(t * 8.0).toFloat() * 0.6f)
        val flameBoost = 1.0f + sessionProgress.coerceIn(0f, 1f) * 0.7f
        drawRect(flameOuter.copy(alpha = 0.85f), Offset(tailX, tailY - px * flameBoost), Size(px * 1.4f, px * 1.6f * flameBoost))
        drawRect(flameCore, Offset(tailX + px * 0.2f, tailY - px * 0.4f), Size(px * 0.9f, px * 0.9f))

        if (worldStyle == AmbientThemeStyle.TOKYO_RAIN) {
            // Raindrops hitting Kip's flame tail hiss into tiny rising white steam puffs!
            val p = ((t * 1.4) % 1.0).toFloat()
            val steamA = (1f - p) * 0.75f
            drawRect(Color(0xFFF0F6FF).copy(alpha = steamA), Offset(tailX - px * 0.5f, tailY - px * (2.5f + p * 4.5f)), Size(px * 1.4f, px * 1.2f))
        }
    }

    // PR / Heavy-set horizontal pixel flame breath cone!
    if (isCelebrate || isLift) {
        val reach = if (isCelebrate) 7.0f else 4.2f
        val pulse = 0.65f + 0.35f * sin(t * 14.0).toFloat()
        val fx = dstX + px * 15.0f
        val fy = dstY + px * 10.2f
        drawRect(flameOuter.copy(alpha = 0.88f * pulse), Offset(fx, fy - px * 0.6f), Size(px * reach, px * 2.2f))
        drawRect(flameCore.copy(alpha = 0.95f * pulse), Offset(fx, fy - px * 0.2f), Size(px * reach * 0.68f, px * 1.3f))
    }
}

private fun DrawScope.drawSoraWakeTrail(
    dstX: Float,
    dstY: Float,
    px: Float,
    worldStyle: AmbientThemeStyle,
    t: Double,
) {
    val wakeColor = when (worldStyle) {
        AmbientThemeStyle.SAKURA -> Color(0xFFFFA5C6)
        AmbientThemeStyle.ABYSSAL_DRIFT -> Color(0xFF5CF9EC)
        AmbientThemeStyle.STARFIELD -> Color(0xFFFFE58A)
        AmbientThemeStyle.SYNTHWAVE -> Color(0xFFFF4D94)
        AmbientThemeStyle.AURORA_FJORD -> Color(0xFF66F2CC)
        AmbientThemeStyle.LIQUID_PRISM -> Color(0xFFB48CFF)
        else -> Color(0xFF5CEAF5)
    }
    for (i in 0 until 4) {
        val p = ((t * 1.5 + i * 0.25) % 1.0).toFloat()
        val wx = dstX + px * (1.2f - p * 4.5f)
        val wy = dstY + px * (11.5f + sin(t * 5.0 - i * 1.4).toFloat() * 1.5f)
        val a = (1f - p) * 0.72f
        drawRect(wakeColor.copy(alpha = a), Offset(wx, wy), Size(px * 1.2f, px * 1.2f))
    }
}

private fun DrawScope.drawSoraDragonGateRing(
    cx: Float,
    cy: Float,
    px: Float,
    t: Double,
    outerStroke: Stroke,
    innerStroke: Stroke,
) {
    val pulse = 0.75f + 0.25f * sin(t * 6.0).toFloat()
    drawCircle(
        color = Color(0xFFFFD859).copy(alpha = 0.55f * pulse),
        radius = px * 10.5f,
        center = Offset(cx, cy),
        style = outerStroke,
    )
    drawCircle(
        color = Color(0xFFFFF4B8).copy(alpha = 0.35f * pulse),
        radius = px * 12.2f,
        center = Offset(cx, cy),
        style = innerStroke,
    )
}

private fun DrawScope.drawYuzuStackAndOnsen(
    dstX: Float,
    dstY: Float,
    px: Float,
    worldStyle: AmbientThemeStyle,
    todaySetsCount: Int,
    hasWeighInToday: Boolean,
    isWorkoutFinished: Boolean,
    isWalking: Boolean,
    isSurprised: Boolean,
    isSleep: Boolean,
    t: Double,
) {
    val ink = Color(0xFF281912)
    // Steaming wooden cedar onsen tub on Workout Finish, Tokyo Rain, or Aurora Fjord (when not skating!)
    val showOnsen = !isWalking && (isWorkoutFinished || worldStyle == AmbientThemeStyle.AURORA_FJORD || worldStyle == AmbientThemeStyle.TOKYO_RAIN)
    if (showOnsen) {
        val ty = dstY + px * 16.5f
        drawRect(ink, Offset(dstX + px * 1.5f, ty), Size(px * 21f, px * 6.5f))
        drawRect(Color(0xFF8C5A34), Offset(dstX + px * 2.2f, ty + px * 0.7f), Size(px * 19.6f, px * 5.0f))
        drawRect(Color(0xFF64D2F0).copy(alpha = 0.75f), Offset(dstX + px * 2.2f, ty + px * 0.5f), Size(px * 19.6f, px * 1.3f))
        // 2 delicate rising curling steam wisps
        for (i in 0 until 2) {
            val p = ((t * 0.75 + i * 0.5) % 1.0).toFloat()
            val sx = dstX + px * (4.2f + i * 14.5f + sin(t * 3.0 + i).toFloat() * 0.7f)
            val sy = ty - px * (1.2f + p * 4.2f)
            drawRect(Color.White.copy(alpha = (1f - p) * 0.65f), Offset(sx, sy), Size(px * 1.1f, px * 1.1f))
        }
    }

    // Progressive daily head-stack above the base yuzu citrus (wobbles on walk/surprise, capped at 3 extras!)
    if (!isSleep) {
        val wobble = when {
            isSurprised -> sin(t * 22.0).toFloat() * px * 1.4f
            isWalking -> -px * 0.85f
            else -> sin(t * 2.2).toFloat() * px * 0.25f
        }
        var stackY = dstY + px * 0.2f
        if (todaySetsCount >= 3) {
            // Mini 1.25 kg accent plate stacked atop the yuzu!
            val sx = dstX + px * 9.0f + wobble * 0.5f
            drawRect(ink, Offset(sx, stackY), Size(px * 6f, px * 1.8f))
            drawRect(Color(0xFFA855F7), Offset(sx + px * 0.5f, stackY + px * 0.4f), Size(px * 5f, px * 1.0f))
            stackY -= px * 2.0f
        }
        if (hasWeighInToday) {
            // Tiny iconic yellow pixel rubber ducky riding on top!
            val dx = dstX + px * 10.0f + wobble
            drawRect(ink, Offset(dx, stackY - px * 1.2f), Size(px * 4.2f, px * 3.0f))
            drawRect(Color(0xFFFFDE3B), Offset(dx + px * 0.5f, stackY - px * 0.8f), Size(px * 3.2f, px * 2.1f))
            drawRect(Color(0xFFFF7A29), Offset(dx + px * 3.6f, stackY - px * 0.2f), Size(px * 1.0f, px * 0.9f))
        }
    }
}

private fun DrawScope.drawBentoHunterPlay(
    dstX: Float,
    dstY: Float,
    px: Float,
    palette: RepsPalette,
    worldStyle: AmbientThemeStyle,
    isImportPop: Boolean,
    t: Double,
) {
    if (isImportPop) {
        // Cute pixel cardboard parcel box around Bento's lower body on Import complete!
        val by = dstY + px * 15.0f
        drawRect(Color(0xFF281912), Offset(dstX + px * 2.0f, by), Size(px * 20f, px * 7.5f))
        drawRect(Color(0xFFC98C4E), Offset(dstX + px * 2.8f, by + px * 0.8f), Size(px * 18.4f, px * 5.9f))
        drawRect(Color(0xFFE5B47A), Offset(dstX + px * 2.8f, by + px * 0.8f), Size(px * 18.4f, px * 1.6f))
        return
    }
    // Mischievous floating particle (sakura petal / snowflake / OLED laser dot) that Bento playfully watches!
    val dotColor = when (worldStyle) {
        AmbientThemeStyle.SAKURA -> Color(0xFFFFA5C6)
        AmbientThemeStyle.AURORA_FJORD -> Color(0xFFB4FFF0)
        AmbientThemeStyle.LIQUID_PRISM -> Color(0xFF66F0FF)
        AmbientThemeStyle.STARFIELD -> Color(0xFFFFE58A)
        else -> Color(0xFFFF4D6D) // iconic red laser dot on Carbon / Pitch OLED!
    }
    val lx = dstX + px * (2.2f + (0.5f + 0.5f * sin(t * 2.3).toFloat()) * 4.5f)
    val ly = dstY + px * (5.0f + cos(t * 3.1).toFloat() * 2.2f)
    drawRect(Color(0xFF1A1628).copy(alpha = 0.55f), Offset(lx - px * 0.3f, ly - px * 0.3f), Size(px * 1.8f, px * 1.8f))
    drawRect(dotColor, Offset(lx, ly), Size(px * 1.2f, px * 1.2f))
}

private fun DrawScope.drawMilestoneCosmetic(
    cosmeticId: CompanionCosmeticId,
    companionId: GymCompanionId,
    anchors: PetAnchors,
    isSleep: Boolean,
    dstX: Float,
    dstY: Float,
    px: Float,
    t: Double,
    isActiveLift: Boolean,
) {
    val ink = Color(0xFF1A1628)
    when (cosmeticId) {
        CompanionCosmeticId.NONE -> Unit
        CompanionCosmeticId.CHALK_CLOUD -> {
            if (isSleep) return
            val rate = if (isActiveLift) 1.6 else 0.75
            for (i in 0 until 3) {
                val p = ((t * rate + i * 0.33) % 1.0).toFloat()
                val side = if (i % 2 == 0) 2.5f else 19.5f
                val cx = dstX + px * (side + sin(t * 2.6 + i).toFloat() * 0.8f)
                val cy = dstY + px * (anchors.handY - p * 4.8f)
                val a = ((1f - p) * (if (isActiveLift) 0.82f else 0.48f)).coerceIn(0f, 0.88f)
                drawRect(ink.copy(alpha = a * 0.5f), Offset(cx - px * 0.3f, cy - px * 0.3f), Size(px * 2.0f, px * 2.0f))
                drawRect(Color(0xFFF6F8FC).copy(alpha = a), Offset(cx, cy), Size(px * 1.4f, px * 1.4f))
            }
        }
        CompanionCosmeticId.LIFTING_BELT -> {
            if (isSleep || companionId == GymCompanionId.ZEN_KOI) return
            val by = dstY + px * anchors.waistY
            drawRect(ink, Offset(dstX + px * 5.2f, by), Size(px * 13.6f, px * 2.4f))
            drawRect(Color(0xFF5A3726), Offset(dstX + px * 5.8f, by + px * 0.4f), Size(px * 12.4f, px * 1.5f))
            drawRect(Color(0xFFF2C85B), Offset(dstX + px * 10.6f, by + px * 0.3f), Size(px * 2.8f, px * 1.7f))
        }
        CompanionCosmeticId.GOLD_HEADBAND -> {
            if (isSleep || companionId == GymCompanionId.ZEN_KOI || companionId == GymCompanionId.MINI_MECH) return
            val hy = dstY + px * (anchors.eyeY - 2.3f)
            drawRect(ink, Offset(dstX + px * 4.5f, hy - px * 0.3f), Size(px * 15.0f, px * 2.1f))
            drawRect(Color(0xFFD99A1E), Offset(dstX + px * 5.0f, hy), Size(px * 14.0f, px * 1.5f))
            drawRect(Color(0xFFFFE994), Offset(dstX + px * 6.5f, hy + px * 0.2f), Size(px * 6.5f, px * 0.7f))
        }
        CompanionCosmeticId.IRON_CROWN -> {
            // Never float a crown over a curled-up sleeping pet!
            if (isSleep) return
            val cy = dstY + px * (anchors.headTopY - 2.0f).coerceAtLeast(0.2f)
            val cx = dstX + px * 8.4f
            drawRect(ink, Offset(cx - px * 0.5f, cy - px * 0.4f), Size(px * 8.2f, px * 3.6f))
            drawRect(Color(0xFFD99A1E), Offset(cx, cy + px * 1.4f), Size(px * 7.2f, px * 1.4f))
            drawRect(Color(0xFFFFDE70), Offset(cx, cy + px * 0.2f), Size(px * 1.6f, px * 1.4f))
            drawRect(Color(0xFFFFE994), Offset(cx + px * 2.8f, cy - px * 0.2f), Size(px * 1.6f, px * 1.8f))
            drawRect(Color(0xFFFFDE70), Offset(cx + px * 5.6f, cy + px * 0.2f), Size(px * 1.6f, px * 1.4f))
            drawRect(Color(0xFFE84868), Offset(cx + px * 3.1f, cy + px * 1.6f), Size(px * 1.0f, px * 0.9f))
        }
    }
}

private fun DrawScope.drawSpeciesLiftEquipment(
    companionId: GymCompanionId,
    style: CompanionExerciseStyle,
    palette: RepsPalette,
    anchors: PetAnchors,
    dstX: Float,
    dstY: Float,
    px: Float,
    t: Double,
) {
    val ink = Color(0xFF1A1628)
    val repPhase = 0.5f + 0.5f * sin(t * 5.8).toFloat()

    // Sora Koi never holds an awkward barbell — pushes a glowing water-vortex pearl!
    if (companionId == GymCompanionId.ZEN_KOI) {
        val pearlX = dstX + px * 20.5f
        val pearlY = dstY + px * (10.5f - repPhase * 3.2f)
        drawCircle(ink, radius = px * 2.2f, center = Offset(pearlX, pearlY))
        drawCircle(Color(0xFF7CFDF4), radius = px * 1.6f, center = Offset(pearlX, pearlY))
        drawCircle(Color.White, radius = px * 0.6f, center = Offset(pearlX - px * 0.4f, pearlY - px * 0.4f))
        return
    }

    val barColor = if (palette.isLight) Color(0xFF64748B) else Color(0xFFE2E8F0)
    val plateColor = if (companionId == GymCompanionId.EMBER_DRAKE) Color(0xFFFF8833) else palette.accent

    // Byte levitates the barbell with a glowing cyan tractor beam from its roof antenna!
    if (companionId == GymCompanionId.MINI_MECH) {
        val by = dstY + px * (2.2f - repPhase * 1.6f)
        drawRect(Color(0xFF5CEAF5).copy(alpha = 0.35f), Offset(dstX + px * 9.5f, by + px), Size(px * 5f, px * 3.0f))
        drawOutlinedBarbell(dstX, by, px, ink, barColor, plateColor)
        return
    }

    // Yuzu deadpan-balances the barbell effortlessly across its nose/head!
    if (companionId == GymCompanionId.CAPY_BRO) {
        val by = dstY + px * (1.4f - repPhase * 0.6f)
        drawOutlinedBarbell(dstX, by, px, ink, barColor, plateColor)
        return
    }

    // Bento & Kip: crisp exercise-specific barbell / twin dumbbells (keep Kip's bar clear above eyes!)
    val drakeLiftBias = if (companionId == GymCompanionId.EMBER_DRAKE) 2.6f else 0f
    when (style) {
        CompanionExerciseStyle.SQUAT -> {
            val by = dstY + px * (anchors.handY - 1.2f - drakeLiftBias).coerceAtLeast(2.2f)
            drawOutlinedBarbell(dstX, by, px, ink, barColor, plateColor)
        }
        CompanionExerciseStyle.BENCH -> {
            val by = dstY + px * (anchors.handY - drakeLiftBias - repPhase * 3.8f).coerceAtLeast(2.0f)
            drawOutlinedBarbell(dstX, by, px, ink, barColor, plateColor)
        }
        CompanionExerciseStyle.ROW -> {
            val by = dstY + px * (anchors.waistY + 1.0f - repPhase * 3.2f)
            drawOutlinedBarbell(dstX, by, px, ink, barColor, plateColor)
        }
        CompanionExerciseStyle.CURL -> {
            val ly = dstY + px * (anchors.handY + 1.5f - repPhase * 4.0f)
            val ry = dstY + px * (anchors.handY - 2.5f + repPhase * 4.0f)
            drawOutlinedDumbbell(dstX + px * 1.2f, ly, px, ink, barColor, plateColor)
            drawOutlinedDumbbell(dstX + px * 18.2f, ry, px, ink, barColor, plateColor)
        }
        CompanionExerciseStyle.OVERHEAD -> {
            val by = dstY + px * (3.6f - repPhase * 2.8f)
            drawOutlinedBarbell(dstX, by, px, ink, barColor, plateColor)
        }
    }
}

private fun DrawScope.drawOutlinedBarbell(
    dstX: Float,
    by: Float,
    px: Float,
    ink: Color,
    barColor: Color,
    plateColor: Color,
) {
    // 1px dark outline makes the barbell crisp on BOTH pure black OLED & white Daylight Paper
    drawRect(ink, Offset(dstX + px * 0.4f, by - px * 0.4f), Size(px * 23.2f, px * 1.8f))
    drawRect(barColor, Offset(dstX + px * 1.0f, by), Size(px * 22.0f, px * 1.0f))
    // Left & right bumper plates
    drawRect(ink, Offset(dstX + px * 0.2f, by - px * 2.0f), Size(px * 3.2f, px * 5.0f))
    drawRect(plateColor, Offset(dstX + px * 0.7f, by - px * 1.5f), Size(px * 2.2f, px * 4.0f))
    drawRect(ink, Offset(dstX + px * 20.6f, by - px * 2.0f), Size(px * 3.2f, px * 5.0f))
    drawRect(plateColor, Offset(dstX + px * 21.1f, by - px * 1.5f), Size(px * 2.2f, px * 4.0f))
}

private fun DrawScope.drawOutlinedDumbbell(
    x: Float,
    y: Float,
    px: Float,
    ink: Color,
    barColor: Color,
    plateColor: Color,
) {
    drawRect(ink, Offset(x, y - px * 1.2f), Size(px * 4.6f, px * 3.4f))
    drawRect(barColor, Offset(x + px * 1.2f, y), Size(px * 2.2f, px * 1.0f))
    drawRect(plateColor, Offset(x + px * 0.4f, y - px * 0.8f), Size(px * 1.1f, px * 2.6f))
    drawRect(plateColor, Offset(x + px * 3.1f, y - px * 0.8f), Size(px * 1.1f, px * 2.6f))
}

private fun DrawScope.drawRestActivityProp(
    activity: CompanionRestActivity,
    dstX: Float,
    dstY: Float,
    px: Float,
    t: Double,
) {
    val ink = Color(0xFF1A1628)
    when (activity) {
        CompanionRestActivity.WATER_SIP -> {
            val bob = (0.5f + 0.5f * sin(t * 2.4).toFloat()) * px * 1.6f
            val bx = dstX + px * 17.5f
            val by = dstY + px * 12.2f - bob
            drawRect(ink, Offset(bx - px * 0.5f, by - px * 1.5f), Size(px * 3.8f, px * 6.5f))
            drawRect(Color(0xFF2563EB), Offset(bx, by), Size(px * 2.8f, px * 4.5f))
            drawRect(Color(0xFF93C5FD), Offset(bx + px * 0.5f, by + px * 0.6f), Size(px * 0.9f, px * 3.1f))
            drawRect(Color(0xFFF1F5F9), Offset(bx + px * 0.5f, by - px * 1.0f), Size(px * 1.8f, px * 1.0f))
        }
        CompanionRestActivity.TOWEL_WIPE -> {
            val dab = sin(t * 3.4).toFloat() * px * 0.9f
            val tx = dstX + px * 16.5f + dab
            val ty = dstY + px * 8.2f
            drawRect(ink, Offset(tx - px * 0.5f, ty - px * 0.5f), Size(px * 4.4f, px * 3.5f))
            drawRect(Color(0xFFF8FAFC), Offset(tx, ty), Size(px * 3.4f, px * 2.5f))
            drawRect(Color(0xFFCBD5E1), Offset(tx + px * 0.4f, ty + px * 1.7f), Size(px * 2.6f, px * 0.6f))
        }
        CompanionRestActivity.NONE, CompanionRestActivity.DROWSY -> Unit
    }
}

private fun DrawScope.drawWorldReactiveAccessory(
    style: AmbientThemeStyle,
    companionId: GymCompanionId,
    cosmeticId: CompanionCosmeticId,
    anchors: PetAnchors,
    t: Double,
    dstX: Float,
    dstY: Float,
    px: Float,
    helmetStroke: Stroke,
    umbrellaStroke: Stroke,
    scarfPath: Path,
) {
    val ink = Color(0xFF1A1628)
    when (style) {
        AmbientThemeStyle.TOKYO_RAIN -> {
            if (companionId == GymCompanionId.IRON_CAT) {
                val ux = dstX + px * 12.5f
                val uy = dstY + px * 3.2f
                val r = px * 6.5f
                drawArc(
                    color = Color(0xFFB8E2FF).copy(alpha = 0.36f),
                    startAngle = 185f,
                    sweepAngle = 170f,
                    useCenter = true,
                    topLeft = Offset(ux - r, uy - r * 0.62f),
                    size = Size(r * 2f, r * 1.24f),
                )
                drawArc(
                    color = Color(0xFFE0F4FF).copy(alpha = 0.85f),
                    startAngle = 185f,
                    sweepAngle = 170f,
                    useCenter = false,
                    topLeft = Offset(ux - r, uy - r * 0.62f),
                    size = Size(r * 2f, r * 1.24f),
                    style = umbrellaStroke,
                )
                drawLine(
                    color = Color(0xFFC8D8F0).copy(alpha = 0.85f),
                    start = Offset(ux, uy),
                    end = Offset(ux, uy + px * 4.5f),
                    strokeWidth = (px * 0.55f).coerceAtLeast(1f),
                    cap = StrokeCap.Round,
                )
            }
        }
        AmbientThemeStyle.SYNTHWAVE -> {
            if (companionId == GymCompanionId.IRON_CAT || companionId == GymCompanionId.CAPY_BRO) {
                val vy = dstY + px * anchors.eyeY
                drawRect(ink, Offset(dstX + px * 5.8f, vy - px * 0.3f), Size(px * 12.4f, px * 2.4f))
                drawRect(Color(0xFFFF4D94).copy(alpha = 0.90f), Offset(dstX + px * 6.3f, vy), Size(px * 11.4f, px * 1.7f))
                drawRect(Color(0xFF4EE1F5).copy(alpha = 0.82f), Offset(dstX + px * 7.2f, vy + px * 0.3f), Size(px * 3.8f, px * 0.6f))
            }
        }
        AmbientThemeStyle.ABYSSAL_DRIFT -> {
            if (companionId == GymCompanionId.ZEN_KOI || companionId == GymCompanionId.EMBER_DRAKE) {
                val rise = ((t * 0.95) % 1.0).toFloat()
                drawCircle(
                    color = Color(0xFF54F5E6).copy(alpha = (1f - rise) * 0.78f),
                    radius = px * 0.95f,
                    center = Offset(dstX + px * 19f, dstY + px * (12f - rise * 8.5f)),
                )
            } else {
                val cx = dstX + px * 12f
                val cy = dstY + px * (anchors.eyeY + 0.8f)
                val r = px * 7.8f
                drawCircle(Color(0xFF54F5E6).copy(alpha = 0.14f), radius = r, center = Offset(cx, cy))
                drawCircle(Color(0xFF9EFFF6).copy(alpha = 0.66f), radius = r, center = Offset(cx, cy), style = helmetStroke)
            }
        }
        AmbientThemeStyle.SUNLIT_DUNES -> {
            val sx = dstX + px * 16.5f
            val sy = dstY + px * 13.5f
            val w1 = sin(t * 6.0).toFloat() * px * 1.2f
            val w2 = sin(t * 6.0 - 1.4).toFloat() * px * 1.8f
            scarfPath.rewind()
            scarfPath.moveTo(sx, sy)
            scarfPath.lineTo(sx + px * 3.2f, sy + w1 * 0.5f)
            scarfPath.lineTo(sx + px * 6.0f, sy + w2)
            scarfPath.lineTo(sx + px * 5.8f, sy + w2 + px * 1.5f)
            scarfPath.lineTo(sx + px * 3.0f, sy + w1 * 0.5f + px * 1.6f)
            scarfPath.lineTo(sx, sy + px * 1.7f)
            scarfPath.close()
            drawPath(scarfPath, color = Color(0xFFC83426).copy(alpha = 0.92f))
        }
        AmbientThemeStyle.SAKURA -> {
            val px0 = dstX + px * 7.5f
            val py0 = dstY + px * (anchors.headTopY + 1.0f)
            drawRect(ink.copy(alpha = 0.55f), Offset(px0 - px * 0.3f, py0 - px * 0.3f), Size(px * 3.0f, px * 2.0f))
            drawRect(Color(0xFFF6A5C2), Offset(px0, py0), Size(px * 2.4f, px * 1.4f))
        }
        AmbientThemeStyle.STARFIELD -> {
            val orbitX = dstX + px * (12f + sin(t * 1.8).toFloat() * 8.5f)
            val orbitY = dstY + px * (2.2f + sin(t * 3.6).toFloat() * 0.9f)
            drawRect(Color(0xFFFFE58A), Offset(orbitX, orbitY), Size(px * 1.4f, px * 1.4f))
        }
        AmbientThemeStyle.AERIAL_TIDE -> {
            val pulse = 0.45f + 0.55f * sin(t * 3.2).toFloat()
            drawRect(Color(0xFF149EB0).copy(alpha = pulse), Offset(dstX + px * 19.0f, dstY + px * 3.5f), Size(px * 1.4f, px * 1.4f))
        }
        AmbientThemeStyle.AURORA_FJORD -> {
            // Skip beanie if Iron Crown OR Gold Headband is equipped so headgear NEVER stacks awkwardly!
            if (companionId == GymCompanionId.IRON_CAT &&
                cosmeticId != CompanionCosmeticId.IRON_CROWN &&
                cosmeticId != CompanionCosmeticId.GOLD_HEADBAND
            ) {
                val bx = dstX + px * 7.2f
                val by = dstY + px * 1.8f
                drawRect(ink, Offset(bx - px * 0.4f, by - px * 0.4f), Size(px * 10.4f, px * 4.2f))
                drawRect(Color(0xFF1E7E72), Offset(bx + px * 1.0f, by), Size(px * 7.6f, px * 2.4f))
                drawRect(Color(0xFF5CEAD0), Offset(bx + px * 2.0f, by + px * 0.5f), Size(px * 5.6f, px * 0.9f))
                drawRect(Color(0xFFEAF7F5), Offset(bx, by + px * 2.2f), Size(px * 9.6f, px * 1.2f))
            }
            val drift = ((t * 0.45) % 1.0).toFloat()
            val fx = dstX + px * (19.5f + sin(t * 1.8).toFloat() * 1.0f)
            val fy = dstY + px * (2.5f + drift * 8.5f)
            drawRect(Color(0xFFB8F8EC).copy(alpha = (1f - drift) * 0.85f), Offset(fx, fy), Size(px * 1.2f, px * 1.2f))
        }
        AmbientThemeStyle.LIQUID_PRISM -> {
            if (companionId == GymCompanionId.IRON_CAT || companionId == GymCompanionId.CAPY_BRO) {
                val vy = dstY + px * anchors.eyeY
                val shift = (0.5f + 0.5f * sin(t * 2.6).toFloat())
                val tint = Color(
                    red = 0.28f + 0.64f * shift,
                    green = 0.86f - 0.30f * shift,
                    blue = 0.94f - 0.58f * shift,
                    alpha = 0.92f,
                )
                drawRect(Color(0xFF181C26), Offset(dstX + px * 6.0f, vy), Size(px * 12.0f, px * 2.1f))
                drawRect(tint, Offset(dstX + px * 6.7f, vy + px * 0.3f), Size(px * 4.2f, px * 1.3f))
                drawRect(tint, Offset(dstX + px * 13.1f, vy + px * 0.3f), Size(px * 4.2f, px * 1.3f))
            }
        }
        AmbientThemeStyle.SUNLIGHT, AmbientThemeStyle.NONE -> Unit
    }
}

private fun DrawScope.drawFloatingPixelHearts(ox: Float, oy: Float, bw: Float, bh: Float, px: Float, t: Double, color: Color) {
    for (i in 0 until 2) {
        val p = ((t * 1.5 + i * 0.48) % 1.0).toFloat()
        val hx = ox + bw * (0.18f + i * 0.64f)
        val hy = oy + bh * (0.34f - p * 0.32f)
        val a = ((1f - p) * 0.95f).coerceIn(0f, 1f)
        val c = color.copy(alpha = a)
        drawRect(c, Offset(hx - px, hy), Size(px, px))
        drawRect(c, Offset(hx + px, hy), Size(px, px))
        drawRect(c, Offset(hx - px, hy + px), Size(px * 3f, px))
        drawRect(c, Offset(hx, hy + px * 2f), Size(px, px))
    }
}

private fun DrawScope.drawPixelPrSparkles(ox: Float, oy: Float, bw: Float, bh: Float, px: Float, t: Double, color: Color) {
    val p = ((t * 1.8) % 1.0).toFloat()
    val alpha = (1f - p * 0.65f).coerceIn(0.2f, 1f)
    val c = color.copy(alpha = alpha)
    drawSparkleCross(ox + bw * 0.10f, oy + bh * (0.26f - p * 0.16f), px, c)
    drawSparkleCross(ox + bw * 0.88f, oy + bh * (0.22f - p * 0.14f), px, c)
    drawSparkleCross(ox + bw * 0.48f, oy + bh * (0.06f - p * 0.06f), px, c)
}

private val REST_THRESHOLDS_SEC = longArrayOf(35L, 110L, 185L, 300L)
private val CONFETTI_COLORS = listOf(
    Color(0xFFFFD859),
    Color(0xFFFF6E96),
    Color(0xFF5CEAF5),
    Color(0xFF56E0A0),
)

private fun DrawScope.drawPixelConfettiBurst(ox: Float, oy: Float, bw: Float, bh: Float, px: Float, t: Double) {
    val p = ((t * 1.4) % 1.0).toFloat()
    val a = (1f - p * 0.75f).coerceIn(0f, 0.95f)
    for (i in 0 until 6) {
        val angle = -PI * (0.15 + i * 0.14)
        val dist = px * (5.5f + p * 8.5f)
        val cx = ox + bw * 0.5f + (cos(angle) * dist).toFloat()
        val cy = oy + bh * 0.35f + (sin(angle) * dist + p * p * px * 5.0f).toFloat()
        drawRect(CONFETTI_COLORS[i % CONFETTI_COLORS.size].copy(alpha = a), Offset(cx, cy), Size(px * 1.3f, px * 1.3f))
    }
}

private fun DrawScope.drawSparkleCross(x: Float, y: Float, px: Float, c: Color) {
    drawRect(c, Offset(x, y - px), Size(px, px * 3f))
    drawRect(c, Offset(x - px, y), Size(px * 3f, px))
}

private fun DrawScope.drawPixelEffortGlint(ox: Float, oy: Float, bw: Float, bh: Float, px: Float, t: Double, color: Color) {
    val p = ((t * 2.2) % 1.0).toFloat()
    val a = (1f - p).coerceIn(0f, 0.9f)
    drawRect(color.copy(alpha = a), Offset(ox + bw * 0.86f, oy + bh * (0.24f - p * 0.14f)), Size(px * 1.2f, px * 1.7f))
}

private fun DrawScope.drawFloatingPixelZzz(ox: Float, oy: Float, bw: Float, bh: Float, px: Float, t: Double, color: Color) {
    for (i in 0 until 2) {
        val p = ((t * 0.45 + i * 0.5) % 1.0).toFloat()
        val zx = ox + bw * (0.72f + p * 0.14f)
        val zy = oy + bh * (0.38f - p * 0.30f)
        val a = (sin(p * PI).toFloat() * 0.85f).coerceIn(0f, 0.85f)
        val s = if (i == 0) px * 0.9f else px * 1.15f
        val c = color.copy(alpha = a)
        drawRect(c, Offset(zx, zy), Size(s * 2.4f, s * 0.7f))
        drawRect(c, Offset(zx + s * 0.7f, zy + s * 0.7f), Size(s * 0.9f, s * 0.7f))
        drawRect(c, Offset(zx, zy + s * 1.4f), Size(s * 2.4f, s * 0.7f))
    }
}
