package com.example.data.obd

import com.example.data.model.DtcCode
import com.example.data.model.DtcSeverity

object DtcDictionary {

    private val descriptions: Map<String, Pair<String, DtcSeverity>> = mapOf(
        // Fuel & Air Metering
        "P0100" to ("Mass or Volume Air Flow Circuit Malfunction" to DtcSeverity.WARNING),
        "P0101" to ("MAF Sensor Circuit Range/Performance Problem" to DtcSeverity.WARNING),
        "P0102" to ("MAF Sensor Circuit Low Input" to DtcSeverity.WARNING),
        "P0103" to ("MAF Sensor Circuit High Input" to DtcSeverity.WARNING),
        "P0106" to ("MAP/Barometric Pressure Circuit Range/Performance" to DtcSeverity.WARNING),
        "P0107" to ("MAP Sensor Circuit Low Input" to DtcSeverity.WARNING),
        "P0108" to ("MAP Sensor Circuit High Input" to DtcSeverity.WARNING),
        "P0110" to ("Intake Air Temperature Circuit Malfunction" to DtcSeverity.INFO),
        "P0113" to ("Intake Air Temperature Circuit High Input" to DtcSeverity.INFO),
        "P0115" to ("Engine Coolant Temperature Circuit Malfunction" to DtcSeverity.WARNING),
        "P0117" to ("Engine Coolant Temperature Circuit Low Input" to DtcSeverity.WARNING),
        "P0118" to ("Engine Coolant Temperature Circuit High Input" to DtcSeverity.WARNING),
        "P0120" to ("Throttle/Pedal Position Sensor A Circuit Malfunction" to DtcSeverity.CRITICAL),
        "P0121" to ("Throttle/Pedal Position Sensor A Range/Performance" to DtcSeverity.WARNING),
        "P0122" to ("Throttle/Pedal Position Sensor A Low Input" to DtcSeverity.WARNING),
        "P0125" to ("Insufficient Coolant Temp for Closed Loop Fuel Control" to DtcSeverity.WARNING),
        "P0128" to ("Coolant Thermostat Below Regulating Temperature" to DtcSeverity.INFO),
        "P0130" to ("O2 Sensor Circuit Malfunction (Bank 1, Sensor 1)" to DtcSeverity.WARNING),
        "P0133" to ("O2 Sensor Slow Response (Bank 1, Sensor 1)" to DtcSeverity.WARNING),
        "P0135" to ("O2 Sensor Heater Circuit Malfunction (Bank 1, Sensor 1)" to DtcSeverity.WARNING),
        "P0138" to ("O2 Sensor Circuit High Voltage (Bank 1, Sensor 2)" to DtcSeverity.WARNING),
        "P0141" to ("O2 Sensor Heater Circuit Malfunction (Bank 1, Sensor 2)" to DtcSeverity.INFO),
        "P0171" to ("System Too Lean (Bank 1)" to DtcSeverity.WARNING),
        "P0172" to ("System Too Rich (Bank 1)" to DtcSeverity.WARNING),
        "P0174" to ("System Too Lean (Bank 2)" to DtcSeverity.WARNING),
        "P0175" to ("System Too Rich (Bank 2)" to DtcSeverity.WARNING),
        // Fuel System
        "P0201" to ("Injector Circuit/Open — Cylinder 1" to DtcSeverity.CRITICAL),
        "P0202" to ("Injector Circuit/Open — Cylinder 2" to DtcSeverity.CRITICAL),
        "P0203" to ("Injector Circuit/Open — Cylinder 3" to DtcSeverity.CRITICAL),
        "P0204" to ("Injector Circuit/Open — Cylinder 4" to DtcSeverity.CRITICAL),
        "P0217" to ("Engine Coolant Over Temperature Condition" to DtcSeverity.CRITICAL),
        "P0230" to ("Fuel Pump Primary Circuit Malfunction" to DtcSeverity.CRITICAL),
        // Ignition / Misfire
        "P0300" to ("Random/Multiple Cylinder Misfire Detected" to DtcSeverity.CRITICAL),
        "P0301" to ("Cylinder 1 Misfire Detected" to DtcSeverity.CRITICAL),
        "P0302" to ("Cylinder 2 Misfire Detected" to DtcSeverity.CRITICAL),
        "P0303" to ("Cylinder 3 Misfire Detected" to DtcSeverity.CRITICAL),
        "P0304" to ("Cylinder 4 Misfire Detected" to DtcSeverity.CRITICAL),
        "P0305" to ("Cylinder 5 Misfire Detected" to DtcSeverity.CRITICAL),
        "P0306" to ("Cylinder 6 Misfire Detected" to DtcSeverity.CRITICAL),
        "P0325" to ("Knock Sensor 1 Circuit Malfunction (Bank 1)" to DtcSeverity.WARNING),
        "P0335" to ("Crankshaft Position Sensor A Circuit Malfunction" to DtcSeverity.CRITICAL),
        "P0340" to ("Camshaft Position Sensor A Circuit Malfunction" to DtcSeverity.CRITICAL),
        // Emissions / EVAP / Catalyst
        "P0401" to ("Exhaust Gas Recirculation Flow Insufficient" to DtcSeverity.WARNING),
        "P0420" to ("Catalyst System Efficiency Below Threshold (Bank 1)" to DtcSeverity.WARNING),
        "P0430" to ("Catalyst System Efficiency Below Threshold (Bank 2)" to DtcSeverity.WARNING),
        "P0440" to ("Evaporative Emission Control System Malfunction" to DtcSeverity.INFO),
        "P0442" to ("EVAP System Leak Detected (Small Leak)" to DtcSeverity.INFO),
        "P0455" to ("EVAP System Leak Detected (Gross Leak)" to DtcSeverity.WARNING),
        "P0456" to ("EVAP System Leak Detected (Very Small Leak)" to DtcSeverity.INFO),
        // Speed / Idle / Electrical
        "P0500" to ("Vehicle Speed Sensor Malfunction" to DtcSeverity.WARNING),
        "P0505" to ("Idle Control System Malfunction" to DtcSeverity.WARNING),
        "P0507" to ("Idle Control System RPM Higher Than Expected" to DtcSeverity.INFO),
        "P0562" to ("System Voltage Low" to DtcSeverity.WARNING),
        "P0563" to ("System Voltage High" to DtcSeverity.WARNING),
        // Transmission
        "P0700" to ("Transmission Control System Malfunction (MIL Request)" to DtcSeverity.CRITICAL),
        "P0715" to ("Input/Turbine Speed Sensor Circuit Malfunction" to DtcSeverity.WARNING),
        "P0730" to ("Incorrect Gear Ratio" to DtcSeverity.CRITICAL),
        "P0740" to ("Torque Converter Clutch Circuit Malfunction" to DtcSeverity.WARNING),
        // Network / Chassis
        "U0100" to ("Lost Communication With ECM/PCM" to DtcSeverity.CRITICAL),
        "U0101" to ("Lost Communication With TCM" to DtcSeverity.CRITICAL),
        "U0121" to ("Lost Communication With ABS Control Module" to DtcSeverity.WARNING),
        "C0035" to ("Left Front Wheel Speed Sensor Circuit" to DtcSeverity.WARNING),
        "C0040" to ("Right Front Wheel Speed Sensor Circuit" to DtcSeverity.WARNING),
    )

    fun describe(code: String): DtcCode {
        val normalized = code.uppercase().trim()
        val category = when (normalized.firstOrNull()) {
            'P' -> "Powertrain"
            'C' -> "Chassis"
            'B' -> "Body"
            'U' -> "Network"
            else -> "Diagnostic"
        }
        val match = descriptions[normalized]
        return if (match != null) {
            DtcCode(
                code = normalized,
                category = category,
                description = match.first,
                severity = match.second,
            )
        } else {
            val genericHint = when {
                normalized.startsWith("P0") -> "SAE Generic Powertrain Fault Code"
                normalized.startsWith("P1") -> "Manufacturer-Specific Powertrain Code"
                normalized.startsWith("P2") -> "Extended SAE Powertrain Fault Code"
                normalized.startsWith("P3") -> "Ignition / Misfire / Hybrid System Code"
                normalized.startsWith("C") -> "Chassis / ABS / Stability System Code"
                normalized.startsWith("B") -> "Body / Cabin / Airbag Control Code"
                normalized.startsWith("U") -> "CAN Bus / Module Communication Code"
                else -> "Vehicle Diagnostic Trouble Code"
            }
            DtcCode(
                code = normalized,
                category = category,
                description = genericHint,
                severity = DtcSeverity.WARNING,
            )
        }
    }
}
