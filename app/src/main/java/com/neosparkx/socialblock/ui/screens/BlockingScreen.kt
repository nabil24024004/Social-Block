package com.neosparkx.socialblock.ui.screens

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.neosparkx.socialblock.model.WebBlockerCategory
import com.neosparkx.socialblock.ui.adaptive.AdaptiveTwoPaneSection
import com.neosparkx.socialblock.ui.adaptive.LocalAdaptiveWindowInfo
import com.neosparkx.socialblock.ui.components.RuleToggleRow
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
    var customHardMode by remember { mutableStateOf(settings.hardcoreMode) }
    var newDomainInput by remember { mutableStateOf("") }

    val adaptive = LocalAdaptiveWindowInfo.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = adaptive.screenContentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Focus & Blocking",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Lock distracting native apps, kill short-form feeds, and block distraction domains via local DNS.",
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
                                text = if (blockBoxActive) "BLOCK BOX LOCKED" else "FOCUS SHIELD ACTIVE",
                                style = MaterialTheme.typography.labelMedium,
                                color = SocialBlockColors.Accent,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = when {
                                    blockBoxActive && blockBoxRemMin > 0 -> "$blockBoxRemMin min left • Strict Hard Mode lockbox"
                                    blockBoxActive -> "Strict Hard Mode lockbox active"
                                    else -> "$focusRemMin minutes remaining"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LiquidButton(
                            onClick = { if (blockBoxActive) onStopBlockBox() else onStopFocus() },
                            style = LiquidButtonStyle.SecondaryGlass,
                            height = 42.dp
                        ) {
                            Text(
                                text = if (blockBoxActive) "Unlock" else "End",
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
                    text = "Focus Presets",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(FocusPreset.defaults, key = { it.id }) { preset ->
                        LiquidGlassCard(
                            modifier = Modifier.width(172.dp),
                            cornerRadius = 24.dp,
                            onClick = { onStartFocus(preset.durationMinutes, preset.id, customHardMode) }
                        ) {
                            Image(
                                painter = painterResource(preset.artworkRes),
                                contentDescription = preset.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(92.dp)
                                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                            )
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = preset.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = preset.subtitle,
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
                                Text("Custom Focus Timer", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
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
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Hard Mode Challenge", style = MaterialTheme.typography.bodyMedium)
                                }
                                LiquidToggle(checked = customHardMode, onCheckedChange = { customHardMode = it })
                            }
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
                                                if (blockBoxRemMin > 0) "Block Box Active • ${blockBoxRemMin}m remaining"
                                                else "Block Box Active"
                                            } else {
                                                "What is Block Box?"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (blockBoxActive) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "A strict lockbox that locks all native social apps for the timer and always enforces your Hard Mode unlock challenge if opened early.",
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
                                        if (focusActive) onStopFocus()
                                        else onStartFocus(customMinutes, "custom", customHardMode)
                                    },
                                    style = if (focusActive || blockBoxActive) LiquidButtonStyle.SecondaryGlass else LiquidButtonStyle.Accent,
                                    height = 48.dp,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = if (focusActive) "End Focus" else "Start Focus",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                LiquidButton(
                                    onClick = {
                                        if (blockBoxActive) onStopBlockBox()
                                        else onStartBlockBox(customMinutes)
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
                                        text = if (blockBoxActive) "Unlock Box" else "Lock Block Box",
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
                            Text("Hard Mode Unlock Friction", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HardcoreChallengeType.entries.forEach { type ->
                                    LiquidChip(
                                        label = type.title,
                                        selected = settings.hardcoreChallengeType == type,
                                        onClick = {
                                            onUpdateSettings { it.copy(hardcoreChallengeType = type) }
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
                                        Text("Local DNS Web Blocker", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = if (vpnActive) {
                                                "Active • ${domainFilter.getActiveDomainCount()} domains • $vpnBlockedCount blocked"
                                            } else {
                                                "On-device DNS filter (zero external VPN servers)"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (vpnActive) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                LiquidToggle(checked = vpnActive, onCheckedChange = onToggleDnsVpn)
                            }

                            Spacer(Modifier.height(14.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                WebBlockerCategory.entries.forEach { cat ->
                                    val selected = cat in settings.webBlockerCategories
                                    LiquidChip(
                                        label = "${cat.title} (${domainFilter.getPresetCount(cat)})",
                                        selected = selected,
                                        onClick = {
                                            onUpdateSettings { s ->
                                                val next = if (selected) s.webBlockerCategories - cat else s.webBlockerCategories + cat
                                                s.copy(webBlockerCategories = next)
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
                                    placeholder = { Text("Add custom domain (e.g. reddit.com)") },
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
                                    Icon(Icons.Rounded.Add, contentDescription = "Add domain")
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
                                                onUpdateSettings { s -> s.copy(webBlockerCustomDomains = s.webBlockerCustomDomains - domain) }
                                            }
                                        ) {
                                            Text(domain, style = MaterialTheme.typography.labelSmall)
                                            Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(13.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                right = {
                    // Native Short-Form Shield + Notification Shield
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 26.dp
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.width(8.dp))
                                Text("Native App Short-Form Shield", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(10.dp))
                            RuleToggleRow(
                                title = "Enable Native Short-Form Blocker",
                                subtitle = "Auto-exit Reels, Shorts, Spotlight & FYP inside native apps",
                                checked = settings.nativeShieldEnabled
                            ) { v -> onUpdateSettings { it.copy(nativeShieldEnabled = v) } }

                            if (settings.nativeShieldEnabled) {
                                RuleToggleRow("Instagram Reels", "Back out of native Reels player", settings.nativeIgBlockReels) { v ->
                                    onUpdateSettings { it.copy(nativeIgBlockReels = v) }
                                }
                                RuleToggleRow("Instagram Explore", "Block Explore search grid", settings.nativeIgBlockExplore) { v ->
                                    onUpdateSettings { it.copy(nativeIgBlockExplore = v) }
                                }
                                RuleToggleRow("Instagram 'All Caught Up'", "Stop scrolling when suggested feed starts", settings.nativeIgCaughtUp) { v ->
                                    onUpdateSettings { it.copy(nativeIgCaughtUp = v) }
                                }
                                RuleToggleRow("YouTube Shorts", "Exit native YouTube Shorts immediately", settings.nativeYtBlockShorts) { v ->
                                    onUpdateSettings { it.copy(nativeYtBlockShorts = v) }
                                }
                                RuleToggleRow("TikTok For You / Live / Shop", "Block native TikTok distraction tabs", settings.nativeTtBlockFyp) { v ->
                                    onUpdateSettings { it.copy(nativeTtBlockFyp = v, nativeTtBlockLive = v, nativeTtBlockShop = v) }
                                }
                                RuleToggleRow("Snapchat Spotlight & Discover", "Keep native Snapchat focused on Chats", settings.nativeSnapBlockSpotlight) { v ->
                                    onUpdateSettings { it.copy(nativeSnapBlockSpotlight = v, nativeSnapBlockDiscover = v) }
                                }
                                RuleToggleRow("Facebook Reels", "Auto-exit native Facebook Reels tab & player", settings.nativeFbBlockReels) { v ->
                                    onUpdateSettings { it.copy(nativeFbBlockReels = v) }
                                }
                                RuleToggleRow("X / Twitter For You & Explore", "Block native X algorithmic tabs", settings.nativeTwBlockForYou) { v ->
                                    onUpdateSettings { it.copy(nativeTwBlockForYou = v, nativeTwBlockExplore = v) }
                                }
                            }

                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.width(8.dp))
                                Text("Notification Shield", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(6.dp))
                            RuleToggleRow(
                                title = "Redirect Social Notifications",
                                subtitle = "Rewrite native social alerts to open safely inside SocialBlock",
                                checked = settings.notificationShieldEnabled
                            ) { v -> onUpdateSettings { it.copy(notificationShieldEnabled = v) } }
                        }
                    }
                }
            )
        }
    }
}
