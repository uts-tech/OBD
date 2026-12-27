package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppPreferences
import com.example.data.model.DisplayMode
import com.example.data.model.EconomyUnit
import com.example.data.model.FuelType
import com.example.data.model.PressureUnit
import com.example.data.model.SpeedUnit
import com.example.data.model.TempUnit
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "apex_obd_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val DISPLAY_MODE = stringPreferencesKey("display_mode")
        val SPEED_UNIT = stringPreferencesKey("speed_unit")
        val TEMP_UNIT = stringPreferencesKey("temp_unit")
        val PRESSURE_UNIT = stringPreferencesKey("pressure_unit")
        val FUEL_TYPE = stringPreferencesKey("fuel_type")
        val ECONOMY_UNIT = stringPreferencesKey("economy_unit")
        val ENGINE_DISPLACEMENT_L = floatPreferencesKey("engine_displacement_l")
        val TANK_CAPACITY_L = floatPreferencesKey("tank_capacity_l")
        val VOLUMETRIC_EFFICIENCY_PCT = intPreferencesKey("volumetric_efficiency_pct")
        val FUEL_TRIM_FACTOR = floatPreferencesKey("fuel_trim_factor")
        val FUEL_PRICE_PER_L = floatPreferencesKey("fuel_price_per_l")
        val ACTIVE_VEHICLE_ID = longPreferencesKey("active_vehicle_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val REDLINE_RPM = intPreferencesKey("redline_rpm")
        val SHIFT_LIGHT_RPM = intPreferencesKey("shift_light_rpm")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val LAST_DEVICE_ADDRESS = stringPreferencesKey("last_device_address")
        val LAST_DEVICE_NAME = stringPreferencesKey("last_device_name")
    }

    val preferences: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        AppPreferences(
            displayMode = runCatching {
                DisplayMode.valueOf(prefs[Keys.DISPLAY_MODE] ?: DisplayMode.ANALOG.name)
            }.getOrDefault(DisplayMode.ANALOG),
            speedUnit = runCatching {
                SpeedUnit.valueOf(prefs[Keys.SPEED_UNIT] ?: SpeedUnit.KMH.name)
            }.getOrDefault(SpeedUnit.KMH),
            tempUnit = runCatching {
                TempUnit.valueOf(prefs[Keys.TEMP_UNIT] ?: TempUnit.CELSIUS.name)
            }.getOrDefault(TempUnit.CELSIUS),
            pressureUnit = runCatching {
                PressureUnit.valueOf(prefs[Keys.PRESSURE_UNIT] ?: PressureUnit.KPA.name)
            }.getOrDefault(PressureUnit.KPA),
            fuelType = runCatching {
                FuelType.valueOf(prefs[Keys.FUEL_TYPE] ?: FuelType.E20.name)
            }.getOrDefault(FuelType.E20),
            economyUnit = runCatching {
                EconomyUnit.valueOf(prefs[Keys.ECONOMY_UNIT] ?: EconomyUnit.KM_PER_L.name)
            }.getOrDefault(EconomyUnit.KM_PER_L),
            engineDisplacementL = (prefs[Keys.ENGINE_DISPLACEMENT_L] ?: 2.0f).coerceIn(0.05f, 8.0f),
            tankCapacityL = (prefs[Keys.TANK_CAPACITY_L] ?: 50f).coerceIn(3f, 180f),
            volumetricEfficiencyPct = (prefs[Keys.VOLUMETRIC_EFFICIENCY_PCT] ?: 82).coerceIn(50, 125),
            fuelTrimFactor = (prefs[Keys.FUEL_TRIM_FACTOR] ?: 1.0f).coerceIn(0.7f, 1.3f),
            fuelPricePerLiter = run {
                val raw = prefs[Keys.FUEL_PRICE_PER_L]
                when {
                    raw == null || raw < 20f -> 102.0f
                    else -> raw.coerceIn(10f, 250f)
                }
            },
            activeVehicleId = prefs[Keys.ACTIVE_VEHICLE_ID] ?: 0L,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            redlineRpm = (prefs[Keys.REDLINE_RPM] ?: 6500).coerceIn(3500, 15500),
            shiftLightRpm = (prefs[Keys.SHIFT_LIGHT_RPM] ?: 5800).coerceIn(2500, 15000),
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            lastDeviceAddress = prefs[Keys.LAST_DEVICE_ADDRESS] ?: "",
            lastDeviceName = prefs[Keys.LAST_DEVICE_NAME] ?: "",
        )
    }

    suspend fun setDisplayMode(mode: DisplayMode) {
        context.dataStore.edit { it[Keys.DISPLAY_MODE] = mode.name }
    }

    suspend fun setSpeedUnit(unit: SpeedUnit) {
        context.dataStore.edit { it[Keys.SPEED_UNIT] = unit.name }
    }

    suspend fun setTempUnit(unit: TempUnit) {
        context.dataStore.edit { it[Keys.TEMP_UNIT] = unit.name }
    }

    suspend fun setPressureUnit(unit: PressureUnit) {
        context.dataStore.edit { it[Keys.PRESSURE_UNIT] = unit.name }
    }

    suspend fun setFuelType(type: FuelType) {
        context.dataStore.edit { it[Keys.FUEL_TYPE] = type.name }
    }

    suspend fun setEconomyUnit(unit: EconomyUnit) {
        context.dataStore.edit { it[Keys.ECONOMY_UNIT] = unit.name }
    }

    suspend fun setEngineDisplacementL(liters: Float) {
        context.dataStore.edit { it[Keys.ENGINE_DISPLACEMENT_L] = liters.coerceIn(0.05f, 8.0f) }
    }

    suspend fun setTankCapacityL(liters: Float) {
        context.dataStore.edit { it[Keys.TANK_CAPACITY_L] = liters.coerceIn(3f, 180f) }
    }

    suspend fun setVolumetricEfficiencyPct(pct: Int) {
        context.dataStore.edit { it[Keys.VOLUMETRIC_EFFICIENCY_PCT] = pct.coerceIn(50, 125) }
    }

    suspend fun setFuelTrimFactor(factor: Float) {
        context.dataStore.edit { it[Keys.FUEL_TRIM_FACTOR] = factor.coerceIn(0.7f, 1.3f) }
    }

    suspend fun setFuelPricePerLiter(price: Float) {
        context.dataStore.edit { it[Keys.FUEL_PRICE_PER_L] = price.coerceIn(10f, 250f) }
    }

    suspend fun setActiveVehicleId(id: Long) {
        context.dataStore.edit { it[Keys.ACTIVE_VEHICLE_ID] = id }
    }

    suspend fun applyVehicleCalibration(
        vehicleId: Long,
        fuelType: FuelType,
        displacementL: Float,
        tankCapacityL: Float,
        vePct: Int,
        fuelTrim: Float,
        redlineRpm: Int,
        shiftLightRpm: Int,
    ) {
        context.dataStore.edit {
            it[Keys.ACTIVE_VEHICLE_ID] = vehicleId
            it[Keys.FUEL_TYPE] = fuelType.name
            it[Keys.ENGINE_DISPLACEMENT_L] = displacementL.coerceIn(0.05f, 8.0f)
            it[Keys.TANK_CAPACITY_L] = tankCapacityL.coerceIn(3f, 180f)
            it[Keys.VOLUMETRIC_EFFICIENCY_PCT] = vePct.coerceIn(50, 125)
            it[Keys.FUEL_TRIM_FACTOR] = fuelTrim.coerceIn(0.7f, 1.3f)
            it[Keys.REDLINE_RPM] = redlineRpm.coerceIn(3500, 15500)
            it[Keys.SHIFT_LIGHT_RPM] = shiftLightRpm.coerceIn(2500, 15000)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setRedlineRpm(rpm: Int) {
        context.dataStore.edit { it[Keys.REDLINE_RPM] = rpm.coerceIn(3500, 15500) }
    }

    suspend fun setShiftLightRpm(rpm: Int) {
        context.dataStore.edit { it[Keys.SHIFT_LIGHT_RPM] = rpm.coerceIn(2500, 15000) }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setLastDevice(name: String, address: String) {
        context.dataStore.edit {
            it[Keys.LAST_DEVICE_NAME] = name
            it[Keys.LAST_DEVICE_ADDRESS] = address
        }
    }
}
