package com.cutstepssync.ui.theme

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

enum class CompanionEventKind {
    NONE,
    SET_LOGGED,
    PR_HIT,
    WORKOUT_FINISHED,
    TEMPLATE_LOADED,
    WEIGHT_LOGGED,
    SLEEP_LOGGED,
    SYNC_STARTED,
    SYNC_SUCCEEDED,
    SYNC_FAILED,
    IMPORT_STARTED,
    IMPORT_SUCCEEDED,
    EXPORT_SUCCEEDED,
    ITEM_DELETED,
    POSTER_SHARED,
    THEME_CHANGED,
    PETTED,
}

internal data class ResolvedCompanionAction(
    val kind: CompanionEventKind,
    val progress: Float, // [0..1] across duration
    val emote: PetEmoteKind,
)

/**
 * Unified, draw-phase readable state bus driving living companion reactions across the entire app
 * (tab-switch walks/flights/swims/skateboarding, sets, PRs, workout finishes, syncs, imports,
 * exports, weigh-ins, sleep logs, deletes, poster shares, and theme changes) with zero tree-wide
 * Compose recompositions and deterministic priority + timeout decay.
 */
@Stable
class CompanionDirectorState {
    var eventNonce by mutableIntStateOf(0)
        private set
    var eventKind by mutableStateOf(CompanionEventKind.NONE)
        private set
    var eventStartUptimeMs by mutableLongStateOf(0L)
        private set
    var activeExerciseStyle by mutableStateOf(CompanionExerciseStyle.OVERHEAD)
        private set

    var isWorking by mutableStateOf(false)
        private set
    var workingKind by mutableStateOf(CompanionEventKind.NONE)
        private set
    var workingStartUptimeMs by mutableLongStateOf(0L)
        private set

    var activeTabIndex by mutableIntStateOf(0)
    var todaySetsCount by mutableIntStateOf(0)
    var hasWeighInToday by mutableStateOf(false)
    var hasPrToday by mutableStateOf(false)
    var inlineBadgeCount by mutableIntStateOf(0)
        private set
    var isPromenadeWalking by mutableStateOf(false)
    var currentStageXFrac by mutableFloatStateOf(0.125f)

    internal fun registerInlineBadge() {
        inlineBadgeCount++
    }

    internal fun unregisterInlineBadge() {
        inlineBadgeCount = (inlineBadgeCount - 1).coerceAtLeast(0)
    }

    fun emit(
        kind: CompanionEventKind,
        exerciseStyle: CompanionExerciseStyle? = null,
        worldEvents: AmbientWorldEventState? = null,
        nowUptimeMs: Long = SystemClock.uptimeMillis(),
    ) {
        if (exerciseStyle != null) {
            activeExerciseStyle = exerciseStyle
        }
        when (kind) {
            CompanionEventKind.SYNC_STARTED, CompanionEventKind.IMPORT_STARTED -> {
                isWorking = true
                workingKind = kind
                workingStartUptimeMs = nowUptimeMs
                eventNonce++
                return
            }
            CompanionEventKind.SYNC_SUCCEEDED,
            CompanionEventKind.SYNC_FAILED,
            CompanionEventKind.IMPORT_SUCCEEDED,
            CompanionEventKind.EXPORT_SUCCEEDED,
            -> {
                isWorking = false
                workingKind = CompanionEventKind.NONE
            }
            else -> Unit
        }

        // Respect priority: never let a minor event clobber an active PR or Workout Finish burst
        val current = resolveActiveEvent(nowUptimeMs)
        if (priorityOf(kind) < priorityOf(current.kind) && current.progress < 0.72f) {
            return
        }

        eventKind = kind
        eventStartUptimeMs = nowUptimeMs
        eventNonce++

        // Two-way Pet <-> GPU World Shader Coupling
        if (worldEvents != null) {
            val origin = Offset(currentStageXFrac.coerceIn(0.1f, 0.9f), 0.88f)
            when (kind) {
                CompanionEventKind.PR_HIT, CompanionEventKind.WORKOUT_FINISHED -> worldEvents.triggerPrBurst(origin)
                CompanionEventKind.SET_LOGGED -> worldEvents.triggerSetPulse(origin)
                CompanionEventKind.PETTED,
                CompanionEventKind.TEMPLATE_LOADED,
                CompanionEventKind.IMPORT_SUCCEEDED,
                CompanionEventKind.SYNC_SUCCEEDED,
                CompanionEventKind.THEME_CHANGED,
                -> worldEvents.triggerTouchRipple(origin)
                else -> Unit
            }
        }
    }

    fun clearWorking() {
        isWorking = false
        workingKind = CompanionEventKind.NONE
    }

    /** Exact remaining active-event duration in milliseconds (0 when idle), for zero-poll scheduling. */
    internal fun remainingActiveEventMs(nowUptimeMs: Long = SystemClock.uptimeMillis()): Long {
        var remaining = 0L
        if (eventKind != CompanionEventKind.NONE && eventStartUptimeMs > 0L) {
            val dur = durationMsFor(eventKind)
            val elapsed = (nowUptimeMs - eventStartUptimeMs).coerceAtLeast(0L)
            if (elapsed < dur) {
                remaining = maxOf(remaining, dur - elapsed)
            }
        }
        if (isWorking && workingKind != CompanionEventKind.NONE && workingStartUptimeMs > 0L) {
            val elapsed = (nowUptimeMs - workingStartUptimeMs).coerceAtLeast(0L)
            if (elapsed < MAX_WORKING_TIMEOUT_MS) {
                remaining = maxOf(remaining, MAX_WORKING_TIMEOUT_MS - elapsed)
            }
        }
        return remaining
    }

    internal fun resolveActiveEvent(nowUptimeMs: Long = SystemClock.uptimeMillis()): ResolvedCompanionAction {
        if (eventKind != CompanionEventKind.NONE && eventStartUptimeMs > 0L) {
            val dur = durationMsFor(eventKind)
            val elapsed = (nowUptimeMs - eventStartUptimeMs).coerceAtLeast(0L)
            if (elapsed < dur) {
                val p = (elapsed.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                return ResolvedCompanionAction(
                    kind = eventKind,
                    progress = p,
                    emote = emoteFor(eventKind, elapsed),
                )
            }
        }
        // Hard 15-second safety timeout on ongoing Sync/Import work so a dropped callback never gets stuck
        if (isWorking && workingKind != CompanionEventKind.NONE && workingStartUptimeMs > 0L) {
            val elapsed = (nowUptimeMs - workingStartUptimeMs).coerceAtLeast(0L)
            if (elapsed < MAX_WORKING_TIMEOUT_MS) {
                return ResolvedCompanionAction(
                    kind = workingKind,
                    progress = ((elapsed % 1200L) / 1200f),
                    emote = emoteFor(workingKind, elapsed),
                )
            }
        }
        return ResolvedCompanionAction(CompanionEventKind.NONE, 0f, PetEmoteKind.NONE)
    }

    companion object {
        const val MAX_WORKING_TIMEOUT_MS = 15_000L

        internal fun priorityOf(kind: CompanionEventKind): Int = when (kind) {
            CompanionEventKind.PR_HIT, CompanionEventKind.WORKOUT_FINISHED -> 5
            CompanionEventKind.IMPORT_SUCCEEDED, CompanionEventKind.EXPORT_SUCCEEDED, CompanionEventKind.POSTER_SHARED -> 4
            CompanionEventKind.SYNC_FAILED, CompanionEventKind.ITEM_DELETED -> 4
            CompanionEventKind.SET_LOGGED -> 3
            CompanionEventKind.TEMPLATE_LOADED,
            CompanionEventKind.WEIGHT_LOGGED,
            CompanionEventKind.SLEEP_LOGGED,
            CompanionEventKind.SYNC_SUCCEEDED,
            CompanionEventKind.THEME_CHANGED,
            CompanionEventKind.PETTED,
            -> 2
            CompanionEventKind.SYNC_STARTED, CompanionEventKind.IMPORT_STARTED -> 1
            CompanionEventKind.NONE -> 0
        }

        internal fun durationMsFor(kind: CompanionEventKind): Long = when (kind) {
            CompanionEventKind.PR_HIT, CompanionEventKind.WORKOUT_FINISHED -> 2500L
            CompanionEventKind.IMPORT_SUCCEEDED, CompanionEventKind.EXPORT_SUCCEEDED -> 2100L
            CompanionEventKind.SET_LOGGED, CompanionEventKind.SLEEP_LOGGED -> 1900L
            CompanionEventKind.POSTER_SHARED -> 1800L
            CompanionEventKind.WEIGHT_LOGGED,
            CompanionEventKind.TEMPLATE_LOADED,
            CompanionEventKind.SYNC_SUCCEEDED,
            CompanionEventKind.THEME_CHANGED,
            -> 1500L
            CompanionEventKind.PETTED -> 1150L
            CompanionEventKind.SYNC_FAILED -> 1300L
            CompanionEventKind.ITEM_DELETED -> 1050L
            CompanionEventKind.SYNC_STARTED, CompanionEventKind.IMPORT_STARTED -> MAX_WORKING_TIMEOUT_MS
            CompanionEventKind.NONE -> 0L
        }

        internal fun emoteFor(kind: CompanionEventKind, elapsedMs: Long): PetEmoteKind = when (kind) {
            CompanionEventKind.NONE -> PetEmoteKind.NONE
            CompanionEventKind.SET_LOGGED -> PetEmoteKind.DUMBBELL
            CompanionEventKind.PR_HIT -> PetEmoteKind.STAR
            CompanionEventKind.WORKOUT_FINISHED -> PetEmoteKind.TROPHY
            CompanionEventKind.TEMPLATE_LOADED -> PetEmoteKind.DUMBBELL
            CompanionEventKind.WEIGHT_LOGGED -> PetEmoteKind.SCALE
            CompanionEventKind.SLEEP_LOGGED -> PetEmoteKind.MOON
            CompanionEventKind.SYNC_STARTED ->
                if (((elapsedMs / 360L) % 2L) == 0L) PetEmoteKind.SYNC_A else PetEmoteKind.SYNC_B
            CompanionEventKind.SYNC_SUCCEEDED -> PetEmoteKind.CHECK
            CompanionEventKind.SYNC_FAILED, CompanionEventKind.ITEM_DELETED -> PetEmoteKind.SWEAT_BANG
            CompanionEventKind.IMPORT_STARTED,
            CompanionEventKind.IMPORT_SUCCEEDED,
            CompanionEventKind.EXPORT_SUCCEEDED,
            -> PetEmoteKind.PARCEL
            CompanionEventKind.POSTER_SHARED -> PetEmoteKind.CAMERA
            CompanionEventKind.THEME_CHANGED -> PetEmoteKind.SPARK
            CompanionEventKind.PETTED -> PetEmoteKind.HEART
        }
    }
}

val LocalCompanionDirector = compositionLocalOf { CompanionDirectorState() }

/**
 * Non-intercepting bottom-rail living companion stage riding directly atop the `1dp` top hairline
 * of the bottom NavigationBar (or bottom inset edge on sub-screens like Sync / Backup / Sleep).
 *
 * - Strictly 0 cost when `companionId == NONE`
 * - Strictly 0 touch interception (pure `Spacer.drawWithCache`, never steals taps)
 * - Auto-ducks smoothly when IME is open, Snackbar is showing, or an inline `GymCompanionBadge`
 *   already owns the screen (except during active tab-switch walks!)
 * - Triggers real two-way `worldEvents.triggerTouchRipple(...)` on tab landing for shader worlds
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BottomEdgeCompanionStage(
    activeTabIndex: Int,
    showBottomBar: Boolean,
    hideOnCurrentRoute: Boolean,
    hasActiveSnackbar: Boolean = false,
    hasActiveSnackbarProvider: (() -> Boolean)? = null,
    bottomBarHeightPxProvider: () -> Int = { 0 },
    bottomBarHeight: Dp = 80.dp,
    modifier: Modifier = Modifier,
) {
    val companionId = LocalGymCompanionId.current
    if (companionId == GymCompanionId.NONE) return

    val palette = LocalRepsPalette.current
    val worldStyle = palette.id.ambientStyle
    val motionLevel = LocalThemeMotionLevel.current
    val reduceMotion = LocalReduceMotion.current
    val cosmeticId = LocalCompanionCosmetic.current
    val director = LocalCompanionDirector.current
    val worldEvents = LocalWorldEventState.current
    val circadian = LocalCircadianState.current
    val imeVisible = WindowInsets.isImeVisible
    val navBarInsets = WindowInsets.navigationBars
    val snackbarVisible by remember(hasActiveSnackbarProvider, hasActiveSnackbar) {
        derivedStateOf { hasActiveSnackbarProvider?.invoke() ?: hasActiveSnackbar }
    }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    // 4 tabs: Log (0.125), Calendar (0.375), Stats (0.625), Body (0.875)
    val clampedTab = activeTabIndex.coerceIn(0, 3)
    val targetXFrac = (clampedTab + 0.5f) / 4f
    val xFracAnim = remember { Animatable(targetXFrac) }
    val landingSquashAnim = remember { Animatable(0f) }
    var lastTab by remember { mutableIntStateOf(clampedTab) }
    var facingLeft by remember { mutableStateOf(false) }
    var isWalking by remember { mutableStateOf(false) }
    var walkProgress by remember { mutableFloatStateOf(0f) }
    var walkDistanceTabs by remember { mutableIntStateOf(0) }

    LaunchedEffect(clampedTab) {
        director.activeTabIndex = clampedTab
        if (clampedTab != lastTab) {
            val dist = abs(clampedTab - lastTab)
            facingLeft = clampedTab < lastTab
            walkDistanceTabs = dist
            lastTab = clampedTab

            if (reduceMotion || motionLevel == ThemeMotionLevel.OFF) {
                xFracAnim.snapTo(targetXFrac)
                director.currentStageXFrac = targetXFrac
                isWalking = false
                director.isPromenadeWalking = false
                walkProgress = 0f
                return@LaunchedEffect
            }

            isWalking = true
            director.isPromenadeWalking = true
            try {
                val durationMs = (620 + dist * 200).coerceIn(680, 1100)
                val startX = xFracAnim.value
                xFracAnim.animateTo(
                    targetValue = targetXFrac,
                    animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
                ) {
                    director.currentStageXFrac = value
                    val span = (targetXFrac - startX).let { if (abs(it) < 0.001f) 1f else it }
                    walkProgress = ((value - startX) / span).coerceIn(0f, 1f)
                }
                isWalking = false
                director.isPromenadeWalking = false
                walkProgress = 0f
                director.currentStageXFrac = targetXFrac

                // Trigger real GPU shader ripple right where the pet landed!
                if (worldStyle == AmbientThemeStyle.LIQUID_PRISM ||
                    worldStyle == AmbientThemeStyle.TOKYO_RAIN ||
                    worldStyle == AmbientThemeStyle.ABYSSAL_DRIFT ||
                    worldStyle == AmbientThemeStyle.AERIAL_TIDE ||
                    worldStyle == AmbientThemeStyle.AURORA_FJORD
                ) {
                    worldEvents.triggerTouchRipple(Offset(targetXFrac, 0.88f))
                }

                // VSync-locked 150ms landing squash + spring recovery (zero delay-loop jitter!)
                landingSquashAnim.snapTo(1f)
                landingSquashAnim.animateTo(0f, tween(durationMillis = 150, easing = FastOutSlowInEasing))
            } finally {
                isWalking = false
                director.isPromenadeWalking = false
            }
        }
    }

    // Event-driven active-event scheduler (wakes once at exact event expiry — zero 180ms polling!)
    var activeEventCheck by remember { mutableStateOf(CompanionEventKind.NONE) }
    LaunchedEffect(director.eventNonce, director.isWorking) {
        while (true) {
            val resolved = director.resolveActiveEvent()
            activeEventCheck = resolved.kind
            if (resolved.kind == CompanionEventKind.NONE) break
            val waitMs = director.remainingActiveEventMs().coerceAtLeast(16L)
            delay(waitMs + 16L)
        }
    }

    val hasInlineOwner = director.inlineBadgeCount > 0
    val isTabTransitionPending = clampedTab != lastTab
    val shouldShowStage = !hideOnCurrentRoute &&
        !imeVisible &&
        !snackbarVisible &&
        ((showBottomBar && (isWalking || isTabTransitionPending || !hasInlineOwner)) ||
            (!showBottomBar && activeEventCheck != CompanionEventKind.NONE))

    val visibilityAnim = remember { Animatable(if (shouldShowStage) 1f else 0f) }
    LaunchedEffect(shouldShowStage) {
        visibilityAnim.animateTo(
            targetValue = if (shouldShowStage) 1f else 0f,
            animationSpec = tween(durationMillis = if (shouldShowStage) 180 else 220),
        )
    }

    // Threshold-derived visibility prevents per-frame recomposition while fading in/out
    val isVisible by remember { derivedStateOf { visibilityAnim.value > 0.01f } }
    val isBurst = isWalking || activeEventCheck != CompanionEventKind.NONE
    val shouldTick = isVisible && isResumed && !reduceMotion && motionLevel != ThemeMotionLevel.OFF
    val elapsedState = remember(companionId) { androidx.compose.runtime.mutableDoubleStateOf(1.25) }
    LaunchedEffect(shouldTick, isBurst, isWalking, companionId) {
        if (!shouldTick) return@LaunchedEffect
        // Clean divisors of 120Hz/60Hz panels for smooth LTPO step-down
        val fps = when {
            isWalking -> 60
            isBurst -> 30
            else -> 15
        }
        runPacedMonotonicClock(
            targetFps = fps,
            initialElapsedSec = elapsedState.doubleValue,
            onElapsedSec = { elapsedState.doubleValue = it },
        )
    }

    // Zero overdraw & zero RenderNode memory while tucked/hidden
    if (!isVisible) return

    val atlas = remember(companionId, palette.id, worldStyle, palette.accent, palette.prAccent, palette.isLight) {
        PixelPetSprites.bakeAtlas(companionId, palette, worldStyle)
    }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {}
            .drawWithCache {
                val helmetStroke = Stroke(width = 1.15f * density)
                val umbrellaStroke = Stroke(width = 1.1f * density, cap = StrokeCap.Round)
                val scarfPath = Path()
                onDrawBehind {
                    val vis = visibilityAnim.value
                    if (vis <= 0.01f) return@onDrawBehind

                    val t = elapsedState.doubleValue
                    val action = director.resolveActiveEvent()
                    val spriteBoxPx = 36.dp.toPx()
                    val navBottomPx = navBarInsets.getBottom(this).toFloat()
                    val measuredBarH = bottomBarHeightPxProvider()
                    val railY = if (showBottomBar) {
                        val effectiveBarH = if (measuredBarH > 0) {
                            measuredBarH.toFloat()
                        } else {
                            bottomBarHeight.toPx() + 1.dp.toPx() + navBottomPx
                        }
                        size.height - effectiveBarH
                    } else {
                        size.height - navBottomPx - 12.dp.toPx()
                    }

                    val centerX = (size.width * xFracAnim.value).coerceIn(
                        spriteBoxPx * 0.65f,
                        (size.width - spriteBoxPx * 0.65f).coerceAtLeast(spriteBoxPx * 0.65f),
                    )
                    // Smooth slide up/down from rail when tucking
                    val tuckOffsetY = (1f - vis) * (spriteBoxPx * 0.75f)

                    // Species-authentic locomotion arc during tab traversal!
                    val arcLiftPx = if (isWalking) {
                        val wp = walkProgress
                        when (companionId) {
                            // Sora Koi executes a soaring Dragon-Gate parabolic leap on >=2-tab jumps!
                            GymCompanionId.ZEN_KOI -> {
                                val peak = if (walkDistanceTabs >= 2) 30.dp.toPx() else 8.dp.toPx()
                                sin(wp * PI).toFloat() * peak
                            }
                            // Kip Dragon banks smoothly up into aerial ember flight!
                            GymCompanionId.EMBER_DRAKE -> 6.dp.toPx() + sin(wp * PI).toFloat() * 14.dp.toPx()
                            // Bento Cat bounds in 2 snappy parkour pounce arcs!
                            GymCompanionId.IRON_CAT -> abs(sin(wp * PI * walkDistanceTabs.coerceAtLeast(1))).toFloat() * 11.dp.toPx()
                            // Byte Bot glides smoothly 3dp above the rail on magnetic thrusters
                            GymCompanionId.MINI_MECH -> 3.dp.toPx()
                            // Yuzu Capybara stays deadpan grounded on its cruiser skateboard!
                            GymCompanionId.CAPY_BRO -> 0f
                            GymCompanionId.NONE -> 0f
                        }
                    } else {
                        0f
                    }

                    val topLeftX = centerX - spriteBoxPx * 0.5f
                    val baseBottomY = railY + tuckOffsetY
                    val spriteTopLeftY = baseBottomY - spriteBoxPx - arcLiftPx

                    // Draw species locomotion trails behind the pet during tab travel
                    if (isWalking) {
                        drawTabTravelTrail(
                            companionId = companionId,
                            palette = palette,
                            worldStyle = worldStyle,
                            centerX = centerX,
                            railY = baseBottomY,
                            spriteCenterY = spriteTopLeftY + spriteBoxPx * 0.58f,
                            facingLeft = facingLeft,
                            t = t,
                            px = (spriteBoxPx / atlas.gridW).coerceAtLeast(1f),
                        )
                    }

                    val resolvedMood = when (action.kind) {
                        CompanionEventKind.PR_HIT,
                        CompanionEventKind.WORKOUT_FINISHED,
                        CompanionEventKind.IMPORT_SUCCEEDED,
                        CompanionEventKind.EXPORT_SUCCEEDED,
                        CompanionEventKind.POSTER_SHARED,
                        -> CompanionMood.PR_CELEBRATION
                        CompanionEventKind.SET_LOGGED -> CompanionMood.LOGGED_SET
                        CompanionEventKind.SLEEP_LOGGED -> CompanionMood.REST_DAY
                        else -> CompanionMood.IDLE
                    }

                    drawLivingCompanion(
                        companionId = companionId,
                        atlas = atlas,
                        palette = palette,
                        worldStyle = worldStyle,
                        cosmeticId = cosmeticId,
                        mood = resolvedMood,
                        activeAction = action,
                        exerciseStyle = director.activeExerciseStyle,
                        restActivity = CompanionRestActivity.NONE,
                        t = t,
                        originX = topLeftX,
                        originY = spriteTopLeftY,
                        boxW = spriteBoxPx,
                        boxH = spriteBoxPx,
                        facingLeft = facingLeft,
                        isWalking = isWalking,
                        tapPetting = action.kind == CompanionEventKind.PETTED,
                        showThemeAccessory = true,
                        todaySetsCount = director.todaySetsCount,
                        hasWeighInToday = director.hasWeighInToday,
                        hasPrToday = director.hasPrToday,
                        activeTabIndex = clampedTab,
                        sessionProgress = worldEvents.sessionProgress,
                        externalSquash = landingSquashAnim.value,
                        detachedShadowY = if (arcLiftPx > 1f) baseBottomY else null,
                        isLateNight = circadian.isLateNight,
                        helmetStroke = helmetStroke,
                        umbrellaStroke = umbrellaStroke,
                        scarfPath = scarfPath,
                    )
                }
            },
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTabTravelTrail(
    companionId: GymCompanionId,
    palette: RepsPalette,
    worldStyle: AmbientThemeStyle,
    centerX: Float,
    railY: Float,
    spriteCenterY: Float,
    facingLeft: Boolean,
    t: Double,
    px: Float,
) {
    val dir = if (facingLeft) 1f else -1f // trail trails behind travel direction
    val outline = Color(0xFF1A1628).copy(alpha = 0.65f)
    for (i in 1..4) {
        val dist = i * px * 4.2f
        val fade = (1f - i * 0.22f).coerceAtLeast(0.12f)
        val x = centerX + dir * dist
        when (companionId) {
            GymCompanionId.IRON_CAT -> {
                // Outlined pixel paw-dust puffs along the bar seam
                val puffY = railY - px * (1.8f + (i % 2) * 0.9f)
                val s = px * (1.8f - i * 0.25f)
                drawRect(outline.copy(alpha = fade * 0.55f), Offset(x - 1f, puffY - 1f), Size(s + 2f, s + 2f))
                drawRect(Color(0xFFF4EFE6).copy(alpha = fade * 0.85f), Offset(x, puffY), Size(s, s))
            }
            GymCompanionId.EMBER_DRAKE -> {
                // Fading glowing embers trailing Kip's flight path
                val emberColor = when (worldStyle) {
                    AmbientThemeStyle.ABYSSAL_DRIFT -> Color(0xFF66FFF0)
                    AmbientThemeStyle.SYNTHWAVE -> Color(0xFFFF5CA8)
                    AmbientThemeStyle.STARFIELD -> Color(0xFFFFEB8A)
                    else -> if (i % 2 == 0) Color(0xFFFF8833) else Color(0xFFFFD859)
                }
                val ey = spriteCenterY + sin(t * 10.0 + i).toFloat() * px * 1.4f
                val s = px * (1.9f - i * 0.28f)
                drawRect(emberColor.copy(alpha = fade), Offset(x, ey), Size(s, s))
            }
            GymCompanionId.MINI_MECH -> {
                // Crisp horizontal phosphor scanline jet dashes behind Byte's thrusters
                val len = px * (4.5f - i * 0.7f)
                val ty = spriteCenterY + px * 2.5f
                drawRect(palette.accent.copy(alpha = fade * 0.75f), Offset(x, ty), Size(len, px * 1.0f))
                drawRect(Color(0xFF66F0FF).copy(alpha = fade * 0.45f), Offset(x, ty + px * 1.5f), Size(len * 0.7f, px * 0.75f))
            }
            GymCompanionId.ZEN_KOI -> {
                // Flowing sinusoidal water/stardust wake ribbon behind Sora!
                val waveY = spriteCenterY + sin(t * 9.0 - i * 1.2).toFloat() * px * 2.0f
                val trailColor = when (worldStyle) {
                    AmbientThemeStyle.SAKURA -> Color(0xFFFFA8C8)
                    AmbientThemeStyle.STARFIELD -> Color(0xFFFFE58A)
                    AmbientThemeStyle.SYNTHWAVE -> Color(0xFFFF5CA8)
                    AmbientThemeStyle.LIQUID_PRISM -> Color(0xFF88EEFF)
                    else -> Color(0xFF5CEAF5)
                }
                val s = px * (1.8f - i * 0.25f)
                drawRect(trailColor.copy(alpha = fade * 0.85f), Offset(x, waveY), Size(s, s))
            }
            GymCompanionId.CAPY_BRO -> {
                // Clean skateboard wheel glide ticks along the rail (or neon tracks in Synthwave!)
                val trackColor = if (worldStyle == AmbientThemeStyle.SYNTHWAVE) Color(0xFFFF4D94) else Color(0xFFE0D4C4)
                drawRect(trackColor.copy(alpha = fade * 0.65f), Offset(x, railY - px * 0.9f), Size(px * 2.8f, px * 0.8f))
            }
            GymCompanionId.NONE -> Unit
        }
    }
}
