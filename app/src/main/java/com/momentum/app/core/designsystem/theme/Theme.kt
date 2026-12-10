package com.momentum.app.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = MomentumColors.LightPrimary,
    onPrimary = MomentumColors.LightOnPrimary,
    primaryContainer = MomentumColors.LightPrimaryContainer,
    onPrimaryContainer = MomentumColors.LightOnPrimaryContainer,
    secondary = MomentumColors.LightSecondary,
    onSecondary = MomentumColors.LightOnSecondary,
    secondaryContainer = MomentumColors.LightSecondaryContainer,
    onSecondaryContainer = MomentumColors.LightOnSecondaryContainer,
    tertiary = MomentumColors.LightTertiary,
    onTertiary = MomentumColors.LightOnTertiary,
    background = MomentumColors.LightBackground,
    onBackground = MomentumColors.LightText,
    surface = MomentumColors.LightSurface,
    onSurface = MomentumColors.LightText,
    surfaceVariant = MomentumColors.LightSurfaceVariant,
    onSurfaceVariant = MomentumColors.LightMutedText,
    surfaceContainerLowest = MomentumColors.LightSurfaceContainerLowest,
    surfaceContainerLow = MomentumColors.LightSurfaceContainerLow,
    surfaceContainer = MomentumColors.LightSurfaceContainer,
    surfaceContainerHigh = MomentumColors.LightSurfaceContainerHigh,
    surfaceContainerHighest = MomentumColors.LightSurfaceContainerHighest,
    outline = MomentumColors.LightOutline,
    outlineVariant = MomentumColors.LightOutlineVariant,
    error = MomentumColors.LightError,
    errorContainer = MomentumColors.LightErrorContainer,
)

private val DarkColorScheme = darkColorScheme(
    primary = MomentumColors.DarkPrimary,
    onPrimary = MomentumColors.DarkOnPrimary,
    primaryContainer = MomentumColors.DarkPrimaryContainer,
    onPrimaryContainer = MomentumColors.DarkOnPrimaryContainer,
    secondary = MomentumColors.DarkSecondary,
    onSecondary = MomentumColors.DarkOnSecondary,
    secondaryContainer = MomentumColors.DarkSecondaryContainer,
    onSecondaryContainer = MomentumColors.DarkOnSecondaryContainer,
    tertiary = MomentumColors.DarkTertiary,
    onTertiary = MomentumColors.DarkOnTertiary,
    background = MomentumColors.DarkBackground,
    onBackground = MomentumColors.DarkText,
    surface = MomentumColors.DarkSurface,
    onSurface = MomentumColors.DarkText,
    surfaceVariant = MomentumColors.DarkSurfaceVariant,
    onSurfaceVariant = MomentumColors.DarkMutedText,
    surfaceContainerLowest = MomentumColors.DarkSurfaceContainerLowest,
    surfaceContainerLow = MomentumColors.DarkSurfaceContainerLow,
    surfaceContainer = MomentumColors.DarkSurfaceContainer,
    surfaceContainerHigh = MomentumColors.DarkSurfaceContainerHigh,
    surfaceContainerHighest = MomentumColors.DarkSurfaceContainerHighest,
    outline = MomentumColors.DarkOutline,
    outlineVariant = MomentumColors.DarkOutlineVariant,
    error = MomentumColors.DarkError,
    errorContainer = MomentumColors.DarkErrorContainer,
)

private val MomentumShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** One spacing scale for the whole app: 4 / 8 / 12 / 16 / 20 / 24 / 32. */
object MomentumSpacing {
    val extraSmall = 4.dp
    val small = 8.dp
    val smallMedium = 12.dp
    val medium = 16.dp
    val screen = 20.dp
    val large = 24.dp
    val extraLarge = 32.dp
    val extraExtraLarge = 40.dp
}

/** True when the current color scheme is the dark one. */
val isMomentumDark: Boolean
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
fun MomentumTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = MomentumTypography,
        shapes = MomentumShapes,
        content = content,
    )
}
