package app.reps.data.fitnotes

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.withTransaction
import app.reps.data.SettingsKeys
import app.reps.data.db.AppSettingEntity
import app.reps.data.db.DayTemplateEntity
import app.reps.data.db.DayTemplateItemEntity
import app.reps.data.db.ExerciseEntity
import app.reps.data.db.RepsDatabase
import app.reps.data.db.WorkoutDaySlotEntity
import app.reps.data.db.WorkoutSetEntity
import app.reps.domain.model.DistanceUnit
import app.reps.domain.model.ExerciseType
import app.reps.domain.model.MuscleGroup
import app.reps.domain.model.NumberFormatters
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import java.util.UUID

/** Summarize counts returned after importing a `.fitnotes` SQLite backup. */
data class FitNotesSqliteImportSummary(
    val exercisesImported: Int,
    val setsImported: Int,
    val setsSkippedDuplicate: Int,
    val bodyDaysImported: Int,
    val templatesImported: Int,
    val defaultBarbellKgApplied: Double?,
)

/**
 * Import `.fitnotes` Android SQLite backup files directly into Room.
 *
 * Copies SAF URIs to `cacheDir` (cleaning temp files in `finally`), opens
 * read-only, introspects `sqlite_master` and `PRAGMA table_info`, and imports
 * workouts, polymorphic `Comment` rows, body measurements (picking the earliest
 * morning weigh-in), routines, and default kg `Barbell` weight atomically.
 */
class FitNotesSqliteImporter(
    private val context: Context,
    private val database: RepsDatabase,
    private val recalculateAllPrsInTransaction: suspend () -> Unit,
) {
    /** Import a `.fitnotes` SQLite backup from an `OpenDocument` SAF [uri]. */
    suspend fun importFromUri(uri: Uri): FitNotesSqliteImportSummary {
        val tempFile = File(context.cacheDir, "fitnotes_import_${UUID.randomUUID()}.db")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: error("Could not read selected .fitnotes file.")
            return importFromFile(tempFile)
        } finally {
            deleteSqliteTempFamily(tempFile)
        }
    }

    /** Import a `.fitnotes` SQLite backup directly from [sqliteFile]. */
    suspend fun importFromFile(sqliteFile: File): FitNotesSqliteImportSummary {
        require(sqliteFile.exists() && sqliteFile.length() > 0L) { "Empty or missing .fitnotes backup file." }

        return SQLiteDatabase.openDatabase(
            sqliteFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        ).use { extDb ->
            val tablesByLower = readTableNames(extDb)
            require("training_log" in tablesByLower || "exercise" in tablesByLower || "measurementrecord" in tablesByLower) {
                "Selected file is not a valid FitNotes SQLite backup."
            }

            val categoriesById = HashMap<Long, String>()
            tablesByLower["category"]?.let { table ->
                val cols = readColumns(extDb, table)
                val idCol = pickCol(cols, "_id", "id")
                val nameCol = pickCol(cols, "name", "category_name")
                if (idCol != null && nameCol != null) {
                    extDb.rawQuery("SELECT `$idCol`, `$nameCol` FROM `$table`", null).use { c ->
                        while (c.moveToNext()) {
                            categoriesById[c.getLong(0)] = c.getStringOrEmpty(1).ifBlank { "Full Body" }
                        }
                    }
                }
            }

            // FitNotes stores comments in polymorphic Comment(owner_type_id: 1=training_log, 2=MeasurementRecord)
            val setComments = HashMap<Long, String>()
            val measurementComments = HashMap<Long, String>()
            tablesByLower["comment"]?.let { table ->
                val cols = readColumns(extDb, table)
                val ownerTypeCol = pickCol(cols, "owner_type_id", "owner_type")
                val ownerIdCol = pickCol(cols, "owner_id")
                val textCol = pickCol(cols, "comment", "comment_text", "notes")
                if (ownerTypeCol != null && ownerIdCol != null && textCol != null) {
                    extDb.rawQuery("SELECT `$ownerTypeCol`, `$ownerIdCol`, `$textCol` FROM `$table`", null).use { c ->
                        while (c.moveToNext()) {
                            val ownerType = c.getInt(0)
                            val ownerId = c.getLong(1)
                            val text = c.getStringOrEmpty(2).trim()
                            if (text.isEmpty()) continue
                            when (ownerType) {
                                1 -> setComments[ownerId] = text
                                2 -> measurementComments[ownerId] = text
                            }
                        }
                    }
                }
            }

            data class ExtExercise(
                val extId: Long,
                val name: String,
                val categoryName: String,
                val extTypeId: Int,
                val notes: String,
            )
            val extExercises = HashMap<Long, ExtExercise>()
            tablesByLower["exercise"]?.let { table ->
                val cols = readColumns(extDb, table)
                val idCol = pickCol(cols, "_id", "id")
                val nameCol = pickCol(cols, "name", "exercise_name")
                val catCol = pickCol(cols, "category_id", "categoryid")
                val typeCol = pickCol(cols, "exercise_type_id", "exercisetypeid", "exercise_type")
                val notesCol = pickCol(cols, "notes", "description", "comment")
                if (idCol != null && nameCol != null) {
                    val sql = buildString {
                        append("SELECT `$idCol`, `$nameCol`")
                        append(if (catCol != null) ", `$catCol`" else ", 0")
                        append(if (typeCol != null) ", `$typeCol`" else ", 0")
                        append(if (notesCol != null) ", `$notesCol`" else ", ''")
                        append(" FROM `$table`")
                    }
                    extDb.rawQuery(sql, null).use { c ->
                        while (c.moveToNext()) {
                            val id = c.getLong(0)
                            val name = c.getStringOrEmpty(1).trim()
                            if (name.isEmpty()) continue
                            val catName = categoriesById[c.getLong(2)] ?: "Full Body"
                            val typeId = c.getInt(3)
                            val notes = c.getStringOrEmpty(4).trim()
                            extExercises[id] = ExtExercise(id, name, catName, typeId, notes)
                        }
                    }
                }
            }

            data class ExtSet(
                val extId: Long,
                val extExerciseId: Long,
                val date: String,
                val weightKg: Double,
                val reps: Int,
                val distance: Double,
                val distanceUnitCode: Int,
                val durationSeconds: Int,
                val inlineComment: String,
            )
            val extSets = mutableListOf<ExtSet>()
            tablesByLower["training_log"]?.let { table ->
                val cols = readColumns(extDb, table)
                val idCol = pickCol(cols, "_id", "id")
                val exIdCol = pickCol(cols, "exercise_id", "exerciseid")
                val dateCol = pickCol(cols, "date")
                val weightCol = pickCol(cols, "metric_weight", "weight")
                val repsCol = pickCol(cols, "reps")
                val distCol = pickCol(cols, "distance")
                val unitCol = pickCol(cols, "unit", "distance_unit_id")
                val durCol = pickCol(cols, "duration_seconds", "time", "duration")
                val commentCol = pickCol(cols, "comment", "notes")

                if (idCol != null && exIdCol != null && dateCol != null) {
                    val sql = buildString {
                        append("SELECT `$idCol`, `$exIdCol`, `$dateCol`")
                        append(if (weightCol != null) ", `$weightCol`" else ", 0.0")
                        append(if (repsCol != null) ", `$repsCol`" else ", 0")
                        append(if (distCol != null) ", `$distCol`" else ", 0.0")
                        append(if (unitCol != null) ", `$unitCol`" else ", 2")
                        append(if (durCol != null) ", `$durCol`" else ", 0")
                        append(if (commentCol != null) ", `$commentCol`" else ", ''")
                        append(" FROM `$table` ORDER BY `$dateCol` ASC, `$idCol` ASC")
                    }
                    extDb.rawQuery(sql, null).use { c ->
                        while (c.moveToNext()) {
                            val dateStr = c.getStringOrEmpty(2).trim().take(10)
                            if (runCatching { LocalDate.parse(dateStr) }.isFailure) continue
                            extSets += ExtSet(
                                extId = c.getLong(0),
                                extExerciseId = c.getLong(1),
                                date = dateStr,
                                weightKg = c.getDouble(3),
                                reps = c.getInt(4),
                                distance = c.getDouble(5),
                                distanceUnitCode = c.getInt(6),
                                durationSeconds = c.getInt(7),
                                inlineComment = c.getStringOrEmpty(8).trim(),
                            )
                        }
                    }
                }
            }

            data class ExtBodyDay(
                val date: String,
                val weightKg: Double?,
                val weightTimeHm: String?,
                val weightRawHms: String?,
                val waistCm: Double?,
                val notes: String,
            )
            val extBodyDays = readFitNotesBodyMeasurements(extDb, tablesByLower, measurementComments).map {
                ExtBodyDay(it.date, it.weightKg, it.weightTimeHm, it.weightRawHms, it.waistCm, it.notes)
            }

            val extTemplates = readFitNotesRoutines(extDb, tablesByLower)
            val defaultBarbellKg = readDefaultKgBarbell(extDb, tablesByLower)
            val enabledKgPlates = readEnabledKgPlates(extDb, tablesByLower)

            // Determine which exercises actually need importing: all exercises referenced by sets or routines,
            // plus any custom exercises with notes/cues.
            val referencedExtExerciseIds = buildSet {
                extSets.forEach { add(it.extExerciseId) }
                extTemplates.forEach { t -> t.items.forEach { add(it.extExerciseId) } }
                extExercises.values.filter { it.notes.isNotBlank() }.forEach { add(it.extId) }
            }

            val setsByExtExercise = extSets.groupBy { it.extExerciseId }

            val dao = database.repsDao()
            var exercisesCreated = 0
            var setsInserted = 0
            var setsSkipped = 0
            var bodyImported = 0
            var templatesImported = 0

            database.withTransaction {
                val extToLocalExerciseId = HashMap<Long, Long>()
                val extToResolvedType = HashMap<Long, ExerciseType>()

                for (extId in referencedExtExerciseIds) {
                    val extEx = extExercises[extId] ?: continue
                    val exSets = setsByExtExercise[extId].orEmpty()
                    val resolvedType = mapFitNotesExerciseType(
                        extTypeId = extEx.extTypeId,
                        hasAnyPositiveWeight = exSets.any { it.weightKg > 0.0 },
                        hasAnyReps = exSets.any { it.reps > 0 },
                    )
                    extToResolvedType[extId] = resolvedType

                    val existing = dao.findExerciseByName(extEx.name)
                    if (existing != null) {
                        extToLocalExerciseId[extId] = existing.id
                        val existingSetCount = dao.countSetsForExercise(existing.id)
                        val adoptImportedType = existingSetCount == 0 && existing.exerciseType != resolvedType.name
                        val adoptCues = existing.formCues.isBlank() && extEx.notes.isNotBlank()
                        if (adoptImportedType || adoptCues) {
                            dao.updateExercise(
                                existing.copy(
                                    exerciseType = if (adoptImportedType) resolvedType.name else existing.exerciseType,
                                    formCues = if (adoptCues) extEx.notes else existing.formCues,
                                ),
                            )
                            if (!adoptImportedType) {
                                extToResolvedType[extId] = ExerciseType.fromToken(existing.exerciseType)
                            }
                        } else {
                            extToResolvedType[extId] = ExerciseType.fromToken(existing.exerciseType)
                        }
                    } else {
                        val newId = dao.insertExercise(
                            ExerciseEntity(
                                name = extEx.name,
                                categoryName = extEx.categoryName,
                                muscleGroup = MuscleGroup.fromCategoryName(extEx.categoryName).name,
                                exerciseType = resolvedType.name,
                                formCues = extEx.notes,
                            ),
                        )
                        extToLocalExerciseId[extId] = newId
                        exercisesCreated++
                    }
                }

                // Occurrence-ordinal multiset deduplication per (date, localExerciseId)
                val setsByDateAndLocalEx = extSets.groupBy { set ->
                    val localExId = extToLocalExerciseId[set.extExerciseId]
                    if (localExId == null) null else (set.date to localExId)
                }

                for ((key, dayExSets) in setsByDateAndLocalEx) {
                    if (key == null) continue
                    val (dateStr, localExId) = key
                    val existingSets = dao.getRawSetsForDateAndExercise(dateStr, localExId)
                    val existingCountsBySignature = existingSets
                        .groupingBy { setSignature(it.weightKg, it.reps, it.distanceValue, it.distanceUnit, it.durationSeconds, it.comment) }
                        .eachCount()

                    var nextOrder = (existingSets.maxOfOrNull { it.setOrder } ?: -1) + 1
                    val seenInBatch = HashMap<String, Int>()

                    // Ensure day slot exists so day log displays in clean chronological order
                    if (dao.findDaySlot(dateStr, localExId) == null) {
                        dao.upsertDaySlot(
                            WorkoutDaySlotEntity(
                                date = dateStr,
                                exerciseId = localExId,
                                sortOrder = dao.maxDaySlotOrder(dateStr) + 1,
                            ),
                        )
                    }

                    for (extSet in dayExSets) {
                        val type = extToResolvedType[extSet.extExerciseId] ?: ExerciseType.WEIGHT_REPS
                        val baseComment = setComments[extSet.extId]?.ifBlank { extSet.inlineComment } ?: extSet.inlineComment
                        val preservesExtraLoadInNote = (type == ExerciseType.TIME || type == ExerciseType.DISTANCE_TIME) &&
                            extSet.weightKg > 0.0
                        val comment = if (preservesExtraLoadInNote) {
                            val loadTag = "${NumberFormatters.formatDecimal(extSet.weightKg, maxDecimals = 2)} kg"
                            if (baseComment.isBlank()) loadTag else "$loadTag · $baseComment"
                        } else {
                            baseComment
                        }

                        val weightKg: Double?
                        val reps: Int?
                        val distVal: Double?
                        val distUnit: String?
                        val durSec: Int?

                        when (type) {
                            ExerciseType.WEIGHT_REPS, ExerciseType.BODYWEIGHT_REPS -> {
                                weightKg = extSet.weightKg
                                reps = extSet.reps
                                distVal = null
                                distUnit = null
                                durSec = null
                            }
                            ExerciseType.TIME -> {
                                weightKg = null
                                reps = null
                                distVal = null
                                distUnit = null
                                durSec = extSet.durationSeconds
                            }
                            ExerciseType.DISTANCE_TIME -> {
                                weightKg = null
                                reps = null
                                val (normDist, normUnit) = convertFitNotesDistance(extSet.distance, extSet.distanceUnitCode)
                                distVal = normDist
                                distUnit = normUnit.symbol
                                durSec = extSet.durationSeconds
                            }
                        }

                        val sig = setSignature(weightKg, reps, distVal, distUnit, durSec, comment)
                        val occurrenceOrdinal = (seenInBatch[sig] ?: 0) + 1
                        seenInBatch[sig] = occurrenceOrdinal

                        val alreadyPresent = existingCountsBySignature[sig] ?: 0
                        if (alreadyPresent >= occurrenceOrdinal) {
                            setsSkipped++
                        } else {
                            dao.insertSet(
                                WorkoutSetEntity(
                                    date = dateStr,
                                    exerciseId = localExId,
                                    setOrder = nextOrder++,
                                    weightKg = weightKg,
                                    reps = reps,
                                    distanceValue = distVal,
                                    distanceUnit = distUnit,
                                    durationSeconds = durSec,
                                    comment = comment,
                                ),
                            )
                            setsInserted++
                        }
                    }
                }

                for (day in extBodyDays) {
                    dao.importHistoricalBodyDayEarliestWins(
                        date = day.date,
                        weightKg = day.weightKg,
                        weightTimeHm = day.weightTimeHm,
                        weightRawHms = day.weightRawHms,
                        waistCm = day.waistCm,
                        notes = day.notes,
                    )
                    bodyImported++
                }

                var nextTemplateOrder = dao.maxTemplateOrder() + 1
                for (extT in extTemplates) {
                    val mappedItems = extT.items.mapNotNull { item ->
                        val localExId = extToLocalExerciseId[item.extExerciseId] ?: return@mapNotNull null
                        MappedRoutineItem(localExId, item.targetSets, item.repMin, item.repMax)
                    }
                    if (mappedItems.isEmpty()) continue

                    val existingT = dao.findTemplateByName(extT.name)
                    val templateId = if (existingT != null) {
                        dao.deleteTemplateItems(existingT.id)
                        existingT.id
                    } else {
                        templatesImported++
                        dao.insertTemplate(
                            DayTemplateEntity(
                                name = extT.name,
                                sortOrder = nextTemplateOrder++,
                                notes = extT.notes,
                            ),
                        )
                    }
                    dao.insertTemplateItems(
                        mappedItems.mapIndexed { idx, mapped ->
                            DayTemplateItemEntity(
                                templateId = templateId,
                                exerciseId = mapped.localExerciseId,
                                sortOrder = idx,
                                targetSets = mapped.targetSets,
                                repRangeMin = mapped.repMin,
                                repRangeMax = mapped.repMax,
                            )
                        },
                    )
                }

                if (defaultBarbellKg != null && defaultBarbellKg >= 0.0) {
                    dao.upsertSetting(
                        AppSettingEntity(
                            key = SettingsKeys.BARBELL_WEIGHT_KG,
                            value = NumberFormatters.formatDecimal(defaultBarbellKg, minDecimals = 1, maxDecimals = 2),
                        ),
                    )
                }
                if (!enabledKgPlates.isNullOrEmpty()) {
                    dao.upsertSetting(
                        AppSettingEntity(
                            key = SettingsKeys.AVAILABLE_PLATES_KG,
                            value = enabledKgPlates.joinToString(",") { NumberFormatters.formatDecimal(it, maxDecimals = 2) },
                        ),
                    )
                }

                recalculateAllPrsInTransaction()
            }

            FitNotesSqliteImportSummary(
                exercisesImported = exercisesCreated,
                setsImported = setsInserted,
                setsSkippedDuplicate = setsSkipped,
                bodyDaysImported = bodyImported,
                templatesImported = templatesImported,
                defaultBarbellKgApplied = defaultBarbellKg,
            )
        }
    }

    private data class ParsedBodyDayInternal(
        val date: String,
        val weightKg: Double?,
        val weightTimeHm: String?,
        val weightRawHms: String?,
        val waistCm: Double?,
        val notes: String,
    )

    private fun readFitNotesBodyMeasurements(
        extDb: SQLiteDatabase,
        tablesByLower: Map<String, String>,
        polyComments: Map<Long, String>,
    ): List<ParsedBodyDayInternal> {
        data class TimedVal(val sortTime: LocalTime, val rawTime: String, val value: Double, val note: String)

        val weights = HashMap<String, MutableList<TimedVal>>()
        val waists = HashMap<String, MutableList<TimedVal>>()

        val unitById = HashMap<Long, String>()
        tablesByLower["measurementunit"]?.let { table ->
            val cols = readColumns(extDb, table)
            val idCol = pickCol(cols, "_id", "id")
            val shortCol = pickCol(cols, "short_name", "name", "long_name")
            if (idCol != null && shortCol != null) {
                extDb.rawQuery("SELECT `$idCol`, `$shortCol` FROM `$table`", null).use { c ->
                    while (c.moveToNext()) {
                        unitById[c.getLong(0)] = c.getStringOrEmpty(1).trim().lowercase(Locale.ROOT)
                    }
                }
            }
        }

        data class MeasDef(val name: String, val unitShort: String)
        val measById = HashMap<Long, MeasDef>()
        tablesByLower["measurement"]?.let { table ->
            val cols = readColumns(extDb, table)
            val idCol = pickCol(cols, "_id", "id")
            val nameCol = pickCol(cols, "name")
            val unitIdCol = pickCol(cols, "unit_id")
            val unitTextCol = pickCol(cols, "unit")
            if (idCol != null && nameCol != null) {
                val sql = buildString {
                    append("SELECT `$idCol`, `$nameCol`")
                    append(if (unitIdCol != null) ", `$unitIdCol`" else ", 0")
                    append(if (unitTextCol != null) ", `$unitTextCol`" else ", ''")
                    append(" FROM `$table`")
                }
                extDb.rawQuery(sql, null).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        val name = c.getStringOrEmpty(1).trim().lowercase(Locale.ROOT)
                        val uId = c.getLong(2)
                        val uText = c.getStringOrEmpty(3).trim().lowercase(Locale.ROOT)
                        val resolvedUnit = uText.ifEmpty {
                            unitById[uId] ?: when (uId) {
                                3L -> "lbs"
                                5L -> "in"
                                4L -> "cm"
                                else -> "kg"
                            }
                        }
                        measById[id] = MeasDef(name, resolvedUnit)
                    }
                }
            }
        }

        tablesByLower["measurementrecord"]?.let { table ->
            val cols = readColumns(extDb, table)
            val idCol = pickCol(cols, "_id", "id")
            val mIdCol = pickCol(cols, "measurement_id", "measurement_type_id")
            val dateCol = pickCol(cols, "date")
            val timeCol = pickCol(cols, "time")
            val valCol = pickCol(cols, "value")
            val commentCol = pickCol(cols, "comment", "notes")
            if (mIdCol != null && dateCol != null && valCol != null) {
                val sql = buildString {
                    append("SELECT ")
                    append(if (idCol != null) "`$idCol`" else "0")
                    append(", `$mIdCol`, `$dateCol`")
                    append(if (timeCol != null) ", `$timeCol`" else ", ''")
                    append(", `$valCol`")
                    append(if (commentCol != null) ", `$commentCol`" else ", ''")
                    append(" FROM `$table`")
                }
                extDb.rawQuery(sql, null).use { c ->
                    while (c.moveToNext()) {
                        val recordId = c.getLong(0)
                        val def = measById[c.getLong(1)] ?: continue
                        val dateStr = c.getStringOrEmpty(2).trim().take(10)
                        if (runCatching { LocalDate.parse(dateStr) }.isFailure) continue
                        val rawTime = c.getStringOrEmpty(3).trim()
                        val sortTime = NumberFormatters.parseLocalTimeFlexible(rawTime) ?: LocalTime.MAX
                        val rawVal = c.getDouble(4)
                        val inlineNote = c.getStringOrEmpty(5).trim()
                        val note = inlineNote.ifEmpty { polyComments[recordId].orEmpty() }

                        when {
                            def.name == "bodyweight" || def.name == "body weight" || def.name == "weight" -> {
                                val kg = if (def.unitShort.startsWith("lb")) NumberFormatters.lbsToKg(rawVal) else rawVal
                                weights.getOrPut(dateStr) { mutableListOf() } += TimedVal(sortTime, rawTime, kg, note)
                            }
                            def.name == "waist" -> {
                                val cm = if (def.unitShort == "in" || def.unitShort.startsWith("inch")) {
                                    NumberFormatters.inchesToCm(rawVal)
                                } else {
                                    rawVal
                                }
                                waists.getOrPut(dateStr) { mutableListOf() } += TimedVal(sortTime, rawTime, cm, note)
                            }
                        }
                    }
                }
            }
        }

        // Fallback to legacy BodyWeight table for dates without MeasurementRecord bodyweight
        tablesByLower["bodyweight"]?.let { table ->
            val cols = readColumns(extDb, table)
            val dateCol = pickCol(cols, "date")
            val wCol = pickCol(cols, "body_weight_metric", "weight")
            val cCol = pickCol(cols, "comments", "comment")
            if (dateCol != null && wCol != null) {
                val sql = buildString {
                    append("SELECT `$dateCol`, `$wCol`")
                    append(if (cCol != null) ", `$cCol`" else ", ''")
                    append(" FROM `$table`")
                }
                extDb.rawQuery(sql, null).use { c ->
                    while (c.moveToNext()) {
                        val dateStr = c.getStringOrEmpty(0).trim().take(10)
                        if (runCatching { LocalDate.parse(dateStr) }.isFailure) continue
                        val kg = c.getDouble(1)
                        if (kg > 0.0 && dateStr !in weights) {
                            weights.getOrPut(dateStr) { mutableListOf() } +=
                                TimedVal(LocalTime.of(8, 0), "08:00:00", kg, c.getStringOrEmpty(2).trim())
                        }
                    }
                }
            }
        }

        return (weights.keys + waists.keys).sorted().map { dateStr ->
            val earliestW = weights[dateStr]?.minByOrNull { it.sortTime }
            val earliestWaist = waists[dateStr]?.minByOrNull { it.sortTime }
            val mergedNotes = listOfNotNull(
                earliestW?.note?.takeIf { it.isNotEmpty() },
                earliestWaist?.note?.takeIf { it.isNotEmpty() && it != earliestW?.note },
            ).joinToString(" · ")
            val primaryRawTime = earliestW?.rawTime?.takeIf { it.isNotEmpty() }
                ?: earliestWaist?.rawTime?.takeIf { it.isNotEmpty() }
            ParsedBodyDayInternal(
                date = dateStr,
                weightKg = earliestW?.value,
                weightTimeHm = NumberFormatters.normalizeHm(primaryRawTime),
                weightRawHms = primaryRawTime,
                waistCm = earliestWaist?.value,
                notes = mergedNotes,
            )
        }
    }

    private data class MappedRoutineItem(
        val localExerciseId: Long,
        val targetSets: Int,
        val repMin: Int,
        val repMax: Int,
    )

    private data class ExtTemplateItem(
        val extExerciseId: Long,
        val sortOrder: Int,
        val targetSets: Int,
        val repMin: Int,
        val repMax: Int,
    )

    private data class ExtTemplate(
        val name: String,
        val notes: String,
        val items: List<ExtTemplateItem>,
    )

    private fun readFitNotesRoutines(
        extDb: SQLiteDatabase,
        tablesByLower: Map<String, String>,
    ): List<ExtTemplate> {
        val routineTable = tablesByLower["routine"] ?: return emptyList()
        val sectionTable = tablesByLower["routinesection"] ?: tablesByLower["routine_day"] ?: return emptyList()
        val rseTable = tablesByLower["routinesectionexercise"] ?: tablesByLower["routine_exercise"] ?: return emptyList()

        val routines = HashMap<Long, Pair<String, String>>()
        run {
            val cols = readColumns(extDb, routineTable)
            val idCol = pickCol(cols, "_id", "id") ?: return emptyList()
            val nameCol = pickCol(cols, "name") ?: return emptyList()
            val notesCol = pickCol(cols, "notes", "description")
            val sql = "SELECT `$idCol`, `$nameCol`" + (if (notesCol != null) ", `$notesCol`" else ", ''") + " FROM `$routineTable`"
            extDb.rawQuery(sql, null).use { c ->
                while (c.moveToNext()) {
                    routines[c.getLong(0)] = c.getStringOrEmpty(1).trim() to c.getStringOrEmpty(2).trim()
                }
            }
        }

        data class Sec(val id: Long, val routineId: Long, val name: String, val sortOrder: Int)
        val sections = mutableListOf<Sec>()
        run {
            val cols = readColumns(extDb, sectionTable)
            val idCol = pickCol(cols, "_id", "id") ?: return emptyList()
            val rIdCol = pickCol(cols, "routine_id") ?: return emptyList()
            val nameCol = pickCol(cols, "name") ?: return emptyList()
            val sortCol = pickCol(cols, "sort_order")
            val sql = "SELECT `$idCol`, `$rIdCol`, `$nameCol`" +
                (if (sortCol != null) ", `$sortCol`" else ", 0") +
                " FROM `$sectionTable` ORDER BY " + (if (sortCol != null) "`$sortCol` ASC, " else "") + "`$idCol` ASC"
            extDb.rawQuery(sql, null).use { c ->
                while (c.moveToNext()) {
                    sections += Sec(c.getLong(0), c.getLong(1), c.getStringOrEmpty(2).trim(), c.getInt(3))
                }
            }
        }

        val predefinedRepsByRse = HashMap<Long, MutableList<Int>>()
        tablesByLower["routinesectionexerciseset"]?.let { setTable ->
            val cols = readColumns(extDb, setTable)
            val rseIdCol = pickCol(cols, "routine_section_exercise_id")
            val repsCol = pickCol(cols, "reps")
            val sortCol = pickCol(cols, "sort_order")
            if (rseIdCol != null && repsCol != null) {
                val sql = "SELECT `$rseIdCol`, `$repsCol` FROM `$setTable`" +
                    (if (sortCol != null) " ORDER BY `$sortCol` ASC" else "")
                extDb.rawQuery(sql, null).use { c ->
                    while (c.moveToNext()) {
                        predefinedRepsByRse.getOrPut(c.getLong(0)) { mutableListOf() } += c.getInt(1)
                    }
                }
            }
        }

        val itemsBySection = HashMap<Long, MutableList<ExtTemplateItem>>()
        run {
            val cols = readColumns(extDb, rseTable)
            val idCol = pickCol(cols, "_id", "id") ?: return emptyList()
            val secIdCol = pickCol(cols, "routine_section_id", "routine_day_id") ?: return emptyList()
            val exIdCol = pickCol(cols, "exercise_id") ?: return emptyList()
            val sortCol = pickCol(cols, "sort_order")
            val sql = "SELECT `$idCol`, `$secIdCol`, `$exIdCol`" +
                (if (sortCol != null) ", `$sortCol`" else ", 0") +
                " FROM `$rseTable` ORDER BY " + (if (sortCol != null) "`$sortCol` ASC, " else "") + "`$idCol` ASC"
            extDb.rawQuery(sql, null).use { c ->
                while (c.moveToNext()) {
                    val rseId = c.getLong(0)
                    val secId = c.getLong(1)
                    val exId = c.getLong(2)
                    val sortOrd = c.getInt(3)
                    val repsList = predefinedRepsByRse[rseId].orEmpty()
                    val nonZeroReps = repsList.filter { it > 0 }
                    val targetSets = if (repsList.isNotEmpty()) repsList.size else 3
                    val minR = nonZeroReps.minOrNull() ?: 8
                    val maxR = nonZeroReps.maxOrNull() ?: if (repsList.isNotEmpty()) minR else 12
                    itemsBySection.getOrPut(secId) { mutableListOf() } += ExtTemplateItem(
                        extExerciseId = exId,
                        sortOrder = sortOrd,
                        targetSets = targetSets,
                        repMin = minR,
                        repMax = maxR.coerceAtLeast(minR),
                    )
                }
            }
        }

        val sectionsCountByRoutine = sections.groupingBy { it.routineId }.eachCount()
        return sections.mapNotNull { sec ->
            val items = itemsBySection[sec.id].orEmpty()
            if (items.isEmpty()) return@mapNotNull null
            val (rName, rNotes) = routines[sec.routineId] ?: ("" to "")
            val displayName = when {
                rName.isBlank() -> sec.name.ifBlank { "Imported Template" }
                sec.name.isBlank() || rName.equals(sec.name, ignoreCase = true) || (sectionsCountByRoutine[sec.routineId] ?: 1) <= 1 && sec.name.equals("Default", ignoreCase = true) -> rName
                else -> "$rName — ${sec.name}"
            }
            ExtTemplate(name = displayName, notes = rNotes, items = items)
        }
    }

    private fun readDefaultKgBarbell(extDb: SQLiteDatabase, tablesByLower: Map<String, String>): Double? {
        val table = tablesByLower["barbell"] ?: return null
        val cols = readColumns(extDb, table)
        val weightCol = pickCol(cols, "weight") ?: return null
        val unitCol = pickCol(cols, "unit")
        val exIdCol = pickCol(cols, "exercise_id")

        data class BarRow(val weight: Double, val unit: Int, val exerciseId: Long)
        val rows = mutableListOf<BarRow>()
        val sql = buildString {
            append("SELECT `$weightCol`")
            append(if (unitCol != null) ", `$unitCol`" else ", 0")
            append(if (exIdCol != null) ", `$exIdCol`" else ", 0")
            append(" FROM `$table`")
        }
        extDb.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                rows += BarRow(c.getDouble(0), c.getInt(1), c.getLong(2))
            }
        }
        if (rows.isEmpty()) return null
        // FitNotes Barbell table: exercise_id = 0 is the global default barbell; unit = 0 is kg, 1 is lb.
        val defaultKgRow = rows.firstOrNull { it.exerciseId == 0L && it.unit == 0 }
            ?: rows.firstOrNull { it.unit == 0 }
        if (defaultKgRow != null) return defaultKgRow.weight
        val defaultLbRow = rows.firstOrNull { it.exerciseId == 0L && it.unit == 1 } ?: rows.first()
        return NumberFormatters.lbsToKg(defaultLbRow.weight)
    }

    private fun readEnabledKgPlates(extDb: SQLiteDatabase, tablesByLower: Map<String, String>): List<Double>? {
        val table = tablesByLower["plate"] ?: return null
        val cols = readColumns(extDb, table)
        val weightCol = pickCol(cols, "weight") ?: return null
        val unitCol = pickCol(cols, "unit") ?: return null
        val enabledCol = pickCol(cols, "enabled")
        val sql = "SELECT `$weightCol`, `$unitCol`" +
            (if (enabledCol != null) ", `$enabledCol`" else ", 1") +
            " FROM `$table`"
        val plates = mutableListOf<Double>()
        extDb.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                val w = c.getDouble(0)
                val unit = c.getInt(1)
                val enabled = c.getInt(2) != 0
                if (unit == 0 && enabled && w > 0.0) {
                    plates += w
                }
            }
        }
        return plates.distinct().sortedDescending().takeIf { it.isNotEmpty() }
    }

    private fun mapFitNotesExerciseType(
        extTypeId: Int,
        hasAnyPositiveWeight: Boolean,
        hasAnyReps: Boolean,
    ): ExerciseType {
        // Decompiled FitNotes ExerciseType IDs:
        // 0 = WEIGHT_AND_REPS, 1 = DISTANCE_AND_TIME, 2 = WEIGHT_AND_DISTANCE, 3 = WEIGHT_AND_TIME,
        // 4 = REPS_AND_DISTANCE, 5 = REPS_AND_TIME, 6 = WEIGHT, 7 = REPS, 8 = DISTANCE, 9 = TIME
        return when (extTypeId) {
            1, 2, 4, 8 -> ExerciseType.DISTANCE_TIME
            3, 5, 9 -> ExerciseType.TIME
            7 -> ExerciseType.BODYWEIGHT_REPS
            0, 6 -> if (!hasAnyPositiveWeight && hasAnyReps) ExerciseType.BODYWEIGHT_REPS else ExerciseType.WEIGHT_REPS
            else -> ExerciseType.WEIGHT_REPS
        }
    }

    private fun convertFitNotesDistance(rawDistance: Double, unitCode: Int): Pair<Double, DistanceUnit> {
        // Decompiled FitNotes DistanceUnit IDs: 2 = METRES, 3 = KILOMETRES, 4 = FEET, 5 = MILES
        return when (unitCode) {
            3 -> rawDistance to DistanceUnit.KM
            4 -> (rawDistance * 0.3048) to DistanceUnit.M
            5 -> ((rawDistance * 1609.344) / 1000.0) to DistanceUnit.KM
            else -> rawDistance to DistanceUnit.M
        }
    }

    private fun setSignature(
        weightKg: Double?,
        reps: Int?,
        distVal: Double?,
        distUnit: String?,
        durSec: Int?,
        comment: String,
    ): String {
        val w = weightKg?.let { NumberFormatters.formatDecimal(it, maxDecimals = 2) }.orEmpty()
        val r = reps?.toString().orEmpty()
        val d = distVal?.let { NumberFormatters.formatDecimal(it, maxDecimals = 2) }.orEmpty()
        val du = distUnit?.lowercase(Locale.ROOT).orEmpty()
        val t = durSec?.toString().orEmpty()
        return "$w|$r|$d|$du|$t|${comment.trim()}"
    }

    private fun readTableNames(db: SQLiteDatabase): Map<String, String> {
        val map = HashMap<String, String>()
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
            while (c.moveToNext()) {
                val actual = c.getStringOrEmpty(0)
                if (actual.isNotBlank()) {
                    map[actual.lowercase(Locale.ROOT)] = actual
                }
            }
        }
        return map
    }

    private fun readColumns(db: SQLiteDatabase, tableName: String): Map<String, String> {
        val cols = HashMap<String, String>()
        db.rawQuery("PRAGMA table_info(`$tableName`)", null).use { c ->
            val nameIdx = c.getColumnIndex("name")
            while (c.moveToNext()) {
                val colName = if (nameIdx >= 0) c.getStringOrEmpty(nameIdx) else ""
                if (colName.isNotBlank()) {
                    cols[colName.lowercase(Locale.ROOT)] = colName
                }
            }
        }
        return cols
    }

    private fun pickCol(colsByLower: Map<String, String>, vararg candidates: String): String? =
        candidates.firstNotNullOfOrNull { colsByLower[it.lowercase(Locale.ROOT)] }

    private fun Cursor.getStringOrEmpty(index: Int): String =
        if (isNull(index)) "" else runCatching { getString(index) }.getOrNull().orEmpty()

    private fun deleteSqliteTempFamily(baseFile: File) {
        runCatching { baseFile.delete() }
        for (suffix in listOf("-wal", "-shm", "-journal")) {
            runCatching { File(baseFile.parentFile, baseFile.name + suffix).delete() }
        }
    }
}
