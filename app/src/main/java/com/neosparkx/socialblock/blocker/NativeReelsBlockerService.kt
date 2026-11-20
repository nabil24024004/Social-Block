package com.neosparkx.socialblock.blocker

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.model.Platform
import kotlin.math.abs

/**
 * Pure geometric bounds record for deterministic unit testing of Reels vertical right-rail detection.
 */
internal data class ActionButtonAnchor(
    val kind: ActionKind,
    val centerX: Int,
    val centerY: Int
)

internal enum class ActionKind { LIKE, COMMENT, SHARE, SAVE }

/**
 * AccessibilityService #2:
 * Real-time short-form feed & distraction detector inside native Android social apps:
 * - Instagram: Reels, Explore, Stories, DM-Only mode, "You're all caught up" detection
 * - YouTube: Shorts player & Shorts tab, Search-Only mode
 * - TikTok: For You feed, Live, Shop
 * - Snapchat: Spotlight, Discover
 * - Facebook: Reels / Video / Watch tab & full-screen Reels player (including videos tapped from Home feed!)
 * - X / Twitter: For You tab, Explore
 */
class NativeReelsBlockerService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastBackActionAtMs: Long = 0L
    private var lastEventLoggedAtMs: Long = 0L
    private var lastBannerPkg: String = ""
    private var lastWindowClassByPkg: MutableMap<String, String> = mutableMapOf()
    private var activeBannerView: TextView? = null
    private val removeBannerRunnable = Runnable { removeOverlayBanner() }
    private var pendingRetryRunnable: Runnable? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !SocialBlockApplication.isInitialized()) return

        val evPkg = event.packageName?.toString().orEmpty()
        // Fast-path exit BEFORE touching rootInActiveWindow (avoids re-entrant IPC serialization stalls!)
        if (evPkg.isBlank() || evPkg == packageName || Platform.fromPackage(evPkg) == null) return

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val evCls = event.className?.toString()
            if (!evCls.isNullOrBlank()) {
                lastWindowClassByPkg[evPkg] = evCls
            }
        }

        // CRITICAL: Always verify the ACTUAL active foreground window package matches evPkg.
        // This guarantees a background Facebook event can NEVER trigger while the user is in Instagram.
        val root = rootInActiveWindow ?: return
        val activePkg = root.packageName?.toString().orEmpty()
        if (activePkg.isBlank() || activePkg != evPkg) {
            runCatching { root.recycle() }
            return
        }

        // Immediately clear any lingering shield banner when the user switches to a different social app
        if (lastBannerPkg.isNotEmpty() && activePkg != lastBannerPkg) {
            mainHandler.post { removeOverlayBanner() }
        }

        val platform = Platform.fromPackage(activePkg)
        if (platform == null) {
            runCatching { root.recycle() }
            return
        }

        val app = SocialBlockApplication.instance
        val settings = app.settingsStore.current
        if (!settings.nativeShieldEnabled || settings.isPostModeActive(activePkg)) {
            runCatching { root.recycle() }
            return
        }

        val detection = try {
            detectBlockedSurface(platform, activePkg, root, settings)
        } finally {
            runCatching { root.recycle() }
        }

        if (detection != null) {
            triggerIntervention(platform, activePkg, detection, app, settings)
        }
    }

    private fun triggerIntervention(
        platform: Platform,
        activePkg: String,
        detection: String,
        app: SocialBlockApplication,
        settings: AppSettingsState
    ) {
        val now = System.currentTimeMillis()
        if (now - lastBackActionAtMs < BACK_ACTION_COOLDOWN_MS) return

        if (settings.shortFormAllowanceMinutes > 0 && app.settingsStore.tickShortFormAllowance(2)) {
            return
        }

        lastBackActionAtMs = now
        performGlobalAction(GLOBAL_ACTION_BACK)

        if (now - lastEventLoggedAtMs >= STATS_AND_BANNER_COOLDOWN_MS) {
            lastEventLoggedAtMs = now
            app.usageRepository.recordEventAsync(
                platformKey = platform.key,
                eventType = "reel_blocked",
                value = 1
            )
            lastBannerPkg = activePkg
            showShieldBanner("${platform.displayName} $detection blocked by SocialBlock")
        }

        // Schedule a rapid post-animation verification retry: Facebook's Reels player frequently
        // swallows the very first BACK while its enter transition is still running.
        scheduleExitVerificationRetry(platform, activePkg, attempt = 1)
    }

    private fun scheduleExitVerificationRetry(platform: Platform, expectedPkg: String, attempt: Int) {
        if (attempt > MAX_EXIT_RETRIES) return
        pendingRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            if (!SocialBlockApplication.isInitialized()) return@Runnable
            val app = SocialBlockApplication.instance
            val settings = app.settingsStore.current
            if (!settings.nativeShieldEnabled || settings.isPostModeActive(expectedPkg)) return@Runnable

            val root = rootInActiveWindow ?: return@Runnable
            val currentPkg = root.packageName?.toString().orEmpty()
            if (currentPkg != expectedPkg) {
                runCatching { root.recycle() }
                return@Runnable
            }

            var stillBlocked = false
            var clickedPlayerBack = false
            try {
                stillBlocked = detectBlockedSurface(platform, currentPkg, root, settings) != null
                if (stillBlocked && attempt >= 2 && platform == Platform.FACEBOOK) {
                    // Fallback: click Facebook Reels player's top-left Back arrow directly if GLOBAL_ACTION_BACK was ignored
                    clickedPlayerBack = clickTopLeftBackButton(root)
                }
            } finally {
                runCatching { root.recycle() }
            }

            if (stillBlocked) {
                lastBackActionAtMs = System.currentTimeMillis()
                if (!clickedPlayerBack) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
                scheduleExitVerificationRetry(platform, expectedPkg, attempt + 1)
            }
        }
        pendingRetryRunnable = runnable
        mainHandler.postDelayed(runnable, RETRY_VERIFY_DELAY_MS)
    }

    private fun detectBlockedSurface(
        platform: Platform,
        activePkg: String,
        root: AccessibilityNodeInfo,
        s: AppSettingsState
    ): String? {
        return when (platform) {
            Platform.INSTAGRAM -> detectInstagram(root, s)
            Platform.YOUTUBE -> detectYouTube(root, s)
            Platform.TIKTOK -> detectTikTok(root, s)
            Platform.SNAPCHAT -> detectSnapchat(root, s)
            Platform.FACEBOOK -> detectFacebook(activePkg, root, s)
            Platform.TWITTER -> detectTwitter(root, s)
            else -> null
        }
    }

    private fun detectInstagram(root: AccessibilityNodeInfo, s: AppSettingsState): String? {
        if (s.nativeIgBlockReels) {
            if (hasAnyViewId(
                    root,
                    "com.instagram.android:id/clips_viewer_view_pager",
                    "com.instagram.android:id/clips_video_container",
                    "com.instagram.android:id/clips_viewer_root"
                )
            ) return "Reels"
            if (isSelectedTabMatching(root, setOf("reels", "clips"))) return "Reels"
        }
        if (s.nativeIgBlockExplore) {
            if (hasAnyViewId(root, "com.instagram.android:id/explore_grid_view", "com.instagram.android:id/search_tab")) {
                if (isSelectedTabMatching(root, setOf("search and explore", "explore"))) return "Explore"
            }
        }
        if (s.nativeIgBlockStories) {
            if (hasAnyViewId(root, "com.instagram.android:id/reel_viewer_root", "com.instagram.android:id/reel_viewer_image_view")) {
                return "Stories"
            }
        }
        if (s.nativeIgDmsOnly) {
            val inDm = hasAnyViewId(
                root,
                "com.instagram.android:id/direct_inbox_root",
                "com.instagram.android:id/direct_thread_root",
                "com.instagram.android:id/row_thread_composer_edittext"
            )
            if (!inDm) return "Feed (DM-Only)"
        }
        if (s.nativeIgCaughtUp) {
            if (hasTextMatching(root, "all caught up")) return "Suggested Feed"
        }
        return null
    }

    private fun detectYouTube(root: AccessibilityNodeInfo, s: AppSettingsState): String? {
        if (s.nativeYtBlockShorts) {
            if (hasAnyViewId(
                    root,
                    "com.google.android.youtube:id/reel_watch_fragment_root",
                    "com.google.android.youtube:id/reel_recycler",
                    "com.google.android.youtube:id/reel_player_page_container"
                )
            ) return "Shorts"
            if (isSelectedTabMatching(root, setOf("shorts"))) return "Shorts"
        }
        if (s.nativeYtSearchOnly) {
            val inSearchOrWatch = hasAnyViewId(
                root,
                "com.google.android.youtube:id/search_edit_text",
                "com.google.android.youtube:id/player_view",
                "com.google.android.youtube:id/watch_while_time_bar_view"
            )
            if (!inSearchOrWatch && isSelectedTabMatching(root, setOf("home"))) {
                return "Home Feed"
            }
        }
        return null
    }

    private fun detectTikTok(root: AccessibilityNodeInfo, s: AppSettingsState): String? {
        if (s.nativeTtBlockLive && hasTextMatching(root, "tap to watch live")) return "Live"
        if (s.nativeTtBlockShop && isSelectedTabMatching(root, setOf("shop"))) return "Shop"
        if (s.nativeTtBlockFyp && isSelectedTabMatching(root, setOf("for you", "home"))) return "For You Feed"
        return null
    }

    private fun detectSnapchat(root: AccessibilityNodeInfo, s: AppSettingsState): String? {
        if (s.nativeSnapBlockSpotlight && isSelectedTabMatching(root, setOf("spotlight"))) return "Spotlight"
        if (s.nativeSnapBlockDiscover && isSelectedTabMatching(root, setOf("stories", "discover"))) return "Discover"
        return null
    }

    /**
     * Multi-signal Facebook Reels detector covering:
     * 1. Native Reels / Video / Watch bottom/top nav tab selection
     * 2. Full-screen Reels viewer opened by tapping a Reel or video card on the Home feed
     *    (detected reliably via its distinctive right-edge vertical Like/Comment/Share/Save rail,
     *    explicit Reel player accessibility labels, or FbShortsViewer window class — regardless
     *    of whether audio is "Original audio" or a licensed music track!)
     */
    private fun detectFacebook(activePkg: String, root: AccessibilityNodeInfo, s: AppSettingsState): String? {
        if (!s.nativeFbBlockReels) return null

        val screenWidth = resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val screenHeight = resources.displayMetrics.heightPixels.coerceAtLeast(1)

        var homeTabSelected = false
        var reelsTabSelected = false
        var hasExplicitReelPlayerChrome = false
        var hasBottomCommentComposer = false
        var hasOriginalAudio = false
        val rightRailAnchors = ArrayList<ActionButtonAnchor>(8)
        val rect = Rect()

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_TREE_VISIT_NODES) {
            val node = queue.removeFirst()
            visited++

            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val text = node.text?.toString()?.trim().orEmpty()
            val descLower = desc.lowercase()
            val textLower = text.lowercase()
            val label = if (descLower.isNotEmpty()) descLower else textLower
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()

            // 1. Check tab selection state (only visible tabs so background fragments behind full-screen Reels don't mask detection)
            if (node.isSelected && node.isVisibleToUser && label.isNotEmpty()) {
                if (matchesTabName(label, HOME_TAB_NAMES)) {
                    homeTabSelected = true
                }
                if (matchesTabName(label, FB_REELS_TAB_NAMES)) {
                    reelsTabSelected = true
                }
            }

            // 2. Explicit Reels player view IDs / accessibility labels (never present on normal Home feed posts)
            if (node.isVisibleToUser && (
                    viewId.contains("fb_shorts") ||
                        viewId.contains("reels_viewer") ||
                        viewId.contains("shorts_viewer") ||
                        descLower.contains("pause reel") ||
                        descLower.contains("play reel") ||
                        descLower.contains("more options for reel") ||
                        descLower.contains("search reels") ||
                        descLower.contains("mute reel") ||
                        descLower.contains("unmute reel")
                    )
            ) {
                hasExplicitReelPlayerChrome = true
            }

            if (node.isVisibleToUser && (textLower.contains("original audio") || descLower.contains("original audio"))) {
                hasOriginalAudio = true
            }

            if (node.isVisibleToUser && (textLower.startsWith("add a comment") || descLower.startsWith("add a comment"))) {
                node.getBoundsInScreen(rect)
                if (rect.bottom > (screenHeight * 0.80f).toInt()) {
                    hasBottomCommentComposer = true
                }
            }

            // 3. Collect visible right-edge vertical action buttons (Like / Comment / Share / Save)
            val actionKind = if (node.isVisibleToUser) classifyReelActionNode(descLower, textLower) else null
            if (actionKind != null) {
                node.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0 &&
                    rect.centerX() > (screenWidth * 0.68f).toInt() &&
                    rect.centerY() in (screenHeight * 0.25f).toInt()..(screenHeight * 0.92f).toInt()
                ) {
                    rightRailAnchors.add(ActionButtonAnchor(actionKind, rect.centerX(), rect.centerY()))
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
            if (node !== root) runCatching { node.recycle() }
        }
        while (queue.isNotEmpty()) {
            val rem = queue.removeFirst()
            if (rem !== root) runCatching { rem.recycle() }
        }

        if (reelsTabSelected) return "Reels"

        // Check window class name for dedicated Facebook Reels / Shorts viewer activities
        val lastCls = lastWindowClassByPkg[activePkg]?.lowercase().orEmpty()
        if (lastCls.contains("fbshorts") || lastCls.contains("reelsviewer") || lastCls.contains("shortsviewer")) {
            return "Reels"
        }

        // Geometric right-rail Reels player detection (works on ALL full-screen reels — including music tracks
        // and videos tapped from the Home feed even if Facebook keeps a hidden Home fragment underneath!)
        if (isVerticalRightRailLayout(rightRailAnchors, screenWidth, hasBottomCommentComposer)) {
            return "Reels"
        }

        if (hasExplicitReelPlayerChrome) return "Reels"
        if (!homeTabSelected && hasOriginalAudio) return "Reels"

        return null
    }

    private fun clickTopLeftBackButton(root: AccessibilityNodeInfo): Boolean {
        val screenWidth = resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val screenHeight = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        val rect = Rect()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        var clicked = false

        while (queue.isNotEmpty() && visited < 120) {
            val node = queue.removeFirst()
            visited++
            val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            if (!clicked && node.isClickable &&
                (desc == "back" || desc == "navigate up" || desc == "close" || desc.startsWith("back,"))
            ) {
                node.getBoundsInScreen(rect)
                if (rect.centerX() < (screenWidth * 0.22f).toInt() &&
                    rect.centerY() < (screenHeight * 0.16f).toInt()
                ) {
                    clicked = node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
            }
            if (!clicked) {
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
            }
            if (node !== root) runCatching { node.recycle() }
            if (clicked) break
        }
        while (queue.isNotEmpty()) {
            val rem = queue.removeFirst()
            if (rem !== root) runCatching { rem.recycle() }
        }
        return clicked
    }

    private fun detectTwitter(root: AccessibilityNodeInfo, s: AppSettingsState): String? {
        if (s.nativeTwBlockForYou && isSelectedTabMatching(root, setOf("for you"))) return "For You"
        if (s.nativeTwBlockExplore && isSelectedTabMatching(root, setOf("search and explore", "explore"))) return "Explore"
        return null
    }

    private fun hasAnyViewId(root: AccessibilityNodeInfo, vararg ids: String): Boolean {
        for (id in ids) {
            val found = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull()
            if (!found.isNullOrEmpty()) {
                found.forEach { runCatching { it.recycle() } }
                return true
            }
        }
        return false
    }

    private fun hasTextMatching(root: AccessibilityNodeInfo, query: String): Boolean {
        val found = runCatching { root.findAccessibilityNodeInfosByText(query) }.getOrNull()
        val has = !found.isNullOrEmpty()
        found?.forEach { runCatching { it.recycle() } }
        return has
    }

    private fun isSelectedTabMatching(root: AccessibilityNodeInfo, names: Set<String>): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        var matched = false
        while (queue.isNotEmpty() && visited < MAX_TREE_VISIT_NODES) {
            val node = queue.removeFirst()
            visited++
            val label = (node.contentDescription?.toString() ?: node.text?.toString() ?: "").trim().lowercase()
            if (node.isSelected && label.isNotEmpty() && matchesTabName(label, names)) {
                matched = true
            }
            if (!matched) {
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
            }
            if (node !== root) runCatching { node.recycle() }
            if (matched) break
        }
        while (queue.isNotEmpty()) {
            val rem = queue.removeFirst()
            if (rem !== root) runCatching { rem.recycle() }
        }
        return matched
    }

    private fun showShieldBanner(message: String) {
        if (!Settings.canDrawOverlays(this)) return
        mainHandler.post {
            removeOverlayBanner()
            runCatching {
                val wm = getSystemService(WindowManager::class.java) ?: return@runCatching
                val tv = TextView(this).apply {
                    text = message
                    setTextColor(Color.WHITE)
                    textSize = 13f
                    setPadding(44, 24, 44, 24)
                    background = GradientDrawable().apply {
                        setColor(Color.argb(238, 20, 20, 24))
                        cornerRadius = 64f
                        setStroke(2, Color.argb(160, 136, 57, 239))
                    }
                }
                val lp = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = 140
                }
                wm.addView(tv, lp)
                activeBannerView = tv
                mainHandler.removeCallbacks(removeBannerRunnable)
                mainHandler.postDelayed(removeBannerRunnable, 2000L)
            }
        }
    }

    private fun removeOverlayBanner() {
        val view = activeBannerView ?: return
        activeBannerView = null
        lastBannerPkg = ""
        runCatching {
            val wm = getSystemService(WindowManager::class.java)
            wm?.removeView(view)
        }
    }

    override fun onDestroy() {
        pendingRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRetryRunnable = null
        removeOverlayBanner()
        super.onDestroy()
    }

    override fun onInterrupt() {}

    companion object {
        private const val BACK_ACTION_COOLDOWN_MS = 520L
        private const val STATS_AND_BANNER_COOLDOWN_MS = 1500L
        private const val RETRY_VERIFY_DELAY_MS = 320L
        private const val MAX_EXIT_RETRIES = 3
        private const val MAX_TREE_VISIT_NODES = 350

        private val HOME_TAB_NAMES = setOf("home", "feed")
        private val FB_REELS_TAB_NAMES = setOf("reels", "video", "watch")

        internal fun matchesTabName(labelLower: String, names: Set<String>): Boolean {
            return names.any {
                labelLower == it ||
                    labelLower.startsWith("$it,") ||
                    labelLower.contains("$it tab")
            }
        }

        internal fun classifyReelActionNode(descLower: String, textLower: String): ActionKind? {
            val d = descLower.ifEmpty { textLower }
            if (d.isEmpty() || d.length > 64) return null
            return when {
                d == "like" || d.startsWith("like") || d.contains(" like") || d.contains("react") -> ActionKind.LIKE
                d == "comment" || d.startsWith("comment") || d.contains(" comment") -> ActionKind.COMMENT
                d == "share" || d.startsWith("share") || d.contains(" share") -> ActionKind.SHARE
                d == "save" || d.startsWith("save") || d.contains(" save") || d.contains("bookmark") -> ActionKind.SAVE
                else -> null
            }
        }

        /**
         * Returns true when Facebook's distinctive full-screen Reels right-edge vertical action rail
         * is detected: Like, Comment, Share (and/or Save) stacked vertically along the right edge
         * (`centerX > 68%` width, tightly column-aligned, monotonically increasing Y).
         * Normal Facebook feed/photo posts arrange Like/Comment/Share horizontally and will never match.
         */
        internal fun isVerticalRightRailLayout(
            anchors: List<ActionButtonAnchor>,
            screenWidthPx: Int,
            hasBottomCommentComposer: Boolean
        ): Boolean {
            if (anchors.size < 2) return false
            val maxColumnDrift = (screenWidthPx * 0.14f).toInt().coerceAtLeast(60)
            val minVerticalGap = 36

            val likes = anchors.filter { it.kind == ActionKind.LIKE }
            val comments = anchors.filter { it.kind == ActionKind.COMMENT }
            val shares = anchors.filter { it.kind == ActionKind.SHARE }
            val saves = anchors.filter { it.kind == ActionKind.SAVE }

            // Primary 3-button vertical stack: Like -> Comment -> Share (or Save)
            for (l in likes) {
                for (c in comments) {
                    if (c.centerY - l.centerY >= minVerticalGap && abs(c.centerX - l.centerX) <= maxColumnDrift) {
                        val hasThird = shares.any { s ->
                            s.centerY - c.centerY >= minVerticalGap && abs(s.centerX - c.centerX) <= maxColumnDrift
                        } || saves.any { sv ->
                            sv.centerY - c.centerY >= minVerticalGap && abs(sv.centerX - c.centerX) <= maxColumnDrift
                        }
                        if (hasThird || hasBottomCommentComposer) {
                            return true
                        }
                    }
                }
            }

            // Secondary vertical stack if Like count label didn't include "like" text: Comment -> Share -> Save
            for (c in comments) {
                for (s in shares) {
                    if (s.centerY - c.centerY >= minVerticalGap && abs(s.centerX - c.centerX) <= maxColumnDrift) {
                        val hasSave = saves.any { sv ->
                            sv.centerY - s.centerY >= minVerticalGap && abs(sv.centerX - s.centerX) <= maxColumnDrift
                        }
                        if (hasSave || hasBottomCommentComposer) {
                            return true
                        }
                    }
                }
            }
            return false
        }
    }
}
