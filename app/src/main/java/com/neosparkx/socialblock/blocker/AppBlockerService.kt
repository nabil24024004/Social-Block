package com.neosparkx.socialblock.blocker

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityEvent
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.data.ScheduleCalculator
import com.neosparkx.socialblock.data.ScreenTimeTracker
import com.neosparkx.socialblock.data.SleepPhase
import com.neosparkx.socialblock.model.AccountMode
import com.neosparkx.socialblock.model.Platform
import java.time.LocalDateTime

/**
 * AccessibilityService #1 (typeWindowStateChanged, 0x20):
 * Enforces:
 * - Sleep Lock & Morning Lock (blocks everything outside sleepAllowedPackages)
 * - Active Focus Session & Block Box
 * - Always-Blocked Native Social Apps
 * - Per-Platform / Global Daily Screen-Time Budgets
 * - Kid Mode Safelist
 * Respects 10-minute Post Mode overrides and never locks out launcher/SystemUI/SocialBlock.
 */
class AppBlockerService : AccessibilityService() {

    private var lastBlockedPkg: String = ""
    private var lastBlockedAtMs: Long = 0L
    private var cachedLauncherPkg: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        cachedLauncherPkg = resolveDefaultLauncherPackage()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (shouldIgnorePackage(pkg)) return
        if (!SocialBlockApplication.isInitialized()) return

        val app = SocialBlockApplication.instance
        val settings = app.settingsStore.current
        val nowMs = System.currentTimeMillis()

        // Grace window from 10-min Post Mode
        if (settings.isPostModeActive(pkg, nowMs)) return

        val platform = Platform.fromPackage(pkg)

        // 1. Sleep Lock / Morning Lock check
        val sleepEval = ScheduleCalculator.evaluateSleep(
            now = LocalDateTime.now(),
            sleepEnabled = settings.sleepEnabled,
            perDaySchedule = settings.sleepSchedule,
            windDownMinutes = settings.sleepWindDownMinutes,
            morningLockEnabled = settings.sleepMorningLockEnabled,
            morningLockMinutes = settings.sleepMorningLockMinutes
        )
        if ((sleepEval.phase == SleepPhase.SLEEP_LOCKED || sleepEval.phase == SleepPhase.MORNING_LOCK) &&
            pkg !in settings.sleepAllowedPackages
        ) {
            val reason = if (sleepEval.phase == SleepPhase.MORNING_LOCK) {
                BlockedAppActivity.REASON_MORNING_LOCK
            } else {
                BlockedAppActivity.REASON_SLEEP
            }
            launchBlockedOverlay(
                pkg = pkg,
                reason = reason,
                hardMode = settings.sleepStrictMode || settings.hardcoreMode,
                platform = platform,
                remainingMinutes = sleepEval.minutesUntilTransition
            )
            return
        }

        // 2. Block Box active
        if (settings.isBlockBoxActive(nowMs) && (pkg in settings.focusBlockedPackages || platform != null)) {
            val remMin = if (settings.blockBoxUntilMillis > nowMs) {
                ((settings.blockBoxUntilMillis - nowMs) / 60_000L).toInt().coerceAtLeast(1)
            } else 0
            launchBlockedOverlay(
                pkg = pkg,
                reason = BlockedAppActivity.REASON_BLOCK_BOX,
                hardMode = true,
                platform = platform,
                remainingMinutes = remMin
            )
            return
        }

        // 3. Active Focus Session
        if (settings.isFocusActive(nowMs) && (pkg in settings.focusBlockedPackages || platform != null)) {
            val remMin = ((settings.focusUntilMillis - nowMs) / 60_000L).toInt().coerceAtLeast(1)
            launchBlockedOverlay(
                pkg = pkg,
                reason = BlockedAppActivity.REASON_FOCUS,
                hardMode = settings.focusHardMode || settings.hardcoreMode,
                platform = platform,
                remainingMinutes = remMin
            )
            return
        }

        // 4. Kid Mode strict native social blocking
        if (settings.accountMode == AccountMode.KID && (platform != null || pkg in settings.blockedNativePackages)) {
            launchBlockedOverlay(
                pkg = pkg,
                reason = BlockedAppActivity.REASON_KID_MODE,
                hardMode = true,
                platform = platform,
                remainingMinutes = 0
            )
            return
        }

        // 5. Always-blocked native apps (redirect to sanitized WebView)
        if (pkg in settings.blockedNativePackages) {
            launchBlockedOverlay(
                pkg = pkg,
                reason = BlockedAppActivity.REASON_NATIVE_BLOCKED,
                hardMode = settings.hardcoreMode,
                platform = platform,
                remainingMinutes = 0
            )
            return
        }

        // 6. Per-platform daily budget check via exact UsageEvents + WebView combined totals
        if (platform != null) {
            val budgetMin = settings.platformDailyBudgets[platform.key] ?: 0
            if (budgetMin > 0) {
                val usedMin = queryTodayUsageMinutes(platform)
                if (usedMin >= budgetMin) {
                    launchBlockedOverlay(
                        pkg = pkg,
                        reason = BlockedAppActivity.REASON_DAILY_LIMIT,
                        hardMode = settings.hardcoreMode,
                        platform = platform,
                        remainingMinutes = 0
                    )
                }
            }
        }
    }

    private fun launchBlockedOverlay(
        pkg: String,
        reason: String,
        hardMode: Boolean,
        platform: Platform?,
        remainingMinutes: Int
    ) {
        val now = System.currentTimeMillis()
        if (pkg == lastBlockedPkg && now - lastBlockedAtMs < 1500L) return
        lastBlockedPkg = pkg
        lastBlockedAtMs = now

        if (SocialBlockApplication.isInitialized()) {
            SocialBlockApplication.instance.usageRepository.recordEventAsync(
                platformKey = platform?.key ?: pkg,
                eventType = "app_blocked",
                value = 1
            )
        }

        val intent = Intent(this, BlockedAppActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(BlockedAppActivity.EXTRA_PACKAGE, pkg)
            putExtra(BlockedAppActivity.EXTRA_REASON, reason)
            putExtra(BlockedAppActivity.EXTRA_HARD_MODE, hardMode)
            putExtra(BlockedAppActivity.EXTRA_PLATFORM_KEY, platform?.key ?: "")
            putExtra(BlockedAppActivity.EXTRA_REMAINING_MINUTES, remainingMinutes)
        }
        runCatching { startActivity(intent) }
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
        if (pkg == "com.android.phone" || pkg == "com.android.server.telecom" || pkg == "com.android.emergency") return true
        if (pkg == "com.samsung.android.incallui" || pkg == "com.samsung.android.dialer" || pkg == "com.google.android.dialer" || pkg == "com.android.dialer") return true
        if (pkg.contains("inputmethod") || pkg.contains("keyboard") || pkg.contains("gboard") || pkg.contains("honeyboard")) return true
        return false
    }

    private fun resolveDefaultLauncherPackage(): String? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return info?.activityInfo?.packageName
    }

    override fun onInterrupt() = Unit
}
