package com.neosparkx.socialblock.blocker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.neosparkx.socialblock.SocialBlockApplication

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            SleepScheduler.rescheduleAll(context)
            runCatching { com.neosparkx.socialblock.widget.refreshAllSocialBlockWidgets(context) }
            if (SocialBlockApplication.isInitialized()) {
                val settings = SocialBlockApplication.instance.settingsStore.current
                if (settings.webBlockerEnabled && VpnService.prepare(context) == null) {
                    runCatching { WebBlockerVpnService.start(context) }
                }
            }
        }
    }
}
