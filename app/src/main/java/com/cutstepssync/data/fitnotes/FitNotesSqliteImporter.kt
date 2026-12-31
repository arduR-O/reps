package com.cutstepssync.data.fitnotes

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.cutstepssync.data.csv.FitNotesCsv
import com.cutstepssync.data.csv.FitNotesCsvRow
import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.domain.sleep.SleepInferenceEngine
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

data class ImportedExerciseSpec(
    val name: String,
    val category: String,
    val type: ExerciseType,
    val notes: String,
)

data class ImportedTemplateExerciseSpec(
    val exerciseName: String,
    val targetSets: Int,
    val targetReps: Int,
    val targetRepsMax: Int? = null,
    val supersetGroup: Int? = null,
)

data class ImportedTemplateSpec(
    val name: String,
    val exercises: List<ImportedTemplateExerciseSpec>,
)

data class FitNotesBackupData(
    val exercises: List<ImportedExerciseSpec>,
    val sets: List<FitNotesCsvRow>,
    val commentsCount: Int,
    val bodyMetrics: List<BodyMetricEntity>,
    val templates: List<ImportedTemplateSpec>,
    val defaultBarbellWeightKg: Double? = null,
)

data class SqliteImportSummary(
    val importedSets: Int,
    val skippedDuplicateSets: Int,
    val createdExercises: Int,
    val importedComments: Int,
    val importedBodyMetrics: Int,
    val importedTemplates: Int,
    val totalPrsFlagged: Int,
)

object FitNotesSqliteImporter {
    private const val LBS_TO_KG = 0.45359237
    private const val INCH_TO_CM = 2.54

    /**
     * Open a `.fitnotes` SQLite backup read-only and defensively extract exercises,
     * workout sets, comments, body measurements, and routines/templates via
     * `sqlite_master` and `PRAGMA table_info` introspection.
     */
    fun readBackup(file: File, zoneId: ZoneId = ZoneId.systemDefault()): FitNotesBackupData {
        require(file.exists() && file.length() > 0) { "Backup file is empty or unreadable." }

        val db = try {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: Exception) {
            throw IllegalArgumentException("Selected file is not a valid SQLite database.", e)
        }

        return db.use { sqlite ->
            val tables = listTables(sqlite)
            val categoriesById = readCategories(sqlite, tables)
            val commentsBundle = readComments(sqlite, tables, zoneId)
            val exercisesById = readExercises(sqlite, tables, categoriesById, commentsBundle.exerciseNotes)
            val sets = readTrainingLogs(sqlite, tables, exercisesById, commentsBundle.setComments, zoneId)
            val bodyMetrics = readBodyMetrics(sqlite, tables, commentsBundle.dayNotes, zoneId)
            val templates = readTemplates(sqlite, tables, exercisesById)
            val defaultBarbellKg = readDefaultBarbellWeightKg(sqlite, tables)

            require(sets.isNotEmpty() || bodyMetrics.isNotEmpty() || templates.isNotEmpty() || exercisesById.isNotEmpty()) {
                "No FitNotes workouts, body metrics, or routines found in this database."
            }

            val setsByExerciseName = sets.groupBy { it.exercise.lowercase(Locale.ROOT) }
            val resolvedExercises = buildList {
                val seen = mutableSetOf<String>()
                exercisesById.values.forEach { ex ->
                    val key = ex.name.lowercase(Locale.ROOT)
                    if (seen.add(key)) {
                        val exSets = setsByExerciseName[key].orEmpty()
                        val refinedType = if (exSets.isNotEmpty() && ex.typeInferredFallback) {
                            FitNotesCsv.inferExerciseType(exSets)
                        } else {
                            ex.type
                        }
                        add(
                            ImportedExerciseSpec(
                                name = ex.name,
                                category = ex.category,
                                type = refinedType,
                                notes = ex.notes,
                            ),
                        )
                    }
                }
                setsByExerciseName.forEach { (key, rows) ->
                    if (seen.add(key)) {
                        val first = rows.first()
                        add(
                            ImportedExerciseSpec(
                                name = first.exercise,
                                category = first.category,
                                type = FitNotesCsv.inferExerciseType(rows),
                                notes = "",
                            ),
                        )
                    }
                }
            }

            val commentsImported = sets.count { !it.comment.isNullOrBlank() } +
                bodyMetrics.count { !it.notes.isNullOrBlank() } +
                resolvedExercises.count { it.notes.isNotBlank() }

            FitNotesBackupData(
                exercises = resolvedExercises,
                sets = sets,
                commentsCount = commentsImported,
                bodyMetrics = bodyMetrics,
                templates = templates,
                defaultBarbellWeightKg = defaultBarbellKg,
            )
        }
    }

    private data class RawExerciseRow(
        val id: Long,
        val name: String,
        val category: String,
        val type: ExerciseType,
        val typeInferredFallback: Boolean,
        val notes: String,
    )

    private data class CommentsBundle(
        val setComments: Map<Long, List<String>>,
        val exerciseNotes: Map<Long, List<String>>,
        val dayNotes: Map<String, List<String>>,
    )

    private fun readCategories(db: SQLiteDatabase, tables: Map<String, String>): Map<Long, String> {
        val table = findTable(tables, "category", "categories", "muscle_group", "muscle_groups") ?: return emptyMap()
        val cols = tableColumns(db, table)
        val idCol = findCol(cols, "_id", "id", "category_id") ?: return emptyMap()
        val nameCol = findCol(cols, "name", "title", "category_name") ?: return emptyMap()

        val result = mutableMapOf<Long, String>()
        db.rawQuery("SELECT ${q(idCol)}, ${q(nameCol)} FROM ${q(table)}", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getLongOrNull(0) ?: continue
                val name = c.getStringOrNull(1)?.trim().orEmpty()
                if (name.isNotEmpty()) result[id] = name
            }
        }
        return result
    }

    private fun readComments(db: SQLiteDatabase, tables: Map<String, String>, zoneId: ZoneId): CommentsBundle {
        val table = findTable(tables, "comment", "comments", "training_log_comment", "workout_comment")
            ?: return CommentsBundle(emptyMap(), emptyMap(), emptyMap())
        val cols = tableColumns(db, table)
        val textCol = findCol(cols, "comment", "comment_text", "text", "note", "notes", "body")
            ?: return CommentsBundle(emptyMap(), emptyMap(), emptyMap())
        val ownerIdCol = findCol(cols, "owner_id", "training_log_id", "workout_id", "set_id", "log_id")
        val ownerTypeCol = findCol(cols, "owner_type_id", "owner_type", "type")
        val dateCol = findCol(cols, "date", "workout_date")

        val setComments = mutableMapOf<Long, MutableList<String>>()
        val exerciseNotes = mutableMapOf<Long, MutableList<String>>()
        val dayNotes = mutableMapOf<String, MutableList<String>>()

        val selectCols = listOfNotNull(textCol, ownerIdCol, ownerTypeCol, dateCol)
        db.rawQuery("SELECT ${selectCols.joinToString(",") { q(it) }} FROM ${q(table)}", null).use { c ->
            val textIdx = 0
            val ownerIdIdx = ownerIdCol?.let { selectCols.indexOf(it) } ?: -1
            val ownerTypeIdx = ownerTypeCol?.let { selectCols.indexOf(it) } ?: -1
            val dateIdx = dateCol?.let { selectCols.indexOf(it) } ?: -1

            while (c.moveToNext()) {
                val text = c.getStringOrNull(textIdx)?.trim().orEmpty()
                if (text.isEmpty()) continue
                val ownerId = if (ownerIdIdx >= 0) c.getLongOrNull(ownerIdIdx) else null
                val ownerTypeInt = if (ownerTypeIdx >= 0) c.getIntOrNull(ownerTypeIdx) else null
                val ownerTypeStr = if (ownerTypeIdx >= 0) c.getStringOrNull(ownerTypeIdx)?.lowercase(Locale.ROOT) else null
                val rawDate = if (dateIdx >= 0) c.getStringOrNull(dateIdx) else null

                when {
                    // FitNotes owner_type_id: 1 = set/training_log, 2 = exercise, 3 = workout day
                    ownerTypeInt == 2 || ownerTypeStr == "exercise" -> {
                        if (ownerId != null) exerciseNotes.getOrPut(ownerId) { mutableListOf() }.add(text)
                    }
                    ownerTypeInt == 3 || ownerTypeStr == "day" || ownerTypeStr == "date" -> {
                        val normalized = normalizeDate(rawDate, zoneId)
                        if (normalized != null) dayNotes.getOrPut(normalized) { mutableListOf() }.add(text)
                    }
                    ownerId != null -> {
                        setComments.getOrPut(ownerId) { mutableListOf() }.add(text)
                    }
                    rawDate != null -> {
                        val normalized = normalizeDate(rawDate, zoneId)
                        if (normalized != null) dayNotes.getOrPut(normalized) { mutableListOf() }.add(text)
                    }
                }
            }
        }
        return CommentsBundle(setComments, exerciseNotes, dayNotes)
    }

    private fun readExercises(
        db: SQLiteDatabase,
        tables: Map<String, String>,
        categoriesById: Map<Long, String>,
        exerciseComments: Map<Long, List<String>>,
    ): Map<Long, RawExerciseRow> {
        val table = findTable(tables, "exercise", "exercises") ?: return emptyMap()
        val cols = tableColumns(db, table)
        val idCol = findCol(cols, "_id", "id", "exercise_id") ?: return emptyMap()
        val nameCol = findCol(cols, "name", "title", "exercise_name") ?: return emptyMap()
        val catIdCol = findCol(cols, "category_id", "categoryid")
        val catNameCol = findCol(cols, "category", "category_name")
        val typeCol = findCol(cols, "exercise_type_id", "exercise_type", "type")
        val notesCol = findCol(cols, "notes", "description", "comment")

        val selectCols = listOfNotNull(idCol, nameCol, catIdCol, catNameCol, typeCol, notesCol)
        val result = mutableMapOf<Long, RawExerciseRow>()
        db.rawQuery("SELECT ${selectCols.joinToString(",") { q(it) }} FROM ${q(table)}", null).use { c ->
            val catIdIdx = catIdCol?.let { selectCols.indexOf(it) } ?: -1
            val catNameIdx = catNameCol?.let { selectCols.indexOf(it) } ?: -1
            val typeIdx = typeCol?.let { selectCols.indexOf(it) } ?: -1
            val notesIdx = notesCol?.let { selectCols.indexOf(it) } ?: -1

            while (c.moveToNext()) {
                val id = c.getLongOrNull(0) ?: continue
                val name = c.getStringOrNull(1)?.trim().orEmpty()
                if (name.isEmpty()) continue

                val category = (if (catIdIdx >= 0) c.getLongOrNull(catIdIdx)?.let(categoriesById::get) else null)
                    ?: (if (catNameIdx >= 0) c.getStringOrNull(catNameIdx)?.trim()?.takeIf { it.isNotEmpty() } else null)
                    ?: "Other"

                val (mappedType, fallback) = parseExerciseType(
                    rawInt = if (typeIdx >= 0) c.getIntOrNull(typeIdx) else null,
                    rawStr = if (typeIdx >= 0) c.getStringOrNull(typeIdx) else null,
                )

                val inlineNote = if (notesIdx >= 0) c.getStringOrNull(notesIdx)?.trim().orEmpty() else ""
                val extraNotes = exerciseComments[id].orEmpty()
                val combinedNotes = (listOf(inlineNote) + extraNotes)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString("\n")

                result[id] = RawExerciseRow(
                    id = id,
                    name = name,
                    category = category,
                    type = mappedType,
                    typeInferredFallback = fallback,
                    notes = combinedNotes,
                )
            }
        }
        return result
    }

    private fun readTrainingLogs(
        db: SQLiteDatabase,
        tables: Map<String, String>,
        exercisesById: Map<Long, RawExerciseRow>,
        setCommentsByLogId: Map<Long, List<String>>,
        zoneId: ZoneId,
    ): List<FitNotesCsvRow> {
        val table = findTable(tables, "training_log", "traininglog", "workout_log", "workout_sets", "sets")
            ?: return emptyList()
        val cols = tableColumns(db, table)
        val idCol = findCol(cols, "_id", "id")
        val exIdCol = findCol(cols, "exercise_id", "exerciseid")
        val exNameCol = findCol(cols, "exercise", "exercise_name")
        val catCol = findCol(cols, "category", "category_name")
        val dateCol = findCol(cols, "date", "workout_date", "timestamp") ?: return emptyList()

        val metricWeightCol = findCol(cols, "metric_weight", "weight_kg", "weightkg")
        val rawWeightCol = findCol(cols, "weight")
        val weightUnitCol = findCol(cols, "weight_unit", "unit")
        val isLbsCol = findCol(cols, "is_lbs", "use_lbs")
        val repsCol = findCol(cols, "reps", "repetitions")
        val distanceCol = findCol(cols, "distance", "metric_distance")
        val distanceUnitCol = findCol(cols, "distance_unit", "distanceunit")
        val distanceUnitIdCol = findCol(cols, "distance_unit_id")
        val durationCol = findCol(cols, "duration_seconds", "duration_sec", "durationsec", "duration", "time")
        val commentCol = findCol(cols, "comment", "notes", "note")
        val orderCol = findCol(cols, "set_order", "setorder", "order", "position")
        val loggedTimeCol = findCol(cols, "logged_time", "timestamp", "time_logged", "created_at")

        val selectCols = listOfNotNull(
            idCol, exIdCol, exNameCol, catCol, dateCol,
            metricWeightCol, rawWeightCol, weightUnitCol, isLbsCol,
            repsCol, distanceCol, distanceUnitCol, distanceUnitIdCol,
            durationCol, commentCol, orderCol, loggedTimeCol,
        ).distinct()

        fun idx(col: String?): Int = if (col == null) -1 else selectCols.indexOf(col)

        val orderClause = buildList {
            add("${q(dateCol)} ASC")
            if (orderCol != null) add("${q(orderCol)} ASC")
            if (idCol != null) add("${q(idCol)} ASC")
        }.joinToString(", ")

        val rows = mutableListOf<FitNotesCsvRow>()
        db.rawQuery(
            "SELECT ${selectCols.joinToString(",") { q(it) }} FROM ${q(table)} ORDER BY $orderClause",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val rawDateText = c.getFlexibleText(idx(dateCol))
                val dateStr = normalizeDate(
                    raw = rawDateText,
                    zoneId = zoneId,
                ) ?: continue
                val extractedLoggedTime = (if (idx(loggedTimeCol) >= 0) {
                    extractClockTimeHms(c.getFlexibleText(idx(loggedTimeCol)), zoneId)
                } else {
                    null
                }) ?: extractClockTimeHms(rawDateText, zoneId)

                val logId = if (idx(idCol) >= 0) c.getLongOrNull(idx(idCol)) else null
                val exId = if (idx(exIdCol) >= 0) c.getLongOrNull(idx(exIdCol)) else null
                val exRow = exId?.let(exercisesById::get)
                val exName = exRow?.name
                    ?: (if (idx(exNameCol) >= 0) c.getStringOrNull(idx(exNameCol))?.trim()?.takeIf { it.isNotEmpty() } else null)
                    ?: continue
                val category = exRow?.category
                    ?: (if (idx(catCol) >= 0) c.getStringOrNull(idx(catCol))?.trim()?.takeIf { it.isNotEmpty() } else null)
                    ?: "Other"

                val reps = if (idx(repsCol) >= 0) c.getIntOrNull(idx(repsCol))?.takeIf { it > 0 } else null
                val rawMetricWeight = if (idx(metricWeightCol) >= 0) c.getDoubleOrNull(idx(metricWeightCol)) else null
                val rawGenericWeight = if (idx(rawWeightCol) >= 0) c.getDoubleOrNull(idx(rawWeightCol)) else null
                val unitStr = if (idx(weightUnitCol) >= 0) c.getStringOrNull(idx(weightUnitCol))?.trim().orEmpty() else ""
                val isLbs = if (idx(isLbsCol) >= 0) c.getIntOrNull(idx(isLbsCol)) == 1 else false

                val weightKg = when {
                    rawMetricWeight != null -> round2(rawMetricWeight)
                    rawGenericWeight != null -> {
                        if (isLbs || unitStr.equals("lbs", ignoreCase = true) || unitStr.equals("lb", ignoreCase = true)) {
                            round2(rawGenericWeight * LBS_TO_KG)
                        } else {
                            round2(rawGenericWeight)
                        }
                    }
                    else -> null
                }

                val distance = if (idx(distanceCol) >= 0) c.getDoubleOrNull(idx(distanceCol)) else null
                val explicitDistUnit = if (idx(distanceUnitCol) >= 0) {
                    c.getStringOrNull(idx(distanceUnitCol))?.trim()?.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
                val distUnitId = if (idx(distanceUnitIdCol) >= 0) c.getIntOrNull(idx(distanceUnitIdCol)) else null
                val distanceUnit = explicitDistUnit ?: mapDistanceUnitId(distUnitId)

                val durationSec = if (idx(durationCol) >= 0) {
                    parseFlexibleDuration(c.getFlexibleText(idx(durationCol)))?.takeIf { it > 0 }
                } else {
                    null
                }

                // FitNotes stores 0.0 weight/distance defaults on cardio, timed, or strength rows; clean up empty dimensions
                val isTimedExercise = exRow?.type == ExerciseType.TIME
                val isCardioRow = (reps == null) && (durationSec != null || (distance != null && distanceUnit != null))
                val cleanedWeight = if (isCardioRow && (weightKg == null || weightKg == 0.0)) null else weightKg
                val cleanedDistance = if ((!isCardioRow || isTimedExercise || distanceUnit == null) && (distance == null || distance <= 0.0)) null else distance
                val cleanedDistUnit = if (cleanedDistance != null) distanceUnit else null

                val inlineComment = if (idx(commentCol) >= 0) c.getStringOrNull(idx(commentCol))?.trim().orEmpty() else ""
                val linkedComments = logId?.let(setCommentsByLogId::get).orEmpty()
                val mergedComment = (listOf(inlineComment) + linkedComments)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString("\n")
                    .takeIf { it.isNotEmpty() }

                if (cleanedWeight == null && reps == null && cleanedDistance == null && durationSec == null) {
                    continue
                }

                rows.add(
                    FitNotesCsvRow(
                        date = dateStr,
                        exercise = exName,
                        category = category,
                        weightKg = cleanedWeight,
                        reps = reps,
                        distance = cleanedDistance,
                        distanceUnit = cleanedDistUnit,
                        durationSec = durationSec,
                        comment = mergedComment,
                        loggedTime = extractedLoggedTime,
                    ),
                )
            }
        }
        return rows
    }

    private fun readBodyMetrics(
        db: SQLiteDatabase,
        tables: Map<String, String>,
        dayNotes: Map<String, List<String>>,
        zoneId: ZoneId,
    ): List<BodyMetricEntity> {
        val byDate = mutableMapOf<String, BodyMetricAccumulator>()

        // Path 1: Two-table FitNotes body tracker (Measurement + MeasurementRecord)
        val typeTable = findTable(
            tables,
            "measurement",
            "measurements",
            "body_measurement_type",
            "measurement_type",
            "tracker_type",
        )
        val recordTable = findTable(
            tables,
            "measurement_record",
            "measurementrecord",
            "body_measurement_entry",
            "measurement_entry",
            "tracker_record",
        )

        if (typeTable != null && recordTable != null) {
            val unitsById = mutableMapOf<Long, String>()
            val unitTable = findTable(tables, "measurementunit", "measurement_unit", "measurement_units")
            if (unitTable != null) {
                val uCols = tableColumns(db, unitTable)
                val uIdCol = findCol(uCols, "_id", "id")
                val uShortCol = findCol(uCols, "short_name", "name", "unit")
                if (uIdCol != null && uShortCol != null) {
                    db.rawQuery("SELECT ${q(uIdCol)}, ${q(uShortCol)} FROM ${q(unitTable)}", null).use { c ->
                        while (c.moveToNext()) {
                            val id = c.getLongOrNull(0) ?: continue
                            val short = c.getStringOrNull(1)?.trim().orEmpty()
                            if (short.isNotEmpty()) unitsById[id] = short
                        }
                    }
                }
            }

            val typeCols = tableColumns(db, typeTable)
            val tIdCol = findCol(typeCols, "_id", "id", "measurement_id")
            val tNameCol = findCol(typeCols, "name", "title")
            val tUnitCol = findCol(typeCols, "unit", "unit_name", "units")
            val tUnitIdCol = findCol(typeCols, "unit_id")

            val typesById = mutableMapOf<Long, Pair<String, String>>()
            if (tIdCol != null && tNameCol != null) {
                val sel = listOfNotNull(tIdCol, tNameCol, tUnitCol, tUnitIdCol)
                db.rawQuery("SELECT ${sel.joinToString(",") { q(it) }} FROM ${q(typeTable)}", null).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLongOrNull(0) ?: continue
                        val name = c.getStringOrNull(1)?.trim().orEmpty()
                        var nextCol = 2
                        val rawUnit = if (tUnitCol != null) c.getStringOrNull(nextCol++)?.trim().orEmpty() else ""
                        val unitFromId = if (tUnitIdCol != null) c.getLongOrNull(nextCol)?.let { unitsById[it] }.orEmpty() else ""
                        val unit = rawUnit.ifEmpty { unitFromId }
                        if (name.isNotEmpty()) typesById[id] = name to unit
                    }
                }
            }

            val recCols = tableColumns(db, recordTable)
            val rTypeCol = findCol(recCols, "measurement_id", "measurement_type_id", "type_id")
            val rDateCol = findCol(recCols, "date", "timestamp", "recorded_at")
            val rValCol = findCol(recCols, "value", "amount", "measurement")
            val rTimeCol = findCol(recCols, "time", "recorded_time")
            val rNoteCol = findCol(recCols, "comment", "notes", "note")

            if (rTypeCol != null && rDateCol != null && rValCol != null) {
                val sel = listOfNotNull(rTypeCol, rDateCol, rValCol, rTimeCol, rNoteCol)
                val timeColPos = if (rTimeCol != null) sel.indexOf(rTimeCol) else -1
                val noteColPos = if (rNoteCol != null) sel.indexOf(rNoteCol) else -1
                db.rawQuery("SELECT ${sel.joinToString(",") { q(it) }} FROM ${q(recordTable)}", null).use { c ->
                    while (c.moveToNext()) {
                        val typeId = c.getLongOrNull(0) ?: continue
                        val (typeName, unit) = typesById[typeId] ?: continue
                        val date = normalizeDate(c.getFlexibleText(1), zoneId) ?: continue
                        val value = c.getDoubleOrNull(2) ?: continue
                        val timeMin = if (timeColPos >= 0) {
                            c.getStringOrNull(timeColPos)?.let(SleepInferenceEngine::parseMinutesOfDay)
                        } else {
                            null
                        }
                        val note = if (noteColPos >= 0) c.getStringOrNull(noteColPos)?.trim().orEmpty() else ""

                        val lowerName = typeName.lowercase(Locale.ROOT)
                        val lowerUnit = unit.lowercase(Locale.ROOT)
                        var matched = false
                        when {
                            lowerName.contains("weight") && !lowerName.contains("lift") -> {
                                matched = true
                                val kg = if (lowerUnit.contains("lb")) round2(value * LBS_TO_KG) else round2(value)
                                if (kg.isFinite() && kg in 20.0..350.0) {
                                    val acc = byDate.getOrPut(date) { BodyMetricAccumulator(date) }
                                    val existingTime = acc.weightTimeMinutes
                                    val shouldReplace = acc.weightKg == null ||
                                        (timeMin != null && (existingTime == null || timeMin < existingTime))
                                    if (shouldReplace) {
                                        acc.weightKg = kg
                                        acc.weightTimeMinutes = timeMin
                                    }
                                }
                            }
                            lowerName.contains("waist") -> {
                                matched = true
                                val cm = if (lowerUnit.contains("in")) round2(value * INCH_TO_CM) else round2(value)
                                if (cm.isFinite() && cm in 30.0..300.0) {
                                    val acc = byDate.getOrPut(date) { BodyMetricAccumulator(date) }
                                    val existingTime = acc.waistTimeMinutes
                                    val shouldReplace = acc.waistCm == null ||
                                        (timeMin != null && (existingTime == null || timeMin < existingTime))
                                    if (shouldReplace) {
                                        acc.waistCm = cm
                                        acc.waistTimeMinutes = timeMin
                                    }
                                }
                            }
                            lowerName.contains("sleep") -> {
                                matched = true
                                val hrs = round2(value)
                                if (hrs.isFinite() && hrs in 0.1..24.0) {
                                    byDate.getOrPut(date) { BodyMetricAccumulator(date) }.sleepHours = hrs
                                }
                            }
                        }
                        if (matched && note.isNotEmpty()) {
                            byDate.getOrPut(date) { BodyMetricAccumulator(date) }.notes.add(note)
                        }
                    }
                }
            }
        }

        // Path 2: Single-table body metrics / tracker schema
        val flatTable = findTable(tables, "body_metrics", "body_tracker", "body_measurements")
        if (flatTable != null) {
            val cols = tableColumns(db, flatTable)
            val dateCol = findCol(cols, "date", "timestamp")
            val weightCol = findCol(cols, "weight_kg", "weightkg", "weight")
            val waistCol = findCol(cols, "waist_cm", "waistcm", "waist")
            val sleepCol = findCol(cols, "sleep_hours", "sleephours", "sleep")
            val sleepStartCol = findCol(cols, "sleep_start_minutes", "sleepstartminutes")
            val sleepEndCol = findCol(cols, "sleep_end_minutes", "sleependminutes")
            val sleepSourceCol = findCol(cols, "sleep_source", "sleepsource")
            val weightTimeCol = findCol(cols, "weight_time_minutes", "weighttimeminutes")
            val waistTimeCol = findCol(cols, "waist_time_minutes", "waisttimeminutes")
            val caloriesCol = findCol(cols, "calories_kcal", "calorieskcal", "calories", "kcal")
            val proteinCol = findCol(cols, "protein_grams", "proteingrams", "protein")
            val notesCol = findCol(cols, "notes", "comment")
            if (dateCol != null) {
                val sel = listOfNotNull(
                    dateCol, weightCol, waistCol, sleepCol,
                    sleepStartCol, sleepEndCol, sleepSourceCol, weightTimeCol, waistTimeCol,
                    caloriesCol, proteinCol, notesCol,
                ).distinct()
                fun idx(cName: String?): Int = if (cName == null) -1 else sel.indexOf(cName)
                db.rawQuery("SELECT ${sel.joinToString(",") { q(it) }} FROM ${q(flatTable)}", null).use { c ->
                    while (c.moveToNext()) {
                        val date = normalizeDate(c.getFlexibleText(idx(dateCol)), zoneId) ?: continue
                        val acc = byDate.getOrPut(date) { BodyMetricAccumulator(date) }
                        if (idx(weightCol) >= 0) c.getDoubleOrNull(idx(weightCol))?.let {
                            val kg = round2(it)
                            if (kg.isFinite() && kg in 20.0..350.0) acc.weightKg = kg
                        }
                        if (idx(waistCol) >= 0) c.getDoubleOrNull(idx(waistCol))?.let {
                            val cm = round2(it)
                            if (cm.isFinite() && cm in 30.0..300.0) acc.waistCm = cm
                        }
                        if (idx(sleepCol) >= 0) c.getDoubleOrNull(idx(sleepCol))?.let {
                            val hrs = round2(it)
                            if (hrs.isFinite() && hrs in 0.1..24.0) acc.sleepHours = hrs
                        }
                        val startMin = if (idx(sleepStartCol) >= 0) c.getIntOrNull(idx(sleepStartCol))?.takeIf { it in 0..1439 } else null
                        val endMin = if (idx(sleepEndCol) >= 0) c.getIntOrNull(idx(sleepEndCol))?.takeIf { it in 0..1439 } else null
                        if (startMin != null && endMin != null) {
                            acc.sleepStartMinutes = startMin
                            acc.sleepEndMinutes = endMin
                        }
                        if (idx(sleepSourceCol) >= 0) {
                            c.getStringOrNull(idx(sleepSourceCol))?.trim()?.uppercase(Locale.ROOT)?.let { src ->
                                if (src == "AUTO" || src == "MANUAL") acc.sleepSource = src
                            }
                        }
                        if (idx(weightTimeCol) >= 0) {
                            c.getIntOrNull(idx(weightTimeCol))?.takeIf { it in 0..1439 }?.let { acc.weightTimeMinutes = it }
                        }
                        if (idx(waistTimeCol) >= 0) {
                            c.getIntOrNull(idx(waistTimeCol))?.takeIf { it in 0..1439 }?.let { acc.waistTimeMinutes = it }
                        }
                        if (idx(caloriesCol) >= 0) {
                            c.getIntOrNull(idx(caloriesCol))?.takeIf { it in 0..20000 }?.let { acc.caloriesKcal = it }
                        }
                        if (idx(proteinCol) >= 0) {
                            c.getDoubleOrNull(idx(proteinCol))?.let {
                                val g = round2(it)
                                if (g.isFinite() && g in 0.0..600.0) acc.proteinGrams = g
                            }
                        }
                        if (idx(notesCol) >= 0) {
                            c.getStringOrNull(idx(notesCol))?.trim()?.takeIf { it.isNotEmpty() }?.let(acc.notes::add)
                        }
                    }
                }
            }
        }

        dayNotes.forEach { (date, notes) ->
            if (date in byDate) {
                byDate.getValue(date).notes.addAll(notes)
            }
        }

        return byDate.values
            .filter {
                it.weightKg != null ||
                    it.waistCm != null ||
                    it.sleepHours != null ||
                    it.caloriesKcal != null ||
                    it.proteinGrams != null ||
                    it.notes.isNotEmpty()
            }
            .sortedBy { it.date }
            .map { acc ->
                BodyMetricEntity(
                    date = acc.date,
                    weightKg = acc.weightKg,
                    waistCm = acc.waistCm,
                    sleepHours = acc.sleepHours,
                    notes = acc.notes.distinct().joinToString("\n").takeIf { it.isNotBlank() },
                    sleepStartMinutes = acc.sleepStartMinutes,
                    sleepEndMinutes = acc.sleepEndMinutes,
                    sleepSource = acc.sleepSource,
                    weightTimeMinutes = acc.weightTimeMinutes,
                    waistTimeMinutes = acc.waistTimeMinutes,
                    caloriesKcal = acc.caloriesKcal,
                    proteinGrams = acc.proteinGrams,
                )
            }
    }

    private fun readDefaultBarbellWeightKg(
        db: SQLiteDatabase,
        tables: Map<String, String>,
    ): Double? {
        val barbellTable = findTable(tables, "barbell", "barbells") ?: return null
        val cols = tableColumns(db, barbellTable)
        val weightCol = findCol(cols, "weight") ?: return null
        val unitCol = findCol(cols, "unit")
        val exerciseIdCol = findCol(cols, "exercise_id")
        val sel = listOfNotNull(weightCol, unitCol, exerciseIdCol)
        db.rawQuery("SELECT ${sel.joinToString(",") { q(it) }} FROM ${q(barbellTable)}", null).use { c ->
            while (c.moveToNext()) {
                val w = c.getDoubleOrNull(0) ?: continue
                var col = 1
                val unit = if (unitCol != null) c.getIntOrNull(col++) ?: 0 else 0
                val exId = if (exerciseIdCol != null) c.getLongOrNull(col) ?: 0L else 0L
                if (unit == 0 && exId == 0L && w in 5.0..50.0) {
                    return round2(w)
                }
            }
        }
        return null
    }

    private fun readTemplates(
        db: SQLiteDatabase,
        tables: Map<String, String>,
        exercisesById: Map<Long, RawExerciseRow>,
    ): List<ImportedTemplateSpec> {
        val routineTable = findTable(tables, "routine", "routines", "templates")
        val routineDayTable = findTable(tables, "routine_workout", "routineworkout", "routine_day", "routine_section")
        val routineExTable = findTable(
            tables,
            "routine_workout_exercise",
            "routineworkoutexercise",
            "routine_section_exercise",
            "routinesectionexercise",
            "routine_day_exercise",
            "routine_exercise",
            "template_exercises",
        ) ?: return emptyList()

        val routinesById = mutableMapOf<Long, String>()
        if (routineTable != null) {
            val cols = tableColumns(db, routineTable)
            val idCol = findCol(cols, "_id", "id")
            val nameCol = findCol(cols, "name", "title")
            if (idCol != null && nameCol != null) {
                db.rawQuery("SELECT ${q(idCol)}, ${q(nameCol)} FROM ${q(routineTable)}", null).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLongOrNull(0) ?: continue
                        val name = c.getStringOrNull(1)?.trim().orEmpty()
                        if (name.isNotEmpty()) routinesById[id] = name
                    }
                }
            }
        }

        // Map dayId -> display template name
        val dayNamesById = mutableMapOf<Long, String>()
        if (routineDayTable != null) {
            val cols = tableColumns(db, routineDayTable)
            val idCol = findCol(cols, "_id", "id")
            val routineIdCol = findCol(cols, "routine_id", "routineid")
            val nameCol = findCol(cols, "name", "title")
            if (idCol != null && nameCol != null) {
                val sel = listOfNotNull(idCol, nameCol, routineIdCol)
                db.rawQuery("SELECT ${sel.joinToString(",") { q(it) }} FROM ${q(routineDayTable)}", null).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLongOrNull(0) ?: continue
                        val dayName = c.getStringOrNull(1)?.trim().orEmpty()
                        val parentName = if (routineIdCol != null) {
                            c.getLongOrNull(2)?.let(routinesById::get)
                        } else {
                            null
                        }
                        val fullName = when {
                            dayName.isNotEmpty() && !parentName.isNullOrBlank() &&
                                !dayName.equals(parentName, ignoreCase = true) -> "$parentName - $dayName"
                            dayName.isNotEmpty() -> dayName
                            !parentName.isNullOrBlank() -> parentName
                            else -> continue
                        }
                        dayNamesById[id] = fullName
                    }
                }
            }
        }

        val exCols = tableColumns(db, routineExTable)
        val ownerCol = findCol(
            exCols,
            "routine_workout_id",
            "routine_day_id",
            "routine_section_id",
            "routine_id",
            "template_id",
            "templateid",
        ) ?: return emptyList()
        val exIdCol = findCol(exCols, "exercise_id", "exerciseid") ?: return emptyList()
        val sortCol = findCol(exCols, "sort_order", "sortorder", "position", "order")
        val setsCol = findCol(exCols, "sets", "target_sets", "targetsets", "set_count")
        val repsCol = findCol(exCols, "reps", "target_reps", "targetreps")
        val repsMaxCol = findCol(exCols, "target_reps_max", "targetrepsmax", "reps_max", "max_reps")
        val supersetCol = findCol(exCols, "superset_group", "supersetgroup", "superset")

        val sel = listOfNotNull(ownerCol, exIdCol, sortCol, setsCol, repsCol, repsMaxCol, supersetCol).distinct()
        fun idx(col: String?): Int = if (col == null) -1 else sel.indexOf(col)
        val orderBy = if (sortCol != null) "${q(ownerCol)} ASC, ${q(sortCol)} ASC" else "${q(ownerCol)} ASC"

        val grouped = linkedMapOf<Long, MutableList<ImportedTemplateExerciseSpec>>()
        db.rawQuery("SELECT ${sel.joinToString(",") { q(it) }} FROM ${q(routineExTable)} ORDER BY $orderBy", null).use { c ->
            while (c.moveToNext()) {
                val ownerId = c.getLongOrNull(idx(ownerCol)) ?: continue
                val exId = c.getLongOrNull(idx(exIdCol)) ?: continue
                val exName = exercisesById[exId]?.name ?: continue
                val targetSets = (if (idx(setsCol) >= 0) c.getIntOrNull(idx(setsCol)) else null)?.coerceIn(1, 20) ?: 3
                val targetReps = (if (idx(repsCol) >= 0) c.getIntOrNull(idx(repsCol)) else null)?.coerceIn(1, 100) ?: 8
                val targetRepsMax = (if (idx(repsMaxCol) >= 0) c.getIntOrNull(idx(repsMaxCol)) else null)
                    ?.coerceIn(1, 100)
                    ?.takeIf { it > targetReps }
                val supersetGroup = (if (idx(supersetCol) >= 0) c.getIntOrNull(idx(supersetCol)) else null)
                    ?.takeIf { it in 1..3 }
                val list = grouped.getOrPut(ownerId) { mutableListOf() }
                if (list.none { it.exerciseName.equals(exName, ignoreCase = true) }) {
                    list.add(ImportedTemplateExerciseSpec(exName, targetSets, targetReps, targetRepsMax, supersetGroup))
                }
            }
        }

        val ownerLower = ownerCol.lowercase(Locale.ROOT)
        val ownerIsRoutineLevel = ownerLower == "routine_id" || ownerLower == "template_id" || ownerLower == "templateid"
        val nameSource = when {
            ownerIsRoutineLevel && routinesById.isNotEmpty() -> routinesById
            dayNamesById.isNotEmpty() -> dayNamesById
            else -> routinesById
        }
        return grouped.entries.mapNotNull { (ownerId, items) ->
            if (items.isEmpty()) return@mapNotNull null
            val templateName = nameSource[ownerId] ?: "Routine $ownerId"
            ImportedTemplateSpec(name = templateName, exercises = items)
        }
    }

    private class BodyMetricAccumulator(
        val date: String,
        var weightKg: Double? = null,
        var waistCm: Double? = null,
        var sleepHours: Double? = null,
        var sleepStartMinutes: Int? = null,
        var sleepEndMinutes: Int? = null,
        var sleepSource: String = "MANUAL",
        var weightTimeMinutes: Int? = null,
        var waistTimeMinutes: Int? = null,
        var caloriesKcal: Int? = null,
        var proteinGrams: Double? = null,
        val notes: MutableList<String> = mutableListOf(),
    )

    private fun listTables(db: SQLiteDatabase): Map<String, String> {
        val map = mutableMapOf<String, String>()
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
            while (c.moveToNext()) {
                val name = c.getStringOrNull(0) ?: continue
                map[name.lowercase(Locale.ROOT)] = name
            }
        }
        return map
    }

    private fun tableColumns(db: SQLiteDatabase, table: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        db.rawQuery("PRAGMA table_info(${q(table)})", null).use { c ->
            val nameIdx = c.getColumnIndex("name")
            while (c.moveToNext()) {
                val colName = if (nameIdx >= 0) c.getStringOrNull(nameIdx) else null
                if (!colName.isNullOrBlank()) {
                    map[colName.lowercase(Locale.ROOT)] = colName
                }
            }
        }
        return map
    }

    private fun findTable(tables: Map<String, String>, vararg candidates: String): String? =
        candidates.firstNotNullOfOrNull { tables[it.lowercase(Locale.ROOT)] }

    private fun findCol(cols: Map<String, String>, vararg candidates: String): String? =
        candidates.firstNotNullOfOrNull { cols[it.lowercase(Locale.ROOT)] }

    private fun q(ident: String): String = "\"${ident.replace("\"", "\"\"")}\""

    private fun parseExerciseType(rawInt: Int?, rawStr: String?): Pair<ExerciseType, Boolean> {
        val normalizedStr = rawStr?.trim()?.uppercase(Locale.ROOT).orEmpty()
        return when {
            normalizedStr == "DISTANCE_TIME" || normalizedStr.contains("CARDIO") -> ExerciseType.DISTANCE_TIME to false
            normalizedStr == "TIME" -> ExerciseType.TIME to false
            normalizedStr == "BODYWEIGHT_REPS" || normalizedStr.contains("BODYWEIGHT") -> ExerciseType.BODYWEIGHT_REPS to false
            normalizedStr == "WEIGHT_REPS" -> ExerciseType.WEIGHT_REPS to false
            rawInt == 1 -> ExerciseType.DISTANCE_TIME to true
            rawInt == 2 -> ExerciseType.TIME to true
            rawInt == 3 -> ExerciseType.BODYWEIGHT_REPS to true
            rawInt == 0 -> ExerciseType.WEIGHT_REPS to true
            else -> ExerciseType.WEIGHT_REPS to true
        }
    }

    private fun mapDistanceUnitId(unitId: Int?): String? = when (unitId) {
        0 -> "m"
        1 -> "km"
        2 -> "mi"
        3 -> "ft"
        4 -> "yd"
        else -> null
    }

    private fun normalizeDate(raw: String?, zoneId: ZoneId): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed.length >= 10 && trimmed[4] == '-' && trimmed[7] == '-') {
            val candidate = trimmed.substring(0, 10)
            if (runCatching { LocalDate.parse(candidate) }.isSuccess) return candidate
        }
        val asLong = trimmed.toLongOrNull() ?: return null
        val epochMillis = when {
            asLong > 10_000_000_000L -> asLong
            asLong > 100_000_000L -> asLong * 1000L
            else -> return null
        }
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate().toString()
    }

    private fun extractClockTimeHms(raw: String?, zoneId: ZoneId): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val match = Regex("(?:T|\\s)(\\d{1,2}):(\\d{2})(?::(\\d{2}))?").find(trimmed)
        if (match != null) {
            val h = match.groupValues[1].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
            val m = match.groupValues[2].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
            val s = match.groupValues[3].toIntOrNull()?.takeIf { it in 0..59 } ?: 0
            if (h == 0 && m == 0 && s == 0) return null
            return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
        }
        val asLong = trimmed.toLongOrNull() ?: return null
        val epochMillis = when {
            asLong > 10_000_000_000L -> asLong
            asLong > 100_000_000L -> asLong * 1000L
            else -> return null
        }
        val t = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalTime()
        if (t.hour == 0 && t.minute == 0 && t.second == 0) return null
        return String.format(Locale.US, "%02d:%02d:%02d", t.hour, t.minute, t.second)
    }

    private fun parseFlexibleDuration(raw: String?): Int? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (':' in trimmed) return FitNotesCsv.parseDurationSeconds(trimmed)
        return trimmed.toDoubleOrNull()?.takeIf { it.isFinite() }?.roundToInt()?.takeIf { it >= 0 }
    }

    private fun round2(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    private fun Cursor.getStringOrNull(index: Int): String? =
        if (index < 0 || isNull(index)) null else getString(index)

    private fun Cursor.getLongOrNull(index: Int): Long? =
        if (index < 0 || isNull(index)) null else getLong(index)

    private fun Cursor.getIntOrNull(index: Int): Int? =
        if (index < 0 || isNull(index)) null else getInt(index)

    private fun Cursor.getDoubleOrNull(index: Int): Double? =
        if (index < 0 || isNull(index)) null else getDouble(index).takeIf { it.isFinite() }

    private fun Cursor.getFlexibleText(index: Int): String? {
        if (index < 0 || isNull(index)) return null
        return when (getType(index)) {
            Cursor.FIELD_TYPE_INTEGER -> getLong(index).toString()
            Cursor.FIELD_TYPE_FLOAT -> getDouble(index).toString()
            Cursor.FIELD_TYPE_STRING -> getString(index)
            else -> null
        }
    }
}
