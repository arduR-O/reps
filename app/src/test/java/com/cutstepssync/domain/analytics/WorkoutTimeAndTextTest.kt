package com.cutstepssync.domain.analytics

import com.cutstepssync.data.csv.FitNotesCsv
import com.cutstepssync.data.csv.FitNotesCsvRow
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.WorkoutSetEntity
import com.cutstepssync.data.db.WorkoutSetWithExercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WorkoutTimeAndTextTest {

    private val utc = ZoneId.of("UTC")

    @Test
    fun `formatSameDayClockTime shows HH_mm for same-day timestamp and hides legacy or mismatched dates`() {
        val sameDayMs = WorkoutTimeAndText.combineDateAndMinutesToEpochMs("2026-12-30", 19 * 60 + 8, utc)
        assertEquals("19:08", WorkoutTimeAndText.formatSameDayClockTime("2026-12-30", sameDayMs, utc))
        assertEquals("19:08:00", WorkoutTimeAndText.formatSameDayClockTimeHms("2026-12-30", sameDayMs, utc))

        // Legacy imported set with 0L timestamp -> hidden
        assertNull(WorkoutTimeAndText.formatSameDayClockTime("2025-06-23", 0L, utc))
        // Legacy imported set stamped with Dec 2026 import time on a June 2025 workout -> hidden (no bogus time!)
        assertNull(WorkoutTimeAndText.formatSameDayClockTime("2025-06-23", sameDayMs, utc))
    }

    @Test
    fun `parseClockMinutes and parseClockTimeToEpochMs validate 24-hour times cleanly`() {
        assertEquals(7 * 60 + 5, WorkoutTimeAndText.parseClockMinutes("07:05"))
        assertEquals(19 * 60 + 42, WorkoutTimeAndText.parseClockMinutes("19:42:30"))
        assertNull(WorkoutTimeAndText.parseClockMinutes("25:00"))
        assertNull(WorkoutTimeAndText.parseClockMinutes("12:60"))
        assertNull(WorkoutTimeAndText.parseClockMinutes("not-a-time"))

        val ms = WorkoutTimeAndText.parseClockTimeToEpochMs("2026-12-30", "19:14:25", utc)
        assertNotNull(ms)
        assertEquals("19:14:25", WorkoutTimeAndText.formatSameDayClockTimeHms("2026-12-30", ms!!, utc))
    }

    @Test
    fun `formatSameDayTimeWindow spans earliest to latest real same-day timestamps`() {
        val t1 = WorkoutTimeAndText.combineDateAndMinutesToEpochMs("2026-12-30", 19 * 60 + 5, utc)
        val t2 = WorkoutTimeAndText.combineDateAndMinutesToEpochMs("2026-12-30", 20 * 60 + 2, utc)
        val wrongDay = WorkoutTimeAndText.combineDateAndMinutesToEpochMs("2026-12-31", 8 * 60, utc)

        assertEquals("19:05–20:02", WorkoutTimeAndText.formatSameDayTimeWindow("2026-12-30", listOf(t2, t1, 0L, wrongDay), utc))
        assertEquals("19:05", WorkoutTimeAndText.formatSameDayTimeWindow("2026-12-30", listOf(t1), utc))
        assertNull(WorkoutTimeAndText.formatSameDayTimeWindow("2026-12-30", listOf(0L, wrongDay), utc))
    }

    @Test
    fun `formatDayWorkoutAsText produces clean readable summary in queue order with timestamps, PRs, and notes`() {
        val date = LocalDate.of(2026, 12, 30)
        val bench = ExerciseEntity(1, "Incline Dumbbell Bench Press", "Chest", ExerciseType.WEIGHT_REPS)
        val run = ExerciseEntity(2, "Running (Treadmill)", "Cardio", ExerciseType.DISTANCE_TIME)
        val pushups = ExerciseEntity(3, "Push Ups", "Chest", ExerciseType.BODYWEIGHT_REPS)

        val t1 = WorkoutTimeAndText.combineDateAndMinutesToEpochMs("2026-12-30", 19 * 60 + 8, utc)
        val t2 = WorkoutTimeAndText.combineDateAndMinutesToEpochMs("2026-12-30", 19 * 60 + 11, utc)
        val t3 = WorkoutTimeAndText.combineDateAndMinutesToEpochMs("2026-12-30", 19 * 60 + 45, utc)

        val daySets = listOf(
            WorkoutSetWithExercise(
                WorkoutSetEntity(1, "2026-12-30", 1, 1, weightKg = 27.5, reps = 10, timestamp = t1),
                bench,
            ),
            WorkoutSetWithExercise(
                WorkoutSetEntity(2, "2026-12-30", 1, 2, weightKg = 30.0, reps = 8, isE1rmPr = true, comment = "felt strong\nclean pause", timestamp = t2),
                bench,
            ),
            WorkoutSetWithExercise(
                WorkoutSetEntity(3, "2026-12-30", 3, 1, weightKg = 0.0, reps = 15, timestamp = 0L),
                pushups,
            ),
            WorkoutSetWithExercise(
                WorkoutSetEntity(4, "2026-12-30", 2, 1, distance = 1.87, distanceUnit = "km", durationSec = 780, comment = "calves tight", timestamp = t3),
                run,
            ),
        )

        val formatted = WorkoutTimeAndText.formatDayWorkoutAsText(
            date = date,
            daySets = daySets,
            exerciseOrderIds = listOf(1L, 3L, 2L),
            templateName = "Upper A",
            zoneId = utc,
        )

        assertTrue(formatted.startsWith("Wed, Dec 30, 2026 — Upper A (19:08–19:45)"))
        assertTrue(formatted.contains("3 exercises · 4 sets · 515 kg"))
        assertTrue(formatted.contains("1. 27.5 kg × 10 (19:08)"))
        assertTrue(formatted.contains("2. 30 kg × 8 [PR] (19:11) — felt strong clean pause"))
        assertTrue(formatted.contains("1. BW × 15\n"))
        assertTrue(formatted.contains("1. 1.87 km · 13:00 (19:45) — calves tight"))
        // Order follows queue order: Bench before Push Ups before Running
        assertTrue(formatted.indexOf("Incline Dumbbell Bench Press") < formatted.indexOf("Push Ups"))
        assertTrue(formatted.indexOf("Push Ups") < formatted.indexOf("Running (Treadmill)"))
    }

    @Test
    fun `FitNotesCsv preserves Logged Time when includeLoggedTime is true while keeping default export 10-column`() {
        val row = FitNotesCsvRow(
            date = "2026-12-30",
            exercise = "Bench Press",
            category = "Chest",
            weightKg = 80.0,
            reps = 8,
            distance = null,
            distanceUnit = null,
            durationSec = null,
            comment = "paused",
            loggedTime = "19:08:00",
        )

        val standardCsv = FitNotesCsv.export(listOf(row), includeLoggedTime = false)
        assertTrue(standardCsv.startsWith(FitNotesCsv.HEADER + "\n"))
        assertFalse(standardCsv.contains("Logged Time"))

        val syncCsv = FitNotesCsv.export(listOf(row), includeLoggedTime = true)
        assertTrue(syncCsv.startsWith(FitNotesCsv.HEADER_WITH_LOGGED_TIME + "\n"))
        assertTrue(syncCsv.contains(",19:08:00"))

        val reparsed = FitNotesCsv.parse(syncCsv)
        assertEquals(1, reparsed.rows.size)
        assertEquals("19:08:00", reparsed.rows.first().loggedTime)
        // Dedupe signature ignores loggedTime so re-importing standard FitNotes CSV does not create duplicates
        assertEquals(
            FitNotesCsv.dedupeSignature(row),
            FitNotesCsv.dedupeSignature(row.copy(loggedTime = null)),
        )
    }
}
