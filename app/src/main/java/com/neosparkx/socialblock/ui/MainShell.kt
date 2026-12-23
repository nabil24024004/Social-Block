package com.neosparkx.socialblock.ui

import com.neosparkx.socialblock.i18n.AppI18n

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.neosparkx.socialblock.blocker.ServiceHealthChecker
import com.neosparkx.socialblock.data.PlayStoreUpdateChecker
import com.neosparkx.socialblock.data.ScreenTimeSnapshot
import com.neosparkx.socialblock.data.ScreenTimeTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.blocker.SleepScheduler
import com.neosparkx.socialblock.blocker.WebBlockerVpnService
import com.neosparkx.socialblock.model.AccountMode
import com.neosparkx.socialblock.model.AwardProgress
import com.neosparkx.socialblock.model.MainTab
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.ui.adaptive.LiquidNavigationRail
import com.neosparkx.socialblock.ui.adaptive.ProvideAdaptiveWindowInfo
import com.neosparkx.socialblock.ui.components.ParentalPinVerifyDialog
import com.neosparkx.socialblock.ui.components.PlatformRulesSheet
import com.neosparkx.socialblock.ui.glass.LiquidBottomTab
import com.neosparkx.socialblock.ui.glass.LiquidBottomTabs
import com.neosparkx.socialblock.ui.glass.MonochromeGlassCanvas
import com.neosparkx.socialblock.ui.screens.BlockingScreen
import com.neosparkx.socialblock.ui.screens.FamilyScreen
import com.neosparkx.socialblock.ui.screens.HomeScreen
import com.neosparkx.socialblock.ui.screens.ProfileScreen
import com.neosparkx.socialblock.ui.screens.SleepScreen
import com.neosparkx.socialblock.ui.screens.WebAppsScreen
import com.neosparkx.socialblock.webview.FacebookWebViewContainer
import com.neosparkx.socialblock.webview.InstagramWebViewContainer
import com.neosparkx.socialblock.webview.SanitizedPlatformWebViewScreen
import com.neosparkx.socialblock.webview.YouTubeDualWebViewPlayer
import kotlinx.coroutines.launch

data class ActiveWebSession(
    val platform: Platform,
    val initialUrl: String? = null
)

@Composable
fun MainShell(
    app: SocialBlockApplication,
    pendingWebSession: ActiveWebSession?,
    pendingTabRoute: String?,
    onClearPendingDeepLink: () -> Unit,
    onRequestToggleVpn: (Boolean) -> Unit,
    onChangeLocale: (String) -> Unit,
    onReplayOnboarding: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val settings by app.settingsStore.state.collectAsState()
    val vpnActive by WebBlockerVpnService.isRunning.collectAsState()

    val todayWebSeconds by app.usageRepository.observeTodayWebSeconds().collectAsState(initial = 0)
    val todayBlocks by app.usageRepository.observeTodayBlocks().collectAsState(initial = 0)
    val lifetimeBlocks by app.usageRepository.observeLifetimeBlocks().collectAsState(initial = 0)
    val completedFocusMinutes by app.usageRepository.observeCompletedFocusMinutes().collectAsState(initial = 0)
    val completedSleepNights by app.usageRepository.observeCompletedSleepNights().collectAsState(initial = 0)

    // Automatic Play Store update check on launch (when enabled in Settings)
    LaunchedEffect(settings.autoCheckUpdates) {
        if (settings.autoCheckUpdates) {
            PlayStoreUpdateChecker.autoCheckIfNeeded(context, enabled = true)
        }
    }

    // Combined Native (UsageStatsManager) + Sanitized WebView screen-time snapshot loaded off UI thread
    var screenTime by remember {
        mutableStateOf(ScreenTimeTracker.cachedSnapshot ?: ScreenTimeSnapshot.empty())
    }

    LaunchedEffect(todayWebSeconds) {
        screenTime = withContext(Dispatchers.IO) {
            ScreenTimeTracker.collectSnapshot(context, app.usageRepository)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            screenTime = withContext(Dispatchers.IO) {
                ScreenTimeTracker.collectSnapshot(context, app.usageRepository)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    screenTime = withContext(Dispatchers.IO) {
                        ScreenTimeTracker.collectSnapshot(context, app.usageRepository)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val visibleTabs = remember(settings.accountMode, settings.parentModeEnabled) {
        when {
            settings.accountMode == AccountMode.KID -> listOf(MainTab.SLEEP, MainTab.HOME, MainTab.PROFILE)
            settings.parentModeEnabled -> listOf(MainTab.HOME, MainTab.WEBAPPS, MainTab.BLOCKING, MainTab.SLEEP, MainTab.FAMILY, MainTab.PROFILE)
            else -> listOf(MainTab.HOME, MainTab.WEBAPPS, MainTab.BLOCKING, MainTab.SLEEP, MainTab.PROFILE)
        }
    }

    val initialPage = remember(visibleTabs) {
        visibleTabs.indexOf(MainTab.HOME).coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { visibleTabs.size })

    var activeWebSession by remember { mutableStateOf<ActiveWebSession?>(null) }
    var rulesSheetPlatform by remember { mutableStateOf<Platform?>(null) }
    var showExitKidModePin by remember { mutableStateOf(false) }
    var lockPagerForReorder by remember { mutableStateOf(false) }

    val handleReorderPlatforms: (List<Platform>) -> Unit = remember(app, context) {
        { nextOrder ->
            app.settingsStore.updateCleanSocialOrder(nextOrder)
            com.neosparkx.socialblock.widget.refreshAllSocialBlockWidgets(context)
        }
    }

    LaunchedEffect(pendingWebSession, pendingTabRoute) {
        if (pendingWebSession != null) {
            activeWebSession = pendingWebSession
            onClearPendingDeepLink()
        } else if (!pendingTabRoute.isNullOrBlank()) {
            val idx = visibleTabs.indexOfFirst { it.route.equals(pendingTabRoute, ignoreCase = true) }
            if (idx >= 0) pagerState.scrollToPage(idx)
            onClearPendingDeepLink()
        }
    }

    MonochromeGlassCanvas(modifier = Modifier.fillMaxSize()) { rootBackdrop ->
        ProvideAdaptiveWindowInfo(modifier = Modifier.fillMaxSize()) { adaptive ->
        val navigateToTab: (Int) -> Unit = remember(visibleTabs.size, pagerState, scope) {
            { idx ->
                val clamped = idx.coerceIn(0, (visibleTabs.size - 1).coerceAtLeast(0))
                if (clamped != pagerState.targetPage) {
                    scope.launch {
                        if (kotlin.math.abs(clamped - pagerState.currentPage) > 1) {
                            pagerState.scrollToPage(clamped)
                        } else {
                            pagerState.animateScrollToPage(
                                page = clamped,
                                animationSpec = androidx.compose.animation.core.spring(
                                    dampingRatio = 1f,
                                    stiffness = 680f
                                )
                            )
                        }
                    }
                }
            }
        }

        val nowMs = System.currentTimeMillis()
        val focusOrBoxActive = settings.isFocusActive(nowMs) || settings.isBlockBoxActive(nowMs)
        val railShieldActive = vpnActive || focusOrBoxActive
        val railShieldLabel = when {
            settings.isBlockBoxActive(nowMs) -> AppI18n.tr("Block Box On")
            settings.isFocusActive(nowMs) -> AppI18n.tr("Focus Active")
            vpnActive -> AppI18n.tr("DNS Shield On")
            else -> AppI18n.tr("Shields Ready")
        }

        val pagerContent: @Composable (Modifier) -> Unit = { pagerModifier ->
            // Synced HorizontalPager keeping adjacent tab warm with lean analytic GPU shapes
            HorizontalPager(
                state = pagerState,
                modifier = pagerModifier,
                userScrollEnabled = !lockPagerForReorder,
                beyondViewportPageCount = 1,
                key = { pageIdx -> visibleTabs.getOrElse(pageIdx) { MainTab.HOME }.route }
            ) { pageIdx ->
                when (visibleTabs.getOrElse(pageIdx) { MainTab.HOME }) {
                    MainTab.HOME -> HomeScreen(
                        settings = settings,
                        screenTime = screenTime,
                        todayBlocks = todayBlocks,
                        lifetimeBlocks = lifetimeBlocks,
                        completedFocusMinutes = completedFocusMinutes,
                        completedSleepNights = completedSleepNights,
                        vpnActive = vpnActive,
                        onOpenPlatform = { p -> activeWebSession = ActiveWebSession(p) },
                        onOpenPlatformRules = { p -> rulesSheetPlatform = p },
                        onReorderPlatforms = handleReorderPlatforms,
                        onReorderingDragActive = { active -> lockPagerForReorder = active },
                        onOpenUsageAccess = { ServiceHealthChecker.openUsageAccessSettings(context) },
                        onQuickStartFocus = { mins ->
                            app.settingsStore.startFocusSession(mins, "focus_sprint", hardMode = true)
                            com.neosparkx.socialblock.widget.refreshAllSocialBlockWidgets(context)
                            scope.launch {
                                app.usageRepository.recordFocusSession(
                                    presetId = "focus_sprint",
                                    durationMinutes = mins,
                                    hardMode = true,
                                    completed = true,
                                    startedAtMillis = System.currentTimeMillis()
                                )
                                com.neosparkx.socialblock.widget.refreshAllSocialBlockWidgets(context)
                            }
                        },
                        onNavigateToBlocking = {
                            val idx = visibleTabs.indexOf(MainTab.BLOCKING)
                            if (idx >= 0) scope.launch { pagerState.animateScrollToPage(idx) }
                        },
                        onNavigateToSleep = {
                            val idx = visibleTabs.indexOf(MainTab.SLEEP)
                            if (idx >= 0) scope.launch { pagerState.animateScrollToPage(idx) }
                        },
                        onExitKidModeRequest = { showExitKidModePin = true },
                        onToggleTheme = { nextTheme ->
                            app.settingsStore.update { it.copy(themeMode = nextTheme) }
                        }
                    )

                    MainTab.WEBAPPS -> WebAppsScreen(
                        settings = settings,
                        onOpenPlatform = { p -> activeWebSession = ActiveWebSession(p) },
                        onOpenPlatformRules = { p -> rulesSheetPlatform = p },
                        onReorderPlatforms = handleReorderPlatforms,
                        onReorderingDragActive = { active -> lockPagerForReorder = active },
                        onToggleWebDarkMode = { enabled ->
                            app.settingsStore.update { it.copy(webViewDarkMode = enabled) }
                        },
                        onToggleClassicIcons = { classic ->
                            app.settingsStore.update { it.copy(useClassicIcons = classic) }
                            com.neosparkx.socialblock.widget.refreshAllSocialBlockWidgets(context)
                        },
                        onUpdateShortFormAllowance = { mins ->
                            app.settingsStore.update { it.copy(shortFormAllowanceMinutes = mins) }
                        }
                    )

                    MainTab.BLOCKING -> {
                        val vpnBlockedCount by WebBlockerVpnService.blockedCount.collectAsState()
                        BlockingScreen(
                            settings = settings,
                            vpnActive = vpnActive,
                            vpnBlockedCount = vpnBlockedCount,
                            domainFilter = app.domainFilter,
                            onStartFocus = { mins, presetId, _ ->
                                app.settingsStore.startFocusSession(mins, presetId, hardMode = true)
                                com.neosparkx.socialblock.widget.refreshAllSocialBlockWidgets(context)
                                scope.launch {
                                    app.usageRepository.recordFocusSession(
                                        presetId = presetId,
                                        durationMinutes = mins,
                                        hardMode = true,
                                        completed = true,
                                        startedAtMillis = System.currentTimeMillis()
                                    )
                                    com.neosparkx.socialblock.widget.refreshAllSocialBlockWidgets(context)
                                }
                            },
                            onStopFocus = {
                                app.settingsStore.stopFocusSession()
                                com.neosparkx.socialblock.widget.refreshAllSocialBlockWidgets(context)
                            },
                            onStartBlockBox = { mins ->
                                app.settingsStore.startBlockBox(mins)
                                com.neosparkx.socialblock.widget.refreshAllSocialBlockWidgets(context)
                            },
                            onStopBlockBox = {
                                app.settingsStore.stopBlockBox()
                                com.neosparkx.socialblock.widget.refreshAllSocialBlockWidgets(context)
                            },
                            onUpdateSettings = { transform ->
                                app.settingsStore.update(transform)
                                val updated = app.settingsStore.current
                                app.domainFilter.updateActiveRules(updated.webBlockerCategories, updated.webBlockerCustomDomains)
                                WebBlockerVpnService.reload(context)
                            },
                            onToggleDnsVpn = onRequestToggleVpn
                        )
                    }

                    MainTab.SLEEP -> SleepScreen(
                        settings = settings,
                        completedSleepNights = completedSleepNights,
                        onUpdateSettings = {
                            app.settingsStore.update(it)
                            com.neosparkx.socialblock.widget.refreshAllSocialBlockWidgets(context)
                        },
                        onScheduleChanged = {
                            SleepScheduler.rescheduleAll(context)
                            com.neosparkx.socialblock.widget.refreshAllSocialBlockWidgets(context)
                        }
                    )

                    MainTab.FAMILY -> {
                        val kidProfiles by app.usageRepository.observeKidProfiles().collectAsState(initial = emptyList())
                        FamilyScreen(
                            settings = settings,
                            pinManager = app.pinManager,
                            kidProfiles = kidProfiles,
                            onSaveKidProfile = { profile ->
                                scope.launch { app.usageRepository.saveKidProfile(profile) }
                            },
                            onDeleteKidProfile = { id ->
                                scope.launch { app.usageRepository.deleteKidProfile(id) }
                            },
                            onActivateKidMode = { profile ->
                                val blockedPkgs = profile.blockedNativePackagesCsv.split(",").filter { it.isNotBlank() }.toSet()
                                app.settingsStore.update { s ->
                                    s.copy(
                                        accountMode = AccountMode.KID,
                                        activeKidProfileId = profile.id,
                                        dailyGoalMinutes = profile.dailyLimitMinutes,
                                        blockedNativePackages = blockedPkgs,
                                        sleepEnabled = true,
                                        sleepStrictMode = true,
                                        sleepSchedule = s.sleepSchedule.map { w ->
                                            w.copy(bedtimeMinutes = profile.bedtimeMinutes, wakeMinutes = profile.wakeMinutes)
                                        }
                                    )
                                }
                                SleepScheduler.rescheduleAll(context)
                            },
                            onUpdateSettings = { app.settingsStore.update(it) }
                        )
                    }

                    MainTab.PROFILE -> {
                        val awardProgress = remember(
                            settings.onboardingDone,
                            screenTime.last14Days,
                            settings.dailyGoalMinutes,
                            completedFocusMinutes,
                            completedSleepNights
                        ) {
                            val goalSec = settings.dailyGoalMinutes * 60
                            val trackedGoalDays = screenTime.last14Days.count { it.totalSeconds in 1..goalSec }
                            val goalDays = maxOf(
                                trackedGoalDays,
                                if (settings.onboardingDone) 1 else 0
                            )
                            AwardProgress(
                                startedToday = settings.onboardingDone || screenTime.todayTotalSeconds > 0,
                                goalDays = goalDays,
                                focusMinutes = completedFocusMinutes,
                                sleepNights = completedSleepNights
                            )
                        }
                        ProfileScreen(
                            settings = settings,
                            screenTime = screenTime,
                            awardProgress = awardProgress,
                            onUpdateSettings = { app.settingsStore.update(it) },
                            onChangeLocale = onChangeLocale,
                            onReplayOnboarding = onReplayOnboarding,
                            onExitKidModeRequest = { showExitKidModePin = true }
                        )
                    }
                }
            }
        }

        if (adaptive.useNavigationRail) {
            // Unfolded Foldables & Tablets: Floating Liquid Glass Navigation Rail + Wide Adaptive Pager
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                if (activeWebSession == null) {
                    LiquidNavigationRail(
                        tabs = visibleTabs,
                        selectedIndex = pagerState.targetPage,
                        expanded = adaptive.useExpandedSidebar,
                        shieldActive = railShieldActive,
                        shieldLabel = railShieldLabel,
                        iconForTab = ::iconForTab,
                        onSelectTab = navigateToTab,
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    pagerContent(
                        Modifier
                            .fillMaxSize()
                            .widthIn(max = 1220.dp)
                    )
                }
            }
        } else {
            // Compact Phones & Folded Outer Cover Screens: Full-Width Pager + Floating Bottom Bar
            pagerContent(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            )

            // Authentic iOS 26 Liquid Glass Floating Bottom Bar with Draggable Sliding Optical-Lens Pill
            AnimatedVisibility(
                visible = activeWebSession == null,
                enter = slideInVertically(animationSpec = tween(240)) { it } + fadeIn(tween(200)),
                exit = slideOutVertically(animationSpec = tween(220)) { it } + fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                val selectedTabIndexProvider = remember(pagerState) { { pagerState.targetPage } }
                LiquidBottomTabs(
                    selectedTabIndex = selectedTabIndexProvider,
                    onTabSelected = navigateToTab,
                    backdrop = rootBackdrop,
                    tabsCount = visibleTabs.size,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    val activeColor = com.neosparkx.socialblock.ui.theme.SocialBlockColors.Accent
                    visibleTabs.forEachIndexed { idx, tab ->
                        LiquidBottomTab(
                            index = idx,
                            onClick = { navigateToTab(idx) }
                        ) { selected ->
                            val tint = if (selected) activeColor else inactiveColor
                            Icon(
                                imageVector = iconForTab(tab),
                                contentDescription = AppI18n.tr(tab.label),
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                            if (visibleTabs.size <= 5 || selected) {
                                Text(
                                    text = AppI18n.tr(tab.label),
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = tint,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Fullscreen Sanitized WebView Host Overlay
        activeWebSession?.let { session ->
            when (session.platform) {
                Platform.INSTAGRAM -> InstagramWebViewContainer(
                    initialUrl = session.initialUrl,
                    settings = settings,
                    onSelectAccountSlot = { idx ->
                        app.settingsStore.update { it.copy(activeIgSlotIndex = idx) }
                    },
                    onOpenPlatformRules = { rulesSheetPlatform = Platform.INSTAGRAM },
                    onClose = { activeWebSession = null }
                )

                Platform.YOUTUBE -> YouTubeDualWebViewPlayer(
                    initialUrl = session.initialUrl,
                    settings = settings,
                    onOpenPlatformRules = { rulesSheetPlatform = Platform.YOUTUBE },
                    onClose = { activeWebSession = null }
                )

                Platform.FACEBOOK -> FacebookWebViewContainer(
                    initialUrl = session.initialUrl,
                    settings = settings,
                    onOpenPlatformRules = { rulesSheetPlatform = Platform.FACEBOOK },
                    onClose = { activeWebSession = null }
                )

                else -> SanitizedPlatformWebViewScreen(
                    platform = session.platform,
                    initialUrl = session.initialUrl,
                    settings = settings,
                    onClose = { activeWebSession = null },
                    onOpenPlatformRules = { rulesSheetPlatform = session.platform }
                )
            }
        }

        // Per-platform WebView & Native Rules Bottom Sheet
        rulesSheetPlatform?.let { platform ->
            PlatformRulesSheet(
                platform = platform,
                settings = settings,
                onUpdateRules = { updatedRules ->
                    app.settingsStore.update { it.copy(webRules = updatedRules) }
                },
                onUpdateBudgetMinutes = { mins ->
                    app.settingsStore.update { s ->
                        s.copy(platformDailyBudgets = s.platformDailyBudgets + (platform.key to mins))
                    }
                },
                onToggleBlockNative = { block ->
                    app.settingsStore.update { s ->
                        val next = if (block) {
                            s.blockedNativePackages + platform.nativePackages
                        } else {
                            s.blockedNativePackages - platform.nativePackages
                        }
                        s.copy(blockedNativePackages = next)
                    }
                },
                onAddIgSlot = { label -> app.settingsStore.addInstagramSlot(label) },
                onRemoveIgSlot = { slotIdx -> app.settingsStore.removeInstagramSlot(slotIdx) },
                onDismiss = { rulesSheetPlatform = null }
            )
        }

        // Parental PIN verification to exit Kid Mode
        if (showExitKidModePin) {
            ParentalPinVerifyDialog(
                title = AppI18n.tr("Exit Kid Mode"),
                subtitle = AppI18n.tr("Enter your Parental PIN to return to Parent / Personal Mode."),
                pinManager = app.pinManager,
                onVerified = {
                    app.settingsStore.update {
                        it.copy(
                            accountMode = if (it.parentModeEnabled) AccountMode.PARENT else AccountMode.PERSONAL,
                            activeKidProfileId = null
                        )
                    }
                    showExitKidModePin = false
                },
                onDismiss = { showExitKidModePin = false }
            )
        }
        }
    }
}

private fun iconForTab(tab: MainTab): ImageVector = when (tab) {
    MainTab.HOME -> Icons.Rounded.Home
    MainTab.WEBAPPS -> Icons.Rounded.Apps
    MainTab.BLOCKING -> Icons.Rounded.Shield
    MainTab.SLEEP -> Icons.Rounded.Bedtime
    MainTab.FAMILY -> Icons.Rounded.FamilyRestroom
    MainTab.PROFILE -> Icons.Rounded.Person
}
