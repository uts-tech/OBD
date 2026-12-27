package com.example.data.obd

import com.example.data.model.EngineTelemetry
import com.example.data.model.FuelType
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure automotive stoichiometry and distance calculator for real-time fuel economy.
 * Primary source: OBD2 Mass Air Flow (PID 0110).
 * Fallback: Speed-Density estimation from MAP (010B), Intake Air Temp (010F), RPM (010C),
 * configured engine displacement, and volumetric efficiency.
 * Supports per-vehicle fuel calibration trim factor (0.70 - 1.30).
 */
object FuelEconomyCalculator {

    private const val R_SPECIFIC_AIR = 8.31446f // J/(mol*K)
    private const val AIR_MOLAR_MASS = 28.97f // g/mol
    const val DEFAULT_VOLUMETRIC_EFFICIENCY = 0.82f
    private const val EARTH_RADIUS_KM = 6371.0

    data class FuelComputation(
        val fuelFlowLph: Float,
        val instantLPer100km: Float?,
        val isIdleMode: Boolean,
        val usedSpeedDensityFallback: Boolean,
    )

    fun compute(
        telemetry: EngineTelemetry,
        fuelType: FuelType,
        engineDisplacementL: Float,
        volumetricEfficiency: Float = DEFAULT_VOLUMETRIC_EFFICIENCY,
        fuelTrimFactor: Float = 1.0f,
    ): FuelComputation? {
        val mafDirect = telemetry.mafGramsPerSec?.takeIf { it > 0.05f }
        val (mafGps, usedFallback) = if (mafDirect != null) {
            mafDirect to false
        } else {
            val est = estimateMafFromSpeedDensity(
                rpm = telemetry.rpm,
                mapKpa = telemetry.mapKpa,
                intakeTempC = telemetry.intakeTempC,
                displacementL = engineDisplacementL,
                volumetricEfficiency = volumetricEfficiency.coerceIn(0.5f, 1.25f),
            ) ?: return null
            est to true
        }

        // Liters/hour = (MAF[g/s] * 3600) / (AFR * fuelDensity[g/L]) * trimFactor
        val rawFlowLph = (mafGps * 3600f) / (fuelType.stoichAfr * fuelType.densityGramsPerLiter)
        val flowLph = rawFlowLph * fuelTrimFactor.coerceIn(0.70f, 1.30f)
        val speedKmh = telemetry.speedKmh ?: 0
        val isIdle = speedKmh < 3
        val instantLPer100 = if (!isIdle && flowLph >= 0f) {
            ((flowLph / speedKmh.toFloat()) * 100f).coerceIn(0f, 99.9f)
        } else {
            null
        }

        return FuelComputation(
            fuelFlowLph = flowLph.coerceIn(0f, 180f),
            instantLPer100km = instantLPer100,
            isIdleMode = isIdle,
            usedSpeedDensityFallback = usedFallback,
        )
    }

    fun estimateMafFromSpeedDensity(
        rpm: Int?,
        mapKpa: Int?,
        intakeTempC: Int?,
        displacementL: Float,
        volumetricEfficiency: Float = DEFAULT_VOLUMETRIC_EFFICIENCY,
    ): Float? {
        if (rpm == null || rpm <= 0 || mapKpa == null || mapKpa <= 0) return null
        val tempKelvin = ((intakeTempC ?: 25) + 273.15f).coerceAtLeast(220f)
        val airDensityGPerL = (mapKpa * AIR_MOLAR_MASS) / (R_SPECIFIC_AIR * tempKelvin)
        val airflowLPerSec = (rpm / 120f) * displacementL.coerceIn(0.05f, 8.0f) * volumetricEfficiency
        return (airflowLPerSec * airDensityGPerL).coerceAtLeast(0.1f)
    }

    fun computeAverageLPer100km(fuelLiters: Double, distanceKm: Double): Float? {
        if (distanceKm < 0.02 || fuelLiters <= 0.0) return null
        return ((fuelLiters / distanceKm) * 100.0).toFloat().coerceIn(0.1f, 99.9f)
    }

    /** Estimates remaining driving range in km from tank capacity, live fuel level %, and avg L/100km. */
    fun estimateRangeKm(
        tankCapacityL: Float,
        fuelLevelPct: Int?,
        avgLPer100km: Float?,
    ): Int? {
        if (fuelLevelPct == null || fuelLevelPct <= 0 || tankCapacityL <= 1f) return null
        val lPer100 = avgLPer100km?.takeIf { it > 0.5f } ?: return null
        val remainingLiters = tankCapacityL * (fuelLevelPct.coerceIn(0, 100) / 100f)
        return ((remainingLiters / lPer100) * 100f).toInt().coerceIn(0, 2500)
    }

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2.0).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2.0).pow(2)
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return EARTH_RADIUS_KM * c
    }

    /**
     * Generates a smooth scenic closed-loop coordinate around San Francisco Embarcadero/Presidio
     * for Safety Simulation Mode only so users can inspect route polylines off-vehicle.
     */
    fun simulatedRoutePoint(distanceMeters: Double): Pair<Double, Double> {
        val centerLat = 37.8014
        val centerLon = -122.4310
        val loopMeters = 4200.0
        val theta = ((distanceMeters % loopMeters) / loopMeters) * (2.0 * Math.PI)
        val latOffset = (0.0085 * sin(theta) + 0.0022 * sin(2.0 * theta))
        val lonOffset = (0.0135 * cos(theta) - 0.0025 * cos(3.0 * theta))
        return (centerLat + latOffset) to (centerLon + lonOffset)
    }
}
