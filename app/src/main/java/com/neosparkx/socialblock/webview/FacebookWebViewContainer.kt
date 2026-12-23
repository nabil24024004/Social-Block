package com.neosparkx.socialblock.webview

import com.neosparkx.socialblock.i18n.AppI18n

import android.app.Activity
import android.view.WindowManager
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.neosparkx.socialblock.R
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.ui.glass.GlassPillBadge
import com.neosparkx.socialblock.ui.glass.LiquidButton
import com.neosparkx.socialblock.ui.glass.LiquidButtonStyle
import com.neosparkx.socialblock.ui.glass.LiquidGlassCard
import com.neosparkx.socialblock.ui.theme.SocialBlockColors
import kotlinx.coroutines.delay

private enum class FbNavTab { HOME, SEARCH, PROFILE }

/**
 * Specialized distraction-free Facebook container with full parity to Instagram:
 * - Focused bottom navigation bar stripped of Reels, Video/Watch & Create tabs (shows ONLY
 *   Home, Search [Search Mode], and Profile — or hidden completely when `fbHideBottomNav`,
 *   `fbDmsOnly`, or `fbMarketplaceMode` is enabled).
 * - Preserves Home feed (or chronological Favorites / Most Recent), Notifications, Stories,
 *   and 1-tap Messages access from the top bar.
 * - Messenger / DM Scroll-Lock: lets users view a single shared Reel, Video, or Post opened
 *   from Messages while showing a floating "Back to chat" pill, and intercepts any swipe/scroll
 *   past it with a "Returning to chat" overlay that automatically returns to the conversation.
 * - Strict "You're all caught up" anti-endless-scroll snap-back wall & live Session Activity pill.
 */
@Composable
fun FacebookWebViewContainer(
    initialUrl: String?,
    settings: AppSettingsState,
    onOpenPlatformRules: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val dark = settings.webViewDarkMode
    val rules = settings.webRules

    var progress by remember { mutableIntStateOf(0) }
    var activeTab by remember { mutableStateOf(FbNavTab.HOME) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var keepScreenOn by remember { mutableStateOf(false) }

    var postsCount by remember { mutableIntStateOf(0) }
    var adsCount by remember { mutableIntStateOf(0) }
    var suggestedCount by remember { mutableIntStateOf(0) }

    // Messenger / DM Scroll-Lock overlay & floating "Back to chat" control state
    var dmSharedChatUrl by remember { mutableStateOf<String?>(null) }
    var returningToChatUrl by remember { mutableStateOf<String?>(null) }

    val returnNowToChat: (String) -> Unit = { targetUrl ->
        val safeTarget = targetUrl.ifBlank { "https://m.facebook.com/messages/" }
        returningToChatUrl = null
        dmSharedChatUrl = null
        webViewRef?.loadUrl(safeTarget)
    }

    // Auto-return to chat ~850ms after DM Scroll-Lock intercepts a swipe past a shared item
    LaunchedEffect(returningToChatUrl) {
        val target = returningToChatUrl ?: return@LaunchedEffect
        delay(850L)
        if (returningToChatUrl == target) {
            returnNowToChat(target)
        }
    }

    // Live-apply Facebook rules whenever toggled in PlatformRulesSheet (only once Facebook has loaded)
    LaunchedEffect(settings.webRules, settings.webViewDarkMode, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        val loadedUrl = wv.url.orEmpty()
        if (!loadedUrl.startsWith("http://") && !loadedUrl.startsWith("https://")) return@LaunchedEffect
        if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.ALGORITHMIC_DARKENING)) {
            runCatching {
                androidx.webkit.WebSettingsCompat.setAlgorithmicDarkeningAllowed(wv.settings, settings.webViewDarkMode)
            }
        }
        val darkJs = JsScriptAssembler.buildDarkModeSyncJs(Platform.FACEBOOK, settings.webViewDarkMode)
        val js = JsScriptAssembler.buildPageFinishedScript(context, Platform.FACEBOOK, settings)
        wv.evaluateJavascript(darkJs + "\n" + js, null)
    }

    // Foreground-aware usage heartbeat (5s ticks)
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        while (true) {
            delay(5_000L)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
                SocialBlockApplication.isInitialized()
            ) {
                SocialBlockApplication.instance.usageRepository.recordEventAsync(
                    platformKey = Platform.FACEBOOK.key,
                    eventType = "web_seconds",
                    value = 5
                )
            }
        }
    }

    DisposableEffect(keepScreenOn) {
        if (keepScreenOn) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    BackHandler {
        val dmOrigin = returningToChatUrl ?: dmSharedChatUrl
        if (dmOrigin != null) {
            returnNowToChat(dmOrigin)
            return@BackHandler
        }
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) wv.goBack() else onClose()
    }

    val bridge = remember {
        SocialJsBridge(
            context = context,
            platformKey = Platform.FACEBOOK.key,
            onExitPlatform = onClose,
            onKeepScreenOnChanged = { keepScreenOn = it },
            onBannerStats = { p, a, s ->
                postsCount = p
                adsCount = a
                suggestedCount = s
            },
            onDmViewerState = { inShared, chatUrl ->
                dmSharedChatUrl = if (inShared) chatUrl else null
                if (!inShared) returningToChatUrl = null
            },
            onDmScrollLockTriggered = { chatUrl ->
                dmSharedChatUrl = chatUrl
                returningToChatUrl = chatUrl
            }
        )
    }

    val homeUrl = "https://m.facebook.com/"

    val startUrl = remember(initialUrl, rules.fbDmsOnly, rules.fbMarketplaceMode, rules.fbHideHome) {
        when {
            !initialUrl.isNullOrBlank() -> initialUrl
            rules.fbDmsOnly -> "https://m.facebook.com/messages/"
            rules.fbMarketplaceMode -> "https://m.facebook.com/marketplace/"
            rules.fbHideHome -> "https://m.facebook.com/notifications/"
            else -> "https://m.facebook.com/"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (dark) Color.Black else Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header: Facebook brand, Session Stats, Messages & Notifications shortcuts, Settings & Exit
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (dark) Color(0xFF0B0B0D) else Color(0xFFF6F6F8))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(
                        if (settings.useClassicIcons) Platform.FACEBOOK.classicIconRes else Platform.FACEBOOK.paintedIconRes
                    ),
                    contentDescription = "Facebook",
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (rules.fbMarketplaceMode) AppI18n.tr("Marketplace") else "Facebook",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (dark) Color.White else Color.Black,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (rules.fbSessionBannerEnabled && (postsCount > 0 || adsCount > 0 || suggestedCount > 0)) {
                GlassPillBadge(accent = true) {
                    Text(
                        text = AppI18n.tr("$postsCount posts • ${adsCount + suggestedCount} shielded"),
                        style = MaterialTheme.typography.labelSmall,
                        color = SocialBlockColors.Accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!rules.fbHideNotifications && !rules.fbDmsOnly && !rules.fbMarketplaceMode) {
                    IconButton(
                        onClick = {
                            dmSharedChatUrl = null
                            returningToChatUrl = null
                            webViewRef?.loadUrl("https://m.facebook.com/notifications/")
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Notifications,
                            contentDescription = AppI18n.tr("Notifications"),
                            tint = if (dark) Color.White else Color.Black,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (!rules.fbHideMessenger) {
                    IconButton(
                        onClick = {
                            dmSharedChatUrl = null
                            returningToChatUrl = null
                            webViewRef?.loadUrl("https://m.facebook.com/messages/")
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ig_nav_dm),
                            contentDescription = AppI18n.tr("Messages"),
                            tint = if (dark) Color.White else Color.Black,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(onClick = onOpenPlatformRules, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = AppI18n.tr("Facebook Settings"),
                        tint = if (dark) Color.White else Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = AppI18n.tr("Exit Facebook"),
                        tint = if (dark) Color.White else Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = SocialBlockColors.Accent,
                trackColor = Color.Transparent
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    createSanitizedWebView(
                        context = ctx,
                        platform = Platform.FACEBOOK,
                        settings = settings,
                        bridge = bridge,
                        onProgress = { progress = it },
                        onUrlChanged = { url ->
                            val lower = url.lowercase()
                            if (lower.contains("/messages") || lower.contains("/t/")) {
                                dmSharedChatUrl = null
                                returningToChatUrl = null
                            }
                            activeTab = when {
                                lower.contains("/search") || lower.contains("/explore") -> FbNavTab.SEARCH
                                lower.contains("/me") || lower.contains("/profile.php") -> FbNavTab.PROFILE
                                lower.substringBefore('?').trimEnd('/').endsWith("facebook.com") ||
                                    lower.contains("/home.php") -> FbNavTab.HOME
                                else -> activeTab
                            }
                        }
                    ).also { wv ->
                        webViewRef = wv
                        wv.loadUrl(startUrl)
                    }
                },
                onRelease = { wv ->
                    wv.stopLoading()
                    wv.destroy()
                    webViewRef = null
                }
            )

            // Floating "Back to chat" pill while viewing a shared Reel, Video, or Post opened from Messages
            androidx.compose.animation.AnimatedVisibility(
                visible = dmSharedChatUrl != null && returningToChatUrl == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
            ) {
                LiquidButton(
                    onClick = { dmSharedChatUrl?.let(returnNowToChat) },
                    style = LiquidButtonStyle.Accent,
                    height = 42.dp
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = AppI18n.tr("Back to chat"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Messenger / DM Scroll-Lock "Returning to chat" overlay
            androidx.compose.animation.AnimatedVisibility(
                visible = returningToChatUrl != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xEB09090D))
                        .clickable(enabled = true, onClick = {}),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp),
                        cornerRadius = 26.dp,
                        accentRim = true,
                        elevated = true
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp, vertical = 26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(SocialBlockColors.Accent.copy(alpha = 0.20f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forum,
                                    contentDescription = null,
                                    tint = SocialBlockColors.Accent,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            GlassPillBadge(accent = true) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = SocialBlockColors.Accent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = AppI18n.tr("DM SCROLL-LOCK"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SocialBlockColors.Accent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = AppI18n.tr("Returning to chat"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = AppI18n.tr("Swiping past a shared item is blocked so you don't fall into a Reels feed."),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFA8ADB8),
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(18.dp))
                            LiquidButton(
                                onClick = { returningToChatUrl?.let(returnNowToChat) },
                                style = LiquidButtonStyle.Accent,
                                height = 46.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = AppI18n.tr("Back to chat"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Focused Bottom Navigation Bar: ONLY Home, Search (Search Mode), and Profile
        // (Reels, Video/Watch, and Create stripped; or hidden completely when `fbHideBottomNav`, `fbDmsOnly`, or `fbMarketplaceMode` is ON)
        if (!rules.fbHideBottomNav && !rules.fbDmsOnly && !rules.fbMarketplaceMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .background(if (dark) Color(0xFF0A0A0C) else Color.White)
                    .padding(horizontal = 40.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val iconTint = if (dark) Color.White else Color.Black

                IconButton(onClick = {
                    activeTab = FbNavTab.HOME
                    dmSharedChatUrl = null
                    returningToChatUrl = null
                    bridge.resetBannerStats()
                    webViewRef?.loadUrl(homeUrl)
                }) {
                    Icon(
                        painter = painterResource(
                            if (activeTab == FbNavTab.HOME) R.drawable.ig_nav_home_fill else R.drawable.ig_nav_home
                        ),
                        contentDescription = AppI18n.tr("Home"),
                        tint = if (activeTab == FbNavTab.HOME) SocialBlockColors.Accent else iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(onClick = {
                    activeTab = FbNavTab.SEARCH
                    dmSharedChatUrl = null
                    returningToChatUrl = null
                    webViewRef?.loadUrl("https://m.facebook.com/search/top/")
                }) {
                    Icon(
                        painter = painterResource(R.drawable.ig_nav_search),
                        contentDescription = AppI18n.tr("Search"),
                        tint = if (activeTab == FbNavTab.SEARCH) SocialBlockColors.Accent else iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(onClick = {
                    activeTab = FbNavTab.PROFILE
                    dmSharedChatUrl = null
                    returningToChatUrl = null
                    webViewRef?.loadUrl("https://m.facebook.com/me/")
                }) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = AppI18n.tr("Profile"),
                        tint = if (activeTab == FbNavTab.PROFILE) SocialBlockColors.Accent else iconTint,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}
