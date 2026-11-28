package com.neosparkx.socialblock.blocker

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

data class ServiceHealthSnapshot(
    val appBlockerEnabled: Boolean,
    val nativeReelsShieldEnabled: Boolean,
    val notificationShieldEnabled: Boolean,
    val usageStatsGranted: Boolean,
    val overlayGranted: Boolean,
    val deviceAdminEnabled: Boolean,
    val notificationsGranted: Boolean,
    val batteryUnrestricted: Boolean,
    val exactAlarmsGranted: Boolean,
    val vpnActive: Boolean
) {
    val mandatoryShieldsGranted: Boolean
        get() = appBlockerEnabled && nativeReelsShieldEnabled && overlayGranted

    val mandatoryActiveCount: Int
        get() = listOf(appBlockerEnabled, nativeReelsShieldEnabled, overlayGranted).count { it }

    val activeCount: Int
        get() = listOf(
            appBlockerEnabled,
            nativeReelsShieldEnabled,
            notificationShieldEnabled,
            usageStatsGranted,
            overlayGranted,
            deviceAdminEnabled,
            notificationsGranted,
            batteryUnrestricted,
            exactAlarmsGranted
        ).count { it }

    companion object {
        val Empty = ServiceHealthSnapshot(
            appBlockerEnabled = false,
            nativeReelsShieldEnabled = false,
            notificationShieldEnabled = false,
            usageStatsGranted = false,
            overlayGranted = false,
            deviceAdminEnabled = false,
            notificationsGranted = false,
            batteryUnrestricted = false,
            exactAlarmsGranted = false,
            vpnActive = false
        )
    }
}

object ServiceHealthChecker {

    @Volatile
    var cachedSnapshot: ServiceHealthSnapshot? = null
        private set

    fun inspect(context: Context): ServiceHealthSnapshot {
        val masterAccessibilityOn = Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            0
        ) == 1
        val enabledAccessibility = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()

        val appBlockerComp = ComponentName(context, AppBlockerService::class.java).flattenToString()
        val appBlockerShort = ComponentName(context, AppBlockerService::class.java).flattenToShortString()
        val reelsComp = ComponentName(context, NativeReelsBlockerService::class.java).flattenToString()
        val reelsShort = ComponentName(context, NativeReelsBlockerService::class.java).flattenToShortString()

        val notifListeners = NotificationManagerCompat.getEnabledListenerPackages(context)
        val appOps = context.getSystemService(AppOpsManager::class.java)
        val usageMode = appOps?.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        ) ?: AppOpsManager.MODE_ERRORED

        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val adminActive = dpm?.isAdminActive(UninstallProtectionReceiver.componentName(context)) == true

        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true

        val pm = context.getSystemService(PowerManager::class.java)
        val ignoringBattery = pm?.isIgnoringBatteryOptimizations(context.packageName) == true

        val am = context.getSystemService(AlarmManager::class.java)
        val exactAlarms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { am?.canScheduleExactAlarms() == true }.getOrDefault(false)
        } else true

        return ServiceHealthSnapshot(
            appBlockerEnabled = masterAccessibilityOn && (enabledAccessibility.contains(appBlockerComp) || enabledAccessibility.contains(appBlockerShort)),
            nativeReelsShieldEnabled = masterAccessibilityOn && (enabledAccessibility.contains(reelsComp) || enabledAccessibility.contains(reelsShort)),
            notificationShieldEnabled = context.packageName in notifListeners,
            usageStatsGranted = usageMode == AppOpsManager.MODE_ALLOWED,
            overlayGranted = Settings.canDrawOverlays(context),
            deviceAdminEnabled = adminActive,
            notificationsGranted = notifGranted,
            batteryUnrestricted = ignoringBattery,
            exactAlarmsGranted = exactAlarms,
            vpnActive = WebBlockerVpnService.isRunning.value
        ).also { cachedSnapshot = it }
    }

    fun openAccessibilitySettings(context: Context) {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openUsageAccessSettings(context: Context) {
        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openOverlaySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun openNotificationListenerSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun openDeviceAdminPrompt(context: Context) {
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val component = UninstallProtectionReceiver.componentName(context)
        val activity = context.findActivity()

        // If already active, ACTION_ADD_DEVICE_ADMIN returns RESULT_OK immediately with no UI;
        // open the system Device Admin Apps screen instead so the user can review or deactivate it.
        if (dpm?.isAdminActive(component) == true) {
            val adminListIntent = Intent().apply {
                setClassName(
                    "com.android.settings",
                    "com.android.settings.Settings\$DeviceAdminSettingsActivity"
                )
                if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val opened = runCatching {
                (activity ?: context).startActivity(adminListIntent)
                true
            }.getOrDefault(false)
            if (!opened) openSecurityFallback(context)
            return
        }

        // Android's DeviceAdminAdd / Samsung SecDeviceAdminAdd strictly rejects FLAG_ACTIVITY_NEW_TASK
        // ("Cannot start ADD_DEVICE_ADMIN as a new task") — must launch directly from an Activity!
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component)
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Protects SocialBlock against impulsive uninstallation during Focus, Sleep, or Parental Locks."
            )
        }
        if (activity != null) {
            runCatching { activity.startActivity(intent) }.onFailure {
                openSecurityFallback(context)
            }
        } else {
            openSecurityFallback(context)
        }
    }

    private fun openSecurityFallback(context: Context) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val activity = context.findActivity()
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { (activity ?: context).startActivity(intent) }.onFailure {
            openAppDetailsSettings(context)
        }
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val opened = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (opened) return
        }
        openAppDetailsSettings(context)
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun isAndroid12Family(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt == Build.VERSION_CODES.S || sdkInt == Build.VERSION_CODES.S_V2

    fun androidShortName(sdkInt: Int = Build.VERSION.SDK_INT): String = when (sdkInt) {
        31 -> "Android 12"
        32 -> "Android 12L"
        33 -> "Android 13"
        34 -> "Android 14"
        35 -> "Android 15"
        36 -> "Android 16"
        else -> "Android"
    }

    fun androidVersionLabel(sdkInt: Int = Build.VERSION.SDK_INT): String =
        "${androidShortName(sdkInt)} (API $sdkInt)"
}
