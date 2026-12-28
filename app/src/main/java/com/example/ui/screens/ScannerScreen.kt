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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.R
import com.example.util.getAppCheckDebugToken
import com.example.data.db.VehicleEntity
import com.example.data.model.AppPreferences
import com.example.data.model.BluetoothDeviceItem
import com.example.data.model.ConnectionState
import com.example.data.model.CurrencyFormatter
import com.example.data.model.EconomyUnit
import com.example.data.model.FuelType
import com.example.data.model.PressureUnit
import com.example.data.model.SpeedUnit
import com.example.data.model.TempUnit
import com.example.data.model.ThemeMode
import com.example.data.model.VehicleCategory
import com.example.ui.components.CockpitCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SimulationSafetyBanner
import com.example.ui.components.VehicleEditorDialog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCockpitColors
import com.example.ui.viewmodel.CloudSyncSummary
import com.example.ui.viewmodel.CloudUiState
import com.example.ui.viewmodel.SyncActionState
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
    onTankCapacityChange: (Float) -> Unit,
    onVolumetricEfficiencyChange: (Int) -> Unit,
    onFuelTrimChange: (Float) -> Unit,
    onFuelPriceChange: (Float) -> Unit,
    vehicles: List<VehicleEntity>,
    activeVehicle: VehicleEntity?,
    detectedVin: String?,
    isReadingVin: Boolean,
    vinStatusMessage: String?,
    onSelectVehicle: (VehicleEntity) -> Unit,
    onSaveVehicle: (VehicleEntity) -> Unit,
    onDeleteVehicle: (Long) -> Unit,
    onReadVin: ((String?) -> Unit) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onRedlineChange: (Int) -> Unit,
    onShiftLightChange: (Int) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    userDisplayName: String = "Driver",
    cloudSummaryState: CloudUiState<CloudSyncSummary> = CloudUiState.Loading,
    syncActionState: SyncActionState = SyncActionState.Idle,
    onSyncNow: () -> Unit = {},
    onSignOut: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    var showAllPaired by remember { mutableStateOf(false) }
    var editingVehicle by remember { mutableStateOf<VehicleEntity?>(null) }
    var showVehicleEditor by remember { mutableStateOf(false) }
    var pendingDeleteVehicle by remember { mutableStateOf<VehicleEntity?>(null) }

    val canReadVin = connectionState is ConnectionState.Connected || connectionState is ConnectionState.Simulation

    if (showVehicleEditor) {
        VehicleEditorDialog(
            initialVehicle = editingVehicle,
            detectedVin = detectedVin,
            canReadVin = canReadVin,
            isReadingVin = isReadingVin,
            onReadVin = onReadVin,
            onSave = { entity ->
                onSaveVehicle(entity)
                showVehicleEditor = false
                editingVehicle = null
            },
            onDismiss = {
                showVehicleEditor = false
                editingVehicle = null
            },
        )
    }

    pendingDeleteVehicle?.let { vehicle ->
        AlertDialog(
            onDismissRequest = { pendingDeleteVehicle = null },
            title = { Text("Delete Vehicle Profile?") },
            text = { Text("Remove \"${vehicle.name}\" from saved vehicle profiles? Existing recorded trips will be kept.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteVehicle(vehicle.id)
                        pendingDeleteVehicle = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.dangerCrimson),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteVehicle = null }) {
                    Text("Cancel")
                }
            },
        )
    }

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

        // Cloud Backup & Account Card
        item {
            CloudAccountCard(
                userDisplayName = userDisplayName,
                cloudSummaryState = cloudSummaryState,
                syncActionState = syncActionState,
                onSyncNow = onSyncNow,
                onSignOut = onSignOut,
            )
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

        // Vehicle Profiles & VIN Auto-Detection
        item {
            Spacer(modifier = Modifier.height(4.dp))
            SectionHeader(
                title = "Vehicle Profiles",
                icon = Icons.Rounded.DirectionsCar,
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (canReadVin) {
                            TextButton(
                                onClick = { onReadVin({}) },
                                enabled = !isReadingVin,
                                modifier = Modifier.testTag("read_vin_button"),
                            ) {
                                if (isReadingVin) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("READ VIN", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        TextButton(
                            onClick = {
                                editingVehicle = null
                                showVehicleEditor = true
                            },
                            modifier = Modifier.testTag("add_vehicle_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ADD", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                },
            )
        }

        if (!vinStatusMessage.isNullOrBlank()) {
            item {
                CockpitCard(borderColor = palette.accentCyan.copy(alpha = 0.5f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = vinStatusMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary,
                            )
                            if (!detectedVin.isNullOrBlank()) {
                                Text(
                                    text = detectedVin,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.accentCyan,
                                )
                            }
                        }
                        if (!detectedVin.isNullOrBlank() && vehicles.none { it.vin.equals(detectedVin, ignoreCase = true) }) {
                            TextButton(
                                onClick = {
                                    editingVehicle = null
                                    showVehicleEditor = true
                                },
                            ) {
                                Text("SAVE")
                            }
                        }
                    }
                }
            }
        }

        if (vehicles.isEmpty()) {
            item {
                CockpitCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "No vehicle profiles saved. Standard OBD2 data works automatically, or save a car to calibrate fuel economy, range, and redline.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                        )
                        OutlinedButton(
                            onClick = {
                                editingVehicle = null
                                showVehicleEditor = true
                            },
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("NEW")
                        }
                    }
                }
            }
        } else {
            items(vehicles, key = { "vehicle_${it.id}" }) { vehicle ->
                val isSelected = activeVehicle?.id == vehicle.id
                val isBike = vehicle.category == VehicleCategory.TWO_WHEELER.name
                CockpitCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectVehicle(vehicle) }
                        .testTag("vehicle_card_${vehicle.id}"),
                    borderColor = if (isSelected) palette.accentCyan else null,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = when {
                                isSelected -> Icons.Rounded.CheckCircle
                                isBike -> Icons.Rounded.TwoWheeler
                                else -> Icons.Rounded.DirectionsCar
                            },
                            contentDescription = null,
                            tint = if (isSelected) palette.accentCyan else palette.textSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = vehicle.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val spec = buildString {
                                if (isBike) {
                                    append("${(vehicle.engineDisplacementL * 1000f).roundToInt()} cc")
                                } else {
                                    append(String.format(Locale.US, "%.1fL", vehicle.engineDisplacementL))
                                }
                                append(" · ")
                                append(runCatching { FuelType.valueOf(vehicle.fuelType).label }.getOrDefault(vehicle.fuelType))
                                append(" · ${vehicle.tankCapacityL.roundToInt()}L tank")
                                if (vehicle.vin.isNotBlank()) append(" · ${vehicle.vin.takeLast(6)}")
                            }
                            Text(
                                text = spec,
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = {
                                editingVehicle = vehicle
                                showVehicleEditor = true
                            },
                            modifier = Modifier.testTag("edit_vehicle_${vehicle.id}"),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit vehicle", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { pendingDeleteVehicle = vehicle },
                            modifier = Modifier.testTag("delete_vehicle_${vehicle.id}"),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete vehicle", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Two-wheeler OBD2 adapter tip when a bike/scooter profile is active
        if (activeVehicle?.category == VehicleCategory.TWO_WHEELER.name) {
            item {
                CockpitCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = palette.accentCyan.copy(alpha = 0.55f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TwoWheeler,
                            contentDescription = null,
                            tint = palette.accentCyan,
                            modifier = Modifier.size(26.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Two-Wheeler OBD2 Tip",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "Most BS6 / Euro5 motorcycles use a 6-pin (red) or 4-pin diagnostic port under the seat. Connect a 6-pin/4-pin-to-16-pin adapter cable to your Bluetooth ELM327 scanner, then switch ignition ON.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }
            }
        }

        // Fuel & Economy Settings
        item {
            Spacer(modifier = Modifier.height(4.dp))
            SectionHeader(title = stringResource(R.string.settings_fuel), icon = Icons.Rounded.LocalGasStation)
        }

        item {
            val isBikeActive = activeVehicle?.category == VehicleCategory.TWO_WHEELER.name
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
                                text = if (isBikeActive) "ENGINE CAPACITY" else stringResource(R.string.settings_displacement),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textSecondary,
                            )
                            Text(
                                text = if (isBikeActive) {
                                    "${(preferences.engineDisplacementL * 1000f).roundToInt()} cc"
                                } else {
                                    String.format(Locale.US, "%.1f L", preferences.engineDisplacementL)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.accentCyan,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (isBikeActive) {
                            Slider(
                                value = preferences.engineDisplacementL.coerceIn(0.05f, 2.0f),
                                onValueChange = { onDisplacementChange(((it * 40f).roundToInt() / 40f).coerceIn(0.05f, 2.0f)) },
                                valueRange = 0.05f..2.0f,
                            )
                        } else {
                            Slider(
                                value = preferences.engineDisplacementL.coerceIn(0.6f, 6.4f),
                                onValueChange = { onDisplacementChange(((it * 10f).roundToInt() / 10f).coerceIn(0.6f, 6.4f)) },
                                valueRange = 0.6f..6.4f,
                            )
                        }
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
                                text = CurrencyFormatter.formatRupeePerLiter(preferences.fuelPricePerLiter),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.okEmerald,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Slider(
                            value = preferences.fuelPricePerLiter.coerceIn(50f, 200f),
                            onValueChange = { onFuelPriceChange(((it * 2f).roundToInt() / 2f).coerceIn(50f, 200f)) },
                            valueRange = 50f..200f,
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "TANK CAPACITY",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textSecondary,
                            )
                            Text(
                                text = "${preferences.tankCapacityL.roundToInt()} L",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        val tankMin = if (isBikeActive) 3f else 15f
                        val tankMax = if (isBikeActive) 40f else 140f
                        Slider(
                            value = preferences.tankCapacityL.coerceIn(tankMin, tankMax),
                            onValueChange = { onTankCapacityChange(it.roundToInt().toFloat().coerceIn(tankMin, tankMax)) },
                            valueRange = tankMin..tankMax,
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "VOLUMETRIC EFFICIENCY",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textSecondary,
                            )
                            Text(
                                text = "${preferences.volumetricEfficiencyPct}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.warningAmber,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Slider(
                            value = preferences.volumetricEfficiencyPct.toFloat(),
                            onValueChange = { onVolumetricEfficiencyChange(it.roundToInt().coerceIn(60, 115)) },
                            valueRange = 60f..115f,
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "FUEL CALIBRATION TRIM",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textSecondary,
                            )
                            Text(
                                text = String.format(Locale.US, "%+.0f%%", (preferences.fuelTrimFactor - 1f) * 100f),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.accentCyan,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Slider(
                            value = preferences.fuelTrimFactor,
                            onValueChange = { onFuelTrimChange(((it * 100f).roundToInt() / 100f).coerceIn(0.75f, 1.25f)) },
                            valueRange = 0.75f..1.25f,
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
                            value = preferences.redlineRpm.toFloat().coerceIn(3500f, 15000f),
                            onValueChange = { onRedlineChange(((it / 250f).roundToInt() * 250).coerceIn(3500, 15000)) },
                            valueRange = 3500f..15000f,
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
                        val maxShift = (preferences.redlineRpm - 250).coerceAtLeast(3000)
                        Slider(
                            value = preferences.shiftLightRpm.toFloat().coerceIn(2500f, maxShift.toFloat()),
                            onValueChange = {
                                val snapped = ((it / 250f).roundToInt() * 250).coerceIn(2500, maxShift)
                                onShiftLightChange(snapped)
                            },
                            valueRange = 2500f..maxShift.toFloat(),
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

@OptIn(ExperimentalLayoutApi::class)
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
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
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

@Composable
private fun CloudAccountCard(
    userDisplayName: String,
    cloudSummaryState: CloudUiState<CloudSyncSummary>,
    syncActionState: SyncActionState,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
) {
    val palette = LocalCockpitColors.current
    val isSyncing = syncActionState is SyncActionState.Syncing

    CockpitCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = palette.accentCyan.copy(alpha = 0.45f),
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
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.accentCyan.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = stringResource(R.string.cd_cloud_account),
                        tint = palette.accentCyan,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.cloud_sync_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Signed in as $userDisplayName",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            when (cloudSummaryState) {
                is CloudUiState.Loading -> {
                    Text(
                        text = "Checking cloud backup status…",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                    )
                }
                is CloudUiState.Success -> {
                    val s = cloudSummaryState.data
                    Text(
                        text = "${s.vehicleCount} vehicle(s) · ${s.fuelUpCount} fuel-up(s) · ${s.tripCount} trip(s) backed up",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.okEmerald,
                    )
                }
                is CloudUiState.Error -> {
                    Text(
                        text = cloudSummaryState.message,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.dangerCrimson,
                    )
                }
            }

            when (syncActionState) {
                is SyncActionState.Synced -> {
                    Text(
                        text = syncActionState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.okEmerald,
                    )
                }
                is SyncActionState.Error -> {
                    Text(
                        text = syncActionState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.dangerCrimson,
                    )
                }
                else -> Unit
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onSyncNow,
                    enabled = !isSyncing,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cloud_sync_button"),
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isSyncing) "Syncing…" else stringResource(R.string.cloud_sync_now),
                        maxLines = 1,
                    )
                }
                OutlinedButton(
                    onClick = onSignOut,
                    border = BorderStroke(1.dp, palette.dangerCrimson.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.dangerCrimson),
                    modifier = Modifier.testTag("sign_out_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.cloud_sign_out),
                        maxLines = 1,
                    )
                }
            }

            if (BuildConfig.DEBUG) {
                val context = LocalContext.current
                @Suppress("DEPRECATION")
                val clipboard = LocalClipboardManager.current
                val debugToken = remember(context) { getAppCheckDebugToken(context) }
                var tokenCopied by remember { mutableStateOf(false) }

                if (!debugToken.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (tokenCopied) "Debug token copied!" else "Debug App Check token ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (tokenCopied) palette.okEmerald else palette.textSecondary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(debugToken))
                                tokenCopied = true
                            },
                            modifier = Modifier.testTag("copy_appcheck_token_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy App Check debug token",
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copy Token", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}
