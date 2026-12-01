package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = Color(0xFF1E1400),
    primaryContainer = Color(0xFF422C00),
    onPrimaryContainer = AmberGoldLight,
    secondary = WarmCoral,
    onSecondary = Color(0xFF2E0B07),
    secondaryContainer = Color(0xFF531E18),
    onSecondaryContainer = Color(0xFFFFDAD4),
    tertiary = TealMist,
    onTertiary = Color(0xFF00201D),
    background = StudioObsidian,
    onBackground = InkLight,
    surface = StudioSlate,
    onSurface = InkLight,
    surfaceVariant = StudioElevated,
    onSurfaceVariant = InkMutedDark,
    outline = StudioBorderDark,
    outlineVariant = Color(0xFF2D364B),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2B0004)
)

private val StudioLightColorScheme = lightColorScheme(
    primary = DeepAmber,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5BE),
    onPrimaryContainer = Color(0xFF361D00),
    secondary = DeepCoral,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDAD5),
    onSecondaryContainer = Color(0xFF410E08),
    tertiary = DeepTeal,
    onTertiary = Color.White,
    background = AlabasterCanvas,
    onBackground = InkDark,
    surface = CrispSurface,
    onSurface = InkDark,
    surfaceVariant = SoftStone,
    onSurfaceVariant = InkMutedLight,
    outline = StudioBorderLight,
    outlineVariant = Color(0xFFD7E0EE),
    error = Color(0xFFBA1A1A),
    onError = Color.White
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun WallCraftTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content
    )
}
