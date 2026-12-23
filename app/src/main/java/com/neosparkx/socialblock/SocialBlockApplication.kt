package com.neosparkx.socialblock

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.neosparkx.socialblock.blocker.DomainFilter
import com.neosparkx.socialblock.data.ParentalPinManager
import com.neosparkx.socialblock.data.SettingsStore
import com.neosparkx.socialblock.data.UsageRepository
import com.neosparkx.socialblock.data.db.SocialBlockDatabase
import com.neosparkx.socialblock.i18n.AppI18n
import com.neosparkx.socialblock.i18n.trCtx

class SocialBlockApplication : Application() {

    lateinit var database: SocialBlockDatabase
        private set

    lateinit var settingsStore: SettingsStore
        private set

    lateinit var pinManager: ParentalPinManager
        private set

    lateinit var usageRepository: UsageRepository
        private set

    lateinit var domainFilter: DomainFilter
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        AppI18n.init(this)
        database = SocialBlockDatabase.getInstance(this)
        settingsStore = SettingsStore(this)
        pinManager = ParentalPinManager(this)
        usageRepository = UsageRepository(database.dao(), settingsStore)
        domainFilter = DomainFilter.fromAssets(this).apply {
            val s = settingsStore.current
            updateActiveRules(s.webBlockerCategories, s.webBlockerCustomDomains)
        }
        createNotificationChannels()
    }

    fun refreshNotificationChannels() {
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_VPN,
                trCtx(this, "Web Blocker DNS Shield"),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = trCtx(this@SocialBlockApplication, "Active while local DNS distraction blocking is running.")
                setShowBadge(false)
            },
            NotificationChannel(
                CHANNEL_YT_PLAYBACK,
                trCtx(this, "YouTube Background Playback"),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = trCtx(this@SocialBlockApplication, "Media controls for YouTube audio playback in SocialBlock.")
                setShowBadge(false)
            },
            NotificationChannel(
                CHANNEL_SLEEP_FOCUS,
                trCtx(this, "Sleep & Focus Reminders"),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = trCtx(this@SocialBlockApplication, "Bedtime wind-down, sleep lock, and focus session notifications.")
            },
            NotificationChannel(
                CHANNEL_REDIRECTED_SOCIAL,
                trCtx(this, "Redirected Social Alerts"),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = trCtx(this@SocialBlockApplication, "Social notifications rewritten to open safely inside SocialBlock.")
            }
        )
        nm.createNotificationChannels(channels)
    }

    companion object {
        const val CHANNEL_VPN = "socialblock_vpn"
        const val CHANNEL_YT_PLAYBACK = "socialblock_yt_playback"
        const val CHANNEL_SLEEP_FOCUS = "socialblock_sleep_focus"
        const val CHANNEL_REDIRECTED_SOCIAL = "socialblock_redirected_social"

        @Volatile
        lateinit var instance: SocialBlockApplication
            private set

        fun isInitialized(): Boolean = ::instance.isInitialized
    }
}
