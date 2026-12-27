package com.example.data.obd

import com.example.data.db.FuelUpEntity

data class FuelUpComputedMetrics(
    val entry: FuelUpEntity,
    val distanceSincePrevKm: Double? = null,
    val kmPerLiter: Float? = null,
    val lPer100km: Float? = null,
    val costPerKm: Double? = null,
)

data class VehicleFuelSummary(
    val totalLiters: Double = 0.0,
    val totalCost: Double = 0.0,
    val totalDistanceKm: Double = 0.0,
    val avgKmPerLiter: Float? = null,
    val avgLPer100km: Float? = null,
    val lastKmPerLiter: Float? = null,
    val lastLPer100km: Float? = null,
    val avgCostPerKm: Double? = null,
    val fillCount: Int = 0,
)

/**
 * Pure full-tank-to-full-tank mileage and cost calculator organized strictly per vehicle.
 */
object FuelLogCalculator {

    /**
     * Computes segment-by-segment fuel economy for a single vehicle's fuel-up entries.
     * Input can be in any order; returned list is ordered newest-first for UI display.
     */
    fun computePerVehicle(entries: List<FuelUpEntity>): Pair<List<FuelUpComputedMetrics>, VehicleFuelSummary> {
        if (entries.isEmpty()) {
            return emptyList<FuelUpComputedMetrics>() to VehicleFuelSummary()
        }

        // Chronological order by odometer then timestamp for accurate distance deltas
        val sortedAsc = entries.sortedWith(compareBy<FuelUpEntity> { it.odometerKm }.thenBy { it.timestampMs })

        val totalLitersAll = sortedAsc.sumOf { it.liters }
        val totalCostAll = sortedAsc.sumOf { it.totalCost }

        var lastFullOdo: Double? = null
        var litersSinceFull = 0.0
        var costSinceFull = 0.0

        var measuredDistSum = 0.0
        var measuredLitersSum = 0.0
        var measuredCostSum = 0.0
        var lastKmPerL: Float? = null
        var lastLPer100: Float? = null

        val computedAsc = mutableListOf<FuelUpComputedMetrics>()

        for (entry in sortedAsc) {
            if (lastFullOdo == null) {
                // Establish baseline odometer from first full-tank fill
                computedAsc.add(FuelUpComputedMetrics(entry = entry))
                if (entry.isFullTank) {
                    lastFullOdo = entry.odometerKm
                    litersSinceFull = 0.0
                    costSinceFull = 0.0
                }
                continue
            }

            litersSinceFull += entry.liters
            costSinceFull += entry.totalCost

            if (entry.isFullTank && entry.odometerKm > lastFullOdo && litersSinceFull > 0.0) {
                val dist = entry.odometerKm - lastFullOdo
                val kmpl = (dist / litersSinceFull).toFloat().coerceIn(0.5f, 150f)
                val l100 = ((litersSinceFull / dist) * 100.0).toFloat().coerceIn(0.5f, 99.9f)
                val costPerKm = costSinceFull / dist

                measuredDistSum += dist
                measuredLitersSum += litersSinceFull
                measuredCostSum += costSinceFull
                lastKmPerL = kmpl
                lastLPer100 = l100

                computedAsc.add(
                    FuelUpComputedMetrics(
                        entry = entry,
                        distanceSincePrevKm = dist,
                        kmPerLiter = kmpl,
                        lPer100km = l100,
                        costPerKm = costPerKm,
                    )
                )

                lastFullOdo = entry.odometerKm
                litersSinceFull = 0.0
                costSinceFull = 0.0
            } else {
                computedAsc.add(FuelUpComputedMetrics(entry = entry))
            }
        }

        val overallDist = if (measuredDistSum > 0.0) {
            measuredDistSum
        } else {
            val minOdo = sortedAsc.first().odometerKm
            val maxOdo = sortedAsc.last().odometerKm
            (maxOdo - minOdo).coerceAtLeast(0.0)
        }

        val avgKmpl = if (measuredDistSum > 0.0 && measuredLitersSum > 0.0) {
            (measuredDistSum / measuredLitersSum).toFloat().coerceIn(0.5f, 150f)
        } else {
            null
        }
        val avgL100 = if (measuredDistSum > 0.0 && measuredLitersSum > 0.0) {
            ((measuredLitersSum / measuredDistSum) * 100.0).toFloat().coerceIn(0.5f, 99.9f)
        } else {
            null
        }
        val avgCostKm = if (measuredDistSum > 0.0) measuredCostSum / measuredDistSum else null

        val summary = VehicleFuelSummary(
            totalLiters = totalLitersAll,
            totalCost = totalCostAll,
            totalDistanceKm = overallDist,
            avgKmPerLiter = avgKmpl,
            avgLPer100km = avgL100,
            lastKmPerLiter = lastKmPerL,
            lastLPer100km = lastLPer100,
            avgCostPerKm = avgCostKm,
            fillCount = sortedAsc.size,
        )

        val newestFirst = computedAsc.sortedWith(
            compareByDescending<FuelUpComputedMetrics> { it.entry.timestampMs }
                .thenByDescending { it.entry.odometerKm }
        )
        return newestFirst to summary
    }
}
