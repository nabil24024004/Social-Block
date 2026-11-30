package com.neosparkx.socialblock.blocker

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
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
    val isPictureInPicture: Boolean = false,
    val layer: Int = 0,
    val isFocused: Boolean = false
)

enum class BlockedWindowMode {
    FULLSCREEN,
    SPLIT_SCREEN,
    FLOATING_PIP_OR_POPUP
}

/**
 * Pure multi-window / split-screen / floating PiP & Pop-Up bypass detector (100% unit-testable).
 *
 * Strictly evaluates ONLY the blocked app's own window so unrelated system/utility overlays,
 * dialogs, or transition frames can never falsely trigger the Split-Screen & Pop-Up shield.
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

    /**
     * Filters out tiny phantom/helper windows (Edge handles, gesture bars, 1px invisible overlays)
     * while preserving real Android PiP windows and resizable Pop-Up / Split-Screen windows.
     */
    fun isMeaningfulAppWindow(window: VisibleAppWindow, density: Float): Boolean {
        val safeDensity = density.coerceAtLeast(1f)
        if (window.width <= 0 || window.height <= 0) return false
        return if (window.isPictureInPicture) {
            window.width >= (72f * safeDensity).toInt() && window.height >= (54f * safeDensity).toInt()
        } else {
            window.width >= (120f * safeDensity).toInt() && window.height >= (120f * safeDensity).toInt()
        }
    }

    /**
     * Classifies how the blocked window is currently presented:
     * - [BlockedWindowMode.FLOATING_PIP_OR_POPUP]: PiP or freeform/Samsung Pop-Up (smaller in BOTH
     *   axes than the display). `GLOBAL_ACTION_HOME` cannot close these and must NEVER be spammed.
     * - [BlockedWindowMode.SPLIT_SCREEN]: Constrained along one axis (top/bottom or left/right split).
     *   Can be collapsed cleanly with a single `GLOBAL_ACTION_HOME`.
     * - [BlockedWindowMode.FULLSCREEN]: Standard fullscreen app — launch `BlockedAppActivity` directly.
     */
    fun classifyBlockedWindow(
        blockedWindow: VisibleAppWindow?,
        screenWidth: Int,
        screenHeight: Int
    ): BlockedWindowMode {
        if (blockedWindow == null) return BlockedWindowMode.FULLSCREEN
        if (blockedWindow.isPictureInPicture) return BlockedWindowMode.FLOATING_PIP_OR_POPUP
        if (screenWidth <= 0 || screenHeight <= 0) return BlockedWindowMode.FULLSCREEN
        val w = blockedWindow.width
        val h = blockedWindow.height
        if (w <= 0 || h <= 0) return BlockedWindowMode.FULLSCREEN
        val widthRatio = w.toFloat() / screenWidth.toFloat()
        val heightRatio = h.toFloat() / screenHeight.toFloat()
        return when {
            widthRatio < 0.88f && heightRatio < 0.82f -> BlockedWindowMode.FLOATING_PIP_OR_POPUP
            widthRatio < 0.88f || heightRatio < 0.82f -> BlockedWindowMode.SPLIT_SCREEN
            else -> BlockedWindowMode.FULLSCREEN
        }
    }

    fun isMultiWindowOrConstrained(
        visibleWindows: List<VisibleAppWindow>,
        blockedWindow: VisibleAppWindow?,
        screenWidth: Int,
        screenHeight: Int
    ): Boolean {
        // Only classify as constrained/multi-window when the BLOCKED window itself is PiP/Pop-Up/Split.
        // Never false-trigger because an unrelated helper/dialog window happens to be visible.
        if (blockedWindow != null) {
            return isConstrainedWindow(blockedWindow, screenWidth, screenHeight)
        }
        return false
    }
}

/**
 * Pure anti-loop grace & circuit-breaker state for PiP / Pop-Up / Split-Screen dismissal (unit-testable).
 * Guarantees SocialBlock NEVER traps the user in an inescapable overlay loop or spams GLOBAL_ACTION_HOME.
 */
class PopupEscapeController {
    var manualDismissPkg: String? = null
        private set
    var manualDismissUntilMs: Long = 0L
        private set

    var forceStopPkg: String? = null
        private set
    var forceStopUntilMs: Long = 0L
        private set
    var forceStopLaunchGraceUntilMs: Long = 0L
        private set

    var emergencyUnlockUntilMs: Long = 0L
        private set

    var returnHomeCooldownUntilMs: Long = 0L
        private set

    private var lastSplitHomeCollapsePkg: String? = null
    private var lastSplitHomeCollapseAtMs: Long = 0L

    fun beginManualDismissGrace(pkg: String, nowMs: Long, durationMs: Long = MANUAL_DISMISS_GRACE_MS) {
        manualDismissPkg = pkg
        manualDismissUntilMs = nowMs + durationMs
    }

    fun beginForceStopGrace(pkg: String, nowMs: Long, durationMs: Long = FORCE_STOP_GRACE_MS) {
        forceStopPkg = pkg
        forceStopUntilMs = nowMs + durationMs
        forceStopLaunchGraceUntilMs = nowMs + FORCE_STOP_LAUNCH_GRACE_MS
    }

    fun beginEmergencyUnlockGrace(nowMs: Long, durationMs: Long = EMERGENCY_UNLOCK_GRACE_MS) {
        emergencyUnlockUntilMs = nowMs + durationMs
    }

    fun beginReturnHomeSettle(nowMs: Long, durationMs: Long = RETURN_HOME_SETTLE_MS) {
        returnHomeCooldownUntilMs = nowMs + durationMs
    }

    fun clearAll() {
        manualDismissPkg = null
        manualDismissUntilMs = 0L
        forceStopPkg = null
        forceStopUntilMs = 0L
        forceStopLaunchGraceUntilMs = 0L
        emergencyUnlockUntilMs = 0L
        returnHomeCooldownUntilMs = 0L
        lastSplitHomeCollapsePkg = null
        lastSplitHomeCollapseAtMs = 0L
    }

    fun clearManualDismissIfExpiredOrCleared(blockedPkgStillVisible: Boolean, nowMs: Long): Boolean {
        if (manualDismissPkg == null) return false
        if (!blockedPkgStillVisible || nowMs >= manualDismissUntilMs) {
            manualDismissPkg = null
            manualDismissUntilMs = 0L
            return true
        }
        return false
    }

    fun manualDismissRemainingSeconds(nowMs: Long): Int {
        if (manualDismissPkg == null || nowMs >= manualDismissUntilMs) return 0
        return (((manualDismissUntilMs - nowMs) + 999L) / 1000L).toInt().coerceAtLeast(1)
    }

    fun shouldSuppressBlocking(
        pkg: String,
        nowMs: Long,
        settingsWindowVisible: Boolean,
        blockedActivityVisible: Boolean
    ): Boolean {
        if (blockedActivityVisible) return true
        if (settingsWindowVisible) return true
        if (nowMs < emergencyUnlockUntilMs) return true
        if (nowMs < returnHomeCooldownUntilMs) return true
        if (manualDismissPkg == pkg && nowMs < manualDismissUntilMs) return true
        if (forceStopPkg == pkg && nowMs < forceStopLaunchGraceUntilMs) return true
        if (forceStopPkg == pkg && nowMs < forceStopUntilMs && settingsWindowVisible) return true
        return false
    }

    /**
     * Allows at most ONE automatic GLOBAL_ACTION_HOME collapse per split-screen incident
     * (cooldown 8s) and NEVER allows automatic GLOBAL_ACTION_HOME for floating PiP/Pop-Up windows.
     */
    fun canAutoCollapseWithHome(mode: BlockedWindowMode, pkg: String, nowMs: Long): Boolean {
        if (mode != BlockedWindowMode.SPLIT_SCREEN) return false
        if (lastSplitHomeCollapsePkg == pkg && nowMs - lastSplitHomeCollapseAtMs < SPLIT_HOME_COOLDOWN_MS) {
            return false
        }
        lastSplitHomeCollapsePkg = pkg
        lastSplitHomeCollapseAtMs = nowMs
        return true
    }

    companion object {
        const val MANUAL_DISMISS_GRACE_MS = 12_000L
        const val FORCE_STOP_GRACE_MS = 25_000L
        const val FORCE_STOP_LAUNCH_GRACE_MS = 3_000L
        const val EMERGENCY_UNLOCK_GRACE_MS = 15_000L
        const val RETURN_HOME_SETTLE_MS = 1_200L
        const val SPLIT_HOME_COOLDOWN_MS = 8_000L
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
 * Enforces whole-app blocking across fullscreen, Split-Screen, Samsung Pop-up View / Freeform,
 * and Picture-in-Picture (PiP) WITHOUT ever trapping the user in an inescapable overlay loop:
 * - Auto-pauses background media before blocking to stop YouTube auto-PiP and silence audio.
 * - For Split-Screen: collapses cleanly with a single HOME action (never spams HOME).
 * - For persistent PiP / Pop-Up View: displays a non-looping Smart Shield naming the exact app,
 *   offering 1-tap "Force Stop <App>" (opens whitelisted App Info without covering Settings),
 *   "Close Pop-Up Manually (12s)" (hides overlay cleanly with a non-touch-blocking countdown pill),
 *   "Return to Home Screen", and "10-Min Emergency Unlock" (Hard Mode Challenge).
 */
class AppBlockerService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val escapeController = PopupEscapeController()
    private var cachedLauncherPkg: String? = null

    private var lastEventLogPkg: String = ""
    private var lastEventLogAtMs: Long = 0L
    private var lastContentScanAtMs: Long = 0L
    private var lastEnforceAtMs: Long = 0L
    private var lastEnforcedPkg: String = ""
    private var lastMediaPauseAtMs: Long = 0L

    private var overlayView: View? = null
    private var overlayShowingForPkg: String? = null
    private var overlayShowingForMode: BlockedWindowMode? = null
    private var manualClosePillView: TextView? = null
    private var manualCloseTickerRunnable: Runnable? = null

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
        removeManualClosePill()
        escapeController.clearAll()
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
            val minInterval = if (isOverlayUp) 350L else 450L
            if (nowMs - lastContentScanAtMs < minInterval) return
            if (!isOverlayUp && eventPkg != null && shouldIgnorePackage(eventPkg)) return
            lastContentScanAtMs = nowMs
        }

        val eventPkg = event.packageName?.toString()
        scanAndEnforce(
            triggerPkg = eventPkg,
            forceImmediate = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        )
    }

    private fun scanAndEnforce(triggerPkg: String?, forceImmediate: Boolean) {
        if (!SocialBlockApplication.isInitialized()) return
        val app = SocialBlockApplication.instance
        val settings = app.settingsStore.current
        val nowMs = System.currentTimeMillis()

        val allWindows = collectVisibleAppWindows()
        val settingsVisible = allWindows.any { isSettingsPackage(it.packageName) && it.isFocused } ||
            allWindows.any { isSettingsPackage(it.packageName) } && (!triggerPkg.isNullOrBlank() && isSettingsPackage(triggerPkg)) ||
            (allWindows.any { isSettingsPackage(it.packageName) } && nowMs < escapeController.forceStopUntilMs)
        val blockedActivityVisible = isBlockedActivityFocusedTop(allWindows)

        val candidatePackages = LinkedHashSet<String>()
        for (w in allWindows) {
            if (!shouldIgnorePackage(w.packageName)) {
                candidatePackages.add(w.packageName)
            }
        }
        if (!triggerPkg.isNullOrBlank() && !shouldIgnorePackage(triggerPkg)) {
            candidatePackages.add(triggerPkg)
        }

        // If user opened Android Settings (e.g., Force Stop App Info) or BlockedAppActivity is visible,
        // NEVER draw the fullscreen Pop-Up overlay on top of them!
        if (settingsVisible || blockedActivityVisible) {
            removeBlockingOverlay()
        }

        if (candidatePackages.isEmpty()) {
            sessionStartMsByPkg.clear()
            stopActiveTimerMonitor()
            removeBlockingOverlay()
            removeManualClosePill()
            escapeController.clearManualDismissIfExpiredOrCleared(blockedPkgStillVisible = false, nowMs = nowMs)
            stopWatchdog()
            return
        }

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
                matchedWindow = allWindows.firstOrNull { it.packageName == pkg }
                break
            }
        }

        if (matchedDecision == null) {
            removeBlockingOverlay()
            removeManualClosePill()
            escapeController.clearManualDismissIfExpiredOrCleared(blockedPkgStillVisible = false, nowMs = nowMs)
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

        // Check anti-loop grace windows (Manual 12s Pop-Up Close, Force Stop Settings, Emergency Unlock, Return Home settle)
        if (escapeController.shouldSuppressBlocking(
                pkg = matchedDecision.packageName,
                nowMs = nowMs,
                settingsWindowVisible = settingsVisible,
                blockedActivityVisible = blockedActivityVisible
            )
        ) {
            removeBlockingOverlay()
            return
        }

        val (screenW, screenH) = getScreenDimensions()
        val windowMode = MultiWindowBypassDetector.classifyBlockedWindow(
            blockedWindow = matchedWindow,
            screenWidth = screenW,
            screenHeight = screenH
        )

        val socialBlockFullscreenTop = allWindows.any {
            it.packageName == packageName && !MultiWindowBypassDetector.isConstrainedWindow(it, screenW, screenH)
        }
        if (socialBlockFullscreenTop && windowMode == BlockedWindowMode.FULLSCREEN && nowMs - lastEnforceAtMs < 1200L) {
            return
        }

        enforceBlock(
            decision = matchedDecision,
            windowMode = windowMode,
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
        // Grace window from 10-min Post Mode / Emergency Unlock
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
        windowMode: BlockedWindowMode,
        forceImmediate: Boolean
    ) {
        val now = System.currentTimeMillis()
        lastBlockedDecision = decision

        // Throttle analytics DB event recording to avoid duplicate counts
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

        if (!forceImmediate && decision.packageName == lastEnforcedPkg && now - lastEnforceAtMs < 350L) {
            if (windowMode != BlockedWindowMode.FULLSCREEN) {
                showBlockingOverlay(decision, windowMode)
            }
            return
        }
        lastEnforcedPkg = decision.packageName
        lastEnforceAtMs = now

        // Auto-pause active media playback (prevents YouTube from auto-shrinking into PiP on block
        // AND silences any already-playing PiP/Pop-Up video immediately).
        pauseBackgroundMediaPlayback(now)

        when (windowMode) {
            BlockedWindowMode.FLOATING_PIP_OR_POPUP -> {
                // NEVER spam GLOBAL_ACTION_HOME for floating PiP/Pop-Up windows — Android keeps
                // PiP/Pop-Up pinned over Home! Show the calm Smart Shield with 1-tap Force Stop,
                // 12s Manual Close window, Return Home, and Emergency Unlock.
                showBlockingOverlay(decision, BlockedWindowMode.FLOATING_PIP_OR_POPUP)
                startWatchdog(initialDelayMs = 600L)
            }

            BlockedWindowMode.SPLIT_SCREEN -> {
                showBlockingOverlay(decision, BlockedWindowMode.SPLIT_SCREEN)
                if (escapeController.canAutoCollapseWithHome(BlockedWindowMode.SPLIT_SCREEN, decision.packageName, now)) {
                    collapseSplitScreenOnce(decision)
                }
                startWatchdog(initialDelayMs = 600L)
            }

            BlockedWindowMode.FULLSCREEN -> {
                // Brief 90ms delay after media pause lets YouTube register pause before leaving fullscreen
                // so it exits cleanly instead of spawning an unwanted PiP mini-player.
                pendingActivityLaunch?.let { mainHandler.removeCallbacks(it) }
                val task = Runnable {
                    launchBlockedActivityNow(decision, startInChallenge = false)
                }
                pendingActivityLaunch = task
                mainHandler.postDelayed(task, 90L)
                startWatchdog(initialDelayMs = 700L)
            }
        }
    }

    private fun pauseBackgroundMediaPlayback(nowMs: Long) {
        if (nowMs - lastMediaPauseAtMs < 1_000L) return
        runCatching {
            val am = getSystemService(AudioManager::class.java) ?: return
            if (!am.isMusicActive) return
            lastMediaPauseAtMs = nowMs

            // 1. Standard media PAUSE key stops YouTube/video players cleanly before activity switch
            val uptime = SystemClock.uptimeMillis()
            am.dispatchMediaKeyEvent(KeyEvent(uptime, uptime, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
            am.dispatchMediaKeyEvent(KeyEvent(uptime, uptime, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))

            // 2. Brief transient audio focus fallback for players ignoring media key events
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setOnAudioFocusChangeListener {}
                .build()
            if (am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                mainHandler.postDelayed({ runCatching { am.abandonAudioFocusRequest(req) } }, 450L)
            }
        }
    }

    private fun collapseSplitScreenOnce(decision: BlockDecision) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        pendingActivityLaunch?.let { mainHandler.removeCallbacks(it) }
        val launchTask = Runnable {
            if (!isAnyBlockedWindowInMultiWindow()) {
                removeBlockingOverlay()
                launchBlockedActivityNow(decision, startInChallenge = false)
            }
            // If a constrained window is still open after ONE Home attempt, keep the calm Smart
            // Overlay visible WITHOUT looping GLOBAL_ACTION_HOME again.
        }
        pendingActivityLaunch = launchTask
        mainHandler.postDelayed(launchTask, 420L)
    }

    internal fun handleBlockedActivityEnteredMultiWindow() {
        mainHandler.post {
            val decision = lastBlockedDecision ?: return@post
            val nowMs = System.currentTimeMillis()
            showBlockingOverlay(decision, BlockedWindowMode.SPLIT_SCREEN)
            if (escapeController.canAutoCollapseWithHome(BlockedWindowMode.SPLIT_SCREEN, decision.packageName, nowMs)) {
                collapseSplitScreenOnce(decision)
            }
            startWatchdog(initialDelayMs = 600L)
        }
    }

    private fun launchBlockedActivityNow(decision: BlockDecision, startInChallenge: Boolean) {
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
            putExtra(BlockedAppActivity.EXTRA_HARD_MODE, true)
            putExtra(BlockedAppActivity.EXTRA_PLATFORM_KEY, decision.platform?.key ?: "")
            putExtra(BlockedAppActivity.EXTRA_REMAINING_MINUTES, decision.remainingMinutes)
            putExtra(BlockedAppActivity.EXTRA_START_IN_CHALLENGE, startInChallenge)
        }
        runCatching { startActivity(intent) }
    }

    private fun openAppInfoForForceStop(pkg: String) {
        val nowMs = System.currentTimeMillis()
        escapeController.beginForceStopGrace(pkg, nowMs)
        removeBlockingOverlay()
        removeManualClosePill()
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", pkg, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        runCatching { startActivity(intent) }
    }

    private fun startManualDismissWindow(decision: BlockDecision) {
        val nowMs = System.currentTimeMillis()
        val appLabel = resolveAppDisplayName(decision)
        escapeController.beginManualDismissGrace(decision.packageName, nowMs)
        removeBlockingOverlay()
        showManualClosePill(appLabel, PopupEscapeController.MANUAL_DISMISS_GRACE_MS / 1000L)
        startManualCloseTicker(decision.packageName, appLabel)
    }

    private fun startManualCloseTicker(pkg: String, appLabel: String) {
        manualCloseTickerRunnable?.let { mainHandler.removeCallbacks(it) }
        val ticker = object : Runnable {
            override fun run() {
                val nowMs = System.currentTimeMillis()
                val visible = collectVisibleAppWindows()
                val stillVisible = visible.any { it.packageName == pkg }
                if (!stillVisible) {
                    escapeController.clearManualDismissIfExpiredOrCleared(blockedPkgStillVisible = false, nowMs = nowMs)
                    removeManualClosePill()
                    removeBlockingOverlay()
                    stopWatchdog()
                    manualCloseTickerRunnable = null
                    return
                }
                val remSec = escapeController.manualDismissRemainingSeconds(nowMs)
                if (remSec <= 0) {
                    escapeController.clearManualDismissIfExpiredOrCleared(blockedPkgStillVisible = true, nowMs = nowMs)
                    removeManualClosePill()
                    manualCloseTickerRunnable = null
                    scanAndEnforce(triggerPkg = pkg, forceImmediate = true)
                } else {
                    manualClosePillView?.text = "Close $appLabel pop-up now • ${remSec}s"
                    mainHandler.postDelayed(this, 500L)
                }
            }
        }
        manualCloseTickerRunnable = ticker
        mainHandler.postDelayed(ticker, 500L)
    }

    /**
     * Calm, non-looping watchdog that cleans up overlays once a blocked window disappears and
     * respects ALL grace windows (Manual 12s Close, Force Stop Settings, Emergency Unlock).
     * NEVER spams GLOBAL_ACTION_HOME.
     */
    private fun startWatchdog(initialDelayMs: Long = 600L) {
        if (watchdogRunnable != null) return
        val runnable = object : Runnable {
            private var cleanTicks = 0
            override fun run() {
                if (!SocialBlockApplication.isInitialized()) {
                    removeBlockingOverlay()
                    removeManualClosePill()
                    stopWatchdog()
                    return
                }
                val visible = collectVisibleAppWindows()
                val nowMs = System.currentTimeMillis()
                val settingsVisible = visible.any { isSettingsPackage(it.packageName) && (it.isFocused || nowMs < escapeController.forceStopUntilMs) }
                val blockedActivityVisible = isBlockedActivityFocusedTop(visible)

                if (settingsVisible || blockedActivityVisible) {
                    removeBlockingOverlay()
                    mainHandler.postDelayed(this, 600L)
                    return
                }

                val settings = SocialBlockApplication.instance.settingsStore.current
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
                    if (escapeController.shouldSuppressBlocking(
                            pkg = remainingBlocked.packageName,
                            nowMs = nowMs,
                            settingsWindowVisible = false,
                            blockedActivityVisible = false
                        )
                    ) {
                        removeBlockingOverlay()
                        mainHandler.postDelayed(this, 500L)
                        return
                    }

                    val (sw, sh) = getScreenDimensions()
                    val mode = MultiWindowBypassDetector.classifyBlockedWindow(remainingBlockedWindow, sw, sh)
                    if (mode != BlockedWindowMode.FULLSCREEN) {
                        // Keep the calm Smart Overlay visible WITHOUT firing GLOBAL_ACTION_HOME in a loop!
                        showBlockingOverlay(remainingBlocked, mode)
                    } else {
                        removeBlockingOverlay()
                        launchBlockedActivityNow(remainingBlocked, startInChallenge = false)
                    }
                    mainHandler.postDelayed(this, 650L)
                } else {
                    removeBlockingOverlay()
                    removeManualClosePill()
                    cleanTicks++
                    if (cleanTicks < 3) {
                        mainHandler.postDelayed(this, 450L)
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
        manualCloseTickerRunnable?.let { mainHandler.removeCallbacks(it) }
        manualCloseTickerRunnable = null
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

    private fun resolveAppDisplayName(decision: BlockDecision): String {
        decision.platform?.displayName?.let { return it }
        return runCatching {
            val info = packageManager.getApplicationInfo(decision.packageName, 0)
            packageManager.getApplicationLabel(info).toString().ifBlank { decision.packageName }
        }.getOrDefault(decision.packageName)
    }

    /**
     * System-privileged fullscreen TYPE_ACCESSIBILITY_OVERLAY shield that covers Split-Screen,
     * Samsung Pop-up View, Android freeform windows, and PiP cleanly — with guaranteed zero-loop
     * dismissal controls: 1-tap Force Stop (App Info), 12s Manual Close window, Return to Home,
     * and Hard Mode 10-Min Emergency Unlock.
     */
    private fun showBlockingOverlay(decision: BlockDecision, mode: BlockedWindowMode) {
        if (overlayView != null && overlayShowingForPkg == decision.packageName && overlayShowingForMode == mode) return
        removeBlockingOverlay()
        removeManualClosePill()

        val wm = getSystemService(WindowManager::class.java) ?: return
        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()
        val appLabel = resolveAppDisplayName(decision)
        val isFloating = mode == BlockedWindowMode.FLOATING_PIP_OR_POPUP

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
            text = if (isFloating) "$appLabel Pop-Up Blocked" else "Split-Screen Blocked"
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
            text = if (isFloating) {
                "$appLabel is still open in Picture-in-Picture or Pop-Up View. Tap Force Stop to close it immediately, or use Close Pop-Up Manually (12s) to drag/dismiss it."
            } else {
                "$appLabel cannot be used in Split Screen while locked. Return to Home, Force Stop the app, or close the split window."
            }
            setTextColor(Color.parseColor("#A4A9B4"))
            textSize = 15f
            gravity = Gravity.CENTER
        }
        root.addView(subtitle, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(28) })

        // 1. Primary Action: Force Stop App (opens Android App Info cleanly — 100% guaranteed to kill PiP/Pop-Up!)
        val forceStopBtn = Button(this).apply {
            text = "Force Stop $appLabel"
            isAllCaps = false
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#8839EF"))
            }
            setOnClickListener {
                openAppInfoForForceStop(decision.packageName)
            }
        }
        root.addView(forceStopBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(52)
        ).apply { bottomMargin = dp(12) })

        // 2. Secondary Action: Close Pop-Up Manually (12s safe touch-through grace window)
        val manualCloseBtn = Button(this).apply {
            text = "Close Pop-Up Manually (12s)"
            isAllCaps = false
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#26FFFFFF"))
                setStroke(dp(1), Color.parseColor("#44FFFFFF"))
            }
            setOnClickListener {
                startManualDismissWindow(decision)
            }
        }
        root.addView(manualCloseBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(48)
        ).apply { bottomMargin = dp(12) })

        // 3. Tertiary Action: Return to Home Screen (single HOME call + settle window, zero loop)
        val homeBtn = Button(this).apply {
            text = "Return to Home Screen"
            isAllCaps = false
            setTextColor(Color.parseColor("#D4D8E0"))
            textSize = 14f
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#16FFFFFF"))
                setStroke(dp(1), Color.parseColor("#2AFFFFFF"))
            }
            setOnClickListener {
                escapeController.beginReturnHomeSettle(System.currentTimeMillis())
                removeBlockingOverlay()
                performGlobalAction(GLOBAL_ACTION_HOME)
                mainHandler.postDelayed({
                    if (!isAnyBlockedWindowVisible()) {
                        stopWatchdog()
                    } else {
                        scanAndEnforce(triggerPkg = decision.packageName, forceImmediate = false)
                    }
                }, PopupEscapeController.RETURN_HOME_SETTLE_MS + 100L)
            }
        }
        root.addView(homeBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(46)
        ).apply { bottomMargin = dp(12) })

        // 4. Hard Mode 10-Min Emergency Unlock (routes straight into BlockedAppActivity Hard Mode challenge)
        val unlockBtn = Button(this).apply {
            text = "10-Min Emergency Unlock (Hard Mode)"
            isAllCaps = false
            setTextColor(Color.parseColor("#B983FF"))
            textSize = 13f
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#1A8839EF"))
                setStroke(dp(1), Color.parseColor("#448839EF"))
            }
            setOnClickListener {
                escapeController.beginEmergencyUnlockGrace(System.currentTimeMillis())
                removeBlockingOverlay()
                launchBlockedActivityNow(decision, startInChallenge = true)
            }
        }
        root.addView(unlockBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(44)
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
            overlayShowingForMode = mode
        }
    }

    private fun showManualClosePill(appLabel: String, seconds: Long) {
        removeManualClosePill()
        val wm = getSystemService(WindowManager::class.java) ?: return
        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val pill = TextView(this).apply {
            text = "Close $appLabel pop-up now • ${seconds}s"
            setTextColor(Color.WHITE)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(18), dp(10), dp(18), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#EB16161C"))
                setStroke(dp(1), Color.parseColor("#CC8839EF"))
            }
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(48)
        }

        runCatching {
            wm.addView(pill, lp)
            manualClosePillView = pill
        }
    }

    private fun removeManualClosePill() {
        manualCloseTickerRunnable?.let { mainHandler.removeCallbacks(it) }
        manualCloseTickerRunnable = null
        val v = manualClosePillView ?: return
        manualClosePillView = null
        val wm = getSystemService(WindowManager::class.java)
        runCatching { wm?.removeViewImmediate(v) }
    }

    private fun removeBlockingOverlay() {
        val v = overlayView ?: return
        overlayView = null
        overlayShowingForPkg = null
        overlayShowingForMode = null
        val wm = getSystemService(WindowManager::class.java)
        runCatching { wm?.removeViewImmediate(v) }
    }

    private fun isBlockedActivityFocusedTop(allWindows: List<VisibleAppWindow>): Boolean {
        if (!BlockedAppActivity.isVisible) return false
        val selfWin = allWindows.firstOrNull { it.packageName == packageName } ?: return true
        return selfWin.isFocused
    }

    private fun collectVisibleAppWindows(): List<VisibleAppWindow> {
        val result = ArrayList<VisibleAppWindow>()
        val activeWindows = runCatching { windows }.getOrNull() ?: return result
        val density = resources.displayMetrics.density
        for (w in activeWindows) {
            if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val rootNode = runCatching { w.root }.getOrNull()
            val pkg = rootNode?.packageName?.toString()
            if (rootNode != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                @Suppress("DEPRECATION")
                runCatching { rootNode.recycle() }
            }
            if (!pkg.isNullOrBlank()) {
                val rect = Rect()
                runCatching { w.getBoundsInScreen(rect) }
                val isPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && w.isInPictureInPictureMode
                val win = VisibleAppWindow(
                    packageName = pkg,
                    width = rect.width(),
                    height = rect.height(),
                    isPictureInPicture = isPip,
                    layer = w.layer,
                    isFocused = w.isFocused
                )
                if (MultiWindowBypassDetector.isMeaningfulAppWindow(win, density)) {
                    result.add(win)
                }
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

    private fun isSettingsPackage(pkg: String): Boolean =
        pkg == "com.android.settings" ||
            pkg == "com.samsung.android.settings" ||
            pkg == "com.miui.securitycenter"

    private fun shouldIgnorePackage(pkg: String): Boolean {
        if (pkg == packageName) return true
        if (pkg == cachedLauncherPkg) return true
        if (isSettingsPackage(pkg)) return true
        return isIgnoredSystemOrUtilityPackage(pkg)
    }

    private fun resolveDefaultLauncherPackage(): String? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return info?.activityInfo?.packageName
    }

    override fun onInterrupt() {
        removeBlockingOverlay()
        removeManualClosePill()
    }

    companion object {
        @Volatile
        private var activeInstance: AppBlockerService? = null

        fun requestCollapseMultiWindow() {
            activeInstance?.handleBlockedActivityEnteredMultiWindow()
        }

        internal fun isIgnoredSystemOrUtilityPackage(pkg: String): Boolean {
            if (pkg == "com.android.systemui" || pkg == "android") return true
            if (pkg == "com.android.settings" || pkg == "com.samsung.android.settings") return true
            if (pkg == "com.android.permissioncontroller" || pkg == "com.google.android.permissioncontroller" ||
                pkg == "com.android.packageinstaller" || pkg == "com.google.android.packageinstaller"
            ) return true
            if (pkg == "com.android.launcher" || pkg == "com.android.launcher3" ||
                pkg == "com.google.android.apps.nexuslauncher" || pkg == "com.sec.android.app.launcher" ||
                pkg == "com.miui.home" || pkg == "com.oneplus.launcher" ||
                pkg == "com.oppo.launcher" || pkg == "com.realme.launcher" ||
                pkg == "com.huawei.android.launcher" || pkg == "com.teslacoilsw.launcher" ||
                pkg == "bitpit.launcher"
            ) return true
            if (pkg == "com.android.phone" || pkg == "com.android.server.telecom" || pkg == "com.android.emergency") return true
            if (pkg == "com.samsung.android.incallui" || pkg == "com.samsung.android.dialer" ||
                pkg == "com.google.android.dialer" || pkg == "com.android.dialer"
            ) return true
            // Samsung One UI & Android system floating utilities (Edge Panel, One Hand Operation+,
            // Smart Select, Biometric Prompt, AOD, Play Services autofill/dialogs) — never trigger Pop-Up Lock!
            if (pkg == "com.samsung.android.app.cocktailbarservice" ||
                pkg == "com.samsung.android.sidegesturepad" ||
                pkg == "com.samsung.android.app.smartcapture" ||
                pkg == "com.samsung.android.biometrics.app.setting" ||
                pkg == "com.samsung.android.app.aodservice" ||
                pkg == "com.samsung.android.dynamiclock" ||
                pkg == "com.samsung.android.forest" ||
                pkg == "com.google.android.gms" ||
                pkg == "com.google.android.apps.wellbeing"
            ) return true
            if (pkg.contains("inputmethod") || pkg.contains("keyboard") ||
                pkg.contains("gboard") || pkg.contains("honeyboard") || pkg.contains("swiftkey")
            ) return true
            return false
        }
    }
}
