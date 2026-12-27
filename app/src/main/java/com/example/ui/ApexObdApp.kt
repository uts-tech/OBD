package com.example.ui

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.FuelLogScreen
import com.example.ui.screens.MapScreen
import com.example.ui.screens.ScannerScreen
import com.example.data.db.FuelUpEntity
import com.example.data.db.TripEntity
import com.example.data.db.VehicleEntity
import com.example.ui.theme.LocalCockpitColors
import com.example.ui.viewmodel.CloudSyncSummary
import com.example.ui.viewmodel.CloudUiState
import com.example.ui.viewmodel.ObdViewModel
import com.example.ui.viewmodel.SyncActionState

private const val ROUTE_DASHBOARD = "dashboard"
private const val ROUTE_MAP = "map"
private const val ROUTE_FUEL = "fuel"
private const val ROUTE_DIAGNOSTICS = "diagnostics"
private const val ROUTE_SCANNER = "scanner"

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val navItems = listOf(
    NavDestinationItem(
        route = ROUTE_DASHBOARD,
        labelRes = R.string.nav_dashboard,
        selectedIcon = Icons.Rounded.Speed,
        unselectedIcon = Icons.Outlined.Speed,
        testTag = "nav_dashboard",
    ),
    NavDestinationItem(
        route = ROUTE_MAP,
        labelRes = R.string.nav_map,
        selectedIcon = Icons.Rounded.Map,
        unselectedIcon = Icons.Outlined.Map,
        testTag = "nav_map",
    ),
    NavDestinationItem(
        route = ROUTE_FUEL,
        labelRes = R.string.nav_fuel,
        selectedIcon = Icons.Rounded.LocalGasStation,
        unselectedIcon = Icons.Outlined.LocalGasStation,
        testTag = "nav_fuel",
    ),
    NavDestinationItem(
        route = ROUTE_DIAGNOSTICS,
        labelRes = R.string.nav_diagnostics,
        selectedIcon = Icons.Rounded.Build,
        unselectedIcon = Icons.Outlined.Build,
        testTag = "nav_diagnostics",
    ),
    NavDestinationItem(
        route = ROUTE_SCANNER,
        labelRes = R.string.nav_scanner,
        selectedIcon = Icons.Rounded.Bluetooth,
        unselectedIcon = Icons.Outlined.Bluetooth,
        testTag = "nav_scanner",
    ),
)

@Composable
fun ApexObdApp(
    viewModel: ObdViewModel = viewModel(),
    userDisplayName: String = "Driver",
    cloudSummaryState: CloudUiState<CloudSyncSummary> = CloudUiState.Loading,
    syncActionState: SyncActionState = SyncActionState.Idle,
    onSyncNow: (List<VehicleEntity>, List<FuelUpEntity>, List<TripEntity>) -> Unit = { _, _, _ -> },
    onSignOut: () -> Unit = {},
) {
    val palette = LocalCockpitColors.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_DASHBOARD

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val fuelEconomy by viewModel.fuelEconomy.collectAsStateWithLifecycle()
    val activeTrip by viewModel.activeTrip.collectAsStateWithLifecycle()
    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val activeVehicle by viewModel.activeVehicle.collectAsStateWithLifecycle()
    val detectedVin by viewModel.detectedVin.collectAsStateWithLifecycle()
    val isReadingVin by viewModel.isReadingVin.collectAsStateWithLifecycle()
    val vinStatusMessage by viewModel.vinStatusMessage.collectAsStateWithLifecycle()
    val currentLocation by viewModel.currentLocation.collectAsStateWithLifecycle()
    val filteredTrips by viewModel.filteredTrips.collectAsStateWithLifecycle()
    val savedTrips by viewModel.savedTrips.collectAsStateWithLifecycle()
    val allFuelUps by viewModel.allFuelUps.collectAsStateWithLifecycle()
    val selectedTripVehicleId by viewModel.selectedTripVehicleId.collectAsStateWithLifecycle()
    val selectedFuelVehicleId by viewModel.selectedFuelVehicleId.collectAsStateWithLifecycle()
    val fuelLogData by viewModel.fuelLogData.collectAsStateWithLifecycle()
    val selectedTripId by viewModel.selectedTripId.collectAsStateWithLifecycle()
    val selectedTripPoints by viewModel.selectedTripPoints.collectAsStateWithLifecycle()
    val hasLocationPermission by viewModel.hasLocationPermission.collectAsStateWithLifecycle()
    val peaks by viewModel.peaks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val pairedDevices by viewModel.pairedDevices.collectAsStateWithLifecycle()
    val discoveredDevices by viewModel.discoveredDevices.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val terminalLog by viewModel.terminalLog.collectAsStateWithLifecycle()
    val dtcCodes by viewModel.dtcCodes.collectAsStateWithLifecycle()
    val engineAlerts by viewModel.engineAlerts.collectAsStateWithLifecycle()
    val aiAssessmentState by viewModel.aiAssessmentState.collectAsStateWithLifecycle()
    val aiChatMessages by viewModel.aiChatMessages.collectAsStateWithLifecycle()
    val aiChatState by viewModel.aiChatState.collectAsStateWithLifecycle()
    val isBusyDiag by viewModel.isBusyDiagnostics.collectAsStateWithLifecycle()
    val diagMessage by viewModel.diagnosticMessage.collectAsStateWithLifecycle()
    val hasBtPermission by viewModel.hasBtPermission.collectAsStateWithLifecycle()
    val isBtAvailable by viewModel.isBtAvailable.collectAsStateWithLifecycle()
    val isBtEnabled by viewModel.isBtEnabled.collectAsStateWithLifecycle()
    var openAiTabToken by remember { mutableIntStateOf(0) }

    // Keep screen awake while mounted on dashboard when toggled on
    val context = LocalContext.current
    DisposableEffect(preferences.keepScreenOn, context) {
        val window = (context as? Activity)?.window
        if (preferences.keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom))),
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = palette.panelSurface,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        navItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = palette.accentCyan,
                                    selectedTextColor = palette.accentCyan,
                                    indicatorColor = palette.accentCyan.copy(alpha = 0.16f),
                                    unselectedIconColor = palette.textSecondary,
                                    unselectedTextColor = palette.textSecondary,
                                ),
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = palette.panelSurface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        navItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = palette.accentCyan,
                                    selectedTextColor = palette.accentCyan,
                                    indicatorColor = palette.accentCyan.copy(alpha = 0.16f),
                                    unselectedIconColor = palette.textSecondary,
                                    unselectedTextColor = palette.textSecondary,
                                ),
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_DASHBOARD,
                    ) {
                        composable(ROUTE_DASHBOARD) {
                            DashboardScreen(
                                connectionState = connectionState,
                                telemetry = telemetry,
                                fuelEconomy = fuelEconomy,
                                activeTrip = activeTrip,
                                activeVehicle = activeVehicle,
                                peaks = peaks,
                                history = history,
                                preferences = preferences,
                                onSelectDisplayMode = viewModel::setDisplayMode,
                                onOpenScanner = { navigateTo(ROUTE_SCANNER) },
                                onOpenMap = { navigateTo(ROUTE_MAP) },
                                onToggleTripRecording = {
                                    if (activeTrip.isRecording) viewModel.stopAndSaveTrip() else viewModel.startTripRecording()
                                },
                                onStartSimulation = { viewModel.setBenchSimulationEnabled(true) },
                                onStopSimulation = { viewModel.setBenchSimulationEnabled(false) },
                                onResetPeaks = viewModel::resetPeaks,
                                engineAlerts = engineAlerts,
                                onAskAiAlert = { alert ->
                                    openAiTabToken++
                                    navigateTo(ROUTE_DIAGNOSTICS)
                                    viewModel.analyzeEngineWithAi(alert)
                                },
                            )
                        }
                        composable(ROUTE_MAP) {
                            MapScreen(
                                connectionState = connectionState,
                                fuelEconomy = fuelEconomy,
                                activeTrip = activeTrip,
                                currentLocation = currentLocation,
                                vehicles = vehicles,
                                selectedVehicleId = selectedTripVehicleId,
                                savedTrips = filteredTrips,
                                selectedTripId = selectedTripId,
                                selectedTripPoints = selectedTripPoints,
                                preferences = preferences,
                                hasLocationPermission = hasLocationPermission,
                                requiredLocationPermissions = viewModel.requiredLocationPermissions(),
                                onRefreshLocationPermission = viewModel::refreshLocationPermission,
                                onSelectVehicleFilter = viewModel::setTripVehicleFilter,
                                onStartTrip = viewModel::startTripRecording,
                                onStopTrip = viewModel::stopAndSaveTrip,
                                onSelectTrip = viewModel::selectSavedTrip,
                                onDeleteTrip = viewModel::deleteTrip,
                                onStopSimulation = { viewModel.setBenchSimulationEnabled(false) },
                            )
                        }
                        composable(ROUTE_FUEL) {
                            FuelLogScreen(
                                vehicles = vehicles,
                                activeVehicle = activeVehicle,
                                selectedVehicleId = selectedFuelVehicleId,
                                entries = fuelLogData.first,
                                summary = fuelLogData.second,
                                preferences = preferences,
                                onSelectVehicleFilter = viewModel::setFuelLogVehicleFilter,
                                onSaveFuelUp = viewModel::saveFuelUp,
                                onDeleteFuelUp = viewModel::deleteFuelUp,
                            )
                        }
                        composable(ROUTE_DIAGNOSTICS) {
                            DiagnosticsScreen(
                                connectionState = connectionState,
                                telemetry = telemetry,
                                history = history,
                                preferences = preferences,
                                dtcCodes = dtcCodes,
                                engineAlerts = engineAlerts,
                                aiAssessmentState = aiAssessmentState,
                                aiChatMessages = aiChatMessages,
                                aiChatState = aiChatState,
                                openAiTabToken = openAiTabToken,
                                isBusy = isBusyDiag,
                                statusMessage = diagMessage,
                                terminalLog = terminalLog,
                                onReadDtcs = viewModel::readDtcs,
                                onClearDtcs = viewModel::clearDtcs,
                                onSendCommand = viewModel::sendCustomCommand,
                                onClearTerminal = viewModel::clearTerminal,
                                onAnalyzeEngine = viewModel::analyzeEngineWithAi,
                                onSendAiQuestion = viewModel::sendAiQuestion,
                                onClearAiChat = viewModel::clearAiChat,
                                onStopSimulation = { viewModel.setBenchSimulationEnabled(false) },
                            )
                        }
                        composable(ROUTE_SCANNER) {
                            ScannerScreen(
                                connectionState = connectionState,
                                hasBtPermission = hasBtPermission,
                                isBtAvailable = isBtAvailable,
                                isBtEnabled = isBtEnabled,
                                pairedDevices = pairedDevices,
                                discoveredDevices = discoveredDevices,
                                isScanning = isScanning,
                                preferences = preferences,
                                requiredPermissions = viewModel.requiredBluetoothPermissions(),
                                onRefreshBluetooth = viewModel::refreshBluetoothState,
                                onStartScan = viewModel::startDiscovery,
                                onStopScan = viewModel::stopDiscovery,
                                onConnectDevice = { device ->
                                    viewModel.connectDevice(device)
                                    navigateTo(ROUTE_DASHBOARD)
                                },
                                onDisconnect = viewModel::disconnect,
                                onToggleSimulation = viewModel::setBenchSimulationEnabled,
                                onSpeedUnitChange = viewModel::setSpeedUnit,
                                onTempUnitChange = viewModel::setTempUnit,
                                onPressureUnitChange = viewModel::setPressureUnit,
                                onFuelTypeChange = viewModel::setFuelType,
                                onEconomyUnitChange = viewModel::setEconomyUnit,
                                onDisplacementChange = viewModel::setEngineDisplacementL,
                                onTankCapacityChange = viewModel::setTankCapacityL,
                                onVolumetricEfficiencyChange = viewModel::setVolumetricEfficiencyPct,
                                onFuelTrimChange = viewModel::setFuelTrimFactor,
                                onFuelPriceChange = viewModel::setFuelPricePerLiter,
                                vehicles = vehicles,
                                activeVehicle = activeVehicle,
                                detectedVin = detectedVin,
                                isReadingVin = isReadingVin,
                                vinStatusMessage = vinStatusMessage,
                                onSelectVehicle = viewModel::selectVehicle,
                                onSaveVehicle = { viewModel.saveVehicleProfile(it, activateAfterSave = true) },
                                onDeleteVehicle = viewModel::deleteVehicleProfile,
                                onReadVin = { cb -> viewModel.readVinFromScanner(cb) },
                                onThemeModeChange = viewModel::setThemeMode,
                                onRedlineChange = viewModel::setRedlineRpm,
                                onShiftLightChange = viewModel::setShiftLightRpm,
                                onKeepScreenOnChange = viewModel::setKeepScreenOn,
                                userDisplayName = userDisplayName,
                                cloudSummaryState = cloudSummaryState,
                                syncActionState = syncActionState,
                                onSyncNow = { onSyncNow(vehicles, allFuelUps, savedTrips) },
                                onSignOut = onSignOut,
                            )
                        }
                    }
                }
            }
        }
    }
}
