package app.reps.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import app.reps.domain.model.NumberFormatters
import kotlinx.coroutines.flow.Flow
import java.time.LocalTime

/** Provide Room SQL queries and atomic transactions for all local tables. */
@Dao
interface RepsDao {

    /** Observe all exercises ordered with active items before archived ones. */
    @Query("SELECT * FROM exercises ORDER BY isArchived ASC, name COLLATE NOCASE ASC")
    fun observeExercises(): Flow<List<ExerciseEntity>>

    /** Return all exercises ordered with active items before archived ones. */
    @Query("SELECT * FROM exercises ORDER BY isArchived ASC, name COLLATE NOCASE ASC")
    suspend fun getAllExercises(): List<ExerciseEntity>

    /** Find an exercise matching [name] case-insensitively, or `null`. */
    @Query("SELECT * FROM exercises WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findExerciseByName(name: String): ExerciseEntity?

    /** Return the exercise with primary key [id], or `null`. */
    @Query("SELECT * FROM exercises WHERE id = :id LIMIT 1")
    suspend fun getExerciseById(id: Long): ExerciseEntity?

    /** Count all rows in the `exercises` table. */
    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun countExercises(): Int

    /** Insert a new [ExerciseEntity] and return its generated row ID. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExercise(entity: ExerciseEntity): Long

    /** Update an existing [ExerciseEntity] in place. */
    @Update
    suspend fun updateExercise(entity: ExerciseEntity)

    /** Observe planned and active exercise slots joined with metadata on [date]. */
    @Query(
        """
        SELECT s.id AS slotId, s.date, s.exerciseId,
               e.name AS exerciseName, e.categoryName, e.muscleGroup, e.exerciseType, e.formCues,
               s.sortOrder, s.targetSets, s.repRangeMin, s.repRangeMax, s.templateSource
        FROM workout_day_slots s
        INNER JOIN exercises e ON e.id = s.exerciseId
        WHERE s.date = :date
        ORDER BY s.sortOrder ASC, s.id ASC
        """,
    )
    fun observeDaySlots(date: String): Flow<List<JoinedDaySlotRow>>

    /** Return raw planned exercise slots for [date] ordered by position. */
    @Query("SELECT * FROM workout_day_slots WHERE date = :date ORDER BY sortOrder ASC, id ASC")
    suspend fun getDaySlots(date: String): List<WorkoutDaySlotEntity>

    /** Find the planned slot for [exerciseId] on [date], or `null`. */
    @Query("SELECT * FROM workout_day_slots WHERE date = :date AND exerciseId = :exerciseId LIMIT 1")
    suspend fun findDaySlot(date: String, exerciseId: Long): WorkoutDaySlotEntity?

    /** Return the highest `sortOrder` on [date], or `-1` when empty. */
    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM workout_day_slots WHERE date = :date")
    suspend fun maxDaySlotOrder(date: String): Int

    /** Insert or replace a single [WorkoutDaySlotEntity]. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDaySlot(slot: WorkoutDaySlotEntity): Long

    /** Insert or replace a batch of [WorkoutDaySlotEntity] rows. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDaySlots(slots: List<WorkoutDaySlotEntity>)

    /** Delete the planned slot for [exerciseId] on [date]. */
    @Query("DELETE FROM workout_day_slots WHERE date = :date AND exerciseId = :exerciseId")
    suspend fun deleteDaySlot(date: String, exerciseId: Long)

    /** Delete all planned exercise slots for [date]. */
    @Query("DELETE FROM workout_day_slots WHERE date = :date")
    suspend fun deleteAllDaySlotsForDate(date: String)

    /** Delete planned slots on [date] that have zero logged sets. */
    @Query(
        """
        DELETE FROM workout_day_slots
        WHERE date = :date
          AND exerciseId NOT IN (SELECT DISTINCT exerciseId FROM workout_sets WHERE date = :date)
        """,
    )
    suspend fun deleteUnloggedDaySlots(date: String): Int

    /** Observe all logged sets joined with exercise metadata on [date]. */
    @Query(
        """
        SELECT ws.id, ws.date, ws.exerciseId,
               e.name AS exerciseName, e.categoryName, e.muscleGroup, e.exerciseType, e.formCues,
               ws.setOrder, ws.weightKg, ws.reps, ws.distanceValue, ws.distanceUnit,
               ws.durationSeconds, ws.comment, ws.prMask, ws.loggedAtEpochMs
        FROM workout_sets ws
        INNER JOIN exercises e ON e.id = ws.exerciseId
        WHERE ws.date = :date
        ORDER BY ws.setOrder ASC, ws.id ASC
        """,
    )
    fun observeSetsForDate(date: String): Flow<List<JoinedSetRow>>

    /** Observe all logged sets across history ordered chronologically. */
    @Query(
        """
        SELECT ws.id, ws.date, ws.exerciseId,
               e.name AS exerciseName, e.categoryName, e.muscleGroup, e.exerciseType, e.formCues,
               ws.setOrder, ws.weightKg, ws.reps, ws.distanceValue, ws.distanceUnit,
               ws.durationSeconds, ws.comment, ws.prMask, ws.loggedAtEpochMs
        FROM workout_sets ws
        INNER JOIN exercises e ON e.id = ws.exerciseId
        ORDER BY ws.date ASC, ws.setOrder ASC, ws.id ASC
        """,
    )
    fun observeAllJoinedSets(): Flow<List<JoinedSetRow>>

    /** Return all logged sets across history ordered chronologically. */
    @Query(
        """
        SELECT ws.id, ws.date, ws.exerciseId,
               e.name AS exerciseName, e.categoryName, e.muscleGroup, e.exerciseType, e.formCues,
               ws.setOrder, ws.weightKg, ws.reps, ws.distanceValue, ws.distanceUnit,
               ws.durationSeconds, ws.comment, ws.prMask, ws.loggedAtEpochMs
        FROM workout_sets ws
        INNER JOIN exercises e ON e.id = ws.exerciseId
        ORDER BY ws.date ASC, ws.setOrder ASC, ws.id ASC
        """,
    )
    suspend fun getAllJoinedSets(): List<JoinedSetRow>

    /** Return all logged sets for [exerciseId] ordered chronologically. */
    @Query(
        """
        SELECT ws.id, ws.date, ws.exerciseId,
               e.name AS exerciseName, e.categoryName, e.muscleGroup, e.exerciseType, e.formCues,
               ws.setOrder, ws.weightKg, ws.reps, ws.distanceValue, ws.distanceUnit,
               ws.durationSeconds, ws.comment, ws.prMask, ws.loggedAtEpochMs
        FROM workout_sets ws
        INNER JOIN exercises e ON e.id = ws.exerciseId
        WHERE ws.exerciseId = :exerciseId
        ORDER BY ws.date ASC, ws.setOrder ASC, ws.id ASC
        """,
    )
    suspend fun getJoinedSetsForExercise(exerciseId: Long): List<JoinedSetRow>

    /** Return raw [WorkoutSetEntity] rows logged on [date]. */
    @Query("SELECT * FROM workout_sets WHERE date = :date ORDER BY setOrder ASC, id ASC")
    suspend fun getRawSetsForDate(date: String): List<WorkoutSetEntity>

    /** Return raw [WorkoutSetEntity] rows for [exerciseId] on [date]. */
    @Query("SELECT * FROM workout_sets WHERE date = :date AND exerciseId = :exerciseId ORDER BY setOrder ASC, id ASC")
    suspend fun getRawSetsForDateAndExercise(date: String, exerciseId: Long): List<WorkoutSetEntity>

    /** Count all logged sets across the entire workout history. */
    @Query("SELECT COUNT(*) FROM workout_sets")
    suspend fun countWorkoutSets(): Int

    /** Count logged sets belonging to [exerciseId]. */
    @Query("SELECT COUNT(*) FROM workout_sets WHERE exerciseId = :exerciseId")
    suspend fun countSetsForExercise(exerciseId: Long): Int

    /** Return the logged set with primary key [setId], or `null`. */
    @Query("SELECT * FROM workout_sets WHERE id = :setId LIMIT 1")
    suspend fun getSetById(setId: Long): WorkoutSetEntity?

    /** Return the highest `setOrder` for [exerciseId] on [date], or `-1`. */
    @Query("SELECT COALESCE(MAX(setOrder), -1) FROM workout_sets WHERE date = :date AND exerciseId = :exerciseId")
    suspend fun maxSetOrder(date: String, exerciseId: Long): Int

    /** Insert or replace a [WorkoutSetEntity] and return its row ID. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSet(entity: WorkoutSetEntity): Long

    /** Update an existing [WorkoutSetEntity] in place. */
    @Update
    suspend fun updateSet(entity: WorkoutSetEntity)

    /** Delete the logged set with primary key [setId]. */
    @Query("DELETE FROM workout_sets WHERE id = :setId")
    suspend fun deleteSetById(setId: Long)

    /** Delete all logged sets for [exerciseId] on [date]. */
    @Query("DELETE FROM workout_sets WHERE date = :date AND exerciseId = :exerciseId")
    suspend fun deleteSetsForDateAndExercise(date: String, exerciseId: Long)

    /** Update the personal-record bitmask on [setId]. */
    @Query("UPDATE workout_sets SET prMask = :prMask WHERE id = :setId")
    suspend fun updateSetPrMask(setId: Long, prMask: Int)

    /** Observe all Day Template headers ordered by display position. */
    @Query("SELECT * FROM day_templates ORDER BY sortOrder ASC, id ASC")
    fun observeTemplates(): Flow<List<DayTemplateEntity>>

    /** Return all Day Template headers ordered by display position. */
    @Query("SELECT * FROM day_templates ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllTemplates(): List<DayTemplateEntity>

    /** Find a Day Template matching [name] case-insensitively, or `null`. */
    @Query("SELECT * FROM day_templates WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findTemplateByName(name: String): DayTemplateEntity?

    /** Observe all Day Template items joined with exercise metadata. */
    @Query(
        """
        SELECT ti.id AS itemId, t.id AS templateId, t.name AS templateName, t.sortOrder AS templateOrder,
               t.notes AS templateNotes, e.id AS exerciseId, e.name AS exerciseName, e.categoryName,
               e.muscleGroup, e.exerciseType, ti.sortOrder, ti.targetSets, ti.repRangeMin, ti.repRangeMax
        FROM day_template_items ti
        INNER JOIN day_templates t ON t.id = ti.templateId
        INNER JOIN exercises e ON e.id = ti.exerciseId
        ORDER BY t.sortOrder ASC, t.id ASC, ti.sortOrder ASC, ti.id ASC
        """,
    )
    fun observeAllJoinedTemplateItems(): Flow<List<JoinedTemplateItemRow>>

    /** Return all Day Template items joined with exercise metadata. */
    @Query(
        """
        SELECT ti.id AS itemId, t.id AS templateId, t.name AS templateName, t.sortOrder AS templateOrder,
               t.notes AS templateNotes, e.id AS exerciseId, e.name AS exerciseName, e.categoryName,
               e.muscleGroup, e.exerciseType, ti.sortOrder, ti.targetSets, ti.repRangeMin, ti.repRangeMax
        FROM day_template_items ti
        INNER JOIN day_templates t ON t.id = ti.templateId
        INNER JOIN exercises e ON e.id = ti.exerciseId
        ORDER BY t.sortOrder ASC, t.id ASC, ti.sortOrder ASC, ti.id ASC
        """,
    )
    suspend fun getAllJoinedTemplateItems(): List<JoinedTemplateItemRow>

    /** Return ordered exercise target rows belonging to [templateId]. */
    @Query("SELECT * FROM day_template_items WHERE templateId = :templateId ORDER BY sortOrder ASC, id ASC")
    suspend fun getTemplateItems(templateId: Long): List<DayTemplateItemEntity>

    /** Return the highest template `sortOrder`, or `-1` when empty. */
    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM day_templates")
    suspend fun maxTemplateOrder(): Int

    /** Return the Day Template header for [templateId], or `null`. */
    @Query("SELECT * FROM day_templates WHERE id = :templateId LIMIT 1")
    suspend fun getTemplateById(templateId: Long): DayTemplateEntity?

    /** Insert a new [DayTemplateEntity] header without replacing existing rows. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTemplate(entity: DayTemplateEntity): Long

    /** Update an existing [DayTemplateEntity] header in place without cascade delete. */
    @Update
    suspend fun updateTemplate(entity: DayTemplateEntity)

    /** Update `sortOrder` on [templateId] in place without disturbing child items. */
    @Query("UPDATE day_templates SET sortOrder = :sortOrder, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :templateId")
    suspend fun updateTemplateSortOrder(
        templateId: Long,
        sortOrder: Int,
        updatedAtEpochMs: Long = System.currentTimeMillis(),
    )

    /** Delete the Day Template header (and cascading items) for [templateId]. */
    @Query("DELETE FROM day_templates WHERE id = :templateId")
    suspend fun deleteTemplate(templateId: Long)

    /** Delete all child exercise items belonging to [templateId]. */
    @Query("DELETE FROM day_template_items WHERE templateId = :templateId")
    suspend fun deleteTemplateItems(templateId: Long)

    /** Insert a batch of [DayTemplateItemEntity] rows. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplateItems(items: List<DayTemplateItemEntity>)

    /** Observe daily body metric entries ordered newest first. */
    @Query("SELECT * FROM body_entries ORDER BY date DESC")
    fun observeBodyEntries(): Flow<List<BodyEntryEntity>>

    /** Return all daily body metric entries ordered oldest first. */
    @Query("SELECT * FROM body_entries ORDER BY date ASC")
    suspend fun getAllBodyEntriesAsc(): List<BodyEntryEntity>

    /** Return the daily body entry for [date], or `null`. */
    @Query("SELECT * FROM body_entries WHERE date = :date LIMIT 1")
    suspend fun getBodyEntry(date: String): BodyEntryEntity?

    /** Return body entries marked `dirtyForSync = 1` ordered oldest first. */
    @Query("SELECT * FROM body_entries WHERE dirtyForSync = 1 ORDER BY date ASC")
    suspend fun getDirtyBodyEntries(): List<BodyEntryEntity>

    /** Insert or replace a [BodyEntryEntity] row. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBodyEntry(entry: BodyEntryEntity)

    /** Delete the body entry for [date]. */
    @Query("DELETE FROM body_entries WHERE date = :date")
    suspend fun deleteBodyEntry(date: String)

    /** Clear `dirtyForSync` on [date] when `updatedAtEpochMs` <= [maxUpdatedAtEpochMs]. */
    @Query("UPDATE body_entries SET dirtyForSync = 0 WHERE date = :date AND updatedAtEpochMs <= :maxUpdatedAtEpochMs")
    suspend fun clearBodyDirty(date: String, maxUpdatedAtEpochMs: Long)

    /**
     * Upsert a sheet-pulled weight without erasing local waist or notes.
     *
     * Returns `true` when the stored weight changed so callers can mirror to Health Connect.
     */
    @Transaction
    suspend fun upsertPulledSheetWeight(
        date: String,
        weightKg: Double,
        weightTimeHm: String?,
        waistCm: Double?,
        sheetNotes: String?,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val existing = getBodyEntry(date)
        val weightChanged = existing?.weightKg == null || kotlin.math.abs(existing.weightKg - weightKg) > 1e-4
        val preservedLocalWaist = existing != null && (existing.dirtyForSync || existing.waistCm != null)
        val merged = BodyEntryEntity(
            date = date,
            weightKg = weightKg,
            weightTimeHm = weightTimeHm ?: existing?.weightTimeHm,
            weightRawHms = existing?.weightRawHms,
            waistCm = if (preservedLocalWaist) existing?.waistCm else waistCm,
            notes = when {
                !sheetNotes.isNullOrBlank() -> sheetNotes
                else -> existing?.notes.orEmpty()
            },
            weightSource = "SHEET",
            dirtyForSync = existing?.dirtyForSync ?: false,
            updatedAtEpochMs = nowEpochMs,
        )
        upsertBodyEntry(merged)
        return weightChanged
    }

    /**
     * Import a historical FitNotes body row with earliest-morning priority.
     *
     * Preserves `SHEET`-owned weights logged by the user's LLM and ensures the earliest
     * morning timestamp wins on multi-reading dates regardless of import arrival order.
     */
    @Transaction
    suspend fun importHistoricalBodyDayEarliestWins(
        date: String,
        weightKg: Double?,
        weightTimeHm: String?,
        weightRawHms: String?,
        waistCm: Double?,
        notes: String,
        nowEpochMs: Long = System.currentTimeMillis(),
    ) {
        val existing = getBodyEntry(date)
        if (existing == null) {
            upsertBodyEntry(
                BodyEntryEntity(
                    date = date,
                    weightKg = weightKg,
                    weightTimeHm = weightTimeHm,
                    weightRawHms = weightRawHms,
                    waistCm = waistCm,
                    notes = notes,
                    weightSource = "IMPORT",
                    dirtyForSync = false,
                    updatedAtEpochMs = nowEpochMs,
                ),
            )
            return
        }

        val existingTime = NumberFormatters.parseLocalTimeFlexible(existing.weightRawHms ?: existing.weightTimeHm)
            ?: LocalTime.MAX
        val incomingTime = NumberFormatters.parseLocalTimeFlexible(weightRawHms ?: weightTimeHm)
            ?: LocalTime.MAX

        val keepExistingWeight = when {
            existing.weightSource == "SHEET" && existing.weightKg != null -> true
            existing.weightSource == "LOCAL" && existing.weightKg != null -> true
            weightKg == null -> true
            existing.weightKg == null -> false
            else -> existingTime <= incomingTime
        }

        val keepExistingWaist = when {
            waistCm == null -> true
            existing.waistCm == null -> false
            existing.weightSource != "IMPORT" -> true
            else -> existingTime <= incomingTime
        }

        val finalWeight = if (keepExistingWeight) existing.weightKg else weightKg
        val finalHm = when {
            !keepExistingWeight -> weightTimeHm ?: existing.weightTimeHm
            existing.weightKg == null && weightKg == null && !keepExistingWaist -> weightTimeHm ?: existing.weightTimeHm
            else -> existing.weightTimeHm ?: weightTimeHm
        }
        val finalHms = when {
            !keepExistingWeight -> weightRawHms ?: existing.weightRawHms
            existing.weightKg == null && weightKg == null && !keepExistingWaist -> weightRawHms ?: existing.weightRawHms
            else -> existing.weightRawHms ?: weightRawHms
        }
        val finalSource = if (keepExistingWeight) existing.weightSource else "IMPORT"
        val finalWaist = if (keepExistingWaist) existing.waistCm else waistCm
        val finalNotes = if (keepExistingWeight && keepExistingWaist) {
            existing.notes.ifBlank { notes }
        } else {
            notes.ifBlank { existing.notes }
        }

        upsertBodyEntry(
            existing.copy(
                weightKg = finalWeight,
                weightTimeHm = finalHm,
                weightRawHms = finalHms,
                waistCm = finalWaist,
                notes = finalNotes,
                weightSource = finalSource,
                updatedAtEpochMs = nowEpochMs,
            ),
        )
    }

    /** Observe nightly sleep records ordered newest first. */
    @Query("SELECT * FROM sleep_entries ORDER BY date DESC")
    fun observeSleepEntries(): Flow<List<SleepEntryEntity>>

    /** Return all nightly sleep records ordered oldest first. */
    @Query("SELECT * FROM sleep_entries ORDER BY date ASC")
    suspend fun getAllSleepEntriesAsc(): List<SleepEntryEntity>

    /** Return the sleep entry for [date], or `null`. */
    @Query("SELECT * FROM sleep_entries WHERE date = :date LIMIT 1")
    suspend fun getSleepEntry(date: String): SleepEntryEntity?

    /** Return sleep entries marked `dirtyForSync = 1` ordered oldest first. */
    @Query("SELECT * FROM sleep_entries WHERE dirtyForSync = 1 ORDER BY date ASC")
    suspend fun getDirtySleepEntries(): List<SleepEntryEntity>

    /** Insert a sleep entry only when [SleepEntryEntity.date] is absent. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSleepIgnore(entry: SleepEntryEntity): Long

    /** Insert or overwrite a sleep entry unconditionally (used for `MANUAL` saves). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun forceUpsertSleep(entry: SleepEntryEntity)

    /** Update an `AUTO` sleep entry in place while refusing to touch `MANUAL` rows. */
    @Query(
        """
        UPDATE sleep_entries
        SET durationHours = :durationHours,
            sleepStartHm = :sleepStartHm,
            sleepEndHm = :sleepEndHm,
            source = 'AUTO',
            notes = CASE WHEN :notes != '' THEN :notes ELSE notes END,
            dirtyForSync = CASE
                WHEN :markDirtyOnChange = 0 THEN dirtyForSync
                WHEN ABS(durationHours - :durationHours) > 0.01
                  OR COALESCE(sleepStartHm, '') != COALESCE(:sleepStartHm, '')
                  OR COALESCE(sleepEndHm, '') != COALESCE(:sleepEndHm, '')
                THEN 1
                ELSE dirtyForSync
            END,
            updatedAtEpochMs = :updatedAtEpochMs
        WHERE date = :date AND source != 'MANUAL'
        """,
    )
    suspend fun updateAutoSleepWhereNotManual(
        date: String,
        durationHours: Double,
        sleepStartHm: String?,
        sleepEndHm: String?,
        notes: String,
        markDirtyOnChange: Int,
        updatedAtEpochMs: Long,
    ): Int

    /**
     * Persist an `AUTO` sleep record iff no `MANUAL` entry exists on [date].
     *
     * Prevents TOCTOU races between background `UsageStats` scans and manual overrides.
     */
    @Transaction
    suspend fun upsertAutoSleepProtected(
        date: String,
        durationHours: Double,
        sleepStartHm: String?,
        sleepEndHm: String?,
        notes: String = "",
        dirtyForSync: Boolean = true,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val insertedId = insertSleepIgnore(
            SleepEntryEntity(
                date = date,
                durationHours = durationHours,
                sleepStartHm = sleepStartHm,
                sleepEndHm = sleepEndHm,
                source = "AUTO",
                notes = notes,
                dirtyForSync = dirtyForSync,
                updatedAtEpochMs = nowEpochMs,
            ),
        )
        if (insertedId != -1L) return true
        val updatedRows = updateAutoSleepWhereNotManual(
            date = date,
            durationHours = durationHours,
            sleepStartHm = sleepStartHm,
            sleepEndHm = sleepEndHm,
            notes = notes,
            markDirtyOnChange = if (dirtyForSync) 1 else 0,
            updatedAtEpochMs = nowEpochMs,
        )
        return updatedRows > 0
    }

    /** Delete the sleep record on [date]. */
    @Query("DELETE FROM sleep_entries WHERE date = :date")
    suspend fun deleteSleepEntry(date: String)

    /** Clear `dirtyForSync` on [date] when `updatedAtEpochMs` <= [maxUpdatedAtEpochMs]. */
    @Query("UPDATE sleep_entries SET dirtyForSync = 0 WHERE date = :date AND updatedAtEpochMs <= :maxUpdatedAtEpochMs")
    suspend fun clearSleepDirty(date: String, maxUpdatedAtEpochMs: Long)

    /** Observe all key-value settings stored in Room. */
    @Query("SELECT * FROM app_settings")
    fun observeSettings(): Flow<List<AppSettingEntity>>

    /** Return all key-value settings stored in Room. */
    @Query("SELECT * FROM app_settings")
    suspend fun getAllSettings(): List<AppSettingEntity>

    /** Return the string value for setting [key], or `null`. */
    @Query("SELECT value FROM app_settings WHERE `key` = :key LIMIT 1")
    suspend fun getSettingValue(key: String): String?

    /** Insert or replace a single [AppSettingEntity]. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSetting(setting: AppSettingEntity)

    /** Insert or replace a batch of [AppSettingEntity] rows. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: List<AppSettingEntity>)

    /** Observe cached Health Connect step counts for up to 14 recent days. */
    @Query("SELECT * FROM daily_steps_cache ORDER BY date DESC LIMIT 14")
    fun observeRecentSteps(): Flow<List<DailyStepsCacheEntity>>

    /** Insert or replace a cached daily step total row. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailySteps(entity: DailyStepsCacheEntity)

    /** Observe sync statuses across all webhook streams. */
    @Query("SELECT * FROM sync_stream_status")
    fun observeSyncStatuses(): Flow<List<SyncStreamStatusEntity>>

    /** Return sync statuses across all webhook streams. */
    @Query("SELECT * FROM sync_stream_status")
    suspend fun getAllSyncStatuses(): List<SyncStreamStatusEntity>

    /** Insert or replace a [SyncStreamStatusEntity] row. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncStatus(entity: SyncStreamStatusEntity)
}
