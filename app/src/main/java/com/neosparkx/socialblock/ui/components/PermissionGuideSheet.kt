package com.neosparkx.socialblock.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.neosparkx.socialblock.blocker.ServiceHealthChecker
import com.neosparkx.socialblock.blocker.ServiceHealthSnapshot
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
        shortBenefit = "Stops Android / One UI from pausing shields in background",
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

    fun isGranted(h: ServiceHealthSnapshot): Boolean = when (this) {
        APP_BLOCKER -> h.appBlockerEnabled
        REELS_SHIELD -> h.nativeReelsShieldEnabled
        USAGE_STATS -> h.usageStatsGranted
        OVERLAY -> h.overlayGranted
        NOTIFICATIONS -> h.notificationShieldEnabled
        BATTERY -> h.batteryUnrestricted
        DEVICE_ADMIN -> h.deviceAdminEnabled
    }

    fun launchSettings(context: Context) {
        when (this) {
            APP_BLOCKER, REELS_SHIELD -> ServiceHealthChecker.openAccessibilitySettings(context)
            USAGE_STATS -> ServiceHealthChecker.openUsageAccessSettings(context)
            OVERLAY -> ServiceHealthChecker.openOverlaySettings(context)
            NOTIFICATIONS -> ServiceHealthChecker.openNotificationListenerSettings(context)
            BATTERY -> ServiceHealthChecker.openBatteryOptimizationSettings(context)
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
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp)
        ) {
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
                        text = if (granted) "Already enabled on this device" else "Step-by-step setup guide",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (granted) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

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

            Spacer(Modifier.height(18.dp))
            Text(
                text = "How to enable",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))

            // Numbered Step-by-Step Rows (clean monochrome circles)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item.steps.forEachIndexed { idx, stepText ->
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

            // Android 13+ / Samsung One UI "Restricted Setting" helper callout (clean monochrome glass)
            if (item.mayTriggerRestrictedSetting && !granted) {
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
                                text = "See \"Restricted setting\" on Android 13+?",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Android blocks Accessibility for sideloaded APKs until unlocked once: open App Info → tap ⋮ (top-right) → \"Allow restricted settings\" → verify fingerprint/PIN, then return here.",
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

            Spacer(Modifier.height(20.dp))

            // Single focal accent Liquid Glass CTA on the sheet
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
    }
}
