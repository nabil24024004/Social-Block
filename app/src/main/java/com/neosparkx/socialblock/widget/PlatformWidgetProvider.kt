package com.neosparkx.socialblock.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.neosparkx.socialblock.MainActivity
import com.neosparkx.socialblock.R
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.model.Platform

/**
 * Base Home Screen Widget Provider launching a specific platform directly inside SocialBlock.
 * Always unlocked (no Pro/Paywall gating).
 */
abstract class BasePlatformWidgetProvider(
    private val platform: Platform
) : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val useClassic = if (SocialBlockApplication.isInitialized()) {
            SocialBlockApplication.instance.settingsStore.current.useClassicIcons
        } else false

        val iconRes = if (useClassic) platform.classicIconRes else platform.paintedIconRes
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("socialblock://open?platform=${platform.key}"),
            context,
            MainActivity::class.java
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

        val pi = PendingIntent.getActivity(
            context,
            8000 + platform.ordinal,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_platform).apply {
                setImageViewResource(R.id.widget_icon, iconRes)
                setOnClickPendingIntent(R.id.widget_root, pi)
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}

class InstagramWidgetProvider : BasePlatformWidgetProvider(Platform.INSTAGRAM)
class YouTubeWidgetProvider : BasePlatformWidgetProvider(Platform.YOUTUBE)
class TikTokWidgetProvider : BasePlatformWidgetProvider(Platform.TIKTOK)
class SnapchatWidgetProvider : BasePlatformWidgetProvider(Platform.SNAPCHAT)
class TwitterWidgetProvider : BasePlatformWidgetProvider(Platform.TWITTER)
class FacebookWidgetProvider : BasePlatformWidgetProvider(Platform.FACEBOOK)
class LinkedInWidgetProvider : BasePlatformWidgetProvider(Platform.LINKEDIN)

/**
 * 4-Slot Quick Launch Bar Widget (always unlocked).
 */
class QuickLaunchWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val settings = if (SocialBlockApplication.isInitialized()) {
            SocialBlockApplication.instance.settingsStore.current
        } else null

        val useClassic = settings?.useClassicIcons ?: false
        val slots = settings?.quickLaunchPlatforms?.take(4) ?: listOf(
            Platform.INSTAGRAM,
            Platform.YOUTUBE,
            Platform.TIKTOK,
            Platform.TWITTER
        )

        val slotViewIds = listOf(
            Triple(R.id.slot_1, R.id.slot_1_icon, R.id.slot_1_label),
            Triple(R.id.slot_2, R.id.slot_2_icon, R.id.slot_2_label),
            Triple(R.id.slot_3, R.id.slot_3_icon, R.id.slot_3_label),
            Triple(R.id.slot_4, R.id.slot_4_icon, R.id.slot_4_label)
        )

        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_launch)
            slots.forEachIndexed { idx, platform ->
                val (rootId, iconId, labelId) = slotViewIds[idx]
                views.setImageViewResource(
                    iconId,
                    if (useClassic) platform.classicIconRes else platform.paintedIconRes
                )
                views.setTextViewText(labelId, platform.displayName.substringBefore(" "))
                val intent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("socialblock://open?platform=${platform.key}"),
                    context,
                    MainActivity::class.java
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                val pi = PendingIntent.getActivity(
                    context,
                    8100 + idx,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                views.setOnClickPendingIntent(rootId, pi)
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}

fun refreshAllSocialBlockWidgets(context: Context) {
    val mgr = AppWidgetManager.getInstance(context) ?: return
    val providers = listOf(
        InstagramWidgetProvider::class.java,
        YouTubeWidgetProvider::class.java,
        TikTokWidgetProvider::class.java,
        SnapchatWidgetProvider::class.java,
        TwitterWidgetProvider::class.java,
        FacebookWidgetProvider::class.java,
        LinkedInWidgetProvider::class.java,
        QuickLaunchWidgetProvider::class.java,
        ScreenTimeWidgetProvider::class.java,
        FocusTimerWidgetProvider::class.java,
        DigitalWellbeingWidgetProvider::class.java
    )
    providers.forEach { cls ->
        val ids = mgr.getAppWidgetIds(ComponentName(context, cls))
        if (ids.isNotEmpty()) {
            val intent = Intent(context, cls).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            context.sendBroadcast(intent)
        }
    }
}
