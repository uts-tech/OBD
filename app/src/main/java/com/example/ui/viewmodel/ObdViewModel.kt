package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.ApexDatabase
import com.example.data.db.TripEntity
import com.example.data.db.TripRepository
import com.example.data.location.LocationTracker
import com.example.data.model.ActiveTripState
import com.example.data.model.AppPreferences
import com.example.data.model.BluetoothDeviceItem
import com.example.data.model.ConnectionState
import com.example.data.model.DisplayMode
import com.example.data.model.DtcCode
import com.example.data.model.EconomyUnit
import com.example.data.model.EngineTelemetry
import com.example.data.model.FuelEconomySnapshot
import com.example.data.model.FuelType
import com.example.data.model.GeoPoint
import com.example.data.model.PeakTelemetry
import com.example.data.model.PressureUnit
import com.example.data.model.SpeedUnit
import com.example.data.model.TelemetryHistory
import com.example.data.model.TempUnit
import com.example.data.model.TerminalEntry
import com.example.data.model.ThemeMode
import com.example.data.obd.FuelEconomyCalculator
import com.example.data.obd.ObdBluetoothManager
import com.example.data.preferences.PreferencesRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ObdViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepository = PreferencesRepository(application.applicationContext)
    private val btManager = ObdBluetoothManager(application.applicationContext)
    private val locationTracker = LocationTracker(application.applicationContext)
    private val tripRepository = TripRepository(ApexDatabase.getInstance(application.applicationContext).tripDao())

    val preferences: StateFlow<AppPreferences> = prefsRepository.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = AppPreferences(),
        )

    val connectionState: StateFlow<ConnectionState> = btManager.connectionState
    val telemetry: StateFlow<EngineTelemetry> = btManager.telemetry
    val pairedDevices: StateFlow<List<BluetoothDeviceItem>> = btManager.pairedDevices
    val discoveredDevices: StateFlow<List<BluetoothDeviceItem>> = btManager.discoveredDevices
    val isScanning: StateFlow<Boolean> = btManager.isScanning
    val terminalLog: StateFlow<List<TerminalEntry>> = btManager.terminalLog

    val savedTrips: StateFlow<List<TripEntity>> = tripRepository.allTrips
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    private val _peaks = MutableStateFlow(PeakTelemetry())
    val peaks: StateFlow<PeakTelemetry> = _peaks.asStateFlow()

    private val _history = MutableStateFlow(TelemetryHistory())
    val history: StateFlow<TelemetryHistory> = _history.asStateFlow()

    private val _fuelEconomy = MutableStateFlow(FuelEconomySnapshot())
    val fuelEconomy: StateFlow<FuelEconomySnapshot> = _fuelEconomy.asStateFlow()

    private val _activeTrip = MutableStateFlow(ActiveTripState())
    val activeTrip: StateFlow<ActiveTripState> = _activeTrip.asStateFlow()

    private val _currentLocation = MutableStateFlow<GeoPoint?>(null)
    val currentLocation: StateFlow<GeoPoint?> = _currentLocation.asStateFlow()

    private val _selectedTripId = MutableStateFlow<Long?>(null)
    val selectedTripId: StateFlow<Long?> = _selectedTripId.asStateFlow()

    private val _selectedTripPoints = MutableStateFlow<List<GeoPoint>>(emptyList())
    val selectedTripPoints: StateFlow<List<GeoPoint>> = _selectedTripPoints.asStateFlow()

    private val _hasLocationPermission = MutableStateFlow(locationTracker.hasLocationPermission())
    val hasLocationPermission: StateFlow<Boolean> = _hasLocationPermission.asStateFlow()

    private val _dtcCodes = MutableStateFlow<List<DtcCode>>(emptyList())
    val dtcCodes: StateFlow<List<DtcCode>> = _dtcCodes.asStateFlow()

    private val _isBusyDiagnostics = MutableStateFlow(false)
    val isBusyDiagnostics: StateFlow<Boolean> = _isBusyDiagnostics.asStateFlow()

    private val _diagnosticMessage = MutableStateFlow<String?>(null)
    val diagnosticMessage: StateFlow<String?> = _diagnosticMessage.asStateFlow()

    private val _hasBtPermission = MutableStateFlow(btManager.hasBluetoothPermissions())
    val hasBtPermission: StateFlow<Boolean> = _hasBtPermission.asStateFlow()

    private val _isBtEnabled = MutableStateFlow(btManager.isBluetoothEnabled())
    val isBtEnabled: StateFlow<Boolean> = _isBtEnabled.asStateFlow()

    private val _isBtAvailable = MutableStateFlow(btManager.isBluetoothAvailable())
    val isBtAvailable: StateFlow<Boolean> = _isBtAvailable.asStateFlow()

    private var locationJob: Job? = null
    private var timerJob: Job? = null
    private var selectedTripJob: Job? = null
    private var lastTelemetrySampleMs: Long = 0L
    private var simDistanceMeters: Double = 0.0
    private var lastRecordedPointMs: Long = 0L
    private var lastRealGeoPoint: GeoPoint? = null
    private var tripStartedWithSimulation: Boolean = false

    init {
        refreshBluetoothState()
        refreshLocationPermission()

        viewModelScope.launch {
            btManager.telemetry.collect { snap ->
                if (!snap.hasData) {
                    lastTelemetrySampleMs = 0L
                    return@collect
                }
                val now = snap.lastUpdatedMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                val deltaSec = if (lastTelemetrySampleMs > 0L) {
                    ((now - lastTelemetrySampleMs) / 1000.0).coerceIn(0.0, 3.0)
                } else {
                    0.0
                }
                lastTelemetrySampleMs = now

                val prefs = preferences.value
                val fuelComp = FuelEconomyCalculator.compute(
                    telemetry = snap,
                    fuelType = prefs.fuelType,
                    engineDisplacementL = prefs.engineDisplacementL,
                )

                val obdDistDeltaKm = if (deltaSec > 0.0 && (snap.speedKmh ?: 0) > 0) {
                    (snap.speedKmh ?: 0) * (deltaSec / 3600.0)
                } else {
                    0.0
                }
                val fuelDeltaLiters = if (deltaSec > 0.0 && fuelComp != null) {
                    fuelComp.fuelFlowLph * (deltaSec / 3600.0)
                } else {
                    0.0
                }

                // Update session fuel economy integrator
                val prevFuel = _fuelEconomy.value
                val isSim = connectionState.value is ConnectionState.Simulation
                val newSessionFuel = prevFuel.sessionFuelLiters + fuelDeltaLiters
                val newSessionDist = prevFuel.sessionDistanceKm + obdDistDeltaKm
                val newSessionAvg = FuelEconomyCalculator.computeAverageLPer100km(newSessionFuel, newSessionDist)

                _fuelEconomy.value = FuelEconomySnapshot(
                    fuelFlowLph = fuelComp?.fuelFlowLph,
                    instantLPer100km = fuelComp?.instantLPer100km,
                    avgLPer100km = newSessionAvg,
                    sessionFuelLiters = newSessionFuel,
                    sessionDistanceKm = newSessionDist,
                    estimatedCost = newSessionFuel * prefs.fuelPricePerLiter,
                    isIdleMode = fuelComp?.isIdleMode ?: ((snap.speedKmh ?: 0) < 3),
                    usingSpeedDensityFallback = fuelComp?.usedSpeedDensityFallback ?: false,
                )

                // Advance simulated vehicle route when Safety Simulation Mode is running
                if (isSim && deltaSec > 0.0) {
                    simDistanceMeters += obdDistDeltaKm * 1000.0
                    val (simLat, simLon) = FuelEconomyCalculator.simulatedRoutePoint(simDistanceMeters)
                    val simPoint = GeoPoint(
                        latitude = simLat,
                        longitude = simLon,
                        altitudeM = 28.0,
                        speedKmh = snap.speedKmh ?: 0,
                        rpm = snap.rpm ?: 0,
                        instantLPer100km = fuelComp?.instantLPer100km,
                        fuelFlowLph = fuelComp?.fuelFlowLph,
                        timestampMs = now,
                    )
                    _currentLocation.value = simPoint
                    if (_activeTrip.value.isRecording && (now - lastRecordedPointMs >= 750L)) {
                        appendTripPoint(simPoint, usePointDistance = false)
                        lastRecordedPointMs = now
                    }
                }

                // Update active trip totals from OBD2 fuel integrator
                if (_activeTrip.value.isRecording) {
                    _activeTrip.update { t ->
                        val nextFuel = t.fuelUsedLiters + fuelDeltaLiters
                        val nextDist = if (isSim || !hasLocationPermission.value || lastRealGeoPoint == null) {
                            t.distanceKm + obdDistDeltaKm
                        } else {
                            t.distanceKm
                        }
                        val nextAvg = FuelEconomyCalculator.computeAverageLPer100km(nextFuel, nextDist)
                        t.copy(
                            fuelUsedLiters = nextFuel,
                            distanceKm = nextDist,
                            avgLPer100km = nextAvg,
                            maxSpeedKmh = maxOf(t.maxSpeedKmh, snap.speedKmh ?: 0),
                            maxRpm = maxOf(t.maxRpm, snap.rpm ?: 0),
                            estimatedCost = nextFuel * prefs.fuelPricePerLiter,
                        )
                    }
                }

                // Peaks
                _peaks.update { p ->
                    val v = snap.batteryVoltage
                    p.copy(
                        maxRpm = maxOf(p.maxRpm, snap.rpm ?: 0),
                        maxSpeedKmh = maxOf(p.maxSpeedKmh, snap.speedKmh ?: 0),
                        maxCoolantC = maxOf(p.maxCoolantC, snap.coolantTempC ?: Int.MIN_VALUE).coerceAtLeast(0),
                        maxLoadPct = maxOf(p.maxLoadPct, snap.engineLoadPct ?: 0),
                        maxThrottlePct = maxOf(p.maxThrottlePct, snap.throttlePct ?: 0),
                        maxMapKpa = maxOf(p.maxMapKpa, snap.mapKpa ?: 0),
                        maxMafGps = maxOf(p.maxMafGps, snap.mafGramsPerSec ?: 0f),
                        minVoltage = if (v != null) minOf(p.minVoltage ?: v, v) else p.minVoltage,
                        maxVoltage = if (v != null) maxOf(p.maxVoltage ?: v, v) else p.maxVoltage,
                    )
                }

                // Rolling sparkline history
                _history.update { h ->
                    val maxLen = 42
                    h.copy(
                        rpm = appendLimited(h.rpm, snap.rpm?.toFloat(), maxLen),
                        speedKmh = appendLimited(h.speedKmh, snap.speedKmh?.toFloat(), maxLen),
                        throttlePct = appendLimited(h.throttlePct, snap.throttlePct?.toFloat(), maxLen),
                        coolantC = appendLimited(h.coolantC, snap.coolantTempC?.toFloat(), maxLen),
                        loadPct = appendLimited(h.loadPct, snap.engineLoadPct?.toFloat(), maxLen),
                        mapKpa = appendLimited(h.mapKpa, snap.mapKpa?.toFloat(), maxLen),
                        fuelEconomyLPer100 = appendLimited(h.fuelEconomyLPer100, fuelComp?.instantLPer100km, maxLen),
                    )
                }
            }
        }
    }

    private fun appendLimited(list: List<Float>, value: Float?, maxLen: Int): List<Float> {
        if (value == null) return list
        val updated = list + value
        return if (updated.size > maxLen) updated.takeLast(maxLen) else updated
    }

    fun requiredBluetoothPermissions(): Array<String> = btManager.requiredPermissions()
    fun requiredLocationPermissions(): Array<String> = locationTracker.requiredPermissions()

    fun refreshBluetoothState() {
        _hasBtPermission.value = btManager.hasBluetoothPermissions()
        _isBtAvailable.value = btManager.isBluetoothAvailable()
        _isBtEnabled.value = btManager.isBluetoothEnabled()
        if (_hasBtPermission.value && _isBtEnabled.value) {
            btManager.refreshPairedDevices()
        }
    }

    fun refreshLocationPermission() {
        val granted = locationTracker.hasLocationPermission()
        _hasLocationPermission.value = granted
        if (granted) {
            startLocationUpdates()
        }
    }

    private fun startLocationUpdates() {
        if (locationJob?.isActive == true) return
        locationJob = viewModelScope.launch {
            locationTracker.locationUpdates(intervalMs = 1500L).collect { loc ->
                if (connectionState.value is ConnectionState.Simulation) return@collect
                val snap = telemetry.value
                val fuel = _fuelEconomy.value
                val point = GeoPoint(
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    altitudeM = loc.altitude,
                    speedKmh = snap.speedKmh ?: (loc.speed * 3.6f).toInt().coerceAtLeast(0),
                    rpm = snap.rpm ?: 0,
                    instantLPer100km = fuel.instantLPer100km,
                    fuelFlowLph = fuel.fuelFlowLph,
                    timestampMs = System.currentTimeMillis(),
                )
                _currentLocation.value = point
                if (_activeTrip.value.isRecording) {
                    appendTripPoint(point, usePointDistance = true)
                }
            }
        }
    }

    private fun appendTripPoint(point: GeoPoint, usePointDistance: Boolean) {
        val prev = lastRealGeoPoint
        val extraKm = if (usePointDistance && prev != null) {
            val d = FuelEconomyCalculator.haversineKm(prev.latitude, prev.longitude, point.latitude, point.longitude)
            if (d in 0.002..0.5) d else 0.0
        } else {
            0.0
        }
        if (usePointDistance) lastRealGeoPoint = point

        _activeTrip.update { trip ->
            val updatedPoints = (trip.points + point).takeLast(1200)
            val newDist = trip.distanceKm + extraKm
            val newAvg = FuelEconomyCalculator.computeAverageLPer100km(trip.fuelUsedLiters, newDist)
            trip.copy(
                distanceKm = newDist,
                avgLPer100km = newAvg,
                points = updatedPoints,
                maxSpeedKmh = maxOf(trip.maxSpeedKmh, point.speedKmh),
                maxRpm = maxOf(trip.maxRpm, point.rpm),
            )
        }
    }

    fun startTripRecording() {
        if (_activeTrip.value.isRecording) return
        _selectedTripId.value = null
        _selectedTripPoints.value = emptyList()
        lastRealGeoPoint = _currentLocation.value
        lastRecordedPointMs = 0L
        tripStartedWithSimulation = connectionState.value is ConnectionState.Simulation
        val startMs = System.currentTimeMillis()
        val initialPoints = _currentLocation.value?.let { listOf(it) } ?: emptyList()

        _activeTrip.value = ActiveTripState(
            isRecording = true,
            startTimeMs = startMs,
            points = initialPoints,
        )

        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive && _activeTrip.value.isRecording) {
                val elapsed = ((System.currentTimeMillis() - startMs) / 1000L).coerceAtLeast(0L)
                _activeTrip.update { it.copy(elapsedSeconds = elapsed) }
                delay(1000L)
            }
        }
    }

    fun stopAndSaveTrip() {
        val snapshot = _activeTrip.value
        if (!snapshot.isRecording) return
        timerJob?.cancel()
        timerJob = null
        _activeTrip.value = ActiveTripState()

        val endMs = System.currentTimeMillis()
        val hasMeaningfulData = snapshot.points.size >= 2 || snapshot.distanceKm >= 0.01 || snapshot.fuelUsedLiters >= 0.005
        if (!hasMeaningfulData) return

        val prefs = preferences.value
        viewModelScope.launch {
            val savedId = tripRepository.saveCompletedTrip(
                startTimeMs = snapshot.startTimeMs,
                endTimeMs = endMs,
                distanceKm = snapshot.distanceKm,
                fuelUsedLiters = snapshot.fuelUsedLiters,
                avgLPer100km = snapshot.avgLPer100km,
                maxSpeedKmh = snapshot.maxSpeedKmh,
                maxRpm = snapshot.maxRpm,
                fuelType = prefs.fuelType.label,
                estimatedCost = snapshot.estimatedCost,
                isSimulation = tripStartedWithSimulation || connectionState.value is ConnectionState.Simulation,
                points = snapshot.points,
            )
            selectSavedTrip(savedId)
        }
    }

    fun selectSavedTrip(tripId: Long?) {
        _selectedTripId.value = tripId
        selectedTripJob?.cancel()
        if (tripId == null) {
            _selectedTripPoints.value = emptyList()
            return
        }
        selectedTripJob = viewModelScope.launch {
            tripRepository.observeRoutePoints(tripId).collect { pts ->
                _selectedTripPoints.value = pts
            }
        }
    }

    fun deleteTrip(tripId: Long) {
        viewModelScope.launch {
            if (_selectedTripId.value == tripId) {
                selectSavedTrip(null)
            }
            tripRepository.deleteTrip(tripId)
        }
    }

    fun startDiscovery() {
        refreshBluetoothState()
        btManager.startDiscovery()
    }

    fun stopDiscovery() {
        btManager.stopDiscovery()
    }

    fun connectDevice(device: BluetoothDeviceItem) {
        viewModelScope.launch {
            prefsRepository.setLastDevice(device.name, device.address)
        }
        btManager.connect(device)
    }

    fun disconnect() {
        btManager.disconnect()
        _history.value = TelemetryHistory()
        _fuelEconomy.value = FuelEconomySnapshot()
        lastTelemetrySampleMs = 0L
    }

    fun setBenchSimulationEnabled(enabled: Boolean) {
        if (enabled) {
            resetPeaks()
            _fuelEconomy.value = FuelEconomySnapshot()
            simDistanceMeters = 0.0
            lastTelemetrySampleMs = 0L
            btManager.startBenchSimulation()
        } else {
            if (_activeTrip.value.isRecording && tripStartedWithSimulation) {
                stopAndSaveTrip()
            }
            btManager.stopSimulation()
            _history.value = TelemetryHistory()
            _fuelEconomy.value = FuelEconomySnapshot()
            lastTelemetrySampleMs = 0L
        }
    }

    fun resetPeaks() {
        _peaks.value = PeakTelemetry()
        _fuelEconomy.update {
            it.copy(sessionFuelLiters = 0.0, sessionDistanceKm = 0.0, avgLPer100km = null, estimatedCost = 0.0)
        }
    }

    fun setDisplayMode(mode: DisplayMode) {
        viewModelScope.launch { prefsRepository.setDisplayMode(mode) }
    }

    fun setSpeedUnit(unit: SpeedUnit) {
        viewModelScope.launch { prefsRepository.setSpeedUnit(unit) }
    }

    fun setTempUnit(unit: TempUnit) {
        viewModelScope.launch { prefsRepository.setTempUnit(unit) }
    }

    fun setPressureUnit(unit: PressureUnit) {
        viewModelScope.launch { prefsRepository.setPressureUnit(unit) }
    }

    fun setFuelType(type: FuelType) {
        viewModelScope.launch { prefsRepository.setFuelType(type) }
    }

    fun setEconomyUnit(unit: EconomyUnit) {
        viewModelScope.launch { prefsRepository.setEconomyUnit(unit) }
    }

    fun setEngineDisplacementL(liters: Float) {
        viewModelScope.launch { prefsRepository.setEngineDisplacementL(liters) }
    }

    fun setFuelPricePerLiter(price: Float) {
        viewModelScope.launch { prefsRepository.setFuelPricePerLiter(price) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepository.setThemeMode(mode) }
    }

    fun setRedlineRpm(rpm: Int) {
        viewModelScope.launch { prefsRepository.setRedlineRpm(rpm) }
    }

    fun setShiftLightRpm(rpm: Int) {
        viewModelScope.launch { prefsRepository.setShiftLightRpm(rpm) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setKeepScreenOn(enabled) }
    }

    fun readDtcs() {
        viewModelScope.launch {
            _isBusyDiagnostics.value = true
            _diagnosticMessage.value = null
            val codes = btManager.readDtcs()
            _dtcCodes.value = codes
            _diagnosticMessage.value = when {
                connectionState.value is ConnectionState.Disconnected ->
                    "Connect an OBD2 scanner before reading trouble codes."
                codes.isEmpty() -> "Scan complete — no stored trouble codes found."
                else -> "Found ${codes.size} trouble code${if (codes.size == 1) "" else "s"}."
            }
            _isBusyDiagnostics.value = false
        }
    }

    fun clearDtcs() {
        viewModelScope.launch {
            _isBusyDiagnostics.value = true
            _diagnosticMessage.value = null
            val ok = btManager.clearDtcs()
            if (ok) {
                _dtcCodes.value = emptyList()
                _diagnosticMessage.value = "Mode 04 sent — trouble codes cleared and MIL reset."
            } else {
                _diagnosticMessage.value = "Unable to clear codes. Verify ignition is ON and scanner is connected."
            }
            _isBusyDiagnostics.value = false
        }
    }

    fun sendCustomCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            btManager.sendCommand(trimmed, logToTerminal = true)
        }
    }

    fun clearTerminal() {
        btManager.clearTerminal()
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        locationJob?.cancel()
        selectedTripJob?.cancel()
        btManager.release()
    }
}
