package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = ForestGreen,
    onPrimary = Color.White,
    primaryContainer = PaleMint,
    onPrimaryContainer = DeepPine,
    secondary = EmeraldGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1F3E8),
    onSecondaryContainer = ForestGreen,
    tertiary = FreshMint,
    onTertiary = DeepPine,
    tertiaryContainer = Color(0xFFD9F9E8),
    onTertiaryContainer = DeepPine,
    background = SoftBotanicalBg,
    onBackground = InkDark,
    surface = CardWhite,
    onSurface = InkDark,
    surfaceVariant = SoftSurfaceVariant,
    onSurfaceVariant = InkMuted,
    outline = OutlineMist,
    outlineVariant = Color(0xFFD9E5DD),
    error = DangerRed,
    onError = Color.White,
    errorContainer = StatusAbsentBg,
    onErrorContainer = StatusAbsentFg
)

private val DarkColorScheme = darkColorScheme(
    primary = LightLeaf,
    onPrimary = DeepPine,
    primaryContainer = EmeraldGreen,
    onPrimaryContainer = PaleMint,
    secondary = FreshMint,
    onSecondary = DeepPine,
    secondaryContainer = Color(0xFF1F4D39),
    onSecondaryContainer = PaleMint,
    tertiary = PaleMint,
    onTertiary = DeepPine,
    background = DarkBg,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkInkMuted,
    outline = DarkOutline,
    outlineVariant = Color(0xFF263F33),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2)
)

val HdTaniShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun HdTaniTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = HdTaniShapes,
        content = content
    )
}
