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
}
