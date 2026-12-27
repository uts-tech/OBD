package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.AlertSeverity
import com.example.data.ai.EngineAlert
import com.example.data.db.VehicleEntity
import com.example.data.model.ActiveTripState
import com.example.data.model.AppPreferences
import com.example.data.model.ConnectionState
import com.example.data.model.CurrencyFormatter
import com.example.data.model.DisplayMode
import com.example.data.model.EngineTelemetry
import com.example.data.model.FuelEconomySnapshot
import com.example.data.model.PeakTelemetry
import com.example.data.model.SpeedUnit
import com.example.data.model.TelemetryHistory
import com.example.data.model.TempUnit
import com.example.data.model.VehicleCategory
import com.example.ui.components.AnalogMiniGauge
import com.example.ui.components.AnalogSpeedometer
import com.example.ui.components.AnalogTachometer
import com.example.ui.components.CockpitCard
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.DigitalMetricTile
import com.example.ui.components.DigitalRpmHeroCard
import com.example.ui.components.DigitalSpeedHeroCard
import com.example.ui.components.DisplayModeSelector
import com.example.ui.components.SectionHeader
import com.example.ui.components.ShiftLightBar
import com.example.ui.components.SimulationSafetyBanner
import com.example.ui.components.tachometerMaxRpm
import com.example.ui.theme.LocalCockpitColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    connectionState: ConnectionState,
    telemetry: EngineTelemetry,
    fuelEconomy: FuelEconomySnapshot,
    activeTrip: ActiveTripState,
    activeVehicle: VehicleEntity?,
    peaks: PeakTelemetry,
    history: TelemetryHistory,
    preferences: AppPreferences,
    onSelectDisplayMode: (DisplayMode) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenMap: () -> Unit,
    onToggleTripRecording: () -> Unit,
    onStartSimulation: () -> Unit,
    onStopSimulation: () -> Unit,
    onResetPeaks: () -> Unit,
    engineAlerts: List<EngineAlert> = emptyList(),
    onAskAiAlert: (EngineAlert) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    val maxSpeed = if (preferences.speedUnit == SpeedUnit.KMH) 240 else 160
    val displaySpeed = telemetry.speedKmh?.let { preferences.speedUnit.convertFromKmh(it) }
    val peakSpeed = preferences.speedUnit.convertFromKmh(peaks.maxSpeedKmh)
    val displayCoolant = telemetry.coolantTempC?.let { preferences.tempUnit.convertFromCelsius(it) }
    val peakCoolant = if (peaks.maxCoolantC > 0) preferences.tempUnit.convertFromCelsius(peaks.maxCoolantC) else 0
    val displayIntake = telemetry.intakeTempC?.let { preferences.tempUnit.convertFromCelsius(it) }
    val maxCoolantScale = if (preferences.tempUnit == TempUnit.CELSIUS) 130f else 265f
    val coolantWarn = if (preferences.tempUnit == TempUnit.CELSIUS) 102f else 215f
    val coolantDanger = if (preferences.tempUnit == TempUnit.CELSIUS) 112f else 234f
    val tachMaxRpm = tachometerMaxRpm(preferences.redlineRpm)
    val isTwoWheeler = activeVehicle?.category == VehicleCategory.TWO_WHEELER.name

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header with ApexOBD brand mark & live Bluetooth pill
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "APEX OBD",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val baseSubtitle = when (connectionState) {
                            is ConnectionState.Connected -> "${connectionState.deviceName} · ${connectionState.protocol}"
                            is ConnectionState.Simulation -> "Bench Simulation Active"
                            is ConnectionState.Connecting -> "Connecting to ${connectionState.deviceName}…"
                            is ConnectionState.Initializing -> "Initializing ELM327…"
                            is ConnectionState.Error -> connectionState.message
                            ConnectionState.Disconnected -> "Live Engine Telemetry"
                        }
                        val subtitle = if (activeVehicle != null && connectionState !is ConnectionState.Error) {
                            "${activeVehicle.name} · $baseSubtitle"
                        } else {
                            baseSubtitle
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (activeVehicle != null) {
                                Icon(
                                    imageVector = if (isTwoWheeler) Icons.Rounded.TwoWheeler else Icons.Rounded.DirectionsCar,
                                    contentDescription = null,
                                    tint = palette.accentCyan,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (connectionState is ConnectionState.Error) palette.dangerCrimson else palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    ConnectionStatusPill(
                        state = connectionState,
                        onClick = onOpenScanner,
                    )
                }
            }

            // Prominent safety indicator whenever synthetic bench simulation is enabled
            if (connectionState is ConnectionState.Simulation) {
                item {
                    SimulationSafetyBanner(onStopSimulation = onStopSimulation)
                }
            }

            // MIL active alert badge if ECU reports check engine light
            if (telemetry.milOn) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.dangerCrimson.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, palette.dangerCrimson.copy(alpha = 0.8f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = palette.dangerCrimson,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "CHECK ENGINE LIGHT ON (${telemetry.dtcCount} DTC)",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.dangerCrimson,
                            )
                        }
                    }
                }
            }

            // Live AI Engine Warning Banner when parameters spike or trend abnormally
            val topWarning = engineAlerts.firstOrNull {
                it.severity == AlertSeverity.CRITICAL || it.severity == AlertSeverity.WARNING
            }
            if (topWarning != null) {
                item {
                    val warnColor = if (topWarning.severity == AlertSeverity.CRITICAL) {
                        palette.dangerCrimson
                    } else {
                        palette.warningAmber
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = warnColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, warnColor.copy(alpha = 0.78f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_ai_warning_banner"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = warnColor,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${topWarning.title} · ${topWarning.reading}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = warnColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = topWarning.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(
                                onClick = { onAskAiAlert(topWarning) },
                                modifier = Modifier.testTag("dashboard_ask_ai_button"),
                            ) {
                                Text("ASK AI", color = warnColor, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Primary selectable Display Mode switcher: Analog | Digital | Hybrid
            item {
                DisplayModeSelector(
                    selectedMode = preferences.displayMode,
                    onSelectMode = onSelectDisplayMode,
                )
            }

            // Progressive shift-light LED strip across the top of the cluster
            item {
                ShiftLightBar(
                    rpm = telemetry.rpm ?: 0,
                    shiftLightRpm = preferences.shiftLightRpm,
                    redlineRpm = preferences.redlineRpm,
                )
            }

            // Selectable Gauge Cluster Content
            item {
                AnimatedContent(
                    targetState = preferences.displayMode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "dashboardDisplayMode",
                ) { mode ->
                    when (mode) {
                        DisplayMode.ANALOG -> AnalogClusterView(
                            isWide = isWide,
                            telemetry = telemetry,
                            peaks = peaks,
                            preferences = preferences,
                            tachMaxRpm = tachMaxRpm,
                            displaySpeed = displaySpeed,
                            peakSpeed = peakSpeed,
                            maxSpeed = maxSpeed,
                            displayCoolant = displayCoolant,
                            displayIntake = displayIntake,
                            maxCoolantScale = maxCoolantScale,
                            coolantWarn = coolantWarn,
                            coolantDanger = coolantDanger,
                        )

                        DisplayMode.DIGITAL -> DigitalClusterView(
                            isWide = isWide,
                            telemetry = telemetry,
                            peaks = peaks,
                            history = history,
                            preferences = preferences,
                            tachMaxRpm = tachMaxRpm,
                            displaySpeed = displaySpeed,
                            peakSpeed = peakSpeed,
                            displayCoolant = displayCoolant,
                            peakCoolant = peakCoolant,
                            displayIntake = displayIntake,
                            coolantWarn = coolantWarn,
                            coolantDanger = coolantDanger,
                        )

                        DisplayMode.HYBRID -> HybridClusterView(
                            isWide = isWide,
                            telemetry = telemetry,
                            peaks = peaks,
                            history = history,
                            preferences = preferences,
                            tachMaxRpm = tachMaxRpm,
                            displaySpeed = displaySpeed,
                            peakSpeed = peakSpeed,
                            displayCoolant = displayCoolant,
                            displayIntake = displayIntake,
                            coolantWarn = coolantWarn,
                            coolantDanger = coolantDanger,
                        )
                    }
                }
            }

            // Real-time fuel consumption & economy strip with quick trip recording toggle
            item {
                LiveFuelEconomyCard(
                    fuelEconomy = fuelEconomy,
                    activeTrip = activeTrip,
                    isTwoWheeler = isTwoWheeler,
                    preferences = preferences,
                    onOpenMap = onOpenMap,
                    onToggleTripRecording = onToggleTripRecording,
                )
            }

            // Quick peak reset strip when data has been captured
            if (peaks.maxRpm > 0 || peaks.maxSpeedKmh > 0) {
                item {
                    SectionHeader(
                        title = "Session Peaks",
                        icon = Icons.Rounded.Speed,
                        trailing = {
                            TextButton(
                                onClick = onResetPeaks,
                                modifier = Modifier.testTag("reset_peaks_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.label_peak_reset),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        },
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CockpitCard(modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("MAX RPM", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                Text(
                                    text = "%,d".format(peaks.maxRpm),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                    color = palette.warningAmber,
                                )
                            }
                        }
                        CockpitCard(modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("MAX ${preferences.speedUnit.label}", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                Text(
                                    text = "$peakSpeed",
                                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                    color = palette.accentCyan,
                                )
                            }
                        }
                        CockpitCard(modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("MAX COOLANT", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                Text(
                                    text = if (peakCoolant > 0) "$peakCoolant${preferences.tempUnit.label}" else "—",
                                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                    color = palette.textPrimary,
                                )
                            }
                        }
                    }
                }
            }

            // Helpful action card when disconnected (keeps gauges clean while offering real BT or explicit simulation)
            if (connectionState is ConnectionState.Disconnected || connectionState is ConnectionState.Error) {
                item {
                    CockpitCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = palette.accentCyan.copy(alpha = 0.45f),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Ready to Link Your OBD2 Adapter",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "Pair an ELM327 Bluetooth Classic or BLE scanner in the Scanner tab for live engine telemetry, or start Safety Simulation Mode to preview needle sweeps off-vehicle.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = onOpenScanner,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("dashboard_connect_button"),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BluetoothSearching,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "CONNECT",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onStartSimulation,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("dashboard_simulation_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, palette.warningAmber.copy(alpha = 0.7f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.warningAmber),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Science,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "SIMULATE",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun AnalogClusterView(
    isWide: Boolean,
    telemetry: EngineTelemetry,
    peaks: PeakTelemetry,
    preferences: AppPreferences,
    tachMaxRpm: Int,
    displaySpeed: Int?,
    peakSpeed: Int,
    maxSpeed: Int,
    displayCoolant: Int?,
    displayIntake: Int?,
    maxCoolantScale: Float,
    coolantWarn: Float,
    coolantDanger: Float,
) {
    val palette = LocalCockpitColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AnalogTachometer(
                    rpm = telemetry.rpm,
                    maxRpm = tachMaxRpm,
                    shiftLightRpm = preferences.shiftLightRpm,
                    redlineRpm = preferences.redlineRpm,
                    peakRpm = peaks.maxRpm,
                    modifier = Modifier.weight(1f),
                )
                AnalogSpeedometer(
                    speedDisplay = displaySpeed,
                    unitLabel = preferences.speedUnit.label,
                    maxSpeed = maxSpeed,
                    peakSpeed = peakSpeed,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            // Twin side-by-side cockpit dials even in portrait so both RPM & Speed are visible at a glance
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnalogTachometer(
                    rpm = telemetry.rpm,
                    maxRpm = tachMaxRpm,
                    shiftLightRpm = preferences.shiftLightRpm,
                    redlineRpm = preferences.redlineRpm,
                    peakRpm = peaks.maxRpm,
                    modifier = Modifier.weight(1f),
                )
                AnalogSpeedometer(
                    speedDisplay = displaySpeed,
                    unitLabel = preferences.speedUnit.label,
                    maxSpeed = maxSpeed,
                    peakSpeed = peakSpeed,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 4 compact analog sub-dials
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnalogMiniGauge(
                label = "COOLANT",
                value = displayCoolant?.toFloat(),
                displayText = displayCoolant?.toString() ?: "—",
                unit = preferences.tempUnit.label,
                minValue = if (preferences.tempUnit == TempUnit.CELSIUS) 40f else 100f,
                maxValue = maxCoolantScale,
                warningThreshold = coolantWarn,
                dangerThreshold = coolantDanger,
                accentColor = palette.okEmerald,
                modifier = Modifier.weight(1f),
            )
            AnalogMiniGauge(
                label = "THROTTLE",
                value = telemetry.throttlePct?.toFloat(),
                displayText = telemetry.throttlePct?.toString() ?: "—",
                unit = "%",
                minValue = 0f,
                maxValue = 100f,
                accentColor = palette.accentCyan,
                modifier = Modifier.weight(1f),
            )
            if (isWide) {
                AnalogMiniGauge(
                    label = "LOAD",
                    value = telemetry.engineLoadPct?.toFloat(),
                    displayText = telemetry.engineLoadPct?.toString() ?: "—",
                    unit = "%",
                    minValue = 0f,
                    maxValue = 100f,
                    warningThreshold = 82f,
                    dangerThreshold = 95f,
                    accentColor = palette.warningAmber,
                    modifier = Modifier.weight(1f),
                )
                AnalogMiniGauge(
                    label = "BATTERY",
                    value = telemetry.batteryVoltage,
                    displayText = telemetry.batteryVoltage?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                    unit = "V",
                    minValue = 10.5f,
                    maxValue = 15.5f,
                    accentColor = palette.okEmerald,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (!isWide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnalogMiniGauge(
                    label = "LOAD",
                    value = telemetry.engineLoadPct?.toFloat(),
                    displayText = telemetry.engineLoadPct?.toString() ?: "—",
                    unit = "%",
                    minValue = 0f,
                    maxValue = 100f,
                    warningThreshold = 82f,
                    dangerThreshold = 95f,
                    accentColor = palette.warningAmber,
                    modifier = Modifier.weight(1f),
                )
                AnalogMiniGauge(
                    label = "BATTERY",
                    value = telemetry.batteryVoltage,
                    displayText = telemetry.batteryVoltage?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                    unit = "V",
                    minValue = 10.5f,
                    maxValue = 15.5f,
                    accentColor = palette.okEmerald,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Secondary numeric telemetry strip below analog dials
        SecondaryReadoutStrip(telemetry, preferences, displayIntake)
    }
}

@Composable
private fun DigitalClusterView(
    isWide: Boolean,
    telemetry: EngineTelemetry,
    peaks: PeakTelemetry,
    history: TelemetryHistory,
    preferences: AppPreferences,
    tachMaxRpm: Int,
    displaySpeed: Int?,
    peakSpeed: Int,
    displayCoolant: Int?,
    peakCoolant: Int,
    displayIntake: Int?,
    coolantWarn: Float,
    coolantDanger: Float,
) {
    val palette = LocalCockpitColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DigitalRpmHeroCard(
                    rpm = telemetry.rpm,
                    maxRpm = tachMaxRpm,
                    shiftLightRpm = preferences.shiftLightRpm,
                    redlineRpm = preferences.redlineRpm,
                    peakRpm = peaks.maxRpm,
                    modifier = Modifier.weight(1.25f),
                )
                DigitalSpeedHeroCard(
                    speedDisplay = displaySpeed,
                    unitLabel = preferences.speedUnit.label,
                    peakSpeed = peakSpeed,
                    updateRateHz = telemetry.updateRateHz,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            DigitalSpeedHeroCard(
                speedDisplay = displaySpeed,
                unitLabel = preferences.speedUnit.label,
                peakSpeed = peakSpeed,
                updateRateHz = telemetry.updateRateHz,
            )
            DigitalRpmHeroCard(
                rpm = telemetry.rpm,
                maxRpm = tachMaxRpm,
                shiftLightRpm = preferences.shiftLightRpm,
                redlineRpm = preferences.redlineRpm,
                peakRpm = peaks.maxRpm,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DigitalMetricTile(
                label = stringResource(R.string.label_coolant),
                valueText = displayCoolant?.toString() ?: "—",
                unit = preferences.tempUnit.label,
                history = history.coolantC,
                progressFraction = displayCoolant?.let { it / if (preferences.tempUnit == TempUnit.CELSIUS) 130f else 265f },
                peakLabel = if (peakCoolant > 0) "PK $peakCoolant" else null,
                accentColor = palette.okEmerald,
                isWarning = (displayCoolant?.toFloat() ?: 0f) >= coolantWarn,
                isDanger = (displayCoolant?.toFloat() ?: 0f) >= coolantDanger,
                modifier = Modifier.weight(1f),
            )
            DigitalMetricTile(
                label = stringResource(R.string.label_throttle),
                valueText = telemetry.throttlePct?.toString() ?: "—",
                unit = "%",
                history = history.throttlePct,
                progressFraction = telemetry.throttlePct?.let { it / 100f },
                peakLabel = if (peaks.maxThrottlePct > 0) "PK ${peaks.maxThrottlePct}%" else null,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DigitalMetricTile(
                label = stringResource(R.string.label_load),
                valueText = telemetry.engineLoadPct?.toString() ?: "—",
                unit = "%",
                history = history.loadPct,
                progressFraction = telemetry.engineLoadPct?.let { it / 100f },
                peakLabel = if (peaks.maxLoadPct > 0) "PK ${peaks.maxLoadPct}%" else null,
                accentColor = palette.warningAmber,
                isWarning = (telemetry.engineLoadPct ?: 0) >= 85,
                modifier = Modifier.weight(1f),
            )
            DigitalMetricTile(
                label = stringResource(R.string.label_map),
                valueText = telemetry.mapKpa?.let { preferences.pressureUnit.formatFromKpa(it) } ?: "—",
                unit = preferences.pressureUnit.label,
                history = history.mapKpa,
                peakLabel = if (peaks.maxMapKpa > 0) "PK ${preferences.pressureUnit.formatFromKpa(peaks.maxMapKpa)}" else null,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DigitalMetricTile(
                label = stringResource(R.string.label_voltage),
                valueText = telemetry.batteryVoltage?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                unit = "V",
                progressFraction = telemetry.batteryVoltage?.let { (it - 10f) / 6f },
                accentColor = palette.okEmerald,
                isWarning = telemetry.batteryVoltage != null && telemetry.batteryVoltage < 11.8f,
                modifier = Modifier.weight(1f),
            )
            DigitalMetricTile(
                label = stringResource(R.string.label_intake),
                valueText = displayIntake?.toString() ?: "—",
                unit = preferences.tempUnit.label,
                progressFraction = displayIntake?.let { (it + 10f) / 100f },
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DigitalMetricTile(
                label = stringResource(R.string.label_maf),
                valueText = telemetry.mafGramsPerSec?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                unit = "g/s",
                peakLabel = if (peaks.maxMafGps > 0f) String.format(Locale.US, "PK %.0f", peaks.maxMafGps) else null,
                modifier = Modifier.weight(1f),
            )
            DigitalMetricTile(
                label = stringResource(R.string.label_timing),
                valueText = telemetry.timingAdvanceDeg?.let { String.format(Locale.US, "%+.1f", it) } ?: "—",
                unit = "deg",
                modifier = Modifier.weight(1f),
            )
            DigitalMetricTile(
                label = stringResource(R.string.label_fuel),
                valueText = telemetry.fuelLevelPct?.toString() ?: "—",
                unit = "%",
                progressFraction = telemetry.fuelLevelPct?.let { it / 100f },
                isWarning = telemetry.fuelLevelPct != null && telemetry.fuelLevelPct <= 15,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun HybridClusterView(
    isWide: Boolean,
    telemetry: EngineTelemetry,
    peaks: PeakTelemetry,
    history: TelemetryHistory,
    preferences: AppPreferences,
    tachMaxRpm: Int,
    displaySpeed: Int?,
    peakSpeed: Int,
    displayCoolant: Int?,
    displayIntake: Int?,
    coolantWarn: Float,
    coolantDanger: Float,
) {
    val palette = LocalCockpitColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnalogTachometer(
                    rpm = telemetry.rpm,
                    maxRpm = tachMaxRpm,
                    shiftLightRpm = preferences.shiftLightRpm,
                    redlineRpm = preferences.redlineRpm,
                    peakRpm = peaks.maxRpm,
                    modifier = Modifier.weight(1f),
                )
                Column(
                    modifier = Modifier.weight(1.1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DigitalSpeedHeroCard(
                        speedDisplay = displaySpeed,
                        unitLabel = preferences.speedUnit.label,
                        peakSpeed = peakSpeed,
                        updateRateHz = telemetry.updateRateHz,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DigitalMetricTile(
                            label = "THROTTLE",
                            valueText = telemetry.throttlePct?.toString() ?: "—",
                            unit = "%",
                            history = history.throttlePct,
                            modifier = Modifier.weight(1f),
                        )
                        DigitalMetricTile(
                            label = "ENG LOAD",
                            valueText = telemetry.engineLoadPct?.toString() ?: "—",
                            unit = "%",
                            history = history.loadPct,
                            accentColor = palette.warningAmber,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DigitalMetricTile(
                            label = "COOLANT",
                            valueText = displayCoolant?.toString() ?: "—",
                            unit = preferences.tempUnit.label,
                            accentColor = palette.okEmerald,
                            isWarning = (displayCoolant?.toFloat() ?: 0f) >= coolantWarn,
                            isDanger = (displayCoolant?.toFloat() ?: 0f) >= coolantDanger,
                            modifier = Modifier.weight(1f),
                        )
                        DigitalMetricTile(
                            label = "BATTERY",
                            valueText = telemetry.batteryVoltage?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                            unit = "V",
                            accentColor = palette.okEmerald,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        } else {
            AnalogTachometer(
                rpm = telemetry.rpm,
                maxRpm = tachMaxRpm,
                shiftLightRpm = preferences.shiftLightRpm,
                redlineRpm = preferences.redlineRpm,
                peakRpm = peaks.maxRpm,
                modifier = Modifier
                    .fillMaxWidth(0.82f)
                    .align(Alignment.CenterHorizontally),
            )
            DigitalSpeedHeroCard(
                speedDisplay = displaySpeed,
                unitLabel = preferences.speedUnit.label,
                peakSpeed = peakSpeed,
                updateRateHz = telemetry.updateRateHz,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DigitalMetricTile(
                    label = "THROTTLE",
                    valueText = telemetry.throttlePct?.toString() ?: "—",
                    unit = "%",
                    history = history.throttlePct,
                    modifier = Modifier.weight(1f),
                )
                DigitalMetricTile(
                    label = "COOLANT",
                    valueText = displayCoolant?.toString() ?: "—",
                    unit = preferences.tempUnit.label,
                    accentColor = palette.okEmerald,
                    isWarning = (displayCoolant?.toFloat() ?: 0f) >= coolantWarn,
                    isDanger = (displayCoolant?.toFloat() ?: 0f) >= coolantDanger,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DigitalMetricTile(
                    label = "ENG LOAD",
                    valueText = telemetry.engineLoadPct?.toString() ?: "—",
                    unit = "%",
                    history = history.loadPct,
                    accentColor = palette.warningAmber,
                    modifier = Modifier.weight(1f),
                )
                DigitalMetricTile(
                    label = "BATTERY",
                    valueText = telemetry.batteryVoltage?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                    unit = "V",
                    accentColor = palette.okEmerald,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        SecondaryReadoutStrip(telemetry, preferences, displayIntake)
    }
}

@Composable
private fun SecondaryReadoutStrip(
    telemetry: EngineTelemetry,
    preferences: AppPreferences,
    displayIntake: Int?,
) {
    val palette = LocalCockpitColors.current
    CockpitCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MiniReadoutCell("INTAKE", displayIntake?.let { "$it${preferences.tempUnit.label}" } ?: "—", palette.textPrimary)
            MiniReadoutCell(
                "MAP",
                telemetry.mapKpa?.let { "${preferences.pressureUnit.formatFromKpa(it)} ${preferences.pressureUnit.label}" } ?: "—",
                palette.accentCyan,
            )
            MiniReadoutCell(
                "MAF",
                telemetry.mafGramsPerSec?.let { String.format(Locale.US, "%.1f g/s", it) } ?: "—",
                palette.textPrimary,
            )
            MiniReadoutCell(
                "FUEL",
                telemetry.fuelLevelPct?.let { "$it%" } ?: "—",
                if ((telemetry.fuelLevelPct ?: 100) <= 15) palette.warningAmber else palette.textPrimary,
            )
        }
    }
}

@Composable
private fun MiniReadoutCell(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color) {
    val palette = LocalCockpitColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (value == "—") palette.textSecondary else valueColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun LiveFuelEconomyCard(
    fuelEconomy: FuelEconomySnapshot,
    activeTrip: ActiveTripState,
    isTwoWheeler: Boolean,
    preferences: AppPreferences,
    onOpenMap: () -> Unit,
    onToggleTripRecording: () -> Unit,
) {
    val palette = LocalCockpitColors.current
    val fuelLiters = if (activeTrip.isRecording) activeTrip.fuelUsedLiters else fuelEconomy.sessionFuelLiters
    val avgL100 = if (activeTrip.isRecording) activeTrip.avgLPer100km else fuelEconomy.avgLPer100km
    val cost = if (activeTrip.isRecording) activeTrip.estimatedCost else fuelEconomy.estimatedCost
    val instantDisplay = if (fuelEconomy.isIdleMode && fuelEconomy.fuelFlowLph != null) {
        preferences.economyUnit.formatFlowFromLph(fuelEconomy.fuelFlowLph)
    } else {
        "${preferences.economyUnit.formatFromLPer100km(fuelEconomy.instantLPer100km)} ${preferences.economyUnit.shortLabel()}"
    }

    CockpitCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_fuel_economy_card"),
        borderColor = if (activeTrip.isRecording) palette.dangerCrimson.copy(alpha = 0.65f) else palette.okEmerald.copy(alpha = 0.45f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalGasStation,
                        contentDescription = null,
                        tint = palette.okEmerald,
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text(
                            text = if (fuelEconomy.isIdleMode && fuelEconomy.fuelFlowLph != null) "IDLE FUEL RATE" else "REAL-TIME FUEL ECONOMY",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                        )
                        Text(
                            text = instantDisplay,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold,
                            ),
                            color = palette.okEmerald,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onOpenMap,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp).testTag("open_map_button"),
                    ) {
                        Text("MAP", style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = onToggleTripRecording,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (activeTrip.isRecording) palette.dangerCrimson else palette.accentCyan,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp).testTag("dashboard_record_trip_button"),
                    ) {
                        Icon(
                            imageVector = if (activeTrip.isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (activeTrip.isRecording) "STOP" else "REC",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MiniReadoutCell(
                    label = stringResource(R.string.label_fuel_flow),
                    value = preferences.economyUnit.formatFlowFromLph(fuelEconomy.fuelFlowLph),
                    valueColor = palette.textPrimary,
                )
                MiniReadoutCell(
                    label = stringResource(R.string.label_trip_avg),
                    value = "${preferences.economyUnit.formatFromLPer100km(avgL100)} ${preferences.economyUnit.shortLabel()}",
                    valueColor = palette.accentCyan,
                )
                MiniReadoutCell(
                    label = stringResource(R.string.label_fuel_used),
                    value = preferences.economyUnit.formatVolumeFromLiters(fuelLiters),
                    valueColor = palette.warningAmber,
                )
                MiniReadoutCell(
                    label = "EST COST",
                    value = CurrencyFormatter.formatRupee(cost),
                    valueColor = palette.textPrimary,
                )
            }

            if (fuelEconomy.estimatedRangeKm != null || fuelEconomy.usingSpeedDensityFallback) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (fuelEconomy.usingSpeedDensityFallback) {
                        val dispText = if (isTwoWheeler) {
                            "${(preferences.engineDisplacementL * 1000f).roundToInt()}cc"
                        } else {
                            String.format(Locale.US, "%.1fL", preferences.engineDisplacementL)
                        }
                        Text(
                            text = "Speed-Density Est. ($dispText · VE ${preferences.volumetricEfficiencyPct}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                        )
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    fuelEconomy.estimatedRangeKm?.let { rangeKm ->
                        val dispRange = preferences.speedUnit.convertDistanceFromKm(rangeKm.toDouble()).toInt()
                        Text(
                            text = "EST RANGE ~$dispRange ${preferences.speedUnit.distanceLabel()}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.accentCyan,
                        )
                    }
                }
            }
        }
    }
}

