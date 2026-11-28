package com.neosparkx.socialblock.ui.components

import android.content.Context
import android.os.Build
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
    val mayTriggerRestrictedSetting: Boolean = false
) {
    APP_BLOCKER(
        title = "App & Sleep Blocker",
        shortBenefit = "Locks distracting apps during Focus, Sleep & daily limits",
        badgeTag = "Required",
        isMandatory = true,
        icon = Icons.Rounded.Shield,
        privacyNote = "Prominent Disclosure: SocialBlock uses Android's AccessibilityService API strictly on-device to detect which app is currently in the foreground so it can enforce your Focus, Sleep, Block Box, and daily app limits. No passwords, keystrokes, messages, or personal data are ever collected, stored, or shared off your device.",
        steps = listOf(
            "Tap \"Open Accessibility Settings\" below.",
            "Tap \"Installed apps\" (Samsung One UI) or \"Downloaded apps\".",
            "Select \"SocialBlock\" and switch it ON, then tap \"Allow\"."
        ),
        primaryActionLabel = "Open Accessibility Settings",
        mayTriggerRestrictedSetting = true
    ),
    REELS_SHIELD(
        title = "Short-Form Feed Shield",
        shortBenefit = "Blocks Reels, Shorts, Spotlight & FYP inside native apps",
        badgeTag = "Required",
        isMandatory = true,
        icon = Icons.Rounded.AccessibilityNew,
        privacyNote = "Prominent Disclosure: SocialBlock uses Android's AccessibilityService API strictly on-device to inspect view labels inside selected social apps, detect short-form video tabs (Reels, Shorts, Spotlight, For You), and navigate back cleanly. Zero screen content or personal data is ever recorded or transmitted.",
        steps = listOf(
            "Tap \"Open Accessibility Settings\" below.",
            "Tap \"Installed apps\" (Samsung One UI) or \"Downloaded apps\".",
            "Select \"SocialBlock Short-Form Shield\" → toggle ON → tap \"Allow\"."
        ),
        primaryActionLabel = "Open Accessibility Settings",
        mayTriggerRestrictedSetting = true
    ),
    OVERLAY(
        title = "Display Over Other Apps",
        shortBenefit = "Shows the calm lock overlay & shield banner instantaneously",
        badgeTag = "Required",
        isMandatory = true,
        icon = Icons.Rounded.Layers,
        privacyNote = "Used only to draw the SocialBlock shield pill and blocked-app screen when a rule fires.",
        steps = listOf(
            "Tap \"Open Overlay Settings\" below.",
            "Find \"SocialBlock\" if prompted, then toggle \"Allow display over other apps\" ON."
        ),
        primaryActionLabel = "Open Overlay Settings"
    ),
    USAGE_STATS(
        title = "Usage Access",
        shortBenefit = "Tracks native app screen time & enforces daily budgets",
        badgeTag = "Optional",
        isMandatory = false,
        icon = Icons.Rounded.QueryStats,
        privacyNote = "Usage totals stay in your local Room database and are never uploaded anywhere.",
        steps = listOf(
            "Tap \"Open Usage Access\" below.",
            "Scroll to \"SocialBlock\" in the app list.",
            "Toggle \"Allow usage tracking\" ON."
        ),
        primaryActionLabel = "Open Usage Access"
    ),
    NOTIFICATIONS(
        title = "Notification Redirect Shield",
        shortBenefit = "Rewrites social alerts to open safely inside SocialBlock",
        badgeTag = "Optional",
        isMandatory = false,
        icon = Icons.Rounded.NotificationsActive,
        privacyNote = "Only intercepts alerts from social apps you select; all notifications stay local.",
        steps = listOf(
            "Tap \"Open Notification Access\" below.",
            "Find \"SocialBlock Notification Shield\" and toggle it ON.",
            "Confirm \"Allow\" on the Android prompt."
        ),
        primaryActionLabel = "Open Notification Access",
        mayTriggerRestrictedSetting = true
    ),
    BATTERY(
        title = "Unrestricted Battery",
        shortBenefit = "Stops Android 12+ / One UI from pausing shields in background",
        badgeTag = "Optional",
        isMandatory = false,
        icon = Icons.Rounded.BatteryChargingFull,
        privacyNote = "SocialBlock uses event-driven services with near-zero idle battery drain.",
        steps = listOf(
            "Tap \"Open Battery Settings\" below.",
            "Switch the filter to \"All apps\", find \"SocialBlock\", and set battery usage to \"Unrestricted\" / \"Don't optimize\"."
        ),
        primaryActionLabel = "Open Battery Settings"
    ),
    EXACT_ALARMS(
        title = "Exact Sleep & Focus Alarms",
        shortBenefit = "Fires Sleep Lock bedtime & wake-up transitions on the exact minute",
        badgeTag = "Optional",
        isMandatory = false,
        icon = Icons.Rounded.Alarm,
        privacyNote = "Android 12+ requires Alarms & Reminders permission for on-the-minute Sleep Lock schedules.",
        steps = listOf(
            "Tap \"Open Alarms & Reminders\" below.",
            "Toggle \"Allow setting alarms and reminders\" ON for \"SocialBlock\"."
        ),
        primaryActionLabel = "Open Alarms & Reminders"
    ),
    DEVICE_ADMIN(
        title = "Uninstall Protection",
        shortBenefit = "Prevents impulsive uninstall during Hard Mode or Kid locks",
        badgeTag = "Optional",
        isMandatory = false,
        icon = Icons.Rounded.AdminPanelSettings,
        privacyNote = "Uses zero wipe/lock policies — solely guards against accidental or impulsive removal.",
        steps = listOf(
            "Tap \"Open Device Admin\" below.",
            "Review the summary and tap \"Activate\"."
        ),
        primaryActionLabel = "Open Device Admin"
    );

    companion object {
        val mandatoryItems: List<ShieldPermissionItem> = listOf(
            APP_BLOCKER, REELS_SHIELD, OVERLAY
        )
    }

    /**
     * Returns OS-version-tailored setup steps strictly for the device's current Android version.
     */
    fun stepsForSdk(sdkInt: Int = Build.VERSION.SDK_INT): List<String> {
        val osName = ServiceHealthChecker.androidShortName(sdkInt)
        if (ServiceHealthChecker.isAndroid12Family(sdkInt)) {
            return when (this) {
                APP_BLOCKER -> listOf(
                    "Tap \"Open Accessibility Settings\" below.",
                    "Open \"Downloaded apps\" (Pixel / Stock / Motorola) or \"Installed apps\" (Samsung One UI 4 / Xiaomi MIUI 13).",
                    "Tap \"SocialBlock\", switch \"Use SocialBlock\" ON, and confirm \"Allow\"."
                )
                REELS_SHIELD -> listOf(
                    "Tap \"Open Accessibility Settings\" below.",
                    "Open \"Downloaded apps\" (Pixel / Stock) or \"Installed apps\" (Samsung One UI 4 / MIUI 13).",
                    "Tap \"SocialBlock Short-Form Shield\", switch ON, and confirm \"Allow\"."
                )
                OVERLAY -> listOf(
                    "Tap \"Open Overlay Settings\" below (Settings → Apps → Special app access → Display over other apps).",
                    "Select \"SocialBlock\" if prompted, then switch \"Allow display over other apps\" ON."
                )
                USAGE_STATS -> listOf(
                    "Tap \"Open Usage Access\" below (Settings → Privacy or Apps → Special app access → Usage access).",
                    "Find \"SocialBlock\" in the list and switch \"Permit usage access\" ON."
                )
                NOTIFICATIONS -> listOf(
                    "Tap \"Open Notification Access\" below (Settings → Notifications → Device & app notifications).",
                    "Select \"SocialBlock Notification Shield\", toggle it ON, and tap \"Allow\"."
                )
                BATTERY -> listOf(
                    "Tap \"Open Battery Settings\" below (or App Info → Battery).",
                    "Select \"Unrestricted\" (Pixel / Samsung One UI 4) or \"No restrictions\" (MIUI 13).",
                    "In App Info, also turn OFF \"Pause app activity if unused\" so $osName never hibernates your shields."
                )
                EXACT_ALARMS -> listOf(
                    "Tap \"Open Alarms & Reminders\" below (Settings → Apps → Special app access → Alarms & reminders).",
                    "Enable \"Allow setting alarms and reminders\" for \"SocialBlock\" so Sleep Lock transitions trigger on time."
                )
                DEVICE_ADMIN -> steps
            }
        }
        return when (this) {
            BATTERY -> listOf(
                "Tap \"Open Battery Settings\" below (or App Info → App battery usage).",
                "Allow background usage and select \"Unrestricted\" so $osName never pauses your shields."
            )
            EXACT_ALARMS -> listOf(
                "Tap \"Open Alarms & Reminders\" below (Settings → Apps → Special app access → Alarms & reminders).",
                "Toggle \"Allow setting alarms and reminders\" ON for \"SocialBlock\" so Sleep Lock schedules fire on the exact minute."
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
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = item.shortBenefit,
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
                            text = item.badgeTag,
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
                    text = "Active",
                    style = MaterialTheme.typography.labelMedium,
                    color = SocialBlockColors.Accent,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Guide",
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
                        text = item.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (granted) {
                            "Already enabled on ${ServiceHealthChecker.androidVersionLabel()}"
                        } else {
                            "Step-by-step guide • ${ServiceHealthChecker.androidVersionLabel()}"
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
                            text = item.privacyNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    text = "How to enable",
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
                                text = stepText,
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
                                        "$osName Background Stability Tip"
                                    } else {
                                        "See \"Restricted setting\" on $osName?"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (isAndroid12) {
                                    "Toggle the service ON directly under Downloaded/Installed apps. To keep shields running reliably after reboot on $osName, open App Info → Battery → Unrestricted and turn OFF \"Pause app activity if unused\"."
                                } else {
                                    "$osName blocks Accessibility for sideloaded APKs until unlocked once: open App Info → tap ⋮ (top-right) → \"Allow restricted settings\" → verify fingerprint/PIN, then return here."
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
                                Text("Open SocialBlock App Info", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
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
                    text = if (granted) "Review in Android Settings" else item.primaryActionLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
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
    var showAndroid12Guide by remember { mutableStateOf(false) }
    val mandatory = ShieldPermissionItem.mandatoryItems
    val grantedCount = mandatory.count { it.isGranted(health) }
    val nextMissing = mandatory.firstOrNull { !it.isGranted(health) }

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
                    text = "Required Shields Needed",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Enable all 3 core system shields below to enter SocialBlock. Once active, you can fine-tune or manage every shield anytime in Profile → Settings.",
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
                                text = "Mandatory Shields",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$grantedCount/${mandatory.size} active",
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
                                onClick = { activeGuideItem = item }
                            )
                        }
                        LiquidButton(
                            onClick = { showAndroid12Guide = true },
                            style = LiquidButtonStyle.SecondaryGlass,
                            height = 42.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = DeviceSetupGuideProvider.buttonLabel(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Text(
                    text = "This screen updates automatically as soon as you return from Android Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                )
            }

            LiquidButton(
                onClick = {
                    if (nextMissing != null) activeGuideItem = nextMissing
                },
                style = LiquidButtonStyle.Accent,
                height = 54.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (nextMissing != null) {
                        "Enable ${nextMissing.title}"
                    } else {
                        "Entering SocialBlock..."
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
                            text = guide.sheetTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = guide.sheetSubtitle,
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
                    Text("Done", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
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
                    title = guide.checklistTitle,
                    badge = guide.checklistBadge,
                    bullets = guide.checklistBullets
                )

                GuideSectionCard(
                    title = guide.oemTitle,
                    badge = "OEM Guide",
                    bullets = guide.oemBullets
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
                    Text("App Info", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                }
                LiquidButton(
                    onClick = { ServiceHealthChecker.openAccessibilitySettings(context) },
                    style = LiquidButtonStyle.Accent,
                    height = 46.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Accessibility", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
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
