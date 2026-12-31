package com.cutstepssync.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.cutstepssync.data.db.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Real SQLite-on-disk upgrade test proving an existing v3.1.0 phone database (Room schema v4)
 * migrates cleanly through [AppDatabase.MIGRATION_4_5] with zero schema validation crashes and
 * zero data loss.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RoomMigrationTest {

    @Test
    fun `existing v4 phone database migrates cleanly to v5 preserving all workouts, templates, and body logs`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v4_to_v5_test.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // 1. Create an authentic Room v4 database on disk matching v3.1.0 exact DDL
        val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `exercises` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `notes` TEXT NOT NULL,
                    `isArchived` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_exercises_name` ON `exercises` (`name`)")

            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `workout_sets` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `date` TEXT NOT NULL,
                    `exerciseId` INTEGER NOT NULL,
                    `setOrder` INTEGER NOT NULL,
                    `weightKg` REAL,
                    `reps` INTEGER,
                    `distance` REAL,
                    `distanceUnit` TEXT,
                    `durationSec` INTEGER,
                    `comment` TEXT,
                    `isWeightPr` INTEGER NOT NULL,
                    `isRepPr` INTEGER NOT NULL,
                    `isE1rmPr` INTEGER NOT NULL,
                    `timestamp` INTEGER NOT NULL,
                    FOREIGN KEY(`exerciseId`) REFERENCES `exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sets_date` ON `workout_sets` (`date`)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sets_exerciseId` ON `workout_sets` (`exerciseId`)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sets_date_exerciseId` ON `workout_sets` (`date`, `exerciseId`)")

            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `templates` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `accentColorHex` TEXT NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `lastUsedDate` TEXT
                )
                """.trimIndent(),
            )

            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `template_exercises` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `templateId` INTEGER NOT NULL,
                    `exerciseId` INTEGER NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `targetSets` INTEGER NOT NULL,
                    `targetReps` INTEGER NOT NULL,
                    `targetRepsMax` INTEGER,
                    FOREIGN KEY(`templateId`) REFERENCES `templates`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`exerciseId`) REFERENCES `exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_template_exercises_templateId` ON `template_exercises` (`templateId`)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_template_exercises_exerciseId` ON `template_exercises` (`exerciseId`)")

            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `body_metrics` (
                    `date` TEXT NOT NULL,
                    `weightKg` REAL,
                    `waistCm` REAL,
                    `sleepHours` REAL,
                    `notes` TEXT,
                    `sleepStartMinutes` INTEGER,
                    `sleepEndMinutes` INTEGER,
                    `sleepSource` TEXT NOT NULL,
                    `weightTimeMinutes` INTEGER,
                    `waistTimeMinutes` INTEGER,
                    PRIMARY KEY(`date`)
                )
                """.trimIndent(),
            )

            // Seed real v4 user data
            rawDb.execSQL("INSERT INTO exercises (id, name, category, type, notes, isArchived) VALUES (1, 'Bench Press', 'Chest', 'WEIGHT_REPS', 'Pause', 0)")
            rawDb.execSQL("INSERT INTO workout_sets (id, date, exerciseId, setOrder, weightKg, reps, isWeightPr, isRepPr, isE1rmPr, timestamp) VALUES (1, '2026-12-30', 1, 1, 100.0, 6, 1, 0, 1, 1798600000000)")
            rawDb.execSQL("INSERT INTO templates (id, name, accentColorHex, sortOrder, lastUsedDate) VALUES (1, 'Upper A', '#38BDF8', 0, '2026-12-30')")
            rawDb.execSQL("INSERT INTO template_exercises (id, templateId, exerciseId, sortOrder, targetSets, targetReps, targetRepsMax) VALUES (1, 1, 1, 0, 4, 8, 10)")
            rawDb.execSQL("INSERT INTO body_metrics (date, weightKg, waistCm, sleepHours, notes, sleepStartMinutes, sleepEndMinutes, sleepSource, weightTimeMinutes, waistTimeMinutes) VALUES ('2026-12-30', 98.4, 92.0, 7.5, 'Morning', 1410, 420, 'AUTO', 455, 460)")
            rawDb.version = 4
        } finally {
            rawDb.close()
        }

        // 2. Open with Room v5 + MIGRATION_4_5 (triggers Room's strict validateMigration check!)
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
            )
            .allowMainThreadQueries()
            .build()

        try {
            // Verify every pre-existing v4 record survived intact
            val sets = migratedDb.workoutSetDao().getAllSetsWithExerciseOnce()
            assertEquals(1, sets.size)
            assertEquals("Bench Press", sets[0].exercise.name)
            assertEquals(100.0, sets[0].set.weightKg!!, 0.001)

            val templates = migratedDb.templateDao().getTemplatesWithExercisesOnce()
            assertEquals(1, templates.size)
            assertEquals(1, templates[0].items.size)
            assertNull(templates[0].items[0].templateExercise.supersetGroup)
            assertEquals(10, templates[0].items[0].templateExercise.targetRepsMax)

            val body = migratedDb.bodyMetricDao().getByDate("2026-12-30")!!
            assertEquals(98.4, body.weightKg!!, 0.001)
            assertEquals(7.5, body.sleepHours!!, 0.001)
            assertEquals("AUTO", body.sleepSource)
            assertEquals(455, body.weightTimeMinutes)
            assertNull(body.caloriesKcal)
            assertNull(body.proteinGrams)

            // Verify new v5 columns write & read cleanly
            migratedDb.bodyMetricDao().upsert(body.copy(caloriesKcal = 1850, proteinGrams = 158.5))
            val updatedBody = migratedDb.bodyMetricDao().getByDate("2026-12-30")!!
            assertEquals(1850, updatedBody.caloriesKcal)
            assertEquals(158.5, updatedBody.proteinGrams!!, 0.001)

            val days7 = migratedDb.workoutSetDao().countWorkoutDaysInRange("2026-12-25", "2026-12-31")
            assertEquals(1, days7)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
