package com.neosparkx.socialblock.webview

import com.neosparkx.socialblock.i18n.AppI18n

import android.app.Activity
import android.app.PictureInPictureParams
import android.net.Uri
import android.util.Rational
import android.view.WindowManager
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.neosparkx.socialblock.R
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.ui.glass.LiquidButton
import com.neosparkx.socialblock.ui.glass.LiquidButtonStyle
import com.neosparkx.socialblock.ui.glass.LiquidGlassSubCard
import com.neosparkx.socialblock.ui.theme.SocialBlockColors
import kotlinx.coroutines.delay

/**
 * Dual-WebView YouTube Player (reconstructed from Lqe/f1;):
 * - Optional Search-Only clean entry screen (zero homepage distraction)
 * - Dedicated Browse WebView + Watch WebView with minimize mini-bar
 * - Background Audio Playback wired to YouTubePlaybackService
 * - Picture-in-Picture (PiP) mode using `yt_pip`, `yt_minimize`, `yt_sleep`, `yt_close` vectors
 * - Sleep Timer (15m / 30m / 45m / 60m) that auto-pauses `<video>`
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeDualWebViewPlayer(
    initialUrl: String?,
    settings: AppSettingsState,
    onOpenPlatformRules: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val rules = settings.webRules

    var progress by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var hasSearched by remember { mutableStateOf(!rules.ytSearchOnly || !initialUrl.isNullOrBlank()) }
    var watchUrl by remember { mutableStateOf<String?>(initialUrl?.takeIf { it.contains("/watch") }) }
    var watchMinimized by remember { mutableStateOf(false) }
    var watchTitle by remember { mutableStateOf(AppI18n.tr("YouTube Video")) }
    var bgAudioEnabled by remember { mutableStateOf(rules.ytBackgroundPlay) }
    var sleepTimerMinutesLeft by remember { mutableIntStateOf(0) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var keepScreenOn by remember { mutableStateOf(false) }

    var browseWebView by remember { mutableStateOf<WebView?>(null) }
    var watchWebView by remember { mutableStateOf<WebView?>(null) }

    // Wire media notification callbacks directly to the Watch/Browse WebView video tag
    DisposableEffect(Unit) {
        YouTubePlaybackService.mediaControlCallback = { cmd ->
            val target = watchWebView ?: browseWebView
            when (cmd) {
                YouTubePlaybackService.ControlCommand.PLAY -> {
                    target?.evaluateJavascript("document.querySelector('video')?.play();", null)
                }
                YouTubePlaybackService.ControlCommand.PAUSE -> {
                    target?.evaluateJavascript("document.querySelector('video')?.pause();", null)
                }
                YouTubePlaybackService.ControlCommand.STOP -> {
                    target?.evaluateJavascript("document.querySelector('video')?.pause();", null)
                }
            }
        }
        onDispose {
            YouTubePlaybackService.mediaControlCallback = null
            if (!bgAudioEnabled) {
                YouTubePlaybackService.stop(context)
            }
        }
    }

    // Live-apply YouTube rule changes into both active Browse & Watch WebViews
    LaunchedEffect(settings.webRules, settings.webViewDarkMode, browseWebView, watchWebView) {
        val js = JsScriptAssembler.buildPageFinishedScript(context, Platform.YOUTUBE, settings)
        browseWebView?.evaluateJavascript(js, null)
        watchWebView?.evaluateJavascript(js, null)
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
                    platformKey = Platform.YOUTUBE.key,
                    eventType = "web_seconds",
                    value = 5
                )
            }
        }
    }

    // Video sleep timer countdown
    LaunchedEffect(sleepTimerMinutesLeft) {
        if (sleepTimerMinutesLeft <= 0) return@LaunchedEffect
        delay(60_000L)
        val next = sleepTimerMinutesLeft - 1
        sleepTimerMinutesLeft = next
        if (next <= 0) {
            (watchWebView ?: browseWebView)?.evaluateJavascript("document.querySelector('video')?.pause();", null)
            YouTubePlaybackService.stop(context)
        }
    }

    DisposableEffect(keepScreenOn) {
        if (keepScreenOn) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    BackHandler {
        when {
            watchUrl != null && !watchMinimized -> watchMinimized = true
            browseWebView?.canGoBack() == true -> browseWebView?.goBack()
            else -> onClose()
        }
    }

    val bridge = remember {
        SocialJsBridge(
            context = context,
            platformKey = Platform.YOUTUBE.key,
            onExitPlatform = onClose,
            onKeepScreenOnChanged = { keepScreenOn = it }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0F0F))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top YouTube Control Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF141416))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(onClick = {
                    if (watchUrl != null && !watchMinimized) {
                        watchMinimized = true
                    } else if (browseWebView?.canGoBack() == true) {
                        browseWebView?.goBack()
                    } else {
                        onClose()
                    }
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = AppI18n.tr("Back"), tint = Color.White)
                }
                Image(
                    painter = painterResource(
                        if (settings.useClassicIcons) Platform.YOUTUBE.classicIconRes else Platform.YOUTUBE.paintedIconRes
                    ),
                    contentDescription = "YouTube",
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (watchUrl != null && !watchMinimized) watchTitle else AppI18n.tr("YouTube • No Shorts"),
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    bgAudioEnabled = !bgAudioEnabled
                    if (bgAudioEnabled) {
                        YouTubePlaybackService.startOrUpdate(context, watchTitle, AppI18n.tr("YouTube • SocialBlock"), true)
                    } else {
                        YouTubePlaybackService.stop(context)
                    }
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Headphones,
                        contentDescription = AppI18n.tr("Background Audio"),
                        tint = if (bgAudioEnabled) SocialBlockColors.Sky else Color(0xFF8A8F9B)
                    )
                }
                IconButton(onClick = { showSleepTimerSheet = true }) {
                    Icon(
                        painter = painterResource(R.drawable.yt_sleep),
                        contentDescription = AppI18n.tr("Sleep Timer"),
                        tint = if (sleepTimerMinutesLeft > 0) SocialBlockColors.Sky else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (activity != null && watchUrl != null) {
                    IconButton(onClick = {
                        runCatching {
                            val params = PictureInPictureParams.Builder()
                                .setAspectRatio(Rational(16, 9))
                                .build()
                            activity.enterPictureInPictureMode(params)
                        }
                    }) {
                        Icon(
                            painter = painterResource(R.drawable.yt_pip),
                            contentDescription = AppI18n.tr("Picture-in-Picture"),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(onClick = onOpenPlatformRules) {
                    Icon(Icons.Rounded.Tune, contentDescription = AppI18n.tr("YouTube Rules"), tint = Color.White)
                }
                IconButton(onClick = {
                    YouTubePlaybackService.stop(context)
                    onClose()
                }) {
                    Icon(painter = painterResource(R.drawable.yt_close), contentDescription = AppI18n.tr("Close"), tint = Color.White, modifier = Modifier.size(20.dp))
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
            if (!hasSearched) {
                // Intentional Search-Only Screen (Zero Recommendations)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(Platform.YOUTUBE.paintedIconRes),
                        contentDescription = "YouTube",
                        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(18.dp))
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = AppI18n.tr("Search-Only YouTube"),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = AppI18n.tr("Zero home feed, zero Shorts, zero rabbit holes."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF9EA3AE)
                    )
                    Spacer(Modifier.height(20.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(AppI18n.tr("Search for a specific video or topic...")) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            if (searchQuery.isNotBlank()) hasSearched = true
                        }),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    LiquidButton(
                        onClick = { if (searchQuery.isNotBlank()) hasSearched = true },
                        style = LiquidButtonStyle.Accent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(AppI18n.tr("Search YouTube"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                val browseStartUrl = remember(searchQuery, initialUrl) {
                    when {
                        searchQuery.isNotBlank() ->
                            "https://m.youtube.com/results?search_query=${Uri.encode(searchQuery.trim())}"
                        !initialUrl.isNullOrBlank() && !initialUrl.contains("/watch") -> initialUrl
                        else -> "https://m.youtube.com/"
                    }
                }

                // Primary Browse WebView
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        createSanitizedWebView(
                            context = ctx,
                            platform = Platform.YOUTUBE,
                            settings = settings,
                            bridge = bridge,
                            onProgress = { progress = it },
                            onUrlChanged = { url ->
                                if (url.contains("/watch?v=") && url != watchUrl) {
                                    watchUrl = url
                                    watchMinimized = false
                                    if (bgAudioEnabled) {
                                        YouTubePlaybackService.startOrUpdate(ctx, watchTitle, AppI18n.tr("YouTube • SocialBlock"), true)
                                    }
                                }
                            },
                            onPageTitle = { t -> watchTitle = t.removeSuffix(AppI18n.tr(" - YouTube")) }
                        ).also { wv ->
                            browseWebView = wv
                            wv.loadUrl(browseStartUrl)
                        }
                    },
                    onRelease = { wv ->
                        wv.stopLoading()
                        wv.destroy()
                        browseWebView = null
                    }
                )

                // Dedicated Watch WebView overlay (when expanded)
                if (watchUrl != null && !watchMinimized) {
                    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0F0F0F))) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                createSanitizedWebView(
                                    context = ctx,
                                    platform = Platform.YOUTUBE,
                                    settings = settings,
                                    bridge = bridge,
                                    onProgress = { progress = it },
                                    onPageTitle = { t ->
                                        watchTitle = t.removeSuffix(AppI18n.tr(" - YouTube"))
                                        if (bgAudioEnabled) {
                                            YouTubePlaybackService.startOrUpdate(ctx, watchTitle, AppI18n.tr("YouTube • SocialBlock"), true)
                                        }
                                    }
                                ).also { wv ->
                                    watchWebView = wv
                                    wv.loadUrl(watchUrl!!)
                                }
                            },
                            update = { wv ->
                                if (watchUrl != null && wv.url != watchUrl) {
                                    wv.loadUrl(watchUrl!!)
                                }
                            },
                            onRelease = { wv ->
                                wv.stopLoading()
                                wv.destroy()
                                watchWebView = null
                            }
                        )

                        // Floating Minimize Pill Button
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                                .clickable { watchMinimized = true },
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.72f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.yt_minimize),
                                    contentDescription = AppI18n.tr("Minimize"),
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(AppI18n.tr("Mini"), color = Color.White, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        // Minimized Watch Bar (when user minimizes video to continue searching/browsing)
        AnimatedVisibility(visible = watchUrl != null && watchMinimized) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { watchMinimized = false },
                color = Color(0xFF1A1A1E)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = watchTitle,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (sleepTimerMinutesLeft > 0) AppI18n.tr("Sleep timer: ${sleepTimerMinutesLeft}m left • Tap to expand") else AppI18n.tr("Playing in mini mode • Tap to expand"),
                            color = Color(0xFF9EA3AE),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    IconButton(onClick = {
                        watchUrl = null
                        watchMinimized = false
                        YouTubePlaybackService.stop(context)
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = AppI18n.tr("Dismiss Mini Player"), tint = Color.White)
                    }
                }
            }
        }
    }

    if (showSleepTimerSheet) {
        ModalBottomSheet(onDismissRequest = { showSleepTimerSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(AppI18n.tr("YouTube Sleep Timer"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = AppI18n.tr("Automatically pause playback & background audio when the timer ends."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                listOf(0 to AppI18n.tr("Off"), 15 to AppI18n.tr("15 minutes"), 30 to AppI18n.tr("30 minutes"), 45 to AppI18n.tr("45 minutes"), 60 to AppI18n.tr("60 minutes")).forEach { (mins, label) ->
                    val selected = sleepTimerMinutesLeft == mins
                    LiquidGlassSubCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        cornerRadius = 16.dp,
                        selected = selected,
                        onClick = {
                            sleepTimerMinutesLeft = mins
                            showSleepTimerSheet = false
                        }
                    ) {
                        Text(
                            text = label,
                            modifier = Modifier.padding(14.dp),
                            color = if (selected) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
