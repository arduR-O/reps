package com.cutstepssync.domain.analytics

import com.cutstepssync.data.csv.FitNotesCsv
import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.WorkoutSetEntity
import com.cutstepssync.data.db.WorkoutSetWithExercise
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

data class PrFlags(
    val isWeightPr: Boolean,
    val isRepPr: Boolean,
    val isE1rmPr: Boolean,
)

data class RegressionAlert(
    val exerciseId: Long,
    val exerciseName: String,
    val category: String,
    val prior30DayPeakE1rm: Double,
    val latestE1rm: Double,
    val dropPercent: Double,
)

data class SessionTonnageSummary(
    val totalSets: Int,
    val totalTonnageKg: Double,
    val deltaPercentVsPrevious: Double?,
    val prCount: Int,
)

data class HeatmapDayCell(
    val date: LocalDate,
    val setCount: Int,
    val intensityLevel: Int,
    val volumeKg: Double = 0.0,
)

data class RepMaxEntry(
    val repTarget: Int,
    val weightKg: Double?,
    val date: String?,
)

data class ExerciseChartSessionPoint(
    val date: LocalDate,
    val topE1rm: Double,
    val maxWeightKg: Double,
    val sessionVolumeKg: Double,
    val maxReps: Int,
    val setCount: Int,
    val totalReps: Int = 0,
    val avgWeightKg: Double = 0.0,
    val maxSetVolumeKg: Double = 0.0,
    val totalDistanceKm: Double = 0.0,
    val totalDurationSec: Int = 0,
    val paceMinPerKm: Double? = null,
    val relative1Rm: Double? = null,
    val dotsScore: Double? = null,
    val matchedBodyWeightKg: Double? = null,
)

data class RelativeStrengthSummary(
    val latestRelative1Rm: Double,
    val latestDots: Double,
    val latestBodyWeightKg: Double,
    val relativeDeltaRatio: Double?,
    val bodyWeightDeltaKg: Double?,
)

enum class BreakdownMetric(val label: String) {
    SETS("Sets"),
    VOLUME("Volume"),
    REPS("Reps"),
    WORKOUTS("Workouts"),
}

enum class PrFilterType(val label: String) {
    ALL("All"),
    E1RM("Est. 1RM"),
    WEIGHT("Weight"),
    REPS("Reps"),
}

data class StatsOverviewSummary(
    val workouts: Int,
    val totalSets: Int,
    val totalReps: Int,
    val totalVolumeKg: Double,
    val avgSetsPerWorkout: Double,
    val avgVolumePerWorkoutKg: Double,
    val prCount: Int,
    val e1rmPrCount: Int,
    val repOrWeightPrCount: Int,
    val activeWeeklyStreak: Int,
)

data class WeeklyTrainingPoint(
    val weekStart: LocalDate,
    val workouts: Int,
    val sets: Int,
    val volumeKg: Double,
    val avgRepsPerSet: Double,
)

data class MonthlyTrainingPoint(
    val monthStart: LocalDate,
    val workouts: Int,
    val sets: Int,
    val volumeKg: Double,
    val avgRepsPerSet: Double,
)

data class MuscleBreakdownRow(
    val category: String,
    val sets: Int,
    val volumeKg: Double,
    val reps: Int,
    val workouts: Int,
    val sharePercent: Double,
)

data class TopExerciseBreakdownRow(
    val exercise: ExerciseEntity,
    val sets: Int,
    val volumeKg: Double,
    val reps: Int,
    val workouts: Int,
    val bestE1rmKg: Double,
)

data class DayOfWeekCount(
    val dayOfWeek: DayOfWeek,
    val shortLabel: String,
    val workoutCount: Int,
    val setCount: Int,
)

data class RepRangeBucket(
    val label: String,
    val shortLabel: String,
    val setCount: Int,
    val sharePercent: Double,
)

data class PrLedgerEntry(
    val set: WorkoutSetEntity,
    val exercise: ExerciseEntity,
    val prType: PrFilterType,
    val recordValueLabel: String,
    val deltaLabel: String,
    val e1rmKg: Double?,
)

data class ExerciseDirectoryItem(
    val exercise: ExerciseEntity,
    val sessionCount: Int,
    val totalSets: Int,
    val bestE1rmKg: Double,
    val bestWeightKg: Double,
    val lastDate: String?,
)

data class ExerciseLifetimeStats(
    val sessions: Int,
    val totalSets: Int,
    val totalReps: Int,
    val lifetimeVolumeKg: Double,
    val avgSessionsPerWeek: Double,
    val bestE1rmKg: Double,
    val bestWeightKg: Double,
    val bestSetVolumeKg: Double,
    val bestSetLabel: String? = null,
    val totalDistanceKm: Double,
    val totalDurationSec: Int,
)

data class ChartPeriodDelta(
    val absoluteDelta: Double,
    val percentDelta: Double?,
    val bestValue: Double,
    val minValue: Double,
    val avgValue: Double,
    val latestValue: Double,
)

data class MovingAveragePoint(
    val date: LocalDate,
    val rawValue: Double,
    val sevenDayAverage: Double,
)

data class PlateBreakdown(
    val targetWeightKg: Double,
    val barWeightKg: Double,
    val platesPerSide: List<Double>,
    val remainderKg: Double,
)

data class BeatLastCue(
    val lastSummary: String,
    val nextTarget: String,
    val alreadyBeatenToday: Boolean,
)

data class WarmupSetStep(
    val label: String,
    val weightKg: Double,
    val reps: Int,
)

data class ParsedQuickSet(
    val weightKg: Double?,
    val reps: Int,
)

data class CutBlockIntelligence(
    val windowLabel: String,
    val weightDeltaKg: Double?,
    val weeklyRateKg: Double?,
    val avgSleepHours: Double?,
    val avgCaloriesKcal: Int?,
    val avgProteinGrams: Double?,
    val retainedLiftsCount: Int,
    val evaluatedLiftsCount: Int,
    val avgRelStrengthPctDelta: Double?,
    val sleepPerformanceNote: String?,
    val fatigueNote: String?,
)

object WorkoutAnalytics {
    private val STANDARD_KG_PLATES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

    /** Epley estimated 1RM: `weight * (1 + reps / 30)` for `reps > 1`, else `weight`. */
    fun estimate1Rm(weightKg: Double, reps: Int): Double {
        if (weightKg <= 0.0 || reps <= 0) return 0.0
        return if (reps == 1) weightKg else weightKg * (1.0 + reps / 30.0)
    }

    /**
     * Bodyweight-normalized IPF Open DOTS score for a single lift or total (`kg`).
     * Clamps bodyweight into `[40, 210]` kg to keep the 4th-order polynomial strictly bounded.
     */
    fun calculateDotsScore(liftedKg: Double, bodyWeightKg: Double): Double {
        if (!liftedKg.isFinite() || liftedKg <= 0.0 || !bodyWeightKg.isFinite() || bodyWeightKg <= 0.0) return 0.0
        val bw = bodyWeightKg.coerceIn(40.0, 210.0)
        val a = -0.0000010930
        val b = 0.0007391293
        val c = -0.1918759221
        val d = 24.0900756
        val e = -307.75076
        val denom = (((a * bw + b) * bw + c) * bw + d) * bw + e
        if (denom <= 1.0) return 0.0
        return liftedKg * (500.0 / denom)
    }

    /**
     * Matches the nearest logged bodyweight (`kg`) for a session date (preferring the latest
     * weigh-in on or before [date] within [maxGapDays], or the nearest subsequent weigh-in within
     * [maxGapDays] if none preceded it).
     */
    fun matchBodyWeightKg(
        date: LocalDate,
        sortedBodyWeights: List<Pair<LocalDate, Double>>,
        maxGapDays: Long = 21L,
    ): Double? {
        if (sortedBodyWeights.isEmpty()) return null
        var lo = 0
        var hi = sortedBodyWeights.lastIndex
        var prevIdx = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (!sortedBodyWeights[mid].first.isAfter(date)) {
                prevIdx = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        val prev = sortedBodyWeights.getOrNull(prevIdx)
        if (prev != null) {
            val gap = java.time.temporal.ChronoUnit.DAYS.between(prev.first, date)
            if (gap <= maxGapDays) return prev.second
        }
        val next = sortedBodyWeights.getOrNull(prevIdx + 1)
        if (next != null) {
            val gap = java.time.temporal.ChronoUnit.DAYS.between(date, next.first)
            if (gap <= maxGapDays) return next.second
        }
        return null
    }

    /** Summarizes relative strength (1RM / BW & DOTS) and cut-phase bodyweight delta across a series. */
    fun buildRelativeStrengthSummary(
        points: List<ExerciseChartSessionPoint>,
    ): RelativeStrengthSummary? {
        val valid = points.filter { it.relative1Rm != null && it.dotsScore != null && it.matchedBodyWeightKg != null }
        val latest = valid.lastOrNull() ?: return null
        val first = valid.firstOrNull()
        val relDelta = if (valid.size >= 2 && first != null) {
            latest.relative1Rm!! - first.relative1Rm!!
        } else {
            null
        }
        val bwDelta = if (valid.size >= 2 && first != null) {
            latest.matchedBodyWeightKg!! - first.matchedBodyWeightKg!!
        } else {
            null
        }
        return RelativeStrengthSummary(
            latestRelative1Rm = latest.relative1Rm!!,
            latestDots = latest.dotsScore!!,
            latestBodyWeightKg = latest.matchedBodyWeightKg!!,
            relativeDeltaRatio = relDelta,
            bodyWeightDeltaKg = bwDelta,
        )
    }

    /**
     * Recalculate Weight PR, Rep PR at Weight, and Est. 1RM PR flags across an exercise's
     * full chronological history. The initial baseline set does not false-alarm as a PR;
     * every subsequent set that strictly improves a prior record is flagged.
     */
    fun recalculatePrFlags(sets: List<WorkoutSetEntity>): List<WorkoutSetEntity> {
        val ordered = sets.sortedWith(
            compareBy<WorkoutSetEntity>({ it.date }, { it.setOrder }, { it.timestamp }, { it.id }),
        )

        var bestWeight = 0.0
        var hasWeightBaseline = false
        var bestE1rm = 0.0
        var hasE1rmBaseline = false
        val bestRepsByWeightBucket = mutableMapOf<Int, Int>()
        var bestDistanceMeters = 0.0
        var hasDistanceBaseline = false
        var bestDurationSec = 0
        var hasDurationBaseline = false

        return ordered.map { set ->
            val weight = set.weightKg ?: 0.0
            val reps = set.reps ?: 0
            val distance = set.distance?.takeIf { it.isFinite() && it > 0.0 }
            val duration = set.durationSec?.takeIf { it > 0 }

            val weightPr: Boolean
            val e1rmPr: Boolean
            val repPr: Boolean

            if (reps > 0 && weight > 0.0) {
                weightPr = hasWeightBaseline && weight > bestWeight + 0.001
                if (!hasWeightBaseline || weight > bestWeight + 0.001) {
                    bestWeight = weight
                    hasWeightBaseline = true
                }

                val e1rm = estimate1Rm(weight, reps)
                e1rmPr = hasE1rmBaseline && e1rm > bestE1rm + 0.05
                if (!hasE1rmBaseline || e1rm > bestE1rm + 0.05) {
                    bestE1rm = e1rm
                    hasE1rmBaseline = true
                }

                val bucket = (weight * 100.0).roundToInt()
                val prevReps = bestRepsByWeightBucket[bucket]
                repPr = prevReps != null && reps > prevReps
                if (prevReps == null || reps > prevReps) {
                    bestRepsByWeightBucket[bucket] = reps
                }
            } else if (reps > 0 && (set.weightKg == null || set.weightKg == 0.0)) {
                // Bodyweight exercise (0.0 kg or null): track Rep PR only.
                weightPr = false
                e1rmPr = false
                val prevReps = bestRepsByWeightBucket[0]
                repPr = prevReps != null && reps > prevReps
                if (prevReps == null || reps > prevReps) {
                    bestRepsByWeightBucket[0] = reps
                }
            } else if (distance != null || duration != null) {
                // Cardio / timed exercise: track Distance PR in isWeightPr and Duration PR in isRepPr.
                val distMeters = distance?.let {
                    when (set.distanceUnit?.trim()?.lowercase(Locale.ROOT)) {
                        "km" -> it * 1000.0
                        "mi" -> it * 1609.344
                        "ft" -> it * 0.3048
                        "yd" -> it * 0.9144
                        else -> it
                    }
                }
                weightPr = distMeters != null && hasDistanceBaseline && distMeters > bestDistanceMeters + 1.0
                if (distMeters != null && (!hasDistanceBaseline || distMeters > bestDistanceMeters + 1.0)) {
                    bestDistanceMeters = distMeters
                    hasDistanceBaseline = true
                }
                repPr = duration != null && hasDurationBaseline && duration > bestDurationSec
                if (duration != null && (!hasDurationBaseline || duration > bestDurationSec)) {
                    bestDurationSec = duration
                    hasDurationBaseline = true
                }
                e1rmPr = false
            } else {
                weightPr = false
                e1rmPr = false
                repPr = false
            }

            set.copy(
                isWeightPr = weightPr,
                isRepPr = repPr,
                isE1rmPr = e1rmPr,
            )
        }
    }

    /**
     * Cut-safe regression tripwire: flags an exercise when its top-set Est. 1RM drops meaningfully
     * (>= 2% or >= 1 kg) below its prior 30-day peak for 2 consecutive recent sessions.
     */
    fun detectRegression(
        exercise: ExerciseEntity,
        setsForExercise: List<WorkoutSetEntity>,
        referenceToday: LocalDate? = null,
    ): RegressionAlert? {
        if (exercise.type == ExerciseType.BODYWEIGHT_REPS ||
            exercise.type == ExerciseType.TIME ||
            exercise.type == ExerciseType.DISTANCE_TIME
        ) {
            return null
        }
        val sessions = setsForExercise
            .filter { (it.weightKg ?: 0.0) > 0.0 && (it.reps ?: 0) > 0 }
            .groupBy { it.date }
            .mapNotNull { (dateStr, daySets) ->
                val date = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: return@mapNotNull null
                val topE1rm = daySets.maxOf { estimate1Rm(it.weightKg ?: 0.0, it.reps ?: 0) }
                date to topE1rm
            }
            .sortedBy { it.first }

        if (sessions.size < 3) return null

        val prevSession = sessions[sessions.size - 2]
        val latestSession = sessions.last()
        // Stale lifts not trained in the past 30 days should not stay flagged forever.
        if (referenceToday != null && latestSession.first.isBefore(referenceToday.minusDays(30))) {
            return null
        }
        val windowStart = prevSession.first.minusDays(30)

        val prior30dPeak = sessions
            .filter { (date, _) -> !date.isBefore(windowStart) && date.isBefore(prevSession.first) }
            .maxOfOrNull { it.second }
            ?: return null

        val minMeaningfulDrop = maxOf(1.0, prior30dPeak * 0.02)
        val droppedPrev = prevSession.second <= prior30dPeak - minMeaningfulDrop
        val droppedLatest = latestSession.second <= prior30dPeak - minMeaningfulDrop
        if (!droppedPrev || !droppedLatest) return null

        val dropPercent = ((prior30dPeak - latestSession.second) / prior30dPeak) * 100.0
        return RegressionAlert(
            exerciseId = exercise.id,
            exerciseName = exercise.name,
            category = exercise.category,
            prior30DayPeakE1rm = prior30dPeak,
            latestE1rm = latestSession.second,
            dropPercent = dropPercent,
        )
    }

    /** Compute session tonnage, PR count, and `% delta` against the previous matching session. */
    fun summarizeSession(
        date: String,
        allSets: List<WorkoutSetWithExercise>,
    ): SessionTonnageSummary {
        val todaySets = allSets.filter { it.set.date == date }
        val todayTonnage = todaySets.sumOf { (it.set.weightKg ?: 0.0) * (it.set.reps ?: 0) }
        // Match Stats -> PRs per-session deduplication (1 PR record per exercise per session).
        val todayPrCount = todaySets
            .filter { it.set.isWeightPr || it.set.isRepPr || it.set.isE1rmPr }
            .map { it.set.exerciseId }
            .distinct()
            .size
        val todayExerciseIds = todaySets.map { it.set.exerciseId }.toSet()

        if (todayExerciseIds.isEmpty()) {
            return SessionTonnageSummary(0, 0.0, null, 0)
        }

        val priorByDate = allSets
            .filter { it.set.date < date }
            .groupBy { it.set.date }

        val previousMatchingDate = priorByDate.entries
            .filter { (_, sets) -> sets.any { it.set.exerciseId in todayExerciseIds } }
            .maxByOrNull { it.key }
            ?.key

        val deltaPercent = previousMatchingDate?.let { prevDate ->
            val prevTonnage = priorByDate[prevDate]
                .orEmpty()
                .sumOf { (it.set.weightKg ?: 0.0) * (it.set.reps ?: 0) }
            if (prevTonnage > 0.0 && todayTonnage > 0.0) {
                ((todayTonnage - prevTonnage) / prevTonnage) * 100.0
            } else {
                null
            }
        }

        return SessionTonnageSummary(
            totalSets = todaySets.size,
            totalTonnageKg = todayTonnage,
            deltaPercentVsPrevious = deltaPercent,
            prCount = todayPrCount,
        )
    }

    /** Count working sets per muscle group over the trailing 7 days ending on [today]. */
    fun weeklyVolumeByMuscleGroup(
        allSets: List<WorkoutSetWithExercise>,
        today: LocalDate,
    ): List<Pair<String, Int>> {
        val cutoff = today.minusDays(6).toString()
        val endStr = today.toString()
        return allSets
            .filter { it.set.date >= cutoff && it.set.date <= endStr }
            .groupingBy { it.exercise.category }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }
    }

    /** Count consecutive calendar weeks (ending this week or last week) with at least one session. */
    fun activeWeeklyStreak(
        allSets: List<WorkoutSetWithExercise>,
        today: LocalDate,
    ): Int {
        val sessionWeeks = allSets
            .asSequence()
            .map { it.set.date }
            .distinct()
            .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            .map { it.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
            .toSet()
        if (sessionWeeks.isEmpty()) return 0

        val thisWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        var cursor = when {
            thisWeek in sessionWeeks -> thisWeek
            thisWeek.minusWeeks(1) in sessionWeeks -> thisWeek.minusWeeks(1)
            else -> return 0
        }
        var streak = 0
        while (cursor in sessionWeeks) {
            streak++
            cursor = cursor.minusWeeks(1)
        }
        return streak
    }

    /** Build a 16-week (112-day) column-major heatmap grid ending on the current week's Sunday. */
    fun build16WeekHeatmap(
        allSets: List<WorkoutSetWithExercise>,
        today: LocalDate,
    ): List<HeatmapDayCell> {
        val setsByDate = allSets.groupBy { it.set.date }
        val endSunday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        val startDate = endSunday.minusDays(16L * 7L - 1L)
        return (0 until 16 * 7).map { offset ->
            val date = startDate.plusDays(offset.toLong())
            val dayItems = setsByDate[date.toString()].orEmpty()
            val count = dayItems.size
            val volume = dayItems.sumOf { (it.set.weightKg ?: 0.0) * (it.set.reps ?: 0) }
            val level = when {
                count <= 0 -> 0
                count <= 8 -> 1
                count <= 16 -> 2
                else -> 3
            }
            HeatmapDayCell(date = date, setCount = count, intensityLevel = level, volumeKg = volume)
        }
    }

    /** Compute per-session chart telemetry points (strength, relative strength, and cardio) for one exercise. */
    fun buildExerciseSessionPoints(
        setsForExercise: List<WorkoutSetEntity>,
        bodyMetrics: List<BodyMetricEntity> = emptyList(),
    ): List<ExerciseChartSessionPoint> {
        val sortedBodyWeights = bodyMetrics
            .mapNotNull { m ->
                val w = m.weightKg?.takeIf { it.isFinite() && it > 20.0 } ?: return@mapNotNull null
                val d = runCatching { LocalDate.parse(m.date) }.getOrNull() ?: return@mapNotNull null
                d to w
            }
            .sortedBy { it.first }

        return setsForExercise
            .groupBy { it.date }
            .mapNotNull { (dateStr, daySets) ->
                val date = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: return@mapNotNull null
                val topE1rm = daySets.maxOfOrNull { estimate1Rm(it.weightKg ?: 0.0, it.reps ?: 0) } ?: 0.0
                val maxWeight = daySets.maxOfOrNull { it.weightKg ?: 0.0 } ?: 0.0
                val volume = daySets.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }
                val maxReps = daySets.maxOfOrNull { it.reps ?: 0 } ?: 0
                val totalReps = daySets.sumOf { it.reps ?: 0 }
                val weightedSets = daySets.filter { (it.weightKg ?: 0.0) > 0.0 }
                val avgWeight = if (weightedSets.isNotEmpty()) {
                    weightedSets.sumOf { it.weightKg ?: 0.0 } / weightedSets.size
                } else {
                    0.0
                }
                val maxSetVol = daySets.maxOfOrNull { (it.weightKg ?: 0.0) * (it.reps ?: 0) } ?: 0.0
                val totalDistKm = daySets.sumOf { distanceToKm(it.distance, it.distanceUnit) }
                val totalDurationSec = daySets.sumOf { it.durationSec ?: 0 }
                val paceMinPerKm = if (totalDistKm >= 0.05 && totalDurationSec > 0) {
                    (totalDurationSec / 60.0) / totalDistKm
                } else {
                    null
                }
                val matchedBw = if (topE1rm > 0.0) matchBodyWeightKg(date, sortedBodyWeights) else null
                val rel1Rm = if (topE1rm > 0.0 && matchedBw != null && matchedBw > 20.0) topE1rm / matchedBw else null
                val dots = if (topE1rm > 0.0 && matchedBw != null && matchedBw > 20.0) {
                    calculateDotsScore(topE1rm, matchedBw)
                } else {
                    null
                }
                ExerciseChartSessionPoint(
                    date = date,
                    topE1rm = topE1rm,
                    maxWeightKg = maxWeight,
                    sessionVolumeKg = volume,
                    maxReps = maxReps,
                    setCount = daySets.size,
                    totalReps = totalReps,
                    avgWeightKg = avgWeight,
                    maxSetVolumeKg = maxSetVol,
                    totalDistanceKm = totalDistKm,
                    totalDurationSec = totalDurationSec,
                    paceMinPerKm = paceMinPerKm,
                    relative1Rm = rel1Rm,
                    dotsScore = dots,
                    matchedBodyWeightKg = matchedBw,
                )
            }
            .sortedBy { it.date }
    }

    /** Filter sets to those on or after `today.minusDays(daysBack - 1)` when [daysBack] is non-null. */
    fun filterSetsByTimeframe(
        allSets: List<WorkoutSetWithExercise>,
        today: LocalDate,
        daysBack: Long?,
    ): List<WorkoutSetWithExercise> {
        if (daysBack == null) return allSets
        val cutoff = today.minusDays((daysBack - 1).coerceAtLeast(0)).toString()
        val end = today.toString()
        return allSets.filter { it.set.date >= cutoff && it.set.date <= end }
    }

    /** Compute headline overview KPIs for the selected timeframe. */
    fun buildOverviewSummary(
        allSets: List<WorkoutSetWithExercise>,
        today: LocalDate,
        daysBack: Long?,
    ): StatsOverviewSummary {
        val scoped = filterSetsByTimeframe(allSets, today, daysBack)
        val workouts = scoped.map { it.set.date }.distinct().size
        val totalSets = scoped.size
        val totalReps = scoped.sumOf { it.set.reps ?: 0 }
        val totalVolume = scoped.sumOf { (it.set.weightKg ?: 0.0) * (it.set.reps ?: 0) }
        val prLedger = buildPrLedger(allSets, today, daysBack)
        val e1rmPrs = prLedger.count { it.prType == PrFilterType.E1RM }
        return StatsOverviewSummary(
            workouts = workouts,
            totalSets = totalSets,
            totalReps = totalReps,
            totalVolumeKg = totalVolume,
            avgSetsPerWorkout = if (workouts > 0) totalSets.toDouble() / workouts else 0.0,
            avgVolumePerWorkoutKg = if (workouts > 0) totalVolume / workouts else 0.0,
            prCount = prLedger.size,
            e1rmPrCount = e1rmPrs,
            repOrWeightPrCount = prLedger.size - e1rmPrs,
            activeWeeklyStreak = activeWeeklyStreak(allSets, today),
        )
    }

    /**
     * Build continuous weekly training buckets (Monday start) anchored to the user's earliest
     * logged week (avoiding blank pre-history lead-in) and capped to the most recent 156 weeks.
     */
    fun buildWeeklyTrainingSeries(
        allSets: List<WorkoutSetWithExercise>,
        today: LocalDate,
        daysBack: Long?,
    ): List<WeeklyTrainingPoint> {
        val scoped = filterSetsByTimeframe(allSets, today, daysBack)
        if (scoped.isEmpty()) return emptyList()

        val currentWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val dateToWeek = HashMap<String, LocalDate>()
        fun weekFor(dateStr: String): LocalDate? = dateToWeek.getOrPut(dateStr) {
            runCatching { LocalDate.parse(dateStr) }
                .getOrNull()
                ?.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                ?: return null
        }

        val earliestDataWeek = scoped
            .mapNotNull { weekFor(it.set.date) }
            .minOrNull()
            ?: currentWeek
        val allTimeEarliestWeek = allSets
            .asSequence()
            .map { it.set.date }
            .distinct()
            .mapNotNull { weekFor(it) }
            .minOrNull()
            ?: earliestDataWeek

        val rawWindowStart = when {
            daysBack == null -> earliestDataWeek
            else -> today.minusDays((daysBack - 1).coerceAtLeast(0))
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        }
        val cappedStart = maxOf(rawWindowStart, allTimeEarliestWeek, currentWeek.minusWeeks(155))
        val startWeek = minOf(cappedStart, currentWeek)

        val byWeek = scoped.groupBy { item -> weekFor(item.set.date) }

        val points = mutableListOf<WeeklyTrainingPoint>()
        var cursor = startWeek
        var guard = 0
        while (!cursor.isAfter(currentWeek) && guard < 156) {
            val items = byWeek[cursor].orEmpty()
            val workouts = items.map { it.set.date }.distinct().size
            val sets = items.size
            val volume = items.sumOf { (it.set.weightKg ?: 0.0) * (it.set.reps ?: 0) }
            val repSets = items.mapNotNull { it.set.reps?.takeIf { r -> r > 0 } }
            val avgReps = if (repSets.isNotEmpty()) repSets.average() else 0.0
            points.add(
                WeeklyTrainingPoint(
                    weekStart = cursor,
                    workouts = workouts,
                    sets = sets,
                    volumeKg = volume,
                    avgRepsPerSet = avgReps,
                ),
            )
            cursor = cursor.plusWeeks(1)
            guard++
        }
        return points
    }

    /**
     * Build continuous monthly training buckets (1st of month) for long timeframes (> 26 weeks)
     * so multi-year histories remain readable and tappable without sliver compression.
     */
    fun buildMonthlyTrainingSeries(
        allSets: List<WorkoutSetWithExercise>,
        today: LocalDate,
        daysBack: Long?,
    ): List<MonthlyTrainingPoint> {
        val scoped = filterSetsByTimeframe(allSets, today, daysBack)
        if (scoped.isEmpty()) return emptyList()

        val currentMonth = today.withDayOfMonth(1)
        val dateToMonth = HashMap<String, LocalDate?>()
        fun monthFor(dateStr: String): LocalDate? = dateToMonth.getOrPut(dateStr) {
            runCatching { LocalDate.parse(dateStr).withDayOfMonth(1) }.getOrNull()
        }

        val earliestDataMonth = scoped.mapNotNull { monthFor(it.set.date) }.minOrNull() ?: currentMonth
        val allTimeEarliestMonth = allSets
            .asSequence()
            .map { it.set.date }
            .distinct()
            .mapNotNull { monthFor(it) }
            .minOrNull()
            ?: earliestDataMonth

        val rawWindowStart = when {
            daysBack == null -> earliestDataMonth
            else -> today.minusDays((daysBack - 1).coerceAtLeast(0)).withDayOfMonth(1)
        }
        val cappedStart = maxOf(rawWindowStart, allTimeEarliestMonth, currentMonth.minusMonths(35))
        val startMonth = minOf(cappedStart, currentMonth)

        val byMonth = scoped.groupBy { item -> monthFor(item.set.date) }
        val points = mutableListOf<MonthlyTrainingPoint>()
        var cursor = startMonth
        var guard = 0
        while (!cursor.isAfter(currentMonth) && guard < 36) {
            val items = byMonth[cursor].orEmpty()
            val workouts = items.map { it.set.date }.distinct().size
            val sets = items.size
            val volume = items.sumOf { (it.set.weightKg ?: 0.0) * (it.set.reps ?: 0) }
            val repSets = items.mapNotNull { it.set.reps?.takeIf { r -> r > 0 } }
            val avgReps = if (repSets.isNotEmpty()) repSets.average() else 0.0
            points.add(
                MonthlyTrainingPoint(
                    monthStart = cursor,
                    workouts = workouts,
                    sets = sets,
                    volumeKg = volume,
                    avgRepsPerSet = avgReps,
                ),
            )
            cursor = cursor.plusMonths(1)
            guard++
        }
        return points
    }

    /** Compute muscle-group split sorted by [metric] with exact `%` share of total. */
    fun buildMuscleBreakdown(
        allSets: List<WorkoutSetWithExercise>,
        today: LocalDate,
        daysBack: Long?,
        metric: BreakdownMetric,
    ): List<MuscleBreakdownRow> {
        val scoped = filterSetsByTimeframe(allSets, today, daysBack)
        if (scoped.isEmpty()) return emptyList()

        val raw = scoped.groupBy { it.exercise.category.ifBlank { "Other" } }.map { (cat, items) ->
            MuscleBreakdownRow(
                category = cat,
                sets = items.size,
                volumeKg = items.sumOf { (it.set.weightKg ?: 0.0) * (it.set.reps ?: 0) },
                reps = items.sumOf { it.set.reps ?: 0 },
                workouts = items.map { it.set.date }.distinct().size,
                sharePercent = 0.0,
            )
        }
        val totalMetric = raw.sumOf { row ->
            when (metric) {
                BreakdownMetric.SETS -> row.sets.toDouble()
                BreakdownMetric.VOLUME -> row.volumeKg
                BreakdownMetric.REPS -> row.reps.toDouble()
                BreakdownMetric.WORKOUTS -> row.workouts.toDouble()
            }
        }.coerceAtLeast(0.001)

        return raw.map { row ->
            val value = when (metric) {
                BreakdownMetric.SETS -> row.sets.toDouble()
                BreakdownMetric.VOLUME -> row.volumeKg
                BreakdownMetric.REPS -> row.reps.toDouble()
                BreakdownMetric.WORKOUTS -> row.workouts.toDouble()
            }
            row.copy(sharePercent = (value / totalMetric) * 100.0)
        }.sortedByDescending { row ->
            when (metric) {
                BreakdownMetric.SETS -> row.sets.toDouble()
                BreakdownMetric.VOLUME -> row.volumeKg
                BreakdownMetric.REPS -> row.reps.toDouble()
                BreakdownMetric.WORKOUTS -> row.workouts.toDouble()
            }
        }
    }

    /** Canonical muscle-group bucket used by the anatomical heatmap & Breakdown filter. */
    fun normalizeMuscleRegion(category: String): String = when (category.trim().lowercase()) {
        "chest", "pectorals" -> "Chest"
        "back", "lats", "traps" -> "Back"
        "shoulders", "delts", "deltoids" -> "Shoulders"
        "biceps", "forearms", "arms" -> "Biceps"
        "triceps" -> "Triceps"
        "legs", "quads", "hamstrings", "glutes", "calves", "lower body" -> "Legs"
        "abs", "core" -> "Abs"
        else -> category.trim()
    }

    /** Rank exercises in the selected timeframe (optionally filtered to one muscle group). */
    fun buildTopExercisesBreakdown(
        allSets: List<WorkoutSetWithExercise>,
        today: LocalDate,
        daysBack: Long?,
        metric: BreakdownMetric,
        categoryFilter: String? = null,
    ): List<TopExerciseBreakdownRow> {
        val normalizedFilter = categoryFilter?.let(::normalizeMuscleRegion)
        val scoped = filterSetsByTimeframe(allSets, today, daysBack).let { list ->
            if (normalizedFilter == null) list
            else list.filter {
                it.exercise.category.equals(categoryFilter, ignoreCase = true) ||
                    normalizeMuscleRegion(it.exercise.category).equals(normalizedFilter, ignoreCase = true)
            }
        }
        if (scoped.isEmpty()) return emptyList()

        return scoped.groupBy { it.exercise.id }.values.map { items ->
            val ex = items.first().exercise
            TopExerciseBreakdownRow(
                exercise = ex,
                sets = items.size,
                volumeKg = items.sumOf { (it.set.weightKg ?: 0.0) * (it.set.reps ?: 0) },
                reps = items.sumOf { it.set.reps ?: 0 },
                workouts = items.map { it.set.date }.distinct().size,
                bestE1rmKg = items.maxOfOrNull { estimate1Rm(it.set.weightKg ?: 0.0, it.set.reps ?: 0) } ?: 0.0,
            )
        }.sortedByDescending { row ->
            when (metric) {
                BreakdownMetric.SETS -> row.sets.toDouble()
                BreakdownMetric.VOLUME -> row.volumeKg
                BreakdownMetric.REPS -> row.reps.toDouble()
                BreakdownMetric.WORKOUTS -> row.workouts.toDouble()
            }
        }
    }

    /** Compute workout and set counts across Monday–Sunday for the selected timeframe. */
    fun buildDayOfWeekDistribution(
        allSets: List<WorkoutSetWithExercise>,
        today: LocalDate,
        daysBack: Long?,
    ): List<DayOfWeekCount> {
        val scoped = filterSetsByTimeframe(allSets, today, daysBack)
        val dowCache = HashMap<String, DayOfWeek?>()
        val byDay = scoped.groupBy { item ->
            dowCache.getOrPut(item.set.date) {
                runCatching { LocalDate.parse(item.set.date).dayOfWeek }.getOrNull()
            }
        }
        val labels = mapOf(
            DayOfWeek.MONDAY to "Mon",
            DayOfWeek.TUESDAY to "Tue",
            DayOfWeek.WEDNESDAY to "Wed",
            DayOfWeek.THURSDAY to "Thu",
            DayOfWeek.FRIDAY to "Fri",
            DayOfWeek.SATURDAY to "Sat",
            DayOfWeek.SUNDAY to "Sun",
        )
        return DayOfWeek.entries.map { dow ->
            val items = byDay[dow].orEmpty()
            DayOfWeekCount(
                dayOfWeek = dow,
                shortLabel = labels.getValue(dow),
                workoutCount = items.map { it.set.date }.distinct().size,
                setCount = items.size,
            )
        }
    }

    /** Compute rep-range distribution across 1–5 (Strength), 6–10 (Hypertrophy), and 11+ (Endurance). */
    fun buildRepRangeDistribution(
        allSets: List<WorkoutSetWithExercise>,
        today: LocalDate,
        daysBack: Long?,
    ): List<RepRangeBucket> {
        val scoped = filterSetsByTimeframe(allSets, today, daysBack)
            .mapNotNull { it.set.reps?.takeIf { r -> r > 0 } }
        val total = scoped.size.coerceAtLeast(1)
        val low = scoped.count { it in 1..5 }
        val mid = scoped.count { it in 6..10 }
        val high = scoped.count { it >= 11 }
        return listOf(
            RepRangeBucket("1–5 Strength", "1–5", low, if (scoped.isEmpty()) 0.0 else (low * 100.0) / total),
            RepRangeBucket("6–10 Hypertrophy", "6–10", mid, if (scoped.isEmpty()) 0.0 else (mid * 100.0) / total),
            RepRangeBucket("11+ Endurance", "11+", high, if (scoped.isEmpty()) 0.0 else (high * 100.0) / total),
        )
    }

    /**
     * Build a reverse-chronological PR ledger deduplicated to at most one winning PR per
     * `(exercise, prType, session date)`, computing true session-over-session deltas against
     * the prior all-time record before that workout date and surfacing the achieved record value.
     */
    fun buildPrLedger(
        allSets: List<WorkoutSetWithExercise>,
        today: LocalDate,
        daysBack: Long? = null,
        categoryFilter: String? = null,
        typeFilter: PrFilterType = PrFilterType.ALL,
    ): List<PrLedgerEntry> {
        val cutoff = daysBack?.let { today.minusDays((it - 1).coerceAtLeast(0)).toString() }
        val endStr = today.toString()
        val entries = mutableListOf<PrLedgerEntry>()

        allSets.groupBy { it.exercise.id }.values.forEach { items ->
            val byDate = items
                .sortedWith(
                    compareBy<WorkoutSetWithExercise>({ it.set.date }, { it.set.setOrder }, { it.set.timestamp }, { it.set.id }),
                )
                .groupBy { it.set.date }

            var priorBestWeight = 0.0
            var priorBestE1rm = 0.0
            val priorBestRepsByBucket = mutableMapOf<Int, Int>()

            byDate.forEach { (date, dayItems) ->
                val inRange = (cutoff == null || (date >= cutoff && date <= endStr))
                val catOk = categoryFilter == null ||
                    dayItems.first().exercise.category.equals(categoryFilter, ignoreCase = true)

                if (inRange && catOk) {
                    val prItems = dayItems.filter { it.set.isE1rmPr || it.set.isWeightPr || it.set.isRepPr }
                    if (prItems.isNotEmpty()) {
                        val bestE1rmItem = prItems
                            .filter { it.set.isE1rmPr && (it.set.weightKg ?: 0.0) > 0.0 && (it.set.reps ?: 0) > 0 }
                            .maxByOrNull { estimate1Rm(it.set.weightKg ?: 0.0, it.set.reps ?: 0) }
                        val bestWeightItem = prItems
                            .filter { it.set.isWeightPr && (it.set.weightKg ?: 0.0) > 0.0 }
                            .maxByOrNull { it.set.weightKg ?: 0.0 }
                        val bestRepItem = prItems
                            .filter { it.set.isRepPr && (it.set.reps ?: 0) > 0 }
                            .maxWithOrNull(compareBy<WorkoutSetWithExercise>({ it.set.weightKg ?: 0.0 }, { it.set.reps ?: 0 }))

                        val chosen: Pair<PrFilterType, WorkoutSetWithExercise>? = when (typeFilter) {
                            PrFilterType.E1RM -> bestE1rmItem?.let { PrFilterType.E1RM to it }
                            PrFilterType.WEIGHT -> bestWeightItem?.let { PrFilterType.WEIGHT to it }
                            PrFilterType.REPS -> bestRepItem?.let { PrFilterType.REPS to it }
                            PrFilterType.ALL -> when {
                                bestE1rmItem != null -> PrFilterType.E1RM to bestE1rmItem
                                bestWeightItem != null -> PrFilterType.WEIGHT to bestWeightItem
                                bestRepItem != null -> PrFilterType.REPS to bestRepItem
                                else -> null
                            }
                        }

                        if (chosen != null) {
                            val (effectiveType, item) = chosen
                            val s = item.set
                            val w = s.weightKg ?: 0.0
                            val r = s.reps ?: 0
                            val e1rm = if (w > 0.0 && r > 0) estimate1Rm(w, r) else 0.0
                            val bucket = if (w > 0.0) (w * 100.0).roundToInt() else 0

                            val recordValueLabel = when (effectiveType) {
                                PrFilterType.E1RM -> "${String.format(Locale.US, "%.1f", e1rm)} kg"
                                PrFilterType.WEIGHT -> "${formatNum(w)} kg"
                                PrFilterType.REPS -> "$r reps"
                                PrFilterType.ALL -> ""
                            }
                            val deltaLabel = when (effectiveType) {
                                PrFilterType.E1RM -> if (priorBestE1rm > 0.0 && e1rm > priorBestE1rm) {
                                    val displayDelta = ((e1rm * 10.0).roundToInt() - (priorBestE1rm * 10.0).roundToInt()) / 10.0
                                    "+${String.format(Locale.US, "%.1f", displayDelta.coerceAtLeast(0.1))} kg"
                                } else {
                                    "First record"
                                }
                                PrFilterType.WEIGHT -> if (priorBestWeight > 0.0 && w > priorBestWeight) {
                                    "+${formatNum(w - priorBestWeight)} kg"
                                } else {
                                    "First record"
                                }
                                PrFilterType.REPS -> {
                                    val prevR = priorBestRepsByBucket[bucket]
                                    if (prevR != null && r > prevR) {
                                        val diff = r - prevR
                                        "+$diff ${if (diff == 1) "rep" else "reps"}"
                                    } else {
                                        "Rep PR"
                                    }
                                }
                                PrFilterType.ALL -> ""
                            }
                            entries.add(
                                PrLedgerEntry(
                                    set = s,
                                    exercise = item.exercise,
                                    prType = effectiveType,
                                    recordValueLabel = recordValueLabel,
                                    deltaLabel = deltaLabel,
                                    e1rmKg = e1rm.takeIf { it > 0.0 },
                                ),
                            )
                        }
                    }
                }

                // Advance prior-session baselines after evaluating this workout day.
                dayItems.forEach { item ->
                    val w = item.set.weightKg ?: 0.0
                    val r = item.set.reps ?: 0
                    val e1rm = if (w > 0.0 && r > 0) estimate1Rm(w, r) else 0.0
                    val bucket = if (w > 0.0) (w * 100.0).roundToInt() else 0
                    if (r > 0 && w > 0.0) {
                        if (w > priorBestWeight) priorBestWeight = w
                        if (e1rm > priorBestE1rm) priorBestE1rm = e1rm
                        val prevR = priorBestRepsByBucket[bucket]
                        if (prevR == null || r > prevR) priorBestRepsByBucket[bucket] = r
                    } else if (r > 0) {
                        val prevR = priorBestRepsByBucket[0]
                        if (prevR == null || r > prevR) priorBestRepsByBucket[0] = r
                    }
                }
            }
        }

        return entries.sortedWith(
            compareByDescending<PrLedgerEntry> { it.set.date }
                .thenByDescending { it.set.timestamp }
                .thenByDescending { it.set.id },
        )
    }

    /** Build searchable exercise directory rows ordered by recent training activity. */
    fun buildExerciseDirectory(
        exercises: List<ExerciseEntity>,
        allSets: List<WorkoutSetWithExercise>,
    ): List<ExerciseDirectoryItem> {
        val grouped = allSets.groupBy { it.exercise.id }
        return exercises.map { ex ->
            val sets = grouped[ex.id].orEmpty().map { it.set }
            ExerciseDirectoryItem(
                exercise = ex,
                sessionCount = sets.map { it.date }.distinct().size,
                totalSets = sets.size,
                bestE1rmKg = sets.maxOfOrNull { estimate1Rm(it.weightKg ?: 0.0, it.reps ?: 0) } ?: 0.0,
                bestWeightKg = sets.maxOfOrNull { it.weightKg ?: 0.0 } ?: 0.0,
                lastDate = sets.maxOfOrNull { it.date },
            )
        }.sortedWith(
            compareByDescending<ExerciseDirectoryItem> { it.lastDate ?: "" }
                .thenByDescending { it.totalSets }
                .thenBy { it.exercise.name.lowercase(Locale.ROOT) },
        )
    }

    /** Compute lifetime cumulative telemetry for one exercise. */
    fun buildExerciseLifetimeStats(setsForExercise: List<WorkoutSetEntity>): ExerciseLifetimeStats {
        if (setsForExercise.isEmpty()) {
            return ExerciseLifetimeStats(
                sessions = 0,
                totalSets = 0,
                totalReps = 0,
                lifetimeVolumeKg = 0.0,
                avgSessionsPerWeek = 0.0,
                bestE1rmKg = 0.0,
                bestWeightKg = 0.0,
                bestSetVolumeKg = 0.0,
                bestSetLabel = null,
                totalDistanceKm = 0.0,
                totalDurationSec = 0,
            )
        }
        val dates = setsForExercise.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }.distinct().sorted()
        val sessions = dates.size
        val weekSpan = if (dates.size >= 2) {
            val days = java.time.temporal.ChronoUnit.DAYS.between(dates.first(), dates.last()).coerceAtLeast(1)
            (days / 7.0).coerceAtLeast(1.0)
        } else {
            1.0
        }
        val bestStrengthSet = setsForExercise
            .filter { (it.reps ?: 0) > 0 }
            .maxWithOrNull(
                compareBy<WorkoutSetEntity>(
                    { estimate1Rm(it.weightKg ?: 0.0, it.reps ?: 0) },
                    { it.weightKg ?: 0.0 },
                    { it.reps ?: 0 },
                ),
            )
        val bestSetLabel = bestStrengthSet?.let { s ->
            val w = s.weightKg ?: 0.0
            val r = s.reps ?: 0
            if (w > 0.0) "${formatNum(w)} kg × $r" else "Bodyweight × $r"
        }
        return ExerciseLifetimeStats(
            sessions = sessions,
            totalSets = setsForExercise.size,
            totalReps = setsForExercise.sumOf { it.reps ?: 0 },
            lifetimeVolumeKg = setsForExercise.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) },
            avgSessionsPerWeek = sessions / weekSpan,
            bestE1rmKg = setsForExercise.maxOfOrNull { estimate1Rm(it.weightKg ?: 0.0, it.reps ?: 0) } ?: 0.0,
            bestWeightKg = setsForExercise.maxOfOrNull { it.weightKg ?: 0.0 } ?: 0.0,
            bestSetVolumeKg = setsForExercise.maxOfOrNull { (it.weightKg ?: 0.0) * (it.reps ?: 0) } ?: 0.0,
            bestSetLabel = bestSetLabel,
            totalDistanceKm = setsForExercise.sumOf { distanceToKm(it.distance, it.distanceUnit) },
            totalDurationSec = setsForExercise.sumOf { it.durationSec ?: 0 },
        )
    }

    /** Compute start-to-end period delta, best, min, average, and latest for any chart series. */
    fun buildChartPeriodDelta(values: List<Double>): ChartPeriodDelta? {
        if (values.isEmpty()) return null
        val first = values.first()
        val latest = values.last()
        val delta = latest - first
        val pct = if (first > 0.001) (delta / first) * 100.0 else null
        return ChartPeriodDelta(
            absoluteDelta = delta,
            percentDelta = pct,
            bestValue = values.max(),
            minValue = values.min(),
            avgValue = values.average(),
            latestValue = latest,
        )
    }

    /**
     * Build a concise 1-line prior-session top-set tag (e.g. `Last 40 kg × 8`) for the fixed-height
     * exercise header subtitle without adding extra vertical rows or layout shift.
     */
    fun buildPriorTopSetLabel(
        exercise: ExerciseEntity,
        allSetsForExercise: List<WorkoutSetEntity>,
        currentDate: String,
    ): String? {
        val priorSets = allSetsForExercise
            .filter { it.date < currentDate }
            .sortedWith(compareBy({ it.date }, { it.setOrder }, { it.timestamp }, { it.id }))
        if (priorSets.isEmpty()) return null
        val lastDate = priorSets.last().date
        val lastSession = priorSets.filter { it.date == lastDate }

        return when (exercise.type) {
            ExerciseType.DISTANCE_TIME, ExerciseType.TIME -> {
                val top = lastSession.last()
                val d = top.distance?.takeIf { it > 0.0 }?.let { "${formatNum(it)} ${top.distanceUnit.orEmpty()}".trim() }
                val t = top.durationSec?.let(FitNotesCsv::formatDurationCompact)
                val joined = listOfNotNull(d, t).joinToString(" · ")
                joined.takeIf { it.isNotEmpty() }?.let { "Last $it" }
            }
            ExerciseType.BODYWEIGHT_REPS -> {
                val best = lastSession.maxWithOrNull(
                    compareBy<WorkoutSetEntity>({ it.weightKg ?: 0.0 }, { it.reps ?: 0 }),
                ) ?: return null
                val r = best.reps ?: return null
                val w = best.weightKg ?: 0.0
                if (w > 0.0) "Last Bodyweight + ${formatNum(w)} kg × $r" else "Last Bodyweight × $r"
            }
            ExerciseType.WEIGHT_REPS -> {
                val weighted = lastSession.filter { (it.reps ?: 0) > 0 }
                val best = weighted.maxByOrNull { estimate1Rm(it.weightKg ?: 0.0, it.reps ?: 0) } ?: return null
                val w = best.weightKg ?: 0.0
                val r = best.reps ?: return null
                if (w > 0.0) "Last ${formatNum(w)} kg × $r" else "Last Bodyweight × $r"
            }
        }
    }

    private fun distanceToKm(distance: Double?, unit: String?): Double {
        val d = distance ?: return 0.0
        if (!d.isFinite() || d <= 0.0) return 0.0
        return when (unit?.trim()?.lowercase(Locale.ROOT)) {
            "km" -> d
            "m" -> d / 1000.0
            "mi" -> d * 1.609344
            "yd" -> d * 0.0009144
            "ft" -> d * 0.0003048
            else -> d
        }
    }

    /** Compute exact all-time rep-max table (exact `reps == target`) from logged sets. */
    fun buildRepMaxGrid(
        setsForExercise: List<WorkoutSetEntity>,
        targets: List<Int> = listOf(1, 3, 5, 8, 10),
    ): List<RepMaxEntry> = targets.map { target ->
        val best = setsForExercise
            .filter { (it.reps ?: 0) == target && (it.weightKg ?: 0.0) > 0.0 }
            .maxWithOrNull(compareBy<WorkoutSetEntity>({ it.weightKg ?: 0.0 }, { it.date }))
        RepMaxEntry(
            repTarget = target,
            weightKg = best?.weightKg,
            date = best?.date,
        )
    }

    /** Select up to 6 actually logged exact rep maxes (1..12) sorted ascending — zero dead empty cells. */
    fun buildPreviewRepMaxGrid(setsForExercise: List<WorkoutSetEntity>): List<RepMaxEntry> {
        val all12 = buildRepMaxGrid(setsForExercise, (1..12).toList())
        val logged = all12.filter { it.weightKg != null }
        if (logged.size <= 6) return logged
        val anchors = listOf(1, 3, 5, 8, 10, 12)
        val chosen = linkedSetOf<Int>()
        anchors.forEach { t -> if (logged.any { it.repTarget == t }) chosen.add(t) }
        logged.sortedByDescending { it.weightKg ?: 0.0 }.forEach {
            if (chosen.size < 6) chosen.add(it.repTarget)
        }
        return chosen.sorted().map { t -> all12.first { it.repTarget == t } }
    }

    /** Compute trailing 7-calendar-day moving average in O(N) time for chronological body metrics. */
    fun compute7DayMovingAverage(
        metrics: List<BodyMetricEntity>,
        selector: (BodyMetricEntity) -> Double?,
    ): List<MovingAveragePoint> {
        val points = metrics
            .mapNotNull { entity ->
                val value = selector(entity)?.takeIf { it.isFinite() } ?: return@mapNotNull null
                val date = runCatching { LocalDate.parse(entity.date) }.getOrNull() ?: return@mapNotNull null
                date to value
            }
            .sortedBy { it.first }

        if (points.isEmpty()) return emptyList()
        var left = 0
        var runningSum = 0.0
        return points.indices.map { right ->
            val (date, rawValue) = points[right]
            runningSum += rawValue
            val windowStart = date.minusDays(6)
            while (left <= right && points[left].first.isBefore(windowStart)) {
                runningSum -= points[left].second
                left++
            }
            val count = (right - left + 1).coerceAtLeast(1)
            MovingAveragePoint(
                date = date,
                rawValue = rawValue,
                sevenDayAverage = runningSum / count,
            )
        }
    }

    /** Compute Olympic barbell plates per side for a target weight in kg using the enabled plate set. */
    fun calculatePlates(
        targetWeightKg: Double,
        barWeightKg: Double = 20.0,
        availablePlatesKg: List<Double> = STANDARD_KG_PLATES,
    ): PlateBreakdown {
        val safeBar = if (barWeightKg.isFinite() && barWeightKg in 0.0..60.0) barWeightKg else 20.0
        val platePool = availablePlatesKg
            .filter { it.isFinite() && it in 0.25..50.0 }
            .distinct()
            .sortedDescending()
            .ifEmpty { STANDARD_KG_PLATES }
        if (!targetWeightKg.isFinite() || targetWeightKg <= safeBar) {
            return PlateBreakdown(
                targetWeightKg = if (targetWeightKg.isFinite()) targetWeightKg else 0.0,
                barWeightKg = safeBar,
                platesPerSide = emptyList(),
                remainderKg = 0.0,
            )
        }
        val boundedTarget = targetWeightKg.coerceAtMost(1000.0)
        var remainingPerSide = (boundedTarget - safeBar) / 2.0
        val plates = mutableListOf<Double>()
        for (plate in platePool) {
            while (remainingPerSide + 0.001 >= plate && plates.size < 40) {
                plates.add(plate)
                remainingPerSide -= plate
            }
        }
        val remainderTotal = (remainingPerSide.coerceAtLeast(0.0) * 2.0 * 100.0).roundToInt() / 100.0
        return PlateBreakdown(
            targetWeightKg = boundedTarget,
            barWeightKg = safeBar,
            platesPerSide = plates,
            remainderKg = remainderTotal,
        )
    }

    /**
     * Build a calm "beat last session" progression cue comparing [currentDate]'s sets only against
     * the immediately preceding logged session for [exercise] (never nagging about stale all-time PRs).
     *
     * Automatically detects **top-set + back-off** structures (when last session's first set was
     * ≥7% heavier than subsequent sets) and whispers the matching slot target for [nextSetIndex].
     */
    fun buildBeatLastCue(
        exercise: ExerciseEntity,
        allSetsForExercise: List<WorkoutSetEntity>,
        currentDate: String,
        targetRepsMax: Int? = null,
        nextSetIndex: Int? = null,
    ): BeatLastCue? {
        if (exercise.type == ExerciseType.DISTANCE_TIME || exercise.type == ExerciseType.TIME) return null
        val priorSets = allSetsForExercise
            .filter { it.date < currentDate && (it.reps ?: 0) > 0 }
            .sortedWith(compareBy({ it.date }, { it.setOrder }, { it.timestamp }, { it.id }))
        if (priorSets.isEmpty()) return null
        val lastDate = priorSets.last().date
        val lastSession = priorSets.filter { it.date == lastDate }
        val todaySets = allSetsForExercise
            .filter { it.date == currentDate && (it.reps ?: 0) > 0 }
            .sortedWith(compareBy({ it.setOrder }, { it.timestamp }, { it.id }))

        return when (exercise.type) {
            ExerciseType.BODYWEIGHT_REPS -> {
                val bestLast = lastSession.maxWithOrNull(
                    compareBy<WorkoutSetEntity>({ it.weightKg ?: 0.0 }, { it.reps ?: 0 }),
                ) ?: return null
                val lw = bestLast.weightKg ?: 0.0
                val lr = bestLast.reps ?: return null
                val beaten = todaySets.any { s ->
                    val w = s.weightKg ?: 0.0
                    val r = s.reps ?: 0
                    (w > lw + 0.01 && r >= lr) || (kotlin.math.abs(w - lw) <= 0.01 && r > lr) ||
                        (lw > 0.0 && w > 0.0 && estimate1Rm(w, r) > estimate1Rm(lw, lr) + 0.05)
                }
                val summary = if (lw > 0.0) "Last BW + ${formatNum(lw)} kg × $lr" else "Last BW × $lr"
                BeatLastCue(
                    lastSummary = summary,
                    nextTarget = if (beaten) "Beat last ✓" else "Next: ×${lr + 1}",
                    alreadyBeatenToday = beaten,
                )
            }
            ExerciseType.WEIGHT_REPS -> {
                val firstW = lastSession.firstOrNull()?.weightKg ?: 0.0
                val secondW = lastSession.getOrNull(1)?.weightKg ?: firstW
                val isTopPlusBackoff = lastSession.size >= 2 &&
                    firstW > 0.0 &&
                    secondW > 0.0 &&
                    (firstW - secondW) / firstW >= 0.07

                if (isTopPlusBackoff && nextSetIndex != null) {
                    val slotIdx = nextSetIndex.coerceIn(0, lastSession.lastIndex)
                    val targetSlot = lastSession[slotIdx]
                    val lw = targetSlot.weightKg ?: 0.0
                    val lr = targetSlot.reps ?: return null
                    val slotE1rm = estimate1Rm(lw, lr)
                    val todaySlot = todaySets.getOrNull(slotIdx)
                    val beaten = if (todaySlot != null) {
                        val w = todaySlot.weightKg ?: 0.0
                        val r = todaySlot.reps ?: 0
                        estimate1Rm(w, r) > slotE1rm + 0.05 ||
                            (kotlin.math.abs(w - lw) <= 0.01 && r > lr) ||
                            (w > lw + 0.01 && r >= lr)
                    } else {
                        false
                    }
                    val slotPrefix = if (slotIdx == 0) "Top set" else "Back-off ${slotIdx + 1}"
                    val summary = "$slotPrefix last ${formatNum(lw)} kg × $lr"
                    val nextTarget = when {
                        beaten -> "Beat slot ✓"
                        (targetRepsMax != null && lr >= targetRepsMax) || lr >= 12 -> {
                            val bump = if (lw >= 25.0) 2.5 else 1.25
                            "Next: ${formatNum(lw + bump)} kg"
                        }
                        else -> "Next: ×${lr + 1}"
                    }
                    return BeatLastCue(
                        lastSummary = summary,
                        nextTarget = nextTarget,
                        alreadyBeatenToday = beaten,
                    )
                }

                val bestLast = lastSession.maxByOrNull { estimate1Rm(it.weightKg ?: 0.0, it.reps ?: 0) }
                    ?: return null
                val lw = bestLast.weightKg ?: 0.0
                val lr = bestLast.reps ?: return null
                val lastE1rm = estimate1Rm(lw, lr)
                val beaten = todaySets.any { s ->
                    val w = s.weightKg ?: 0.0
                    val r = s.reps ?: 0
                    if (lw > 0.0) {
                        estimate1Rm(w, r) > lastE1rm + 0.05 ||
                            (kotlin.math.abs(w - lw) <= 0.01 && r > lr) ||
                            (w > lw + 0.01 && r >= lr)
                    } else {
                        r > lr
                    }
                }
                val summary = if (lw > 0.0) "Last ${formatNum(lw)} kg × $lr" else "Last BW × $lr"
                val nextTarget = when {
                    beaten -> "Beat last ✓"
                    lw <= 0.0 -> "Next: ×${lr + 1}"
                    (targetRepsMax != null && lr >= targetRepsMax) || lr >= 12 -> {
                        val bump = if (lw >= 25.0) 2.5 else 1.25
                        "Next: ${formatNum(lw + bump)} kg"
                    }
                    else -> "Next: ×${lr + 1}"
                }
                BeatLastCue(
                    lastSummary = summary,
                    nextTarget = nextTarget,
                    alreadyBeatenToday = beaten,
                )
            }
            ExerciseType.DISTANCE_TIME, ExerciseType.TIME -> null
        }
    }

    /**
     * Quiet cross-signal cut intelligence correlating bodyweight trend, sleep, optional Sheet
     * calories/protein, and compound Relative 1RM (`e1RM / BW`) retention across the active block.
     */
    fun buildCutBlockIntelligence(
        allSets: List<WorkoutSetWithExercise>,
        bodyMetrics: List<BodyMetricEntity>,
        today: LocalDate,
        daysBack: Long?,
        windowLabel: String = if (daysBack == null) "All Time" else "${daysBack}D Block",
    ): CutBlockIntelligence? {
        val cutoff = daysBack?.let { today.minusDays(it - 1) }
        val scopedSets = filterSetsByTimeframe(allSets, today, daysBack)
        val scopedBody = bodyMetrics
            .mapNotNull { m -> runCatching { LocalDate.parse(m.date) }.getOrNull()?.let { it to m } }
            .filter { (d, _) -> !d.isAfter(today) && (cutoff == null || !d.isBefore(cutoff)) }
            .sortedBy { it.first }

        if (scopedSets.isEmpty() && scopedBody.size < 2) return null

        val allWeights = bodyMetrics
            .mapNotNull { m ->
                val w = m.weightKg?.takeIf { it.isFinite() && it > 20.0 } ?: return@mapNotNull null
                val d = runCatching { LocalDate.parse(m.date) }.getOrNull() ?: return@mapNotNull null
                d to w
            }
            .sortedBy { it.first }

        val scopedWeights = scopedBody.mapNotNull { (d, m) -> m.weightKg?.takeIf { it > 20.0 }?.let { d to it } }
        val weightDeltaKg: Double?
        val weeklyRateKg: Double?
        if (scopedWeights.size >= 2) {
            val firstD = scopedWeights.first().first
            val lastD = scopedWeights.last().first
            val spanDays = java.time.temporal.ChronoUnit.DAYS.between(firstD, lastD)
            if (spanDays >= 4L) {
                val bucket = minOf(3, scopedWeights.size / 2).coerceAtLeast(1)
                val startAvg = scopedWeights.take(bucket).map { it.second }.average()
                val endAvg = scopedWeights.takeLast(bucket).map { it.second }.average()
                weightDeltaKg = endAvg - startAvg
                weeklyRateKg = weightDeltaKg / (spanDays / 7.0)
            } else {
                weightDeltaKg = null
                weeklyRateKg = null
            }
        } else {
            weightDeltaKg = null
            weeklyRateKg = null
        }

        val sleepVals = scopedBody.mapNotNull { it.second.sleepHours?.takeIf { h -> h in 1.0..18.0 } }
        val avgSleep = sleepVals.takeIf { it.isNotEmpty() }?.average()
        val kcalVals = scopedBody.mapNotNull { it.second.caloriesKcal?.takeIf { k -> k in 500..10000 } }
        val avgKcal = kcalVals.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val proteinVals = scopedBody.mapNotNull { it.second.proteinGrams?.takeIf { p -> p in 10.0..450.0 } }
        val avgProtein = proteinVals.takeIf { it.isNotEmpty() }?.average()

        // Evaluate relative-strength retention across top weighted exercises with >=2 sessions in block
        val byExercise = scopedSets
            .filter { it.exercise.type == ExerciseType.WEIGHT_REPS && (it.set.weightKg ?: 0.0) > 0.0 && (it.set.reps ?: 0) > 0 }
            .groupBy { it.exercise.id }

        val relDeltasPct = mutableListOf<Double>()
        var retainedCount = 0
        var decliningCount = 0
        val topExercises = byExercise.values
            .sortedByDescending { it.size }
            .take(8)

        for (exSets in topExercises) {
            val sessionBests = exSets
                .groupBy { it.set.date }
                .mapNotNull { (dStr, dayList) ->
                    val d = runCatching { LocalDate.parse(dStr) }.getOrNull() ?: return@mapNotNull null
                    val bestE1rm = dayList.maxOfOrNull { estimate1Rm(it.set.weightKg ?: 0.0, it.set.reps ?: 0) }
                        ?.takeIf { it > 0.0 } ?: return@mapNotNull null
                    val bw = matchBodyWeightKg(d, allWeights)
                    val score = if (bw != null && bw > 20.0) bestE1rm / bw else bestE1rm
                    d to score
                }
                .sortedBy { it.first }
            if (sessionBests.size < 2) continue
            val firstScore = sessionBests.first().second
            val lastScore = sessionBests.last().second
            if (firstScore <= 0.0) continue
            val pct = ((lastScore - firstScore) / firstScore) * 100.0
            relDeltasPct.add(pct)
            if (pct >= -2.0) retainedCount++
            if (pct <= -3.5) decliningCount++
        }

        // Sleep x Performance correlation (strict >=3 sessions per bucket to avoid noise!)
        val sleepByDate = bodyMetrics
            .mapNotNull { m -> m.sleepHours?.takeIf { it in 1.0..18.0 }?.let { m.date to it } }
            .toMap()
        val restedRatios = mutableListOf<Double>()
        val shortSleepRatios = mutableListOf<Double>()
        for (exSets in topExercises) {
            val sessionMap = exSets.groupBy { it.set.date }.mapValues { (_, list) ->
                list.maxOfOrNull { estimate1Rm(it.set.weightKg ?: 0.0, it.set.reps ?: 0) } ?: 0.0
            }
            val baseline = sessionMap.values.filter { it > 0.0 }.takeIf { it.size >= 3 }?.average() ?: continue
            sessionMap.forEach { (dateStr, best) ->
                if (best <= 0.0) return@forEach
                val sl = sleepByDate[dateStr] ?: return@forEach
                val ratio = (best / baseline - 1.0) * 100.0
                if (sl >= 7.0) restedRatios.add(ratio) else if (sl < 6.0) shortSleepRatios.add(ratio)
            }
        }
        val sleepPerfNote = if (restedRatios.size >= 3 && shortSleepRatios.size >= 3) {
            val diffPct = restedRatios.average() - shortSleepRatios.average()
            if (diffPct >= 1.5) {
                String.format(Locale.US, "Lifts averaged +%.1f%% e1RM on ≥7h sleep vs <6h nights", diffPct)
            } else if (diffPct <= -1.5) {
                "Performance held steady even on <6h sleep nights"
            } else {
                null
            }
        } else {
            null
        }

        val fatigueNote = if (decliningCount >= 2 && ((avgSleep != null && avgSleep < 6.5) || (weeklyRateKg != null && weeklyRateKg < -0.9))) {
            "Fatigue watch: $decliningCount lifts dipped >3.5% alongside tight recovery — consider a light session."
        } else {
            null
        }

        if (weightDeltaKg == null && avgSleep == null && relDeltasPct.isEmpty() && avgKcal == null) {
            return null
        }

        return CutBlockIntelligence(
            windowLabel = windowLabel,
            weightDeltaKg = weightDeltaKg,
            weeklyRateKg = weeklyRateKg,
            avgSleepHours = avgSleep,
            avgCaloriesKcal = avgKcal,
            avgProteinGrams = avgProtein,
            retainedLiftsCount = retainedCount,
            evaluatedLiftsCount = relDeltasPct.size,
            avgRelStrengthPctDelta = relDeltasPct.takeIf { it.isNotEmpty() }?.average(),
            sleepPerformanceNote = sleepPerfNote,
            fatigueNote = fatigueNote,
        )
    }

    /**
     * Chalky-hands quick-string parser supporting voice dictation or compact shorthand such as
     * `"82.5x8"`, `"82.5 x 8"`, `"82.5 for 8"`, `"82.5 kg 8"`, `"same"`, or `"repeat"`.
     */
    fun parseQuickSetInput(
        raw: String,
        lastWeightKg: Double? = null,
        lastReps: Int? = null,
    ): ParsedQuickSet? {
        val cleaned = raw.trim().lowercase(Locale.ROOT)
        if (cleaned.isEmpty()) return null
        if (cleaned == "same" || cleaned == "repeat" || cleaned == "again") {
            val r = lastReps?.takeIf { it > 0 } ?: return null
            return ParsedQuickSet(weightKg = lastWeightKg?.takeIf { it > 0.0 }, reps = r)
        }
        val bwMatch = Regex("""^(?:bw|bodyweight)\s*(?:[x×*]|\bfor\b|\s)\s*(\d{1,3})$""").matchEntire(cleaned)
        if (bwMatch != null) {
            val r = bwMatch.groupValues[1].toIntOrNull()?.takeIf { it in 1..200 } ?: return null
            return ParsedQuickSet(weightKg = null, reps = r)
        }
        val pairMatch = Regex(
            """^(\d+(?:\.\d+)?)\s*(?:kg|kgs|kilos?)?\s*(?:[x×*]|\bfor\b|\bby\b|\s+)\s*(\d{1,3})\s*(?:reps?)?$""",
        ).matchEntire(cleaned)
        if (pairMatch != null) {
            val w = pairMatch.groupValues[1].toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..1000.0 } ?: return null
            val r = pairMatch.groupValues[2].toIntOrNull()?.takeIf { it in 1..200 } ?: return null
            return ParsedQuickSet(weightKg = w.takeIf { it > 0.0 }, reps = r)
        }
        return null
    }

    /**
     * Build a concise progressive barbell warmup ladder (`Bar -> ~50%x5 -> ~70%x3 -> ~85%x2 -> Work`)
     * snapped to loadable pairs of the smallest enabled plate so every step loads cleanly.
     */
    fun buildWarmupLadder(
        workingWeightKg: Double,
        barWeightKg: Double = 20.0,
        availablePlatesKg: List<Double> = STANDARD_KG_PLATES,
    ): List<WarmupSetStep> {
        val safeBar = if (barWeightKg.isFinite() && barWeightKg in 0.0..60.0) barWeightKg else 20.0
        if (!workingWeightKg.isFinite() || workingWeightKg < safeBar + 10.0) return emptyList()
        val smallestPlate = availablePlatesKg.filter { it.isFinite() && it >= 0.25 }.minOrNull() ?: 1.25
        val pairStep = (smallestPlate * 2.0).coerceAtLeast(1.0)

        fun snapLoadable(raw: Double): Double {
            if (raw <= safeBar) return safeBar
            val aboveBar = raw - safeBar
            val pairs = (aboveBar / pairStep).roundToInt().coerceAtLeast(0)
            return safeBar + pairs * pairStep
        }

        val steps = mutableListOf<WarmupSetStep>()
        val seenWeights = mutableSetOf<Int>()
        fun addStep(label: String, weight: Double, reps: Int) {
            val bucket = (weight * 100.0).roundToInt()
            if (seenWeights.add(bucket)) {
                steps.add(WarmupSetStep(label = label, weightKg = weight, reps = reps))
            }
        }

        if (safeBar > 0.0) {
            addStep("Bar", safeBar, 10)
        }
        val rampFracs = listOf(0.50 to 5, 0.70 to 3, 0.85 to 2)
        for ((frac, reps) in rampFracs) {
            val candidate = snapLoadable(workingWeightKg * frac)
            if (candidate > safeBar + 0.01 && candidate < workingWeightKg - pairStep * 0.49) {
                addStep("${formatNum(candidate)}×$reps", candidate, reps)
            }
        }
        addStep("Work ${formatNum(workingWeightKg)}", workingWeightKg, 0)
        return steps
    }

    private fun formatNum(value: Double): String {
        val rounded = (value * 100.0).roundToInt() / 100.0
        return when {
            rounded % 1.0 == 0.0 -> rounded.toInt().toString()
            (rounded * 10.0) % 1.0 == 0.0 -> String.format(Locale.US, "%.1f", rounded)
            else -> String.format(Locale.US, "%.2f", rounded)
        }
    }
}
