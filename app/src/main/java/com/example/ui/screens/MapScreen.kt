package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.R
import com.example.data.db.TripEntity
import com.example.data.model.ActiveTripState
import com.example.data.model.AppPreferences
import com.example.data.model.ConnectionState
import com.example.data.model.FuelEconomySnapshot
import com.example.data.model.GeoPoint
import com.example.ui.components.CockpitCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SimulationSafetyBanner
import com.example.ui.theme.LocalCockpitColors
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import java.util.Locale

@Composable
fun MapScreen(
    connectionState: ConnectionState,
    fuelEconomy: FuelEconomySnapshot,
    activeTrip: ActiveTripState,
    currentLocation: GeoPoint?,
    savedTrips: List<TripEntity>,
    selectedTripId: Long?,
    selectedTripPoints: List<GeoPoint>,
    preferences: AppPreferences,
    hasLocationPermission: Boolean,
    requiredLocationPermissions: Array<String>,
    onRefreshLocationPermission: () -> Unit,
    onStartTrip: () -> Unit,
    onStopTrip: () -> Unit,
    onSelectTrip: (Long?) -> Unit,
    onDeleteTrip: (Long) -> Unit,
    onStopSimulation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    var followCamera by remember { mutableStateOf(true) }
    var pendingDeleteTrip by remember { mutableStateOf<TripEntity?>(null) }

    val hasMapsApiKey = remember {
        BuildConfig.MAPS_API_KEY.isNotBlank() &&
            BuildConfig.MAPS_API_KEY != "MY_MAPS_API_KEY"
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onRefreshLocationPermission()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { onRefreshLocationPermission() }

    val displayedPoints = when {
        activeTrip.isRecording -> activeTrip.points
        selectedTripId != null -> selectedTripPoints
        else -> emptyList()
    }

    val selectedTrip = savedTrips.firstOrNull { it.id == selectedTripId }

    pendingDeleteTrip?.let { trip ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTrip = null },
            title = { Text(stringResource(R.string.map_delete_trip_title)) },
            text = { Text(stringResource(R.string.map_delete_trip_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTrip(trip.id)
                        pendingDeleteTrip = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.dangerCrimson),
                ) {
                    Text(stringResource(R.string.map_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTrip = null }) {
                    Text(stringResource(R.string.diag_cancel))
                }
            },
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1.3f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MapHeaderRow(activeTrip = activeTrip, onStartTrip = onStartTrip, onStopTrip = onStopTrip)
                    if (connectionState is ConnectionState.Simulation) {
                        SimulationSafetyBanner(onStopSimulation = onStopSimulation)
                    }
                    MapPanelContainer(
                        hasMapsApiKey = hasMapsApiKey,
                        displayedPoints = displayedPoints,
                        currentLocation = currentLocation,
                        followCamera = followCamera,
                        onToggleFollow = { followCamera = !followCamera },
                        isDark = palette.isDark,
                        hasLocationPermission = hasLocationPermission,
                        activeTrip = activeTrip,
                        selectedTrip = selectedTrip,
                        fuelEconomy = fuelEconomy,
                        preferences = preferences,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }
                TripsSideList(
                    savedTrips = savedTrips,
                    selectedTripId = selectedTripId,
                    hasLocationPermission = hasLocationPermission,
                    isSimulation = connectionState is ConnectionState.Simulation,
                    preferences = preferences,
                    onRequestLocation = { permissionLauncher.launch(requiredLocationPermissions) },
                    onSelectTrip = { id -> onSelectTrip(if (id == selectedTripId) null else id) },
                    onDeleteClick = { pendingDeleteTrip = it },
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    MapHeaderRow(activeTrip = activeTrip, onStartTrip = onStartTrip, onStopTrip = onStopTrip)
                }
                if (connectionState is ConnectionState.Simulation) {
                    item { SimulationSafetyBanner(onStopSimulation = onStopSimulation) }
                }
                if (!hasLocationPermission && connectionState !is ConnectionState.Simulation) {
                    item {
                        LocationPermissionCard(
                            onGrant = { permissionLauncher.launch(requiredLocationPermissions) },
                        )
                    }
                }
                item {
                    MapPanelContainer(
                        hasMapsApiKey = hasMapsApiKey,
                        displayedPoints = displayedPoints,
                        currentLocation = currentLocation,
                        followCamera = followCamera,
                        onToggleFollow = { followCamera = !followCamera },
                        isDark = palette.isDark,
                        hasLocationPermission = hasLocationPermission,
                        activeTrip = activeTrip,
                        selectedTrip = selectedTrip,
                        fuelEconomy = fuelEconomy,
                        preferences = preferences,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                    )
                }
                item {
                    SectionHeader(
                        title = stringResource(R.string.map_recorded_trips),
                        icon = Icons.Rounded.Route,
                        trailing = if (selectedTripId != null) {
                            {
                                TextButton(onClick = { onSelectTrip(null) }) {
                                    Text("LIVE VIEW", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        } else null,
                    )
                }
                if (savedTrips.isEmpty()) {
                    item { EmptyTripsCard() }
                } else {
                    items(savedTrips, key = { it.id }) { trip ->
                        TripHistoryCard(
                            trip = trip,
                            isSelected = trip.id == selectedTripId,
                            preferences = preferences,
                            onClick = { onSelectTrip(if (trip.id == selectedTripId) null else trip.id) },
                            onDelete = { pendingDeleteTrip = trip },
                        )
                    }
                }
                item { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun MapHeaderRow(
    activeTrip: ActiveTripState,
    onStartTrip: () -> Unit,
    onStopTrip: () -> Unit,
) {
    val palette = LocalCockpitColors.current
    val pulse = rememberInfiniteTransition(label = "recPulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "recDotAlpha",
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "ROUTE & FUEL",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = if (activeTrip.isRecording) {
                "Recording · ${formatDuration(activeTrip.elapsedSeconds)}"
            } else {
                "Google Maps GPS & Live Economy"
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = if (activeTrip.isRecording) palette.dangerCrimson else palette.textSecondary,
                maxLines = 1,
            )
        }
        Button(
            onClick = { if (activeTrip.isRecording) onStopTrip() else onStartTrip() },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (activeTrip.isRecording) palette.dangerCrimson else palette.accentCyan,
                contentColor = if (activeTrip.isRecording) Color.White else MaterialTheme.colorScheme.onPrimary,
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag(if (activeTrip.isRecording) "stop_trip_button" else "start_trip_button"),
        ) {
            Icon(
                imageVector = if (activeTrip.isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                contentDescription = null,
                modifier = Modifier
                    .size(18.dp)
                    .alpha(if (activeTrip.isRecording) dotAlpha else 1f),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (activeTrip.isRecording) {
                    stringResource(R.string.map_stop_recording).uppercase()
                } else {
                    stringResource(R.string.map_start_recording).uppercase()
                },
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MapPanelContainer(
    hasMapsApiKey: Boolean,
    displayedPoints: List<GeoPoint>,
    currentLocation: GeoPoint?,
    followCamera: Boolean,
    onToggleFollow: () -> Unit,
    isDark: Boolean,
    hasLocationPermission: Boolean,
    activeTrip: ActiveTripState,
    selectedTrip: TripEntity?,
    fuelEconomy: FuelEconomySnapshot,
    preferences: AppPreferences,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    val context = LocalContext.current

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(palette.dialFace)
            .border(1.dp, palette.border, RoundedCornerShape(18.dp)),
    ) {
        if (hasMapsApiKey) {
            val defaultCenter = LatLng(37.8014, -122.4310)
            val initialPos = currentLocation?.let { LatLng(it.latitude, it.longitude) }
                ?: displayedPoints.lastOrNull()?.let { LatLng(it.latitude, it.longitude) }
                ?: defaultCenter
            val cameraPositionState = rememberCameraPositionState {
                position = CameraPosition.fromLatLngZoom(initialPos, 14.5f)
            }
            val darkStyle = remember(context, isDark) {
                if (isDark) {
                    runCatching { MapStyleOptions.loadRawResourceStyle(context, R.raw.map_style_dark) }.getOrNull()
                } else {
                    null
                }
            }

            // Follow active vehicle when enabled
            LaunchedEffect(currentLocation, followCamera, selectedTrip) {
                if (followCamera && selectedTrip == null && currentLocation != null) {
                    cameraPositionState.animate(
                        CameraUpdateFactory.newLatLng(LatLng(currentLocation.latitude, currentLocation.longitude)),
                        durationMs = 450,
                    )
                }
            }

            // Frame full route when inspecting a saved trip
            LaunchedEffect(selectedTrip?.id, displayedPoints.size) {
                if (selectedTrip != null && displayedPoints.size >= 2) {
                    val builder = LatLngBounds.builder()
                    displayedPoints.forEach { builder.include(LatLng(it.latitude, it.longitude)) }
                    runCatching {
                        cameraPositionState.animate(CameraUpdateFactory.newLatLngBounds(builder.build(), 90))
                    }
                }
            }

            GoogleMap(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("google_map_view"),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(
                    isMyLocationEnabled = hasLocationPermission && displayedPoints.isEmpty(),
                    mapStyleOptions = darkStyle,
                ),
                uiSettings = MapUiSettings(
                    zoomControlsEnabled = false,
                    myLocationButtonEnabled = false,
                    compassEnabled = true,
                    mapToolbarEnabled = false,
                ),
            ) {
                if (displayedPoints.size >= 2) {
                    Polyline(
                        points = displayedPoints.map { LatLng(it.latitude, it.longitude) },
                        color = palette.accentCyan,
                        width = 10f,
                    )
                    val first = displayedPoints.first()
                    Marker(
                        state = MarkerState(position = LatLng(first.latitude, first.longitude)),
                        title = "Start",
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN),
                    )
                    val last = displayedPoints.last()
                    Marker(
                        state = MarkerState(position = LatLng(last.latitude, last.longitude)),
                        title = if (selectedTrip != null) "Finish" else "Vehicle",
                        icon = BitmapDescriptorFactory.defaultMarker(
                            if (selectedTrip != null) BitmapDescriptorFactory.HUE_RED else BitmapDescriptorFactory.HUE_AZURE
                        ),
                    )
                } else if (currentLocation != null) {
                    Marker(
                        state = MarkerState(position = LatLng(currentLocation.latitude, currentLocation.longitude)),
                        title = "Vehicle",
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE),
                    )
                }
            }
        } else {
            // Clean vector route canvas fallback when MAPS_API_KEY is not configured yet
            RouteCanvasFallback(
                points = displayedPoints,
                currentLocation = currentLocation,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("route_canvas_fallback"),
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.panelSurface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, palette.warningAmber.copy(alpha = 0.65f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .padding(end = 56.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Map,
                        contentDescription = null,
                        tint = palette.warningAmber,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.map_key_notice_body),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Camera follow toggle button
        Surface(
            onClick = onToggleFollow,
            shape = CircleShape,
            color = palette.panelSurface.copy(alpha = 0.9f),
            border = BorderStroke(1.dp, if (followCamera) palette.accentCyan else palette.border),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .size(48.dp)
                .testTag("follow_camera_button"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = stringResource(R.string.cd_follow_camera),
                    tint = if (followCamera) palette.accentCyan else palette.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Floating HUD overlay with live / selected-trip fuel economy telemetry
        val distKm = when {
            activeTrip.isRecording -> activeTrip.distanceKm
            selectedTrip != null -> selectedTrip.distanceKm
            else -> fuelEconomy.sessionDistanceKm
        }
        val fuelL = when {
            activeTrip.isRecording -> activeTrip.fuelUsedLiters
            selectedTrip != null -> selectedTrip.fuelUsedLiters
            else -> fuelEconomy.sessionFuelLiters
        }
        val avgL100 = when {
            activeTrip.isRecording -> activeTrip.avgLPer100km
            selectedTrip != null -> selectedTrip.avgLPer100km
            else -> fuelEconomy.avgLPer100km
        }
        val instantText = if (selectedTrip != null) {
            preferences.economyUnit.formatFromLPer100km(selectedTrip.avgLPer100km)
        } else if (fuelEconomy.isIdleMode && fuelEconomy.fuelFlowLph != null) {
            preferences.economyUnit.formatFlowFromLph(fuelEconomy.fuelFlowLph)
        } else {
            preferences.economyUnit.formatFromLPer100km(fuelEconomy.instantLPer100km)
        }
        val instantLabel = when {
            selectedTrip != null -> "TRIP AVG"
            fuelEconomy.isIdleMode && fuelEconomy.fuelFlowLph != null -> "IDLE BURN"
            else -> "INST ${preferences.economyUnit.shortLabel()}"
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.panelSurface.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MapHudStat(instantLabel, instantText, palette.accentCyan)
                MapHudStat(
                    "DISTANCE",
                    String.format(
                        Locale.US,
                        "%.2f %s",
                        preferences.speedUnit.convertDistanceFromKm(distKm),
                        preferences.speedUnit.distanceLabel(),
                    ),
                    palette.textPrimary,
                )
                MapHudStat(
                    "FUEL USED",
                    preferences.economyUnit.formatVolumeFromLiters(fuelL),
                    palette.warningAmber,
                )
                MapHudStat(
                    "AVG ${preferences.economyUnit.shortLabel()}",
                    preferences.economyUnit.formatFromLPer100km(avgL100),
                    palette.okEmerald,
                )
            }
        }
    }
}

@Composable
private fun RouteCanvasFallback(
    points: List<GeoPoint>,
    currentLocation: GeoPoint?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    Canvas(modifier = modifier) {
        // Subtle technical coordinate grid
        val step = 48.dp.toPx()
        var x = 0f
        while (x < size.width) {
            drawLine(palette.border.copy(alpha = 0.28f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            x += step
        }
        var y = 0f
        while (y < size.height) {
            drawLine(palette.border.copy(alpha = 0.28f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            y += step
        }

        val allPts = if (points.isNotEmpty()) points else listOfNotNull(currentLocation)
        if (allPts.isEmpty()) return@Canvas

        val minLat = allPts.minOf { it.latitude }
        val maxLat = allPts.maxOf { it.latitude }
        val minLon = allPts.minOf { it.longitude }
        val maxLon = allPts.maxOf { it.longitude }
        val latRange = (maxLat - minLat).coerceAtLeast(0.002)
        val lonRange = (maxLon - minLon).coerceAtLeast(0.002)
        val pad = 52.dp.toPx()
        val drawW = (size.width - pad * 2).coerceAtLeast(10f)
        val drawH = (size.height - pad * 2.6f).coerceAtLeast(10f)

        fun toOffset(p: GeoPoint): Offset {
            val nx = ((p.longitude - minLon) / lonRange).toFloat()
            val ny = 1f - ((p.latitude - minLat) / latRange).toFloat()
            return Offset(pad + nx * drawW, pad + 18.dp.toPx() + ny * drawH)
        }

        if (allPts.size >= 2) {
            val path = Path()
            allPts.forEachIndexed { idx, p ->
                val o = toOffset(p)
                if (idx == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
            }
            drawPath(
                path = path,
                color = palette.accentCyan.copy(alpha = 0.3f),
                style = Stroke(width = 16f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                path = path,
                color = palette.accentCyan,
                style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawCircle(color = palette.okEmerald, radius = 9f, center = toOffset(allPts.first()))
            drawCircle(color = palette.dangerCrimson, radius = 10f, center = toOffset(allPts.last()))
        } else {
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(color = palette.accentCyan.copy(alpha = 0.2f), radius = 34f, center = center)
            drawCircle(color = palette.accentCyan, radius = 10f, center = center)
        }
    }
}

@Composable
private fun MapHudStat(label: String, value: String, valueColor: Color) {
    val palette = LocalCockpitColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, maxLines = 1)
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold),
            color = valueColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun TripsSideList(
    savedTrips: List<TripEntity>,
    selectedTripId: Long?,
    hasLocationPermission: Boolean,
    isSimulation: Boolean,
    preferences: AppPreferences,
    onRequestLocation: () -> Unit,
    onSelectTrip: (Long) -> Unit,
    onDeleteClick: (TripEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!hasLocationPermission && !isSimulation) {
            item { LocationPermissionCard(onGrant = onRequestLocation) }
        }
        item {
            SectionHeader(title = stringResource(R.string.map_recorded_trips), icon = Icons.Rounded.Route)
        }
        if (savedTrips.isEmpty()) {
            item { EmptyTripsCard() }
        } else {
            items(savedTrips, key = { it.id }) { trip ->
                TripHistoryCard(
                    trip = trip,
                    isSelected = trip.id == selectedTripId,
                    preferences = preferences,
                    onClick = { onSelectTrip(trip.id) },
                    onDelete = { onDeleteClick(trip) },
                )
            }
        }
    }
}

@Composable
private fun LocationPermissionCard(onGrant: () -> Unit) {
    val palette = LocalCockpitColors.current
    CockpitCard(borderColor = palette.accentCyan.copy(alpha = 0.6f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.LocationOff,
                contentDescription = null,
                tint = palette.accentCyan,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.map_location_permission_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                )
                Text(
                    text = stringResource(R.string.map_location_permission_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
            Button(
                onClick = onGrant,
                modifier = Modifier.height(48.dp).testTag("grant_location_button"),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text("ALLOW")
            }
        }
    }
}

@Composable
private fun EmptyTripsCard() {
    val palette = LocalCockpitColors.current
    CockpitCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.LocalGasStation,
                contentDescription = null,
                tint = palette.accentCyan.copy(alpha = 0.8f),
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = stringResource(R.string.map_no_trips_title),
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )
            Text(
                text = stringResource(R.string.map_no_trips_body),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }
    }
}

@Composable
private fun TripHistoryCard(
    trip: TripEntity,
    isSelected: Boolean,
    preferences: AppPreferences,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalCockpitColors.current
    val durationSec = ((trip.endTimeMs - trip.startTimeMs) / 1000L).coerceAtLeast(1L)
    CockpitCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("trip_card_${trip.id}"),
        borderColor = if (isSelected) palette.accentCyan else null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = trip.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (trip.isSimulation) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(palette.warningAmber.copy(alpha = 0.2f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "SIM",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.warningAmber,
                                )
                            }
                        }
                    }
                    Text(
                        text = "${formatDuration(durationSec)} · ${trip.fuelType} · Est. ${String.format(Locale.US, "$%.2f", trip.estimatedCost)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_trip_${trip.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.map_delete_confirm),
                        tint = palette.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val distText = String.format(
                    Locale.US,
                    "%.2f %s",
                    preferences.speedUnit.convertDistanceFromKm(trip.distanceKm),
                    preferences.speedUnit.distanceLabel(),
                )
                TripStatPill("DIST", distText, palette.textPrimary)
                TripStatPill("USED", preferences.economyUnit.formatVolumeFromLiters(trip.fuelUsedLiters), palette.warningAmber)
                TripStatPill(
                    "AVG",
                    "${preferences.economyUnit.formatFromLPer100km(trip.avgLPer100km)} ${preferences.economyUnit.shortLabel()}",
                    palette.okEmerald,
                )
                TripStatPill(
                    "MAX",
                    "${preferences.speedUnit.convertFromKmh(trip.maxSpeedKmh)} ${preferences.speedUnit.label}",
                    palette.accentCyan,
                )
            }
        }
    }
}

@Composable
private fun TripStatPill(label: String, value: String, color: Color) {
    val palette = LocalCockpitColors.current
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
        Text(
            value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = color,
        )
    }
}

private fun formatDuration(totalSeconds: Long): String {
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    val hrs = mins / 60
    return if (hrs > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins % 60, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
