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
    primary = AquaPrimary,
    onPrimary = Color.White,
    primaryContainer = AquaContainer,
    onPrimaryContainer = OnAquaContainer,
    secondary = TealSecondary,
    onSecondary = Color.White,
    secondaryContainer = TealContainer,
    onSecondaryContainer = OnTealContainer,
    tertiary = AquaMint,
    onTertiary = Color.White,
    tertiaryContainer = AquaMintContainer,
    onTertiaryContainer = OnAquaMintContainer,
    error = StatusRejected,
    onError = Color.White,
    errorContainer = StatusRejectedContainer,
    onErrorContainer = OnStatusRejectedContainer,
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceCardLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceMuted,
    surfaceContainerLowest = SurfaceCardLight,
    surfaceContainerLow = SurfaceLight,
    surfaceContainer = SurfaceTintLight,
    surfaceContainerHigh = SurfaceVariantLight,
    surfaceContainerHighest = AquaContainer,
    outline = OutlineLight,
    outlineVariant = OutlineSubtle
)

private val DarkColorScheme = darkColorScheme(
    primary = AquaPrimaryLight,
    onPrimary = Color(0xFF062C43),
    primaryContainer = AquaContainerDark,
    onPrimaryContainer = AquaContainer,
    secondary = Color(0xFF22D3EE),
    onSecondary = Color(0xFF083344),
    secondaryContainer = Color(0xFF164E63),
    onSecondaryContainer = TealContainer,
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF064E3B),
    tertiaryContainer = Color(0xFF065F46),
    onTertiaryContainer = AquaMintContainer,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = StatusRejectedContainer,
    background = SurfaceDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceCardDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceContainerLowest = SurfaceDark,
    surfaceContainerLow = SurfaceCardDark,
    surfaceContainer = SurfaceCardDark,
    surfaceContainerHigh = SurfaceVariantDark,
    surfaceContainerHighest = AquaContainerDark,
    outline = OutlineDark,
    outlineVariant = SurfaceVariantDark
)

val AquaDutyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AquaDutyTheme(
    darkTheme: Boolean = false, // Clean white & light blue SaaS default requested by user
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AquaDutyTypography,
        shapes = AquaDutyShapes,
        content = content
    )
}
