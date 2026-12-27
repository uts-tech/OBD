package com.example.data.model

import java.text.NumberFormat
import java.util.Locale

enum class DisplayMode(val label: String) {
    ANALOG("Analog"),
    DIGITAL("Digital"),
    HYBRID("Hybrid"),
}

enum class VehicleCategory(val label: String, val shortLabel: String) {
    CAR("Car / SUV", "Car"),
    TWO_WHEELER("Two-Wheeler", "Bike / Scooter"),
}

enum class SpeedUnit(val label: String) {
    KMH("KM/H"),
    MPH("MPH");

    fun convertFromKmh(kmh: Int): Int = when (this) {
        KMH -> kmh
        MPH -> (kmh * 0.621371f).toInt()
    }

    fun convertDistanceFromKm(km: Double): Double = when (this) {
        KMH -> km
        MPH -> km * 0.621371
    }

    fun distanceLabel(): String = when (this) {
        KMH -> "km"
        MPH -> "mi"
    }
}

enum class TempUnit(val label: String) {
    CELSIUS("°C"),
    FAHRENHEIT("°F");

    fun convertFromCelsius(celsius: Int): Int = when (this) {
        CELSIUS -> celsius
        FAHRENHEIT -> ((celsius * 9f / 5f) + 32f).toInt()
    }
}

enum class PressureUnit(val label: String) {
    KPA("kPa"),
    PSI("PSI"),
    BAR("bar");

    fun formatFromKpa(kpa: Int): String = when (this) {
        KPA -> "$kpa"
        PSI -> String.format(Locale.US, "%.1f", kpa * 0.145038f)
        BAR -> String.format(Locale.US, "%.2f", kpa * 0.01f)
    }
}

enum class FuelType(
    val label: String,
    val stoichAfr: Float,
    val densityGramsPerLiter: Float,
    val isDieselFamily: Boolean = false,
) {
    GASOLINE("Petrol", 14.7f, 745f),
    E10("E10", 14.1f, 755f),
    E20("E20", 13.7f, 759f),
    XP95("XP95", 14.6f, 748f),
    XP100("XP100", 14.5f, 752f),
    DIESEL("Diesel", 14.5f, 832f, isDieselFamily = true),
    HSD("HSD", 14.5f, 835f, isDieselFamily = true),
    XTRAMILE("XTRAMILE", 14.5f, 834f, isDieselFamily = true),
    E85("E85", 9.8f, 785f),
}

enum class EconomyUnit(val label: String) {
    KM_PER_L("km/L"),
    L_PER_100KM("L/100km"),
    MPG_US("MPG US"),
    MPG_UK("MPG UK");

    fun formatFromLPer100km(lPer100: Float?): String {
        if (lPer100 == null || lPer100 <= 0.01f || lPer100.isNaN() || lPer100.isInfinite()) return "—"
        val value = when (this) {
            L_PER_100KM -> lPer100.coerceAtMost(99.9f)
            MPG_US -> (235.214583f / lPer100).coerceAtMost(199.9f)
            MPG_UK -> (282.480936f / lPer100).coerceAtMost(199.9f)
            KM_PER_L -> (100f / lPer100).coerceAtMost(150.0f)
        }
        return String.format(Locale.US, "%.1f", value)
    }

    fun formatVolumeFromLiters(liters: Double): String {
        return when (this) {
            MPG_US -> String.format(Locale.US, "%.2f gal", liters * 0.264172)
            MPG_UK -> String.format(Locale.US, "%.2f gal", liters * 0.219969)
            else -> String.format(Locale.US, "%.2f L", liters)
        }
    }

    fun formatFlowFromLph(lph: Float?): String {
        if (lph == null || lph < 0f) return "—"
        return when (this) {
            MPG_US -> String.format(Locale.US, "%.2f g/h", lph * 0.264172f)
            MPG_UK -> String.format(Locale.US, "%.2f g/h", lph * 0.219969f)
            else -> String.format(Locale.US, "%.2f L/h", lph)
        }
    }

    fun shortLabel(): String = when (this) {
        L_PER_100KM -> "L/100"
        MPG_US -> "MPG"
        MPG_UK -> "MPG UK"
        KM_PER_L -> "km/L"
    }
}

object CurrencyFormatter {
    private val inrLocale = Locale("en", "IN")

    fun formatRupee(amount: Double, decimals: Int = 2): String {
        val formatter = NumberFormat.getNumberInstance(inrLocale).apply {
            minimumFractionDigits = decimals
            maximumFractionDigits = decimals
        }
        return "₹${formatter.format(amount)}"
    }

    fun formatRupeePerLiter(price: Float): String = formatRupee(price.toDouble(), decimals = 2) + " / L"
}

enum class ThemeMode(val label: String) {
    DARK("Dark Cockpit"),
    LIGHT("Daylight"),
    SYSTEM("System"),
}

enum class TransportType(val label: String) {
    CLASSIC_SPP("Classic SPP"),
    BLE_GATT("BLE"),
}

data class BluetoothDeviceItem(
    val name: String,
    val address: String,
    val isPaired: Boolean,
    val transport: TransportType,
    val rssi: Int? = null,
    val isLikelyObd: Boolean = false,
)

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val deviceName: String, val address: String) : ConnectionState
    data class Initializing(val deviceName: String, val step: String) : ConnectionState
    data class Connected(
        val deviceName: String,
        val address: String,
        val transport: TransportType,
        val protocol: String = "AUTO",
    ) : ConnectionState
    data class Simulation(val label: String = "Bench Simulation") : ConnectionState
    data class Error(val message: String, val deviceName: String? = null) : ConnectionState
}

data class EngineTelemetry(
    val rpm: Int? = null,
    val speedKmh: Int? = null,
    val coolantTempC: Int? = null,
    val engineLoadPct: Int? = null,
    val throttlePct: Int? = null,
    val intakeTempC: Int? = null,
    val mapKpa: Int? = null,
    val mafGramsPerSec: Float? = null,
    val batteryVoltage: Float? = null,
    val timingAdvanceDeg: Float? = null,
    val fuelLevelPct: Int? = null,
    val milOn: Boolean = false,
    val dtcCount: Int = 0,
    val updateRateHz: Float = 0f,
    val lastUpdatedMs: Long = 0L,
) {
    val hasData: Boolean
        get() = rpm != null || speedKmh != null || coolantTempC != null || batteryVoltage != null
}

data class FuelEconomySnapshot(
    val fuelFlowLph: Float? = null,
    val instantLPer100km: Float? = null,
    val avgLPer100km: Float? = null,
    val sessionFuelLiters: Double = 0.0,
    val sessionDistanceKm: Double = 0.0,
    val estimatedCost: Double = 0.0,
    val estimatedRangeKm: Int? = null,
    val isIdleMode: Boolean = false,
    val usingSpeedDensityFallback: Boolean = false,
)

data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
    val altitudeM: Double = 0.0,
    val speedKmh: Int = 0,
    val rpm: Int = 0,
    val instantLPer100km: Float? = null,
    val fuelFlowLph: Float? = null,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class ActiveTripState(
    val isRecording: Boolean = false,
    val tripId: Long? = null,
    val startTimeMs: Long = 0L,
    val elapsedSeconds: Long = 0L,
    val distanceKm: Double = 0.0,
    val fuelUsedLiters: Double = 0.0,
    val avgLPer100km: Float? = null,
    val maxSpeedKmh: Int = 0,
    val maxRpm: Int = 0,
    val estimatedCost: Double = 0.0,
    val points: List<GeoPoint> = emptyList(),
)

data class PeakTelemetry(
    val maxRpm: Int = 0,
    val maxSpeedKmh: Int = 0,
    val maxCoolantC: Int = 0,
    val maxLoadPct: Int = 0,
    val maxThrottlePct: Int = 0,
    val maxMapKpa: Int = 0,
    val maxMafGps: Float = 0f,
    val minVoltage: Float? = null,
    val maxVoltage: Float? = null,
)

data class TelemetryHistory(
    val rpm: List<Float> = emptyList(),
    val speedKmh: List<Float> = emptyList(),
    val throttlePct: List<Float> = emptyList(),
    val coolantC: List<Float> = emptyList(),
    val loadPct: List<Float> = emptyList(),
    val mapKpa: List<Float> = emptyList(),
    val fuelEconomyLPer100: List<Float> = emptyList(),
)

data class DtcCode(
    val code: String,
    val category: String,
    val description: String,
    val severity: DtcSeverity,
)

enum class DtcSeverity {
    CRITICAL,
    WARNING,
    INFO,
}

data class TerminalEntry(
    val id: Long,
    val command: String,
    val response: String,
    val timestampMs: Long,
    val isError: Boolean = false,
)

data class AppPreferences(
    val displayMode: DisplayMode = DisplayMode.ANALOG,
    val speedUnit: SpeedUnit = SpeedUnit.KMH,
    val tempUnit: TempUnit = TempUnit.CELSIUS,
    val pressureUnit: PressureUnit = PressureUnit.KPA,
    val fuelType: FuelType = FuelType.E20,
    val economyUnit: EconomyUnit = EconomyUnit.KM_PER_L,
    val engineDisplacementL: Float = 2.0f,
    val tankCapacityL: Float = 50f,
    val volumetricEfficiencyPct: Int = 82,
    val fuelTrimFactor: Float = 1.0f,
    val fuelPricePerLiter: Float = 102.0f,
    val activeVehicleId: Long = 0L,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val redlineRpm: Int = 6500,
    val shiftLightRpm: Int = 5800,
    val keepScreenOn: Boolean = true,
    val lastDeviceAddress: String = "",
    val lastDeviceName: String = "",
)
