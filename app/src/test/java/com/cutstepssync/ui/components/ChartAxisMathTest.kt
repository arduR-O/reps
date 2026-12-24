package com.cutstepssync.ui.components

import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.WorkoutSetEntity
import com.cutstepssync.data.db.WorkoutSetWithExercise
import com.cutstepssync.domain.analytics.WorkoutAnalytics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

class ChartAxisMathTest {

    @Test
    fun `narrow 0_4 kg body weight swing with visual margin keeps points off top and bottom gridlines`() {
        val axis = computeNiceAxisTicks(
            rawMin = 76.1,
            rawMax = 76.5,
            targetIntervals = 4,
            minStep = 0.1,
            applyVisualMargin = true,
        )

        assertEquals(0.2, axis.step, 0.0001)
        assertEquals(76.0, axis.min, 0.0001)
        assertEquals(76.6, axis.max, 0.0001)
        assertTrue(76.1 > axis.min && 76.5 < axis.max)
        assertEquals(listOf(76.6, 76.4, 76.2, 76.0), axis.ticksDescending)
    }

    @Test
    fun `1_0 kg span never emits uneven 0_25 ticks that corrupt 1-decimal labels`() {
        val axis = computeNiceAxisTicks(rawMin = 76.0, rawMax = 77.0, targetIntervals = 4, minStep = 0.1)

        val formatted = axis.ticksDescending.map { formatCompactAxisNumber(it, axis.step, forceOneDecimal = true) }
        val diffs = formatted.zipWithNext { a, b -> (a.toDouble() - b.toDouble()) }
        assertTrue("Every adjacent displayed tick diff must be uniform, got $formatted", diffs.all { abs(it - diffs.first()) < 0.001 })
    }

    @Test
    fun `integer chart with span 10 never emits 2_5 step that truncates to uneven ints`() {
        val axis = computeNiceAxisTicks(rawMin = 0.0, rawMax = 10.0, targetIntervals = 4, forceZeroMin = true, minStep = 1.0)

        assertTrue("Step (${axis.step}) must be an exact integer", abs(axis.step - axis.step.roundToInt()) < 0.0001)
        assertEquals(listOf(10.0, 8.0, 6.0, 4.0, 2.0, 0.0), axis.ticksDescending)
    }

    @Test
    fun `non-finite values in computeNiceAxisTicks and compute7DayMovingAverage never crash or poison NaN`() {
        val nanAxis = computeNiceAxisTicks(rawMin = Double.NaN, rawMax = Double.POSITIVE_INFINITY)
        assertTrue(nanAxis.ticksDescending.all { it.isFinite() })

        val metrics = listOf(
            BodyMetricEntity(date = "2026-12-01", weightKg = 80.0),
            BodyMetricEntity(date = "2026-12-02", weightKg = Double.NaN),
            BodyMetricEntity(date = "2026-12-03", weightKg = 78.0),
        )
        val ma = WorkoutAnalytics.compute7DayMovingAverage(metrics) { it.weightKg }
        assertEquals(2, ma.size)
        assertTrue(ma.all { it.sevenDayAverage.isFinite() })
        assertEquals(79.0, ma.last().sevenDayAverage, 0.001)
    }

    @Test
    fun `single weigh-in centers inside tight 1_5 kg range instead of 7_6 kg span`() {
        val axis = computeNiceAxisTicks(rawMin = 76.2, rawMax = 76.2, targetIntervals = 4, minStep = 0.1)

        assertEquals(0.5, axis.step, 0.0001)
        assertEquals(75.5, axis.min, 0.0001)
        assertEquals(77.0, axis.max, 0.0001)
        assertTrue(76.2 in axis.min..axis.max)
    }

    @Test
    fun `3-digit squat progression produces clean unitless integer ticks`() {
        val axis = computeNiceAxisTicks(rawMin = 105.0, rawMax = 132.5, targetIntervals = 4, minStep = 0.5)

        assertEquals(10.0, axis.step, 0.0001)
        assertEquals(100.0, axis.min, 0.0001)
        assertEquals(140.0, axis.max, 0.0001)
        assertEquals(listOf("140", "130", "120", "110", "100"), axis.ticksDescending.map { formatCompactAxisNumber(it, axis.step) })
    }

    @Test
    fun `small cardio distance uses 0_2 km steps`() {
        val axis = computeNiceAxisTicks(rawMin = 1.5, rawMax = 2.1, targetIntervals = 4, minStep = 0.1)

        assertEquals(0.2, axis.step, 0.0001)
        assertEquals(1.4, axis.min, 0.0001)
        assertEquals(2.2, axis.max, 0.0001)
    }

    @Test
    fun `adaptive bar width never exceeds slot width across 8 to 156 weeks`() {
        val plotW = 320f
        listOf(8, 14, 30, 52, 79, 156).forEach { count ->
            val slotW = plotW / count
            val barW = computeAdaptiveBarWidthPx(slotWidthPx = slotW, maxWidthPx = 28f, fillRatio = 0.66f)
            assertTrue("barW ($barW) must be > 0 for $count bars", barW > 0f)
            assertTrue("barW ($barW) must be <= slotW ($slotW) for $count bars", barW <= slotW)
            if (count >= 52) {
                assertTrue("dense barW ($barW) must leave visible separation inside slotW ($slotW)", barW < slotW)
            }
        }
    }

    @Test
    fun `O(N) 7-day moving average matches brute-force calendar window across 400 sparse and dense days`() {
        val start = LocalDate.of(2025, 6, 1)
        val metrics = (0 until 400).mapNotNull { i ->
            if (i % 5 == 0) null
            else BodyMetricEntity(
                date = start.plusDays(i.toLong()).toString(),
                weightKg = 80.0 - i * 0.015 + (i % 4) * 0.12,
            )
        }

        val fast = WorkoutAnalytics.compute7DayMovingAverage(metrics) { it.weightKg }

        assertEquals(metrics.size, fast.size)
        val parsed = metrics.map { LocalDate.parse(it.date) to it.weightKg!! }
        fast.forEachIndexed { idx, pt ->
            val windowStart = pt.date.minusDays(6)
            val expectedAvg = parsed
                .filter { (d, _) -> !d.isBefore(windowStart) && !d.isAfter(pt.date) }
                .map { it.second }
                .average()
            assertEquals("Mismatch at index $idx (${pt.date})", expectedAvg, pt.sevenDayAverage, 1e-6)
        }
    }

    @Test
    fun `monthly training series buckets 18-month history into 19 continuous months`() {
        val squat = ExerciseEntity(id = 1, name = "Squat", category = "Legs")
        val sets = listOf(
            WorkoutSetWithExercise(WorkoutSetEntity(id = 1, date = "2025-06-23", exerciseId = 1, setOrder = 1, weightKg = 100.0, reps = 8), squat),
            WorkoutSetWithExercise(WorkoutSetEntity(id = 2, date = "2026-12-22", exerciseId = 1, setOrder = 1, weightKg = 120.0, reps = 8), squat),
        )
        val monthly = WorkoutAnalytics.buildMonthlyTrainingSeries(sets, today = LocalDate.of(2026, 12, 23), daysBack = null)

        assertEquals(19, monthly.size)
        assertEquals(LocalDate.of(2025, 6, 1), monthly.first().monthStart)
        assertEquals(LocalDate.of(2026, 12, 1), monthly.last().monthStart)
        assertEquals(800.0, monthly.first().volumeKg, 0.01)
        assertEquals(0.0, monthly[1].volumeKg, 0.01)
        assertEquals(960.0, monthly.last().volumeKg, 0.01)
    }
}
