package com.example.ui.screens

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.model.AppPreferences
import com.example.data.model.BluetoothDeviceItem
import com.example.data.model.ConnectionState
import com.example.data.model.EconomyUnit
import com.example.data.model.FuelType
import com.example.data.model.PressureUnit
import com.example.data.model.SpeedUnit
import com.example.data.model.TempUnit
import com.example.data.model.ThemeMode
import com.example.ui.components.CockpitCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SimulationSafetyBanner
import com.example.ui.theme.LocalCockpitColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ScannerScreen(
    connectionState: ConnectionState,
    hasBtPermission: Boolean,
    isBtAvailable: Boolean,
    isBtEnabled: Boolean,
    pairedDevices: List<BluetoothDeviceItem>,
    discoveredDevices: List<BluetoothDeviceItem>,
    isScanning: Boolean,
    preferences: AppPreferences,
    requiredPermissions: Array<String>,
    onRefreshBluetooth: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectDevice: (BluetoothDeviceItem) -> Unit,
    onDisconnect: () -> Unit,
    onToggleSimulation: (Boolean) -> Unit,
    onSpeedUnitChange: (SpeedUnit) -> Unit,
    onTempUnitChange: (TempUnit) -> Unit,
    onPressureUnitChange: (PressureUnit) -> Unit,
    onFuelTypeChange: (FuelType) -> Unit,
    onEconomyUnitChange: (EconomyUnit) -> Unit,
    onDisplacementChange: (Float) -> Unit,
    onFuelPriceChange: (Float) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onRedlineChange: (Int) -> Unit,
    onShiftLightChange: (Int) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    var showAllPaired by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshBluetooth()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onStopScan()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        onRefreshBluetooth()
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        onRefreshBluetooth()
    }

    val filteredPaired = if (showAllPaired || pairedDevices.none { it.isLikelyObd }) {
        pairedDevices
    } else {
        pairedDevices.filter { it.isLikelyObd }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(
                    text = "SCANNER & SETUP",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = "Bluetooth Classic SPP / BLE ELM327 & Gauge Preferences",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
        }

        if (connectionState is ConnectionState.Simulation) {
            item {
                SimulationSafetyBanner(onStopSimulation = { onToggleSimulation(false) })
            }
        }

        // Active connection status card
        if (connectionState is ConnectionState.Connected ||
            connectionState is ConnectionState.Connecting ||
            connectionState is ConnectionState.Initializing ||
            connectionState is ConnectionState.Error
        ) {
            item {
                val accent = when (connectionState) {
                    is ConnectionState.Connected -> palette.okEmerald
                    is ConnectionState.Error -> palette.dangerCrimson
                    else -> palette.warningAmber
                }
                CockpitCard(borderColor = accent.copy(alpha = 0.7f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (connectionState is ConnectionState.Connecting || connectionState is ConnectionState.Initializing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                    color = accent,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.BluetoothConnected,
                                    contentDescription = null,
                                    tint = accent,
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            val title = when (connectionState) {
                                is ConnectionState.Connected -> connectionState.deviceName
                                is ConnectionState.Connecting -> "Connecting to ${connectionState.deviceName}"
                                is ConnectionState.Initializing -> "Initializing ${connectionState.deviceName}"
                                is ConnectionState.Error -> connectionState.deviceName ?: "Connection Error"
                                else -> ""
                            }
                            val subtitle = when (connectionState) {
                                is ConnectionState.Connected -> "${connectionState.transport.label} · ${connectionState.protocol}"
                                is ConnectionState.Initializing -> "Sending ${connectionState.step}…"
                                is ConnectionState.Error -> connectionState.message
                                else -> "Establishing link…"
                            }
                            Text(title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                        }
                        if (connectionState !is ConnectionState.Error) {
                            IconButton(
                                onClick = onDisconnect,
                                modifier = Modifier.testTag("disconnect_scanner_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LinkOff,
                                    contentDescription = stringResource(R.string.disconnect_scanner),
                                    tint = palette.dangerCrimson,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bluetooth availability / permission / adapter-off gates
        if (!isBtAvailable) {
            item {
                CockpitCard(borderColor = palette.warningAmber.copy(alpha = 0.65f)) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BluetoothDisabled,
                            contentDescription = null,
                            tint = palette.warningAmber,
                        )
                        Text(
                            text = "No Bluetooth radio detected on this device or emulator. Use Safety Simulation Mode below to preview all gauge modes.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                        )
                    }
                }
            }
        } else if (!hasBtPermission) {
            item {
                CockpitCard(borderColor = palette.accentCyan.copy(alpha = 0.6f)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.bt_permission_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = stringResource(R.string.bt_permission_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                        Button(
                            onClick = { permissionLauncher.launch(requiredPermissions) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("grant_bt_permission_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.bt_grant_permission))
                        }
                    }
                }
            }
        } else if (!isBtEnabled) {
            item {
                CockpitCard(borderColor = palette.warningAmber.copy(alpha = 0.6f)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.bt_disabled_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Button(
                            onClick = { enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("enable_bt_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(stringResource(R.string.bt_enable_button))
                        }
                    }
                }
            }
        } else {
            // Paired Scanners section
            item {
                SectionHeader(
                    title = stringResource(R.string.paired_devices),
                    icon = Icons.Rounded.Bluetooth,
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onRefreshBluetooth,
                                modifier = Modifier.testTag("refresh_paired_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh paired devices",
                                    tint = palette.accentCyan,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    },
                )
            }

            if (filteredPaired.isEmpty()) {
                item {
                    CockpitCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No paired OBD2 scanners found. Pair your adapter in Android Bluetooth settings or scan nearby below.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(filteredPaired, key = { "paired_${it.address}" }) { device ->
                    DeviceRowCard(
                        device = device,
                        isConnected = connectionState is ConnectionState.Connected && connectionState.address == device.address,
                        onClick = { onConnectDevice(device) },
                    )
                }
            }

            if (pairedDevices.any { !it.isLikelyObd } && pairedDevices.any { it.isLikelyObd }) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAllPaired = !showAllPaired }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.show_all_devices),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                        Switch(checked = showAllPaired, onCheckedChange = { showAllPaired = it })
                    }
                }
            }

            // Nearby Classic & BLE Discovery
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionHeader(
                        title = stringResource(R.string.nearby_devices),
                        icon = Icons.Rounded.BluetoothSearching,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { if (isScanning) onStopScan() else onStartScan() },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("scan_nearby_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.scanning))
                        } else {
                            Text(stringResource(R.string.scan_devices))
                        }
                    }
                }
            }

            if (discoveredDevices.isNotEmpty()) {
                items(discoveredDevices, key = { "disc_${it.address}" }) { device ->
                    DeviceRowCard(
                        device = device,
                        isConnected = connectionState is ConnectionState.Connected && connectionState.address == device.address,
                        onClick = { onConnectDevice(device) },
                    )
                }
            }
        }

        // Explicit Bench Safety Simulation Mode toggle
        item {
            CockpitCard(
                borderColor = if (connectionState is ConnectionState.Simulation) palette.warningAmber.copy(alpha = 0.75f) else null,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Science,
                        contentDescription = null,
                        tint = palette.warningAmber,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.bench_sim_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = stringResource(R.string.bench_sim_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                    Switch(
                        checked = connectionState is ConnectionState.Simulation,
                        onCheckedChange = onToggleSimulation,
                        modifier = Modifier.testTag("simulation_mode_switch"),
                    )
                }
            }
        }

        // Fuel & Economy Settings
        item {
            Spacer(modifier = Modifier.height(4.dp))
            SectionHeader(title = stringResource(R.string.settings_fuel), icon = Icons.Rounded.LocalGasStation)
        }

        item {
            CockpitCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    UnitChipRow(
                        label = stringResource(R.string.settings_fuel_type),
                        options = FuelType.entries.map { it to it.label },
                        selected = preferences.fuelType,
                        onSelect = onFuelTypeChange,
                        tagPrefix = "fuel_type",
                    )

                    UnitChipRow(
                        label = stringResource(R.string.settings_economy_unit),
                        options = EconomyUnit.entries.map { it to it.shortLabel() },
                        selected = preferences.economyUnit,
                        onSelect = onEconomyUnitChange,
                        tagPrefix = "economy_unit",
                    )

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.settings_displacement),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textSecondary,
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f L", preferences.engineDisplacementL),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.accentCyan,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Slider(
                            value = preferences.engineDisplacementL,
                            onValueChange = { onDisplacementChange(((it * 10f).roundToInt() / 10f).coerceIn(0.6f, 8.0f)) },
                            valueRange = 0.8f..6.4f,
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.settings_fuel_price),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textSecondary,
                            )
                            Text(
                                text = String.format(Locale.US, "$%.2f / L", preferences.fuelPricePerLiter),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.okEmerald,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Slider(
                            value = preferences.fuelPricePerLiter,
                            onValueChange = { onFuelPriceChange(((it * 20f).roundToInt() / 20f).coerceIn(0.4f, 4.0f)) },
                            valueRange = 0.5f..4.0f,
                        )
                    }
                }
            }
        }

        // Gauge & Unit Preferences
        item {
            Spacer(modifier = Modifier.height(4.dp))
            SectionHeader(title = stringResource(R.string.settings_units), icon = Icons.Rounded.Tune)
        }

        item {
            CockpitCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Speed unit
                    UnitChipRow(
                        label = stringResource(R.string.settings_speed_unit),
                        options = SpeedUnit.entries.map { it to it.label },
                        selected = preferences.speedUnit,
                        onSelect = onSpeedUnitChange,
                        tagPrefix = "speed_unit",
                    )

                    // Temp unit
                    UnitChipRow(
                        label = stringResource(R.string.settings_temp_unit),
                        options = TempUnit.entries.map { it to it.label },
                        selected = preferences.tempUnit,
                        onSelect = onTempUnitChange,
                        tagPrefix = "temp_unit",
                    )

                    // Pressure unit
                    UnitChipRow(
                        label = stringResource(R.string.settings_pressure_unit),
                        options = PressureUnit.entries.map { it to it.label },
                        selected = preferences.pressureUnit,
                        onSelect = onPressureUnitChange,
                        tagPrefix = "pressure_unit",
                    )

                    // Theme mode
                    UnitChipRow(
                        label = stringResource(R.string.settings_theme),
                        options = ThemeMode.entries.map { it to it.label },
                        selected = preferences.themeMode,
                        onSelect = onThemeModeChange,
                        tagPrefix = "theme_mode",
                    )

                    // Redline RPM slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.settings_redline),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textSecondary,
                            )
                            Text(
                                text = "%,d RPM".format(preferences.redlineRpm),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.dangerCrimson,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Slider(
                            value = preferences.redlineRpm.toFloat(),
                            onValueChange = { onRedlineChange(((it / 250f).roundToInt() * 250).coerceIn(4500, 8000)) },
                            valueRange = 4500f..8000f,
                            steps = 13,
                        )
                    }

                    // Shift light RPM slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.settings_shift_rpm),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textSecondary,
                            )
                            Text(
                                text = "%,d RPM".format(preferences.shiftLightRpm),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.warningAmber,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Slider(
                            value = preferences.shiftLightRpm.toFloat(),
                            onValueChange = {
                                val snapped = ((it / 250f).roundToInt() * 250).coerceIn(3500, preferences.redlineRpm - 250)
                                onShiftLightChange(snapped)
                            },
                            valueRange = 3500f..7750f,
                            steps = 16,
                        )
                    }

                    // Keep Screen On switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_keep_awake),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "Prevents screen dimming while mounted on dash",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }
                        Switch(
                            checked = preferences.keepScreenOn,
                            onCheckedChange = onKeepScreenOnChange,
                            modifier = Modifier.testTag("keep_screen_on_switch"),
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun DeviceRowCard(
    device: BluetoothDeviceItem,
    isConnected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalCockpitColors.current
    CockpitCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        borderColor = when {
            isConnected -> palette.okEmerald.copy(alpha = 0.8f)
            device.isLikelyObd -> palette.accentCyan.copy(alpha = 0.5f)
            else -> null
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        (if (device.isLikelyObd) palette.accentCyan else palette.textSecondary).copy(alpha = 0.14f)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isConnected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                    contentDescription = null,
                    tint = if (isConnected) palette.okEmerald else if (device.isLikelyObd) palette.accentCyan else palette.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildString {
                    append(device.transport.label)
                    append(" · ")
                    append(device.address)
                    device.rssi?.let { append(" · ${it} dBm") }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (device.isLikelyObd && !isConnected) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.accentCyan.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "OBD2",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accentCyan,
                    )
                }
            }
            if (isConnected) {
                Text(
                    text = "LINKED",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.okEmerald,
                )
            }
        }
    }
}

@Composable
private fun <T> UnitChipRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    tagPrefix: String,
) {
    val palette = LocalCockpitColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.titleSmall,
            color = palette.textSecondary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (value, text) ->
                FilterChip(
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    label = {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    },
                    modifier = Modifier.testTag("${tagPrefix}_${text.lowercase().replace(" ", "_")}"),
                )
            }
        }
    }
}
