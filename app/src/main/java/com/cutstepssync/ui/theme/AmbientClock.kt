package com.cutstepssync.ui.theme

import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.InfiniteAnimationPolicy
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** Curated deterministic timestamp (seconds) rendered in Still mode and Roborazzi snapshots. */
internal const val INITIAL_AMBIENT_ELAPSED_SEC: Double = 14.37

/** True when running on Robolectric JVM tests where Android 13+ AGSL shaders are unavailable. */
internal val IS_ROBOLECTRIC_HOST: Boolean =
    Build.FINGERPRINT.equals("robolectric", ignoreCase = true) ||
        Build.HARDWARE.equals("robolectric", ignoreCase = true)

/** Safe gate for optional API 33+ AGSL RuntimeShader / RenderEffect enhancements. */
internal val CAN_USE_AGSL: Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !IS_ROBOLECTRIC_HOST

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
 * Phase-locked monotonic elapsed-seconds clock tuned to exact divisors of 120Hz LTPO panels
 * (`24 / 30 / 40 / 60 fps`).
 *
 * - Sleeps in `delay()` until ~2.5ms before the target VSync so Choreographer has zero pending
 *   callbacks between ticks and Android 15 LTPO can step down refresh rate cleanly.
 * - Uses `Double` seconds so fast rain (`0.45–0.95s` fall), medium gusts, and slow meteors run
 *   at true physical timescales with zero 24-second wrap teleports.
 * - Honors Compose's `InfiniteAnimationPolicy` so UI tests and Roborazzi snapshots idle cleanly.
 */
internal suspend fun runPacedMonotonicClock(
    targetFps: Int,
    initialElapsedSec: Double = INITIAL_AMBIENT_ELAPSED_SEC,
    onElapsedSec: (Double) -> Unit,
) {
    if (targetFps <= 0 || currentCoroutineContext()[InfiniteAnimationPolicy] != null) {
        onElapsedSec(initialElapsedSec)
        return
    }
    val intervalNs = 1_000_000_000L / targetFps
    var baseNanos = -1L
    var nextTargetNanos = -1L

    while (currentCoroutineContext().isActive) {
        val frameNanos = withFrameNanos { now ->
            if (baseNanos < 0L) {
                baseNanos = now
                nextTargetNanos = now
            }
            val elapsedSec = initialElapsedSec + (now - baseNanos).coerceAtLeast(0L) * 1e-9
            onElapsedSec(elapsedSec)
            now
        }
        nextTargetNanos = maxOf(nextTargetNanos + intervalNs, frameNanos + intervalNs / 2L)
        val preWakeNs = if (targetFps >= 60) 2_000_000L else 2_500_000L
        val sleepMs = (nextTargetNanos - System.nanoTime() - preWakeNs) / 1_000_000L
        if (sleepMs >= 1L) {
            delay(sleepMs)
        }
    }
}

/** Fast deterministic SplitMix32 hash in `[0f, 1f)` with zero allocations. */
internal fun hash01(seed: Int, cycle: Int): Float {
    var z = (seed * 747796405) xor (cycle * 289133645)
    z = (z xor (z ushr 16)) * -2048144789
    z = (z xor (z ushr 13)) * -1028477387
    z = z xor (z ushr 16)
    return ((z ushr 8).toFloat() / 16777216f).coerceIn(0f, 0.99999f)
}
