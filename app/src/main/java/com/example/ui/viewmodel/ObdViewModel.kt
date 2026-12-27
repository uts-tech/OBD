package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiAssessmentUiState
import com.example.data.ai.AiChatMessage
import com.example.data.ai.AiChatUiState
import com.example.data.ai.EngineAiAssistant
import com.example.data.ai.EngineAlert
import com.example.data.ai.EngineAnomalyMonitor
import com.example.data.db.ApexDatabase
import com.example.data.db.FuelUpEntity
import com.example.data.db.FuelUpRepository
import com.example.data.db.TripEntity
import com.example.data.db.TripRepository
import com.example.data.db.VehicleEntity
import com.example.data.db.VehicleRepository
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
import com.example.data.model.VehicleCategory
import com.example.data.obd.FuelEconomyCalculator
import com.example.data.obd.FuelLogCalculator
import com.example.data.obd.FuelUpComputedMetrics
import com.example.data.obd.ObdBluetoothManager
import com.example.data.obd.ObdProtocol
import com.example.data.obd.VehicleFuelSummary
import com.example.data.preferences.PreferencesRepository
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ObdViewModel(application: Application) : AndroidViewModel(application) {

    private val database = ApexDatabase.getInstance(application.applicationContext)
    private val prefsRepository = PreferencesRepository(application.applicationContext)
    private val btManager = ObdBluetoothManager(application.applicationContext)
    private val locationTracker = LocationTracker(application.applicationContext)
    private val tripRepository = TripRepository(database.tripDao())
    private val vehicleRepository = VehicleRepository(database.vehicleDao())
    private val fuelUpRepository = FuelUpRepository(database.fuelUpDao())
    private val aiAssistant = EngineAiAssistant()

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
    val detectedVin: StateFlow<String?> = btManager.detectedVin

    val savedTrips: StateFlow<List<TripEntity>> = tripRepository.allTrips
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    val vehicles: StateFlow<List<VehicleEntity>> = vehicleRepository.allVehicles
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    val activeVehicle: StateFlow<VehicleEntity?> = combine(vehicles, preferences) { list, prefs ->
        list.firstOrNull { it.id == prefs.activeVehicleId }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
    )

    val allFuelUps: StateFlow<List<FuelUpEntity>> = fuelUpRepository.allFuelUps
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    private val _selectedFuelVehicleId = MutableStateFlow<Long?>(null)
    val selectedFuelVehicleId: StateFlow<Long?> = _selectedFuelVehicleId.asStateFlow()

    private val _selectedTripVehicleId = MutableStateFlow<Long?>(null)
    val selectedTripVehicleId: StateFlow<Long?> = _selectedTripVehicleId.asStateFlow()

    val fuelLogData: StateFlow<Pair<List<FuelUpComputedMetrics>, VehicleFuelSummary>> =
        combine(allFuelUps, _selectedFuelVehicleId) { entries, filterId ->
            if (filterId != null) {
                FuelLogCalculator.computePerVehicle(entries.filter { it.vehicleId == filterId })
            } else {
                // Compute averages strictly per vehicle, then merge rows newest-first and aggregate summaries
                val grouped = entries.groupBy { it.vehicleId }
                val allComputed = mutableListOf<FuelUpComputedMetrics>()
                var totalLiters = 0.0
                var totalCost = 0.0
                var totalDist = 0.0
                var weightedDistForAvg = 0.0
                var weightedLitersForAvg = 0.0
                var weightedCostForAvg = 0.0
                grouped.values.forEach { vEntries ->
                    val (metrics, summary) = FuelLogCalculator.computePerVehicle(vEntries)
                    allComputed.addAll(metrics)
                    totalLiters += summary.totalLiters
                    totalCost += summary.totalCost
                    totalDist += summary.totalDistanceKm
                    if (summary.avgKmPerLiter != null && summary.totalDistanceKm > 0.0) {
                        val measuredLiters = summary.totalDistanceKm / summary.avgKmPerLiter
                        weightedDistForAvg += summary.totalDistanceKm
                        weightedLitersForAvg += measuredLiters
                        if (summary.avgCostPerKm != null) {
                            weightedCostForAvg += summary.avgCostPerKm * summary.totalDistanceKm
                        }
                    }
                }
                val combinedAvgKmpl = if (weightedDistForAvg > 0.0 && weightedLitersForAvg > 0.0) {
                    (weightedDistForAvg / weightedLitersForAvg).toFloat().coerceIn(0.5f, 150f)
                } else null
                val combinedAvgL100 = if (weightedDistForAvg > 0.0 && weightedLitersForAvg > 0.0) {
                    ((weightedLitersForAvg / weightedDistForAvg) * 100.0).toFloat().coerceIn(0.5f, 99.9f)
                } else null
                val combinedCostKm = if (weightedDistForAvg > 0.0) weightedCostForAvg / weightedDistForAvg else null
                val sortedAll = allComputed.sortedWith(
                    compareByDescending<FuelUpComputedMetrics> { it.entry.timestampMs }
                        .thenByDescending { it.entry.odometerKm }
                )
                val lastMeasured = sortedAll.firstOrNull { it.kmPerLiter != null }
                sortedAll to VehicleFuelSummary(
                    totalLiters = totalLiters,
                    totalCost = totalCost,
                    totalDistanceKm = totalDist,
                    avgKmPerLiter = combinedAvgKmpl,
                    avgLPer100km = combinedAvgL100,
                    lastKmPerLiter = lastMeasured?.kmPerLiter,
                    lastLPer100km = lastMeasured?.lPer100km,
                    avgCostPerKm = combinedCostKm,
                    fillCount = entries.size,
                )
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList<FuelUpComputedMetrics>() to VehicleFuelSummary(),
        )

    val filteredTrips: StateFlow<List<TripEntity>> =
        combine(savedTrips, _selectedTripVehicleId) { trips, filterId ->
            if (filterId == null) trips else trips.filter { it.vehicleId == filterId }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    private val _vinStatusMessage = MutableStateFlow<String?>(null)
    val vinStatusMessage: StateFlow<String?> = _vinStatusMessage.asStateFlow()

    private val _isReadingVin = MutableStateFlow(false)
    val isReadingVin: StateFlow<Boolean> = _isReadingVin.asStateFlow()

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

    val engineAlerts: StateFlow<List<EngineAlert>> = combine(
        telemetry,
        history,
        dtcCodes,
        activeVehicle,
        preferences,
    ) { snap, hist, dtcs, vehicle, prefs ->
        EngineAnomalyMonitor.evaluate(
            telemetry = snap,
            history = hist,
            dtcCodes = dtcs,
            activeVehicle = vehicle,
            preferences = prefs,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList(),
    )

    private val _aiAssessmentState = MutableStateFlow<AiAssessmentUiState>(AiAssessmentUiState.Idle)
    val aiAssessmentState: StateFlow<AiAssessmentUiState> = _aiAssessmentState.asStateFlow()

    private val _aiChatMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiChatMessages: StateFlow<List<AiChatMessage>> = _aiChatMessages.asStateFlow()

    private val _aiChatState = MutableStateFlow<AiChatUiState>(AiChatUiState.Idle)
    val aiChatState: StateFlow<AiChatUiState> = _aiChatState.asStateFlow()

    private val aiChatHistory = mutableListOf<Content>()
    private var nextAiMessageId = 1L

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

        // Keep simulation profile synced with active vehicle category (car vs two-wheeler)
        viewModelScope.launch {
            activeVehicle.collect { vehicle ->
                val isTwoWheeler = vehicle?.category == VehicleCategory.TWO_WHEELER.name
                btManager.setTwoWheelerSimulation(isTwoWheeler)
            }
        }

        // Auto-match and activate a saved Vehicle Profile when a real VIN is detected
        viewModelScope.launch {
            btManager.detectedVin.collect { vin ->
                if (vin.isNullOrBlank()) return@collect
                val matched = vehicleRepository.findByVin(vin)
                if (matched != null) {
                    selectVehicle(matched)
                    _vinStatusMessage.value = "Auto-matched profile: ${matched.name}"
                } else {
                    val year = ObdProtocol.decodeModelYearFromVin(vin)
                    _vinStatusMessage.value = if (year != null) {
                        "VIN detected ($year model) — save as a vehicle profile below."
                    } else {
                        "VIN detected — save as a vehicle profile below."
                    }
                }
            }
        }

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
                val vehicle = activeVehicle.value
                val effectiveFuelType = vehicle?.let {
                    runCatching { FuelType.valueOf(it.fuelType) }.getOrDefault(prefs.fuelType)
                } ?: prefs.fuelType
                val effectiveDisplacement = vehicle?.engineDisplacementL ?: prefs.engineDisplacementL
                val effectiveTankL = vehicle?.tankCapacityL ?: prefs.tankCapacityL
                val effectiveVe = (vehicle?.volumetricEfficiencyPct ?: prefs.volumetricEfficiencyPct) / 100f
                val effectiveTrim = vehicle?.fuelTrimFactor ?: prefs.fuelTrimFactor

                val fuelComp = FuelEconomyCalculator.compute(
                    telemetry = snap,
                    fuelType = effectiveFuelType,
                    engineDisplacementL = effectiveDisplacement,
                    volumetricEfficiency = effectiveVe,
                    fuelTrimFactor = effectiveTrim,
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

                val prevFuel = _fuelEconomy.value
                val isSim = connectionState.value is ConnectionState.Simulation
                val newSessionFuel = prevFuel.sessionFuelLiters + fuelDeltaLiters
                val newSessionDist = prevFuel.sessionDistanceKm + obdDistDeltaKm
                val newSessionAvg = FuelEconomyCalculator.computeAverageLPer100km(newSessionFuel, newSessionDist)
                val rangeBasis = newSessionAvg ?: fuelComp?.instantLPer100km
                val estRange = FuelEconomyCalculator.estimateRangeKm(
                    tankCapacityL = effectiveTankL,
                    fuelLevelPct = snap.fuelLevelPct,
                    avgLPer100km = rangeBasis,
                )

                _fuelEconomy.value = FuelEconomySnapshot(
                    fuelFlowLph = fuelComp?.fuelFlowLph,
                    instantLPer100km = fuelComp?.instantLPer100km,
                    avgLPer100km = newSessionAvg,
                    sessionFuelLiters = newSessionFuel,
                    sessionDistanceKm = newSessionDist,
                    estimatedCost = newSessionFuel * prefs.fuelPricePerLiter,
                    estimatedRangeKm = estRange,
                    isIdleMode = fuelComp?.isIdleMode ?: ((snap.speedKmh ?: 0) < 3),
                    usingSpeedDensityFallback = fuelComp?.usedSpeedDensityFallback ?: false,
                )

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

    // --- Vehicle Profile & VIN Management ---

    fun selectVehicle(vehicle: VehicleEntity) {
        viewModelScope.launch {
            val ft = runCatching { FuelType.valueOf(vehicle.fuelType) }.getOrDefault(FuelType.E20)
            prefsRepository.applyVehicleCalibration(
                vehicleId = vehicle.id,
                fuelType = ft,
                displacementL = vehicle.engineDisplacementL,
                tankCapacityL = vehicle.tankCapacityL,
                vePct = vehicle.volumetricEfficiencyPct,
                fuelTrim = vehicle.fuelTrimFactor,
                redlineRpm = vehicle.redlineRpm,
                shiftLightRpm = vehicle.shiftLightRpm,
            )
            btManager.setTwoWheelerSimulation(vehicle.category == VehicleCategory.TWO_WHEELER.name)
            _vinStatusMessage.value = "Active vehicle: ${vehicle.name}"
        }
    }

    // --- Fuel-Up Log & Per-Vehicle Filters ---

    fun setFuelLogVehicleFilter(vehicleId: Long?) {
        _selectedFuelVehicleId.value = vehicleId
    }

    fun setTripVehicleFilter(vehicleId: Long?) {
        _selectedTripVehicleId.value = vehicleId
    }

    fun saveFuelUp(entry: FuelUpEntity) {
        viewModelScope.launch {
            fuelUpRepository.saveFuelUp(entry)
        }
    }

    fun deleteFuelUp(id: Long) {
        viewModelScope.launch {
            fuelUpRepository.deleteFuelUp(id)
        }
    }

    fun saveVehicleProfile(vehicle: VehicleEntity, activateAfterSave: Boolean = true) {
        viewModelScope.launch {
            val id = vehicleRepository.saveVehicle(vehicle)
            if (activateAfterSave) {
                val saved = vehicle.copy(id = id)
                selectVehicle(saved)
            }
        }
    }

    fun deleteVehicleProfile(vehicleId: Long) {
        viewModelScope.launch {
            vehicleRepository.deleteVehicle(vehicleId)
            if (preferences.value.activeVehicleId == vehicleId) {
                prefsRepository.setActiveVehicleId(0L)
            }
        }
    }

    fun readVinFromScanner(onResult: ((String?) -> Unit)? = null) {
        viewModelScope.launch {
            _isReadingVin.value = true
            val vin = btManager.readVin()
            _isReadingVin.value = false
            _vinStatusMessage.value = if (vin != null) {
                val year = ObdProtocol.decodeModelYearFromVin(vin)
                if (year != null) "VIN read: $vin ($year)" else "VIN read: $vin"
            } else if (connectionState.value is ConnectionState.Disconnected) {
                "Connect an OBD2 scanner to read VIN (Mode 09 PID 02)."
            } else {
                "Vehicle ECU did not return a VIN for Mode 0902."
            }
            onResult?.invoke(vin)
        }
    }

    // --- Trip Recording ---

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
        val activeV = activeVehicle.value
        val vId = activeV?.id ?: 0L
        val vName = activeV?.name ?: ""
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
                vehicleId = vId,
                vehicleName = vName,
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

    // --- Bluetooth & Simulation ---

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
        _vinStatusMessage.value = null
        lastTelemetrySampleMs = 0L
    }

    fun setBenchSimulationEnabled(enabled: Boolean) {
        if (enabled) {
            resetPeaks()
            _fuelEconomy.value = FuelEconomySnapshot()
            simDistanceMeters = 0.0
            lastTelemetrySampleMs = 0L
            val isBike = activeVehicle.value?.category == VehicleCategory.TWO_WHEELER.name
            btManager.startBenchSimulation(twoWheeler = isBike)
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

    // --- Preferences ---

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

    fun setTankCapacityL(liters: Float) {
        viewModelScope.launch { prefsRepository.setTankCapacityL(liters) }
    }

    fun setVolumetricEfficiencyPct(pct: Int) {
        viewModelScope.launch { prefsRepository.setVolumetricEfficiencyPct(pct) }
    }

    fun setFuelTrimFactor(factor: Float) {
        viewModelScope.launch { prefsRepository.setFuelTrimFactor(factor) }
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

    // --- Diagnostics ---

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

    // --- AI Engine Diagnostics & Reasoning ---

    private fun buildCurrentTelemetryContext(): String {
        return EngineAnomalyMonitor.buildTelemetryContext(
            connectionState = connectionState.value,
            telemetry = telemetry.value,
            history = history.value,
            fuelEconomy = fuelEconomy.value,
            dtcCodes = dtcCodes.value,
            activeVehicle = activeVehicle.value,
            preferences = preferences.value,
            alerts = engineAlerts.value,
        )
    }

    fun analyzeEngineWithAi(focusAlert: EngineAlert? = null) {
        if (_aiAssessmentState.value is AiAssessmentUiState.Loading) return
        viewModelScope.launch {
            _aiAssessmentState.value = AiAssessmentUiState.Loading
            try {
                val context = buildCurrentTelemetryContext()
                val assessment = aiAssistant.analyzeTelemetry(
                    telemetryContext = context,
                    focusAlert = focusAlert,
                )
                _aiAssessmentState.value = AiAssessmentUiState.Success(assessment)
            } catch (e: TimeoutCancellationException) {
                Log.e("ObdViewModel", "AI engine analysis timed out", e)
                _aiAssessmentState.value = AiAssessmentUiState.Error(
                    "Analysis timed out. Check your connection and try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ObdViewModel", "AI engine analysis failed", e)
                _aiAssessmentState.value = AiAssessmentUiState.Error(
                    e.localizedMessage ?: "Unable to analyze engine telemetry."
                )
            }
        }
    }

    fun sendAiQuestion(rawQuestion: String) {
        val question = rawQuestion.trim()
        if (question.isEmpty()) return
        if (_aiChatState.value is AiChatUiState.Loading || _aiChatState.value is AiChatUiState.Streaming) return

        val userMsgId = nextAiMessageId++
        val assistantMsgId = nextAiMessageId++
        _aiChatMessages.update {
            it + AiChatMessage(id = userMsgId, isUser = true, text = question)
        }
        _aiChatState.value = AiChatUiState.Loading

        viewModelScope.launch {
            try {
                val context = buildCurrentTelemetryContext()
                var messageInserted = false
                val replyText = aiAssistant.sendChatMessageStream(
                    history = aiChatHistory.toList(),
                    telemetryContext = context,
                    userQuestion = question,
                    onDelta = { accumulated ->
                        _aiChatState.value = AiChatUiState.Streaming
                        _aiChatMessages.update { list ->
                            if (!messageInserted) {
                                messageInserted = true
                                list + AiChatMessage(
                                    id = assistantMsgId,
                                    isUser = false,
                                    text = accumulated,
                                    isStreaming = true,
                                )
                            } else {
                                list.map { msg ->
                                    if (msg.id == assistantMsgId) {
                                        msg.copy(text = accumulated, isStreaming = true)
                                    } else {
                                        msg
                                    }
                                }
                            }
                        }
                    },
                )
                if (replyText.isNotBlank()) {
                    aiChatHistory.add(content("user") { text(question) })
                    aiChatHistory.add(content("model") { text(replyText) })
                    if (aiChatHistory.size > 12) {
                        aiChatHistory.removeAt(0)
                        aiChatHistory.removeAt(0)
                    }
                    _aiChatMessages.update { list ->
                        list.map { msg ->
                            if (msg.id == assistantMsgId) msg.copy(text = replyText, isStreaming = false) else msg
                        }
                    }
                    _aiChatState.value = AiChatUiState.Idle
                } else {
                    _aiChatState.value = AiChatUiState.Error("AI Engineer returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("ObdViewModel", "AI chat timed out", e)
                _aiChatMessages.update { list -> list.filterNot { it.id == assistantMsgId } }
                _aiChatState.value = AiChatUiState.Error("Response timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ObdViewModel", "AI chat failed", e)
                _aiChatMessages.update { list -> list.filterNot { it.id == assistantMsgId } }
                _aiChatState.value = AiChatUiState.Error(
                    e.localizedMessage ?: "Failed to reach AI Engineer."
                )
            }
        }
    }

    fun clearAiChat() {
        aiChatHistory.clear()
        _aiChatMessages.value = emptyList()
        _aiChatState.value = AiChatUiState.Idle
    }

    fun clearAiAssessment() {
        _aiAssessmentState.value = AiAssessmentUiState.Idle
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        locationJob?.cancel()
        selectedTripJob?.cancel()
        btManager.release()
    }
}
