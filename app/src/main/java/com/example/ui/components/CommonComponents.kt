package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ConnectionState
import com.example.data.model.DisplayMode
import com.example.ui.theme.LocalCockpitColors

@Composable
fun ConnectionStatusPill(
    state: ConnectionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    val (label, dotColor, icon) = when (state) {
        is ConnectionState.Connected -> Triple(
            stringResource(R.string.status_connected),
            palette.okEmerald,
            Icons.Rounded.BluetoothConnected,
        )
        is ConnectionState.Connecting -> Triple(
            stringResource(R.string.status_connecting),
            palette.warningAmber,
            Icons.Rounded.Bluetooth,
        )
        is ConnectionState.Initializing -> Triple(
            state.step,
            palette.warningAmber,
            Icons.Rounded.Bluetooth,
        )
        is ConnectionState.Simulation -> Triple(
            stringResource(R.string.status_simulation),
            palette.warningAmber,
            Icons.Rounded.WarningAmber,
        )
        is ConnectionState.Error -> Triple(
            stringResource(R.string.status_error),
            palette.dangerCrimson,
            Icons.Rounded.Bluetooth,
        )
        ConnectionState.Disconnected -> Triple(
            stringResource(R.string.status_disconnected),
            palette.textSecondary,
            Icons.Rounded.Bluetooth,
        )
    }

    val cd = stringResource(R.string.cd_connection_status)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = palette.panelSurface,
        border = BorderStroke(1.dp, if (state is ConnectionState.Connected || state is ConnectionState.Simulation) dotColor.copy(alpha = 0.65f) else palette.border),
        modifier = modifier
            .height(48.dp)
            .testTag("connection_status_pill")
            .semantics { contentDescription = "$cd: $label" },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = dotColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SimulationSafetyBanner(
    onStopSimulation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("simulation_safety_banner"),
        shape = RoundedCornerShape(12.dp),
        color = palette.warningAmber.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, palette.warningAmber.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = palette.warningAmber,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.simulation_banner_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.warningAmber,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.simulation_banner_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onStopSimulation,
                modifier = Modifier.testTag("stop_simulation_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.disconnect_scanner),
                    tint = palette.warningAmber,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Prominent 1-tap selectable mode switcher for Analog, Digital, and Hybrid telemetry clusters.
 */
@Composable
fun DisplayModeSelector(
    selectedMode: DisplayMode,
    onSelectMode: (DisplayMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    val modes = DisplayMode.entries
    val selectedIndex = modes.indexOf(selectedMode).coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.panelSurface)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .padding(4.dp)
            .testTag("display_mode_selector"),
    ) {
        val segmentWidth = maxWidth / modes.size
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "modeIndicatorOffset",
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            palette.accentCyan.copy(alpha = if (palette.isDark) 0.28f else 0.18f),
                            palette.accentCyan.copy(alpha = if (palette.isDark) 0.16f else 0.10f),
                        )
                    )
                )
                .border(1.dp, palette.accentCyan.copy(alpha = 0.7f), RoundedCornerShape(10.dp)),
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            modes.forEach { mode ->
                val isSelected = mode == selectedMode
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) palette.accentCyan else palette.textSecondary,
                    label = "modeContentColor",
                )
                val icon = when (mode) {
                    DisplayMode.ANALOG -> Icons.Rounded.Speed
                    DisplayMode.DIGITAL -> Icons.Rounded.Memory
                    DisplayMode.HYBRID -> Icons.Rounded.Dashboard
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Tab) { onSelectMode(mode) }
                        .testTag("mode_tab_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = mode.label.uppercase(),
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Progressive Formula-style shift light LED bar across the top of the telemetry cluster.
 */
@Composable
fun ShiftLightBar(
    rpm: Int,
    shiftLightRpm: Int,
    redlineRpm: Int,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    val segmentCount = 14
    val startRpm = (shiftLightRpm * 0.55f).toInt().coerceAtLeast(2000)
    val progress = ((rpm - startRpm).toFloat() / (redlineRpm - startRpm).coerceAtLeast(500)).coerceIn(0f, 1f)
    val litCount = (progress * segmentCount).toInt()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.panelSurface)
            .border(1.dp, palette.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until segmentCount) {
            val fraction = i.toFloat() / (segmentCount - 1)
            val activeColor = when {
                fraction < 0.45f -> palette.okEmerald
                fraction < 0.75f -> palette.warningAmber
                else -> palette.dangerCrimson
            }
            val isLit = i < litCount
            val segColor = if (isLit) activeColor else palette.border.copy(alpha = 0.45f)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(segColor),
            )
        }
    }
}

@Composable
fun CockpitCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val palette = LocalCockpitColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = palette.panelSurface,
        border = BorderStroke(1.dp, borderColor ?: palette.border),
    ) {
        content()
    }
}

@Composable
fun SectionHeader(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.Tune,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.accentCyan,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.titleSmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

fun tachometerMaxRpm(redlineRpm: Int): Int = when {
    redlineRpm <= 7500 -> 8000
    redlineRpm <= 9500 -> 10000
    redlineRpm <= 11500 -> 12000
    redlineRpm <= 13500 -> 14000
    else -> 16000
}

