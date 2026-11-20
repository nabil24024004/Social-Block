package com.neosparkx.socialblock.blocker

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent

class UninstallProtectionReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "Disabling SocialBlock device protection removes uninstall prevention during active Focus, Sleep, or Parental locks."
    }

    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, UninstallProtectionReceiver::class.java)
    }
}
