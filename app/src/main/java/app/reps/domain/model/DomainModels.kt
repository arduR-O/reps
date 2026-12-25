package app.reps.domain.model

import androidx.compose.runtime.Immutable
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import kotlin.math.roundToInt

/** Define supported workout exercise recording modalities. */
enum class ExerciseType(val label: String) {
    WEIGHT_REPS("Weight + Reps"),
    BODYWEIGHT_REPS("Bodyweight + Reps"),
    TIME("Time"),
    DISTANCE_TIME("Distance + Time");

    companion object {
        /** Parse an exercise type token case-insensitively, defaulting to [WEIGHT_REPS]. */
        fun fromToken(raw: String?): ExerciseType {
            val cleaned = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.name == cleaned || it.label.uppercase(Locale.ROOT) == cleaned }
                ?: when {
                    cleaned.contains("BODY") -> BODYWEIGHT_REPS
                    cleaned.contains("DIST") || cleaned.contains("CARDIO") -> DISTANCE_TIME
                    cleaned == "TIME" || cleaned == "TIMED" -> TIME
                    else -> WEIGHT_REPS
                }
        }
    }
}

/** Represent distance units stored and exported for cardio and timed-carry sets. */
enum class DistanceUnit(val symbol: String, val metersFactor: Double) {
    KM("km", 1000.0),
    M("m", 1.0);

    /** Convert [value] in this unit to canonical meters. */
    fun toMeters(value: Double): Double = value * metersFactor

    companion object {
        private const val METERS_PER_MILE = 1609.344
        private const val METERS_PER_FOOT = 0.3048

        /** Normalize an external distance value and unit label into [KM] or [M]. */
        fun normalizeExternal(value: Double, rawUnit: String?): Pair<Double, DistanceUnit> {
            return when (rawUnit?.trim()?.lowercase(Locale.ROOT)) {
                "km", "kilometer", "kilometers", "kilometre", "kilometres" -> value to KM
                "mi", "mile", "miles" -> ((value * METERS_PER_MILE) / 1000.0) to KM
                "ft", "foot", "feet" -> (value * METERS_PER_FOOT) to M
                "yd", "yard", "yards" -> (value * 0.9144) to M
                else -> value to M
            }
        }
    }
}

/** Classify exercises by primary muscle group for filters and volume charts. */
enum class MuscleGroup(val displayName: String) {
    CHEST("Chest"),
    BACK("Back"),
    LEGS("Legs"),
    SHOULDERS("Shoulders"),
    BICEPS("Biceps"),
    TRICEPS("Triceps"),
    CORE("Core"),
    FOREARMS("Forearms"),
    CARDIO("Cardio"),
    FULL_BODY("Full Body");

    companion object {
        /** Map a FitNotes or CSV category label to a canonical [MuscleGroup]. */
        fun fromCategoryName(raw: String?): MuscleGroup {
            val lower = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
            return when {
                lower.contains("chest") || lower.contains("pec") -> CHEST
                lower.contains("back") || lower.contains("lat") || lower.contains("trap") -> BACK
                lower.contains("leg") || lower.contains("quad") || lower.contains("ham") ||
                    lower.contains("glute") || lower.contains("calf") || lower.contains("calves") -> LEGS
                lower.contains("shoulder") || lower.contains("delt") -> SHOULDERS
                lower.contains("bicep") -> BICEPS
                lower.contains("tricep") -> TRICEPS
                lower.contains("ab") || lower.contains("core") -> CORE
                lower.contains("forearm") || lower.contains("grip") -> FOREARMS
                lower.contains("cardio") || lower.contains("run") || lower.contains("conditioning") -> CARDIO
                else -> FULL_BODY
            }
        }
    }
}

/** Identify personal record categories earned on a logged set via bitmask. */
enum class PrType(val bit: Int, val badgeLabel: String) {
    EST_1RM(1 shl 0, "1RM PR"),
    MAX_WEIGHT(1 shl 1, "Weight PR"),
    REP_AT_WEIGHT(1 shl 2, "Rep PR"),
    MAX_DISTANCE(1 shl 3, "Dist PR"),
    MAX_DURATION(1 shl 4, "Time PR"),
    BEST_PACE(1 shl 5, "Pace PR");

    companion object {
        /** Unpack an integer bitmask into ordered [PrType] values. */
        fun unpack(mask: Int): List<PrType> = entries.filter { (mask and it.bit) != 0 }

        /** Pack a collection of [PrType] values into an integer bitmask. */
        fun pack(types: Collection<PrType>): Int = types.fold(0) { acc, t -> acc or t.bit }
    }
}

/** Distinguish automatic vs manually locked nightly sleep records. */
enum class SleepSource {
    AUTO,
    MANUAL;

    companion object {
        /** Parse a sleep source token, defaulting to [AUTO]. */
        fun fromToken(raw: String?): SleepSource =
            if (raw?.trim().equals("MANUAL", ignoreCase = true)) MANUAL else AUTO
    }
}

/** Distinguish sheet-pulled, imported, and locally entered body weights. */
enum class WeightSource {
    SHEET,
    IMPORT,
    LOCAL;

    companion object {
        /** Parse a weight source token, defaulting to [LOCAL]. */
        fun fromToken(raw: String?): WeightSource =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: LOCAL
    }
}

/** Identify independent webhook sync streams tracked in Room. */
enum class SyncStream(val title: String) {
    WEIGHTS_PULL("Sheet Weights (Pull)"),
    STEPS("Health Connect Steps"),
    WORKOUTS("Workouts CSV"),
    BODY_SLEEP("Sleep & Body"),
}

/** Represent the execution state of a [SyncStream]. */
enum class SyncRunState {
    IDLE,
    SYNCING,
    SUCCESS,
    FAILED,
}

/** Hold an immutable logged set record for pure domain calculations. */
@Immutable
data class LoggedSetRecord(
    val id: Long,
    val date: LocalDate,
    val exerciseId: Long,
    val exerciseName: String,
    val muscleGroup: MuscleGroup,
    val exerciseType: ExerciseType,
    val setOrder: Int,
    val weightKg: Double?,
    val reps: Int?,
    val distanceValue: Double?,
    val distanceUnit: DistanceUnit?,
    val durationSeconds: Int?,
    val comment: String = "",
    val prMask: Int = 0,
) {
    /** Return canonical distance in meters for cardio sets, or `0.0` when absent. */
    val distanceMeters: Double
        get() = if (distanceValue != null && distanceUnit != null) {
            distanceUnit.toMeters(distanceValue)
        } else {
            0.0
        }

    /** Return set tonnage in kg (`weight * reps`) for weighted strength sets. */
    val volumeKg: Double
        get() = ((weightKg ?: 0.0).coerceAtLeast(0.0)) * ((reps ?: 0).coerceAtLeast(0))
}

/** Format exact decimals, weights, clock times, and workout durations. */
object NumberFormatters {
    private const val KG_PER_LB = 0.45359237
    private const val CM_PER_INCH = 2.54

    /** Convert pounds to kilograms. */
    fun lbsToKg(lbs: Double): Double =
        BigDecimal.valueOf(lbs * KG_PER_LB).setScale(4, RoundingMode.HALF_UP).toDouble()

    /** Convert inches to centimeters. */
    fun inchesToCm(inches: Double): Double =
        BigDecimal.valueOf(inches * CM_PER_INCH).setScale(2, RoundingMode.HALF_UP).toDouble()

    /**
     * Format [value] between [minDecimals] and [maxDecimals] places cleanly.
     *
     * Preserves quarter-kilogram and micro-plate increments such as `2.5`, `21.25`, `31.75`, `86.25`.
     */
    fun formatDecimal(value: Double, minDecimals: Int = 0, maxDecimals: Int = 2): String {
        if (!value.isFinite()) return "0"
        val normalized = if (kotlin.math.abs(value) < 1e-9) 0.0 else value
        val stripped = BigDecimal.valueOf(normalized)
            .setScale(maxDecimals, RoundingMode.HALF_UP)
            .stripTrailingZeros()
        val scale = stripped.scale().coerceAtLeast(minDecimals)
        return stripped.setScale(scale, RoundingMode.HALF_UP).toPlainString()
    }

    /** Format decimal hours as `Xh YYm` (`7.45` -> `7h 27m`) for display clarity. */
    fun formatHoursAndMinutes(hours: Double): String {
        if (!hours.isFinite() || hours <= 0.0) return "0h 00m"
        val totalMinutes = (hours * 60.0).roundToInt().coerceAtLeast(0)
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return String.format(Locale.US, "%dh %02dm", h, m)
    }

    /** Format seconds as `H:MM:SS` (`0:13:00`, `0:00:38`) for FitNotes CSV parity. */
    fun formatDurationHms(totalSeconds: Int): String {
        val clamped = totalSeconds.coerceAtLeast(0)
        val hours = clamped / 3600
        val minutes = (clamped % 3600) / 60
        val seconds = clamped % 60
        return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    }

    /** Format seconds concisely for UI display (`13:00`, `0:38`, or `1:05:09`). */
    fun formatDurationCompact(totalSeconds: Int): String {
        val clamped = totalSeconds.coerceAtLeast(0)
        val hours = clamped / 3600
        val minutes = (clamped % 3600) / 60
        val seconds = clamped % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    /**
     * Parse `H:MM:SS`, `MM:SS`, or integer seconds text into total seconds.
     *
     * Returns `null` when [raw] is blank or malformed.
     */
    fun parseDurationSeconds(raw: String?): Int? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(':')
        return when (parts.size) {
            1 -> parts[0].toIntOrNull()?.takeIf { it >= 0 }
            2 -> {
                val m = parts[0].toIntOrNull() ?: return null
                val s = parts[1].toIntOrNull() ?: return null
                if (m < 0 || s !in 0..59) null else m * 60 + s
            }
            3 -> {
                val h = parts[0].toIntOrNull() ?: return null
                val m = parts[1].toIntOrNull() ?: return null
                val s = parts[2].toIntOrNull() ?: return null
                if (h < 0 || m !in 0..59 || s !in 0..59) null else h * 3600 + m * 60 + s
            }
            else -> null
        }
    }

    /**
     * Parse `HH:mm:ss`, `H:mm`, or 3-to-4-digit `HHmm` into [LocalTime].
     *
     * Supporting colon-free `2330` and `715` inputs ensures clock entry works
     * even on numeric keypads that omit a `:` key.
     */
    fun parseLocalTimeFlexible(raw: String?): LocalTime? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (!trimmed.contains(':') && trimmed.length in 3..4 && trimmed.all { it.isDigit() }) {
            val splitAt = trimmed.length - 2
            val hour = trimmed.substring(0, splitAt).toIntOrNull() ?: return null
            val minute = trimmed.substring(splitAt).toIntOrNull() ?: return null
            if (hour !in 0..23 || minute !in 0..59) return null
            return LocalTime.of(hour, minute, 0)
        }
        val parts = trimmed.split(':')
        if (parts.size !in 2..3) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        val second = if (parts.size == 3) (parts[2].takeWhile { it.isDigit() }.toIntOrNull() ?: 0) else 0
        if (hour !in 0..23 || minute !in 0..59 || second !in 0..59) return null
        return LocalTime.of(hour, minute, second)
    }

    /** Normalize `HH:mm:ss`, `H:mm`, or `HHmm` to canonical `HH:mm`. */
    fun normalizeHm(raw: String?): String? {
        val parsed = parseLocalTimeFlexible(raw) ?: return null
        return String.format(Locale.US, "%02d:%02d", parsed.hour, parsed.minute)
    }

    /** Normalize a clock string to 8-character `HH:mm:ss` for BodyTracker CSV. */
    fun normalizeHms(raw: String?, defaultHms: String = "08:00:00"): String {
        val parsed = parseLocalTimeFlexible(raw) ?: return defaultHms
        return String.format(Locale.US, "%02d:%02d:%02d", parsed.hour, parsed.minute, parsed.second)
    }

    /** Format an integer count with singular or plural noun (`1 set`, `2 sets`). */
    fun pluralize(count: Int, singular: String, plural: String = "${singular}s"): String =
        if (count == 1) "1 $singular" else "$count $plural"
}
