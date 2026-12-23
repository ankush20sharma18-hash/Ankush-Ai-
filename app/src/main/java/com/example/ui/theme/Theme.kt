package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val AnkushDarkColorScheme = darkColorScheme(
    primary = SoftViolet,
    onPrimary = Color(0xFF1A0B3B),
    primaryContainer = DeepPurple,
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = ElectricBlue,
    onSecondary = Color(0xFF042436),
    secondaryContainer = DeepBlue,
    onSecondaryContainer = Color(0xFFDBEAFE),
    tertiary = NebulaPink,
    onTertiary = Color(0xFF3A0842),
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = MidnightSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = ElevatedSurface,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHighest,
    outline = OutlineSubtle,
    outlineVariant = Color(0xFF222546),
    error = ErrorRose,
    onError = Color(0xFF3B0712),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFD9DF)
)

val AnkushShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun AnkushAiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AnkushDarkColorScheme,
        typography = Typography,
        shapes = AnkushShapes,
        content = content
    )
}
