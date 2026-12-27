package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.FuelUpEntity
import com.example.data.db.VehicleEntity
import com.example.data.model.AppPreferences
import com.example.data.model.CurrencyFormatter
import com.example.data.model.EconomyUnit
import com.example.data.model.FuelType
import com.example.data.model.VehicleCategory
import com.example.data.obd.FuelUpComputedMetrics
import com.example.data.obd.VehicleFuelSummary
import com.example.ui.components.CockpitCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalCockpitColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun FuelLogScreen(
    vehicles: List<VehicleEntity>,
    activeVehicle: VehicleEntity?,
    selectedVehicleId: Long?,
    entries: List<FuelUpComputedMetrics>,
    summary: VehicleFuelSummary,
    preferences: AppPreferences,
    onSelectVehicleFilter: (Long?) -> Unit,
    onSaveFuelUp: (FuelUpEntity) -> Unit,
    onDeleteFuelUp: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    var showEditor by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<FuelUpEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<FuelUpEntity?>(null) }

    val vehicleMap = remember(vehicles) { vehicles.associateBy { it.id } }

    if (showEditor) {
        val defaultVehicle = editingEntry?.let { vehicleMap[it.vehicleId] }
            ?: selectedVehicleId?.let { vehicleMap[it] }
            ?: activeVehicle
            ?: vehicles.firstOrNull()

        FuelUpEditorDialog(
            initialEntry = editingEntry,
            vehicles = vehicles,
            defaultVehicle = defaultVehicle,
            defaultFuelType = defaultVehicle?.let {
                runCatching { FuelType.valueOf(it.fuelType) }.getOrDefault(preferences.fuelType)
            } ?: preferences.fuelType,
            defaultPricePerLiter = preferences.fuelPricePerLiter.toDouble(),
            onSave = { entity ->
                onSaveFuelUp(entity)
                showEditor = false
                editingEntry = null
            },
            onDismiss = {
                showEditor = false
                editingEntry = null
            },
        )
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Fuel-Up Record?") },
            text = {
                val fuelLabel = runCatching { FuelType.valueOf(entry.fuelType).label }.getOrDefault(entry.fuelType)
                Text("Remove ${String.format(Locale.US, "%.2f L", entry.liters)} $fuelLabel (${CurrencyFormatter.formatRupee(entry.totalCost)}) entry?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteFuelUp(entry.id)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.dangerCrimson),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "FUEL LOG",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                        )
                        Text(
                            text = "INR (₹) Spend · Tank-to-Tank Mileage",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(
                        onClick = {
                            editingEntry = null
                            showEditor = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("add_fuel_up_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ADD FILL", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Per-Vehicle filter chips
            if (vehicles.isNotEmpty()) {
                item {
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
                            modifier = Modifier.testTag("fuel_filter_all"),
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
                                modifier = Modifier.testTag("fuel_filter_${vehicle.id}"),
                            )
                        }
                    }
                }
            }

            // Summary KPI card
            item {
                val scopeLabel = selectedVehicleId?.let { vehicleMap[it]?.name } ?: "All Vehicles"
                FuelSummaryCard(
                    title = scopeLabel,
                    summary = summary,
                    economyUnit = preferences.economyUnit,
                )
            }

            item {
                SectionHeader(
                    title = "Fuel-Up History (${entries.size})",
                    icon = Icons.Rounded.LocalGasStation,
                )
            }

            if (entries.isEmpty()) {
                item {
                    CockpitCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalGasStation,
                                contentDescription = null,
                                tint = palette.accentCyan.copy(alpha = 0.8f),
                                modifier = Modifier.size(34.dp),
                            )
                            Text(
                                text = "No Fuel-Ups Logged Yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "Record E20, XP95, XP100, HSD, or XTRAMILE fill-ups with price (₹), odometer, date & time. Full-tank entries calculate true km/L and ₹/km averages per vehicle.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }
            } else {
                items(entries, key = { it.entry.id }) { computed ->
                    val v = vehicleMap[computed.entry.vehicleId]
                    val isBike = v?.category == VehicleCategory.TWO_WHEELER.name
                    FuelUpCard(
                        computed = computed,
                        isBike = isBike,
                        economyUnit = preferences.economyUnit,
                        onEdit = {
                            editingEntry = computed.entry
                            showEditor = true
                        },
                        onDelete = { pendingDelete = computed.entry },
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun FuelSummaryCard(
    title: String,
    summary: VehicleFuelSummary,
    economyUnit: EconomyUnit,
) {
    val palette = LocalCockpitColors.current
    val avgEconDisplay = when {
        summary.avgKmPerLiter == null -> "—"
        economyUnit == EconomyUnit.KM_PER_L -> String.format(Locale.US, "%.1f km/L", summary.avgKmPerLiter)
        else -> "${economyUnit.formatFromLPer100km(summary.avgLPer100km)} ${economyUnit.shortLabel()}"
    }
    val lastEconDisplay = when {
        summary.lastKmPerLiter == null -> "—"
        economyUnit == EconomyUnit.KM_PER_L -> String.format(Locale.US, "%.1f km/L", summary.lastKmPerLiter)
        else -> "${economyUnit.formatFromLPer100km(summary.lastLPer100km)} ${economyUnit.shortLabel()}"
    }

    CockpitCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("fuel_summary_card"),
        borderColor = palette.okEmerald.copy(alpha = 0.55f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = avgEconDisplay,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Bold,
                        ),
                        color = palette.okEmerald,
                    )
                    Text(
                        text = if (summary.avgKmPerLiter != null) "AVERAGE MILEAGE (FULL-TO-FULL)" else "LOG 2 FULL TANKS FOR AVG",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("LAST FILL", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    Text(
                        text = lastEconDisplay,
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold),
                        color = palette.accentCyan,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("COST / KM", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    Text(
                        text = summary.avgCostPerKm?.let { "${CurrencyFormatter.formatRupee(it)}/km" } ?: "—",
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold),
                        color = palette.warningAmber,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SummaryStat("TOTAL SPEND", CurrencyFormatter.formatRupee(summary.totalCost), palette.textPrimary)
                SummaryStat("TOTAL FUEL", String.format(Locale.US, "%.2f L", summary.totalLiters), palette.warningAmber)
                SummaryStat("DISTANCE", String.format(Locale.US, "%.0f km", summary.totalDistanceKm), palette.accentCyan)
                SummaryStat("FILLS", "${summary.fillCount}", palette.textPrimary)
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    val palette = LocalCockpitColors.current
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
        Text(
            value,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold),
            color = color,
        )
    }
}

@Composable
private fun FuelUpCard(
    computed: FuelUpComputedMetrics,
    isBike: Boolean,
    economyUnit: EconomyUnit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalCockpitColors.current
    val entry = computed.entry
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy · hh:mm a", Locale.getDefault()) }
    val fuelLabel = remember(entry.fuelType) {
        runCatching { FuelType.valueOf(entry.fuelType).label }.getOrDefault(entry.fuelType)
    }

    CockpitCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit() }
            .testTag("fuel_up_card_${entry.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (isBike) Icons.Rounded.TwoWheeler else Icons.Rounded.DirectionsCar,
                    contentDescription = null,
                    tint = palette.accentCyan,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = entry.vehicleName.ifBlank { "General" },
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        BadgePill(text = fuelLabel, color = palette.accentCyan)
                        BadgePill(
                            text = if (entry.isFullTank) "FULL" else "PARTIAL",
                            color = if (entry.isFullTank) palette.okEmerald else palette.warningAmber,
                        )
                    }
                    Text(
                        text = dateFmt.format(Date(entry.timestampMs)),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_fuel_up_${entry.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete fuel-up",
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
                SummaryStat("TOTAL", CurrencyFormatter.formatRupee(entry.totalCost), palette.textPrimary)
                SummaryStat("QTY", String.format(Locale.US, "%.2f L", entry.liters), palette.warningAmber)
                SummaryStat("RATE", CurrencyFormatter.formatRupee(entry.pricePerLiter), palette.textSecondary)
                SummaryStat("ODO", String.format(Locale.US, "%,.0f km", entry.odometerKm), palette.accentCyan)
            }

            if (computed.kmPerLiter != null || entry.stationNote.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (computed.kmPerLiter != null) {
                        val econText = if (economyUnit == EconomyUnit.KM_PER_L) {
                            String.format(Locale.US, "%.1f km/L", computed.kmPerLiter)
                        } else {
                            "${economyUnit.formatFromLPer100km(computed.lPer100km)} ${economyUnit.shortLabel()}"
                        }
                        val distText = computed.distanceSincePrevKm?.let { String.format(Locale.US, " · +%.0f km", it) } ?: ""
                        val costKmText = computed.costPerKm?.let { " · ${CurrencyFormatter.formatRupee(it)}/km" } ?: ""
                        Text(
                            text = "$econText$costKmText$distText",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.okEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = if (entry.isFullTank) "Baseline full tank" else "Awaiting next full tank",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                        )
                    }
                    if (entry.stationNote.isNotBlank()) {
                        Text(
                            text = entry.stationNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BadgePill(text: String, color: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = color,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FuelUpEditorDialog(
    initialEntry: FuelUpEntity?,
    vehicles: List<VehicleEntity>,
    defaultVehicle: VehicleEntity?,
    defaultFuelType: FuelType,
    defaultPricePerLiter: Double,
    onSave: (FuelUpEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalCockpitColors.current
    var selectedVehicleId by remember { mutableStateOf(initialEntry?.vehicleId ?: defaultVehicle?.id ?: 0L) }
    var selectedFuelType by remember {
        mutableStateOf(
            initialEntry?.let { runCatching { FuelType.valueOf(it.fuelType) }.getOrDefault(defaultFuelType) }
                ?: defaultFuelType
        )
    }
    var litersText by remember {
        mutableStateOf(initialEntry?.liters?.let { String.format(Locale.US, "%.2f", it) } ?: "")
    }
    var priceText by remember {
        mutableStateOf(
            String.format(Locale.US, "%.2f", initialEntry?.pricePerLiter ?: defaultPricePerLiter)
        )
    }
    var totalText by remember {
        mutableStateOf(initialEntry?.totalCost?.let { String.format(Locale.US, "%.2f", it) } ?: "")
    }
    var odometerText by remember {
        mutableStateOf(initialEntry?.odometerKm?.let { String.format(Locale.US, "%.0f", it) } ?: "")
    }
    var isFullTank by remember { mutableStateOf(initialEntry?.isFullTank ?: true) }
    var stationNote by remember { mutableStateOf(initialEntry?.stationNote ?: "") }
    var timestampMs by remember { mutableLongStateOf(initialEntry?.timestampMs ?: System.currentTimeMillis()) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val dateDisplayFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    val timeDisplayFmt = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

    if (showDatePicker) {
        val localCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val utcInit = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(localCal.get(Calendar.YEAR), localCal.get(Calendar.MONTH), localCal.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = utcInit)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { pickedUtc ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = pickedUtc
                            }
                            val updated = Calendar.getInstance().apply {
                                timeInMillis = timestampMs
                                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                            }
                            timestampMs = updated.timeInMillis
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val timePickerState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = false,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Fuel-Up Time") },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = Calendar.getInstance().apply {
                            timeInMillis = timestampMs
                            set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                            set(Calendar.MINUTE, timePickerState.minute)
                            set(Calendar.SECOND, 0)
                        }
                        timestampMs = updated.timeInMillis
                        showTimePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.LocalGasStation, contentDescription = null, tint = palette.accentCyan)
                Text(if (initialEntry != null) "Edit Fuel-Up" else "Record Fuel-Up")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (vehicles.isNotEmpty()) {
                    Text("VEHICLE", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        vehicles.forEach { v ->
                            val isBike = v.category == VehicleCategory.TWO_WHEELER.name
                            FilterChip(
                                selected = selectedVehicleId == v.id,
                                onClick = {
                                    selectedVehicleId = v.id
                                    selectedFuelType = runCatching { FuelType.valueOf(v.fuelType) }.getOrDefault(selectedFuelType)
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isBike) Icons.Rounded.TwoWheeler else Icons.Rounded.DirectionsCar,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = { Text(v.name, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }

                Text("FUEL TYPE", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FuelType.entries.forEach { ft ->
                        FilterChip(
                            selected = selectedFuelType == ft,
                            onClick = { selectedFuelType = ft },
                            label = { Text(ft.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("fuel_dialog_type_${ft.name.lowercase()}"),
                        )
                    }
                }

                // Date & Time picker row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("fuel_date_picker_button"),
                    ) {
                        Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(dateDisplayFmt.format(Date(timestampMs)), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showTimePicker = true },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("fuel_time_picker_button"),
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(timeDisplayFmt.format(Date(timestampMs)), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = litersText,
                        onValueChange = { raw ->
                            litersText = raw
                            val l = raw.toDoubleOrNull()
                            val p = priceText.toDoubleOrNull()
                            if (l != null && p != null && l > 0 && p > 0) {
                                totalText = String.format(Locale.US, "%.2f", l * p)
                            }
                        },
                        label = { Text("Liters (L)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("fuel_liters_input"),
                    )
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { raw ->
                            priceText = raw
                            val p = raw.toDoubleOrNull()
                            val l = litersText.toDoubleOrNull()
                            if (l != null && p != null && l > 0 && p > 0) {
                                totalText = String.format(Locale.US, "%.2f", l * p)
                            }
                        },
                        label = { Text("₹ / Liter") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("fuel_price_input"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = totalText,
                        onValueChange = { raw ->
                            totalText = raw
                            val t = raw.toDoubleOrNull()
                            val p = priceText.toDoubleOrNull()
                            if (t != null && p != null && t > 0 && p > 0) {
                                litersText = String.format(Locale.US, "%.2f", t / p)
                            }
                        },
                        label = { Text("Total (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("fuel_total_input"),
                    )
                    OutlinedTextField(
                        value = odometerText,
                        onValueChange = { odometerText = it },
                        label = { Text("Odometer (km)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("fuel_odometer_input"),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.dialFace,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Full Tank Fill-Up", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                            Text(
                                "Used as baseline for accurate km/L & ₹/km",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                            )
                        }
                        Switch(
                            checked = isFullTank,
                            onCheckedChange = { isFullTank = it },
                            modifier = Modifier.testTag("fuel_full_tank_switch"),
                        )
                    }
                }

                OutlinedTextField(
                    value = stationNote,
                    onValueChange = { stationNote = it },
                    label = { Text("Fuel Station / Notes (optional)") },
                    placeholder = { Text("e.g. IndianOil XP95 · Highway trip") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                validationError?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = palette.dangerCrimson)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val l = litersText.toDoubleOrNull() ?: 0.0
                    val p = priceText.toDoubleOrNull() ?: 0.0
                    val t = totalText.toDoubleOrNull() ?: (l * p)
                    val odo = odometerText.toDoubleOrNull()
                    if (l <= 0.0) {
                        validationError = "Enter a valid fuel quantity (L)."
                        return@Button
                    }
                    if (p <= 0.0 && t <= 0.0) {
                        validationError = "Enter fuel price (₹/L) or total cost (₹)."
                        return@Button
                    }
                    if (odo == null || odo < 0.0) {
                        validationError = "Enter the current odometer reading (km)."
                        return@Button
                    }
                    val chosenVehicle = vehicles.firstOrNull { it.id == selectedVehicleId }
                    val finalPrice = if (p > 0.0) p else t / l
                    val finalTotal = if (t > 0.0) t else l * finalPrice
                    onSave(
                        FuelUpEntity(
                            id = initialEntry?.id ?: 0L,
                            vehicleId = chosenVehicle?.id ?: 0L,
                            vehicleName = chosenVehicle?.name ?: "General",
                            timestampMs = timestampMs,
                            fuelType = selectedFuelType.name,
                            liters = l,
                            pricePerLiter = finalPrice,
                            totalCost = finalTotal,
                            odometerKm = odo,
                            isFullTank = isFullTank,
                            stationNote = stationNote,
                        )
                    )
                },
                modifier = Modifier.testTag("save_fuel_up_button"),
            ) {
                Text("Save Fill")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
