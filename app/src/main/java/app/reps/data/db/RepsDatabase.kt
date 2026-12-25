package app.reps.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** Host the single local Room SQLite database for Reps. */
@Database(
    entities = [
        ExerciseEntity::class,
        WorkoutDaySlotEntity::class,
        WorkoutSetEntity::class,
        DayTemplateEntity::class,
        DayTemplateItemEntity::class,
        BodyEntryEntity::class,
        SleepEntryEntity::class,
        AppSettingEntity::class,
        DailyStepsCacheEntity::class,
        SyncStreamStatusEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class RepsDatabase : RoomDatabase() {
    /** Return the primary data access object for all Room tables. */
    abstract fun repsDao(): RepsDao

    companion object {
        const val DB_NAME = "reps.db"

        @Volatile
        private var instance: RepsDatabase? = null

        /** Return the process-wide [RepsDatabase] singleton. */
        fun getInstance(context: Context): RepsDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    RepsDatabase::class.java,
                    DB_NAME,
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
