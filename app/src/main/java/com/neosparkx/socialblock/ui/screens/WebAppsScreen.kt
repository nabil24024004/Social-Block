package com.neosparkx.socialblock.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.ui.adaptive.LocalAdaptiveWindowInfo
import com.neosparkx.socialblock.ui.glass.GlassPillBadge
import com.neosparkx.socialblock.ui.glass.LiquidGlassCard
import com.neosparkx.socialblock.ui.glass.LiquidIconButton
import com.neosparkx.socialblock.ui.glass.LiquidSlider
import com.neosparkx.socialblock.ui.glass.LiquidToggle
import com.neosparkx.socialblock.ui.theme.SocialBlockColors

@Composable
fun WebAppsScreen(
    settings: AppSettingsState,
    onOpenPlatform: (Platform) -> Unit,
    onOpenPlatformRules: (Platform) -> Unit,
    onToggleWebDarkMode: (Boolean) -> Unit,
    onToggleClassicIcons: (Boolean) -> Unit,
    onUpdateShortFormAllowance: (Int) -> Unit
) {
    val adaptive = LocalAdaptiveWindowInfo.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = adaptive.screenContentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Sanitized Web Apps",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Use your favorite platforms without Reels, Shorts, Spotlight, ads, or infinite algorithmic traps.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (adaptive.useTwoPaneLayout) {
            val rows = Platform.entries.chunked(2)
            items(rows, key = { pair -> pair.joinToString("_") { it.key } }) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    pair.forEach { platform ->
                        WebAppPlatformCard(
                            platform = platform,
                            settings = settings,
                            onOpenPlatform = onOpenPlatform,
                            onOpenPlatformRules = onOpenPlatformRules,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(Platform.entries, key = { it.key }) { platform ->
                WebAppPlatformCard(
                    platform = platform,
                    settings = settings,
                    onOpenPlatform = onOpenPlatform,
                    onOpenPlatformRules = onOpenPlatformRules,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Global WebView Settings Card
        item {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 26.dp
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "WebView Engine Preferences",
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
                            Text("Force Dark Mode in Web Apps", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "4-strategy CSS & algorithmic darkening",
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
                            Text("Classic Icon Pack", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Toggle between painted artwork & classic icons",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LiquidToggle(checked = settings.useClassicIcons, onCheckedChange = onToggleClassicIcons)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = if (settings.shortFormAllowanceMinutes == 0) {
                            "Daily Short-Form Allowance: Strictly Blocked (0m)"
                        } else {
                            "Daily Short-Form Allowance: ${settings.shortFormAllowanceMinutes} min / day"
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
    onOpenPlatform: (Platform) -> Unit,
    onOpenPlatformRules: (Platform) -> Unit,
    modifier: Modifier = Modifier
) {
    val summary = buildActiveRulesSummary(platform, settings)
    val nativeBlocked = platform.nativePackages.any { it in settings.blockedNativePackages }
    LiquidGlassCard(
        modifier = modifier,
        cornerRadius = 24.dp,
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
                        maxLines = 1
                    )
                    if (nativeBlocked) {
                        GlassPillBadge(accent = true) {
                            Text(
                                text = "Native Blocked",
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            LiquidIconButton(
                onClick = { onOpenPlatformRules(platform) },
                size = 38.dp
            ) {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = "Configure ${platform.displayName}",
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
                    contentDescription = "Open ${platform.displayName}",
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
            if (r.igDmsOnly) tags += "DMs Only"
            if (r.igBlockReels) tags += "No Reels"
            if (r.igBlockExplore) tags += "No Explore"
            if (r.igBlockAds) tags += "No Ads"
            tags += "${s.igAccountSlots.size} Slot${if (s.igAccountSlots.size > 1) "s" else ""}"
        }
        Platform.YOUTUBE -> {
            if (r.ytBlockShorts) tags += "No Shorts"
            if (r.ytSearchOnly) tags += "Search Only"
            if (r.ytBackgroundPlay) tags += "Bg Audio"
            if (r.ytBlockAds) tags += "Ad Skip"
        }
        Platform.TIKTOK -> {
            if (r.ttDmsOnly) tags += "DMs Only"
            if (r.ttBlockLive) tags += "No Live"
            if (r.ttBlockShop) tags += "No Shop"
        }
        Platform.SNAPCHAT -> {
            if (r.snapBlockSpotlight) tags += "No Spotlight"
            if (r.snapBlockDiscover) tags += "No Discover"
            if (r.snapV3Enabled) tags += "Desktop Cam"
        }
        Platform.TWITTER -> {
            if (r.twBlockForYou) tags += "Following Only"
            if (r.twBlockTrending) tags += "No Trending"
            if (r.twGrayscale) tags += "Grayscale"
        }
        Platform.FACEBOOK -> {
            if (r.fbBlockReels) tags += "No Reels"
            if (r.fbMarketplaceMode) tags += "Marketplace Only"
            if (r.fbBlockAds) tags += "No Ads"
            if (r.fbOnlyMyNetwork) tags += "Network Only"
        }
        Platform.LINKEDIN -> {
            if (r.liBlockNews) tags += "No News"
            if (r.liBlockGames) tags += "No Games"
            if (r.liBlockPromoted) tags += "No Promoted"
        }
        Platform.REDDIT -> {
            if (r.redditBlockPopular) tags += "No r/popular"
            if (r.redditBlockNews) tags += "No News"
        }
    }
    return tags.ifEmpty { listOf("Standard clean browser") }.joinToString(" • ")
}
