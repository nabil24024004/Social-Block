package com.neosparkx.socialblock.ui.glass

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs

/**
 * Apple iOS 26/27 Liquid Glass spring physics & motion vocabulary.
 *
 * Rules:
 * - Never bounce alpha or layout dimensions (use [settle] / [fade]).
 * - Bounce only draw-time graphicsLayer transforms (scaleX/Y, translationX/Y).
 */
object GlassMotion {
    const val MinPressMillis = 90L

    /** Panel / pill morphing between shapes or states */
    val morph: SpringSpec<Float> = spring(dampingRatio = 0.80f, stiffness = 420f)

    /** Quick badge / icon pop-in */
    val pop: SpringSpec<Float> = spring(dampingRatio = 0.70f, stiffness = 540f)

    /** Critically damped settle — zero overshoot (for alpha, layout width/height) */
    val settle: SpringSpec<Float> = spring(dampingRatio = 1.00f, stiffness = 500f)

    /** Fast opacity crossfade */
    val fade: TweenSpec<Float> = tween(durationMillis = 120, easing = FastOutSlowInEasing)

    /** Crisp 120Hz press-in compression */
    val pressIn: SpringSpec<Float> = spring(dampingRatio = 0.90f, stiffness = 1200f)

    /** Springy jelly release overshoot */
    val pressOut: SpringSpec<Float> = spring(dampingRatio = 0.65f, stiffness = 460f)

    /** Playful jelly wobble on toggles, chips, and segmented thumbs */
    val wobble: SpringSpec<Float> = spring(dampingRatio = 0.55f, stiffness = 360f)

    /** Smooth staggered entrance for cards & drawers */
    val unfold: SpringSpec<Float> = spring(dampingRatio = 0.82f, stiffness = 380f)
}

/**
 * Observes horizontal/interactive drag gestures on controls like LiquidToggle, LiquidSlider,
 * and LiquidBottomTabs, firing start/drag/end/cancel callbacks cleanly.
 */
suspend fun PointerInputScope.inspectDragGestures(
    onDragStart: (down: PointerInputChange) -> Unit = {},
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {},
    onDrag: (change: PointerInputChange, dragAmount: Offset) -> Unit
) {
    coroutineScope {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            onDragStart(down)
            var pointerId = down.id
            var finishedNormally = false
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                if (change.changedToUp() || !change.pressed) {
                    finishedNormally = true
                    break
                }
                val delta = change.positionChange()
                if (delta != Offset.Zero) {
                    onDrag(change, delta)
                    if (abs(delta.x) > abs(delta.y) * 0.8f) {
                        change.consume()
                    }
                }
                pointerId = change.id
            }
            if (finishedNormally) {
                onDragEnd()
            } else {
                onDragCancel()
            }
        }
    }
}

/**
 * Scroll-safe pointer observer for buttons, chips, and tappable glass cards inside LazyColumn/LazyRow.
 * Observes touch position & press state without hijacking parent scroll gestures.
 */
suspend fun PointerInputScope.inspectTapHighlight(
    onPressStart: (position: Offset) -> Unit,
    onMove: (position: Offset) -> Unit,
    onPressEnd: () -> Unit
) {
    val touchSlop = viewConfiguration.touchSlop
    coroutineScope {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val startPos = down.position
            onPressStart(startPos)
            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed || change.changedToUp()) {
                    onPressEnd()
                    break
                }
                val delta = change.position - startPos
                if (delta.getDistance() > touchSlop * 2.2f) {
                    onPressEnd()
                    break
                }
                onMove(change.position)
            }
        }
    }
}

/**
 * Pager-safe horizontal slider drag & tap gesture detector.
 * Runs on [PointerEventPass.Initial] so horizontal sliding beats parent `HorizontalPager`
 * immediately, while vertical swipes pass straight through to parent `LazyColumn` scrolling.
 */
suspend fun PointerInputScope.detectLiquidSliderGestures(
    onPressAt: (x: Float) -> Unit,
    onDragStart: (x: Float) -> Unit,
    onDragMove: (x: Float) -> Unit,
    onDragEnd: (x: Float) -> Unit,
    onTap: (x: Float) -> Unit,
    onCancel: () -> Unit
) {
    val verticalSlop = viewConfiguration.touchSlop
    val horizontalLockSlop = 6f
    coroutineScope {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val startPos = down.position
            var lastX = startPos.x
            var lockedHorizontal = false
            var cancelledForScroll = false
            var endedNormally = false

            onPressAt(startPos.x)

            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || change.changedToUpIgnoreConsumed() || !change.pressed) {
                    if (change != null) {
                        lastX = change.position.x
                        // Consume lift event so taps/drags on LiquidToggle/LiquidSlider never leak to clickable parent cards.
                        change.consume()
                    }
                    endedNormally = true
                    break
                }

                val dxTotal = change.position.x - startPos.x
                val dyTotal = change.position.y - startPos.y

                if (!lockedHorizontal) {
                    if (abs(dxTotal) >= horizontalLockSlop && abs(dxTotal) >= abs(dyTotal) * 0.85f) {
                        lockedHorizontal = true
                        change.consume()
                        onDragStart(change.position.x)
                        lastX = change.position.x
                    } else if (abs(dyTotal) > verticalSlop && abs(dyTotal) > abs(dxTotal) * 1.35f) {
                        cancelledForScroll = true
                        break
                    }
                } else {
                    change.consume()
                    lastX = change.position.x
                    onDragMove(lastX)
                }
            }

            when {
                cancelledForScroll -> onCancel()
                lockedHorizontal -> onDragEnd(lastX)
                endedNormally -> onTap(lastX)
                else -> onCancel()
            }
        }
    }
}

internal fun IntSize.toFloatWidth(): Float = width.toFloat().coerceAtLeast(1f)
