package com.cutstepssync.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises WHERE isArchived = 0 ORDER BY name COLLATE NOCASE ASC")
    fun observeActiveExercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises ORDER BY name COLLATE NOCASE ASC")
    fun observeAllExercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllOnce(): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findByNameIgnoreCase(name: String): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): ExerciseEntity?

    @Query("SELECT COUNT(*) FROM workout_sets WHERE exerciseId = :exerciseId")
    suspend fun countSetsForExercise(exerciseId: Long): Int

    @Query("SELECT COUNT(*) FROM template_exercises WHERE exerciseId = :exerciseId")
    suspend fun countTemplateRefsForExercise(exerciseId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(exercise: ExerciseEntity): Long

    @Update
    suspend fun update(exercise: ExerciseEntity)

    @Delete
    suspend fun delete(exercise: ExerciseEntity)
}

@Dao
interface WorkoutSetDao {
    @Transaction
    @Query("SELECT * FROM workout_sets WHERE date = :date ORDER BY setOrder ASC, timestamp ASC, id ASC")
    fun observeSetsForDate(date: String): Flow<List<WorkoutSetWithExercise>>

    @Transaction
    @Query("SELECT * FROM workout_sets ORDER BY date ASC, setOrder ASC, timestamp ASC, id ASC")
    fun observeAllSetsWithExercise(): Flow<List<WorkoutSetWithExercise>>

    @Transaction
    @Query("SELECT * FROM workout_sets ORDER BY date ASC, setOrder ASC, timestamp ASC, id ASC")
    suspend fun getAllSetsWithExerciseOnce(): List<WorkoutSetWithExercise>

    @Query("SELECT * FROM workout_sets WHERE exerciseId = :exerciseId ORDER BY date ASC, setOrder ASC, timestamp ASC, id ASC")
    suspend fun getSetsForExerciseOnce(exerciseId: Long): List<WorkoutSetEntity>

    @Query("SELECT * FROM workout_sets WHERE date = :date ORDER BY setOrder ASC, timestamp ASC, id ASC")
    suspend fun getSetsForDateOnce(date: String): List<WorkoutSetEntity>

    @Query("SELECT * FROM workout_sets WHERE date = :date AND exerciseId = :exerciseId ORDER BY setOrder ASC, timestamp ASC, id ASC")
    suspend fun getSetsForDateAndExerciseOnce(date: String, exerciseId: Long): List<WorkoutSetEntity>

    @Query("SELECT COUNT(DISTINCT date) FROM workout_sets WHERE date >= :cutoff AND date <= :today")
    suspend fun countWorkoutDaysInRange(cutoff: String, today: String): Int

    @Query("SELECT COALESCE(MAX(setOrder), 0) FROM workout_sets WHERE date = :date AND exerciseId = :exerciseId")
    suspend fun getMaxSetOrder(date: String, exerciseId: Long): Int

    @Insert
    suspend fun insert(set: WorkoutSetEntity): Long

    @Insert
    suspend fun insertAll(sets: List<WorkoutSetEntity>): List<Long>

    @Update
    suspend fun update(set: WorkoutSetEntity)

    @Update
    suspend fun updateAll(sets: List<WorkoutSetEntity>)

    @Delete
    suspend fun delete(set: WorkoutSetEntity)

    @Delete
    suspend fun deleteAll(sets: List<WorkoutSetEntity>)
}

@Dao
interface TemplateDao {
    @Transaction
    @Query("SELECT * FROM templates ORDER BY sortOrder ASC, id ASC")
    fun observeTemplatesWithExercises(): Flow<List<TemplateWithExercises>>

    @Transaction
    @Query("SELECT * FROM templates ORDER BY sortOrder ASC, id ASC")
    suspend fun getTemplatesWithExercisesOnce(): List<TemplateWithExercises>

    @Query("SELECT * FROM templates ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllTemplatesOnce(): List<TemplateEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM templates")
    suspend fun getMaxSortOrder(): Int

    @Query("SELECT * FROM templates WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): TemplateEntity?

    @Insert
    suspend fun insertTemplate(template: TemplateEntity): Long

    @Update
    suspend fun updateTemplate(template: TemplateEntity)

    @Update
    suspend fun updateTemplates(templates: List<TemplateEntity>)

    @Delete
    suspend fun deleteTemplate(template: TemplateEntity)

    @Query("DELETE FROM template_exercises WHERE templateId = :templateId")
    suspend fun clearTemplateExercises(templateId: Long)

    @Insert
    suspend fun insertTemplateExercises(items: List<TemplateExerciseEntity>)

    @Query("UPDATE templates SET lastUsedDate = :date WHERE id = :templateId")
    suspend fun markLastUsed(templateId: Long, date: String)

    @Transaction
    suspend fun saveTemplateWithExercises(
        template: TemplateEntity,
        items: List<TemplateExerciseEntity>,
    ): Long {
        val templateId = if (template.id == 0L) {
            insertTemplate(template)
        } else {
            updateTemplate(template)
            clearTemplateExercises(template.id)
            template.id
        }
        val normalized = items.mapIndexed { idx, item ->
            item.copy(id = 0, templateId = templateId, sortOrder = idx)
        }
        if (normalized.isNotEmpty()) {
            insertTemplateExercises(normalized)
        }
        return templateId
    }
}

@Dao
interface BodyMetricDao {
    @Query("SELECT * FROM body_metrics ORDER BY date ASC")
    fun observeAllMetrics(): Flow<List<BodyMetricEntity>>

    @Query("SELECT * FROM body_metrics ORDER BY date ASC")
    suspend fun getAllMetricsOnce(): List<BodyMetricEntity>

    @Query("SELECT * FROM body_metrics WHERE date = :date LIMIT 1")
    suspend fun getByDate(date: String): BodyMetricEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(metric: BodyMetricEntity)

    @Delete
    suspend fun delete(metric: BodyMetricEntity)
}
