package com.cutstepssync.domain.analytics

import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.WorkoutSetEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WorkoutAnalyticsTest {

    @Test
    fun `Epley 1RM returns exact weight for single rep and formula for multi-rep`() {
        // 100 * (1 + 10/30) = 133.3333...
        assertEquals(100.0, WorkoutAnalytics.estimate1Rm(100.0, 1), 0.001)
        assertEquals(133.3333, WorkoutAnalytics.estimate1Rm(100.0, 10), 0.001)
        assertEquals(0.0, WorkoutAnalytics.estimate1Rm(0.0, 12), 0.001)
    }

    @Test
    fun `PR engine flags weight, rep, and e1RM PRs after initial baseline`() {
        val history = listOf(
            WorkoutSetEntity(id = 1, date = "2026-12-01", exerciseId = 1, setOrder = 1, weightKg = 40.0, reps = 8, timestamp = 1),
            WorkoutSetEntity(id = 2, date = "2026-12-08", exerciseId = 1, setOrder = 1, weightKg = 40.0, reps = 10, timestamp = 2),
            WorkoutSetEntity(id = 3, date = "2026-12-15", exerciseId = 1, setOrder = 1, weightKg = 45.0, reps = 5, timestamp = 3),
        )

        val flagged = WorkoutAnalytics.recalculatePrFlags(history)

        // First set establishes baseline (no false PR spam)
        assertFalse(flagged[0].isWeightPr)
        assertFalse(flagged[0].isRepPr)
        assertFalse(flagged[0].isE1rmPr)

        // 40x10 beats 40x8 -> Rep PR + e1RM PR (53.33 > 50.67), not Weight PR
        assertFalse(flagged[1].isWeightPr)
        assertTrue(flagged[1].isRepPr)
        assertTrue(flagged[1].isE1rmPr)

        // 45x5 -> Weight PR (45 > 40), e1RM = 52.5 < 53.33 (not e1RM PR), first time at 45kg (not Rep PR)
        assertTrue(flagged[2].isWeightPr)
        assertFalse(flagged[2].isRepPr)
        assertFalse(flagged[2].isE1rmPr)
    }

    @Test
    fun `regression tripwire fires after two consecutive sessions below prior 30-day peak`() {
        val exercise = ExerciseEntity(id = 1, name = "Flat Dumbbell Bench Press", category = "Chest")
        val sets = listOf(
            // Peak on Dec 1: 40kg x 10 -> e1RM = 53.33
            WorkoutSetEntity(id = 1, date = "2026-12-01", exerciseId = 1, setOrder = 1, weightKg = 40.0, reps = 10, timestamp = 1),
            // Drop 1 on Dec 10: 40kg x 8 -> e1RM = 50.67
            WorkoutSetEntity(id = 2, date = "2026-12-10", exerciseId = 1, setOrder = 1, weightKg = 40.0, reps = 8, timestamp = 2),
            // Drop 2 on Dec 18: 40kg x 7 -> e1RM = 49.33
            WorkoutSetEntity(id = 3, date = "2026-12-18", exerciseId = 1, setOrder = 1, weightKg = 40.0, reps = 7, timestamp = 3),
        )

        val alert = WorkoutAnalytics.detectRegression(exercise, sets)

        assertNotNull(alert)
        assertEquals(53.3333, alert!!.prior30DayPeakE1rm, 0.01)
        assertEquals(49.3333, alert.latestE1rm, 0.01)
        assertEquals(7.5, alert.dropPercent, 0.1)
    }

    @Test
    fun `regression tripwire clears once latest session recovers to prior peak`() {
        val exercise = ExerciseEntity(id = 1, name = "Smith squat", category = "Legs")
        val sets = listOf(
            WorkoutSetEntity(id = 1, date = "2026-12-01", exerciseId = 1, setOrder = 1, weightKg = 40.0, reps = 10, timestamp = 1),
            WorkoutSetEntity(id = 2, date = "2026-12-10", exerciseId = 1, setOrder = 1, weightKg = 40.0, reps = 8, timestamp = 2),
            WorkoutSetEntity(id = 3, date = "2026-12-18", exerciseId = 1, setOrder = 1, weightKg = 40.0, reps = 10, timestamp = 3),
        )

        assertNull(WorkoutAnalytics.detectRegression(exercise, sets))
    }

    @Test
    fun `7-day moving average uses trailing 7 calendar days`() {
        val metrics = listOf(
            BodyMetricEntity(date = "2026-12-01", weightKg = 80.0),
            BodyMetricEntity(date = "2026-12-03", weightKg = 79.0),
            BodyMetricEntity(date = "2026-12-07", weightKg = 78.0), // within 7 days of Dec 1 (Dec 1..Dec 7): (80+79+78)/3 = 79.0
            BodyMetricEntity(date = "2026-12-08", weightKg = 77.0), // window Dec 2..Dec 8 -> Dec 3, 7, 8: (79+78+77)/3 = 78.0
        )

        val ma = WorkoutAnalytics.compute7DayMovingAverage(metrics) { it.weightKg }

        assertEquals(4, ma.size)
        assertEquals(LocalDate.of(2026, 12, 7), ma[2].date)
        assertEquals(79.0, ma[2].sevenDayAverage, 0.001)
        assertEquals(LocalDate.of(2026, 12, 8), ma[3].date)
        assertEquals(78.0, ma[3].sevenDayAverage, 0.001)
    }

    @Test
    fun `plate calculator decomposes 82_5 kg on a 20 kg bar per side`() {
        // (82.5 - 20) / 2 = 31.25 kg per side -> 25 + 5 + 1.25
        val breakdown = WorkoutAnalytics.calculatePlates(targetWeightKg = 82.5, barWeightKg = 20.0)

        assertEquals(listOf(25.0, 5.0, 1.25), breakdown.platesPerSide)
        assertEquals(0.0, breakdown.remainderKg, 0.001)
    }

    @Test
    fun `bodyweight sets with 0 or null weight flag Rep PRs cleanly`() {
        val sets = listOf(
            WorkoutSetEntity(id = 1, date = "2026-12-01", exerciseId = 2, setOrder = 1, weightKg = 0.0, reps = 10, timestamp = 1),
            WorkoutSetEntity(id = 2, date = "2026-12-05", exerciseId = 2, setOrder = 1, weightKg = null, reps = 12, timestamp = 2),
        )

        val flagged = WorkoutAnalytics.recalculatePrFlags(sets)

        assertFalse(flagged[0].isRepPr)
        assertTrue(flagged[1].isRepPr)
        assertFalse(flagged[1].isWeightPr)
        assertFalse(flagged[1].isE1rmPr)
    }

    @Test
    fun `overview, breakdown, rep-range, and day-of-week analytics compute exact totals and shares`() {
        val chest = ExerciseEntity(id = 1, name = "Bench Press", category = "Chest", type = ExerciseType.WEIGHT_REPS)
        val legs = ExerciseEntity(id = 2, name = "Smith Squat", category = "Legs", type = ExerciseType.WEIGHT_REPS)
        val allSets = listOf(
            // Mon Dec 21: Chest 2 sets (strength 5 reps, hypertrophy 8 reps)
            com.cutstepssync.data.db.WorkoutSetWithExercise(
                WorkoutSetEntity(id = 1, date = "2026-12-21", exerciseId = 1, setOrder = 1, weightKg = 60.0, reps = 5, timestamp = 1),
                chest,
            ),
            com.cutstepssync.data.db.WorkoutSetWithExercise(
                WorkoutSetEntity(id = 2, date = "2026-12-21", exerciseId = 1, setOrder = 2, weightKg = 50.0, reps = 8, timestamp = 2),
                chest,
            ),
            // Wed Dec 23: Legs 1 set (endurance 12 reps)
            com.cutstepssync.data.db.WorkoutSetWithExercise(
                WorkoutSetEntity(id = 3, date = "2026-12-23", exerciseId = 2, setOrder = 1, weightKg = 40.0, reps = 12, timestamp = 3),
                legs,
            ),
        )
        val today = LocalDate.of(2026, 12, 23)

        val overview = WorkoutAnalytics.buildOverviewSummary(allSets, today, daysBack = 30)
        assertEquals(2, overview.workouts)
        assertEquals(3, overview.totalSets)
        assertEquals(25, overview.totalReps)
        assertEquals(300.0 + 400.0 + 480.0, overview.totalVolumeKg, 0.01)

        val breakdownBySets = WorkoutAnalytics.buildMuscleBreakdown(allSets, today, 30, BreakdownMetric.SETS)
        assertEquals("Chest", breakdownBySets[0].category)
        assertEquals(66.66, breakdownBySets[0].sharePercent, 0.1)
        assertEquals("Legs", breakdownBySets[1].category)
        assertEquals(33.33, breakdownBySets[1].sharePercent, 0.1)

        val repRanges = WorkoutAnalytics.buildRepRangeDistribution(allSets, today, 30)
        assertEquals(listOf(1, 1, 1), repRanges.map { it.setCount })

        val dow = WorkoutAnalytics.buildDayOfWeekDistribution(allSets, today, 30)
        assertEquals(1, dow.first { it.shortLabel == "Mon" }.workoutCount)
        assertEquals(1, dow.first { it.shortLabel == "Wed" }.workoutCount)
        assertEquals(0, dow.first { it.shortLabel == "Fri" }.workoutCount)
    }

    @Test
    fun `PR ledger deduplicates same-day PRs and computes true session-over-session deltas`() {
        val bench = ExerciseEntity(id = 1, name = "Bench Press", category = "Chest")
        val raw = WorkoutAnalytics.recalculatePrFlags(
            listOf(
                WorkoutSetEntity(id = 1, date = "2026-12-01", exerciseId = 1, setOrder = 1, weightKg = 40.0, reps = 8, timestamp = 1),
                // Two PR sets on same day Dec 8: only winning 40x10 should appear with delta vs Dec 1 (+2.7 kg)
                WorkoutSetEntity(id = 2, date = "2026-12-08", exerciseId = 1, setOrder = 1, weightKg = 40.0, reps = 9, timestamp = 2),
                WorkoutSetEntity(id = 3, date = "2026-12-08", exerciseId = 1, setOrder = 2, weightKg = 40.0, reps = 10, timestamp = 3),
                WorkoutSetEntity(id = 4, date = "2026-12-15", exerciseId = 1, setOrder = 1, weightKg = 45.0, reps = 5, timestamp = 4),
            ),
        ).map { com.cutstepssync.data.db.WorkoutSetWithExercise(it, bench) }

        val allPrs = WorkoutAnalytics.buildPrLedger(raw, LocalDate.of(2026, 12, 23))
        assertEquals(2, allPrs.size)
        // Newest first: Dec 15 (45 kg, +5 kg weight PR), Dec 8 (53.3 kg, +2.7 kg e1RM PR)
        assertEquals(PrFilterType.WEIGHT, allPrs[0].prType)
        assertEquals("45 kg", allPrs[0].recordValueLabel)
        assertEquals("+5 kg", allPrs[0].deltaLabel)
        assertEquals(PrFilterType.E1RM, allPrs[1].prType)
        assertEquals("53.3 kg", allPrs[1].recordValueLabel)
        assertEquals("+2.6 kg", allPrs[1].deltaLabel)

        val weightOnly = WorkoutAnalytics.buildPrLedger(raw, LocalDate.of(2026, 12, 23), typeFilter = PrFilterType.WEIGHT)
        assertEquals(1, weightOnly.size)
        assertEquals("2026-12-15", weightOnly[0].set.date)
    }

    @Test
    fun `weekly series preserves zero-workout rest weeks and cardio session points compute pace`() {
        val run = ExerciseEntity(id = 9, name = "Running", category = "Cardio", type = ExerciseType.DISTANCE_TIME)
        val sets = listOf(
            WorkoutSetEntity(id = 1, date = "2026-12-01", exerciseId = 9, setOrder = 1, distance = 2.0, distanceUnit = "km", durationSec = 600, timestamp = 1),
            WorkoutSetEntity(id = 2, date = "2026-12-22", exerciseId = 9, setOrder = 1, distance = 2000.0, distanceUnit = "m", durationSec = 540, timestamp = 2),
        )
        val points = WorkoutAnalytics.buildExerciseSessionPoints(sets)
        assertEquals(2, points.size)
        assertEquals(5.0, points[0].paceMinPerKm!!, 0.01) // 10 min / 2 km
        assertEquals(4.5, points[1].paceMinPerKm!!, 0.01) // 9 min / 2 km

        val weekly = WorkoutAnalytics.buildWeeklyTrainingSeries(
            sets.map { com.cutstepssync.data.db.WorkoutSetWithExercise(it, run) },
            today = LocalDate.of(2026, 12, 23),
            daysBack = 30,
        )
        assertTrue(weekly.any { it.workouts == 0 })
        assertTrue(weekly.last().workouts == 1)

        val priorLabel = WorkoutAnalytics.buildPriorTopSetLabel(run, sets, currentDate = "2026-12-23")
        assertEquals("Last 2000 m · 9:00", priorLabel)
    }

    @Test
    fun `rep max grid matches exact rep counts and plate calculator bounds huge inputs safely`() {
        val sets = listOf(
            WorkoutSetEntity(id = 1, date = "2026-12-10", exerciseId = 1, setOrder = 1, weightKg = 25.0, reps = 8, timestamp = 1),
            WorkoutSetEntity(id = 2, date = "2026-12-23", exerciseId = 1, setOrder = 1, weightKg = 27.5, reps = 7, timestamp = 2),
        )
        val grid = WorkoutAnalytics.buildRepMaxGrid(sets, targets = listOf(1, 5, 7, 8))
        assertNull(grid[0].weightKg) // 1RM must not falsely report a 7-rep set
        assertNull(grid[1].weightKg) // 5RM must not falsely report a 7-rep set
        assertEquals(27.5, grid[2].weightKg!!, 0.001)
        assertEquals(25.0, grid[3].weightKg!!, 0.001)

        val preview = WorkoutAnalytics.buildPreviewRepMaxGrid(sets)
        assertEquals(2, preview.size)
        assertEquals(listOf(7, 8), preview.map { it.repTarget })
        assertEquals(27.5, preview[0].weightKg!!, 0.001)
        assertEquals(25.0, preview[1].weightKg!!, 0.001)

        // Extreme or non-finite values never hang or OOM calculatePlates
        val huge = WorkoutAnalytics.calculatePlates(targetWeightKg = 1e18, barWeightKg = 20.0)
        assertTrue(huge.platesPerSide.size <= 40)
        val nan = WorkoutAnalytics.calculatePlates(targetWeightKg = Double.NaN, barWeightKg = 20.0)
        assertTrue(nan.platesPerSide.isEmpty())
    }

    @Test
    fun `plate calculator respects custom barbell weight and enabled gym plates`() {
        // 58 kg on an 18 kg bar = 20 kg per side; without 20 kg plates, uses 15 + 5 kg per side
        val customBar = WorkoutAnalytics.calculatePlates(
            targetWeightKg = 58.0,
            barWeightKg = 18.0,
            availablePlatesKg = listOf(15.0, 10.0, 5.0, 2.5),
        )
        assertEquals(18.0, customBar.barWeightKg, 0.001)
        assertEquals(listOf(15.0, 5.0), customBar.platesPerSide)
        assertEquals(0.0, customBar.remainderKg, 0.001)
    }
}
