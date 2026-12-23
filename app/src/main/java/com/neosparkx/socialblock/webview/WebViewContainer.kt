package com.neosparkx.socialblock.webview

import com.neosparkx.socialblock.i18n.AppI18n

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.ui.theme.SocialBlockColors
import kotlinx.coroutines.delay

/**
 * Shared factory that configures a hardened, sanitized Android WebView for any SocialBlock platform.
 */
@SuppressLint("SetJavaScriptEnabled")
fun createSanitizedWebView(
    context: Context,
    platform: Platform,
    settings: AppSettingsState,
    bridge: SocialJsBridge,
    onProgress: (Int) -> Unit = {},
    onUrlChanged: (String) -> Unit = {},
    onPageTitle: (String) -> Unit = {}
): WebView {
    return WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        setBackgroundColor(if (settings.webViewDarkMode) AndroidColor.BLACK else AndroidColor.WHITE)

        with(this.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            allowFileAccess = false
            allowContentAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = JsScriptAssembler.userAgentFor(platform)
            setSupportMultipleWindows(false)
            builtInZoomControls = false
            displayZoomControls = false
        }

        if (settings.webViewDarkMode && WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            runCatching { WebSettingsCompat.setAlgorithmicDarkeningAllowed(this.settings, true) }
        }

        val webView = this
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }

        addJavascriptInterface(bridge, SocialJsBridge.BRIDGE_NAME)

        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
                val startJs = JsScriptAssembler.buildDocumentStartScript(context, platform, settings)
                WebViewCompat.addDocumentStartJavaScript(
                    this,
                    startJs,
                    JsScriptAssembler.allowedOriginsFor(platform)
                )
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                onProgress(newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) onPageTitle(title)
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                // Allow camera/mic for Snapchat Web & IG Stories cleanly inside WebView
                request?.let { req ->
                    runCatching { req.grant(req.resources) }
                }
            }
        }

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                val scheme = request.url?.scheme?.lowercase().orEmpty()
                // Block native app hijack redirects (intent://, instagram://, market://, fb://, etc.)
                if (scheme != "http" && scheme != "https" && scheme != "about" && scheme != "blob" && scheme != "data") {
                    return true
                }
                val lower = url.lowercase()
                if (lower.contains("play.google.com/store") || lower.contains("apps.apple.com")) {
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (!url.isNullOrBlank()) onUrlChanged(url)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!url.isNullOrBlank()) onUrlChanged(url)
                val liveSettings = if (SocialBlockApplication.isInitialized()) {
                    SocialBlockApplication.instance.settingsStore.current
                } else settings
                val js = JsScriptAssembler.buildPageFinishedScript(context, platform, liveSettings)
                view?.evaluateJavascript(js, null)
                CookieManager.getInstance().flush()
            }
        }
    }
}

/**
 * Full-screen sanitized WebView container for TikTok, Snapchat, X/Twitter, Facebook, LinkedIn, and Reddit.
 * (Instagram & YouTube route to their dedicated containers with native bottom nav / dual-WebView player.)
 */
@Composable
fun SanitizedPlatformWebViewScreen(
    platform: Platform,
    initialUrl: String?,
    settings: AppSettingsState,
    onClose: () -> Unit,
    onOpenPlatformRules: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var progress by remember { mutableIntStateOf(0) }
    var currentUrl by remember { mutableStateOf(initialUrl?.takeIf { it.isNotBlank() } ?: platform.startUrl) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var keepScreenOn by remember { mutableStateOf(false) }

    // Live-apply platform rule or dark-mode updates directly into the running WebView
    LaunchedEffect(settings.webRules, settings.webViewDarkMode, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        val js = JsScriptAssembler.buildPageFinishedScript(context, platform, settings)
        wv.evaluateJavascript(js, null)
    }

    // Record active foreground usage time every 5s + flush remaining seconds on close
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(platform, lifecycleOwner) {
        var lastTickMs = System.currentTimeMillis()
        onDispose {
            val remSec = ((System.currentTimeMillis() - lastTickMs) / 1000L).toInt().coerceIn(0, 10)
            if (remSec >= 2 && SocialBlockApplication.isInitialized() &&
                lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
            ) {
                SocialBlockApplication.instance.usageRepository.recordEventAsync(
                    platformKey = platform.key,
                    eventType = "web_seconds",
                    value = remSec
                )
            }
        }
    }
    LaunchedEffect(platform, lifecycleOwner) {
        while (true) {
            delay(5_000L)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
                SocialBlockApplication.isInitialized()
            ) {
                SocialBlockApplication.instance.usageRepository.recordEventAsync(
                    platformKey = platform.key,
                    eventType = "web_seconds",
                    value = 5
                )
            }
        }
    }

    DisposableEffect(keepScreenOn) {
        if (keepScreenOn) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onClose()
        }
    }

    val bridge = remember(platform) {
        SocialJsBridge(
            context = context,
            platformKey = platform.key,
            onExitPlatform = onClose,
            onKeepScreenOnChanged = { keepScreenOn = it }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (settings.webViewDarkMode) Color.Black else Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Minimalist Floating Chrome Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (settings.webViewDarkMode) Color(0xFF0E0E11) else Color(0xFFF6F6F8))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(
                    onClick = {
                        val wv = webViewRef
                        if (wv != null && wv.canGoBack()) wv.goBack() else onClose()
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = AppI18n.tr("Back"),
                        tint = if (settings.webViewDarkMode) Color.White else Color.Black
                    )
                }
                Image(
                    painter = painterResource(
                        if (settings.useClassicIcons) platform.classicIconRes else platform.paintedIconRes
                    ),
                    contentDescription = platform.displayName,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = platform.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (settings.webViewDarkMode) Color.White else Color.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = AppI18n.tr("Shielded • SocialBlock"),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF7B8190),
                        maxLines = 1
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { webViewRef?.reload() }) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = AppI18n.tr("Reload"),
                        tint = if (settings.webViewDarkMode) Color.White else Color.Black
                    )
                }
                IconButton(onClick = onOpenPlatformRules) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = AppI18n.tr("Platform Rules"),
                        tint = if (settings.webViewDarkMode) Color.White else Color.Black
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = AppI18n.tr("Close"),
                        tint = if (settings.webViewDarkMode) Color.White else Color.Black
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
                        platform = platform,
                        settings = settings,
                        bridge = bridge,
                        onProgress = { progress = it },
                        onUrlChanged = { currentUrl = it }
                    ).also { wv ->
                        webViewRef = wv
                        wv.loadUrl(currentUrl)
                    }
                },
                onRelease = { wv ->
                    wv.stopLoading()
                    wv.destroy()
                    webViewRef = null
                }
            )
        }
    }
}
