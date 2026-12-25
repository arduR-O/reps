package app.reps.domain

import app.reps.domain.csv.CsvFormatKind
import app.reps.domain.csv.CsvSchemas
import app.reps.domain.model.DistanceUnit
import app.reps.domain.model.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate

class CsvPortabilityTest {

    private val promptWorkoutsSample = """
Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time,Comment
2025-06-23,Push ups,Chest,0.0,kgs,8,,,,""
2025-06-23,Lat Pulldown,Back,31.75,kgs,12,,,,""
2025-07-01,Incline Dumbbell Bench Press,Chest,10.0,kgs,8,,,,"failure more due to hands giving up, but do feel it in chest"
2025-09-18,Barbell Squat,Legs,50.0,kgs,12,,,,"really good cardio 💀"
2026-04-15,Running (Treadmill),Cardio,,,,1.87,km,0:13:00,"9 for 10 mins... calves hurting"
2026-06-16,Stairmaster,Cardio,,,,99.0,m,0:07:00,""
2026-09-15,Farmer Walk,Cardio,,,,0.0,m,0:00:38,"27.5"
2026-12-23,Leg Press,Legs,40.0,kgs,7,,,,"reducing weight, controlling descent, 45 deg sled, lower half,"
""".trimIndent()

    @Test
    fun `fitnotes workouts csv exports exact canonical schema on round trip`() {
        val parsed = CsvSchemas.parseFitNotesWorkouts(promptWorkoutsSample)

        val exported = CsvSchemas.exportFitNotesWorkouts(parsed)

        assertEquals(8, parsed.size)
        assertEquals(promptWorkoutsSample, exported)
    }

    @Test
    fun `zero kilogram rep set infers bodyweight modality`() {
        val parsed = CsvSchemas.parseFitNotesWorkouts(promptWorkoutsSample)

        val pushUps = parsed[0]
        assertEquals(ExerciseType.BODYWEIGHT_REPS, pushUps.inferredType)
        assertEquals(0.0, pushUps.weightKg ?: -1.0, 1e-4)
        assertEquals(8, pushUps.reps)
    }

    @Test
    fun `zero meter timed carry infers distance time modality`() {
        val parsed = CsvSchemas.parseFitNotesWorkouts(promptWorkoutsSample)

        val farmerWalk = parsed[6]
        assertEquals(ExerciseType.DISTANCE_TIME, farmerWalk.inferredType)
        assertEquals(0.0, farmerWalk.distanceValue ?: -1.0, 1e-4)
        assertEquals(DistanceUnit.M, farmerWalk.distanceUnit)
        assertEquals(38, farmerWalk.durationSeconds)
        assertEquals("27.5", farmerWalk.comment)
    }

    @Test
    fun `fitnotes workouts csv converts pounds to kilograms`() {
        val lbsCsv = "Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time,Comment\n" +
            "2026-01-10,Bench Press,Chest,225,lbs,5,,,,\"top set\"\n"

        val rows = CsvSchemas.parseFitNotesWorkouts(lbsCsv)

        // 225 * 0.45359237 = 102.0583
        assertEquals(1, rows.size)
        assertEquals(102.0583, rows[0].weightKg ?: 0.0, 1e-3)
    }

    @Test
    fun `fitnotes workouts csv preserves multiline quoted comments`() {
        val multilineCsv = "Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time,Comment\n" +
            "2026-01-10,Bench Press,Chest,100,kgs,5,,,,\"line one\nline \"\"two\"\"\"\n"

        val rows = CsvSchemas.parseFitNotesWorkouts(multilineCsv)

        assertEquals("line one\nline \"two\"", rows[0].comment)
    }

    @Test
    fun `fitnotes bodytracker csv picks earliest morning weigh in regardless of row order`() {
        val reversed = """
Date,Time,Measurement,Value,Unit,Comment
2025-10-12,09:45:21,Bodyweight,100.11,kgs,"after water and 4 egg white"
2025-10-12,07:51:37,Bodyweight,99.12,kgs,"empty stomach, after washroom, no slippers"
2026-02-23,07:52:22,Bodyweight,104.8,kgs,"😭😭😭"
""".trimIndent()

        val days = CsvSchemas.parseFitNotesBodyTracker(reversed)

        val oct12 = days.first { it.date == LocalDate.of(2025, 10, 12) }
        assertEquals(99.12, oct12.weightKg ?: 0.0, 1e-4)
        assertEquals("07:51", oct12.weightTimeHm)
        assertEquals("empty stomach, after washroom, no slippers", oct12.notes)
        val feb23 = days.first { it.date == LocalDate.of(2026, 2, 23) }
        assertEquals("😭😭😭", feb23.notes)
    }

    @Test
    fun `waist only fitnotes bodytracker row preserves timestamp on export round trip`() {
        val waistOnlyCsv = """
Date,Time,Measurement,Value,Unit,Comment
2025-10-14,09:31:58,Waist,98.0,cm,"full inflated"
""".trimIndent()

        val parsed = CsvSchemas.parseFitNotesBodyTracker(waistOnlyCsv)
        val exported = CsvSchemas.exportFitNotesBodyTracker(parsed)

        assertEquals(waistOnlyCsv, exported)
    }

    @Test
    fun `header auto detector identifies each supported csv format`() {
        for (guide in CsvSchemas.formatGuideEntries()) {
            val detected = CsvSchemas.detectFormat(guide.sampleCsv)
            assertNotNull("Failed to detect ${guide.kind}", detected)
            assertEquals(guide.kind, detected)
        }
    }
}
