package com.neosparkx.socialblock.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.neosparkx.socialblock.ui.theme.LocalSocialBlockPalette
import com.neosparkx.socialblock.ui.theme.SocialBlockColors

/**
 * Provides the active GPU [Backdrop] layer to every Liquid Glass surface, card, CTA, toggle,
 * slider, chip, and floating navigation bar in the composition tree.
 */
val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Architectural Monochrome (B&W) + whisper `#8839EF` ambient depth canvas wrapped in
 * `Modifier.layerBackdrop(...)`.
 *
 * Liquid Glass optical refraction (`lens()` + `blur()` + `vibrancy()`) requires subtle luminance
 * contrast behind the glass pane to reveal genuine specular edge bending. This canvas stays
 * strictly faithful to the Monochrome B&W + `#8839EF` accent aesthetic without adding rainbow
 * gradients or heavy purple washes.
 */
@Composable
fun MonochromeGlassCanvas(
    modifier: Modifier = Modifier,
    forceDark: Boolean? = null,
    customBackgroundBrush: Brush? = null,
    content: @Composable BoxScope.(rootBackdrop: LayerBackdrop) -> Unit
) {
    val palette = LocalSocialBlockPalette.current
    val isDark = forceDark ?: palette.isDark
    val rootBackdrop = rememberLayerBackdrop()

    Box(modifier = modifier.fillMaxSize()) {
        // Recorded backdrop layer sitting strictly behind all glass elements
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(rootBackdrop)
        ) {
            if (customBackgroundBrush != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(customBackgroundBrush)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (isDark) {
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color(0xFF0A0A0E),
                                        0.45f to Color(0xFF030305),
                                        1.0f to Color(0xFF000000)
                                    )
                                )
                            } else {
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color(0xFFECECF1),
                                        0.50f to Color(0xFFF4F4F7),
                                        1.0f to Color(0xFFEAEAF0)
                                    )
                                )
                            }
                        )
                )
            }

            // Soft architectural monochrome luminance blooms + subtle #8839EF specular accent halo
            // Cached via drawWithCache so radial gradient Brushes are allocated only once per layout size.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val w = size.width.coerceAtLeast(1f)
                        val h = size.height.coerceAtLeast(1f)
                        val c1: Offset
                        val r1: Float
                        val b1: Brush
                        val c2: Offset
                        val r2: Float
                        val b2: Brush
                        val c3: Offset
                        val r3: Float
                        val b3: Brush

                        if (isDark) {
                            c1 = Offset(w * 0.86f, h * 0.14f)
                            r1 = w * 0.78f
                            b1 = Brush.radialGradient(
                                colors = listOf(
                                    SocialBlockColors.Accent.copy(alpha = 0.16f),
                                    SocialBlockColors.Accent.copy(alpha = 0.05f),
                                    Color.Transparent
                                ),
                                center = c1,
                                radius = r1
                            )
                            c2 = Offset(w * 0.10f, h * 0.44f)
                            r2 = w * 0.70f
                            b2 = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.075f),
                                    Color.White.copy(alpha = 0.02f),
                                    Color.Transparent
                                ),
                                center = c2,
                                radius = r2
                            )
                            c3 = Offset(w * 0.52f, h * 0.86f)
                            r3 = w * 0.72f
                            b3 = Brush.radialGradient(
                                colors = listOf(
                                    SocialBlockColors.Accent.copy(alpha = 0.11f),
                                    Color.White.copy(alpha = 0.04f),
                                    Color.Transparent
                                ),
                                center = c3,
                                radius = r3
                            )
                        } else {
                            c1 = Offset(w * 0.88f, h * 0.12f)
                            r1 = w * 0.75f
                            b1 = Brush.radialGradient(
                                colors = listOf(
                                    SocialBlockColors.Accent.copy(alpha = 0.11f),
                                    SocialBlockColors.Accent.copy(alpha = 0.03f),
                                    Color.Transparent
                                ),
                                center = c1,
                                radius = r1
                            )
                            c2 = Offset(w * 0.14f, h * 0.38f)
                            r2 = w * 0.65f
                            b2 = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.90f),
                                    Color.White.copy(alpha = 0.35f),
                                    Color.Transparent
                                ),
                                center = c2,
                                radius = r2
                            )
                            c3 = Offset(w * 0.50f, h * 0.88f)
                            r3 = w * 0.72f
                            b3 = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFD2D2DC).copy(alpha = 0.55f),
                                    SocialBlockColors.Accent.copy(alpha = 0.06f),
                                    Color.Transparent
                                ),
                                center = c3,
                                radius = r3
                            )
                        }

                        onDrawBehind {
                            drawCircle(brush = b1, radius = r1, center = c1)
                            drawCircle(brush = b2, radius = r2, center = c2)
                            drawCircle(brush = b3, radius = r3, center = c3)
                        }
                    }
            )
        }

        CompositionLocalProvider(LocalGlassBackdrop provides rootBackdrop) {
            content(rootBackdrop)
        }
    }
}
