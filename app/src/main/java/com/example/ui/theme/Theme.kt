package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val PtLightColorScheme = lightColorScheme(
    primary = PtPrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = PtPrimaryBlueSoft,
    onPrimaryContainer = PtPrimaryBlue,
    secondary = PtOnlineGreen,
    onSecondary = Color.White,
    secondaryContainer = PtOnlineGreenSoft,
    onSecondaryContainer = PtOnlineGreen,
    tertiary = PtWarningAmber,
    onTertiary = Color.White,
    background = PtBackground,
    onBackground = PtTextPrimary,
    surface = PtSurface,
    onSurface = PtTextPrimary,
    surfaceVariant = PtSurfaceSubtle,
    onSurfaceVariant = PtTextMuted,
    outline = PtBorder,
    error = PtErrorRed,
    onError = Color.White
)

private val PtShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp)
)

@Composable
fun PtShipTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PtLightColorScheme,
        typography = PtTypography,
        shapes = PtShapes,
        content = content
    )
}
