package com.cutstepssync.data.csv

import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.domain.analytics.WorkoutTimeAndText
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

data class FitNotesCsvRow(
    val date: String,
    val exercise: String,
    val category: String,
    val weightKg: Double?,
    val reps: Int?,
    val distance: Double?,
    val distanceUnit: String?,
    val durationSec: Int?,
    val comment: String?,
    val loggedTime: String? = null,
)

data class CsvParseResult(
    val rows: List<FitNotesCsvRow>,
    val skippedLines: Int,
)

object FitNotesCsv {
    const val HEADER: String =
        "Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time,Comment"
    const val HEADER_WITH_LOGGED_TIME: String =
        "$HEADER,Logged Time"
    private const val LBS_TO_KG: Double = 0.45359237

    /**
     * Parse RFC-4180 FitNotes CSV text into typed rows.
     * Supports quoted commas, trailing commas, apostrophes, emojis, empty quotes,
     * fractional weights, `kgs`/`lbs` unit conversion, `0.0` bodyweight, and `H:MM:SS` durations.
     */
    fun parse(csvText: String): CsvParseResult {
        val cleaned = csvText.removePrefix("\uFEFF")
        val rawRecords = parseRfc4180Records(cleaned).filter { row -> row.any { it.isNotBlank() } }
        if (rawRecords.isEmpty()) return CsvParseResult(emptyList(), 0)

        val firstHeaders = rawRecords.first().map { it.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ") }
        val hasHeader = "date" in firstHeaders && ("exercise" in firstHeaders || "exercise name" in firstHeaders)
        val headerMap = if (hasHeader) {
            firstHeaders.mapIndexed { idx, h -> h to idx }.toMap()
        } else {
            mapOf(
                "date" to 0,
                "exercise" to 1,
                "category" to 2,
                "weight" to 3,
                "weight unit" to 4,
                "reps" to 5,
                "distance" to 6,
                "distance unit" to 7,
                "time" to 8,
                "comment" to 9,
            )
        }
        val dataRows = if (hasHeader) rawRecords.drop(1) else rawRecords

        fun col(vararg names: String): Int = names.firstNotNullOfOrNull { headerMap[it] } ?: -1
        fun List<String>.cell(idx: Int): String = if (idx in indices) this[idx].trim() else ""
        fun List<String>.rawCell(idx: Int): String? = if (idx in indices) this[idx].trimEnd('\r', '\n') else null

        val dateIdx = col("date")
        val exIdx = col("exercise", "exercise name")
        val catIdx = col("category", "muscle group")
        val weightIdx = col("weight", "weight (kg)", "weight kg", "weight (kgs)", "weight kgs")
        val weightLbsIdx = col("weight (lbs)", "weight lbs")
        val weightUnitIdx = col("weight unit", "unit")
        val repsIdx = col("reps")
        val distIdx = col("distance")
        val distUnitIdx = col("distance unit")
        val timeIdx = col("time", "duration")
        val commentIdx = col("comment", "notes", "note")
        val loggedTimeIdx = col("logged time", "logged_time", "clock time", "timestamp")

        val rows = mutableListOf<FitNotesCsvRow>()
        var skipped = 0

        dataRows.forEach { fields ->
            if (!hasHeader && fields.size < 3) {
                skipped++
                return@forEach
            }

            val dateStr = fields.cell(dateIdx)
            val exerciseName = fields.cell(exIdx)
            val categoryName = fields.cell(catIdx).ifEmpty { "Other" }
            if (exerciseName.isEmpty() || runCatching { LocalDate.parse(dateStr) }.isFailure) {
                skipped++
                return@forEach
            }

            val rawWeight = fields.cell(weightIdx)
            val rawWeightLbs = fields.cell(weightLbsIdx)
            val weightUnit = fields.cell(weightUnitIdx)
            val rawReps = fields.cell(repsIdx)
            val rawDistance = fields.cell(distIdx)
            val distanceUnit = fields.cell(distUnitIdx).takeIf { it.isNotEmpty() }
            val rawTime = fields.cell(timeIdx)
            val rawComment = fields.rawCell(commentIdx)
            val rawLoggedTime = fields.cell(loggedTimeIdx)
            val normalizedLoggedTime = rawLoggedTime
                .takeIf { WorkoutTimeAndText.parseClockMinutes(it) != null }

            val parsedWeight = rawWeight.toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..10_000.0 }?.let { value ->
                if (weightUnit.equals("lbs", ignoreCase = true) || weightUnit.equals("lb", ignoreCase = true)) {
                    round2(value * LBS_TO_KG)
                } else {
                    value
                }
            } ?: rawWeightLbs.toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..22_000.0 }?.let { round2(it * LBS_TO_KG) }
            val parsedReps = rawReps.toIntOrNull()?.takeIf { it in 0..10_000 }
            val parsedDistance = rawDistance.toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..1_000_000.0 }
            val parsedDuration = parseDurationSeconds(rawTime)
            val normalizedComment = rawComment?.takeIf { it.isNotEmpty() }

            if (parsedWeight == null && parsedReps == null && parsedDistance == null && parsedDuration == null) {
                skipped++
                return@forEach
            }

            rows.add(
                FitNotesCsvRow(
                    date = dateStr,
                    exercise = exerciseName,
                    category = categoryName,
                    weightKg = parsedWeight,
                    reps = parsedReps,
                    distance = parsedDistance,
                    distanceUnit = distanceUnit,
                    durationSec = parsedDuration,
                    comment = normalizedComment,
                    loggedTime = normalizedLoggedTime,
                ),
            )
        }

        return CsvParseResult(rows = rows, skippedLines = skipped)
    }

    /** Export rows into exact FitNotes CSV format (`HEADER` + RFC-4180 escaped records), optionally appending `Logged Time`. */
    fun export(
        rows: List<FitNotesCsvRow>,
        includeLoggedTime: Boolean = false,
    ): String = buildString {
        appendLine(if (includeLoggedTime) HEADER_WITH_LOGGED_TIME else HEADER)
        rows.forEach { row ->
            val safeWeight = row.weightKg?.takeIf { it.isFinite() }
            val safeDistance = row.distance?.takeIf { it.isFinite() }
            val hasWeight = safeWeight != null
            val weightText = safeWeight?.let(::formatCsvDecimal).orEmpty()
            val weightUnitText = if (hasWeight) "kgs" else ""
            val repsText = row.reps?.toString().orEmpty()
            val distanceText = safeDistance?.let(::formatCsvDistance).orEmpty()
            val distanceUnitText = if (safeDistance != null) row.distanceUnit.orEmpty() else ""
            val timeText = row.durationSec?.let(::formatDurationHms).orEmpty()
            val commentText = quoteComment(row.comment.orEmpty())

            append(csvField(row.date))
            append(',')
            append(csvField(row.exercise))
            append(',')
            append(csvField(row.category))
            append(',')
            append(weightText)
            append(',')
            append(weightUnitText)
            append(',')
            append(repsText)
            append(',')
            append(distanceText)
            append(',')
            append(csvField(distanceUnitText))
            append(',')
            append(timeText)
            append(',')
            append(commentText)
            if (includeLoggedTime) {
                append(',')
                append(csvField(row.loggedTime.orEmpty()))
            }
            append('\n')
        }
    }

    /** Infer the best FitNotes ExerciseType from a group of rows for one exercise. */
    fun inferExerciseType(rows: List<FitNotesCsvRow>): ExerciseType {
        if (rows.any { it.distance != null || !it.distanceUnit.isNullOrBlank() }) {
            return ExerciseType.DISTANCE_TIME
        }
        if (rows.any { it.durationSec != null } && rows.all { it.reps == null }) {
            return ExerciseType.TIME
        }
        val repsRows = rows.filter { it.reps != null }
        if (repsRows.isNotEmpty() && repsRows.all { (it.weightKg ?: 0.0) == 0.0 }) {
            return ExerciseType.BODYWEIGHT_REPS
        }
        return ExerciseType.WEIGHT_REPS
    }

    /** Build a stable deduplication key for comparing sets on the same date + exercise. */
    fun dedupeSignature(row: FitNotesCsvRow): String {
        val normalizedDist = row.distance?.takeIf { it.isFinite() && it > 0.0 }
        return listOf(
            row.date,
            row.exercise.trim().lowercase(Locale.ROOT),
            row.weightKg?.takeIf { it.isFinite() }?.let { (it * 100.0).roundToInt().toString() }.orEmpty(),
            row.reps?.toString().orEmpty(),
            normalizedDist?.let { (it * 1000.0).roundToInt().toString() }.orEmpty(),
            if (normalizedDist != null) row.distanceUnit?.trim()?.lowercase(Locale.ROOT).orEmpty() else "",
            row.durationSec?.toString().orEmpty(),
            row.comment.orEmpty().trim(),
        ).joinToString("|")
    }

    /** Parse `H:MM:SS`, `MM:SS`, or plain seconds into non-negative integer seconds. */
    fun parseDurationSeconds(text: String): Int? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(":")
        return when (parts.size) {
            1 -> parts[0].toIntOrNull()?.takeIf { it in 0..35_999_999 }
            2 -> {
                val mins = parts[0].toIntOrNull()?.takeIf { it in 0..599_999 } ?: return null
                val secs = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
                mins * 60 + secs
            }
            3 -> {
                val hrs = parts[0].toIntOrNull()?.takeIf { it in 0..9_999 } ?: return null
                val mins = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
                val secs = parts[2].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
                hrs * 3600 + mins * 60 + secs
            }
            else -> null
        }
    }

    /** Format integer seconds as FitNotes `H:MM:SS` (e.g. `0:13:00`, `0:00:38`). */
    fun formatDurationHms(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    }

    /** Format integer seconds as compact `MM:SS` (or `H:MM:SS` if >= 1 hour) for UI display. */
    fun formatDurationCompact(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    internal fun parseRfc4180Records(input: String): List<List<String>> {
        val records = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < input.length) {
            val c = input[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> {
                        if (field.isEmpty()) {
                            inQuotes = true
                        } else {
                            field.append(c)
                        }
                    }
                    ',' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        records.add(currentRow.toList())
                        currentRow.clear()
                        if (i + 1 < input.length && input[i + 1] == '\n') {
                            i++
                        }
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        records.add(currentRow.toList())
                        currentRow.clear()
                    }
                    else -> field.append(c)
                }
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            records.add(currentRow.toList())
        }
        return records
    }

    internal fun csvField(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    private fun quoteComment(comment: String): String =
        "\"${comment.replace("\"", "\"\"")}\""

    private fun formatCsvDecimal(value: Double): String {
        val rounded = round2(value)
        return if (rounded % 1.0 == 0.0) {
            String.format(Locale.US, "%.1f", rounded)
        } else if ((rounded * 10.0) % 1.0 == 0.0) {
            String.format(Locale.US, "%.1f", rounded)
        } else {
            String.format(Locale.US, "%.2f", rounded)
        }
    }

    private fun formatCsvDistance(value: Double): String {
        val thousandths = (value * 1000.0).roundToInt()
        return when {
            thousandths % 1000 == 0 -> String.format(Locale.US, "%.1f", thousandths / 1000.0)
            thousandths % 100 == 0 -> String.format(Locale.US, "%.1f", thousandths / 1000.0)
            thousandths % 10 == 0 -> String.format(Locale.US, "%.2f", thousandths / 1000.0)
            else -> String.format(Locale.US, "%.3f", thousandths / 1000.0)
        }
    }

    private fun round2(value: Double): Double = (value * 100.0).roundToInt() / 100.0
}
