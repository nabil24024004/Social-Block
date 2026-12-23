package com.neosparkx.socialblock.ui.screens

import com.neosparkx.socialblock.i18n.AppI18n

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.text.NumberFormat
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.neosparkx.socialblock.blocker.DomainFilter
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.model.FocusPreset
import com.neosparkx.socialblock.model.HardcoreChallengeType
import com.neosparkx.socialblock.model.NativeAppTimerRule
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.model.WebBlockerCategory
import com.neosparkx.socialblock.ui.adaptive.AdaptiveTwoPaneSection
import com.neosparkx.socialblock.ui.adaptive.LocalAdaptiveWindowInfo
import com.neosparkx.socialblock.ui.components.NativeAppTimersSection
import com.neosparkx.socialblock.ui.components.PendingStrictDisableAction
import com.neosparkx.socialblock.ui.components.RuleToggleRow
import com.neosparkx.socialblock.ui.components.StrictDisableChallengeDialog
import com.neosparkx.socialblock.ui.glass.GlassPillBadge
import com.neosparkx.socialblock.ui.glass.LiquidButton
import com.neosparkx.socialblock.ui.glass.LiquidButtonStyle
import com.neosparkx.socialblock.ui.glass.LiquidChip
import com.neosparkx.socialblock.ui.glass.LiquidGlassCard
import com.neosparkx.socialblock.ui.glass.LiquidGlassSubCard
import com.neosparkx.socialblock.ui.glass.LiquidIconButton
import com.neosparkx.socialblock.ui.glass.LiquidSlider
import com.neosparkx.socialblock.ui.glass.LiquidToggle
import com.neosparkx.socialblock.ui.theme.SocialBlockColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlockingScreen(
    settings: AppSettingsState,
    vpnActive: Boolean,
    vpnBlockedCount: Long,
    domainFilter: DomainFilter,
    onStartFocus: (durationMinutes: Int, presetId: String, hardMode: Boolean) -> Unit,
    onStopFocus: () -> Unit,
    onStartBlockBox: (durationMinutes: Int) -> Unit,
    onStopBlockBox: () -> Unit,
    onUpdateSettings: ((AppSettingsState) -> AppSettingsState) -> Unit,
    onToggleDnsVpn: (Boolean) -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(settings.focusUntilMillis, settings.blockBoxUntilMillis, settings.blockBoxActive) {
        nowMs = System.currentTimeMillis()
        while (settings.isFocusActive(nowMs) || settings.isBlockBoxActive(nowMs)) {
            delay(15_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val focusActive = settings.isFocusActive(nowMs)
    val blockBoxActive = settings.isBlockBoxActive(nowMs)
    val focusRemMin = if (focusActive) ((settings.focusUntilMillis - nowMs) / 60_000L).toInt().coerceAtLeast(1) else 0
    val blockBoxRemMin = if (blockBoxActive && settings.blockBoxUntilMillis > nowMs) {
        ((settings.blockBoxUntilMillis - nowMs) / 60_000L).toInt().coerceAtLeast(1)
    } else 0

    var customMinutes by remember { mutableIntStateOf(45) }
    var newDomainInput by remember { mutableStateOf("") }
    var pendingStrictAction by remember { mutableStateOf<PendingStrictDisableAction?>(null) }
    val requestStrictChallenge: (String, String, () -> Unit) -> Unit = { title, description, onConfirmed ->
        pendingStrictAction = PendingStrictDisableAction(
            title = title,
            description = description,
            onConfirmed = onConfirmed
        )
    }
    fun guardedShieldToggle(label: String, currentlyOn: Boolean, next: Boolean, apply: (Boolean) -> Unit) {
        if (currentlyOn && !next) {
            requestStrictChallenge(
                AppI18n.tr("Turn Off $label"),
                AppI18n.tr("Turning off an active blocking shield requires a 5-minute wait and 10 math problems.")
            ) { apply(false) }
        } else {
            apply(next)
        }
    }
    val filterRulesVersion by domainFilter.rulesVersion.collectAsState()
    val numberFormat = remember { NumberFormat.getIntegerInstance() }
    val activeDomainCount = remember(filterRulesVersion, settings.webBlockerCategories, settings.webBlockerCustomDomains) {
        domainFilter.getActiveDomainCount()
    }

    val adaptive = LocalAdaptiveWindowInfo.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = adaptive.screenContentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = AppI18n.tr("Focus & Blocking"),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = AppI18n.tr("Lock distracting native apps, kill short-form feeds, and block distraction domains via local DNS."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Active Focus / Block Box Banner
        if (focusActive || blockBoxActive) {
            item {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 26.dp,
                    accentRim = true,
                    tint = SocialBlockColors.Accent
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = if (blockBoxActive) AppI18n.tr("BLOCK BOX LOCKED") else AppI18n.tr("FOCUS SHIELD ACTIVE"),
                                style = MaterialTheme.typography.labelMedium,
                                color = SocialBlockColors.Accent,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = when {
                                    blockBoxActive && blockBoxRemMin > 0 -> AppI18n.tr("$blockBoxRemMin min left • Strict Hard Mode lockbox")
                                    blockBoxActive -> AppI18n.tr("Strict Hard Mode lockbox active")
                                    else -> AppI18n.tr("$focusRemMin minutes remaining")
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LiquidButton(
                            onClick = {
                                if (blockBoxActive) {
                                    requestStrictChallenge(
                                        AppI18n.tr("Unlock Block Box Early"),
                                        AppI18n.tr("Unlocking an active Block Box requires a 5-minute wait and 10 math problems."),
                                        onStopBlockBox
                                    )
                                } else {
                                    requestStrictChallenge(
                                        AppI18n.tr("End Focus Shield Early"),
                                        AppI18n.tr("Ending an active Focus session requires a 5-minute wait and 10 math problems."),
                                        onStopFocus
                                    )
                                }
                            },
                            style = LiquidButtonStyle.SecondaryGlass,
                            height = 42.dp
                        ) {
                            Text(
                                text = if (blockBoxActive) AppI18n.tr("Unlock") else AppI18n.tr("End"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // 5 Visual Focus Presets Carousel
        item {
            Column {
                Text(
                    text = AppI18n.tr("Focus Presets"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(FocusPreset.defaults, key = { it.id }) { preset ->
                        LiquidGlassCard(
                            modifier = Modifier.width(172.dp),
                            cornerRadius = 24.dp,
                            onClick = { onStartFocus(preset.durationMinutes, preset.id, true) }
                        ) {
                            Image(
                                painter = painterResource(preset.artworkRes),
                                contentDescription = AppI18n.tr(preset.title),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(92.dp)
                                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                            )
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = AppI18n.tr(preset.title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = AppI18n.tr(preset.subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Adaptive 2-Column Blocking Controls (Left: Timer, Block Box, Hard Mode & DNS; Right: Native Short-Form & Notification Shields)
        item {
            AdaptiveTwoPaneSection(
                left = {
                    // Custom Duration Scrubber + Block Box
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
                                Text(AppI18n.tr("Custom Focus Timer"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (customMinutes >= 60) "${customMinutes / 60}h ${customMinutes % 60}m" else "${customMinutes}m",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SocialBlockColors.Accent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            LiquidSlider(
                                value = customMinutes.toFloat(),
                                onValueChange = { customMinutes = (it.toInt() / 5) * 5 },
                                valueRange = 15f..360f,
                                stepSize = 5f
                            )
                            Spacer(Modifier.height(12.dp))
                            LiquidGlassSubCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 16.dp,
                                selected = blockBoxActive
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = if (blockBoxActive) Icons.Rounded.Lock else Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = if (blockBoxActive) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp).padding(top = 2.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (blockBoxActive) {
                                                if (blockBoxRemMin > 0) AppI18n.tr("Block Box Active • ${blockBoxRemMin}m remaining")
                                                else AppI18n.tr("Block Box Active")
                                            } else {
                                                AppI18n.tr("What is Block Box?")
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (blockBoxActive) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = AppI18n.tr("A strict lockbox that locks all native social apps for the timer and always enforces your Hard Mode unlock challenge if opened early."),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                LiquidButton(
                                    onClick = {
                                        if (focusActive) {
                                            requestStrictChallenge(
                                                AppI18n.tr("End Focus Shield Early"),
                                                AppI18n.tr("Ending an active Focus session requires a 5-minute wait and 10 math problems."),
                                                onStopFocus
                                            )
                                        } else {
                                            onStartFocus(customMinutes, "custom", true)
                                        }
                                    },
                                    style = if (focusActive || blockBoxActive) LiquidButtonStyle.SecondaryGlass else LiquidButtonStyle.Accent,
                                    height = 48.dp,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = if (focusActive) AppI18n.tr("End Focus") else AppI18n.tr("Start Focus"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                LiquidButton(
                                    onClick = {
                                        if (blockBoxActive) {
                                            requestStrictChallenge(
                                                AppI18n.tr("Unlock Block Box Early"),
                                                AppI18n.tr("Unlocking an active Block Box requires a 5-minute wait and 10 math problems."),
                                                onStopBlockBox
                                            )
                                        } else {
                                            onStartBlockBox(customMinutes)
                                        }
                                    },
                                    style = if (blockBoxActive) LiquidButtonStyle.Accent else LiquidButtonStyle.SecondaryGlass,
                                    height = 48.dp,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (blockBoxActive) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (blockBoxActive) AppI18n.tr("Unlock Box") else AppI18n.tr("Lock Block Box"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (blockBoxActive) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Hard Mode Challenge Style Selector
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 26.dp
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(AppI18n.tr("Hard Mode Unlock Friction"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = AppI18n.tr("Choose the challenge always required for emergency unlocks across timers, Focus & Sleep Lock."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HardcoreChallengeType.entries.forEach { type ->
                                    LiquidChip(
                                        label = AppI18n.tr(type.title),
                                        selected = settings.hardcoreChallengeType == type,
                                        onClick = {
                                            if (type != settings.hardcoreChallengeType) {
                                                requestStrictChallenge(
                                                    AppI18n.tr("Change Hard Mode Challenge"),
                                                    AppI18n.tr("Changing Hard Mode unlock friction from ${settings.hardcoreChallengeType.title} to ${type.title} requires a 5-minute wait and 10 math problems.")
                                                ) {
                                                    onUpdateSettings { it.copy(hardcoreChallengeType = type) }
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // DNS Web Blocker (Local TUN VPN)
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 26.dp,
                        accentRim = vpnActive
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Icon(Icons.Rounded.PublicOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(AppI18n.tr("Local DNS Web Blocker"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = if (vpnActive) {
                                                AppI18n.tr("Active • ${numberFormat.format(activeDomainCount)} domains • $vpnBlockedCount blocked")
                                            } else {
                                                AppI18n.tr("On-device DNS filter (zero external VPN servers)")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (vpnActive) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                LiquidToggle(
                                    checked = vpnActive,
                                    onCheckedChange = { next ->
                                        if (vpnActive && !next) {
                                            requestStrictChallenge(
                                                AppI18n.tr("Turn Off Local DNS Blocker"),
                                                AppI18n.tr("Disabling the on-device DNS web blocker requires a 5-minute wait and 10 math problems.")
                                            ) {
                                                onToggleDnsVpn(false)
                                            }
                                        } else {
                                            onToggleDnsVpn(next)
                                        }
                                    }
                                )
                            }

                            Spacer(Modifier.height(14.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                WebBlockerCategory.entries.forEach { cat ->
                                    val selected = cat in settings.webBlockerCategories
                                    val presetCount = remember(filterRulesVersion, cat) {
                                        domainFilter.getPresetCount(cat)
                                    }
                                    val countLabel = if (cat == WebBlockerCategory.ADULT && presetCount >= 1000) {
                                        "${numberFormat.format(presetCount)}+"
                                    } else {
                                        numberFormat.format(presetCount)
                                    }
                                    LiquidChip(
                                        label = "${AppI18n.tr(cat.title)} ($countLabel)",
                                        selected = selected,
                                        onClick = {
                                            if (selected) {
                                                requestStrictChallenge(
                                                    AppI18n.tr("Turn Off ${cat.title} Filter"),
                                                    AppI18n.tr("Disabling ${cat.title} DNS blocking requires a 5-minute wait and 10 math problems.")
                                                ) {
                                                    onUpdateSettings { s ->
                                                        s.copy(webBlockerCategories = s.webBlockerCategories - cat)
                                                    }
                                                }
                                            } else {
                                                onUpdateSettings { s ->
                                                    s.copy(webBlockerCategories = s.webBlockerCategories + cat)
                                                }
                                            }
                                        }
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = newDomainInput,
                                    onValueChange = { newDomainInput = it },
                                    placeholder = { Text(AppI18n.tr("Add custom domain (e.g. example.com)")) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                LiquidIconButton(
                                    onClick = {
                                        val norm = DomainFilter.normalizeDomain(newDomainInput)
                                        if (norm != null) {
                                            onUpdateSettings { s -> s.copy(webBlockerCustomDomains = s.webBlockerCustomDomains + norm) }
                                            newDomainInput = ""
                                        }
                                    },
                                    size = 48.dp,
                                    accent = true
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = AppI18n.tr("Add domain"))
                                }
                            }

                            if (settings.webBlockerCustomDomains.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    settings.webBlockerCustomDomains.sorted().forEach { domain ->
                                        GlassPillBadge(
                                            onClick = {
                                                requestStrictChallenge(
                                                    AppI18n.tr("Unblock $domain"),
                                                    AppI18n.tr("Removing $domain from your DNS blocklist requires a 5-minute wait and 10 math problems.")
                                                ) {
                                                    onUpdateSettings { s -> s.copy(webBlockerCustomDomains = s.webBlockerCustomDomains - domain) }
                                                }
                                            }
                                        ) {
                                            Text(domain, style = MaterialTheme.typography.labelSmall)
                                            Icon(Icons.Rounded.Close, contentDescription = AppI18n.tr("Remove"), modifier = Modifier.size(13.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                right = {
                    // Detailed Native App Timers & Controls (daily caps, session limits, cooldowns, launch caps)
                    NativeAppTimersSection(
                        settings = settings,
                        onUpsertTimer = { rule ->
                            onUpdateSettings { s ->
                                val platform = Platform.fromPackage(rule.packageName)
                                val updatedBudgets = if (platform != null) {
                                    s.platformDailyBudgets + (platform.key to if (rule.enabled) rule.dailyLimitMinutes else 0)
                                } else {
                                    s.platformDailyBudgets
                                }
                                val updatedBlocked = if (rule.enabled && rule.blockAllDay) {
                                    s.blockedNativePackages + rule.packageName
                                } else {
                                    s.blockedNativePackages - rule.packageName
                                }
                                s.copy(
                                    nativeAppTimers = s.nativeAppTimers + (rule.packageName to rule),
                                    platformDailyBudgets = updatedBudgets,
                                    blockedNativePackages = updatedBlocked
                                )
                            }
                        },
                        onRemoveTimer = { pkg ->
                            onUpdateSettings { s ->
                                val platform = Platform.fromPackage(pkg)
                                val updatedBudgets = if (platform != null) {
                                    s.platformDailyBudgets - platform.key
                                } else {
                                    s.platformDailyBudgets
                                }
                                s.copy(
                                    nativeAppTimers = s.nativeAppTimers - pkg,
                                    platformDailyBudgets = updatedBudgets,
                                    blockedNativePackages = s.blockedNativePackages - pkg
                                )
                            }
                        },
                        onRequestStrictChallenge = requestStrictChallenge
                    )

                    // Native Short-Form Shield + Notification Shield
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 26.dp
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.width(8.dp))
                                Text(AppI18n.tr("Native App Short-Form Shield"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(10.dp))
                            RuleToggleRow(
                                title = AppI18n.tr("Enable Native Short-Form Blocker"),
                                subtitle = AppI18n.tr("Auto-exit Reels, Shorts, Spotlight & FYP inside native apps"),
                                checked = settings.nativeShieldEnabled
                            ) { v ->
                                guardedShieldToggle(AppI18n.tr("Native Short-Form Blocker"), settings.nativeShieldEnabled, v) { next ->
                                    onUpdateSettings { it.copy(nativeShieldEnabled = next) }
                                }
                            }

                            if (settings.nativeShieldEnabled) {
                                RuleToggleRow(AppI18n.tr("Instagram Reels"), AppI18n.tr("Back out of native Reels player"), settings.nativeIgBlockReels) { v ->
                                    guardedShieldToggle(AppI18n.tr("Instagram Reels Shield"), settings.nativeIgBlockReels, v) { next ->
                                        onUpdateSettings { it.copy(nativeIgBlockReels = next) }
                                    }
                                }
                                RuleToggleRow(AppI18n.tr("Instagram Explore"), AppI18n.tr("Block Explore search grid"), settings.nativeIgBlockExplore) { v ->
                                    guardedShieldToggle(AppI18n.tr("Instagram Explore Shield"), settings.nativeIgBlockExplore, v) { next ->
                                        onUpdateSettings { it.copy(nativeIgBlockExplore = next) }
                                    }
                                }
                                RuleToggleRow(AppI18n.tr("Instagram 'All Caught Up'"), AppI18n.tr("Stop scrolling when suggested feed starts"), settings.nativeIgCaughtUp) { v ->
                                    guardedShieldToggle(AppI18n.tr("Instagram 'All Caught Up'"), settings.nativeIgCaughtUp, v) { next ->
                                        onUpdateSettings { it.copy(nativeIgCaughtUp = next) }
                                    }
                                }
                                RuleToggleRow(AppI18n.tr("YouTube Shorts"), AppI18n.tr("Exit native YouTube Shorts immediately"), settings.nativeYtBlockShorts) { v ->
                                    guardedShieldToggle(AppI18n.tr("YouTube Shorts Shield"), settings.nativeYtBlockShorts, v) { next ->
                                        onUpdateSettings { it.copy(nativeYtBlockShorts = next) }
                                    }
                                }
                                RuleToggleRow(AppI18n.tr("TikTok For You / Live / Shop"), AppI18n.tr("Block native TikTok distraction tabs"), settings.nativeTtBlockFyp) { v ->
                                    guardedShieldToggle(AppI18n.tr("TikTok Distraction Shield"), settings.nativeTtBlockFyp, v) { next ->
                                        onUpdateSettings { it.copy(nativeTtBlockFyp = next, nativeTtBlockLive = next, nativeTtBlockShop = next) }
                                    }
                                }
                                RuleToggleRow(AppI18n.tr("Snapchat Spotlight & Discover"), AppI18n.tr("Keep native Snapchat focused on Chats"), settings.nativeSnapBlockSpotlight) { v ->
                                    guardedShieldToggle(AppI18n.tr("Snapchat Spotlight Shield"), settings.nativeSnapBlockSpotlight, v) { next ->
                                        onUpdateSettings { it.copy(nativeSnapBlockSpotlight = next, nativeSnapBlockDiscover = next) }
                                    }
                                }
                                RuleToggleRow(AppI18n.tr("Facebook Reels"), AppI18n.tr("Auto-exit native Facebook Reels tab & player"), settings.nativeFbBlockReels) { v ->
                                    guardedShieldToggle(AppI18n.tr("Facebook Reels Shield"), settings.nativeFbBlockReels, v) { next ->
                                        onUpdateSettings { it.copy(nativeFbBlockReels = next) }
                                    }
                                }
                                RuleToggleRow(AppI18n.tr("X / Twitter For You & Explore"), AppI18n.tr("Block native X algorithmic tabs"), settings.nativeTwBlockForYou) { v ->
                                    guardedShieldToggle(AppI18n.tr("X / Twitter Shield"), settings.nativeTwBlockForYou, v) { next ->
                                        onUpdateSettings { it.copy(nativeTwBlockForYou = next, nativeTwBlockExplore = next) }
                                    }
                                }
                            }

                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.width(8.dp))
                                Text(AppI18n.tr("Notification Shield"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(6.dp))
                            RuleToggleRow(
                                title = AppI18n.tr("Redirect Social Notifications"),
                                subtitle = AppI18n.tr("Rewrite native social alerts to open safely inside SocialBlock"),
                                checked = settings.notificationShieldEnabled
                            ) { v ->
                                guardedShieldToggle(AppI18n.tr("Notification Shield"), settings.notificationShieldEnabled, v) { next ->
                                    onUpdateSettings { it.copy(notificationShieldEnabled = next) }
                                }
                            }
                        }
                    }
                }
            )
        }
    }

    pendingStrictAction?.let { action ->
        StrictDisableChallengeDialog(
            action = action,
            onDismiss = { pendingStrictAction = null }
        )
    }
}
