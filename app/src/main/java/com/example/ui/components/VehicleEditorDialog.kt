package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.VehicleEntity
import com.example.data.model.FuelType
import com.example.data.model.VehicleCategory
import com.example.data.obd.ObdProtocol
import com.example.ui.theme.LocalCockpitColors
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VehicleEditorDialog(
    initialVehicle: VehicleEntity?,
    detectedVin: String?,
    canReadVin: Boolean,
    isReadingVin: Boolean,
    onReadVin: ((String?) -> Unit) -> Unit,
    onSave: (VehicleEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalCockpitColors.current
    var category by remember {
        mutableStateOf(
            initialVehicle?.let { runCatching { VehicleCategory.valueOf(it.category) }.getOrDefault(VehicleCategory.CAR) }
                ?: VehicleCategory.CAR
        )
    }
    var name by remember { mutableStateOf(initialVehicle?.name ?: "") }
    var make by remember { mutableStateOf(initialVehicle?.make ?: "") }
    var model by remember { mutableStateOf(initialVehicle?.model ?: "") }
    var yearText by remember {
        mutableStateOf(
            initialVehicle?.year?.toString()
                ?: detectedVin?.let { ObdProtocol.decodeModelYearFromVin(it)?.toString() }
                ?: ""
        )
    }
    var vin by remember { mutableStateOf(initialVehicle?.vin ?: detectedVin.orEmpty()) }
    var fuelType by remember {
        mutableStateOf(
            initialVehicle?.let { runCatching { FuelType.valueOf(it.fuelType) }.getOrDefault(FuelType.E20) }
                ?: FuelType.E20
        )
    }
    var displacementL by remember { mutableFloatStateOf(initialVehicle?.engineDisplacementL ?: 1.5f) }
    var tankL by remember { mutableFloatStateOf(initialVehicle?.tankCapacityL ?: 45f) }
    var vePct by remember { mutableIntStateOf(initialVehicle?.volumetricEfficiencyPct ?: 82) }
    var fuelTrim by remember { mutableFloatStateOf(initialVehicle?.fuelTrimFactor ?: 1.0f) }
    var redlineRpm by remember { mutableIntStateOf(initialVehicle?.redlineRpm ?: 6500) }
    var shiftLightRpm by remember { mutableIntStateOf(initialVehicle?.shiftLightRpm ?: 5800) }

    val isBike = category == VehicleCategory.TWO_WHEELER

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (isBike) Icons.Rounded.TwoWheeler else Icons.Rounded.DirectionsCar,
                    contentDescription = null,
                    tint = palette.accentCyan,
                )
                Text(if (initialVehicle != null) "Edit Vehicle" else "Add Vehicle Profile")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("VEHICLE TYPE", style = MaterialTheme.typography.titleSmall, color = palette.textSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VehicleCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = {
                                if (category != cat) {
                                    category = cat
                                    if (initialVehicle == null) {
                                        if (cat == VehicleCategory.TWO_WHEELER) {
                                            displacementL = 0.20f
                                            tankL = 12f
                                            redlineRpm = 9500
                                            shiftLightRpm = 8500
                                            fuelType = FuelType.E20
                                        } else {
                                            displacementL = 1.5f
                                            tankL = 45f
                                            redlineRpm = 6500
                                            shiftLightRpm = 5800
                                            fuelType = FuelType.E20
                                        }
                                    } else {
                                        if (cat == VehicleCategory.TWO_WHEELER) {
                                            displacementL = displacementL.coerceIn(0.05f, 2.0f)
                                            tankL = tankL.coerceIn(3f, 40f)
                                            redlineRpm = redlineRpm.coerceIn(5000, 15000)
                                        } else {
                                            displacementL = displacementL.coerceIn(0.6f, 6.4f)
                                            tankL = tankL.coerceIn(20f, 140f)
                                            redlineRpm = redlineRpm.coerceIn(4000, 9000)
                                        }
                                        shiftLightRpm = shiftLightRpm.coerceIn(2500, (redlineRpm - 250).coerceAtLeast(2500))
                                    }
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (cat == VehicleCategory.TWO_WHEELER) Icons.Rounded.TwoWheeler else Icons.Rounded.DirectionsCar,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            label = { Text(cat.label, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vehicle_category_${cat.name.lowercase()}"),
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Profile Name") },
                    placeholder = { Text(if (isBike) "e.g. Duke 250 / Activa" else "e.g. Creta / Swift") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vehicle_name_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = make,
                        onValueChange = { make = it },
                        label = { Text("Make") },
                        placeholder = { Text(if (isBike) "KTM / Honda" else "Hyundai / Tata") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("Model") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = yearText,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) yearText = it },
                    label = { Text("Model Year") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = vin,
                        onValueChange = { vin = it.uppercase().take(17) },
                        label = { Text("VIN / Chassis (17 chars)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.weight(1f).testTag("vehicle_vin_input"),
                    )
                    OutlinedButton(
                        onClick = {
                            onReadVin { fetched ->
                                if (!fetched.isNullOrBlank()) {
                                    vin = fetched
                                    if (yearText.isBlank()) {
                                        ObdProtocol.decodeModelYearFromVin(fetched)?.let { yearText = it.toString() }
                                    }
                                }
                            }
                        },
                        enabled = canReadVin && !isReadingVin,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(52.dp).testTag("vehicle_read_vin_button"),
                    ) {
                        if (isReadingVin) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Read VIN from OBD2", modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Text("FUEL TYPE", style = MaterialTheme.typography.titleSmall, color = palette.textSecondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FuelType.entries.forEach { ft ->
                        FilterChip(
                            selected = fuelType == ft,
                            onClick = { fuelType = ft },
                            label = { Text(ft.label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                if (isBike) {
                    val ccValue = (displacementL * 1000f).roundToInt()
                    SliderRow(
                        label = "Engine Capacity",
                        valueText = "$ccValue cc",
                        value = displacementL.coerceIn(0.05f, 2.0f),
                        valueRange = 0.05f..2.0f,
                        onValueChange = { displacementL = ((it * 40f).roundToInt() / 40f).coerceIn(0.05f, 2.0f) },
                    )
                    SliderRow(
                        label = "Tank Capacity",
                        valueText = "${tankL.roundToInt()} L",
                        value = tankL.coerceIn(3f, 40f),
                        valueRange = 3f..40f,
                        onValueChange = { tankL = it.roundToInt().toFloat().coerceIn(3f, 40f) },
                    )
                    SliderRow(
                        label = "Redline RPM",
                        valueText = "%,d".format(redlineRpm),
                        value = redlineRpm.toFloat().coerceIn(5000f, 15000f),
                        valueRange = 5000f..15000f,
                        onValueChange = {
                            redlineRpm = ((it / 250f).roundToInt() * 250).coerceIn(5000, 15000)
                            if (shiftLightRpm >= redlineRpm) shiftLightRpm = (redlineRpm - 500).coerceAtLeast(3000)
                        },
                    )
                    SliderRow(
                        label = "Shift Light RPM",
                        valueText = "%,d".format(shiftLightRpm),
                        value = shiftLightRpm.toFloat().coerceIn(3000f, (redlineRpm - 250).coerceAtLeast(3250).toFloat()),
                        valueRange = 3000f..(redlineRpm - 250).coerceAtLeast(3250).toFloat(),
                        onValueChange = {
                            shiftLightRpm = ((it / 250f).roundToInt() * 250).coerceIn(3000, (redlineRpm - 250).coerceAtLeast(3000))
                        },
                    )
                } else {
                    SliderRow(
                        label = "Displacement",
                        valueText = String.format(Locale.US, "%.1f L", displacementL),
                        value = displacementL.coerceIn(0.6f, 6.4f),
                        valueRange = 0.6f..6.4f,
                        onValueChange = { displacementL = ((it * 10f).roundToInt() / 10f).coerceIn(0.6f, 6.4f) },
                    )
                    SliderRow(
                        label = "Tank Capacity",
                        valueText = "${tankL.roundToInt()} L",
                        value = tankL.coerceIn(20f, 140f),
                        valueRange = 20f..140f,
                        onValueChange = { tankL = it.roundToInt().toFloat().coerceIn(20f, 140f) },
                    )
                    SliderRow(
                        label = "Redline RPM",
                        valueText = "%,d".format(redlineRpm),
                        value = redlineRpm.toFloat().coerceIn(4000f, 9000f),
                        valueRange = 4000f..9000f,
                        onValueChange = {
                            redlineRpm = ((it / 250f).roundToInt() * 250).coerceIn(4000, 9000)
                            if (shiftLightRpm >= redlineRpm) shiftLightRpm = (redlineRpm - 500).coerceAtLeast(3000)
                        },
                    )
                    SliderRow(
                        label = "Shift Light RPM",
                        valueText = "%,d".format(shiftLightRpm),
                        value = shiftLightRpm.toFloat().coerceIn(3000f, (redlineRpm - 250).coerceAtLeast(3250).toFloat()),
                        valueRange = 3000f..(redlineRpm - 250).coerceAtLeast(3250).toFloat(),
                        onValueChange = {
                            shiftLightRpm = ((it / 250f).roundToInt() * 250).coerceIn(3000, (redlineRpm - 250).coerceAtLeast(3000))
                        },
                    )
                }

                SliderRow(
                    label = "Volumetric Efficiency",
                    valueText = "$vePct%",
                    value = vePct.toFloat(),
                    valueRange = 60f..115f,
                    onValueChange = { vePct = it.roundToInt() },
                )
                SliderRow(
                    label = "Fuel Calibration Trim",
                    valueText = String.format(Locale.US, "%+.0f%%", (fuelTrim - 1f) * 100f),
                    value = fuelTrim,
                    valueRange = 0.75f..1.25f,
                    onValueChange = { fuelTrim = ((it * 100f).roundToInt() / 100f) },
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val entity = VehicleEntity(
                        id = initialVehicle?.id ?: 0L,
                        name = name,
                        make = make,
                        model = model,
                        year = yearText.toIntOrNull(),
                        vin = vin,
                        fuelType = fuelType.name,
                        category = category.name,
                        engineDisplacementL = displacementL,
                        tankCapacityL = tankL,
                        volumetricEfficiencyPct = vePct,
                        fuelTrimFactor = fuelTrim,
                        redlineRpm = redlineRpm,
                        shiftLightRpm = shiftLightRpm,
                    )
                    onSave(entity)
                },
                modifier = Modifier.testTag("save_vehicle_button"),
            ) {
                Text("Save Vehicle")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    val palette = LocalCockpitColors.current
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Text(
                valueText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = palette.accentCyan,
            )
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = valueRange)
    }
}
