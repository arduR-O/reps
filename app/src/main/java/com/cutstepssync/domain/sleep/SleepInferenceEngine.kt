package com.cutstepssync.domain.sleep

import com.cutstepssync.data.db.BodyMetricEntity
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class UsageSignalType {
    SCREEN_NON_INTERACTIVE,
    SCREEN_INTERACTIVE,
    KEYGUARD_HIDDEN,
    CLOCK_OR_ALARM_FOREGROUND,
    OTHER_FOREGROUND,
}

data class UsageSignal(
    val timestampMs: Long,
    val type: UsageSignalType,
    val packageName: String? = null,
)

data class StepPulse(
    val startMs: Long,
    val endMs: Long,
    val count: Long,
)

data class InferredSleep(
    val hours: Double,
    val bedTime: LocalTime,
    val wakeTime: LocalTime,
    val startMinutes: Int,
    val endMinutes: Int,
)

data class SleepSummaryStats(
    val sevenDayAvgHours: Double?,
    val avgBedMinutes: Int?,
    val avgWakeMinutes: Int?,
)

object SleepInferenceEngine {
    private const val MIN_SLEEP_BLOCK_MS = 3L * 3_600_000L
    private const val MIN_WAKE_ELAPSED_MS = 210L * 60_000L // 3.5 hours
    private const val MIDNIGHT_BLIP_MAX_ON_MS = 3L * 60_000L // 3 minutes
    private const val BRIEF_WAKE_MAX_ON_MS = 10L * 60_000L // 10 minutes max for a brief unlock-and-back-to-sleep
    private const val PASSIVE_NOTIF_MAX_ON_MS = 30_000L // 30 seconds for silent lockscreen notification wakes
    private const val LOOKAHEAD_WINDOW_MS = 120L * 60_000L // 2 hours
    private const val BACK_TO_SLEEP_GAP_MS = 60L * 60_000L // 60 minutes
    private const val STEP_CONFIRM_WINDOW_MS = 45L * 60_000L // 45 minutes
    private const val STEP_CONFIRM_THRESHOLD = 15L
    private const val BLIP_STEP_TAIL_MS = 10L * 60_000L

    val ALLOWED_OFFSETS_MINUTES: List<Int> = listOf(0, 10, 15, 20)

    fun isAlarmOrClockPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val lower = packageName.lowercase(Locale.ROOT)
        return lower.contains("clock") || lower.contains("alarm")
    }

    /**
     * Infer overnight sleep for [wakeDate] from UsageStats events (8:00 PM yesterday to 2:00 PM today)
     * and granular Health Connect step records.
     */
    fun infer(
        wakeDate: LocalDate,
        events: List<UsageSignal>,
        stepPulses: List<StepPulse>,
        zoneId: ZoneId,
        fallAsleepOffsetMinutes: Int = 10,
        windowEndOverrideMs: Long? = null,
    ): InferredSleep? {
        val windowStartMs = wakeDate.minusDays(1).atTime(20, 0).atZone(zoneId).toInstant().toEpochMilli()
        val defaultWindowEndMs = wakeDate.atTime(14, 0).atZone(zoneId).toInstant().toEpochMilli()
        val windowEndMs = windowEndOverrideMs?.coerceIn(windowStartMs, defaultWindowEndMs) ?: defaultWindowEndMs
        val midnightStartMs = wakeDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val midnightCutoffMs = wakeDate.atTime(4, 30).atZone(zoneId).toInstant().toEpochMilli()

        val sorted = events
            .filter { it.timestampMs in windowStartMs..windowEndMs }
            .sortedBy { it.timestampMs }
        if (sorted.isEmpty()) return null

        // Build contiguous raw screen-off blocks [offStartMs, offEndMs], pre-coalescing brief
        // silent lockscreen notification wakes (<= 30s, no unlock/alarm/foreground, < 15 steps in 45m)
        // so push notifications never split sleep blocks or back-to-sleep look-ahead gaps.
        val rawOffBlocks = coalescePassiveNotifications(
            rawBlocks = extractScreenOffBlocks(sorted, windowEndMs),
            sortedEvents = sorted,
            stepPulses = stepPulses,
        )
        if (rawOffBlocks.isEmpty()) return null

        // Precompute merged sleep blocks starting from each unconsumed screen-off start.
        var bestRawStartMs: Long? = null
        var bestRawEndMs: Long? = null
        var bestRawDurationMs = 0L
        val consumedIndices = BooleanArray(rawOffBlocks.size)

        for (startIdx in rawOffBlocks.indices) {
            if (consumedIndices[startIdx]) continue
            if (!rawOffBlocks[startIdx].closedByEvent) continue
            val blockStartMs = rawOffBlocks[startIdx].startMs
            var currentEndMs = rawOffBlocks[startIdx].endMs
            var endedClosed = rawOffBlocks[startIdx].closedByEvent
            var idx = startIdx

            while (idx < rawOffBlocks.lastIndex) {
                val wakeOnStartMs = currentEndMs
                val nextOff = rawOffBlocks[idx + 1]
                val screenOnDurationMs = (nextOff.startMs - wakeOnStartMs).coerceAtLeast(0L)
                val elapsedSleepMs = wakeOnStartMs - blockStartMs

                val onWindowEvents = sorted.filter { it.timestampMs in wakeOnStartMs..nextOff.startMs }
                val hasAlarmEvent = onWindowEvents.any {
                    it.type == UsageSignalType.CLOCK_OR_ALARM_FOREGROUND || isAlarmOrClockPackage(it.packageName)
                }
                val hasUnlockEvent = onWindowEvents.any { it.type == UsageSignalType.KEYGUARD_HIDDEN }
                val hasOtherForeground = onWindowEvents.any { it.type == UsageSignalType.OTHER_FOREGROUND }

                // Rule 4: Midnight blips (<3 min non-alarm screen-on before 04:30 AM with <15 steps)
                // merge overnight. Before midnight (20:00-23:59), only passive lockscreen wakes
                // (no unlock and no foreground app) merge so active evening phone use does not pull bedtime early.
                val stepsDuringBlip = stepsInWindow(stepPulses, wakeOnStartMs, nextOff.startMs + BLIP_STEP_TAIL_MS)
                val isAfterMidnightBlip = wakeOnStartMs in midnightStartMs until midnightCutoffMs &&
                    !hasAlarmEvent &&
                    screenOnDurationMs < MIDNIGHT_BLIP_MAX_ON_MS &&
                    stepsDuringBlip < STEP_CONFIRM_THRESHOLD
                val isPassivePreMidnightBlip = wakeOnStartMs < midnightStartMs &&
                    !hasAlarmEvent &&
                    !hasUnlockEvent &&
                    !hasOtherForeground &&
                    screenOnDurationMs < MIDNIGHT_BLIP_MAX_ON_MS &&
                    stepsDuringBlip < STEP_CONFIRM_THRESHOLD

                if (isAfterMidnightBlip || isPassivePreMidnightBlip) {
                    consumedIndices[idx + 1] = true
                    currentEndMs = nextOff.endMs
                    endedClosed = nextOff.closedByEvent
                    idx++
                    continue
                }

                // Rule 3: Post-midnight wake-up confirmation & brief back-to-sleep merge.
                // Only brief post-midnight interruptions (<= 10m screen-on) can merge back to sleep when
                // followed by a >=60m screen-off gap in the next 2h (without crossing an active wake) and <15 steps in 45m.
                if (wakeOnStartMs >= midnightStartMs && elapsedSleepMs >= MIN_SLEEP_BLOCK_MS) {
                    val isBriefInterruption = screenOnDurationMs <= BRIEF_WAKE_MAX_ON_MS
                    if (!isBriefInterruption) {
                        break
                    }
                    val hasLongGapAhead = hasScreenOffGapAtLeast(
                        blocks = rawOffBlocks,
                        fromIndex = idx + 1,
                        windowEndMs = wakeOnStartMs + LOOKAHEAD_WINDOW_MS,
                        minGapMs = BACK_TO_SLEEP_GAP_MS,
                        stepPulses = stepPulses,
                    )
                    val stepsAfterWake = stepsInWindow(
                        pulses = stepPulses,
                        startMs = wakeOnStartMs,
                        endMs = wakeOnStartMs + STEP_CONFIRM_WINDOW_MS,
                    )
                    val confirmedWake = !hasLongGapAhead || stepsAfterWake >= STEP_CONFIRM_THRESHOLD
                    if (confirmedWake) {
                        break
                    } else {
                        consumedIndices[idx + 1] = true
                        currentEndMs = nextOff.endMs
                        endedClosed = nextOff.closedByEvent
                        idx++
                        continue
                    }
                }

                // Before 3.5h sleep, a passive lockscreen wake (<3 min, no unlock/alarm/foreground, <15 steps) merges.
                if (elapsedSleepMs < MIN_WAKE_ELAPSED_MS &&
                    screenOnDurationMs < MIDNIGHT_BLIP_MAX_ON_MS &&
                    !hasAlarmEvent &&
                    !hasUnlockEvent &&
                    !hasOtherForeground &&
                    stepsDuringBlip < STEP_CONFIRM_THRESHOLD
                ) {
                    consumedIndices[idx + 1] = true
                    currentEndMs = nextOff.endMs
                    endedClosed = nextOff.closedByEvent
                    idx++
                    continue
                }

                break
            }

            if (!endedClosed) continue
            val rawDurationMs = currentEndMs - blockStartMs
            if (rawDurationMs >= MIN_SLEEP_BLOCK_MS && rawDurationMs > bestRawDurationMs) {
                bestRawDurationMs = rawDurationMs
                bestRawStartMs = blockStartMs
                bestRawEndMs = currentEndMs
            }
        }

        val chosenStartMs = bestRawStartMs ?: return null
        val chosenEndMs = bestRawEndMs ?: return null
        val offsetMs = fallAsleepOffsetMinutes.coerceAtLeast(0) * 60_000L
        val effectiveStartMs = (chosenStartMs + offsetMs).coerceAtMost(chosenEndMs)
        val effectiveHoursRaw = (chosenEndMs - effectiveStartMs) / 3_600_000.0
        if (effectiveHoursRaw <= 0.0) return null

        val roundedHours = (effectiveHoursRaw * 10.0).roundToInt() / 10.0
        val bedLocal = Instant.ofEpochMilli(effectiveStartMs).atZone(zoneId).toLocalTime()
        val wakeLocal = Instant.ofEpochMilli(chosenEndMs).atZone(zoneId).toLocalTime()

        return InferredSleep(
            hours = roundedHours,
            bedTime = bedLocal,
            wakeTime = wakeLocal,
            startMinutes = bedLocal.hour * 60 + bedLocal.minute,
            endMinutes = wakeLocal.hour * 60 + wakeLocal.minute,
        )
    }

    /** Compute 7-day average sleep hours and 7-day circular average bedtime / wake time. */
    fun computeSummaryStats(metrics: List<BodyMetricEntity>, today: LocalDate): SleepSummaryStats {
        val cutoff = today.minusDays(6).toString()
        val recent = metrics.filter { it.date >= cutoff && it.date <= today.toString() && it.sleepHours != null }
        val avgHours = if (recent.isEmpty()) null else recent.mapNotNull { it.sleepHours }.average()

        val withTimes = recent.filter { it.sleepStartMinutes != null && it.sleepEndMinutes != null }
        val avgBed = circularAverageMinutes(withTimes.mapNotNull { it.sleepStartMinutes })
        val avgWake = circularAverageMinutes(withTimes.mapNotNull { it.sleepEndMinutes })

        return SleepSummaryStats(
            sevenDayAvgHours = avgHours,
            avgBedMinutes = avgBed,
            avgWakeMinutes = avgWake,
        )
    }

    /** Format minutes-from-midnight (0..1439) as 24-hour `HH:mm`. */
    fun formatMinutesOfDay(minutes: Int?): String {
        if (minutes == null) return "—"
        val normalized = ((minutes % 1440) + 1440) % 1440
        return String.format(Locale.US, "%02d:%02d", normalized / 60, normalized % 60)
    }

    /** Format minutes-from-midnight (0..1439) as FitNotes `HH:mm:00`. */
    fun formatMinutesOfDayHms(minutes: Int?): String {
        if (minutes == null) return "08:00:00"
        val normalized = ((minutes % 1440) + 1440) % 1440
        return String.format(Locale.US, "%02d:%02d:00", normalized / 60, normalized % 60)
    }

    /** Parse `HH:mm` or `HH:mm:ss` into minutes from midnight (0..1439). */
    fun parseMinutesOfDay(text: String): Int? {
        val parts = text.trim().split(":")
        if (parts.size !in 2..3) return null
        val h = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val m = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        if (parts.size == 3 && parts[2].toIntOrNull()?.takeIf { it in 0..59 } == null) return null
        return h * 60 + m
    }

    /** Compute duration in hours (rounded to 0.1h) across midnight from start/end minutes. */
    fun durationHoursBetween(startMinutes: Int, endMinutes: Int): Double {
        if (startMinutes == endMinutes) return 0.0
        val diffMin = if (endMinutes > startMinutes) {
            endMinutes - startMinutes
        } else {
            (1440 - startMinutes) + endMinutes
        }
        return ((diffMin / 60.0) * 10.0).roundToInt() / 10.0
    }

    private data class OffBlock(val startMs: Long, val endMs: Long, val closedByEvent: Boolean)

    private fun extractScreenOffBlocks(events: List<UsageSignal>, windowEndMs: Long): List<OffBlock> {
        val blocks = mutableListOf<OffBlock>()
        var currentOffStart: Long? = null

        for (event in events) {
            when (event.type) {
                UsageSignalType.SCREEN_NON_INTERACTIVE -> {
                    if (currentOffStart == null) {
                        currentOffStart = event.timestampMs
                    }
                }
                UsageSignalType.SCREEN_INTERACTIVE,
                UsageSignalType.KEYGUARD_HIDDEN,
                UsageSignalType.CLOCK_OR_ALARM_FOREGROUND,
                UsageSignalType.OTHER_FOREGROUND -> {
                    val start = currentOffStart
                    if (start != null && event.timestampMs > start) {
                        blocks.add(OffBlock(start, event.timestampMs, closedByEvent = true))
                        currentOffStart = null
                    }
                }
            }
        }
        val trailingStart = currentOffStart
        if (trailingStart != null && windowEndMs > trailingStart) {
            blocks.add(OffBlock(trailingStart, windowEndMs, closedByEvent = false))
        }
        return blocks
    }

    private fun coalescePassiveNotifications(
        rawBlocks: List<OffBlock>,
        sortedEvents: List<UsageSignal>,
        stepPulses: List<StepPulse>,
    ): List<OffBlock> {
        if (rawBlocks.size <= 1) return rawBlocks
        val merged = mutableListOf<OffBlock>()
        var current = rawBlocks.first()
        for (i in 1 until rawBlocks.size) {
            val next = rawBlocks[i]
            val onDurationMs = (next.startMs - current.endMs).coerceAtLeast(0L)
            val gapEvents = sortedEvents.filter { it.timestampMs in current.endMs..next.startMs }
            val hasAlarm = gapEvents.any {
                it.type == UsageSignalType.CLOCK_OR_ALARM_FOREGROUND || isAlarmOrClockPackage(it.packageName)
            }
            val hasUnlock = gapEvents.any { it.type == UsageSignalType.KEYGUARD_HIDDEN }
            val hasForeground = gapEvents.any { it.type == UsageSignalType.OTHER_FOREGROUND }
            val stepCheckEndMs = minOf(next.endMs, current.endMs + STEP_CONFIRM_WINDOW_MS)
            val stepsDuringGap = stepsInWindow(stepPulses, current.endMs, stepCheckEndMs)
            val canPreserveCompletion = next.closedByEvent || (current.endMs - current.startMs < MIN_SLEEP_BLOCK_MS)
            val isSilentNotification = canPreserveCompletion &&
                onDurationMs <= PASSIVE_NOTIF_MAX_ON_MS &&
                !hasAlarm &&
                !hasUnlock &&
                !hasForeground &&
                stepsDuringGap < STEP_CONFIRM_THRESHOLD

            if (isSilentNotification) {
                current = OffBlock(current.startMs, next.endMs, closedByEvent = next.closedByEvent)
            } else {
                merged.add(current)
                current = next
            }
        }
        merged.add(current)
        return merged
    }

    private fun hasScreenOffGapAtLeast(
        blocks: List<OffBlock>,
        fromIndex: Int,
        windowEndMs: Long,
        minGapMs: Long,
        stepPulses: List<StepPulse>,
    ): Boolean {
        for (i in fromIndex until blocks.size) {
            if (i > fromIndex) {
                val prevEndMs = blocks[i - 1].endMs
                val interveningOnMs = (blocks[i].startMs - prevEndMs).coerceAtLeast(0L)
                if (interveningOnMs > BRIEF_WAKE_MAX_ON_MS) break
                val interveningSteps = stepsInWindow(stepPulses, prevEndMs, prevEndMs + STEP_CONFIRM_WINDOW_MS)
                if (interveningSteps >= STEP_CONFIRM_THRESHOLD) break
            }
            val block = blocks[i]
            if (block.startMs > windowEndMs) break
            // Measure full continuous screen-off gap starting within the 2h look-ahead window
            if (block.endMs - block.startMs >= minGapMs) {
                return true
            }
        }
        return false
    }

    private fun stepsInWindow(pulses: List<StepPulse>, startMs: Long, endMs: Long): Long {
        if (endMs <= startMs) return 0L
        var total = 0.0
        for (pulse in pulses) {
            if (pulse.count <= 0L) continue
            if (pulse.endMs <= startMs || pulse.startMs >= endMs) continue
            val duration = (pulse.endMs - pulse.startMs).coerceAtLeast(0L)
            if (duration == 0L) {
                if (pulse.startMs in startMs..endMs) total += pulse.count
            } else {
                val overlapStart = maxOf(pulse.startMs, startMs)
                val overlapEnd = minOf(pulse.endMs, endMs)
                val overlap = (overlapEnd - overlapStart).coerceAtLeast(0L)
                total += pulse.count * (overlap.toDouble() / duration.toDouble())
            }
        }
        return total.roundToInt().toLong()
    }

    private fun circularAverageMinutes(values: List<Int>): Int? {
        if (values.isEmpty()) return null
        var sinSum = 0.0
        var cosSum = 0.0
        for (min in values) {
            val angle = (min.toDouble() / 1440.0) * 2.0 * Math.PI
            sinSum += sin(angle)
            cosSum += cos(angle)
        }
        var avgAngle = atan2(sinSum / values.size, cosSum / values.size)
        if (avgAngle < 0.0) avgAngle += 2.0 * Math.PI
        return ((avgAngle / (2.0 * Math.PI)) * 1440.0).roundToInt() % 1440
    }
}
