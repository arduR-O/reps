package app.reps.data

import androidx.compose.runtime.Immutable
import app.reps.BuildConfig
import app.reps.domain.math.PlateCalculator

/** Define theme preferences stored in Room `app_settings`. */
enum class AppThemeMode(val label: String) {
    DARK("Dark (OLED)"),
    LIGHT("Light"),
    SYSTEM("System");

    companion object {
        /** Parse a saved theme mode token, defaulting to [DARK]. */
        fun fromToken(raw: String?): AppThemeMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: DARK
    }
}

/** Hold canonical setting keys persisted inside `app_settings`. */
object SettingsKeys {
    const val BARBELL_WEIGHT_KG = "barbell_weight_kg"
    const val AVAILABLE_PLATES_KG = "available_plates_kg"
    const val SLEEP_TARGET_HOURS = "sleep_target_hours"
    const val SLEEP_FALL_ASLEEP_OFFSET_MIN = "sleep_fall_asleep_offset_min"
    const val SLEEP_INITIAL_BACKFILL_DONE = "sleep_initial_backfill_done"
    const val HC_WRITE_EXERCISE_ENABLED = "hc_write_exercise_enabled"
    const val HC_WRITE_WEIGHT_ENABLED = "hc_write_weight_enabled"
    const val WEBHOOK_URL = "webhook_url"
    const val WEBHOOK_TOKEN = "webhook_token"
    const val REMOTE_WORKOUTS_ROW_COUNT = "remote_workouts_row_count"
    const val THEME_MODE = "theme_mode"

    /** List portable non-secret keys exported in App Config CSV. */
    val EXPORTABLE_KEYS = setOf(
        BARBELL_WEIGHT_KG,
        AVAILABLE_PLATES_KG,
        SLEEP_TARGET_HOURS,
        SLEEP_FALL_ASLEEP_OFFSET_MIN,
        HC_WRITE_EXERCISE_ENABLED,
        HC_WRITE_WEIGHT_ENABLED,
        THEME_MODE,
    )
}

/** Hold a typed snapshot of user settings merged with `BuildConfig` defaults. */
@Immutable
data class AppConfigSnapshot(
    val barbellWeightKg: Double = 20.0,
    val availablePlatesKg: List<Double> = PlateCalculator.DEFAULT_PLATES_KG,
    val sleepTargetHours: Double = 7.5,
    val fallAsleepOffsetMinutes: Int = 10,
    val sleepBackfillCompleted: Boolean = false,
    val healthConnectWriteExercise: Boolean = false,
    val healthConnectWriteWeight: Boolean = false,
    val webhookUrl: String = BuildConfig.DEFAULT_WEBHOOK_URL,
    val webhookToken: String = BuildConfig.DEFAULT_WEBHOOK_TOKEN,
    val hasBuildDefaultWebhook: Boolean = BuildConfig.DEFAULT_WEBHOOK_URL.isNotBlank(),
    val remoteWorkoutsRowCount: Int = -1,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
) {
    companion object {
        /** Parse raw key-value rows from `app_settings` into an [AppConfigSnapshot]. */
        fun fromMap(map: Map<String, String>): AppConfigSnapshot {
            val barKg = map[SettingsKeys.BARBELL_WEIGHT_KG]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 20.0
            val plates = map[SettingsKeys.AVAILABLE_PLATES_KG]
                ?.split(',')
                ?.mapNotNull { it.trim().toDoubleOrNull()?.takeIf { p -> p > 0.0 } }
                ?.distinct()
                ?.sortedDescending()
                ?.takeIf { it.isNotEmpty() }
                ?: PlateCalculator.DEFAULT_PLATES_KG
            val sleepTarget = map[SettingsKeys.SLEEP_TARGET_HOURS]?.toDoubleOrNull()?.coerceIn(3.0, 14.0) ?: 7.5
            val offsetMin = map[SettingsKeys.SLEEP_FALL_ASLEEP_OFFSET_MIN]?.toIntOrNull()?.coerceIn(0, 60) ?: 10
            val backfillDone = map[SettingsKeys.SLEEP_INITIAL_BACKFILL_DONE] == "true"
            val writeEx = map[SettingsKeys.HC_WRITE_EXERCISE_ENABLED] == "true"
            val writeWt = map[SettingsKeys.HC_WRITE_WEIGHT_ENABLED] == "true"
            val url = map[SettingsKeys.WEBHOOK_URL]?.trim() ?: BuildConfig.DEFAULT_WEBHOOK_URL
            val token = map[SettingsKeys.WEBHOOK_TOKEN]?.trim() ?: BuildConfig.DEFAULT_WEBHOOK_TOKEN
            val remoteRows = map[SettingsKeys.REMOTE_WORKOUTS_ROW_COUNT]?.toIntOrNull() ?: -1
            val theme = AppThemeMode.fromToken(map[SettingsKeys.THEME_MODE])

            return AppConfigSnapshot(
                barbellWeightKg = barKg,
                availablePlatesKg = plates,
                sleepTargetHours = sleepTarget,
                fallAsleepOffsetMinutes = offsetMin,
                sleepBackfillCompleted = backfillDone,
                healthConnectWriteExercise = writeEx,
                healthConnectWriteWeight = writeWt,
                webhookUrl = url,
                webhookToken = token,
                hasBuildDefaultWebhook = BuildConfig.DEFAULT_WEBHOOK_URL.isNotBlank(),
                remoteWorkoutsRowCount = remoteRows,
                themeMode = theme,
            )
        }
    }
}
