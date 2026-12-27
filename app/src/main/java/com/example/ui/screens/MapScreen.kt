package com.example.ui.screens

import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.db.TripEntity
import com.example.data.db.VehicleEntity
import com.example.data.model.ActiveTripState
import com.example.data.model.AppPreferences
import com.example.data.model.ConnectionState
import com.example.data.model.CurrencyFormatter
import com.example.data.model.FuelEconomySnapshot
import com.example.data.model.GeoPoint
import com.example.data.model.VehicleCategory
import com.example.ui.components.CockpitCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SimulationSafetyBanner
import com.example.ui.theme.LocalCockpitColors
import java.io.File
import java.util.Locale
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint as OsmGeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

@Composable
fun MapScreen(
    connectionState: ConnectionState,
    fuelEconomy: FuelEconomySnapshot,
    activeTrip: ActiveTripState,
    currentLocation: GeoPoint?,
    vehicles: List<VehicleEntity>,
    selectedVehicleId: Long?,
    savedTrips: List<TripEntity>,
    selectedTripId: Long?,
    selectedTripPoints: List<GeoPoint>,
    preferences: AppPreferences,
    hasLocationPermission: Boolean,
    requiredLocationPermissions: Array<String>,
    onRefreshLocationPermission: () -> Unit,
    onSelectVehicleFilter: (Long?) -> Unit,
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
    val vehicleMap = remember(vehicles) { vehicles.associateBy { it.id } }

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
                        displayedPoints = displayedPoints,
                        currentLocation = currentLocation,
                        followCamera = followCamera,
                        onToggleFollow = { followCamera = !followCamera },
                        isDark = palette.isDark,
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
                    vehicles = vehicles,
                    vehicleMap = vehicleMap,
                    selectedVehicleId = selectedVehicleId,
                    onSelectVehicleFilter = onSelectVehicleFilter,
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
                        displayedPoints = displayedPoints,
                        currentLocation = currentLocation,
                        followCamera = followCamera,
                        onToggleFollow = { followCamera = !followCamera },
                        isDark = palette.isDark,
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
                if (vehicles.isNotEmpty()) {
                    item {
                        TripVehicleFilterBar(
                            vehicles = vehicles,
                            selectedVehicleId = selectedVehicleId,
                            onSelectVehicleFilter = onSelectVehicleFilter,
                        )
                    }
                }
                if (savedTrips.isEmpty()) {
                    item { EmptyTripsCard() }
                } else {
                    items(savedTrips, key = { it.id }) { trip ->
                        TripHistoryCard(
                            trip = trip,
                            isBike = vehicleMap[trip.vehicleId]?.category == VehicleCategory.TWO_WHEELER.name,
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
                "OpenStreetMap GPS & Live Economy"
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
    displayedPoints: List<GeoPoint>,
    currentLocation: GeoPoint?,
    followCamera: Boolean,
    onToggleFollow: () -> Unit,
    isDark: Boolean,
    activeTrip: ActiveTripState,
    selectedTrip: TripEntity?,
    fuelEconomy: FuelEconomySnapshot,
    preferences: AppPreferences,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasAutoZoomedToFix by remember { mutableStateOf(false) }

    val mapView = remember(context) {
        configureOsmdroid(context)
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 3.0
            maxZoomLevel = 19.0
            isTilesScaledToDpi = true
            val defaultIndia = OsmGeoPoint(20.5937, 78.9629)
            controller.setZoom(5.0)
            controller.setCenter(defaultIndia)
        }
    }

    val darkTileFilter = remember {
        val invert = ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        val desaturate = ColorMatrix().apply { setSaturation(0.32f) }
        val dim = ColorMatrix().apply { setScale(0.86f, 0.88f, 0.94f, 1f) }
        invert.postConcat(desaturate)
        invert.postConcat(dim)
        ColorMatrixColorFilter(invert)
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            mapView.onResume()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    // Apply dark cockpit styling to map tiles when dark theme is active
    LaunchedEffect(mapView, isDark) {
        mapView.overlayManager.tilesOverlay.setColorFilter(if (isDark) darkTileFilter else null)
        mapView.invalidate()
    }

    // Update route polyline and markers whenever points or vehicle position change
    LaunchedEffect(mapView, displayedPoints, currentLocation, selectedTrip, palette) {
        mapView.overlays.clear()
        val geoPoints = displayedPoints.map { OsmGeoPoint(it.latitude, it.longitude) }
        if (geoPoints.size >= 2) {
            val polyline = Polyline(mapView).apply {
                setPoints(geoPoints)
                outlinePaint.color = palette.accentCyan.toArgb()
                outlinePaint.strokeWidth = 10f
                outlinePaint.strokeCap = Paint.Cap.ROUND
                outlinePaint.strokeJoin = Paint.Join.ROUND
                outlinePaint.isAntiAlias = true
            }
            mapView.overlays.add(polyline)

            val startMarker = Marker(mapView).apply {
                position = geoPoints.first()
                title = "Start"
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = createCircleMarkerDrawable(
                    context = context,
                    fillColor = palette.okEmerald.toArgb(),
                    strokeColor = android.graphics.Color.WHITE,
                    diameterDp = 14,
                    halo = false,
                )
            }
            mapView.overlays.add(startMarker)

            val isSaved = selectedTrip != null
            val endMarker = Marker(mapView).apply {
                position = geoPoints.last()
                title = if (isSaved) "Finish" else "Vehicle"
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = createCircleMarkerDrawable(
                    context = context,
                    fillColor = if (isSaved) palette.dangerCrimson.toArgb() else palette.accentCyan.toArgb(),
                    strokeColor = android.graphics.Color.WHITE,
                    diameterDp = if (isSaved) 15 else 16,
                    halo = !isSaved,
                )
            }
            mapView.overlays.add(endMarker)
        } else if (currentLocation != null) {
            val vehicleMarker = Marker(mapView).apply {
                position = OsmGeoPoint(currentLocation.latitude, currentLocation.longitude)
                title = "Vehicle"
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = createCircleMarkerDrawable(
                    context = context,
                    fillColor = palette.accentCyan.toArgb(),
                    strokeColor = android.graphics.Color.WHITE,
                    diameterDp = 16,
                    halo = true,
                )
            }
            mapView.overlays.add(vehicleMarker)
        }
        mapView.invalidate()
    }

    // Follow active vehicle when enabled
    LaunchedEffect(mapView, currentLocation, followCamera, selectedTrip) {
        if (followCamera && selectedTrip == null && currentLocation != null) {
            val target = OsmGeoPoint(currentLocation.latitude, currentLocation.longitude)
            if (!hasAutoZoomedToFix) {
                hasAutoZoomedToFix = true
                mapView.controller.animateTo(target, 15.5, 450L)
            } else {
                mapView.controller.animateTo(target)
            }
        }
    }

    // Frame full route when inspecting a saved trip
    LaunchedEffect(mapView, selectedTrip?.id, displayedPoints.size) {
        if (selectedTrip != null && displayedPoints.size >= 2) {
            val geoPoints = displayedPoints.map { OsmGeoPoint(it.latitude, it.longitude) }
            mapView.post {
                runCatching {
                    val bounds = BoundingBox.fromGeoPoints(geoPoints)
                    mapView.zoomToBoundingBox(bounds, true, 90)
                }
            }
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(palette.dialFace)
            .border(1.dp, palette.border, RoundedCornerShape(18.dp)),
    ) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier
                .fillMaxSize()
                .testTag("osm_map_view"),
        )

        // Follow camera & zoom controls
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                onClick = onToggleFollow,
                shape = CircleShape,
                color = palette.panelSurface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, if (followCamera) palette.accentCyan else palette.border),
                modifier = Modifier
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

            Surface(
                onClick = { mapView.controller.zoomIn() },
                shape = CircleShape,
                color = palette.panelSurface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("zoom_in_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.cd_zoom_in),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Surface(
                onClick = { mapView.controller.zoomOut() },
                shape = CircleShape,
                color = palette.panelSurface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("zoom_out_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = stringResource(R.string.cd_zoom_out),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Bottom HUD overlay with attribution pill above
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

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = palette.panelSurface.copy(alpha = 0.8f),
                border = BorderStroke(0.5.dp, palette.border.copy(alpha = 0.6f)),
            ) {
                Text(
                    text = stringResource(R.string.map_osm_attribution),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.panelSurface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth(),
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
}

private fun configureOsmdroid(context: Context) {
    val appCtx = context.applicationContext
    val config = Configuration.getInstance()
    config.userAgentValue = "ApexOBD/1.0 (${appCtx.packageName})"
    val baseDir = File(appCtx.cacheDir, "osmdroid").apply { mkdirs() }
    val tileDir = File(baseDir, "tiles").apply { mkdirs() }
    config.osmdroidBasePath = baseDir
    config.osmdroidTileCache = tileDir
}

private fun createCircleMarkerDrawable(
    context: Context,
    fillColor: Int,
    strokeColor: Int,
    diameterDp: Int,
    halo: Boolean,
): Drawable {
    val density = context.resources.displayMetrics.density
    val corePx = (diameterDp * density).toInt().coerceAtLeast(16)
    val strokePx = (2.5f * density).toInt().coerceAtLeast(3)

    val core = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fillColor)
        setStroke(strokePx, strokeColor)
        setSize(corePx, corePx)
    }

    if (!halo) return core

    val haloPx = ((diameterDp + 14) * density).toInt().coerceAtLeast(corePx + 14)
    val haloColor = android.graphics.Color.argb(
        72,
        android.graphics.Color.red(fillColor),
        android.graphics.Color.green(fillColor),
        android.graphics.Color.blue(fillColor),
    )
    val outer = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(haloColor)
        setSize(haloPx, haloPx)
    }

    return LayerDrawable(arrayOf(outer, core)).apply {
        val inset = (haloPx - corePx) / 2
        setLayerInset(1, inset, inset, inset, inset)
        setBounds(0, 0, haloPx, haloPx)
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
private fun TripVehicleFilterBar(
    vehicles: List<VehicleEntity>,
    selectedVehicleId: Long?,
    onSelectVehicleFilter: (Long?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selectedVehicleId == null,
            onClick = { onSelectVehicleFilter(null) },
            label = { Text("All Vehicles", maxLines = 1) },
            modifier = Modifier.testTag("trip_filter_all"),
        )
        vehicles.forEach { vehicle ->
            val isBike = vehicle.category == VehicleCategory.TWO_WHEELER.name
            FilterChip(
                selected = selectedVehicleId == vehicle.id,
                onClick = { onSelectVehicleFilter(vehicle.id) },
                leadingIcon = {
                    Icon(
                        imageVector = if (isBike) Icons.Rounded.TwoWheeler else Icons.Rounded.DirectionsCar,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = { Text(vehicle.name, maxLines = 1) },
                modifier = Modifier.testTag("trip_filter_${vehicle.id}"),
            )
        }
    }
}

@Composable
private fun TripsSideList(
    vehicles: List<VehicleEntity>,
    vehicleMap: Map<Long, VehicleEntity>,
    selectedVehicleId: Long?,
    onSelectVehicleFilter: (Long?) -> Unit,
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
        if (vehicles.isNotEmpty()) {
            item {
                TripVehicleFilterBar(
                    vehicles = vehicles,
                    selectedVehicleId = selectedVehicleId,
                    onSelectVehicleFilter = onSelectVehicleFilter,
                )
            }
        }
        if (savedTrips.isEmpty()) {
            item { EmptyTripsCard() }
        } else {
            items(savedTrips, key = { it.id }) { trip ->
                TripHistoryCard(
                    trip = trip,
                    isBike = vehicleMap[trip.vehicleId]?.category == VehicleCategory.TWO_WHEELER.name,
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
    isBike: Boolean,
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
                Icon(
                    imageVector = if (isBike) Icons.Rounded.TwoWheeler else Icons.Rounded.DirectionsCar,
                    contentDescription = null,
                    tint = palette.accentCyan,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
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
                            modifier = Modifier.weight(1f, fill = false),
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
                        text = "${formatDuration(durationSec)} · ${trip.fuelType} · Est. ${CurrencyFormatter.formatRupee(trip.estimatedCost)}",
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
