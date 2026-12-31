package com.cutstepssync.ui.theme

import androidx.compose.runtime.compositionLocalOf
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp

enum class CircadianPhase(val label: String) {
    DAWN("Dawn"),
    DAY("Day"),
    GOLDEN_HOUR("Golden"),
    NIGHT("Night"),
}

data class CircadianState(
    val phase: CircadianPhase,
    /** Warm amber/rose horizon tint strength in `[0f, 1f]` peaking at dawn and golden hour. */
    val warmthFactor: Float,
    /** Deep velvet midnight shading in `[0f, 1f]` peaking around midnight. */
    val nightDepth: Float,
    /** True during late-night gym sessions (`22:00–04:30`) for subtle companion headlamp micro-detail. */
    val isLateNight: Boolean,
)

enum class WeatherAtmosphere(val code: Int, val label: String, val shaderFloat: Float) {
    CLEAR(0, "Clear", 0f),
    CLOUDY(1, "Cloudy", 1f),
    RAIN(2, "Rain", 2f),
    SNOW(3, "Snow", 3f),
    STORM(4, "Storm", 4f),
    ;

    companion object {
        fun fromCode(code: Int): WeatherAtmosphere =
            entries.firstOrNull { it.code == code } ?: CLEAR

        /** Map standard WMO weather interpretation codes from Open-Meteo to our 5 atmospheric states. */
        fun fromWmoCode(wmo: Int): WeatherAtmosphere = when (wmo) {
            0, 1 -> CLEAR
            2, 3, 45, 48 -> CLOUDY
            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> RAIN
            71, 73, 75, 77, 85, 86 -> SNOW
            95, 96, 99 -> STORM
            else -> CLEAR
        }
    }
}

data class WeatherSnapshot(
    val atmosphere: WeatherAtmosphere,
    val tempC: Float?,
    val resolvedName: String?,
)

val LocalCircadianState = compositionLocalOf {
    CircadianState(
        phase = CircadianPhase.DAY,
        warmthFactor = 0f,
        nightDepth = 0f,
        isLateNight = false,
    )
}

/**
 * Pure local-clock circadian solar calculator (0 permissions, 0 network).
 *
 * Smoothly blends Dawn (05:00–08:30), Day (08:30–16:30), Golden Hour (16:30–19:30), and Night
 * (19:30–05:00) into continuous shader uniforms (`warmthFactor`, `nightDepth`).
 */
object CircadianClock {
    fun compute(time: LocalTime = LocalTime.now()): CircadianState {
        val hour = time.hour + time.minute / 60f
        val phase = when {
            hour in 5.0f..<8.5f -> CircadianPhase.DAWN
            hour in 8.5f..<16.5f -> CircadianPhase.DAY
            hour in 16.5f..<19.5f -> CircadianPhase.GOLDEN_HOUR
            else -> CircadianPhase.NIGHT
        }
        // Smooth twin Gaussian peaks at sunrise (6:30) and golden hour (18:00)
        val dDawn = (hour - 6.5f) / 1.45f
        val dDusk = (hour - 18.0f) / 1.45f
        val warmth = maxOf(
            exp((-dDawn * dDawn).toDouble()).toFloat() * 0.85f,
            exp((-dDusk * dDusk).toDouble()).toFloat() * 1.0f,
        ).coerceIn(0f, 1f)

        // Smooth cosine night envelope peaking at midnight (0:00) and zero at noon (12:00)
        val solarNoonDist = ((hour - 12f) / 12f) * PI
        val nightRaw = ((-cos(solarNoonDist)).toFloat() * 0.5f + 0.5f)
        val night = ((nightRaw - 0.35f) / 0.65f).coerceIn(0f, 1f)
        val isLateNight = hour >= 22.0f || hour < 4.5f

        return CircadianState(
            phase = phase,
            warmthFactor = warmth,
            nightDepth = night,
            isLateNight = isLateNight,
        )
    }

    fun previewFor(phase: CircadianPhase): CircadianState = when (phase) {
        CircadianPhase.DAWN -> compute(LocalTime.of(6, 30))
        CircadianPhase.DAY -> compute(LocalTime.of(13, 0))
        CircadianPhase.GOLDEN_HOUR -> compute(LocalTime.of(18, 0))
        CircadianPhase.NIGHT -> compute(LocalTime.of(23, 0))
    }
}

/**
 * Zero-permission, zero-API-key atmospheric weather fetcher backed by Open-Meteo's public
 * geocoding + current-weather endpoints. Strictly opt-in (only runs when user enters a city) and
 * cached for 3 hours in `SyncPreferences`.
 */
object LiveWeatherClient {
    const val CACHE_TTL_MS: Long = 3L * 60L * 60L * 1000L
    private const val MAX_WEATHER_RESPONSE_BYTES: Long = 256L * 1024L

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    fun fetchForCity(cityName: String, httpClient: OkHttpClient = client): WeatherSnapshot? {
        val clean = cityName.trim()
        if (clean.length < 2) return null
        return runCatching {
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search".toHttpUrl().newBuilder()
                .addQueryParameter("name", clean)
                .addQueryParameter("count", "1")
                .addQueryParameter("language", "en")
                .addQueryParameter("format", "json")
                .build()
            val geoBody = httpClient.newCall(Request.Builder().url(geoUrl).get().build()).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                com.cutstepssync.WebhookClient.readBoundedBody(resp.body, MAX_WEATHER_RESPONSE_BYTES)
            }
            val first = JSONObject(geoBody).optJSONArray("results")?.optJSONObject(0) ?: return@runCatching null
            val lat = first.optDouble("latitude", Double.NaN)
            val lon = first.optDouble("longitude", Double.NaN)
            val resolved = first.optString("name", clean)
            if (!lat.isFinite() || !lon.isFinite()) return@runCatching null

            val wxUrl = "https://api.open-meteo.com/v1/forecast".toHttpUrl().newBuilder()
                .addQueryParameter("latitude", lat.toString())
                .addQueryParameter("longitude", lon.toString())
                .addQueryParameter("current", "weather_code,temperature_2m")
                .build()
            val wxBody = httpClient.newCall(Request.Builder().url(wxUrl).get().build()).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                com.cutstepssync.WebhookClient.readBoundedBody(resp.body, MAX_WEATHER_RESPONSE_BYTES)
            }
            parseForecastJson(wxBody, resolved)
        }.getOrNull()
    }

    internal fun parseForecastJson(rawJson: String, resolvedName: String? = null): WeatherSnapshot? {
        val current = runCatching { JSONObject(rawJson).optJSONObject("current") }.getOrNull() ?: return null
        val wmo = current.optInt("weather_code", 0)
        val temp = if (current.has("temperature_2m") && !current.isNull("temperature_2m")) {
            current.optDouble("temperature_2m", Double.NaN).takeIf { it.isFinite() }?.toFloat()
        } else {
            null
        }
        return WeatherSnapshot(
            atmosphere = WeatherAtmosphere.fromWmoCode(wmo),
            tempC = temp,
            resolvedName = resolvedName,
        )
    }
}
