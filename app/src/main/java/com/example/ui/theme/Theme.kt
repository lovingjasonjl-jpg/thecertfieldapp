package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = TacticalCyanDark,
    onPrimary = OnTacticalCyanDark,
    primaryContainer = TacticalCyanContainerDark,
    onPrimaryContainer = OnTacticalCyanContainerDark,
    secondary = ResponderAmberDark,
    onSecondary = OnResponderAmberDark,
    secondaryContainer = ResponderAmberContainerDark,
    onSecondaryContainer = OnResponderAmberContainerDark,
    tertiary = ClearEmeraldDark,
    onTertiary = OnClearEmeraldDark,
    tertiaryContainer = ClearEmeraldContainerDark,
    onTertiaryContainer = OnClearEmeraldContainerDark,
    error = AlertCrimsonDark,
    onError = OnAlertCrimsonDark,
    errorContainer = AlertCrimsonContainerDark,
    onErrorContainer = OnAlertCrimsonContainerDark,
    background = FieldBackgroundDark,
    onBackground = FieldInkPrimaryDark,
    surface = FieldSurfaceDark,
    onSurface = FieldInkPrimaryDark,
    surfaceVariant = FieldSurfaceVariantDark,
    onSurfaceVariant = FieldInkSecondaryDark,
    outline = FieldOutlineDark,
)

private val LightColorScheme = lightColorScheme(
    primary = TacticalCyanLight,
    onPrimary = OnTacticalCyanLight,
    primaryContainer = TacticalCyanContainerLight,
    onPrimaryContainer = OnTacticalCyanContainerLight,
    secondary = ResponderAmberLight,
    onSecondary = OnResponderAmberLight,
    secondaryContainer = ResponderAmberContainerLight,
    onSecondaryContainer = OnResponderAmberContainerLight,
    tertiary = ClearEmeraldLight,
    onTertiary = OnClearEmeraldLight,
    tertiaryContainer = ClearEmeraldContainerLight,
    onTertiaryContainer = OnClearEmeraldContainerLight,
    error = AlertCrimsonLight,
    onError = OnAlertCrimsonLight,
    errorContainer = AlertCrimsonContainerLight,
    onErrorContainer = OnAlertCrimsonContainerLight,
    background = FieldBackgroundLight,
    onBackground = FieldInkPrimaryLight,
    surface = FieldSurfaceLight,
    onSurface = FieldInkPrimaryLight,
    surfaceVariant = FieldSurfaceVariantLight,
    onSurfaceVariant = FieldInkSecondaryLight,
    outline = FieldOutlineLight,
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun CertFieldTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
