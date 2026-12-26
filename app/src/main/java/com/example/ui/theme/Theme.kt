package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeMode

@Immutable
data class CockpitPalette(
    val isDark: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
    val panelSurface: Color,
    val bezelSurface: Color,
    val border: Color,
    val dialFace: Color,
    val accentCyan: Color,
    val warningAmber: Color,
    val dangerCrimson: Color,
    val okEmerald: Color,
    val tickMajor: Color,
    val tickMinor: Color,
    val needleColor: Color,
    val textPrimary: Color,
    val textSecondary: Color,
)

private val DarkCockpitPalette = CockpitPalette(
    isDark = true,
    bgTop = Color(0xFF0E1318),
    bgBottom = ObsidianBg,
    panelSurface = CockpitSlate,
    bezelSurface = GaugeBezel,
    border = HairlineBorder,
    dialFace = Color(0xFF0C1016),
    accentCyan = ElectricCyan,
    warningAmber = TachAmber,
    dangerCrimson = RedlineCrimson,
    okEmerald = SignalEmerald,
    tickMajor = CrispWhite,
    tickMinor = Color(0xFF4C596A),
    needleColor = CrispWhite,
    textPrimary = CrispWhite,
    textSecondary = TelemetrySilver,
)

private val LightCockpitPalette = CockpitPalette(
    isDark = false,
    bgTop = Color(0xFFF7F9FC),
    bgBottom = DaylightBg,
    panelSurface = DaylightSurface,
    bezelSurface = DaylightBezel,
    border = DaylightBorder,
    dialFace = Color(0xFFFAFCFF),
    accentCyan = DaylightCyan,
    warningAmber = DaylightAmber,
    dangerCrimson = DaylightCrimson,
    okEmerald = DaylightEmerald,
    tickMajor = DaylightInk,
    tickMinor = Color(0xFF9AA8B8),
    needleColor = DaylightCrimson,
    textPrimary = DaylightInk,
    textSecondary = DaylightMuted,
)

val LocalCockpitColors = staticCompositionLocalOf { DarkCockpitPalette }

private val DarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF002026),
    primaryContainer = CyanDim,
    onPrimaryContainer = CrispWhite,
    secondary = TachAmber,
    onSecondary = Color(0xFF2B1B00),
    tertiary = SignalEmerald,
    onTertiary = Color(0xFF002411),
    error = RedlineCrimson,
    onError = Color.White,
    background = ObsidianBg,
    onBackground = CrispWhite,
    surface = CockpitSlate,
    onSurface = CrispWhite,
    surfaceVariant = GaugeBezel,
    onSurfaceVariant = TelemetrySilver,
    outline = HairlineBorder,
)

private val LightColorScheme = lightColorScheme(
    primary = DaylightCyan,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBDF2FA),
    onPrimaryContainer = Color(0xFF002026),
    secondary = DaylightAmber,
    onSecondary = Color.White,
    tertiary = DaylightEmerald,
    onTertiary = Color.White,
    error = DaylightCrimson,
    onError = Color.White,
    background = DaylightBg,
    onBackground = DaylightInk,
    surface = DaylightSurface,
    onSurface = DaylightInk,
    surfaceVariant = DaylightBezel,
    onSurfaceVariant = DaylightMuted,
    outline = DaylightBorder,
)

private val ApexShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun ApexObdTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val cockpitPalette = if (useDark) DarkCockpitPalette else LightCockpitPalette

    CompositionLocalProvider(LocalCockpitColors provides cockpitPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ApexTypography,
            shapes = ApexShapes,
            content = content,
        )
    }
}
