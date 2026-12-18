package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ScarFallDarkColorScheme = darkColorScheme(
    primary = TacticalAmber,
    onPrimary = OnAmber,
    primaryContainer = AmberContainer,
    onPrimaryContainer = OnAmberContainer,
    secondary = RadarCyan,
    onSecondary = OnCyan,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = OnCyanContainer,
    tertiary = LiveEmerald,
    onTertiary = OnEmerald,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = OnEmeraldContainer,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = TacticalCharcoal,
    onSurface = TextPrimary,
    surfaceVariant = GunmetalCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = TacticalCharcoal,
    surfaceContainer = GunmetalCard,
    surfaceContainerHigh = GunmetalElevated,
    outline = TacticalBorder,
    outlineVariant = TacticalBorder,
    error = AlertCrimson,
    onError = OnCrimson,
    errorContainer = CrimsonContainer,
    onErrorContainer = OnCrimsonContainer
)

private val ScarFallShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ScarFallHubTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ScarFallDarkColorScheme,
        typography = ScarFallTypography,
        shapes = ScarFallShapes,
        content = content
    )
}
