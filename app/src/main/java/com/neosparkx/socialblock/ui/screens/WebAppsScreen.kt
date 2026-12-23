package com.neosparkx.socialblock.ui.screens

import com.neosparkx.socialblock.i18n.AppI18n

import android.os.SystemClock
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.model.AccountMode
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.ui.adaptive.LocalAdaptiveWindowInfo
import com.neosparkx.socialblock.ui.glass.GlassPillBadge
import com.neosparkx.socialblock.ui.glass.LiquidGlassCard
import com.neosparkx.socialblock.ui.glass.LiquidIconButton
import com.neosparkx.socialblock.ui.glass.LiquidSlider
import com.neosparkx.socialblock.ui.glass.LiquidToggle
import com.neosparkx.socialblock.ui.theme.SocialBlockColors
import kotlinx.coroutines.delay

@Composable
fun WebAppsScreen(
    settings: AppSettingsState,
    onOpenPlatform: (Platform) -> Unit,
    onOpenPlatformRules: (Platform) -> Unit,
    onReorderPlatforms: (List<Platform>) -> Unit,
    onReorderingDragActive: (Boolean) -> Unit = {},
    onToggleWebDarkMode: (Boolean) -> Unit,
    onToggleClassicIcons: (Boolean) -> Unit,
    onUpdateShortFormAllowance: (Int) -> Unit
) {
    val adaptive = LocalAdaptiveWindowInfo.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current

    val orderedPlatforms = remember(settings.cleanSocialOrder) {
        Platform.normalizeOrder(settings.cleanSocialOrder)
    }
    val canReorder = settings.accountMode != AccountMode.KID
    var draggedPlatform by remember { mutableStateOf<Platform?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var lastDragEndUptimeMs by remember { mutableLongStateOf(0L) }
    val rowHeightsPx = remember { mutableMapOf<Platform, Int>() }
    val rowWidthsPx = remember { mutableMapOf<Platform, Int>() }
    val listState = rememberLazyListState()
    val latestOrderedPlatforms by rememberUpdatedState(orderedPlatforms)
    val latestOnReorderPlatforms by rememberUpdatedState(onReorderPlatforms)
    val latestOnReorderingDragActive by rememberUpdatedState(onReorderingDragActive)

    LaunchedEffect(canReorder) {
        if (!canReorder && draggedPlatform != null) {
            draggedPlatform = null
            dragOffsetX = 0f
            dragOffsetY = 0f
            latestOnReorderingDragActive(false)
        }
    }

    DisposableEffect(Unit) {
        onDispose { latestOnReorderingDragActive(false) }
    }

    // Smooth viewport edge auto-scroll while holding and dragging on single-column phones
    LaunchedEffect(draggedPlatform, adaptive.useTwoPaneLayout) {
        val active = draggedPlatform ?: return@LaunchedEffect
        if (adaptive.useTwoPaneLayout) return@LaunchedEffect
        val edgeZonePx = with(density) { 80.dp.toPx() }
        val maxStepPerFrame = with(density) { 10.dp.toPx() }
        val spacingPx = with(density) { 12.dp.toPx() }
        val defaultRowHeightPx = with(density) { 86.dp.toPx() }
        while (draggedPlatform == active) {
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.key == active.key }
            if (item != null) {
                val visualStart = item.offset + dragOffsetY
                val visualEnd = visualStart + item.size
                val scrollDelta = when {
                    visualEnd > info.viewportEndOffset - edgeZonePx && listState.canScrollForward -> {
                        val ratio = ((visualEnd - (info.viewportEndOffset - edgeZonePx)) / edgeZonePx)
                            .coerceIn(0.25f, 1.5f)
                        maxStepPerFrame * ratio
                    }
                    visualStart < info.viewportStartOffset + edgeZonePx && listState.canScrollBackward -> {
                        val ratio = (((info.viewportStartOffset + edgeZonePx) - visualStart) / edgeZonePx)
                            .coerceIn(0.25f, 1.5f)
                        -maxStepPerFrame * ratio
                    }
                    else -> 0f
                }
                if (scrollDelta != 0f) {
                    val consumed = listState.scrollBy(scrollDelta)
                    if (consumed != 0f) {
                        dragOffsetY += consumed
                        var curList = latestOrderedPlatforms
                        var curIdx = curList.indexOf(active)
                        val stepPx = ((rowHeightsPx[active]?.toFloat() ?: defaultRowHeightPx) + spacingPx)
                            .coerceAtLeast(1f)
                        while (dragOffsetY > stepPx * 0.52f && curIdx in 0 until curList.lastIndex) {
                            val firstIdx = listState.firstVisibleItemIndex
                            val firstOff = listState.firstVisibleItemScrollOffset
                            curList = Platform.moveInOrder(curList, curIdx, curIdx + 1)
                            latestOnReorderPlatforms(curList)
                            if (curIdx <= 1) listState.requestScrollToItem(firstIdx, firstOff)
                            dragOffsetY -= stepPx
                            curIdx += 1
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        while (dragOffsetY < -stepPx * 0.52f && curIdx > 0) {
                            val firstIdx = listState.firstVisibleItemIndex
                            val firstOff = listState.firstVisibleItemScrollOffset
                            curList = Platform.moveInOrder(curList, curIdx, curIdx - 1)
                            latestOnReorderPlatforms(curList)
                            if (curIdx <= 1) listState.requestScrollToItem(firstIdx, firstOff)
                            dragOffsetY += stepPx
                            curIdx -= 1
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
            }
            delay(16L)
        }
    }

    val isDraggingAny = draggedPlatform != null
    val safeOpenPlatform: (Platform) -> Unit = { p ->
        if (draggedPlatform == null && SystemClock.uptimeMillis() - lastDragEndUptimeMs > 280L) {
            onOpenPlatform(p)
        }
    }

    LazyColumn(
        state = listState,
        userScrollEnabled = !isDraggingAny,
        modifier = Modifier.fillMaxSize(),
        contentPadding = adaptive.screenContentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Column {
                Text(
                    text = AppI18n.tr("Sanitized Web Apps"),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        isDraggingAny -> AppI18n.tr("Dragging app — drop anywhere to place. Syncs with Home.")
                        canReorder -> AppI18n.tr("Use your favorite platforms without Reels, Shorts, ads, or traps. Hold & drag any card to reorder.")
                        else -> AppI18n.tr("Use your favorite platforms without Reels, Shorts, Spotlight, ads, or infinite algorithmic traps.")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isDraggingAny) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (isDraggingAny) FontWeight.Medium else FontWeight.Normal
                )
            }
        }

        if (adaptive.useTwoPaneLayout) {
            val colSpacingPx = with(density) { 14.dp.toPx() }
            val rowSpacingPx = with(density) { 12.dp.toPx() }
            val defaultRowHeightPx = with(density) { 86.dp.toPx() }
            val defaultRowWidthPx = with(density) { 360.dp.toPx() }
            val rows = orderedPlatforms.chunked(2)
            items(rows, key = { pair -> pair.joinToString("_") { it.key } }) { pair ->
                val rowHasDragged = pair.any { it == draggedPlatform }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (rowHasDragged) 20f else 0f),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    pair.forEach { platform ->
                        val isDragged = draggedPlatform == platform
                        val cardScale by animateFloatAsState(
                            targetValue = if (isDragged) 1.035f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "webGridDragScale"
                        )
                        val cardAlpha by animateFloatAsState(
                            targetValue = if (isDraggingAny && !isDragged) 0.78f else 1f,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "webGridDragAlpha"
                        )
                        val holdDragModifier = if (canReorder) {
                            Modifier.pointerInput(platform, canReorder) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggedPlatform = platform
                                        dragOffsetX = 0f
                                        dragOffsetY = 0f
                                        latestOnReorderingDragActive(true)
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetX += dragAmount.x
                                        dragOffsetY += dragAmount.y
                                        var curList = latestOrderedPlatforms
                                        var curIdx = curList.indexOf(platform)
                                        val stepX = ((rowWidthsPx[platform]?.toFloat() ?: defaultRowWidthPx) + colSpacingPx).coerceAtLeast(1f)
                                        val stepY = ((rowHeightsPx[platform]?.toFloat() ?: defaultRowHeightPx) + rowSpacingPx).coerceAtLeast(1f)
                                        while (dragOffsetX > stepX * 0.52f && curIdx in 0 until curList.lastIndex) {
                                            curList = Platform.moveInOrder(curList, curIdx, curIdx + 1)
                                            latestOnReorderPlatforms(curList)
                                            dragOffsetX -= stepX
                                            curIdx += 1
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        while (dragOffsetX < -stepX * 0.52f && curIdx > 0) {
                                            curList = Platform.moveInOrder(curList, curIdx, curIdx - 1)
                                            latestOnReorderPlatforms(curList)
                                            dragOffsetX += stepX
                                            curIdx -= 1
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        while (dragOffsetY > stepY * 0.52f && curIdx + 2 <= curList.lastIndex) {
                                            curList = Platform.moveInOrder(curList, curIdx, curIdx + 2)
                                            latestOnReorderPlatforms(curList)
                                            dragOffsetY -= stepY
                                            curIdx += 2
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        while (dragOffsetY < -stepY * 0.52f && curIdx - 2 >= 0) {
                                            curList = Platform.moveInOrder(curList, curIdx, curIdx - 2)
                                            latestOnReorderPlatforms(curList)
                                            dragOffsetY += stepY
                                            curIdx -= 2
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    },
                                    onDragEnd = {
                                        lastDragEndUptimeMs = SystemClock.uptimeMillis()
                                        draggedPlatform = null
                                        dragOffsetX = 0f
                                        dragOffsetY = 0f
                                        latestOnReorderingDragActive(false)
                                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    },
                                    onDragCancel = {
                                        lastDragEndUptimeMs = SystemClock.uptimeMillis()
                                        draggedPlatform = null
                                        dragOffsetX = 0f
                                        dragOffsetY = 0f
                                        latestOnReorderingDragActive(false)
                                    }
                                )
                            }
                        } else Modifier

                        WebAppPlatformCard(
                            platform = platform,
                            settings = settings,
                            isDragged = isDragged,
                            onOpenPlatform = safeOpenPlatform,
                            onOpenPlatformRules = onOpenPlatformRules,
                            modifier = Modifier
                                .weight(1f)
                                .zIndex(if (isDragged) 20f else 0f)
                                .onGloballyPositioned {
                                    rowWidthsPx[platform] = it.size.width
                                    rowHeightsPx[platform] = it.size.height
                                }
                                .then(holdDragModifier)
                                .graphicsLayer {
                                    alpha = cardAlpha
                                    scaleX = cardScale
                                    scaleY = cardScale
                                    if (isDragged) {
                                        translationX = dragOffsetX
                                        translationY = dragOffsetY
                                        shadowElevation = 20.dp.toPx()
                                        shape = RoundedCornerShape(24.dp)
                                    }
                                }
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            val spacingPx = with(density) { 12.dp.toPx() }
            val defaultRowHeightPx = with(density) { 86.dp.toPx() }
            itemsIndexed(orderedPlatforms, key = { _, p -> p.key }) { _, platform ->
                val isDragged = draggedPlatform == platform
                val cardScale by animateFloatAsState(
                    targetValue = if (isDragged) 1.035f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "webListDragScale"
                )
                val cardAlpha by animateFloatAsState(
                    targetValue = if (isDraggingAny && !isDragged) 0.78f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "webListDragAlpha"
                )
                val holdDragModifier = if (canReorder) {
                    Modifier.pointerInput(platform, canReorder) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                draggedPlatform = platform
                                dragOffsetY = 0f
                                latestOnReorderingDragActive(true)
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragOffsetY += dragAmount.y
                                var curList = latestOrderedPlatforms
                                var curIdx = curList.indexOf(platform)
                                val stepPx = ((rowHeightsPx[platform]?.toFloat() ?: defaultRowHeightPx) + spacingPx)
                                    .coerceAtLeast(1f)
                                while (dragOffsetY > stepPx * 0.52f && curIdx in 0 until curList.lastIndex) {
                                    val firstIdx = listState.firstVisibleItemIndex
                                    val firstOff = listState.firstVisibleItemScrollOffset
                                    curList = Platform.moveInOrder(curList, curIdx, curIdx + 1)
                                    latestOnReorderPlatforms(curList)
                                    if (curIdx <= 1) listState.requestScrollToItem(firstIdx, firstOff)
                                    dragOffsetY -= stepPx
                                    curIdx += 1
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                while (dragOffsetY < -stepPx * 0.52f && curIdx > 0) {
                                    val firstIdx = listState.firstVisibleItemIndex
                                    val firstOff = listState.firstVisibleItemScrollOffset
                                    curList = Platform.moveInOrder(curList, curIdx, curIdx - 1)
                                    latestOnReorderPlatforms(curList)
                                    if (curIdx <= 1) listState.requestScrollToItem(firstIdx, firstOff)
                                    dragOffsetY += stepPx
                                    curIdx -= 1
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = {
                                lastDragEndUptimeMs = SystemClock.uptimeMillis()
                                draggedPlatform = null
                                dragOffsetY = 0f
                                latestOnReorderingDragActive(false)
                                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            },
                            onDragCancel = {
                                lastDragEndUptimeMs = SystemClock.uptimeMillis()
                                draggedPlatform = null
                                dragOffsetY = 0f
                                latestOnReorderingDragActive(false)
                            }
                        )
                    }
                } else Modifier

                WebAppPlatformCard(
                    platform = platform,
                    settings = settings,
                    isDragged = isDragged,
                    onOpenPlatform = safeOpenPlatform,
                    onOpenPlatformRules = onOpenPlatformRules,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (!isDragged) {
                                Modifier.animateItem(
                                    placementSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            } else Modifier
                        )
                        .zIndex(if (isDragged) 20f else 0f)
                        .onGloballyPositioned { rowHeightsPx[platform] = it.size.height }
                        .then(holdDragModifier)
                        .graphicsLayer {
                            alpha = cardAlpha
                            scaleX = cardScale
                            scaleY = cardScale
                            if (isDragged) {
                                translationY = dragOffsetY
                                shadowElevation = 20.dp.toPx()
                                shape = RoundedCornerShape(24.dp)
                            }
                        }
                )
            }
        }

        // Global WebView Settings Card
        item(key = "webview_prefs") {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 26.dp
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = AppI18n.tr("WebView Engine Preferences"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(AppI18n.tr("Force Dark Mode in Web Apps"), style = MaterialTheme.typography.titleSmall)
                            Text(
                                AppI18n.tr("4-strategy CSS & algorithmic darkening"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LiquidToggle(checked = settings.webViewDarkMode, onCheckedChange = onToggleWebDarkMode)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(AppI18n.tr("Classic Icon Pack"), style = MaterialTheme.typography.titleSmall)
                            Text(
                                AppI18n.tr("Toggle between painted artwork & classic icons"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LiquidToggle(checked = settings.useClassicIcons, onCheckedChange = onToggleClassicIcons)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = if (settings.shortFormAllowanceMinutes == 0) {
                            AppI18n.tr("Daily Short-Form Allowance: Strictly Blocked (0m)")
                        } else {
                            AppI18n.tr("Daily Short-Form Allowance: ${settings.shortFormAllowanceMinutes} min / day")
                        },
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(6.dp))
                    LiquidSlider(
                        value = settings.shortFormAllowanceMinutes.toFloat(),
                        onValueChange = { onUpdateShortFormAllowance(it.toInt()) },
                        valueRange = 0f..30f,
                        stepSize = 5f
                    )
                }
            }
        }
    }
}

@Composable
private fun WebAppPlatformCard(
    platform: Platform,
    settings: AppSettingsState,
    isDragged: Boolean,
    onOpenPlatform: (Platform) -> Unit,
    onOpenPlatformRules: (Platform) -> Unit,
    modifier: Modifier = Modifier
) {
    val summary = buildActiveRulesSummary(platform, settings)
    val nativeBlocked = platform.nativePackages.any { it in settings.blockedNativePackages }
    LiquidGlassCard(
        modifier = modifier,
        cornerRadius = 24.dp,
        elevated = isDragged,
        accentRim = isDragged,
        onClick = { onOpenPlatform(platform) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(
                    if (settings.useClassicIcons) platform.classicIconRes else platform.paintedIconRes
                ),
                contentDescription = platform.displayName,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = platform.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (nativeBlocked) {
                        GlassPillBadge(accent = true) {
                            Text(
                                text = AppI18n.tr("Native Blocked"),
                                style = MaterialTheme.typography.labelSmall,
                                color = SocialBlockColors.Accent,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            LiquidIconButton(
                onClick = { onOpenPlatformRules(platform) },
                size = 38.dp
            ) {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = AppI18n.tr("Configure ${platform.displayName}"),
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            LiquidIconButton(
                onClick = { onOpenPlatform(platform) },
                size = 38.dp,
                accent = false
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = AppI18n.tr("Open ${platform.displayName}"),
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

private fun buildActiveRulesSummary(platform: Platform, s: AppSettingsState): String {
    val r = s.webRules
    val tags = mutableListOf<String>()
    when (platform) {
        Platform.INSTAGRAM -> {
            if (r.igDmsOnly) tags += AppI18n.tr("DMs Only")
            if (r.igBlockReels) tags += AppI18n.tr("No Reels")
            if (r.igBlockExplore) tags += AppI18n.tr("No Explore")
            if (r.igBlockAds) tags += AppI18n.tr("No Ads")
            tags += AppI18n.tr("${s.igAccountSlots.size} Slot${if (s.igAccountSlots.size > 1) "s" else ""}")
        }
        Platform.YOUTUBE -> {
            if (r.ytBlockShorts) tags += AppI18n.tr("No Shorts")
            if (r.ytSearchOnly) tags += AppI18n.tr("Search Only")
            if (r.ytBackgroundPlay) tags += AppI18n.tr("Bg Audio")
            if (r.ytBlockAds) tags += AppI18n.tr("Ad Skip")
        }
        Platform.TIKTOK -> {
            if (r.ttDmsOnly) tags += AppI18n.tr("DMs Only")
            if (r.ttBlockLive) tags += AppI18n.tr("No Live")
            if (r.ttBlockShop) tags += AppI18n.tr("No Shop")
        }
        Platform.SNAPCHAT -> {
            if (r.snapBlockSpotlight) tags += AppI18n.tr("No Spotlight")
            if (r.snapBlockDiscover) tags += AppI18n.tr("No Discover")
            if (r.snapV3Enabled) tags += AppI18n.tr("Desktop Cam")
        }
        Platform.TWITTER -> {
            if (r.twBlockForYou) tags += AppI18n.tr("Following Only")
            if (r.twBlockTrending) tags += AppI18n.tr("No Trending")
            if (r.twGrayscale) tags += AppI18n.tr("Grayscale")
        }
        Platform.FACEBOOK -> {
            if (r.fbBlockReels) tags += AppI18n.tr("No Reels")
            if (r.fbDmsOnly) tags += AppI18n.tr("Messages Only")
            if (r.fbMarketplaceMode) tags += AppI18n.tr("Marketplace Only")
            if (r.fbBlockAds) tags += AppI18n.tr("No Ads")
            if (r.fbBlockSuggested) tags += AppI18n.tr("No Suggested")
        }
        Platform.LINKEDIN -> {
            if (r.liBlockNews) tags += AppI18n.tr("No News")
            if (r.liBlockGames) tags += AppI18n.tr("No Games")
            if (r.liBlockPromoted) tags += AppI18n.tr("No Promoted")
        }
        Platform.REDDIT -> {
            if (r.redditBlockPopular) tags += AppI18n.tr("No r/popular")
            if (r.redditBlockNews) tags += AppI18n.tr("No News")
        }
    }
    return tags.ifEmpty { listOf(AppI18n.tr("Standard clean browser")) }.joinToString(" • ")
}
