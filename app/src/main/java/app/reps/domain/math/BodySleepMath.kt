package app.reps.domain.math

import androidx.compose.runtime.Immutable
import app.reps.domain.model.NumberFormatters
import java.time.LocalDate
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Daily body or sleep metric value with its calendar date. */
@Immutable
data class DatedMetricPoint(
    val date: LocalDate,
    val value: Double,
)

/** Daily value paired with its trailing 7-day calendar moving average. */
@Immutable
data class MovingAveragePoint(
    val date: LocalDate,
    val rawValue: Double,
    val movingAverage7d: Double,
)

/** Rolling 7-day sleep summary with circular average bedtime and wake time. */
@Immutable
data class SleepSevenDaySummary(
    val averageHours: Double?,
    val circularAvgBedtimeHm: String?,
    val circularAvgWakeTimeHm: String?,
    val nightsLogged: Int,
    val targetMetCount: Int,
)

/** Body weight moving-average and circular-clock sleep summary math. */
object BodySleepMath {
    /**
     * Compute a calendar-aware trailing 7-day moving average for [points].
     *
     * Matches spreadsheet `AVERAGEIFS` across `[date - 6 days, date]` when intermediate days are unlogged.
     */
    fun compute7DayMovingAverage(points: List<DatedMetricPoint>): List<MovingAveragePoint> {
        if (points.isEmpty()) return emptyList()
        val sorted = points.sortedBy { it.date }
        return sorted.mapIndexed { idx, current ->
            val windowStart = current.date.minusDays(6)
            var sum = 0.0
            var count = 0
            for (j in idx downTo 0) {
                val candidate = sorted[j]
                if (candidate.date.isBefore(windowStart)) break
                sum += candidate.value
                count++
            }
            MovingAveragePoint(
                date = current.date,
                rawValue = current.value,
                movingAverage7d = if (count > 0) sum / count.toDouble() else current.value,
            )
        }
    }

    /**
     * Compute the circular mean of 24-hour `HH:mm` clock strings across midnight.
     *
     * Returns `null` when no valid timestamps are supplied or vectors cancel symmetrically.
     */
    fun circularAverageHm(timesHm: List<String?>): String? {
        val validMinutes = timesHm.mapNotNull { raw ->
            val parsed = NumberFormatters.parseLocalTimeFlexible(raw) ?: return@mapNotNull null
            parsed.hour * 60 + parsed.minute
        }
        if (validMinutes.isEmpty()) return null

        var sumSin = 0.0
        var sumCos = 0.0
        for (mins in validMinutes) {
            val radians = (2.0 * PI * mins.toDouble()) / 1440.0
            sumSin += sin(radians)
            sumCos += cos(radians)
        }
        val meanSin = sumSin / validMinutes.size
        val meanCos = sumCos / validMinutes.size
        if (hypot(meanSin, meanCos) < 1e-9) return null

        var angle = atan2(meanSin, meanCos)
        if (angle < 0.0) angle += 2.0 * PI
        val avgMinutes = (((angle / (2.0 * PI)) * 1440.0).roundToInt() % 1440 + 1440) % 1440
        val hour = avgMinutes / 60
        val minute = avgMinutes % 60
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }
}
