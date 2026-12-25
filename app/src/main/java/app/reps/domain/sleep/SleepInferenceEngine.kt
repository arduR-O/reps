package app.reps.domain.sleep

import androidx.compose.runtime.Immutable
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/** Classify device usage events feeding [SleepInferenceEngine]. */
enum class ScreenEventKind {
    SCREEN_OFF,
    SCREEN_ON,
    KEYGUARD_HIDDEN,
    CLOCK_OR_ALARM_FOREGROUND,
}

/** Hold a single timestamped `UsageStatsManager` observation. */
@Immutable
data class RawScreenEvent(
    val epochMillis: Long,
    val kind: ScreenEventKind,
    val packageName: String = "",
)

/** Hold a Health Connect step count interval for wake confirmation. */
@Immutable
data class StepInterval(
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val count: Long,
)

/** Hold an inferred overnight sleep session for the morning of [date]. */
@Immutable
data class InferredSleepSession(
    val date: LocalDate,
    val durationHours: Double,
    val sleepStartHm: String,
    val sleepEndHm: String,
    val bedtimeEpochMillis: Long,
    val wakeEpochMillis: Long,
)

/**
 * Infer overnight sleep from passive screen/alarm usage and step intervals.
 *
 * Scans `20:00` yesterday through `14:00` today, merges silent lockscreen wakes,
 * brief pre-`04:30` blips, and back-to-sleep intervals lacking morning step confirmation,
 * and withholds output while the user is still mid-sleep before `14:00`.
 */
object SleepInferenceEngine {
    private const val MS_PER_MINUTE = 60_000L
    private const val MIN_CLUSTER_SEGMENT_MINUTES = 45L
    private const val MIN_CORE_BLOCK_MINUTES = 180L
    private const val MIN_SLEEP_FOR_WAKE_MINUTES = 210L
    private const val BACK_TO_SLEEP_GAP_MIN_MINUTES = 60L
    private const val WAKE_LOOKAHEAD_WINDOW_MINUTES = 120L
    private const val STEP_WAKE_WINDOW_MINUTES = 45L
    private const val STEP_WAKE_THRESHOLD = 15L
    private const val BRIEF_BLIP_MAX_MS = 3L * MS_PER_MINUTE
    private const val SILENT_LOCKSCREEN_MAX_MS = 5L * MS_PER_MINUTE
    private val MIDNIGHT_BLIP_CUTOFF: LocalTime = LocalTime.of(4, 30)

    private data class OffBlock(
        val startMs: Long,
        val endMs: Long,
        val unlockedAwakeDeductionMs: Long = 0L,
    ) {
        val rawSpanMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
        val netOffMs: Long get() = (rawSpanMs - unlockedAwakeDeductionMs).coerceAtLeast(0L)
    }

    private data class SleepCluster(
        val bedtimeOffMs: Long,
        val wakeMs: Long,
        val awakeDeductionMs: Long,
    ) {
        val netOffMs: Long get() = (wakeMs - bedtimeOffMs - awakeDeductionMs).coerceAtLeast(0L)
    }

    /** Compute local `[20:00 yesterday, 14:00 today]` epoch bounds for [sleepDate]. */
    fun scanWindowBoundsMillis(sleepDate: LocalDate, zoneId: ZoneId): Pair<Long, Long> {
        val startZdt = sleepDate.minusDays(1).atTime(20, 0).atZone(zoneId)
        val endZdt = sleepDate.atTime(14, 0).atZone(zoneId)
        return startZdt.toInstant().toEpochMilli() to endZdt.toInstant().toEpochMilli()
    }

    /** Return whether [packageName] belongs to a Clock or Alarm package. */
    fun isClockOrAlarmPackage(packageName: String?): Boolean {
        val lower = packageName?.lowercase(Locale.ROOT).orEmpty()
        return lower.contains("clock") || lower.contains("alarm")
    }

    /**
     * Infer overnight sleep for [sleepDate] from [events] and [stepIntervals].
     *
     * Returns `null` when sleep is under `3.5 h` or still ongoing before `14:00`.
     */
    fun inferNight(
        sleepDate: LocalDate,
        zoneId: ZoneId,
        events: List<RawScreenEvent>,
        stepIntervals: List<StepInterval>,
        fallAsleepOffsetMinutes: Int = 10,
        evaluationEpochMillis: Long = Long.MAX_VALUE,
    ): InferredSleepSession? {
        val clampedOffsetMin = fallAsleepOffsetMinutes.coerceIn(0, 60)
        val (windowStartMs, windowEndMs) = scanWindowBoundsMillis(sleepDate, zoneId)
        val effectiveEndMs = minOf(windowEndMs, evaluationEpochMillis)
        if (effectiveEndMs <= windowStartMs + MIN_CORE_BLOCK_MINUTES * MS_PER_MINUTE) return null

        val sorted = events
            .filter { it.epochMillis <= effectiveEndMs }
            .sortedBy { it.epochMillis }

        val screenTransitions = sorted.filter {
            it.kind == ScreenEventKind.SCREEN_OFF || it.kind == ScreenEventKind.SCREEN_ON
        }
        if (screenTransitions.isEmpty()) return null

        val lastBeforeStart = screenTransitions.lastOrNull { it.epochMillis <= windowStartMs }
        val firstInside = screenTransitions.firstOrNull { it.epochMillis > windowStartMs }
        var isOff = when {
            lastBeforeStart != null -> lastBeforeStart.kind == ScreenEventKind.SCREEN_OFF
            firstInside != null -> firstInside.kind == ScreenEventKind.SCREEN_ON
            else -> false
        }
        var currentOffStart = if (isOff) windowStartMs else -1L
        val rawBlocks = mutableListOf<OffBlock>()

        for (ev in screenTransitions) {
            if (ev.epochMillis <= windowStartMs) continue
            when (ev.kind) {
                ScreenEventKind.SCREEN_OFF -> {
                    if (!isOff) {
                        isOff = true
                        currentOffStart = ev.epochMillis
                    }
                }
                ScreenEventKind.SCREEN_ON -> {
                    if (isOff && currentOffStart >= windowStartMs && ev.epochMillis > currentOffStart) {
                        rawBlocks += OffBlock(startMs = currentOffStart, endMs = ev.epochMillis)
                    }
                    isOff = false
                    currentOffStart = -1L
                }
                else -> Unit
            }
        }

        val stillOffAtEnd = isOff && currentOffStart >= windowStartMs
        if (stillOffAtEnd && evaluationEpochMillis >= windowEndMs && windowEndMs > currentOffStart) {
            rawBlocks += OffBlock(startMs = currentOffStart, endMs = windowEndMs)
        }

        if (rawBlocks.isEmpty()) return null

        val denoised = denoiseMidnightWakes(rawBlocks, sorted, stepIntervals, sleepDate, zoneId)
        val offsetMs = clampedOffsetMin * MS_PER_MINUTE
        val clusters = buildSleepClusters(denoised, stepIntervals, offsetMs)

        val bestCluster = clusters
            .filter { it.netOffMs >= MIN_CORE_BLOCK_MINUTES * MS_PER_MINUTE }
            .maxByOrNull { it.netOffMs }
            ?: return null

        if (stillOffAtEnd && evaluationEpochMillis < windowEndMs) {
            val ongoingOffMs = (evaluationEpochMillis - currentOffStart).coerceAtLeast(0L)
            val gapAfterBestWakeMs = (currentOffStart - bestCluster.wakeMs).coerceAtLeast(0L)
            val wakeStepsAfterBest = countStepsOverlapping(
                stepIntervals,
                bestCluster.wakeMs,
                bestCluster.wakeMs + STEP_WAKE_WINDOW_MINUTES * MS_PER_MINUTE,
            )
            val couldMergeOngoingSleep = ongoingOffMs >= 5L * MS_PER_MINUTE &&
                gapAfterBestWakeMs <= WAKE_LOOKAHEAD_WINDOW_MINUTES * MS_PER_MINUTE &&
                wakeStepsAfterBest < STEP_WAKE_THRESHOLD
            if (couldMergeOngoingSleep) {
                return null
            }
        }

        val sleepStartMs = bestCluster.bedtimeOffMs + offsetMs
        val finalNetSleepMs = (bestCluster.wakeMs - sleepStartMs - bestCluster.awakeDeductionMs).coerceAtLeast(0L)
        if (finalNetSleepMs < MIN_SLEEP_FOR_WAKE_MINUTES * MS_PER_MINUTE) return null

        val durationHours = BigDecimal.valueOf(finalNetSleepMs.toDouble() / 3_600_000.0)
            .setScale(2, RoundingMode.HALF_UP)
            .toDouble()

        val startLocal = Instant.ofEpochMilli(sleepStartMs).atZone(zoneId).toLocalTime()
        val endLocal = Instant.ofEpochMilli(bestCluster.wakeMs).atZone(zoneId).toLocalTime()

        return InferredSleepSession(
            date = sleepDate,
            durationHours = durationHours,
            sleepStartHm = String.format(Locale.US, "%02d:%02d", startLocal.hour, startLocal.minute),
            sleepEndHm = String.format(Locale.US, "%02d:%02d", endLocal.hour, endLocal.minute),
            bedtimeEpochMillis = sleepStartMs,
            wakeEpochMillis = bestCluster.wakeMs,
        )
    }

    private fun denoiseMidnightWakes(
        rawBlocks: List<OffBlock>,
        sortedEvents: List<RawScreenEvent>,
        stepIntervals: List<StepInterval>,
        sleepDate: LocalDate,
        zoneId: ZoneId,
    ): List<OffBlock> {
        val denoised = mutableListOf<OffBlock>()
        var acc = rawBlocks.first()
        for (i in 1 until rawBlocks.size) {
            val next = rawBlocks[i]
            val wakeStart = acc.endMs
            val wakeEnd = next.startMs
            val wakeDurationMs = (wakeEnd - wakeStart).coerceAtLeast(0L)

            val wakeEvents = sortedEvents.filter { it.epochMillis in wakeStart..wakeEnd }
            val hadUnlock = wakeEvents.any { it.kind == ScreenEventKind.KEYGUARD_HIDDEN }
            val hadAlarm = wakeEvents.any {
                it.kind == ScreenEventKind.CLOCK_OR_ALARM_FOREGROUND || isClockOrAlarmPackage(it.packageName)
            }
            val wakeSteps = countStepsOverlapping(stepIntervals, wakeStart, wakeEnd)
            val wakeLocalTime = Instant.ofEpochMilli(wakeStart).atZone(zoneId).toLocalTime()
            val wakeLocalDate = Instant.ofEpochMilli(wakeStart).atZone(zoneId).toLocalDate()

            val isSilentLockscreenWake = !hadUnlock && !hadAlarm &&
                wakeDurationMs <= SILENT_LOCKSCREEN_MAX_MS && wakeSteps < STEP_WAKE_THRESHOLD

            val isBefore0430 = wakeLocalDate.isBefore(sleepDate) || wakeLocalTime.isBefore(MIDNIGHT_BLIP_CUTOFF)
            val isBriefMidnightBlip = isBefore0430 &&
                wakeDurationMs < BRIEF_BLIP_MAX_MS &&
                !hadAlarm &&
                wakeSteps < STEP_WAKE_THRESHOLD

            acc = if (isSilentLockscreenWake || isBriefMidnightBlip) {
                OffBlock(
                    startMs = acc.startMs,
                    endMs = next.endMs,
                    unlockedAwakeDeductionMs = acc.unlockedAwakeDeductionMs + next.unlockedAwakeDeductionMs,
                )
            } else {
                denoised += acc
                next
            }
        }
        denoised += acc
        return denoised
    }

    private fun buildSleepClusters(
        denoised: List<OffBlock>,
        stepIntervals: List<StepInterval>,
        offsetMs: Long,
    ): List<SleepCluster> {
        val significant = denoised.filter { it.netOffMs >= MIN_CLUSTER_SEGMENT_MINUTES * MS_PER_MINUTE }
        if (significant.isEmpty()) return emptyList()

        val clusters = mutableListOf<SleepCluster>()
        var i = 0
        while (i < significant.size) {
            val startOffMs = significant[i].startMs
            val sleepStartMs = startOffMs + offsetMs
            var currentWakeMs = significant[i].endMs
            var awakeDeductionMs = significant[i].unlockedAwakeDeductionMs
            var cursor = i

            while (cursor + 1 < significant.size) {
                val netSleepSoFarMin = ((currentWakeMs - sleepStartMs - awakeDeductionMs).coerceAtLeast(0L)) / MS_PER_MINUTE
                val stepsWithin45m = countStepsOverlapping(
                    stepIntervals,
                    currentWakeMs,
                    currentWakeMs + STEP_WAKE_WINDOW_MINUTES * MS_PER_MINUTE,
                )
                val lookaheadLimitMs = currentWakeMs + WAKE_LOOKAHEAD_WINDOW_MINUTES * MS_PER_MINUTE

                val nextMergeIdx = ((cursor + 1) until significant.size).firstOrNull { candidateIdx ->
                    val candidate = significant[candidateIdx]
                    if (candidate.startMs > lookaheadLimitMs) return@firstOrNull false
                    if (netSleepSoFarMin < MIN_SLEEP_FOR_WAKE_MINUTES) {
                        stepsWithin45m < STEP_WAKE_THRESHOLD
                    } else {
                        stepsWithin45m < STEP_WAKE_THRESHOLD &&
                            candidate.netOffMs >= BACK_TO_SLEEP_GAP_MIN_MINUTES * MS_PER_MINUTE
                    }
                } ?: break

                var prevEnd = currentWakeMs
                for (k in (cursor + 1)..nextMergeIdx) {
                    val seg = significant[k]
                    val gap = (seg.startMs - prevEnd).coerceAtLeast(0L)
                    if (gap >= BRIEF_BLIP_MAX_MS) {
                        awakeDeductionMs += gap
                    }
                    awakeDeductionMs += seg.unlockedAwakeDeductionMs
                    prevEnd = seg.endMs
                }
                currentWakeMs = significant[nextMergeIdx].endMs
                cursor = nextMergeIdx
            }

            clusters += SleepCluster(
                bedtimeOffMs = startOffMs,
                wakeMs = currentWakeMs,
                awakeDeductionMs = awakeDeductionMs,
            )
            i = cursor + 1
        }
        return clusters
    }

    /** Sum steps from [intervals] overlapping `[rangeStartMs, rangeEndMs]`. */
    internal fun countStepsOverlapping(
        intervals: List<StepInterval>,
        rangeStartMs: Long,
        rangeEndMs: Long,
    ): Long {
        if (rangeEndMs <= rangeStartMs || intervals.isEmpty()) return 0L
        var total = 0.0
        for (interval in intervals) {
            val overlapStart = maxOf(rangeStartMs, interval.startEpochMillis)
            val overlapEnd = minOf(rangeEndMs, interval.endEpochMillis)
            if (overlapEnd > overlapStart) {
                val span = (interval.endEpochMillis - interval.startEpochMillis).coerceAtLeast(1L)
                val fraction = (overlapEnd - overlapStart).toDouble() / span.toDouble()
                total += interval.count.toDouble() * fraction.coerceIn(0.0, 1.0)
            } else if (interval.startEpochMillis == interval.endEpochMillis &&
                interval.startEpochMillis in rangeStartMs..rangeEndMs
            ) {
                total += interval.count.toDouble()
            }
        }
        return kotlin.math.round(total).toLong()
    }
}
