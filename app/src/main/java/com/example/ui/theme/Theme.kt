package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.model.PerformanceProfile

enum class AccentPreset(val label: String, val primary: Color, val secondary: Color) {
    TITANIUM_GOLD("Oro Titanio", IosYellow, IosBlue),
    IOS_BLUE("Azul Eléctrico", IosBlue, LuminousCyan),
    LIQUID_GLASS("Liquid Glass", IosBlue, TechViolet),
    NEBULA_VIOLET("Violeta Tech", TechViolet, LuminousCyan),
    ALPINE_TEAL("Cian Luminoso", IosTeal, IosMint),
    CUPERTINO_CORAL("Coral Estudio", IosCoral, IosYellow),
    LEICA_CRIMSON("Rojo Óptico", IosRed, IosYellow),
    SILVER_MONO("Grafito Puro", Color(0xFFE5E5EA), Color(0xFF8E8E93))
}

enum class AppThemeMode(val label: String) {
    DARK("Oscuro"),
    LIGHT("Claro"),
    AUTO("Automático")
}

@Immutable
data class LuminaGlassTokens(
    val isDark: Boolean = true,
    val enabled: Boolean = true,
    val performanceProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    val useGpuBlur: Boolean = false,
    val surfaceTop: Color = LiquidGlassDarkTop,
    val surfaceBottom: Color = LiquidGlassDarkBottom,
    val surfaceSolid: Color = GraphiteSurface,
    val hairlineBorder: Color = LiquidGlassDarkBorder,
    val accentGlow: Color = IosBlue.copy(alpha = 0.22f),
    val motionScale: Float = 1f,
    val cardRadius: Dp = 18.dp,
    val barRadius: Dp = 24.dp
) {
    fun animDurationMs(baseMs: Int): Int =
        if (motionScale <= 0.05f) 0 else (baseMs * motionScale).toInt().coerceAtLeast(16)
}

val LocalLuminaGlass = staticCompositionLocalOf { LuminaGlassTokens() }

private val LuminaShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

fun contrastTextOn(background: Color): Color =
    if (background.luminance() > 0.45f) Color(0xFF10131C) else Color.White

private fun ensureLightSurfaceContrast(color: Color): Color {
    return when {
        color == IosYellow -> Color(0xFFB37400)
        color == IosTeal -> Color(0xFF0077B6)
        color == IosMint -> Color(0xFF00897B)
        color.luminance() > 0.62f -> Color(0xFF1C202B)
        else -> color
    }
}

/**
 * Applies a restrained iOS 26 Liquid Glass container style (translucent vertical gradient +
 * specular hairline border) while automatically degrading cleanly on LOW performance profiles
 * or when Liquid Glass is disabled. Never blurs child foreground content.
 */
fun Modifier.luminaGlassSurface(
    shape: Shape = RoundedCornerShape(18.dp),
    strong: Boolean = false
): Modifier = composed {
    val glass = LocalLuminaGlass.current
    val useTranslucency = glass.enabled && glass.performanceProfile != PerformanceProfile.LOW
    val baseModifier = this.clip(shape)
    if (useTranslucency) {
        val topAlpha = if (strong) 0.90f else if (glass.isDark) 0.74f else 0.92f
        val bottomAlpha = if (strong) 0.84f else if (glass.isDark) 0.64f else 0.84f
        baseModifier
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        glass.surfaceTop.copy(alpha = topAlpha),
                        glass.surfaceBottom.copy(alpha = bottomAlpha)
                    )
                ),
                shape = shape
            )
            .border(0.55.dp, glass.hairlineBorder.copy(alpha = 0.72f), shape)
    } else {
        baseModifier
            .background(glass.surfaceSolid, shape)
            .border(0.55.dp, glass.hairlineBorder.copy(alpha = 0.55f), shape)
    }
}

/**
 * Optional GPU backdrop blur restricted to pure background layers (never around crisp text).
 */
fun Modifier.luminaBackdropBlur(radius: Dp = 14.dp): Modifier = composed {
    val glass = LocalLuminaGlass.current
    if (glass.useGpuBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.blur(radius)
    } else {
        this
    }
}

@Composable
fun LuminaCameraTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    accentPreset: AccentPreset = AccentPreset.TITANIUM_GOLD,
    performanceProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    liquidGlassEnabled: Boolean = true,
    reduceMotion: Boolean = false,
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
            primaryContainer = accentPreset.primary.copy(alpha = 0.22f),
            onPrimaryContainer = CrispWhite,
            secondary = accentPreset.secondary,
            onSecondary = contrastTextOn(accentPreset.secondary),
            secondaryContainer = accentPreset.secondary.copy(alpha = 0.20f),
            onSecondaryContainer = CrispWhite,
            tertiary = LuminousCyan,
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
            primaryContainer = lightPrimary.copy(alpha = 0.14f),
            onPrimaryContainer = SoftInk,
            secondary = lightSecondary,
            onSecondary = Color.White,
            secondaryContainer = lightSecondary.copy(alpha = 0.14f),
            onSecondaryContainer = SoftInk,
            tertiary = DeepSapphire,
            background = AlabasterBg,
            onBackground = SoftInk,
            surface = CloudSurface,
            onSurface = SoftInk,
            surfaceVariant = Color(0xFFE7ECF5),
            onSurfaceVariant = CoolSlate,
            outline = Color(0xFFC9D1E0),
            error = CrimsonAlert,
            onError = Color.White
        )
    }

    val motionScale = when {
        reduceMotion -> 0f
        performanceProfile == PerformanceProfile.LOW -> 0.55f
        else -> 1f
    }

    val glassTokens = LuminaGlassTokens(
        isDark = useDark,
        enabled = liquidGlassEnabled,
        performanceProfile = performanceProfile,
        useGpuBlur = liquidGlassEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && performanceProfile != PerformanceProfile.LOW,
        surfaceTop = if (useDark) LiquidGlassDarkTop else LiquidGlassLightTop,
        surfaceBottom = if (useDark) LiquidGlassDarkBottom else LiquidGlassLightBottom,
        surfaceSolid = if (useDark) GraphiteSurface else CloudSurface,
        hairlineBorder = if (useDark) LiquidGlassDarkBorder else LiquidGlassLightBorder,
        accentGlow = accentPreset.primary.copy(alpha = if (useDark) 0.22f else 0.14f),
        motionScale = motionScale
    )

    CompositionLocalProvider(LocalLuminaGlass provides glassTokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LuminaTypography,
            shapes = LuminaShapes,
            content = content
        )
    }
}
