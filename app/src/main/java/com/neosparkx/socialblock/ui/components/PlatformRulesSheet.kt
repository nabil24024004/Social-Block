package com.neosparkx.socialblock.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.model.PlatformWebRules
import com.neosparkx.socialblock.ui.glass.LiquidGlassSubCard
import com.neosparkx.socialblock.ui.glass.LiquidIconButton
import com.neosparkx.socialblock.ui.glass.LiquidSlider
import com.neosparkx.socialblock.ui.glass.LiquidToggle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlatformRulesSheet(
    platform: Platform,
    settings: AppSettingsState,
    onUpdateRules: (PlatformWebRules) -> Unit,
    onUpdateBudgetMinutes: (Int) -> Unit,
    onToggleBlockNative: (Boolean) -> Unit,
    onAddIgSlot: (String) -> Unit,
    onRemoveIgSlot: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val r = settings.webRules
    val budget = settings.platformDailyBudgets[platform.key] ?: 0
    val nativeBlocked = platform.nativePackages.any { it in settings.blockedNativePackages }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = "${platform.displayName} Controls",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Fine-tune WebView filters, native app redirection, and daily budget.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(16.dp))

            RuleToggleRow(
                title = "Block Native ${platform.displayName} App",
                subtitle = "Redirect native app launches into this clean SocialBlock WebView",
                checked = nativeBlocked,
                onCheckedChange = onToggleBlockNative
            )

            Spacer(Modifier.height(12.dp))
            Text(
                text = if (budget == 0) "Daily Time Budget: Unlimited" else "Daily Time Budget: $budget min / day",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            LiquidSlider(
                value = budget.toFloat(),
                onValueChange = { onUpdateBudgetMinutes(it.toInt()) },
                valueRange = 0f..180f,
                stepSize = 15f
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
            )

            when (platform) {
                Platform.INSTAGRAM -> {
                    RuleToggleRow("Block Reels", "Hide Reels tab, feed reels & /reels/ routes", r.igBlockReels) {
                        onUpdateRules(r.copy(igBlockReels = it))
                    }
                    RuleToggleRow("Block Explore", "Hide Explore grid & discovery tab", r.igBlockExplore) {
                        onUpdateRules(r.copy(igBlockExplore = it))
                    }
                    RuleToggleRow("Block Stories", "Hide Stories tray at top of feed", r.igBlockStories) {
                        onUpdateRules(r.copy(igBlockStories = it))
                    }
                    RuleToggleRow("Block Home Feed", "Keep feed muted so you only check intentionally", r.igBlockFeed) {
                        onUpdateRules(r.copy(igBlockFeed = it))
                    }
                    RuleToggleRow("Block Suggested Posts", "Remove 'Suggested for you' algorithm cards", r.igBlockSuggested) {
                        onUpdateRules(r.copy(igBlockSuggested = it))
                    }
                    RuleToggleRow("Block Feed Ads", "Hide Sponsored feed cards", r.igBlockAds) {
                        onUpdateRules(r.copy(igBlockAds = it))
                    }
                    RuleToggleRow("Block Story Ads", "Filter sponsored items inside Stories", r.igBlockStoryAds) {
                        onUpdateRules(r.copy(igBlockStoryAds = it))
                    }
                    RuleToggleRow("DMs Only Mode", "Lock Instagram directly to Direct Messages inbox", r.igDmsOnly) {
                        onUpdateRules(r.copy(igDmsOnly = it))
                    }
                    RuleToggleRow("Dismiss 'Use App' Banner", "Auto-remove Instagram's open-in-app nags (V5)", r.igDismissUseAppBanner) {
                        onUpdateRules(r.copy(igDismissUseAppBanner = it))
                    }
                    RuleToggleRow("Session Activity Banner", "Show posts viewed vs ads/suggested blocked", r.igSessionBannerEnabled) {
                        onUpdateRules(r.copy(igSessionBannerEnabled = it))
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                    )
                    Text(
                        text = "Multi-Account Slots (${settings.igAccountSlots.size}/10)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    var newSlotName by remember { mutableStateOf("") }
                    settings.igAccountSlots.forEach { slot ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Slot ${slot.slotIndex + 1}: ${slot.label}", style = MaterialTheme.typography.bodyMedium)
                            if (settings.igAccountSlots.size > 1) {
                                LiquidIconButton(
                                    onClick = { onRemoveIgSlot(slot.slotIndex) },
                                    size = 34.dp
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove slot", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    if (settings.igAccountSlots.size < 10) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newSlotName,
                                onValueChange = { newSlotName = it },
                                placeholder = { Text("Account label (e.g. Work)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            LiquidIconButton(
                                onClick = {
                                    onAddIgSlot(newSlotName.trim())
                                    newSlotName = ""
                                },
                                size = 46.dp,
                                accent = true
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add")
                            }
                        }
                    }
                }

                Platform.YOUTUBE -> {
                    RuleToggleRow("Block Shorts", "Hide Shorts shelf, Shorts tab & /shorts/ player", r.ytBlockShorts) {
                        onUpdateRules(r.copy(ytBlockShorts = it))
                    }
                    RuleToggleRow("Hide Recommendations", "Remove home feed grid & up-next rabbit holes", r.ytBlockRecommendations) {
                        onUpdateRules(r.copy(ytBlockRecommendations = it))
                    }
                    RuleToggleRow("Search-Only Mode", "Open straight to a clean search bar", r.ytSearchOnly) {
                        onUpdateRules(r.copy(ytSearchOnly = it))
                    }
                    RuleToggleRow("Block Ads", "Auto-skip & hide sponsored video cards", r.ytBlockAds) {
                        onUpdateRules(r.copy(ytBlockAds = it))
                    }
                    RuleToggleRow("Background Audio Play", "Keep audio playing when minimized or screen locked", r.ytBackgroundPlay) {
                        onUpdateRules(r.copy(ytBackgroundPlay = it))
                    }
                }

                Platform.FACEBOOK -> {
                    RuleToggleRow("Block Reels Tab & Home Shelf", "Hide Reels nav tab, inline Home Reels carousel & /reel/ links", r.fbBlockReels) {
                        onUpdateRules(r.copy(fbBlockReels = it))
                    }
                    RuleToggleRow("Block Ads & Sponsored", "React-proof Sponsored & Ad post filter", r.fbBlockAds) {
                        onUpdateRules(r.copy(fbBlockAds = it))
                    }
                    RuleToggleRow("Only My Network", "Hide Suggested for You algorithmic cards", r.fbOnlyMyNetwork) {
                        onUpdateRules(r.copy(fbOnlyMyNetwork = it))
                    }
                    RuleToggleRow("Marketplace-Only Mode", "Redirect directly to Facebook Marketplace", r.fbMarketplaceMode) {
                        onUpdateRules(r.copy(fbMarketplaceMode = it))
                    }
                    RuleToggleRow("Hide Home Tab", "Remove main feed tab", r.fbHideHome) {
                        onUpdateRules(r.copy(fbHideHome = it))
                    }
                    RuleToggleRow("Hide People / Friends", "Remove Friends tab", r.fbHidePeople) {
                        onUpdateRules(r.copy(fbHidePeople = it))
                    }
                    RuleToggleRow("Hide Messenger Tab", "Remove Messenger shortcut", r.fbHideMessenger) {
                        onUpdateRules(r.copy(fbHideMessenger = it))
                    }
                    RuleToggleRow("Hide Notifications", "Remove Notifications bell", r.fbHideNotifications) {
                        onUpdateRules(r.copy(fbHideNotifications = it))
                    }
                    RuleToggleRow("Hide Marketplace", "Remove Marketplace tab", r.fbHideMarketplace) {
                        onUpdateRules(r.copy(fbHideMarketplace = it))
                    }
                }

                Platform.TIKTOK -> {
                    RuleToggleRow("DMs-Only Mode", "Redirect straight to TikTok Messages", r.ttDmsOnly) {
                        onUpdateRules(r.copy(ttDmsOnly = it))
                    }
                    RuleToggleRow("Block Explore", "Hide Explore discovery feed", r.ttBlockExplore) {
                        onUpdateRules(r.copy(ttBlockExplore = it))
                    }
                    RuleToggleRow("Block Live", "Hide Live streams tab", r.ttBlockLive) {
                        onUpdateRules(r.copy(ttBlockLive = it))
                    }
                    RuleToggleRow("Block Shop", "Hide TikTok Shop", r.ttBlockShop) {
                        onUpdateRules(r.copy(ttBlockShop = it))
                    }
                    RuleToggleRow("Block Search", "Remove search input", r.ttBlockSearch) {
                        onUpdateRules(r.copy(ttBlockSearch = it))
                    }
                    RuleToggleRow("Block Upload", "Hide Upload button", r.ttBlockUpload) {
                        onUpdateRules(r.copy(ttBlockUpload = it))
                    }
                }

                Platform.TWITTER -> {
                    RuleToggleRow("Block 'For You' Feed", "Auto-switch to chronological Following tab", r.twBlockForYou) {
                        onUpdateRules(r.copy(twBlockForYou = it))
                    }
                    RuleToggleRow("Block Trending / Explore", "Hide Trending sidebar & Explore tab", r.twBlockTrending) {
                        onUpdateRules(r.copy(twBlockTrending = it))
                    }
                    RuleToggleRow("Block Promoted Tweets", "Filter sponsored posts", r.twBlockPromoted) {
                        onUpdateRules(r.copy(twBlockPromoted = it))
                    }
                    RuleToggleRow("Grayscale Mode", "Desaturate feed to lower dopamine pull", r.twGrayscale) {
                        onUpdateRules(r.copy(twGrayscale = it))
                    }
                }

                Platform.LINKEDIN -> {
                    RuleToggleRow("Block LinkedIn News", "Hide News modules", r.liBlockNews) {
                        onUpdateRules(r.copy(liBlockNews = it))
                    }
                    RuleToggleRow("Block Games", "Hide LinkedIn puzzle games", r.liBlockGames) {
                        onUpdateRules(r.copy(liBlockGames = it))
                    }
                    RuleToggleRow("Block Promoted Posts", "Filter Sponsored feed updates", r.liBlockPromoted) {
                        onUpdateRules(r.copy(liBlockPromoted = it))
                    }
                    RuleToggleRow("Grayscale Mode", "Render LinkedIn in monochrome", r.liGrayscale) {
                        onUpdateRules(r.copy(liGrayscale = it))
                    }
                }

                Platform.SNAPCHAT -> {
                    RuleToggleRow("Block Spotlight", "Hide & redirect Snapchat Spotlight", r.snapBlockSpotlight) {
                        onUpdateRules(r.copy(snapBlockSpotlight = it))
                    }
                    RuleToggleRow("Block Discover", "Hide Discover publisher stories", r.snapBlockDiscover) {
                        onUpdateRules(r.copy(snapBlockDiscover = it))
                    }
                    RuleToggleRow("Block Download Prompts", "Remove app install overlays", r.snapBlockDownloadPrompts) {
                        onUpdateRules(r.copy(snapBlockDownloadPrompts = it))
                    }
                    RuleToggleRow("Snapchat V2 Chat Engine", "Enhanced chat/story desktop framing", r.snapV2Enabled) {
                        onUpdateRules(r.copy(snapV2Enabled = it))
                    }
                    RuleToggleRow("Snapchat V3 Camera Polish", "ServiceWorker mock & camera reswap", r.snapV3Enabled) {
                        onUpdateRules(r.copy(snapV3Enabled = it))
                    }
                }

                Platform.REDDIT -> {
                    RuleToggleRow("Block r/popular", "Redirect Popular feed to Home", r.redditBlockPopular) {
                        onUpdateRules(r.copy(redditBlockPopular = it))
                    }
                    RuleToggleRow("Block News Tab", "Hide Reddit News tab", r.redditBlockNews) {
                        onUpdateRules(r.copy(redditBlockNews = it))
                    }
                    RuleToggleRow("Block Latest Tab", "Hide Latest infinite feed", r.redditBlockLatest) {
                        onUpdateRules(r.copy(redditBlockLatest = it))
                    }
                }
            }
        }
    }
}

@Composable
fun RuleToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    LiquidGlassSubCard(
        cornerRadius = 16.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LiquidToggle(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
