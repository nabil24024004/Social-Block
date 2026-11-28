package com.neosparkx.socialblock

import android.Manifest
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.neosparkx.socialblock.blocker.ServiceHealthChecker
import com.neosparkx.socialblock.blocker.SleepScheduler
import com.neosparkx.socialblock.blocker.WebBlockerVpnService
import com.neosparkx.socialblock.data.SettingsStore
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.model.WebBlockerCategory
import com.neosparkx.socialblock.ui.ActiveWebSession
import com.neosparkx.socialblock.ui.MainShell
import com.neosparkx.socialblock.ui.components.AnimatedWebpView
import com.neosparkx.socialblock.ui.components.RequiredShieldsGateScreen
import com.neosparkx.socialblock.ui.onboarding.OnboardingFlow
import com.neosparkx.socialblock.ui.theme.SocialBlockTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MainActivity : ComponentActivity() {

    private var pendingWebSessionState = mutableStateOf<ActiveWebSession?>(null)
    private var pendingTabRouteState = mutableStateOf<String?>(null)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    private val vpnConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            startDnsVpn()
        } else {
            app().settingsStore.update { it.copy(webBlockerEnabled = false) }
        }
    }

    override fun attachBaseContext(newBase: Context) {
        val savedLocale = runCatching {
            val raw = newBase.getSharedPreferences(SettingsStore.PREFS_NAME, Context.MODE_PRIVATE)
                .getString("settings_state_v1", null)
            if (raw != null) org.json.JSONObject(raw).optString("appLocale", "") else ""
        }.getOrDefault("")

        if (savedLocale.isNotBlank()) {
            val locale = Locale.forLanguageTag(savedLocale)
            Locale.setDefault(locale)
            val config = Configuration(newBase.resources.configuration)
            config.setLocale(locale)
            config.setLayoutDirection(locale)
            super.attachBaseContext(newBase.createConfigurationContext(config))
        } else {
            super.attachBaseContext(newBase)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        parseDeepLinkIntent(intent)

        val application = app()

        setContent {
            val settings by application.settingsStore.state.collectAsState()
            val lifecycleOwner = LocalLifecycleOwner.current
            val scope = rememberCoroutineScope()
            var showSplash by remember {
                mutableStateOf(pendingWebSessionState.value == null && pendingTabRouteState.value == null)
            }
            var replayOnboarding by remember { mutableStateOf(false) }
            var health by remember { mutableStateOf(ServiceHealthChecker.inspect(this)) }

            DisposableEffect(lifecycleOwner) {
                val obs = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        scope.launch {
                            health = withContext(Dispatchers.IO) { ServiceHealthChecker.inspect(this@MainActivity) }
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(obs)
                onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
            }

            LaunchedEffect(showSplash) {
                if (showSplash) {
                    delay(850L)
                    showSplash = false
                }
            }

            SocialBlockTheme(themeMode = settings.themeMode) {
                val isDark = com.neosparkx.socialblock.ui.theme.LocalSocialBlockPalette.current.isDark
                val view = LocalView.current
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !isDark && !showSplash
                    controller.isAppearanceLightNavigationBars = !isDark && !showSplash
                }
                when {
                    showSplash -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedWebpView(
                                rawResId = R.raw.sl_intro,
                                contentDescription = "SocialBlock Intro",
                                modifier = Modifier.size(260.dp)
                            )
                        }
                    }

                    !settings.onboardingDone || replayOnboarding -> {
                        OnboardingFlow(
                            pinManager = application.pinManager,
                            onComplete = { mode, goalMin, enableParent ->
                                application.settingsStore.update { s ->
                                    s.copy(
                                        onboardingDone = true,
                                        accountMode = mode,
                                        dailyGoalMinutes = goalMin,
                                        parentModeEnabled = enableParent
                                    )
                                }
                                SleepScheduler.rescheduleAll(this)
                                replayOnboarding = false
                            }
                        )
                    }

                    !health.mandatoryShieldsGranted -> {
                        RequiredShieldsGateScreen(
                            health = health,
                            context = this@MainActivity
                        )
                    }

                    else -> {
                        LaunchedEffect(Unit) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        MainShell(
                            app = application,
                            pendingWebSession = pendingWebSessionState.value,
                            pendingTabRoute = pendingTabRouteState.value,
                            onClearPendingDeepLink = {
                                pendingWebSessionState.value = null
                                pendingTabRouteState.value = null
                            },
                            onRequestToggleVpn = { enable ->
                                handleVpnToggle(enable)
                            },
                            onChangeLocale = { code ->
                                application.settingsStore.update { it.copy(appLocale = code) }
                                recreate()
                            },
                            onReplayOnboarding = { replayOnboarding = true }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseDeepLinkIntent(intent)
    }

    private fun parseDeepLinkIntent(intent: Intent?) {
        if (intent == null) return
        val tabExtra = intent.getStringExtra("open_tab")
        if (!tabExtra.isNullOrBlank()) {
            pendingTabRouteState.value = tabExtra
        }
        val uri = intent.data ?: return
        val scheme = uri.scheme?.lowercase() ?: return
        if (scheme == "socialblock" || scheme == "sociallite") {
            val host = uri.host?.lowercase()
            if (host == "tab") {
                val route = uri.getQueryParameter("name")
                    ?: uri.getQueryParameter("route")
                    ?: uri.pathSegments.firstOrNull()
                if (!route.isNullOrBlank()) {
                    pendingTabRouteState.value = route
                }
                return
            }
            val platformKey = uri.getQueryParameter("platform")
                ?: host?.takeIf { it != "open" }
                ?: uri.pathSegments.firstOrNull()
            val targetUrl = uri.getQueryParameter("url")
            val platform = Platform.fromKey(platformKey)
            if (platform != null) {
                pendingWebSessionState.value = ActiveWebSession(platform, targetUrl)
            }
        }
    }

    private fun handleVpnToggle(enable: Boolean) {
        val application = app()
        if (!enable) {
            application.settingsStore.update { it.copy(webBlockerEnabled = false) }
            WebBlockerVpnService.stop(this)
            return
        }
        application.settingsStore.update { s ->
            val cats = if (s.webBlockerCategories.isEmpty() && s.webBlockerCustomDomains.isEmpty()) {
                setOf(WebBlockerCategory.ADULT)
            } else {
                s.webBlockerCategories
            }
            s.copy(webBlockerEnabled = true, webBlockerCategories = cats)
        }
        val s = application.settingsStore.current
        application.domainFilter.updateActiveRules(s.webBlockerCategories, s.webBlockerCustomDomains)

        val prep = VpnService.prepare(this)
        if (prep != null) {
            vpnConsentLauncher.launch(prep)
        } else {
            startDnsVpn()
        }
    }

    private fun startDnsVpn() {
        WebBlockerVpnService.start(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            runCatching { android.webkit.CookieManager.getInstance().flush() }
        }
    }

    private fun app(): SocialBlockApplication = application as SocialBlockApplication
}
