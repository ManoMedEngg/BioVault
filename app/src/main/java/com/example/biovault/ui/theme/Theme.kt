package com.example.biovault.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val displayName: String) {
    NIGHT_DUTY_DARK("Night Duty Dark (Default)"),
    MIDNIGHT_EMERALD_DARK("Midnight Emerald Dark"),
    ROYAL_SLATE_DARK("Royal Slate Dark"),
    CLINICAL_DAYLIGHT("Clinical Daylight")
}

private val NightDutyDarkColors = darkColorScheme(
    primary = Color(0xFF22D3EE),
    onPrimary = Color(0xFF042F2C),
    primaryContainer = Color(0xFF0E7490),
    onPrimaryContainer = Color(0xFFCFFAFE),
    secondary = Color(0xFF14B8A6),
    onSecondary = Color(0xFF090D16),
    background = Color(0xFF090D16),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8)
)

private val MidnightEmeraldDarkColors = darkColorScheme(
    primary = Color(0xFF10B981),
    onPrimary = Color(0xFF071310),
    primaryContainer = Color(0xFF065F46),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF071310),
    background = Color(0xFF071310),
    onBackground = Color(0xFFECFDF5),
    surface = Color(0xFF0F221E),
    onSurface = Color(0xFFECFDF5),
    surfaceVariant = Color(0xFF173630),
    onSurfaceVariant = Color(0xFF6EE7B7)
)

private val RoyalSlateDarkColors = darkColorScheme(
    primary = Color(0xFF3B82F6),
    onPrimary = Color(0xFF0B1120),
    primaryContainer = Color(0xFF1D4ED8),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF60A5FA),
    onSecondary = Color(0xFF0B1120),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFF0F6FF),
    surface = Color(0xFF1E293B),
    onSurface = Color(0xFFF0F6FF),
    surfaceVariant = Color(0xFF334155),
    onSurfaceVariant = Color(0xFF93C5FD)
)

private val ClinicalDaylightLight = lightColorScheme(
    primary = Color(0xFF0D9488),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF99F6E4),
    onPrimaryContainer = Color(0xFF042F2C),
    secondary = Color(0xFF0EA5E9),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569)
)

@Composable
fun BioVaultTheme(
    themeMode: AppThemeMode = AppThemeMode.NIGHT_DUTY_DARK,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        AppThemeMode.NIGHT_DUTY_DARK -> NightDutyDarkColors
        AppThemeMode.MIDNIGHT_EMERALD_DARK -> MidnightEmeraldDarkColors
        AppThemeMode.ROYAL_SLATE_DARK -> RoyalSlateDarkColors
        AppThemeMode.CLINICAL_DAYLIGHT -> ClinicalDaylightLight
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content
    )
}
