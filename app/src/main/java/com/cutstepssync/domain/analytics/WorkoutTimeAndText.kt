package com.cutstepssync.domain.analytics

import com.cutstepssync.data.csv.FitNotesCsv
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.WorkoutSetEntity
import com.cutstepssync.data.db.WorkoutSetWithExercise
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Same-day clock timestamp helpers (preventing legacy imports from showing bogus clock times)
 * and clean plain-text workout formatting for clipboard sharing.
 */
object WorkoutTimeAndText {
    private val clockHmFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val clockHmsFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)
    private val headerDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)

    /**
     * Format [timestampMs] as `"HH:mm"` only when it is a real timestamp (`> 0`) recorded on [date].
     * Legacy imports stamped with an unrelated import day (or `0L`) return `null`.
     */
    fun formatSameDayClockTime(
        date: String,
        timestampMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String? {
        if (timestampMs <= 0L) return null
        val zoned = Instant.ofEpochMilli(timestampMs).atZone(zoneId)
        if (zoned.toLocalDate().toString() != date) return null
        return zoned.toLocalTime().format(clockHmFormatter)
    }

    /** Format [timestampMs] as `"HH:mm:ss"` for CSV export only when it belongs to [date]. */
    fun formatSameDayClockTimeHms(
        date: String,
        timestampMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String? {
        if (timestampMs <= 0L) return null
        val zoned = Instant.ofEpochMilli(timestampMs).atZone(zoneId)
        if (zoned.toLocalDate().toString() != date) return null
        return zoned.toLocalTime().format(clockHmsFormatter)
    }

    /** Return minutes from midnight (`0..1439`) if [timestampMs] is a valid same-day timestamp on [date]. */
    fun sameDayMinutesOfDay(
        date: String,
        timestampMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Int? {
        if (timestampMs <= 0L) return null
        val zoned = Instant.ofEpochMilli(timestampMs).atZone(zoneId)
        if (zoned.toLocalDate().toString() != date) return null
        val t = zoned.toLocalTime()
        return t.hour * 60 + t.minute
    }

    /** Format the earliest–latest same-day timestamps on [date] (e.g. `"19:08–19:22"` or `"19:08"`). */
    fun formatSameDayTimeWindow(
        date: String,
        timestamps: List<Long>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String? {
        val valid = timestamps.filter { ts ->
            ts > 0L && Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate().toString() == date
        }
        if (valid.isEmpty()) return null
        val start = Instant.ofEpochMilli(valid.min()).atZone(zoneId).toLocalTime().format(clockHmFormatter)
        val end = Instant.ofEpochMilli(valid.max()).atZone(zoneId).toLocalTime().format(clockHmFormatter)
        return if (start == end) start else "$start–$end"
    }

    /** Combine an ISO date (`YYYY-MM-DD`) and minutes-of-day (`0..1439`) into local epoch millis. */
    fun combineDateAndMinutesToEpochMs(
        date: String,
        minutesOfDay: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val parsed = runCatching { LocalDate.parse(date) }.getOrDefault(LocalDate.now(zoneId))
        val clamped = minutesOfDay.coerceIn(0, 1439)
        val localTime = LocalTime.of(clamped / 60, clamped % 60)
        return parsed.atTime(localTime).atZone(zoneId).toInstant().toEpochMilli()
    }

    /** Combine an ISO date (`YYYY-MM-DD`) with the current clock time on [zoneId] (for logging sets on past dates). */
    fun combineDateWithCurrentTimeEpochMs(
        date: String,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val nowZoned = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        if (nowZoned.toLocalDate().toString() == date) return nowMillis
        val parsed = runCatching { LocalDate.parse(date) }.getOrNull() ?: return nowMillis
        return parsed.atTime(nowZoned.toLocalTime()).atZone(zoneId).toInstant().toEpochMilli()
    }

    /** Parse `"HH:mm"` or `"HH:mm:ss"` (or `"H:mm"`) into minutes of day (`0..1439`), or `null` if invalid. */
    fun parseClockMinutes(rawClock: String): Int? {
        val trimmed = rawClock.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(":")
        if (parts.size !in 2..3) return null
        val hour = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val minute = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        if (parts.size == 3 && parts[2].toIntOrNull()?.takeIf { it in 0..59 } == null) return null
        return hour * 60 + minute
    }

    /** Parse `"HH:mm"` or `"HH:mm:ss"` on [date] into epoch millis at [zoneId], or `null` if invalid. */
    fun parseClockTimeToEpochMs(
        date: String,
        rawClock: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long? {
        val trimmed = rawClock.trim()
        if (trimmed.isEmpty()) return null
        val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
        val parts = trimmed.split(":")
        if (parts.size !in 2..3) return null
        val hour = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val minute = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        val second = if (parts.size == 3) {
            parts[2].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        } else {
            0
        }
        return parsedDate.atTime(LocalTime.of(hour, minute, second)).atZone(zoneId).toInstant().toEpochMilli()
    }

    /** Format minutes of day (`0..1439`) as `"HH:mm"`. */
    fun formatMinutesClock(minutesOfDay: Int): String {
        val clamped = minutesOfDay.coerceIn(0, 1439)
        return String.format(Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
    }

    /**
     * Format an entire day's logged workout into clean, compact plain text suitable for pasting
     * into chat, messages, or an LLM prompt when sync is unavailable.
     */
    fun formatDayWorkoutAsText(
        date: LocalDate,
        daySets: List<WorkoutSetWithExercise>,
        exerciseOrderIds: List<Long> = emptyList(),
        templateName: String? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val dateKey = date.toString()
        val dateTitle = date.format(headerDateFormatter)
        val timeWindow = formatSameDayTimeWindow(dateKey, daySets.map { it.set.timestamp }, zoneId)
        val header = buildString {
            append(dateTitle)
            if (!templateName.isNullOrBlank()) {
                append(" — ")
                append(templateName.trim())
            }
            if (timeWindow != null) {
                append(" (")
                append(timeWindow)
                append(')')
            }
        }
        if (daySets.isEmpty()) {
            return "$header\nNo sets logged."
        }

        val grouped = daySets.groupBy { it.exercise.id }
        val orderedExerciseIds = buildList {
            exerciseOrderIds.forEach { id -> if (id in grouped && id !in this) add(id) }
            daySets.forEach { item -> if (item.exercise.id !in this) add(item.exercise.id) }
        }
        val totalTonnage = daySets.sumOf { (it.set.weightKg ?: 0.0) * (it.set.reps ?: 0) }
        val exWord = if (orderedExerciseIds.size == 1) "exercise" else "exercises"
        val setWord = if (daySets.size == 1) "set" else "sets"
        val summaryLine = buildString {
            append("${orderedExerciseIds.size} $exWord · ${daySets.size} $setWord")
            if (totalTonnage > 0.0) {
                append(" · ")
                append(formatVolumeText(totalTonnage))
            }
        }

        return buildString {
            appendLine(header)
            appendLine(summaryLine)
            orderedExerciseIds.forEach { exId ->
                val items = grouped[exId].orEmpty()
                if (items.isEmpty()) return@forEach
                val exercise = items.first().exercise
                val sortedSets = items.map { it.set }.sortedWith(
                    compareBy<WorkoutSetEntity>({ it.setOrder }, { it.timestamp }, { it.id }),
                )
                appendLine()
                appendLine("${exercise.name} (${exercise.category})")
                sortedSets.forEachIndexed { idx, set ->
                    append("  ${idx + 1}. ")
                    append(formatSetMetric(set, exercise.type))
                    if (set.isE1rmPr || set.isWeightPr || set.isRepPr) {
                        append(" [PR]")
                    }
                    val clock = formatSameDayClockTime(dateKey, set.timestamp, zoneId)
                    if (clock != null) {
                        append(" (")
                        append(clock)
                        append(')')
                    }
                    val cleanNote = set.comment?.trim()?.replace(Regex("\\s*\\r?\\n\\s*"), " ")
                    if (!cleanNote.isNullOrEmpty()) {
                        append(" — ")
                        append(cleanNote)
                    }
                    appendLine()
                }
            }
        }.trimEnd()
    }

    private fun formatSetMetric(set: WorkoutSetEntity, type: ExerciseType): String = when (type) {
        ExerciseType.DISTANCE_TIME, ExerciseType.TIME -> {
            val d = set.distance?.takeIf { it > 0.0 }?.let {
                "${formatCompactDecimal(it, 3)} ${set.distanceUnit.orEmpty()}".trim()
            }
            val t = set.durationSec?.let(FitNotesCsv::formatDurationCompact)
            listOfNotNull(d, t).joinToString(" · ").ifEmpty { "Logged" }
        }
        ExerciseType.BODYWEIGHT_REPS -> {
            val w = set.weightKg ?: 0.0
            if (w > 0.0) "BW + ${formatCompactDecimal(w, 2)} kg × ${set.reps ?: 0}"
            else "BW × ${set.reps ?: 0}"
        }
        ExerciseType.WEIGHT_REPS -> {
            val w = set.weightKg ?: 0.0
            if (w > 0.0) "${formatCompactDecimal(w, 2)} kg × ${set.reps ?: 0}"
            else "BW × ${set.reps ?: 0}"
        }
    }

    private fun formatCompactDecimal(value: Double, maxDecimals: Int): String {
        if (!value.isFinite()) return "0"
        val scale = if (maxDecimals == 3) 1000.0 else 100.0
        val rounded = (value * scale).roundToInt() / scale
        return if (abs(rounded - rounded.toLong()) < 0.0005) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.${maxDecimals}f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    private fun formatVolumeText(kg: Double): String {
        val intFmt = NumberFormat.getIntegerInstance(Locale.US)
        val rounded = (kg * 10.0).roundToInt() / 10.0
        return if (abs(rounded - rounded.toLong()) < 0.05) {
            "${intFmt.format(rounded.toLong())} kg"
        } else {
            val whole = rounded.toLong()
            val tenths = ((abs(rounded - whole) * 10.0).roundToInt()) % 10
            "${intFmt.format(whole)}.$tenths kg"
        }
    }
}
