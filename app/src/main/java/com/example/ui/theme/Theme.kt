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

enum class AccentPreset(val label: String, val primary: Color, val secondary: Color) {
    VIOLET_SAPPHIRE("Violeta & Zafiro", ElectricViolet, SapphireBlue),
    SAPPHIRE_CYAN("Zafiro Pro", SapphireBlue, ElectricViolet),
    AMBER_LEICA("Ámbar Óptico", AmberPro, SapphireBlue),
    SILVER_MONO("Plata Neutro", Color(0xFFE2E8F0), SapphireBlue)
}

enum class AppThemeMode(val label: String) {
    DARK("Oscuro"),
    LIGHT("Claro"),
    AUTO("Automático")
}

private val LuminaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun LuminaCameraTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    accentPreset: AccentPreset = AccentPreset.VIOLET_SAPPHIRE,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.AUTO -> isSystemInDarkTheme()
    }

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = accentPreset.primary,
            onPrimary = CrispWhite,
            primaryContainer = accentPreset.primary.copy(alpha = 0.22f),
            onPrimaryContainer = CrispWhite,
            secondary = accentPreset.secondary,
            onSecondary = ObsidianBlack,
            secondaryContainer = accentPreset.secondary.copy(alpha = 0.18f),
            onSecondaryContainer = CrispWhite,
            tertiary = AmberPro,
            background = ObsidianBlack,
            onBackground = CrispWhite,
            surface = GraphiteSurface,
            onSurface = CrispWhite,
            surfaceVariant = ElevatedCharcoal,
            onSurfaceVariant = SilverMist,
            outline = SilverBorder,
            error = CrimsonAlert,
            onError = CrispWhite
        )
    } else {
        lightColorScheme(
            primary = accentPreset.primary,
            onPrimary = Color.White,
            primaryContainer = accentPreset.primary.copy(alpha = 0.14f),
            onPrimaryContainer = SoftInk,
            secondary = DeepSapphire,
            onSecondary = Color.White,
            tertiary = AmberPro,
            background = AlabasterBg,
            onBackground = SoftInk,
            surface = CloudSurface,
            onSurface = SoftInk,
            surfaceVariant = Color(0xFFE5E7EB),
            onSurfaceVariant = CoolSlate,
            outline = Color(0xFFD1D5DB),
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
