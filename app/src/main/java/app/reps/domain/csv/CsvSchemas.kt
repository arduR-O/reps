package app.reps.domain.csv

import androidx.compose.runtime.Immutable
import app.reps.domain.model.DistanceUnit
import app.reps.domain.model.ExerciseType
import app.reps.domain.model.MuscleGroup
import app.reps.domain.model.NumberFormatters
import app.reps.domain.model.SleepSource
import app.reps.domain.model.WeightSource
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/** Enumerate supported CSV schemas for import, export, and header detection. */
enum class CsvFormatKind(val displayName: String, val fileName: String) {
    FITNOTES_WORKOUTS("FitNotes Workouts CSV", "FitNotes_Workouts.csv"),
    FITNOTES_BODY_TRACKER("FitNotes BodyTracker CSV", "FitNotes_BodyTracker.csv"),
    TEMPLATES("Day Templates CSV", "Reps_Templates.csv"),
    EXERCISES("Exercises & Cues CSV", "Reps_Exercises.csv"),
    BODY_AND_SLEEP("Body & Sleep CSV", "Reps_BodySleep.csv"),
    APP_SETTINGS("App Config / Settings CSV", "Reps_Settings.csv"),
}

/** Hold a parsed workout set row from FitNotes Workouts CSV. */
@Immutable
data class ParsedWorkoutCsvRow(
    val date: LocalDate,
    val exerciseName: String,
    val categoryName: String,
    val muscleGroup: MuscleGroup,
    val inferredType: ExerciseType,
    val weightKg: Double?,
    val reps: Int?,
    val distanceValue: Double?,
    val distanceUnit: DistanceUnit?,
    val durationSeconds: Int?,
    val comment: String,
)

/** Hold a resolved daily body reading with earliest morning weigh-in priority. */
@Immutable
data class ParsedFitNotesBodyDay(
    val date: LocalDate,
    val weightKg: Double?,
    val weightTimeHm: String?,
    val weightRawHms: String?,
    val waistCm: Double?,
    val notes: String,
)

/** Parsed row for Day Templates CSV (with rep ranges). */
@Immutable
data class ParsedTemplateCsvRow(
    val templateName: String,
    val templateOrder: Int,
    val exerciseName: String,
    val categoryName: String,
    val exerciseType: ExerciseType,
    val exerciseOrder: Int,
    val targetSets: Int,
    val repRangeMin: Int,
    val repRangeMax: Int,
    val notes: String,
)

/** Parsed row for Exercises & Form Cues CSV. */
@Immutable
data class ParsedExerciseCsvRow(
    val name: String,
    val categoryName: String,
    val exerciseType: ExerciseType,
    val formCues: String,
    val isArchived: Boolean,
)

/** Parsed row for combined Body & Sleep CSV. */
@Immutable
data class ParsedBodySleepCsvRow(
    val date: LocalDate,
    val weightKg: Double?,
    val weightTimeHm: String?,
    val waistCm: Double?,
    val bodyNotes: String,
    val weightSource: WeightSource,
    val sleepHours: Double?,
    val sleepStartHm: String?,
    val sleepEndHm: String?,
    val sleepSource: SleepSource?,
    val sleepNotes: String,
)

/** Hold a CSV Format Guide entry with a copyable sample payload. */
@Immutable
data class CsvFormatGuideEntry(
    val kind: CsvFormatKind,
    val summary: String,
    val headerSignature: String,
    val sampleCsv: String,
)

/** Parse, export, and auto-detect all six supported CSV schemas. */
object CsvSchemas {
    val FITNOTES_WORKOUTS_HEADER = listOf(
        "Date", "Exercise", "Category", "Weight", "Weight Unit",
        "Reps", "Distance", "Distance Unit", "Time", "Comment",
    )
    val FITNOTES_BODY_HEADER = listOf("Date", "Time", "Measurement", "Value", "Unit", "Comment")
    val TEMPLATES_HEADER = listOf(
        "Template", "TemplateOrder", "Exercise", "Category", "ExerciseType",
        "ExerciseOrder", "TargetSets", "MinReps", "MaxReps", "Notes",
    )
    val EXERCISES_HEADER = listOf("Exercise", "Category", "ExerciseType", "FormCues", "Archived")
    val BODY_SLEEP_HEADER = listOf(
        "Date", "WeightKg", "WeightTime", "WaistCm", "BodyNotes", "WeightSource",
        "SleepHours", "SleepStart", "SleepEnd", "SleepSource", "SleepNotes",
    )
    val SETTINGS_HEADER = listOf("SettingKey", "SettingValue")

    /** Inspect the header row and return its [CsvFormatKind], or `null` if unknown. */
    fun detectFormat(csvContent: String): CsvFormatKind? {
        val firstRow = CsvCodec.parse(csvContent).firstOrNull() ?: return null
        val normalized = firstRow.map { it.trim().lowercase(Locale.ROOT) }
        return when {
            normalized.containsAll(listOf("date", "exercise", "category")) &&
                (normalized.contains("reps") || normalized.contains("weight")) -> CsvFormatKind.FITNOTES_WORKOUTS
            normalized.containsAll(listOf("date", "measurement", "value", "unit")) -> CsvFormatKind.FITNOTES_BODY_TRACKER
            normalized.containsAll(listOf("template", "exercise", "targetsets", "minreps", "maxreps")) -> CsvFormatKind.TEMPLATES
            normalized.containsAll(listOf("exercise", "category", "exercisetype", "formcues")) -> CsvFormatKind.EXERCISES
            normalized.containsAll(listOf("date", "weightkg", "sleephours")) -> CsvFormatKind.BODY_AND_SLEEP
            normalized.containsAll(listOf("settingkey", "settingvalue")) -> CsvFormatKind.APP_SETTINGS
            else -> null
        }
    }

    /** Parse FitNotes Workouts CSV (10-column standard + legacy 8/9-column variants). */
    fun parseFitNotesWorkouts(csvContent: String): List<ParsedWorkoutCsvRow> {
        val rows = CsvCodec.parse(csvContent)
        if (rows.size < 2) return emptyList()
        val header = rows.first().map { it.trim().lowercase(Locale.ROOT) }

        fun col(vararg names: String): Int = names.firstNotNullOfOrNull { target ->
            header.indexOfFirst { it == target }.takeIf { it >= 0 }
        } ?: -1

        val dateIdx = col("date")
        val exerciseIdx = col("exercise")
        val categoryIdx = col("category")
        val weightIdx = col("weight", "weight (kgs)", "weight (kg)")
        val weightLbsLegacyIdx = col("weight (lbs)")
        val weightUnitIdx = col("weight unit")
        val repsIdx = col("reps")
        val distIdx = col("distance")
        val distUnitIdx = col("distance unit")
        val timeIdx = col("time")
        val commentIdx = col("comment", "notes")

        if (dateIdx < 0 || exerciseIdx < 0) return emptyList()

        data class RawRow(
            val date: LocalDate,
            val exercise: String,
            val category: String,
            val weightKg: Double?,
            val reps: Int?,
            val distanceValue: Double?,
            val distanceUnit: DistanceUnit?,
            val durationSeconds: Int?,
            val comment: String,
        )

        val intermediate = mutableListOf<RawRow>()
        for (r in 1 until rows.size) {
            val row = rows[r]
            fun cell(idx: Int): String = if (idx in row.indices) row[idx].trim() else ""
            val date = runCatching { LocalDate.parse(cell(dateIdx)) }.getOrNull() ?: continue
            val exercise = cell(exerciseIdx).takeIf { it.isNotEmpty() } ?: continue
            val category = cell(categoryIdx).ifEmpty { "Full Body" }

            val rawWeightStr = when {
                weightIdx >= 0 -> cell(weightIdx)
                weightLbsLegacyIdx >= 0 -> cell(weightLbsLegacyIdx)
                else -> ""
            }
            val unitStr = if (weightLbsLegacyIdx >= 0 && weightIdx < 0) "lbs" else cell(weightUnitIdx)
            val parsedWeight = rawWeightStr.toDoubleOrNull()?.let { w ->
                if (unitStr.lowercase(Locale.ROOT).startsWith("lb")) NumberFormatters.lbsToKg(w) else w
            }
            val parsedReps = cell(repsIdx).toIntOrNull()
            val rawDist = cell(distIdx).toDoubleOrNull()
            val (normDist, normDistUnit) = if (rawDist != null) {
                val pair = DistanceUnit.normalizeExternal(rawDist, cell(distUnitIdx))
                pair.first to pair.second
            } else {
                null to null
            }
            val durationSec = NumberFormatters.parseDurationSeconds(cell(timeIdx))
            val comment = if (commentIdx in row.indices) row[commentIdx] else ""

            intermediate += RawRow(
                date = date,
                exercise = exercise,
                category = category,
                weightKg = parsedWeight,
                reps = parsedReps,
                distanceValue = normDist,
                distanceUnit = normDistUnit,
                durationSeconds = durationSec,
                comment = comment,
            )
        }

        // Determine per-exercise modality across the imported file so pure 0.0 kg rep exercises (e.g. Push ups)
        // become BODYWEIGHT_REPS, distance+time (including 0.0 m Farmer Walk) become DISTANCE_TIME, and pure timers become TIME.
        val typeByExercise = intermediate.groupBy { it.exercise.lowercase(Locale.ROOT) }
            .mapValues { (_, exRows) ->
                val anyDist = exRows.any { it.distanceValue != null }
                val anyTime = exRows.any { it.durationSeconds != null }
                val anyPositiveWeight = exRows.any { (it.weightKg ?: 0.0) > 0.0 }
                val anyReps = exRows.any { (it.reps ?: 0) > 0 }
                when {
                    anyDist -> ExerciseType.DISTANCE_TIME
                    anyTime && !anyReps && !anyPositiveWeight -> ExerciseType.TIME
                    anyReps && !anyPositiveWeight -> ExerciseType.BODYWEIGHT_REPS
                    else -> ExerciseType.WEIGHT_REPS
                }
            }

        return intermediate.map { item ->
            ParsedWorkoutCsvRow(
                date = item.date,
                exerciseName = item.exercise,
                categoryName = item.category,
                muscleGroup = MuscleGroup.fromCategoryName(item.category),
                inferredType = typeByExercise[item.exercise.lowercase(Locale.ROOT)] ?: ExerciseType.WEIGHT_REPS,
                weightKg = item.weightKg,
                reps = item.reps,
                distanceValue = item.distanceValue,
                distanceUnit = item.distanceUnit,
                durationSeconds = item.durationSeconds,
                comment = item.comment,
            )
        }
    }

    /** Export workout rows as 10-column RFC-4180 FitNotes CSV with quoted comments. */
    fun exportFitNotesWorkouts(rows: List<ParsedWorkoutCsvRow>): String {
        val table = ArrayList<List<String>>(rows.size + 1)
        table += FITNOTES_WORKOUTS_HEADER
        for (item in rows) {
            val includeWeight = item.inferredType == ExerciseType.WEIGHT_REPS ||
                item.inferredType == ExerciseType.BODYWEIGHT_REPS
            val weightCell = if (includeWeight && item.weightKg != null) {
                NumberFormatters.formatDecimal(item.weightKg, minDecimals = 1, maxDecimals = 2)
            } else {
                ""
            }
            val weightUnitCell = if (weightCell.isNotEmpty()) "kgs" else ""
            val repsCell = if (includeWeight && item.reps != null) item.reps.toString() else ""

            val distVal = item.distanceValue
            val includeDist = item.inferredType == ExerciseType.DISTANCE_TIME && distVal != null
            val distCell = if (includeDist) {
                NumberFormatters.formatDecimal(distVal, minDecimals = 1, maxDecimals = 2)
            } else {
                ""
            }
            val distUnitCell = if (includeDist) (item.distanceUnit ?: DistanceUnit.M).symbol else ""

            val durSec = item.durationSeconds
            val includeTime = (item.inferredType == ExerciseType.DISTANCE_TIME || item.inferredType == ExerciseType.TIME) &&
                durSec != null
            val timeCell = if (includeTime) NumberFormatters.formatDurationHms(durSec) else ""

            table += listOf(
                item.date.toString(),
                item.exerciseName,
                item.categoryName,
                weightCell,
                weightUnitCell,
                repsCell,
                distCell,
                distUnitCell,
                timeCell,
                item.comment,
            )
        }
        return CsvCodec.write(table, alwaysQuoteColumnIndices = setOf(9))
    }

    /**
     * Parse FitNotes BodyTracker CSV (`Date,Time,Measurement,Value,Unit,Comment`).
     *
     * Converts `lbs` -> `kg` and `in` -> `cm`, and selects the **earliest morning reading**
     * on dates with multiple weigh-ins or waist measurements.
     */
    fun parseFitNotesBodyTracker(csvContent: String): List<ParsedFitNotesBodyDay> {
        val rows = CsvCodec.parse(csvContent)
        if (rows.size < 2) return emptyList()
        val header = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        val dateIdx = header.indexOf("date")
        val timeIdx = header.indexOf("time")
        val measIdx = header.indexOf("measurement")
        val valIdx = header.indexOf("value")
        val unitIdx = header.indexOf("unit")
        val commentIdx = header.indexOf("comment")
        if (dateIdx < 0 || measIdx < 0 || valIdx < 0) return emptyList()

        data class TimedReading(
            val timeSortKey: LocalTime,
            val rawTime: String,
            val value: Double,
            val comment: String,
        )

        val weightsByDate = HashMap<LocalDate, MutableList<TimedReading>>()
        val waistsByDate = HashMap<LocalDate, MutableList<TimedReading>>()

        for (r in 1 until rows.size) {
            val row = rows[r]
            fun cell(idx: Int): String = if (idx in row.indices) row[idx].trim() else ""
            val date = runCatching { LocalDate.parse(cell(dateIdx)) }.getOrNull() ?: continue
            val rawTime = cell(timeIdx)
            val parsedTime = NumberFormatters.parseLocalTimeFlexible(rawTime) ?: LocalTime.MAX
            val measurement = cell(measIdx).lowercase(Locale.ROOT)
            val rawValue = cell(valIdx).toDoubleOrNull() ?: continue
            val unit = cell(unitIdx).lowercase(Locale.ROOT)
            val comment = if (commentIdx in row.indices) row[commentIdx].trim() else ""

            when {
                measurement == "bodyweight" || measurement == "body weight" || measurement == "weight" -> {
                    val kg = if (unit.startsWith("lb")) NumberFormatters.lbsToKg(rawValue) else rawValue
                    weightsByDate.getOrPut(date) { mutableListOf() } += TimedReading(parsedTime, rawTime, kg, comment)
                }
                measurement == "waist" -> {
                    val cm = if (unit == "in" || unit.startsWith("inch")) NumberFormatters.inchesToCm(rawValue) else rawValue
                    waistsByDate.getOrPut(date) { mutableListOf() } += TimedReading(parsedTime, rawTime, cm, comment)
                }
            }
        }

        val allDates = (weightsByDate.keys + waistsByDate.keys).sorted()
        return allDates.map { date ->
            val earliestWeight = weightsByDate[date]?.minByOrNull { it.timeSortKey }
            val earliestWaist = waistsByDate[date]?.minByOrNull { it.timeSortKey }
            val combinedNote = listOfNotNull(
                earliestWeight?.comment?.takeIf { it.isNotEmpty() },
                earliestWaist?.comment?.takeIf { it.isNotEmpty() && it != earliestWeight?.comment },
            ).joinToString(" · ")

            val primaryRawTime = earliestWeight?.rawTime?.takeIf { it.isNotEmpty() }
                ?: earliestWaist?.rawTime?.takeIf { it.isNotEmpty() }

            ParsedFitNotesBodyDay(
                date = date,
                weightKg = earliestWeight?.value,
                weightTimeHm = NumberFormatters.normalizeHm(primaryRawTime),
                weightRawHms = primaryRawTime,
                waistCm = earliestWaist?.value,
                notes = combinedNote,
            )
        }
    }

    /** Export daily body metrics to the 6-column FitNotes BodyTracker CSV schema. */
    fun exportFitNotesBodyTracker(days: List<ParsedFitNotesBodyDay>): String {
        val out = mutableListOf<List<String>>()
        out += FITNOTES_BODY_HEADER
        for (day in days.sortedBy { it.date }) {
            val timeHms = NumberFormatters.normalizeHms(day.weightRawHms ?: day.weightTimeHm, "08:00:00")
            if (day.weightKg != null) {
                out += listOf(
                    day.date.toString(),
                    timeHms,
                    "Bodyweight",
                    NumberFormatters.formatDecimal(day.weightKg, minDecimals = 1, maxDecimals = 2),
                    "kgs",
                    day.notes,
                )
            }
            if (day.waistCm != null) {
                out += listOf(
                    day.date.toString(),
                    timeHms,
                    "Waist",
                    NumberFormatters.formatDecimal(day.waistCm, minDecimals = 1, maxDecimals = 2),
                    "cm",
                    if (day.weightKg == null) day.notes else "",
                )
            }
        }
        return CsvCodec.write(out, alwaysQuoteColumnIndices = setOf(5))
    }

    /** Parse Day Templates CSV with target sets and min-max rep ranges. */
    fun parseTemplatesCsv(csvContent: String): List<ParsedTemplateCsvRow> {
        val rows = CsvCodec.parse(csvContent)
        if (rows.size < 2) return emptyList()
        val header = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        fun idx(name: String) = header.indexOf(name)

        val tNameIdx = idx("template")
        val tOrdIdx = idx("templateorder")
        val exIdx = idx("exercise")
        val catIdx = idx("category")
        val typeIdx = idx("exercisetype")
        val exOrdIdx = idx("exerciseorder")
        val setsIdx = idx("targetsets")
        val minIdx = idx("minreps")
        val maxIdx = idx("maxreps")
        val notesIdx = idx("notes")
        if (tNameIdx < 0 || exIdx < 0) return emptyList()

        return (1 until rows.size).mapNotNull { r ->
            val row = rows[r]
            fun cell(i: Int) = if (i in row.indices) row[i].trim() else ""
            val tName = cell(tNameIdx).takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val exName = cell(exIdx).takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val minR = cell(minIdx).toIntOrNull() ?: 8
            val maxR = cell(maxIdx).toIntOrNull() ?: minR.coerceAtLeast(12)
            ParsedTemplateCsvRow(
                templateName = tName,
                templateOrder = cell(tOrdIdx).toIntOrNull() ?: 0,
                exerciseName = exName,
                categoryName = cell(catIdx).ifEmpty { "Full Body" },
                exerciseType = ExerciseType.fromToken(cell(typeIdx)),
                exerciseOrder = cell(exOrdIdx).toIntOrNull() ?: (r - 1),
                targetSets = (cell(setsIdx).toIntOrNull() ?: 3).coerceAtLeast(1),
                repRangeMin = minR.coerceAtLeast(1),
                repRangeMax = maxR.coerceAtLeast(minR.coerceAtLeast(1)),
                notes = cell(notesIdx),
            )
        }
    }

    /** Export Day Templates CSV preserving order, target sets, and rep ranges. */
    fun exportTemplatesCsv(rows: List<ParsedTemplateCsvRow>): String {
        val table = mutableListOf(TEMPLATES_HEADER)
        for (item in rows) {
            table += listOf(
                item.templateName,
                item.templateOrder.toString(),
                item.exerciseName,
                item.categoryName,
                item.exerciseType.name,
                item.exerciseOrder.toString(),
                item.targetSets.toString(),
                item.repRangeMin.toString(),
                item.repRangeMax.toString(),
                item.notes,
            )
        }
        return CsvCodec.write(table)
    }

    /** Parse Exercises & Form Cues CSV. */
    fun parseExercisesCsv(csvContent: String): List<ParsedExerciseCsvRow> {
        val rows = CsvCodec.parse(csvContent)
        if (rows.size < 2) return emptyList()
        val header = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        val exIdx = header.indexOf("exercise")
        val catIdx = header.indexOf("category")
        val typeIdx = header.indexOf("exercisetype")
        val cuesIdx = header.indexOf("formcues")
        val archIdx = header.indexOf("archived")
        if (exIdx < 0) return emptyList()

        return (1 until rows.size).mapNotNull { r ->
            val row = rows[r]
            fun cell(i: Int) = if (i in row.indices) row[i].trim() else ""
            val name = cell(exIdx).takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            ParsedExerciseCsvRow(
                name = name,
                categoryName = cell(catIdx).ifEmpty { "Full Body" },
                exerciseType = ExerciseType.fromToken(cell(typeIdx)),
                formCues = if (cuesIdx in row.indices) row[cuesIdx] else "",
                isArchived = cell(archIdx).equals("true", ignoreCase = true) || cell(archIdx) == "1",
            )
        }
    }

    /** Export Exercises & Form Cues CSV. */
    fun exportExercisesCsv(rows: List<ParsedExerciseCsvRow>): String {
        val table = mutableListOf(EXERCISES_HEADER)
        for (item in rows) {
            table += listOf(
                item.name,
                item.categoryName,
                item.exerciseType.name,
                item.formCues,
                item.isArchived.toString(),
            )
        }
        return CsvCodec.write(table)
    }

    /** Parse combined Body & Sleep CSV. */
    fun parseBodySleepCsv(csvContent: String): List<ParsedBodySleepCsvRow> {
        val rows = CsvCodec.parse(csvContent)
        if (rows.size < 2) return emptyList()
        val header = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        fun idx(name: String) = header.indexOf(name)

        val dIdx = idx("date")
        val wIdx = idx("weightkg")
        val wtIdx = idx("weighttime")
        val waistIdx = idx("waistcm")
        val bNotesIdx = idx("bodynotes")
        val wSrcIdx = idx("weightsource")
        val sHoursIdx = idx("sleephours")
        val sStartIdx = idx("sleepstart")
        val sEndIdx = idx("sleepend")
        val sSrcIdx = idx("sleepsource")
        val sNotesIdx = idx("sleepnotes")
        if (dIdx < 0) return emptyList()

        return (1 until rows.size).mapNotNull { r ->
            val row = rows[r]
            fun cell(i: Int) = if (i in row.indices) row[i].trim() else ""
            val date = runCatching { LocalDate.parse(cell(dIdx)) }.getOrNull() ?: return@mapNotNull null
            val sleepHours = cell(sHoursIdx).toDoubleOrNull()
            val sleepSourceToken = cell(sSrcIdx)
            ParsedBodySleepCsvRow(
                date = date,
                weightKg = cell(wIdx).toDoubleOrNull(),
                weightTimeHm = NumberFormatters.normalizeHm(cell(wtIdx)),
                waistCm = cell(waistIdx).toDoubleOrNull(),
                bodyNotes = if (bNotesIdx in row.indices) row[bNotesIdx] else "",
                weightSource = WeightSource.fromToken(cell(wSrcIdx)),
                sleepHours = sleepHours,
                sleepStartHm = NumberFormatters.normalizeHm(cell(sStartIdx)),
                sleepEndHm = NumberFormatters.normalizeHm(cell(sEndIdx)),
                sleepSource = if (sleepHours != null || sleepSourceToken.isNotEmpty()) {
                    SleepSource.fromToken(sleepSourceToken)
                } else {
                    null
                },
                sleepNotes = if (sNotesIdx in row.indices) row[sNotesIdx] else "",
            )
        }
    }

    /** Export combined Body & Sleep CSV. */
    fun exportBodySleepCsv(rows: List<ParsedBodySleepCsvRow>): String {
        val table = mutableListOf(BODY_SLEEP_HEADER)
        for (item in rows.sortedBy { it.date }) {
            table += listOf(
                item.date.toString(),
                item.weightKg?.let { NumberFormatters.formatDecimal(it, maxDecimals = 2) }.orEmpty(),
                item.weightTimeHm.orEmpty(),
                item.waistCm?.let { NumberFormatters.formatDecimal(it, maxDecimals = 2) }.orEmpty(),
                item.bodyNotes,
                item.weightSource.name,
                item.sleepHours?.let { NumberFormatters.formatDecimal(it, maxDecimals = 2) }.orEmpty(),
                item.sleepStartHm.orEmpty(),
                item.sleepEndHm.orEmpty(),
                item.sleepSource?.name.orEmpty(),
                item.sleepNotes,
            )
        }
        return CsvCodec.write(table)
    }

    /** Parse App Config / Settings key-value CSV. */
    fun parseSettingsCsv(csvContent: String): Map<String, String> {
        val rows = CsvCodec.parse(csvContent)
        if (rows.size < 2) return emptyMap()
        val header = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        val kIdx = header.indexOf("settingkey")
        val vIdx = header.indexOf("settingvalue")
        if (kIdx < 0 || vIdx < 0) return emptyMap()
        return (1 until rows.size).mapNotNull { r ->
            val row = rows[r]
            val key = row.getOrNull(kIdx)?.trim().orEmpty()
            val value = row.getOrNull(vIdx).orEmpty()
            if (key.isEmpty()) null else key to value
        }.toMap()
    }

    /** Export App Config / Settings key-value CSV. */
    fun exportSettingsCsv(settings: Map<String, String>): String {
        val table = mutableListOf(SETTINGS_HEADER)
        for ((k, v) in settings.toSortedMap()) {
            table += listOf(k, v)
        }
        return CsvCodec.write(table)
    }

    /** Return the copyable sample catalog for the in-app CSV Format Guide. */
    fun formatGuideEntries(): List<CsvFormatGuideEntry> = listOf(
        CsvFormatGuideEntry(
            kind = CsvFormatKind.FITNOTES_WORKOUTS,
            summary = "10-column FitNotes workouts format. Supports fractional kg, lbs conversion, 0.0 kg bodyweight, km/m + H:MM:SS cardio, 0.0 m timed carries, and multi-line/emoji comments.",
            headerSignature = FITNOTES_WORKOUTS_HEADER.joinToString(","),
            sampleCsv = """
                Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time,Comment
                2025-06-23,Push ups,Chest,0.0,kgs,8,,,,""
                2025-06-23,Lat Pulldown,Back,31.75,kgs,12,,,,""
                2026-04-15,Running (Treadmill),Cardio,,,,1.87,km,0:13:00,"9 for 10 mins... calves hurting"
                2026-09-15,Farmer Walk,Cardio,,,,0.0,m,0:00:38,"27.5"
            """.trimIndent(),
        ),
        CsvFormatGuideEntry(
            kind = CsvFormatKind.FITNOTES_BODY_TRACKER,
            summary = "6-column FitNotes BodyTracker format (Bodyweight in kgs/lbs, Waist in cm/in). On days with multiple weigh-ins, the earliest morning HH:mm:ss reading wins.",
            headerSignature = FITNOTES_BODY_HEADER.joinToString(","),
            sampleCsv = """
                Date,Time,Measurement,Value,Unit,Comment
                2025-10-12,07:51:37,Bodyweight,99.12,kgs,"empty stomach, after washroom, no slippers"
                2025-10-14,09:31:58,Waist,98.0,cm,"morning relaxed"
            """.trimIndent(),
        ),
        CsvFormatGuideEntry(
            kind = CsvFormatKind.TEMPLATES,
            summary = "Day templates with target sets and min–max rep ranges (e.g. 3 × 8–12).",
            headerSignature = TEMPLATES_HEADER.joinToString(","),
            sampleCsv = """
                Template,TemplateOrder,Exercise,Category,ExerciseType,ExerciseOrder,TargetSets,MinReps,MaxReps,Notes
                Upper A,0,Barbell Bench Press,Chest,WEIGHT_REPS,0,3,6,8,Pause 1s on chest
                Upper A,0,Lat Pulldown,Back,WEIGHT_REPS,1,3,8,12,Full stretch at top
            """.trimIndent(),
        ),
        CsvFormatGuideEntry(
            kind = CsvFormatKind.EXERCISES,
            summary = "Exercise library definitions including modality, form cues, and archive flag.",
            headerSignature = EXERCISES_HEADER.joinToString(","),
            sampleCsv = """
                Exercise,Category,ExerciseType,FormCues,Archived
                Barbell Squat,Legs,WEIGHT_REPS,"Brace 360°, knees track over toes",false
                Farmer Walk,Cardio,DISTANCE_TIME,"Tall posture, neutral spine",false
            """.trimIndent(),
        ),
        CsvFormatGuideEntry(
            kind = CsvFormatKind.BODY_AND_SLEEP,
            summary = "Daily body check-ins and sleep entries (preserving SHEET/IMPORT/LOCAL weight provenance and AUTO/MANUAL sleep lock).",
            headerSignature = BODY_SLEEP_HEADER.joinToString(","),
            sampleCsv = """
                Date,WeightKg,WeightTime,WaistCm,BodyNotes,WeightSource,SleepHours,SleepStart,SleepEnd,SleepSource,SleepNotes
                2026-12-25,102,07:50,96.5,,SHEET,7.5,23:40,07:10,AUTO,
            """.trimIndent(),
        ),
        CsvFormatGuideEntry(
            kind = CsvFormatKind.APP_SETTINGS,
            summary = "Non-secret equipment and tracker configuration (custom barbell kg, active gym plates, sleep target, fall-asleep offset).",
            headerSignature = SETTINGS_HEADER.joinToString(","),
            sampleCsv = """
                SettingKey,SettingValue
                barbell_weight_kg,20.0
                available_plates_kg,"25,20,15,10,5,2.5,1.25"
                sleep_target_hours,7.5
                sleep_fall_asleep_offset_min,10
            """.trimIndent(),
        ),
    )
}
