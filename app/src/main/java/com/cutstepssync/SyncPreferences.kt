package com.cutstepssync

import android.content.Context
import android.content.SharedPreferences
import com.cutstepssync.ui.theme.CompanionCosmeticId
import com.cutstepssync.ui.theme.GymCompanionId
import com.cutstepssync.ui.theme.RepsPaletteId
import com.cutstepssync.ui.theme.ThemeMotionLevel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class PersistedSyncState(
    val lastSyncTimestampMs: Long?,
    val lastSyncResponse: String,
    val lastSyncSucceeded: Boolean?,
    val lastTodayDate: String?,
    val lastTodaySteps: Long?,
    val lastYesterdayDate: String?,
    val lastYesterdaySteps: Long?,
    val lastWorkoutsSyncTimestampMs: Long?,
    val lastWorkoutsSyncResponse: String,
    val lastWorkoutsSyncSucceeded: Boolean?,
    val lastBodySyncTimestampMs: Long?,
    val lastBodySyncResponse: String,
    val lastBodySyncSucceeded: Boolean?,
    val healthConnectWriteBackEnabled: Boolean = false,
    val sleepFallAsleepOffsetMinutes: Int = 10,
    val sleepTargetHours: Double = 7.5,
    val barbellWeightKg: Double = 20.0,
    val availablePlatesKg: List<Double> = DEFAULT_AVAILABLE_PLATES_KG,
    val themePaletteId: String = DEFAULT_THEME_PALETTE_ID,
    val themeMotionLevel: String = DEFAULT_THEME_MOTION_LEVEL,
    val gymCompanionId: String = DEFAULT_GYM_COMPANION_ID,
    val companionCosmeticId: String = DEFAULT_COMPANION_COSMETIC_ID,
    val gyroParallaxEnabled: Boolean = false,
    val guidedSessionsEnabled: Boolean = DEFAULT_GUIDED_SESSIONS_ENABLED,
    val liveWorkoutNotificationEnabled: Boolean = false,
    val sheetWeightPullEnabled: Boolean = false,
    val lastBodyPullTimestampMs: Long? = null,
    val lastBodyPullSummary: String = "",
    val circadianSkyEnabled: Boolean = false,
    val liveWeatherCity: String = "",
    val cachedWeatherCode: Int = 0,
    val cachedWeatherTempC: Float? = null,
    val cachedWeatherUpdatedMs: Long = 0L,
    val webhookUrl: String = WebhookClient.DEFAULT_ENDPOINT_URL,
    val webhookToken: String = WebhookClient.DEFAULT_TOKEN,
) {
    companion object {
        val DEFAULT_AVAILABLE_PLATES_KG: List<Double> = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)
        const val DEFAULT_THEME_PALETTE_ID: String = "carbon"
        const val DEFAULT_THEME_MOTION_LEVEL: String = "subtle"
        const val DEFAULT_GYM_COMPANION_ID: String = "none"
        const val DEFAULT_COMPANION_COSMETIC_ID: String = "none"
        const val DEFAULT_GYRO_PARALLAX_ENABLED: Boolean = false
        const val DEFAULT_LIVE_WORKOUT_NOTIFICATION_ENABLED: Boolean = false
        const val DEFAULT_SHEET_WEIGHT_PULL_ENABLED: Boolean = false
        const val DEFAULT_CIRCADIAN_SKY_ENABLED: Boolean = false
        const val DEFAULT_GUIDED_SESSIONS_ENABLED: Boolean = false
    }
}

class SyncPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Observe live preference & sync-status updates whenever foreground or background workers write. */
    fun observe(): Flow<PersistedSyncState> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            trySend(load())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(load())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /** Load persisted sync statuses, cached step counts, and write-back preferences. */
    fun load(): PersistedSyncState = PersistedSyncState(
        lastSyncTimestampMs = prefs.optionalLong(KEY_LAST_SYNC_TS),
        lastSyncResponse = prefs.getString(KEY_LAST_SYNC_RESPONSE, "") ?: "",
        lastSyncSucceeded = prefs.optionalBoolean(KEY_LAST_SYNC_OK),
        lastTodayDate = prefs.getString(KEY_TODAY_DATE, null),
        lastTodaySteps = prefs.optionalLong(KEY_TODAY_STEPS),
        lastYesterdayDate = prefs.getString(KEY_YESTERDAY_DATE, null),
        lastYesterdaySteps = prefs.optionalLong(KEY_YESTERDAY_STEPS),
        lastWorkoutsSyncTimestampMs = prefs.optionalLong(KEY_WORKOUTS_SYNC_TS),
        lastWorkoutsSyncResponse = prefs.getString(KEY_WORKOUTS_SYNC_RESPONSE, "") ?: "",
        lastWorkoutsSyncSucceeded = prefs.optionalBoolean(KEY_WORKOUTS_SYNC_OK),
        lastBodySyncTimestampMs = prefs.optionalLong(KEY_BODY_SYNC_TS),
        lastBodySyncResponse = prefs.getString(KEY_BODY_SYNC_RESPONSE, "") ?: "",
        lastBodySyncSucceeded = prefs.optionalBoolean(KEY_BODY_SYNC_OK),
        healthConnectWriteBackEnabled = prefs.getBoolean(KEY_HC_WRITE_BACK, false),
        sleepFallAsleepOffsetMinutes = prefs.getInt(KEY_SLEEP_OFFSET_MIN, 10).coerceIn(0, 60),
        sleepTargetHours = prefs.getFloat(KEY_SLEEP_TARGET_HOURS, 7.5f).toDouble(),
        barbellWeightKg = prefs.getFloat(KEY_BARBELL_WEIGHT_KG, 20.0f).toDouble(),
        availablePlatesKg = parseAvailablePlates(prefs.getString(KEY_AVAILABLE_PLATES_KG, null)),
        themePaletteId = RepsPaletteId.fromId(prefs.getString(KEY_THEME_PALETTE, PersistedSyncState.DEFAULT_THEME_PALETTE_ID)).id,
        themeMotionLevel = ThemeMotionLevel.fromId(prefs.getString(KEY_THEME_MOTION, PersistedSyncState.DEFAULT_THEME_MOTION_LEVEL)).id,
        gymCompanionId = GymCompanionId.fromId(prefs.getString(KEY_GYM_COMPANION, PersistedSyncState.DEFAULT_GYM_COMPANION_ID)).id,
        companionCosmeticId = CompanionCosmeticId.fromId(prefs.getString(KEY_COMPANION_COSMETIC, PersistedSyncState.DEFAULT_COMPANION_COSMETIC_ID)).id,
        gyroParallaxEnabled = prefs.getBoolean(KEY_GYRO_PARALLAX, false),
        guidedSessionsEnabled = prefs.getBoolean(KEY_GUIDED_SESSIONS, PersistedSyncState.DEFAULT_GUIDED_SESSIONS_ENABLED),
        liveWorkoutNotificationEnabled = prefs.getBoolean(KEY_LIVE_WORKOUT_NOTIFICATION, false),
        sheetWeightPullEnabled = prefs.getBoolean(KEY_SHEET_WEIGHT_PULL, false),
        lastBodyPullTimestampMs = prefs.optionalLong(KEY_BODY_PULL_TS),
        lastBodyPullSummary = prefs.getString(KEY_BODY_PULL_SUMMARY, "").orEmpty(),
        circadianSkyEnabled = prefs.getBoolean(KEY_CIRCADIAN_SKY, false),
        liveWeatherCity = prefs.getString(KEY_WEATHER_CITY, "").orEmpty(),
        cachedWeatherCode = prefs.getInt(KEY_WEATHER_CODE, 0),
        cachedWeatherTempC = if (prefs.contains(KEY_WEATHER_TEMP_C)) prefs.getFloat(KEY_WEATHER_TEMP_C, 0f) else null,
        cachedWeatherUpdatedMs = prefs.getLong(KEY_WEATHER_UPDATED_MS, 0L),
        webhookUrl = if (prefs.contains(KEY_WEBHOOK_URL)) {
            prefs.getString(KEY_WEBHOOK_URL, "").orEmpty().trim()
        } else {
            WebhookClient.DEFAULT_ENDPOINT_URL
        },
        webhookToken = if (prefs.contains(KEY_WEBHOOK_TOKEN)) {
            prefs.getString(KEY_WEBHOOK_TOKEN, "").orEmpty().trim()
        } else {
            WebhookClient.DEFAULT_TOKEN
        },
    )

    /** Persist the latest step sync timestamp, HTTP response text, and optional step counts. */
    fun saveSyncResult(
        timestampMs: Long,
        responseText: String,
        succeeded: Boolean,
        snapshot: DailyStepsSnapshot? = null,
    ) {
        prefs.edit().apply {
            putLong(KEY_LAST_SYNC_TS, timestampMs)
            putString(KEY_LAST_SYNC_RESPONSE, responseText)
            putBoolean(KEY_LAST_SYNC_OK, succeeded)
            if (snapshot != null) {
                putString(KEY_TODAY_DATE, snapshot.todayDate.toString())
                putLong(KEY_TODAY_STEPS, snapshot.todaySteps)
                putString(KEY_YESTERDAY_DATE, snapshot.yesterdayDate.toString())
                putLong(KEY_YESTERDAY_STEPS, snapshot.yesterdaySteps)
            }
            apply()
        }
    }

    /** Cache freshly read step counts without modifying last sync metadata. */
    fun saveStepCounts(snapshot: DailyStepsSnapshot) {
        prefs.edit()
            .putString(KEY_TODAY_DATE, snapshot.todayDate.toString())
            .putLong(KEY_TODAY_STEPS, snapshot.todaySteps)
            .putString(KEY_YESTERDAY_DATE, snapshot.yesterdayDate.toString())
            .putLong(KEY_YESTERDAY_STEPS, snapshot.yesterdaySteps)
            .apply()
    }

    /** Persist the latest workouts CSV webhook sync result. */
    fun saveWorkoutsSyncResult(timestampMs: Long, responseText: String, succeeded: Boolean) {
        prefs.edit()
            .putLong(KEY_WORKOUTS_SYNC_TS, timestampMs)
            .putString(KEY_WORKOUTS_SYNC_RESPONSE, responseText)
            .putBoolean(KEY_WORKOUTS_SYNC_OK, succeeded)
            .apply()
    }

    /** Persist the latest body metrics webhook sync result. */
    fun saveBodySyncResult(timestampMs: Long, responseText: String, succeeded: Boolean) {
        prefs.edit()
            .putLong(KEY_BODY_SYNC_TS, timestampMs)
            .putString(KEY_BODY_SYNC_RESPONSE, responseText)
            .putBoolean(KEY_BODY_SYNC_OK, succeeded)
            .apply()
    }

    /** Toggle optional Health Connect write-back for workouts and weight. */
    fun setHealthConnectWriteBackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HC_WRITE_BACK, enabled).apply()
    }

    /** Persist configurable fall-asleep offset in minutes (0, 10, 15, or 20). */
    fun setSleepFallAsleepOffsetMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_SLEEP_OFFSET_MIN, minutes.coerceIn(0, 60)).apply()
    }

    /** Persist nightly sleep duration target in hours (default 7.5h). */
    fun setSleepTargetHours(hours: Double) {
        if (!hours.isFinite()) return
        prefs.edit().putFloat(KEY_SLEEP_TARGET_HOURS, hours.coerceIn(4.0, 12.0).toFloat()).apply()
    }

    /** Persist barbell weight in kg for plate calculator (default 20.0 kg; 0 for plate-loaded machines). */
    fun setBarbellWeightKg(kg: Double) {
        if (!kg.isFinite()) return
        prefs.edit().putFloat(KEY_BARBELL_WEIGHT_KG, kg.coerceIn(0.0, 60.0).toFloat()).apply()
    }

    /** Persist enabled kg plate denominations for the barbell plate calculator. */
    fun setAvailablePlatesKg(plates: List<Double>) {
        val sanitized = plates
            .filter { it.isFinite() && it in 0.25..50.0 }
            .distinct()
            .sortedDescending()
        if (sanitized.isEmpty()) return
        prefs.edit().putString(KEY_AVAILABLE_PLATES_KG, sanitized.joinToString(",")).apply()
    }

    /** Persist active color palette ID if it matches a current or migrated legacy [RepsPaletteId]. */
    fun setThemePaletteId(paletteId: String) {
        val resolved = RepsPaletteId.parseKnownOrLegacy(paletteId) ?: return
        prefs.edit().putString(KEY_THEME_PALETTE, resolved.id).apply()
    }

    /** Persist ambient theme motion intensity (`off`, `subtle`, `vivid`). */
    fun setThemeMotionLevel(level: String) {
        val normalized = level.trim().lowercase()
        if (ThemeMotionLevel.entries.none { it.id == normalized }) return
        prefs.edit().putString(KEY_THEME_MOTION, normalized).apply()
    }

    /** Persist active optional gym companion (`none`, `iron_cat`, `ember_drake`, `mini_mech`, `zen_koi`, `capy_bro`). */
    fun setGymCompanionId(companionId: String) {
        val resolved = GymCompanionId.parseKnownOrLegacy(companionId) ?: return
        prefs.edit().putString(KEY_GYM_COMPANION, resolved.id).apply()
    }

    /** Atomically persist palette, motion, companion (and optionally guided sessions) in one prefs transaction. */
    fun setAppearance(
        paletteId: String,
        motionLevel: String,
        companionId: String,
        guidedSessionsEnabled: Boolean? = null,
        companionCosmeticId: String? = null,
        gyroParallaxEnabled: Boolean? = null,
        liveWorkoutNotificationEnabled: Boolean? = null,
        circadianSkyEnabled: Boolean? = null,
        liveWeatherCity: String? = null,
    ) {
        val cleanPalette = RepsPaletteId.fromId(paletteId).id
        val cleanMotion = ThemeMotionLevel.fromId(motionLevel).id
        val cleanCompanion = GymCompanionId.fromId(companionId).id
        prefs.edit().apply {
            putString(KEY_THEME_PALETTE, cleanPalette)
            putString(KEY_THEME_MOTION, cleanMotion)
            putString(KEY_GYM_COMPANION, cleanCompanion)
            if (guidedSessionsEnabled != null) {
                putBoolean(KEY_GUIDED_SESSIONS, guidedSessionsEnabled)
            }
            if (companionCosmeticId != null) {
                putString(KEY_COMPANION_COSMETIC, CompanionCosmeticId.fromId(companionCosmeticId).id)
            }
            if (gyroParallaxEnabled != null) {
                putBoolean(KEY_GYRO_PARALLAX, gyroParallaxEnabled)
            }
            if (liveWorkoutNotificationEnabled != null) {
                putBoolean(KEY_LIVE_WORKOUT_NOTIFICATION, liveWorkoutNotificationEnabled)
            }
            if (circadianSkyEnabled != null) {
                putBoolean(KEY_CIRCADIAN_SKY, circadianSkyEnabled)
            }
            if (liveWeatherCity != null) {
                val cleanCity = liveWeatherCity.trim()
                putString(KEY_WEATHER_CITY, cleanCity)
                if (cleanCity.isEmpty()) {
                    putInt(KEY_WEATHER_CODE, 0)
                    remove(KEY_WEATHER_TEMP_C)
                    putLong(KEY_WEATHER_UPDATED_MS, 0L)
                }
            }
            apply()
        }
    }

    /** Persist opt-in preference for auto-entering Guided Session Mode vs classic FitNotes day overview. */
    fun setGuidedSessionsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GUIDED_SESSIONS, enabled).apply()
    }

    /** Persist opt-in 3D gyroscope tilt parallax for living world backdrops. */
    fun setGyroParallaxEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GYRO_PARALLAX, enabled).apply()
    }

    /** Persist active earned companion milestone cosmetic (`none`, `chalk_cloud`, `lifting_belt`, `gold_headband`, `iron_crown`). */
    fun setCompanionCosmeticId(cosmeticId: String) {
        val normalized = cosmeticId.trim().lowercase()
        if (CompanionCosmeticId.entries.none { it.id == normalized }) return
        prefs.edit().putString(KEY_COMPANION_COSMETIC, normalized).apply()
    }

    /** Persist opt-in lockscreen ongoing workout live card toggle. */
    fun setLiveWorkoutNotificationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LIVE_WORKOUT_NOTIFICATION, enabled).apply()
    }

    /** Persist opt-in bidirectional Sheet weight/macro pull (Sheet owns weight; Reps owns workouts & sleep). */
    fun setSheetWeightPullEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHEET_WEIGHT_PULL, enabled).apply()
    }

    /** Persist status summary from the latest Sheet body-metric pull. */
    fun saveBodyPullResult(timestampMs: Long, summary: String) {
        prefs.edit()
            .putLong(KEY_BODY_PULL_TS, timestampMs)
            .putString(KEY_BODY_PULL_SUMMARY, summary)
            .apply()
    }

    /** Persist opt-in real-time circadian solar lighting across living worlds. */
    fun setCircadianSkyEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CIRCADIAN_SKY, enabled).apply()
    }

    /** Persist optional city name for zero-permission Open-Meteo atmospheric weather coupling. */
    fun setLiveWeatherCity(city: String) {
        val clean = city.trim()
        val previous = prefs.getString(KEY_WEATHER_CITY, "").orEmpty().trim()
        prefs.edit().apply {
            putString(KEY_WEATHER_CITY, clean)
            if (clean.isEmpty() || !clean.equals(previous, ignoreCase = true)) {
                // Never display stale previous-city weather if the new city lookup fails or is offline
                putInt(KEY_WEATHER_CODE, 0)
                remove(KEY_WEATHER_TEMP_C)
                putLong(KEY_WEATHER_UPDATED_MS, 0L)
            }
            apply()
        }
    }

    /** Cache fetched atmospheric weather code & temperature (3-hour TTL, zero location permission). */
    fun saveWeatherCache(weatherCode: Int, tempC: Float?, updatedMs: Long) {
        prefs.edit().apply {
            putInt(KEY_WEATHER_CODE, weatherCode)
            if (tempC != null && tempC.isFinite()) putFloat(KEY_WEATHER_TEMP_C, tempC) else remove(KEY_WEATHER_TEMP_C)
            putLong(KEY_WEATHER_UPDATED_MS, updatedMs)
            apply()
        }
    }

    /**
     * Persist custom Apps Script webhook URL and token:
     * - `null` removes the override so `load()` restores the build's default endpoint/token.
     * - `""` (empty string) explicitly disables webhook sync ("Local Only").
     */
    fun setWebhookConfig(url: String?, token: String?) {
        prefs.edit().apply {
            if (url == null) remove(KEY_WEBHOOK_URL) else putString(KEY_WEBHOOK_URL, url.trim())
            if (token == null) remove(KEY_WEBHOOK_TOKEN) else putString(KEY_WEBHOOK_TOKEN, token.trim())
            apply()
        }
    }

    /** Persist only the Apps Script webhook URL without altering the token. */
    fun setWebhookUrl(url: String?) {
        prefs.edit()
            .putString(KEY_WEBHOOK_URL, url?.trim().orEmpty())
            .apply()
    }

    /** Persist only the Apps Script webhook token without altering the URL. */
    fun setWebhookToken(token: String?) {
        val cleanToken = token?.trim().orEmpty()
        prefs.edit().apply {
            if (cleanToken.isEmpty()) remove(KEY_WEBHOOK_TOKEN) else putString(KEY_WEBHOOK_TOKEN, cleanToken)
            apply()
        }
    }

    private fun SharedPreferences.optionalLong(key: String): Long? =
        if (contains(key)) getLong(key, 0L) else null

    private fun SharedPreferences.optionalBoolean(key: String): Boolean? =
        if (contains(key)) getBoolean(key, false) else null

    companion object {
        private const val PREFS_NAME = "cut_steps_sync_prefs"
        private const val KEY_LAST_SYNC_TS = "last_sync_timestamp_ms"
        private const val KEY_LAST_SYNC_RESPONSE = "last_sync_response"
        private const val KEY_LAST_SYNC_OK = "last_sync_succeeded"
        private const val KEY_TODAY_DATE = "last_today_date"
        private const val KEY_TODAY_STEPS = "last_today_steps"
        private const val KEY_YESTERDAY_DATE = "last_yesterday_date"
        private const val KEY_YESTERDAY_STEPS = "last_yesterday_steps"
        private const val KEY_WORKOUTS_SYNC_TS = "last_workouts_sync_timestamp_ms"
        private const val KEY_WORKOUTS_SYNC_RESPONSE = "last_workouts_sync_response"
        private const val KEY_WORKOUTS_SYNC_OK = "last_workouts_sync_succeeded"
        private const val KEY_BODY_SYNC_TS = "last_body_sync_timestamp_ms"
        private const val KEY_BODY_SYNC_RESPONSE = "last_body_sync_response"
        private const val KEY_BODY_SYNC_OK = "last_body_sync_succeeded"
        private const val KEY_HC_WRITE_BACK = "hc_write_back_enabled"
        private const val KEY_SLEEP_OFFSET_MIN = "sleep_fall_asleep_offset_min"
        private const val KEY_SLEEP_TARGET_HOURS = "sleep_target_hours"
        private const val KEY_BARBELL_WEIGHT_KG = "barbell_weight_kg"
        private const val KEY_AVAILABLE_PLATES_KG = "available_plates_kg"
        private const val KEY_THEME_PALETTE = "theme_palette"
        private const val KEY_THEME_MOTION = "theme_motion"
        private const val KEY_GYM_COMPANION = "gym_companion"
        private const val KEY_COMPANION_COSMETIC = "companion_cosmetic"
        private const val KEY_GYRO_PARALLAX = "gyro_parallax_enabled"
        private const val KEY_GUIDED_SESSIONS = "guided_sessions_enabled"
        private const val KEY_LIVE_WORKOUT_NOTIFICATION = "live_workout_notification_enabled"
        private const val KEY_SHEET_WEIGHT_PULL = "sheet_weight_pull_enabled"
        private const val KEY_BODY_PULL_TS = "last_body_pull_ts"
        private const val KEY_BODY_PULL_SUMMARY = "last_body_pull_summary"
        private const val KEY_CIRCADIAN_SKY = "circadian_sky_enabled"
        private const val KEY_WEATHER_CITY = "live_weather_city"
        private const val KEY_WEATHER_CODE = "cached_weather_code"
        private const val KEY_WEATHER_TEMP_C = "cached_weather_temp_c"
        private const val KEY_WEATHER_UPDATED_MS = "cached_weather_updated_ms"
        private const val KEY_WEBHOOK_URL = "webhook_url"
        private const val KEY_WEBHOOK_TOKEN = "webhook_token"

        fun parseAvailablePlates(raw: String?): List<Double> {
            if (raw.isNullOrBlank()) return PersistedSyncState.DEFAULT_AVAILABLE_PLATES_KG
            val parsed = raw.split(',', ';', ' ')
                .mapNotNull { it.trim().toDoubleOrNull() }
                .filter { it.isFinite() && it in 0.25..50.0 }
                .distinct()
                .sortedDescending()
            return parsed.ifEmpty { PersistedSyncState.DEFAULT_AVAILABLE_PLATES_KG }
        }
    }
}
