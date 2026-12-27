package com.example.data.ai

import com.example.data.db.VehicleEntity
import com.example.data.model.AppPreferences
import com.example.data.model.ConnectionState
import com.example.data.model.DtcCode
import com.example.data.model.EngineTelemetry
import com.example.data.model.FuelEconomySnapshot
import com.example.data.model.TelemetryHistory
import com.example.data.model.VehicleCategory
import java.util.Locale

enum class AlertSeverity {
    CRITICAL,
    WARNING,
    INFO,
}

data class EngineAlert(
    val id: String,
    val severity: AlertSeverity,
    val metric: String,
    val title: String,
    val reading: String,
    val summary: String,
)

object EngineAnomalyMonitor {

    fun evaluate(
        telemetry: EngineTelemetry,
        history: TelemetryHistory,
        dtcCodes: List<DtcCode>,
        activeVehicle: VehicleEntity?,
        preferences: AppPreferences,
    ): List<EngineAlert> {
        val alerts = mutableListOf<EngineAlert>()
        val isTwoWheeler = activeVehicle?.category == VehicleCategory.TWO_WHEELER.name

        val coolantWarnC = if (isTwoWheeler) 106 else 103
        val coolantCriticalC = if (isTwoWheeler) 116 else 112

        // 1. Coolant temperature high
        telemetry.coolantTempC?.let { tempC ->
            val displayTemp = "${preferences.tempUnit.convertFromCelsius(tempC)}${preferences.tempUnit.label}"
            when {
                tempC >= coolantCriticalC -> alerts += EngineAlert(
                    id = "coolant_critical",
                    severity = AlertSeverity.CRITICAL,
                    metric = "Coolant",
                    title = "Overheating Risk",
                    reading = displayTemp,
                    summary = "Coolant temperature is critically high for a ${if (isTwoWheeler) "two-wheeler" else "car"} engine.",
                )
                tempC >= coolantWarnC -> alerts += EngineAlert(
                    id = "coolant_high",
                    severity = AlertSeverity.WARNING,
                    metric = "Coolant",
                    title = "Coolant Running Hot",
                    reading = displayTemp,
                    summary = "Coolant temperature is above normal operating range.",
                )
            }
        }

        // 2. Rapid coolant rise trend
        if (history.coolantC.size >= 8) {
            val recent = history.coolantC.takeLast(8)
            val deltaC = recent.last() - recent.first()
            val currentC = recent.last()
            if (deltaC >= 7f && currentC >= 82f) {
                alerts += EngineAlert(
                    id = "coolant_rising_fast",
                    severity = if (currentC >= coolantWarnC) AlertSeverity.CRITICAL else AlertSeverity.WARNING,
                    metric = "Coolant Trend",
                    title = "Coolant Rising Quickly",
                    reading = String.format(Locale.US, "+%.0f°C spike", deltaC),
                    summary = "Temperature climbed sharply over recent readings.",
                )
            }
        }

        // 3. Battery & charging voltage anomalies
        telemetry.batteryVoltage?.let { volts ->
            val rpm = telemetry.rpm ?: 0
            val voltsText = String.format(Locale.US, "%.1f V", volts)
            when {
                volts > 15.1f -> alerts += EngineAlert(
                    id = "voltage_overcharge",
                    severity = AlertSeverity.CRITICAL,
                    metric = "Voltage",
                    title = "Overcharging Detected",
                    reading = voltsText,
                    summary = "System voltage exceeds safe regulator limits.",
                )
                rpm >= 450 && volts < 11.7f -> alerts += EngineAlert(
                    id = "voltage_critical_running",
                    severity = AlertSeverity.CRITICAL,
                    metric = "Voltage",
                    title = "Charging System Failure",
                    reading = voltsText,
                    summary = "Alternator/stator is not maintaining charge with engine running.",
                )
                rpm >= 450 && volts < 12.2f -> alerts += EngineAlert(
                    id = "voltage_low_running",
                    severity = AlertSeverity.WARNING,
                    metric = "Voltage",
                    title = "Low Charging Voltage",
                    reading = voltsText,
                    summary = "Voltage is low while running — battery may drain under load.",
                )
                rpm < 450 && volts < 11.9f && volts > 5.0f -> alerts += EngineAlert(
                    id = "voltage_low_resting",
                    severity = AlertSeverity.WARNING,
                    metric = "Voltage",
                    title = "Weak Battery Voltage",
                    reading = voltsText,
                    summary = "Resting voltage indicates low state of charge.",
                )
            }
        }

        // 4. Intake air temperature heat soak
        telemetry.intakeTempC?.let { iatC ->
            if (iatC >= 55) {
                val displayIat = "${preferences.tempUnit.convertFromCelsius(iatC)}${preferences.tempUnit.label}"
                alerts += EngineAlert(
                    id = "intake_hot",
                    severity = AlertSeverity.WARNING,
                    metric = "Intake Air",
                    title = "Intake Heat Soak",
                    reading = displayIat,
                    summary = "Hot intake air reduces density and can trigger timing retard.",
                )
            }
        }

        // 5. Sustained high engine load
        if (history.loadPct.size >= 5) {
            val avgLoad = history.loadPct.takeLast(5).average()
            val speed = telemetry.speedKmh ?: 0
            if (avgLoad >= 92.0) {
                alerts += EngineAlert(
                    id = "load_high",
                    severity = if ((telemetry.coolantTempC ?: 0) >= coolantWarnC) AlertSeverity.CRITICAL else AlertSeverity.WARNING,
                    metric = "Engine Load",
                    title = if (speed < 25) "Heavy Load at Low Speed" else "Sustained High Load",
                    reading = String.format(Locale.US, "%.0f%% avg", avgLoad),
                    summary = "Engine is working near peak load; monitor coolant and knock.",
                )
            }
        }

        // 6. Low fuel level
        telemetry.fuelLevelPct?.let { lvl ->
            if (lvl in 1..12) {
                alerts += EngineAlert(
                    id = "fuel_low",
                    severity = AlertSeverity.INFO,
                    metric = "Fuel Level",
                    title = "Low Fuel Reserve",
                    reading = "$lvl%",
                    summary = "Running near reserve — refill soon to protect the fuel pump.",
                )
            }
        }

        // 7. Stored DTC / MIL active
        if (telemetry.milOn || dtcCodes.isNotEmpty()) {
            val codeList = if (dtcCodes.isNotEmpty()) {
                dtcCodes.take(4).joinToString(", ") { it.code }
            } else {
                "${telemetry.dtcCount} stored code(s)"
            }
            alerts += EngineAlert(
                id = "mil_dtc_active",
                severity = AlertSeverity.WARNING,
                metric = "Check Engine",
                title = "Fault Codes Active",
                reading = codeList,
                summary = "ECU flagged diagnostic trouble code(s) requiring inspection.",
            )
        }

        return alerts.sortedBy { it.severity.ordinal }
    }

    fun coolantTrendDeltaC(history: TelemetryHistory): Int? {
        if (history.coolantC.size < 4) return null
        val recent = history.coolantC.takeLast(8)
        return (recent.last() - recent.first()).toInt()
    }

    fun buildTelemetryContext(
        connectionState: ConnectionState,
        telemetry: EngineTelemetry,
        history: TelemetryHistory,
        fuelEconomy: FuelEconomySnapshot,
        dtcCodes: List<DtcCode>,
        activeVehicle: VehicleEntity?,
        preferences: AppPreferences,
        alerts: List<EngineAlert>,
    ): String {
        val vehicleLabel = if (activeVehicle != null) {
            val cat = if (activeVehicle.category == VehicleCategory.TWO_WHEELER.name) "Two-Wheeler" else "Car/SUV"
            "${activeVehicle.name} ($cat, ${activeVehicle.make} ${activeVehicle.model} ${activeVehicle.year ?: ""}, " +
                "${activeVehicle.engineDisplacementL}L, ${activeVehicle.fuelType}, redline ${activeVehicle.redlineRpm} RPM)"
        } else {
            "Unassigned vehicle (${preferences.fuelType.label}, ${preferences.engineDisplacementL}L, redline ${preferences.redlineRpm} RPM)"
        }

        val coolantTrend = coolantTrendDeltaC(history)?.let { delta ->
            when {
                delta >= 2 -> "rising (+${delta}°C recently)"
                delta <= -2 -> "cooling (${delta}°C recently)"
                else -> "stable (${delta}°C recently)"
            }
        } ?: "insufficient history"

        val modeLabel = when (connectionState) {
            is ConnectionState.Simulation -> "SAFETY SIMULATION MODE (SYNTHETIC BENCH DATA — not a real engine)"
            is ConnectionState.Connected -> "LIVE OBD2 (${connectionState.deviceName} via ${connectionState.protocol})"
            else -> "DISCONNECTED (last known/no live link)"
        }

        val dtcSummary = if (dtcCodes.isEmpty()) {
            if (telemetry.milOn) "MIL ON (${telemetry.dtcCount} unread DTCs)" else "None"
        } else {
            dtcCodes.joinToString("; ") { "${it.code} (${it.description})" }
        }

        val alertSummary = if (alerts.isEmpty()) {
            "None"
        } else {
            alerts.joinToString("; ") { "[${it.severity.name}] ${it.title}: ${it.reading} (${it.summary})" }
        }

        val fuelText = if (fuelEconomy.isIdleMode && fuelEconomy.fuelFlowLph != null) {
            "${preferences.economyUnit.formatFlowFromLph(fuelEconomy.fuelFlowLph)} idle burn"
        } else {
            "${preferences.economyUnit.formatFromLPer100km(fuelEconomy.instantLPer100km)} ${preferences.economyUnit.shortLabel()} instant, " +
                "${preferences.economyUnit.formatFromLPer100km(fuelEconomy.avgLPer100km)} ${preferences.economyUnit.shortLabel()} avg"
        }

        return buildString {
            appendLine("DATA SOURCE: $modeLabel")
            appendLine("VEHICLE: $vehicleLabel")
            appendLine("LIVE SNAPSHOT:")
            appendLine("- RPM: ${telemetry.rpm ?: "N/A"}")
            appendLine("- Speed: ${telemetry.speedKmh?.let { "$it km/h" } ?: "N/A"}")
            appendLine("- Coolant Temp: ${telemetry.coolantTempC?.let { "$it °C" } ?: "N/A"} (Trend: $coolantTrend)")
            appendLine("- Intake Air Temp: ${telemetry.intakeTempC?.let { "$it °C" } ?: "N/A"}")
            appendLine("- Engine Load: ${telemetry.engineLoadPct?.let { "$it%" } ?: "N/A"}")
            appendLine("- Throttle: ${telemetry.throttlePct?.let { "$it%" } ?: "N/A"}")
            appendLine("- Manifold Pressure (MAP): ${telemetry.mapKpa?.let { "$it kPa" } ?: "N/A"}")
            appendLine("- MAF Flow: ${telemetry.mafGramsPerSec?.let { String.format(Locale.US, "%.2f g/s", it) } ?: "N/A"}")
            appendLine("- Battery Voltage: ${telemetry.batteryVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "N/A"}")
            appendLine("- Timing Advance: ${telemetry.timingAdvanceDeg?.let { String.format(Locale.US, "%.1f°", it) } ?: "N/A"}")
            appendLine("- Fuel Level: ${telemetry.fuelLevelPct?.let { "$it%" } ?: "N/A"}")
            appendLine("- Fuel Economy: $fuelText")
            appendLine("ACTIVE DTCs: $dtcSummary")
            appendLine("LOCAL MONITOR ALERTS: $alertSummary")
            if (history.coolantC.size >= 3) {
                appendLine("RECENT COOLANT (°C): ${history.coolantC.takeLast(10).joinToString(", ") { it.toInt().toString() }}")
            }
            if (history.loadPct.size >= 3) {
                appendLine("RECENT LOAD (%): ${history.loadPct.takeLast(8).joinToString(", ") { it.toInt().toString() }}")
            }
        }
    }
}
