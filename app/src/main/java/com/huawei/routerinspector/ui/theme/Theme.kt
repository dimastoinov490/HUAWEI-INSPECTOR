package com.huawei.routerinspector.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val InspectorDarkColorScheme = darkColorScheme(
    primary = CyanAccent,
    onPrimary = PrimaryBackground,
    primaryContainer = CyanMuted,
    onPrimaryContainer = TextPrimary,
    secondary = BlueAccent,
    onSecondary = TextPrimary,
    secondaryContainer = BlueMuted,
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
    surfaceContainerLow = CardSurface,
    surfaceContainer = SecondarySurface,
    surfaceContainerHigh = ElevatedSurface,
    outline = BorderSubtle,
    outlineVariant = SecondarySurface,
    error = StatusError,
    onError = PrimaryBackground,
    errorContainer = StatusErrorContainer,
    onErrorContainer = StatusError
)

private val InspectorShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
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
