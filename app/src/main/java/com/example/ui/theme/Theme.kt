package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = TealPrimary,
    onPrimary = PureBlack,
    primaryContainer = TealContainerDark,
    onPrimaryContainer = TealContainerLight,
    secondary = AmberAccent,
    onSecondary = PureBlack,
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = AmberContainerLight,
    tertiary = AmberSoft,
    background = PureBlack,
    onBackground = TextLight,
    surface = ObsidianCard,
    onSurface = TextLight,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = TextMutedDark,
    surfaceContainerLowest = PureBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianKeySurface,
    surfaceContainerHighest = ObsidianKeySpecial,
    outline = BorderDark,
    outlineVariant = ObsidianKeySpecial,
    error = CoralAlert,
    onError = TextLight,
    errorContainer = CoralContainerDark,
    onErrorContainer = CoralContainerLight
)

private val LightColorScheme = lightColorScheme(
    primary = TealDeep,
    onPrimary = PorcelainSurface,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = TealDark,
    secondary = AmberAccent,
    onSecondary = InkDark,
    secondaryContainer = AmberContainerLight,
    onSecondaryContainer = AmberContainerDark,
    tertiary = TealPrimary,
    background = PorcelainBg,
    onBackground = InkDark,
    surface = PorcelainSurface,
    onSurface = InkDark,
    surfaceVariant = PorcelainVariant,
    onSurfaceVariant = InkMuted,
    outline = BorderLight,
    outlineVariant = PorcelainKeySpecial,
    error = CoralAlert,
    onError = PorcelainSurface,
    errorContainer = CoralContainerLight,
    onErrorContainer = CoralContainerDark
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FaseehTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    forceRtl: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val layoutDirection = if (forceRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
