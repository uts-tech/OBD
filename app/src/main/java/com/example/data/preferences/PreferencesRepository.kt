package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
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
        val FUEL_PRICE_PER_L = floatPreferencesKey("fuel_price_per_l")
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
                FuelType.valueOf(prefs[Keys.FUEL_TYPE] ?: FuelType.GASOLINE.name)
            }.getOrDefault(FuelType.GASOLINE),
            economyUnit = runCatching {
                EconomyUnit.valueOf(prefs[Keys.ECONOMY_UNIT] ?: EconomyUnit.L_PER_100KM.name)
            }.getOrDefault(EconomyUnit.L_PER_100KM),
            engineDisplacementL = (prefs[Keys.ENGINE_DISPLACEMENT_L] ?: 2.0f).coerceIn(0.6f, 8.0f),
            fuelPricePerLiter = (prefs[Keys.FUEL_PRICE_PER_L] ?: 1.65f).coerceIn(0.1f, 10.0f),
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            redlineRpm = (prefs[Keys.REDLINE_RPM] ?: 6500).coerceIn(4500, 9500),
            shiftLightRpm = (prefs[Keys.SHIFT_LIGHT_RPM] ?: 5800).coerceIn(3500, 9000),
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
        context.dataStore.edit { it[Keys.ENGINE_DISPLACEMENT_L] = liters.coerceIn(0.6f, 8.0f) }
    }

    suspend fun setFuelPricePerLiter(price: Float) {
        context.dataStore.edit { it[Keys.FUEL_PRICE_PER_L] = price.coerceIn(0.1f, 10.0f) }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setRedlineRpm(rpm: Int) {
        context.dataStore.edit { it[Keys.REDLINE_RPM] = rpm.coerceIn(4500, 9500) }
    }

    suspend fun setShiftLightRpm(rpm: Int) {
        context.dataStore.edit { it[Keys.SHIFT_LIGHT_RPM] = rpm.coerceIn(3500, 9000) }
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
