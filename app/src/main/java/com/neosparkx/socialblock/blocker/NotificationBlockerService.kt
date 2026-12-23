package com.neosparkx.socialblock.blocker

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.neosparkx.socialblock.MainActivity
import com.neosparkx.socialblock.R
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.i18n.trCtx
import com.neosparkx.socialblock.model.Platform

/**
 * Intercepts notifications from native social media apps and replaces them with
 * clean SocialBlock notifications that deep-link into the sanitized WebView instead of
 * opening the addictive native app.
 */
class NotificationBlockerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || !SocialBlockApplication.isInitialized()) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val app = SocialBlockApplication.instance
        val settings = app.settingsStore.current
        if (!settings.notificationShieldEnabled) return

        val platform = Platform.fromPackage(pkg) ?: return
        if (platform.key !in settings.notificationShieldPlatforms) return

        val extras = sbn.notification?.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

        // Suppress original native social notification
        runCatching { cancelNotification(sbn.key) }

        app.usageRepository.recordEventAsync(
            platformKey = platform.key,
            eventType = "push_redirect",
            value = 1
        )

        // Do not re-post during active Sleep Lock
        if (settings.sleepEnabled) {
            val sleepEval = com.neosparkx.socialblock.data.ScheduleCalculator.evaluateSleep(
                now = java.time.LocalDateTime.now(),
                sleepEnabled = settings.sleepEnabled,
                perDaySchedule = settings.sleepSchedule,
                windDownMinutes = settings.sleepWindDownMinutes,
                morningLockEnabled = settings.sleepMorningLockEnabled,
                morningLockMinutes = settings.sleepMorningLockMinutes
            )
            if (sleepEval.phase == com.neosparkx.socialblock.data.SleepPhase.SLEEP_LOCKED) {
                return
            }
        }

        postRedirectedNotification(platform, title, text, sbn.id)
    }

    private fun postRedirectedNotification(
        platform: Platform,
        originalTitle: String,
        originalText: String,
        sourceId: Int
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val nm = getSystemService(NotificationManager::class.java) ?: return
        val deepLink = Uri.parse("socialblock://open?platform=${platform.key}")
        val intent = Intent(Intent.ACTION_VIEW, deepLink, this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = PendingIntent.getActivity(
            this,
            (platform.ordinal * 1000) + (sourceId and 0xFF),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val displayTitle = if (originalTitle.isNotEmpty()) {
            "${platform.displayName} • $originalTitle"
        } else {
            trCtx(this, "${platform.displayName} via SocialBlock")
        }
        val displayBody = originalText.ifEmpty { trCtx(this, "Tap to open cleanly inside SocialBlock") }

        val notif = NotificationCompat.Builder(this, SocialBlockApplication.CHANNEL_REDIRECTED_SOCIAL)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(displayTitle)
            .setContentText(displayBody)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        nm.notify(6200 + (platform.ordinal * 31) + (sourceId and 0x1F), notif)
    }
}
