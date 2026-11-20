package com.neosparkx.socialblock.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.neosparkx.socialblock.model.ThemeMode

@Immutable
data class SocialBlockPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val card: Color,
    val warmCard: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val positive: Color,
    val danger: Color,
    val warning: Color,
    val hardcore: HardcoreColors
)

val LightSocialBlockPalette = SocialBlockPalette(
    isDark = false,
    background = SocialBlockColors.LightCanvas,
    surface = SocialBlockColors.LightSurface,
    card = SocialBlockColors.LightSurface,
    warmCard = SocialBlockColors.LightWarmCard,
    border = SocialBlockColors.LightBorder,
    textPrimary = SocialBlockColors.LightInkPrimary,
    textSecondary = SocialBlockColors.LightInkSecondary,
    textMuted = SocialBlockColors.LightInkMuted,
    accent = SocialBlockColors.Accent,
    positive = SocialBlockColors.Accent,
    danger = SocialBlockColors.Accent,
    warning = SocialBlockColors.Accent,
    hardcore = HardcoreColors()
)

val DarkSocialBlockPalette = SocialBlockPalette(
    isDark = true,
    background = SocialBlockColors.DarkCanvas,
    surface = SocialBlockColors.DarkSurface,
    card = SocialBlockColors.DarkSurfaceElevated,
    warmCard = SocialBlockColors.DarkWarmCard,
    border = SocialBlockColors.DarkBorder,
    textPrimary = SocialBlockColors.DarkInkPrimary,
    textSecondary = SocialBlockColors.DarkInkSecondary,
    textMuted = SocialBlockColors.DarkInkMuted,
    accent = SocialBlockColors.Accent,
    positive = SocialBlockColors.Accent,
    danger = SocialBlockColors.Accent,
    warning = SocialBlockColors.Accent,
    hardcore = HardcoreColors()
)

val LocalSocialBlockPalette = staticCompositionLocalOf { DarkSocialBlockPalette }

private val DarkM3Scheme = darkColorScheme(
    primary = SocialBlockColors.Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2C164C),
    onPrimaryContainer = Color(0xFFEDE0FF),
    secondary = Color(0xFFA0A0A8),
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF222226),
    onSecondaryContainer = Color.White,
    tertiary = SocialBlockColors.Accent,
    onTertiary = Color.White,
    background = SocialBlockColors.DarkCanvas,
    onBackground = Color.White,
    surface = SocialBlockColors.DarkSurface,
    onSurface = Color.White,
    surfaceVariant = SocialBlockColors.DarkSurfaceElevated,
    onSurfaceVariant = SocialBlockColors.DarkInkSecondary,
    outline = SocialBlockColors.DarkBorder,
    outlineVariant = Color(0xFF242428),
    error = SocialBlockColors.Accent,
    onError = Color.White
)

private val LightM3Scheme = lightColorScheme(
    primary = SocialBlockColors.Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEEE2FE),
    onPrimaryContainer = Color(0xFF280A52),
    secondary = Color(0xFF5C5C64),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAEAEF),
    onSecondaryContainer = SocialBlockColors.LightInkPrimary,
    tertiary = SocialBlockColors.Accent,
    onTertiary = Color.White,
    background = SocialBlockColors.LightCanvas,
    onBackground = SocialBlockColors.LightInkPrimary,
    surface = SocialBlockColors.LightSurface,
    onSurface = SocialBlockColors.LightInkPrimary,
    surfaceVariant = SocialBlockColors.LightWarmCard,
    onSurfaceVariant = SocialBlockColors.LightInkSecondary,
    outline = SocialBlockColors.LightBorder,
    outlineVariant = Color(0xFFE5E5EA),
    error = SocialBlockColors.Accent,
    onError = Color.White
)

@Composable
fun SocialBlockTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val palette = if (useDark) DarkSocialBlockPalette else LightSocialBlockPalette
    val colorScheme = if (useDark) DarkM3Scheme else LightM3Scheme

    CompositionLocalProvider(
        LocalSocialBlockPalette provides palette,
        LocalContentColor provides colorScheme.onBackground
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SocialBlockTypography
        ) {
            CompositionLocalProvider(LocalContentColor provides colorScheme.onBackground) {
                content()
            }
        }
    }
}
