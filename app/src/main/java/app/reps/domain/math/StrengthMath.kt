package app.reps.domain.math

import androidx.compose.runtime.Immutable
import app.reps.domain.model.ExerciseType
import app.reps.domain.model.LoggedSetRecord
import app.reps.domain.model.MuscleGroup
import app.reps.domain.model.NumberFormatters
import app.reps.domain.model.PrType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Workout session count for a single ISO week starting on [weekStart]. */
@Immutable
data class WeeklyWorkoutCount(
    val weekStart: LocalDate,
    val sessionCount: Int,
)

/** All-time actual vs Epley-estimated performance for one target rep bracket. */
@Immutable
data class RepMaxRow(
    val targetReps: Int,
    val actualWeightKg: Double?,
    val actualRepsPerformed: Int?,
    val achievedDate: LocalDate?,
    val estimatedWeightKg: Double?,
)

/** Represent a cut-safe strength regression alert across two consecutive sessions. */
@Immutable
data class StrengthRegressionAlert(
    val exerciseId: Long,
    val exerciseName: String,
    val muscleGroup: MuscleGroup,
    val prior30DayPeak1RmKg: Double,
    val priorPeakDate: LocalDate,
    val previousSession1RmKg: Double,
    val previousSessionDate: LocalDate,
    val latestSession1RmKg: Double,
    val latestSessionDate: LocalDate,
    val dropPercent: Double,
    val isAcceleratingDrop: Boolean,
)

/** Per-muscle weekly sets and volume aggregation. */
@Immutable
data class MuscleVolumeSummary(
    val muscleGroup: MuscleGroup,
    val hardSets: Int,
    val volumeKg: Double,
    val exerciseCount: Int,
)

/** Single time-series chart point for an exercise progression metric. */
@Immutable
data class ExerciseChartPoint(
    val date: LocalDate,
    val value: Double,
    val detailLabel: String,
)

/** Define progression chart metrics across strength and cardio exercises. */
enum class ProgressionMetric(val label: String, val unitSuffix: String, val isCardio: Boolean) {
    EST_1RM("Est. 1RM", "kg", false),
    MAX_WEIGHT("Max Weight", "kg", false),
    SESSION_VOLUME("Session Volume", "kg", false),
    MAX_REPS("Max Reps", "reps", false),
    CARDIO_DISTANCE("Distance", "km", true),
    CARDIO_DURATION("Duration", "min", true),
    CARDIO_PACE("Pace", "min/km", true),
}

/** Supported analytics chart timeframes. */
enum class ChartTimeframe(val label: String, val lookbackDays: Long?) {
    ONE_MONTH("1M", 30L),
    THREE_MONTHS("3M", 90L),
    SIX_MONTHS("6M", 180L),
    ONE_YEAR("1Y", 365L),
    ALL("All", null);

    /** Return the inclusive cutoff date relative to [anchor], or `null` for [ALL]. */
    fun cutoffDate(anchor: LocalDate): LocalDate? = lookbackDays?.let { anchor.minusDays(it) }
}

/** Training consistency and weekly streak snapshot. */
@Immutable
data class ConsistencySnapshot(
    val totalWorkoutDays: Int,
    val workoutsLast30Days: Int,
    val currentWeekStreak: Int,
    val longestWeekStreak: Int,
    val recentWeekCounts: List<WeeklyWorkoutCount>,
)

/** Actionable target line shown during live logging for an exercise. */
@Immutable
data class WhatToBeatHint(
    val lastSessionDate: LocalDate,
    val lastSessionTopSummary: String,
    val beatTargetSummary: String,
    val bestAllTime1RmKg: Double?,
)

/** Pure strength, PR, progression, muscle-volume, and cut-regression calculations. */
object StrengthMath {
    private const val EPS = 1e-4
    private const val REGRESSION_EPS_KG = 0.05

    private data class WeightedRepObservation(
        val weightKg: Double,
        val reps: Int,
    )

    private data class PaceObservation(
        val meters: Double,
        val speedMps: Double,
    )

    /**
     * Compute Epley Estimated 1RM (`weight * (1 + reps / 30)` for `reps > 1`).
     *
     * Returns [weightKg] for single-rep sets and `0.0` for non-positive inputs.
     */
    fun epleyOneRepMax(weightKg: Double, reps: Int): Double {
        if (weightKg <= 0.0 || reps <= 0) return 0.0
        return if (reps == 1) weightKg else weightKg * (1.0 + reps / 30.0)
    }

    /** Invert Epley 1RM to estimate load for [targetReps]. */
    fun estimateWeightForReps(oneRepMaxKg: Double, targetReps: Int): Double {
        if (oneRepMaxKg <= 0.0 || targetReps <= 0) return 0.0
        return if (targetReps == 1) oneRepMaxKg else oneRepMaxKg / (1.0 + targetReps / 30.0)
    }

    /**
     * Recalculate personal record bitmasks chronologically for one exercise's sets.
     *
     * The first valid set establishes the baseline; later sets earn PR flags when they
     * strictly beat all chronologically prior sets on Est. 1RM, Max Weight, Pareto
     * Rep-at-Weight, Distance, Duration, or Pace.
     */
    fun recalculateExercisePrs(sets: List<LoggedSetRecord>): Map<Long, Int> {
        if (sets.isEmpty()) return emptyMap()
        val ordered = sets.sortedWith(
            compareBy<LoggedSetRecord> { it.date }
                .thenBy { it.setOrder }
                .thenBy { it.id },
        )

        var hasStrengthBaseline = false
        var bestE1Rm = 0.0
        var bestWeight = 0.0
        var bestBodyweightReps = 0
        val priorWeightedSets = ArrayList<WeightedRepObservation>(ordered.size)

        var hasDistanceBaseline = false
        var bestDistanceMeters = 0.0
        var hasDurationBaseline = false
        var bestDurationSeconds = 0
        val priorPaceSets = ArrayList<PaceObservation>(ordered.size)

        val result = HashMap<Long, Int>(ordered.size)

        for (set in ordered) {
            val earned = mutableListOf<PrType>()
            val w = set.weightKg ?: 0.0
            val r = set.reps ?: 0
            val meters = set.distanceMeters
            val dur = set.durationSeconds ?: 0

            when (set.exerciseType) {
                ExerciseType.WEIGHT_REPS, ExerciseType.BODYWEIGHT_REPS -> {
                    if (w > 0.0 && r >= 1) {
                        val e1rm = epleyOneRepMax(w, r)
                        if (hasStrengthBaseline) {
                            if (e1rm > bestE1Rm + EPS) earned += PrType.EST_1RM
                            if (w > bestWeight + EPS) earned += PrType.MAX_WEIGHT
                            val maxPriorRepsAtOrAbove = priorWeightedSets
                                .asSequence()
                                .filter { it.weightKg + EPS >= w }
                                .maxOfOrNull { it.reps }
                            if (maxPriorRepsAtOrAbove != null && r > maxPriorRepsAtOrAbove) {
                                earned += PrType.REP_AT_WEIGHT
                            }
                        }
                        hasStrengthBaseline = true
                        if (e1rm > bestE1Rm) bestE1Rm = e1rm
                        if (w > bestWeight) bestWeight = w
                        priorWeightedSets += WeightedRepObservation(w, r)
                    } else if (w == 0.0 && r >= 1) {
                        val maxPriorRepsAnyLoad = maxOf(
                            bestBodyweightReps,
                            priorWeightedSets.maxOfOrNull { it.reps } ?: 0,
                        )
                        if (hasStrengthBaseline && r > maxPriorRepsAnyLoad) {
                            earned += PrType.REP_AT_WEIGHT
                        }
                        hasStrengthBaseline = true
                        if (r > bestBodyweightReps) bestBodyweightReps = r
                    }
                }

                ExerciseType.TIME, ExerciseType.DISTANCE_TIME -> {
                    if (meters > 0.0) {
                        if (hasDistanceBaseline && meters > bestDistanceMeters + EPS) {
                            earned += PrType.MAX_DISTANCE
                        }
                        hasDistanceBaseline = true
                        if (meters > bestDistanceMeters) bestDistanceMeters = meters
                    }
                    if (dur > 0) {
                        if (hasDurationBaseline && dur > bestDurationSeconds) {
                            earned += PrType.MAX_DURATION
                        }
                        hasDurationBaseline = true
                        if (dur > bestDurationSeconds) bestDurationSeconds = dur
                    }
                    if (meters >= 50.0 && dur > 0) {
                        val speedMps = meters / dur.toDouble()
                        val priorBestSpeedReference = priorPaceSets
                            .asSequence()
                            .filter { it.meters + EPS >= meters }
                            .maxOfOrNull { it.speedMps }
                            ?: priorPaceSets.maxOfOrNull { it.speedMps }
                        if (priorBestSpeedReference != null && speedMps > priorBestSpeedReference + EPS) {
                            earned += PrType.BEST_PACE
                        }
                        priorPaceSets += PaceObservation(meters, speedMps)
                    }
                }
            }

            result[set.id] = PrType.pack(earned)
        }

        return result
    }

    /** Recalculate PR bitmasks across multiple exercises at once. */
    fun recalculateAllPrs(sets: List<LoggedSetRecord>): Map<Long, Int> {
        return sets.groupBy { it.exerciseId }
            .values
            .fold(HashMap()) { acc, group ->
                acc.putAll(recalculateExercisePrs(group))
                acc
            }
    }

    /** Build the all-time Rep-Max table (`1RM, 3RM, 5RM, 8RM, 10RM`) for [sets]. */
    fun computeRepMaxTable(
        sets: List<LoggedSetRecord>,
        brackets: List<Int> = listOf(1, 3, 5, 8, 10),
    ): List<RepMaxRow> {
        val valid = sets.filter { (it.weightKg ?: 0.0) > 0.0 && (it.reps ?: 0) >= 1 }
        val best1Rm = valid.maxOfOrNull { epleyOneRepMax(it.weightKg ?: 0.0, it.reps ?: 0) }
        return brackets.map { target ->
            val bestActual = valid
                .filter { (it.reps ?: 0) >= target }
                .maxWithOrNull(
                    compareBy<LoggedSetRecord> { it.weightKg ?: 0.0 }
                        .thenBy { it.reps ?: 0 }
                        .thenByDescending { it.date },
                )
            RepMaxRow(
                targetReps = target,
                actualWeightKg = bestActual?.weightKg,
                actualRepsPerformed = bestActual?.reps,
                achievedDate = bestActual?.date,
                estimatedWeightKg = best1Rm?.let { estimateWeightForReps(it, target) },
            )
        }
    }

    /**
     * Detect cut-safe strength regressions across all exercises.
     *
     * Flags an exercise when its top-set Est. 1RM drops below the prior 30-day peak
     * across both of the 2 most recent sessions.
     */
    fun detectCutRegressions(
        sets: List<LoggedSetRecord>,
        archivedExerciseIds: Set<Long> = emptySet(),
        today: LocalDate = LocalDate.now(),
    ): List<StrengthRegressionAlert> {
        val alerts = mutableListOf<StrengthRegressionAlert>()
        val recencyCutoff = today.minusDays(45)
        for ((exerciseId, exSets) in sets.groupBy { it.exerciseId }) {
            if (exerciseId in archivedExerciseIds) continue
            val first = exSets.firstOrNull() ?: continue
            if (first.exerciseType != ExerciseType.WEIGHT_REPS && first.exerciseType != ExerciseType.BODYWEIGHT_REPS) {
                continue
            }
            val sessionPeaks = exSets
                .filter { (it.weightKg ?: 0.0) > 0.0 && (it.reps ?: 0) >= 1 }
                .groupBy { it.date }
                .mapValues { (_, daySets) ->
                    daySets.maxOf { epleyOneRepMax(it.weightKg ?: 0.0, it.reps ?: 0) }
                }
                .entries
                .sortedBy { it.key }

            if (sessionPeaks.size < 3) continue
            val prevSession = sessionPeaks[sessionPeaks.size - 2]
            val latestSession = sessionPeaks[sessionPeaks.size - 1]
            if (latestSession.key.isBefore(recencyCutoff)) continue
            val windowStart = prevSession.key.minusDays(30)

            val priorWindowSessions = sessionPeaks.subList(0, sessionPeaks.size - 2)
                .filter { !it.key.isBefore(windowStart) && it.key.isBefore(prevSession.key) }
            if (priorWindowSessions.isEmpty()) continue

            val peakEntry = priorWindowSessions.maxBy { it.value }
            val peak1Rm = peakEntry.value
            if (prevSession.value < peak1Rm - REGRESSION_EPS_KG &&
                latestSession.value < peak1Rm - REGRESSION_EPS_KG
            ) {
                val dropPct = ((peak1Rm - latestSession.value) / peak1Rm) * 100.0
                alerts += StrengthRegressionAlert(
                    exerciseId = exerciseId,
                    exerciseName = first.exerciseName,
                    muscleGroup = first.muscleGroup,
                    prior30DayPeak1RmKg = peak1Rm,
                    priorPeakDate = peakEntry.key,
                    previousSession1RmKg = prevSession.value,
                    previousSessionDate = prevSession.key,
                    latestSession1RmKg = latestSession.value,
                    latestSessionDate = latestSession.key,
                    dropPercent = dropPct,
                    isAcceleratingDrop = latestSession.value < prevSession.value - REGRESSION_EPS_KG,
                )
            }
        }
        return alerts.sortedByDescending { it.dropPercent }
    }

    /** Compute daily progression chart points for [sets] under [metric]. */
    fun buildProgressionSeries(
        sets: List<LoggedSetRecord>,
        metric: ProgressionMetric,
        timeframe: ChartTimeframe,
        anchorDate: LocalDate = LocalDate.now(),
    ): List<ExerciseChartPoint> {
        val cutoff = timeframe.cutoffDate(anchorDate)
        val filtered = sets.filter { cutoff == null || !it.date.isBefore(cutoff) }
        return filtered.groupBy { it.date }
            .toSortedMap()
            .mapNotNull { (date, daySets) ->
                when (metric) {
                    ProgressionMetric.EST_1RM -> {
                        val best = daySets
                            .filter { (it.weightKg ?: 0.0) > 0.0 && (it.reps ?: 0) >= 1 }
                            .maxByOrNull { epleyOneRepMax(it.weightKg ?: 0.0, it.reps ?: 0) }
                            ?: return@mapNotNull null
                        val v = epleyOneRepMax(best.weightKg ?: 0.0, best.reps ?: 0)
                        val wFmt = NumberFormatters.formatDecimal(best.weightKg ?: 0.0, maxDecimals = 2)
                        ExerciseChartPoint(date, v, "$wFmt kg × ${best.reps}")
                    }
                    ProgressionMetric.MAX_WEIGHT -> {
                        val best = daySets.filter { (it.weightKg ?: 0.0) > 0.0 }
                            .maxByOrNull { it.weightKg ?: 0.0 } ?: return@mapNotNull null
                        val wFmt = NumberFormatters.formatDecimal(best.weightKg ?: 0.0, maxDecimals = 2)
                        ExerciseChartPoint(date, best.weightKg ?: 0.0, "$wFmt kg × ${best.reps ?: 0}")
                    }
                    ProgressionMetric.SESSION_VOLUME -> {
                        val vol = daySets.sumOf { it.volumeKg }
                        if (vol <= 0.0) null else ExerciseChartPoint(date, vol, NumberFormatters.pluralize(daySets.size, "set"))
                    }
                    ProgressionMetric.MAX_REPS -> {
                        val best = daySets.filter { (it.reps ?: 0) > 0 }
                            .maxByOrNull { it.reps ?: 0 } ?: return@mapNotNull null
                        val r = best.reps ?: 0
                        ExerciseChartPoint(date, r.toDouble(), NumberFormatters.pluralize(r, "rep"))
                    }
                    ProgressionMetric.CARDIO_DISTANCE -> {
                        val totalKm = daySets.sumOf { it.distanceMeters } / 1000.0
                        if (totalKm <= 0.0) null else ExerciseChartPoint(date, totalKm, NumberFormatters.pluralize(daySets.size, "entry", "entries"))
                    }
                    ProgressionMetric.CARDIO_DURATION -> {
                        val totalMin = daySets.sumOf { it.durationSeconds ?: 0 } / 60.0
                        if (totalMin <= 0.0) null else ExerciseChartPoint(date, totalMin, NumberFormatters.pluralize(daySets.size, "entry", "entries"))
                    }
                    ProgressionMetric.CARDIO_PACE -> {
                        val meters = daySets.sumOf { it.distanceMeters }
                        val secs = daySets.sumOf { it.durationSeconds ?: 0 }
                        if (meters <= 0.0 || secs <= 0) {
                            null
                        } else {
                            val minPerKm = (secs / 60.0) / (meters / 1000.0)
                            ExerciseChartPoint(date, minPerKm, "min/km")
                        }
                    }
                }
            }
    }

    /** Aggregate hard sets and tonnage by [MuscleGroup] in `[startDate, endDate]`. */
    fun computeMuscleBreakdown(
        sets: List<LoggedSetRecord>,
        startDate: LocalDate,
        endDate: LocalDate,
    ): List<MuscleVolumeSummary> {
        val window = sets.filter { !it.date.isBefore(startDate) && !it.date.isAfter(endDate) }
        return window.groupBy { it.muscleGroup }
            .map { (group, groupSets) ->
                MuscleVolumeSummary(
                    muscleGroup = group,
                    hardSets = groupSets.size,
                    volumeKg = groupSets.sumOf { it.volumeKg },
                    exerciseCount = groupSets.map { it.exerciseId }.distinct().size,
                )
            }
            .sortedWith(compareByDescending<MuscleVolumeSummary> { it.hardSets }.thenByDescending { it.volumeKg })
    }

    /** Compute workout day totals, ISO-week streaks, and 12-week workout count bars. */
    fun computeConsistency(
        trainedDates: Set<LocalDate>,
        today: LocalDate = LocalDate.now(),
        weeksToDisplay: Int = 12,
    ): ConsistencySnapshot {
        val last30Cutoff = today.minusDays(29)
        val last30 = trainedDates.count { !it.isBefore(last30Cutoff) && !it.isAfter(today) }

        val trainedWeekStarts = trainedDates
            .map { it.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
            .toSet()

        val currentMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        var cursor = if (currentMonday in trainedWeekStarts) currentMonday else currentMonday.minusWeeks(1)
        var currentStreak = 0
        while (cursor in trainedWeekStarts) {
            currentStreak++
            cursor = cursor.minusWeeks(1)
        }

        var longest = 0
        var run = 0
        var prevWeek: LocalDate? = null
        for (week in trainedWeekStarts.sorted()) {
            run = if (prevWeek != null && prevWeek.plusWeeks(1) == week) run + 1 else 1
            if (run > longest) longest = run
            prevWeek = week
        }

        val recentWeeks = (weeksToDisplay - 1 downTo 0).map { offset ->
            val weekStart = currentMonday.minusWeeks(offset.toLong())
            val weekEnd = weekStart.plusDays(6)
            val count = trainedDates.count { !it.isBefore(weekStart) && !it.isAfter(weekEnd) }
            WeeklyWorkoutCount(weekStart, count)
        }

        return ConsistencySnapshot(
            totalWorkoutDays = trainedDates.size,
            workoutsLast30Days = last30,
            currentWeekStreak = currentStreak,
            longestWeekStreak = longest,
            recentWeekCounts = recentWeeks,
        )
    }

    /** Compute "last session & what to beat" targets from sets prior to [currentDate]. */
    fun computeWhatToBeat(
        priorSets: List<LoggedSetRecord>,
        currentDate: LocalDate,
        formatWeight: (Double) -> String,
    ): WhatToBeatHint? {
        val earlier = priorSets.filter { it.date.isBefore(currentDate) }
        if (earlier.isEmpty()) return null
        val lastDate = earlier.maxOf { it.date }
        val lastSession = earlier.filter { it.date == lastDate }.sortedBy { it.setOrder }
        val type = lastSession.first().exerciseType

        return when (type) {
            ExerciseType.WEIGHT_REPS, ExerciseType.BODYWEIGHT_REPS -> {
                val bestAllTime1Rm = earlier
                    .filter { (it.weightKg ?: 0.0) > 0.0 && (it.reps ?: 0) >= 1 }
                    .maxOfOrNull { epleyOneRepMax(it.weightKg ?: 0.0, it.reps ?: 0) }
                val weightedCandidates = lastSession.filter { (it.weightKg ?: 0.0) > 0.0 && (it.reps ?: 0) >= 1 }
                val topLast = if (weightedCandidates.isNotEmpty()) {
                    weightedCandidates.maxByOrNull { epleyOneRepMax(it.weightKg ?: 0.0, it.reps ?: 0) }
                } else {
                    lastSession.maxByOrNull { it.reps ?: 0 }
                } ?: return null
                val w = topLast.weightKg ?: 0.0
                val r = topLast.reps ?: 0
                if (w > 0.0) {
                    WhatToBeatHint(
                        lastSessionDate = lastDate,
                        lastSessionTopSummary = "${formatWeight(w)}×$r",
                        beatTargetSummary = "×${r + 1} or ${formatWeight(w + 2.5)}×$r",
                        bestAllTime1RmKg = bestAllTime1Rm,
                    )
                } else {
                    WhatToBeatHint(
                        lastSessionDate = lastDate,
                        lastSessionTopSummary = "BW × $r",
                        beatTargetSummary = "BW × ${r + 1}",
                        bestAllTime1RmKg = null,
                    )
                }
            }
            ExerciseType.TIME -> {
                val bestDur = lastSession.maxOfOrNull { it.durationSeconds ?: 0 } ?: 0
                WhatToBeatHint(
                    lastSessionDate = lastDate,
                    lastSessionTopSummary = "${bestDur}s",
                    beatTargetSummary = "${bestDur + 5}s",
                    bestAllTime1RmKg = null,
                )
            }
            ExerciseType.DISTANCE_TIME -> {
                val top = lastSession.maxByOrNull { it.distanceMeters.coerceAtLeast((it.durationSeconds ?: 0).toDouble()) }
                    ?: return null
                val distStr = top.distanceValue?.let { "${formatWeight(it)} ${top.distanceUnit?.symbol ?: "m"}" } ?: "0 m"
                val sec = top.durationSeconds ?: 0
                val minPart = sec / 60
                val secPart = (sec % 60).toString().padStart(2, '0')
                WhatToBeatHint(
                    lastSessionDate = lastDate,
                    lastSessionTopSummary = "$distStr in $minPart:$secPart",
                    beatTargetSummary = if ((top.distanceValue ?: 0.0) > 0.0) {
                        "Faster than $minPart:$secPart or further"
                    } else {
                        "Hold longer than $minPart:$secPart"
                    },
                    bestAllTime1RmKg = null,
                )
            }
        }
    }
}
