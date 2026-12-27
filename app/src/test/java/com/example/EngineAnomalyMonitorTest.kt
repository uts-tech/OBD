package com.example

import com.example.data.ai.AlertSeverity
import com.example.data.ai.EngineAnomalyMonitor
import com.example.data.db.VehicleEntity
import com.example.data.model.AppPreferences
import com.example.data.model.ConnectionState
import com.example.data.model.DtcCode
import com.example.data.model.DtcSeverity
import com.example.data.model.EngineTelemetry
import com.example.data.model.FuelEconomySnapshot
import com.example.data.model.TelemetryHistory
import com.example.data.model.VehicleCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineAnomalyMonitorTest {

    private val defaultPrefs = AppPreferences()

    @Test
    fun healthyCar_producesNoAlerts() {
        val telemetry = EngineTelemetry(
            rpm = 2100,
            speedKmh = 60,
            coolantTempC = 90,
            intakeTempC = 32,
            engineLoadPct = 35,
            batteryVoltage = 14.1f,
            fuelLevelPct = 62,
        )
        val alerts = EngineAnomalyMonitor.evaluate(
            telemetry = telemetry,
            history = TelemetryHistory(coolantC = listOf(88f, 89f, 89f, 90f, 90f, 90f, 90f, 90f)),
            dtcCodes = emptyList(),
            activeVehicle = null,
            preferences = defaultPrefs,
        )
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun carCoolantCritical_triggersCriticalAlert() {
        val telemetry = EngineTelemetry(coolantTempC = 114, rpm = 1800)
        val alerts = EngineAnomalyMonitor.evaluate(
            telemetry = telemetry,
            history = TelemetryHistory(),
            dtcCodes = emptyList(),
            activeVehicle = null,
            preferences = defaultPrefs,
        )
        assertEquals(AlertSeverity.CRITICAL, alerts.first().severity)
        assertEquals("coolant_critical", alerts.first().id)
    }

    @Test
    fun twoWheeler_usesHigherCoolantThreshold() {
        val bike = VehicleEntity(
            id = 1,
            name = "Duke 390",
            category = VehicleCategory.TWO_WHEELER.name,
            make = "KTM",
            model = "390",
            year = 2024,
            vin = "",
            fuelType = "XP95",
            engineDisplacementL = 0.399f,
            tankCapacityL = 15f,
            volumetricEfficiencyPct = 88,
            fuelTrimFactor = 1.0f,
            redlineRpm = 10500,
            shiftLightRpm = 9000,
            updatedAtMs = 0L,
        )
        val telemetry = EngineTelemetry(coolantTempC = 104, rpm = 5200)
        val alerts = EngineAnomalyMonitor.evaluate(
            telemetry = telemetry,
            history = TelemetryHistory(),
            dtcCodes = emptyList(),
            activeVehicle = bike,
            preferences = defaultPrefs,
        )
        assertTrue(alerts.none { it.id == "coolant_high" || it.id == "coolant_critical" })
    }

    @Test
    fun rapidCoolantSpike_triggersTrendAlert() {
        val history = TelemetryHistory(coolantC = listOf(80f, 82f, 84f, 85f, 87f, 89f, 90f, 92f))
        val alerts = EngineAnomalyMonitor.evaluate(
            telemetry = EngineTelemetry(coolantTempC = 92),
            history = history,
            dtcCodes = emptyList(),
            activeVehicle = null,
            preferences = defaultPrefs,
        )
        assertTrue(alerts.any { it.id == "coolant_rising_fast" })
    }

    @Test
    fun lowRunningVoltage_andDtc_triggerAlerts() {
        val dtc = DtcCode("P0171", "Fuel System", "System too lean (Bank 1)", DtcSeverity.WARNING)
        val alerts = EngineAnomalyMonitor.evaluate(
            telemetry = EngineTelemetry(rpm = 1200, batteryVoltage = 11.5f, milOn = true, dtcCount = 1),
            history = TelemetryHistory(),
            dtcCodes = listOf(dtc),
            activeVehicle = null,
            preferences = defaultPrefs,
        )
        assertTrue(alerts.any { it.id == "voltage_critical_running" })
        assertTrue(alerts.any { it.id == "mil_dtc_active" })
    }

    @Test
    fun telemetryContext_flagsSimulationModeClearly() {
        val ctx = EngineAnomalyMonitor.buildTelemetryContext(
            connectionState = ConnectionState.Simulation(),
            telemetry = EngineTelemetry(rpm = 3000, coolantTempC = 98),
            history = TelemetryHistory(),
            fuelEconomy = FuelEconomySnapshot(),
            dtcCodes = emptyList(),
            activeVehicle = null,
            preferences = defaultPrefs,
            alerts = emptyList(),
        )
        assertTrue(ctx.contains("SAFETY SIMULATION MODE"))
        assertTrue(ctx.contains("98 °C"))
    }
}
