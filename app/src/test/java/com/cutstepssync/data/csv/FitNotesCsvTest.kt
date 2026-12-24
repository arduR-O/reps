package com.cutstepssync.data.csv

import com.cutstepssync.data.db.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FitNotesCsvTest {

    private val sampleFitNotesCsv = """
Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time,Comment
2025-06-23,Push ups,Chest,0.0,kgs,8,,,,""
2025-06-23,Lat Pulldown,Back,31.75,kgs,12,,,,""
2025-06-23,Sit up,Abs,0.0,kgs,15,,,,"fatigued"
2025-07-01,Incline Dumbbell Bench Press,Chest,10.0,kgs,8,,,,"grip failed first, good chest tension"
2025-09-18,Barbell Squat,Legs,50.0,kgs,12,,,,"tough high-rep set 💀"
2026-01-28,Tricep pushdown,Triceps,21.25,kgs,10,,,,""
2026-04-15,Running (Treadmill),Cardio,,,,1.87,km,0:13:00,"9 kph for 10 mins, easy cooldown"
2026-06-16,Stairmaster,Cardio,,,,99.0,m,0:07:00,""
2026-06-16,Seated Leg Curl Machine,Legs,86.25,kgs,15,,,,""
2026-09-15,Farmer Walk,Cardio,,,,0.0,m,0:00:38,"27.5"
2026-12-22,Flat Dumbbell Bench Press,Chest,20.0,kgs,8,,,,""
2026-12-22,Flat Dumbbell Bench Press,Chest,20.0,kgs,6,,,,""
2026-12-22,Lat Pulldown,Back,40.0,kgs,12,,,,""
2026-12-22,Overhead Press,Shoulders,15.0,kgs,9,,,,""
2026-12-22,Lateral Dumbbell Raise,Shoulders,7.5,kgs,6,,,,"keep shoulders down, avoid shrugging"
2026-12-22,Dumbbell Curl,Biceps,12.5,kgs,10,,,,""
2026-12-22,Dumbbell skullcrusher,Triceps,7.5,kgs,13,,,,""
2026-12-23,Smith squat,Legs,35.0,kgs,8,,,,"parallel depth, felt solid, it's working well, keep tempo slow"
2026-12-23,Smith squat,Legs,40.0,kgs,8,,,,"knees tracked cleanly over toes"
2026-12-23,Romanian Deadlift,Legs,40.0,kgs,8,,,,""
2026-12-23,Leg Press,Legs,40.0,kgs,7,,,,"lighter load, control eccentric, 45 deg sled, pause at bottom,"
2026-12-23,dumbbell shrugs,Shoulders,17.5,kgs,13,,,,""
2026-12-23,Barbell Calf Raise,Legs,20.0,kgs,13,,,,"pause at full stretch"
    """.trimIndent()

    @Test
    fun `parses every FitNotes edge case accurately`() {
        val result = FitNotesCsv.parse(sampleFitNotesCsv)

        assertEquals(0, result.skippedLines)
        assertEquals(23, result.rows.size)

        // Bodyweight 0.0 kgs
        val pushups = result.rows[0]
        assertEquals("Push ups", pushups.exercise)
        assertEquals(0.0, pushups.weightKg!!, 0.001)
        assertEquals(8, pushups.reps)
        assertNull(pushups.comment)

        // Fractional weight
        val latPulldown = result.rows[1]
        assertEquals(31.75, latPulldown.weightKg!!, 0.001)

        // Quoted comment with comma
        val incline = result.rows[3]
        assertEquals("grip failed first, good chest tension", incline.comment)

        // Emoji comment
        val squat = result.rows[4]
        assertEquals("tough high-rep set 💀", squat.comment)

        // Cardio km + H:MM:SS + quoted comment
        val treadmill = result.rows[6]
        assertNull(treadmill.weightKg)
        assertNull(treadmill.reps)
        assertEquals(1.87, treadmill.distance!!, 0.001)
        assertEquals("km", treadmill.distanceUnit)
        assertEquals(780, treadmill.durationSec)
        assertEquals("9 kph for 10 mins, easy cooldown", treadmill.comment)

        // Timed carry with 0.0,m + 0:00:38
        val farmerWalk = result.rows[9]
        assertEquals(0.0, farmerWalk.distance!!, 0.001)
        assertEquals("m", farmerWalk.distanceUnit)
        assertEquals(38, farmerWalk.durationSec)
        assertEquals("27.5", farmerWalk.comment)

        // Quoted comment with apostrophe and multiple commas
        val smithSquat = result.rows[17]
        assertEquals(
            "parallel depth, felt solid, it's working well, keep tempo slow",
            smithSquat.comment,
        )

        // Quoted comment ending with trailing comma
        val legPress = result.rows[20]
        assertEquals(
            "lighter load, control eccentric, 45 deg sled, pause at bottom,",
            legPress.comment,
        )
    }

    @Test
    fun `export and re-parse round-trips every sample row without loss`() {
        val original = FitNotesCsv.parse(sampleFitNotesCsv).rows

        val exported = FitNotesCsv.export(original)
        val reparsed = FitNotesCsv.parse(exported)

        assertEquals(0, reparsed.skippedLines)
        assertEquals(original, reparsed.rows)
        assertEquals(FitNotesCsv.HEADER, exported.lineSequence().first())
    }

    @Test
    fun `converts lbs weights to kg on parse`() {
        val csv = """
            Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time,Comment
            2026-12-23,Bench Press,Chest,100.0,lbs,5,,,,""
        """.trimIndent()

        val parsed = FitNotesCsv.parse(csv)

        // 100 * 0.45359237 = 45.36 kg
        assertEquals(1, parsed.rows.size)
        assertEquals(45.36, parsed.rows[0].weightKg!!, 0.01)
    }

    @Test
    fun `infers exercise types from grouped FitNotes rows`() {
        val rows = FitNotesCsv.parse(sampleFitNotesCsv).rows
        val byExercise = rows.groupBy { it.exercise }

        assertEquals(ExerciseType.BODYWEIGHT_REPS, FitNotesCsv.inferExerciseType(byExercise.getValue("Push ups")))
        assertEquals(ExerciseType.WEIGHT_REPS, FitNotesCsv.inferExerciseType(byExercise.getValue("Lat Pulldown")))
        assertEquals(ExerciseType.DISTANCE_TIME, FitNotesCsv.inferExerciseType(byExercise.getValue("Running (Treadmill)")))
        assertEquals(ExerciseType.DISTANCE_TIME, FitNotesCsv.inferExerciseType(byExercise.getValue("Farmer Walk")))
    }

    @Test
    fun `skips comment-only CSV rows with all null measurements and guards non-finite export values`() {
        val csv = """
            Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time,Comment
            2026-12-23,Squat,Legs,,,,,,,felt heavy
            2026-12-23,Squat,Legs,60.0,kgs,5,,,,""
        """.trimIndent()
        val parsed = FitNotesCsv.parse(csv)
        assertEquals(1, parsed.rows.size)
        assertEquals(1, parsed.skippedLines)
        assertEquals(60.0, parsed.rows[0].weightKg!!, 0.001)

        val exported = FitNotesCsv.export(
            listOf(
                FitNotesCsvRow("2026-12-23", "Run", "Cardio", Double.NaN, null, Double.POSITIVE_INFINITY, "km", 600, null),
            ),
        )
        val reparsed = FitNotesCsv.parse(exported)
        assertEquals(1, reparsed.rows.size)
        assertEquals(null, reparsed.rows[0].weightKg)
        assertEquals(null, reparsed.rows[0].distance)
        assertEquals(600, reparsed.rows[0].durationSec)
    }

    @Test
    fun `dedupe signatures match identical rows regardless of exercise casing`() {
        val rowA = FitNotesCsvRow("2026-12-23", "Smith squat", "Legs", 40.0, 8, null, null, null, "cue")
        val rowB = FitNotesCsvRow("2026-12-23", "smith squat", "Legs", 40.0, 8, null, null, null, "cue")

        assertEquals(FitNotesCsv.dedupeSignature(rowA), FitNotesCsv.dedupeSignature(rowB))
    }

    @Test
    fun `parseDurationSeconds rejects negative or out-of-range fields`() {
        assertEquals(780, FitNotesCsv.parseDurationSeconds("0:13:00"))
        assertEquals(38, FitNotesCsv.parseDurationSeconds("0:38"))
        assertNull(FitNotesCsv.parseDurationSeconds("-5"))
        assertNull(FitNotesCsv.parseDurationSeconds("1:75"))
        assertNull(FitNotesCsv.parseDurationSeconds("0:-1:10"))
    }
}
