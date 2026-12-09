package com.framed.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColors = darkColorScheme(
    primary = FramedAmber,
    onPrimary = FramedOnAmber,
    background = FramedBlack,
    onBackground = FramedWhite,
    surface = FramedCharcoal,
    onSurface = FramedWhite,
    surfaceVariant = FramedSurface,
    onSurfaceVariant = FramedGrey,
    surfaceContainer = FramedSurface,
    surfaceContainerHigh = FramedSurfaceHigh,
    outline = FramedOutline,
    outlineVariant = FramedOutline,
    error = FramedError,
)

private val LightColors = lightColorScheme(
    primary = FramedAmberDark,
    onPrimary = FramedPaper,
    background = FramedPaper,
    onBackground = FramedInk,
    surface = FramedPaper,
    onSurface = FramedInk,
    surfaceVariant = FramedPaperSurface,
    onSurfaceVariant = FramedInkSecondary,
    surfaceContainer = FramedPaperSurface,
    surfaceContainerHigh = FramedPaperHigh,
    outline = FramedPaperOutline,
    outlineVariant = FramedPaperOutline,
    error = FramedError,
)

private val FramedShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FramedTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = FramedTypography,
        shapes = FramedShapes,
        content = content,
    )
}
