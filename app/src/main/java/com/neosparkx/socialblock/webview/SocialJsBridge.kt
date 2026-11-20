package com.neosparkx.socialblock.webview

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.webkit.JavascriptInterface
import android.widget.Toast
import com.neosparkx.socialblock.SocialBlockApplication
import org.json.JSONObject

/**
 * Native JS bridge exposed as `window.zie1shuld` (matching SocialLite's bundled scripts & assets).
 */
class SocialJsBridge(
    private val context: Context,
    private val platformKey: String,
    private val onExitPlatform: () -> Unit = {},
    private val onKeepScreenOnChanged: (Boolean) -> Unit = {},
    private val onBannerStats: (posts: Int, ads: Int, suggested: Int) -> Unit = { _, _, _ -> },
    private val onCommentsRequested: (String) -> Unit = {},
    private val onSnapV2Message: (String) -> Unit = {}
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var postCount = 0
    private var adCount = 0
    private var suggestedCount = 0

    @JavascriptInterface
    fun logEvent(category: String?, detail: String?) {
        val cat = category?.trim().orEmpty()
        if (cat.isEmpty()) return
        if (SocialBlockApplication.isInitialized()) {
            SocialBlockApplication.instance.usageRepository.recordEventAsync(
                platformKey = platformKey,
                eventType = cat,
                value = 1
            )
        }
    }

    @JavascriptInterface
    fun onReelBlocked(platform: String?) {
        val key = platform?.takeIf { it.isNotBlank() } ?: platformKey
        if (SocialBlockApplication.isInitialized()) {
            SocialBlockApplication.instance.usageRepository.recordEventAsync(
                platformKey = key,
                eventType = "reel_blocked",
                value = 1
            )
        }
        haptic("light")
    }

    @JavascriptInterface
    fun onBlockingEvent(platform: String?, kind: String?) {
        val key = platform?.takeIf { it.isNotBlank() } ?: platformKey
        val ev = kind?.takeIf { it.isNotBlank() } ?: "reel_blocked"
        if (SocialBlockApplication.isInitialized()) {
            SocialBlockApplication.instance.usageRepository.recordEventAsync(
                platformKey = key,
                eventType = ev,
                value = 1
            )
        }
    }

    @JavascriptInterface
    fun shortFormAllowanceTick(platform: String?, seconds: Int): Boolean {
        if (!SocialBlockApplication.isInitialized()) return false
        return SocialBlockApplication.instance.settingsStore.tickShortFormAllowance(seconds.coerceAtLeast(1))
    }

    @JavascriptInterface
    fun onCreateAttempt(platform: String?) {
        if (SocialBlockApplication.isInitialized()) {
            SocialBlockApplication.instance.usageRepository.recordEventAsync(
                platformKey = platform ?: platformKey,
                eventType = "door_try",
                value = 1
            )
        }
    }

    @JavascriptInterface
    fun bannerEvent(jsonPayload: String?) {
        if (jsonPayload.isNullOrBlank()) return
        runCatching {
            val obj = JSONObject(jsonPayload)
            if (obj.optString("type") == "count") {
                val kind = obj.optString("kind", "post")
                val prev = obj.optString("previousKind", "")
                if (prev == "post" && postCount > 0) postCount--
                when (kind) {
                    "ad" -> adCount++
                    "suggested" -> suggestedCount++
                    else -> postCount++
                }
                val p = postCount
                val a = adCount
                val s = suggestedCount
                mainHandler.post { onBannerStats(p, a, s) }
            }
        }
    }

    @JavascriptInterface
    fun copyToClipboard(text: String?) {
        if (text.isNullOrEmpty()) return
        mainHandler.post {
            runCatching {
                val cm = context.getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("SocialBlock", text))
            }
        }
    }

    @JavascriptInterface
    fun haptic(kind: String?) {
        mainHandler.post {
            runCatching {
                val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(VibratorManager::class.java)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Vibrator::class.java)
                } ?: return@runCatching
                val ms = when (kind?.lowercase()) {
                    "heavy" -> 32L
                    "medium" -> 18L
                    else -> 10L
                }
                vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    @JavascriptInterface
    fun exitPlatform() {
        mainHandler.post { onExitPlatform() }
    }

    @JavascriptInterface
    fun showToast(message: String?) {
        if (message.isNullOrBlank()) return
        mainHandler.post {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    @JavascriptInterface
    fun setKeepScreenOn(on: Int) {
        mainHandler.post { onKeepScreenOnChanged(on != 0) }
    }

    @JavascriptInterface
    fun snapV2(payload: String?) {
        if (payload.isNullOrBlank()) return
        mainHandler.post { onSnapV2Message(payload) }
    }

    @JavascriptInterface
    fun openComments(payload: String?) {
        mainHandler.post { onCommentsRequested(payload.orEmpty()) }
    }

    companion object {
        const val BRIDGE_NAME = "zie1shuld"
    }
}
