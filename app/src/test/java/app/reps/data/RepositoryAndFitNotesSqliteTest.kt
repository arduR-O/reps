package app.reps.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.reps.data.db.ExerciseEntity
import app.reps.data.db.RepsDatabase
import app.reps.data.sync.WebhookClient
import app.reps.domain.model.DistanceUnit
import app.reps.domain.model.ExerciseType
import app.reps.domain.model.MuscleGroup
import app.reps.domain.model.PrType
import app.reps.domain.model.SleepSource
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RepositoryAndFitNotesSqliteTest {

    private lateinit var context: Context
    private lateinit var db: RepsDatabase
    private lateinit var repository: RepsRepository
    private val tempFiles = mutableListOf<File>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val dbFile = File(context.cacheDir, "test_reps_${System.nanoTime()}.db").also { tempFiles += it }
        db = Room.databaseBuilder(context, RepsDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        repository = RepsRepository(context, db)
    }

    @After
    fun tearDown() {
        db.close()
        tempFiles.forEach { f ->
            f.delete()
            File(f.parentFile, "${f.name}-wal").delete()
            File(f.parentFile, "${f.name}-shm").delete()
        }
    }

    @Test
    fun `fitnotes sqlite import loads strength sets with comments plus recalculated records`() = runBlocking {
        val fitNotesFile = buildSyntheticFitNotesBackup()

        val summary = repository.importFitNotesSqliteFile(fitNotesFile)

        assertEquals(6, summary.setsImported)
        assertEquals(0, summary.setsSkippedDuplicate)
        val allSets = db.repsDao().getAllJoinedSets().map { it.toLoggedSetRecord() }
        val day1Squats = allSets.filter { it.exerciseName == "Barbell Squat" && it.date == LocalDate.of(2026, 12, 1) }
        assertEquals(3, day1Squats.size)
        assertEquals("depth felt solid", day1Squats[0].comment)
        val day2Squat = allSets.first { it.exerciseName == "Barbell Squat" && it.date == LocalDate.of(2026, 12, 8) }
        assertEquals(listOf(PrType.EST_1RM, PrType.MAX_WEIGHT), PrType.unpack(day2Squat.prMask))
    }

    @Test
    fun `fitnotes sqlite import converts cardio distance plus duration sets`() = runBlocking {
        val fitNotesFile = buildSyntheticFitNotesBackup()

        repository.importFitNotesSqliteFile(fitNotesFile)

        val allSets = db.repsDao().getAllJoinedSets().map { it.toLoggedSetRecord() }
        val runSet = allSets.first { it.exerciseName == "Running (Treadmill)" }
        assertEquals(1.87, runSet.distanceValue ?: 0.0, 1e-3)
        assertEquals(DistanceUnit.KM, runSet.distanceUnit)
        assertEquals(780, runSet.durationSeconds)
    }

    @Test
    fun `fitnotes sqlite import converts multi section routines into day templates`() = runBlocking {
        val fitNotesFile = buildSyntheticFitNotesBackup()

        repository.importFitNotesSqliteFile(fitNotesFile)

        val templateItems = db.repsDao().getAllJoinedTemplateItems()
        assertEquals(1, templateItems.size)
        assertEquals("PPL — Legs A", templateItems.first().templateName)
        assertEquals(3, templateItems.first().targetSets)
        assertEquals(8, templateItems.first().repRangeMin)
        assertEquals(12, templateItems.first().repRangeMax)
    }

    @Test
    fun `fitnotes sqlite import applies default kilogram barbell setting`() = runBlocking {
        val fitNotesFile = buildSyntheticFitNotesBackup()

        val summary = repository.importFitNotesSqliteFile(fitNotesFile)

        assertEquals(18.0, summary.defaultBarbellKgApplied ?: 0.0, 1e-3)
        assertEquals(18.0, repository.loadConfig().barbellWeightKg, 1e-3)
    }

    @Test
    fun `reimporting same fitnotes sqlite backup skips duplicates without collapsing sets`() = runBlocking {
        val fitNotesFile = buildSyntheticFitNotesBackup()
        repository.importFitNotesSqliteFile(fitNotesFile)

        val secondImport = repository.importFitNotesSqliteFile(fitNotesFile)

        assertEquals(0, secondImport.setsImported)
        assertEquals(6, secondImport.setsSkippedDuplicate)
        assertEquals(6, db.repsDao().getAllJoinedSets().size)
    }

    @Test
    fun `fitnotes sqlite import picks earliest morning weigh in on multi entry date`() = runBlocking {
        val fitNotesFile = buildSyntheticFitNotesBackup()

        repository.importFitNotesSqliteFile(fitNotesFile)

        val oct12Body = db.repsDao().getBodyEntry("2025-10-12")
        assertNotNull(oct12Body)
        assertEquals(99.12, oct12Body?.weightKg ?: 0.0, 1e-3)
        assertEquals("07:51", oct12Body?.weightTimeHm)
        assertEquals("empty stomach", oct12Body?.notes)
    }

    @Test
    fun `manual sleep lock blocks later automatic sleep inference overwrite`() = runBlocking {
        val date = LocalDate.of(2026, 12, 25)
        repository.saveManualSleep(date, durationHours = 8.0, sleepStartHm = "23:00", sleepEndHm = "07:00", notes = "manual")

        val overwritten = db.repsDao().upsertAutoSleepProtected(
            date = date.toString(),
            durationHours = 6.1,
            sleepStartHm = "00:45",
            sleepEndHm = "06:51",
        )

        assertFalse(overwritten)
        val storedSleep = db.repsDao().getSleepEntry(date.toString())
        assertEquals(SleepSource.MANUAL.name, storedSleep?.source)
        assertEquals(8.0, storedSleep?.durationHours ?: 0.0, 1e-3)
    }

    @Test
    fun `pulled sheet weight blocks historical fitnotes weight overwrite`() = runBlocking {
        val date = LocalDate.of(2026, 12, 25)
        db.repsDao().upsertPulledSheetWeight(
            date = date.toString(),
            weightKg = 102.0,
            weightTimeHm = "07:50",
            waistCm = null,
            sheetNotes = null,
        )

        db.repsDao().importHistoricalBodyDayEarliestWins(
            date = date.toString(),
            weightKg = 98.5,
            weightTimeHm = "06:15",
            weightRawHms = "06:15:00",
            waistCm = 96.0,
            notes = "fitnotes old",
        )

        val storedBody = db.repsDao().getBodyEntry(date.toString())
        assertEquals("SHEET", storedBody?.weightSource)
        assertEquals(102.0, storedBody?.weightKg ?: 0.0, 1e-3)
        assertEquals(96.0, storedBody?.waistCm ?: 0.0, 1e-3)
    }

    @Test
    fun `logging local waist on sheet weight date preserves sheet weight`() = runBlocking {
        val date = LocalDate.of(2026, 12, 25)
        db.repsDao().upsertPulledSheetWeight(
            date = date.toString(),
            weightKg = 101.8,
            weightTimeHm = "07:45",
            waistCm = null,
            sheetNotes = "from sheet",
        )

        repository.saveLocalBodyEntry(
            date = date,
            weightKg = null,
            weightTimeHm = "09:15",
            waistCm = 95.5,
            notes = "relaxed waist",
            overrideSheetWeight = false,
        )

        val stored = db.repsDao().getBodyEntry(date.toString())
        assertEquals("SHEET", stored?.weightSource)
        assertEquals(101.8, stored?.weightKg ?: 0.0, 1e-3)
        assertEquals("07:45", stored?.weightTimeHm)
        assertEquals(95.5, stored?.waistCm ?: 0.0, 1e-3)
        assertTrue(stored?.dirtyForSync == true)
    }

    @Test
    fun `reordering day templates preserves all child exercise items`() = runBlocking {
        repository.ensureSeeded()
        val allEx = db.repsDao().getAllExercises()
        val bench = allEx.first { it.name == "Barbell Bench Press" }
        val squat = allEx.first { it.name == "Barbell Squat" }

        val upperId = repository.saveTemplate(
            templateId = null,
            name = "Upper A",
            notes = "",
            items = listOf(TemplateDraftItem(bench.id, 3, 6, 8)),
        )
        val lowerId = repository.saveTemplate(
            templateId = null,
            name = "Lower A",
            notes = "",
            items = listOf(TemplateDraftItem(squat.id, 4, 5, 8)),
        )

        repository.reorderTemplates(listOf(lowerId, upperId))

        val orderedHeaders = db.repsDao().getAllTemplates()
        assertEquals(listOf(lowerId, upperId), orderedHeaders.map { it.id })
        assertEquals(1, db.repsDao().getTemplateItems(upperId).size)
        assertEquals(1, db.repsDao().getTemplateItems(lowerId).size)
        assertEquals(bench.id, db.repsDao().getTemplateItems(upperId).first().exerciseId)
        assertEquals(squat.id, db.repsDao().getTemplateItems(lowerId).first().exerciseId)
    }

    @Test
    fun `loading template in append mode preserves existing day exercises`() = runBlocking {
        repository.ensureSeeded()
        val date = LocalDate.of(2026, 12, 25)
        val allEx = db.repsDao().getAllExercises()
        val bench = allEx.first { it.name == "Barbell Bench Press" }
        val lat = allEx.first { it.name == "Lat Pulldown" }

        repository.addExerciseToDay(date, bench.id)
        val pullTemplate = repository.saveTemplate(
            templateId = null,
            name = "Pull Add-on",
            notes = "",
            items = listOf(TemplateDraftItem(lat.id, 3, 8, 12)),
        )

        repository.loadTemplateOntoDay(date, pullTemplate, TemplateLoadMode.APPEND)

        val dayExIds = db.repsDao().getDaySlots(date.toString()).map { it.exerciseId }
        assertEquals(listOf(bench.id, lat.id), dayExIds)
    }

    @Test
    fun `loading template in replace mode swaps unlogged plan while keeping logged sets`() = runBlocking {
        repository.ensureSeeded()
        val date = LocalDate.of(2026, 12, 25)
        val allEx = db.repsDao().getAllExercises()
        val bench = allEx.first { it.name == "Barbell Bench Press" }
        val squat = allEx.first { it.name == "Barbell Squat" }
        val lat = allEx.first { it.name == "Lat Pulldown" }

        repository.addExerciseToDay(date, squat.id)
        repository.logSet(date, bench.id, 80.0, 8, null, null, null, "")
        val pullTemplate = repository.saveTemplate(
            templateId = null,
            name = "Pull Day",
            notes = "",
            items = listOf(TemplateDraftItem(lat.id, 3, 8, 12)),
        )

        repository.loadTemplateOntoDay(date, pullTemplate, TemplateLoadMode.REPLACE)

        val dayExIds = db.repsDao().getDaySlots(date.toString()).map { it.exerciseId }
        assertEquals(listOf(lat.id, bench.id), dayExIds)
    }

    @Test
    fun `empty workout database skips workouts csv push to protect remote sheet`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val guardedRepo = RepsRepository(
                appContext = context,
                database = db,
                webhookClient = WebhookClient(),
            )
            guardedRepo.saveWebhookConfig(server.url("/exec").toString(), "tok")

            val result = guardedRepo.syncWorkoutsStream()

            assertTrue(result.isSuccessful)
            assertEquals(0, server.requestCount)
            assertTrue(result.responseBody.contains("skipped_empty_local_workouts"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `importing cardio csv onto unlogged exercise updates its modality`() = runBlocking {
        val customId = db.repsDao().insertExercise(
            ExerciseEntity(
                name = "Sled Carry",
                categoryName = "Cardio",
                muscleGroup = MuscleGroup.CARDIO.name,
                exerciseType = ExerciseType.WEIGHT_REPS.name,
            ),
        )
        val csv = """
Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time,Comment
2026-09-15,Sled Carry,Cardio,,,,0.0,m,0:00:38,"27.5"
""".trimIndent()

        repository.importCsv(csv)

        val updated = db.repsDao().getExerciseById(customId)
        assertEquals(ExerciseType.DISTANCE_TIME.name, updated?.exerciseType)
    }

    @Test
    fun `swapping exercise mid workout with keep sets option retains completed sets`() = runBlocking {
        repository.ensureSeeded()
        val date = LocalDate.of(2026, 12, 25)
        val allEx = db.repsDao().getAllExercises()
        val overheadExt = allEx.first { it.name == "Overhead Tricep Extension" }
        val skullcrusher = allEx.first { it.name == "Dumbbell Skullcrusher" }

        repository.addExerciseToDay(date, overheadExt.id, targetSets = 3, repRangeMin = 10, repRangeMax = 12)
        val setId = repository.logSet(date, overheadExt.id, 22.5, 11, null, null, null, "")

        val snapshot = repository.swapExerciseInDay(
            date = date,
            oldExerciseId = overheadExt.id,
            newExerciseId = skullcrusher.id,
            moveLoggedSets = false,
        )

        assertNotNull(snapshot)
        val slots = db.repsDao().getDaySlots(date.toString())
        assertEquals(listOf(overheadExt.id, skullcrusher.id), slots.map { it.exerciseId })
        assertEquals(1, slots[0].targetSets)
        assertEquals(2, slots[1].targetSets)
        assertEquals(overheadExt.id, db.repsDao().getSetById(setId)?.exerciseId)
    }

    @Test
    fun `undoing mid workout exercise swap restores prior slots`() = runBlocking {
        repository.ensureSeeded()
        val date = LocalDate.of(2026, 12, 25)
        val allEx = db.repsDao().getAllExercises()
        val overheadExt = allEx.first { it.name == "Overhead Tricep Extension" }
        val skullcrusher = allEx.first { it.name == "Dumbbell Skullcrusher" }

        repository.addExerciseToDay(date, overheadExt.id, targetSets = 3, repRangeMin = 10, repRangeMax = 12)
        val setId = repository.logSet(date, overheadExt.id, 22.5, 11, null, null, null, "")
        val snapshot = repository.swapExerciseInDay(date, overheadExt.id, skullcrusher.id, moveLoggedSets = true)!!
        assertEquals(skullcrusher.id, db.repsDao().getSetById(setId)?.exerciseId)

        repository.restoreSwappedExercise(snapshot)

        assertEquals(listOf(overheadExt.id), db.repsDao().getDaySlots(date.toString()).map { it.exerciseId })
        assertEquals(overheadExt.id, db.repsDao().getSetById(setId)?.exerciseId)
    }

    @Test
    fun `editing set returns prior snapshot that restores original values on undo`() = runBlocking {
        repository.ensureSeeded()
        val date = LocalDate.of(2026, 12, 25)
        val bench = db.repsDao().getAllExercises().first { it.name == "Barbell Bench Press" }
        val setId = repository.logSet(date, bench.id, 80.0, 8, null, null, null, "clean")

        val previous = repository.updateSet(setId, 85.0, 6, null, null, null, "grinder")
        assertNotNull(previous)
        assertEquals(85.0, db.repsDao().getSetById(setId)?.weightKg ?: 0.0, 1e-3)

        repository.restoreUpdatedSet(previous!!)

        val restored = db.repsDao().getSetById(setId)
        assertEquals(80.0, restored?.weightKg ?: 0.0, 1e-3)
        assertEquals(8, restored?.reps)
        assertEquals("clean", restored?.comment)
    }

    @Test
    fun `full zip backup restores all six datasets into fresh database`() = runBlocking {
        repository.ensureSeeded()
        val date = LocalDate.of(2026, 12, 25)
        val bench = db.repsDao().getAllExercises().first { it.name == "Barbell Bench Press" }
        repository.saveTemplate(null, "Push A", "", listOf(TemplateDraftItem(bench.id, 3, 6, 8)))
        repository.logSet(date, bench.id, 82.5, 7, null, null, null, "paused")

        val zipBuffer = ByteArrayOutputStream()
        repository.exportFullZipBackup(zipBuffer)

        val restoredDbFile = File(context.cacheDir, "restored_${System.nanoTime()}.db").also { tempFiles += it }
        val restoredDb = Room.databaseBuilder(context, RepsDatabase::class.java, restoredDbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        try {
            val restoredRepo = RepsRepository(context, restoredDb)
            val summary = restoredRepo.restoreFullZipBackup(ByteArrayInputStream(zipBuffer.toByteArray()))
            assertEquals(6, summary.filesProcessed)
            assertEquals(1, restoredDb.repsDao().getAllJoinedSets().size)
            assertEquals(1, restoredDb.repsDao().getAllTemplates().size)
        } finally {
            restoredDb.close()
        }
    }

    @Test
    fun `restoring body sleep csv preserves existing sheet weight`() = runBlocking {
        db.repsDao().upsertPulledSheetWeight("2026-12-25", 102.0, "07:50", null, null)
        val csv = """
Date,WeightKg,WeightTime,WaistCm,BodyNotes,WeightSource,SleepHours,SleepStart,SleepEnd,SleepSource,SleepNotes
2026-12-25,99.5,08:30,96.0,old local backup,LOCAL,7.5,23:40,07:10,AUTO,good sleep
""".trimIndent()

        repository.importCsv(csv)

        val body = db.repsDao().getBodyEntry("2026-12-25")
        assertEquals("SHEET", body?.weightSource)
        assertEquals(102.0, body?.weightKg ?: 0.0, 1e-3)
        assertEquals(96.0, body?.waistCm ?: 0.0, 1e-3)
    }

    @Test
    fun `restoring body sleep csv preserves auto sleep notes`() = runBlocking {
        val csv = """
Date,WeightKg,WeightTime,WaistCm,BodyNotes,WeightSource,SleepHours,SleepStart,SleepEnd,SleepSource,SleepNotes
2026-12-25,,,,,,7.5,23:40,07:10,AUTO,cool bedroom
""".trimIndent()

        repository.importCsv(csv)

        val sleep = db.repsDao().getSleepEntry("2026-12-25")
        assertEquals("AUTO", sleep?.source)
        assertEquals("cool bedroom", sleep?.notes)
        assertFalse(sleep?.dirtyForSync ?: true)
    }

    @Test
    fun `raw sqlite database export produces readable sqlite snapshot`() = runBlocking {
        repository.ensureSeeded()
        val bench = db.repsDao().getAllExercises().first { it.name == "Barbell Bench Press" }
        repository.logSet(LocalDate.of(2026, 12, 25), bench.id, 90.0, 5, null, null, null, "")

        val snapshotFile = File(context.cacheDir, "exported_${System.nanoTime()}.db").also { tempFiles += it }
        snapshotFile.outputStream().use { out ->
            repository.exportRawSqliteDatabase(out)
        }

        SQLiteDatabase.openDatabase(snapshotFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { exported ->
            exported.rawQuery("SELECT COUNT(*) FROM workout_sets", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        }
    }

    @Test
    fun `logging local waist on imported fitnotes date preserves imported weight`() = runBlocking {
        val date = LocalDate.of(2025, 10, 12)
        db.repsDao().importHistoricalBodyDayEarliestWins(
            date = date.toString(),
            weightKg = 99.12,
            weightTimeHm = "07:51",
            weightRawHms = "07:51:37",
            waistCm = null,
            notes = "empty stomach",
        )

        repository.saveLocalBodyEntry(
            date = date,
            weightKg = null,
            weightTimeHm = "09:30",
            waistCm = 95.5,
            notes = "added waist",
            overrideSheetWeight = false,
        )

        val stored = db.repsDao().getBodyEntry(date.toString())
        assertEquals("IMPORT", stored?.weightSource)
        assertEquals(99.12, stored?.weightKg ?: 0.0, 1e-3)
        assertEquals("07:51", stored?.weightTimeHm)
        assertEquals("07:51:37", stored?.weightRawHms)
        assertEquals(95.5, stored?.waistCm ?: 0.0, 1e-3)
        assertTrue(stored?.dirtyForSync == true)
    }

    @Test
    fun `historical fitnotes import preserves explicit local weight`() = runBlocking {
        val date = LocalDate.of(2026, 12, 20)
        repository.saveLocalBodyEntry(
            date = date,
            weightKg = 101.0,
            weightTimeHm = "09:00",
            waistCm = 95.0,
            notes = "manual weigh-in",
        )

        db.repsDao().importHistoricalBodyDayEarliestWins(
            date = date.toString(),
            weightKg = 98.5,
            weightTimeHm = "07:30",
            weightRawHms = "07:30:00",
            waistCm = 98.0,
            notes = "older fitnotes",
        )

        val stored = db.repsDao().getBodyEntry(date.toString())
        assertEquals("LOCAL", stored?.weightSource)
        assertEquals(101.0, stored?.weightKg ?: 0.0, 1e-3)
        assertEquals(95.0, stored?.waistCm ?: 0.0, 1e-3)
    }

    @Test
    fun `full zip restore preserves explicit exercise types on weighted bodyweight sets`() = runBlocking {
        val date = LocalDate.of(2026, 12, 25)
        val pullUpsId = repository.saveExercise(
            id = null,
            name = "Weighted Pull-Ups",
            categoryName = "Back",
            muscleGroup = MuscleGroup.BACK,
            exerciseType = ExerciseType.BODYWEIGHT_REPS,
            formCues = "Dead hang",
        )
        val legPressId = repository.saveExercise(
            id = null,
            name = "Unloaded Sled Press",
            categoryName = "Legs",
            muscleGroup = MuscleGroup.LEGS,
            exerciseType = ExerciseType.WEIGHT_REPS,
            formCues = "",
        )
        repository.logSet(date, pullUpsId, 15.0, 8, null, null, null, "")
        repository.logSet(date, legPressId, 0.0, 12, null, null, null, "rehab")

        val zipBuffer = ByteArrayOutputStream()
        repository.exportFullZipBackup(zipBuffer)

        val restoredDbFile = File(context.cacheDir, "restored_types_${System.nanoTime()}.db").also { tempFiles += it }
        val restoredDb = Room.databaseBuilder(context, RepsDatabase::class.java, restoredDbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        try {
            val restoredRepo = RepsRepository(context, restoredDb)
            restoredRepo.restoreFullZipBackup(ByteArrayInputStream(zipBuffer.toByteArray()))
            assertEquals(
                ExerciseType.BODYWEIGHT_REPS.name,
                restoredDb.repsDao().findExerciseByName("Weighted Pull-Ups")?.exerciseType,
            )
            assertEquals(
                ExerciseType.WEIGHT_REPS.name,
                restoredDb.repsDao().findExerciseByName("Unloaded Sled Press")?.exerciseType,
            )
        } finally {
            restoredDb.close()
        }
    }

    @Test
    fun `workouts sync refuses shrink when remote sheet exceeds double local sets`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val guardedRepo = RepsRepository(
                appContext = context,
                database = db,
                webhookClient = WebhookClient(),
            )
            guardedRepo.ensureSeeded()
            guardedRepo.saveWebhookConfig(server.url("/exec").toString(), "tok")
            guardedRepo.saveSetting(SettingsKeys.REMOTE_WORKOUTS_ROW_COUNT, "100")
            val bench = db.repsDao().getAllExercises().first { it.name == "Barbell Bench Press" }
            guardedRepo.logSet(LocalDate.of(2026, 12, 25), bench.id, 80.0, 8, null, null, null, "")

            val result = guardedRepo.syncWorkoutsStream()

            assertFalse(result.isSuccessful)
            assertEquals(0, server.requestCount)
            assertTrue(result.errorSummary.contains("100"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `clearing sleep dirty with older timestamp preserves newer mid sync edit`() = runBlocking {
        val dateStr = "2026-12-25"
        db.repsDao().forceUpsertSleep(
            app.reps.data.db.SleepEntryEntity(
                date = dateStr,
                durationHours = 7.0,
                sleepStartHm = "23:30",
                sleepEndHm = "06:30",
                source = SleepSource.MANUAL.name,
                dirtyForSync = true,
                updatedAtEpochMs = 1_000L,
            ),
        )
        db.repsDao().forceUpsertSleep(
            app.reps.data.db.SleepEntryEntity(
                date = dateStr,
                durationHours = 7.5,
                sleepStartHm = "23:30",
                sleepEndHm = "07:00",
                source = SleepSource.MANUAL.name,
                dirtyForSync = true,
                updatedAtEpochMs = 2_000L,
            ),
        )

        db.repsDao().clearSleepDirty(dateStr, maxUpdatedAtEpochMs = 1_000L)

        assertTrue(db.repsDao().getSleepEntry(dateStr)?.dirtyForSync == true)
    }

    @Test
    fun `syncing all streams pushes edited local waist before pulling stale sheet waist`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val syncedRepo = RepsRepository(
                appContext = context,
                database = db,
                webhookClient = WebhookClient(),
            )
            val date = LocalDate.of(2026, 12, 25)
            syncedRepo.saveWebhookConfig(server.url("/exec").toString(), "tok")
            db.repsDao().upsertPulledSheetWeight(
                date = date.toString(),
                weightKg = 102.0,
                weightTimeHm = "07:50",
                waistCm = 96.0,
                sheetNotes = null,
            )
            syncedRepo.saveLocalBodyEntry(
                date = date,
                weightKg = null,
                weightTimeHm = null,
                waistCm = 95.0,
                notes = "edited waist",
            )

            server.enqueue(MockResponse().setResponseCode(200).setBody("{\"ok\":true,\"updated\":\"2026-12-25\"}"))
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody("{\"ok\":true,\"workoutsRowCount\":0,\"entries\":[{\"date\":\"2026-12-25\",\"weight\":102.0,\"waist\":96.0}]}"),
            )

            syncedRepo.syncAllStreams()

            val firstPushBody = server.takeRequest().body.readUtf8()
            assertTrue(firstPushBody.contains("\"type\":\"body\""))
            assertTrue(firstPushBody.contains("\"waist\":95"))
            val stored = db.repsDao().getBodyEntry(date.toString())
            assertEquals(95.0, stored?.waistCm ?: 0.0, 1e-3)
            assertFalse(stored?.dirtyForSync ?: true)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `pulling sheet weights preserves cleared local waist while dirty`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val syncedRepo = RepsRepository(
                appContext = context,
                database = db,
                webhookClient = WebhookClient(),
            )
            val date = LocalDate.of(2026, 12, 25)
            syncedRepo.saveWebhookConfig(server.url("/exec").toString(), "tok")
            db.repsDao().upsertPulledSheetWeight(
                date = date.toString(),
                weightKg = 102.0,
                weightTimeHm = "07:50",
                waistCm = 96.0,
                sheetNotes = null,
            )
            syncedRepo.saveLocalBodyEntry(
                date = date,
                weightKg = null,
                weightTimeHm = null,
                waistCm = null,
                notes = "cleared waist",
            )
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody("{\"ok\":true,\"workoutsRowCount\":0,\"entries\":[{\"date\":\"2026-12-25\",\"weight\":102.0,\"waist\":96.0}]}"),
            )

            syncedRepo.syncSheetWeightsPull()

            val stored = db.repsDao().getBodyEntry(date.toString())
            assertNull(stored?.waistCm)
            assertTrue(stored?.dirtyForSync == true)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `workouts sync refuses push under twenty sets before pull weights verifies remote count`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val guardedRepo = RepsRepository(
                appContext = context,
                database = db,
                webhookClient = WebhookClient(),
            )
            guardedRepo.ensureSeeded()
            guardedRepo.saveWebhookConfig(server.url("/exec").toString(), "tok")
            val bench = db.repsDao().getAllExercises().first { it.name == "Barbell Bench Press" }
            guardedRepo.logSet(LocalDate.of(2026, 12, 25), bench.id, 80.0, 8, null, null, null, "")

            val result = guardedRepo.syncWorkoutsStream()

            assertFalse(result.isSuccessful)
            assertEquals(0, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    private fun buildSyntheticFitNotesBackup(): File {
        val file = File(context.cacheDir, "synthetic_${System.nanoTime()}.fitnotes").also { tempFiles += it }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { sdb ->
            sdb.execSQL("CREATE TABLE Category(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, colour INTEGER NOT NULL DEFAULT 0, sort_order INTEGER NOT NULL DEFAULT 0)")
            sdb.execSQL("CREATE TABLE exercise(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, category_id INTEGER NOT NULL, exercise_type_id INTEGER NOT NULL DEFAULT 0, notes TEXT)")
            sdb.execSQL("CREATE TABLE training_log(_id INTEGER PRIMARY KEY AUTOINCREMENT, exercise_id INTEGER NOT NULL, date DATE NOT NULL, metric_weight REAL NOT NULL, reps INTEGER NOT NULL, unit INTEGER NOT NULL DEFAULT 0, distance REAL NOT NULL DEFAULT 0, duration_seconds INTEGER NOT NULL DEFAULT 0)")
            sdb.execSQL("CREATE TABLE Comment(_id INTEGER PRIMARY KEY AUTOINCREMENT, date DATE NOT NULL, owner_type_id INTEGER NOT NULL, owner_id INTEGER NOT NULL, comment TEXT NOT NULL)")
            sdb.execSQL("CREATE TABLE MeasurementUnit(_id INTEGER PRIMARY KEY AUTOINCREMENT, type INTEGER NOT NULL DEFAULT 0, long_name TEXT NOT NULL, short_name TEXT NOT NULL)")
            sdb.execSQL("CREATE TABLE Measurement(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, unit_id INTEGER NOT NULL DEFAULT 0)")
            sdb.execSQL("CREATE TABLE MeasurementRecord(_id INTEGER PRIMARY KEY AUTOINCREMENT, measurement_id INTEGER NOT NULL, date TEXT NOT NULL, time TEXT NOT NULL, value REAL NOT NULL, comment TEXT)")
            sdb.execSQL("CREATE TABLE Routine(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, notes TEXT)")
            sdb.execSQL("CREATE TABLE RoutineSection(_id INTEGER PRIMARY KEY AUTOINCREMENT, routine_id INTEGER NOT NULL, name TEXT NOT NULL, sort_order INTEGER NOT NULL DEFAULT 0)")
            sdb.execSQL("CREATE TABLE RoutineSectionExercise(_id INTEGER PRIMARY KEY AUTOINCREMENT, routine_section_id INTEGER NOT NULL, exercise_id INTEGER NOT NULL, sort_order INTEGER NOT NULL DEFAULT 0)")
            sdb.execSQL("CREATE TABLE RoutineSectionExerciseSet(_id INTEGER PRIMARY KEY AUTOINCREMENT, routine_section_exercise_id INTEGER NOT NULL, metric_weight REAL NOT NULL, reps INTEGER NOT NULL, sort_order INTEGER NOT NULL DEFAULT 0)")
            sdb.execSQL("CREATE TABLE Barbell(_id INTEGER PRIMARY KEY AUTOINCREMENT, weight REAL NOT NULL, unit INTEGER NOT NULL DEFAULT 0, exercise_id INTEGER NOT NULL DEFAULT 0)")

            sdb.execSQL("INSERT INTO Category(_id, name) VALUES (1, 'Legs'), (2, 'Cardio')")
            sdb.execSQL("INSERT INTO exercise(_id, name, category_id, exercise_type_id, notes) VALUES (10, 'Barbell Squat', 1, 0, 'High bar, full depth'), (11, 'Running (Treadmill)', 2, 1, '')")

            sdb.execSQL("INSERT INTO training_log(_id, exercise_id, date, metric_weight, reps, unit, distance, duration_seconds) VALUES (101, 10, '2026-12-01', 100.0, 5, 0, 0, 0)")
            sdb.execSQL("INSERT INTO training_log(_id, exercise_id, date, metric_weight, reps, unit, distance, duration_seconds) VALUES (102, 10, '2026-12-01', 100.0, 5, 0, 0, 0)")
            sdb.execSQL("INSERT INTO training_log(_id, exercise_id, date, metric_weight, reps, unit, distance, duration_seconds) VALUES (103, 10, '2026-12-01', 100.0, 5, 0, 0, 0)")
            sdb.execSQL("INSERT INTO training_log(_id, exercise_id, date, metric_weight, reps, unit, distance, duration_seconds) VALUES (104, 10, '2026-12-08', 105.0, 5, 0, 0, 0)")
            sdb.execSQL("INSERT INTO training_log(_id, exercise_id, date, metric_weight, reps, unit, distance, duration_seconds) VALUES (105, 11, '2026-12-09', 0.0, 0, 3, 1.87, 780)")
            sdb.execSQL("INSERT INTO training_log(_id, exercise_id, date, metric_weight, reps, unit, distance, duration_seconds) VALUES (106, 11, '2026-12-10', 0.0, 0, 2, 0.0, 38)")

            sdb.execSQL("INSERT INTO Comment(_id, date, owner_type_id, owner_id, comment) VALUES (1, '2026-12-01', 1, 101, 'depth felt solid')")

            sdb.execSQL("INSERT INTO MeasurementUnit(_id, type, long_name, short_name) VALUES (2, 1, 'Kilograms', 'kg'), (4, 2, 'Centimetres', 'cm')")
            sdb.execSQL("INSERT INTO Measurement(_id, name, unit_id) VALUES (1, 'Bodyweight', 2), (2, 'Waist', 4)")
            sdb.execSQL("INSERT INTO MeasurementRecord(_id, measurement_id, date, time, value, comment) VALUES (1, 1, '2025-10-12', '09:45:21', 100.11, 'post breakfast')")
            sdb.execSQL("INSERT INTO MeasurementRecord(_id, measurement_id, date, time, value, comment) VALUES (2, 1, '2025-10-12', '07:51:37', 99.12, 'empty stomach')")

            sdb.execSQL("INSERT INTO Routine(_id, name, notes) VALUES (1, 'PPL', 'Main cut split')")
            sdb.execSQL("INSERT INTO RoutineSection(_id, routine_id, name, sort_order) VALUES (1, 1, 'Legs A', 0)")
            sdb.execSQL("INSERT INTO RoutineSectionExercise(_id, routine_section_id, exercise_id, sort_order) VALUES (1, 1, 10, 0)")
            sdb.execSQL("INSERT INTO RoutineSectionExerciseSet(routine_section_exercise_id, metric_weight, reps, sort_order) VALUES (1, 100, 12, 0), (1, 100, 10, 1), (1, 100, 8, 2)")

            sdb.execSQL("INSERT INTO Barbell(weight, unit, exercise_id) VALUES (18.0, 0, 0)")
        }
        return file
    }
}
