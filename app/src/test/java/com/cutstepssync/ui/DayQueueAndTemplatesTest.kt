package com.cutstepssync.ui

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cutstepssync.SyncPreferences
import com.cutstepssync.data.WorkoutRepository
import com.cutstepssync.data.db.AppDatabase
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.TemplateExerciseEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class DayQueueAndTemplatesTest {

    private lateinit var app: Application
    private lateinit var roomDb: AppDatabase
    private lateinit var repository: WorkoutRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        roomDb = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = WorkoutRepository(context = app, db = roomDb, syncPreferences = SyncPreferences(app))
    }

    @After
    fun tearDown() {
        roomDb.close()
    }

    @Test
    fun `template exercise rep range formatting handles ranges, single targets, and reversed or equal bounds`() {
        val range = TemplateExerciseEntity(templateId = 1, exerciseId = 1, sortOrder = 0, targetSets = 3, targetReps = 8, targetRepsMax = 12)
        assertEquals("8–12", range.formatRepRange())
        assertEquals("3 × 8–12", range.formatTargetScheme())

        val single = TemplateExerciseEntity(templateId = 1, exerciseId = 1, sortOrder = 0, targetSets = 4, targetReps = 6, targetRepsMax = null)
        assertEquals("6", single.formatRepRange())
        assertEquals("4 × 6", single.formatTargetScheme())

        val equal = TemplateExerciseEntity(templateId = 1, exerciseId = 1, sortOrder = 0, targetSets = 3, targetReps = 10, targetRepsMax = 10)
        assertNull(equal.normalizedMaxReps)
        assertEquals("3 × 10", equal.formatTargetScheme())

        val inverted = TemplateExerciseEntity(templateId = 1, exerciseId = 1, sortOrder = 0, targetSets = 3, targetReps = 10, targetRepsMax = 6)
        assertNull(inverted.normalizedMaxReps)
        assertEquals("3 × 10", inverted.formatTargetScheme())

        // Timed/cardio exercises never show phantom rep ranges
        assertEquals("3 sets", range.formatTargetScheme(ExerciseType.DISTANCE_TIME))
        assertEquals("3 sets", range.formatTargetScheme(ExerciseType.TIME))
    }

    @Test
    fun `FitNotes CSV parses older Weight (kgs) header without dropping weights`() {
        val csv = """
            Date,Exercise,Category,Weight (kgs),Reps,Comment
            2026-12-23,Incline Bench,Chest,25.0,8,"solid"
        """.trimIndent()
        val parsed = com.cutstepssync.data.csv.FitNotesCsv.parse(csv)
        assertEquals(1, parsed.rows.size)
        assertEquals(25.0, parsed.rows[0].weightKg!!, 0.001)
        assertEquals(8, parsed.rows[0].reps)
    }

    @Test
    fun `updateExercise renames and updates type while rejecting duplicates, and clearSleepLocal preserves body metrics`() = runBlocking {
        val ex = repository.createExercise("Pull Ups", "Back", ExerciseType.WEIGHT_REPS)
        repository.createExercise("Chin Ups", "Back", ExerciseType.BODYWEIGHT_REPS)

        val updated = repository.updateExercise(ex.id, "Weighted Pull Ups", "Back", ExerciseType.BODYWEIGHT_REPS)
        assertEquals("Weighted Pull Ups", updated.name)
        assertEquals(ExerciseType.BODYWEIGHT_REPS, updated.type)

        val dupErr = runCatching {
            repository.updateExercise(ex.id, "chin ups", "Back", ExerciseType.BODYWEIGHT_REPS)
        }.exceptionOrNull()
        assertTrue(dupErr is IllegalArgumentException)

        // clearSleepLocal keeps weight/waist intact while clearing sleep
        repository.saveBodyMetricLocal(
            com.cutstepssync.data.db.BodyMetricEntity(
                date = "2026-12-23",
                weightKg = 76.2,
                waistCm = 82.0,
                sleepHours = 7.4,
                sleepStartMinutes = 1420,
                sleepEndMinutes = 424,
                sleepSource = "MANUAL",
            ),
        )
        val afterClear = repository.clearSleepLocal("2026-12-23")
        assertEquals(76.2, afterClear?.weightKg!!, 0.001)
        assertEquals(82.0, afterClear.waistCm!!, 0.001)
        assertNull(afterClear.sleepHours)
        assertNull(afterClear.sleepStartMinutes)

        // Sleep-only day row is removed cleanly when sleep is cleared
        repository.saveManualSleepLocal("2026-12-22", 7.0, 1440 - 60, 360)
        assertNull(repository.clearSleepLocal("2026-12-22"))
        assertNull(roomDb.bodyMetricDao().getByDate("2026-12-22"))
    }

    @Test
    fun `template REPLACE preserves already-logged exercises and swaps only unlogged slots`() {
        val existingQueue = listOf(
            QueuedExerciseSlot(1L, targetSets = 3, targetReps = 8, targetRepsMax = 10),
            QueuedExerciseSlot(2L, targetSets = 3, targetReps = 10, targetRepsMax = 12),
            QueuedExerciseSlot(3L, targetSets = 3, targetReps = 12, targetRepsMax = 15),
        )
        val newTemplate = listOf(
            QueuedExerciseSlot(4L, targetSets = 4, targetReps = 6, targetRepsMax = 8),
            QueuedExerciseSlot(5L, targetSets = 3, targetReps = 8, targetRepsMax = 12),
        )

        // Exercise 1 already has logged sets; 2 and 3 are unlogged
        val replaced = DayQueueLogic.applyTemplate(
            queuedSlots = existingQueue,
            loggedExerciseOrder = listOf(1L),
            templateSlots = newTemplate,
            mode = TemplateLoadMode.REPLACE,
        )

        assertEquals(listOf(1L, 4L, 5L), replaced.queue.map { it.exerciseId })
        assertEquals(4L, replaced.activeExerciseId)
        assertEquals("4 × 6–8", replaced.queue[1].formatTargetScheme())
    }

    @Test
    fun `template APPEND keeps existing queue, fills missing targets, and appends non-duplicates`() {
        val existingQueue = listOf(
            QueuedExerciseSlot(1L), // ad-hoc without targets
            QueuedExerciseSlot(2L, targetSets = 3, targetReps = 10, targetRepsMax = 12),
        )
        val newTemplate = listOf(
            QueuedExerciseSlot(1L, targetSets = 4, targetReps = 8, targetRepsMax = 10),
            QueuedExerciseSlot(3L, targetSets = 3, targetReps = 12, targetRepsMax = 15),
        )

        val appended = DayQueueLogic.applyTemplate(
            queuedSlots = existingQueue,
            loggedExerciseOrder = emptyList(),
            templateSlots = newTemplate,
            mode = TemplateLoadMode.APPEND,
        )

        assertEquals(listOf(1L, 2L, 3L), appended.queue.map { it.exerciseId })
        assertEquals("4 × 8–10", appended.queue[0].formatTargetScheme())
        assertEquals("3 × 12–15", appended.queue[2].formatTargetScheme())
        assertEquals(3L, appended.activeExerciseId)
    }

    @Test
    fun `replaceExercise swaps in place, preserves target rep range, and deduplicates existing target`() {
        val queue = listOf(
            QueuedExerciseSlot(1L, targetSets = 4, targetReps = 8, targetRepsMax = 10),
            QueuedExerciseSlot(2L, targetSets = 3, targetReps = 10, targetRepsMax = 15),
            QueuedExerciseSlot(3L, targetSets = 3, targetReps = 12),
        )

        // Replace slot 1 (Overhead Tricep Extension = 2L) with Skullcrusher = 8L
        val swapped = DayQueueLogic.replaceExercise(
            queuedSlots = queue,
            loggedExerciseOrder = emptyList(),
            oldExerciseId = 2L,
            newExerciseId = 8L,
            keepOldLoggedSlot = false,
        )
        assertEquals(listOf(1L, 8L, 3L), swapped.queue.map { it.exerciseId })
        assertEquals("3 × 10–15", swapped.queue[1].formatTargetScheme())
        assertEquals(8L, swapped.activeExerciseId)

        // Replacing slot 1 (2L) with an exercise already queued at slot 2 (3L) deduplicates cleanly
        val deduped = DayQueueLogic.replaceExercise(
            queuedSlots = queue,
            loggedExerciseOrder = emptyList(),
            oldExerciseId = 2L,
            newExerciseId = 3L,
            keepOldLoggedSlot = false,
        )
        assertEquals(listOf(1L, 3L), deduped.queue.map { it.exerciseId })
        assertEquals("3 × 10–15", deduped.queue[1].formatTargetScheme())
        assertEquals(3L, deduped.activeExerciseId)

        // Keep logged slot inserts new exercise right after old exercise
        val kept = DayQueueLogic.replaceExercise(
            queuedSlots = queue,
            loggedExerciseOrder = listOf(2L),
            oldExerciseId = 2L,
            newExerciseId = 8L,
            keepOldLoggedSlot = true,
        )
        assertEquals(listOf(1L, 2L, 8L, 3L), kept.queue.map { it.exerciseId })
        assertEquals("3 × 10–15", kept.queue[2].formatTargetScheme())
        assertEquals(8L, kept.activeExerciseId)
    }

    @Test
    fun `reorder and clearUnlogged preserve logged exercises`() {
        val queue = listOf(
            QueuedExerciseSlot(1L),
            QueuedExerciseSlot(2L),
            QueuedExerciseSlot(3L),
        )
        val reordered = DayQueueLogic.reorder(queue, listOf(1L), fromIndex = 2, toIndex = 0, currentActiveId = 2L)
        assertEquals(listOf(3L, 1L, 2L), reordered.queue.map { it.exerciseId })
        assertEquals(2L, reordered.activeExerciseId)

        val cleared = DayQueueLogic.clearUnlogged(reordered.queue, listOf(1L), currentActiveId = 2L)
        assertEquals(listOf(1L), cleared.queue.map { it.exerciseId })
        assertEquals(1L, cleared.activeExerciseId)
    }

    @Test
    fun `moveSetsToExercise reassigns today's sets atomically and recalculates PRs on both exercises`() = runBlocking {
        val oldEx = repository.createExercise("Overhead Tricep Extension", "Triceps", ExerciseType.WEIGHT_REPS)
        val newEx = repository.createExercise("Dumbbell Skullcrusher", "Triceps", ExerciseType.WEIGHT_REPS)

        // Baseline on Dec 15 for both exercises
        repository.logSet("2026-12-15", oldEx.id, weightKg = 10.0, reps = 10)
        repository.logSet("2026-12-15", newEx.id, weightKg = 7.5, reps = 10)

        // On Dec 23 user accidentally logged 2 heavier sets under oldEx, then switches to newEx and moves them
        repository.logSet("2026-12-23", oldEx.id, weightKg = 12.5, reps = 10)
        repository.logSet("2026-12-23", oldEx.id, weightKg = 12.5, reps = 12)

        val movedCount = repository.moveSetsToExercise("2026-12-23", oldEx.id, newEx.id)
        assertEquals(2, movedCount)

        val all = repository.observeAllSetsWithExercise().first()
        val dec23Old = all.filter { it.set.date == "2026-12-23" && it.exercise.id == oldEx.id }
        val dec23New = all.filter { it.set.date == "2026-12-23" && it.exercise.id == newEx.id }
        assertTrue(dec23Old.isEmpty())
        assertEquals(2, dec23New.size)
        // Recalculated PRs on newEx: 12.5x10 beats 7.5x10 (Weight + e1RM PR), 12.5x12 beats 12.5x10 (Rep + e1RM PR)
        assertTrue(dec23New[0].set.isWeightPr)
        assertTrue(dec23New[1].set.isRepPr)
        assertTrue(dec23New[1].set.isE1rmPr)
        // Old baseline set on Dec 15 remains clean non-PR
        val dec15Old = all.first { it.set.date == "2026-12-15" && it.exercise.id == oldEx.id }
        assertFalse(dec15Old.set.isWeightPr)
    }
}
