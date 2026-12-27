package com.example

import com.example.data.db.FuelUpEntity
import com.example.data.obd.FuelLogCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FuelLogCalculatorTest {

    @Test
    fun computePerVehicle_fullToFull_withPartialFillInBetween() {
        val entries = listOf(
            // Baseline full tank at 10,000 km
            FuelUpEntity(
                id = 1L,
                vehicleId = 10L,
                vehicleName = "Duke 250",
                timestampMs = 1_000L,
                fuelType = "XP95",
                liters = 10.0,
                pricePerLiter = 105.0,
                totalCost = 1050.0,
                odometerKm = 10_000.0,
                isFullTank = true,
            ),
            // Partial top-up at 10,200 km (5L)
            FuelUpEntity(
                id = 2L,
                vehicleId = 10L,
                vehicleName = "Duke 250",
                timestampMs = 2_000L,
                fuelType = "E20",
                liters = 5.0,
                pricePerLiter = 102.0,
                totalCost = 510.0,
                odometerKm = 10_200.0,
                isFullTank = false,
            ),
            // Next full tank at 10,360 km (7L) -> total 12L for 360 km = 30.0 km/L!
            FuelUpEntity(
                id = 3L,
                vehicleId = 10L,
                vehicleName = "Duke 250",
                timestampMs = 3_000L,
                fuelType = "XP95",
                liters = 7.0,
                pricePerLiter = 105.0,
                totalCost = 735.0,
                odometerKm = 10_360.0,
                isFullTank = true,
            ),
        )

        val (metrics, summary) = FuelLogCalculator.computePerVehicle(entries)
        // Ordered newest-first
        assertEquals(3, metrics.size)
        assertEquals(3L, metrics[0].entry.id)
        assertEquals(360.0, metrics[0].distanceSincePrevKm!!, 0.01)
        assertEquals(30.0f, metrics[0].kmPerLiter!!, 0.05f)
        // Segment cost = (510 + 735) / 360 = 3.4583 ₹/km
        assertEquals(3.458, metrics[0].costPerKm!!, 0.01)

        // Partial & baseline entries have no segment km/L
        assertNull(metrics[1].kmPerLiter)
        assertNull(metrics[2].kmPerLiter)

        assertEquals(22.0, summary.totalLiters, 0.01)
        assertEquals(2295.0, summary.totalCost, 0.01)
        assertEquals(360.0, summary.totalDistanceKm, 0.01)
        assertEquals(30.0f, summary.avgKmPerLiter!!, 0.05f)
        assertEquals(30.0f, summary.lastKmPerLiter!!, 0.05f)
        assertNotNull(summary.avgCostPerKm)
        assertEquals(3.458, summary.avgCostPerKm!!, 0.01)
        assertEquals(3, summary.fillCount)
    }

    @Test
    fun computePerVehicle_singleFullTank_hasBaselineOnly() {
        val entries = listOf(
            FuelUpEntity(
                id = 1L,
                vehicleId = 1L,
                vehicleName = "Creta",
                timestampMs = 5_000L,
                fuelType = "HSD",
                liters = 40.0,
                pricePerLiter = 92.0,
                totalCost = 3680.0,
                odometerKm = 25_000.0,
                isFullTank = true,
            )
        )
        val (metrics, summary) = FuelLogCalculator.computePerVehicle(entries)
        assertEquals(1, metrics.size)
        assertNull(metrics[0].kmPerLiter)
        assertNull(summary.avgKmPerLiter)
        assertEquals(3680.0, summary.totalCost, 0.01)
        assertEquals(40.0, summary.totalLiters, 0.01)
    }

    @Test
    fun computePerVehicle_emptyList_returnsEmptySummary() {
        val (metrics, summary) = FuelLogCalculator.computePerVehicle(emptyList())
        assertTrue(metrics.isEmpty())
        assertEquals(0, summary.fillCount)
        assertNull(summary.avgKmPerLiter)
    }
}
