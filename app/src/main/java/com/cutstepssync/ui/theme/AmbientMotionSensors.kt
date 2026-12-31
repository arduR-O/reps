package com.cutstepssync.ui.theme

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlin.math.abs
import kotlin.math.exp

enum class WorldReactionKind {
    NONE,
    SET_LOGGED,
    PR_CELEBRATION,
    TOUCH_RIPPLE,
}

/**
 * Lightweight, draw-phase readable event bus bridging workout actions (set logged, PR hit,
 * touch ripple, session completion arc) directly into [AmbientThemeBackdrop] without causing
 * tree-wide Compose recompositions.
 */
@Stable
class AmbientWorldEventState {
    var burstNonce by mutableIntStateOf(0)
        private set
    var burstStartUptimeMs by mutableLongStateOf(0L)
        private set
    var burstKind by mutableStateOf(WorldReactionKind.NONE)
        private set
    var touchOriginFrac by mutableStateOf(Offset(0.5f, 0.42f))
        private set
    var sessionProgress by mutableFloatStateOf(0f)
    /** Trailing 14-day active workout days (drives subtle zero-guilt Living Sanctuary world richness). */
    var recentWorkoutDays14d by mutableIntStateOf(0)
    /** Trailing 30-day PR count (pins persistent golden constellation stars into Starfield!). */
    var recentPrCount30d by mutableIntStateOf(0)
    /** Opt-in real-time circadian solar warmth (`[0..1]`, peaking at dawn & golden hour). */
    var circadianWarmth by mutableFloatStateOf(0f)
    /** Opt-in real-time circadian midnight depth (`[0..1]`, peaking near midnight). */
    var circadianNight by mutableFloatStateOf(0f)
    /** Opt-in zero-permission atmospheric weather state (`CLEAR` when disabled). */
    var weatherAtmosphere by mutableStateOf(WeatherAtmosphere.CLEAR)

    @Volatile
    private var scrollVelPeak: Float = 0f
    @Volatile
    private var scrollVelUptimeMs: Long = 0L

    /** Passive nested-scroll observer feeding smooth inertia into GPU shaders (zero scroll interception). */
    val scrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (abs(available.y) > 0.5f) {
                recordScrollDelta(available.y)
            }
            return Offset.Zero
        }
    }

    fun recordScrollDelta(deltaY: Float, nowUptimeMs: Long = android.os.SystemClock.uptimeMillis()) {
        val current = currentScrollVelocity(nowUptimeMs)
        val impulse = (deltaY / 110f).coerceIn(-1.2f, 1.2f)
        scrollVelPeak = (current * 0.65f + impulse).coerceIn(-1.5f, 1.5f)
        scrollVelUptimeMs = nowUptimeMs
    }

    /** Exponentially decaying scroll inertia in `[-1.5f, 1.5f]` read solely in draw phase. */
    fun currentScrollVelocity(nowUptimeMs: Long = android.os.SystemClock.uptimeMillis()): Float {
        if (scrollVelUptimeMs <= 0L || abs(scrollVelPeak) < 0.005f) return 0f
        val elapsedSec = ((nowUptimeMs - scrollVelUptimeMs).coerceAtLeast(0L)) / 1000.0
        val decayed = (scrollVelPeak * exp(-elapsedSec * 4.2)).toFloat()
        return if (abs(decayed) < 0.005f) 0f else decayed
    }

    fun triggerPrBurst(originFrac: Offset = Offset(0.5f, 0.42f)) {
        touchOriginFrac = originFrac
        burstKind = WorldReactionKind.PR_CELEBRATION
        burstStartUptimeMs = android.os.SystemClock.uptimeMillis()
        burstNonce++
    }

    fun triggerSetPulse(originFrac: Offset = Offset(0.75f, 0.36f)) {
        touchOriginFrac = originFrac
        burstKind = WorldReactionKind.SET_LOGGED
        burstStartUptimeMs = android.os.SystemClock.uptimeMillis()
        burstNonce++
    }

    fun triggerTouchRipple(originFrac: Offset) {
        touchOriginFrac = originFrac
        burstKind = WorldReactionKind.TOUCH_RIPPLE
        burstStartUptimeMs = android.os.SystemClock.uptimeMillis()
        burstNonce++
    }

    /** Remaining milliseconds before the active burst finishes (0 when idle), for event-driven boosts. */
    fun remainingBurstDurationMs(nowUptimeMs: Long = android.os.SystemClock.uptimeMillis()): Long {
        if (burstKind == WorldReactionKind.NONE || burstStartUptimeMs <= 0L) return 0L
        val durationMs = when (burstKind) {
            WorldReactionKind.PR_CELEBRATION -> 2400L
            WorldReactionKind.SET_LOGGED -> 1100L
            WorldReactionKind.TOUCH_RIPPLE -> 1300L
            WorldReactionKind.NONE -> 0L
        }
        val elapsed = (nowUptimeMs - burstStartUptimeMs).coerceAtLeast(0L)
        return (durationMs - elapsed).coerceAtLeast(0L)
    }

    /** Normalized [0..1] burst envelope for smooth 2.4s PR / 1.1s set/touch world events. */
    fun currentBurstStrength(nowUptimeMs: Long = android.os.SystemClock.uptimeMillis()): Float {
        if (burstKind == WorldReactionKind.NONE || burstStartUptimeMs <= 0L) return 0f
        val durationMs = when (burstKind) {
            WorldReactionKind.PR_CELEBRATION -> 2400f
            WorldReactionKind.SET_LOGGED -> 1100f
            WorldReactionKind.TOUCH_RIPPLE -> 1300f
            WorldReactionKind.NONE -> return 0f
        }
        val elapsed = (nowUptimeMs - burstStartUptimeMs).coerceAtLeast(0L).toFloat()
        if (elapsed >= durationMs) return 0f
        val t = elapsed / durationMs
        // Fast attack (first 12%), smooth quadratic decay tail
        return if (t < 0.12f) {
            t / 0.12f
        } else {
            val d = (t - 0.12f) / 0.88f
            (1f - d) * (1f - d)
        }.coerceIn(0f, 1f)
    }
}

val LocalWorldEventState = compositionLocalOf { AmbientWorldEventState() }
val LocalGyroParallaxEnabled = compositionLocalOf { false }
val LocalCompanionCosmetic = compositionLocalOf { CompanionCosmeticId.NONE }

/**
 * Gimbal-lock-free, wraparound-free 3D gravity-vector tilt filter in normalized [-1f, 1f] x [-1f, 1f].
 * Projects device orientation directly from the 3x3 rotation matrix gravity row `(rot[6], rot[7], rot[8])`
 * so crossing ±π roll or holding the phone upright/overhead on a bench never snaps or wraps.
 */
internal class GyroParallaxFilter(
    private val maxTiltRad: Float = 0.42f,
) {
    private var calibrated = false
    private var baseGx = 0f
    private var baseGy = 0f
    private var baseGz = 1f
    private var smoothX = 0f
    private var smoothY = 0f
    private var lastPublishedX = 0f
    private var lastPublishedY = 0f

    fun step(rotMatrix: FloatArray): Offset? {
        if (rotMatrix.size < 9) return null
        val gx = rotMatrix[6]
        val gy = rotMatrix[7]
        val gz = rotMatrix[8]
        val mag = kotlin.math.sqrt((gx * gx + gy * gy + gz * gz).toDouble()).toFloat()
        if (!mag.isFinite() || mag < 1e-4f) return null
        val nx = gx / mag
        val ny = gy / mag
        val nz = gz / mag

        if (!calibrated) {
            baseGx = nx
            baseGy = ny
            baseGz = nz
            calibrated = true
            return null
        }

        // Gentle neutral auto-centering normalized onto the unit sphere
        val bxRaw = baseGx + (nx - baseGx) * 0.008f
        val byRaw = baseGy + (ny - baseGy) * 0.008f
        val bzRaw = baseGz + (nz - baseGz) * 0.008f
        val bMag = kotlin.math.sqrt((bxRaw * bxRaw + byRaw * byRaw + bzRaw * bzRaw).toDouble()).toFloat()
        if (bMag > 1e-4f) {
            baseGx = bxRaw / bMag
            baseGy = byRaw / bMag
            baseGz = bzRaw / bMag
        }

        // Left/right tilt: arcsin of horizontal gravity delta (continuous across upright, flat, and inverted)
        val deltaRoll = kotlin.math.asin((nx - baseGx).coerceIn(-1f, 1f))
        // Forward/back pitch: signed angle in device YZ plane (continuous across ±π and overhead bench angles)
        val crossYZ = ny * baseGz - nz * baseGy
        val dotYZ = ny * baseGy + nz * baseGz
        val deltaPitch = if (kotlin.math.abs(crossYZ) < 1e-5f && kotlin.math.abs(dotYZ) < 1e-5f) {
            0f
        } else {
            kotlin.math.atan2(crossYZ.toDouble(), dotYZ.toDouble()).toFloat()
        }

        val targetX = (deltaRoll / maxTiltRad).coerceIn(-1f, 1f)
        val targetY = (deltaPitch / maxTiltRad).coerceIn(-1f, 1f)
        smoothX += (targetX - smoothX) * 0.14f
        smoothY += (targetY - smoothY) * 0.14f

        // Noise deadband lets Android 15 LTPO step down when the phone sits flat on a bench
        return if (kotlin.math.abs(smoothX - lastPublishedX) > 0.0018f ||
            kotlin.math.abs(smoothY - lastPublishedY) > 0.0018f
        ) {
            lastPublishedX = smoothX
            lastPublishedY = smoothY
            Offset(smoothX, smoothY)
        } else {
            null
        }
    }
}

/**
 * Low-pass filtered 3D gyroscope tilt parallax in normalized [-1f, 1f] x [-1f, 1f] units.
 *
 * Strictly zero-cost when disabled, backgrounded, under Reduce Motion, or on Robolectric:
 * the hardware sensor listener is only registered while RESUMED and [enabled] is true, and
 * unregisters immediately in [DisposableEffect.onDispose].
 */
@Composable
fun rememberGyroParallax(enabled: Boolean): State<Offset> {
    val offsetState = remember { mutableStateOf(Offset.Zero) }
    val reduceMotion = LocalReduceMotion.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val shouldListen = enabled && isResumed && !reduceMotion && !IS_ROBOLECTRIC_HOST
    val context = LocalContext.current

    DisposableEffect(shouldListen, context) {
        if (!shouldListen) {
            offsetState.value = Offset.Zero
            return@DisposableEffect onDispose { }
        }
        val mgr = runCatching {
            context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        }.getOrNull()
        val sensor = mgr?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: mgr?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (mgr == null || sensor == null) {
            offsetState.value = Offset.Zero
            return@DisposableEffect onDispose { }
        }

        val rotMatrix = FloatArray(9)
        val filter = GyroParallaxFilter()

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                val next = filter.step(rotMatrix)
                if (next != null) {
                    offsetState.value = next
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        runCatching {
            mgr.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            runCatching { mgr.unregisterListener(listener) }
        }
    }

    return offsetState
}
