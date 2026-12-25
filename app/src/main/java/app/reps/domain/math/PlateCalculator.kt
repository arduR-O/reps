package app.reps.domain.math

import androidx.compose.runtime.Immutable
import java.math.BigDecimal
import java.math.RoundingMode

/** Count of a single plate denomination loaded onto **one side** of the barbell. */
@Immutable
data class PlateCount(
    val plateKg: Double,
    val countPerSide: Int,
)

/** Hold a solved barbell and per-side plate breakdown for a target total weight. */
@Immutable
data class PlateLoadout(
    val targetTotalKg: Double,
    val barWeightKg: Double,
    val platesPerSide: List<PlateCount>,
    val achievedTotalKg: Double,
    val isExact: Boolean,
    val nearestLowerTotalKg: Double,
    val nearestHigherTotalKg: Double,
)

/**
 * Solve exact decimal per-side barbell plate breakdowns.
 *
 * Supports custom barbell weights (such as `18 kg` gym bars or `0 kg` sleds)
 * and user-configurable gym plate inventories.
 */
object PlateCalculator {
    val DEFAULT_PLATES_KG: List<Double> = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)
    private const val SCALE = 4

    /** Compute the per-side plate breakdown for [targetTotalKg] on a [barWeightKg] bar. */
    fun calculate(
        targetTotalKg: Double,
        barWeightKg: Double,
        availablePlatesKg: List<Double> = DEFAULT_PLATES_KG,
    ): PlateLoadout {
        val safeBar = BigDecimal.valueOf(barWeightKg.coerceAtLeast(0.0)).setScale(SCALE, RoundingMode.HALF_UP)
        val safeTarget = BigDecimal.valueOf(targetTotalKg.coerceAtLeast(0.0)).setScale(SCALE, RoundingMode.HALF_UP)

        val sortedPlates = availablePlatesKg
            .filter { it > 0.0 && it.isFinite() }
            .distinct()
            .sortedDescending()
            .map { BigDecimal.valueOf(it).setScale(SCALE, RoundingMode.HALF_UP) }

        if (safeTarget <= safeBar || sortedPlates.isEmpty()) {
            val barDouble = safeBar.toDouble()
            val smallestStep = sortedPlates.minOrNull()?.multiply(BigDecimal.valueOf(2))
            val nextUp = smallestStep?.let { safeBar.add(it).toDouble() } ?: barDouble
            return PlateLoadout(
                targetTotalKg = targetTotalKg,
                barWeightKg = barDouble,
                platesPerSide = emptyList(),
                achievedTotalKg = barDouble,
                isExact = safeTarget.compareTo(safeBar) == 0,
                nearestLowerTotalKg = barDouble,
                nearestHigherTotalKg = if (safeTarget < safeBar) barDouble else nextUp,
            )
        }

        var remainingPerSide = safeTarget.subtract(safeBar).divide(BigDecimal.valueOf(2), SCALE, RoundingMode.HALF_UP)
        val breakdown = mutableListOf<PlateCount>()

        for (plate in sortedPlates) {
            val count = remainingPerSide.divideToIntegralValue(plate).toInt()
            if (count > 0) {
                breakdown += PlateCount(plateKg = plate.toDouble(), countPerSide = count)
                remainingPerSide = remainingPerSide.subtract(plate.multiply(BigDecimal.valueOf(count.toLong())))
            }
        }

        val loadedPerSide = breakdown.fold(BigDecimal.ZERO) { acc, item ->
            acc.add(BigDecimal.valueOf(item.plateKg).multiply(BigDecimal.valueOf(item.countPerSide.toLong())))
        }
        val achievedTotal = safeBar.add(loadedPerSide.multiply(BigDecimal.valueOf(2))).setScale(SCALE, RoundingMode.HALF_UP)
        val isExact = achievedTotal.subtract(safeTarget).abs() < BigDecimal("0.001")

        val smallestPairIncrement = sortedPlates.last().multiply(BigDecimal.valueOf(2))
        val higherTotal = if (isExact) {
            achievedTotal.toDouble()
        } else {
            achievedTotal.add(smallestPairIncrement).toDouble()
        }

        return PlateLoadout(
            targetTotalKg = targetTotalKg,
            barWeightKg = safeBar.toDouble(),
            platesPerSide = breakdown,
            achievedTotalKg = achievedTotal.toDouble(),
            isExact = isExact,
            nearestLowerTotalKg = achievedTotal.toDouble(),
            nearestHigherTotalKg = higherTotal,
        )
    }

    /** Sum total barbell + two-sided weight from an explicit per-side plate stack. */
    fun totalFromPerSideStack(barWeightKg: Double, perSidePlatesKg: List<Double>): Double {
        val bar = BigDecimal.valueOf(barWeightKg.coerceAtLeast(0.0))
        val oneSide = perSidePlatesKg.fold(BigDecimal.ZERO) { acc, p -> acc.add(BigDecimal.valueOf(p)) }
        return bar.add(oneSide.multiply(BigDecimal.valueOf(2)))
            .setScale(SCALE, RoundingMode.HALF_UP)
            .toDouble()
    }
}
