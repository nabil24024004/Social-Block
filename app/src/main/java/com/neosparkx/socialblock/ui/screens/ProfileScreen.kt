package com.neosparkx.socialblock.ui.screens

import com.neosparkx.socialblock.i18n.AppI18n

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Shop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.neosparkx.socialblock.BuildConfig
import com.neosparkx.socialblock.R
import com.neosparkx.socialblock.blocker.ServiceHealthChecker
import com.neosparkx.socialblock.blocker.ServiceHealthSnapshot
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.data.AwardEvaluator
import com.neosparkx.socialblock.data.PlayStoreUpdateChecker
import com.neosparkx.socialblock.data.PlayUpdateState
import com.neosparkx.socialblock.data.ScreenTimeSnapshot
import com.neosparkx.socialblock.data.ScreenTimeTracker
import com.neosparkx.socialblock.model.AccountMode
import com.neosparkx.socialblock.model.AwardProgress
import com.neosparkx.socialblock.model.ThemeMode
import com.neosparkx.socialblock.ui.adaptive.AdaptiveTwoPaneSection
import com.neosparkx.socialblock.ui.adaptive.LocalAdaptiveWindowInfo
import com.neosparkx.socialblock.ui.components.AccessibilityProminentDisclosureDialog
import com.neosparkx.socialblock.ui.components.DeviceSetupGuideProvider
import com.neosparkx.socialblock.ui.components.DeviceSetupGuideSheet
import com.neosparkx.socialblock.ui.components.GuidedPermissionCard
import com.neosparkx.socialblock.ui.components.GuidedVideoCtaBanner
import com.neosparkx.socialblock.ui.components.GuidedVideoFullscreenDialog
import com.neosparkx.socialblock.ui.components.PermissionGuideSheet
import com.neosparkx.socialblock.ui.components.ShieldPermissionItem
import com.neosparkx.socialblock.ui.glass.GlassPillBadge
import com.neosparkx.socialblock.ui.glass.LiquidButton
import com.neosparkx.socialblock.ui.glass.LiquidButtonStyle
import com.neosparkx.socialblock.ui.glass.LiquidChip
import com.neosparkx.socialblock.ui.glass.LiquidGlassCard
import com.neosparkx.socialblock.ui.glass.LiquidGlassSubCard
import com.neosparkx.socialblock.ui.glass.LiquidProgressBar
import com.neosparkx.socialblock.ui.glass.LiquidSlider
import com.neosparkx.socialblock.ui.glass.LiquidToggle
import com.neosparkx.socialblock.ui.theme.SocialBlockColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SUPPORTED_LOCALES = listOf(
    "" to "System",
    "en" to "English",
    "es" to "Español",
    "fr" to "Français",
    "de" to "Deutsch",
    "ar" to "العربية",
    "pt" to "Português",
    "it" to "Italiano",
    "ja" to "日本語"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    settings: AppSettingsState,
    screenTime: ScreenTimeSnapshot,
    awardProgress: AwardProgress,
    onUpdateSettings: ((AppSettingsState) -> AppSettingsState) -> Unit,
    onChangeLocale: (String) -> Unit,
    onReplayOnboarding: () -> Unit,
    onExitKidModeRequest: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var health by remember { mutableStateOf(ServiceHealthChecker.cachedSnapshot ?: ServiceHealthSnapshot.Empty) }
    var activeGuideItem by remember { mutableStateOf<ShieldPermissionItem?>(null) }
    var pendingDisclosureItem by remember { mutableStateOf<ShieldPermissionItem?>(null) }
    var pendingVideoSettingsItem by remember { mutableStateOf<ShieldPermissionItem?>(null) }
    var showAndroid12Guide by remember { mutableStateOf(false) }
    var showGuidedVideo by remember { mutableStateOf(false) }
    val evaluatedAwards = remember(awardProgress) { AwardEvaluator.evaluateAll(awardProgress) }
    val unlockedCount = evaluatedAwards.count { it.unlocked }
    val isKid = settings.accountMode == AccountMode.KID

    LaunchedEffect(Unit) {
        health = withContext(Dispatchers.IO) { ServiceHealthChecker.inspect(context) }
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    health = withContext(Dispatchers.IO) { ServiceHealthChecker.inspect(context) }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val adaptive = LocalAdaptiveWindowInfo.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = adaptive.screenContentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Profile Card
        item {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 26.dp,
                elevated = true
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        val isDarkLogo = com.neosparkx.socialblock.ui.theme.LocalSocialBlockPalette.current.isDark
                        Image(
                            painter = painterResource(
                                if (isDarkLogo) R.drawable.sociallite_logo_dark else R.drawable.sociallite_logo
                            ),
                            contentDescription = "SocialBlock",
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = AppI18n.tr("SocialBlock Offline"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = AppI18n.tr("All Pro & Family features unlocked • Zero telemetry"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (isKid) {
                        LiquidButton(
                            onClick = onExitKidModeRequest,
                            style = LiquidButtonStyle.SecondaryGlass,
                            height = 38.dp
                        ) {
                            Text(AppI18n.tr("Parent PIN"), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Adaptive 2-Column Analytics & Settings Layout on Tablets & Unfolded Foldables
        item {
            AdaptiveTwoPaneSection(
                leftWeight = 1.06f,
                rightWeight = 0.94f,
                left = {
                    // 14-Day Interactive Screen-Time Analytics, Platform Breakdown & 24-Hour Heatmap
                    ScreenTimeAnalyticsCard(
                        settings = settings,
                        screenTime = screenTime,
                        onOpenUsageAccess = { ServiceHealthChecker.openUsageAccessSettings(context) }
                    )

                    // 16 Local Awards Trophy Showcase
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = AppI18n.tr("Local Awards ($unlockedCount/${evaluatedAwards.size})"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    painter = painterResource(R.drawable.ic_laurel_leading),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(AppI18n.tr(" Offline Milestones "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Image(
                                    painter = painterResource(R.drawable.ic_laurel_trailing),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(evaluatedAwards, key = { it.def.id }) { item ->
                                LiquidGlassCard(
                                    modifier = Modifier.width(142.dp),
                                    cornerRadius = 22.dp,
                                    accentRim = item.unlocked
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        val isDarkAwardLogo = com.neosparkx.socialblock.ui.theme.LocalSocialBlockPalette.current.isDark
                                        Image(
                                            painter = painterResource(
                                                if (item.def.iconRes == R.drawable.sociallite_logo && isDarkAwardLogo) {
                                                    R.drawable.sociallite_logo_dark
                                                } else {
                                                    item.def.iconRes
                                                }
                                            ),
                                            contentDescription = AppI18n.tr(item.def.title),
                                            modifier = Modifier
                                                .size(64.dp)
                                                .then(
                                                    if (item.def.iconRes == R.drawable.sociallite_logo) {
                                                        Modifier.clip(RoundedCornerShape(16.dp))
                                                    } else Modifier
                                                )
                                                .alpha(if (item.unlocked) 1f else 0.35f)
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = AppI18n.tr(item.def.title),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = AppI18n.tr(item.def.subtitle),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        LiquidProgressBar(
                                            progress = item.progressFraction,
                                            height = 5.dp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Open Source (MIT License) + Developer Info & Play Store Auto-Update Checker
                    if (adaptive.useTwoPaneLayout) {
                        OpenSourceCard()
                        AboutAndDeveloperCard(
                            autoCheckUpdates = settings.autoCheckUpdates,
                            isKidMode = isKid,
                            onToggleAutoCheck = { enabled ->
                                onUpdateSettings { it.copy(autoCheckUpdates = enabled) }
                            }
                        )
                    }
                },
                right = {
                    // Service Health Checkup (hidden in Kid Mode)
                    if (!isKid) {
                        ServiceHealthCard(
                            health = health,
                            onRefresh = {
                                scope.launch {
                                    health = withContext(Dispatchers.IO) { ServiceHealthChecker.inspect(context) }
                                }
                            },
                            onSelectPermission = { selected ->
                                if (selected.requiresAccessibilityDisclosure && !selected.isGranted(health)) {
                                    pendingDisclosureItem = selected
                                } else {
                                    activeGuideItem = selected
                                }
                            },
                            onOpenAndroid12Guide = { showAndroid12Guide = true },
                            onOpenGuidedVideo = { showGuidedVideo = true }
                        )

                        // Preferences Card (Daily Goal, Theme, Locale, Family Mode, Replay Onboarding)
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 26.dp
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(AppI18n.tr("Preferences & Appearance"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(14.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(AppI18n.tr("Daily Social Goal"), style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        AppI18n.tr("${settings.dailyGoalMinutes} min"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = SocialBlockColors.Accent
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                LiquidSlider(
                                    value = settings.dailyGoalMinutes.toFloat(),
                                    onValueChange = { m -> onUpdateSettings { it.copy(dailyGoalMinutes = (m.toInt() / 5) * 5) } },
                                    valueRange = 15f..240f,
                                    stepSize = 5f
                                )

                                Spacer(Modifier.height(12.dp))
                                Text(
                                    AppI18n.tr("Theme"),
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ThemeMode.entries.forEach { mode ->
                                        LiquidChip(
                                            label = AppI18n.tr(mode.name.lowercase().replaceFirstChar { it.uppercase() }),
                                            selected = settings.themeMode == mode,
                                            onClick = { onUpdateSettings { it.copy(themeMode = mode) } }
                                        )
                                    }
                                }

                                Spacer(Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Text(AppI18n.tr("Parent / Family Mode Tab"), style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            AppI18n.tr("Show the PIN-protected Family controls tab"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    LiquidToggle(
                                        checked = settings.parentModeEnabled,
                                        onCheckedChange = { enabled ->
                                            onUpdateSettings {
                                                it.copy(
                                                    parentModeEnabled = enabled,
                                                    accountMode = if (enabled) AccountMode.PARENT else AccountMode.PERSONAL
                                                )
                                            }
                                        }
                                    )
                                }

                                Spacer(Modifier.height(16.dp))
                                Text(AppI18n.tr("Language (8 Locales)"), style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(8.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SUPPORTED_LOCALES.forEach { (code, label) ->
                                        LiquidChip(
                                            label = if (code.isEmpty()) AppI18n.tr(label) else label,
                                            selected = settings.appLocale == code,
                                            onClick = { onChangeLocale(code) }
                                        )
                                    }
                                }

                                Spacer(Modifier.height(18.dp))
                                LiquidButton(
                                    onClick = onReplayOnboarding,
                                    style = LiquidButtonStyle.SecondaryGlass,
                                    height = 48.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(AppI18n.tr("Replay Onboarding Walkthrough"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }

                    // On phones, Open Source & About/Developer stay at the bottom of the Settings page
                    if (!adaptive.useTwoPaneLayout) {
                        OpenSourceCard()
                        AboutAndDeveloperCard(
                            autoCheckUpdates = settings.autoCheckUpdates,
                            isKidMode = isKid,
                            onToggleAutoCheck = { enabled ->
                                onUpdateSettings { it.copy(autoCheckUpdates = enabled) }
                            }
                        )
                    }
                }
            )
        }
    }

    activeGuideItem?.let { item ->
        PermissionGuideSheet(
            item = item,
            granted = item.isGranted(health),
            context = context,
            onDismiss = { activeGuideItem = null }
        )
    }

    if (showAndroid12Guide) {
        DeviceSetupGuideSheet(
            context = context,
            onDismiss = { showAndroid12Guide = false }
        )
    }

    if (showGuidedVideo) {
        val initialVideoItem = ShieldPermissionItem.videoGuideItems
            .firstOrNull { !it.isGranted(health) }
            ?: ShieldPermissionItem.APP_BLOCKER
        GuidedVideoFullscreenDialog(
            initialItem = initialVideoItem,
            onDismiss = { showGuidedVideo = false },
            onOpenSettingsForItem = { selected ->
                if (selected.requiresAccessibilityDisclosure && !selected.isGranted(health)) {
                    pendingVideoSettingsItem = selected
                } else {
                    selected.launchSettings(context)
                }
            }
        )
    }

    pendingDisclosureItem?.let { item ->
        AccessibilityProminentDisclosureDialog(
            item = item,
            onDecline = { pendingDisclosureItem = null },
            onAgree = {
                pendingDisclosureItem = null
                activeGuideItem = item
            }
        )
    }

    pendingVideoSettingsItem?.let { item ->
        AccessibilityProminentDisclosureDialog(
            item = item,
            onDecline = { pendingVideoSettingsItem = null },
            onAgree = {
                pendingVideoSettingsItem = null
                item.launchSettings(context)
            }
        )
    }
}

@Composable
private fun ScreenTimeAnalyticsCard(
    settings: AppSettingsState,
    screenTime: ScreenTimeSnapshot,
    onOpenUsageAccess: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val days = screenTime.last14Days
    val barCount = days.size.coerceAtLeast(1)
    var selectedDayIndex by remember(barCount) { mutableIntStateOf((barCount - 1).coerceAtLeast(0)) }
    val safeSelectedIdx = selectedDayIndex.coerceIn(0, (barCount - 1).coerceAtLeast(0))
    val selectedDay = days.getOrNull(safeSelectedIdx)

    var manualWeekHeatmap by remember { mutableStateOf<Boolean?>(null) }
    val showWeekHeatmap = manualWeekHeatmap ?: (screenTime.todayHourlySeconds.isEmpty() && screenTime.weekHourlySeconds.isNotEmpty())
    var selectedHour by remember { mutableStateOf<Int?>(null) }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()) }
    val selectedDayLabel = remember(selectedDay, safeSelectedIdx, barCount) {
        if (selectedDay == null) {
            AppI18n.tr("Today")
        } else if (safeSelectedIdx == barCount - 1) {
            AppI18n.tr("Today")
        } else if (safeSelectedIdx == barCount - 2) {
            AppI18n.tr("Yesterday")
        } else {
            runCatching { LocalDate.parse(selectedDay.dateKey).format(dateFormatter) }.getOrDefault(selectedDay.dateKey)
        }
    }

    val goalSec = (settings.dailyGoalMinutes * 60).coerceAtLeast(60)
    val maxDaySec = days.maxOfOrNull { it.totalSeconds } ?: 0
    // Provide clean 25% vertical headroom above goal and peak day so the goal dashed line sits comfortably inside the plot
    val chartTopSec = maxOf((goalSec * 1.25f).toInt(), (maxDaySec * 1.18f).toInt(), 300)

    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVar = MaterialTheme.colorScheme.onSurfaceVariant
    val emptyBarColor = onSurface.copy(alpha = 0.13f)
    val normalBarColor = onSurface.copy(alpha = 0.50f)
    val overGoalBarColor = SocialBlockColors.Accent.copy(alpha = 0.72f)
    val baselineColor = onSurface.copy(alpha = 0.10f)

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 26.dp
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Header + Selected Day Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = AppI18n.tr("14-Day Screen-Time Trend"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (screenTime.usageAccessGranted) AppI18n.tr("Native social apps + clean WebViews") else AppI18n.tr("WebViews only • Grant Usage Access for native"),
                        style = MaterialTheme.typography.bodySmall,
                        color = onSurfaceVar
                    )
                }
                GlassPillBadge(accent = true) {
                    Text(
                        text = "$selectedDayLabel • ${ScreenTimeTracker.formatDurationCompact(selectedDay?.totalSeconds ?: 0)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = SocialBlockColors.Accent,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // 3 Summary Metric Sub-Cards (Today / 7-Day Avg / Goal)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScreenTimeStatMini(
                    modifier = Modifier.weight(1f),
                    label = AppI18n.tr("Today"),
                    value = ScreenTimeTracker.formatDurationCompact(screenTime.todayTotalSeconds),
                    accent = screenTime.todayTotalSeconds > goalSec
                )
                ScreenTimeStatMini(
                    modifier = Modifier.weight(1f),
                    label = AppI18n.tr("7-Day Avg"),
                    value = ScreenTimeTracker.formatDurationCompact(screenTime.averageDailySeconds),
                    accent = false
                )
                ScreenTimeStatMini(
                    modifier = Modifier.weight(1f),
                    label = AppI18n.tr("Daily Goal"),
                    value = ScreenTimeTracker.formatDurationCompact(goalSec),
                    accent = true
                )
            }

            Spacer(Modifier.height(14.dp))

            // Goal Line Legend Tag
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = AppI18n.tr("Tap any day to inspect"),
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurfaceVar
                )
                Text(
                    text = AppI18n.tr("Goal line: ${ScreenTimeTracker.formatDurationCompact(goalSec)}"),
                    style = MaterialTheme.typography.labelSmall,
                    color = SocialBlockColors.Accent,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(Modifier.height(8.dp))

            // Calendar-Aligned 14-Day Interactive Bar Chart (Oldest Left -> Today Right)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .pointerInput(barCount) {
                        detectTapGestures { offset ->
                            val idx = ((offset.x / size.width.coerceAtLeast(1)) * barCount)
                                .toInt()
                                .coerceIn(0, barCount - 1)
                            if (idx != selectedDayIndex) {
                                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                selectedDayIndex = idx
                            }
                        }
                    }
            ) {
                val gap = 6.dp.toPx()
                val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(6f)
                val bottomPad = 4.dp.toPx()
                val usableH = (size.height - bottomPad).coerceAtLeast(16f)

                // Subtle bottom baseline
                drawLine(
                    color = baselineColor,
                    start = Offset(0f, size.height - 1f),
                    end = Offset(size.width, size.height - 1f),
                    strokeWidth = 1.dp.toPx()
                )

                // Dashed goal threshold line with headroom
                val goalFrac = (goalSec.toFloat() / chartTopSec.toFloat()).coerceIn(0.08f, 0.92f)
                val goalY = usableH * (1f - goalFrac)
                drawLine(
                    color = SocialBlockColors.Accent.copy(alpha = 0.65f),
                    start = Offset(0f, goalY),
                    end = Offset(size.width, goalY),
                    strokeWidth = 1.25.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )

                val minZeroH = 4.dp.toPx()
                val minActiveH = 10.dp.toPx()

                for (i in 0 until barCount) {
                    val x = i * (barW + gap)
                    val sec = days.getOrNull(i)?.totalSeconds ?: 0
                    val isSelected = i == safeSelectedIdx
                    val isOver = sec > goalSec
                    val barH = if (sec <= 0) {
                        minZeroH
                    } else {
                        ((sec.toFloat() / chartTopSec.toFloat()) * usableH).coerceIn(minActiveH, usableH)
                    }
                    val topY = usableH - barH
                    val radius = CornerRadius(barW / 2f, barW / 2f)
                    val barCol = when {
                        isSelected && sec > 0 -> SocialBlockColors.Accent
                        isSelected -> SocialBlockColors.Accent.copy(alpha = 0.45f)
                        sec <= 0 -> emptyBarColor
                        isOver -> overGoalBarColor
                        else -> normalBarColor
                    }

                    drawRoundRect(
                        color = barCol,
                        topLeft = Offset(x, topY),
                        size = Size(barW, barH),
                        cornerRadius = radius
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Weekday initials aligned 1:1 under each of the 14 bars (Today on far right!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                days.forEachIndexed { idx, day ->
                    val letter = remember(day.dateKey, idx, barCount) {
                        if (idx == barCount - 1) "T"
                        else runCatching {
                            LocalDate.parse(day.dateKey).dayOfWeek.name.first().toString()
                        }.getOrDefault("·")
                    }
                    val isSel = idx == safeSelectedIdx
                    Text(
                        text = letter,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontSize = 10.sp,
                        fontWeight = if (isSel || idx == barCount - 1) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSel) SocialBlockColors.Accent else onSurfaceVar
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = onSurface.copy(alpha = 0.08f))
            Spacer(Modifier.height(14.dp))

            // Today's Per-Platform Breakdown
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = AppI18n.tr("Today's App Breakdown"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                if (!screenTime.usageAccessGranted) {
                    GlassPillBadge(accent = true, onClick = onOpenUsageAccess) {
                        Text(
                            text = AppI18n.tr("Grant Usage Access"),
                            style = MaterialTheme.typography.labelSmall,
                            color = SocialBlockColors.Accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Text(
                        text = ScreenTimeTracker.formatDurationCompact(screenTime.todayTotalSeconds) + AppI18n.tr(" total"),
                        style = MaterialTheme.typography.labelSmall,
                        color = onSurfaceVar
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (screenTime.todayByPlatform.isEmpty()) {
                Text(
                    text = if (screenTime.usageAccessGranted) {
                        AppI18n.tr("No social app activity logged today yet.")
                    } else {
                        AppI18n.tr("Enable Usage Access above to track Instagram, Facebook, YouTube & other native apps.")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = onSurfaceVar
                )
            } else {
                val topSec = screenTime.todayByPlatform.first().totalSeconds.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    screenTime.todayByPlatform.take(6).forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = painterResource(
                                    if (settings.useClassicIcons) entry.platform.classicIconRes
                                    else entry.platform.paintedIconRes
                                ),
                                contentDescription = entry.platform.displayName,
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(7.dp))
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = entry.platform.displayName,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (entry.webViewSeconds > 0) {
                                            Text(
                                                text = if (entry.nativeSeconds > 0) AppI18n.tr("App + Web") else AppI18n.tr("Web"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = onSurfaceVar
                                            )
                                        }
                                    }
                                    Text(
                                        text = ScreenTimeTracker.formatDurationCompact(entry.totalSeconds),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = onSurface
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                LiquidProgressBar(
                                    progress = (entry.totalSeconds.toFloat() / topSec.toFloat()).coerceIn(0.06f, 1f),
                                    height = 4.dp
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = onSurface.copy(alpha = 0.08f))
            Spacer(Modifier.height(14.dp))

            // Interactive 24-Hour Activity Heatmap (Today vs 7-Day Toggle)
            val activeHourMap = if (showWeekHeatmap) screenTime.weekHourlySeconds else screenTime.todayHourlySeconds
            val activePeakHour = if (showWeekHeatmap) screenTime.peakWeekHour else screenTime.peakTodayHour
            val activePeakSec = if (showWeekHeatmap) screenTime.peakWeekHourSeconds else screenTime.peakTodayHourSeconds
            val maxHourSec = (activeHourMap.values.maxOrNull() ?: 1).coerceAtLeast(1)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = AppI18n.tr("24-Hour Activity Heatmap"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassPillBadge(
                        accent = !showWeekHeatmap,
                        onClick = {
                            manualWeekHeatmap = false
                            selectedHour = null
                        }
                    ) {
                        Text(
                            text = AppI18n.tr("Today"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (!showWeekHeatmap) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (!showWeekHeatmap) SocialBlockColors.Accent else onSurfaceVar
                        )
                    }
                    GlassPillBadge(
                        accent = showWeekHeatmap,
                        onClick = {
                            manualWeekHeatmap = true
                            selectedHour = null
                        }
                    ) {
                        Text(
                            text = AppI18n.tr("7 Days"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (showWeekHeatmap) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (showWeekHeatmap) SocialBlockColors.Accent else onSurfaceVar
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            val heatmapSubtitle = when {
                selectedHour != null -> {
                    val h = selectedHour!!
                    val sec = activeHourMap[h] ?: 0
                    "${ScreenTimeTracker.formatHourRange(h)} • ${ScreenTimeTracker.formatDurationCompact(sec)}"
                }
                activePeakHour != null && activePeakSec > 0 -> {
                    AppI18n.tr("Peak: ${ScreenTimeTracker.formatHourLabel(activePeakHour)} (${ScreenTimeTracker.formatDurationCompact(activePeakSec)}) • Tap any block")
                }
                else -> AppI18n.tr("No hourly activity recorded in this window yet")
            }
            Text(
                text = heatmapSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (selectedHour != null) SocialBlockColors.Accent else onSurfaceVar,
                fontWeight = if (selectedHour != null) FontWeight.Medium else FontWeight.Normal
            )

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (h in 0..23) {
                    val sec = activeHourMap[h] ?: 0
                    val isSel = selectedHour == h
                    val cellColor = if (sec <= 0) {
                        onSurface.copy(alpha = 0.08f)
                    } else {
                        val intensity = (0.30f + 0.70f * (sec.toFloat() / maxHourSec.toFloat())).coerceIn(0.30f, 1f)
                        SocialBlockColors.Accent.copy(alpha = intensity)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(24.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(cellColor)
                            .then(
                                if (isSel) Modifier.border(1.25.dp, onSurface, RoundedCornerShape(5.dp))
                                else Modifier
                            )
                            .clickable(
                                interactionSource = null,
                                indication = null,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    selectedHour = if (selectedHour == h) null else h
                                }
                            )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("12a", style = MaterialTheme.typography.labelSmall, color = onSurfaceVar)
                Text("6a", style = MaterialTheme.typography.labelSmall, color = onSurfaceVar)
                Text("12p", style = MaterialTheme.typography.labelSmall, color = onSurfaceVar)
                Text("6p", style = MaterialTheme.typography.labelSmall, color = onSurfaceVar)
                Text("11p", style = MaterialTheme.typography.labelSmall, color = onSurfaceVar)
            }
        }
    }
}

@Composable
private fun ScreenTimeStatMini(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    accent: Boolean
) {
    LiquidGlassSubCard(
        modifier = modifier,
        cornerRadius = 16.dp,
        selected = accent
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (accent) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ServiceHealthCard(
    health: ServiceHealthSnapshot,
    onRefresh: () -> Unit,
    onSelectPermission: (ShieldPermissionItem) -> Unit,
    onOpenAndroid12Guide: () -> Unit,
    onOpenGuidedVideo: () -> Unit
) {
    val allItems = ShieldPermissionItem.entries
    val grantedCount = allItems.count { it.isGranted(health) }
    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(AppI18n.tr("Shield Permissions & Health"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        AppI18n.tr("$grantedCount/${allItems.size} active • ${ServiceHealthChecker.androidVersionLabel()}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LiquidButton(
                    onClick = onRefresh,
                    style = LiquidButtonStyle.SubtleGlass,
                    height = 36.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text(AppI18n.tr("Refresh"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            }
            LiquidProgressBar(
                progress = grantedCount.toFloat() / allItems.size.toFloat(),
                height = 6.dp
            )
            GuidedVideoCtaBanner(
                onClick = onOpenGuidedVideo
            )
            allItems.forEach { item ->
                GuidedPermissionCard(
                    item = item,
                    granted = item.isGranted(health),
                    onClick = { onSelectPermission(item) }
                )
            }
            LiquidButton(
                onClick = onOpenAndroid12Guide,
                style = LiquidButtonStyle.SecondaryGlass,
                height = 44.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = AppI18n.tr(DeviceSetupGuideProvider.buttonLabel()),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun OpenSourceCard() {
    val context = LocalContext.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVar = MaterialTheme.colorScheme.onSurfaceVariant

    val openUrl: (String) -> Unit = remember(context) {
        { url ->
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 26.dp
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(SocialBlockColors.Accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Code,
                            contentDescription = null,
                            tint = SocialBlockColors.Accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = AppI18n.tr("Open Source Project"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = onSurface
                        )
                        Text(
                            text = AppI18n.tr("Free, transparent & community-driven"),
                            style = MaterialTheme.typography.bodySmall,
                            color = onSurfaceVar
                        )
                    }
                }
                GlassPillBadge(accent = true) {
                    Text(
                        text = AppI18n.tr("MIT License"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = SocialBlockColors.Accent,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = AppI18n.tr("SocialBlock is completely open-sourced under the MIT License. Anyone can inspect the code, fork it, report issues, or contribute improvements on GitHub."),
                style = MaterialTheme.typography.bodySmall,
                color = onSurfaceVar
            )

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidButton(
                    onClick = { openUrl("https://github.com/nabil24024004/Social-Block") },
                    style = LiquidButtonStyle.Accent,
                    height = 44.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = AppI18n.tr("Contribute on GitHub"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                LiquidButton(
                    onClick = { openUrl("https://github.com/nabil24024004/Social-Block/blob/main/LICENSE") },
                    style = LiquidButtonStyle.SubtleGlass,
                    height = 44.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Text(
                        text = AppI18n.tr("License"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutAndDeveloperCard(
    autoCheckUpdates: Boolean,
    isKidMode: Boolean,
    onToggleAutoCheck: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val updateState by PlayStoreUpdateChecker.state.collectAsState()
    val updateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { _ ->
        PlayStoreUpdateChecker.checkForUpdates(context, isManual = false)
    }

    val openUrl: (String) -> Unit = remember(context) {
        { url ->
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    val openEmail: (String) -> Unit = remember(context) {
        { address ->
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$address"))
                        .putExtra(Intent.EXTRA_SUBJECT, "SocialBlock v${BuildConfig.VERSION_NAME} Feedback")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVar = MaterialTheme.colorScheme.onSurfaceVariant

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 26.dp
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Header + Version Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = AppI18n.tr("About & Developer"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = AppI18n.tr("Version ${BuildConfig.VERSION_NAME}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = onSurfaceVar
                    )
                }
                GlassPillBadge(accent = true) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = SocialBlockColors.Accent,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Play Store Auto-Update Checker Sub-Card
            LiquidGlassSubCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp,
                selected = updateState is PlayUpdateState.UpdateAvailable || updateState is PlayUpdateState.ReadyToInstall
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(
                                    if (updateState is PlayUpdateState.UpdateAvailable || updateState is PlayUpdateState.ReadyToInstall) {
                                        SocialBlockColors.Accent.copy(alpha = 0.16f)
                                    } else {
                                        onSurface.copy(alpha = 0.08f)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (updateState is PlayUpdateState.Checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = SocialBlockColors.Accent
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.SystemUpdate,
                                    contentDescription = null,
                                    tint = if (updateState is PlayUpdateState.UpdateAvailable || updateState is PlayUpdateState.ReadyToInstall) {
                                        SocialBlockColors.Accent
                                    } else {
                                        onSurface
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AppI18n.tr("Play Store Updates"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            val statusText = when (val st = updateState) {
                                PlayUpdateState.Idle -> AppI18n.tr("Check Google Play for the latest release")
                                PlayUpdateState.Checking -> AppI18n.tr("Checking Google Play Store...")
                                is PlayUpdateState.UpToDate -> AppI18n.tr("You're up to date (v${BuildConfig.VERSION_NAME})")
                                is PlayUpdateState.UpdateAvailable -> AppI18n.tr("New update available (Build ${st.availableVersionCode})")
                                is PlayUpdateState.Downloading -> {
                                    val pct = ((st.bytesDownloaded * 100L) / st.totalBytes.coerceAtLeast(1L)).coerceIn(0L, 100L)
                                    AppI18n.tr("Downloading update... $pct%")
                                }
                                PlayUpdateState.ReadyToInstall -> AppI18n.tr("Update downloaded — tap to restart & install")
                                is PlayUpdateState.StoreUnavailable -> st.message
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (updateState is PlayUpdateState.UpdateAvailable || updateState is PlayUpdateState.ReadyToInstall) {
                                    SocialBlockColors.Accent
                                } else {
                                    onSurfaceVar
                                }
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val isActionableUpdate = updateState is PlayUpdateState.UpdateAvailable ||
                            updateState is PlayUpdateState.ReadyToInstall
                        LiquidButton(
                            onClick = {
                                when (updateState) {
                                    is PlayUpdateState.UpdateAvailable -> {
                                        PlayStoreUpdateChecker.launchUpdateFlow(context, updateLauncher)
                                    }
                                    PlayUpdateState.ReadyToInstall -> {
                                        PlayStoreUpdateChecker.completeFlexibleUpdate(context)
                                    }
                                    else -> {
                                        PlayStoreUpdateChecker.checkForUpdates(context, isManual = true)
                                    }
                                }
                            },
                            enabled = updateState !is PlayUpdateState.Checking && updateState !is PlayUpdateState.Downloading,
                            style = if (isActionableUpdate) LiquidButtonStyle.Accent else LiquidButtonStyle.SecondaryGlass,
                            height = 42.dp,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = when (updateState) {
                                    is PlayUpdateState.UpdateAvailable -> AppI18n.tr("Update Now")
                                    PlayUpdateState.ReadyToInstall -> AppI18n.tr("Restart & Install")
                                    PlayUpdateState.Checking -> AppI18n.tr("Checking...")
                                    is PlayUpdateState.Downloading -> AppI18n.tr("Downloading...")
                                    else -> AppI18n.tr("Check for Updates")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        LiquidButton(
                            onClick = { PlayStoreUpdateChecker.openPlayStoreListing(context) },
                            style = LiquidButtonStyle.SubtleGlass,
                            height = 42.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shop,
                                contentDescription = AppI18n.tr("Open Play Store"),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = AppI18n.tr("Play Store"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }

                    if (!isKidMode) {
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = onSurface.copy(alpha = 0.08f))
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(AppI18n.tr("Auto-Check Updates"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    AppI18n.tr("Check Play Store automatically on launch"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = onSurfaceVar
                                )
                            }
                            LiquidToggle(
                                checked = autoCheckUpdates,
                                onCheckedChange = onToggleAutoCheck
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = onSurface.copy(alpha = 0.08f))
            Spacer(Modifier.height(14.dp))

            // Built & Designed By Section
            Text(
                text = AppI18n.tr("BUILT & DESIGNED BY"),
                style = MaterialTheme.typography.labelSmall,
                color = onSurfaceVar,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "NeoSparkX",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "By Abrar Nabil",
                style = MaterialTheme.typography.bodySmall,
                color = onSurfaceVar
            )

            Spacer(Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DeveloperInfoRow(
                    icon = Icons.Rounded.Language,
                    label = AppI18n.tr("Website"),
                    value = "neosparkx.com",
                    onClick = { openUrl("https://neosparkx.com") }
                )
                DeveloperInfoRow(
                    icon = Icons.Rounded.Email,
                    label = AppI18n.tr("Contact"),
                    value = "abrar@neosparkx.com",
                    onClick = { openEmail("abrar@neosparkx.com") }
                )
                DeveloperInfoRow(
                    icon = Icons.Rounded.Code,
                    label = "GitHub",
                    value = "github.com/nabil24024004/Social-Block",
                    onClick = { openUrl("https://github.com/nabil24024004/Social-Block") }
                )
                DeveloperInfoRow(
                    icon = Icons.Rounded.PrivacyTip,
                    label = AppI18n.tr("Privacy Policy"),
                    value = "On-Device • Zero Data Collected",
                    onClick = { openUrl("https://github.com/nabil24024004/Social-Block/blob/main/PRIVACY_POLICY.md") }
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = AppI18n.tr("SocialBlock v${BuildConfig.VERSION_NAME} • Built by NeosparkX"),
                style = MaterialTheme.typography.labelSmall,
                color = onSurfaceVar,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun DeveloperInfoRow(
    icon: ImageVector,
    label: String,
    value: String,
    onClick: () -> Unit
) {
    LiquidGlassSubCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = AppI18n.tr("Open $label"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
