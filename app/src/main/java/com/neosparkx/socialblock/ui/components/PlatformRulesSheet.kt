package com.neosparkx.socialblock.ui.components

import com.neosparkx.socialblock.i18n.AppI18n

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.model.PlatformWebRules
import com.neosparkx.socialblock.ui.glass.GlassPillBadge
import com.neosparkx.socialblock.ui.glass.LiquidButton
import com.neosparkx.socialblock.ui.glass.LiquidButtonStyle
import com.neosparkx.socialblock.ui.glass.LiquidGlassSubCard
import com.neosparkx.socialblock.ui.glass.LiquidIconButton
import com.neosparkx.socialblock.ui.glass.LiquidSlider
import com.neosparkx.socialblock.ui.glass.LiquidToggle
import com.neosparkx.socialblock.ui.theme.SocialBlockColors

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

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    val topSafeInsets = WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top)
    val consumeInnerOverscroll = remember(scrollState) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset = if (available.y < 0f || scrollState.maxValue > 0) Offset(0f, available.y) else Offset.Zero

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity
            ): Velocity = if (available.y < 0f || scrollState.maxValue > 0) Velocity(0f, available.y) else Velocity.Zero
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
            // Fixed Sheet Header with explicit "Done" button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = AppI18n.tr("${platform.displayName} Settings"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when (platform) {
                            Platform.INSTAGRAM -> AppI18n.tr("Chronological, friend-focused Instagram filters.")
                            Platform.FACEBOOK -> AppI18n.tr("Chronological, friend-focused Facebook filters.")
                            else -> AppI18n.tr("Fine-tune WebView filters, native app redirect, and daily budget.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LiquidButton(
                    onClick = onDismiss,
                    style = LiquidButtonStyle.Accent,
                    height = 40.dp
                ) {
                    Text(
                        text = AppI18n.tr("Done"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Smoothly scrollable settings body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .nestedScroll(consumeInnerOverscroll)
                    .verticalScroll(scrollState)
            ) {
                when (platform) {
                    Platform.INSTAGRAM -> {
                        // Section 1: Always On (Core Toggles)
                        SettingsSectionHeader(
                            title = AppI18n.tr("Always On"),
                            badge = AppI18n.tr("Core Shield"),
                            accent = true
                        )
                        Spacer(Modifier.height(4.dp))
                        RuleToggleRow(
                            title = AppI18n.tr("Block Reels"),
                            subtitle = "Strip Reels tab & Reels feed; shared DM Reels stay viewable with scroll-lock",
                            checked = r.igBlockReels
                        ) {
                            onUpdateRules(r.copy(igBlockReels = it))
                        }
                        RuleToggleRow(
                            title = AppI18n.tr("Block Explore (Search Mode)"),
                            subtitle = AppI18n.tr("Disable algorithmic Explore grid while keeping Search active"),
                            checked = r.igBlockExplore
                        ) {
                            onUpdateRules(r.copy(igBlockExplore = it))
                        }

                        Spacer(Modifier.height(14.dp))

                        // Section 2: Pro Settings (All Unlocked On-Device)
                        SettingsSectionHeader(
                            title = AppI18n.tr("Pro Settings"),
                            badge = AppI18n.tr("Unlocked"),
                            accent = true,
                            useSparkle = true
                        )
                        Spacer(Modifier.height(4.dp))
                        RuleToggleRow(
                            title = AppI18n.tr("Favorites"),
                            subtitle = AppI18n.tr("Open Home feed directly in your chronological Favorites list"),
                            checked = r.igFavoritesOnly
                        ) {
                            onUpdateRules(r.copy(igFavoritesOnly = it))
                        }
                        RuleToggleRow(
                            title = AppI18n.tr("Hide Ads & Suggested"),
                            subtitle = AppI18n.tr("Remove Sponsored/Suggested posts & lock scroll at 'You're all caught up'"),
                            checked = r.igBlockAds && r.igBlockSuggested
                        ) { enabled ->
                            onUpdateRules(
                                r.copy(
                                    igBlockAds = enabled,
                                    igBlockSuggested = enabled,
                                    igCatchUpScrollWall = enabled
                                )
                            )
                        }
                        RuleToggleRow(
                            title = AppI18n.tr("Block story ads"),
                            subtitle = AppI18n.tr("Automatically skip sponsored ads while viewing Stories"),
                            checked = r.igBlockStoryAds
                        ) {
                            onUpdateRules(r.copy(igBlockStoryAds = it))
                        }
                        RuleToggleRow(
                            title = AppI18n.tr("Hide comments"),
                            subtitle = AppI18n.tr("Hide comment buttons, comment counts & comment threads"),
                            checked = r.igHideComments
                        ) {
                            onUpdateRules(r.copy(igHideComments = it))
                        }
                        RuleToggleRow(
                            title = AppI18n.tr("Hide captions"),
                            subtitle = AppI18n.tr("Hide post captions below photos and videos for calmer browsing"),
                            checked = r.igHideCaptions
                        ) {
                            onUpdateRules(r.copy(igHideCaptions = it))
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        // Section 3: Navigation, Anti-Scroll & Native Controls
                        SettingsSectionHeader(
                            title = AppI18n.tr("Navigation & Focus Controls"),
                            badge = null,
                            accent = false
                        )
                        Spacer(Modifier.height(4.dp))
                        RuleToggleRow(
                            title = AppI18n.tr("DM Scroll-Lock"),
                            subtitle = AppI18n.tr("View a shared Reel/post from chat, then auto-return on swipe past"),
                            checked = r.igDmScrollLock
                        ) {
                            onUpdateRules(r.copy(igDmScrollLock = it))
                        }
                        RuleToggleRow(
                            title = AppI18n.tr("Hide Bottom Navigation Bar"),
                            subtitle = AppI18n.tr("Hide bottom bar entirely (shows only Home, Search & Profile when off)"),
                            checked = r.igHideBottomNav
                        ) {
                            onUpdateRules(r.copy(igHideBottomNav = it))
                        }
                        RuleToggleRow(
                            title = AppI18n.tr("Block Native Instagram App"),
                            subtitle = AppI18n.tr("Redirect native app launches into this clean SocialBlock WebView"),
                            checked = nativeBlocked,
                            onCheckedChange = onToggleBlockNative
                        )
                        RuleToggleRow(AppI18n.tr("Block Stories"), AppI18n.tr("Hide Stories tray at top of feed"), r.igBlockStories) {
                            onUpdateRules(r.copy(igBlockStories = it))
                        }
                        RuleToggleRow(AppI18n.tr("Block Home Feed"), AppI18n.tr("Mute feed so you only check DMs & search"), r.igBlockFeed) {
                            onUpdateRules(r.copy(igBlockFeed = it))
                        }
                        RuleToggleRow(AppI18n.tr("DMs Only Mode"), AppI18n.tr("Lock Instagram directly to Direct Messages inbox"), r.igDmsOnly) {
                            onUpdateRules(r.copy(igDmsOnly = it))
                        }
                        RuleToggleRow(AppI18n.tr("Dismiss 'Use App' Banner"), AppI18n.tr("Auto-remove Instagram's open-in-app nags"), r.igDismissUseAppBanner) {
                            onUpdateRules(r.copy(igDismissUseAppBanner = it))
                        }
                        RuleToggleRow(AppI18n.tr("Session Activity Banner"), AppI18n.tr("Show posts viewed vs ads/suggested shielded"), r.igSessionBannerEnabled) {
                            onUpdateRules(r.copy(igSessionBannerEnabled = it))
                        }

                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (budget == 0) AppI18n.tr("Daily Time Budget: Unlimited") else AppI18n.tr("Daily Time Budget: $budget min / day"),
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
                        Text(
                            text = AppI18n.tr("Multi-Account Slots (${settings.igAccountSlots.size}/10)"),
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
                                Text(AppI18n.tr("Slot ${slot.slotIndex + 1}: ${slot.label}"), style = MaterialTheme.typography.bodyMedium)
                                if (settings.igAccountSlots.size > 1) {
                                    LiquidIconButton(
                                        onClick = { onRemoveIgSlot(slot.slotIndex) },
                                        size = 34.dp
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = AppI18n.tr("Remove slot"), modifier = Modifier.size(18.dp))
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
                                    placeholder = { Text(AppI18n.tr("Account label (e.g. Work)")) },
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
                                    Icon(Icons.Rounded.Add, contentDescription = AppI18n.tr("Add"))
                                }
                            }
                        }
                    }

                    Platform.FACEBOOK -> {
                        // Section 1: Always On (Core Toggles)
                        SettingsSectionHeader(
                            title = AppI18n.tr("Always On"),
                            badge = AppI18n.tr("Core Shield"),
                            accent = true
                        )
                        Spacer(Modifier.height(4.dp))
                        RuleToggleRow(
                            title = AppI18n.tr("Block Reels"),
                            subtitle = "Strip Reels/Video tabs, Home Reels shelves & Reels feed; shared chat Reels stay viewable with scroll-lock",
                            checked = r.fbBlockReels
                        ) {
                            onUpdateRules(r.copy(fbBlockReels = it))
                        }
                        RuleToggleRow(
                            title = AppI18n.tr("Block Explore (Search Mode)"),
                            subtitle = AppI18n.tr("Hide algorithmic Watch & discovery feeds while keeping Search active"),
                            checked = r.fbBlockExplore
                        ) {
                            onUpdateRules(r.copy(fbBlockExplore = it))
                        }

                        Spacer(Modifier.height(14.dp))

                        // Section 2: Pro Settings (All Unlocked On-Device)
                        SettingsSectionHeader(
                            title = AppI18n.tr("Pro Settings"),
                            badge = AppI18n.tr("Unlocked"),
                            accent = true,
                            useSparkle = true
                        )
                        Spacer(Modifier.height(4.dp))
                        RuleToggleRow(
                            title = AppI18n.tr("Hide Ads & Suggested"),
                            subtitle = AppI18n.tr("Remove Sponsored ads & Suggested posts while keeping public pages and groups visible"),
                            checked = r.fbBlockAds && r.fbBlockSuggested
                        ) { enabled ->
                            onUpdateRules(
                                r.copy(
                                    fbBlockAds = enabled,
                                    fbBlockSuggested = enabled,
                                    fbOnlyMyNetwork = false
                                )
                            )
                        }
                        RuleToggleRow(
                            title = AppI18n.tr("Caught-Up Scroll Wall"),
                            subtitle = AppI18n.tr("Stop endless scrolling at 'You're all caught up' on the Home feed"),
                            checked = r.fbCatchUpScrollWall
                        ) {
                            onUpdateRules(r.copy(fbCatchUpScrollWall = it))
                        }
                        RuleToggleRow(
                            title = AppI18n.tr("DM Scroll-Lock"),
                            subtitle = AppI18n.tr("View a shared Reel/post from Messages, then auto-return on swipe past"),
                            checked = r.fbDmScrollLock
                        ) {
                            onUpdateRules(r.copy(fbDmScrollLock = it))
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        // Section 3: Navigation, Focus Modes & Native Controls
                        SettingsSectionHeader(
                            title = AppI18n.tr("Navigation & Focus Controls"),
                            badge = null,
                            accent = false
                        )
                        Spacer(Modifier.height(4.dp))
                        RuleToggleRow(
                            title = AppI18n.tr("Hide Bottom Navigation Bar"),
                            subtitle = AppI18n.tr("Hide bottom bar entirely (shows only Home, Search & Profile when off)"),
                            checked = r.fbHideBottomNav
                        ) {
                            onUpdateRules(r.copy(fbHideBottomNav = it))
                        }
                        RuleToggleRow(
                            title = AppI18n.tr("Block Native Facebook App"),
                            subtitle = AppI18n.tr("Redirect native app launches into this clean SocialBlock WebView"),
                            checked = nativeBlocked,
                            onCheckedChange = onToggleBlockNative
                        )
                        RuleToggleRow(AppI18n.tr("Block Stories"), AppI18n.tr("Hide Stories tray at top of Home feed"), r.fbBlockStories) {
                            onUpdateRules(r.copy(fbBlockStories = it))
                        }
                        RuleToggleRow(AppI18n.tr("Messages-Only Mode"), AppI18n.tr("Lock Facebook directly to Messages inbox"), r.fbDmsOnly) { enabled ->
                            onUpdateRules(
                                r.copy(
                                    fbDmsOnly = enabled,
                                    fbMarketplaceMode = if (enabled) false else r.fbMarketplaceMode,
                                    fbHideHome = if (enabled) false else r.fbHideHome,
                                    fbHideMessenger = if (enabled) false else r.fbHideMessenger
                                )
                            )
                        }
                        RuleToggleRow(AppI18n.tr("Marketplace-Only Mode"), AppI18n.tr("Redirect directly to Facebook Marketplace"), r.fbMarketplaceMode) { enabled ->
                            onUpdateRules(
                                r.copy(
                                    fbMarketplaceMode = enabled,
                                    fbDmsOnly = if (enabled) false else r.fbDmsOnly,
                                    fbHideHome = if (enabled) false else r.fbHideHome,
                                    fbHideMarketplace = if (enabled) false else r.fbHideMarketplace
                                )
                            )
                        }
                        RuleToggleRow(AppI18n.tr("Session Activity Banner"), AppI18n.tr("Show posts viewed vs ads/suggested shielded"), r.fbSessionBannerEnabled) {
                            onUpdateRules(r.copy(fbSessionBannerEnabled = it))
                        }
                        RuleToggleRow(AppI18n.tr("Hide Home Tab"), AppI18n.tr("Remove main feed tab and open Notifications instead"), r.fbHideHome) { enabled ->
                            onUpdateRules(
                                r.copy(
                                    fbHideHome = enabled,
                                    fbDmsOnly = if (enabled) false else r.fbDmsOnly,
                                    fbMarketplaceMode = if (enabled) false else r.fbMarketplaceMode,
                                    fbHideNotifications = if (enabled) false else r.fbHideNotifications
                                )
                            )
                        }
                        RuleToggleRow(AppI18n.tr("Hide People / Friends"), AppI18n.tr("Remove Friends tab"), r.fbHidePeople) {
                            onUpdateRules(r.copy(fbHidePeople = it))
                        }
                        RuleToggleRow(AppI18n.tr("Hide Messenger Tab"), AppI18n.tr("Remove Messenger shortcut"), r.fbHideMessenger) { enabled ->
                            onUpdateRules(
                                r.copy(
                                    fbHideMessenger = enabled,
                                    fbDmsOnly = if (enabled) false else r.fbDmsOnly
                                )
                            )
                        }
                        RuleToggleRow(AppI18n.tr("Hide Notifications"), AppI18n.tr("Remove Notifications bell"), r.fbHideNotifications) { enabled ->
                            onUpdateRules(
                                r.copy(
                                    fbHideNotifications = enabled,
                                    fbHideHome = if (enabled) false else r.fbHideHome
                                )
                            )
                        }
                        RuleToggleRow(AppI18n.tr("Hide Marketplace"), AppI18n.tr("Remove Marketplace tab"), r.fbHideMarketplace) { enabled ->
                            onUpdateRules(
                                r.copy(
                                    fbHideMarketplace = enabled,
                                    fbMarketplaceMode = if (enabled) false else r.fbMarketplaceMode
                                )
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (budget == 0) AppI18n.tr("Daily Time Budget: Unlimited") else AppI18n.tr("Daily Time Budget: $budget min / day"),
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
                    }

                    else -> {
                        RuleToggleRow(
                            title = AppI18n.tr("Block Native ${platform.displayName} App"),
                            subtitle = AppI18n.tr("Redirect native app launches into this clean SocialBlock WebView"),
                            checked = nativeBlocked,
                            onCheckedChange = onToggleBlockNative
                        )

                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (budget == 0) AppI18n.tr("Daily Time Budget: Unlimited") else AppI18n.tr("Daily Time Budget: $budget min / day"),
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
                            Platform.YOUTUBE -> {
                                RuleToggleRow(AppI18n.tr("Block Shorts"), AppI18n.tr("Hide Shorts shelf, Shorts tab & /shorts/ player"), r.ytBlockShorts) {
                                    onUpdateRules(r.copy(ytBlockShorts = it))
                                }
                                RuleToggleRow(AppI18n.tr("Hide Recommendations"), AppI18n.tr("Remove home feed grid & up-next rabbit holes"), r.ytBlockRecommendations) {
                                    onUpdateRules(r.copy(ytBlockRecommendations = it))
                                }
                                RuleToggleRow(AppI18n.tr("Search-Only Mode"), AppI18n.tr("Open straight to a clean search bar"), r.ytSearchOnly) {
                                    onUpdateRules(r.copy(ytSearchOnly = it))
                                }
                                RuleToggleRow(AppI18n.tr("Block Ads"), AppI18n.tr("Auto-skip & hide sponsored video cards"), r.ytBlockAds) {
                                    onUpdateRules(r.copy(ytBlockAds = it))
                                }
                                RuleToggleRow(AppI18n.tr("Background Audio Play"), AppI18n.tr("Keep audio playing when minimized or screen locked"), r.ytBackgroundPlay) {
                                    onUpdateRules(r.copy(ytBackgroundPlay = it))
                                }
                            }

                            Platform.FACEBOOK -> Unit // Handled by dedicated Always On + Pro Settings section above

                            Platform.TIKTOK -> {
                                RuleToggleRow(AppI18n.tr("DMs-Only Mode"), AppI18n.tr("Redirect straight to TikTok Messages"), r.ttDmsOnly) {
                                    onUpdateRules(r.copy(ttDmsOnly = it))
                                }
                                RuleToggleRow(AppI18n.tr("Block Explore"), AppI18n.tr("Hide Explore discovery feed"), r.ttBlockExplore) {
                                    onUpdateRules(r.copy(ttBlockExplore = it))
                                }
                                RuleToggleRow(AppI18n.tr("Block Live"), AppI18n.tr("Hide Live streams tab"), r.ttBlockLive) {
                                    onUpdateRules(r.copy(ttBlockLive = it))
                                }
                                RuleToggleRow(AppI18n.tr("Block Shop"), AppI18n.tr("Hide TikTok Shop"), r.ttBlockShop) {
                                    onUpdateRules(r.copy(ttBlockShop = it))
                                }
                                RuleToggleRow(AppI18n.tr("Block Search"), AppI18n.tr("Remove search input"), r.ttBlockSearch) {
                                    onUpdateRules(r.copy(ttBlockSearch = it))
                                }
                                RuleToggleRow(AppI18n.tr("Block Upload"), AppI18n.tr("Hide Upload button"), r.ttBlockUpload) {
                                    onUpdateRules(r.copy(ttBlockUpload = it))
                                }
                            }

                            Platform.TWITTER -> {
                                RuleToggleRow(AppI18n.tr("Block 'For You' Feed"), AppI18n.tr("Auto-switch to chronological Following tab"), r.twBlockForYou) {
                                    onUpdateRules(r.copy(twBlockForYou = it))
                                }
                                RuleToggleRow(AppI18n.tr("Block Trending / Explore"), AppI18n.tr("Hide Trending sidebar & Explore tab"), r.twBlockTrending) {
                                    onUpdateRules(r.copy(twBlockTrending = it))
                                }
                                RuleToggleRow(AppI18n.tr("Block Promoted Tweets"), AppI18n.tr("Filter sponsored posts"), r.twBlockPromoted) {
                                    onUpdateRules(r.copy(twBlockPromoted = it))
                                }
                                RuleToggleRow(AppI18n.tr("Grayscale Mode"), AppI18n.tr("Desaturate feed to lower dopamine pull"), r.twGrayscale) {
                                    onUpdateRules(r.copy(twGrayscale = it))
                                }
                            }

                            Platform.LINKEDIN -> {
                                RuleToggleRow(AppI18n.tr("Block LinkedIn News"), AppI18n.tr("Hide News modules"), r.liBlockNews) {
                                    onUpdateRules(r.copy(liBlockNews = it))
                                }
                                RuleToggleRow(AppI18n.tr("Block Games"), AppI18n.tr("Hide LinkedIn puzzle games"), r.liBlockGames) {
                                    onUpdateRules(r.copy(liBlockGames = it))
                                }
                                RuleToggleRow(AppI18n.tr("Block Promoted Posts"), AppI18n.tr("Filter Sponsored feed updates"), r.liBlockPromoted) {
                                    onUpdateRules(r.copy(liBlockPromoted = it))
                                }
                                RuleToggleRow(AppI18n.tr("Grayscale Mode"), AppI18n.tr("Render LinkedIn in monochrome"), r.liGrayscale) {
                                    onUpdateRules(r.copy(liGrayscale = it))
                                }
                            }

                            Platform.SNAPCHAT -> {
                                RuleToggleRow(AppI18n.tr("Block Spotlight"), AppI18n.tr("Hide & redirect Snapchat Spotlight"), r.snapBlockSpotlight) {
                                    onUpdateRules(r.copy(snapBlockSpotlight = it))
                                }
                                RuleToggleRow(AppI18n.tr("Block Discover"), AppI18n.tr("Hide Discover publisher stories"), r.snapBlockDiscover) {
                                    onUpdateRules(r.copy(snapBlockDiscover = it))
                                }
                                RuleToggleRow(AppI18n.tr("Block Download Prompts"), AppI18n.tr("Remove app install overlays"), r.snapBlockDownloadPrompts) {
                                    onUpdateRules(r.copy(snapBlockDownloadPrompts = it))
                                }
                                RuleToggleRow(AppI18n.tr("Snapchat V2 Chat Engine"), AppI18n.tr("Enhanced chat/story desktop framing"), r.snapV2Enabled) {
                                    onUpdateRules(r.copy(snapV2Enabled = it))
                                }
                                RuleToggleRow(AppI18n.tr("Snapchat V3 Camera Polish"), AppI18n.tr("ServiceWorker mock & camera reswap"), r.snapV3Enabled) {
                                    onUpdateRules(r.copy(snapV3Enabled = it))
                                }
                            }

                            Platform.REDDIT -> {
                                RuleToggleRow(AppI18n.tr("Block r/popular"), AppI18n.tr("Redirect Popular feed to Home"), r.redditBlockPopular) {
                                    onUpdateRules(r.copy(redditBlockPopular = it))
                                }
                                RuleToggleRow(AppI18n.tr("Block News Tab"), AppI18n.tr("Hide Reddit News tab"), r.redditBlockNews) {
                                    onUpdateRules(r.copy(redditBlockNews = it))
                                }
                                RuleToggleRow(AppI18n.tr("Block Latest Tab"), AppI18n.tr("Hide Latest infinite feed"), r.redditBlockLatest) {
                                    onUpdateRules(r.copy(redditBlockLatest = it))
                                }
                            }

                            Platform.INSTAGRAM -> Unit
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(
    title: String,
    badge: String?,
    accent: Boolean,
    useSparkle: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (accent) {
                Icon(
                    imageVector = if (useSparkle) Icons.Rounded.AutoAwesome else Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = SocialBlockColors.Accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (!badge.isNullOrBlank()) {
            GlassPillBadge(accent = accent) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (accent) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LiquidToggle(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
