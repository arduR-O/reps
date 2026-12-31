package com.cutstepssync.ui.theme

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Tactile X-axis linear motor haptic choreography using [VibrationEffect.Composition] (API 30+)
 * with safe fallback on API 28–29 and zero-op safety under Robolectric or headless devices.
 */
object RepsHaptics {

    private fun getVibrator(context: Context): Vibrator? {
        if (IS_ROBOLECTRIC_HOST) return null
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                mgr?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()?.takeIf { runCatching { it.hasVibrator() }.getOrDefault(false) }
    }

    /** Crisp mechanical iron click on saving a set. */
    fun performSetSaved(context: Context) {
        val vib = getVibrator(context) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vib.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                )
            ) {
                val effect = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.72f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.36f, 28)
                    .compose()
                vib.vibrate(effect)
            } else {
                vib.vibrate(VibrationEffect.createOneShot(14L, 140))
            }
        }
    }

    /** Rising double-thump + metallic shimmer when hitting a Weight, Rep, or 1RM PR. */
    fun performPrCelebration(context: Context) {
        val vib = getVibrator(context) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                vib.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_THUD,
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                )
            ) {
                val effect = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.65f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.82f, 45)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 35)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.45f, 45)
                    .compose()
                vib.vibrate(effect)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vib.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                )
            ) {
                val effect = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.90f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 70)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.50f, 55)
                    .compose()
                vib.vibrate(effect)
            } else {
                vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 22, 48, 36), intArrayOf(0, 170, 0, 255), -1))
            }
        }
    }

    /** Weight-scaled metallic bumper-plate clink inside the interactive visual barbell loader. */
    fun performPlateTap(context: Context, plateWeightKg: Double = 10.0) {
        val vib = getVibrator(context) ?: return
        val intensity = ((plateWeightKg / 25.0).toFloat() * 0.55f + 0.35f).coerceIn(0.35f, 0.95f)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                plateWeightKg >= 15.0 &&
                vib.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_THUD,
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                )
            ) {
                val effect = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, intensity)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, intensity * 0.55f, 18)
                    .compose()
                vib.vibrate(effect)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)
            ) {
                val effect = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, intensity)
                    .compose()
                vib.vibrate(effect)
            } else {
                val amp = (intensity * 180f).toInt().coerceIn(60, 220)
                vib.vibrate(VibrationEffect.createOneShot(9L, amp))
            }
        }
    }

    /** Gentle soft purr/pop when petting a gym companion. */
    fun performPetTap(context: Context) {
        val vib = getVibrator(context) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                vib.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                )
            ) {
                val effect = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.55f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.38f, 52)
                    .compose()
                vib.vibrate(effect)
            } else {
                vib.vibrate(VibrationEffect.createOneShot(10L, 95))
            }
        }
    }
}
