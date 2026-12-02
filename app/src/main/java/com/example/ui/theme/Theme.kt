package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class AppThemeMode {
    DARK_NAVY,
    LIGHT_PAPER,
    SYSTEM
}

private val NavyDarkColorScheme = darkColorScheme(
    primary = TurquoisePrimary,
    onPrimary = NavyDeep,
    primaryContainer = TurquoiseContainer,
    onPrimaryContainer = TurquoiseBright,
    secondary = TurquoiseBright,
    onSecondary = NavyDeep,
    secondaryContainer = NavyElevated,
    onSecondaryContainer = TextWhite,
    tertiary = AmberWarning,
    onTertiary = NavyDeep,
    background = NavyDeep,
    onBackground = TextWhite,
    surface = NavySurface,
    onSurface = TextWhite,
    surfaceVariant = NavyElevated,
    onSurfaceVariant = TextSlate,
    outline = NavyBorder,
    outlineVariant = NavyBorder,
    error = CoralError,
    onError = NavyDeep
)

private val PaperLightColorScheme = lightColorScheme(
    primary = NavyDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E4F5),
    onPrimaryContainer = NavyDeep,
    secondary = TurquoiseDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD0F5EE),
    onSecondaryContainer = Color(0xFF003D35),
    tertiary = AmberWarning,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnNavy,
    surface = LightSurface,
    onSurface = LightOnNavy,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightSlate,
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color.White
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CsPdfScannerTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK_NAVY,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.DARK_NAVY -> true
        AppThemeMode.LIGHT_PAPER -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) NavyDarkColorScheme else PaperLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
