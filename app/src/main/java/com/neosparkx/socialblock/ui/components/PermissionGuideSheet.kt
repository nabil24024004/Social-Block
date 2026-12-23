package com.neosparkx.socialblock.ui.components

import com.neosparkx.socialblock.i18n.AppI18n

import android.content.Context
import android.os.Build
import androidx.annotation.RawRes
import com.neosparkx.socialblock.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.neosparkx.socialblock.blocker.ServiceHealthChecker
import com.neosparkx.socialblock.blocker.ServiceHealthSnapshot
import com.neosparkx.socialblock.ui.glass.GlassPillBadge
import com.neosparkx.socialblock.ui.glass.LiquidButton
import com.neosparkx.socialblock.ui.glass.LiquidButtonStyle
import com.neosparkx.socialblock.ui.glass.LiquidGlassCard
import com.neosparkx.socialblock.ui.glass.LiquidGlassSubCard
import com.neosparkx.socialblock.ui.glass.LiquidProgressBar
import com.neosparkx.socialblock.ui.glass.MonochromeGlassCanvas
import com.neosparkx.socialblock.ui.theme.SocialBlockColors

enum class ShieldPermissionItem(
    val title: String,
    val shortBenefit: String,
    val badgeTag: String,
    val isMandatory: Boolean,
    val icon: ImageVector,
    val privacyNote: String,
    val steps: List<String>,
    val primaryActionLabel: String,
    val mayTriggerRestrictedSetting: Boolean = false,
    @RawRes val guideVideoResId: Int? = null
) {
    APP_BLOCKER(
        title = AppI18n.tr("App & Sleep Blocker"),
        shortBenefit = AppI18n.tr("Locks distracting apps during Focus, Sleep & daily limits"),
        badgeTag = AppI18n.tr("Required"),
        isMandatory = true,
        icon = Icons.Rounded.Shield,
        privacyNote = AppI18n.tr("Prominent Disclosure: SocialBlock uses Android's AccessibilityService API strictly on-device to detect which app is currently in the foreground so it can enforce your Focus, Sleep, Block Box, and daily app limits. No passwords, keystrokes, messages, or personal data are ever collected, stored, or shared off your device."),
        steps = listOf(
            AppI18n.tr("Tap \"Open Accessibility Settings\" below."),
            AppI18n.tr("Tap \"Installed apps\" (Samsung One UI) or \"Downloaded apps\"."),
            AppI18n.tr("Select \"SocialBlock\" and switch it ON, then tap \"Allow\".")
        ),
        primaryActionLabel = AppI18n.tr("Open Accessibility Settings"),
        mayTriggerRestrictedSetting = true,
        guideVideoResId = R.raw.guide_app_blocker
    ),
    REELS_SHIELD(
        title = AppI18n.tr("Short-Form Feed Shield"),
        shortBenefit = AppI18n.tr("Blocks Reels, Shorts, Spotlight & FYP inside native apps"),
        badgeTag = AppI18n.tr("Required"),
        isMandatory = true,
        icon = Icons.Rounded.AccessibilityNew,
        privacyNote = AppI18n.tr("Prominent Disclosure: SocialBlock uses Android's AccessibilityService API strictly on-device to inspect view labels inside selected social apps, detect short-form video tabs (Reels, Shorts, Spotlight, For You), and navigate back cleanly. Zero screen content or personal data is ever recorded or transmitted."),
        steps = listOf(
            AppI18n.tr("Tap \"Open Accessibility Settings\" below."),
            AppI18n.tr("Tap \"Installed apps\" (Samsung One UI) or \"Downloaded apps\"."),
            AppI18n.tr("Select \"SocialBlock Short-Form Shield\" → toggle ON → tap \"Allow\".")
        ),
        primaryActionLabel = AppI18n.tr("Open Accessibility Settings"),
        mayTriggerRestrictedSetting = true,
        guideVideoResId = R.raw.guide_short_form
    ),
    OVERLAY(
        title = AppI18n.tr("Display Over Other Apps"),
        shortBenefit = AppI18n.tr("Shows the calm lock overlay & shield banner instantaneously"),
        badgeTag = AppI18n.tr("Required"),
        isMandatory = true,
        icon = Icons.Rounded.Layers,
        privacyNote = AppI18n.tr("Used only to draw the SocialBlock shield pill and blocked-app screen when a rule fires."),
        steps = listOf(
            AppI18n.tr("Tap \"Open Overlay Settings\" below."),
            AppI18n.tr("Find \"SocialBlock\" if prompted, then toggle \"Allow display over other apps\" ON.")
        ),
        primaryActionLabel = AppI18n.tr("Open Overlay Settings"),
        guideVideoResId = R.raw.guide_overlay
    ),
    USAGE_STATS(
        title = AppI18n.tr("Usage Access"),
        shortBenefit = AppI18n.tr("Tracks native app screen time & enforces daily budgets"),
        badgeTag = AppI18n.tr("Optional"),
        isMandatory = false,
        icon = Icons.Rounded.QueryStats,
        privacyNote = AppI18n.tr("Usage totals stay in your local Room database and are never uploaded anywhere."),
        steps = listOf(
            AppI18n.tr("Tap \"Open Usage Access\" below."),
            AppI18n.tr("Scroll to \"SocialBlock\" in the app list."),
            AppI18n.tr("Toggle \"Allow usage tracking\" ON.")
        ),
        primaryActionLabel = AppI18n.tr("Open Usage Access"),
        guideVideoResId = R.raw.guide_usage_access
    ),
    NOTIFICATIONS(
        title = AppI18n.tr("Notification Redirect Shield"),
        shortBenefit = AppI18n.tr("Rewrites social alerts to open safely inside SocialBlock"),
        badgeTag = AppI18n.tr("Optional"),
        isMandatory = false,
        icon = Icons.Rounded.NotificationsActive,
        privacyNote = "Only intercepts alerts from social apps you select; all notifications stay local.",
        steps = listOf(
            AppI18n.tr("Tap \"Open Notification Access\" below."),
            AppI18n.tr("Find \"SocialBlock Notification Shield\" and toggle it ON."),
            AppI18n.tr("Confirm \"Allow\" on the Android prompt.")
        ),
        primaryActionLabel = AppI18n.tr("Open Notification Access"),
        mayTriggerRestrictedSetting = true,
        guideVideoResId = R.raw.guide_notification_redirect
    ),
    BATTERY(
        title = AppI18n.tr("Unrestricted Battery"),
        shortBenefit = AppI18n.tr("Stops Android 12+ / One UI from pausing shields in background"),
        badgeTag = AppI18n.tr("Optional"),
        isMandatory = false,
        icon = Icons.Rounded.BatteryChargingFull,
        privacyNote = AppI18n.tr("SocialBlock uses event-driven services with near-zero idle battery drain."),
        steps = listOf(
            AppI18n.tr("Tap \"Open Battery Settings\" below."),
            AppI18n.tr("Switch the filter to \"All apps\", find \"SocialBlock\", and set battery usage to \"Unrestricted\" / \"Don't optimize\".")
        ),
        primaryActionLabel = AppI18n.tr("Open Battery Settings"),
        guideVideoResId = R.raw.guide_battery_unrestricted
    ),
    EXACT_ALARMS(
        title = AppI18n.tr("Exact Sleep & Focus Alarms"),
        shortBenefit = AppI18n.tr("Fires Sleep Lock bedtime & wake-up transitions on the exact minute"),
        badgeTag = AppI18n.tr("Optional"),
        isMandatory = false,
        icon = Icons.Rounded.Alarm,
        privacyNote = AppI18n.tr("Android 12+ requires Alarms & Reminders permission for on-the-minute Sleep Lock schedules."),
        steps = listOf(
            AppI18n.tr("Tap \"Open Alarms & Reminders\" below."),
            AppI18n.tr("Toggle \"Allow setting alarms and reminders\" ON for \"SocialBlock\".")
        ),
        primaryActionLabel = AppI18n.tr("Open Alarms & Reminders")
    ),
    DEVICE_ADMIN(
        title = AppI18n.tr("Uninstall Protection"),
        shortBenefit = AppI18n.tr("Prevents impulsive uninstall during Hard Mode or Kid locks"),
        badgeTag = AppI18n.tr("Optional"),
        isMandatory = false,
        icon = Icons.Rounded.AdminPanelSettings,
        privacyNote = AppI18n.tr("Uses zero wipe/lock policies — solely guards against accidental or impulsive removal."),
        steps = listOf(
            AppI18n.tr("Tap \"Open Device Admin\" below."),
            AppI18n.tr("Review the summary and tap \"Activate\".")
        ),
        primaryActionLabel = AppI18n.tr("Open Device Admin"),
        guideVideoResId = R.raw.guide_uninstall_protection
    );

    companion object {
        val mandatoryItems: List<ShieldPermissionItem> = listOf(
            APP_BLOCKER, REELS_SHIELD, OVERLAY
        )

        val videoGuideItems: List<ShieldPermissionItem> = entries.filter { it.guideVideoResId != null }
    }

    /**
     * Returns OS-version-tailored setup steps strictly for the device's current Android version.
     */
    fun stepsForSdk(sdkInt: Int = Build.VERSION.SDK_INT): List<String> {
        val osName = ServiceHealthChecker.androidShortName(sdkInt)
        if (ServiceHealthChecker.isAndroid12Family(sdkInt)) {
            return when (this) {
                APP_BLOCKER -> listOf(
                    AppI18n.tr("Tap \"Open Accessibility Settings\" below."),
                    AppI18n.tr("Open \"Downloaded apps\" (Pixel / Stock / Motorola) or \"Installed apps\" (Samsung One UI 4 / Xiaomi MIUI 13)."),
                    AppI18n.tr("Tap \"SocialBlock\", switch \"Use SocialBlock\" ON, and confirm \"Allow\".")
                )
                REELS_SHIELD -> listOf(
                    AppI18n.tr("Tap \"Open Accessibility Settings\" below."),
                    AppI18n.tr("Open \"Downloaded apps\" (Pixel / Stock) or \"Installed apps\" (Samsung One UI 4 / MIUI 13)."),
                    AppI18n.tr("Tap \"SocialBlock Short-Form Shield\", switch ON, and confirm \"Allow\".")
                )
                OVERLAY -> listOf(
                    AppI18n.tr("Tap \"Open Overlay Settings\" below (Settings → Apps → Special app access → Display over other apps)."),
                    AppI18n.tr("Select \"SocialBlock\" if prompted, then switch \"Allow display over other apps\" ON.")
                )
                USAGE_STATS -> listOf(
                    AppI18n.tr("Tap \"Open Usage Access\" below (Settings → Privacy or Apps → Special app access → Usage access)."),
                    AppI18n.tr("Find \"SocialBlock\" in the list and switch \"Permit usage access\" ON.")
                )
                NOTIFICATIONS -> listOf(
                    AppI18n.tr("Tap \"Open Notification Access\" below (Settings → Notifications → Device & app notifications)."),
                    AppI18n.tr("Select \"SocialBlock Notification Shield\", toggle it ON, and tap \"Allow\".")
                )
                BATTERY -> listOf(
                    AppI18n.tr("Tap \"Open Battery Settings\" below (or App Info → Battery)."),
                    AppI18n.tr("Select \"Unrestricted\" (Pixel / Samsung One UI 4) or \"No restrictions\" (MIUI 13)."),
                    AppI18n.tr("In App Info, also turn OFF \"Pause app activity if unused\" so $osName never hibernates your shields.")
                )
                EXACT_ALARMS -> listOf(
                    AppI18n.tr("Tap \"Open Alarms & Reminders\" below (Settings → Apps → Special app access → Alarms & reminders)."),
                    AppI18n.tr("Enable \"Allow setting alarms and reminders\" for \"SocialBlock\" so Sleep Lock transitions trigger on time.")
                )
                DEVICE_ADMIN -> steps
            }
        }
        return when (this) {
            BATTERY -> listOf(
                AppI18n.tr("Tap \"Open Battery Settings\" below (or App Info → App battery usage)."),
                AppI18n.tr("Allow background usage and select \"Unrestricted\" so $osName never pauses your shields.")
            )
            EXACT_ALARMS -> listOf(
                AppI18n.tr("Tap \"Open Alarms & Reminders\" below (Settings → Apps → Special app access → Alarms & reminders)."),
                AppI18n.tr("Toggle \"Allow setting alarms and reminders\" ON for \"SocialBlock\" so Sleep Lock schedules fire on the exact minute.")
            )
            else -> steps
        }
    }

    fun isGranted(h: ServiceHealthSnapshot): Boolean = when (this) {
        APP_BLOCKER -> h.appBlockerEnabled
        REELS_SHIELD -> h.nativeReelsShieldEnabled
        USAGE_STATS -> h.usageStatsGranted
        OVERLAY -> h.overlayGranted
        NOTIFICATIONS -> h.notificationShieldEnabled
        BATTERY -> h.batteryUnrestricted
        EXACT_ALARMS -> h.exactAlarmsGranted
        DEVICE_ADMIN -> h.deviceAdminEnabled
    }

    val requiresAccessibilityDisclosure: Boolean
        get() = this == APP_BLOCKER || this == REELS_SHIELD

    fun launchSettings(context: Context) {
        when (this) {
            APP_BLOCKER, REELS_SHIELD -> ServiceHealthChecker.openAccessibilitySettings(context)
            USAGE_STATS -> ServiceHealthChecker.openUsageAccessSettings(context)
            OVERLAY -> ServiceHealthChecker.openOverlaySettings(context)
            NOTIFICATIONS -> ServiceHealthChecker.openNotificationListenerSettings(context)
            BATTERY -> ServiceHealthChecker.openBatteryOptimizationSettings(context)
            EXACT_ALARMS -> ServiceHealthChecker.openExactAlarmSettings(context)
            DEVICE_ADMIN -> ServiceHealthChecker.openDeviceAdminPrompt(context)
        }
    }
}

@Composable
fun GuidedPermissionCard(
    item: ShieldPermissionItem,
    granted: Boolean,
    onClick: () -> Unit
) {
    LiquidGlassSubCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        selected = granted,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (granted) SocialBlockColors.Accent.copy(alpha = 0.18f)
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (granted) Icons.Rounded.CheckCircle else item.icon,
                    contentDescription = null,
                    tint = if (granted) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AppI18n.tr(item.title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = AppI18n.tr(item.shortBenefit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!granted) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (item.isMandatory) 0.12f else 0.07f)
                    ) {
                        Text(
                            text = AppI18n.tr(item.badgeTag),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (item.isMandatory) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (item.isMandatory) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            if (granted) {
                Text(
                    text = AppI18n.tr("Active"),
                    style = MaterialTheme.typography.labelMedium,
                    color = SocialBlockColors.Accent,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = AppI18n.tr("Guide"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionGuideSheet(
    item: ShieldPermissionItem,
    granted: Boolean,
    context: Context,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    var showFullscreenVideo by remember(item) { mutableStateOf(false) }
    var pendingVideoDisclosureItem by remember { mutableStateOf<ShieldPermissionItem?>(null) }
    val topSafeInsets = WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top)
    val consumeInnerVerticalOverscroll = remember(scrollState) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                return if (available.y < 0f || scrollState.maxValue > 0) {
                    Offset(0f, available.y)
                } else {
                    Offset.Zero
                }
            }

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity
            ): Velocity {
                return if (available.y < 0f || scrollState.maxValue > 0) {
                    Velocity(0f, available.y)
                } else {
                    Velocity.Zero
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = Modifier
            .windowInsetsPadding(topSafeInsets)
            .padding(top = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 20.dp)
        ) {
            // Fixed header (always below status bar / cutout; dragging header or handle dismisses sheet)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(
                            if (granted) SocialBlockColors.Accent.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (granted) Icons.Rounded.CheckCircle else item.icon,
                        contentDescription = null,
                        tint = if (granted) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        text = AppI18n.tr(item.title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (granted) {
                            AppI18n.tr("Already enabled on ${ServiceHealthChecker.androidVersionLabel()}")
                        } else {
                            AppI18n.tr("Step-by-step guide • ${ServiceHealthChecker.androidVersionLabel()}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (granted) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Scrollable guide body (wraps tightly when short; scrolls smoothly without dragging sheet)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .nestedScroll(consumeInnerVerticalOverscroll)
                    .verticalScroll(scrollState)
            ) {
                // Privacy Guarantee Banner (clean monochrome glass)
                LiquidGlassSubCard(
                    cornerRadius = 16.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp).padding(top = 2.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = AppI18n.tr(item.privacyNote),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item.guideVideoResId?.let { videoResId ->
                    Spacer(Modifier.height(14.dp))
                    GuidedVideoInlinePreview(
                        rawResId = videoResId,
                        title = item.title,
                        isPausedExternally = showFullscreenVideo,
                        onExpandFullscreen = { showFullscreenVideo = true }
                    )
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    text = AppI18n.tr("How to enable"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(10.dp))

                // Numbered Step-by-Step Rows (tailored to Android 12 vs Android 13+)
                val versionSteps = remember(item) { item.stepsForSdk() }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    versionSteps.forEachIndexed { idx, stepText ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = AppI18n.tr(stepText),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }

                // Version-specific OS helper callout (strictly shows only the current Android version)
                if (item.mayTriggerRestrictedSetting && !granted) {
                    val isAndroid12 = ServiceHealthChecker.isAndroid12Family()
                    val osName = ServiceHealthChecker.androidShortName()
                    Spacer(Modifier.height(16.dp))
                    LiquidGlassSubCard(
                        cornerRadius = 16.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isAndroid12) {
                                        AppI18n.tr("$osName Background Stability Tip")
                                    } else {
                                        AppI18n.tr("See \"Restricted setting\" on $osName?")
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (isAndroid12) {
                                    AppI18n.tr("Toggle the service ON directly under Downloaded/Installed apps. To keep shields running reliably after reboot on $osName, open App Info → Battery → Unrestricted and turn OFF \"Pause app activity if unused\".")
                                } else {
                                    AppI18n.tr("$osName blocks Accessibility for sideloaded APKs until unlocked once: open App Info → tap ⋮ (top-right) → \"Allow restricted settings\" → verify fingerprint/PIN, then return here.")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            LiquidButton(
                                onClick = { ServiceHealthChecker.openAppDetailsSettings(context) },
                                style = LiquidButtonStyle.SecondaryGlass,
                                height = 42.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(AppI18n.tr("Open SocialBlock App Info"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
            }

            Spacer(Modifier.height(16.dp))

            // Pinned focal accent Liquid Glass CTA (always visible & never cut off)
            LiquidButton(
                onClick = {
                    item.launchSettings(context)
                    onDismiss()
                },
                style = LiquidButtonStyle.Accent,
                height = 52.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (granted) AppI18n.tr("Review in Android Settings") else AppI18n.tr(item.primaryActionLabel),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    if (showFullscreenVideo) {
        GuidedVideoFullscreenDialog(
            initialItem = item,
            onDismiss = { showFullscreenVideo = false },
            onOpenSettingsForItem = { selected ->
                showFullscreenVideo = false
                if (selected.requiresAccessibilityDisclosure && !selected.isGranted(ServiceHealthChecker.inspect(context))) {
                    pendingVideoDisclosureItem = selected
                } else {
                    selected.launchSettings(context)
                    onDismiss()
                }
            }
        )
    }

    pendingVideoDisclosureItem?.let { target ->
        AccessibilityProminentDisclosureDialog(
            item = target,
            onDecline = { pendingVideoDisclosureItem = null },
            onAgree = {
                pendingVideoDisclosureItem = null
                target.launchSettings(context)
                onDismiss()
            }
        )
    }
}

/**
 * Standalone Google Play-compliant Prominent Disclosure modal dialog shown strictly before
 * opening PermissionGuideSheet or Android Accessibility Settings for APP_BLOCKER / REELS_SHIELD.
 * Provides two explicit equal-prominence action buttons ("Decline" and "Agree & Continue").
 * Back press is treated strictly as Decline; outside taps do not dismiss.
 */
@Composable
fun AccessibilityProminentDisclosureDialog(
    item: ShieldPermissionItem? = null,
    onDecline: () -> Unit,
    onAgree: () -> Unit
) {
    val accessDetail = when (item) {
        ShieldPermissionItem.APP_BLOCKER ->
            AppI18n.tr("Detects only the currently active foreground app package name on your device.")
        ShieldPermissionItem.REELS_SHIELD ->
            AppI18n.tr("Inspects non-sensitive UI tab labels inside selected social apps to identify short-form video tabs (Reels, Shorts, Spotlight, For You).")
        else ->
            AppI18n.tr("Detects the active foreground app package name and short-form video tab labels (Reels, Shorts, Spotlight, For You) inside selected social apps strictly on-device.")
    }

    Dialog(
        onDismissRequest = onDecline,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.62f))
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            LiquidGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                cornerRadius = 26.dp,
                elevated = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(SocialBlockColors.Accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccessibilityNew,
                                contentDescription = null,
                                tint = SocialBlockColors.Accent,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AppI18n.tr("AccessibilityService API Disclosure"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (item != null) {
                                    AppI18n.tr(item.title)
                                } else {
                                    AppI18n.tr("App & Sleep Blocker & Short-Form Feed Shield")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = AppI18n.tr("Before you enable this permission in Android Settings, please review how SocialBlock uses Android's AccessibilityService API:"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        LiquidGlassSubCard(
                            cornerRadius = 16.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                DisclosureBulletRow(text = accessDetail)
                                DisclosureBulletRow(
                                    text = AppI18n.tr("Used exclusively to enforce your Focus timers, Sleep Lock, Block Box, daily app limits, and to navigate cleanly out of short-form video feeds.")
                                )
                                DisclosureBulletRow(
                                    text = AppI18n.tr("100% on-device. SocialBlock never collects, logs, stores, or shares passwords, keystrokes, personal messages, or screen content.")
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LiquidButton(
                            onClick = onDecline,
                            style = LiquidButtonStyle.SecondaryGlass,
                            height = 48.dp,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = AppI18n.tr("Decline"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        LiquidButton(
                            onClick = onAgree,
                            style = LiquidButtonStyle.Accent,
                            height = 48.dp,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = AppI18n.tr("Agree & Continue"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DisclosureBulletRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(SocialBlockColors.Accent)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Full-screen Liquid Glass mandatory permissions gate shown if a user has not yet enabled
 * (or later revoked) any of the 3 required SocialBlock shields.
 */
@Composable
fun RequiredShieldsGateScreen(
    health: ServiceHealthSnapshot,
    context: Context
) {
    var activeGuideItem by remember { mutableStateOf<ShieldPermissionItem?>(null) }
    var pendingDisclosureItem by remember { mutableStateOf<ShieldPermissionItem?>(null) }
    var showAndroid12Guide by remember { mutableStateOf(false) }
    val mandatory = ShieldPermissionItem.mandatoryItems
    val grantedCount = mandatory.count { it.isGranted(health) }
    val nextMissing = mandatory.firstOrNull { !it.isGranted(health) }
    val onRequestPermission: (ShieldPermissionItem) -> Unit = { perm ->
        if (perm.requiresAccessibilityDisclosure && !perm.isGranted(health)) {
            pendingDisclosureItem = perm
        } else {
            activeGuideItem = perm
        }
    }

    MonochromeGlassCanvas(modifier = Modifier.fillMaxSize()) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.Center)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Text(
                    text = AppI18n.tr("Required Shields Needed"),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = AppI18n.tr("Enable all 3 core system shields below to enter SocialBlock. Once active, you can fine-tune or manage every shield anytime in Profile → Settings."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 26.dp,
                    elevated = true
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = AppI18n.tr("Mandatory Shields"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = AppI18n.tr("$grantedCount/${mandatory.size} active"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = SocialBlockColors.Accent
                            )
                        }
                        LiquidProgressBar(
                            progress = grantedCount.toFloat() / mandatory.size.toFloat(),
                            height = 6.dp
                        )
                        mandatory.forEach { item ->
                            GuidedPermissionCard(
                                item = item,
                                granted = item.isGranted(health),
                                onClick = { onRequestPermission(item) }
                            )
                        }
                        LiquidButton(
                            onClick = { showAndroid12Guide = true },
                            style = LiquidButtonStyle.SecondaryGlass,
                            height = 42.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = AppI18n.tr(DeviceSetupGuideProvider.buttonLabel()),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Text(
                    text = AppI18n.tr("This screen updates automatically as soon as you return from Android Settings."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                )
            }

            LiquidButton(
                onClick = {
                    if (nextMissing != null) onRequestPermission(nextMissing)
                },
                style = LiquidButtonStyle.Accent,
                height = 54.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (nextMissing != null) {
                        AppI18n.tr("Enable ${nextMissing.title}")
                    } else {
                        AppI18n.tr("Entering SocialBlock...")
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        activeGuideItem?.let { item ->
            PermissionGuideSheet(
                item = item,
                granted = item.isGranted(health),
                context = context,
                onDismiss = { activeGuideItem = null }
            )
        }

        pendingDisclosureItem?.let { item ->
            AccessibilityProminentDisclosureDialog(
                item = item,
                onDecline = { pendingDisclosureItem = null },
                onAgree = {
                    pendingDisclosureItem = null
                    activeGuideItem = item
                }
            )
        }

        if (showAndroid12Guide) {
            DeviceSetupGuideSheet(
                context = context,
                onDismiss = { showAndroid12Guide = false }
            )
        }
    }
}

data class DeviceSetupGuideContent(
    val shortName: String,
    val buttonLabel: String,
    val sheetTitle: String,
    val sheetSubtitle: String,
    val checklistTitle: String,
    val checklistBadge: String,
    val checklistBullets: List<String>,
    val oemTitle: String,
    val oemBullets: List<String>
)

/**
 * Produces setup instructions strictly tailored to the device's detected Android version
 * so users only see instructions that apply to their exact OS (no unrelated older/newer guides).
 */
object DeviceSetupGuideProvider {

    fun buttonLabel(sdkInt: Int = Build.VERSION.SDK_INT): String =
        "${ServiceHealthChecker.androidShortName(sdkInt)} Setup Guide"

    fun forSdk(sdkInt: Int = Build.VERSION.SDK_INT): DeviceSetupGuideContent {
        val osName = ServiceHealthChecker.androidShortName(sdkInt)
        val versionLabel = ServiceHealthChecker.androidVersionLabel(sdkInt)

        return when (sdkInt) {
            31, 32 -> DeviceSetupGuideContent(
                shortName = osName,
                buttonLabel = "$osName Setup Guide",
                sheetTitle = "$osName Setup Guide",
                sheetSubtitle = "Tailored setup checklist for $versionLabel",
                checklistTitle = "$osName Setup Checklist",
                checklistBadge = osName,
                checklistBullets = listOf(
                    "1. Accessibility Shields: Open Settings → Accessibility → Downloaded apps (Pixel / Stock) or Installed apps (Samsung One UI 4 / Xiaomi MIUI 13). Enable both \"SocialBlock\" and \"SocialBlock Short-Form Shield\" and tap Allow.",
                    "2. Display Over Other Apps: Open Settings → Apps → Special app access → Display over other apps → SocialBlock → Allow display over other apps.",
                    "3. Usage Access (Screen Time & Daily Limits): Open Settings → Privacy (or Apps → Special app access) → Usage access → SocialBlock → Permit usage access.",
                    "4. Alarms & Reminders (Exact Sleep Lock): Open Settings → Apps → Special app access → Alarms & reminders → SocialBlock → Allow so bedtime and wake-up schedules trigger on the exact minute.",
                    "5. Unrestricted Battery & Anti-Hibernation: Open SocialBlock App Info → Battery → select \"Unrestricted\" (or \"No restrictions\" on MIUI 13), and turn OFF \"Pause app activity if unused\".",
                    "6. Local DNS Web Blocker: Enable Local DNS Web Blocker in Blocking and tap OK on the system VPN prompt (100% local on-device filter).",
                    "7. Home Screen Widgets: Long-press your home screen → Widgets → SocialBlock to add Focus Timer (4×1), Screen Time (4×2), and Digital Wellbeing (4×2)."
                ),
                oemTitle = "$osName Manufacturer Tips",
                oemBullets = listOf(
                    "Samsung (One UI 4): Accessibility → Installed apps. Also open Battery & device care → Battery → Background usage limits → Never sleeping apps → add SocialBlock.",
                    "Xiaomi / Redmi / POCO (MIUI 13): Accessibility → Downloaded apps. Enable Autostart in App Info, set Battery saver to \"No restrictions\", and lock SocialBlock in Recents.",
                    "Google Pixel & Stock $osName: Accessibility → Downloaded apps. Notifications are enabled automatically.",
                    "OnePlus (OxygenOS 12) / Realme UI 3 / OPPO: App Management → SocialBlock → Battery usage → enable Allow background activity & Allow auto-launch."
                )
            )

            33 -> DeviceSetupGuideContent(
                shortName = osName,
                buttonLabel = "$osName Setup Guide",
                sheetTitle = "$osName Setup Guide",
                sheetSubtitle = "Tailored setup checklist for $versionLabel",
                checklistTitle = "$osName Setup Checklist",
                checklistBadge = osName,
                checklistBullets = listOf(
                    "1. Unlock Restricted Settings (if sideloaded): Open SocialBlock App Info → tap ⋮ (top-right) → \"Allow restricted settings\" → authenticate with PIN/fingerprint.",
                    "2. Accessibility Shields: Open Settings → Accessibility → Downloaded apps (or Installed apps on One UI 5). Enable \"SocialBlock\" and \"SocialBlock Short-Form Shield\" → Allow.",
                    "3. Display Over Other Apps: Settings → Apps → Special app access → Display over other apps → SocialBlock → Allow.",
                    "4. Notifications Permission: Allow SocialBlock notifications when prompted so Focus, Sleep, and Local DNS VPN status indicators appear.",
                    "5. Usage Access & Exact Alarms: Enable Usage access for screen-time budgets and Alarms & reminders for on-the-minute Sleep Lock transitions.",
                    "6. Unrestricted Battery: Open App Info → Battery → Unrestricted and turn OFF \"Pause app activity if unused\"."
                ),
                oemTitle = "$osName Manufacturer Tips",
                oemBullets = listOf(
                    "Samsung (One UI 5): Accessibility → Installed apps. Add SocialBlock to Battery → Background usage limits → Never sleeping apps.",
                    "Xiaomi / Redmi / POCO (MIUI 14): Enable Autostart in App Info, set Battery saver to \"No restrictions\", and unlock Restricted Settings in App Info if sideloaded.",
                    "Google Pixel & Stock $osName: Accessibility → Downloaded apps. Tap ⋮ in App Info first if \"Restricted setting\" appears.",
                    "OnePlus (OxygenOS 13) / Realme UI 4 / OPPO: App Management → SocialBlock → Battery usage → Allow background activity & Allow auto-launch."
                )
            )

            34 -> DeviceSetupGuideContent(
                shortName = osName,
                buttonLabel = "$osName Setup Guide",
                sheetTitle = "$osName Setup Guide",
                sheetSubtitle = "Tailored setup checklist for $versionLabel",
                checklistTitle = "$osName Setup Checklist",
                checklistBadge = osName,
                checklistBullets = listOf(
                    "1. Unlock Restricted Settings (if sideloaded): Open SocialBlock App Info → tap ⋮ (top-right) → \"Allow restricted settings\" → confirm fingerprint/PIN.",
                    "2. Accessibility Shields: Open Settings → Accessibility → Downloaded apps (or Installed apps on One UI 6). Enable \"SocialBlock\" and \"SocialBlock Short-Form Shield\" → Allow.",
                    "3. Display Over Other Apps: Settings → Apps → Special app access → Display over other apps → SocialBlock → Allow.",
                    "4. Alarms & Reminders (Important on $osName): Open Settings → Apps → Special app access → Alarms & reminders → SocialBlock → Allow so Sleep Lock schedules fire on the exact minute.",
                    "5. Notifications & Usage Access: Allow Notifications for shield status banners and permit Usage access for native screen-time tracking.",
                    "6. Unrestricted Battery: Open App Info → App battery usage → Allow background usage → Unrestricted."
                ),
                oemTitle = "$osName Manufacturer Tips",
                oemBullets = listOf(
                    "Samsung (One UI 6): Accessibility → Installed apps. Add SocialBlock to Device care → Battery → Background usage limits → Never sleeping apps.",
                    "Xiaomi / Redmi / POCO (HyperOS 1): Enable Autostart in App Info, set Battery to \"No restrictions\", and allow Restricted Settings if sideloaded.",
                    "Google Pixel & Stock $osName: Accessibility → Downloaded apps. Ensure Alarms & reminders is enabled for Sleep Lock.",
                    "OnePlus (OxygenOS 14) / Realme UI 5 / OPPO: App Management → SocialBlock → Battery usage → Allow background activity & auto-launch."
                )
            )

            35 -> DeviceSetupGuideContent(
                shortName = osName,
                buttonLabel = "$osName Setup Guide",
                sheetTitle = "$osName Setup Guide",
                sheetSubtitle = "Tailored setup checklist for $versionLabel",
                checklistTitle = "$osName Setup Checklist",
                checklistBadge = osName,
                checklistBullets = listOf(
                    "1. Unlock Restricted Settings (if sideloaded): Open SocialBlock App Info → tap ⋮ (top-right) → \"Allow restricted settings\" → verify fingerprint/PIN.",
                    "2. Accessibility Shields: Open Settings → Accessibility → Downloaded apps (or Installed apps on One UI 7). Enable \"SocialBlock\" and \"SocialBlock Short-Form Shield\" → Allow.",
                    "3. Display Over Other Apps: Settings → Apps → Special app access → Display over other apps → SocialBlock → Allow.",
                    "4. Alarms & Reminders: Open Settings → Apps → Special app access → Alarms & reminders → SocialBlock → Allow for exact Sleep Lock & Wind-Down schedules.",
                    "5. Notifications & Usage Access: Approve Notifications for Focus/DNS shield indicators and permit Usage access for native screen-time tracking.",
                    "6. Unrestricted Battery: Open App Info → App battery usage → Allow background usage → tap the label → select \"Unrestricted\"."
                ),
                oemTitle = "$osName Manufacturer Tips",
                oemBullets = listOf(
                    "Samsung (One UI 7): Accessibility → Installed apps. Add SocialBlock to Battery → Background usage limits → Never sleeping apps.",
                    "Xiaomi / Redmi / POCO (HyperOS 2): Enable Autostart in App Info, choose \"No restrictions\" under Battery, and allow Restricted Settings if sideloaded.",
                    "Google Pixel & Stock $osName: Accessibility → Downloaded apps. Note that apps installed inside Private Space are isolated by $osName.",
                    "OnePlus (OxygenOS 15) / Realme UI 6 / OPPO: App Management → SocialBlock → Battery usage → Allow background activity & auto-launch."
                )
            )

            else -> DeviceSetupGuideContent(
                shortName = osName,
                buttonLabel = "$osName Setup Guide",
                sheetTitle = "$osName Setup Guide",
                sheetSubtitle = "Tailored setup checklist for $versionLabel",
                checklistTitle = "$osName Setup Checklist",
                checklistBadge = osName,
                checklistBullets = listOf(
                    "1. Unlock Restricted Settings (if sideloaded): Open SocialBlock App Info → tap ⋮ (top-right) → \"Allow restricted settings\" → authenticate with fingerprint/PIN.",
                    "2. Accessibility Shields: Open Settings → Accessibility → Downloaded apps (or Installed apps on Samsung One UI). Enable \"SocialBlock\" and \"SocialBlock Short-Form Shield\" → Allow.",
                    "3. Display Over Other Apps: Settings → Apps → Special app access → Display over other apps → SocialBlock → Allow.",
                    "4. Alarms & Reminders: Open Settings → Apps → Special app access → Alarms & reminders → SocialBlock → Allow so Sleep Lock transitions trigger on time.",
                    "5. Notifications & Usage Access: Allow Notifications for shield status banners and enable Usage access for native screen-time analytics.",
                    "6. Unrestricted Battery: Open App Info → App battery usage → Allow background usage → select \"Unrestricted\"."
                ),
                oemTitle = "$osName Manufacturer Tips",
                oemBullets = listOf(
                    "Samsung (One UI): Accessibility → Installed apps. Add SocialBlock to Battery → Background usage limits → Never sleeping apps.",
                    "Xiaomi / Redmi / POCO (HyperOS): Enable Autostart in App Info, set Battery to \"No restrictions\", and unlock Restricted Settings if sideloaded.",
                    "Google Pixel & Stock $osName: Accessibility → Downloaded apps. Keep Alarms & reminders and Unrestricted battery enabled.",
                    "OnePlus / Realme / OPPO: App Management → SocialBlock → Battery usage → Allow background activity & auto-launch."
                )
            )
        }
    }
}

/**
 * Scrollable bottom sheet displaying setup instructions strictly for the device's current Android version.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceSetupGuideSheet(
    context: Context,
    onDismiss: () -> Unit
) {
    val guide = remember { DeviceSetupGuideProvider.forSdk() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }
    val topSafeInsets = WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top)
    val consumeInnerOverscroll = remember(scrollState) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset = if (available.y < 0f || scrollState.maxValue > 0) Offset(0f, available.y) else Offset.Zero

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity
            ): Velocity = if (available.y < 0f || scrollState.maxValue > 0) Velocity(0f, available.y) else Velocity.Zero
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = Modifier
            .windowInsetsPadding(topSafeInsets)
            .padding(top = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(SocialBlockColors.Accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = SocialBlockColors.Accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = AppI18n.tr(guide.sheetTitle),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = AppI18n.tr(guide.sheetSubtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                LiquidButton(
                    onClick = onDismiss,
                    style = LiquidButtonStyle.Accent,
                    height = 38.dp
                ) {
                    Text(AppI18n.tr("Done"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .nestedScroll(consumeInnerOverscroll)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GuideSectionCard(
                    title = AppI18n.tr(guide.checklistTitle),
                    badge = AppI18n.tr(guide.checklistBadge),
                    bullets = guide.checklistBullets.map { AppI18n.tr(it) }
                )

                GuideSectionCard(
                    title = AppI18n.tr(guide.oemTitle),
                    badge = AppI18n.tr("OEM Guide"),
                    bullets = guide.oemBullets.map { AppI18n.tr(it) }
                )
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidButton(
                    onClick = { ServiceHealthChecker.openAppDetailsSettings(context) },
                    style = LiquidButtonStyle.SecondaryGlass,
                    height = 46.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(AppI18n.tr("App Info"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                }
                LiquidButton(
                    onClick = {
                        val health = ServiceHealthChecker.inspect(context)
                        if (!health.appBlockerEnabled || !health.nativeReelsShieldEnabled) {
                            showAccessibilityDisclosure = true
                        } else {
                            ServiceHealthChecker.openAccessibilitySettings(context)
                        }
                    },
                    style = LiquidButtonStyle.Accent,
                    height = 46.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(AppI18n.tr("Accessibility"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showAccessibilityDisclosure) {
        AccessibilityProminentDisclosureDialog(
            item = null,
            onDecline = { showAccessibilityDisclosure = false },
            onAgree = {
                showAccessibilityDisclosure = false
                ServiceHealthChecker.openAccessibilitySettings(context)
            }
        )
    }
}

@Composable
private fun GuideSectionCard(
    title: String,
    badge: String,
    bullets: List<String>
) {
    LiquidGlassSubCard(
        cornerRadius = 18.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                GlassPillBadge(accent = true) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = SocialBlockColors.Accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            bullets.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
