package com.cutstepssync.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.OutputStream

@Database(
    entities = [
        ExerciseEntity::class,
        WorkoutSetEntity::class,
        TemplateEntity::class,
        TemplateExerciseEntity::class,
        BodyMetricEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun workoutSetDao(): WorkoutSetDao
    abstract fun templateDao(): TemplateDao
    abstract fun bodyMetricDao(): BodyMetricDao

    /**
     * Build a transactionally consistent raw SQLite snapshot in `cacheDir` and return the temp file.
     * Caller owns deleting the returned file in a `finally` block.
     * Uses `VACUUM INTO` (SQLite 3.27+, API 30+), falling back to an outside-transaction
     * `PRAGMA wal_checkpoint(TRUNCATE)` copy on API 28–29 so the connection never blocks itself.
     */
    fun createRawDatabaseSnapshot(context: Context): java.io.File {
        val tempSnapshot = java.io.File.createTempFile("reps_snapshot_", ".db", context.applicationContext.cacheDir)
        tempSnapshot.delete() // VACUUM INTO requires the destination file not to exist yet
        try {
            val escapedPath = tempSnapshot.absolutePath.replace("'", "''")
            val vacuumed = runCatching {
                openHelper.writableDatabase.execSQL("VACUUM INTO '$escapedPath'")
                tempSnapshot.exists() && tempSnapshot.length() > 0L
            }.getOrDefault(false)

            if (vacuumed) return tempSnapshot

            var checkpointed = false
            for (attempt in 0 until 5) {
                openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { cursor ->
                    if (cursor.moveToFirst() && cursor.getInt(0) == 0) {
                        checkpointed = true
                    }
                }
                if (checkpointed) break
                Thread.sleep(60)
            }
            check(checkpointed) { "Database is busy; close active reads and retry backup." }
            val dbFile = context.applicationContext.getDatabasePath(DATABASE_NAME)
            dbFile.inputStream().use { input ->
                tempSnapshot.outputStream().use { output -> input.copyTo(output) }
            }
            return tempSnapshot
        } catch (e: Exception) {
            tempSnapshot.delete()
            throw e
        }
    }

    /** Create a consistent raw SQLite backup into [outputStream]. */
    fun exportRawDatabase(context: Context, outputStream: OutputStream) {
        val snapshot = createRawDatabaseSnapshot(context)
        try {
            snapshot.inputStream().use { it.copyTo(outputStream) }
            outputStream.flush()
        } finally {
            snapshot.delete()
        }
    }

    companion object {
        const val DATABASE_NAME: String = "cut_steps_sync.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE body_metrics ADD COLUMN sleepStartMinutes INTEGER")
                db.execSQL("ALTER TABLE body_metrics ADD COLUMN sleepEndMinutes INTEGER")
                db.execSQL("ALTER TABLE body_metrics ADD COLUMN sleepSource TEXT NOT NULL DEFAULT 'MANUAL'")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE template_exercises ADD COLUMN targetRepsMax INTEGER")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE body_metrics ADD COLUMN weightTimeMinutes INTEGER")
                db.execSQL("ALTER TABLE body_metrics ADD COLUMN waistTimeMinutes INTEGER")
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE body_metrics ADD COLUMN caloriesKcal INTEGER")
                db.execSQL("ALTER TABLE body_metrics ADD COLUMN proteinGrams REAL")
                db.execSQL("ALTER TABLE template_exercises ADD COLUMN supersetGroup INTEGER")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME,
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build().also { instance = it }
            }
    }
}
