package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MinecraftAiDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = ObsidianBlack,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldBright,
    secondary = LimeAccent,
    onSecondary = ObsidianBlack,
    secondaryContainer = LimeContainer,
    onSecondaryContainer = LimeBright,
    tertiary = NeonGreenGlow,
    onTertiary = ObsidianBlack,
    tertiaryContainer = DarkForestElevated,
    onTertiaryContainer = MintText,
    background = ObsidianBlack,
    onBackground = MintText,
    surface = DeepObsidian,
    onSurface = MintText,
    surfaceVariant = DarkForestSurface,
    onSurfaceVariant = SageSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = DeepObsidian,
    surfaceContainer = DarkForestSurface,
    surfaceContainerHigh = DarkForestElevated,
    surfaceContainerHighest = ForestBorder,
    outline = ForestBorderBright,
    outlineVariant = ForestBorder,
    error = ErrorCoral,
    onError = ObsidianBlack,
    errorContainer = ErrorContainer,
    onErrorContainer = ErrorCoral,
)

private val VoxelShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

@Composable
fun MinecraftAiTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = MinecraftAiDarkColorScheme,
        typography = Typography,
        shapes = VoxelShapes,
        content = content,
    )
}
