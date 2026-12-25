package app.reps.domain

import app.reps.domain.math.BodySleepMath
import app.reps.domain.math.DatedMetricPoint
import app.reps.domain.math.PlateCalculator
import app.reps.domain.math.StrengthMath
import app.reps.domain.model.DistanceUnit
import app.reps.domain.model.ExerciseType
import app.reps.domain.model.LoggedSetRecord
import app.reps.domain.model.MuscleGroup
import app.reps.domain.model.NumberFormatters
import app.reps.domain.model.PrType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StrengthAndPlatesTest {

    @Test
    fun `single rep epley 1rm equals lifted weight`() {
        assertEquals(100.0, StrengthMath.epleyOneRepMax(100.0, 1), 1e-4)
    }

    @Test
    fun `multi rep epley 1rm scales weight by reps over thirty`() {
        // 60 * (1 + 10 / 30) = 80.0
        assertEquals(80.0, StrengthMath.epleyOneRepMax(60.0, 10), 1e-4)
    }

    @Test
    fun `fractional kilogram set computes exact epley 1rm`() {
        // 31.75 * (1 + 12 / 30) = 31.75 * 1.4 = 44.45
        assertEquals(44.45, StrengthMath.epleyOneRepMax(31.75, 12), 1e-4)
    }

    @Test
    fun `zero weight epley 1rm returns zero`() {
        assertEquals(0.0, StrengthMath.epleyOneRepMax(0.0, 10), 1e-4)
    }

    @Test
    fun `heavier top set after baseline earns weight record`() {
        val d1 = LocalDate.of(2026, 12, 1)
        val d2 = LocalDate.of(2026, 12, 8)
        val sets = listOf(
            strengthSet(id = 1, date = d1, order = 0, weight = 100.0, reps = 5),
            strengthSet(id = 2, date = d2, order = 0, weight = 102.5, reps = 5),
        )

        val masks = StrengthMath.recalculateExercisePrs(sets)

        assertEquals(emptyList<PrType>(), PrType.unpack(masks.getValue(1)))
        assertEquals(listOf(PrType.EST_1RM, PrType.MAX_WEIGHT), PrType.unpack(masks.getValue(2)))
    }

    @Test
    fun `lighter warmup set after heavy baseline earns no record`() {
        val d1 = LocalDate.of(2026, 12, 1)
        val d2 = LocalDate.of(2026, 12, 8)
        val sets = listOf(
            strengthSet(id = 1, date = d1, order = 0, weight = 100.0, reps = 5),
            strengthSet(id = 2, date = d2, order = 0, weight = 60.0, reps = 5),
        )

        val masks = StrengthMath.recalculateExercisePrs(sets)

        assertEquals(emptyList<PrType>(), PrType.unpack(masks.getValue(2)))
    }

    @Test
    fun `higher rep backoff set beats prior reps at same or heavier load`() {
        val d1 = LocalDate.of(2026, 12, 1)
        val d2 = LocalDate.of(2026, 12, 8)
        // 86.25 * (1 + 10 / 30) = 115.0 < 102.5 * (1 + 5 / 30) = 119.58, so only REP_AT_WEIGHT is earned
        val sets = listOf(
            strengthSet(id = 1, date = d1, order = 0, weight = 102.5, reps = 5),
            strengthSet(id = 2, date = d2, order = 0, weight = 86.25, reps = 10),
        )

        val masks = StrengthMath.recalculateExercisePrs(sets)

        assertEquals(listOf(PrType.REP_AT_WEIGHT), PrType.unpack(masks.getValue(2)))
    }

    @Test
    fun `longer run beating shorter run speed earns distance plus pace records`() {
        val d1 = LocalDate.of(2026, 12, 1)
        val d2 = LocalDate.of(2026, 12, 5)
        val runs = listOf(
            cardioSet(1, d1, 1.87, DistanceUnit.KM, 13 * 60),
            cardioSet(2, d2, 2.0, DistanceUnit.KM, 13 * 60),
        )

        val runMasks = StrengthMath.recalculateExercisePrs(runs)

        assertEquals(listOf(PrType.MAX_DISTANCE, PrType.BEST_PACE), PrType.unpack(runMasks.getValue(2)))
    }

    @Test
    fun `zero meter timed carry earns duration record`() {
        val d1 = LocalDate.of(2026, 12, 1)
        val d2 = LocalDate.of(2026, 12, 5)
        val farmerWalks = listOf(
            cardioSet(10, d1, 0.0, DistanceUnit.M, 38),
            cardioSet(11, d2, 0.0, DistanceUnit.M, 45),
        )

        val carryMasks = StrengthMath.recalculateExercisePrs(farmerWalks)

        assertEquals(listOf(PrType.MAX_DURATION), PrType.unpack(carryMasks.getValue(11)))
    }

    @Test
    fun `single session below thirty day peak does not trigger cut regression`() {
        val base = LocalDate.of(2026, 12, 1)
        val singleDip = listOf(
            strengthSet(1, base, 0, 100.0, 6),
            strengthSet(2, base.plusDays(7), 0, 100.0, 6),
            strengthSet(3, base.plusDays(14), 0, 95.0, 5),
        )

        val alerts = StrengthMath.detectCutRegressions(singleDip, today = base.plusDays(15))

        assertTrue(alerts.isEmpty())
    }

    @Test
    fun `two consecutive sessions below thirty day peak trigger cut regression`() {
        val base = LocalDate.of(2026, 12, 1)
        // Peak: 100 * (1 + 6/30) = 120.0; drops: 110.83 then 107.92
        val twoDrops = listOf(
            strengthSet(1, base, 0, 100.0, 6),
            strengthSet(2, base.plusDays(7), 0, 100.0, 6),
            strengthSet(3, base.plusDays(14), 0, 95.0, 5),
            strengthSet(4, base.plusDays(21), 0, 92.5, 5),
        )

        val alerts = StrengthMath.detectCutRegressions(twoDrops, today = base.plusDays(22))

        assertEquals(1, alerts.size)
        assertTrue(alerts.first().isAcceleratingDrop)
        assertEquals(120.0, alerts.first().prior30DayPeak1RmKg, 0.01)
    }

    @Test
    fun `archived exercise never triggers cut regression alert`() {
        val base = LocalDate.of(2026, 12, 1)
        val twoDrops = listOf(
            strengthSet(1, base, 0, 100.0, 6),
            strengthSet(2, base.plusDays(14), 0, 95.0, 5),
            strengthSet(3, base.plusDays(21), 0, 92.5, 5),
        )

        val alerts = StrengthMath.detectCutRegressions(
            sets = twoDrops,
            archivedExerciseIds = setOf(1L),
            today = base.plusDays(22),
        )

        assertTrue(alerts.isEmpty())
    }

    @Test
    fun `custom eighteen kilogram barbell solves per side plate stack`() {
        // (83 - 18) / 2 = 32.5 kg per side = 25 + 5 + 2.5
        val gymBarLoad = PlateCalculator.calculate(targetTotalKg = 83.0, barWeightKg = 18.0)

        assertTrue(gymBarLoad.isExact)
        assertEquals(83.0, gymBarLoad.achievedTotalKg, 1e-4)
        assertEquals(listOf(25.0 to 1, 5.0 to 1, 2.5 to 1), gymBarLoad.platesPerSide.map { it.plateKg to it.countPerSide })
    }

    @Test
    fun `zero kilogram sled solves fractional 1_25 kilogram microplates`() {
        // 82.5 / 2 = 41.25 kg per side = 25 + 15 + 1.25
        val sledLoad = PlateCalculator.calculate(targetTotalKg = 82.5, barWeightKg = 0.0)

        assertTrue(sledLoad.isExact)
        assertEquals(82.5, sledLoad.achievedTotalKg, 1e-4)
        assertEquals(listOf(25.0 to 1, 15.0 to 1, 1.25 to 1), sledLoad.platesPerSide.map { it.plateKg to it.countPerSide })
    }

    @Test
    fun `unreachable target weight snaps to nearest valid plate steps`() {
        val inexact = PlateCalculator.calculate(targetTotalKg = 61.0, barWeightKg = 20.0)

        assertFalse(inexact.isExact)
        assertEquals(60.0, inexact.nearestLowerTotalKg, 1e-4)
        assertEquals(62.5, inexact.nearestHigherTotalKg, 1e-4)
    }

    @Test
    fun `seven day moving average spans calendar days across unlogged weekend`() {
        // (107.5 + 106.0 + 106.1) / 3 = 106.5333
        val ma = BodySleepMath.compute7DayMovingAverage(
            listOf(
                DatedMetricPoint(LocalDate.of(2026, 12, 10), 107.5),
                DatedMetricPoint(LocalDate.of(2026, 12, 11), 106.0),
                DatedMetricPoint(LocalDate.of(2026, 12, 14), 106.1),
            ),
        )

        assertEquals(106.5333, ma.last().movingAverage7d, 1e-3)
    }

    @Test
    fun `circular clock average wraps bedtime across midnight`() {
        assertEquals("00:00", BodySleepMath.circularAverageHm(listOf("23:30", "00:30")))
        assertEquals("23:50", BodySleepMath.circularAverageHm(listOf("23:30", "00:10")))
    }

    @Test
    fun `empty clock list circular average returns null`() {
        assertNull(BodySleepMath.circularAverageHm(emptyList()))
    }

    @Test
    fun `colon free clock string normalizes to twenty four hour hh mm`() {
        assertEquals("23:30", NumberFormatters.normalizeHm("2330"))
        assertEquals("07:15", NumberFormatters.normalizeHm("715"))
    }

    @Test
    fun `decimal sleep hours format into human hours plus minutes`() {
        // 7.45 * 60 = 447 min = 7h 27m
        assertEquals("7h 27m", NumberFormatters.formatHoursAndMinutes(7.45))
    }

    private fun strengthSet(id: Long, date: LocalDate, order: Int, weight: Double, reps: Int) = LoggedSetRecord(
        id = id,
        date = date,
        exerciseId = 1L,
        exerciseName = "Barbell Bench Press",
        muscleGroup = MuscleGroup.CHEST,
        exerciseType = ExerciseType.WEIGHT_REPS,
        setOrder = order,
        weightKg = weight,
        reps = reps,
        distanceValue = null,
        distanceUnit = null,
        durationSeconds = null,
    )

    private fun cardioSet(id: Long, date: LocalDate, dist: Double, unit: DistanceUnit, sec: Int) = LoggedSetRecord(
        id = id,
        date = date,
        exerciseId = 2L,
        exerciseName = "Running",
        muscleGroup = MuscleGroup.CARDIO,
        exerciseType = ExerciseType.DISTANCE_TIME,
        setOrder = 0,
        weightKg = null,
        reps = null,
        distanceValue = dist,
        distanceUnit = unit,
        durationSeconds = sec,
    )
}
