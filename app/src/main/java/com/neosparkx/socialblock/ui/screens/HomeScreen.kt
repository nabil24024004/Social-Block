package com.neosparkx.socialblock.ui.screens

import com.neosparkx.socialblock.i18n.AppI18n

import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.neosparkx.socialblock.R
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.data.PlayStoreUpdateChecker
import com.neosparkx.socialblock.data.PlayUpdateState
import com.neosparkx.socialblock.data.ScheduleCalculator
import com.neosparkx.socialblock.data.ScreenTimeSnapshot
import com.neosparkx.socialblock.data.ScreenTimeTracker
import com.neosparkx.socialblock.data.SleepPhase
import com.neosparkx.socialblock.model.AccountMode
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.model.ThemeMode
import com.neosparkx.socialblock.ui.adaptive.AdaptiveTwoPaneSection
import com.neosparkx.socialblock.ui.adaptive.LocalAdaptiveWindowInfo
import com.neosparkx.socialblock.ui.glass.GlassMotion
import com.neosparkx.socialblock.ui.glass.GlassPillBadge
import com.neosparkx.socialblock.ui.glass.LiquidButton
import com.neosparkx.socialblock.ui.glass.LiquidButtonStyle
import com.neosparkx.socialblock.ui.glass.LiquidGlassCard
import com.neosparkx.socialblock.ui.glass.LiquidIconButton
import com.neosparkx.socialblock.ui.theme.SocialBlockColors
import java.time.LocalDateTime
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    settings: AppSettingsState,
    screenTime: ScreenTimeSnapshot,
    todayBlocks: Int,
    lifetimeBlocks: Int,
    completedFocusMinutes: Int,
    completedSleepNights: Int,
    vpnActive: Boolean,
    onOpenPlatform: (Platform) -> Unit,
    onOpenPlatformRules: (Platform) -> Unit,
    onReorderPlatforms: (List<Platform>) -> Unit,
    onReorderingDragActive: (Boolean) -> Unit = {},
    onOpenUsageAccess: () -> Unit,
    onQuickStartFocus: (Int) -> Unit,
    onNavigateToBlocking: () -> Unit,
    onNavigateToSleep: () -> Unit,
    onExitKidModeRequest: () -> Unit,
    onToggleTheme: (ThemeMode) -> Unit = {}
) {
    val todaySec = screenTime.todayTotalSeconds
    val goalMinutes = settings.dailyGoalMinutes.coerceAtLeast(10)
    val goalSec = goalMinutes * 60
    val rawProgress = (todaySec.toFloat() / goalSec.toFloat()).coerceAtLeast(0f)
    val clampedRing = rawProgress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clampedRing,
        animationSpec = GlassMotion.morph,
        label = "goalRing"
    )
    val overGoal = todaySec > goalSec
    val remainingSec = (goalSec - todaySec).coerceAtLeast(0)
    val overSec = (todaySec - goalSec).coerceAtLeast(0)
    val pctLabel = when {
        todaySec <= 0 -> "0%"
        rawProgress < 0.01f -> "<1%"
        else -> "${(rawProgress * 100f).toInt()}%"
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(settings.focusUntilMillis) {
        nowMs = System.currentTimeMillis()
        while (settings.focusUntilMillis > nowMs) {
            delay(15_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val focusActive = settings.isFocusActive(nowMs)
    val focusRemMin = if (focusActive) ((settings.focusUntilMillis - nowMs) / 60_000L).toInt().coerceAtLeast(1) else 0
    val sleepEval = remember(
        settings.sleepEnabled,
        settings.sleepSchedule,
        settings.sleepWindDownMinutes,
        settings.sleepMorningLockEnabled,
        settings.sleepMorningLockMinutes
    ) {
        ScheduleCalculator.evaluateSleep(
            now = LocalDateTime.now(),
            sleepEnabled = settings.sleepEnabled,
            perDaySchedule = settings.sleepSchedule,
            windDownMinutes = settings.sleepWindDownMinutes,
            morningLockEnabled = settings.sleepMorningLockEnabled,
            morningLockMinutes = settings.sleepMorningLockMinutes
        )
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val updateState by PlayStoreUpdateChecker.state.collectAsState()
    val updateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { _ ->
        PlayStoreUpdateChecker.checkForUpdates(context, isManual = false)
    }

    val orderedPlatforms = remember(settings.cleanSocialOrder) {
        Platform.normalizeOrder(settings.cleanSocialOrder)
    }
    val canReorderCleanApps = settings.accountMode != AccountMode.KID
    var draggedPlatform by remember { mutableStateOf<Platform?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var lastDragEndUptimeMs by remember { mutableLongStateOf(0L) }
    val tileWidthsPx = remember { mutableMapOf<Platform, Int>() }
    val tileHeightsPx = remember { mutableMapOf<Platform, Int>() }
    val cleanAppsRowState = rememberLazyListState()
    val latestOrderedPlatforms by rememberUpdatedState(orderedPlatforms)
    val latestOnReorderPlatforms by rememberUpdatedState(onReorderPlatforms)
    val latestOnReorderingDragActive by rememberUpdatedState(onReorderingDragActive)

    LaunchedEffect(canReorderCleanApps) {
        if (!canReorderCleanApps && draggedPlatform != null) {
            draggedPlatform = null
            dragOffsetX = 0f
            dragOffsetY = 0f
            latestOnReorderingDragActive(false)
        }
    }

    // Keep slot #1 visible when the user promotes a new first app from the Apps tab
    LaunchedEffect(orderedPlatforms.firstOrNull()) {
        if (draggedPlatform == null && cleanAppsRowState.firstVisibleItemIndex <= 1) {
            cleanAppsRowState.scrollToItem(0)
        }
    }

    DisposableEffect(Unit) {
        onDispose { latestOnReorderingDragActive(false) }
    }

    val adaptive = LocalAdaptiveWindowInfo.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = adaptive.screenContentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Row
        item {
            val isDarkLogo = com.neosparkx.socialblock.ui.theme.LocalSocialBlockPalette.current.isDark
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
                ) {
                    Image(
                        painter = painterResource(
                            if (isDarkLogo) R.drawable.sociallite_logo_dark else R.drawable.sociallite_logo
                        ),
                        contentDescription = "SocialBlock",
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "SocialBlock",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when (settings.accountMode) {
                                AccountMode.KID -> AppI18n.tr("Family Kid Mode Active")
                                AccountMode.PARENT -> AppI18n.tr("Parent Shield • Offline")
                                AccountMode.PERSONAL -> AppI18n.tr("Focus Shield • Offline")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiquidIconButton(
                        onClick = { onToggleTheme(if (isDarkLogo) ThemeMode.LIGHT else ThemeMode.DARK) },
                        size = 34.dp
                    ) {
                        Icon(
                            imageVector = if (isDarkLogo) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = AppI18n.tr(if (isDarkLogo) "Light" else "Dark"),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    if (settings.accountMode == AccountMode.KID) {
                        GlassPillBadge(
                            accent = true,
                            onClick = onExitKidModeRequest
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = SocialBlockColors.Accent, modifier = Modifier.size(14.dp))
                            Text(AppI18n.tr("Parent Unlock"), style = MaterialTheme.typography.labelSmall, color = SocialBlockColors.Accent, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        val shieldOn = vpnActive || focusActive
                        GlassPillBadge(accent = shieldOn) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (shieldOn) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (focusActive) AppI18n.tr("Focus ${focusRemMin}m") else if (vpnActive) AppI18n.tr("DNS Shield On") else AppI18n.tr("Ready"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = if (shieldOn) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Automatic Play Store Update Banner (shown only when a newer build is detected)
        if (updateState is PlayUpdateState.UpdateAvailable || updateState is PlayUpdateState.ReadyToInstall) {
            item {
                val ready = updateState is PlayUpdateState.ReadyToInstall
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 24.dp,
                    accentRim = true,
                    tint = SocialBlockColors.Accent
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = SocialBlockColors.Accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (ready) AppI18n.tr("Update Ready") else AppI18n.tr("Update Available"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (ready) AppI18n.tr("Restart SocialBlock to install") else AppI18n.tr("A newer version is live on Google Play"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        LiquidButton(
                            onClick = { PlayStoreUpdateChecker.launchUpdateFlow(context, updateLauncher) },
                            style = LiquidButtonStyle.Accent,
                            height = 38.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp)
                        ) {
                            Text(
                                text = if (ready) AppI18n.tr("Install") else AppI18n.tr("Update"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Adaptive Primary Dashboard (2-Column on Tablets & Unfolded Foldables, Single Stack on Phones)
        item {
            AdaptiveTwoPaneSection(
                leftWeight = 1.08f,
                rightWeight = 0.92f,
                left = {
                    // Daily Goal Hero Ring Card (Elevated Liquid Glass — Native + Clean WebView combined)
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 28.dp,
                        elevated = true,
                        accentRim = overGoal
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = AppI18n.tr("TODAY'S SOCIAL BUDGET"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        letterSpacing = 1.sp
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text(
                                            text = ScreenTimeTracker.formatDurationCompact(todaySec),
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = " / ${ScreenTimeTracker.formatDurationCompact(goalSec)}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(bottom = 3.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = if (overGoal) {
                                            AppI18n.tr("${ScreenTimeTracker.formatDurationCompact(overSec)} over your daily goal — start Focus to reset.")
                                        } else {
                                            AppI18n.tr("${ScreenTimeTracker.formatDurationCompact(remainingSec)} remaining inside your calm daily goal.")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (overGoal) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Spacer(Modifier.width(14.dp))

                                Box(
                                    modifier = Modifier.size(98.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val ringTrack = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val strokePx = 10.dp.toPx()
                                        val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
                                        val inset = strokePx / 2f
                                        val arcSize = androidx.compose.ui.geometry.Size(
                                            size.width - strokePx,
                                            size.height - strokePx
                                        )
                                        val topLeft = Offset(inset, inset)
                                        drawArc(
                                            color = ringTrack,
                                            startAngle = 0f,
                                            sweepAngle = 360f,
                                            useCenter = false,
                                            topLeft = topLeft,
                                            size = arcSize,
                                            style = stroke
                                        )
                                        if (animatedProgress > 0.002f) {
                                            val sweep = (360f * animatedProgress).coerceAtLeast(6f)
                                            drawArc(
                                                color = SocialBlockColors.Accent,
                                                startAngle = -90f,
                                                sweepAngle = sweep,
                                                useCenter = false,
                                                topLeft = topLeft,
                                                size = arcSize,
                                                style = stroke
                                            )
                                            val rad = Math.toRadians((-90f + sweep).toDouble())
                                            val radius = arcSize.width / 2f
                                            val tip = Offset(
                                                x = size.width / 2f + (radius * cos(rad)).toFloat(),
                                                y = size.height / 2f + (radius * sin(rad)).toFloat()
                                            )
                                            drawCircle(
                                                color = Color.White.copy(alpha = 0.72f),
                                                radius = 2.2.dp.toPx(),
                                                center = tip
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = pctLabel,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (overGoal) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = AppI18n.tr(if (overGoal) "over" else "used"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (!screenTime.usageAccessGranted) {
                                Spacer(Modifier.height(14.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                Spacer(Modifier.height(12.dp))
                                GlassPillBadge(
                                    accent = true,
                                    onClick = onOpenUsageAccess
                                ) {
                                    Text(
                                        text = AppI18n.tr("Enable Usage Access to track native apps"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SocialBlockColors.Accent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            } else if (screenTime.todayByPlatform.isNotEmpty()) {
                                Spacer(Modifier.height(14.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                Spacer(Modifier.height(12.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    screenTime.todayByPlatform.take(3).forEach { entry ->
                                        GlassPillBadge {
                                            Text(
                                                text = entry.platform.displayName.substringBefore(" "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = ScreenTimeTracker.formatDurationCompact(entry.totalSeconds),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    if (screenTime.todayByPlatform.size > 3) {
                                        GlassPillBadge {
                                            Text(
                                                text = AppI18n.tr("+${screenTime.todayByPlatform.size - 3} more"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Quick Launch Sanitized Web Apps (4x2 Grid on Tablets/Foldables, Horizontal Dock on Phones)
                    // Modern Hold-and-Drag Reordering (no separate mode or buttons needed)
                    val isDraggingAnyTile = draggedPlatform != null
                    LaunchedEffect(draggedPlatform, adaptive.useTwoPaneLayout) {
                        val active = draggedPlatform ?: return@LaunchedEffect
                        if (adaptive.useTwoPaneLayout) return@LaunchedEffect
                        val edgeZonePx = with(density) { 56.dp.toPx() }
                        val maxStepPerFrame = with(density) { 10.dp.toPx() }
                        val spacingPx = with(density) { 12.dp.toPx() }
                        val defaultTileWidthPx = with(density) { 106.dp.toPx() }
                        while (draggedPlatform == active) {
                            val info = cleanAppsRowState.layoutInfo
                            val item = info.visibleItemsInfo.firstOrNull { it.key == active.key }
                            if (item != null) {
                                val visualStart = item.offset + dragOffsetX
                                val visualEnd = visualStart + item.size
                                val scrollDelta = when {
                                    visualEnd > info.viewportEndOffset - edgeZonePx && cleanAppsRowState.canScrollForward -> {
                                        val ratio = ((visualEnd - (info.viewportEndOffset - edgeZonePx)) / edgeZonePx)
                                            .coerceIn(0.25f, 1.5f)
                                        maxStepPerFrame * ratio
                                    }
                                    visualStart < info.viewportStartOffset + edgeZonePx && cleanAppsRowState.canScrollBackward -> {
                                        val ratio = (((info.viewportStartOffset + edgeZonePx) - visualStart) / edgeZonePx)
                                            .coerceIn(0.25f, 1.5f)
                                        -maxStepPerFrame * ratio
                                    }
                                    else -> 0f
                                }
                                if (scrollDelta != 0f) {
                                    val consumed = cleanAppsRowState.scrollBy(scrollDelta)
                                    if (consumed != 0f) {
                                        dragOffsetX += consumed
                                        var curList = latestOrderedPlatforms
                                        var curIdx = curList.indexOf(active)
                                        val stepPx = ((tileWidthsPx[active]?.toFloat() ?: defaultTileWidthPx) + spacingPx)
                                            .coerceAtLeast(1f)
                                        while (dragOffsetX > stepPx * 0.52f && curIdx in 0 until curList.lastIndex) {
                                            val firstIdx = cleanAppsRowState.firstVisibleItemIndex
                                            val firstOff = cleanAppsRowState.firstVisibleItemScrollOffset
                                            curList = Platform.moveInOrder(curList, curIdx, curIdx + 1)
                                            latestOnReorderPlatforms(curList)
                                            if (curIdx == 0) cleanAppsRowState.requestScrollToItem(firstIdx, firstOff)
                                            dragOffsetX -= stepPx
                                            curIdx += 1
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        while (dragOffsetX < -stepPx * 0.52f && curIdx > 0) {
                                            val firstIdx = cleanAppsRowState.firstVisibleItemIndex
                                            val firstOff = cleanAppsRowState.firstVisibleItemScrollOffset
                                            curList = Platform.moveInOrder(curList, curIdx, curIdx - 1)
                                            latestOnReorderPlatforms(curList)
                                            if (curIdx - 1 == 0) cleanAppsRowState.requestScrollToItem(firstIdx, firstOff)
                                            dragOffsetX += stepPx
                                            curIdx -= 1
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            }
                            delay(16L)
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = AppI18n.tr("Clean Social Apps"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (canReorderCleanApps) {
                                    Text(
                                        text = if (isDraggingAnyTile) AppI18n.tr("Drop to place • Syncs with Apps") else AppI18n.tr("Hold & drag to reorder"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isDraggingAnyTile) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (isDraggingAnyTile) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            }
                            Text(
                                text = AppI18n.tr("No Reels • No Shorts"),
                                style = MaterialTheme.typography.labelSmall,
                                color = SocialBlockColors.Accent,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        val safeOpenPlatform: (Platform) -> Unit = { p ->
                            if (draggedPlatform == null && SystemClock.uptimeMillis() - lastDragEndUptimeMs > 280L) {
                                onOpenPlatform(p)
                            }
                        }
                        if (adaptive.useTwoPaneLayout) {
                            val gridSpacingPx = with(density) { 10.dp.toPx() }
                            val defaultCellWidthPx = with(density) { 120.dp.toPx() }
                            val defaultCellHeightPx = with(density) { 106.dp.toPx() }
                            Spacer(Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                orderedPlatforms.chunked(4).forEach { rowPlatforms ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rowPlatforms.forEach { platform ->
                                            val isDragged = draggedPlatform == platform
                                            val tileScale by animateFloatAsState(
                                                targetValue = if (isDragged) 1.07f else 1f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMediumLow
                                                ),
                                                label = "homeGridDragScale"
                                            )
                                            val tileAlpha by animateFloatAsState(
                                                targetValue = if (isDraggingAnyTile && !isDragged) 0.76f else 1f,
                                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                                label = "homeGridDragAlpha"
                                            )
                                            val holdDragModifier = if (canReorderCleanApps) {
                                                Modifier.pointerInput(platform, canReorderCleanApps) {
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
                                                            val stepX = ((tileWidthsPx[platform]?.toFloat() ?: defaultCellWidthPx) + gridSpacingPx).coerceAtLeast(1f)
                                                            val stepY = ((tileHeightsPx[platform]?.toFloat() ?: defaultCellHeightPx) + gridSpacingPx).coerceAtLeast(1f)
                                                            while (dragOffsetX > stepX * 0.55f && curIdx in 0 until curList.lastIndex) {
                                                                curList = Platform.moveInOrder(curList, curIdx, curIdx + 1)
                                                                latestOnReorderPlatforms(curList)
                                                                dragOffsetX -= stepX
                                                                curIdx += 1
                                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                            while (dragOffsetX < -stepX * 0.55f && curIdx > 0) {
                                                                curList = Platform.moveInOrder(curList, curIdx, curIdx - 1)
                                                                latestOnReorderPlatforms(curList)
                                                                dragOffsetX += stepX
                                                                curIdx -= 1
                                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                            while (dragOffsetY > stepY * 0.55f && curIdx + 4 <= curList.lastIndex) {
                                                                curList = Platform.moveInOrder(curList, curIdx, curIdx + 4)
                                                                latestOnReorderPlatforms(curList)
                                                                dragOffsetY -= stepY
                                                                curIdx += 4
                                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                            while (dragOffsetY < -stepY * 0.55f && curIdx - 4 >= 0) {
                                                                curList = Platform.moveInOrder(curList, curIdx, curIdx - 4)
                                                                latestOnReorderPlatforms(curList)
                                                                dragOffsetY += stepY
                                                                curIdx -= 4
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

                                            CleanAppTile(
                                                platform = platform,
                                                settings = settings,
                                                isDragged = isDragged,
                                                onOpenPlatform = safeOpenPlatform,
                                                onOpenPlatformRules = onOpenPlatformRules,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .zIndex(if (isDragged) 20f else 0f)
                                                    .onGloballyPositioned {
                                                        tileWidthsPx[platform] = it.size.width
                                                        tileHeightsPx[platform] = it.size.height
                                                    }
                                                    .then(holdDragModifier)
                                                    .graphicsLayer {
                                                        alpha = tileAlpha
                                                        scaleX = tileScale
                                                        scaleY = tileScale
                                                        if (isDragged) {
                                                            translationX = dragOffsetX
                                                            translationY = dragOffsetY
                                                            shadowElevation = 18.dp.toPx()
                                                            shape = RoundedCornerShape(24.dp)
                                                        }
                                                    }
                                            )
                                        }
                                        repeat(4 - rowPlatforms.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        } else {
                            val spacingPx = with(density) { 12.dp.toPx() }
                            val defaultTileWidthPx = with(density) { 106.dp.toPx() }
                            LazyRow(
                                state = cleanAppsRowState,
                                userScrollEnabled = draggedPlatform == null,
                                contentPadding = PaddingValues(vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(orderedPlatforms, key = { _, p -> p.key }) { _, platform ->
                                    val isDragged = draggedPlatform == platform
                                    val tileScale by animateFloatAsState(
                                        targetValue = if (isDragged) 1.07f else 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        ),
                                        label = "homeRowDragScale"
                                    )
                                    val tileAlpha by animateFloatAsState(
                                        targetValue = if (isDraggingAnyTile && !isDragged) 0.76f else 1f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        label = "homeRowDragAlpha"
                                    )
                                    val holdDragModifier = if (canReorderCleanApps) {
                                        Modifier.pointerInput(platform, canReorderCleanApps) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    draggedPlatform = platform
                                                    dragOffsetX = 0f
                                                    latestOnReorderingDragActive(true)
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetX += dragAmount.x
                                                    var curList = latestOrderedPlatforms
                                                    var curIdx = curList.indexOf(platform)
                                                    val stepPx = ((tileWidthsPx[platform]?.toFloat() ?: defaultTileWidthPx) + spacingPx)
                                                        .coerceAtLeast(1f)
                                                    while (dragOffsetX > stepPx * 0.52f && curIdx in 0 until curList.lastIndex) {
                                                        val firstIdx = cleanAppsRowState.firstVisibleItemIndex
                                                        val firstOff = cleanAppsRowState.firstVisibleItemScrollOffset
                                                        curList = Platform.moveInOrder(curList, curIdx, curIdx + 1)
                                                        latestOnReorderPlatforms(curList)
                                                        if (curIdx == 0) cleanAppsRowState.requestScrollToItem(firstIdx, firstOff)
                                                        dragOffsetX -= stepPx
                                                        curIdx += 1
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                    while (dragOffsetX < -stepPx * 0.52f && curIdx > 0) {
                                                        val firstIdx = cleanAppsRowState.firstVisibleItemIndex
                                                        val firstOff = cleanAppsRowState.firstVisibleItemScrollOffset
                                                        curList = Platform.moveInOrder(curList, curIdx, curIdx - 1)
                                                        latestOnReorderPlatforms(curList)
                                                        if (curIdx - 1 == 0) cleanAppsRowState.requestScrollToItem(firstIdx, firstOff)
                                                        dragOffsetX += stepPx
                                                        curIdx -= 1
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                },
                                                onDragEnd = {
                                                    lastDragEndUptimeMs = SystemClock.uptimeMillis()
                                                    draggedPlatform = null
                                                    dragOffsetX = 0f
                                                    latestOnReorderingDragActive(false)
                                                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                                },
                                                onDragCancel = {
                                                    lastDragEndUptimeMs = SystemClock.uptimeMillis()
                                                    draggedPlatform = null
                                                    dragOffsetX = 0f
                                                    latestOnReorderingDragActive(false)
                                                }
                                            )
                                        }
                                    } else Modifier

                                    CleanAppTile(
                                        platform = platform,
                                        settings = settings,
                                        isDragged = isDragged,
                                        onOpenPlatform = safeOpenPlatform,
                                        onOpenPlatformRules = onOpenPlatformRules,
                                        modifier = Modifier
                                            .width(106.dp)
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
                                            .onGloballyPositioned { tileWidthsPx[platform] = it.size.width }
                                            .then(holdDragModifier)
                                            .graphicsLayer {
                                                alpha = tileAlpha
                                                scaleX = tileScale
                                                scaleY = tileScale
                                                if (isDragged) {
                                                    translationX = dragOffsetX
                                                    shadowElevation = 18.dp.toPx()
                                                    shape = RoundedCornerShape(24.dp)
                                                }
                                            }
                                    )
                                }
                            }
                        }
                    }
                },
                right = {
                    // Live Shield Status Cards (2-column Liquid Glass Tiles)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricTile(
                            modifier = Modifier.weight(1f),
                            label = AppI18n.tr("Blocked Today"),
                            value = "$todayBlocks",
                            accent = SocialBlockColors.Accent,
                            subtitle = AppI18n.tr("$lifetimeBlocks lifetime")
                        )
                        MetricTile(
                            modifier = Modifier.weight(1f),
                            label = AppI18n.tr("Focus Logged"),
                            value = if (completedFocusMinutes >= 60) "${completedFocusMinutes / 60}h ${completedFocusMinutes % 60}m" else "${completedFocusMinutes}m",
                            accent = MaterialTheme.colorScheme.onSurface,
                            subtitle = AppI18n.tr("$completedSleepNights sleep nights")
                        )
                    }

                    // Quick Actions (hidden in Kid Mode)
                    if (settings.accountMode != AccountMode.KID) {
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 26.dp,
                            accentRim = focusActive
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.Bolt,
                                                contentDescription = null,
                                                tint = if (focusActive) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = if (focusActive) AppI18n.tr("Focus Shield Active") else AppI18n.tr("Instant Focus Sprint"),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = if (focusActive) AppI18n.tr("${focusRemMin}m left blocking native social apps") else AppI18n.tr("Block distracting apps for 25 minutes"),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    LiquidButton(
                                        onClick = { if (focusActive) onNavigateToBlocking() else onQuickStartFocus(25) },
                                        style = LiquidButtonStyle.Accent,
                                        height = 46.dp,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = if (focusActive) AppI18n.tr("Manage Session") else AppI18n.tr("Start 25m Sprint"),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    LiquidButton(
                                        onClick = onNavigateToBlocking,
                                        style = LiquidButtonStyle.SecondaryGlass,
                                        height = 46.dp
                                    ) {
                                        Text(
                                            text = AppI18n.tr("All Shields"),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Sleep Snapshot Card
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 24.dp,
                        onClick = onNavigateToSleep
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = when (sleepEval.phase) {
                                            SleepPhase.SLEEP_LOCKED -> AppI18n.tr("Sleep Lock Active")
                                            SleepPhase.WIND_DOWN -> AppI18n.tr("Wind-Down Window")
                                            SleepPhase.MORNING_LOCK -> AppI18n.tr("Morning Lock Active")
                                            SleepPhase.AWAKE -> if (settings.sleepEnabled) AppI18n.tr("Sleep Schedule Armed") else AppI18n.tr("Sleep Lock Off")
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val win = sleepEval.activeWindow
                                    Text(
                                        text = if (settings.sleepEnabled && win != null) {
                                            "${ScheduleCalculator.formatMinutesOfDay(win.bedtimeMinutes)} → ${ScheduleCalculator.formatMinutesOfDay(win.wakeMinutes)}"
                                        } else {
                                            AppI18n.tr("Protect nights from late-night scrolling")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = if (settings.sleepEnabled) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun CleanAppTile(
    platform: Platform,
    settings: AppSettingsState,
    isDragged: Boolean,
    onOpenPlatform: (Platform) -> Unit,
    onOpenPlatformRules: (Platform) -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassCard(
        modifier = modifier,
        cornerRadius = 24.dp,
        elevated = isDragged,
        accentRim = isDragged,
        onClick = { onOpenPlatform(platform) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Image(
                    painter = painterResource(
                        if (settings.useClassicIcons) platform.classicIconRes else platform.paintedIconRes
                    ),
                    contentDescription = platform.displayName,
                    modifier = Modifier
                        .size(52.dp)
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(14.dp))
                )
                if (settings.accountMode != AccountMode.KID && !isDragged) {
                    LiquidIconButton(
                        onClick = { onOpenPlatformRules(platform) },
                        size = 24.dp,
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = AppI18n.tr("Rules"),
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = platform.displayName.substringBefore(" "),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isDragged) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun MetricTile(
    modifier: Modifier,
    label: String,
    value: String,
    accent: Color,
    subtitle: String
) {
    LiquidGlassCard(
        modifier = modifier,
        cornerRadius = 24.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
