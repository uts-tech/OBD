package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalCockpitColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val START_ANGLE = 135f
private const val SWEEP_ANGLE = 270f

/**
 * High-precision motorsport analog tachometer dial with numbered major ticks,
 * amber pre-shift warning band, crimson redline arc, tapered needle with spring physics,
 * and integrated digital center value badge.
 */
@Composable
fun AnalogTachometer(
    rpm: Int?,
    maxRpm: Int = 8000,
    shiftLightRpm: Int = 5800,
    redlineRpm: Int = 6500,
    peakRpm: Int = 0,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    val targetValue = (rpm ?: 0).coerceIn(0, maxRpm).toFloat()
    val animatedRpm by animateFloatAsState(
        targetValue = targetValue,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "tachNeedle",
    )

    val labelPaint = remember(palette.tickMajor) {
        Paint().apply {
            isAntiAlias = true
            color = palette.tickMajor.toArgb()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    val cd = stringResource(R.string.cd_tachometer_gauge)
    val valueText = rpm?.toString() ?: "—"
    val rpmZoneColor = when {
        rpm == null -> palette.textSecondary
        rpm >= redlineRpm -> palette.dangerCrimson
        rpm >= shiftLightRpm -> palette.warningAmber
        else -> palette.accentCyan
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .testTag("analog_tachometer")
            .semantics { contentDescription = "$cd: $valueText RPM" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            val dialRadius = radius * 0.94f
            val arcRadius = dialRadius * 0.87f
            val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
            val arcSize = Size(arcRadius * 2f, arcRadius * 2f)

            drawDialBezelAndFace(center, dialRadius, palette)

            // Base arc track
            drawArc(
                color = palette.border.copy(alpha = 0.55f),
                startAngle = START_ANGLE,
                sweepAngle = SWEEP_ANGLE,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = dialRadius * 0.06f, cap = StrokeCap.Butt),
            )

            // Shift warning zone (amber)
            val shiftFrac = (shiftLightRpm.toFloat() / maxRpm).coerceIn(0f, 1f)
            val redFrac = (redlineRpm.toFloat() / maxRpm).coerceIn(shiftFrac, 1f)
            drawArc(
                color = palette.warningAmber.copy(alpha = 0.85f),
                startAngle = START_ANGLE + SWEEP_ANGLE * shiftFrac,
                sweepAngle = SWEEP_ANGLE * (redFrac - shiftFrac),
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = dialRadius * 0.065f, cap = StrokeCap.Butt),
            )

            // Redline zone (crimson)
            drawArc(
                color = palette.dangerCrimson,
                startAngle = START_ANGLE + SWEEP_ANGLE * redFrac,
                sweepAngle = SWEEP_ANGLE * (1f - redFrac),
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = dialRadius * 0.075f, cap = StrokeCap.Butt),
            )

            // Active glowing sweep arc up to current RPM
            val activeFrac = (animatedRpm / maxRpm).coerceIn(0f, 1f)
            if (activeFrac > 0.005f) {
                val activeColor = when {
                    animatedRpm >= redlineRpm -> palette.dangerCrimson
                    animatedRpm >= shiftLightRpm -> palette.warningAmber
                    else -> palette.accentCyan
                }
                drawArc(
                    color = activeColor.copy(alpha = 0.35f),
                    startAngle = START_ANGLE,
                    sweepAngle = SWEEP_ANGLE * activeFrac,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = dialRadius * 0.11f, cap = StrokeCap.Round),
                )
            }

            // Peak-hold marker tick on outer arc
            if (peakRpm > 0) {
                val peakFrac = (peakRpm.toFloat() / maxRpm).coerceIn(0f, 1f)
                val peakRad = ((START_ANGLE + SWEEP_ANGLE * peakFrac) * PI / 180.0).toFloat()
                val pInner = Offset(
                    center.x + cos(peakRad) * (arcRadius - dialRadius * 0.05f),
                    center.y + sin(peakRad) * (arcRadius - dialRadius * 0.05f),
                )
                val pOuter = Offset(
                    center.x + cos(peakRad) * (arcRadius + dialRadius * 0.05f),
                    center.y + sin(peakRad) * (arcRadius + dialRadius * 0.05f),
                )
                drawLine(palette.warningAmber, pInner, pOuter, strokeWidth = dialRadius * 0.024f, cap = StrokeCap.Round)
            }

            // Major & minor ticks + numerals (auto-spaced for car 8k vs motorcycle 10k-16k scales)
            val steps = (maxRpm / 1000).coerceAtLeast(4)
            val labelEvery = if (steps > 10) 2 else 1
            val minorPerMajor = if (steps > 10) 2 else 4
            val totalMinor = steps * minorPerMajor
            labelPaint.textSize = if (steps > 10) dialRadius * 0.135f else dialRadius * 0.155f
            for (i in 0..totalMinor) {
                val frac = i.toFloat() / totalMinor
                val angleDeg = START_ANGLE + SWEEP_ANGLE * frac
                val rad = (angleDeg * PI / 180.0).toFloat()
                val isMajor = i % minorPerMajor == 0
                val majorIndex = i / minorPerMajor
                val rpmMark = frac * maxRpm
                val color = when {
                    rpmMark >= redlineRpm -> palette.dangerCrimson
                    isMajor -> palette.tickMajor
                    else -> palette.tickMinor
                }
                val outerR = arcRadius - dialRadius * 0.055f
                val innerR = if (isMajor) outerR - dialRadius * 0.11f else outerR - dialRadius * 0.055f
                drawLine(
                    color = color,
                    start = Offset(center.x + cos(rad) * innerR, center.y + sin(rad) * innerR),
                    end = Offset(center.x + cos(rad) * outerR, center.y + sin(rad) * outerR),
                    strokeWidth = if (isMajor) dialRadius * 0.022f else dialRadius * 0.01f,
                    cap = StrokeCap.Round,
                )
                if (isMajor && majorIndex % labelEvery == 0) {
                    val labelR = innerR - dialRadius * 0.12f
                    val num = majorIndex.toString()
                    labelPaint.color = if (rpmMark >= redlineRpm) palette.dangerCrimson.toArgb() else palette.tickMajor.toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        num,
                        center.x + cos(rad) * labelR,
                        center.y + sin(rad) * labelR + (labelPaint.textSize * 0.35f),
                        labelPaint,
                    )
                }
            }

            // Tapered needle
            val needleAngle = START_ANGLE + SWEEP_ANGLE * activeFrac
            val needleAccent = when {
                animatedRpm >= redlineRpm -> palette.dangerCrimson
                animatedRpm >= shiftLightRpm -> palette.warningAmber
                else -> palette.accentCyan
            }
            drawMotorsportNeedle(center, dialRadius * 0.78f, needleAngle, palette.needleColor, needleAccent, palette.bezelSurface)
        }

        // Bottom-center digital summary inside the dial cavity
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold,
                ),
                color = rpmZoneColor,
            )
            Text(
                text = "RPM ×1000",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
            )
        }
    }
}

/**
 * High-precision motorsport analog speedometer dial supporting KM/H or MPH scales.
 */
@Composable
fun AnalogSpeedometer(
    speedDisplay: Int?,
    unitLabel: String,
    maxSpeed: Int,
    peakSpeed: Int = 0,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    val targetValue = (speedDisplay ?: 0).coerceIn(0, maxSpeed).toFloat()
    val animatedSpeed by animateFloatAsState(
        targetValue = targetValue,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "speedNeedle",
    )

    val labelPaint = remember(palette.tickMajor) {
        Paint().apply {
            isAntiAlias = true
            color = palette.tickMajor.toArgb()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    val cd = stringResource(R.string.cd_speedometer_gauge)
    val valueText = speedDisplay?.toString() ?: "—"

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .testTag("analog_speedometer")
            .semantics { contentDescription = "$cd: $valueText $unitLabel" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            val dialRadius = radius * 0.94f
            val arcRadius = dialRadius * 0.87f
            val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
            val arcSize = Size(arcRadius * 2f, arcRadius * 2f)

            drawDialBezelAndFace(center, dialRadius, palette)

            drawArc(
                color = palette.border.copy(alpha = 0.55f),
                startAngle = START_ANGLE,
                sweepAngle = SWEEP_ANGLE,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = dialRadius * 0.055f, cap = StrokeCap.Butt),
            )

            val activeFrac = (animatedSpeed / maxSpeed).coerceIn(0f, 1f)
            if (activeFrac > 0.005f) {
                drawArc(
                    color = palette.accentCyan,
                    startAngle = START_ANGLE,
                    sweepAngle = SWEEP_ANGLE * activeFrac,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = dialRadius * 0.055f, cap = StrokeCap.Round),
                )
            }

            if (peakSpeed > 0) {
                val peakFrac = (peakSpeed.toFloat() / maxSpeed).coerceIn(0f, 1f)
                val peakRad = ((START_ANGLE + SWEEP_ANGLE * peakFrac) * PI / 180.0).toFloat()
                drawLine(
                    color = palette.warningAmber,
                    start = Offset(
                        center.x + cos(peakRad) * (arcRadius - dialRadius * 0.05f),
                        center.y + sin(peakRad) * (arcRadius - dialRadius * 0.05f),
                    ),
                    end = Offset(
                        center.x + cos(peakRad) * (arcRadius + dialRadius * 0.05f),
                        center.y + sin(peakRad) * (arcRadius + dialRadius * 0.05f),
                    ),
                    strokeWidth = dialRadius * 0.024f,
                    cap = StrokeCap.Round,
                )
            }

            val majorCount = 8
            val minorPerMajor = 2
            val totalMinor = majorCount * minorPerMajor
            labelPaint.textSize = dialRadius * 0.135f
            for (i in 0..totalMinor) {
                val frac = i.toFloat() / totalMinor
                val rad = ((START_ANGLE + SWEEP_ANGLE * frac) * PI / 180.0).toFloat()
                val isMajor = i % minorPerMajor == 0
                val outerR = arcRadius - dialRadius * 0.055f
                val innerR = if (isMajor) outerR - dialRadius * 0.105f else outerR - dialRadius * 0.05f
                drawLine(
                    color = if (isMajor) palette.tickMajor else palette.tickMinor,
                    start = Offset(center.x + cos(rad) * innerR, center.y + sin(rad) * innerR),
                    end = Offset(center.x + cos(rad) * outerR, center.y + sin(rad) * outerR),
                    strokeWidth = if (isMajor) dialRadius * 0.02f else dialRadius * 0.01f,
                    cap = StrokeCap.Round,
                )
                if (isMajor) {
                    val labelR = innerR - dialRadius * 0.13f
                    val speedMark = ((maxSpeed * i) / totalMinor).toString()
                    labelPaint.color = palette.tickMajor.toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        speedMark,
                        center.x + cos(rad) * labelR,
                        center.y + sin(rad) * labelR + (labelPaint.textSize * 0.35f),
                        labelPaint,
                    )
                }
            }

            val needleAngle = START_ANGLE + SWEEP_ANGLE * activeFrac
            drawMotorsportNeedle(center, dialRadius * 0.76f, needleAngle, palette.needleColor, palette.accentCyan, palette.bezelSurface)
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold,
                ),
                color = if (speedDisplay == null) palette.textSecondary else palette.textPrimary,
            )
            Text(
                text = unitLabel,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
            )
        }
    }
}

/**
 * Compact circular analog sub-dial for Coolant, Engine Load, Throttle, Battery Voltage, etc.
 */
@Composable
fun AnalogMiniGauge(
    label: String,
    value: Float?,
    displayText: String,
    unit: String,
    minValue: Float,
    maxValue: Float,
    warningThreshold: Float? = null,
    dangerThreshold: Float? = null,
    accentColor: Color? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    val effectiveAccent = accentColor ?: palette.accentCyan
    val frac = if (value == null) 0f else ((value - minValue) / (maxValue - minValue).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
    val animatedFrac by animateFloatAsState(
        targetValue = frac,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "miniDialFrac",
    )

    val valueColor = when {
        value == null -> palette.textSecondary
        dangerThreshold != null && value >= dangerThreshold -> palette.dangerCrimson
        warningThreshold != null && value >= warningThreshold -> palette.warningAmber
        else -> effectiveAccent
    }

    CockpitCard(
        modifier = modifier.aspectRatio(1f),
        borderColor = if (dangerThreshold != null && (value ?: 0f) >= dangerThreshold) palette.dangerCrimson.copy(alpha = 0.7f) else null,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f * 0.9f
                val center = Offset(size.width / 2f, size.height / 2f)
                val topLeft = Offset(center.x - r, center.y - r)
                val arcSize = Size(r * 2f, r * 2f)

                // Track
                drawArc(
                    color = palette.border.copy(alpha = 0.6f),
                    startAngle = START_ANGLE,
                    sweepAngle = SWEEP_ANGLE,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = r * 0.14f, cap = StrokeCap.Round),
                )

                // Active sweep
                if (value != null && animatedFrac > 0.01f) {
                    drawArc(
                        color = valueColor,
                        startAngle = START_ANGLE,
                        sweepAngle = SWEEP_ANGLE * animatedFrac,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = r * 0.14f, cap = StrokeCap.Round),
                    )
                }

                // Ticks
                for (i in 0..8) {
                    val f = i / 8f
                    val rad = ((START_ANGLE + SWEEP_ANGLE * f) * PI / 180.0).toFloat()
                    val outer = r * 0.8f
                    val inner = if (i % 2 == 0) r * 0.66f else r * 0.72f
                    drawLine(
                        color = if (i % 2 == 0) palette.tickMajor.copy(alpha = 0.6f) else palette.tickMinor.copy(alpha = 0.4f),
                        start = Offset(center.x + cos(rad) * inner, center.y + sin(rad) * inner),
                        end = Offset(center.x + cos(rad) * outer, center.y + sin(rad) * outer),
                        strokeWidth = if (i % 2 == 0) 2.2f else 1.2f,
                        cap = StrokeCap.Round,
                    )
                }

                // Short crisp needle indicator
                val needleAngle = START_ANGLE + SWEEP_ANGLE * animatedFrac
                rotate(degrees = needleAngle, pivot = center) {
                    drawLine(
                        color = valueColor,
                        start = Offset(center.x + r * 0.42f, center.y),
                        end = Offset(center.x + r * 0.88f, center.y),
                        strokeWidth = r * 0.07f,
                        cap = StrokeCap.Round,
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = displayText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (value == null) palette.textSecondary else palette.textPrimary,
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = valueColor,
                )
            }

            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp),
            )
        }
    }
}

private fun DrawScope.drawDialBezelAndFace(
    center: Offset,
    dialRadius: Float,
    palette: com.example.ui.theme.CockpitPalette,
) {
    // Outer machined bezel ring
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(palette.border.copy(alpha = 0.95f), palette.bezelSurface, palette.border.copy(alpha = 0.65f)),
            start = Offset(center.x - dialRadius, center.y - dialRadius),
            end = Offset(center.x + dialRadius, center.y + dialRadius),
        ),
        radius = dialRadius,
        center = center,
    )
    // Inner recessed dial cavity
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.bezelSurface.copy(alpha = if (palette.isDark) 0.5f else 0.25f),
                palette.dialFace,
            ),
            center = center,
            radius = dialRadius * 0.93f,
        ),
        radius = dialRadius * 0.94f,
        center = center,
    )
}

private fun DrawScope.drawMotorsportNeedle(
    center: Offset,
    length: Float,
    angleDeg: Float,
    needleColor: Color,
    accentColor: Color,
    capColor: Color,
) {
    rotate(degrees = angleDeg, pivot = center) {
        val tailLen = length * 0.22f
        val halfBase = length * 0.042f

        val path = Path().apply {
            moveTo(center.x - tailLen, center.y - halfBase * 0.7f)
            lineTo(center.x + length, center.y)
            lineTo(center.x - tailLen, center.y + halfBase * 0.7f)
            close()
        }
        drawPath(path = path, color = needleColor)
        drawLine(
            color = accentColor,
            start = Offset(center.x + length * 0.35f, center.y),
            end = Offset(center.x + length * 0.98f, center.y),
            strokeWidth = halfBase * 0.55f,
            cap = StrokeCap.Round,
        )
    }
    // Center pivot cap
    drawCircle(color = accentColor.copy(alpha = 0.85f), radius = length * 0.115f, center = center)
    drawCircle(color = capColor, radius = length * 0.082f, center = center)
}
