package app.reps.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Exercise definition in the local library. */
@Entity(
    tableName = "exercises",
    indices = [
        Index(value = ["name"], unique = true),
        Index(value = ["muscleGroup"]),
    ],
)
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val categoryName: String,
    val muscleGroup: String,
    val exerciseType: String,
    val formCues: String = "",
    val isArchived: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

/**
 * Planned or active exercise slot in a specific calendar day's workout queue.
 *
 * Allows loading templates with target sets and rep ranges (`3 × 8–12`) before logging sets,
 * reordering exercises, swapping an exercise mid-workout, and clearing unlogged planned slots.
 */
@Entity(
    tableName = "workout_day_slots",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["date", "exerciseId"], unique = true),
        Index(value = ["date", "sortOrder"]),
        Index(value = ["exerciseId"]),
    ],
)
data class WorkoutDaySlotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val date: String,
    val exerciseId: Long,
    val sortOrder: Int,
    val targetSets: Int? = null,
    val repRangeMin: Int? = null,
    val repRangeMax: Int? = null,
    val templateSource: String = "",
)

/** Individual logged set for an exercise on a given `YYYY-MM-DD` date. */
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
        Index(value = ["date", "exerciseId", "setOrder"]),
        Index(value = ["exerciseId", "date"]),
        Index(value = ["prMask"]),
    ],
)
data class WorkoutSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val date: String,
    val exerciseId: Long,
    val setOrder: Int,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val distanceValue: Double? = null,
    val distanceUnit: String? = null,
    val durationSeconds: Int? = null,
    val comment: String = "",
    val prMask: Int = 0,
    val loggedAtEpochMs: Long = System.currentTimeMillis(),
)

/** Reusable workout day template header. */
@Entity(
    tableName = "day_templates",
    indices = [Index(value = ["sortOrder"])],
)
data class DayTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val sortOrder: Int = 0,
    val notes: String = "",
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

/** Store an ordered exercise entry belonging to a [DayTemplateEntity]. */
@Entity(
    tableName = "day_template_items",
    foreignKeys = [
        ForeignKey(
            entity = DayTemplateEntity::class,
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
        Index(value = ["templateId", "sortOrder"]),
        Index(value = ["exerciseId"]),
    ],
)
data class DayTemplateItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val templateId: Long,
    val exerciseId: Long,
    val sortOrder: Int,
    val targetSets: Int = 3,
    val repRangeMin: Int = 8,
    val repRangeMax: Int = 12,
)

/**
 * Daily body metric record (`YYYY-MM-DD`).
 *
 * `weightSource` distinguishes `SHEET` (pulled from the user's LLM-logged common Google Sheet),
 * `IMPORT` (FitNotes historical import where earliest morning weigh-in wins), and `LOCAL`.
 */
@Entity(tableName = "body_entries")
data class BodyEntryEntity(
    @PrimaryKey val date: String,
    val weightKg: Double? = null,
    val weightTimeHm: String? = null,
    val weightRawHms: String? = null,
    val waistCm: Double? = null,
    val notes: String = "",
    val weightSource: String = "SHEET",
    val dirtyForSync: Boolean = false,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

/**
 * Nightly sleep record (`YYYY-MM-DD` wake date).
 *
 * Once `source == "MANUAL"`, automatic inference is structurally prevented from overwriting the row.
 */
@Entity(tableName = "sleep_entries")
data class SleepEntryEntity(
    @PrimaryKey val date: String,
    val durationHours: Double,
    val sleepStartHm: String? = null,
    val sleepEndHm: String? = null,
    val source: String = "AUTO",
    val notes: String = "",
    val dirtyForSync: Boolean = true,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

/** Store a key-value configuration setting inside Room for atomic portability. */
@Entity(tableName = "app_settings")
data class AppSettingEntity(
    @PrimaryKey val key: String,
    val value: String,
)

/** Cache a daily step total read from Health Connect for display and sync. */
@Entity(tableName = "daily_steps_cache")
data class DailyStepsCacheEntity(
    @PrimaryKey val date: String,
    val steps: Long,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

/** Store per-stream sync outcome and raw response body for user inspection. */
@Entity(tableName = "sync_stream_status")
data class SyncStreamStatusEntity(
    @PrimaryKey val stream: String,
    val state: String,
    val lastAttemptEpochMs: Long = 0L,
    val lastSuccessEpochMs: Long = 0L,
    val httpCode: Int = 0,
    val rawResponse: String = "",
    val errorMessage: String = "",
)

/** Joined view projection of a set with its exercise metadata. */
data class JoinedSetRow(
    val id: Long,
    val date: String,
    val exerciseId: Long,
    val exerciseName: String,
    val categoryName: String,
    val muscleGroup: String,
    val exerciseType: String,
    val formCues: String,
    val setOrder: Int,
    val weightKg: Double?,
    val reps: Int?,
    val distanceValue: Double?,
    val distanceUnit: String?,
    val durationSeconds: Int?,
    val comment: String,
    val prMask: Int,
    val loggedAtEpochMs: Long,
)

/** Joined view projection of a planned day slot with its exercise metadata. */
data class JoinedDaySlotRow(
    val slotId: Long,
    val date: String,
    val exerciseId: Long,
    val exerciseName: String,
    val categoryName: String,
    val muscleGroup: String,
    val exerciseType: String,
    val formCues: String,
    val sortOrder: Int,
    val targetSets: Int?,
    val repRangeMin: Int?,
    val repRangeMax: Int?,
    val templateSource: String,
)

/** Joined view projection of a day template item with its exercise metadata. */
data class JoinedTemplateItemRow(
    val itemId: Long,
    val templateId: Long,
    val templateName: String,
    val templateOrder: Int,
    val templateNotes: String,
    val exerciseId: Long,
    val exerciseName: String,
    val categoryName: String,
    val muscleGroup: String,
    val exerciseType: String,
    val sortOrder: Int,
    val targetSets: Int,
    val repRangeMin: Int,
    val repRangeMax: Int,
)
