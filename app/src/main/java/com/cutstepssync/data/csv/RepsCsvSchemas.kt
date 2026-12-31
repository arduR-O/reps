package com.cutstepssync.data.csv

import com.cutstepssync.PersistedSyncState
import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.TemplateWithExercises
import com.cutstepssync.domain.sleep.SleepInferenceEngine
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

enum class DetectedCsvKind(val label: String) {
    WORKOUTS("Workouts"),
    TEMPLATES("Templates"),
    EXERCISES("Exercises"),
    BODY_METRICS("Body & Sleep"),
    APP_CONFIG("App Config"),
    UNKNOWN("Unknown"),
}

data class TemplateCsvRow(
    val templateName: String,
    val exerciseName: String,
    val category: String,
    val exerciseType: ExerciseType,
    val sortOrder: Int,
    val targetSets: Int,
    val targetReps: Int,
    val targetRepsMax: Int? = null,
    val accentColorHex: String?,
    val lastUsedDate: String?,
    val supersetGroup: Int? = null,
)

data class TemplateCsvParseResult(
    val rows: List<TemplateCsvRow>,
    val skippedLines: Int,
)

data class ExerciseCsvRow(
    val name: String,
    val category: String?,
    val type: ExerciseType?,
    val notes: String?,
    val isArchived: Boolean?,
)

data class ExerciseCsvParseResult(
    val rows: List<ExerciseCsvRow>,
    val skippedLines: Int,
)

data class BodyMetricCsvParseResult(
    val rows: List<BodyMetricEntity>,
    val skippedLines: Int,
)

data class AppConfigCsvEntry(
    val key: String,
    val value: String,
    val description: String,
)

data class AppConfigCsvParseResult(
    val valuesByKey: Map<String, String>,
    val skippedLines: Int,
)

data class CsvBundleFiles(
    val configCsv: String?,
    val exercisesCsv: String?,
    val templatesCsv: String?,
    val workoutsCsv: String?,
    val bodyMetricsCsv: String?,
    val fitNotesBodyTrackerCsv: String? = null,
)

/**
 * Universal RFC-4180 CSV codecs for Templates, Exercises, Body & Sleep Metrics, App Config,
 * smart header auto-detection, and stdlib ZIP bundle archiving.
 */
object RepsCsvSchemas {
    const val TEMPLATES_HEADER =
        "Template,Exercise,Category,Exercise Type,Sort Order,Target Sets,Target Reps,Accent Color,Last Used Date,Superset Group"
    const val EXERCISES_HEADER = "Exercise,Category,Type,Notes,Archived"
    const val BODY_METRICS_HEADER =
        "Date,Weight (kg),Weight Time,Waist (cm),Sleep (h),Sleep Start,Sleep End,Sleep Source,Notes,Calories (kcal),Protein (g)"
    const val FITNOTES_BODY_TRACKER_HEADER =
        "Date,Time,Measurement,Value,Unit,Comment"
    const val APP_CONFIG_HEADER = "Key,Value,Description"

    const val KEY_BARBELL_WEIGHT_KG = "barbell_weight_kg"
    const val KEY_AVAILABLE_PLATES_KG = "available_plates_kg"
    const val KEY_SLEEP_TARGET_HOURS = "sleep_target_hours"
    const val KEY_SLEEP_OFFSET_MIN = "sleep_fall_asleep_offset_min"
    const val KEY_THEME_PALETTE = "theme_palette"
    const val KEY_THEME_MOTION = "theme_motion"
    const val KEY_GYM_COMPANION = "gym_companion"
    const val KEY_COMPANION_COSMETIC = "companion_cosmetic"
    const val KEY_GYRO_PARALLAX = "gyro_parallax_enabled"
    const val KEY_GUIDED_SESSIONS = "guided_sessions_enabled"
    const val KEY_LIVE_WORKOUT_NOTIFICATION = "live_workout_notification_enabled"
    const val KEY_SHEET_WEIGHT_PULL = "sheet_weight_pull_enabled"
    const val KEY_CIRCADIAN_SKY = "circadian_sky_enabled"
    const val KEY_LIVE_WEATHER_CITY = "live_weather_city"
    const val KEY_HC_WRITE_BACK = "hc_write_back_enabled"
    const val KEY_WEBHOOK_URL = "webhook_url"
    const val KEY_WEBHOOK_TOKEN = "webhook_token"

    private const val LBS_TO_KG = 0.45359237
    private const val INCH_TO_CM = 2.54
    private const val MAX_ZIP_UNCOMPRESSED_BYTES = 25L * 1024L * 1024L

    /** Inspect the first non-blank header row and classify which Reps/FitNotes CSV schema it matches. */
    fun detectCsvKind(csvText: String): DetectedCsvKind {
        val cleaned = csvText.removePrefix("\uFEFF")
        val firstRow = FitNotesCsv.parseRfc4180Records(cleaned)
            .firstOrNull { row -> row.any { it.isNotBlank() } }
            ?: return DetectedCsvKind.UNKNOWN
        val headers = firstRow.map { normalizeHeader(it) }.toSet()

        return when {
            ("template" in headers || "routine" in headers || "template name" in headers) &&
                ("exercise" in headers || "exercise name" in headers) ->
                DetectedCsvKind.TEMPLATES
            "key" in headers && "value" in headers ->
                DetectedCsvKind.APP_CONFIG
            "date" in headers && ("exercise" in headers || "exercise name" in headers) ->
                DetectedCsvKind.WORKOUTS
            "date" in headers && "measurement" in headers && "value" in headers ->
                DetectedCsvKind.BODY_METRICS
            "date" in headers && (
                "weight (kg)" in headers ||
                    "weight kg" in headers ||
                    "weight" in headers ||
                    "weight (lbs)" in headers ||
                    "weight lbs" in headers ||
                    "waist (cm)" in headers ||
                    "waist cm" in headers ||
                    "waist (in)" in headers ||
                    "waist in" in headers ||
                    "waist" in headers ||
                    "sleep (h)" in headers ||
                    "sleep" in headers ||
                    "sleep hours" in headers ||
                    "sleep start" in headers ||
                    "sleep end" in headers ||
                    "bedtime" in headers ||
                    "wake time" in headers ||
                    "calories (kcal)" in headers ||
                    "calories" in headers ||
                    "protein (g)" in headers ||
                    "protein" in headers
                ) ->
                DetectedCsvKind.BODY_METRICS
            ("exercise" in headers || "name" in headers || "exercise name" in headers) &&
                ("category" in headers || "muscle group" in headers || "type" in headers || "notes" in headers) ->
                DetectedCsvKind.EXERCISES
            else -> DetectedCsvKind.UNKNOWN
        }
    }

    // --- Templates CSV ---

    fun exportTemplates(templates: List<TemplateWithExercises>): String = buildString {
        appendLine(TEMPLATES_HEADER)
        templates.sortedBy { it.template.sortOrder }.forEach { tpl ->
            val items = tpl.orderedItems
            items.forEachIndexed { idx, detail ->
                append(FitNotesCsv.csvField(tpl.template.name))
                append(',')
                append(FitNotesCsv.csvField(detail.exercise.name))
                append(',')
                append(FitNotesCsv.csvField(detail.exercise.category))
                append(',')
                append(detail.exercise.type.name)
                append(',')
                append(idx)
                append(',')
                append(detail.templateExercise.targetSets)
                append(',')
                val repsField = detail.templateExercise.normalizedMaxReps
                    ?.let { "${detail.templateExercise.targetReps}-$it" }
                    ?: detail.templateExercise.targetReps.toString()
                append(FitNotesCsv.csvField(repsField))
                append(',')
                append(FitNotesCsv.csvField(tpl.template.accentColorHex))
                append(',')
                append(FitNotesCsv.csvField(tpl.template.lastUsedDate.orEmpty()))
                append(',')
                append(detail.templateExercise.supersetGroup?.toString().orEmpty())
                append('\n')
            }
        }
    }

    /**
     * Parse canonical 9-column Templates CSV or minimal user-authored CSVs
     * (e.g. `Template,Exercise` or `Template,Exercise,Target Sets,Target Reps`).
     */
    fun parseTemplates(csvText: String): TemplateCsvParseResult {
        val cleaned = csvText.removePrefix("\uFEFF")
        val records = FitNotesCsv.parseRfc4180Records(cleaned).filter { row -> row.any { it.isNotBlank() } }
        if (records.isEmpty()) return TemplateCsvParseResult(emptyList(), 0)

        val firstHeaders = records.first().map(::normalizeHeader)
        val hasHeader = ("template" in firstHeaders || "routine" in firstHeaders || "template name" in firstHeaders) &&
            ("exercise" in firstHeaders || "exercise name" in firstHeaders)
        val headerMap = if (hasHeader) {
            firstHeaders.mapIndexed { idx, h -> h to idx }.toMap()
        } else {
            mapOf(
                "template" to 0,
                "exercise" to 1,
                "category" to 2,
                "exercise type" to 3,
                "sort order" to 4,
                "target sets" to 5,
                "target reps" to 6,
                "accent color" to 7,
                "last used date" to 8,
                "superset group" to 9,
            )
        }
        val dataRows = if (hasHeader) records.drop(1) else records

        val tplIdx = colIndex(headerMap, "template", "routine", "template name")
        val exIdx = colIndex(headerMap, "exercise", "exercise name")
        val catIdx = colIndex(headerMap, "category", "muscle group")
        val typeIdx = colIndex(headerMap, "exercise type", "type")
        val sortIdx = colIndex(headerMap, "sort order", "order", "position")
        val setsIdx = colIndex(headerMap, "target sets", "sets")
        val repsIdx = colIndex(headerMap, "target reps", "reps", "rep range")
        val repsMaxIdx = colIndex(headerMap, "target reps max", "reps max", "max reps")
        val colorIdx = colIndex(headerMap, "accent color", "color")
        val lastUsedIdx = colIndex(headerMap, "last used date", "last used")
        val supersetIdx = colIndex(headerMap, "superset group", "superset")

        val rows = mutableListOf<TemplateCsvRow>()
        var skipped = 0
        val autoOrderByTemplate = mutableMapOf<String, Int>()

        dataRows.forEach { fields ->
            val templateName = fields.cell(tplIdx)
            val exerciseName = fields.cell(exIdx)
            if (templateName.isEmpty() || exerciseName.isEmpty()) {
                skipped++
                return@forEach
            }
            val key = templateName.lowercase(Locale.ROOT)
            val fallbackOrder = autoOrderByTemplate[key] ?: 0
            val sortOrder = fields.cell(sortIdx).toIntOrNull()?.takeIf { it >= 0 } ?: fallbackOrder
            autoOrderByTemplate[key] = maxOf(fallbackOrder + 1, sortOrder + 1)

            val category = fields.cell(catIdx).ifEmpty { "Other" }
            val exType = parseExerciseType(fields.cell(typeIdx))
            val targetSets = (fields.cell(setsIdx).toIntOrNull() ?: 3).coerceIn(1, 20)
            val (targetReps, targetRepsMax) = parseRepRange(fields.cell(repsIdx), fields.cell(repsMaxIdx))
            val color = fields.cell(colorIdx).takeIf { it.startsWith("#") && it.length in 7..9 }
            val lastUsed = fields.cell(lastUsedIdx).takeIf { it.isNotEmpty() && runCatching { LocalDate.parse(it) }.isSuccess }
            val supersetRaw = fields.cell(supersetIdx).uppercase(Locale.ROOT)
            val supersetGroup = supersetRaw.toIntOrNull()?.takeIf { it in 1..3 }
                ?: when (supersetRaw) {
                    "A", "SS A" -> 1
                    "B", "SS B" -> 2
                    "C", "SS C" -> 3
                    else -> null
                }

            rows.add(
                TemplateCsvRow(
                    templateName = templateName,
                    exerciseName = exerciseName,
                    category = category,
                    exerciseType = exType,
                    sortOrder = sortOrder,
                    targetSets = targetSets,
                    targetReps = targetReps,
                    targetRepsMax = targetRepsMax,
                    accentColorHex = color,
                    lastUsedDate = lastUsed,
                    supersetGroup = supersetGroup,
                ),
            )
        }

        return TemplateCsvParseResult(rows = rows, skippedLines = skipped)
    }

    // --- Exercises Catalog CSV ---

    fun exportExercises(exercises: List<ExerciseEntity>): String = buildString {
        appendLine(EXERCISES_HEADER)
        exercises.sortedBy { it.name.lowercase(Locale.ROOT) }.forEach { ex ->
            append(FitNotesCsv.csvField(ex.name))
            append(',')
            append(FitNotesCsv.csvField(ex.category))
            append(',')
            append(ex.type.name)
            append(',')
            append(FitNotesCsv.csvField(ex.notes))
            append(',')
            append(if (ex.isArchived) "true" else "false")
            append('\n')
        }
    }

    fun parseExercises(csvText: String): ExerciseCsvParseResult {
        val cleaned = csvText.removePrefix("\uFEFF")
        val records = FitNotesCsv.parseRfc4180Records(cleaned).filter { row -> row.any { it.isNotBlank() } }
        if (records.isEmpty()) return ExerciseCsvParseResult(emptyList(), 0)

        val firstHeaders = records.first().map(::normalizeHeader)
        val hasHeader = "exercise" in firstHeaders || "name" in firstHeaders || "exercise name" in firstHeaders
        val headerMap = if (hasHeader) {
            firstHeaders.mapIndexed { idx, h -> h to idx }.toMap()
        } else {
            mapOf("exercise" to 0, "category" to 1, "type" to 2, "notes" to 3, "archived" to 4)
        }
        val dataRows = if (hasHeader) records.drop(1) else records

        val nameIdx = colIndex(headerMap, "exercise", "name", "exercise name")
        val catIdx = colIndex(headerMap, "category", "muscle group")
        val typeIdx = colIndex(headerMap, "type", "exercise type")
        val notesIdx = colIndex(headerMap, "notes", "note", "comment")
        val archIdx = colIndex(headerMap, "archived", "is archived")

        val rows = mutableListOf<ExerciseCsvRow>()
        var skipped = 0

        dataRows.forEach { fields ->
            val name = fields.cell(nameIdx)
            if (name.isEmpty()) {
                skipped++
                return@forEach
            }
            val category = fields.cell(catIdx).takeIf { it.isNotEmpty() }
            val typeRaw = fields.cell(typeIdx)
            val type = if (typeRaw.isNotEmpty()) parseExerciseType(typeRaw) else null
            val notes = if (notesIdx >= 0) fields.cell(notesIdx) else null
            val archived = if (archIdx >= 0) parseBoolean(fields.cell(archIdx)) else null
            rows.add(ExerciseCsvRow(name, category, type, notes, archived))
        }

        return ExerciseCsvParseResult(rows = rows, skippedLines = skipped)
    }

    // --- Body & Sleep Metrics CSV (Reps Wide + FitNotes BodyTracker Long) ---

    fun exportBodyMetrics(metrics: List<BodyMetricEntity>): String = buildString {
        appendLine(BODY_METRICS_HEADER)
        metrics.sortedBy { it.date }.forEach { m ->
            append(FitNotesCsv.csvField(m.date))
            append(',')
            append(m.weightKg?.takeIf { it.isFinite() }?.let { formatOneOrTwo(it) }.orEmpty())
            append(',')
            append(if (m.weightKg != null) m.weightTimeMinutes?.let(SleepInferenceEngine::formatMinutesOfDay).orEmpty() else "")
            append(',')
            append(m.waistCm?.takeIf { it.isFinite() }?.let { formatOneOrTwo(it) }.orEmpty())
            append(',')
            append(m.sleepHours?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%.1f", it) }.orEmpty())
            append(',')
            append(m.sleepStartMinutes?.let(SleepInferenceEngine::formatMinutesOfDay).orEmpty())
            append(',')
            append(m.sleepEndMinutes?.let(SleepInferenceEngine::formatMinutesOfDay).orEmpty())
            append(',')
            append(if (m.sleepHours != null) m.sleepSource else "")
            append(',')
            append(FitNotesCsv.csvField(m.notes.orEmpty()))
            append(',')
            append(m.caloriesKcal?.toString().orEmpty())
            append(',')
            append(m.proteinGrams?.takeIf { it.isFinite() }?.let { formatOneOrTwo(it) }.orEmpty())
            append('\n')
        }
    }

    /** Export weight and waist readings in exact FitNotes BodyTracker CSV format (`Date,Time,Measurement,Value,Unit,Comment`). */
    fun exportFitNotesBodyTracker(metrics: List<BodyMetricEntity>): String = buildString {
        appendLine(FITNOTES_BODY_TRACKER_HEADER)
        metrics.sortedBy { it.date }.forEach { m ->
            val cleanNote = m.notes.orEmpty().trim()
            val quotedNote = "\"${cleanNote.replace("\"", "\"\"")}\""
            if (m.weightKg != null && m.weightKg.isFinite()) {
                append(FitNotesCsv.csvField(m.date))
                append(',')
                append(SleepInferenceEngine.formatMinutesOfDayHms(m.weightTimeMinutes))
                append(",Bodyweight,")
                append(formatOneOrTwo(m.weightKg))
                append(",kgs,")
                append(quotedNote)
                append('\n')
            }
            if (m.waistCm != null && m.waistCm.isFinite()) {
                append(FitNotesCsv.csvField(m.date))
                append(',')
                append(SleepInferenceEngine.formatMinutesOfDayHms(m.waistTimeMinutes ?: m.weightTimeMinutes))
                append(",Waist,")
                append(formatOneOrTwo(m.waistCm))
                append(",cm,")
                append(if (m.weightKg == null) quotedNote else "\"\"")
                append('\n')
            }
        }
    }

    fun parseBodyMetrics(csvText: String): BodyMetricCsvParseResult {
        val cleaned = csvText.removePrefix("\uFEFF")
        val records = FitNotesCsv.parseRfc4180Records(cleaned).filter { row -> row.any { it.isNotBlank() } }
        if (records.isEmpty()) return BodyMetricCsvParseResult(emptyList(), 0)

        val firstHeaders = records.first().map(::normalizeHeader)
        val hasHeader = "date" in firstHeaders
        val headerMap = if (hasHeader) {
            firstHeaders.mapIndexed { idx, h -> h to idx }.toMap()
        } else {
            mapOf(
                "date" to 0,
                "weight (kg)" to 1,
                "waist (cm)" to 2,
                "sleep (h)" to 3,
                "sleep start" to 4,
                "sleep end" to 5,
                "sleep source" to 6,
                "notes" to 7,
            )
        }

        if (hasHeader && "measurement" in headerMap && "value" in headerMap) {
            return parseFitNotesBodyTracker(records.drop(1), headerMap)
        }

        val dataRows = if (hasHeader) records.drop(1) else records

        val dateIdx = colIndex(headerMap, "date")
        val weightKgIdx = colIndex(headerMap, "weight (kg)", "weight kg", "weight")
        val weightTimeIdx = colIndex(headerMap, "weight time", "time", "weigh-in time")
        val weightLbsIdx = colIndex(headerMap, "weight (lbs)", "weight lbs")
        val waistCmIdx = colIndex(headerMap, "waist (cm)", "waist cm", "waist")
        val waistInIdx = colIndex(headerMap, "waist (in)", "waist in")
        val sleepIdx = colIndex(headerMap, "sleep (h)", "sleep hours", "sleep")
        val startIdx = colIndex(headerMap, "sleep start", "bedtime", "bed")
        val endIdx = colIndex(headerMap, "sleep end", "wake time", "wake")
        val sourceIdx = colIndex(headerMap, "sleep source", "source")
        val notesIdx = colIndex(headerMap, "notes", "note", "comment")
        val kcalIdx = colIndex(headerMap, "calories (kcal)", "calories", "kcal")
        val proteinIdx = colIndex(headerMap, "protein (g)", "protein", "protein g")

        val rows = mutableListOf<BodyMetricEntity>()
        var skipped = 0

        dataRows.forEach { fields ->
            val date = fields.cell(dateIdx)
            if (date.isEmpty() || runCatching { LocalDate.parse(date) }.isFailure) {
                skipped++
                return@forEach
            }

            val weightKg = fields.cell(weightKgIdx).toDoubleOrNull()?.takeIf { it.isFinite() && it in 20.0..350.0 }
                ?: fields.cell(weightLbsIdx).toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
                    ?.let { round2(it * LBS_TO_KG) }?.takeIf { it in 20.0..350.0 }
            val weightTime = fields.cell(weightTimeIdx).takeIf { it.isNotEmpty() }?.let(SleepInferenceEngine::parseMinutesOfDay)
            val waistCm = fields.cell(waistCmIdx).toDoubleOrNull()?.takeIf { it.isFinite() && it in 30.0..300.0 }
                ?: fields.cell(waistInIdx).toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
                    ?.let { round2(it * INCH_TO_CM) }?.takeIf { it in 30.0..300.0 }
            val sleepStart = fields.cell(startIdx).takeIf { it.isNotEmpty() }?.let(SleepInferenceEngine::parseMinutesOfDay)
            val sleepEnd = fields.cell(endIdx).takeIf { it.isNotEmpty() }?.let(SleepInferenceEngine::parseMinutesOfDay)
            val explicitSleep = fields.cell(sleepIdx).toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.1..24.0 }
            val sleepHours = explicitSleep ?: if (sleepStart != null && sleepEnd != null && sleepStart != sleepEnd) {
                SleepInferenceEngine.durationHoursBetween(sleepStart, sleepEnd).takeIf { it > 0.0 }
            } else {
                null
            }
            val rawSource = fields.cell(sourceIdx).uppercase(Locale.ROOT)
            val sleepSource = if (rawSource == "AUTO") "AUTO" else "MANUAL"
            val notes = fields.cell(notesIdx).takeIf { it.isNotEmpty() }
            val caloriesKcal = fields.cell(kcalIdx).toDoubleOrNull()
                ?.takeIf { it.isFinite() && it in 0.0..20000.0 }
                ?.roundToInt()
            val proteinGrams = fields.cell(proteinIdx).toDoubleOrNull()
                ?.takeIf { it.isFinite() && it in 0.0..600.0 }

            if (weightKg == null && waistCm == null && sleepHours == null && notes == null && caloriesKcal == null && proteinGrams == null) {
                skipped++
                return@forEach
            }

            rows.add(
                BodyMetricEntity(
                    date = date,
                    weightKg = weightKg,
                    waistCm = waistCm,
                    sleepHours = sleepHours,
                    notes = notes,
                    sleepStartMinutes = if (sleepStart != null && sleepEnd != null) sleepStart else null,
                    sleepEndMinutes = if (sleepStart != null && sleepEnd != null) sleepEnd else null,
                    sleepSource = sleepSource,
                    weightTimeMinutes = if (weightKg != null) weightTime else null,
                    caloriesKcal = caloriesKcal,
                    proteinGrams = proteinGrams,
                ),
            )
        }

        return BodyMetricCsvParseResult(rows = rows, skippedLines = skipped)
    }

    private fun parseFitNotesBodyTracker(
        dataRows: List<List<String>>,
        headerMap: Map<String, Int>,
    ): BodyMetricCsvParseResult {
        val dateIdx = colIndex(headerMap, "date")
        val timeIdx = colIndex(headerMap, "time")
        val measIdx = colIndex(headerMap, "measurement")
        val valIdx = colIndex(headerMap, "value")
        val unitIdx = colIndex(headerMap, "unit")
        val noteIdx = colIndex(headerMap, "comment", "notes", "note")

        class DayAcc(
            val date: String,
            var weightKg: Double? = null,
            var weightTimeMinutes: Int? = null,
            var waistCm: Double? = null,
            var waistTimeMinutes: Int? = null,
            var sleepHours: Double? = null,
            val notes: MutableList<String> = mutableListOf(),
        )

        val byDate = linkedMapOf<String, DayAcc>()
        var skipped = 0

        dataRows.forEach { fields ->
            val date = fields.cell(dateIdx)
            if (date.isEmpty() || runCatching { LocalDate.parse(date) }.isFailure) {
                skipped++
                return@forEach
            }
            val measurement = fields.cell(measIdx).lowercase(Locale.ROOT)
            val value = fields.cell(valIdx).toDoubleOrNull()?.takeIf { it.isFinite() }
            if (measurement.isEmpty() || value == null) {
                skipped++
                return@forEach
            }
            val timeMin = fields.cell(timeIdx).takeIf { it.isNotEmpty() }?.let(SleepInferenceEngine::parseMinutesOfDay)
            val unit = fields.cell(unitIdx).lowercase(Locale.ROOT)
            val comment = fields.cell(noteIdx)

            val acc = byDate.getOrPut(date) { DayAcc(date) }
            var matched = false
            when {
                measurement.contains("weight") && !measurement.contains("lift") -> {
                    val kg = if (unit.contains("lb")) round2(value * LBS_TO_KG) else round2(value)
                    if (kg in 20.0..350.0) {
                        // Prefer earliest morning reading when multiple weigh-ins exist on the same date.
                        val existingTime = acc.weightTimeMinutes
                        val shouldReplace = acc.weightKg == null ||
                            (timeMin != null && (existingTime == null || timeMin < existingTime))
                        if (shouldReplace) {
                            acc.weightKg = kg
                            acc.weightTimeMinutes = timeMin
                        }
                        matched = true
                    }
                }
                measurement.contains("waist") -> {
                    val cm = if (unit.contains("in")) round2(value * INCH_TO_CM) else round2(value)
                    if (cm in 30.0..300.0) {
                        val existingTime = acc.waistTimeMinutes
                        val shouldReplace = acc.waistCm == null ||
                            (timeMin != null && (existingTime == null || timeMin < existingTime))
                        if (shouldReplace) {
                            acc.waistCm = cm
                            acc.waistTimeMinutes = timeMin
                        }
                        matched = true
                    }
                }
                measurement.contains("sleep") -> {
                    val hrs = round2(value)
                    if (hrs in 0.1..24.0) {
                        acc.sleepHours = hrs
                        matched = true
                    }
                }
            }
            if (matched && comment.isNotEmpty()) {
                acc.notes.add(comment)
            } else if (!matched) {
                skipped++
            }
        }

        val rows = byDate.values
            .filter { it.weightKg != null || it.waistCm != null || it.sleepHours != null }
            .sortedBy { it.date }
            .map { acc ->
                BodyMetricEntity(
                    date = acc.date,
                    weightKg = acc.weightKg,
                    waistCm = acc.waistCm,
                    sleepHours = acc.sleepHours,
                    notes = acc.notes.distinct().joinToString("\n").takeIf { it.isNotBlank() },
                    weightTimeMinutes = acc.weightTimeMinutes,
                    waistTimeMinutes = acc.waistTimeMinutes,
                )
            }
        return BodyMetricCsvParseResult(rows = rows, skippedLines = skipped)
    }

    // --- App Config CSV ---

    fun exportAppConfig(
        state: PersistedSyncState,
        includeSecrets: Boolean = false,
        includeWebhookUrl: Boolean = true,
    ): String {
        val entries = buildList {
            add(
                AppConfigCsvEntry(
                    KEY_BARBELL_WEIGHT_KG,
                    formatOneOrTwo(state.barbellWeightKg),
                    "Barbell weight in kg for plate calculator (5.0 to 50.0)",
                ),
            )
            add(
                AppConfigCsvEntry(
                    KEY_AVAILABLE_PLATES_KG,
                    state.availablePlatesKg.joinToString(",") { formatOneOrTwo(it) },
                    "Enabled gym plate denominations in kg (comma-separated)",
                ),
            )
            add(
                AppConfigCsvEntry(
                    KEY_SLEEP_TARGET_HOURS,
                    String.format(Locale.US, "%.1f", state.sleepTargetHours),
                    "Nightly sleep goal in hours for chart reference line (4.0 to 12.0)",
                ),
            )
            add(
                AppConfigCsvEntry(
                    KEY_SLEEP_OFFSET_MIN,
                    state.sleepFallAsleepOffsetMinutes.toString(),
                    "Fall-asleep offset in minutes subtracted from inferred sleep (0 to 60)",
                ),
            )
            add(
                AppConfigCsvEntry(
                    KEY_THEME_PALETTE,
                    state.themePaletteId,
                    "App color palette (carbon, pitch, paper, sakura, tokyo_rain, synthwave, starfield, abyssal_drift, sunlit_dunes, aerial_tide, aurora_fjord, or liquid_prism)",
                ),
            )
            add(
                AppConfigCsvEntry(
                    KEY_THEME_MOTION,
                    state.themeMotionLevel,
                    "Ambient theme motion level (off, subtle, or vivid)",
                ),
            )
            add(
                AppConfigCsvEntry(
                    KEY_GYM_COMPANION,
                    state.gymCompanionId,
                    "Optional pixel gym companion (none, iron_cat, ember_drake, mini_mech, zen_koi, or capy_bro)",
                ),
            )
            add(
                AppConfigCsvEntry(
                    KEY_COMPANION_COSMETIC,
                    state.companionCosmeticId,
                    "Optional earned companion milestone gear (none, chalk_cloud, lifting_belt, gold_headband, or iron_crown)",
                ),
            )
            add(
                AppConfigCsvEntry(
                    KEY_GYRO_PARALLAX,
                    state.gyroParallaxEnabled.toString(),
                    "Opt-in 3D gyroscope tilt parallax for living world backdrops (true or false)",
                ),
            )
            add(
                AppConfigCsvEntry(
                    KEY_GUIDED_SESSIONS,
                    state.guidedSessionsEnabled.toString(),
                    "Opt-in guided side-by-side workout session mode by default (true or false)",
                ),
            )
            add(
                AppConfigCsvEntry(
                    KEY_LIVE_WORKOUT_NOTIFICATION,
                    state.liveWorkoutNotificationEnabled.toString(),
                    "Opt-in lockscreen ongoing workout card with quick repeat-set action (true or false)",
                ),
            )
            add(
                AppConfigCsvEntry(
                    KEY_SHEET_WEIGHT_PULL,
                    state.sheetWeightPullEnabled.toString(),
                    "Opt-in two-way Sheet weight and macro pull (true or false)",
                ),
            )
            add(
                AppConfigCsvEntry(
                    KEY_CIRCADIAN_SKY,
                    state.circadianSkyEnabled.toString(),
                    "Opt-in real-time local-clock circadian solar lighting (true or false)",
                ),
            )
            add(
                AppConfigCsvEntry(
                    KEY_LIVE_WEATHER_CITY,
                    state.liveWeatherCity,
                    "Optional city name for zero-permission Open-Meteo atmospheric weather coupling",
                ),
            )
            add(
                AppConfigCsvEntry(
                    KEY_HC_WRITE_BACK,
                    state.healthConnectWriteBackEnabled.toString(),
                    "Write completed workouts and weigh-ins back to Health Connect (true or false)",
                ),
            )
            if (includeWebhookUrl && state.webhookUrl.isNotBlank()) {
                add(
                    AppConfigCsvEntry(
                        KEY_WEBHOOK_URL,
                        state.webhookUrl,
                        "Google Apps Script webhook endpoint URL (HTTPS)",
                    ),
                )
            }
            if (includeSecrets && state.webhookToken.isNotBlank()) {
                add(
                    AppConfigCsvEntry(
                        KEY_WEBHOOK_TOKEN,
                        state.webhookToken,
                        "Webhook bearer token",
                    ),
                )
            }
        }
        return buildString {
            appendLine(APP_CONFIG_HEADER)
            entries.forEach { e ->
                append(FitNotesCsv.csvField(e.key))
                append(',')
                append(FitNotesCsv.csvField(e.value))
                append(',')
                append(FitNotesCsv.csvField(e.description))
                append('\n')
            }
        }
    }

    fun parseAppConfig(csvText: String): AppConfigCsvParseResult {
        val cleaned = csvText.removePrefix("\uFEFF")
        val records = FitNotesCsv.parseRfc4180Records(cleaned).filter { row -> row.any { it.isNotBlank() } }
        if (records.isEmpty()) return AppConfigCsvParseResult(emptyMap(), 0)

        val firstHeaders = records.first().map(::normalizeHeader)
        val hasHeader = "key" in firstHeaders && "value" in firstHeaders
        val headerMap = if (hasHeader) {
            firstHeaders.mapIndexed { idx, h -> h to idx }.toMap()
        } else {
            mapOf("key" to 0, "value" to 1)
        }
        val dataRows = if (hasHeader) records.drop(1) else records
        val keyIdx = colIndex(headerMap, "key", "setting", "name")
        val valIdx = colIndex(headerMap, "value")

        val values = linkedMapOf<String, String>()
        var skipped = 0
        dataRows.forEach { fields ->
            val key = fields.cell(keyIdx).lowercase(Locale.ROOT)
            val value = fields.cell(valIdx)
            if (key.isEmpty() || (value.isEmpty() && key != KEY_LIVE_WEATHER_CITY)) {
                skipped++
                return@forEach
            }
            values[key] = value
        }
        return AppConfigCsvParseResult(valuesByKey = values, skippedLines = skipped)
    }

    // --- Stdlib ZIP Bundle of all 5 CSVs ---

    fun writeCsvZipBundle(output: OutputStream, files: CsvBundleFiles) {
        ZipOutputStream(output).use { zip ->
            fun putText(name: String, content: String?) {
                if (content == null) return
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }
            putText("config.csv", files.configCsv)
            putText("exercises.csv", files.exercisesCsv)
            putText("templates.csv", files.templatesCsv)
            putText("workouts.csv", files.workoutsCsv)
            putText("body_metrics.csv", files.bodyMetricsCsv)
            putText("fitnotes_body_tracker.csv", files.fitNotesBodyTrackerCsv)
        }
    }

    fun readCsvZipBundle(input: InputStream): CsvBundleFiles {
        var configCsv: String? = null
        var exercisesCsv: String? = null
        var templatesCsv: String? = null
        var workoutsCsv: String? = null
        var bodyMetricsCsv: String? = null
        var fitNotesBodyTrackerCsv: String? = null
        var totalRead = 0L

        ZipInputStream(input).use { zip ->
            val buffer = ByteArray(8192)
            var entryCount = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                require(entryCount <= 200) { "ZIP archive exceeds 200-entry safety limit." }
                if (!entry.isDirectory) {
                    val baseName = entry.name.substringAfterLast('/').lowercase(Locale.ROOT)
                    if (baseName.endsWith(".csv")) {
                        val out = ByteArrayOutputStream()
                        while (true) {
                            val n = zip.read(buffer)
                            if (n <= 0) break
                            totalRead += n
                            require(totalRead <= MAX_ZIP_UNCOMPRESSED_BYTES) {
                                "ZIP archive exceeds 25 MB safety limit."
                            }
                            out.write(buffer, 0, n)
                        }
                        val text = out.toString(StandardCharsets.UTF_8.name())
                        when (baseName) {
                            "config.csv" -> configCsv = text
                            "exercises.csv" -> exercisesCsv = text
                            "templates.csv" -> templatesCsv = text
                            "workouts.csv" -> workoutsCsv = text
                            "body_metrics.csv" -> bodyMetricsCsv = text
                            "fitnotes_body_tracker.csv" -> fitNotesBodyTrackerCsv = text
                            else -> {
                                when (detectCsvKind(text)) {
                                    DetectedCsvKind.APP_CONFIG -> if (configCsv == null) configCsv = text
                                    DetectedCsvKind.EXERCISES -> if (exercisesCsv == null) exercisesCsv = text
                                    DetectedCsvKind.TEMPLATES -> if (templatesCsv == null) templatesCsv = text
                                    DetectedCsvKind.WORKOUTS -> if (workoutsCsv == null) workoutsCsv = text
                                    DetectedCsvKind.BODY_METRICS -> if (bodyMetricsCsv == null) bodyMetricsCsv = text
                                    DetectedCsvKind.UNKNOWN -> Unit
                                }
                            }
                        }
                    }
                }
                zip.closeEntry()
            }
        }

        return CsvBundleFiles(
            configCsv = configCsv,
            exercisesCsv = exercisesCsv,
            templatesCsv = templatesCsv,
            workoutsCsv = workoutsCsv,
            bodyMetricsCsv = bodyMetricsCsv ?: fitNotesBodyTrackerCsv,
            fitNotesBodyTrackerCsv = fitNotesBodyTrackerCsv,
        )
    }

    internal fun parseRepRange(rawReps: String, rawRepsMax: String = ""): Pair<Int, Int?> {
        val trimmed = rawReps.trim()
        val match = Regex("^(\\d+)\\s*(?:[-–—]|to)\\s*(\\d+)$", RegexOption.IGNORE_CASE).matchEntire(trimmed)
        if (match != null) {
            val a = match.groupValues[1].toIntOrNull()?.coerceIn(1, 100) ?: 8
            val b = match.groupValues[2].toIntOrNull()?.coerceIn(1, 100) ?: a
            val minR = minOf(a, b)
            val maxR = maxOf(a, b).takeIf { it > minR }
            return minR to maxR
        }
        val minR = (trimmed.toIntOrNull() ?: 8).coerceIn(1, 100)
        val maxR = rawRepsMax.trim().toIntOrNull()?.coerceIn(1, 100)?.takeIf { it > minR }
        return minR to maxR
    }

    internal fun parseExerciseType(raw: String): ExerciseType {
        val upper = raw.trim().uppercase(Locale.ROOT)
        return when {
            upper == "BODYWEIGHT_REPS" || upper.contains("BODYWEIGHT") -> ExerciseType.BODYWEIGHT_REPS
            upper == "DISTANCE_TIME" || upper.contains("DISTANCE") || upper.contains("CARDIO") -> ExerciseType.DISTANCE_TIME
            upper == "TIME" || upper == "DURATION" -> ExerciseType.TIME
            else -> ExerciseType.WEIGHT_REPS
        }
    }

    internal fun parseBoolean(raw: String): Boolean? = when (raw.trim().lowercase(Locale.ROOT)) {
        "true", "1", "yes", "on" -> true
        "false", "0", "no", "off" -> false
        else -> null
    }

    private fun normalizeHeader(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    private fun colIndex(map: Map<String, Int>, vararg candidates: String): Int =
        candidates.firstNotNullOfOrNull { map[it] } ?: -1

    private fun List<String>.cell(index: Int): String =
        if (index in indices) this[index].trim() else ""

    private fun formatOneOrTwo(value: Double): String {
        val hundredths = (value * 100.0).roundToInt()
        return when {
            hundredths % 10 == 0 -> String.format(Locale.US, "%.1f", hundredths / 100.0)
            else -> String.format(Locale.US, "%.2f", hundredths / 100.0)
        }
    }

    private fun round2(value: Double): Double = (value * 100.0).roundToInt() / 100.0
}
