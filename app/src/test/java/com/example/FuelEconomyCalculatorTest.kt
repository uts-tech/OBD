package com.example

import com.example.data.model.EconomyUnit
import com.example.data.model.EngineTelemetry
import com.example.data.model.FuelType
import com.example.data.obd.FuelEconomyCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FuelEconomyCalculatorTest {

    @Test
    fun compute_gasoline_fromMaf_moving() {
        // MAF = 14.7 g/s at AFR 14.7 -> 1.0 g/s fuel -> 3600 g/h / 745 g/L = 4.832 L/h
        // At 60 km/h -> (4.832 / 60) * 100 = 8.05 L/100km
        val t = EngineTelemetry(rpm = 2200, speedKmh = 60, mafGramsPerSec = 14.7f)
        val result = FuelEconomyCalculator.compute(t, FuelType.GASOLINE, 2.0f)
        assertNotNull(result)
        assertFalse(result!!.usedSpeedDensityFallback)
        assertFalse(result.isIdleMode)
        assertEquals(4.83f, result.fuelFlowLph, 0.05f)
        assertEquals(8.05f, result.instantLPer100km!!, 0.1f)
    }

    @Test
    fun compute_idleMode_returnsNullInstantEconomy() {
        val t = EngineTelemetry(rpm = 800, speedKmh = 0, mafGramsPerSec = 3.2f)
        val result = FuelEconomyCalculator.compute(t, FuelType.GASOLINE, 2.0f)
        assertNotNull(result)
        assertTrue(result!!.isIdleMode)
        assertNull(result.instantLPer100km)
        assertTrue(result.fuelFlowLph > 0f)
    }

    @Test
    fun compute_speedDensityFallback_whenMafMissing() {
        val t = EngineTelemetry(rpm = 2500, speedKmh = 80, mapKpa = 65, intakeTempC = 25, mafGramsPerSec = null)
        val result = FuelEconomyCalculator.compute(t, FuelType.GASOLINE, 2.0f)
        assertNotNull(result)
        assertTrue(result!!.usedSpeedDensityFallback)
        assertTrue(result.fuelFlowLph in 2f..20f)
        assertNotNull(result.instantLPer100km)
    }

    @Test
    fun economyUnit_conversions_matchExpected() {
        assertEquals("10.0", EconomyUnit.L_PER_100KM.formatFromLPer100km(10.0f))
        assertEquals("23.5", EconomyUnit.MPG_US.formatFromLPer100km(10.0f))
        assertEquals("28.2", EconomyUnit.MPG_UK.formatFromLPer100km(10.0f))
        assertEquals("10.0", EconomyUnit.KM_PER_L.formatFromLPer100km(10.0f))
    }

    @Test
    fun haversineKm_calculatesKnownDistance() {
        // ~1.11 km per 0.01 deg latitude
        val d = FuelEconomyCalculator.haversineKm(37.80, -122.43, 37.81, -122.43)
        assertEquals(1.11, d, 0.05)
    }

    @Test
    fun fuelTrim_and_estimatedRangeKm() {
        val t = EngineTelemetry(rpm = 2200, speedKmh = 60, mafGramsPerSec = 14.7f)
        val base = FuelEconomyCalculator.compute(t, FuelType.GASOLINE, 2.0f, fuelTrimFactor = 1.0f)!!
        val trimmed = FuelEconomyCalculator.compute(t, FuelType.GASOLINE, 2.0f, fuelTrimFactor = 1.10f)!!
        assertEquals(base.fuelFlowLph * 1.10f, trimmed.fuelFlowLph, 0.02f)

        // 50L tank @ 50% = 25L remaining / 8.0 L/100km = 312 km
        assertEquals(312, FuelEconomyCalculator.estimateRangeKm(50f, 50, 8.0f))
        assertNull(FuelEconomyCalculator.estimateRangeKm(50f, null, 8.0f))
    }

    @Test
    fun indianFuelTypes_and_rupeeFormatting() {
        val t = EngineTelemetry(rpm = 3500, speedKmh = 60, mafGramsPerSec = 10.0f)
        val e20 = FuelEconomyCalculator.compute(t, FuelType.E20, 1.2f)!!
        val xp95 = FuelEconomyCalculator.compute(t, FuelType.XP95, 1.2f)!!
        val xp100 = FuelEconomyCalculator.compute(t, FuelType.XP100, 1.2f)!!
        val hsd = FuelEconomyCalculator.compute(t, FuelType.HSD, 1.5f)!!
        val xtramile = FuelEconomyCalculator.compute(t, FuelType.XTRAMILE, 1.5f)!!

        // E20 (AFR 13.7) burns slightly more fuel than XP95 (AFR 14.6) at identical MAF
        assertTrue(e20.fuelFlowLph > xp95.fuelFlowLph)
        assertTrue(xp100.fuelFlowLph > 0f)
        // Diesel-family fuels are denser (834-835 g/L) so volumetric L/h is lower at identical MAF
        assertTrue(hsd.fuelFlowLph < xp95.fuelFlowLph)
        assertEquals(hsd.fuelFlowLph, xtramile.fuelFlowLph, 0.02f)

        assertEquals("₹102.00 / L", com.example.data.model.CurrencyFormatter.formatRupeePerLiter(102f))
        assertEquals("₹1,250.50", com.example.data.model.CurrencyFormatter.formatRupee(1250.5))
    }

    @Test
    fun compute_twoWheeler_150cc_speedDensity() {
        val bikeTelemetry = EngineTelemetry(rpm = 5500, speedKmh = 65, mapKpa = 58, intakeTempC = 32, mafGramsPerSec = null)
        val result = FuelEconomyCalculator.compute(bikeTelemetry, FuelType.E20, 0.15f)
        assertNotNull(result)
        assertTrue(result!!.usedSpeedDensityFallback)
        // 150cc bike at 65 km/h should consume far less than a car (< 2.5 L/h)
        assertTrue(result.fuelFlowLph in 0.3f..2.5f)
        val kmPerL = 100f / result.instantLPer100km!!
        assertTrue("Expected realistic bike km/L, got $kmPerL", kmPerL in 22f..120f)
    }
}

