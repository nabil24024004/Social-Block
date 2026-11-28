package com.neosparkx.socialblock.blocker

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.data.NativePackageUsageToday
import com.neosparkx.socialblock.data.ScheduleCalculator
import com.neosparkx.socialblock.data.ScreenTimeTracker
import com.neosparkx.socialblock.data.SleepPhase
import com.neosparkx.socialblock.model.AccountMode
import com.neosparkx.socialblock.model.NativeAppTimerRule
import com.neosparkx.socialblock.model.Platform
import java.time.LocalDateTime

/**
 * Pure block decision returned for a visible application package.
 */
data class BlockDecision(
    val packageName: String,
    val reason: String,
    val hardMode: Boolean,
    val platform: Platform?,
    val remainingMinutes: Int
)

/**
 * Snapshot of a visible interactive application window on screen (fullscreen, split-screen pane,
 * Samsung Pop-up View / Android freeform window, or PiP window).
 */
data class VisibleAppWindow(
    val packageName: String,
    val width: Int,
    val height: Int,
    val isPictureInPicture: Boolean = false
)

/**
 * Pure multi-window / split-screen / floating bypass detector (unit-testable).
 */
object MultiWindowBypassDetector {
    fun isConstrainedWindow(window: VisibleAppWindow, screenWidth: Int, screenHeight: Int): Boolean {
        if (window.isPictureInPicture) return true
        if (screenWidth <= 0 || screenHeight <= 0) return false
        val w = window.width
        val h = window.height
        if (w <= 0 || h <= 0) return false
        val widthRatio = w.toFloat() / screenWidth.toFloat()
        val heightRatio = h.toFloat() / screenHeight.toFloat()
        // Split-screen panes, Samsung Pop-up Views, and freeform windows occupy less than full screen
        return widthRatio < 0.88f || heightRatio < 0.82f
    }

    fun isMultiWindowOrConstrained(
        visibleWindows: List<VisibleAppWindow>,
        blockedWindow: VisibleAppWindow?,
        screenWidth: Int,
        screenHeight: Int
    ): Boolean {
        if (blockedWindow != null && isConstrainedWindow(blockedWindow, screenWidth, screenHeight)) {
            return true
        }
        // Any other visible application window constrained to a split pane / floating pop-up
        // (ignores normal fullscreen activity transition where two 100%-screen windows briefly overlap)
        return visibleWindows.any { isConstrainedWindow(it, screenWidth, screenHeight) }
    }
}

/**
 * Pure evaluator for detailed Native App Timers (Daily Cap, Continuous Session Cap,
 * Cooldown Break, Daily Launch/Open Limit, and Always Block) — 100% unit-testable.
 */
data class TimerEvaluationResult(
    val reason: String,
    val remainingMinutes: Int,
    val hardMode: Boolean,
    val shouldStartCooldown: Boolean = false
)

object NativeAppTimerEvaluator {
    fun evaluate(
        rule: NativeAppTimerRule,
        todayUsedSeconds: Int,
        todayOpens: Int,
        currentSessionSeconds: Int,
        cooldownUntilMillis: Long,
        nowMillis: Long,
        globalHardMode: Boolean
    ): TimerEvaluationResult? {
        if (!rule.enabled) return null
        // Strict Lock (Hard Mode Challenge) is always enforced and cannot be disabled.
        val hard = true

        if (rule.blockAllDay) {
            return TimerEvaluationResult(
                reason = BlockedAppActivity.REASON_NATIVE_BLOCKED,
                remainingMinutes = 0,
                hardMode = hard
            )
        }
        if (cooldownUntilMillis > nowMillis) {
            val remMin = (((cooldownUntilMillis - nowMillis) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            return TimerEvaluationResult(
                reason = BlockedAppActivity.REASON_COOLDOWN,
                remainingMinutes = remMin,
                hardMode = hard
            )
        }
        if (rule.dailyLimitMinutes > 0 && todayUsedSeconds >= rule.dailyLimitMinutes * 60) {
            return TimerEvaluationResult(
                reason = BlockedAppActivity.REASON_DAILY_LIMIT,
                remainingMinutes = 0,
                hardMode = hard
            )
        }
        if (rule.maxDailyOpens > 0 && todayOpens > rule.maxDailyOpens) {
            return TimerEvaluationResult(
                reason = BlockedAppActivity.REASON_OPEN_LIMIT,
                remainingMinutes = 0,
                hardMode = hard
            )
        }
        if (rule.sessionLimitMinutes > 0 && currentSessionSeconds >= rule.sessionLimitMinutes * 60) {
            return TimerEvaluationResult(
                reason = BlockedAppActivity.REASON_SESSION_LIMIT,
                remainingMinutes = rule.cooldownMinutes,
                hardMode = hard,
                shouldStartCooldown = rule.cooldownMinutes > 0
            )
        }
        return null
    }
}

/**
 * AccessibilityService #1:
 * Enforces whole-app blocking across ALL presentation modes so users cannot bypass locks via
 * Split Screen, Samsung Pop-up View / Freeform windows, Picture-in-Picture, or Recents:
 * - Sleep Lock & Morning Lock (blocks everything outside sleepAllowedPackages)
 * - Active Focus Session & Block Box
 * - Always-Blocked Native Social Apps
 * - Per-Platform / Global Daily Screen-Time Budgets
 * - Kid Mode Safelist
 *
 * Anti-bypass architecture:
 * 1. Inspects ALL interactive TYPE_APPLICATION windows via AccessibilityService.windows
 *    (flagRetrieveInteractiveWindows) on window state/layout changes, clicks, and scrolls —
 *    catching blocked apps even when focused input is in the other split pane or Recents picker.
 * 2. Immediately collapses Split Screen / multi-window via GLOBAL_ACTION_HOME before launching
 *    the isolated, non-resizeable, Recents-excluded BlockedAppActivity fullscreen.
 * 3. Displays a system-privileged fullscreen TYPE_ACCESSIBILITY_OVERLAY shield above split-screen
 *    and floating Pop-up/Freeform windows whenever a blocked app remains visible on screen, with
 *    a watchdog re-check until zero blocked app windows remain visible.
 */
class AppBlockerService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var cachedLauncherPkg: String? = null

    private var lastEventLogPkg: String = ""
    private var lastEventLogAtMs: Long = 0L
    private var lastContentScanAtMs: Long = 0L
    private var lastEnforceAtMs: Long = 0L
    private var lastEnforcedPkg: String = ""
    private var lastCollapseAtMs: Long = 0L

    private var overlayView: View? = null
    private var overlayShowingForPkg: String? = null
    private var pendingActivityLaunch: Runnable? = null
    private var watchdogRunnable: Runnable? = null
    private var activeTimerMonitorRunnable: Runnable? = null
    private var lastBlockedDecision: BlockDecision? = null

    private val sessionStartMsByPkg = mutableMapOf<String, Long>()
    private val cooldownUntilMsByPkg = mutableMapOf<String, Long>()
    private var cachedPkgUsage: Map<String, NativePackageUsageToday> = emptyMap()
    private var cachedPkgUsageAtMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        cachedLauncherPkg = resolveDefaultLauncherPackage()
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        cancelPendingCallbacks()
        removeBlockingOverlay()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!SocialBlockApplication.isInitialized()) return

        val eventType = event.eventType
        val nowMs = System.currentTimeMillis()

        // Throttle high-frequency TYPE_WINDOW_CONTENT_CHANGED events to keep idle CPU/battery near zero
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            val eventPkg = event.packageName?.toString()
            val isOverlayUp = overlayView != null
            val minInterval = if (isOverlayUp) 200L else 400L
            if (nowMs - lastContentScanAtMs < minInterval) return
            if (!isOverlayUp && eventPkg != null && shouldIgnorePackage(eventPkg)) return
            lastContentScanAtMs = nowMs
        }

        val eventPkg = event.packageName?.toString()
        scanAndEnforce(triggerPkg = eventPkg, forceImmediate = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED)
    }

    private fun scanAndEnforce(triggerPkg: String?, forceImmediate: Boolean) {
        if (!SocialBlockApplication.isInitialized()) return
        val app = SocialBlockApplication.instance
        val settings = app.settingsStore.current
        val nowMs = System.currentTimeMillis()

        // 1. Inspect EVERY visible interactive application window on screen (top split, bottom split,
        //    left/right foldable pane, Samsung Pop-up View, Android freeform, PiP, fullscreen)
        val visibleWindows = collectVisibleAppWindows()
        val candidatePackages = LinkedHashSet<String>()
        for (w in visibleWindows) {
            if (!shouldIgnorePackage(w.packageName)) {
                candidatePackages.add(w.packageName)
            }
        }
        if (!triggerPkg.isNullOrBlank() && !shouldIgnorePackage(triggerPkg)) {
            // Include event package when it's an actual app window event (e.g., before windows list settles)
            candidatePackages.add(triggerPkg)
        }

        if (candidatePackages.isEmpty()) {
            // No non-ignored app windows visible; clear active timed sessions & protective overlay
            sessionStartMsByPkg.clear()
            stopActiveTimerMonitor()
            if (visibleWindows.none { !shouldIgnorePackage(it.packageName) }) {
                removeBlockingOverlay()
                stopWatchdog()
            }
            return
        }

        // Clear session start timers for packages that are no longer visible on screen
        sessionStartMsByPkg.keys.retainAll(candidatePackages)

        val sleepEval = ScheduleCalculator.evaluateSleep(
            now = LocalDateTime.now(),
            sleepEnabled = settings.sleepEnabled,
            perDaySchedule = settings.sleepSchedule,
            windDownMinutes = settings.sleepWindDownMinutes,
            morningLockEnabled = settings.sleepMorningLockEnabled,
            morningLockMinutes = settings.sleepMorningLockMinutes
        )

        var matchedDecision: BlockDecision? = null
        var matchedWindow: VisibleAppWindow? = null

        for (pkg in candidatePackages) {
            val decision = evaluatePackageBlock(pkg, settings, sleepEval.phase, sleepEval.minutesUntilTransition, nowMs)
            if (decision != null) {
                matchedDecision = decision
                matchedWindow = visibleWindows.firstOrNull { it.packageName == pkg }
                break
            }
        }

        if (matchedDecision == null) {
            // All currently visible apps are allowed; keep lightweight 15s monitor if a timed native app is open
            removeBlockingOverlay()
            stopWatchdog()
            val hasTimedVisible = candidatePackages.any { pkg ->
                val rule = settings.nativeAppTimers[pkg]
                rule != null && rule.enabled && (rule.dailyLimitMinutes > 0 || rule.sessionLimitMinutes > 0)
            }
            if (hasTimedVisible) {
                scheduleActiveTimerMonitor()
            } else {
                stopActiveTimerMonitor()
            }
            return
        }
        stopActiveTimerMonitor()

        val (screenW, screenH) = getScreenDimensions()
        val isMultiWindow = MultiWindowBypassDetector.isMultiWindowOrConstrained(
            visibleWindows = visibleWindows,
            blockedWindow = matchedWindow,
            screenWidth = screenW,
            screenHeight = screenH
        )
        // If SocialBlock's fullscreen BlockedAppActivity is ALREADY covering 100% of the screen
        // and no window is constrained/split/floating, don't re-trigger while the outgoing app exits.
        val socialBlockFullscreenTop = visibleWindows.any {
            it.packageName == packageName && !MultiWindowBypassDetector.isConstrainedWindow(it, screenW, screenH)
        }
        if (socialBlockFullscreenTop && !isMultiWindow && nowMs - lastEnforceAtMs < 1200L) {
            return
        }

        enforceBlock(
            decision = matchedDecision,
            isMultiWindowBypass = isMultiWindow,
            forceImmediate = forceImmediate
        )
    }

    private fun evaluatePackageBlock(
        pkg: String,
        settings: AppSettingsState,
        sleepPhase: SleepPhase,
        sleepMinutesRemaining: Int,
        nowMs: Long
    ): BlockDecision? {
        if (shouldIgnorePackage(pkg)) return null
        // Grace window from 10-min Post Mode
        if (settings.isPostModeActive(pkg, nowMs)) return null

        val platform = Platform.fromPackage(pkg)

        // 1. Sleep Lock / Morning Lock check
        if ((sleepPhase == SleepPhase.SLEEP_LOCKED || sleepPhase == SleepPhase.MORNING_LOCK) &&
            pkg !in settings.sleepAllowedPackages
        ) {
            val reason = if (sleepPhase == SleepPhase.MORNING_LOCK) {
                BlockedAppActivity.REASON_MORNING_LOCK
            } else {
                BlockedAppActivity.REASON_SLEEP
            }
            return BlockDecision(
                packageName = pkg,
                reason = reason,
                hardMode = true,
                platform = platform,
                remainingMinutes = sleepMinutesRemaining
            )
        }

        // 2. Block Box active
        if (settings.isBlockBoxActive(nowMs) && (pkg in settings.focusBlockedPackages || platform != null)) {
            val remMin = if (settings.blockBoxUntilMillis > nowMs) {
                ((settings.blockBoxUntilMillis - nowMs) / 60_000L).toInt().coerceAtLeast(1)
            } else 0
            return BlockDecision(
                packageName = pkg,
                reason = BlockedAppActivity.REASON_BLOCK_BOX,
                hardMode = true,
                platform = platform,
                remainingMinutes = remMin
            )
        }

        // 3. Active Focus Session
        if (settings.isFocusActive(nowMs) && (pkg in settings.focusBlockedPackages || platform != null)) {
            val remMin = ((settings.focusUntilMillis - nowMs) / 60_000L).toInt().coerceAtLeast(1)
            return BlockDecision(
                packageName = pkg,
                reason = BlockedAppActivity.REASON_FOCUS,
                hardMode = true,
                platform = platform,
                remainingMinutes = remMin
            )
        }

        // 4. Kid Mode strict native social blocking
        if (settings.accountMode == AccountMode.KID && (platform != null || pkg in settings.blockedNativePackages)) {
            return BlockDecision(
                packageName = pkg,
                reason = BlockedAppActivity.REASON_KID_MODE,
                hardMode = true,
                platform = platform,
                remainingMinutes = 0
            )
        }

        // 5. Always-blocked native apps (redirect to sanitized WebView)
        if (pkg in settings.blockedNativePackages) {
            return BlockDecision(
                packageName = pkg,
                reason = BlockedAppActivity.REASON_NATIVE_BLOCKED,
                hardMode = true,
                platform = platform,
                remainingMinutes = 0
            )
        }

        // 6. Detailed Native App Timer & Control rules (works for ANY installed native Android app)
        val timerRule = settings.nativeAppTimers[pkg]
        if (timerRule != null && timerRule.enabled) {
            val sessionStart = sessionStartMsByPkg.getOrPut(pkg) { nowMs }
            val inMemorySessionSec = ((nowMs - sessionStart) / 1000L).toInt().coerceAtLeast(0)
            val usage = queryPackageUsageCached(pkg, settings.nativeAppTimers.keys, nowMs)
            val effectiveSessionSec = maxOf(usage.currentSessionSeconds, inMemorySessionSec)
            val cooldownUntil = cooldownUntilMsByPkg[pkg] ?: 0L

            val timerResult = NativeAppTimerEvaluator.evaluate(
                rule = timerRule,
                todayUsedSeconds = usage.todaySeconds,
                todayOpens = usage.todayOpens,
                currentSessionSeconds = effectiveSessionSec,
                cooldownUntilMillis = cooldownUntil,
                nowMillis = nowMs,
                globalHardMode = true
            )
            if (timerResult != null) {
                if (timerResult.shouldStartCooldown && timerRule.cooldownMinutes > 0) {
                    cooldownUntilMsByPkg[pkg] = nowMs + timerRule.cooldownMinutes * 60_000L
                    sessionStartMsByPkg.remove(pkg)
                }
                return BlockDecision(
                    packageName = pkg,
                    reason = timerResult.reason,
                    hardMode = true,
                    platform = platform,
                    remainingMinutes = timerResult.remainingMinutes
                )
            }
        }

        // 7. Per-platform daily budget check via exact UsageEvents + WebView combined totals
        if (platform != null) {
            val budgetMin = settings.platformDailyBudgets[platform.key] ?: 0
            if (budgetMin > 0) {
                val usedMin = queryTodayUsageMinutes(platform)
                if (usedMin >= budgetMin) {
                    return BlockDecision(
                        packageName = pkg,
                        reason = BlockedAppActivity.REASON_DAILY_LIMIT,
                        hardMode = true,
                        platform = platform,
                        remainingMinutes = 0
                    )
                }
            }
        }

        return null
    }

    private fun enforceBlock(
        decision: BlockDecision,
        isMultiWindowBypass: Boolean,
        forceImmediate: Boolean
    ) {
        val now = System.currentTimeMillis()
        lastBlockedDecision = decision

        // Throttle analytics DB event recording to avoid duplicate counts, NEVER throttle actual blocking!
        if (decision.packageName != lastEventLogPkg || now - lastEventLogAtMs >= 1500L) {
            lastEventLogPkg = decision.packageName
            lastEventLogAtMs = now
            if (SocialBlockApplication.isInitialized()) {
                SocialBlockApplication.instance.usageRepository.recordEventAsync(
                    platformKey = decision.platform?.key ?: decision.packageName,
                    eventType = "app_blocked",
                    value = 1
                )
            }
        }

        // Avoid tight re-launch thrashing (< 280ms) unless switching to a different blocked package
        if (!forceImmediate && decision.packageName == lastEnforcedPkg && now - lastEnforceAtMs < 280L) {
            if (isMultiWindowBypass) {
                showBlockingOverlay(decision, isMultiWindow = true)
            }
            return
        }
        lastEnforcedPkg = decision.packageName
        lastEnforceAtMs = now

        if (isMultiWindowBypass) {
            // Immediately cover the ENTIRE physical display above split-screen & floating pop-up windows
            // so the user cannot view or tap a single pixel of the blocked app while split screen collapses
            showBlockingOverlay(decision, isMultiWindow = true)
            collapseMultiWindowAndLaunchFullscreen(decision)
            startWatchdog(initialDelayMs = 450L)
        } else {
            // Standard fullscreen or Recents launch: launch BlockedAppActivity directly on top
            // (no concurrent GLOBAL_ACTION_HOME race that could minimize BlockedAppActivity!)
            launchBlockedActivityNow(decision)
            startWatchdog(initialDelayMs = 550L)
        }
    }

    private fun collapseMultiWindowAndLaunchFullscreen(decision: BlockDecision) {
        val now = System.currentTimeMillis()
        if (now - lastCollapseAtMs >= 300L) {
            lastCollapseAtMs = now
            // Exits Android / Samsung One UI Split Screen completely and returns to single-window stack
            performGlobalAction(GLOBAL_ACTION_HOME)
        }

        pendingActivityLaunch?.let { mainHandler.removeCallbacks(it) }
        val launchTask = Runnable {
            // Only launch BlockedAppActivity once split screen has collapsed cleanly
            if (!isAnyBlockedWindowInMultiWindow()) {
                launchBlockedActivityNow(decision)
            } else {
                performGlobalAction(GLOBAL_ACTION_HOME)
                mainHandler.postDelayed({ launchBlockedActivityNow(decision) }, 260L)
            }
        }
        pendingActivityLaunch = launchTask
        // 320ms gives Android / Samsung One UI time to finish GLOBAL_ACTION_HOME and tear down
        // the split-screen container so BlockedAppActivity opens 100% fullscreen instead of in a split pane
        mainHandler.postDelayed(launchTask, 320L)
    }

    internal fun handleBlockedActivityEnteredMultiWindow() {
        mainHandler.post {
            val decision = lastBlockedDecision ?: return@post
            showBlockingOverlay(decision, isMultiWindow = true)
            performGlobalAction(GLOBAL_ACTION_HOME)
            pendingActivityLaunch?.let { mainHandler.removeCallbacks(it) }
            val relaunch = Runnable {
                launchBlockedActivityNow(decision)
            }
            pendingActivityLaunch = relaunch
            mainHandler.postDelayed(relaunch, 240L)
            startWatchdog()
        }
    }

    private fun launchBlockedActivityNow(decision: BlockDecision) {
        val intent = Intent(this, BlockedAppActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            putExtra(BlockedAppActivity.EXTRA_PACKAGE, decision.packageName)
            putExtra(BlockedAppActivity.EXTRA_REASON, decision.reason)
            putExtra(BlockedAppActivity.EXTRA_HARD_MODE, decision.hardMode)
            putExtra(BlockedAppActivity.EXTRA_PLATFORM_KEY, decision.platform?.key ?: "")
            putExtra(BlockedAppActivity.EXTRA_REMAINING_MINUTES, decision.remainingMinutes)
        }
        runCatching { startActivity(intent) }
    }

    /**
     * Periodically verifies (every 350ms while active) that no blocked app survived in a
     * split-screen pane, Samsung Pop-up View, freeform window, or PiP. Stops automatically
     * as soon as zero blocked app windows remain visible on screen.
     */
    private fun startWatchdog(initialDelayMs: Long = 350L) {
        if (watchdogRunnable != null) return
        val runnable = object : Runnable {
            private var cleanTicks = 0
            override fun run() {
                if (!SocialBlockApplication.isInitialized()) {
                    removeBlockingOverlay()
                    stopWatchdog()
                    return
                }
                val visible = collectVisibleAppWindows()
                val settings = SocialBlockApplication.instance.settingsStore.current
                val nowMs = System.currentTimeMillis()
                val sleepEval = ScheduleCalculator.evaluateSleep(
                    now = LocalDateTime.now(),
                    sleepEnabled = settings.sleepEnabled,
                    perDaySchedule = settings.sleepSchedule,
                    windDownMinutes = settings.sleepWindDownMinutes,
                    morningLockEnabled = settings.sleepMorningLockEnabled,
                    morningLockMinutes = settings.sleepMorningLockMinutes
                )

                var remainingBlocked: BlockDecision? = null
                var remainingBlockedWindow: VisibleAppWindow? = null
                for (w in visible) {
                    val dec = evaluatePackageBlock(w.packageName, settings, sleepEval.phase, sleepEval.minutesUntilTransition, nowMs)
                    if (dec != null) {
                        remainingBlocked = dec
                        remainingBlockedWindow = w
                        break
                    }
                }

                if (remainingBlocked != null) {
                    cleanTicks = 0
                    val (sw, sh) = getScreenDimensions()
                    val multi = MultiWindowBypassDetector.isMultiWindowOrConstrained(visible, remainingBlockedWindow, sw, sh)
                    val socialBlockFullscreen = visible.any {
                        it.packageName == packageName && !MultiWindowBypassDetector.isConstrainedWindow(it, sw, sh)
                    }
                    if (multi) {
                        // Keep fullscreen TYPE_ACCESSIBILITY_OVERLAY shield locked above any stubborn
                        // split-screen or Samsung Pop-up / Freeform window until it leaves the screen
                        showBlockingOverlay(remainingBlocked, isMultiWindow = true)
                        if (nowMs - lastCollapseAtMs >= 900L) {
                            lastCollapseAtMs = nowMs
                            performGlobalAction(GLOBAL_ACTION_HOME)
                        }
                    } else if (!socialBlockFullscreen) {
                        // Blocked app somehow stayed fullscreen without BlockedAppActivity covering it
                        launchBlockedActivityNow(remainingBlocked)
                    }
                    mainHandler.postDelayed(this, 350L)
                } else {
                    // Blocked app is completely gone from screen! Remove transient overlay shield so
                    // fullscreen BlockedAppActivity or Home is cleanly interactive.
                    removeBlockingOverlay()
                    cleanTicks++
                    if (cleanTicks < 3) {
                        mainHandler.postDelayed(this, 350L)
                    } else {
                        stopWatchdog()
                    }
                }
            }
        }
        watchdogRunnable = runnable
        mainHandler.postDelayed(runnable, initialDelayMs)
    }

    private fun stopWatchdog() {
        watchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        watchdogRunnable = null
    }

    private fun cancelPendingCallbacks() {
        pendingActivityLaunch?.let { mainHandler.removeCallbacks(it) }
        pendingActivityLaunch = null
        stopWatchdog()
        stopActiveTimerMonitor()
    }

    private fun scheduleActiveTimerMonitor() {
        if (activeTimerMonitorRunnable != null) return
        val runnable = object : Runnable {
            override fun run() {
                activeTimerMonitorRunnable = null
                scanAndEnforce(triggerPkg = null, forceImmediate = false)
            }
        }
        activeTimerMonitorRunnable = runnable
        mainHandler.postDelayed(runnable, 15_000L)
    }

    private fun stopActiveTimerMonitor() {
        activeTimerMonitorRunnable?.let { mainHandler.removeCallbacks(it) }
        activeTimerMonitorRunnable = null
    }

    private fun queryPackageUsageCached(
        pkg: String,
        watchedPackages: Set<String>,
        nowMs: Long
    ): NativePackageUsageToday {
        if (nowMs - cachedPkgUsageAtMs >= 3_000L || pkg !in cachedPkgUsage) {
            cachedPkgUsage = runCatching {
                ScreenTimeTracker.queryTodayUsageForPackages(this, watchedPackages + pkg, nowMs)
            }.getOrDefault(emptyMap())
            cachedPkgUsageAtMs = nowMs
        }
        return cachedPkgUsage[pkg] ?: NativePackageUsageToday(pkg, 0, 0, 0)
    }

    /**
     * System-privileged fullscreen TYPE_ACCESSIBILITY_OVERLAY shield that renders ABOVE
     * split-screen, Samsung Pop-up View, Android freeform windows, and PiP.
     */
    private fun showBlockingOverlay(decision: BlockDecision, isMultiWindow: Boolean) {
        if (overlayView != null && overlayShowingForPkg == decision.packageName) return
        removeBlockingOverlay()

        val wm = getSystemService(WindowManager::class.java) ?: return
        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#FA09090D"))
            setPadding(dp(28), dp(48), dp(28), dp(48))
            isClickable = true
            isFocusable = true
        }

        val badgeText = when (decision.reason) {
            BlockedAppActivity.REASON_SLEEP -> "SLEEP LOCK"
            BlockedAppActivity.REASON_MORNING_LOCK -> "MORNING LOCK"
            BlockedAppActivity.REASON_BLOCK_BOX -> "BLOCK BOX ACTIVE"
            BlockedAppActivity.REASON_DAILY_LIMIT -> "DAILY TIMER REACHED"
            BlockedAppActivity.REASON_SESSION_LIMIT -> "SESSION LIMIT"
            BlockedAppActivity.REASON_COOLDOWN -> "COOLDOWN BREAK"
            BlockedAppActivity.REASON_OPEN_LIMIT -> "DAILY OPENS REACHED"
            BlockedAppActivity.REASON_KID_MODE -> "FAMILY SHIELD"
            BlockedAppActivity.REASON_NATIVE_BLOCKED -> "NATIVE SHIELD"
            else -> "FOCUS SESSION"
        }

        val badge = TextView(this).apply {
            text = badgeText
            setTextColor(Color.parseColor("#B983FF"))
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(14), dp(6), dp(14), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#2A8839EF"))
                setStroke(dp(1), Color.parseColor("#888839EF"))
            }
        }
        root.addView(badge, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(20) })

        val title = TextView(this).apply {
            text = if (isMultiWindow) "Split-Screen & Pop-Up Blocked" else "App Blocked"
            setTextColor(Color.WHITE)
            textSize = 23f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        root.addView(title, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        val subtitle = TextView(this).apply {
            text = if (isMultiWindow) {
                "Blocked apps cannot be opened in Split Screen, Pop-up View, or from Recents. Close the blocked window or return to Home."
            } else {
                "This app is currently locked by SocialBlock."
            }
            setTextColor(Color.parseColor("#A4A9B4"))
            textSize = 15f
            gravity = Gravity.CENTER
        }
        root.addView(subtitle, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(28) })

        val homeBtn = Button(this).apply {
            text = "Return to Home Screen"
            isAllCaps = false
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#8839EF"))
            }
            setOnClickListener {
                performGlobalAction(GLOBAL_ACTION_HOME)
                mainHandler.postDelayed({
                    if (!isAnyBlockedWindowVisible()) {
                        removeBlockingOverlay()
                    }
                }, 250L)
            }
        }
        root.addView(homeBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(52)
        ).apply { bottomMargin = dp(12) })

        val recentsBtn = Button(this).apply {
            text = "Close Blocked Pop-Up in Recents"
            isAllCaps = false
            setTextColor(Color.parseColor("#D4D8E0"))
            textSize = 14f
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#1FFFFFFF"))
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
            setOnClickListener {
                removeBlockingOverlay()
                performGlobalAction(GLOBAL_ACTION_RECENTS)
            }
        }
        root.addView(recentsBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(48)
        ))

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        runCatching {
            wm.addView(root, layoutParams)
            overlayView = root
            overlayShowingForPkg = decision.packageName
        }
    }

    private fun removeBlockingOverlay() {
        val v = overlayView ?: return
        overlayView = null
        overlayShowingForPkg = null
        val wm = getSystemService(WindowManager::class.java)
        runCatching { wm?.removeViewImmediate(v) }
    }

    private fun collectVisibleAppWindows(): List<VisibleAppWindow> {
        val result = ArrayList<VisibleAppWindow>()
        val activeWindows = runCatching { windows }.getOrNull() ?: return result
        for (w in activeWindows) {
            if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val rootNode = runCatching { w.root }.getOrNull()
            val pkg = rootNode?.packageName?.toString()
            if (!pkg.isNullOrBlank()) {
                val rect = Rect()
                runCatching { w.getBoundsInScreen(rect) }
                val isPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && w.isInPictureInPictureMode
                result.add(
                    VisibleAppWindow(
                        packageName = pkg,
                        width = rect.width(),
                        height = rect.height(),
                        isPictureInPicture = isPip
                    )
                )
            }
        }
        return result
    }

    private fun isAnyBlockedWindowVisible(): Boolean {
        if (!SocialBlockApplication.isInitialized()) return false
        val settings = SocialBlockApplication.instance.settingsStore.current
        val nowMs = System.currentTimeMillis()
        val sleepEval = ScheduleCalculator.evaluateSleep(
            now = LocalDateTime.now(),
            sleepEnabled = settings.sleepEnabled,
            perDaySchedule = settings.sleepSchedule,
            windDownMinutes = settings.sleepWindDownMinutes,
            morningLockEnabled = settings.sleepMorningLockEnabled,
            morningLockMinutes = settings.sleepMorningLockMinutes
        )
        return collectVisibleAppWindows().any { w ->
            evaluatePackageBlock(w.packageName, settings, sleepEval.phase, sleepEval.minutesUntilTransition, nowMs) != null
        }
    }

    private fun isAnyBlockedWindowInMultiWindow(): Boolean {
        if (!SocialBlockApplication.isInitialized()) return false
        val visible = collectVisibleAppWindows()
        val settings = SocialBlockApplication.instance.settingsStore.current
        val nowMs = System.currentTimeMillis()
        val sleepEval = ScheduleCalculator.evaluateSleep(
            now = LocalDateTime.now(),
            sleepEnabled = settings.sleepEnabled,
            perDaySchedule = settings.sleepSchedule,
            windDownMinutes = settings.sleepWindDownMinutes,
            morningLockEnabled = settings.sleepMorningLockEnabled,
            morningLockMinutes = settings.sleepMorningLockMinutes
        )
        val (sw, sh) = getScreenDimensions()
        val blocked = visible.firstOrNull { w ->
            evaluatePackageBlock(w.packageName, settings, sleepEval.phase, sleepEval.minutesUntilTransition, nowMs) != null
        } ?: return false
        return MultiWindowBypassDetector.isMultiWindowOrConstrained(visible, blocked, sw, sh)
    }

    private fun getScreenDimensions(): Pair<Int, Int> {
        val wm = getSystemService(WindowManager::class.java)
        if (wm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        val dm = resources.displayMetrics
        return dm.widthPixels to dm.heightPixels
    }

    private fun queryTodayUsageMinutes(platform: Platform): Int {
        return runCatching {
            val nativeSec = ScreenTimeTracker.queryTodayNativeSecondsForPlatform(this, platform)
            val webSec = ScreenTimeTracker.cachedSnapshot?.todayByPlatform
                ?.firstOrNull { it.platform == platform }
                ?.webViewSeconds ?: 0
            (nativeSec + webSec) / 60
        }.getOrDefault(0)
    }

    private fun shouldIgnorePackage(pkg: String): Boolean {
        if (pkg == packageName) return true
        if (pkg == cachedLauncherPkg) return true
        if (pkg == "com.android.systemui" || pkg == "android") return true
        if (pkg == "com.android.launcher" || pkg == "com.android.launcher3" ||
            pkg == "com.google.android.apps.nexuslauncher" || pkg == "com.sec.android.app.launcher"
        ) return true
        if (pkg == "com.android.phone" || pkg == "com.android.server.telecom" || pkg == "com.android.emergency") return true
        if (pkg == "com.samsung.android.incallui" || pkg == "com.samsung.android.dialer" ||
            pkg == "com.google.android.dialer" || pkg == "com.android.dialer"
        ) return true
        if (pkg.contains("inputmethod") || pkg.contains("keyboard") || pkg.contains("gboard") || pkg.contains("honeyboard")) return true
        return false
    }

    private fun resolveDefaultLauncherPackage(): String? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return info?.activityInfo?.packageName
    }

    override fun onInterrupt() {
        removeBlockingOverlay()
    }

    companion object {
        @Volatile
        private var activeInstance: AppBlockerService? = null

        fun requestCollapseMultiWindow() {
            activeInstance?.handleBlockedActivityEnteredMultiWindow()
        }
    }
}
