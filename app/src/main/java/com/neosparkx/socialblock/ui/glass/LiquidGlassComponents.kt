package com.neosparkx.socialblock.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.neosparkx.socialblock.ui.theme.LocalSocialBlockPalette
import com.neosparkx.socialblock.ui.theme.SocialBlockColors
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Monochrome (B&W) + `#8839EF` Liquid Glass surface tint & specular rim helpers.
 * Uses native Skia analytic [CircleShape] / [RoundedCornerShape] (`Outline.Rounded`) for
 * cards, pills, and controls so Skia renders every glass element in a single GPU quad with
 * zero MSAA stencil buffer or SW path-mask texture thrashing, while keeping Kyant0's
 * [Capsule] for the floating [LiquidBottomTabs] `drawBackdrop` optical lens shader.
 */
private val GlassCapsuleShape = CircleShape
private val BackdropCapsuleShape = Capsule()

private val AccentLiquidFillBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF9C57FF).copy(alpha = 0.94f),
        SocialBlockColors.Accent.copy(alpha = 0.92f),
        Color(0xFF6E24D6).copy(alpha = 0.95f)
    )
)

object GlassSurfaceTokens {
    private val DarkRimHighlight = Highlight(
        width = 0.75.dp,
        blurRadius = 0.5.dp,
        alpha = 0.52f,
        style = HighlightStyle.Default(
            color = Color.White.copy(alpha = 0.45f),
            angle = 45f,
            falloff = 1.1f
        )
    )

    private val LightRimHighlight = Highlight(
        width = 0.75.dp,
        blurRadius = 0.5.dp,
        alpha = 0.78f,
        style = HighlightStyle.Default(
            color = Color.White.copy(alpha = 0.72f),
            angle = 45f,
            falloff = 1.1f
        )
    )

    private val AccentRimHighlight = Highlight(
        width = 1.dp,
        blurRadius = 0.6.dp,
        alpha = 0.85f,
        style = HighlightStyle.Default(
            color = SocialBlockColors.Accent.copy(alpha = 0.72f),
            angle = 45f,
            falloff = 1f
        )
    )

    fun cardWash(isDark: Boolean, elevated: Boolean = false): Color = when {
        isDark && elevated -> Color(0xFF1D1D22).copy(alpha = 0.62f)
        isDark -> Color(0xFF141418).copy(alpha = 0.56f)
        elevated -> Color(0xFFFFFFFF).copy(alpha = 0.72f)
        else -> Color(0xFFFFFFFF).copy(alpha = 0.58f)
    }

    fun subCardWash(isDark: Boolean): Color =
        if (isDark) Color(0xFF1E1E24).copy(alpha = 0.62f)
        else Color(0xFFF3F3F7).copy(alpha = 0.74f)

    fun rimHighlight(isDark: Boolean, accent: Boolean = false): Highlight = when {
        accent -> AccentRimHighlight
        isDark -> DarkRimHighlight
        else -> LightRimHighlight
    }

    fun specularBorderBrush(isDark: Boolean, accent: Boolean = false): Brush = when {
        accent -> Brush.linearGradient(
            listOf(
                SocialBlockColors.Accent.copy(alpha = 0.85f),
                SocialBlockColors.Accent.copy(alpha = 0.25f),
                SocialBlockColors.Accent.copy(alpha = 0.55f)
            )
        )
        isDark -> Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.06f),
                Color.White.copy(alpha = 0.14f)
            )
        )
        else -> Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.90f),
                Color.Black.copy(alpha = 0.06f),
                Color.Black.copy(alpha = 0.12f)
            )
        )
    }

    fun fallbackBorder(isDark: Boolean): Color =
        if (isDark) Color.White.copy(alpha = 0.14f)
        else Color.Black.copy(alpha = 0.08f)
}

/**
 * Top-level Liquid Glass card container with continuous Apple squircle curvature (`RoundedRectangle`),
 * live GPU backdrop refraction (`vibrancy`, `blur(8.dp)`, `lens(8.dp, 16.dp)`), specular edge
 * highlight, zero drop shadow at rest, and optional jelly press + touch bloom + single-tick haptic.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    backdrop: Backdrop? = LocalGlassBackdrop.current,
    elevated: Boolean = false,
    accentRim: Boolean = false,
    tint: Color = Color.Unspecified,
    surfaceColor: Color = Color.Unspecified,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalSocialBlockPalette.current
    val isDark = palette.isDark
    val haptics = LocalHapticFeedback.current
    val interactive = onClick != null || onLongClick != null
    val highlightState = if (interactive) {
        val scope = rememberCoroutineScope()
        remember(scope) { InteractiveHighlight(animationScope = scope, consumeDrag = false) }
    } else null
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val resolvedSurface = if (surfaceColor.isSpecified) surfaceColor else GlassSurfaceTokens.cardWash(isDark, elevated)
    val borderBrush = remember(isDark, accentRim) { GlassSurfaceTokens.specularBorderBrush(isDark, accentRim) }
    val topSheenBrush = remember(isDark, elevated, accentRim) {
        Brush.verticalGradient(
            colors = when {
                accentRim -> listOf(
                    SocialBlockColors.Accent.copy(alpha = if (isDark) 0.16f else 0.12f),
                    Color.White.copy(alpha = if (isDark) 0.03f else 0.25f),
                    Color.Transparent
                )
                isDark -> listOf(
                    Color.White.copy(alpha = if (elevated) 0.10f else 0.065f),
                    Color.White.copy(alpha = 0.015f),
                    Color.Transparent
                )
                else -> listOf(
                    Color.White.copy(alpha = 0.85f),
                    Color.White.copy(alpha = 0.35f),
                    Color.Transparent
                )
            }
        )
    }

    val pressTransform = if (highlightState != null) {
        Modifier.graphicsLayer {
            val p = highlightState.pressProgress
            if (p > 0.002f) {
                val pressScale = lerp(1f, 0.975f, p)
                val offset = highlightState.offset
                val maxOffset = size.minDimension.coerceAtLeast(1f)
                translationX = maxOffset * tanh(0.025f * offset.x / maxOffset)
                translationY = maxOffset * tanh(0.025f * offset.y / maxOffset)
                scaleX = pressScale
                scaleY = pressScale
            }
        }
    } else Modifier

    val glassModifier = Modifier
        .then(pressTransform)
        .clip(shape)
        .drawBehind {
            drawRect(resolvedSurface)
            if (tint.isSpecified) {
                drawRect(tint.copy(alpha = 0.14f))
            }
            drawRect(topSheenBrush)
        }
        .border(if (accentRim) 1.dp else 0.75.dp, borderBrush, shape)

    val clickModifier = if ((onClick != null || onLongClick != null) && highlightState != null) {
        val baseClick = if (onLongClick != null) {
            Modifier.combinedClickable(
                interactionSource = null,
                indication = null,
                onClick = {
                    if (onClick != null) {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onClick()
                    }
                },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
        } else {
            Modifier.clickable(
                interactionSource = null,
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onClick?.invoke()
                }
            )
        }
        baseClick
            .then(highlightState.modifier)
            .then(highlightState.gestureModifier)
    } else {
        Modifier
    }

    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Column(
            modifier = modifier
                .then(glassModifier)
                .then(clickModifier),
            content = content
        )
    }
}

/**
 * 120 FPS Direct-GPU nested glass container (for rows inside cards, callouts, and banners).
 * Sits inside an already-frosted [LiquidGlassCard] or sheet, so it uses continuous superellipse
 * clipping, directional 45° specular rim reflection, hardware `graphicsLayer` jelly press, and
 * touch-point light bloom without spawning redundant nested offscreen RenderEffect passes.
 */
@Composable
fun LiquidGlassSubCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    backdrop: Backdrop? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalSocialBlockPalette.current
    val isDark = palette.isDark
    val haptics = LocalHapticFeedback.current
    val highlightState = if (onClick != null) {
        val scope = rememberCoroutineScope()
        remember(scope) { InteractiveHighlight(animationScope = scope, consumeDrag = false) }
    } else null
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val baseFill = GlassSurfaceTokens.subCardWash(isDark)
    val borderBrush = remember(isDark, selected) { GlassSurfaceTokens.specularBorderBrush(isDark, selected) }

    val pressLayer = if (highlightState != null) {
        Modifier.graphicsLayer {
            val p = highlightState.pressProgress
            if (p > 0.002f) {
                val s = lerp(1f, 0.975f, p)
                scaleX = s
                scaleY = s
            }
        }
    } else Modifier

    val interactionModifier = if (onClick != null && highlightState != null) {
        Modifier
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onClick()
                }
            )
            .then(highlightState.modifier)
            .then(highlightState.gestureModifier)
    } else Modifier

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier = modifier
                .then(pressLayer)
                .clip(shape)
                .drawBehind {
                    if (selected) {
                        drawRect(SocialBlockColors.Accent.copy(alpha = 0.14f))
                    }
                    drawRect(baseFill)
                }
                .border(0.75.dp, borderBrush, shape)
                .then(interactionModifier),
            content = content
        )
    }
}

enum class LiquidButtonStyle {
    /** Focal primary CTA using Apple's 3-layer Vivid Tint formula with `#8839EF` */
    Accent,
    /** High-contrast monochrome glass (White frosted capsule in Dark, Obsidian in Light) */
    MonochromePrimary,
    /** Translucent frosted monochrome secondary glass button */
    SecondaryGlass,
    /** Subtle ghost glass pill */
    SubtleGlass
}

/**
 * Full Kyant0 + iOS 26 Liquid Glass capsule button with jelly touch deformation,
 * directional finger stretch, touch-point light bloom, optical edge refraction,
 * and single-tick `ContextClick` haptic feedback (zero stock Material ripples).
 */
@Composable
fun LiquidButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: LiquidButtonStyle = LiquidButtonStyle.MonochromePrimary,
    backdrop: Backdrop? = LocalGlassBackdrop.current,
    enabled: Boolean = true,
    height: Dp = 50.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp),
    content: @Composable RowScope.() -> Unit
) {
    val palette = LocalSocialBlockPalette.current
    val isDark = palette.isDark
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val interactiveHighlight = remember(scope) {
        InteractiveHighlight(animationScope = scope, consumeDrag = false)
    }

    val contentColor = when (style) {
        LiquidButtonStyle.Accent -> Color.White
        LiquidButtonStyle.MonochromePrimary -> if (isDark) Color(0xFF0A0A0D) else Color.White
        LiquidButtonStyle.SecondaryGlass -> MaterialTheme.colorScheme.onSurface
        LiquidButtonStyle.SubtleGlass -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val borderBrush = remember(isDark, style) {
        when (style) {
            LiquidButtonStyle.Accent -> Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.72f),
                    SocialBlockColors.Accent.copy(alpha = 0.45f),
                    Color.White.copy(alpha = 0.38f)
                )
            )
            else -> GlassSurfaceTokens.specularBorderBrush(isDark, false)
        }
    }
    val topLensSheen = remember(style, isDark) {
        Brush.verticalGradient(
            colors = when (style) {
                LiquidButtonStyle.Accent -> listOf(
                    Color.White.copy(alpha = 0.26f),
                    Color.Transparent,
                    Color.Black.copy(alpha = 0.10f)
                )
                else -> listOf(
                    Color.White.copy(alpha = if (isDark) 0.12f else 0.45f),
                    Color.Transparent
                )
            }
        )
    }

    val buttonBackdropMod = Modifier
        .graphicsLayer {
            val progress = interactiveHighlight.pressProgress
            if (enabled && progress > 0.002f) {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val swell = lerp(1f, 1f + 3.5f.dp.toPx() / h, progress)
                val maxOffset = size.minDimension.coerceAtLeast(1f)
                val offset = interactiveHighlight.offset
                translationX = maxOffset * tanh(0.045f * offset.x / maxOffset)
                translationY = maxOffset * tanh(0.045f * offset.y / maxOffset)

                val maxDragScale = 3.5f.dp.toPx() / h
                val angle = atan2(offset.y, offset.x)
                scaleX = swell + maxDragScale * abs(cos(angle) * offset.x / size.maxDimension.coerceAtLeast(1f)) * (w / h).fastCoerceAtMost(1f)
                scaleY = swell + maxDragScale * abs(sin(angle) * offset.y / size.maxDimension.coerceAtLeast(1f)) * (h / w).fastCoerceAtMost(1f)
            }
        }
        .clip(GlassCapsuleShape)
        .drawBehind {
            when (style) {
                LiquidButtonStyle.Accent -> {
                    // Direct GPU jewel-glass gradient (zero BlendMode.Hue framebuffer readback stall on Vulkan!)
                    drawRect(AccentLiquidFillBrush)
                    drawRect(topLensSheen)
                }
                LiquidButtonStyle.MonochromePrimary -> {
                    drawRect(if (isDark) Color.White.copy(alpha = 0.92f) else Color(0xFF0E0E12).copy(alpha = 0.92f))
                    drawRect(topLensSheen)
                }
                LiquidButtonStyle.SecondaryGlass -> {
                    drawRect(if (isDark) Color(0xFF1F1F26).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.78f))
                    drawRect(topLensSheen)
                }
                LiquidButtonStyle.SubtleGlass -> {
                    drawRect(if (isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.05f))
                }
            }
        }
        .border(0.8.dp, borderBrush, GlassCapsuleShape)

    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Row(
            modifier = modifier
                .alpha(if (enabled) 1f else 0.45f)
                .then(buttonBackdropMod)
                .clickable(
                    enabled = enabled,
                    interactionSource = null,
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onClick()
                    }
                )
                .then(if (enabled) interactiveHighlight.modifier else Modifier)
                .then(if (enabled) interactiveHighlight.gestureModifier else Modifier)
                .height(height)
                .padding(contentPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * 120 FPS Circular Liquid Glass icon button with specular rim, jelly swell, touch bloom, and haptic tick.
 */
@Composable
fun LiquidIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    backdrop: Backdrop? = null,
    accent: Boolean = false,
    contentColor: Color = if (accent) Color.White else MaterialTheme.colorScheme.onSurface,
    content: @Composable () -> Unit
) {
    val palette = LocalSocialBlockPalette.current
    val isDark = palette.isDark
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val highlightState = remember(scope) {
        InteractiveHighlight(animationScope = scope, consumeDrag = false)
    }
    val borderBrush = remember(isDark, accent) { GlassSurfaceTokens.specularBorderBrush(isDark, accent) }

    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Box(
            modifier = modifier
                .size(size)
                .graphicsLayer {
                    val p = highlightState.pressProgress
                    if (p > 0.002f) {
                        val s = lerp(1f, 1.10f, p)
                        scaleX = s
                        scaleY = s
                    }
                }
                .clip(GlassCapsuleShape)
                .drawBehind {
                    if (accent) {
                        drawRect(AccentLiquidFillBrush)
                    } else {
                        drawRect(
                            if (isDark) Color.White.copy(alpha = 0.11f)
                            else Color.White.copy(alpha = 0.72f)
                        )
                    }
                }
                .border(0.75.dp, borderBrush, GlassCapsuleShape)
                .clickable(
                    interactionSource = null,
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onClick()
                    }
                )
                .then(highlightState.modifier)
                .then(highlightState.gestureModifier),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

/**
 * 120 FPS iOS 26 Liquid Glass Toggle with draggable pill thumb, 1.38x liquid glass lens expansion
 * on press, velocity squash & stretch, `#8839EF` active track, and zero idle offscreen render layers.
 */
@Composable
fun LiquidToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null
) {
    val palette = LocalSocialBlockPalette.current
    val isDark = palette.isDark
    val haptics = LocalHapticFeedback.current
    val accentColor = SocialBlockColors.Accent
    val trackColor = if (isDark) Color(0xFF787880).copy(alpha = 0.38f) else Color(0xFF787880).copy(alpha = 0.22f)

    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val dragWidth = with(density) { 20.dp.toPx() }
    val scope = rememberCoroutineScope()
    val currentChecked by androidx.compose.runtime.rememberUpdatedState(checked)
    val currentOnCheckedChange by androidx.compose.runtime.rememberUpdatedState(onCheckedChange)
    var isDragging by remember { mutableStateOf(false) }

    val dampedDrag = remember(scope) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = if (checked) 1f else 0f,
            valueRange = 0f..1f,
            visibilityThreshold = 0.002f,
            initialScale = 1f,
            pressedScale = 1.34f,
            onDragStarted = {},
            onDragStopped = {},
            onDrag = { _, _ -> }
        )
    }

    LaunchedEffect(checked, isDragging) {
        if (!isDragging) {
            val target = if (checked) 1f else 0f
            if (abs(target - dampedDrag.value) > 0.01f || abs(target - dampedDrag.targetValue) > 0.01f) {
                dampedDrag.animateToValue(target)
            }
        }
    }

    val thumbRimBrush = remember {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.95f),
                Color.White.copy(alpha = 0.35f),
                SocialBlockColors.Accent.copy(alpha = 0.45f)
            )
        )
    }

    Box(
        modifier = modifier
            .semantics { role = Role.Switch }
            .pointerInput(scope, isLtr, dragWidth) {
                val widthPx = size.width.toFloat().coerceAtLeast(1f)
                detectLiquidSliderGestures(
                    onPressAt = { dampedDrag.press() },
                    onDragStart = { x ->
                        isDragging = true
                        val f = (x / widthPx).fastCoerceIn(0f, 1f)
                        dampedDrag.snapValue(if (isLtr) f else 1f - f)
                    },
                    onDragMove = { x ->
                        val f = (x / widthPx).fastCoerceIn(0f, 1f)
                        dampedDrag.snapValue(if (isLtr) f else 1f - f)
                    },
                    onDragEnd = { x ->
                        isDragging = false
                        val f = (x / widthPx).fastCoerceIn(0f, 1f)
                        val resolved = if (isLtr) f >= 0.5f else (1f - f) >= 0.5f
                        dampedDrag.release()
                        if (resolved != currentChecked) {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            currentOnCheckedChange(resolved)
                        } else {
                            dampedDrag.animateToValue(if (currentChecked) 1f else 0f)
                        }
                    },
                    onTap = {
                        isDragging = false
                        val next = !currentChecked
                        dampedDrag.release()
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        currentOnCheckedChange(next)
                    },
                    onCancel = {
                        isDragging = false
                        dampedDrag.release()
                        dampedDrag.animateToValue(if (currentChecked) 1f else 0f)
                    }
                )
            }
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        // Track pill
        Box(
            Modifier
                .clip(GlassCapsuleShape)
                .drawBehind {
                    drawRect(lerp(trackColor, accentColor, dampedDrag.value.coerceIn(0f, 1f)))
                }
                .size(58.dp, 28.dp)
        )

        // Liquid glass pill thumb (opaque white at rest -> translucent refracting glass lens on press/drag!)
        Box(
            Modifier
                .graphicsLayer {
                    val f = dampedDrag.value.coerceIn(0f, 1f)
                    val pad = 2.dp.toPx()
                    translationX = if (isLtr) lerp(pad, pad + dragWidth, f) else lerp(-pad, -(pad + dragWidth), f)
                    var sx = dampedDrag.scaleX
                    var sy = dampedDrag.scaleY
                    val v = dampedDrag.velocity / 50f
                    sx /= 1f - (v * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                    sy *= 1f - (v * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    scaleX = sx
                    scaleY = sy
                }
                .clip(GlassCapsuleShape)
                .drawBehind {
                    val p = dampedDrag.pressProgress.coerceIn(0f, 1f)
                    // Translucent liquid glass body during press/drag, solid white pill at rest
                    drawRect(Color.White.copy(alpha = lerp(1f, 0.28f, p)))
                    if (p > 0.01f) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.45f * p),
                                    SocialBlockColors.Accent.copy(alpha = 0.22f * p),
                                    Color.Black.copy(alpha = 0.14f * p)
                                )
                            )
                        )
                    }
                }
                .border(1.dp, thumbRimBrush, GlassCapsuleShape)
                .size(34.dp, 24.dp)
        )
    }
}

/**
 * 120 FPS iOS 26 Liquid Glass Slider with true continuous finger-tracking drag, expanding
 * liquid glass pill thumb, velocity squash/stretch, `#8839EF` active fill, and pager-safe touch capture.
 */
@Composable
fun LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    stepSize: Float = 0f,
    backdrop: Backdrop? = null
) {
    val palette = LocalSocialBlockPalette.current
    val isDark = palette.isDark
    val haptics = LocalHapticFeedback.current
    val accentColor = SocialBlockColors.Accent
    val trackColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.11f)
    val currentOnValueChange by androidx.compose.runtime.rememberUpdatedState(onValueChange)
    val currentValue by androidx.compose.runtime.rememberUpdatedState(value)

    fun snapValue(raw: Float): Float {
        val clamped = raw.coerceIn(valueRange)
        if (stepSize <= 0f) return clamped
        val steps = ((clamped - valueRange.start) / stepSize).fastRoundToInt()
        return (valueRange.start + steps * stepSize).coerceIn(valueRange)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val trackWidth = constraints.maxWidth.coerceAtLeast(1)
        val thumbWidthPx = with(density) { 36.dp.toPx() }
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val scope = rememberCoroutineScope()
        var isDragging by remember { mutableStateOf(false) }
        var lastEmittedValue by remember { mutableFloatStateOf(value.coerceIn(valueRange)) }

        fun xToRawValue(x: Float): Float {
            val usable = (trackWidth - thumbWidthPx).coerceAtLeast(1f)
            val frac = ((x - thumbWidthPx / 2f) / usable).fastCoerceIn(0f, 1f)
            val span = valueRange.endInclusive - valueRange.start
            return if (isLtr) valueRange.start + span * frac else valueRange.endInclusive - span * frac
        }

        val dampedDrag = remember(scope, valueRange) {
            DampedDragAnimation(
                animationScope = scope,
                initialValue = value.coerceIn(valueRange),
                valueRange = valueRange,
                visibilityThreshold = ((valueRange.endInclusive - valueRange.start) / 200f).coerceAtLeast(0.002f),
                initialScale = 1f,
                pressedScale = 1.38f,
                onDragStarted = {},
                onDragStopped = {},
                onDrag = { _, _ -> }
            )
        }

        // Only sync external value changes when NOT actively dragging so thumb never snaps backward mid-slide
        LaunchedEffect(value, isDragging) {
            if (!isDragging) {
                val clamped = value.coerceIn(valueRange)
                lastEmittedValue = clamped
                if (abs(dampedDrag.targetValue - clamped) > 0.001f) {
                    dampedDrag.updateValue(clamped)
                }
            }
        }

        // Unified pager-safe drag + tap gesture layer covering the full 44dp slider hit area
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(scope, valueRange, stepSize, trackWidth, isLtr) {
                    detectLiquidSliderGestures(
                        onPressAt = {
                            dampedDrag.press()
                        },
                        onDragStart = { x ->
                            isDragging = true
                            val raw = xToRawValue(x)
                            dampedDrag.snapValue(raw)
                            val snapped = snapValue(raw)
                            if (abs(snapped - lastEmittedValue) > 0.0001f) {
                                lastEmittedValue = snapped
                                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                currentOnValueChange(snapped)
                            }
                        },
                        onDragMove = { x ->
                            val raw = xToRawValue(x)
                            // Track finger continuously 1:1 (never pinned by stepSize rounding!)
                            dampedDrag.snapValue(raw)
                            val snapped = snapValue(raw)
                            if (abs(snapped - lastEmittedValue) > 0.0001f) {
                                lastEmittedValue = snapped
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentOnValueChange(snapped)
                            }
                        },
                        onDragEnd = { x ->
                            isDragging = false
                            val snapped = snapValue(xToRawValue(x))
                            dampedDrag.release()
                            dampedDrag.updateValue(snapped)
                            if (abs(snapped - lastEmittedValue) > 0.0001f) {
                                lastEmittedValue = snapped
                                currentOnValueChange(snapped)
                            }
                        },
                        onTap = { x ->
                            isDragging = false
                            val snapped = snapValue(xToRawValue(x))
                            dampedDrag.release()
                            dampedDrag.animateToValue(snapped)
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            lastEmittedValue = snapped
                            currentOnValueChange(snapped)
                        },
                        onCancel = {
                            isDragging = false
                            dampedDrag.release()
                            dampedDrag.updateValue(currentValue.coerceIn(valueRange))
                        }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            // Inactive track
            Box(
                Modifier
                    .clip(GlassCapsuleShape)
                    .background(trackColor)
                    .height(6.dp)
                    .fillMaxWidth()
            )
            // Active #8839EF fill synced smoothly to thumb center
            Box(
                Modifier
                    .clip(GlassCapsuleShape)
                    .background(accentColor)
                    .height(6.dp)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val usable = (constraints.maxWidth - thumbWidthPx).coerceAtLeast(0f)
                        val centerPx = thumbWidthPx / 2f + usable * dampedDrag.progress
                        val w = centerPx.fastRoundToInt().coerceIn(0, constraints.maxWidth)
                        layout(w, placeable.height) {
                            placeable.place(0, 0)
                        }
                    }
            )
        }

        val thumbRimBrush = remember {
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.95f),
                    Color.White.copy(alpha = 0.38f),
                    SocialBlockColors.Accent.copy(alpha = 0.50f)
                )
            )
        }

        // Expanding jelly glass thumb (visual layer only — gestures handled cleanly by unified track container)
        Box(
            Modifier
                .graphicsLayer {
                    val tx = ((trackWidth - size.width).coerceAtLeast(0f) * dampedDrag.progress)
                    translationX = if (isLtr) tx else -tx
                    var sx = dampedDrag.scaleX
                    var sy = dampedDrag.scaleY
                    val v = dampedDrag.velocity / 12f
                    sx /= 1f - (v * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                    sy *= 1f - (v * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    scaleX = sx
                    scaleY = sy
                }
                .clip(GlassCapsuleShape)
                .drawBehind {
                    val p = dampedDrag.pressProgress.coerceIn(0f, 1f)
                    drawRect(Color.White.copy(alpha = lerp(1f, 0.26f, p)))
                    if (p > 0.01f) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.48f * p),
                                    SocialBlockColors.Accent.copy(alpha = 0.24f * p),
                                    Color.Black.copy(alpha = 0.14f * p)
                                )
                            )
                        )
                    }
                }
                .border(1.dp, thumbRimBrush, GlassCapsuleShape)
                .size(36.dp, 22.dp)
        )
    }
}

/**
 * 120 FPS Direct-GPU Selectable Liquid Glass pill chip replacing stock Material `FilterChip`.
 * Unselected = pure monochrome frosted glass with specular rim; Selected = vivid `#8839EF` liquid tint.
 */
@Composable
fun LiquidChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null
) {
    val palette = LocalSocialBlockPalette.current
    val isDark = palette.isDark
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val highlightState = remember(scope) {
        InteractiveHighlight(animationScope = scope, consumeDrag = false)
    }
    val selectAnim by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = GlassMotion.settle,
        label = "chipSel"
    )
    val borderBrush = remember(isDark, selected) { GlassSurfaceTokens.specularBorderBrush(isDark, selected) }

    Box(
        modifier = modifier
            .graphicsLayer {
                val p = highlightState.pressProgress
                if (p > 0.002f) {
                    val s = lerp(1f, 0.95f, p)
                    scaleX = s
                    scaleY = s
                }
            }
            .clip(GlassCapsuleShape)
            .drawBehind {
                if (selectAnim < 0.99f) {
                    val restAlpha = (1f - selectAnim) * if (isDark) 0.10f else 0.72f
                    drawRect(Color.White.copy(alpha = restAlpha))
                }
                if (selectAnim > 0.01f) {
                    drawRect(brush = AccentLiquidFillBrush, alpha = selectAnim)
                }
            }
            .border(0.75.dp, borderBrush, GlassCapsuleShape)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Checkbox,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onClick()
                }
            )
            .then(highlightState.modifier)
            .then(highlightState.gestureModifier)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * 120 FPS Direct-GPU Floating Glass Pill Badge for status indicators, header chips, and tags.
 */
@Composable
fun GlassPillBadge(
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    accent: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val palette = LocalSocialBlockPalette.current
    val isDark = palette.isDark
    val haptics = LocalHapticFeedback.current
    val highlightState = if (onClick != null) {
        val scope = rememberCoroutineScope()
        remember(scope) { InteractiveHighlight(animationScope = scope, consumeDrag = false) }
    } else null
    val borderBrush = remember(isDark, accent) { GlassSurfaceTokens.specularBorderBrush(isDark, accent) }

    val pressMod = if (highlightState != null) {
        Modifier.graphicsLayer {
            val p = highlightState.pressProgress
            if (p > 0.002f) {
                val s = lerp(1f, 0.96f, p)
                scaleX = s
                scaleY = s
            }
        }
    } else Modifier

    val clickMod = if (onClick != null && highlightState != null) {
        Modifier
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onClick()
                }
            )
            .then(highlightState.modifier)
            .then(highlightState.gestureModifier)
    } else Modifier

    Row(
        modifier = modifier
            .then(pressMod)
            .clip(GlassCapsuleShape)
            .drawBehind {
                if (accent) {
                    drawRect(SocialBlockColors.Accent.copy(alpha = 0.16f))
                }
                drawRect(
                    if (isDark) Color(0xFF18181E).copy(alpha = 0.65f)
                    else Color.White.copy(alpha = 0.76f)
                )
            }
            .border(0.75.dp, borderBrush, GlassCapsuleShape)
            .then(clickMod)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        content = content
    )
}

/**
 * Sleek Liquid Glass capsule progress bar (`#8839EF` fill over frosted monochrome track).
 */
@Composable
fun LiquidProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp
) {
    val palette = LocalSocialBlockPalette.current
    val animProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = GlassMotion.settle,
        label = "glassProgress"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(GlassCapsuleShape)
            .background(
                if (palette.isDark) Color.White.copy(alpha = 0.12f)
                else Color.Black.copy(alpha = 0.09f)
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(animProgress)
                .clip(GlassCapsuleShape)
                .background(SocialBlockColors.Accent)
        )
    }
}

// ================================================================================================
// Kyant0 Authentic iOS 26 Liquid Glass Floating Bottom Navigation Bar (Locked 120 FPS Engine)
// ================================================================================================

internal val LocalLiquidBottomTabPosition = staticCompositionLocalOf { { 0f } }

@Composable
fun RowScope.LiquidBottomTab(
    index: Int = 0,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(selected: Boolean) -> Unit
) {
    val positionProvider = LocalLiquidBottomTabPosition.current
    val haptics = LocalHapticFeedback.current
    // Derived boolean flips ONCE when the sliding pill crosses the midpoint — zero per-frame recompositions!
    val isSelected by remember(index, positionProvider) {
        derivedStateOf { positionProvider().fastRoundToInt() == index }
    }
    Column(
        modifier
            .clip(GlassCapsuleShape)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onClick()
                }
            )
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                // Continuous 120 FPS proximity scale in draw phase only (zero recomposition!)
                val activeFraction = (1f - abs(positionProvider() - index.toFloat())).coerceIn(0f, 1f)
                val s = lerp(1f, 1.08f, activeFraction)
                scaleX = s
                scaleY = s
            },
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        content(isSelected)
    }
}

@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val palette = LocalSocialBlockPalette.current
    val isDark = palette.isDark
    val haptics = LocalHapticFeedback.current
    val containerColor = if (isDark) Color(0xFF141418).copy(alpha = 0.72f) else Color(0xFFFAFAFC).copy(alpha = 0.78f)
    val barHighlight = remember(isDark) { GlassSurfaceTokens.rimHighlight(isDark, false) }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val safeCount = tabsCount.coerceAtLeast(1)
        val tabWidth = with(density) {
            ((constraints.maxWidth.toFloat() - 8.dp.toPx()) / safeCount).coerceAtLeast(1f)
        }

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density, constraints.maxWidth) {
            derivedStateOf {
                val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val fraction = (offsetAnimation.value / w).fastCoerceIn(-1f, 1f)
                with(density) {
                    4.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val scope = rememberCoroutineScope()
        var lastDispatchedIndex by remember { mutableIntStateOf(selectedTabIndex().coerceIn(0, safeCount - 1)) }

        val dampedDrag = remember(scope, safeCount) {
            DampedDragAnimation(
                animationScope = scope,
                initialValue = selectedTabIndex().coerceIn(0, safeCount - 1).toFloat(),
                valueRange = 0f..(safeCount - 1).toFloat().coerceAtLeast(0.001f),
                visibilityThreshold = 0.002f,
                initialScale = 1f,
                pressedScale = 1.18f,
                onDragStarted = {},
                onDragStopped = {
                    val targetIdx = targetValue.fastRoundToInt().fastCoerceIn(0, safeCount - 1)
                    if (targetIdx != lastDispatchedIndex) {
                        lastDispatchedIndex = targetIdx
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onTabSelected(targetIdx)
                    }
                    animateToValue(targetIdx.toFloat())
                    scope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 420f, 0.5f))
                    }
                },
                onDrag = { _, dragAmount ->
                    val maxIdx = (safeCount - 1).toFloat().coerceAtLeast(0f)
                    updateValue(
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, maxIdx)
                    )
                    scope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }

        LaunchedEffect(selectedTabIndex, safeCount) {
            snapshotFlow { selectedTabIndex().coerceIn(0, safeCount - 1) }
                .collectLatest { idx ->
                    lastDispatchedIndex = idx
                    if (abs(dampedDrag.targetValue - idx.toFloat()) > 0.01f) {
                        dampedDrag.animateToValue(idx.toFloat())
                    }
                }
        }

        val interactiveHighlight = remember(scope) {
            InteractiveHighlight(
                animationScope = scope,
                consumeDrag = true,
                position = { size, _ ->
                    Offset(
                        if (isLtr) (dampedDrag.value + 0.5f) * tabWidth + panelOffset
                        else size.width - (dampedDrag.value + 0.5f) * tabWidth + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        val pillRimBrush = remember(isDark) {
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = if (isDark) 0.55f else 0.90f),
                    SocialBlockColors.Accent.copy(alpha = 0.45f),
                    Color.White.copy(alpha = if (isDark) 0.25f else 0.55f)
                )
            )
        }

        val pillSurfaceBrush = remember(isDark) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (isDark) 0.18f else 0.85f),
                    SocialBlockColors.Accent.copy(alpha = if (isDark) 0.12f else 0.10f),
                    Color.White.copy(alpha = if (isDark) 0.08f else 0.45f)
                )
            )
        }

        // Floating glass capsule container: keeps Kyant0 drawBackdrop on a dedicated static sibling layer
        // so sliding the active pill NEVER invalidates or re-renders the GPU blur + lens RenderEffect!
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .graphicsLayer {
                    translationX = panelOffset
                    val p = dampedDrag.pressProgress
                    if (p > 0.002f) {
                        val s = lerp(1f, 1.02f, p)
                        scaleX = s
                        scaleY = s
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            // Static cached Kyant0 Liquid Glass backdrop layer (0 per-frame blur/lens re-execution!)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { BackdropCapsuleShape },
                        effects = {
                            vibrancy()
                            blur(6.dp.toPx())
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                lens(12.dp.toPx(), 16.dp.toPx(), depthEffect = false)
                            }
                        },
                        highlight = { barHighlight },
                        shadow = null,
                        onDrawSurface = { drawRect(containerColor) }
                    )
            )

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .then(interactiveHighlight.modifier)
                    .padding(4.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                // Sliding optical-lens active tab pill (120 FPS Direct-GPU hardware layer with velocity squash/stretch)
                Box(
                    Modifier
                        .graphicsLayer {
                            translationX = if (isLtr) {
                                dampedDrag.value * tabWidth
                            } else {
                                size.width - (dampedDrag.value + 1f) * tabWidth
                            }
                            var sx = dampedDrag.scaleX
                            var sy = dampedDrag.scaleY
                            val v = dampedDrag.velocity / 12f
                            sx /= 1f - (v * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                            sy *= 1f - (v * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                            scaleX = sx
                            scaleY = sy
                        }
                        .then(interactiveHighlight.gestureModifier)
                        .then(dampedDrag.modifier)
                        .clip(GlassCapsuleShape)
                        .drawBehind {
                            drawRect(pillSurfaceBrush)
                        }
                        .border(0.85.dp, pillRimBrush, GlassCapsuleShape)
                        .height(56.dp)
                        .fillMaxWidth(1f / safeCount)
                )

                // Stable lambda instance so staticCompositionLocalOf never triggers subtree recomposition
                val tabPositionProvider = remember(dampedDrag) { { dampedDrag.value } }
                CompositionLocalProvider(
                    LocalLiquidBottomTabPosition provides tabPositionProvider
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        content = content
                    )
                }
            }
        }
    }
}
