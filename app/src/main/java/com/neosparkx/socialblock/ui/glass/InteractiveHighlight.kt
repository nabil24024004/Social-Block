package com.neosparkx.socialblock.ui.glass

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.util.fastCoerceIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Hardware-accelerated touch-point specular light bloom + jelly press tracker for Liquid Glass.
 *
 * Uses native Skia/HWUI radial gradient compositing (`BlendMode.Plus`) instead of allocating
 * per-component AGSL `RuntimeShader` instances during tab composition, eliminating main-thread
 * shader compilation stalls while delivering identical 120 FPS specular touch bloom.
 */
class InteractiveHighlight(
    val animationScope: CoroutineScope,
    val consumeDrag: Boolean = false,
    val position: (size: Size, offset: Offset) -> Offset = { _, offset -> offset }
) {
    private val pressInSpec = GlassMotion.pressIn
    private val pressOutSpec = GlassMotion.pressOut
    private val positionSpec = spring(0.65f, 400f, Offset.VisibilityThreshold)

    private val pressProgressAnimation = Animatable(0f, 0.002f)
    private val positionAnimation =
        Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)

    private var startPosition = Offset.Zero
    private var pressStartedAtMs = 0L

    val pressProgress: Float get() = pressProgressAnimation.value
    val offset: Offset get() = positionAnimation.value - startPosition

    val modifier: Modifier = Modifier.drawWithContent {
        val progress = pressProgressAnimation.value.coerceIn(0f, 1.2f)
        if (progress > 0.01f) {
            val pos = position(size, positionAnimation.value)
            val center = Offset(
                pos.x.fastCoerceIn(0f, size.width.coerceAtLeast(1f)),
                pos.y.fastCoerceIn(0f, size.height.coerceAtLeast(1f))
            )
            val radius = (size.minDimension.coerceAtLeast(1f) * 1.4f).coerceAtLeast(12f)
            val peakAlpha = (0.20f * progress).coerceIn(0f, 0.28f)
            drawRect(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = peakAlpha),
                        0.48f to Color.White.copy(alpha = peakAlpha * 0.65f),
                        1.0f to Color.Transparent
                    ),
                    center = center,
                    radius = radius
                ),
                blendMode = BlendMode.Plus
            )
        }
        drawContent()
    }

    val gestureModifier: Modifier = Modifier.pointerInput(animationScope, consumeDrag) {
        if (consumeDrag) {
            inspectDragGestures(
                onDragStart = { down -> beginPress(down.position) },
                onDragEnd = { endPress() },
                onDragCancel = { endPress() }
            ) { change, _ ->
                animationScope.launch { positionAnimation.snapTo(change.position) }
            }
        } else {
            inspectTapHighlight(
                onPressStart = { pos -> beginPress(pos) },
                onMove = { pos ->
                    animationScope.launch { positionAnimation.snapTo(pos) }
                },
                onPressEnd = { endPress() }
            )
        }
    }

    private fun beginPress(pos: Offset) {
        startPosition = pos
        pressStartedAtMs = SystemClock.uptimeMillis()
        animationScope.launch {
            launch { pressProgressAnimation.animateTo(1f, pressInSpec) }
            launch { positionAnimation.snapTo(pos) }
        }
    }

    private fun endPress() {
        val elapsed = SystemClock.uptimeMillis() - pressStartedAtMs
        val holdRemaining = (GlassMotion.MinPressMillis - elapsed).coerceAtLeast(0L)
        animationScope.launch {
            if (holdRemaining > 0L) delay(holdRemaining)
            launch { pressProgressAnimation.animateTo(0f, pressOutSpec) }
            launch { positionAnimation.animateTo(startPosition, positionSpec) }
        }
    }
}
