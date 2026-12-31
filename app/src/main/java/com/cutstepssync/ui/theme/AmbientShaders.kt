package com.cutstepssync.ui.theme

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import java.util.EnumMap

/**
 * Hardware-accelerated Android 13+ AGSL [RuntimeShader] atmospheric worlds & optical layers.
 *
 * Strictly gated by [CAN_USE_AGSL] (`Build.VERSION.SDK_INT >= 33 && !IS_ROBOLECTRIC_HOST`):
 * - Compiled once per [AmbientThemeStyle] and cached in [shaderCache] so IME resizes, Settings
 *   navigation, and scrolling `ThemeStudioScreen` swatches perform ZERO SkSL recompilations.
 * - Per-frame draws only call `setFloatUniform` (0 allocations; HWUI snapshots uniforms into an
 *   immutable `SkData` during DisplayList recording on the Main thread).
 * - Every shader uses strictly Vulkan / GLSL ES 3.00-safe math (zero `pow(negative, ...)`,
 *   zero inverted `smoothstep(hi, lo)`, strict premultiplied alpha `col <= alpha`, plus
 *   triangular-PDF IGN dithering to eliminate 8-bit OLED banding).
 */
internal class WorldShaderEffect private constructor(
    val style: AmbientThemeStyle,
    val isOpaqueBase: Boolean,
    val replacesDynamicCanvas: Boolean,
    private val runtimeShader: Any, // android.graphics.RuntimeShader on API 33+
    val brush: ShaderBrush,
) {
    @Volatile
    private var poisoned: Boolean = false

    /**
     * Draws this AGSL shader onto [scope], returning `true` on hardware GPU success or `false`
     * when running on a software Canvas or after a runtime error (caller falls back to CPU Canvas).
     */
    fun draw(
        scope: DrawScope,
        size: Size,
        elapsedSec: Double,
        intensity: Float,
        burst: Float,
        sessionProgress: Float,
        touchFrac: Offset,
        previewMode: Boolean,
        scrollVel: Float = 0f,
        dayWarmth: Float = 0f,
        nightDepth: Float = 0f,
        weatherCode: Float = 0f,
    ): Boolean {
        if (poisoned || !CAN_USE_AGSL || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        if (!scope.drawContext.canvas.nativeCanvas.isHardwareAccelerated) return false
        return runCatching {
            updateUniformsApi33(
                shader = runtimeShader as RuntimeShader,
                size = size,
                elapsedSec = elapsedSec,
                intensity = intensity,
                burst = burst,
                sessionProgress = sessionProgress,
                touchFrac = touchFrac,
                previewMode = previewMode,
                scrollVel = scrollVel,
                dayWarmth = dayWarmth,
                nightDepth = nightDepth,
                weatherCode = weatherCode,
            )
            scope.drawRect(brush = brush, size = size)
            true
        }.onFailure { err ->
            poisoned = true
            android.util.Log.w("RepsAGSL", "AGSL draw failed for $style; falling back to CPU Canvas", err)
        }.getOrDefault(false)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun updateUniformsApi33(
        shader: RuntimeShader,
        size: Size,
        elapsedSec: Double,
        intensity: Float,
        burst: Float,
        sessionProgress: Float,
        touchFrac: Offset,
        previewMode: Boolean,
        scrollVel: Float,
        dayWarmth: Float,
        nightDepth: Float,
        weatherCode: Float,
    ) {
        bindUniformsApi33(
            shader = shader,
            size = size,
            elapsedSec = elapsedSec,
            intensity = intensity,
            burst = burst,
            sessionProgress = sessionProgress,
            touchFrac = touchFrac,
            previewMode = previewMode,
            scrollVel = scrollVel,
            dayWarmth = dayWarmth,
            nightDepth = nightDepth,
            weatherCode = weatherCode,
        )
    }

    companion object {
        private val shaderCache = EnumMap<AmbientThemeStyle, WorldShaderEffect>(AmbientThemeStyle::class.java)

        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        private fun bindUniformsApi33(
            shader: RuntimeShader,
            size: Size,
            elapsedSec: Double,
            intensity: Float,
            burst: Float,
            sessionProgress: Float,
            touchFrac: Offset,
            previewMode: Boolean,
            scrollVel: Float,
            dayWarmth: Float,
            nightDepth: Float,
            weatherCode: Float,
        ) {
            val t = (elapsedSec % 3600.0).toFloat()
            val w = size.width.coerceAtLeast(1f)
            val h = size.height.coerceAtLeast(1f)
            shader.setFloatUniform("uRes", w, h)
            shader.setFloatUniform("uTime", t)
            shader.setFloatUniform("uIntensity", intensity.coerceIn(0f, 1.5f))
            shader.setFloatUniform("uBurst", burst.coerceIn(0f, 1f))
            shader.setFloatUniform("uProgress", sessionProgress.coerceIn(0f, 1f))
            shader.setFloatUniform("uTouch", touchFrac.x * w, touchFrac.y * h)
            shader.setFloatUniform("uPreview", if (previewMode) 1f else 0f)
            shader.setFloatUniform("uScrollVel", scrollVel.coerceIn(-1.5f, 1.5f))
            shader.setFloatUniform("uDayWarmth", dayWarmth.coerceIn(0f, 1f))
            shader.setFloatUniform("uNightDepth", nightDepth.coerceIn(0f, 1f))
            shader.setFloatUniform("uWeather", weatherCode.coerceIn(0f, 4f))
        }

        fun getOrCreate(style: AmbientThemeStyle): WorldShaderEffect? {
            if (!CAN_USE_AGSL || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
            shaderCache[style]?.let { cached -> if (!cached.poisoned) return cached }
            val source = shaderSourceFor(style) ?: return null
            return runCatching {
                createApi33(style, source)
            }.onSuccess {
                android.util.Log.i("RepsAGSL", "AGSL compiled OK: $style")
            }.onFailure { err ->
                android.util.Log.e("RepsAGSL", "AGSL compile FAILED for $style", err)
            }.getOrNull()?.also { created ->
                shaderCache[style] = created
            }
        }

        /** Backwards-compatible alias delegating to the compiled shader cache. */
        fun createOrNull(style: AmbientThemeStyle): WorldShaderEffect? = getOrCreate(style)

        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        private fun createApi33(style: AmbientThemeStyle, agsl: String): WorldShaderEffect {
            val rs = RuntimeShader(agsl)
            // Smoke-test all 11 uniforms inside creation runCatching so driver pruning never crashes draw().
            bindUniformsApi33(
                shader = rs,
                size = Size(100f, 100f),
                elapsedSec = 0.0,
                intensity = 1f,
                burst = 0f,
                sessionProgress = 0f,
                touchFrac = Offset(0.5f, 0.5f),
                previewMode = false,
                scrollVel = 0f,
                dayWarmth = 0f,
                nightDepth = 0f,
                weatherCode = 0f,
            )
            val isOpaque = style == AmbientThemeStyle.LIQUID_PRISM
            return WorldShaderEffect(
                style = style,
                isOpaqueBase = isOpaque,
                replacesDynamicCanvas = isOpaque,
                runtimeShader = rs,
                brush = ShaderBrush(rs),
            )
        }

        internal fun allAgslShaderSources(): Map<AmbientThemeStyle, String> =
            AmbientThemeStyle.entries
                .mapNotNull { style -> shaderSourceFor(style)?.let { style to it } }
                .toMap()

        private fun shaderSourceFor(style: AmbientThemeStyle): String? = when (style) {
            AmbientThemeStyle.TOKYO_RAIN -> AGSL_PRELUDE + AGSL_TOKYO_RAIN_GLASS
            AmbientThemeStyle.AERIAL_TIDE -> AGSL_PRELUDE + AGSL_AERIAL_VORONOI_CAUSTICS
            AmbientThemeStyle.ABYSSAL_DRIFT -> AGSL_PRELUDE + AGSL_ABYSSAL_FLUID_TOUCH
            AmbientThemeStyle.SAKURA -> AGSL_PRELUDE + AGSL_SAKURA_POND_GLOW
            AmbientThemeStyle.SUNLIT_DUNES -> AGSL_PRELUDE + AGSL_DUNES_MIE_HAZE
            AmbientThemeStyle.SYNTHWAVE -> AGSL_PRELUDE + AGSL_SYNTHWAVE_BLOOM
            AmbientThemeStyle.STARFIELD -> AGSL_PRELUDE + AGSL_STARFIELD_AURORA
            AmbientThemeStyle.AURORA_FJORD -> AGSL_PRELUDE + AGSL_AURORA_FJORD_CURTAINS
            AmbientThemeStyle.LIQUID_PRISM -> AGSL_PRELUDE + AGSL_LIQUID_PRISM_FERROFLUID
            AmbientThemeStyle.SUNLIGHT, AmbientThemeStyle.NONE -> null
        }
    }
}

// ============================================================================
// SHARED VULKAN-SAFE AGSL PRELUDE
// ============================================================================

private const val AGSL_PRELUDE = """
uniform float2 uRes;
uniform float uTime;
uniform float uIntensity;
uniform float uBurst;
uniform float uProgress;
uniform float2 uTouch;
uniform float uPreview;
uniform float uScrollVel;
uniform float uDayWarmth;
uniform float uNightDepth;
uniform float uWeather;

float invSmooth(float lo, float hi, float x) {
    return 1.0 - smoothstep(lo, hi, x);
}

float ign(float2 p) {
    return fract(52.9829189 * fract(dot(p, float2(0.06711056, 0.00583715))));
}

// Zero-mean triangular PDF dither in [-1/255, +1/255] eliminating 8-bit OLED banding.
float oledDither(float2 fc) {
    return (ign(fc) + ign(fc + float2(17.0, 31.0)) - 1.0) * (1.0 / 255.0);
}

// Subtle real-time circadian warmth (dawn/golden hour) & serene midnight shading.
float3 applyCircadianTint(float3 rgb, float2 uv) {
    float horizonBand = exp(-((uv.y - 0.68) * 3.2) * ((uv.y - 0.68) * 3.2));
    float3 golden = mix(rgb, float3(1.0, 0.74, 0.48), clamp(uDayWarmth * horizonBand * 0.36, 0.0, 0.40));
    float3 dusk = mix(golden, golden * float3(0.84, 0.88, 1.04), clamp(uNightDepth * 0.28, 0.0, 0.30));
    return clamp(dusk, 0.0, 1.0);
}

// Subtle atmospheric weather shimmer when live weather is Rain(2), Snow(3), or Storm(4).
float weatherVeil(float2 uv, float t) {
    if (uWeather < 1.5) return 0.0;
    float isSnow = step(2.5, uWeather) * (1.0 - step(3.5, uWeather));
    float isStorm = step(3.5, uWeather);
    float drift = sin(uv.x * 26.0 + t * (1.2 + isStorm * 1.4) + uv.y * 14.0) * 0.5 + 0.5;
    float snowFlake = isSnow * smoothstep(0.86, 0.99, sin(uv.x * 74.0 + t * 0.9) * cos(uv.y * 92.0 - t * 1.5)) * 0.14;
    float rainMist = (1.0 - isSnow) * drift * smoothstep(0.45, 0.90, uv.y) * (0.045 + isStorm * 0.035);
    return clamp(snowFlake + rainMist, 0.0, 0.16);
}

// Strict premultiplied RGBA output guaranteeing col.rgb <= alpha <= maxA and retaining shared uniforms.
half4 premulOut(float3 rgb, float a, float maxA, float2 fc) {
    float keepUniforms = (uProgress + uPreview + uTouch.x + uTouch.y + uScrollVel + uDayWarmth + uNightDepth + uWeather) * 0.0;
    float d = oledDither(fc);
    float alpha = clamp(a + d * 0.45 + keepUniforms, 0.0, maxA);
    float3 col = clamp(rgb + float3(d), 0.0, 1.0) * alpha;
    return half4(half3(col), half(alpha));
}
"""

// ============================================================================
// 1. TOKYO RAIN — Refractive Window Beads, Trails, Skyline Lightning & Sheen
// ============================================================================

private const val AGSL_TOKYO_RAIN_GLASS = """
float hash21(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uRes, float2(1.0));
    float aspect = uRes.x / max(uRes.y, 1.0);
    float stageMask = uPreview > 0.5 ? 1.0 : smoothstep(0.46, 0.64, uv.y);

    float2 grid = float2(10.5 * aspect, 7.2);
    float2 gv = uv * grid;
    float wxRainBoost = uWeather >= 1.5 ? 0.25 : 0.0;
    gv.y -= uTime * (0.40 + wxRainBoost) + uScrollVel * 0.48;
    gv.x += uScrollVel * 0.10;
    float2 id = floor(gv);
    float2 f = fract(gv) - 0.5;
    float rnd = hash21(id);
    float dropT = fract(uTime * (0.16 + 0.16 * rnd + wxRainBoost * 0.25) + rnd * 6.28318);
    float xOff = (rnd - 0.5) * 0.52 + sin(uv.y * 13.0 + rnd * 9.0) * 0.07;
    float yOff = (dropT - 0.5) * 0.70;
    float2 d = (f - float2(xOff, yOff)) * float2(1.0, 0.64);
    float beadVisible = smoothstep(0.18 - wxRainBoost * 0.22, 0.46, rnd);
    float bead = invSmooth(0.02, 0.115, length(d)) * beadVisible;
    float specHi = invSmooth(0.008, 0.048, length(d + float2(0.028, 0.028))) * beadVisible;
    float dy = f.y - yOff;
    float trail = invSmooth(0.008, 0.044, abs(f.x - xOff)) * smoothstep(0.0, 0.12, dy) * invSmooth(0.12, 0.46, dy) * 0.34 * beadVisible;

    // Distant skyline heat-lightning + concentric wet-glass touch sheen on burst
    float skyFlash = invSmooth(0.44, 0.80, uv.y) * (0.50 + 0.50 * sin(uTime * 34.0));
    float stormAmbient = step(3.5, uWeather) * smoothstep(0.95, 1.0, sin(uTime * 1.7) * cos(uTime * 4.3)) * 0.14 * invSmooth(0.44, 0.80, uv.y);
    float lightning = uBurst * skyFlash * 0.18 + stormAmbient;
    float2 tDiff = (fragCoord - uTouch) / max(uRes.y, 1.0);
    float tDist = length(tDiff);
    float tRadius = (1.0 - uBurst) * 0.52 + 0.04;
    float tRing = invSmooth(0.0, 0.045, abs(tDist - tRadius)) * uBurst * 0.22 * stageMask;

    float3 neon = mix(float3(0.32, 0.76, 1.0), float3(1.0, 0.42, 0.64), smoothstep(0.20, 0.85, uv.x));
    float3 dropCol = applyCircadianTint(mix(neon, float3(0.95, 0.98, 1.0), clamp(specHi * 0.75, 0.0, 1.0)), uv);
    float dropAlpha = (bead * 0.20 + specHi * 0.14 + trail * 0.10) * stageMask * uIntensity;
    float totalAlpha = dropAlpha + lightning + tRing + weatherVeil(uv, uTime) * 0.5;
    float3 blended = mix(dropCol, float3(0.76, 0.90, 1.0), clamp((lightning + tRing) / max(totalAlpha, 0.001), 0.0, 1.0));
    return premulOut(blended, totalAlpha, 0.34, fragCoord);
}
"""

// ============================================================================
// 2. AERIAL TIDE — Aspect-Correct Crystal Shallows Voronoi Caustics
// ============================================================================

private const val AGSL_AERIAL_VORONOI_CAUSTICS = """
float causticLayer(float2 p, float t) {
    float v = sin(p.x * 3.1 + t * 1.12) * cos(p.y * 2.9 - t * 0.92);
    v += sin((p.x + p.y) * 2.4 - t * 0.82) * 0.70;
    v += cos((p.x * 1.7 - p.y * 2.1) + t * 1.22) * 0.60;
    float c = clamp(1.0 - abs(v) * 0.64, 0.0, 1.0);
    return c * c * c;
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uRes, float2(1.0));
    float aspect = uRes.x / max(uRes.y, 1.0);
    float sandLine = (uPreview > 0.5 ? 0.54 : 0.72) + 0.14 * (1.0 - uv.x) - 0.08 * uv.x - 0.025 * sin(uv.x * 3.14159);
    float waterMask = invSmooth(sandLine - 0.11, sandLine + 0.015, uv.y);
    float stageMask = uPreview > 0.5 ? 1.0 : smoothstep(0.40, 0.58, uv.y);

    float2 p = float2(uv.x * aspect, uv.y) * 8.6 + float2(0.0, uScrollVel * 0.35);
    float c1 = causticLayer(p, uTime * 0.88);
    float c2 = causticLayer(p * 1.34 + float2(2.3, -1.7), -uTime * 0.70);
    float net = (c1 + c2) * 0.5 * waterMask * stageMask;

    // Subtle sunlit touch caustic pulse
    float2 tDiff = (fragCoord - uTouch) / max(uRes.y, 1.0);
    float tDist = length(tDiff);
    float tRad = (1.0 - uBurst) * 0.58 + 0.03;
    float tRipple = invSmooth(0.0, 0.048, abs(tDist - tRad)) * uBurst * waterMask * 0.18;

    float alpha = (net * (0.16 + uBurst * 0.14) + tRipple) * uIntensity + weatherVeil(uv, uTime) * 0.45;
    float3 warmSun = applyCircadianTint(mix(float3(0.84, 0.99, 1.0), float3(1.0, 0.97, 0.82), clamp(uProgress * 0.45 + uBurst * 0.45 + uDayWarmth * 0.35, 0.0, 1.0)), uv);
    return premulOut(warmSun, alpha, 0.27, fragCoord);
}
"""

// ============================================================================
// 3. ABYSSAL DRIFT — Volumetric Feathered God-Rays & Bioluminescent Shockwave
// ============================================================================

private const val AGSL_ABYSSAL_FLUID_TOUCH = """
half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uRes, float2(1.0));
    float fadeY = invSmooth(0.58, 0.90, uv.y);
    float tiltedX = uv.x - uv.y * 0.132;

    // 3 soft feathered volumetric turquoise sunlight shafts descending into the deep
    float d0 = tiltedX - (0.20 + sin(uTime * 0.35) * 0.025);
    float d1 = tiltedX - (0.50 + sin(uTime * 0.35 + 2.1) * 0.025);
    float d2 = tiltedX - (0.78 + sin(uTime * 0.35 + 4.2) * 0.025);
    float b0 = 0.58 + 0.42 * sin(uTime * 0.55);
    float b1 = 0.58 + 0.42 * sin(uTime * 0.55 + 1.9);
    float b2 = 0.58 + 0.42 * sin(uTime * 0.55 + 3.8);
    float rays = (exp(-d0 * d0 * 115.0) * b0 + exp(-d1 * d1 * 72.0) * b1 + exp(-d2 * d2 * 145.0) * b2) * fadeY * 0.075 * uIntensity;

    // Gentle deep-sea bioluminescent current silk coupled with scroll inertia
    float wave = sin(uv.x * 7.5 + uTime * 0.62 + uScrollVel * 0.42 + sin(uv.y * 5.0 - uTime * 0.42)) * 0.5 + 0.5;
    float w2 = wave * wave;
    float silk = (w2 * w2) * smoothstep(0.36, 0.88, uv.y) * 0.062 * uIntensity;

    // Dual-ring expanding bioluminescent touch / PR shockwave!
    float2 diff = (fragCoord - uTouch) / max(uRes.y, 1.0);
    float dist = length(diff);
    float radius = (1.0 - uBurst) * 0.74 + 0.04;
    float ring1 = invSmooth(0.0, 0.048, abs(dist - radius));
    float ring2 = invSmooth(0.0, 0.032, abs(dist - max(radius - 0.055, 0.0))) * 0.55;
    float ring = (ring1 + ring2) * uBurst * (0.24 + 0.08 * sin(dist * 42.0 - uTime * 7.5));

    float totalA = rays + silk + ring * 0.82 + weatherVeil(uv, uTime) * 0.35;
    float ringShare = clamp((ring * 0.82) / max(totalA, 0.001), 0.0, 1.0);
    float3 col = applyCircadianTint(mix(float3(0.24, 0.92, 0.86), float3(0.42, 0.82, 1.0), ringShare * 0.55), uv);
    return premulOut(col, totalA, 0.34, fragCoord);
}
"""

// ============================================================================
// 4. KYOTO SAKURA — Rippled Moon & Lantern Pond Reflections + Dusk & PR Glow
// ============================================================================

private const val AGSL_SAKURA_POND_GLOW = """
half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uRes, float2(1.0));
    float horizon = uPreview > 0.5 ? 0.64 : 0.77;
    float pondMask = smoothstep(horizon - 0.008, horizon + 0.028, uv.y);
    float depth = clamp((uv.y - horizon) / max(1.0 - horizon, 0.05), 0.0, 1.0);

    // 2-octave horizontal capillary pond ripples coupled with scroll inertia
    float r1 = sin(uv.y * 105.0 - uTime * 2.8 - uScrollVel * 3.2 + sin(uv.x * 15.0 + uTime * 1.05));
    float r2 = sin(uv.y * 175.0 + uTime * 1.9 - uv.x * 9.0);
    float ripple = clamp(0.55 + 0.30 * r1 + 0.15 * r2, 0.15, 1.0);
    float xDistort = r1 * (0.006 + depth * 0.012);

    float moonX = uPreview > 0.5 ? 0.56 : 0.24;
    float dxMoon = (uv.x + xDistort - moonX) * (5.2 + depth * 3.4);
    float moonRefl = exp(-dxMoon * dxMoon) * pondMask * ripple * (1.0 - depth * 0.55) * 0.26 * uIntensity;

    float dxLantern = (uv.x + xDistort - 0.77) * (8.2 + depth * 3.2);
    float lanternRefl = exp(-dxLantern * dxLantern) * pondMask * ripple * (1.0 - depth * 0.62) * 0.22 * uIntensity;

    // Gentle session-arc rose dusk + circadian sunrise/sunset wash + golden PR sky glow + pond touch ripple
    float dusk = (uPreview > 0.5 ? 0.0 : (uProgress * 0.075 + uDayWarmth * 0.09) * smoothstep(0.42, 0.76, uv.y) * uIntensity);
    float prGold = uBurst * invSmooth(0.48, 0.82, uv.y) * 0.13;
    float2 tDiff = (fragCoord - uTouch) / max(uRes.y, 1.0);
    float tDist = length(tDiff);
    float tRad = (1.0 - uBurst) * 0.55 + 0.03;
    float pondRipple = invSmooth(0.0, 0.038, abs(tDist - tRad)) * pondMask * uBurst * 0.16;
    float wx = weatherVeil(uv, uTime) * 0.65;

    float totalA = moonRefl + lanternRefl + dusk + prGold + pondRipple + wx;
    float3 sumCol = float3(1.0, 0.86, 0.92) * (moonRefl + pondRipple + wx) +
        float3(1.0, 0.72, 0.42) * lanternRefl +
        mix(float3(1.0, 0.56, 0.76), float3(1.0, 0.70, 0.46), uDayWarmth * 0.65) * dusk +
        float3(1.0, 0.86, 0.54) * prGold;
    float3 normCol = applyCircadianTint(sumCol / max(totalA, 0.001), uv);
    return premulOut(normCol, totalA, 0.30, fragCoord);
}
"""

// ============================================================================
// 5. SUNLIT DUNES — Warm Mie Solar Corona & Horizon Mirage Shimmer
// ============================================================================

private const val AGSL_DUNES_MIE_HAZE = """
half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uRes, float2(1.0));
    float aspect = uRes.x / max(uRes.y, 1.0);
    float2 sunPos = float2(0.76, uPreview > 0.5 ? 0.30 : 0.625);
    float2 delta = (uv - sunPos) * float2(aspect, 1.0);
    float dist = length(delta);

    float shimmer = 0.93 + 0.07 * sin(uv.y * 34.0 - uTime * 2.2 - uScrollVel * 1.8 + uv.x * 9.0);
    float mie = exp(-dist * 4.2) * shimmer * (0.14 + uProgress * 0.08 + uDayWarmth * 0.09 + uBurst * 0.16) * uIntensity;
    float ridgeY = uPreview > 0.5 ? 0.56 : 0.72;
    float dr = (uv.y - ridgeY) * 14.0;
    float mirage = exp(-dr * dr) * (0.045 + uProgress * 0.05 + uDayWarmth * 0.05) * shimmer * uIntensity;

    float totalA = mie + mirage + weatherVeil(uv, uTime) * 0.4;
    float3 warmTint = applyCircadianTint(mix(float3(1.0, 0.90, 0.68), float3(1.0, 0.56, 0.32), clamp(uProgress * 0.65 + uDayWarmth * 0.55 + uBurst * 0.35, 0.0, 1.0)), uv);
    return premulOut(warmTint, totalA, 0.26, fragCoord);
}
"""

// ============================================================================
// 6. SYNTHWAVE — Horizon Atmospheric Bloom & PR Warp Flare
// ============================================================================

private const val AGSL_SYNTHWAVE_BLOOM = """
half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uRes, float2(1.0));
    float horizon = uPreview > 0.5 ? 0.58 : 0.74;
    float band = exp(-abs(uv.y - horizon) * 18.0);
    float scan = 0.88 + 0.12 * sin(uv.y * 210.0 - uTime * 5.2 - uScrollVel * 4.0);
    float pulse = (0.10 + 0.025 * sin(uTime * 2.0) + uBurst * 0.20) * uIntensity * scan;
    float3 neon = mix(float3(1.0, 0.36, 0.68), float3(0.32, 0.94, 1.0), smoothstep(0.30, 0.78, abs(uv.x - 0.5) * 2.0));
    float3 col = applyCircadianTint(mix(neon, float3(1.0, 0.88, 0.54), uBurst * 0.55), uv);
    return premulOut(col, band * pulse + weatherVeil(uv, uTime) * 0.35, 0.28, fragCoord);
}
"""

// ============================================================================
// 7. STARFIELD — Milky Way Cosmic Dust Ribbon & Alpine Airglow
// ============================================================================

private const val AGSL_STARFIELD_AURORA = """
half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uRes, float2(1.0));
    float skyMask = invSmooth(0.52, 0.79, uv.y) * (uPreview > 0.5 ? 1.0 : smoothstep(0.14, 0.32, uv.y));
    float dy = (uv.y - (0.68 - uv.x * 0.26) + uScrollVel * 0.022) * 5.0;
    float ribbon = exp(-dy * dy);
    float shimmer = 0.76 + 0.24 * sin(uv.x * 13.0 + uTime * 0.85 + uv.y * 7.5);
    float strength = ribbon * skyMask * shimmer * (0.085 + uProgress * 0.055 + uNightDepth * 0.04 + uBurst * 0.14) * uIntensity;
    float3 col = applyCircadianTint(mix(float3(0.46, 0.58, 1.0), float3(0.76, 0.60, 1.0), uv.x), uv);
    return premulOut(col, strength + weatherVeil(uv, uTime) * 0.5, 0.24, fragCoord);
}
"""

// ============================================================================
// 8. AURORA FJORD — Volumetric Nordic Curtains & Rippled Glacial Reflection
// ============================================================================

private const val AGSL_AURORA_FJORD_CURTAINS = """
float auroraCurtain(float x, float ySample, float baseHeight, float t, float freq, float phase) {
    float fold1 = sin(x * freq + t * 0.52 + sin(x * (freq * 0.52) - t * 0.34 + phase) * 1.35);
    float fold2 = sin(x * (freq * 1.65) - t * 0.68 + fold1 * 0.85 + phase);
    float edgeY = baseHeight - 0.055 * fold1 - 0.028 * fold2;
    // Asymmetric altitude profile: crisp bright lower ionization rim, tall soft upper rays
    float dy = ySample - edgeY;
    float sharpLower = exp(-dy * dy * 260.0);
    float tallUpper = dy < 0.0 ? exp(-dy * dy * 24.0) : exp(-dy * dy * 190.0);
    float profile = sharpLower * 0.55 + tallUpper * 0.65;
    float striations = 0.68 + 0.32 * sin(x * 38.0 + fold1 * 3.6 + t * 0.75 + phase);
    float waveMod = 0.58 + 0.42 * sin(x * 10.5 + t * 1.05 + fold1 + phase);
    return profile * striations * waveMod;
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uRes, float2(1.0));
    float horizon = uPreview > 0.5 ? 0.66 : 0.77;
    float inSky = invSmooth(horizon - 0.05, horizon + 0.01, uv.y) * (uPreview > 0.5 ? 1.0 : smoothstep(0.18, 0.44, uv.y));
    float inLake = smoothstep(horizon - 0.01, horizon + 0.025, uv.y);

    float lakeDepth = clamp((uv.y - horizon) / max(1.0 - horizon, 0.05), 0.0, 1.0);
    float ySample = inLake > 0.1 ? (horizon - (uv.y - horizon) * 1.12) : uv.y;
    float xRipple = inLake > 0.1 ? sin(uv.y * 130.0 - uTime * 3.4) * (0.006 + lakeDepth * 0.012) : 0.0;
    float x = uv.x + xRipple + uScrollVel * 0.065;

    float c1 = auroraCurtain(x, ySample, horizon - (uPreview > 0.5 ? 0.16 : 0.125), uTime, 5.0, 0.0);
    float c2 = auroraCurtain(x, ySample, horizon - (uPreview > 0.5 ? 0.25 : 0.175), uTime * 1.12, 6.2, 2.3) * 0.72;
    float band = clamp(c1 + c2, 0.0, 1.35);

    float mask = max(inSky, inLake * (0.48 * (1.0 - lakeDepth * 0.35)));
    float altitude = clamp((horizon - ySample) * 4.4, 0.0, 1.0);
    float3 emerald = float3(0.15, 0.96, 0.68);
    float3 violet = float3(0.56, 0.36, 1.0);
    float3 stormGold = float3(1.0, 0.80, 0.46);
    float3 baseCol = mix(emerald, violet, clamp(altitude + uProgress * 0.18 + uNightDepth * 0.14, 0.0, 1.0));
    baseCol = applyCircadianTint(mix(baseCol, stormGold, clamp(uBurst * 0.50 + uDayWarmth * 0.42, 0.0, 0.72)), uv);
    // Warm golden-hour atmospheric horizon band when Circadian Golden/Dawn is active
    float goldenWash = exp(-((uv.y - (horizon - 0.08)) * 4.5) * ((uv.y - (horizon - 0.08)) * 4.5)) * uDayWarmth * 0.24;

    // Subtle pond touch ripple across the mirror lake
    float2 tDiff = (fragCoord - uTouch) / max(uRes.y, 1.0);
    float tDist = length(tDiff);
    float tRad = (1.0 - uBurst) * 0.56 + 0.03;
    float lakeTouch = invSmooth(0.0, 0.035, abs(tDist - tRad)) * inLake * uBurst * 0.20;

    float alpha = band * mask * (0.36 + uProgress * 0.10 + uBurst * 0.24) * uIntensity + lakeTouch + goldenWash + weatherVeil(uv, uTime) * 0.75;
    return premulOut(baseCol, alpha, 0.56, fragCoord);
}
"""

// ============================================================================
// 9. LIQUID PRISM — Opaque GPU-Native Obsidian Ferrofluid + Analytical Ripples
// ============================================================================

private const val AGSL_LIQUID_PRISM_FERROFLUID = """
float fluidHeight(float2 p, float t) {
    float h = sin(p.x * 2.35 + t * 0.72) * cos(p.y * 2.10 - t * 0.58);
    h += 0.54 * sin((p.x * 1.75 - p.y * 2.55) + t * 0.88);
    h += 0.34 * cos((p.x * 3.45 + p.y * 3.05) - t * 1.08);
    return h;
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uRes, float2(1.0));
    float aspect = uRes.x / max(uRes.y, 1.0);
    float stageMask = uPreview > 0.5 ? 1.0 : smoothstep(0.32, 0.60, uv.y);

    // Deep obsidian OLED base gradient (replaces Layer 1 + 24 CPU Canvas paths!)
    float3 topObs = float3(0.004, 0.004, 0.016);
    float3 midObs = float3(0.018, 0.022, 0.056);
    float3 lowObs = float3(0.035, 0.043, 0.102);
    float3 baseObsidian = uv.y < 0.78
        ? mix(topObs, midObs, smoothstep(0.0, 0.78, uv.y))
        : mix(midObs, lowObs, smoothstep(0.78, 1.0, uv.y));

    // Aspect-correct 3-octave ferrofluid heightfield coupled smoothly with scroll inertia!
    float2 p = float2(uv.x * aspect, uv.y) * 3.6 + float2(uScrollVel * 0.12, uScrollVel * 0.26);
    float eps = 0.032;
    float hc = fluidHeight(p, uTime);
    float hx = fluidHeight(p + float2(eps, 0.0), uTime);
    float hy = fluidHeight(p + float2(0.0, eps), uTime);

    // True analytical radial gradient for concentric touch / PR / pet-landing ripples!
    float2 diff = (fragCoord - uTouch) / max(uRes.y, 1.0);
    float dist = length(diff);
    float waveFront = (1.0 - uBurst) * 0.76 + 0.03;
    float delta = dist - waveFront;
    float env = exp(-delta * delta * 82.0) * uBurst;
    float k = 34.0;
    float dWaveDr = (k * cos(delta * k) - 164.0 * delta * sin(delta * k)) * env * 0.032;
    float2 touchGrad = dist > 0.001 ? (diff / dist) * dWaveDr : float2(0.0);

    float3 n = normalize(float3((hc - hx) * 1.9 + touchGrad.x + uScrollVel * 0.06, (hc - hy) * 1.9 + touchGrad.y, 0.44));

    // Algebraic Blinn-Phong specular & cubic Fresnel (zero pow() calls!)
    float3 lightDir = normalize(float3(0.42, -0.54, 0.73));
    float ndl = max(dot(n, lightDir), 0.0);
    float s2 = ndl * ndl;
    float s4 = s2 * s2;
    float spec = s4 * s4 * s2;
    float f1 = 1.0 - clamp(n.z, 0.0, 1.0);
    float fresnel = f1 * f1 * f1;

    // Restrained thin-film iridescent interference (cyan -> amethyst -> molten copper)
    float iridPhase = n.x * 3.1 + n.y * 2.3 + uTime * 0.42 + uProgress * 1.4 + uDayWarmth * 0.9;
    float3 rainbow = 0.52 + 0.48 * cos(iridPhase + float3(0.0, 2.094, 4.188));
    float3 molten = applyCircadianTint(mix(rainbow, float3(1.0, 0.82, 0.46), clamp(uBurst * 0.48 + uDayWarmth * 0.20, 0.0, 0.65)), uv);

    float lum = (spec * 0.62 + fresnel * 0.30 + abs(dWaveDr) * 0.22 + abs(uScrollVel) * 0.06) * stageMask * (0.84 + uBurst * 0.52) * uIntensity;
    float3 outCol = clamp(baseObsidian + molten * clamp(lum, 0.0, 0.58) + float3(weatherVeil(uv, uTime) * 0.20) + float3(oledDither(fragCoord)), 0.0, 1.0);
    return half4(half3(outCol), 1.0);
}
"""
