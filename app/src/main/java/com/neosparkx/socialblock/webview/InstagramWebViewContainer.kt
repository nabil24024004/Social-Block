package com.neosparkx.socialblock.webview

import com.neosparkx.socialblock.i18n.AppI18n

import android.app.Activity
import android.content.Context
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import com.neosparkx.socialblock.ui.glass.LiquidGlassSubCard
import com.neosparkx.socialblock.ui.theme.SocialBlockColors
import kotlinx.coroutines.delay

private enum class IgNavTab { HOME, SEARCH, PROFILE }

/**
 * Specialized distraction-free Instagram container with:
 * - Focused bottom navigation bar stripped of Reels & Create tabs (Home, Search [Search Mode],
 *   Profile — or hidden completely when `igHideBottomNav` is enabled), preserving Home feed,
 *   Notifications, Stories, and Direct Messages access.
 * - DM Scroll-Lock: allows viewing a single Reel or post opened from a DM chat while showing a
 *   floating "Back to chat" pill, and intercepts any swipe/scroll past it with a "Returning to chat"
 *   overlay that automatically returns the user to the conversation.
 * - Strict "You're all caught up" anti-endless-scroll snap-back wall in the Home feed.
 * - Session Banner Counter pill & up to 10 isolated Instagram account cookie slots.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstagramWebViewContainer(
    initialUrl: String?,
    settings: AppSettingsState,
    onSelectAccountSlot: (Int) -> Unit,
    onOpenPlatformRules: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val dark = settings.webViewDarkMode
    val rules = settings.webRules

    var progress by remember { mutableIntStateOf(0) }
    var activeTab by remember { mutableStateOf(IgNavTab.HOME) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var keepScreenOn by remember { mutableStateOf(false) }

    var postsCount by remember { mutableIntStateOf(0) }
    var adsCount by remember { mutableIntStateOf(0) }
    var suggestedCount by remember { mutableIntStateOf(0) }

    var showAccountSwitcher by remember { mutableStateOf(false) }
    var commentsPayload by remember { mutableStateOf<String?>(null) }

    // DM Scroll-Lock overlay & floating "Back to chat" control state
    var dmSharedChatUrl by remember { mutableStateOf<String?>(null) }
    var returningToChatUrl by remember { mutableStateOf<String?>(null) }

    val activeSlot = settings.igAccountSlots.firstOrNull { it.slotIndex == settings.activeIgSlotIndex }
        ?: settings.igAccountSlots.first()

    val returnNowToChat: (String) -> Unit = { targetUrl ->
        val safeTarget = targetUrl.ifBlank { "https://www.instagram.com/direct/inbox/" }
        returningToChatUrl = null
        dmSharedChatUrl = null
        webViewRef?.loadUrl(safeTarget)
    }

    // Automatically return to chat ~850ms after DM Scroll-Lock intercepts a swipe past a shared item
    LaunchedEffect(returningToChatUrl) {
        val target = returningToChatUrl ?: return@LaunchedEffect
        delay(850L)
        if (returningToChatUrl == target) {
            returnNowToChat(target)
        }
    }

    // Live-apply Instagram rules whenever toggled in PlatformRulesSheet (only once Instagram has loaded)
    LaunchedEffect(settings.webRules, settings.webViewDarkMode, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        val loadedUrl = wv.url.orEmpty()
        if (!loadedUrl.startsWith("http://") && !loadedUrl.startsWith("https://")) return@LaunchedEffect
        if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.ALGORITHMIC_DARKENING)) {
            runCatching {
                androidx.webkit.WebSettingsCompat.setAlgorithmicDarkeningAllowed(wv.settings, settings.webViewDarkMode)
            }
        }
        val darkJs = JsScriptAssembler.buildDarkModeSyncJs(Platform.INSTAGRAM, settings.webViewDarkMode)
        val js = JsScriptAssembler.buildPageFinishedScript(context, Platform.INSTAGRAM, settings)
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
                    platformKey = Platform.INSTAGRAM.key,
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
            platformKey = Platform.INSTAGRAM.key,
            onExitPlatform = onClose,
            onKeepScreenOnChanged = { keepScreenOn = it },
            onBannerStats = { p, a, s ->
                postsCount = p
                adsCount = a
                suggestedCount = s
            },
            onCommentsRequested = { payload -> commentsPayload = payload },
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

    val homeUrl = if (rules.igFavoritesOnly) {
        "https://www.instagram.com/?variant=favorites"
    } else {
        "https://www.instagram.com/"
    }

    val startUrl = remember(initialUrl, rules.igDmsOnly, rules.igFavoritesOnly) {
        when {
            !initialUrl.isNullOrBlank() -> initialUrl
            rules.igDmsOnly -> "https://www.instagram.com/direct/inbox/"
            rules.igFavoritesOnly -> "https://www.instagram.com/?variant=favorites"
            else -> "https://www.instagram.com/"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (dark) Color.Black else Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header: Account Switcher, Session Stats, Direct Messages shortcut, IG Settings & Exit
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (dark) Color(0xFF0B0B0D) else Color(0xFFF6F6F8))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showAccountSwitcher = true }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwitchAccount,
                    contentDescription = AppI18n.tr("Switch Instagram Account"),
                    tint = if (dark) Color.White else Color.Black,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = activeSlot.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (dark) Color.White else Color.Black,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (rules.igSessionBannerEnabled && (postsCount > 0 || adsCount > 0 || suggestedCount > 0)) {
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
                IconButton(
                    onClick = {
                        dmSharedChatUrl = null
                        returningToChatUrl = null
                        webViewRef?.loadUrl("https://www.instagram.com/direct/inbox/")
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ig_nav_dm),
                        contentDescription = AppI18n.tr("Direct Messages"),
                        tint = if (dark) Color.White else Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onOpenPlatformRules, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = AppI18n.tr("Instagram Settings"),
                        tint = if (dark) Color.White else Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = AppI18n.tr("Exit Instagram"),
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
                    InstagramCookieVault.restoreSlot(ctx, settings.activeIgSlotIndex)
                    createSanitizedWebView(
                        context = ctx,
                        platform = Platform.INSTAGRAM,
                        settings = settings,
                        bridge = bridge,
                        onProgress = { progress = it },
                        onUrlChanged = { url ->
                            val lower = url.lowercase()
                            if (lower.contains("/direct")) {
                                dmSharedChatUrl = null
                                returningToChatUrl = null
                            }
                            activeTab = when {
                                lower.contains("/explore") -> IgNavTab.SEARCH
                                lower.trimEnd('/').substringBefore('?') == "https://www.instagram.com" -> IgNavTab.HOME
                                lower.contains("/accounts/edit") -> IgNavTab.PROFILE
                                else -> activeTab
                            }
                        }
                    ).also { wv ->
                        webViewRef = wv
                        wv.loadUrl(startUrl)
                    }
                },
                onRelease = { wv ->
                    InstagramCookieVault.saveCurrentSlot(context, settings.activeIgSlotIndex)
                    wv.stopLoading()
                    wv.destroy()
                    webViewRef = null
                }
            )

            // Floating "Back to chat" control while viewing a shared Reel or Post opened from a DM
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

            // DM Scroll-Lock "Returning to chat" overlay (blocks swiping past a shared DM Reel/Post)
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
        // (Reels and Create stripped; or hidden completely when `igHideBottomNav` or `igDmsOnly` is ON)
        if (!rules.igHideBottomNav && !rules.igDmsOnly) {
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
                    activeTab = IgNavTab.HOME
                    dmSharedChatUrl = null
                    returningToChatUrl = null
                    webViewRef?.loadUrl(homeUrl)
                }) {
                    Icon(
                        painter = painterResource(
                            if (activeTab == IgNavTab.HOME) R.drawable.ig_nav_home_fill else R.drawable.ig_nav_home
                        ),
                        contentDescription = AppI18n.tr("Home"),
                        tint = if (activeTab == IgNavTab.HOME) SocialBlockColors.Accent else iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(onClick = {
                    activeTab = IgNavTab.SEARCH
                    dmSharedChatUrl = null
                    returningToChatUrl = null
                    webViewRef?.loadUrl("https://www.instagram.com/explore/")
                }) {
                    Icon(
                        painter = painterResource(R.drawable.ig_nav_search),
                        contentDescription = AppI18n.tr("Search"),
                        tint = if (activeTab == IgNavTab.SEARCH) SocialBlockColors.Accent else iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(onClick = {
                    activeTab = IgNavTab.PROFILE
                    dmSharedChatUrl = null
                    returningToChatUrl = null
                    // Navigate to logged-in user's profile cleanly, falling back to /accounts/edit/
                    webViewRef?.evaluateJavascript(
                        """
                        (function(){
                          var a = document.querySelector('a[role="link"] img[alt*="profile picture" i]');
                          var link = a ? a.closest('a') : null;
                          if(link && link.getAttribute('href') && link.getAttribute('href').length > 1){
                            location.href = 'https://www.instagram.com' + link.getAttribute('href');
                          } else {
                            location.href = 'https://www.instagram.com/accounts/edit/';
                          }
                        })();
                        """.trimIndent(),
                        null
                    )
                }) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = AppI18n.tr("Profile"),
                        tint = if (activeTab == IgNavTab.PROFILE) SocialBlockColors.Accent else iconTint,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }

    if (showAccountSwitcher) {
        ModalBottomSheet(onDismissRequest = { showAccountSwitcher = false }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(
                    text = AppI18n.tr("Instagram Accounts (${settings.igAccountSlots.size}/10)"),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(12.dp))
                settings.igAccountSlots.forEach { slot ->
                    val selected = slot.slotIndex == settings.activeIgSlotIndex
                    LiquidGlassSubCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        cornerRadius = 16.dp,
                        selected = selected,
                        onClick = {
                            if (!selected) {
                                InstagramCookieVault.saveCurrentSlot(context, settings.activeIgSlotIndex)
                                InstagramCookieVault.restoreSlot(context, slot.slotIndex)
                                onSelectAccountSlot(slot.slotIndex)
                                webViewRef?.loadUrl(startUrl)
                            }
                            showAccountSwitcher = false
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = AppI18n.tr("Slot ${slot.slotIndex + 1} • ${slot.label}"),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                            if (selected) {
                                Text(AppI18n.tr("Active"), color = SocialBlockColors.Accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (commentsPayload != null) {
        ModalBottomSheet(onDismissRequest = { commentsPayload = null }) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(AppI18n.tr("Comments"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = commentsPayload.orEmpty().ifBlank { AppI18n.tr("Viewing post comments inside SocialBlock.") },
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/**
 * On-device cookie vault supporting up to 10 isolated Instagram accounts without cloud sync.
 */
object InstagramCookieVault {
    private const val PREF_NAME = "socialblock_ig_cookie_vault"
    private const val IG_ORIGIN = "https://www.instagram.com"

    fun saveCurrentSlot(context: Context, slotIndex: Int) {
        val cm = CookieManager.getInstance()
        val raw = cm.getCookie(IG_ORIGIN).orEmpty()
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("slot_$slotIndex", raw)
            .apply()
    }

    fun restoreSlot(context: Context, slotIndex: Int) {
        val cm = CookieManager.getInstance()
        val stored = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString("slot_$slotIndex", null)
        val current = cm.getCookie(IG_ORIGIN).orEmpty()
        current.split(";").forEach { pair ->
            val key = pair.substringBefore("=").trim()
            if (key.isNotEmpty()) {
                cm.setCookie(IG_ORIGIN, "$key=; Domain=.instagram.com; Path=/; Max-Age=0")
            }
        }
        if (!stored.isNullOrBlank()) {
            stored.split(";").forEach { pair ->
                val clean = pair.trim()
                if (clean.isNotEmpty()) {
                    cm.setCookie(IG_ORIGIN, "$clean; Domain=.instagram.com; Path=/")
                }
            }
        }
        cm.flush()
    }
}
