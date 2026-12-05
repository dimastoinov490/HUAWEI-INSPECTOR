package com.huawei.routerinspector.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val InspectorDarkColorScheme = darkColorScheme(
    primary = BlueAccent,
    onPrimary = TextPrimary,
    primaryContainer = BlueMuted,
    onPrimaryContainer = TextPrimary,
    secondary = CyanAccent,
    onSecondary = PrimaryBackground,
    secondaryContainer = CyanMuted,
    onSecondaryContainer = TextPrimary,
    tertiary = StatusSuccess,
    onTertiary = PrimaryBackground,
    tertiaryContainer = StatusSuccessContainer,
    onTertiaryContainer = StatusSuccess,
    background = PrimaryBackground,
    onBackground = TextPrimary,
    surface = CardSurface,
    onSurface = TextPrimary,
    surfaceVariant = SecondarySurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = PrimaryBackground,
    surfaceContainerLow = NavSurface,
    surfaceContainer = CardSurface,
    surfaceContainerHigh = SecondarySurface,
    outline = BorderSubtle,
    outlineVariant = SecondarySurface,
    error = StatusError,
    onError = PrimaryBackground,
    errorContainer = StatusErrorContainer,
    onErrorContainer = StatusError
)

private val InspectorShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun HuaweiRouterInspectorTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = InspectorDarkColorScheme,
        typography = AppTypography,
        shapes = InspectorShapes,
        content = content
    )
}
