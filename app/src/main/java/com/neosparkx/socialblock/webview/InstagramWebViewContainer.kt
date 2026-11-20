package com.neosparkx.socialblock.webview

import android.app.Activity
import android.content.Context
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.neosparkx.socialblock.R
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.ui.glass.GlassPillBadge
import com.neosparkx.socialblock.ui.glass.LiquidGlassSubCard
import com.neosparkx.socialblock.ui.theme.SocialBlockColors
import kotlinx.coroutines.delay

private enum class IgNavTab { HOME, SEARCH, DM, PROFILE }

/**
 * Specialized Instagram sanitized container with:
 * - Native bottom nav bar using exact reconstructed `ig_nav_*` vectors (respecting DMs-only & Block Explore)
 * - Session Banner Counter pill (posts viewed / ads hidden / suggested filtered)
 * - Up to 10 isolated Instagram account cookie slots
 * - Native Comments modal sheet trigger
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
    var activeTab by remember { mutableStateOf(if (rules.igDmsOnly) IgNavTab.DM else IgNavTab.HOME) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var keepScreenOn by remember { mutableStateOf(false) }

    var postsCount by remember { mutableIntStateOf(0) }
    var adsCount by remember { mutableIntStateOf(0) }
    var suggestedCount by remember { mutableIntStateOf(0) }

    var showAccountSwitcher by remember { mutableStateOf(false) }
    var commentsPayload by remember { mutableStateOf<String?>(null) }

    val activeSlot = settings.igAccountSlots.firstOrNull { it.slotIndex == settings.activeIgSlotIndex }
        ?: settings.igAccountSlots.first()

    // Live-apply Instagram rules whenever toggled in PlatformRulesSheet
    LaunchedEffect(settings.webRules, settings.webViewDarkMode, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        val js = JsScriptAssembler.buildPageFinishedScript(context, Platform.INSTAGRAM, settings)
        wv.evaluateJavascript(js, null)
    }

    // Foreground-aware usage heartbeat (5s ticks + short-session flush)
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
            onCommentsRequested = { payload -> commentsPayload = payload }
        )
    }

    val startUrl = remember(initialUrl, rules.igDmsOnly) {
        when {
            !initialUrl.isNullOrBlank() -> initialUrl
            rules.igDmsOnly -> "https://www.instagram.com/direct/inbox/"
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
        // Top Header with Session Banner Stats & Multi-Account Slot Switcher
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
                    contentDescription = "Switch Instagram Account",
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
                        text = "$postsCount posts • ${adsCount + suggestedCount} shielded",
                        style = MaterialTheme.typography.labelSmall,
                        color = SocialBlockColors.Accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenPlatformRules, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Instagram Rules",
                        tint = if (dark) Color.White else Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Exit Instagram",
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
                            activeTab = when {
                                url.contains("/direct") -> IgNavTab.DM
                                url.contains("/explore") -> IgNavTab.SEARCH
                                url.trimEnd('/') == "https://www.instagram.com" -> IgNavTab.HOME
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
        }

        // Native Instagram Bottom Navigation Bar (Reels button intentionally absent!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(if (dark) Color(0xFF0A0A0C) else Color.White)
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val iconTint = if (dark) Color.White else Color.Black

            if (!rules.igDmsOnly) {
                IconButton(onClick = {
                    activeTab = IgNavTab.HOME
                    webViewRef?.loadUrl("https://www.instagram.com/")
                }) {
                    Icon(
                        painter = painterResource(
                            if (activeTab == IgNavTab.HOME) R.drawable.ig_nav_home_fill else R.drawable.ig_nav_home
                        ),
                        contentDescription = "Home",
                        tint = iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                }

                if (!rules.igBlockExplore) {
                    IconButton(onClick = {
                        activeTab = IgNavTab.SEARCH
                        webViewRef?.loadUrl("https://www.instagram.com/explore/")
                    }) {
                        Icon(
                            painter = painterResource(R.drawable.ig_nav_search),
                            contentDescription = "Search",
                            tint = if (activeTab == IgNavTab.SEARCH) SocialBlockColors.Sky else iconTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            IconButton(onClick = {
                activeTab = IgNavTab.DM
                webViewRef?.loadUrl("https://www.instagram.com/direct/inbox/")
            }) {
                Icon(
                    painter = painterResource(R.drawable.ig_nav_dm),
                    contentDescription = "Direct Messages",
                    tint = if (activeTab == IgNavTab.DM) SocialBlockColors.Sky else iconTint,
                    modifier = Modifier.size(24.dp)
                )
            }

            if (!rules.igDmsOnly) {
                IconButton(onClick = {
                    activeTab = IgNavTab.PROFILE
                    webViewRef?.loadUrl("https://www.instagram.com/accounts/edit/")
                }) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = "Profile",
                        tint = if (activeTab == IgNavTab.PROFILE) SocialBlockColors.Sky else iconTint,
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
                    text = "Instagram Accounts (${settings.igAccountSlots.size}/10)",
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
                                text = "Slot ${slot.slotIndex + 1} • ${slot.label}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                            if (selected) {
                                Text("Active", color = SocialBlockColors.Accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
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
                Text("Comments", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = commentsPayload.orEmpty().ifBlank { "Viewing post comments inside SocialBlock." },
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
        context.getSharedPreferences(PREF_NAME, android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("slot_$slotIndex", raw)
            .apply()
    }

    fun restoreSlot(context: Context, slotIndex: Int) {
        val cm = CookieManager.getInstance()
        val stored = context.getSharedPreferences(PREF_NAME, android.content.Context.MODE_PRIVATE)
            .getString("slot_$slotIndex", null)
        // Clear current IG session cookies before restoring target slot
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
