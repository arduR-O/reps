package app.reps.data

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.room.withTransaction
import app.reps.data.db.AppSettingEntity
import app.reps.data.db.BodyEntryEntity
import app.reps.data.db.DailyStepsCacheEntity
import app.reps.data.db.DayTemplateEntity
import app.reps.data.db.DayTemplateItemEntity
import app.reps.data.db.ExerciseEntity
import app.reps.data.db.JoinedDaySlotRow
import app.reps.data.db.JoinedSetRow
import app.reps.data.db.JoinedTemplateItemRow
import app.reps.data.db.RepsDatabase
import app.reps.data.db.SleepEntryEntity
import app.reps.data.db.SyncStreamStatusEntity
import app.reps.data.db.WorkoutDaySlotEntity
import app.reps.data.db.WorkoutSetEntity
import app.reps.data.fitnotes.FitNotesSqliteImportSummary
import app.reps.data.fitnotes.FitNotesSqliteImporter
import app.reps.data.health.HealthConnectGateway
import app.reps.data.health.UsageStatsGateway
import app.reps.data.sync.RepsSyncWorker
import app.reps.data.sync.WebhookCallResult
import app.reps.data.sync.WebhookClient
import app.reps.domain.csv.CsvFormatKind
import app.reps.domain.csv.CsvSchemas
import app.reps.domain.csv.ParsedBodySleepCsvRow
import app.reps.domain.csv.ParsedExerciseCsvRow
import app.reps.domain.csv.ParsedFitNotesBodyDay
import app.reps.domain.csv.ParsedTemplateCsvRow
import app.reps.domain.csv.ParsedWorkoutCsvRow
import app.reps.domain.math.StrengthMath
import app.reps.domain.model.DefaultExercises
import app.reps.domain.model.DistanceUnit
import app.reps.domain.model.ExerciseType
import app.reps.domain.model.LoggedSetRecord
import app.reps.domain.model.MuscleGroup
import app.reps.domain.model.NumberFormatters
import app.reps.domain.model.SleepSource
import app.reps.domain.model.SyncRunState
import app.reps.domain.model.SyncStream
import app.reps.domain.model.WeightSource
import app.reps.domain.sleep.SleepInferenceEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val MAX_ZIP_TOTAL_BYTES = 32L * 1024L * 1024L
private const val MAX_ZIP_CSV_ENTRIES = 32

/** Define how loading a template merges with existing exercises on a date. */
enum class TemplateLoadMode {
    REPLACE,
    APPEND,
}

/** Represent an editable exercise target row inside a Day Template draft. */
@Immutable
data class TemplateDraftItem(
    val exerciseId: Long,
    val targetSets: Int = 3,
    val repRangeMin: Int = 8,
    val repRangeMax: Int = 12,
)

/** Hold an undo snapshot for an exercise removed from one workout day. */
data class RemovedDayExerciseSnapshot(
    val date: String,
    val exerciseId: Long,
    val slot: WorkoutDaySlotEntity?,
    val removedSets: List<WorkoutSetEntity>,
)

/** Hold an undo snapshot for a mid-workout exercise swap on one date. */
data class SwappedDayExerciseSnapshot(
    val date: String,
    val oldExerciseId: Long,
    val newExerciseId: Long,
    val previousSlots: List<WorkoutDaySlotEntity>,
    val reassignedSetsBeforeSwap: List<WorkoutSetEntity>,
)

/** Hold an undo snapshot for a deleted Day Template and its target items. */
data class DeletedTemplateSnapshot(
    val template: DayTemplateEntity,
    val items: List<DayTemplateItemEntity>,
)

/** Summarize row counts after importing a single CSV file. */
@Immutable
data class CsvImportSummary(
    val format: CsvFormatKind,
    val rowsImported: Int,
    val rowsSkipped: Int,
)

/** Summarize datasets restored from a Full ZIP backup archive. */
@Immutable
data class ZipRestoreSummary(
    val filesProcessed: Int,
    val totalRowsImported: Int,
)

/** Coordinate local Room persistence, PR calculation, backups, and sheet sync. */
class RepsRepository(
    private val appContext: Context,
    val database: RepsDatabase,
    val healthConnectGateway: HealthConnectGateway = HealthConnectGateway(appContext),
    val usageStatsGateway: UsageStatsGateway = UsageStatsGateway(appContext),
    private val webhookClient: WebhookClient = WebhookClient(),
) {
    private val dao = database.repsDao()
    private val sleepCaptureMutex = Mutex()
    private val syncMutex = Mutex()

    private val fitNotesImporter = FitNotesSqliteImporter(
        context = appContext,
        database = database,
        recalculateAllPrsInTransaction = { recalculateAllPrsInternal() },
    )

    /** Observe all exercises ordered with active items before archived ones. */
    fun observeExercises(): Flow<List<ExerciseEntity>> = dao.observeExercises()

    /** Observe planned and active exercise slots for [date]. */
    fun observeDaySlots(date: LocalDate): Flow<List<JoinedDaySlotRow>> = dao.observeDaySlots(date.toString())

    /** Observe all logged sets joined with exercise metadata on [date]. */
    fun observeSetsForDate(date: LocalDate): Flow<List<JoinedSetRow>> = dao.observeSetsForDate(date.toString())

    /** Observe all logged sets across history ordered chronologically. */
    fun observeAllJoinedSets(): Flow<List<JoinedSetRow>> = dao.observeAllJoinedSets()

    /** Observe all saved Day Template headers ordered by sort position. */
    fun observeTemplates(): Flow<List<DayTemplateEntity>> = dao.observeTemplates()

    /** Observe all Day Template exercise items joined with exercise metadata. */
    fun observeAllJoinedTemplateItems(): Flow<List<JoinedTemplateItemRow>> = dao.observeAllJoinedTemplateItems()

    /** Observe daily body weight and waist entries ordered newest first. */
    fun observeBodyEntries(): Flow<List<BodyEntryEntity>> = dao.observeBodyEntries()

    /** Observe nightly sleep records ordered newest first. */
    fun observeSleepEntries(): Flow<List<SleepEntryEntity>> = dao.observeSleepEntries()

    /** Observe cached Health Connect step totals for recent days. */
    fun observeRecentSteps(): Flow<List<DailyStepsCacheEntity>> = dao.observeRecentSteps()

    /** Observe persisted webhook sync statuses for all four streams. */
    fun observeSyncStatuses(): Flow<List<SyncStreamStatusEntity>> = dao.observeSyncStatuses()

    /** Observe typed application configuration backed by Room settings. */
    fun observeConfig(): Flow<AppConfigSnapshot> = dao.observeSettings().map { rows ->
        AppConfigSnapshot.fromMap(rows.associate { it.key to it.value })
    }

    /** Load a point-in-time snapshot of application configuration. */
    suspend fun loadConfig(): AppConfigSnapshot =
        AppConfigSnapshot.fromMap(dao.getAllSettings().associate { it.key to it.value })

    /** Seed the default exercise catalog once when the database is empty. */
    suspend fun ensureSeeded() {
        if (dao.countExercises() > 0) return
        database.withTransaction {
            if (dao.countExercises() == 0) {
                for (seed in DefaultExercises.ALL) {
                    dao.insertExercise(
                        ExerciseEntity(
                            name = seed.name,
                            categoryName = seed.category,
                            muscleGroup = seed.muscleGroup.name,
                            exerciseType = seed.type.name,
                            formCues = seed.formCues,
                        ),
                    )
                }
            }
        }
    }

    /** Persist a single key-value setting in Room. */
    suspend fun saveSetting(key: String, value: String) {
        dao.upsertSetting(AppSettingEntity(key = key, value = value))
    }

    /** Persist custom barbell weight and active gym plate denominations. */
    suspend fun savePlateCalculatorConfig(barbellKg: Double, platesKg: List<Double>) {
        val cleanBar = NumberFormatters.formatDecimal(barbellKg.coerceAtLeast(0.0), minDecimals = 1, maxDecimals = 2)
        val cleanPlates = platesKg
            .filter { it > 0.0 }
            .distinct()
            .sortedDescending()
            .joinToString(",") { NumberFormatters.formatDecimal(it, maxDecimals = 2) }
        dao.upsertSettings(
            listOf(
                AppSettingEntity(SettingsKeys.BARBELL_WEIGHT_KG, cleanBar),
                AppSettingEntity(SettingsKeys.AVAILABLE_PLATES_KG, cleanPlates),
            ),
        )
    }

    /** Persist nightly sleep target hours and fall-asleep latency offset. */
    suspend fun saveSleepConfig(targetHours: Double, fallAsleepOffsetMin: Int) {
        dao.upsertSettings(
            listOf(
                AppSettingEntity(
                    SettingsKeys.SLEEP_TARGET_HOURS,
                    NumberFormatters.formatDecimal(targetHours.coerceIn(3.0, 14.0), minDecimals = 1, maxDecimals = 2),
                ),
                AppSettingEntity(
                    SettingsKeys.SLEEP_FALL_ASLEEP_OFFSET_MIN,
                    fallAsleepOffsetMin.coerceIn(0, 60).toString(),
                ),
            ),
        )
    }

    /** Persist Google Apps Script webhook URL and authentication token. */
    suspend fun saveWebhookConfig(url: String, token: String) {
        dao.upsertSettings(
            listOf(
                AppSettingEntity(SettingsKeys.WEBHOOK_URL, url.trim()),
                AppSettingEntity(SettingsKeys.WEBHOOK_TOKEN, token.trim()),
            ),
        )
    }

    /**
     * Create or update an exercise definition and recalculate PRs on type change.
     *
     * @throws IllegalArgumentException When [name] is blank or conflicts on edit.
     * @throws IllegalStateException When [id] does not exist in Room.
     */
    suspend fun saveExercise(
        id: Long?,
        name: String,
        categoryName: String,
        muscleGroup: MuscleGroup,
        exerciseType: ExerciseType,
        formCues: String,
        isArchived: Boolean = false,
    ): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Exercise name cannot be blank." }
        return database.withTransaction {
            val duplicate = dao.findExerciseByName(cleanName)
            if (id == null) {
                if (duplicate != null) {
                    val typeChanged = duplicate.exerciseType != exerciseType.name
                    val updated = duplicate.copy(
                        categoryName = categoryName.ifBlank { muscleGroup.displayName },
                        muscleGroup = muscleGroup.name,
                        exerciseType = exerciseType.name,
                        formCues = formCues.trim(),
                        isArchived = false,
                    )
                    dao.updateExercise(updated)
                    if (typeChanged) {
                        recalculateExercisePrsInternal(duplicate.id)
                    }
                    duplicate.id
                } else {
                    dao.insertExercise(
                        ExerciseEntity(
                            name = cleanName,
                            categoryName = categoryName.ifBlank { muscleGroup.displayName },
                            muscleGroup = muscleGroup.name,
                            exerciseType = exerciseType.name,
                            formCues = formCues.trim(),
                            isArchived = isArchived,
                        ),
                    )
                }
            } else {
                val existing = dao.getExerciseById(id) ?: error("Exercise not found.")
                require(duplicate == null || duplicate.id == id) {
                    "An exercise named \"$cleanName\" already exists."
                }
                val typeChanged = existing.exerciseType != exerciseType.name
                dao.updateExercise(
                    existing.copy(
                        name = cleanName,
                        categoryName = categoryName.ifBlank { muscleGroup.displayName },
                        muscleGroup = muscleGroup.name,
                        exerciseType = exerciseType.name,
                        formCues = formCues.trim(),
                        isArchived = isArchived,
                    ),
                )
                if (typeChanged) {
                    recalculateExercisePrsInternal(id)
                }
                id
            }
        }
    }

    /** Update saved form cues for [exerciseId]. */
    suspend fun updateExerciseFormCues(exerciseId: Long, cues: String) {
        val existing = dao.getExerciseById(exerciseId) ?: return
        dao.updateExercise(existing.copy(formCues = cues.trim()))
    }

    /** Archive or unarchive [exerciseId] in the exercise library. */
    suspend fun setExerciseArchived(exerciseId: Long, archived: Boolean) {
        val existing = dao.getExerciseById(exerciseId) ?: return
        dao.updateExercise(existing.copy(isArchived = archived))
    }

    /** Append [exerciseId] to [date]'s session plan if not already present. */
    suspend fun addExerciseToDay(
        date: LocalDate,
        exerciseId: Long,
        targetSets: Int? = null,
        repRangeMin: Int? = null,
        repRangeMax: Int? = null,
    ) {
        val dateStr = date.toString()
        database.withTransaction {
            if (dao.findDaySlot(dateStr, exerciseId) == null) {
                val nextOrder = dao.maxDaySlotOrder(dateStr) + 1
                dao.upsertDaySlot(
                    WorkoutDaySlotEntity(
                        date = dateStr,
                        exerciseId = exerciseId,
                        sortOrder = nextOrder,
                        targetSets = targetSets,
                        repRangeMin = repRangeMin,
                        repRangeMax = repRangeMax,
                    ),
                )
            }
        }
    }

    /** Reorder exercises within [date]'s session to match [orderedExerciseIds]. */
    suspend fun reorderDayExercises(date: LocalDate, orderedExerciseIds: List<Long>) {
        val dateStr = date.toString()
        database.withTransaction {
            val slotsByEx = dao.getDaySlots(dateStr).associateBy { it.exerciseId }
            orderedExerciseIds.forEachIndexed { idx, exId ->
                val existing = slotsByEx[exId]
                if (existing != null) {
                    dao.upsertDaySlot(existing.copy(sortOrder = idx))
                } else {
                    dao.upsertDaySlot(
                        WorkoutDaySlotEntity(
                            date = dateStr,
                            exerciseId = exId,
                            sortOrder = idx,
                        ),
                    )
                }
            }
        }
    }

    /**
     * Swap [oldExerciseId] for [newExerciseId] on [date] and return an Undo snapshot.
     *
     * When [moveLoggedSets] is `true`, migrates today's logged sets onto [newExerciseId]
     * and recalculates PRs for both exercises. When `false`, keeps already-logged sets on
     * [oldExerciseId] and inserts [newExerciseId] immediately after it for remaining sets.
     */
    suspend fun swapExerciseInDay(
        date: LocalDate,
        oldExerciseId: Long,
        newExerciseId: Long,
        moveLoggedSets: Boolean = true,
    ): SwappedDayExerciseSnapshot? {
        if (oldExerciseId == newExerciseId) return null
        val dateStr = date.toString()
        val snapshot = database.withTransaction {
            val previousSlots = dao.getDaySlots(dateStr)
            val oldSlot = previousSlots.firstOrNull { it.exerciseId == oldExerciseId }
            val existingTargetSlot = previousSlots.firstOrNull { it.exerciseId == newExerciseId }
            val oldSets = dao.getRawSetsForDateAndExercise(dateStr, oldExerciseId)

            if (moveLoggedSets || oldSets.isEmpty()) {
                val orderToKeep = oldSlot?.sortOrder ?: (dao.maxDaySlotOrder(dateStr) + 1)
                dao.deleteDaySlot(dateStr, oldExerciseId)
                if (existingTargetSlot == null) {
                    dao.upsertDaySlot(
                        WorkoutDaySlotEntity(
                            date = dateStr,
                            exerciseId = newExerciseId,
                            sortOrder = orderToKeep,
                            targetSets = oldSlot?.targetSets,
                            repRangeMin = oldSlot?.repRangeMin,
                            repRangeMax = oldSlot?.repRangeMax,
                            templateSource = oldSlot?.templateSource.orEmpty(),
                        ),
                    )
                }
                if (oldSets.isNotEmpty()) {
                    var nextTargetSetOrder = dao.maxSetOrder(dateStr, newExerciseId) + 1
                    for (oldSet in oldSets) {
                        dao.updateSet(
                            oldSet.copy(
                                exerciseId = newExerciseId,
                                setOrder = nextTargetSetOrder++,
                            ),
                        )
                    }
                    recalculateExercisePrsInternal(oldExerciseId)
                    recalculateExercisePrsInternal(newExerciseId)
                }
                SwappedDayExerciseSnapshot(
                    date = dateStr,
                    oldExerciseId = oldExerciseId,
                    newExerciseId = newExerciseId,
                    previousSlots = previousSlots,
                    reassignedSetsBeforeSwap = oldSets,
                )
            } else {
                val anchorOrder = oldSlot?.sortOrder ?: (dao.maxDaySlotOrder(dateStr) + 1)
                if (existingTargetSlot == null) {
                    for (slot in previousSlots) {
                        if (slot.sortOrder > anchorOrder) {
                            dao.upsertDaySlot(slot.copy(sortOrder = slot.sortOrder + 1))
                        }
                    }
                    val remainingSets = oldSlot?.targetSets?.let { (it - oldSets.size).coerceAtLeast(1) }
                    if (oldSlot?.targetSets != null) {
                        dao.upsertDaySlot(oldSlot.copy(targetSets = oldSets.size))
                    }
                    dao.upsertDaySlot(
                        WorkoutDaySlotEntity(
                            date = dateStr,
                            exerciseId = newExerciseId,
                            sortOrder = anchorOrder + 1,
                            targetSets = remainingSets,
                            repRangeMin = oldSlot?.repRangeMin,
                            repRangeMax = oldSlot?.repRangeMax,
                            templateSource = oldSlot?.templateSource.orEmpty(),
                        ),
                    )
                }
                SwappedDayExerciseSnapshot(
                    date = dateStr,
                    oldExerciseId = oldExerciseId,
                    newExerciseId = newExerciseId,
                    previousSlots = previousSlots,
                    reassignedSetsBeforeSwap = emptyList(),
                )
            }
        }
        if (snapshot.reassignedSetsBeforeSwap.isNotEmpty()) {
            RepsSyncWorker.enqueueSoon(appContext)
        }
        return snapshot
    }

    /** Restore day slots and any migrated sets from a mid-workout swap Undo snapshot. */
    suspend fun restoreSwappedExercise(snapshot: SwappedDayExerciseSnapshot) {
        database.withTransaction {
            dao.deleteAllDaySlotsForDate(snapshot.date)
            if (snapshot.previousSlots.isNotEmpty()) {
                dao.upsertDaySlots(snapshot.previousSlots)
            }
            for (originalSet in snapshot.reassignedSetsBeforeSwap) {
                val current = dao.getSetById(originalSet.id)
                if (current != null) {
                    dao.updateSet(
                        current.copy(
                            exerciseId = originalSet.exerciseId,
                            setOrder = originalSet.setOrder,
                        ),
                    )
                }
            }
            if (snapshot.reassignedSetsBeforeSwap.isNotEmpty()) {
                recalculateExercisePrsInternal(snapshot.oldExerciseId)
                recalculateExercisePrsInternal(snapshot.newExerciseId)
            }
        }
        if (snapshot.reassignedSetsBeforeSwap.isNotEmpty()) {
            RepsSyncWorker.enqueueSoon(appContext)
        }
    }

    /** Remove [exerciseId] and its sets on [date], returning an Undo snapshot. */
    suspend fun removeExerciseFromDay(date: LocalDate, exerciseId: Long): RemovedDayExerciseSnapshot {
        val dateStr = date.toString()
        val snapshot = database.withTransaction {
            val slot = dao.findDaySlot(dateStr, exerciseId)
            val sets = dao.getRawSetsForDateAndExercise(dateStr, exerciseId)
            dao.deleteDaySlot(dateStr, exerciseId)
            dao.deleteSetsForDateAndExercise(dateStr, exerciseId)
            if (sets.isNotEmpty()) {
                recalculateExercisePrsInternal(exerciseId)
            }
            RemovedDayExerciseSnapshot(dateStr, exerciseId, slot, sets)
        }
        if (snapshot.removedSets.isNotEmpty()) {
            RepsSyncWorker.enqueueSoon(appContext)
        }
        return snapshot
    }

    /** Restore a removed day exercise and its logged sets from [snapshot]. */
    suspend fun restoreRemovedDayExercise(snapshot: RemovedDayExerciseSnapshot) {
        database.withTransaction {
            if (snapshot.slot != null) {
                dao.upsertDaySlot(snapshot.slot)
            } else {
                dao.upsertDaySlot(
                    WorkoutDaySlotEntity(
                        date = snapshot.date,
                        exerciseId = snapshot.exerciseId,
                        sortOrder = dao.maxDaySlotOrder(snapshot.date) + 1,
                    ),
                )
            }
            for (set in snapshot.removedSets) {
                dao.insertSet(set)
            }
            if (snapshot.removedSets.isNotEmpty()) {
                recalculateExercisePrsInternal(snapshot.exerciseId)
            }
        }
        if (snapshot.removedSets.isNotEmpty()) {
            RepsSyncWorker.enqueueSoon(appContext)
        }
    }

    /** Delete all planned exercise slots on [date] that have zero logged sets. */
    suspend fun clearUnloggedPlannedExercises(date: LocalDate): Int =
        dao.deleteUnloggedDaySlots(date.toString())

    /** Append a logged set on [date] and recalculate personal records live. */
    suspend fun logSet(
        date: LocalDate,
        exerciseId: Long,
        weightKg: Double?,
        reps: Int?,
        distanceValue: Double?,
        distanceUnit: DistanceUnit?,
        durationSeconds: Int?,
        comment: String,
    ): Long {
        val dateStr = date.toString()
        val newId = database.withTransaction {
            if (dao.findDaySlot(dateStr, exerciseId) == null) {
                dao.upsertDaySlot(
                    WorkoutDaySlotEntity(
                        date = dateStr,
                        exerciseId = exerciseId,
                        sortOrder = dao.maxDaySlotOrder(dateStr) + 1,
                    ),
                )
            }
            val nextOrder = dao.maxSetOrder(dateStr, exerciseId) + 1
            val inserted = dao.insertSet(
                WorkoutSetEntity(
                    date = dateStr,
                    exerciseId = exerciseId,
                    setOrder = nextOrder,
                    weightKg = weightKg,
                    reps = reps,
                    distanceValue = distanceValue,
                    distanceUnit = distanceUnit?.symbol,
                    durationSeconds = durationSeconds,
                    comment = comment.trim(),
                ),
            )
            recalculateExercisePrsInternal(exerciseId)
            inserted
        }
        RepsSyncWorker.enqueueSoon(appContext)
        return newId
    }

    /** Update an existing set, recalculate PRs, and return its prior state for Undo. */
    suspend fun updateSet(
        setId: Long,
        weightKg: Double?,
        reps: Int?,
        distanceValue: Double?,
        distanceUnit: DistanceUnit?,
        durationSeconds: Int?,
        comment: String,
    ): WorkoutSetEntity? {
        val previous = database.withTransaction {
            val existing = dao.getSetById(setId) ?: return@withTransaction null
            dao.updateSet(
                existing.copy(
                    weightKg = weightKg,
                    reps = reps,
                    distanceValue = distanceValue,
                    distanceUnit = distanceUnit?.symbol,
                    durationSeconds = durationSeconds,
                    comment = comment.trim(),
                ),
            )
            recalculateExercisePrsInternal(existing.exerciseId)
            existing
        }
        if (previous != null) {
            RepsSyncWorker.enqueueSoon(appContext)
        }
        return previous
    }

    /** Revert an edited set back to [previous] and recalculate PRs. */
    suspend fun restoreUpdatedSet(previous: WorkoutSetEntity) {
        database.withTransaction {
            val current = dao.getSetById(previous.id)
            if (current != null) {
                dao.updateSet(previous)
            } else {
                dao.insertSet(previous)
            }
            recalculateExercisePrsInternal(previous.exerciseId)
        }
        RepsSyncWorker.enqueueSoon(appContext)
    }

    /** Delete [setId], recalculate PRs, and return the deleted set for Undo. */
    suspend fun deleteSet(setId: Long): WorkoutSetEntity? {
        val deleted = database.withTransaction {
            val existing = dao.getSetById(setId) ?: return@withTransaction null
            dao.deleteSetById(setId)
            recalculateExercisePrsInternal(existing.exerciseId)
            existing
        }
        if (deleted != null) {
            RepsSyncWorker.enqueueSoon(appContext)
        }
        return deleted
    }

    /** Re-insert a deleted set and recalculate PRs for its exercise. */
    suspend fun restoreDeletedSet(set: WorkoutSetEntity) {
        database.withTransaction {
            if (dao.findDaySlot(set.date, set.exerciseId) == null) {
                dao.upsertDaySlot(
                    WorkoutDaySlotEntity(
                        date = set.date,
                        exerciseId = set.exerciseId,
                        sortOrder = dao.maxDaySlotOrder(set.date) + 1,
                    ),
                )
            }
            dao.insertSet(set)
            recalculateExercisePrsInternal(set.exerciseId)
        }
        RepsSyncWorker.enqueueSoon(appContext)
    }

    /** Finish [date]'s workout, optionally write to Health Connect, and queue sync. */
    suspend fun finishWorkout(date: LocalDate, durationMinutes: Long = 60L): Boolean {
        val config = loadConfig()
        val sets = dao.getRawSetsForDate(date.toString())
        var wroteHealthConnect = false
        if (config.healthConnectWriteExercise && sets.isNotEmpty()) {
            val exCount = sets.map { it.exerciseId }.distinct().size
            val exSummary = NumberFormatters.pluralize(exCount, "exercise")
            val setSummary = NumberFormatters.pluralize(sets.size, "set")
            wroteHealthConnect = healthConnectGateway.writeExerciseSessionIfPermitted(
                date = date,
                title = "Reps Workout ($exSummary, $setSummary)",
                notes = "Logged in Reps",
                durationMinutes = durationMinutes,
            )
        }
        RepsSyncWorker.enqueueSoon(appContext, delaySeconds = 1L)
        return wroteHealthConnect
    }

    /** Return whether [date] already has any planned exercise slots or logged sets. */
    suspend fun dayHasExistingWorkout(date: LocalDate): Boolean {
        val dateStr = date.toString()
        return dao.getDaySlots(dateStr).isNotEmpty() || dao.getRawSetsForDate(dateStr).isNotEmpty()
    }

    /** Load [templateId] onto [date] using [TemplateLoadMode.REPLACE] or [APPEND]. */
    suspend fun loadTemplateOntoDay(date: LocalDate, templateId: Long, mode: TemplateLoadMode) {
        val dateStr = date.toString()
        database.withTransaction {
            val template = dao.getTemplateById(templateId) ?: return@withTransaction
            val items = dao.getTemplateItems(templateId)
            if (items.isEmpty()) return@withTransaction

            if (mode == TemplateLoadMode.REPLACE) {
                val loggedExIds = dao.getRawSetsForDate(dateStr).map { it.exerciseId }.toSet()
                dao.deleteAllDaySlotsForDate(dateStr)
                var order = 0
                for (item in items) {
                    dao.upsertDaySlot(
                        WorkoutDaySlotEntity(
                            date = dateStr,
                            exerciseId = item.exerciseId,
                            sortOrder = order++,
                            targetSets = item.targetSets,
                            repRangeMin = item.repRangeMin,
                            repRangeMax = item.repRangeMax,
                            templateSource = template.name,
                        ),
                    )
                }
                for (loggedExId in loggedExIds) {
                    if (items.none { it.exerciseId == loggedExId }) {
                        dao.upsertDaySlot(
                            WorkoutDaySlotEntity(
                                date = dateStr,
                                exerciseId = loggedExId,
                                sortOrder = order++,
                            ),
                        )
                    }
                }
            } else {
                val existingByEx = dao.getDaySlots(dateStr).associateBy { it.exerciseId }
                var nextOrder = dao.maxDaySlotOrder(dateStr) + 1
                for (item in items) {
                    val prev = existingByEx[item.exerciseId]
                    if (prev != null) {
                        dao.upsertDaySlot(
                            prev.copy(
                                targetSets = item.targetSets,
                                repRangeMin = item.repRangeMin,
                                repRangeMax = item.repRangeMax,
                                templateSource = template.name,
                            ),
                        )
                    } else {
                        dao.upsertDaySlot(
                            WorkoutDaySlotEntity(
                                date = dateStr,
                                exerciseId = item.exerciseId,
                                sortOrder = nextOrder++,
                                targetSets = item.targetSets,
                                repRangeMin = item.repRangeMin,
                                repRangeMax = item.repRangeMax,
                                templateSource = template.name,
                            ),
                        )
                    }
                }
            }
        }
    }

    /**
     * Create or update a Day Template and replace its ordered exercise items.
     *
     * Uses SQL `UPDATE` on existing headers so foreign-key `ON DELETE CASCADE`
     * never wipes template items unintentionally.
     *
     * @throws IllegalArgumentException When [name] is blank or [items] is empty.
     */
    suspend fun saveTemplate(
        templateId: Long?,
        name: String,
        notes: String,
        items: List<TemplateDraftItem>,
    ): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Template name cannot be blank." }
        require(items.isNotEmpty()) { "Add at least one exercise to the template." }

        return database.withTransaction {
            val now = System.currentTimeMillis()
            val savedId = if (templateId == null) {
                dao.insertTemplate(
                    DayTemplateEntity(
                        name = cleanName,
                        sortOrder = dao.maxTemplateOrder() + 1,
                        notes = notes.trim(),
                        updatedAtEpochMs = now,
                    ),
                )
            } else {
                val existing = dao.getTemplateById(templateId)
                if (existing != null) {
                    dao.updateTemplate(
                        existing.copy(
                            name = cleanName,
                            notes = notes.trim(),
                            updatedAtEpochMs = now,
                        ),
                    )
                    dao.deleteTemplateItems(templateId)
                    templateId
                } else {
                    dao.insertTemplate(
                        DayTemplateEntity(
                            id = templateId,
                            name = cleanName,
                            sortOrder = dao.maxTemplateOrder() + 1,
                            notes = notes.trim(),
                            updatedAtEpochMs = now,
                        ),
                    )
                }
            }

            dao.insertTemplateItems(
                items.mapIndexed { index, draft ->
                    val minR = draft.repRangeMin.coerceAtLeast(1)
                    val maxR = draft.repRangeMax.coerceAtLeast(minR)
                    DayTemplateItemEntity(
                        templateId = savedId,
                        exerciseId = draft.exerciseId,
                        sortOrder = index,
                        targetSets = draft.targetSets.coerceAtLeast(1),
                        repRangeMin = minR,
                        repRangeMax = maxR,
                    )
                },
            )
            savedId
        }
    }

    /**
     * Save [date]'s workout exercises and rep counts as a new Day Template.
     *
     * @throws IllegalArgumentException When [date] has no planned or logged exercises.
     */
    suspend fun saveDayAsTemplate(date: LocalDate, templateName: String): Long {
        val dateStr = date.toString()
        val slots = dao.getDaySlots(dateStr)
        val setsByEx = dao.getRawSetsForDate(dateStr).groupBy { it.exerciseId }
        val orderedExIds = (slots.map { it.exerciseId } + setsByEx.keys).distinct()
        require(orderedExIds.isNotEmpty()) { "No exercises on $dateStr to save as a template." }

        val slotMap = slots.associateBy { it.exerciseId }
        val drafts = orderedExIds.map { exId ->
            val slot = slotMap[exId]
            val logged = setsByEx[exId].orEmpty()
            val nonZeroReps = logged.mapNotNull { it.reps?.takeIf { r -> r > 0 } }
            val targetSets = slot?.targetSets ?: logged.size.takeIf { it > 0 } ?: 3
            val minR = slot?.repRangeMin ?: nonZeroReps.minOrNull() ?: 8
            val maxR = slot?.repRangeMax ?: nonZeroReps.maxOrNull()?.coerceAtLeast(minR) ?: 12
            TemplateDraftItem(
                exerciseId = exId,
                targetSets = targetSets,
                repRangeMin = minR,
                repRangeMax = maxR,
            )
        }
        return saveTemplate(templateId = null, name = templateName, notes = "Saved from $dateStr", items = drafts)
    }

    /**
     * Duplicate [templateId] along with all target sets and rep ranges.
     *
     * @throws IllegalStateException When [templateId] does not exist.
     */
    suspend fun duplicateTemplate(templateId: Long): Long {
        val original = dao.getTemplateById(templateId) ?: error("Template not found.")
        val items = dao.getTemplateItems(templateId).map {
            TemplateDraftItem(it.exerciseId, it.targetSets, it.repRangeMin, it.repRangeMax)
        }
        return saveTemplate(
            templateId = null,
            name = "${original.name} (Copy)",
            notes = original.notes,
            items = items,
        )
    }

    /** Update template display ordering in place without disturbing child items. */
    suspend fun reorderTemplates(orderedIds: List<Long>) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            orderedIds.forEachIndexed { idx, id ->
                dao.updateTemplateSortOrder(templateId = id, sortOrder = idx, updatedAtEpochMs = now)
            }
        }
    }

    /** Delete [templateId] and return its header and items for Undo. */
    suspend fun deleteTemplate(templateId: Long): DeletedTemplateSnapshot? {
        return database.withTransaction {
            val existing = dao.getTemplateById(templateId) ?: return@withTransaction null
            val items = dao.getTemplateItems(templateId)
            dao.deleteTemplate(templateId)
            DeletedTemplateSnapshot(existing, items)
        }
    }

    /** Re-insert a deleted Day Template and its target items from [snapshot]. */
    suspend fun restoreDeletedTemplate(snapshot: DeletedTemplateSnapshot) {
        database.withTransaction {
            val newId = if (dao.getTemplateById(snapshot.template.id) == null) {
                dao.insertTemplate(snapshot.template)
            } else {
                dao.insertTemplate(snapshot.template.copy(id = 0L))
            }
            dao.insertTemplateItems(
                snapshot.items.map { it.copy(id = 0L, templateId = newId) },
            )
        }
    }

    /**
     * Save a local body check-in while protecting `SHEET`-owned weights by default.
     *
     * Unless [overrideSheetWeight] is `true`, an existing `SHEET` weight on [date]
     * is preserved intact even when [weightKg] is `null` or differs.
     */
    suspend fun saveLocalBodyEntry(
        date: LocalDate,
        weightKg: Double?,
        weightTimeHm: String?,
        waistCm: Double?,
        notes: String,
        overrideSheetWeight: Boolean = false,
    ) {
        val dateStr = date.toString()
        val config = loadConfig()
        var weightToMirrorHc: Double? = null
        var shouldEnqueueSync = false

        database.withTransaction {
            val existing = dao.getBodyEntry(dateStr)
            val lockSheetWeight = !overrideSheetWeight &&
                existing?.weightSource == "SHEET" &&
                existing.weightKg != null
            val inputNormalizedHm = NumberFormatters.normalizeHm(weightTimeHm)
            val preserveImportWeight = existing?.weightSource == "IMPORT" &&
                existing.weightKg != null &&
                (
                    weightKg == null ||
                        (
                            kotlin.math.abs(weightKg - existing.weightKg) <= 1e-4 &&
                                (inputNormalizedHm == null || inputNormalizedHm == existing.weightTimeHm)
                            )
                    )

            val finalWeight = when {
                lockSheetWeight || preserveImportWeight -> existing?.weightKg
                else -> weightKg
            }
            val finalSource = when {
                lockSheetWeight -> "SHEET"
                preserveImportWeight -> "IMPORT"
                weightKg != null && existing?.weightSource == "SHEET" && weightKg == existing.weightKg -> "SHEET"
                else -> "LOCAL"
            }
            val normalizedHm = when {
                lockSheetWeight || preserveImportWeight -> existing?.weightTimeHm ?: inputNormalizedHm
                else -> inputNormalizedHm ?: existing?.weightTimeHm
            }
            val preservedRawHms = if (lockSheetWeight || preserveImportWeight) existing?.weightRawHms else null
            val waistChanged = waistCm != existing?.waistCm
            val nextDirty = waistChanged || existing?.dirtyForSync == true
            shouldEnqueueSync = nextDirty
            val nextUpdatedAt = maxOf(System.currentTimeMillis(), (existing?.updatedAtEpochMs ?: 0L) + 1L)

            dao.upsertBodyEntry(
                BodyEntryEntity(
                    date = dateStr,
                    weightKg = finalWeight,
                    weightTimeHm = normalizedHm,
                    weightRawHms = preservedRawHms,
                    waistCm = waistCm,
                    notes = notes.trim(),
                    weightSource = finalSource,
                    dirtyForSync = nextDirty,
                    updatedAtEpochMs = nextUpdatedAt,
                ),
            )
            if (!lockSheetWeight && finalWeight != null && finalWeight > 0.0) {
                weightToMirrorHc = finalWeight
            }
        }

        val hcWeight = weightToMirrorHc
        if (config.healthConnectWriteWeight && hcWeight != null) {
            healthConnectGateway.writeWeightIfPermitted(date, weightTimeHm, hcWeight)
        }
        if (shouldEnqueueSync) {
            RepsSyncWorker.enqueueSoon(appContext)
        }
    }

    /** Delete the body entry for [date] and return it for Undo. */
    suspend fun deleteBodyEntry(date: LocalDate): BodyEntryEntity? {
        val existing = dao.getBodyEntry(date.toString()) ?: return null
        dao.deleteBodyEntry(date.toString())
        return existing
    }

    /** Restore a deleted body entry row. */
    suspend fun restoreBodyEntry(entry: BodyEntryEntity) {
        dao.upsertBodyEntry(entry)
    }

    /** Save a manual sleep record and lock [date] against automatic overwrite. */
    suspend fun saveManualSleep(
        date: LocalDate,
        durationHours: Double,
        sleepStartHm: String?,
        sleepEndHm: String?,
        notes: String,
    ) {
        val dateStr = date.toString()
        database.withTransaction {
            val prevUpdatedAt = dao.getSleepEntry(dateStr)?.updatedAtEpochMs ?: 0L
            dao.forceUpsertSleep(
                SleepEntryEntity(
                    date = dateStr,
                    durationHours = durationHours.coerceIn(0.25, 20.0),
                    sleepStartHm = NumberFormatters.normalizeHm(sleepStartHm),
                    sleepEndHm = NumberFormatters.normalizeHm(sleepEndHm),
                    source = SleepSource.MANUAL.name,
                    notes = notes.trim(),
                    dirtyForSync = true,
                    updatedAtEpochMs = maxOf(System.currentTimeMillis(), prevUpdatedAt + 1L),
                ),
            )
        }
        RepsSyncWorker.enqueueSoon(appContext)
    }

    /** Clear a `MANUAL` sleep lock on [date] and re-run automatic sleep detection. */
    suspend fun resetSleepToAuto(date: LocalDate) {
        dao.deleteSleepEntry(date.toString())
        sleepCaptureMutex.withLock {
            inferAndPersistAutoSleepForDate(date, loadConfig().fallAsleepOffsetMinutes)
        }
        RepsSyncWorker.enqueueSoon(appContext)
    }

    /** Delete the sleep entry on [date] and return it for Undo. */
    suspend fun deleteSleepEntry(date: LocalDate): SleepEntryEntity? {
        val existing = dao.getSleepEntry(date.toString()) ?: return null
        dao.deleteSleepEntry(date.toString())
        return existing
    }

    /** Restore a deleted sleep entry row. */
    suspend fun restoreSleepEntry(entry: SleepEntryEntity) {
        dao.forceUpsertSleep(entry)
        if (entry.dirtyForSync) {
            RepsSyncWorker.enqueueSoon(appContext)
        }
    }

    /**
     * Capture automatic overnight sleep from `UsageStatsManager` and Health Connect.
     *
     * Runs a 7-day backfill on first permission grant and scans yesterday and today
     * on subsequent launches while serializing concurrent callers via mutex.
     */
    suspend fun captureAutomaticSleepIfPermitted(
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Int = sleepCaptureMutex.withLock {
        if (!usageStatsGateway.hasUsageStatsPermission()) return@withLock 0
        val config = loadConfig()
        val datesToScan = if (!config.sleepBackfillCompleted) {
            (6L downTo 0L).map { today.minusDays(it) }
        } else {
            listOf(today.minusDays(1), today)
        }

        var updatedCount = 0
        for (targetDate in datesToScan) {
            if (inferAndPersistAutoSleepForDate(targetDate, config.fallAsleepOffsetMinutes, zoneId)) {
                updatedCount++
            }
        }

        if (!config.sleepBackfillCompleted) {
            saveSetting(SettingsKeys.SLEEP_INITIAL_BACKFILL_DONE, "true")
        }
        if (updatedCount > 0) {
            RepsSyncWorker.enqueueSoon(appContext)
        }
        updatedCount
    }

    private suspend fun inferAndPersistAutoSleepForDate(
        sleepDate: LocalDate,
        fallAsleepOffsetMin: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        val existing = dao.getSleepEntry(sleepDate.toString())
        if (existing?.source == SleepSource.MANUAL.name) return false

        val events = usageStatsGateway.readEventsForSleepDate(sleepDate, zoneId)
        if (events.isEmpty()) return false
        val (windowStartMs, windowEndMs) = SleepInferenceEngine.scanWindowBoundsMillis(sleepDate, zoneId)
        val steps = healthConnectGateway.readStepIntervals(windowStartMs, windowEndMs)

        val inferred = SleepInferenceEngine.inferNight(
            sleepDate = sleepDate,
            zoneId = zoneId,
            events = events,
            stepIntervals = steps,
            fallAsleepOffsetMinutes = fallAsleepOffsetMin,
            evaluationEpochMillis = Instant.now().toEpochMilli(),
        ) ?: return false

        return dao.upsertAutoSleepProtected(
            date = sleepDate.toString(),
            durationHours = inferred.durationHours,
            sleepStartHm = inferred.sleepStartHm,
            sleepEndHm = inferred.sleepEndHm,
        )
    }

    /** Import a `.fitnotes` SQLite backup selected via Storage Access Framework. */
    suspend fun importFitNotesSqliteUri(uri: Uri): FitNotesSqliteImportSummary =
        fitNotesImporter.importFromUri(uri)

    /** Import a `.fitnotes` SQLite backup directly from a local [file]. */
    suspend fun importFitNotesSqliteFile(file: File): FitNotesSqliteImportSummary =
        fitNotesImporter.importFromFile(file)

    /**
     * Import supported CSV text, auto-detecting headers when [forcedKind] is `null`.
     *
     * @throws IllegalArgumentException When the CSV header matches no supported schema.
     */
    suspend fun importCsv(csvContent: String, forcedKind: CsvFormatKind? = null): CsvImportSummary {
        return importCsvInternal(csvContent, forcedKind, preserveExistingExerciseTypes = false)
    }

    private suspend fun importCsvInternal(
        csvContent: String,
        forcedKind: CsvFormatKind?,
        preserveExistingExerciseTypes: Boolean,
    ): CsvImportSummary {
        val kind = forcedKind ?: CsvSchemas.detectFormat(csvContent)
            ?: throw IllegalArgumentException("Unrecognized CSV header. Check the CSV Format Guide for expected columns.")

        return when (kind) {
            CsvFormatKind.FITNOTES_WORKOUTS -> importFitNotesWorkoutsCsvInternal(
                csvContent = csvContent,
                preserveExistingExerciseTypes = preserveExistingExerciseTypes,
            )
            CsvFormatKind.FITNOTES_BODY_TRACKER -> importFitNotesBodyCsvInternal(csvContent)
            CsvFormatKind.TEMPLATES -> importTemplatesCsvInternal(csvContent)
            CsvFormatKind.EXERCISES -> importExercisesCsvInternal(csvContent)
            CsvFormatKind.BODY_AND_SLEEP -> importBodySleepCsvInternal(csvContent)
            CsvFormatKind.APP_SETTINGS -> importSettingsCsvInternal(csvContent)
        }
    }

    /** Export [kind] as an RFC-4180 CSV string. */
    suspend fun exportCsv(kind: CsvFormatKind): String {
        return when (kind) {
            CsvFormatKind.FITNOTES_WORKOUTS -> {
                val rows = dao.getAllJoinedSets().map { it.toParsedWorkoutCsvRow() }
                CsvSchemas.exportFitNotesWorkouts(rows)
            }
            CsvFormatKind.FITNOTES_BODY_TRACKER -> {
                val days = dao.getAllBodyEntriesAsc().map {
                    ParsedFitNotesBodyDay(
                        date = LocalDate.parse(it.date),
                        weightKg = it.weightKg,
                        weightTimeHm = it.weightTimeHm,
                        weightRawHms = it.weightRawHms,
                        waistCm = it.waistCm,
                        notes = it.notes,
                    )
                }
                CsvSchemas.exportFitNotesBodyTracker(days)
            }
            CsvFormatKind.TEMPLATES -> {
                val items = dao.getAllJoinedTemplateItems().map {
                    ParsedTemplateCsvRow(
                        templateName = it.templateName,
                        templateOrder = it.templateOrder,
                        exerciseName = it.exerciseName,
                        categoryName = it.categoryName,
                        exerciseType = ExerciseType.fromToken(it.exerciseType),
                        exerciseOrder = it.sortOrder,
                        targetSets = it.targetSets,
                        repRangeMin = it.repRangeMin,
                        repRangeMax = it.repRangeMax,
                        notes = it.templateNotes,
                    )
                }
                CsvSchemas.exportTemplatesCsv(items)
            }
            CsvFormatKind.EXERCISES -> {
                val rows = dao.getAllExercises().map {
                    ParsedExerciseCsvRow(
                        name = it.name,
                        categoryName = it.categoryName,
                        exerciseType = ExerciseType.fromToken(it.exerciseType),
                        formCues = it.formCues,
                        isArchived = it.isArchived,
                    )
                }
                CsvSchemas.exportExercisesCsv(rows)
            }
            CsvFormatKind.BODY_AND_SLEEP -> {
                val bodyByDate = dao.getAllBodyEntriesAsc().associateBy { it.date }
                val sleepByDate = dao.getAllSleepEntriesAsc().associateBy { it.date }
                val allDates = (bodyByDate.keys + sleepByDate.keys).sorted()
                val rows = allDates.map { dateStr ->
                    val body = bodyByDate[dateStr]
                    val sleep = sleepByDate[dateStr]
                    ParsedBodySleepCsvRow(
                        date = LocalDate.parse(dateStr),
                        weightKg = body?.weightKg,
                        weightTimeHm = body?.weightTimeHm,
                        waistCm = body?.waistCm,
                        bodyNotes = body?.notes.orEmpty(),
                        weightSource = WeightSource.fromToken(body?.weightSource ?: "LOCAL"),
                        sleepHours = sleep?.durationHours,
                        sleepStartHm = sleep?.sleepStartHm,
                        sleepEndHm = sleep?.sleepEndHm,
                        sleepSource = sleep?.source?.let { SleepSource.fromToken(it) },
                        sleepNotes = sleep?.notes.orEmpty(),
                    )
                }
                CsvSchemas.exportBodySleepCsv(rows)
            }
            CsvFormatKind.APP_SETTINGS -> {
                val portable = dao.getAllSettings()
                    .filter { it.key in SettingsKeys.EXPORTABLE_KEYS }
                    .associate { it.key to it.value }
                CsvSchemas.exportSettingsCsv(portable)
            }
        }
    }

    /** Write a Full ZIP Backup bundle with `manifest.json` and all 6 CSV datasets. */
    suspend fun exportFullZipBackup(outputStream: OutputStream) {
        ZipOutputStream(outputStream.buffered()).use { zip ->
            val manifest = JSONObject()
                .put("app", "Reps")
                .put("version", 1)
                .put("exportedAtEpochMs", System.currentTimeMillis())
                .toString(2)
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            for (kind in CsvFormatKind.entries) {
                val csvBytes = exportCsv(kind).toByteArray(Charsets.UTF_8)
                zip.putNextEntry(ZipEntry(kind.fileName))
                zip.write(csvBytes)
                zip.closeEntry()
            }
            zip.finish()
        }
    }

    /**
     * Restore a Full ZIP Backup bundle inside one atomic Room transaction.
     *
     * @throws IllegalArgumentException When the archive is empty, oversized, or invalid.
     */
    suspend fun restoreFullZipBackup(inputStream: InputStream): ZipRestoreSummary {
        val entriesByName = HashMap<String, String>()
        var totalBytesRead = 0L
        var csvCount = 0

        ZipInputStream(inputStream.buffered()).use { zip ->
            val chunk = ByteArray(8_192)
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith(".csv", ignoreCase = true)) {
                    csvCount++
                    require(csvCount <= MAX_ZIP_CSV_ENTRIES) {
                        "ZIP archive exceeds maximum supported CSV file count ($MAX_ZIP_CSV_ENTRIES)."
                    }
                    val buffer = ByteArrayOutputStream()
                    var read = zip.read(chunk)
                    while (read != -1) {
                        totalBytesRead += read
                        require(totalBytesRead <= MAX_ZIP_TOTAL_BYTES) {
                            "ZIP archive exceeds 32 MB uncompressed limit."
                        }
                        buffer.write(chunk, 0, read)
                        read = zip.read(chunk)
                    }
                    val baseName = entry.name.substringAfterLast('/')
                    entriesByName[baseName] = buffer.toString(Charsets.UTF_8.name())
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        require(entriesByName.isNotEmpty()) { "ZIP archive contained no CSV backup files." }

        val orderedKinds = listOf(
            CsvFormatKind.APP_SETTINGS,
            CsvFormatKind.EXERCISES,
            CsvFormatKind.TEMPLATES,
            CsvFormatKind.FITNOTES_WORKOUTS,
            CsvFormatKind.FITNOTES_BODY_TRACKER,
            CsvFormatKind.BODY_AND_SLEEP,
        )

        val hasExplicitExercisesCsv = CsvFormatKind.EXERCISES.fileName in entriesByName

        return database.withTransaction {
            var processedFiles = 0
            var totalImported = 0
            for (kind in orderedKinds) {
                val content = entriesByName.remove(kind.fileName) ?: continue
                val res = importCsvInternal(
                    csvContent = content,
                    forcedKind = kind,
                    preserveExistingExerciseTypes = hasExplicitExercisesCsv,
                )
                processedFiles++
                totalImported += res.rowsImported
            }
            for ((_, extraCsv) in entriesByName) {
                val detected = CsvSchemas.detectFormat(extraCsv) ?: continue
                val res = importCsvInternal(
                    csvContent = extraCsv,
                    forcedKind = detected,
                    preserveExistingExerciseTypes = hasExplicitExercisesCsv,
                )
                processedFiles++
                totalImported += res.rowsImported
            }
            ZipRestoreSummary(filesProcessed = processedFiles, totalRowsImported = totalImported)
        }
    }

    /**
     * Export a transactionally consistent raw SQLite `.db` snapshot to [outputStream].
     *
     * Uses `VACUUM INTO` into `cacheDir` (cleaning up in `finally`) and falls back to
     * `PRAGMA wal_checkpoint(TRUNCATE)` on older SQLite builds.
     *
     * @throws IllegalArgumentException When the database file cannot be materialized.
     */
    fun exportRawSqliteDatabase(outputStream: OutputStream) {
        val tempSnapshot = File(appContext.cacheDir, "reps_export_${UUID.randomUUID()}.db")
        try {
            val writableDb = database.openHelper.writableDatabase
            val escapedPath = tempSnapshot.absolutePath.replace("'", "''")
            val vacuumed = runCatching {
                writableDb.execSQL("VACUUM INTO '$escapedPath'")
                tempSnapshot.exists() && tempSnapshot.length() > 0L
            }.getOrDefault(false)

            val sourceFile = if (vacuumed) {
                tempSnapshot
            } else {
                writableDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0)
                }
                val liveDb = appContext.getDatabasePath(RepsDatabase.DB_NAME)
                require(liveDb.exists()) { "Database file not found on disk." }
                liveDb.copyTo(tempSnapshot, overwrite = true)
            }

            sourceFile.inputStream().buffered().use { input ->
                outputStream.buffered().use { out ->
                    input.copyTo(out)
                    out.flush()
                }
            }
        } finally {
            tempSnapshot.delete()
        }
    }

    /** Sync all four directional webhook streams and return `true` iff all succeeded. */
    suspend fun syncAllStreams(configOverride: AppConfigSnapshot? = null): Boolean = syncMutex.withLock {
        val config = configOverride ?: loadConfig()
        if (config.webhookUrl.isBlank()) return@withLock false
        val bodySleepResult = syncBodyAndSleepStreamLocked(config)
        val weightsResult = syncSheetWeightsPullLocked(config)
        val refreshedConfig = loadConfig().copy(
            webhookUrl = config.webhookUrl,
            webhookToken = config.webhookToken,
        )
        val stepsResult = syncStepsStreamLocked(refreshedConfig)
        val workoutsResult = syncWorkoutsStreamLocked(refreshedConfig)
        weightsResult.isSuccessful &&
            stepsResult.isSuccessful &&
            workoutsResult.isSuccessful &&
            bodySleepResult.isSuccessful
    }

    /** Pull LLM-logged daily weights from the common Google Sheet (`Sheet -> App`). */
    suspend fun syncSheetWeightsPull(configOverride: AppConfigSnapshot? = null): WebhookCallResult =
        syncMutex.withLock { syncSheetWeightsPullLocked(configOverride) }

    private suspend fun syncSheetWeightsPullLocked(configOverride: AppConfigSnapshot? = null): WebhookCallResult {
        val config = configOverride ?: loadConfig()
        markStreamSyncing(SyncStream.WEIGHTS_PULL)
        val pull = webhookClient.pullSheetWeights(config.webhookUrl, config.webhookToken)
        if (pull.callResult.isSuccessful) {
            if (pull.remoteWorkoutsRowCount != null) {
                dao.upsertSetting(
                    AppSettingEntity(
                        key = SettingsKeys.REMOTE_WORKOUTS_ROW_COUNT,
                        value = pull.remoteWorkoutsRowCount.toString(),
                    ),
                )
            }
            for (entry in pull.entries) {
                val changed = dao.upsertPulledSheetWeight(
                    date = entry.date.toString(),
                    weightKg = entry.weightKg,
                    weightTimeHm = entry.weightTimeHm,
                    waistCm = entry.waistCm,
                    sheetNotes = entry.notes,
                )
                if (changed && config.healthConnectWriteWeight) {
                    healthConnectGateway.writeWeightIfPermitted(entry.date, entry.weightTimeHm, entry.weightKg)
                }
            }
        }
        recordStreamOutcome(SyncStream.WEIGHTS_PULL, pull.callResult)
        return pull.callResult
    }

    /** Aggregate Health Connect steps for yesterday and today and push to webhook. */
    suspend fun syncStepsStream(
        configOverride: AppConfigSnapshot? = null,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): WebhookCallResult = syncMutex.withLock {
        syncStepsStreamLocked(configOverride, today, zoneId)
    }

    private suspend fun syncStepsStreamLocked(
        configOverride: AppConfigSnapshot? = null,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): WebhookCallResult {
        val config = configOverride ?: loadConfig()
        markStreamSyncing(SyncStream.STEPS)

        if (!healthConnectGateway.hasReadStepsPermission()) {
            val missingPerm = WebhookCallResult(
                httpCode = 0,
                isSuccessful = false,
                responseBody = "Health Connect READ_STEPS permission not granted.",
                errorSummary = "Grant Health Connect Steps permission to sync yesterday & today steps.",
            )
            recordStreamOutcome(SyncStream.STEPS, missingPerm)
            return missingPerm
        }

        val yesterday = today.minusDays(1)
        var lastResult = WebhookCallResult(0, false, "", "No step records read.")
        for (targetDate in listOf(yesterday, today)) {
            val steps = healthConnectGateway.readDailyStepsTotal(targetDate, zoneId)
            if (steps == null) {
                lastResult = WebhookCallResult(0, false, "Health Connect unavailable.", "Could not read Health Connect steps.")
                break
            }
            dao.upsertDailySteps(DailyStepsCacheEntity(date = targetDate.toString(), steps = steps))
            val res = webhookClient.postSteps(config.webhookUrl, config.webhookToken, targetDate, steps)
            lastResult = res
            if (!res.isSuccessful) break
        }
        recordStreamOutcome(SyncStream.STEPS, lastResult)
        return lastResult
    }

    /**
     * Export FitNotes Workouts CSV and push to webhook (`App -> Sheet`).
     *
     * Skips empty local databases and refuses to shrink a populated remote
     * Google Sheet `Workouts` tab before FitNotes history has been imported.
     */
    suspend fun syncWorkoutsStream(configOverride: AppConfigSnapshot? = null): WebhookCallResult =
        syncMutex.withLock { syncWorkoutsStreamLocked(configOverride) }

    private suspend fun syncWorkoutsStreamLocked(configOverride: AppConfigSnapshot? = null): WebhookCallResult {
        val config = configOverride ?: loadConfig()
        markStreamSyncing(SyncStream.WORKOUTS)
        val localCount = dao.countWorkoutSets()
        if (localCount == 0) {
            val skippedEmpty = WebhookCallResult(
                httpCode = 200,
                isSuccessful = true,
                responseBody = "{\"ok\":true,\"status\":\"skipped_empty_local_workouts\"}",
                errorSummary = "",
            )
            recordStreamOutcome(SyncStream.WORKOUTS, skippedEmpty)
            return skippedEmpty
        }
        if (config.remoteWorkoutsRowCount < 0 && localCount < 20) {
            val unverified = WebhookCallResult(
                httpCode = 0,
                isSuccessful = false,
                responseBody = "Remote Workouts row count unverified with $localCount local sets.",
                errorSummary = "Run Sheet Weights (Pull) with updated Code.gs or import FitNotes history before pushing < 20 sets.",
            )
            recordStreamOutcome(SyncStream.WORKOUTS, unverified)
            return unverified
        }
        if (config.remoteWorkoutsRowCount >= 20 && localCount < config.remoteWorkoutsRowCount / 2) {
            val guarded = WebhookCallResult(
                httpCode = 0,
                isSuccessful = false,
                responseBody = "Local workout sets ($localCount) < 50% of remote Workouts sheet (${config.remoteWorkoutsRowCount}).",
                errorSummary = "Remote sheet has ${config.remoteWorkoutsRowCount} workout rows vs $localCount local sets — import your FitNotes backup first.",
            )
            recordStreamOutcome(SyncStream.WORKOUTS, guarded)
            return guarded
        }
        val csv = exportCsv(CsvFormatKind.FITNOTES_WORKOUTS)
        val res = webhookClient.postWorkoutsCsv(config.webhookUrl, config.webhookToken, csv)
        if (res.isSuccessful) {
            dao.upsertSetting(
                AppSettingEntity(
                    key = SettingsKeys.REMOTE_WORKOUTS_ROW_COUNT,
                    value = localCount.toString(),
                ),
            )
        }
        recordStreamOutcome(SyncStream.WORKOUTS, res)
        return res
    }

    /**
     * Push app-owned Sleep and local Waist entries (`App -> Sheet`).
     *
     * Always sends `"weight": null` so LLM-logged weights on the common Google Sheet
     * are never overwritten by the mobile client.
     */
    suspend fun syncBodyAndSleepStream(
        configOverride: AppConfigSnapshot? = null,
        today: LocalDate = LocalDate.now(),
    ): WebhookCallResult = syncMutex.withLock {
        syncBodyAndSleepStreamLocked(configOverride, today)
    }

    private suspend fun syncBodyAndSleepStreamLocked(
        configOverride: AppConfigSnapshot? = null,
        today: LocalDate = LocalDate.now(),
    ): WebhookCallResult {
        val config = configOverride ?: loadConfig()
        markStreamSyncing(SyncStream.BODY_SLEEP)

        val dirtySleep = dao.getDirtySleepEntries().associateBy { it.date }
        val dirtyBody = dao.getDirtyBodyEntries().associateBy { it.date }
        val candidateDates = (dirtySleep.keys + dirtyBody.keys).sorted().ifEmpty {
            val todayStr = today.toString()
            val todaySleep = dao.getSleepEntry(todayStr)
            val todayBody = dao.getBodyEntry(todayStr)
            if (todaySleep != null || todayBody?.waistCm != null) listOf(todayStr) else emptyList()
        }

        if (candidateDates.isEmpty()) {
            val idleOk = WebhookCallResult(
                httpCode = 200,
                isSuccessful = true,
                responseBody = "{\"ok\":true,\"status\":\"up_to_date\"}",
                errorSummary = "",
            )
            recordStreamOutcome(SyncStream.BODY_SLEEP, idleOk)
            return idleOk
        }

        var lastRes = WebhookCallResult(200, true, "", "")
        for (dateStr in candidateDates) {
            val sleep = dirtySleep[dateStr] ?: dao.getSleepEntry(dateStr)
            val body = dirtyBody[dateStr] ?: dao.getBodyEntry(dateStr)
            val parsedDate = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: continue

            val shouldClearWaist = body != null && body.dirtyForSync && body.waistCm == null
            val res = webhookClient.postBodyAndSleep(
                endpointUrl = config.webhookUrl,
                token = config.webhookToken,
                date = parsedDate,
                weightKg = null,
                waistCm = body?.waistCm,
                sleepHours = sleep?.durationHours,
                weightTimeHm = null,
                sleepStartHm = sleep?.sleepStartHm,
                sleepEndHm = sleep?.sleepEndHm,
                sleepSource = sleep?.source,
                clearWaist = shouldClearWaist,
            )
            lastRes = res
            if (res.isSuccessful) {
                if (sleep != null) {
                    dao.clearSleepDirty(dateStr, sleep.updatedAtEpochMs)
                }
                if (body != null) {
                    dao.clearBodyDirty(dateStr, body.updatedAtEpochMs)
                }
            } else {
                break
            }
        }
        recordStreamOutcome(SyncStream.BODY_SLEEP, lastRes)
        return lastRes
    }

    private suspend fun markStreamSyncing(stream: SyncStream) {
        val prev = dao.getAllSyncStatuses().firstOrNull { it.stream == stream.name }
        dao.upsertSyncStatus(
            SyncStreamStatusEntity(
                stream = stream.name,
                state = SyncRunState.SYNCING.name,
                lastAttemptEpochMs = System.currentTimeMillis(),
                lastSuccessEpochMs = prev?.lastSuccessEpochMs ?: 0L,
                httpCode = prev?.httpCode ?: 0,
                rawResponse = prev?.rawResponse.orEmpty(),
                errorMessage = "",
            ),
        )
    }

    private suspend fun recordStreamOutcome(stream: SyncStream, result: WebhookCallResult) {
        val now = System.currentTimeMillis()
        val prev = dao.getAllSyncStatuses().firstOrNull { it.stream == stream.name }
        dao.upsertSyncStatus(
            SyncStreamStatusEntity(
                stream = stream.name,
                state = if (result.isSuccessful) SyncRunState.SUCCESS.name else SyncRunState.FAILED.name,
                lastAttemptEpochMs = now,
                lastSuccessEpochMs = if (result.isSuccessful) now else (prev?.lastSuccessEpochMs ?: 0L),
                httpCode = result.httpCode,
                rawResponse = result.responseBody,
                errorMessage = if (result.isSuccessful) "" else result.errorSummary,
            ),
        )
    }

    private suspend fun importFitNotesWorkoutsCsvInternal(
        csvContent: String,
        preserveExistingExerciseTypes: Boolean = false,
    ): CsvImportSummary {
        val parsed = CsvSchemas.parseFitNotesWorkouts(csvContent)
        var imported = 0
        var skipped = 0

        database.withTransaction {
            val exCache = HashMap<String, ExerciseEntity>()
            for (ex in dao.getAllExercises()) {
                exCache[ex.name.lowercase(Locale.ROOT)] = ex
            }

            for ((groupKey, rows) in parsed.groupBy { it.date.toString() to it.exerciseName.lowercase(Locale.ROOT) }) {
                val (dateStr, exLower) = groupKey
                val sample = rows.first()
                val cachedEx = exCache[exLower]
                val localEx = if (cachedEx != null) {
                    if (!preserveExistingExerciseTypes &&
                        cachedEx.exerciseType != sample.inferredType.name &&
                        dao.countSetsForExercise(cachedEx.id) == 0
                    ) {
                        val adopted = cachedEx.copy(
                            categoryName = sample.categoryName.ifBlank { cachedEx.categoryName },
                            muscleGroup = sample.muscleGroup.name,
                            exerciseType = sample.inferredType.name,
                        )
                        dao.updateExercise(adopted)
                        exCache[exLower] = adopted
                        adopted
                    } else {
                        cachedEx
                    }
                } else {
                    val newId = dao.insertExercise(
                        ExerciseEntity(
                            name = sample.exerciseName,
                            categoryName = sample.categoryName,
                            muscleGroup = sample.muscleGroup.name,
                            exerciseType = sample.inferredType.name,
                        ),
                    )
                    ExerciseEntity(
                        id = newId,
                        name = sample.exerciseName,
                        categoryName = sample.categoryName,
                        muscleGroup = sample.muscleGroup.name,
                        exerciseType = sample.inferredType.name,
                    ).also { exCache[exLower] = it }
                }

                if (dao.findDaySlot(dateStr, localEx.id) == null) {
                    dao.upsertDaySlot(
                        WorkoutDaySlotEntity(
                            date = dateStr,
                            exerciseId = localEx.id,
                            sortOrder = dao.maxDaySlotOrder(dateStr) + 1,
                        ),
                    )
                }

                val existingSets = dao.getRawSetsForDateAndExercise(dateStr, localEx.id)
                val existingCounts = existingSets
                    .groupingBy { csvSetSig(it.weightKg, it.reps, it.distanceValue, it.distanceUnit, it.durationSeconds, it.comment) }
                    .eachCount()

                var nextOrder = (existingSets.maxOfOrNull { it.setOrder } ?: -1) + 1
                val seenInCsv = HashMap<String, Int>()

                for (row in rows) {
                    val distSym = row.distanceUnit?.symbol
                    val sig = csvSetSig(row.weightKg, row.reps, row.distanceValue, distSym, row.durationSeconds, row.comment)
                    val ordinal = (seenInCsv[sig] ?: 0) + 1
                    seenInCsv[sig] = ordinal

                    if ((existingCounts[sig] ?: 0) >= ordinal) {
                        skipped++
                    } else {
                        dao.insertSet(
                            WorkoutSetEntity(
                                date = dateStr,
                                exerciseId = localEx.id,
                                setOrder = nextOrder++,
                                weightKg = row.weightKg,
                                reps = row.reps,
                                distanceValue = row.distanceValue,
                                distanceUnit = distSym,
                                durationSeconds = row.durationSeconds,
                                comment = row.comment,
                            ),
                        )
                        imported++
                    }
                }
            }

            recalculateAllPrsInternal()
        }

        return CsvImportSummary(CsvFormatKind.FITNOTES_WORKOUTS, imported, skipped)
    }

    private suspend fun importFitNotesBodyCsvInternal(csvContent: String): CsvImportSummary {
        val parsedDays = CsvSchemas.parseFitNotesBodyTracker(csvContent)
        database.withTransaction {
            for (day in parsedDays) {
                dao.importHistoricalBodyDayEarliestWins(
                    date = day.date.toString(),
                    weightKg = day.weightKg,
                    weightTimeHm = day.weightTimeHm,
                    weightRawHms = day.weightRawHms,
                    waistCm = day.waistCm,
                    notes = day.notes,
                )
            }
        }
        return CsvImportSummary(CsvFormatKind.FITNOTES_BODY_TRACKER, parsedDays.size, 0)
    }

    private suspend fun importTemplatesCsvInternal(csvContent: String): CsvImportSummary {
        val rows = CsvSchemas.parseTemplatesCsv(csvContent)
        if (rows.isEmpty()) return CsvImportSummary(CsvFormatKind.TEMPLATES, 0, 0)

        var importedTemplates = 0
        val now = System.currentTimeMillis()
        database.withTransaction {
            for ((templateName, tRows) in rows.groupBy { it.templateName }) {
                val ordered = tRows.sortedBy { it.exerciseOrder }
                val first = ordered.first()
                val existingT = dao.findTemplateByName(templateName)
                val templateId = if (existingT != null) {
                    dao.updateTemplate(
                        existingT.copy(
                            sortOrder = first.templateOrder,
                            notes = first.notes,
                            updatedAtEpochMs = now,
                        ),
                    )
                    dao.deleteTemplateItems(existingT.id)
                    existingT.id
                } else {
                    dao.insertTemplate(
                        DayTemplateEntity(
                            name = templateName,
                            sortOrder = first.templateOrder,
                            notes = first.notes,
                            updatedAtEpochMs = now,
                        ),
                    )
                }

                val itemEntities = ordered.mapIndexed { idx, row ->
                    val existingEx = dao.findExerciseByName(row.exerciseName)
                    val exerciseId = existingEx?.id ?: dao.insertExercise(
                        ExerciseEntity(
                            name = row.exerciseName,
                            categoryName = row.categoryName,
                            muscleGroup = MuscleGroup.fromCategoryName(row.categoryName).name,
                            exerciseType = row.exerciseType.name,
                        ),
                    )
                    DayTemplateItemEntity(
                        templateId = templateId,
                        exerciseId = exerciseId,
                        sortOrder = idx,
                        targetSets = row.targetSets,
                        repRangeMin = row.repRangeMin,
                        repRangeMax = row.repRangeMax,
                    )
                }
                dao.insertTemplateItems(itemEntities)
                importedTemplates++
            }
        }
        return CsvImportSummary(CsvFormatKind.TEMPLATES, importedTemplates, 0)
    }

    private suspend fun importExercisesCsvInternal(csvContent: String): CsvImportSummary {
        val rows = CsvSchemas.parseExercisesCsv(csvContent)
        database.withTransaction {
            for (row in rows) {
                val existing = dao.findExerciseByName(row.name)
                if (existing != null) {
                    val typeChanged = existing.exerciseType != row.exerciseType.name
                    dao.updateExercise(
                        existing.copy(
                            categoryName = row.categoryName,
                            muscleGroup = MuscleGroup.fromCategoryName(row.categoryName).name,
                            exerciseType = row.exerciseType.name,
                            formCues = row.formCues,
                            isArchived = row.isArchived,
                        ),
                    )
                    if (typeChanged) {
                        recalculateExercisePrsInternal(existing.id)
                    }
                } else {
                    dao.insertExercise(
                        ExerciseEntity(
                            name = row.name,
                            categoryName = row.categoryName,
                            muscleGroup = MuscleGroup.fromCategoryName(row.categoryName).name,
                            exerciseType = row.exerciseType.name,
                            formCues = row.formCues,
                            isArchived = row.isArchived,
                        ),
                    )
                }
            }
        }
        return CsvImportSummary(CsvFormatKind.EXERCISES, rows.size, 0)
    }

    private suspend fun importBodySleepCsvInternal(csvContent: String): CsvImportSummary {
        val rows = CsvSchemas.parseBodySleepCsv(csvContent)
        database.withTransaction {
            for (row in rows) {
                val dateStr = row.date.toString()
                if (row.weightKg != null || row.waistCm != null || row.bodyNotes.isNotBlank()) {
                    val existingBody = dao.getBodyEntry(dateStr)
                    val preserveSheet = existingBody?.weightSource == "SHEET" &&
                        existingBody.weightKg != null &&
                        row.weightSource != WeightSource.SHEET

                    dao.upsertBodyEntry(
                        BodyEntryEntity(
                            date = dateStr,
                            weightKg = if (preserveSheet) existingBody?.weightKg else (row.weightKg ?: existingBody?.weightKg),
                            weightTimeHm = if (preserveSheet) {
                                existingBody?.weightTimeHm ?: row.weightTimeHm
                            } else {
                                row.weightTimeHm ?: existingBody?.weightTimeHm
                            },
                            weightRawHms = existingBody?.weightRawHms,
                            waistCm = row.waistCm ?: existingBody?.waistCm,
                            notes = row.bodyNotes.ifBlank { existingBody?.notes.orEmpty() },
                            weightSource = if (preserveSheet) "SHEET" else row.weightSource.name,
                            dirtyForSync = false,
                        ),
                    )
                }
                if (row.sleepHours != null) {
                    val src = row.sleepSource ?: SleepSource.AUTO
                    if (src == SleepSource.MANUAL) {
                        dao.forceUpsertSleep(
                            SleepEntryEntity(
                                date = dateStr,
                                durationHours = row.sleepHours,
                                sleepStartHm = row.sleepStartHm,
                                sleepEndHm = row.sleepEndHm,
                                source = SleepSource.MANUAL.name,
                                notes = row.sleepNotes,
                                dirtyForSync = false,
                            ),
                        )
                    } else {
                        dao.upsertAutoSleepProtected(
                            date = dateStr,
                            durationHours = row.sleepHours,
                            sleepStartHm = row.sleepStartHm,
                            sleepEndHm = row.sleepEndHm,
                            notes = row.sleepNotes,
                            dirtyForSync = false,
                        )
                    }
                }
            }
        }
        return CsvImportSummary(CsvFormatKind.BODY_AND_SLEEP, rows.size, 0)
    }

    private suspend fun importSettingsCsvInternal(csvContent: String): CsvImportSummary {
        val parsed = CsvSchemas.parseSettingsCsv(csvContent)
            .filterKeys { it in SettingsKeys.EXPORTABLE_KEYS }
        dao.upsertSettings(parsed.map { (k, v) -> AppSettingEntity(k, v) })
        return CsvImportSummary(CsvFormatKind.APP_SETTINGS, parsed.size, 0)
    }

    private suspend fun recalculateExercisePrsInternal(exerciseId: Long) {
        val sets = dao.getJoinedSetsForExercise(exerciseId).map { it.toLoggedSetRecord() }
        val updatedMasks = StrengthMath.recalculateExercisePrs(sets)
        for (row in sets) {
            val newMask = updatedMasks[row.id] ?: 0
            if (newMask != row.prMask) {
                dao.updateSetPrMask(row.id, newMask)
            }
        }
    }

    private suspend fun recalculateAllPrsInternal() {
        val allSets = dao.getAllJoinedSets().map { it.toLoggedSetRecord() }
        val masks = StrengthMath.recalculateAllPrs(allSets)
        for (row in allSets) {
            val newMask = masks[row.id] ?: 0
            if (newMask != row.prMask) {
                dao.updateSetPrMask(row.id, newMask)
            }
        }
    }

    private fun csvSetSig(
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

    companion object {
        @Volatile
        private var instance: RepsRepository? = null

        /** Return the process-wide [RepsRepository] singleton. */
        fun getInstance(context: Context): RepsRepository {
            return instance ?: synchronized(this) {
                instance ?: RepsRepository(
                    appContext = context.applicationContext,
                    database = RepsDatabase.getInstance(context),
                ).also { instance = it }
            }
        }
    }
}

/** Convert a Room [JoinedSetRow] projection into a domain [LoggedSetRecord]. */
fun JoinedSetRow.toLoggedSetRecord(): LoggedSetRecord = LoggedSetRecord(
    id = id,
    date = LocalDate.parse(date),
    exerciseId = exerciseId,
    exerciseName = exerciseName,
    muscleGroup = runCatching { MuscleGroup.valueOf(muscleGroup) }
        .getOrElse { MuscleGroup.fromCategoryName(categoryName) },
    exerciseType = ExerciseType.fromToken(exerciseType),
    setOrder = setOrder,
    weightKg = weightKg,
    reps = reps,
    distanceValue = distanceValue,
    distanceUnit = distanceUnit?.let { DistanceUnit.normalizeExternal(1.0, it).second },
    durationSeconds = durationSeconds,
    comment = comment,
    prMask = prMask,
)

/** Convert a Room [JoinedSetRow] projection into a FitNotes CSV export row. */
fun JoinedSetRow.toParsedWorkoutCsvRow(): ParsedWorkoutCsvRow = ParsedWorkoutCsvRow(
    date = LocalDate.parse(date),
    exerciseName = exerciseName,
    categoryName = categoryName,
    muscleGroup = runCatching { MuscleGroup.valueOf(muscleGroup) }
        .getOrElse { MuscleGroup.fromCategoryName(categoryName) },
    inferredType = ExerciseType.fromToken(exerciseType),
    weightKg = weightKg,
    reps = reps,
    distanceValue = distanceValue,
    distanceUnit = distanceUnit?.let { DistanceUnit.normalizeExternal(1.0, it).second },
    durationSeconds = durationSeconds,
    comment = comment,
)
