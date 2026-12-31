package com.cutstepssync.data.fitnotes

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cutstepssync.data.WorkoutRepository
import com.cutstepssync.data.db.AppDatabase
import com.cutstepssync.data.db.ExerciseType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class FitNotesSqliteImporterTest {

    private lateinit var app: Application
    private lateinit var roomDb: AppDatabase
    private lateinit var repository: WorkoutRepository
    private lateinit var tempBackupFile: File

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        roomDb = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = WorkoutRepository(context = app, db = roomDb)
        tempBackupFile = File.createTempFile("fitnotes_test_", ".fitnotes", app.cacheDir)
        createSyntheticFitNotesBackup(tempBackupFile)
    }

    @After
    fun tearDown() {
        roomDb.close()
        tempBackupFile.delete()
    }

    @Test
    fun `imports workouts, comments, body metrics with unit conversion, and routines atomically`() = runBlocking {
        val summary = repository.importFitNotesSqliteFile(tempBackupFile)

        assertEquals(4, summary.importedSets)
        assertEquals(0, summary.skippedDuplicateSets)
        assertEquals(3, summary.createdExercises)
        assertTrue(summary.importedComments >= 2)
        assertEquals(2, summary.importedBodyMetrics)
        assertEquals(1, summary.importedTemplates)
        assertTrue(summary.totalPrsFlagged >= 1)

        val exercises = repository.observeExercises().first()
        val bench = exercises.first { it.name == "Flat Dumbbell Bench Press" }
        val treadmill = exercises.first { it.name == "Running (Treadmill)" }
        assertEquals(ExerciseType.WEIGHT_REPS, bench.type)
        assertEquals(ExerciseType.DISTANCE_TIME, treadmill.type)

        val sets = repository.observeAllSetsWithExercise().first()
        assertEquals(4, sets.size)
        val benchSets = sets.filter { it.exercise.id == bench.id }
        assertEquals(2, benchSets.size)
        assertEquals("paused reps, felt chest", benchSets[0].set.comment)
        assertTrue(benchSets[1].set.isWeightPr)

        val treadmillSet = sets.first { it.exercise.id == treadmill.id }.set
        assertEquals(1.87, treadmillSet.distance!!, 0.001)
        assertEquals("km", treadmillSet.distanceUnit)
        assertEquals(780, treadmillSet.durationSec)

        val metrics = repository.observeBodyMetrics().first()
        assertEquals(2, metrics.size)
        // Dec 22 had 170.0 lbs -> 77.11 kg and 32.0 in -> 81.28 cm
        assertEquals(77.11, metrics[0].weightKg!!, 0.02)
        assertEquals(81.28, metrics[0].waistCm!!, 0.02)
        // Dec 23 had metric 76.4 kg and 81.0 cm
        assertEquals(76.4, metrics[1].weightKg!!, 0.01)
        assertEquals(81.0, metrics[1].waistCm!!, 0.01)

        val templates = repository.observeTemplates().first()
        assertEquals(1, templates.size)
        assertEquals("Push Pull - Upper A", templates[0].template.name)
        assertEquals(listOf("Flat Dumbbell Bench Press", "Lat Pulldown"), templates[0].orderedItems.map { it.exercise.name })
    }

    @Test
    fun `re-importing the same fitnotes backup skips every duplicate cleanly`() = runBlocking {
        val first = repository.importFitNotesSqliteFile(tempBackupFile)
        val second = repository.importFitNotesSqliteFile(tempBackupFile)

        assertEquals(4, first.importedSets)
        assertEquals(0, second.importedSets)
        assertEquals(4, second.skippedDuplicateSets)
        assertEquals(0, second.createdExercises)
        assertEquals(0, second.importedBodyMetrics)
        assertEquals(0, second.importedTemplates)

        val totalSets = repository.observeAllSetsWithExercise().first()
        assertNotNull(totalSets)
        assertEquals(4, totalSets.size)
    }

    @Test
    fun `strength rows with default zero distance and non-null distance_unit_id stay WEIGHT_REPS`() = runBlocking {
        val defaultDistFile = File.createTempFile("fitnotes_zero_dist_", ".fitnotes", app.cacheDir)
        try {
            if (defaultDistFile.exists()) defaultDistFile.delete()
            SQLiteDatabase.openOrCreateDatabase(defaultDistFile, null).use { db ->
                db.execSQL("CREATE TABLE Category (_id INTEGER PRIMARY KEY, name TEXT)")
                db.execSQL("CREATE TABLE exercise (_id INTEGER PRIMARY KEY, name TEXT, category_id INTEGER, exercise_type_id INTEGER)")
                db.execSQL(
                    """CREATE TABLE training_log (
                        _id INTEGER PRIMARY KEY,
                        exercise_id INTEGER,
                        date TEXT,
                        metric_weight REAL,
                        reps INTEGER,
                        distance REAL,
                        distance_unit_id INTEGER,
                        duration_seconds INTEGER
                    )""",
                )
                db.execSQL("INSERT INTO Category VALUES (1, 'Chest')")
                db.execSQL("INSERT INTO exercise VALUES (1, 'Barbell Bench Press', 1, 0)")
                db.execSQL("INSERT INTO training_log VALUES (1, 1, '2026-12-23', 80.0, 8, 0.0, 0, 0)")
            }

            val summary = repository.importFitNotesSqliteFile(defaultDistFile)
            assertEquals(1, summary.importedSets)
            val bench = repository.observeExercises().first().first { it.name == "Barbell Bench Press" }
            assertEquals(ExerciseType.WEIGHT_REPS, bench.type)
            val set = repository.observeAllSetsWithExercise().first().first { it.exercise.id == bench.id }.set
            assertEquals(80.0, set.weightKg!!, 0.001)
            assertEquals(8, set.reps)
            assertEquals(null, set.distance)
            assertEquals(null, set.distanceUnit)
        } finally {
            defaultDistFile.delete()
        }
    }

    @Test
    fun `timed exercise with default zero distance stays TIME and routine_section_exercise imports`() = runBlocking {
        val sectionFile = File.createTempFile("fitnotes_section_", ".fitnotes", app.cacheDir)
        try {
            if (sectionFile.exists()) sectionFile.delete()
            SQLiteDatabase.openOrCreateDatabase(sectionFile, null).use { db ->
                db.execSQL("CREATE TABLE Category (_id INTEGER PRIMARY KEY, name TEXT)")
                db.execSQL("CREATE TABLE exercise (_id INTEGER PRIMARY KEY, name TEXT, category_id INTEGER, exercise_type_id INTEGER)")
                db.execSQL(
                    """CREATE TABLE training_log (
                        _id INTEGER PRIMARY KEY,
                        exercise_id INTEGER,
                        date TEXT,
                        metric_weight REAL,
                        reps INTEGER,
                        distance REAL,
                        distance_unit_id INTEGER,
                        duration_seconds INTEGER
                    )""",
                )
                db.execSQL("CREATE TABLE routine (_id INTEGER PRIMARY KEY, name TEXT)")
                db.execSQL("CREATE TABLE routine_section (_id INTEGER PRIMARY KEY, routine_id INTEGER, name TEXT)")
                db.execSQL("CREATE TABLE routine_section_exercise (_id INTEGER PRIMARY KEY, routine_section_id INTEGER, exercise_id INTEGER, sort_order INTEGER, sets INTEGER, reps INTEGER)")

                db.execSQL("INSERT INTO Category VALUES (1, 'Abs')")
                db.execSQL("INSERT INTO exercise VALUES (1, 'Plank', 1, 2)")
                db.execSQL("INSERT INTO training_log VALUES (1, 1, '2026-12-23', 0.0, 0, 0.0, NULL, 60)")
                db.execSQL("INSERT INTO routine VALUES (1, 'Core')")
                db.execSQL("INSERT INTO routine_section VALUES (10, 1, 'Day A')")
                db.execSQL("INSERT INTO routine_section_exercise VALUES (1, 10, 1, 0, 3, 60)")
            }

            val summary = repository.importFitNotesSqliteFile(sectionFile)
            assertEquals(1, summary.importedSets)
            assertEquals(1, summary.importedTemplates)
            val plank = repository.observeExercises().first().first { it.name == "Plank" }
            assertEquals(ExerciseType.TIME, plank.type)
            val set = repository.observeAllSetsWithExercise().first().first { it.exercise.id == plank.id }.set
            assertEquals(null, set.distance)
            assertEquals(60, set.durationSec)
            val tpl = repository.observeTemplates().first().first()
            assertEquals("Core - Day A", tpl.template.name)
        } finally {
            sectionFile.delete()
        }
    }

    @Test
    fun `imports Reps own Room SQLite schema losslessly without dropping weights or duplicating sets`() = runBlocking {
        val repsDbFile = File.createTempFile("reps_own_schema_", ".db", app.cacheDir)
        try {
            if (repsDbFile.exists()) repsDbFile.delete()
            SQLiteDatabase.openOrCreateDatabase(repsDbFile, null).use { db ->
                db.execSQL("CREATE TABLE exercises (id INTEGER PRIMARY KEY, name TEXT, category TEXT, type TEXT, notes TEXT, isArchived INTEGER)")
                db.execSQL("CREATE TABLE workout_sets (id INTEGER PRIMARY KEY, date TEXT, exerciseId INTEGER, setOrder INTEGER, weightKg REAL, reps INTEGER, distance REAL, distanceUnit TEXT, durationSec INTEGER, comment TEXT, timestamp INTEGER)")
                db.execSQL("CREATE TABLE body_metrics (date TEXT PRIMARY KEY, weightKg REAL, waistCm REAL, sleepHours REAL, notes TEXT, sleepStartMinutes INTEGER, sleepEndMinutes INTEGER, sleepSource TEXT)")
                db.execSQL("CREATE TABLE templates (id INTEGER PRIMARY KEY, name TEXT, accentColorHex TEXT, sortOrder INTEGER)")
                db.execSQL("CREATE TABLE template_exercises (id INTEGER PRIMARY KEY, templateId INTEGER, exerciseId INTEGER, sortOrder INTEGER, targetSets INTEGER, targetReps INTEGER)")

                db.execSQL("INSERT INTO exercises VALUES (1, 'Smith Squat', 'Legs', 'WEIGHT_REPS', 'Pin 3', 0)")
                db.execSQL("INSERT INTO workout_sets VALUES (1, '2026-12-23', 1, 1, 60.0, 8, NULL, NULL, NULL, 'strong', 1000)")
                db.execSQL("INSERT INTO body_metrics VALUES ('2026-12-23', 76.2, 82.0, 7.5, 'lean', 1415, 425, 'AUTO')")
                db.execSQL("INSERT INTO templates VALUES (1, 'Legs A', '#F5A623', 0)")
                db.execSQL("INSERT INTO template_exercises VALUES (1, 1, 1, 0, 4, 8)")
            }

            val first = repository.importFitNotesSqliteFile(repsDbFile)
            assertEquals(1, first.importedSets)
            assertEquals(1, first.importedBodyMetrics)
            assertEquals(1, first.importedTemplates)

            val savedSet = repository.observeAllSetsWithExercise().first().first().set
            assertEquals(60.0, savedSet.weightKg!!, 0.001)
            assertEquals(8, savedSet.reps)

            val savedBody = repository.observeBodyMetrics().first().first()
            assertEquals(76.2, savedBody.weightKg!!, 0.001)
            assertEquals(82.0, savedBody.waistCm!!, 0.001)
            assertEquals(7.5, savedBody.sleepHours!!, 0.01)
            assertEquals(1415, savedBody.sleepStartMinutes)
            assertEquals(425, savedBody.sleepEndMinutes)
            assertEquals("AUTO", savedBody.sleepSource)

            // Re-importing the exact same snapshot produces zero duplicate sets and preserves sleep window
            val second = repository.importFitNotesSqliteFile(repsDbFile)
            assertEquals(0, second.importedSets)
            assertEquals(1, second.skippedDuplicateSets)
            assertEquals(1, repository.observeAllSetsWithExercise().first().size)
            val afterSecondBody = repository.observeBodyMetrics().first().first()
            assertEquals(1415, afterSecondBody.sleepStartMinutes)
            assertEquals(425, afterSecondBody.sleepEndMinutes)
            assertEquals("AUTO", afterSecondBody.sleepSource)
        } finally {
            repsDbFile.delete()
        }
    }

    @Test
    fun `imports MeasurementUnit join, weigh-in time with earliest-morning win, and default kg Barbell weight`() = runBlocking {
        val backupFile = File.createTempFile("fitnotes_v24_real_schema_", ".fitnotes", app.cacheDir)
        try {
            SQLiteDatabase.openOrCreateDatabase(backupFile, null).use { db ->
                db.execSQL("CREATE TABLE MeasurementUnit (_id INTEGER PRIMARY KEY, short_name TEXT)")
                db.execSQL("CREATE TABLE Measurement (_id INTEGER PRIMARY KEY, name TEXT, unit_id INTEGER)")
                db.execSQL("CREATE TABLE MeasurementRecord (_id INTEGER PRIMARY KEY, measurement_id INTEGER, date TEXT, time TEXT, value REAL, comment TEXT)")
                db.execSQL("CREATE TABLE Barbell (_id INTEGER PRIMARY KEY, weight REAL, unit INTEGER, exercise_id INTEGER)")

                db.execSQL("INSERT INTO MeasurementUnit VALUES (2, 'kgs'), (4, 'cm')")
                db.execSQL("INSERT INTO Measurement VALUES (1, 'Bodyweight', 2), (6, 'Waist', 4)")
                db.execSQL("INSERT INTO MeasurementRecord VALUES (1, 1, '2025-10-12', '09:45:21', 100.11, 'post meal')")
                db.execSQL("INSERT INTO MeasurementRecord VALUES (2, 1, '2025-10-12', '07:51:37', 99.12, 'fasted')")
                db.execSQL("INSERT INTO MeasurementRecord VALUES (3, 6, '2025-10-12', '07:55:00', 98.0, '')")
                db.execSQL("INSERT INTO Barbell VALUES (1, 18.0, 0, 0), (2, 45.0, 1, 0), (3, 20.0, 0, 53)")
            }

            repository.importFitNotesSqliteFile(backupFile)
            val savedBody = repository.observeBodyMetrics().first().single()
            assertEquals(99.12, savedBody.weightKg!!, 0.001)
            assertEquals(7 * 60 + 51, savedBody.weightTimeMinutes)
            assertEquals(98.0, savedBody.waistCm!!, 0.001)
            assertEquals(7 * 60 + 55, savedBody.waistTimeMinutes)
            assertEquals(18.0, com.cutstepssync.SyncPreferences(app).load().barbellWeightKg, 0.001)
        } finally {
            backupFile.delete()
        }
    }

    @Test
    fun `imports Reps v5 SQLite backup preserving calories, protein, nutrition-only days, and template superset groups`() = runBlocking {
        val v5DbFile = File.createTempFile("reps_v5_backup_", ".db", app.cacheDir)
        try {
            SQLiteDatabase.openOrCreateDatabase(v5DbFile, null).use { db ->
                db.execSQL("CREATE TABLE exercises (id INTEGER PRIMARY KEY, name TEXT, category TEXT, type TEXT, notes TEXT, isArchived INTEGER)")
                db.execSQL("CREATE TABLE workout_sets (id INTEGER PRIMARY KEY, date TEXT, exerciseId INTEGER, setOrder INTEGER, weightKg REAL, reps INTEGER, distance REAL, distanceUnit TEXT, durationSec INTEGER, comment TEXT, timestamp INTEGER)")
                db.execSQL("CREATE TABLE templates (id INTEGER PRIMARY KEY, name TEXT, accentColorHex TEXT, sortOrder INTEGER, lastUsedDate TEXT)")
                db.execSQL("CREATE TABLE template_exercises (id INTEGER PRIMARY KEY, templateId INTEGER, exerciseId INTEGER, sortOrder INTEGER, targetSets INTEGER, targetReps INTEGER, targetRepsMax INTEGER, supersetGroup INTEGER)")
                db.execSQL("CREATE TABLE body_metrics (date TEXT PRIMARY KEY, weightKg REAL, waistCm REAL, sleepHours REAL, notes TEXT, sleepStartMinutes INTEGER, sleepEndMinutes INTEGER, sleepSource TEXT, weightTimeMinutes INTEGER, waistTimeMinutes INTEGER, caloriesKcal INTEGER, proteinGrams REAL)")

                db.execSQL("INSERT INTO exercises VALUES (1, 'EZ-Bar Curl', 'Biceps', 'WEIGHT_REPS', '', 0)")
                db.execSQL("INSERT INTO exercises VALUES (2, 'Cable Pushdown', 'Triceps', 'WEIGHT_REPS', '', 0)")
                db.execSQL("INSERT INTO templates VALUES (1, 'Arms SS', '#38BDF8', 0, '2026-12-30')")
                db.execSQL("INSERT INTO template_exercises VALUES (1, 1, 1, 0, 3, 10, 12, 1)")
                db.execSQL("INSERT INTO template_exercises VALUES (2, 1, 2, 1, 3, 10, 12, 1)")
                // Day 1: full row + nutrition; Day 2: nutrition-only row; Day 3: note-only row
                db.execSQL("INSERT INTO body_metrics VALUES ('2026-12-29', 96.4, 88.0, 7.6, 'cut', 1410, 425, 'AUTO', 460, 462, 1850, 152.5)")
                db.execSQL("INSERT INTO body_metrics VALUES ('2026-12-30', NULL, NULL, NULL, NULL, NULL, NULL, 'MANUAL', NULL, NULL, 1790, 148.0)")
                db.execSQL("INSERT INTO body_metrics VALUES ('2026-12-31', NULL, NULL, NULL, 'Deload travel day', NULL, NULL, 'MANUAL', NULL, NULL, NULL, NULL)")
            }

            val summary = repository.importFitNotesSqliteFile(v5DbFile)
            assertEquals(3, summary.importedBodyMetrics)
            assertEquals(1, summary.importedTemplates)

            val metricsByDate = repository.observeBodyMetrics().first().associateBy { it.date }
            val dec29 = metricsByDate.getValue("2026-12-29")
            assertEquals(1850, dec29.caloriesKcal)
            assertEquals(152.5, dec29.proteinGrams!!, 0.01)

            val dec30 = metricsByDate.getValue("2026-12-30")
            assertEquals(null, dec30.weightKg)
            assertEquals(1790, dec30.caloriesKcal)
            assertEquals(148.0, dec30.proteinGrams!!, 0.01)

            val dec31 = metricsByDate.getValue("2026-12-31")
            assertEquals(null, dec31.weightKg)
            assertEquals("Deload travel day", dec31.notes)

            val tpl = repository.observeTemplates().first().single { it.template.name == "Arms SS" }
            assertEquals(listOf(1, 1), tpl.orderedItems.map { it.templateExercise.supersetGroup })
        } finally {
            v5DbFile.delete()
        }
    }

    private fun createSyntheticFitNotesBackup(file: File) {
        if (file.exists()) file.delete()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE Category (_id INTEGER PRIMARY KEY, name TEXT)")
            db.execSQL("CREATE TABLE exercise (_id INTEGER PRIMARY KEY, name TEXT, category_id INTEGER, exercise_type_id INTEGER, notes TEXT)")
            db.execSQL(
                """CREATE TABLE training_log (
                    _id INTEGER PRIMARY KEY,
                    exercise_id INTEGER,
                    date TEXT,
                    metric_weight REAL,
                    reps INTEGER,
                    distance REAL,
                    distance_unit_id INTEGER,
                    duration_seconds INTEGER,
                    comment TEXT
                )""",
            )
            db.execSQL("CREATE TABLE Comment (_id INTEGER PRIMARY KEY, owner_id INTEGER, owner_type_id INTEGER, comment TEXT)")
            db.execSQL("CREATE TABLE Measurement (_id INTEGER PRIMARY KEY, name TEXT, unit TEXT)")
            db.execSQL("CREATE TABLE MeasurementRecord (_id INTEGER PRIMARY KEY, measurement_id INTEGER, date TEXT, value REAL, comment TEXT)")
            db.execSQL("CREATE TABLE Routine (_id INTEGER PRIMARY KEY, name TEXT)")
            db.execSQL("CREATE TABLE RoutineWorkout (_id INTEGER PRIMARY KEY, routine_id INTEGER, name TEXT, sort_order INTEGER)")
            db.execSQL("CREATE TABLE RoutineWorkoutExercise (_id INTEGER PRIMARY KEY, routine_workout_id INTEGER, exercise_id INTEGER, sort_order INTEGER, sets INTEGER, reps INTEGER)")

            db.execSQL("INSERT INTO Category VALUES (1, 'Chest'), (2, 'Back'), (3, 'Cardio')")
            db.execSQL("INSERT INTO exercise VALUES (10, 'Flat Dumbbell Bench Press', 1, 0, 'retract scapula'), (11, 'Lat Pulldown', 2, 0, ''), (12, 'Running (Treadmill)', 3, 1, '')")

            db.execSQL("INSERT INTO training_log VALUES (100, 10, '2026-12-20', 20.0, 8, NULL, NULL, NULL, '')")
            db.execSQL("INSERT INTO training_log VALUES (101, 10, '2026-12-23', 22.5, 8, NULL, NULL, NULL, 'top working set')")
            db.execSQL("INSERT INTO training_log VALUES (102, 11, '2026-12-23', 40.0, 12, NULL, NULL, NULL, NULL)")
            db.execSQL("INSERT INTO training_log VALUES (103, 12, '2026-12-23', 0.0, 0, 1.87, 1, 780, 'steady pace')")

            db.execSQL("INSERT INTO Comment VALUES (1, 100, 1, 'paused reps, felt chest')")

            db.execSQL("INSERT INTO Measurement VALUES (1, 'Body Weight', 'lbs'), (2, 'Waist', 'in'), (3, 'Weight', 'kg'), (4, 'Waist Size', 'cm')")
            db.execSQL("INSERT INTO MeasurementRecord VALUES (1, 1, '2026-12-22', 170.0, 'morning'), (2, 2, '2026-12-22', 32.0, '')")
            db.execSQL("INSERT INTO MeasurementRecord VALUES (3, 3, '2026-12-23', 76.4, ''), (4, 4, '2026-12-23', 81.0, '')")

            db.execSQL("INSERT INTO Routine VALUES (1, 'Push Pull')")
            db.execSQL("INSERT INTO RoutineWorkout VALUES (10, 1, 'Upper A', 0)")
            db.execSQL("INSERT INTO RoutineWorkoutExercise VALUES (1, 10, 10, 0, 3, 8), (2, 10, 11, 1, 3, 12)")
        }
    }
}
