package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

enum class AccentPreset(val label: String, val primary: Color, val secondary: Color) {
    TITANIUM_GOLD("Oro Titanio", IosYellow, IosBlue),
    IOS_BLUE("Zafiro iOS", IosBlue, IosGreen),
    ALPINE_TEAL("Titanio Alpino", IosTeal, IosMint),
    CUPERTINO_CORAL("Coral Estudio", IosCoral, IosYellow),
    LEICA_CRIMSON("Rojo Leica", IosRed, IosYellow),
    SILVER_MONO("Grafito Puro", Color(0xFFE5E5EA), Color(0xFF8E8E93))
}

enum class AppThemeMode(val label: String) {
    DARK("Oscuro"),
    LIGHT("Claro"),
    AUTO("Automático")
}

private val LuminaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

fun contrastTextOn(background: Color): Color =
    if (background.luminance() > 0.45f) Color(0xFF111113) else Color.White

private fun ensureLightSurfaceContrast(color: Color): Color {
    return when {
        color == IosYellow -> Color(0xFFB37400)
        color == IosTeal -> Color(0xFF0077B6)
        color == IosMint -> Color(0xFF00897B)
        color.luminance() > 0.62f -> Color(0xFF1C1C1E)
        else -> color
    }
}

@Composable
fun LuminaCameraTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    accentPreset: AccentPreset = AccentPreset.TITANIUM_GOLD,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.AUTO -> isSystemInDarkTheme()
    }

    val lightPrimary = ensureLightSurfaceContrast(accentPreset.primary)
    val lightSecondary = ensureLightSurfaceContrast(accentPreset.secondary)

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = accentPreset.primary,
            onPrimary = contrastTextOn(accentPreset.primary),
            primaryContainer = accentPreset.primary.copy(alpha = 0.2f),
            onPrimaryContainer = CrispWhite,
            secondary = accentPreset.secondary,
            onSecondary = contrastTextOn(accentPreset.secondary),
            secondaryContainer = accentPreset.secondary.copy(alpha = 0.18f),
            onSecondaryContainer = CrispWhite,
            tertiary = IosOrange,
            background = ObsidianBlack,
            onBackground = CrispWhite,
            surface = GraphiteSurface,
            onSurface = CrispWhite,
            surfaceVariant = ElevatedCharcoal,
            onSurfaceVariant = SilverMist,
            outline = SilverBorder,
            error = CrimsonAlert,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = lightPrimary,
            onPrimary = Color.White,
            primaryContainer = lightPrimary.copy(alpha = 0.12f),
            onPrimaryContainer = SoftInk,
            secondary = lightSecondary,
            onSecondary = Color.White,
            secondaryContainer = lightSecondary.copy(alpha = 0.12f),
            onSecondaryContainer = SoftInk,
            tertiary = IosOrange,
            background = AlabasterBg,
            onBackground = SoftInk,
            surface = CloudSurface,
            onSurface = SoftInk,
            surfaceVariant = Color(0xFFE5E5EA),
            onSurfaceVariant = CoolSlate,
            outline = Color(0xFFD1D1D6),
            error = CrimsonAlert,
            onError = Color.White
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LuminaTypography,
        shapes = LuminaShapes,
        content = content
    )
}
