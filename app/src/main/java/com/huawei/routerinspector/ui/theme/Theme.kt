package com.huawei.routerinspector.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.models.ThemeStyleOption

@Immutable
data class InspectorPalette(
    val background: Color,
    val navSurface: Color,
    val cardSurface: Color,
    val secondarySurface: Color,
    val elevatedSurface: Color,
    val borderSubtle: Color,
    val backdropTop: Color,
    val backdropBottom: Color,
    val glassTop: Color,
    val glassBottom: Color,
    val glassBorderStart: Color,
    val glassBorderEnd: Color,
    val ambientGlow: Color
)

val DeepTechNavyPalette = InspectorPalette(
    background = PrimaryBackground,
    navSurface = NavSurface,
    cardSurface = CardSurface,
    secondarySurface = SecondarySurface,
    elevatedSurface = ElevatedSurface,
    borderSubtle = BorderSubtle,
    backdropTop = BackdropTop,
    backdropBottom = BackdropBottom,
    glassTop = GlassCardTop,
    glassBottom = GlassCardBottom,
    glassBorderStart = GlassBorderStart,
    glassBorderEnd = GlassBorderEnd,
    ambientGlow = AmbientGlowBlue
)

val AmoledDarkPalette = InspectorPalette(
    background = AmoledBackground,
    navSurface = AmoledNavSurface,
    cardSurface = AmoledCardSurface,
    secondarySurface = AmoledSecondarySurface,
    elevatedSurface = AmoledElevatedSurface,
    borderSubtle = AmoledBorderSubtle,
    backdropTop = AmoledBackdropTop,
    backdropBottom = AmoledBackground,
    glassTop = AmoledGlassTop,
    glassBottom = AmoledGlassBottom,
    glassBorderStart = AmoledGlowBorderStart,
    glassBorderEnd = AmoledGlowBorderEnd,
    ambientGlow = BlueMuted.copy(alpha = 0.25f)
)

val LocalInspectorPalette = staticCompositionLocalOf { DeepTechNavyPalette }

private fun buildColorScheme(palette: InspectorPalette) = darkColorScheme(
    primary = BlueAccent,
    onPrimary = TextPrimary,
    primaryContainer = BlueMuted,
    onPrimaryContainer = TextPrimary,
    secondary = CyanAccent,
    onSecondary = palette.background,
    secondaryContainer = CyanMuted,
    onSecondaryContainer = TextPrimary,
    tertiary = StatusSuccess,
    onTertiary = palette.background,
    tertiaryContainer = StatusSuccessContainer,
    onTertiaryContainer = StatusSuccess,
    background = palette.background,
    onBackground = TextPrimary,
    surface = palette.cardSurface,
    onSurface = TextPrimary,
    surfaceVariant = palette.secondarySurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = palette.background,
    surfaceContainerLow = palette.navSurface,
    surfaceContainer = palette.cardSurface,
    surfaceContainerHigh = palette.secondarySurface,
    surfaceContainerHighest = palette.elevatedSurface,
    outline = palette.borderSubtle,
    outlineVariant = palette.secondarySurface,
    error = StatusError,
    onError = palette.background,
    errorContainer = StatusErrorContainer,
    onErrorContainer = StatusError
)

private val InspectorShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun HuaweiRouterInspectorTheme(
    themeStyle: ThemeStyleOption = ThemeStyleOption.DEEP_TECH_NAVY,
    content: @Composable () -> Unit
) {
    val palette = when (themeStyle) {
        ThemeStyleOption.DEEP_TECH_NAVY -> DeepTechNavyPalette
        ThemeStyleOption.AMOLED_DARK -> AmoledDarkPalette
    }
    CompositionLocalProvider(LocalInspectorPalette provides palette) {
        MaterialTheme(
            colorScheme = buildColorScheme(palette),
            typography = AppTypography,
            shapes = InspectorShapes,
            content = content
        )
    }
}
