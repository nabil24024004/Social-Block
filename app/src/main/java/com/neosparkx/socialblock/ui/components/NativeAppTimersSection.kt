package com.neosparkx.socialblock.ui.components

import com.neosparkx.socialblock.i18n.AppI18n

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.neosparkx.socialblock.blocker.ServiceHealthChecker
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.data.NativePackageUsageToday
import com.neosparkx.socialblock.data.ScreenTimeTracker
import com.neosparkx.socialblock.model.NativeAppTimerRule
import com.neosparkx.socialblock.model.Platform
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledLaunchableApp(
    val packageName: String,
    val label: String,
    val isSocialApp: Boolean,
    val platform: Platform?
)

/**
 * Pure summary formatter for a [NativeAppTimerRule]'s active constraints (unit-testable).
 */
object NativeAppTimerSummary {
    fun buildConstraintTags(rule: NativeAppTimerRule): List<String> {
        if (!rule.enabled) return listOf(AppI18n.tr("Paused"))
        if (rule.blockAllDay) return listOf(AppI18n.tr("Always Locked"))
        return buildList {
            if (rule.dailyLimitMinutes > 0) add("${formatMinutes(rule.dailyLimitMinutes)}/day")
            if (rule.sessionLimitMinutes > 0) add("${rule.sessionLimitMinutes}m session")
            if (rule.cooldownMinutes > 0) add("${rule.cooldownMinutes}m break")
            if (rule.maxDailyOpens > 0) add("${rule.maxDailyOpens} opens/day")
            if (isEmpty()) add("No limit set")
        }
    }

    fun formatMinutes(minutes: Int): String = when {
        minutes <= 0 -> AppI18n.tr("Unlimited")
        minutes < 60 -> "${minutes}m"
        minutes % 60 == 0 -> "${minutes / 60}h"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }
}

/**
 * Dedicated "Native App Timers & Controls" card inside BlockingScreen.
 * Supports daily caps, continuous session caps, cooldown breaks, daily launch limits,
 * always-lock, and Hard Mode strictness for ANY installed native Android app.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NativeAppTimersSection(
    settings: AppSettingsState,
    onUpsertTimer: (NativeAppTimerRule) -> Unit,
    onRemoveTimer: (String) -> Unit,
    onRequestStrictChallenge: (title: String, description: String, onConfirmed: () -> Unit) -> Unit = { _, _, run -> run() }
) {
    val context = LocalContext.current
    var installedApps by remember { mutableStateOf<List<InstalledLaunchableApp>>(emptyList()) }
    var usageByPkg by remember { mutableStateOf<Map<String, NativePackageUsageToday>>(emptyMap()) }
    var usageAccessGranted by remember { mutableStateOf(true) }

    var editingRule by remember { mutableStateOf<NativeAppTimerRule?>(null) }
    var editingIsNew by remember { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }

    val configuredRules = remember(settings.nativeAppTimers) {
        settings.nativeAppTimers.values.sortedWith(
            compareByDescending<NativeAppTimerRule> { it.enabled }.thenBy { it.appLabel.lowercase() }
        )
    }

    LaunchedEffect(settings.nativeAppTimers.keys) {
        val (apps, usage, hasUsage) = withContext(Dispatchers.IO) {
            val loadedApps = loadInstalledLaunchableApps(context)
            val hasAccess = ScreenTimeTracker.hasUsageAccess(context)
            val watchPkgs = (settings.nativeAppTimers.keys + loadedApps.filter { it.isSocialApp }.map { it.packageName }).toSet()
            val uMap = if (hasAccess && watchPkgs.isNotEmpty()) {
                ScreenTimeTracker.queryTodayUsageForPackages(context, watchPkgs)
            } else {
                emptyMap()
            }
            Triple(loadedApps, uMap, hasAccess)
        }
        installedApps = apps
        usageByPkg = usage
        usageAccessGranted = hasUsage
    }

    val activeTimersCount = configuredRules.count { it.hasActiveConstraint }
    val installedSocialSuggestions = remember(installedApps, settings.nativeAppTimers) {
        installedApps.filter { it.isSocialApp && it.packageName !in settings.nativeAppTimers }
    }

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 26.dp,
        accentRim = activeTimersCount > 0
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = if (activeTimersCount > 0) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = AppI18n.tr("Native App Timers & Controls"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (activeTimersCount > 0) {
                                AppI18n.tr("$activeTimersCount native ${if (activeTimersCount == 1) "app" else "apps"} actively controlled")
                            } else {
                                AppI18n.tr("Daily caps, session limits, cooldowns & launch caps")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (activeTimersCount > 0) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                LiquidButton(
                    onClick = { showAppPicker = true },
                    style = LiquidButtonStyle.Accent,
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = AppI18n.tr("Add App"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            if (!usageAccessGranted) {
                Spacer(Modifier.height(12.dp))
                LiquidGlassSubCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 16.dp,
                    onClick = { ServiceHealthChecker.openUsageAccessSettings(context) }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = SocialBlockColors.Accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AppI18n.tr("Grant Usage Access for exact daily timers"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = AppI18n.tr("Tap here to permit Usage Access so daily usage & open limits track accurately."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Configured Native App Timers List
            if (configuredRules.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    configuredRules.forEach { rule ->
                        val usage = usageByPkg[rule.packageName]
                        NativeAppTimerRow(
                            context = context,
                            rule = rule,
                            usage = usage,
                            useClassicIcons = settings.useClassicIcons,
                            onToggleEnabled = { enabled ->
                                if (rule.enabled && !enabled) {
                                    onRequestStrictChallenge(
                                        AppI18n.tr("Pause ${rule.appLabel} Timer"),
                                        AppI18n.tr("Turning off an active native app timer requires a 5-minute wait and 10 math problems.")
                                    ) {
                                        onUpsertTimer(rule.copy(enabled = false))
                                    }
                                } else {
                                    onUpsertTimer(rule.copy(enabled = enabled))
                                }
                            },
                            onEdit = {
                                editingRule = rule
                                editingIsNew = false
                            }
                        )
                    }
                }
            }

            // Quick-Add Detected Native Social Apps (1-tap setup)
            if (installedSocialSuggestions.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = if (configuredRules.isEmpty()) AppI18n.tr("Installed Native Social Apps") else AppI18n.tr("Quick-Add Installed Social Apps"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    installedSocialSuggestions.take(6).forEach { app ->
                        val usedSec = usageByPkg[app.packageName]?.todaySeconds ?: 0
                        val chipLabel = if (usedSec >= 60) {
                            "+ ${app.label} (${ScreenTimeTracker.formatDurationCompact(usedSec)})"
                        } else {
                            "+ ${app.label}"
                        }
                        LiquidChip(
                            label = chipLabel,
                            selected = false,
                            onClick = {
                                editingRule = NativeAppTimerRule(
                                    packageName = app.packageName,
                                    appLabel = app.label,
                                    enabled = true,
                                    dailyLimitMinutes = 30,
                                    sessionLimitMinutes = 10,
                                    cooldownMinutes = 10,
                                    maxDailyOpens = 0,
                                    blockAllDay = false,
                                    strictMode = true
                                )
                                editingIsNew = true
                            }
                        )
                    }
                }
            } else if (configuredRules.isEmpty()) {
                Spacer(Modifier.height(12.dp))
                LiquidGlassSubCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 16.dp,
                    onClick = { showAppPicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AppI18n.tr("Keep any native app in check"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = AppI18n.tr("Tap \"Add App\" to set daily time limits, continuous session caps, cooldown breaks, or daily launch limits for any installed app."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    // Searchable Installed App Picker Sheet
    if (showAppPicker) {
        InstalledAppPickerSheet(
            context = context,
            installedApps = installedApps,
            configuredPackages = settings.nativeAppTimers.keys,
            usageByPkg = usageByPkg,
            useClassicIcons = settings.useClassicIcons,
            onSelectApp = { app ->
                showAppPicker = false
                val existing = settings.nativeAppTimers[app.packageName]
                editingRule = existing ?: NativeAppTimerRule(
                    packageName = app.packageName,
                    appLabel = app.label,
                    enabled = true,
                    dailyLimitMinutes = 30,
                    sessionLimitMinutes = 10,
                    cooldownMinutes = 10,
                    maxDailyOpens = 0,
                    blockAllDay = false,
                    strictMode = true
                )
                editingIsNew = existing == null
            },
            onDismiss = { showAppPicker = false }
        )
    }

    // Detailed Per-App Timer & Controls Editor Sheet
    editingRule?.let { initialRule ->
        NativeAppTimerEditorSheet(
            context = context,
            initialRule = initialRule,
            isNew = editingIsNew,
            usage = usageByPkg[initialRule.packageName],
            useClassicIcons = settings.useClassicIcons,
            onSave = { updated ->
                val needsChallenge = !editingIsNew && StrictDisableChallengeEngine.isWeakeningTimerRule(initialRule, updated)
                editingRule = null
                if (needsChallenge) {
                    onRequestStrictChallenge(
                        AppI18n.tr("Weaken ${initialRule.appLabel} Timer"),
                        AppI18n.tr("Turning off or relaxing limits on an active native app timer requires a 5-minute wait and 10 math problems.")
                    ) {
                        onUpsertTimer(updated)
                    }
                } else {
                    onUpsertTimer(updated)
                }
            },
            onRemove = {
                val needsChallenge = !editingIsNew && (initialRule.enabled || initialRule.hasActiveConstraint)
                editingRule = null
                if (needsChallenge) {
                    onRequestStrictChallenge(
                        AppI18n.tr("Remove ${initialRule.appLabel} Timer"),
                        AppI18n.tr("Removing an active native app timer requires a 5-minute wait and 10 math problems.")
                    ) {
                        onRemoveTimer(initialRule.packageName)
                    }
                } else {
                    onRemoveTimer(initialRule.packageName)
                }
            },
            onDismiss = { editingRule = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NativeAppTimerRow(
    context: Context,
    rule: NativeAppTimerRule,
    usage: NativePackageUsageToday?,
    useClassicIcons: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onEdit: () -> Unit
) {
    val usedSec = usage?.todaySeconds ?: 0
    val usedOpens = usage?.todayOpens ?: 0
    val limitSec = rule.dailyLimitMinutes * 60
    val progress = when {
        rule.blockAllDay -> 1f
        limitSec > 0 -> (usedSec.toFloat() / limitSec.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }
    val tags = remember(rule) { NativeAppTimerSummary.buildConstraintTags(rule) }

    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val openEditor = {
        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.ContextClick)
        onEdit()
    }

    LiquidGlassSubCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        selected = rule.hasActiveConstraint
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            onClick = openEditor
                        )
                        .padding(top = 6.dp, bottom = 4.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NativeAppIconBox(
                        context = context,
                        packageName = rule.packageName,
                        useClassicIcons = useClassicIcons,
                        sizeDp = 38
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = rule.appLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val usageLine = buildString {
                            append(AppI18n.tr("Today: "))
                            append(ScreenTimeTracker.formatDurationCompact(usedSec))
                            if (rule.dailyLimitMinutes > 0 && !rule.blockAllDay) {
                                append(" / ${NativeAppTimerSummary.formatMinutes(rule.dailyLimitMinutes)}")
                            }
                            if (usedOpens > 0 || rule.maxDailyOpens > 0) {
                                append(" • $usedOpens")
                                if (rule.maxDailyOpens > 0) append("/${rule.maxDailyOpens}")
                                append(AppI18n.tr(" opens"))
                            }
                        }
                        Text(
                            text = usageLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (limitSec > 0 && usedSec >= limitSec) {
                                SocialBlockColors.Accent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                LiquidToggle(checked = rule.enabled, onCheckedChange = onToggleEnabled)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        onClick = openEditor
                    )
                    .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 12.dp)
            ) {
                if (rule.enabled && (limitSec > 0 || rule.blockAllDay)) {
                    Spacer(Modifier.height(4.dp))
                    LiquidProgressBar(progress = progress, height = 5.dp)
                    Spacer(Modifier.height(8.dp))
                } else {
                    Spacer(Modifier.height(4.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tags.forEach { tag ->
                            GlassPillBadge(accent = rule.hasActiveConstraint && tag != "Paused") {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (rule.hasActiveConstraint && tag != "Paused") {
                                        SocialBlockColors.Accent
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = AppI18n.tr("Configure timer"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NativeAppTimerEditorSheet(
    context: Context,
    initialRule: NativeAppTimerRule,
    isNew: Boolean,
    usage: NativePackageUsageToday?,
    useClassicIcons: Boolean,
    onSave: (NativeAppTimerRule) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    var enabled by remember(initialRule) { mutableStateOf(initialRule.enabled) }
    var dailyLimitMinutes by remember(initialRule) { mutableIntStateOf(initialRule.dailyLimitMinutes) }
    var sessionLimitMinutes by remember(initialRule) { mutableIntStateOf(initialRule.sessionLimitMinutes) }
    var cooldownMinutes by remember(initialRule) { mutableIntStateOf(initialRule.cooldownMinutes) }
    var maxDailyOpens by remember(initialRule) { mutableIntStateOf(initialRule.maxDailyOpens) }
    var blockAllDay by remember(initialRule) { mutableStateOf(initialRule.blockAllDay) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    val topSafeInsets = WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top)
    val consumeInnerOverscroll = remember(scrollState) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (available.y < 0f || scrollState.maxValue > 0) Offset(0f, available.y) else Offset.Zero

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                if (available.y < 0f || scrollState.maxValue > 0) Velocity(0f, available.y) else Velocity.Zero
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = Modifier
            .windowInsetsPadding(topSafeInsets)
            .padding(top = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
        ) {
            // Fixed Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                ) {
                    NativeAppIconBox(
                        context = context,
                        packageName = initialRule.packageName,
                        useClassicIcons = useClassicIcons,
                        sizeDp = 42
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = initialRule.appLabel,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val usedSec = usage?.todaySeconds ?: 0
                        val opens = usage?.todayOpens ?: 0
                        Text(
                            text = AppI18n.tr("Used today: ${ScreenTimeTracker.formatDurationCompact(usedSec)} • $opens opens"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                LiquidButton(
                    onClick = {
                        onSave(
                            initialRule.copy(
                                enabled = enabled,
                                dailyLimitMinutes = dailyLimitMinutes,
                                sessionLimitMinutes = sessionLimitMinutes,
                                cooldownMinutes = cooldownMinutes,
                                maxDailyOpens = maxDailyOpens,
                                blockAllDay = blockAllDay,
                                strictMode = true
                            )
                        )
                    },
                    style = LiquidButtonStyle.Accent,
                    height = 40.dp
                ) {
                    Text(AppI18n.tr("Save"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(14.dp))

            // Smoothly Scrollable Controls Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .nestedScroll(consumeInnerOverscroll)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RuleToggleRow(
                    title = AppI18n.tr("Enable Timer & Controls"),
                    subtitle = AppI18n.tr("Enforce the limits below whenever this native app opens"),
                    checked = enabled,
                    onCheckedChange = { enabled = it }
                )

                // 1. Daily Time Limit
                LiquidGlassSubCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(AppI18n.tr("Daily Time Limit"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = NativeAppTimerSummary.formatMinutes(dailyLimitMinutes),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SocialBlockColors.Accent
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = AppI18n.tr("Lock this app for the rest of the day once total screen time hits this cap."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        LiquidSlider(
                            value = dailyLimitMinutes.toFloat(),
                            onValueChange = { dailyLimitMinutes = (it.toInt() / 5) * 5 },
                            valueRange = 0f..240f,
                            stepSize = 5f
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0, 15, 30, 45, 60, 120).forEach { preset ->
                                LiquidChip(
                                    label = NativeAppTimerSummary.formatMinutes(preset),
                                    selected = dailyLimitMinutes == preset,
                                    onClick = { dailyLimitMinutes = preset }
                                )
                            }
                        }
                    }
                }

                // 2. Continuous Session Cap (anti-binge)
                LiquidGlassSubCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(AppI18n.tr("Session Limit (Per Sitting)"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (sessionLimitMinutes == 0) AppI18n.tr("Off") else "${sessionLimitMinutes}m",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SocialBlockColors.Accent
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = AppI18n.tr("Stop endless scrolling by interrupting continuous usage after this many minutes."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0, 5, 10, 15, 20, 30).forEach { mins ->
                                LiquidChip(
                                    label = if (mins == 0) AppI18n.tr("Off") else "${mins}m",
                                    selected = sessionLimitMinutes == mins,
                                    onClick = { sessionLimitMinutes = mins }
                                )
                            }
                        }
                    }
                }

                // 3. Cooldown Break After Session
                LiquidGlassSubCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(AppI18n.tr("Cooldown Break"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (cooldownMinutes == 0) AppI18n.tr("Off") else "${cooldownMinutes}m",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SocialBlockColors.Accent
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = AppI18n.tr("Mandatory cool-down pause after a session limit fires before reopening."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0, 5, 10, 15, 30, 60).forEach { mins ->
                                LiquidChip(
                                    label = if (mins == 0) AppI18n.tr("Off") else "${mins}m",
                                    selected = cooldownMinutes == mins,
                                    onClick = { cooldownMinutes = mins }
                                )
                            }
                        }
                    }
                }

                // 4. Daily Launch / Open Count Limit
                LiquidGlassSubCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(AppI18n.tr("Daily Open Limit"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (maxDailyOpens == 0) AppI18n.tr("Unlimited") else AppI18n.tr("${maxDailyOpens}× / day"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SocialBlockColors.Accent
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = AppI18n.tr("Curb compulsive checking by capping how many times you can open this app per day."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0, 3, 5, 8, 12, 20).forEach { opens ->
                                LiquidChip(
                                    label = if (opens == 0) AppI18n.tr("Off") else "${opens}×",
                                    selected = maxDailyOpens == opens,
                                    onClick = { maxDailyOpens = opens }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

                RuleToggleRow(
                    title = AppI18n.tr("Always Lock Native App"),
                    subtitle = AppI18n.tr("Block this app completely all day (redirects social apps into SocialBlock Web Apps)"),
                    checked = blockAllDay,
                    onCheckedChange = { blockAllDay = it }
                )

                if (!isNew) {
                    Spacer(Modifier.height(4.dp))
                    LiquidButton(
                        onClick = onRemove,
                        style = LiquidButtonStyle.SecondaryGlass,
                        height = 46.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(AppI18n.tr("Remove App Timer"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InstalledAppPickerSheet(
    context: Context,
    installedApps: List<InstalledLaunchableApp>,
    configuredPackages: Set<String>,
    usageByPkg: Map<String, NativePackageUsageToday>,
    useClassicIcons: Boolean,
    onSelectApp: (InstalledLaunchableApp) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredApps = remember(installedApps, searchQuery, configuredPackages) {
        val q = searchQuery.trim().lowercase()
        installedApps
            .filter { q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
            .sortedWith(
                compareByDescending<InstalledLaunchableApp> { it.isSocialApp }
                    .thenByDescending { it.packageName in configuredPackages }
                    .thenBy { it.label.lowercase() }
            )
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val topSafeInsets = WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = Modifier
            .windowInsetsPadding(topSafeInsets)
            .padding(top = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = AppI18n.tr("Choose Native App"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = AppI18n.tr("Pick any installed app to configure daily limits, session caps & breaks."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LiquidButton(
                    onClick = onDismiss,
                    style = LiquidButtonStyle.SecondaryGlass,
                    height = 38.dp
                ) {
                    Text(AppI18n.tr("Close"), style = MaterialTheme.typography.labelLarge)
                }
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(AppI18n.tr("Search installed apps...")) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredApps, key = { it.packageName }) { app ->
                    val configured = app.packageName in configuredPackages
                    val usedSec = usageByPkg[app.packageName]?.todaySeconds ?: 0
                    LiquidGlassSubCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 16.dp,
                        selected = configured,
                        onClick = { onSelectApp(app) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NativeAppIconBox(
                                context = context,
                                packageName = app.packageName,
                                useClassicIcons = useClassicIcons,
                                sizeDp = 36
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        if (app.isSocialApp) append(AppI18n.tr("Social App")) else append(app.packageName)
                                        if (usedSec > 0) {
                                            append(" • ")
                                            append(ScreenTimeTracker.formatDurationCompact(usedSec))
                                            append(AppI18n.tr(" today"))
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (configured) {
                                GlassPillBadge(accent = true) {
                                    Text(
                                        text = AppI18n.tr("Configured"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SocialBlockColors.Accent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = AppI18n.tr("Add timer"),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NativeAppIconBox(
    context: Context,
    packageName: String,
    useClassicIcons: Boolean,
    sizeDp: Int
) {
    val platform = remember(packageName) { Platform.fromPackage(packageName) }
    val appBitmap = remember(packageName) {
        runCatching {
            val d: Drawable = context.packageManager.getApplicationIcon(packageName)
            d.toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
    }

    when {
        appBitmap != null -> {
            Image(
                bitmap = appBitmap,
                contentDescription = null,
                modifier = Modifier
                    .size(sizeDp.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        }
        platform != null -> {
            Image(
                painter = painterResource(if (useClassicIcons) platform.classicIconRes else platform.paintedIconRes),
                contentDescription = platform.displayName,
                modifier = Modifier
                    .size(sizeDp.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        }
        else -> {
            Box(
                modifier = Modifier
                    .size(sizeDp.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size((sizeDp / 2).dp)
                )
            }
        }
    }
}

private fun loadInstalledLaunchableApps(context: Context): List<InstalledLaunchableApp> {
    val pm = context.packageManager
    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = runCatching {
        pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
    }.getOrDefault(emptyList())

    val seen = HashSet<String>()
    val out = ArrayList<InstalledLaunchableApp>(resolved.size)
    for (ri in resolved) {
        val pkg = ri.activityInfo?.packageName ?: continue
        if (pkg == context.packageName || !seen.add(pkg)) continue
        if (pkg.contains("launcher") || pkg == "com.android.settings") continue
        val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg).ifBlank { pkg }
        val platform = Platform.fromPackage(pkg)
        out.add(
            InstalledLaunchableApp(
                packageName = pkg,
                label = label,
                isSocialApp = platform != null,
                platform = platform
            )
        )
    }
    return out.sortedWith(compareByDescending<InstalledLaunchableApp> { it.isSocialApp }.thenBy { it.label.lowercase() })
}
