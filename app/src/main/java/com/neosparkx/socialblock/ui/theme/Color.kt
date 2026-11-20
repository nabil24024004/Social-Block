package com.neosparkx.socialblock.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Pure Monochrome (B&W) design system with a single signature accent color (#8839EF).
 */
object SocialBlockColors {
    // Light Monochrome Palette
    val LightCanvas = Color(0xFFF5F5F7)
    val LightSurface = Color(0xFFFFFFFF)
    val LightWarmCard = Color(0xFFECECEF)
    val LightBorder = Color(0xFFE0E0E5)
    val LightInkPrimary = Color(0xFF0D0D0F)
    val LightInkSecondary = Color(0xFF6B6B73)
    val LightInkMuted = Color(0xFF9A9AA3)

    // Dark Monochrome Palette
    val DarkCanvas = Color(0xFF000000)
    val DarkSurface = Color(0xFF141416)
    val DarkSurfaceElevated = Color(0xFF1E1E22)
    val DarkWarmCard = Color(0xFF1A1A1E)
    val DarkBorder = Color(0xFF2A2A30)
    val DarkInkPrimary = Color(0xFFFFFFFF)
    val DarkInkSecondary = Color(0xFF9E9EA6)
    val DarkInkMuted = Color(0xFF686870)

    // Single Accent Color (#8839EF) — all semantic aliases route strictly to Accent or Monochrome
    val Accent = Color(0xFF8839EF)
    val AccentPurple = Accent
    val AccentSoft = Color(0xFFA86BF7)
    val SkyBlue = Accent
    val Sky = Accent
    val SageGreen = Accent
    val Sage = Accent
    val HardcoreOrange = Accent
    val WarmAmber = Accent
    val CreamGold = Accent
    val SoftLavender = Accent
    val CoralCrimson = Accent
    val Crimson = Accent
}

data class HardcoreColors(
    val bg: Color = Color(0xFF0A0A0C),
    val text: Color = Color(0xFFFFFFFF),
    val textSecondary: Color = Color(0xFFA8A8B0),
    val surface: Color = Color(0xFF16161A),
    val surfaceBorder: Color = Color(0xFF2E2E36),
    val accent: Color = Color(0xFF8839EF),
    val onAccent: Color = Color(0xFFFFFFFF),
    val danger: Color = Color(0xFF8839EF)
)

data class SleepAmbience(
    val top: Color,
    val middle: Color,
    val bottom: Color,
    val card: Color
) {
    fun backgroundBrush(): Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to top,
            0.55f to middle,
            1.0f to bottom
        )
    )

    companion object {
        val NightActive = SleepAmbience(
            top = Color(0xFF000000),
            middle = Color(0xFF0D0A14),
            bottom = Color(0xFF000000),
            card = Color(0xFF141418)
        )
        val WindDown = SleepAmbience(
            top = Color(0xFF08080A),
            middle = Color(0xFF12101A),
            bottom = Color(0xFF000000),
            card = Color(0xFF17171C)
        )
        val DayCalmDark = SleepAmbience(
            top = Color(0xFF0A0A0C),
            middle = Color(0xFF040406),
            bottom = Color(0xFF000000),
            card = Color(0xFF141416)
        )
        val DayCalmLight = SleepAmbience(
            top = Color(0xFFF0F0F3),
            middle = Color(0xFFF5F5F7),
            bottom = Color(0xFFF5F5F7),
            card = Color(0xFFFFFFFF)
        )
    }
}
