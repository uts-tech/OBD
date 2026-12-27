package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalCockpitColors

/**
 * Race-spec digital tachometer bar cluster with segmented LED blocks, peak marker, and giant tabular RPM numeral.
 */
@Composable
fun DigitalRpmHeroCard(
    rpm: Int?,
    maxRpm: Int = 8000,
    shiftLightRpm: Int = 5800,
    redlineRpm: Int = 6500,
    peakRpm: Int = 0,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    val currentRpm = (rpm ?: 0).coerceIn(0, maxRpm)
    val frac = currentRpm.toFloat() / maxRpm
    val animatedFrac by animateFloatAsState(
        targetValue = frac,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "digitalRpmBar",
    )

    val rpmColor = when {
        rpm == null -> palette.textSecondary
        rpm >= redlineRpm -> palette.dangerCrimson
        rpm >= shiftLightRpm -> palette.warningAmber
        else -> palette.accentCyan
    }

    val segments = 28
    val litSegments = (animatedFrac * segments).toInt()
    val peakSegment = if (peakRpm > 0) ((peakRpm.toFloat() / maxRpm).coerceIn(0f, 1f) * (segments - 1)).toInt() else -1

    CockpitCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("digital_rpm_card"),
        borderColor = if (rpm != null && rpm >= redlineRpm) palette.dangerCrimson.copy(alpha = 0.75f) else null,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text(
                        text = "ENGINE SPEED",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = rpm?.let { "%,d".format(it) } ?: "——",
                        style = MaterialTheme.typography.displayMedium,
                        color = rpmColor,
                        maxLines = 1,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "RPM",
                        style = MaterialTheme.typography.titleMedium,
                        color = rpmColor,
                    )
                    Text(
                        text = if (peakRpm > 0) "PK %,d".format(peakRpm) else "RED %,d".format(redlineRpm),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Segmented horizontal motorsport rev bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                for (i in 0 until segments) {
                    val segFrac = i.toFloat() / (segments - 1)
                    val segRpm = segFrac * maxRpm
                    val barHeightFrac = 0.55f + (segFrac * 0.45f)
                    val segBaseColor = when {
                        segRpm >= redlineRpm -> palette.dangerCrimson
                        segRpm >= shiftLightRpm -> palette.warningAmber
                        else -> palette.accentCyan
                    }
                    val isLit = i < litSegments
                    val isPeak = i == peakSegment && peakRpm > 200
                    val color = when {
                        isPeak -> palette.textPrimary
                        isLit -> segBaseColor
                        else -> palette.border.copy(alpha = 0.4f)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(barHeightFrac)
                            .clip(RoundedCornerShape(3.dp))
                            .background(color),
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val maxK = (maxRpm / 1000).coerceAtLeast(4)
                val stepK = when {
                    maxK >= 14 -> 4
                    maxK >= 10 -> 2
                    else -> 2
                }
                val marks = (0..maxK step stepK).toMutableList()
                if (marks.lastOrNull() != maxK) marks.add(maxK)
                marks.forEach { mark ->
                    Text(
                        text = "${mark}k",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (mark * 1000 >= redlineRpm) palette.dangerCrimson else palette.textSecondary,
                    )
                }
            }
        }
    }
}

/**
 * Giant high-contrast digital speedometer HUD tile.
 */
@Composable
fun DigitalSpeedHeroCard(
    speedDisplay: Int?,
    unitLabel: String,
    peakSpeed: Int = 0,
    updateRateHz: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    CockpitCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("digital_speed_card"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            palette.accentCyan.copy(alpha = if (palette.isDark) 0.08f else 0.06f),
                            Color.Transparent,
                        )
                    )
                )
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "VEHICLE SPEED",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                )
                Text(
                    text = speedDisplay?.toString() ?: "——",
                    style = MaterialTheme.typography.displayLarge,
                    color = if (speedDisplay == null) palette.textSecondary else palette.textPrimary,
                    maxLines = 1,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accentCyan.copy(alpha = 0.16f))
                        .border(1.dp, palette.accentCyan.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = unitLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accentCyan,
                    )
                }
                Text(
                    text = if (peakSpeed > 0) "PEAK $peakSpeed" else "PEAK —",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
                if (updateRateHz > 0.1f) {
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f Hz", updateRateHz),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.okEmerald,
                    )
                }
            }
        }
    }
}

/**
 * Compact digital telemetry metric card with progress bar and optional rolling mini-sparkline.
 */
@Composable
fun DigitalMetricTile(
    label: String,
    valueText: String,
    unit: String,
    progressFraction: Float? = null,
    history: List<Float> = emptyList(),
    peakLabel: String? = null,
    accentColor: Color? = null,
    isWarning: Boolean = false,
    isDanger: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    val resolvedAccent = when {
        isDanger -> palette.dangerCrimson
        isWarning -> palette.warningAmber
        accentColor != null -> accentColor
        else -> palette.accentCyan
    }

    CockpitCard(
        modifier = modifier,
        borderColor = when {
            isDanger -> palette.dangerCrimson.copy(alpha = 0.8f)
            isWarning -> palette.warningAmber.copy(alpha = 0.65f)
            else -> null
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!peakLabel.isNullOrBlank()) {
                    Text(
                        text = peakLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary.copy(alpha = 0.85f),
                        maxLines = 1,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (valueText == "—") palette.textSecondary else palette.textPrimary,
                    maxLines = 1,
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelMedium,
                    color = resolvedAccent,
                    modifier = Modifier.padding(bottom = 3.dp),
                    maxLines = 1,
                )
            }

            if (history.size >= 2) {
                MiniSparkline(
                    data = history,
                    lineColor = resolvedAccent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp),
                )
            } else if (progressFraction != null) {
                val animProgress by animateFloatAsState(
                    targetValue = progressFraction.coerceIn(0f, 1f),
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "tileProgress",
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.border.copy(alpha = 0.45f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animProgress)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(resolvedAccent),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniSparkline(
    data: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (data.size < 2) return@Canvas
        val minVal = data.minOrNull() ?: 0f
        val maxVal = data.maxOrNull() ?: 1f
        val range = (maxVal - minVal).coerceAtLeast(1f)
        val stepX = size.width / (data.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()
        data.forEachIndexed { idx, value ->
            val x = idx * stepX
            val normalizedY = (value - minVal) / range
            val y = size.height - (normalizedY * (size.height - 4f)) - 2f
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(lineColor.copy(alpha = 0.25f), Color.Transparent),
            ),
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 3f, cap = StrokeCap.Round),
        )
        val lastY = size.height - (((data.last() - minVal) / range) * (size.height - 4f)) - 2f
        drawCircle(
            color = lineColor,
            radius = 4f,
            center = Offset(size.width, lastY),
        )
    }
}
