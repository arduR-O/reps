package com.cutstepssync.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class ExerciseType {
    WEIGHT_REPS,
    BODYWEIGHT_REPS,
    TIME,
    DISTANCE_TIME,
}

@Entity(
    tableName = "exercises",
    indices = [Index(value = ["name"], unique = true)],
)
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val type: ExerciseType = ExerciseType.WEIGHT_REPS,
    val notes: String = "",
    val isArchived: Boolean = false,
)

@Entity(
    tableName = "workout_sets",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["date"]),
        Index(value = ["exerciseId"]),
        Index(value = ["date", "exerciseId"]),
    ],
)
data class WorkoutSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val exerciseId: Long,
    val setOrder: Int,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val distance: Double? = null,
    val distanceUnit: String? = null,
    val durationSec: Int? = null,
    val comment: String? = null,
    val isWeightPr: Boolean = false,
    val isRepPr: Boolean = false,
    val isE1rmPr: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "templates")
data class TemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val accentColorHex: String = "#38BDF8",
    val sortOrder: Int = 0,
    val lastUsedDate: String? = null,
)

@Entity(
    tableName = "template_exercises",
    foreignKeys = [
        ForeignKey(
            entity = TemplateEntity::class,
            parentColumns = ["id"],
            childColumns = ["templateId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["templateId"]),
        Index(value = ["exerciseId"]),
    ],
)
data class TemplateExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val templateId: Long,
    val exerciseId: Long,
    val sortOrder: Int,
    val targetSets: Int = 3,
    val targetReps: Int = 8,
    val targetRepsMax: Int? = null,
    val supersetGroup: Int? = null,
) {
    /** Normalized upper bound when strictly greater than [targetReps], otherwise null. */
    val normalizedMaxReps: Int?
        get() = targetRepsMax?.takeIf { it > targetReps }

    /** Format rep target as `"8–12"` for a range or `"8"` for a single target. */
    fun formatRepRange(): String =
        normalizedMaxReps?.let { "$targetReps–$it" } ?: "$targetReps"

    /** Format complete set/rep scheme as `"3 × 8–12"`, `"3 × 8"`, or `"3 sets"` for timed/cardio lifts. */
    fun formatTargetScheme(exerciseType: ExerciseType = ExerciseType.WEIGHT_REPS): String =
        if (exerciseType == ExerciseType.TIME || exerciseType == ExerciseType.DISTANCE_TIME) {
            if (targetSets == 1) "1 set" else "$targetSets sets"
        } else {
            "$targetSets × ${formatRepRange()}"
        }
}

@Entity(tableName = "body_metrics")
data class BodyMetricEntity(
    @PrimaryKey val date: String,
    val weightKg: Double? = null,
    val waistCm: Double? = null,
    val sleepHours: Double? = null,
    val notes: String? = null,
    val sleepStartMinutes: Int? = null,
    val sleepEndMinutes: Int? = null,
    val sleepSource: String = "MANUAL",
    val weightTimeMinutes: Int? = null,
    val waistTimeMinutes: Int? = null,
    val caloriesKcal: Int? = null,
    val proteinGrams: Double? = null,
) {
    /** True when at least one body, sleep, note, or nutrition field is populated on this day's row. */
    fun hasAnyData(): Boolean =
        weightKg != null ||
            waistCm != null ||
            sleepHours != null ||
            !notes.isNullOrBlank() ||
            caloriesKcal != null ||
            proteinGrams != null
}

data class WorkoutSetWithExercise(
    @Embedded val set: WorkoutSetEntity,
    @Relation(
        parentColumn = "exerciseId",
        entityColumn = "id",
    )
    val exercise: ExerciseEntity,
)

data class TemplateExerciseWithDetail(
    @Embedded val templateExercise: TemplateExerciseEntity,
    @Relation(
        parentColumn = "exerciseId",
        entityColumn = "id",
    )
    val exercise: ExerciseEntity,
)

data class TemplateWithExercises(
    @Embedded val template: TemplateEntity,
    @Relation(
        entity = TemplateExerciseEntity::class,
        parentColumn = "id",
        entityColumn = "templateId",
    )
    val items: List<TemplateExerciseWithDetail>,
) {
    val orderedItems: List<TemplateExerciseWithDetail>
        get() = items.sortedBy { it.templateExercise.sortOrder }
}
