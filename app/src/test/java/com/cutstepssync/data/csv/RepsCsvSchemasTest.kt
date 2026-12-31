package com.cutstepssync.data.csv

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cutstepssync.SyncPreferences
import com.cutstepssync.data.WorkoutRepository
import com.cutstepssync.data.db.AppDatabase
import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.TemplateExerciseEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class RepsCsvSchemasTest {

    private lateinit var app: Application
    private lateinit var roomDb: AppDatabase
    private lateinit var prefs: SyncPreferences
    private lateinit var repository: WorkoutRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("cut_steps_sync_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        prefs = SyncPreferences(app)
        roomDb = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = WorkoutRepository(context = app, db = roomDb, syncPreferences = prefs)
    }

    @After
    fun tearDown() {
        roomDb.close()
    }

    @Test
    fun `detects all five CSV kinds including minimal user headers`() {
        assertEquals(
            DetectedCsvKind.WORKOUTS,
            RepsCsvSchemas.detectCsvKind("Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time,Comment\n"),
        )
        assertEquals(
            DetectedCsvKind.TEMPLATES,
            RepsCsvSchemas.detectCsvKind("Template,Exercise,Target Sets,Target Reps\nUpper A,Bench Press,3,8\n"),
        )
        assertEquals(
            DetectedCsvKind.EXERCISES,
            RepsCsvSchemas.detectCsvKind("Exercise,Category,Type,Notes,Archived\nBench Press,Chest,WEIGHT_REPS,,false\n"),
        )
        assertEquals(
            DetectedCsvKind.BODY_METRICS,
            RepsCsvSchemas.detectCsvKind("Date,Weight (lbs),Waist (in),Sleep (h)\n2026-12-23,172.0,32.0,7.5\n"),
        )
        assertEquals(
            DetectedCsvKind.APP_CONFIG,
            RepsCsvSchemas.detectCsvKind("Key,Value,Description\nbarbell_weight_kg,15.0,Test\n"),
        )
        assertEquals(
            DetectedCsvKind.UNKNOWN,
            RepsCsvSchemas.detectCsvKind("Foo,Bar,Baz\n1,2,3\n"),
        )
    }

    @Test
    fun `imports user-authored minimal templates CSV and supports updates on re-import`() = runBlocking {
        val minimalCsv = """
            Template,Exercise,Category,Target Sets,Target Reps
            "Upper A, Heavy",Incline Dumbbell Press,Chest,4,8-10
            "Upper A, Heavy",Lat Pulldown,Back,3,10–12
            "Upper A, Heavy",Lat Pulldown,Back,3,10-12
            Lower A,Smith Squat,Legs,3,6
            ,Missing Template,Legs,3,8
        """.trimIndent()

        val first = repository.importTemplatesCsv(minimalCsv)
        assertEquals(2, first.createdTemplates)
        assertEquals(0, first.updatedTemplates)
        assertEquals(3, first.createdExercises)
        assertEquals(3, first.totalTemplateExercises)
        assertEquals(1, first.skippedLines)

        val templates = repository.observeTemplates().first()
        val upper = templates.first { it.template.name == "Upper A, Heavy" }
        assertEquals(listOf("Incline Dumbbell Press", "Lat Pulldown"), upper.orderedItems.map { it.exercise.name })
        assertEquals(4, upper.orderedItems[0].templateExercise.targetSets)
        assertEquals(8, upper.orderedItems[0].templateExercise.targetReps)
        assertEquals(10, upper.orderedItems[0].templateExercise.targetRepsMax)
        assertEquals("4 × 8–10", upper.orderedItems[0].templateExercise.formatTargetScheme())
        assertEquals(10, upper.orderedItems[1].templateExercise.targetReps)
        assertEquals(12, upper.orderedItems[1].templateExercise.targetRepsMax)

        // Round-trip export -> update -> re-import preserves rep ranges and updates existing template rather than duplicating.
        val exported = repository.exportTemplatesCsv()
        assertTrue(exported.contains(",4,8-10,"))
        assertTrue(exported.contains(",3,10-12,"))
        val updatedCsv = exported.replace(",4,8-10,", ",5,5-8,")
        val second = repository.importTemplatesCsv(updatedCsv)
        assertEquals(0, second.createdTemplates)
        assertEquals(2, second.updatedTemplates)

        val afterUpdate = repository.observeTemplates().first()
        assertEquals(2, afterUpdate.size)
        val updatedUpper = afterUpdate.first { it.template.name == "Upper A, Heavy" }
        assertEquals(5, updatedUpper.orderedItems[0].templateExercise.targetSets)
        assertEquals(5, updatedUpper.orderedItems[0].templateExercise.targetReps)
        assertEquals(8, updatedUpper.orderedItems[0].templateExercise.targetRepsMax)
    }

    @Test
    fun `imports exercises CSV with notes and archived flag and exports round-trip`() = runBlocking {
        val csv = """
            Exercise,Category,Type,Notes,Archived
            Smith Squat,Legs,WEIGHT_REPS,"Pin 4, feet slightly forward",false
            Old Machine Fly,Chest,WEIGHT_REPS,"Deprecated machine",true
        """.trimIndent()

        val summary = repository.importExercisesCsv(csv)
        assertEquals(2, summary.createdExercises)
        assertEquals(0, summary.updatedExercises)

        val active = repository.observeExercises().first()
        assertEquals(1, active.size)
        assertEquals("Pin 4, feet slightly forward", active.first().notes)

        val exported = repository.exportExercisesCsv()
        assertTrue(exported.contains("\"Pin 4, feet slightly forward\""))
        assertTrue(exported.contains("Old Machine Fly,Chest,WEIGHT_REPS,Deprecated machine,true"))
    }

    @Test
    fun `imports body and sleep CSV with unit conversion and protects manual sleep over auto`() = runBlocking {
        repository.saveManualSleepAndSync(
            date = "2026-12-23",
            hours = 8.0,
            startMinutes = 23 * 60,
            endMinutes = 7 * 60,
        )

        val csv = """
            Date,Weight (lbs),Waist (in),Sleep Start,Sleep End,Sleep Source,Notes
            2026-12-23,170.0,32.0,23:30,06:30,AUTO,"auto import must not overwrite manual sleep"
            2026-12-24,169.5,31.5,23:15,07:15,MANUAL,"slept well"
            bad-date,170.0,32.0,23:00,07:00,MANUAL,"invalid"
        """.trimIndent()

        val summary = repository.importBodyMetricsCsv(csv)
        assertEquals(1, summary.createdDays)
        assertEquals(1, summary.updatedDays)
        assertEquals(1, summary.skippedLines)

        val metrics = repository.observeBodyMetrics().first().associateBy { it.date }
        val dec23 = metrics.getValue("2026-12-23")
        assertEquals(77.11, dec23.weightKg!!, 0.02)
        assertEquals(81.28, dec23.waistCm!!, 0.02)
        // Manual sleep preserved over AUTO import row.
        assertEquals(8.0, dec23.sleepHours!!, 0.01)
        assertEquals("MANUAL", dec23.sleepSource)

        val dec24 = metrics.getValue("2026-12-24")
        assertEquals(8.0, dec24.sleepHours!!, 0.01)
        assertEquals(23 * 60 + 15, dec24.sleepStartMinutes)
        assertEquals(7 * 60 + 15, dec24.sleepEndMinutes)
    }

    @Test
    fun `imports and validates app config CSV while rejecting unsafe or out-of-range values`() = runBlocking {
        val csv = """
            Key,Value,Description
            barbell_weight_kg,15.0,Women bar
            sleep_target_hours,8.0,Target
            sleep_fall_asleep_offset_min,15,Offset
            hc_write_back_enabled,true,HC
            webhook_url,https://script.google.com/macros/s/custom/exec,Valid HTTPS
            webhook_token,my-custom-token-42,Token
            unknown_key,123,Ignored
        """.trimIndent()

        val summary = repository.importAppConfigCsv(csv)
        assertEquals(6, summary.appliedKeys)
        assertEquals(1, summary.ignoredKeys)

        val state = prefs.load()
        assertEquals(15.0, state.barbellWeightKg, 0.001)
        assertEquals(8.0, state.sleepTargetHours, 0.001)
        assertEquals(15, state.sleepFallAsleepOffsetMinutes)
        assertTrue(state.healthConnectWriteBackEnabled)
        assertEquals("https://script.google.com/macros/s/custom/exec", state.webhookUrl)
        assertEquals("my-custom-token-42", state.webhookToken)

        // Reject plaintext HTTP URL, out-of-range offset (>60), and extreme barbell weight.
        val badCsv = """
            Key,Value
            barbell_weight_kg,999
            sleep_fall_asleep_offset_min,90
            webhook_url,http://insecure.example/hook
        """.trimIndent()
        val badSummary = repository.importAppConfigCsv(badCsv)
        assertEquals(0, badSummary.appliedKeys)
        assertEquals(3, badSummary.ignoredKeys)
        assertEquals("https://script.google.com/macros/s/custom/exec", prefs.load().webhookUrl)
    }

    @Test
    fun `exports full five-CSV ZIP bundle and restores cleanly into an empty database`() = runBlocking {
        // Seed all 5 data domains.
        prefs.setBarbellWeightKg(15.0)
        prefs.setSleepTargetHours(8.5)
        prefs.setSleepFallAsleepOffsetMinutes(20)
        prefs.setHealthConnectWriteBackEnabled(false)

        val squat = repository.createExercise("Smith Squat", "Legs", ExerciseType.WEIGHT_REPS, "Pin 3, controlled eccentric")
        val bench = repository.createExercise("Flat Dumbbell Bench Press", "Chest", ExerciseType.WEIGHT_REPS, "Slight arch")
        repository.logSet("2026-12-22", bench.id, weightKg = 20.0, reps = 8, comment = "solid")
        repository.logSet("2026-12-23", squat.id, weightKg = 40.0, reps = 8, comment = "deep parallel")
        repository.saveTemplate(
            name = "Legs & Bench",
            accentColorHex = "#F5B041",
            exercises = listOf(
                TemplateExerciseEntity(templateId = 0, exerciseId = squat.id, sortOrder = 0, targetSets = 3, targetReps = 8, targetRepsMax = 12),
                TemplateExerciseEntity(templateId = 0, exerciseId = bench.id, sortOrder = 1, targetSets = 3, targetReps = 10),
            ),
        )
        repository.importBodyMetricsCsv(
            "Date,Weight (kg),Waist (cm),Sleep (h),Sleep Start,Sleep End,Sleep Source,Notes\n" +
                "2026-12-23,74.2,80.5,7.4,23:40,07:05,AUTO,\"lean\"\n",
        )

        val zipBytes = ByteArrayOutputStream().use { out ->
            repository.exportAllCsvZip(out)
            out.toByteArray()
        }

        // Wipe Room DB & prefs completely.
        roomDb.close()
        app.getSharedPreferences("cut_steps_sync_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val freshDb = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val freshPrefs = SyncPreferences(app)
        val freshRepo = WorkoutRepository(context = app, db = freshDb, syncPreferences = freshPrefs)

        try {
            val restored = freshRepo.importAllCsvZip(ByteArrayInputStream(zipBytes))
            assertEquals("All CSVs Restored", restored.title)
            assertEquals(5, restored.lines.size)

            assertEquals(15.0, freshPrefs.load().barbellWeightKg, 0.001)
            assertEquals(8.5, freshPrefs.load().sleepTargetHours, 0.001)
            assertEquals(20, freshPrefs.load().sleepFallAsleepOffsetMinutes)
            assertFalse(freshPrefs.load().healthConnectWriteBackEnabled)

            val restoredExercises = freshRepo.observeExercises().first()
            assertEquals(2, restoredExercises.size)
            assertEquals(
                "Pin 3, controlled eccentric",
                restoredExercises.first { it.name == "Smith Squat" }.notes,
            )

            val restoredTemplates = freshRepo.observeTemplates().first()
            assertEquals(1, restoredTemplates.size)
            assertEquals("Legs & Bench", restoredTemplates.first().template.name)
            assertEquals(2, restoredTemplates.first().orderedItems.size)
            assertEquals(12, restoredTemplates.first().orderedItems[0].templateExercise.targetRepsMax)

            val restoredSets = freshRepo.observeAllSetsWithExercise().first()
            assertEquals(2, restoredSets.size)
            assertEquals("deep parallel", restoredSets.first { it.exercise.name == "Smith Squat" }.set.comment)

            val restoredMetrics = freshRepo.observeBodyMetrics().first()
            assertEquals(1, restoredMetrics.size)
            assertEquals(74.2, restoredMetrics.first().weightKg!!, 0.001)
            assertEquals(7.4, restoredMetrics.first().sleepHours!!, 0.01)
        } finally {
            freshDb.close()
            // Re-open roomDb so tearDown() closes cleanly.
            roomDb = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        }
    }

    @Test
    fun `smart CSV import auto-routes and rejects unknown headers`() = runBlocking {
        val summary = repository.importSmartCsv("Template,Exercise\nPush,Overhead Press\n")
        assertEquals("Templates CSV Imported", summary.title)
        assertNotNull(repository.observeTemplates().first().firstOrNull { it.template.name == "Push" })

        val failed = runCatching { repository.importSmartCsv("ColA,ColB\n1,2\n") }.exceptionOrNull()
        assertTrue(failed is IllegalArgumentException)
    }

    @Test
    fun `partial exercises and templates CSVs preserve existing category, archive state, and accent color`() = runBlocking {
        repository.importExercisesCsv(
            "Exercise,Category,Type,Notes,Archived\nBench Press,Chest,WEIGHT_REPS,Arch,true\n",
        )
        // Import a partial notes-only exercises CSV (no Category, Type, or Archived columns)
        repository.importExercisesCsv("Exercise,Notes\nBench Press,Updated cue\n")
        val all = roomDb.exerciseDao().getAllOnce()
        val bench = all.first { it.name == "Bench Press" }
        assertEquals("Chest", bench.category)
        assertTrue(bench.isArchived)
        assertEquals("Updated cue", bench.notes)

        // Minimal 4-column workouts CSV maps Weight & Reps by header name, not position
        val summary = repository.importSmartCsv("Date,Exercise,Weight,Reps\n2026-12-23,Bench Press,60.0,8\n")
        assertEquals("Workouts CSV Imported", summary.title)
        val sets = repository.observeAllSetsWithExercise().first()
        assertEquals(1, sets.size)
        assertEquals(60.0, sets.first().set.weightKg!!, 0.001)
        assertEquals(8, sets.first().set.reps)

        // "Exercise Name" alias header is recognized as header, not imported as a literal row
        val aliasSummary = repository.importExercisesCsv("Exercise Name,Category\nCable Row,Back\n")
        assertEquals(1, aliasSummary.createdExercises)
        assertFalse(roomDb.exerciseDao().getAllOnce().any { it.name.equals("Exercise Name", ignoreCase = true) })

        // Standalone App Config CSV export omits webhook_token by default
        val exportedCfg = repository.exportAppConfigCsv()
        assertFalse(exportedCfg.contains("webhook_token"))
    }

    @Test
    fun `imports and exports FitNotes BodyTracker CSV preserving earliest morning weigh-in time`() = runBlocking {
        val fitNotesBodyCsv = """
            Date,Time,Measurement,Value,Unit,Comment
            2025-10-12,09:45:21,Bodyweight,100.11,kgs,"after water and 4 egg white"
            2025-10-12,07:51:37,Bodyweight,99.12,kgs,"empty stomach, after washroom, no slippers"
            2025-10-14,09:31:58,Waist,98.0,cm,"full inflated"
            2025-10-14,09:28:48,Hips,107.0,cm,""
            2026-02-23,07:52:22,Bodyweight,104.8,kgs,"😭😭😭"
        """.trimIndent()

        assertEquals(DetectedCsvKind.BODY_METRICS, RepsCsvSchemas.detectCsvKind(fitNotesBodyCsv))
        val importRes = repository.importSmartCsv(fitNotesBodyCsv)
        assertEquals("Body & Sleep CSV Imported", importRes.title)

        val metrics = repository.observeBodyMetrics().first().associateBy { it.date }
        val oct12 = metrics.getValue("2025-10-12")
        // Earliest morning reading (07:51 = 471 min) wins over 09:45 post-meal reading
        assertEquals(99.12, oct12.weightKg!!, 0.001)
        assertEquals(7 * 60 + 51, oct12.weightTimeMinutes)
        assertTrue(oct12.notes!!.contains("empty stomach"))

        val oct14 = metrics.getValue("2025-10-14")
        assertEquals(98.0, oct14.waistCm!!, 0.001)
        assertEquals(9 * 60 + 31, oct14.waistTimeMinutes)

        val feb23 = metrics.getValue("2026-02-23")
        assertEquals(104.8, feb23.weightKg!!, 0.001)
        assertEquals("😭😭😭", feb23.notes)

        val exported = repository.exportFitNotesBodyTrackerCsv()
        assertTrue(exported.startsWith("Date,Time,Measurement,Value,Unit,Comment"))
        assertTrue(exported.contains("2025-10-12,07:51:00,Bodyweight,99.12,kgs,"))
        assertTrue(exported.contains("2025-10-14,09:31:00,Waist,98.0,cm,\"full inflated\""))
        assertTrue(exported.contains("2026-02-23,07:52:00,Bodyweight,104.8,kgs,\"😭😭😭\""))
    }

    @Test
    fun `config CSV imports custom plates, custom sleep offset, and theme palette`() = runBlocking {
        val csv = """
            Key,Value
            barbell_weight_kg,18.0
            available_plates_kg,"20,10,5,2.5"
            sleep_fall_asleep_offset_min,12
            theme_palette,pitch
        """.trimIndent()

        val summary = repository.importAppConfigCsv(csv)
        assertEquals(4, summary.appliedKeys)
        val loaded = prefs.load()
        assertEquals(18.0, loaded.barbellWeightKg, 0.001)
        assertEquals(listOf(20.0, 10.0, 5.0, 2.5), loaded.availablePlatesKg)
        assertEquals(12, loaded.sleepFallAsleepOffsetMinutes)
        assertEquals("pitch", loaded.themePaletteId)
    }

    @Test
    fun `clearing body check-in or sleep preserves pulled calories and protein while deleting truly empty rows`() = runBlocking {
        // Seed a day containing pulled Sheet macros + weigh-in + sleep
        repository.saveBodyMetricLocal(
            com.cutstepssync.data.db.BodyMetricEntity(
                date = "2026-12-25",
                weightKg = 98.5,
                weightTimeMinutes = 460,
                sleepHours = 7.5,
                sleepStartMinutes = 1410,
                sleepEndMinutes = 420,
                caloriesKcal = 1850,
                proteinGrams = 152.5,
            ),
            sleepEdited = true,
        )

        // Updating sleep via saveBodyMetricLocal must preserve weigh-in time and pulled macros
        repository.saveBodyMetricLocal(
            com.cutstepssync.data.db.BodyMetricEntity(
                date = "2026-12-25",
                sleepHours = 8.0,
            ),
            sleepEdited = true,
        )
        val afterSleepSave = roomDb.bodyMetricDao().getByDate("2026-12-25")!!
        assertEquals(460, afterSleepSave.weightTimeMinutes)
        assertEquals(1850, afterSleepSave.caloriesKcal)
        assertEquals(152.5, afterSleepSave.proteinGrams!!, 0.01)

        // Clearing weight & waist must NOT wipe caloriesKcal/proteinGrams
        val afterClearWeight = repository.updateBodyCheckInLocal("2026-12-25", weightKg = null, waistCm = null)
        assertEquals(1850, afterClearWeight!!.caloriesKcal)
        assertEquals(152.5, afterClearWeight.proteinGrams!!, 0.01)

        // Clearing sleep as well still retains the row because macros remain
        val afterClearSleep = repository.clearSleepLocal("2026-12-25")
        assertEquals(1850, afterClearSleep!!.caloriesKcal)
        assertEquals(152.5, afterClearSleep.proteinGrams!!, 0.01)

        // A row with ONLY weight deletes cleanly once weight is cleared
        repository.updateBodyCheckInLocal("2026-12-26", weightKg = 97.9, waistCm = null)
        val deletedRow = repository.updateBodyCheckInLocal("2026-12-26", weightKg = null, waistCm = null)
        assertEquals(null, deletedRow)
        assertEquals(null, roomDb.bodyMetricDao().getByDate("2026-12-26"))
    }

    @Test
    fun `v5 ZIP backup preserves superset groups, Sheet macros, and restores explicit false or empty toggles onto dirty prefs`() = runBlocking {
        prefs.setSheetWeightPullEnabled(false)
        prefs.setCircadianSkyEnabled(false)
        prefs.setGyroParallaxEnabled(false)
        prefs.setLiveWorkoutNotificationEnabled(false)
        prefs.setCompanionCosmeticId("none")
        prefs.setLiveWeatherCity("")

        val curl = repository.createExercise("EZ-Bar Curl", "Biceps", ExerciseType.WEIGHT_REPS)
        val pushdown = repository.createExercise("Cable Pushdown", "Triceps", ExerciseType.WEIGHT_REPS)
        repository.saveTemplate(
            name = "Arms SS",
            accentColorHex = "#38BDF8",
            exercises = listOf(
                TemplateExerciseEntity(templateId = 0, exerciseId = curl.id, sortOrder = 0, targetSets = 3, targetReps = 10, targetRepsMax = 12, supersetGroup = 1),
                TemplateExerciseEntity(templateId = 0, exerciseId = pushdown.id, sortOrder = 1, targetSets = 3, targetReps = 10, targetRepsMax = 12, supersetGroup = 1),
            ),
        )
        repository.saveBodyMetricLocal(
            com.cutstepssync.data.db.BodyMetricEntity(
                date = "2026-12-28",
                caloriesKcal = 1790,
                proteinGrams = 148.0,
            ),
            sleepEdited = false,
        )

        val zipBytes = ByteArrayOutputStream().use { out ->
            repository.exportAllCsvZip(out)
            out.toByteArray()
        }

        // Dirty prefs on destination device (all toggles turned ON, city set) before restore
        prefs.setSheetWeightPullEnabled(true)
        prefs.setCircadianSkyEnabled(true)
        prefs.setGyroParallaxEnabled(true)
        prefs.setLiveWorkoutNotificationEnabled(true)
        prefs.setCompanionCosmeticId("iron_crown")
        prefs.setLiveWeatherCity("Bengaluru")

        val freshDb = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val freshRepo = WorkoutRepository(context = app, db = freshDb, syncPreferences = prefs)
        try {
            freshRepo.importAllCsvZip(ByteArrayInputStream(zipBytes))

            val restoredTpl = freshDb.templateDao().getTemplatesWithExercisesOnce().single { it.template.name == "Arms SS" }
            assertEquals(listOf(1, 1), restoredTpl.orderedItems.map { it.templateExercise.supersetGroup })

            val restoredBody = freshDb.bodyMetricDao().getByDate("2026-12-28")!!
            assertEquals(1790, restoredBody.caloriesKcal)
            assertEquals(148.0, restoredBody.proteinGrams!!, 0.01)

            // Every dirty toggle must have been cleanly restored back to false / none / empty!
            val restoredState = prefs.load()
            assertFalse(restoredState.sheetWeightPullEnabled)
            assertFalse(restoredState.circadianSkyEnabled)
            assertFalse(restoredState.gyroParallaxEnabled)
            assertFalse(restoredState.liveWorkoutNotificationEnabled)
            assertEquals("none", restoredState.companionCosmeticId)
            assertEquals("", restoredState.liveWeatherCity)
        } finally {
            freshDb.close()
        }
    }
}
