package com.cutstepssync.data

import android.content.Context
import androidx.room.withTransaction
import com.cutstepssync.SyncPreferences
import com.cutstepssync.WebhookClient
import com.cutstepssync.data.csv.CsvBundleFiles
import com.cutstepssync.data.csv.DetectedCsvKind
import com.cutstepssync.data.csv.FitNotesCsv
import com.cutstepssync.data.csv.FitNotesCsvRow
import com.cutstepssync.data.csv.RepsCsvSchemas
import com.cutstepssync.data.db.AppDatabase
import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.TemplateEntity
import com.cutstepssync.data.db.TemplateExerciseEntity
import com.cutstepssync.data.db.TemplateWithExercises
import com.cutstepssync.data.db.WorkoutSetEntity
import com.cutstepssync.data.db.WorkoutSetWithExercise
import com.cutstepssync.data.fitnotes.FitNotesSqliteImporter
import com.cutstepssync.data.fitnotes.SqliteImportSummary
import com.cutstepssync.data.sleep.AndroidSleepDataSource
import com.cutstepssync.data.sync.HealthConnectWriter
import com.cutstepssync.domain.analytics.WorkoutAnalytics
import com.cutstepssync.domain.analytics.WorkoutTimeAndText
import com.cutstepssync.domain.sleep.InferredSleep
import com.cutstepssync.domain.sleep.SleepInferenceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

data class CsvImportSummary(
    val importedSets: Int,
    val skippedDuplicates: Int,
    val createdExercises: Int,
    val skippedMalformedLines: Int,
    val totalPrsFlagged: Int,
) {
    fun toUniversalSummary(): UniversalImportSummary = UniversalImportSummary(
        title = "Workouts CSV Imported",
        lines = listOf(
            "Sets imported: $importedSets",
            "Duplicates skipped: $skippedDuplicates",
            "New exercises created: $createdExercises",
            "Malformed rows skipped: $skippedMalformedLines",
            "PRs flagged: $totalPrsFlagged",
        ),
    )
}

data class TemplatesImportSummary(
    val createdTemplates: Int,
    val updatedTemplates: Int,
    val createdExercises: Int,
    val totalTemplateExercises: Int,
    val skippedLines: Int,
) {
    fun toUniversalSummary(): UniversalImportSummary = UniversalImportSummary(
        title = "Templates CSV Imported",
        lines = listOf(
            "Templates created: $createdTemplates",
            "Templates updated: $updatedTemplates",
            "Template items loaded: $totalTemplateExercises",
            "New exercises created: $createdExercises",
            "Skipped rows: $skippedLines",
        ),
    )
}

data class ExercisesImportSummary(
    val createdExercises: Int,
    val updatedExercises: Int,
    val unchangedExercises: Int,
    val skippedLines: Int,
) {
    fun toUniversalSummary(): UniversalImportSummary = UniversalImportSummary(
        title = "Exercises CSV Imported",
        lines = listOf(
            "Exercises created: $createdExercises",
            "Exercises updated: $updatedExercises",
            "Unchanged: $unchangedExercises",
            "Skipped rows: $skippedLines",
        ),
    )
}

data class BodyMetricsImportSummary(
    val createdDays: Int,
    val updatedDays: Int,
    val unchangedDays: Int,
    val skippedLines: Int,
) {
    fun toUniversalSummary(): UniversalImportSummary = UniversalImportSummary(
        title = "Body & Sleep CSV Imported",
        lines = listOf(
            "Days added: $createdDays",
            "Days updated: $updatedDays",
            "Unchanged: $unchangedDays",
            "Skipped rows: $skippedLines",
        ),
    )
}

data class AppConfigImportSummary(
    val appliedKeys: Int,
    val ignoredKeys: Int,
    val skippedLines: Int,
) {
    fun toUniversalSummary(): UniversalImportSummary = UniversalImportSummary(
        title = "App Config CSV Imported",
        lines = listOf(
            "Settings applied: $appliedKeys",
            "Ignored or invalid keys: $ignoredKeys",
            "Skipped rows: $skippedLines",
        ),
    )
}

data class UniversalImportSummary(
    val title: String,
    val lines: List<String>,
)

data class WebhookActionOutcome(
    val succeeded: Boolean,
    val message: String,
    val retryable: Boolean = false,
)

class WorkoutRepository(
    private val context: Context,
    private val db: AppDatabase = AppDatabase.getInstance(context),
    private val syncPreferences: SyncPreferences = SyncPreferences(context),
    private val webhookClient: WebhookClient = WebhookClient(
        endpointUrlProvider = { syncPreferences.load().webhookUrl },
        tokenProvider = { syncPreferences.load().webhookToken },
    ),
    private val healthConnectWriter: HealthConnectWriter = HealthConnectWriter(context),
) {
    private val exerciseDao = db.exerciseDao()
    private val setDao = db.workoutSetDao()
    private val templateDao = db.templateDao()
    private val bodyMetricDao = db.bodyMetricDao()

    fun observeExercises(): Flow<List<ExerciseEntity>> = exerciseDao.observeActiveExercises()

    fun observeAllExercises(): Flow<List<ExerciseEntity>> = exerciseDao.observeAllExercises()

    fun observeAllSetsWithExercise(): Flow<List<WorkoutSetWithExercise>> =
        setDao.observeAllSetsWithExercise()

    fun observeTemplates(): Flow<List<TemplateWithExercises>> =
        templateDao.observeTemplatesWithExercises()

    fun observeBodyMetrics(): Flow<List<BodyMetricEntity>> = bodyMetricDao.observeAllMetrics()

    /** Create or reuse an exercise by case-insensitive name. */
    suspend fun createExercise(
        name: String,
        category: String,
        type: ExerciseType,
        notes: String = "",
    ): ExerciseEntity = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Exercise name cannot be blank." }
        val existing = exerciseDao.findByNameIgnoreCase(trimmed)
        if (existing != null) {
            if (existing.isArchived) {
                val restored = existing.copy(isArchived = false)
                exerciseDao.update(restored)
                return@withContext restored
            }
            return@withContext existing
        }

        val entity = ExerciseEntity(
            name = trimmed,
            category = category.trim().ifEmpty { "Other" },
            type = type,
            notes = notes.trim(),
        )
        val id = exerciseDao.insert(entity)
        entity.copy(id = id)
    }

    /** Update persistent exercise notes/cues (e.g. seat pin height, form cues). */
    suspend fun updateExerciseNotes(exerciseId: Long, notes: String) = withContext(Dispatchers.IO) {
        val existing = exerciseDao.findById(exerciseId) ?: return@withContext
        exerciseDao.update(existing.copy(notes = notes.trim()))
    }

    /** Update an exercise's name, category, type, and optional cue/notes while guarding against duplicate names. */
    suspend fun updateExercise(
        exerciseId: Long,
        name: String,
        category: String,
        type: ExerciseType,
        notes: String? = null,
    ): ExerciseEntity = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Exercise name cannot be blank." }
        db.withTransaction {
            val existing = exerciseDao.findById(exerciseId) ?: error("Exercise not found.")
            val collision = exerciseDao.findByNameIgnoreCase(trimmed)
            require(collision == null || collision.id == exerciseId) {
                "An exercise named \"$trimmed\" already exists."
            }
            val updated = existing.copy(
                name = trimmed,
                category = category.trim().ifEmpty { "Other" },
                type = type,
                notes = notes?.trim() ?: existing.notes,
            )
            exerciseDao.update(updated)
            if (existing.type != type) {
                recalculatePrsForExercise(exerciseId)
            }
            updated
        }
    }

    /** Archive or unarchive an exercise without deleting historical sets. */
    suspend fun setExerciseArchived(exerciseId: Long, archived: Boolean): ExerciseEntity? =
        withContext(Dispatchers.IO) {
            val existing = exerciseDao.findById(exerciseId) ?: return@withContext null
            val updated = existing.copy(isArchived = archived)
            exerciseDao.update(updated)
            updated
        }

    /** Permanently delete an exercise only when it has zero logged sets and zero template references. */
    suspend fun deleteUnusedExercise(exerciseId: Long): ExerciseEntity = withContext(Dispatchers.IO) {
        db.withTransaction {
            val existing = exerciseDao.findById(exerciseId) ?: error("Exercise not found.")
            val setCount = exerciseDao.countSetsForExercise(exerciseId)
            require(setCount == 0) {
                "${existing.name} has $setCount logged sets. Archive it instead to keep history."
            }
            val tplCount = exerciseDao.countTemplateRefsForExercise(exerciseId)
            require(tplCount == 0) {
                "${existing.name} is used in $tplCount template(s). Remove it from templates or archive it instead."
            }
            exerciseDao.delete(existing)
            existing
        }
    }

    /** Log a new set on [date], recalculate PR flags atomically, and return the saved set. */
    suspend fun logSet(
        date: String,
        exerciseId: Long,
        weightKg: Double?,
        reps: Int?,
        distance: Double? = null,
        distanceUnit: String? = null,
        durationSec: Int? = null,
        comment: String? = null,
    ): WorkoutSetEntity = withContext(Dispatchers.IO) {
        db.withTransaction {
            val nextOrder = setDao.getMaxSetOrder(date, exerciseId) + 1
            val insertedId = setDao.insert(
                WorkoutSetEntity(
                    date = date,
                    exerciseId = exerciseId,
                    setOrder = nextOrder,
                    weightKg = weightKg,
                    reps = reps,
                    distance = distance,
                    distanceUnit = distanceUnit,
                    durationSec = durationSec,
                    comment = comment?.trim()?.takeIf { it.isNotEmpty() },
                    timestamp = WorkoutTimeAndText.combineDateWithCurrentTimeEpochMs(date),
                ),
            )
            val updated = recalculatePrsForExercise(exerciseId)
            updated.first { it.id == insertedId }
        }
    }

    /** Update an existing set and refresh PR flags atomically. */
    suspend fun updateSet(set: WorkoutSetEntity) = withContext(Dispatchers.IO) {
        db.withTransaction {
            setDao.update(set.copy(comment = set.comment?.trim()?.takeIf { it.isNotEmpty() }))
            recalculatePrsForExercise(set.exerciseId)
        }
    }

    /** Delete a set and refresh PR flags atomically. */
    suspend fun deleteSet(set: WorkoutSetEntity) = withContext(Dispatchers.IO) {
        db.withTransaction {
            setDao.delete(set)
            recalculatePrsForExercise(set.exerciseId)
        }
    }

    /** Restore a previously deleted set (used by Undo Snackbar) atomically. */
    suspend fun restoreSet(set: WorkoutSetEntity) = withContext(Dispatchers.IO) {
        db.withTransaction {
            setDao.insert(set.copy(id = 0))
            recalculatePrsForExercise(set.exerciseId)
        }
    }

    /** Delete all sets logged for one exercise on [date] and return them so Undo can restore atomically. */
    suspend fun deleteSetsForDateAndExercise(
        date: String,
        exerciseId: Long,
    ): List<WorkoutSetEntity> = withContext(Dispatchers.IO) {
        db.withTransaction {
            val sets = setDao.getSetsForDateAndExerciseOnce(date, exerciseId)
            if (sets.isNotEmpty()) {
                setDao.deleteAll(sets)
                recalculatePrsForExercise(exerciseId)
            }
            sets
        }
    }

    /** Restore a batch of deleted sets for one exercise (used by Undo Snackbar) atomically. */
    suspend fun restoreSets(sets: List<WorkoutSetEntity>) = withContext(Dispatchers.IO) {
        if (sets.isEmpty()) return@withContext
        db.withTransaction {
            setDao.insertAll(sets.map { it.copy(id = 0) })
            sets.map { it.exerciseId }.distinct().forEach { recalculatePrsForExercise(it) }
        }
    }

    /**
     * Reassign all sets logged on [date] for [fromExerciseId] to [toExerciseId] atomically,
     * preserving set order and recalculating PR flags for both exercises.
     */
    suspend fun moveSetsToExercise(
        date: String,
        fromExerciseId: Long,
        toExerciseId: Long,
    ): Int = withContext(Dispatchers.IO) {
        if (fromExerciseId == toExerciseId) return@withContext 0
        db.withTransaction {
            val setsToMove = setDao.getSetsForDateAndExerciseOnce(date, fromExerciseId)
            if (setsToMove.isEmpty()) return@withTransaction 0
            val startOrder = setDao.getMaxSetOrder(date, toExerciseId)
            val reassigned = setsToMove.mapIndexed { idx, set ->
                set.copy(
                    exerciseId = toExerciseId,
                    setOrder = startOrder + idx + 1,
                )
            }
            setDao.updateAll(reassigned)
            recalculatePrsForExercise(fromExerciseId)
            recalculatePrsForExercise(toExerciseId)
            reassigned.size
        }
    }

    /** Save or update a workout day template with its ordered exercises. */
    suspend fun saveTemplate(
        id: Long = 0,
        name: String,
        accentColorHex: String,
        exercises: List<TemplateExerciseEntity>,
    ): Long = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Template name cannot be blank." }
        val allTemplates = templateDao.getAllTemplatesOnce()
        val collision = allTemplates.firstOrNull {
            it.name.trim().equals(trimmed, ignoreCase = true) && it.id != id
        }
        require(collision == null) { "A template named \"$trimmed\" already exists." }
        val existing = if (id != 0L) allTemplates.firstOrNull { it.id == id } else null
        val sortOrder = existing?.sortOrder ?: (templateDao.getMaxSortOrder() + 1)
        val template = TemplateEntity(
            id = id,
            name = trimmed,
            accentColorHex = accentColorHex,
            sortOrder = sortOrder,
            lastUsedDate = existing?.lastUsedDate,
        )
        templateDao.saveTemplateWithExercises(template, exercises)
    }

    /** Persist drag-reordered template sortOrder values atomically. */
    suspend fun reorderTemplates(orderedIds: List<Long>) = withContext(Dispatchers.IO) {
        if (orderedIds.isEmpty()) return@withContext
        db.withTransaction {
            val byId = templateDao.getAllTemplatesOnce().associateBy { it.id }
            val reordered = orderedIds.mapIndexedNotNull { idx, id ->
                byId[id]?.copy(sortOrder = idx)
            }
            if (reordered.isNotEmpty()) {
                templateDao.updateTemplates(reordered)
            }
        }
    }

    /** Duplicate an existing template with a unique `Name (Copy)` suffix. */
    suspend fun duplicateTemplate(templateId: Long): Long = withContext(Dispatchers.IO) {
        val source = templateDao.getTemplatesWithExercisesOnce()
            .firstOrNull { it.template.id == templateId }
            ?: error("Template not found.")
        val existingNames = templateDao.getAllTemplatesOnce()
            .map { it.name.trim().lowercase(Locale.ROOT) }
            .toSet()
        var candidate = "${source.template.name.trim()} (Copy)"
        var n = 2
        while (candidate.lowercase(Locale.ROOT) in existingNames) {
            candidate = "${source.template.name.trim()} (Copy $n)"
            n++
        }
        val copiedItems = source.orderedItems.mapIndexed { idx, detail ->
            detail.templateExercise.copy(id = 0L, templateId = 0L, sortOrder = idx)
        }
        saveTemplate(
            id = 0L,
            name = candidate,
            accentColorHex = source.template.accentColorHex,
            exercises = copiedItems,
        )
    }

    /** Restore a previously cleared or deleted body/sleep row (for Undo Snackbar). */
    suspend fun restoreBodyMetric(date: String, previous: BodyMetricEntity?) = withContext(Dispatchers.IO) {
        db.withTransaction {
            if (previous != null) {
                bodyMetricDao.upsert(previous)
            } else {
                bodyMetricDao.getByDate(date)?.let { bodyMetricDao.delete(it) }
            }
        }
    }

    suspend fun deleteTemplate(template: TemplateEntity) = withContext(Dispatchers.IO) {
        templateDao.deleteTemplate(template)
    }

    suspend fun markTemplateUsed(templateId: Long, date: String) = withContext(Dispatchers.IO) {
        templateDao.markLastUsed(templateId, date)
    }

    /** Persist a daily body metric locally in Room immediately (non-blocking, zero network I/O). */
    suspend fun saveBodyMetricLocal(
        metric: BodyMetricEntity,
        sleepEdited: Boolean = true,
    ): BodyMetricEntity = withContext(Dispatchers.IO) {
        db.withTransaction {
            val existing = bodyMetricDao.getByDate(metric.date)
            val merged = if (existing != null) {
                if (sleepEdited) {
                    val sameSleepDuration = metric.sleepHours != null &&
                        existing.sleepHours != null &&
                        kotlin.math.abs(metric.sleepHours - existing.sleepHours) <= 0.05
                    metric.copy(
                        weightKg = metric.weightKg ?: existing.weightKg,
                        waistCm = metric.waistCm ?: existing.waistCm,
                        notes = metric.notes ?: existing.notes,
                        weightTimeMinutes = metric.weightTimeMinutes ?: existing.weightTimeMinutes,
                        waistTimeMinutes = metric.waistTimeMinutes ?: existing.waistTimeMinutes,
                        caloriesKcal = metric.caloriesKcal ?: existing.caloriesKcal,
                        proteinGrams = metric.proteinGrams ?: existing.proteinGrams,
                        sleepHours = metric.sleepHours ?: existing.sleepHours,
                        sleepStartMinutes = when {
                            metric.sleepHours == null -> existing.sleepStartMinutes
                            metric.sleepStartMinutes != null -> metric.sleepStartMinutes
                            sameSleepDuration -> existing.sleepStartMinutes
                            else -> null
                        },
                        sleepEndMinutes = when {
                            metric.sleepHours == null -> existing.sleepEndMinutes
                            metric.sleepEndMinutes != null -> metric.sleepEndMinutes
                            sameSleepDuration -> existing.sleepEndMinutes
                            else -> null
                        },
                        sleepSource = if (metric.sleepHours != null) metric.sleepSource else existing.sleepSource,
                    )
                } else {
                    metric.copy(
                        weightKg = metric.weightKg ?: existing.weightKg,
                        waistCm = metric.waistCm ?: existing.waistCm,
                        notes = metric.notes ?: existing.notes,
                        weightTimeMinutes = metric.weightTimeMinutes ?: existing.weightTimeMinutes,
                        waistTimeMinutes = metric.waistTimeMinutes ?: existing.waistTimeMinutes,
                        caloriesKcal = metric.caloriesKcal ?: existing.caloriesKcal,
                        proteinGrams = metric.proteinGrams ?: existing.proteinGrams,
                        sleepHours = existing.sleepHours,
                        sleepStartMinutes = existing.sleepStartMinutes,
                        sleepEndMinutes = existing.sleepEndMinutes,
                        sleepSource = existing.sleepSource,
                    )
                }
            } else {
                if (sleepEdited) metric else metric.copy(sleepHours = null, sleepStartMinutes = null, sleepEndMinutes = null)
            }
            bodyMetricDao.upsert(merged)
            merged
        }
    }

    /**
     * Set exact weight and waist measurements (plus optional weigh-in time) for [date] while preserving
     * existing sleep and notes. Auto-stamps current local time when logging a new weight if none is given.
     */
    suspend fun updateBodyCheckInLocal(
        date: String,
        weightKg: Double?,
        waistCm: Double?,
        weightTimeMinutes: Int? = null,
        waistTimeMinutes: Int? = null,
        nowMinutes: Int = java.time.LocalTime.now().let { it.hour * 60 + it.minute },
    ): BodyMetricEntity? = withContext(Dispatchers.IO) {
        db.withTransaction {
            val existing = bodyMetricDao.getByDate(date)
            if (weightKg == null && waistCm == null) {
                if (existing == null) return@withTransaction null
                val cleared = existing.copy(
                    weightKg = null,
                    waistCm = null,
                    weightTimeMinutes = null,
                    waistTimeMinutes = null,
                )
                if (!cleared.hasAnyData()) {
                    bodyMetricDao.delete(existing)
                    return@withTransaction null
                }
                bodyMetricDao.upsert(cleared)
                return@withTransaction cleared
            }
            val resolvedWeightTime = when {
                weightKg == null -> null
                weightTimeMinutes != null -> weightTimeMinutes.coerceIn(0, 1439)
                existing?.weightTimeMinutes != null -> existing.weightTimeMinutes
                else -> nowMinutes.coerceIn(0, 1439)
            }
            val resolvedWaistTime = when {
                waistCm == null -> null
                waistTimeMinutes != null -> waistTimeMinutes.coerceIn(0, 1439)
                existing?.waistTimeMinutes != null -> existing.waistTimeMinutes
                else -> resolvedWeightTime ?: nowMinutes.coerceIn(0, 1439)
            }
            val updated = if (existing != null) {
                existing.copy(
                    weightKg = weightKg,
                    waistCm = waistCm,
                    weightTimeMinutes = resolvedWeightTime,
                    waistTimeMinutes = resolvedWaistTime,
                )
            } else {
                BodyMetricEntity(
                    date = date,
                    weightKg = weightKg,
                    waistCm = waistCm,
                    weightTimeMinutes = resolvedWeightTime,
                    waistTimeMinutes = resolvedWaistTime,
                )
            }
            bodyMetricDao.upsert(updated)
            updated
        }
    }

    /** Write a day's stored body weight directly to on-device Health Connect (no network required). */
    suspend fun writeBodyWeightToHealthConnect(date: String): Boolean = withContext(Dispatchers.IO) {
        if (!syncPreferences.load().healthConnectWriteBackEnabled) return@withContext false
        val row = bodyMetricDao.getByDate(date) ?: return@withContext false
        val kg = row.weightKg ?: return@withContext false
        healthConnectWriter.writeBodyWeight(date, kg).isSuccess
    }

    /** Write a completed workout session directly to on-device Health Connect (no network required). */
    suspend fun writeWorkoutSessionToHealthConnect(
        date: String,
        title: String,
        notes: String?,
    ): Boolean = withContext(Dispatchers.IO) {
        val daySets = setDao.getSetsForDateOnce(date)
        val zone = ZoneId.systemDefault()
        val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull() ?: LocalDate.now(zone)
        // Use actual logged set timestamps whenever they were recorded on parsedDate (even if synced past midnight).
        val sameDayTimestamps = daySets.map { it.timestamp }.filter { ts ->
            java.time.Instant.ofEpochMilli(ts).atZone(zone).toLocalDate() == parsedDate
        }
        val (startMs, endMs) = if (sameDayTimestamps.isNotEmpty()) {
            val rawStart = sameDayTimestamps.min()
            val rawEnd = sameDayTimestamps.max()
            val clampedEnd = rawEnd.coerceIn(rawStart + 60_000L, rawStart + 4 * 3_600_000L)
            rawStart to clampedEnd
        } else {
            val defaultStart = parsedDate.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
            defaultStart to (defaultStart + 45 * 60_000L)
        }
        healthConnectWriter.writeWorkoutSession(
            date = date,
            title = title,
            notes = notes,
            startEpochMs = startMs,
            endEpochMs = endMs,
        ).isSuccess
    }

    /** Push the latest stored body/sleep row (or explicit cleared nulls) for [date] to Health Connect and webhook. */
    suspend fun syncBodyMetricByDate(
        date: String,
        writeWeightToHealthConnect: Boolean = true,
    ): WebhookActionOutcome = withContext(Dispatchers.IO) {
        val toSave = bodyMetricDao.getByDate(date) ?: BodyMetricEntity(date = date)

        val hcNote = if (writeWeightToHealthConnect &&
            syncPreferences.load().healthConnectWriteBackEnabled &&
            toSave.weightKg != null
        ) {
            val res = healthConnectWriter.writeBodyWeight(toSave.date, toSave.weightKg)
            if (res.isSuccess) " · HC weight saved" else " · HC write skipped"
        } else {
            ""
        }

        val prefsSnapshot = syncPreferences.load()
        val configuredUrl = prefsSnapshot.webhookUrl.trim()
        if (configuredUrl.isEmpty()) {
            return@withContext WebhookActionOutcome(
                succeeded = true,
                message = "Saved locally$hcNote",
                retryable = false,
            )
        }

        try {
            val response = webhookClient.postBodyMetric(
                date = toSave.date,
                weightKg = toSave.weightKg,
                waistCm = toSave.waistCm,
                sleepHours = toSave.sleepHours,
                weightTime = toSave.weightTimeMinutes?.let(SleepInferenceEngine::formatMinutesOfDay),
                sleepStart = toSave.sleepStartMinutes?.let(SleepInferenceEngine::formatMinutesOfDay),
                sleepEnd = toSave.sleepEndMinutes?.let(SleepInferenceEngine::formatMinutesOfDay),
                sleepSource = if (toSave.sleepHours != null) toSave.sleepSource else null,
                // When Sheet owns weight pull, never clobber LLM-logged weights on outgoing sleep/waist pushes
                includeWeight = !prefsSnapshot.sheetWeightPullEnabled,
            )
            val msg = "HTTP ${response.httpCode} — ${response.responseBody}$hcNote"
            syncPreferences.saveBodySyncResult(
                timestampMs = System.currentTimeMillis(),
                responseText = msg,
                succeeded = response.isSuccessful,
            )
            val retryable = !response.isSuccessful && response.isRetryable
            WebhookActionOutcome(response.isSuccessful, msg, retryable = retryable)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = "Saved locally; sync failed: ${e.message ?: e.javaClass.simpleName}$hcNote"
            syncPreferences.saveBodySyncResult(
                timestampMs = System.currentTimeMillis(),
                responseText = msg,
                succeeded = false,
            )
            WebhookActionOutcome(false, msg, retryable = true)
        }
    }

    /** Save a daily body metric, push to the webhook, and optionally write WeightRecord to Health Connect. */
    suspend fun saveBodyMetricAndSync(
        metric: BodyMetricEntity,
        sleepEdited: Boolean = true,
    ): WebhookActionOutcome {
        val saved = saveBodyMetricLocal(metric, sleepEdited = sleepEdited)
        return syncBodyMetricByDate(saved.date, writeWeightToHealthConnect = metric.weightKg != null)
    }

    /**
     * Persist an auto-inferred sleep entry for [date] if and only if no MANUAL sleep record
     * already exists for that date, then sync the body payload to the webhook.
     * Returns true if the record was written, false if skipped due to manual override protection
     * or unchanged auto value.
     */
    suspend fun applyAutoSleepIfAllowed(
        date: String,
        inferred: InferredSleep,
        syncToWebhook: Boolean = true,
    ): Boolean = withContext(Dispatchers.IO) {
        val written = db.withTransaction {
            val existing = bodyMetricDao.getByDate(date)
            if (existing != null && existing.sleepHours != null && existing.sleepSource == "MANUAL") {
                return@withTransaction null
            }
            if (existing != null &&
                existing.sleepSource == "AUTO" &&
                existing.sleepHours == inferred.hours &&
                existing.sleepStartMinutes == inferred.startMinutes &&
                existing.sleepEndMinutes == inferred.endMinutes
            ) {
                return@withTransaction null
            }

            val updated = (existing ?: BodyMetricEntity(date = date)).copy(
                sleepHours = inferred.hours,
                sleepStartMinutes = inferred.startMinutes,
                sleepEndMinutes = inferred.endMinutes,
                sleepSource = "AUTO",
            )
            bodyMetricDao.upsert(updated)
            updated
        } ?: return@withContext false

        val autoPrefs = syncPreferences.load()
        if (syncToWebhook && autoPrefs.webhookUrl.isNotBlank()) {
            runCatching {
                val response = webhookClient.postBodyMetric(
                    date = written.date,
                    weightKg = written.weightKg,
                    waistCm = written.waistCm,
                    sleepHours = written.sleepHours,
                    weightTime = written.weightTimeMinutes?.let(SleepInferenceEngine::formatMinutesOfDay),
                    sleepStart = written.sleepStartMinutes?.let(SleepInferenceEngine::formatMinutesOfDay),
                    sleepEnd = written.sleepEndMinutes?.let(SleepInferenceEngine::formatMinutesOfDay),
                    sleepSource = if (written.sleepHours != null) written.sleepSource else null,
                    includeWeight = !autoPrefs.sheetWeightPullEnabled,
                )
                syncPreferences.saveBodySyncResult(
                    timestampMs = System.currentTimeMillis(),
                    responseText = "HTTP ${response.httpCode} — ${response.responseBody}",
                    succeeded = response.isSuccessful,
                )
            }
        }
        true
    }

    /**
     * Pull Sheet-owned daily weights, optional waist, and kcal/protein from the configured Apps Script
     * webhook (`type = "pull_body"`). Strictly preserves local Reps-owned sleep and notes!
     */
    suspend fun pullBodyMetricsFromSheet(daysBack: Int = 60): WebhookActionOutcome = withContext(Dispatchers.IO) {
        val url = syncPreferences.load().webhookUrl.trim()
        if (url.isEmpty()) {
            return@withContext WebhookActionOutcome(
                succeeded = false,
                message = "Configure webhook URL first to pull from Sheet.",
                retryable = false,
            )
        }
        try {
            val result = webhookClient.pullBodyMetrics(daysBack = daysBack)
            if (!result.isSuccessful) {
                syncPreferences.saveBodyPullResult(System.currentTimeMillis(), result.responseSummary)
                return@withContext WebhookActionOutcome(
                    succeeded = false,
                    message = result.responseSummary,
                    retryable = result.isRetryable,
                )
            }
            var updatedCount = 0
            db.withTransaction {
                result.rows.forEach { row ->
                    val existing = bodyMetricDao.getByDate(row.date)
                    val merged = (existing ?: BodyMetricEntity(date = row.date)).copy(
                        weightKg = row.weightKg ?: existing?.weightKg,
                        waistCm = row.waistCm ?: existing?.waistCm,
                        caloriesKcal = row.caloriesKcal ?: existing?.caloriesKcal,
                        proteinGrams = row.proteinGrams ?: existing?.proteinGrams,
                    )
                    if (merged != existing) {
                        bodyMetricDao.upsert(merged)
                        updatedCount++
                    }
                }
            }
            val summary = if (updatedCount > 0) {
                "Synced $updatedCount day(s) from Sheet"
            } else {
                "Sheet up to date (${result.rows.size} checked)"
            }
            syncPreferences.saveBodyPullResult(System.currentTimeMillis(), summary)
            WebhookActionOutcome(succeeded = true, message = summary, retryable = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = "Sheet pull failed: ${e.message ?: e.javaClass.simpleName}"
            syncPreferences.saveBodyPullResult(System.currentTimeMillis(), msg)
            WebhookActionOutcome(succeeded = false, message = msg, retryable = true)
        }
    }

    /** Run UsageStats + Health Connect sleep inference for [date] and persist if no MANUAL entry exists. */
    suspend fun captureAutoSleepForDate(date: LocalDate): Boolean = withContext(Dispatchers.IO) {
        val dataSource = AndroidSleepDataSource(context)
        if (!dataSource.hasUsageAccess()) return@withContext false
        val offset = syncPreferences.load().sleepFallAsleepOffsetMinutes
        val inferred = dataSource.inferSleepForDate(date, offset) ?: return@withContext false
        applyAutoSleepIfAllowed(date.toString(), inferred, syncToWebhook = true)
    }

    /**
     * Safely reset a MANUAL sleep record back to AUTO only if UsageStats/Health Connect can
     * actually infer a valid night for [date]; preserves the existing MANUAL night otherwise.
     */
    suspend fun resetSleepToAutoIfAvailable(
        date: LocalDate,
        inferOverride: (suspend (LocalDate, Int) -> InferredSleep?)? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        val offset = syncPreferences.load().sleepFallAsleepOffsetMinutes
        val inferred = if (inferOverride != null) {
            inferOverride(date, offset)
        } else {
            val dataSource = AndroidSleepDataSource(context)
            if (!dataSource.hasUsageAccess()) return@withContext false
            dataSource.inferSleepForDate(date, offset)
        } ?: return@withContext false

        val dateKey = date.toString()
        db.withTransaction {
            val existing = bodyMetricDao.getByDate(dateKey)
            val updated = (existing ?: BodyMetricEntity(date = dateKey)).copy(
                sleepHours = inferred.hours,
                sleepStartMinutes = inferred.startMinutes,
                sleepEndMinutes = inferred.endMinutes,
                sleepSource = "AUTO",
            )
            bodyMetricDao.upsert(updated)
        }
        true
    }

    /**
     * Backfill auto-inferred sleep across `[today - daysBack .. today]` (default past 7 days through today)
     * whenever Usage Access is granted. Saves every night returning a valid sleep block (>= 3.0h)
     * that does not already have a MANUAL entry in Room, and returns ISO dates that changed locally
     * so callers can enqueue non-blocking background webhook sync.
     */
    suspend fun backfillAutoSleepWindow(
        today: LocalDate,
        daysBack: Long = 7L,
        forceRecalculateAuto: Boolean = false,
        hasUsageAccessCheck: () -> Boolean = { AndroidSleepDataSource(context).hasUsageAccess() },
        inferForDate: suspend (LocalDate, Int) -> InferredSleep? = { targetDate, offset ->
            AndroidSleepDataSource(context).inferSleepForDate(targetDate, offset)
        },
    ): List<String> = withContext(Dispatchers.IO) {
        if (!hasUsageAccessCheck()) return@withContext emptyList()
        val offset = syncPreferences.load().sleepFallAsleepOffsetMinutes
        val writtenDates = mutableListOf<String>()
        for (dayOffset in daysBack downTo 0L) {
            val targetDate = today.minusDays(dayOffset)
            val dateKey = targetDate.toString()
            val existing = bodyMetricDao.getByDate(dateKey)
            if (existing != null && existing.sleepHours != null) {
                if (existing.sleepSource == "MANUAL") continue
                // Always refresh today and yesterday so truncated early-morning captures self-correct; skip older AUTO days.
                if (targetDate.isBefore(today.minusDays(1)) && !forceRecalculateAuto) continue
            }
            val inferred = runCatching { inferForDate(targetDate, offset) }.getOrNull() ?: continue
            val saved = applyAutoSleepIfAllowed(
                date = dateKey,
                inferred = inferred,
                syncToWebhook = false,
            )
            if (saved) {
                writtenDates.add(dateKey)
            }
        }
        writtenDates
    }

    /** Persist a manual sleep override (`sleepSource = "MANUAL"`) locally in Room immediately. */
    suspend fun saveManualSleepLocal(
        date: String,
        hours: Double,
        startMinutes: Int?,
        endMinutes: Int?,
    ): BodyMetricEntity = withContext(Dispatchers.IO) {
        db.withTransaction {
            val existing = bodyMetricDao.getByDate(date)
            val merged = (existing ?: BodyMetricEntity(date = date)).copy(
                sleepHours = hours,
                sleepStartMinutes = startMinutes,
                sleepEndMinutes = endMinutes,
                sleepSource = "MANUAL",
            )
            bodyMetricDao.upsert(merged)
            merged
        }
    }

    /** Clear sleep fields for [date] while preserving weight/waist; deletes row if all fields become empty. */
    suspend fun clearSleepLocal(date: String): BodyMetricEntity? = withContext(Dispatchers.IO) {
        db.withTransaction {
            val existing = bodyMetricDao.getByDate(date) ?: return@withTransaction null
            val cleared = existing.copy(
                sleepHours = null,
                sleepStartMinutes = null,
                sleepEndMinutes = null,
                sleepSource = "MANUAL",
            )
            if (!cleared.hasAnyData()) {
                bodyMetricDao.delete(existing)
                return@withTransaction null
            }
            bodyMetricDao.upsert(cleared)
            cleared
        }
    }

    /** Save a manual sleep override (`sleepSource = "MANUAL"`), preserving weight/waist, and POST to webhook. */
    suspend fun saveManualSleepAndSync(
        date: String,
        hours: Double,
        startMinutes: Int?,
        endMinutes: Int?,
    ): WebhookActionOutcome {
        val saved = saveManualSleepLocal(date, hours, startMinutes, endMinutes)
        return syncBodyMetricByDate(saved.date, writeWeightToHealthConnect = false)
    }

    /** Export all logged sets in exact FitNotes CSV schema (10 columns). */
    suspend fun exportFitNotesCsv(): String = withContext(Dispatchers.IO) {
        val rows = setDao.getAllSetsWithExerciseOnce().map { it.toFitNotesRow(includeLoggedTime = false) }
        FitNotesCsv.export(rows, includeLoggedTime = false)
    }

    /** Export all logged sets with the 11th `Logged Time` column for webhook sync and ZIP backups. */
    suspend fun exportWorkoutsCsvWithTimestamps(): String = withContext(Dispatchers.IO) {
        val rows = setDao.getAllSetsWithExerciseOnce().map { it.toFitNotesRow(includeLoggedTime = true) }
        FitNotesCsv.export(rows, includeLoggedTime = true)
    }

    /** Export all day templates and their ordered target exercises as CSV. */
    suspend fun exportTemplatesCsv(): String = withContext(Dispatchers.IO) {
        RepsCsvSchemas.exportTemplates(templateDao.getTemplatesWithExercisesOnce())
    }

    /** Export the full exercise catalog (including notes and archived state) as CSV. */
    suspend fun exportExercisesCsv(): String = withContext(Dispatchers.IO) {
        RepsCsvSchemas.exportExercises(exerciseDao.getAllOnce())
    }

    /** Export all body and sleep metrics as Reps wide CSV. */
    suspend fun exportBodyMetricsCsv(): String = withContext(Dispatchers.IO) {
        RepsCsvSchemas.exportBodyMetrics(bodyMetricDao.getAllMetricsOnce())
    }

    /** Export all body weight and waist readings in exact FitNotes BodyTracker CSV format. */
    suspend fun exportFitNotesBodyTrackerCsv(): String = withContext(Dispatchers.IO) {
        RepsCsvSchemas.exportFitNotesBodyTracker(bodyMetricDao.getAllMetricsOnce())
    }

    /** Export all non-secret user-configurable app settings as CSV (omits webhook token). */
    suspend fun exportAppConfigCsv(): String = withContext(Dispatchers.IO) {
        RepsCsvSchemas.exportAppConfig(syncPreferences.load(), includeSecrets = false)
    }

    /** Export all CSV schemas (including FitNotes BodyTracker CSV) into one portable ZIP. */
    suspend fun exportAllCsvZip(outputStream: OutputStream) = withContext(Dispatchers.IO) {
        val allMetrics = bodyMetricDao.getAllMetricsOnce()
        val bundle = CsvBundleFiles(
            configCsv = RepsCsvSchemas.exportAppConfig(
                syncPreferences.load(),
                includeSecrets = false,
                includeWebhookUrl = false,
            ),
            exercisesCsv = RepsCsvSchemas.exportExercises(exerciseDao.getAllOnce()),
            templatesCsv = RepsCsvSchemas.exportTemplates(templateDao.getTemplatesWithExercisesOnce()),
            workoutsCsv = FitNotesCsv.export(
                rows = setDao.getAllSetsWithExerciseOnce().map { it.toFitNotesRow(includeLoggedTime = true) },
                includeLoggedTime = true,
            ),
            bodyMetricsCsv = RepsCsvSchemas.exportBodyMetrics(allMetrics),
            fitNotesBodyTrackerCsv = RepsCsvSchemas.exportFitNotesBodyTracker(allMetrics),
        )
        RepsCsvSchemas.writeCsvZipBundle(outputStream, bundle)
    }

    /** Import or update day templates from CSV, auto-creating missing exercises in one transaction. */
    suspend fun importTemplatesCsv(csvText: String): TemplatesImportSummary = withContext(Dispatchers.IO) {
        val parsed = RepsCsvSchemas.parseTemplates(csvText)
        if (parsed.rows.isEmpty()) {
            return@withContext TemplatesImportSummary(0, 0, 0, 0, parsed.skippedLines)
        }

        db.withTransaction {
            val existingExercises = exerciseDao.getAllOnce()
                .associateBy { it.name.trim().lowercase(Locale.ROOT) }
                .toMutableMap()
            val existingTemplates = templateDao.getAllTemplatesOnce()
                .associateBy { it.name.trim().lowercase(Locale.ROOT) }
                .toMutableMap()
            var nextTemplateSort = templateDao.getMaxSortOrder() + 1

            var createdExercises = 0
            var createdTemplates = 0
            var updatedTemplates = 0
            var totalItems = 0

            val groupedByTemplate = linkedMapOf<String, MutableList<com.cutstepssync.data.csv.TemplateCsvRow>>()
            parsed.rows.forEach { row ->
                val key = row.templateName.trim().lowercase(Locale.ROOT)
                groupedByTemplate.getOrPut(key) { mutableListOf() }.add(row)
            }

            groupedByTemplate.forEach { (tplKey, rows) ->
                val sortedRows = rows.sortedBy { it.sortOrder }
                val resolvedItems = mutableListOf<TemplateExerciseEntity>()
                val seenExerciseIds = mutableSetOf<Long>()

                sortedRows.forEach { row ->
                    val exKey = row.exerciseName.trim().lowercase(Locale.ROOT)
                    var exercise = existingExercises[exKey]
                    if (exercise == null) {
                        val insertedId = exerciseDao.insert(
                            ExerciseEntity(
                                name = row.exerciseName.trim(),
                                category = row.category.trim().ifEmpty { "Other" },
                                type = row.exerciseType,
                            ),
                        )
                        exercise = ExerciseEntity(
                            id = insertedId,
                            name = row.exerciseName.trim(),
                            category = row.category.trim().ifEmpty { "Other" },
                            type = row.exerciseType,
                        )
                        existingExercises[exKey] = exercise
                        createdExercises++
                    } else if (exercise.isArchived) {
                        val restored = exercise.copy(isArchived = false)
                        exerciseDao.update(restored)
                        exercise = restored
                        existingExercises[exKey] = restored
                    }

                    if (seenExerciseIds.add(exercise.id)) {
                        resolvedItems.add(
                            TemplateExerciseEntity(
                                templateId = 0L,
                                exerciseId = exercise.id,
                                sortOrder = resolvedItems.size,
                                targetSets = row.targetSets,
                                targetReps = row.targetReps,
                                targetRepsMax = row.targetRepsMax,
                                supersetGroup = row.supersetGroup,
                            ),
                        )
                    }
                }

                if (resolvedItems.isEmpty()) return@forEach

                val first = sortedRows.first()
                val existingTpl = existingTemplates[tplKey]
                if (existingTpl == null) {
                    val colorHex = first.accentColorHex ?: "#F5A623"
                    val savedId = templateDao.saveTemplateWithExercises(
                        template = TemplateEntity(
                            name = first.templateName.trim(),
                            accentColorHex = colorHex,
                            sortOrder = nextTemplateSort++,
                            lastUsedDate = first.lastUsedDate,
                        ),
                        items = resolvedItems,
                    )
                    existingTemplates[tplKey] = TemplateEntity(
                        id = savedId,
                        name = first.templateName.trim(),
                        accentColorHex = colorHex,
                        sortOrder = nextTemplateSort - 1,
                        lastUsedDate = first.lastUsedDate,
                    )
                    createdTemplates++
                } else {
                    val updatedTpl = existingTpl.copy(
                        accentColorHex = first.accentColorHex ?: existingTpl.accentColorHex,
                        lastUsedDate = first.lastUsedDate ?: existingTpl.lastUsedDate,
                    )
                    templateDao.saveTemplateWithExercises(
                        template = updatedTpl,
                        items = resolvedItems,
                    )
                    existingTemplates[tplKey] = updatedTpl
                    updatedTemplates++
                }
                totalItems += resolvedItems.size
            }

            TemplatesImportSummary(
                createdTemplates = createdTemplates,
                updatedTemplates = updatedTemplates,
                createdExercises = createdExercises,
                totalTemplateExercises = totalItems,
                skippedLines = parsed.skippedLines,
            )
        }
    }

    /** Import or update exercises (category, type, notes, archived state) from CSV. */
    suspend fun importExercisesCsv(csvText: String): ExercisesImportSummary = withContext(Dispatchers.IO) {
        val parsed = RepsCsvSchemas.parseExercises(csvText)
        if (parsed.rows.isEmpty()) {
            return@withContext ExercisesImportSummary(0, 0, 0, parsed.skippedLines)
        }

        db.withTransaction {
            val existingByKey = exerciseDao.getAllOnce()
                .associateBy { it.name.trim().lowercase(Locale.ROOT) }
                .toMutableMap()
            var created = 0
            var updated = 0
            var unchanged = 0

            parsed.rows.forEach { row ->
                val key = row.name.trim().lowercase(Locale.ROOT)
                val existing = existingByKey[key]
                if (existing == null) {
                    val cat = row.category?.trim()?.ifEmpty { "Other" } ?: "Other"
                    val exType = row.type ?: ExerciseType.WEIGHT_REPS
                    val exNotes = row.notes.orEmpty()
                    val exArchived = row.isArchived ?: false
                    val insertedId = exerciseDao.insert(
                        ExerciseEntity(
                            name = row.name.trim(),
                            category = cat,
                            type = exType,
                            notes = exNotes,
                            isArchived = exArchived,
                        ),
                    )
                    existingByKey[key] = ExerciseEntity(
                        id = insertedId,
                        name = row.name.trim(),
                        category = cat,
                        type = exType,
                        notes = exNotes,
                        isArchived = exArchived,
                    )
                    created++
                } else {
                    val merged = existing.copy(
                        category = row.category?.trim()?.takeIf { it.isNotEmpty() } ?: existing.category,
                        type = row.type ?: existing.type,
                        notes = row.notes?.takeIf { it.isNotBlank() } ?: existing.notes,
                        isArchived = row.isArchived ?: existing.isArchived,
                    )
                    if (merged != existing) {
                        exerciseDao.update(merged)
                        existingByKey[key] = merged
                        updated++
                    } else {
                        unchanged++
                    }
                }
            }

            ExercisesImportSummary(
                createdExercises = created,
                updatedExercises = updated,
                unchangedExercises = unchanged,
                skippedLines = parsed.skippedLines,
            )
        }
    }

    /** Import body and sleep metrics from CSV while preserving MANUAL sleep over AUTO imports. */
    suspend fun importBodyMetricsCsv(csvText: String): BodyMetricsImportSummary = withContext(Dispatchers.IO) {
        val parsed = RepsCsvSchemas.parseBodyMetrics(csvText)
        if (parsed.rows.isEmpty()) {
            return@withContext BodyMetricsImportSummary(0, 0, 0, parsed.skippedLines)
        }

        db.withTransaction {
            var created = 0
            var updated = 0
            var unchanged = 0

            parsed.rows.forEach { row ->
                val existing = bodyMetricDao.getByDate(row.date)
                if (existing == null) {
                    bodyMetricDao.upsert(row)
                    created++
                } else {
                    val existingIsManual = existing.sleepHours != null && existing.sleepSource == "MANUAL"
                    val canApplySleep = row.sleepHours != null && !(existingIsManual && row.sleepSource == "AUTO")
                    val sameDuration = row.sleepHours != null &&
                        existing.sleepHours != null &&
                        kotlin.math.abs(row.sleepHours - existing.sleepHours) <= 0.05
                    val merged = existing.copy(
                        weightKg = row.weightKg ?: existing.weightKg,
                        waistCm = row.waistCm ?: existing.waistCm,
                        notes = row.notes ?: existing.notes,
                        weightTimeMinutes = row.weightTimeMinutes ?: existing.weightTimeMinutes,
                        waistTimeMinutes = row.waistTimeMinutes ?: existing.waistTimeMinutes,
                        caloriesKcal = row.caloriesKcal ?: existing.caloriesKcal,
                        proteinGrams = row.proteinGrams ?: existing.proteinGrams,
                        sleepHours = if (canApplySleep) row.sleepHours else existing.sleepHours,
                        sleepStartMinutes = when {
                            !canApplySleep -> existing.sleepStartMinutes
                            row.sleepStartMinutes != null && row.sleepEndMinutes != null -> row.sleepStartMinutes
                            sameDuration -> existing.sleepStartMinutes
                            else -> null
                        },
                        sleepEndMinutes = when {
                            !canApplySleep -> existing.sleepEndMinutes
                            row.sleepStartMinutes != null && row.sleepEndMinutes != null -> row.sleepEndMinutes
                            sameDuration -> existing.sleepEndMinutes
                            else -> null
                        },
                        sleepSource = if (canApplySleep) row.sleepSource else existing.sleepSource,
                    )
                    if (merged != existing) {
                        bodyMetricDao.upsert(merged)
                        updated++
                    } else {
                        unchanged++
                    }
                }
            }

            BodyMetricsImportSummary(
                createdDays = created,
                updatedDays = updated,
                unchangedDays = unchanged,
                skippedLines = parsed.skippedLines,
            )
        }
    }

    /** Import validated app configuration settings from CSV into SyncPreferences. */
    suspend fun importAppConfigCsv(
        csvText: String,
        allowWebhookOverwrite: Boolean = true,
    ): AppConfigImportSummary = withContext(Dispatchers.IO) {
        val parsed = RepsCsvSchemas.parseAppConfig(csvText)
        var applied = 0
        var ignored = 0

        parsed.valuesByKey.forEach { (key, value) ->
            when (key) {
                RepsCsvSchemas.KEY_BARBELL_WEIGHT_KG -> {
                    val weight = value.toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..60.0 }
                    if (weight != null) {
                        syncPreferences.setBarbellWeightKg(weight)
                        applied++
                    } else {
                        ignored++
                    }
                }
                RepsCsvSchemas.KEY_AVAILABLE_PLATES_KG -> {
                    val parsedPlates = value.split(',', ';', ' ')
                        .mapNotNull { it.trim().toDoubleOrNull() }
                        .filter { it.isFinite() && it in 0.25..50.0 }
                        .distinct()
                        .sortedDescending()
                    if (parsedPlates.isNotEmpty()) {
                        syncPreferences.setAvailablePlatesKg(parsedPlates)
                        applied++
                    } else {
                        ignored++
                    }
                }
                RepsCsvSchemas.KEY_SLEEP_TARGET_HOURS -> {
                    val hours = value.toDoubleOrNull()?.takeIf { it.isFinite() && it in 4.0..12.0 }
                    if (hours != null) {
                        syncPreferences.setSleepTargetHours(hours)
                        applied++
                    } else {
                        ignored++
                    }
                }
                RepsCsvSchemas.KEY_SLEEP_OFFSET_MIN -> {
                    val mins = value.toIntOrNull()?.takeIf { it in 0..60 }
                    if (mins != null) {
                        syncPreferences.setSleepFallAsleepOffsetMinutes(mins)
                        applied++
                    } else {
                        ignored++
                    }
                }
                RepsCsvSchemas.KEY_THEME_PALETTE -> {
                    val resolved = com.cutstepssync.ui.theme.RepsPaletteId.parseKnownOrLegacy(value)
                    if (resolved != null) {
                        syncPreferences.setThemePaletteId(resolved.id)
                        applied++
                    } else {
                        ignored++
                    }
                }
                RepsCsvSchemas.KEY_THEME_MOTION -> {
                    val normalized = value.trim().lowercase(Locale.ROOT)
                    if (normalized in setOf("off", "subtle", "vivid")) {
                        syncPreferences.setThemeMotionLevel(normalized)
                        applied++
                    } else {
                        ignored++
                    }
                }
                RepsCsvSchemas.KEY_GYM_COMPANION -> {
                    val resolved = com.cutstepssync.ui.theme.GymCompanionId.parseKnownOrLegacy(value)
                    if (resolved != null) {
                        syncPreferences.setGymCompanionId(resolved.id)
                        applied++
                    } else {
                        ignored++
                    }
                }
                RepsCsvSchemas.KEY_COMPANION_COSMETIC -> {
                    val normalized = value.trim().lowercase(Locale.ROOT)
                    if (normalized in com.cutstepssync.ui.theme.CompanionCosmeticId.entries.map { it.id }.toSet()) {
                        syncPreferences.setCompanionCosmeticId(normalized)
                        applied++
                    } else {
                        ignored++
                    }
                }
                RepsCsvSchemas.KEY_GYRO_PARALLAX -> {
                    val parsedBool = when (value.trim().lowercase(Locale.ROOT)) {
                        "true", "1", "yes" -> true
                        "false", "0", "no" -> false
                        else -> null
                    }
                    if (parsedBool != null) {
                        syncPreferences.setGyroParallaxEnabled(parsedBool)
                        applied++
                    } else {
                        ignored++
                    }
                }
                RepsCsvSchemas.KEY_LIVE_WORKOUT_NOTIFICATION -> {
                    val parsedBool = RepsCsvSchemas.parseBoolean(value)
                    if (parsedBool != null) {
                        val effective = parsedBool &&
                            com.cutstepssync.notifications.WorkoutLiveNotification.hasPostPermission(context)
                        syncPreferences.setLiveWorkoutNotificationEnabled(effective)
                        applied++
                    } else {
                        ignored++
                    }
                }
                RepsCsvSchemas.KEY_SHEET_WEIGHT_PULL -> {
                    val parsedBool = RepsCsvSchemas.parseBoolean(value)
                    if (parsedBool != null) {
                        syncPreferences.setSheetWeightPullEnabled(parsedBool)
                        applied++
                    } else {
                        ignored++
                    }
                }
                RepsCsvSchemas.KEY_CIRCADIAN_SKY -> {
                    val parsedBool = RepsCsvSchemas.parseBoolean(value)
                    if (parsedBool != null) {
                        syncPreferences.setCircadianSkyEnabled(parsedBool)
                        applied++
                    } else {
                        ignored++
                    }
                }
                RepsCsvSchemas.KEY_LIVE_WEATHER_CITY -> {
                    syncPreferences.setLiveWeatherCity(value.trim())
                    applied++
                }
                RepsCsvSchemas.KEY_GUIDED_SESSIONS -> {
                    val parsedBool = when (value.trim().lowercase(Locale.ROOT)) {
                        "true", "1", "yes" -> true
                        "false", "0", "no" -> false
                        else -> null
                    }
                    if (parsedBool != null) {
                        syncPreferences.setGuidedSessionsEnabled(parsedBool)
                        applied++
                    } else {
                        ignored++
                    }
                }
                RepsCsvSchemas.KEY_HC_WRITE_BACK -> {
                    val enabled = RepsCsvSchemas.parseBoolean(value)
                    if (enabled != null) {
                        syncPreferences.setHealthConnectWriteBackEnabled(enabled)
                        applied++
                    } else {
                        ignored++
                    }
                }
                RepsCsvSchemas.KEY_WEBHOOK_URL -> {
                    if (!allowWebhookOverwrite) {
                        ignored++
                    } else {
                        val trimmed = value.trim()
                        val parsedUrl = trimmed.toHttpUrlOrNull()
                        val host = parsedUrl?.host?.lowercase(Locale.ROOT).orEmpty()
                        val isIpOrLocal = host.isEmpty() ||
                            host == "localhost" ||
                            host.endsWith(".local") ||
                            host.all { it.isDigit() || it == '.' } ||
                            host.contains(':')
                        val hostAllowed = parsedUrl != null && parsedUrl.isHttps && host.contains('.') && !isIpOrLocal
                        if (hostAllowed) {
                            syncPreferences.setWebhookUrl(trimmed)
                            applied++
                        } else {
                            ignored++
                        }
                    }
                }
                RepsCsvSchemas.KEY_WEBHOOK_TOKEN -> {
                    if (!allowWebhookOverwrite) {
                        ignored++
                    } else {
                        val trimmed = value.trim()
                        if (trimmed.isNotEmpty()) {
                            syncPreferences.setWebhookToken(trimmed)
                            applied++
                        } else {
                            ignored++
                        }
                    }
                }
                else -> ignored++
            }
        }

        AppConfigImportSummary(
            appliedKeys = applied,
            ignoredKeys = ignored,
            skippedLines = parsed.skippedLines,
        )
    }

    /** Auto-detect CSV schema from header row and import it into the corresponding store. */
    suspend fun importSmartCsv(csvText: String): UniversalImportSummary = withContext(Dispatchers.IO) {
        when (RepsCsvSchemas.detectCsvKind(csvText)) {
            DetectedCsvKind.WORKOUTS -> importFitNotesCsv(csvText).toUniversalSummary()
            DetectedCsvKind.TEMPLATES -> importTemplatesCsv(csvText).toUniversalSummary()
            DetectedCsvKind.EXERCISES -> importExercisesCsv(csvText).toUniversalSummary()
            DetectedCsvKind.BODY_METRICS -> importBodyMetricsCsv(csvText).toUniversalSummary()
            DetectedCsvKind.APP_CONFIG -> importAppConfigCsv(csvText).toUniversalSummary()
            DetectedCsvKind.UNKNOWN -> throw IllegalArgumentException(
                "Unrecognized CSV headers. Expected Workouts, Templates, Exercises, Body & Sleep, or App Config columns.",
            )
        }
    }

    /** Restore all recognized CSV files from a ZIP bundle atomically across Room, then apply config. */
    suspend fun importAllCsvZip(inputStream: InputStream): UniversalImportSummary = withContext(Dispatchers.IO) {
        val bundle = RepsCsvSchemas.readCsvZipBundle(inputStream)
        val hasAny = listOf(
            bundle.configCsv,
            bundle.exercisesCsv,
            bundle.templatesCsv,
            bundle.workoutsCsv,
            bundle.bodyMetricsCsv,
        ).any { it != null }
        if (!hasAny) {
            throw IllegalArgumentException("ZIP archive contained no recognized Reps or FitNotes CSV files.")
        }

        val lines = mutableListOf<String>()
        db.withTransaction {
            bundle.exercisesCsv?.let { csv ->
                val res = importExercisesCsv(csv)
                lines.add("Exercises: ${res.createdExercises} created, ${res.updatedExercises} updated")
            }
            bundle.templatesCsv?.let { csv ->
                val res = importTemplatesCsv(csv)
                lines.add("Templates: ${res.createdTemplates} created, ${res.updatedTemplates} updated (${res.totalTemplateExercises} items)")
            }
            bundle.workoutsCsv?.let { csv ->
                val res = importFitNotesCsv(csv, restoreArchived = false)
                lines.add("Workouts: ${res.importedSets} sets imported, ${res.skippedDuplicates} duplicates skipped")
            }
            bundle.bodyMetricsCsv?.let { csv ->
                val res = importBodyMetricsCsv(csv)
                lines.add("Body & Sleep: ${res.createdDays} added, ${res.updatedDays} updated")
            }
        }
        // Apply non-secret, non-endpoint preferences only after the Room transaction commits cleanly.
        bundle.configCsv?.let { csv ->
            val res = importAppConfigCsv(csv, allowWebhookOverwrite = false)
            lines.add(0, "Config: ${res.appliedKeys} applied, ${res.ignoredKeys} ignored")
        }

        UniversalImportSummary(
            title = "All CSVs Restored",
            lines = lines,
        )
    }

    /** POST the full FitNotes CSV to the Apps Script webhook and persist the sync outcome. */
    suspend fun syncWorkoutsWebhook(): WebhookActionOutcome = withContext(Dispatchers.IO) {
        if (syncPreferences.load().webhookUrl.isBlank()) {
            return@withContext WebhookActionOutcome(
                succeeded = true,
                message = "Saved locally (no webhook configured)",
                retryable = false,
            )
        }
        try {
            val csv = exportWorkoutsCsvWithTimestamps()
            val response = webhookClient.postWorkoutsCsv(csv)
            val msg = "HTTP ${response.httpCode} — ${response.responseBody}"
            syncPreferences.saveWorkoutsSyncResult(
                timestampMs = System.currentTimeMillis(),
                responseText = msg,
                succeeded = response.isSuccessful,
            )
            val retryable = !response.isSuccessful && response.isRetryable
            WebhookActionOutcome(response.isSuccessful, msg, retryable = retryable)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = "Workouts sync failed: ${e.message ?: e.javaClass.simpleName}"
            syncPreferences.saveWorkoutsSyncResult(
                timestampMs = System.currentTimeMillis(),
                responseText = msg,
                succeeded = false,
            )
            WebhookActionOutcome(false, msg, retryable = true)
        }
    }

    /** Finish a workout session: push workouts CSV to webhook and optionally write Health Connect ExerciseSessionRecord. */
    suspend fun finishWorkoutAndSync(
        date: String,
        title: String,
        notes: String?,
        writeToHealthConnect: Boolean,
    ): WebhookActionOutcome = withContext(Dispatchers.IO) {
        val webhookOutcome = syncWorkoutsWebhook()
        if (!writeToHealthConnect) return@withContext webhookOutcome

        val hcSaved = writeWorkoutSessionToHealthConnect(date, title, notes)
        val suffix = if (hcSaved) " · Health Connect session saved" else " · HC write skipped"
        webhookOutcome.copy(message = webhookOutcome.message + suffix)
    }

    /**
     * Parse and import a FitNotes CSV export safely with multiset deduplication,
     * automatic exercise creation + type inference, and full historical PR recalculation.
     */
    suspend fun importFitNotesCsv(
        csvText: String,
        restoreArchived: Boolean = true,
    ): CsvImportSummary = withContext(Dispatchers.IO) {
        val parsed = FitNotesCsv.parse(csvText)
        if (parsed.rows.isEmpty()) {
            return@withContext CsvImportSummary(0, 0, 0, parsed.skippedLines, 0)
        }

        db.withTransaction {
            val existingExercises = exerciseDao.getAllOnce()
                .associateBy { it.name.trim().lowercase() }
                .toMutableMap()
            val existingSets = setDao.getAllSetsWithExerciseOnce()

            // Multiset counts of existing rows so identical working sets (e.g. 3x8) are preserved
            // on first import while re-importing the same CSV adds zero duplicates.
            val existingCounts = mutableMapOf<String, Int>()
            existingSets.forEach { item ->
                val sig = FitNotesCsv.dedupeSignature(item.toFitNotesRow())
                existingCounts[sig] = (existingCounts[sig] ?: 0) + 1
            }

            val maxOrderByDayExercise = mutableMapOf<Pair<String, Long>, Int>()
            existingSets.forEach { item ->
                val key = item.set.date to item.set.exerciseId
                val currentMax = maxOrderByDayExercise[key] ?: 0
                if (item.set.setOrder > currentMax) {
                    maxOrderByDayExercise[key] = item.set.setOrder
                }
            }

            var createdExercises = 0
            val rowsByExerciseKey = parsed.rows.groupBy { it.exercise.trim().lowercase() }
            rowsByExerciseKey.forEach { (key, exRows) ->
                if (key !in existingExercises) {
                    val first = exRows.first()
                    val inferredType = FitNotesCsv.inferExerciseType(exRows)
                    val insertedId = exerciseDao.insert(
                        ExerciseEntity(
                            name = first.exercise.trim(),
                            category = first.category.trim().ifEmpty { "Other" },
                            type = inferredType,
                        ),
                    )
                    existingExercises[key] = ExerciseEntity(
                        id = insertedId,
                        name = first.exercise.trim(),
                        category = first.category.trim().ifEmpty { "Other" },
                        type = inferredType,
                    )
                    createdExercises++
                } else {
                    val existing = existingExercises.getValue(key)
                    if (restoreArchived && existing.isArchived) {
                        val restored = existing.copy(isArchived = false)
                        exerciseDao.update(restored)
                        existingExercises[key] = restored
                    }
                }
            }

            val seenInThisImport = mutableMapOf<String, Int>()
            val setsToInsert = mutableListOf<WorkoutSetEntity>()
            var skippedDuplicates = 0
            val affectedExerciseIds = mutableSetOf<Long>()

            parsed.rows.forEach { row ->
                val sig = FitNotesCsv.dedupeSignature(row)
                val seenCount = (seenInThisImport[sig] ?: 0) + 1
                seenInThisImport[sig] = seenCount
                val alreadyInDb = existingCounts[sig] ?: 0
                if (seenCount <= alreadyInDb) {
                    skippedDuplicates++
                    return@forEach
                }

                val exercise = existingExercises.getValue(row.exercise.trim().lowercase())
                val key = row.date to exercise.id
                val nextOrder = (maxOrderByDayExercise[key] ?: 0) + 1
                maxOrderByDayExercise[key] = nextOrder
                affectedExerciseIds.add(exercise.id)
                val resolvedTimestamp = row.loggedTime?.let {
                    WorkoutTimeAndText.parseClockTimeToEpochMs(row.date, it)
                } ?: 0L

                setsToInsert.add(
                    WorkoutSetEntity(
                        date = row.date,
                        exerciseId = exercise.id,
                        setOrder = nextOrder,
                        weightKg = row.weightKg,
                        reps = row.reps,
                        distance = row.distance,
                        distanceUnit = row.distanceUnit,
                        durationSec = row.durationSec,
                        comment = row.comment,
                        timestamp = resolvedTimestamp,
                    ),
                )
            }

            if (setsToInsert.isNotEmpty()) {
                setDao.insertAll(setsToInsert)
            }

            var totalPrs = 0
            affectedExerciseIds.forEach { exerciseId ->
                val updated = recalculatePrsForExercise(exerciseId)
                totalPrs += updated.count { it.isWeightPr || it.isRepPr || it.isE1rmPr }
            }

            CsvImportSummary(
                importedSets = setsToInsert.size,
                skippedDuplicates = skippedDuplicates,
                createdExercises = createdExercises,
                skippedMalformedLines = parsed.skippedLines,
                totalPrsFlagged = totalPrs,
            )
        }
    }

    /**
     * Import workouts, comments, body metrics, and routines/templates from a `.fitnotes`
     * SQLite backup inside one deduplicated Room transaction and recalculate PRs.
     */
    suspend fun importFitNotesSqliteFile(backupFile: File): SqliteImportSummary =
        withContext(Dispatchers.IO) {
            val backup = FitNotesSqliteImporter.readBackup(backupFile)
            db.withTransaction {
                val existingExercises = exerciseDao.getAllOnce()
                    .associateBy { it.name.trim().lowercase(Locale.ROOT) }
                    .toMutableMap()
                val existingSets = setDao.getAllSetsWithExerciseOnce()

                val existingCounts = mutableMapOf<String, Int>()
                existingSets.forEach { item ->
                    val sig = FitNotesCsv.dedupeSignature(item.toFitNotesRow())
                    existingCounts[sig] = (existingCounts[sig] ?: 0) + 1
                }

                val maxOrderByDayExercise = mutableMapOf<Pair<String, Long>, Int>()
                existingSets.forEach { item ->
                    val key = item.set.date to item.set.exerciseId
                    val currentMax = maxOrderByDayExercise[key] ?: 0
                    if (item.set.setOrder > currentMax) {
                        maxOrderByDayExercise[key] = item.set.setOrder
                    }
                }

                var createdExercises = 0
                var importedExerciseNotes = 0
                backup.exercises.forEach { spec ->
                    val key = spec.name.trim().lowercase(Locale.ROOT)
                    if (key !in existingExercises) {
                        val insertedId = exerciseDao.insert(
                            ExerciseEntity(
                                name = spec.name.trim(),
                                category = spec.category.trim().ifEmpty { "Other" },
                                type = spec.type,
                                notes = spec.notes,
                            ),
                        )
                        existingExercises[key] = ExerciseEntity(
                            id = insertedId,
                            name = spec.name.trim(),
                            category = spec.category.trim().ifEmpty { "Other" },
                            type = spec.type,
                            notes = spec.notes,
                        )
                        createdExercises++
                        if (spec.notes.isNotBlank()) importedExerciseNotes++
                    } else {
                        val existing = existingExercises.getValue(key)
                        val needsUnarchive = existing.isArchived
                        val needsNote = spec.notes.isNotBlank() && existing.notes.isBlank()
                        if (needsUnarchive || needsNote) {
                            val updated = existing.copy(
                                isArchived = false,
                                notes = if (needsNote) spec.notes else existing.notes,
                            )
                            exerciseDao.update(updated)
                            existingExercises[key] = updated
                            if (needsNote) importedExerciseNotes++
                        }
                    }
                }

                val seenInImport = mutableMapOf<String, Int>()
                val setsToInsert = mutableListOf<WorkoutSetEntity>()
                var skippedDuplicates = 0
                val affectedExerciseIds = mutableSetOf<Long>()

                backup.sets.forEach { row ->
                    val sig = FitNotesCsv.dedupeSignature(row)
                    val seenCount = (seenInImport[sig] ?: 0) + 1
                    seenInImport[sig] = seenCount
                    val alreadyInDb = existingCounts[sig] ?: 0
                    if (seenCount <= alreadyInDb) {
                        skippedDuplicates++
                        return@forEach
                    }

                    val exercise = existingExercises.getValue(row.exercise.trim().lowercase(Locale.ROOT))
                    val key = row.date to exercise.id
                    val nextOrder = (maxOrderByDayExercise[key] ?: 0) + 1
                    maxOrderByDayExercise[key] = nextOrder
                    affectedExerciseIds.add(exercise.id)
                    val resolvedTimestamp = row.loggedTime?.let {
                        WorkoutTimeAndText.parseClockTimeToEpochMs(row.date, it)
                    } ?: 0L

                    setsToInsert.add(
                        WorkoutSetEntity(
                            date = row.date,
                            exerciseId = exercise.id,
                            setOrder = nextOrder,
                            weightKg = row.weightKg,
                            reps = row.reps,
                            distance = row.distance,
                            distanceUnit = row.distanceUnit,
                            durationSec = row.durationSec,
                            comment = row.comment,
                            timestamp = resolvedTimestamp,
                        ),
                    )
                }

                if (setsToInsert.isNotEmpty()) {
                    setDao.insertAll(setsToInsert)
                }

                var totalPrs = 0
                affectedExerciseIds.forEach { exerciseId ->
                    val updated = recalculatePrsForExercise(exerciseId)
                    totalPrs += updated.count { it.isWeightPr || it.isRepPr || it.isE1rmPr }
                }

                var importedBodyMetrics = 0
                backup.bodyMetrics.forEach { metric ->
                    val existing = bodyMetricDao.getByDate(metric.date)
                    val merged = if (existing == null) {
                        metric
                    } else {
                        val hasExistingManualSleep = existing.sleepHours != null && existing.sleepSource == "MANUAL"
                        val shouldImportSleep = metric.sleepHours != null && !(hasExistingManualSleep && metric.sleepSource == "AUTO")
                        val sameDuration = metric.sleepHours != null &&
                            existing.sleepHours != null &&
                            kotlin.math.abs(metric.sleepHours - existing.sleepHours) <= 0.05
                        existing.copy(
                            weightKg = metric.weightKg ?: existing.weightKg,
                            waistCm = metric.waistCm ?: existing.waistCm,
                            sleepHours = if (shouldImportSleep) metric.sleepHours else existing.sleepHours,
                            sleepStartMinutes = when {
                                !shouldImportSleep -> existing.sleepStartMinutes
                                metric.sleepStartMinutes != null && metric.sleepEndMinutes != null -> metric.sleepStartMinutes
                                sameDuration -> existing.sleepStartMinutes
                                else -> null
                            },
                            sleepEndMinutes = when {
                                !shouldImportSleep -> existing.sleepEndMinutes
                                metric.sleepStartMinutes != null && metric.sleepEndMinutes != null -> metric.sleepEndMinutes
                                sameDuration -> existing.sleepEndMinutes
                                else -> null
                            },
                            sleepSource = if (shouldImportSleep) metric.sleepSource else existing.sleepSource,
                            notes = metric.notes ?: existing.notes,
                            weightTimeMinutes = metric.weightTimeMinutes ?: existing.weightTimeMinutes,
                            waistTimeMinutes = metric.waistTimeMinutes ?: existing.waistTimeMinutes,
                            caloriesKcal = metric.caloriesKcal ?: existing.caloriesKcal,
                            proteinGrams = metric.proteinGrams ?: existing.proteinGrams,
                        )
                    }
                    if (existing == null || merged != existing) {
                        bodyMetricDao.upsert(merged)
                        importedBodyMetrics++
                    }
                }

                val existingTemplateNames = templateDao.getAllTemplatesOnce()
                    .map { it.name.trim().lowercase(Locale.ROOT) }
                    .toMutableSet()
                var nextSortOrder = templateDao.getMaxSortOrder() + 1
                var importedTemplates = 0

                backup.templates.forEach { tpl ->
                    val tplKey = tpl.name.trim().lowercase(Locale.ROOT)
                    if (tplKey in existingTemplateNames) return@forEach
                    val resolvedItems = tpl.exercises.mapIndexedNotNull { idx, item ->
                        val ex = existingExercises[item.exerciseName.trim().lowercase(Locale.ROOT)]
                            ?: return@mapIndexedNotNull null
                        TemplateExerciseEntity(
                            templateId = 0L,
                            exerciseId = ex.id,
                            sortOrder = idx,
                            targetSets = item.targetSets,
                            targetReps = item.targetReps,
                            targetRepsMax = item.targetRepsMax,
                            supersetGroup = item.supersetGroup,
                        )
                    }
                    if (resolvedItems.isNotEmpty()) {
                        templateDao.saveTemplateWithExercises(
                            template = TemplateEntity(
                                name = tpl.name.trim(),
                                accentColorHex = "#F5B041",
                                sortOrder = nextSortOrder++,
                            ),
                            items = resolvedItems,
                        )
                        existingTemplateNames.add(tplKey)
                        importedTemplates++
                    }
                }

                SqliteImportSummary(
                    importedSets = setsToInsert.size,
                    skippedDuplicateSets = skippedDuplicates,
                    createdExercises = createdExercises,
                    importedComments = setsToInsert.count { !it.comment.isNullOrBlank() } + importedExerciseNotes,
                    importedBodyMetrics = importedBodyMetrics,
                    importedTemplates = importedTemplates,
                    totalPrsFlagged = totalPrs,
                )
            }.also {
                backup.defaultBarbellWeightKg?.let { barKg ->
                    syncPreferences.setBarbellWeightKg(barKg)
                }
            }
        }

    /** Create a consistent local SQLite snapshot file before opening destination SAF streams. */
    suspend fun createRawDatabaseSnapshot(): File = withContext(Dispatchers.IO) {
        db.createRawDatabaseSnapshot(context)
    }

    /** Export the raw SQLite database file after checkpointing WAL frames. */
    suspend fun exportRawDatabase(outputStream: OutputStream) = withContext(Dispatchers.IO) {
        db.exportRawDatabase(context, outputStream)
    }

    private suspend fun recalculatePrsForExercise(exerciseId: Long): List<WorkoutSetEntity> {
        val allForExercise = setDao.getSetsForExerciseOnce(exerciseId)
        val recalculated = WorkoutAnalytics.recalculatePrFlags(allForExercise)
        val changed = recalculated.zip(
            allForExercise.sortedWith(
                compareBy({ it.date }, { it.setOrder }, { it.timestamp }, { it.id }),
            ),
        ).filter { (after, before) -> after != before }.map { it.first }
        if (changed.isNotEmpty()) {
            setDao.updateAll(changed)
        }
        return recalculated
    }

    private fun WorkoutSetWithExercise.toFitNotesRow(includeLoggedTime: Boolean = false): FitNotesCsvRow = FitNotesCsvRow(
        date = set.date,
        exercise = exercise.name,
        category = exercise.category,
        weightKg = set.weightKg,
        reps = set.reps,
        distance = set.distance,
        distanceUnit = set.distanceUnit,
        durationSec = set.durationSec,
        comment = set.comment,
        loggedTime = if (includeLoggedTime) {
            WorkoutTimeAndText.formatSameDayClockTimeHms(set.date, set.timestamp)
        } else {
            null
        },
    )
}
