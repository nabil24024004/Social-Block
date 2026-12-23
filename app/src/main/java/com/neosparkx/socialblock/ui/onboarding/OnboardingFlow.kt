package com.neosparkx.socialblock.ui.onboarding

import com.neosparkx.socialblock.i18n.AppI18n

import android.widget.ImageView
import androidx.annotation.RawRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.neosparkx.socialblock.R
import com.neosparkx.socialblock.blocker.ServiceHealthChecker
import com.neosparkx.socialblock.data.ParentalPinManager
import com.neosparkx.socialblock.model.AccountMode
import com.neosparkx.socialblock.ui.components.AccessibilityProminentDisclosureDialog
import com.neosparkx.socialblock.ui.components.AnimatedWebpView
import com.neosparkx.socialblock.ui.components.DeviceSetupGuideProvider
import com.neosparkx.socialblock.ui.components.DeviceSetupGuideSheet
import com.neosparkx.socialblock.ui.components.GuidedPermissionCard
import com.neosparkx.socialblock.ui.components.GuidedVideoCtaBanner
import com.neosparkx.socialblock.ui.components.GuidedVideoFullscreenDialog
import com.neosparkx.socialblock.ui.components.ParentalPinSetupDialog
import com.neosparkx.socialblock.ui.components.PermissionGuideSheet
import com.neosparkx.socialblock.ui.components.ShieldPermissionItem
import com.neosparkx.socialblock.ui.glass.GlassPillBadge
import com.neosparkx.socialblock.ui.glass.LiquidButton
import com.neosparkx.socialblock.ui.glass.LiquidButtonStyle
import com.neosparkx.socialblock.ui.glass.LiquidGlassCard
import com.neosparkx.socialblock.ui.glass.LiquidProgressBar
import com.neosparkx.socialblock.ui.glass.LiquidSlider
import com.neosparkx.socialblock.ui.glass.MonochromeGlassCanvas
import com.neosparkx.socialblock.ui.theme.SocialBlockColors

private data class DemoSlide(
    val title: String,
    val subtitle: String,
    @param:RawRes val webpRes: Int,
    val fullBleed: Boolean = false
)

/**
 * Full-bleed intro + large animated phone demos + Liquid Glass guided step-by-step
 * permission onboarding flow (Personal, Parent+PIN, and Kid modes).
 */
@Composable
fun OnboardingFlow(
    pinManager: ParentalPinManager,
    onComplete: (mode: AccountMode, dailyGoalMinutes: Int, enableParentTab: Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var step by remember { mutableIntStateOf(0) }
    var chosenMode by remember { mutableStateOf(AccountMode.PERSONAL) }
    var goalMinutes by remember { mutableIntStateOf(60) }
    var showPinDialog by remember { mutableStateOf(false) }

    var health by remember { mutableStateOf(ServiceHealthChecker.inspect(context)) }
    var activeGuideItem by remember { mutableStateOf<ShieldPermissionItem?>(null) }
    var pendingDisclosureItem by remember { mutableStateOf<ShieldPermissionItem?>(null) }
    var pendingVideoSettingsItem by remember { mutableStateOf<ShieldPermissionItem?>(null) }
    var showAndroid12Guide by remember { mutableStateOf(false) }
    var showGuidedVideo by remember { mutableStateOf(false) }
    val onRequestPermission: (ShieldPermissionItem) -> Unit = { perm ->
        if (perm.requiresAccessibilityDisclosure && !perm.isGranted(health)) {
            pendingDisclosureItem = perm
        } else {
            activeGuideItem = perm
        }
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                health = ServiceHealthChecker.inspect(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val mandatoryPermissions = ShieldPermissionItem.mandatoryItems
    val optionalOnboardingPermissions = remember {
        listOf(ShieldPermissionItem.USAGE_STATS)
    }
    val allMandatoryGranted = health.mandatoryShieldsGranted

    val demoSlides = remember {
        listOf(
            DemoSlide(
                title = AppI18n.tr("Welcome to SocialBlock"),
                subtitle = AppI18n.tr("Keep the people and videos you love — strip out Reels, Shorts, ads, and infinite traps. 100% offline, all features unlocked."),
                webpRes = R.raw.ob_onboarding_intro,
                fullBleed = true
            ),
            DemoSlide(
                title = AppI18n.tr("Kill Reels, Shorts & Spotlight"),
                subtitle = AppI18n.tr("Browse Instagram, YouTube, TikTok, Snapchat, X, Facebook, LinkedIn & Reddit in clean sanitized WebViews — or shield native apps too."),
                webpRes = R.raw.ob_demo_ig_reels,
                fullBleed = false
            ),
            DemoSlide(
                title = AppI18n.tr("No YouTube Shorts Rabbit Holes"),
                subtitle = AppI18n.tr("Enjoy dual-WebView YouTube with Search-Only mode, Background Audio, PiP, and Sleep Timer — zero Shorts."),
                webpRes = R.raw.ob_demo_yt_shorts,
                fullBleed = false
            ),
            DemoSlide(
                title = AppI18n.tr("Focus Lock, Sleep & DNS Shield"),
                subtitle = AppI18n.tr("Lock distracting apps with Focus presets, Hard Mode challenges, Sleep Lock schedules, and local DNS blocking."),
                webpRes = R.raw.ob_demo_tt_fyp,
                fullBleed = false
            )
        )
    }
    val totalSteps = 6
    val isFullBleedStep = step < demoSlides.size && demoSlides[step].fullBleed

    MonochromeGlassCanvas(modifier = Modifier.fillMaxSize()) { _ ->
        if (isFullBleedStep) {
            AnimatedWebpView(
                rawResId = demoSlides[0].webpRes,
                contentDescription = demoSlides[0].title,
                scaleType = ImageView.ScaleType.CENTER_CROP,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.38f to Color.Black.copy(alpha = 0.82f),
                                0.72f to Color.Black.copy(alpha = 0.96f),
                                1.0f to Color.Black
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.Center)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar: Step Progress Pills + Liquid Glass Skip Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val activeDot = if (isFullBleedStep) Color.White else SocialBlockColors.Accent
                val inactiveDot = (if (isFullBleedStep) Color.White else MaterialTheme.colorScheme.onBackground).copy(alpha = 0.25f)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(totalSteps) { idx ->
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (idx == step) 24.dp else 6.dp)
                                .clip(CircleShape)
                                .background(if (idx <= step) activeDot else inactiveDot)
                        )
                    }
                }
                if (step < totalSteps - 1 || allMandatoryGranted) {
                    GlassPillBadge(
                        onClick = {
                            if (allMandatoryGranted) {
                                onComplete(chosenMode, goalMinutes, chosenMode == AccountMode.PARENT)
                            } else {
                                step = totalSteps - 1
                            }
                        }
                    ) {
                        Text(
                            text = if (step < totalSteps - 1 && !allMandatoryGranted) AppI18n.tr("Skip to Setup") else AppI18n.tr("Skip"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = if (isFullBleedStep) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Animated Step Body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.BottomCenter
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                            (slideOutHorizontally { -it / 4 } + fadeOut())
                    },
                    label = "onboardingStep"
                ) { s ->
                    when {
                        s < demoSlides.size && demoSlides[s].fullBleed -> {
                            val slide = demoSlides[s]
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = 18.dp),
                                verticalArrangement = Arrangement.Bottom,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = slide.title,
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = slide.subtitle,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Color(0xFFD6DAE4),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        s < demoSlides.size -> {
                            val slide = demoSlides[s]
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 6.dp, bottom = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AnimatedWebpView(
                                        rawResId = slide.webpRes,
                                        contentDescription = slide.title,
                                        scaleType = ImageView.ScaleType.FIT_CENTER,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = slide.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = slide.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }

                        s == 4 -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = AppI18n.tr("Choose Your Setup Mode"),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = AppI18n.tr("Everything runs locally on this device — you can switch or replay anytime in Profile."),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(20.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    ModeOptionCard(
                                        title = AppI18n.tr("Personal Mode"),
                                        subtitle = AppI18n.tr("Full focus blocking, clean Web Apps, Sleep Lock, DNS Shield & local stats."),
                                        selected = chosenMode == AccountMode.PERSONAL,
                                        onClick = { chosenMode = AccountMode.PERSONAL }
                                    )
                                    ModeOptionCard(
                                        title = AppI18n.tr("Parent Mode (with Local PIN)"),
                                        subtitle = AppI18n.tr("Manage Kid Profiles, rule locks & hand off this device securely behind a SHA-256 PIN."),
                                        selected = chosenMode == AccountMode.PARENT,
                                        onClick = {
                                            chosenMode = AccountMode.PARENT
                                            if (!pinManager.isPinConfigured()) showPinDialog = true
                                        }
                                    )
                                    ModeOptionCard(
                                        title = AppI18n.tr("Kid Mode"),
                                        subtitle = AppI18n.tr("Simplified 3-tab layout (Sleep, Home, Profile) with strict Reels/Shorts & native app shields."),
                                        selected = chosenMode == AccountMode.KID,
                                        onClick = {
                                            chosenMode = AccountMode.KID
                                            if (!pinManager.isPinConfigured()) showPinDialog = true
                                        }
                                    )
                                }
                            }
                        }

                        else -> {
                            val grantedCount = mandatoryPermissions.count { it.isGranted(health) }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // Compact Daily Goal Card
                                LiquidGlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    cornerRadius = 24.dp
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = AppI18n.tr("Daily Social Goal"),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = AppI18n.tr("$goalMinutes min / day"),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = SocialBlockColors.Accent,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        LiquidSlider(
                                            value = goalMinutes.toFloat(),
                                            onValueChange = { goalMinutes = (it.toInt() / 5) * 5 },
                                            valueRange = 15f..180f,
                                            stepSize = 5f
                                        )
                                    }
                                }

                                // Mandatory Shields Section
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
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text(
                                                    text = AppI18n.tr("Required System Shields"),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = AppI18n.tr("Enable all 3 to enter SocialBlock — configurable anytime later in Profile → Settings."),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            GlassPillBadge(accent = allMandatoryGranted) {
                                                Text(
                                                    text = "$grantedCount/${mandatoryPermissions.size}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = SocialBlockColors.Accent
                                                )
                                            }
                                        }

                                        LiquidProgressBar(
                                            progress = grantedCount.toFloat() / mandatoryPermissions.size.toFloat(),
                                            height = 6.dp
                                        )

                                        GuidedVideoCtaBanner(
                                            onClick = { showGuidedVideo = true }
                                        )

                                        mandatoryPermissions.forEach { perm ->
                                            GuidedPermissionCard(
                                                item = perm,
                                                granted = perm.isGranted(health),
                                                onClick = { onRequestPermission(perm) }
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

                                // Optional Enhancement (Usage Access)
                                LiquidGlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    cornerRadius = 24.dp
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = AppI18n.tr("Optional (Also in Settings)"),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        optionalOnboardingPermissions.forEach { perm ->
                                            GuidedPermissionCard(
                                                item = perm,
                                                granted = perm.isGranted(health),
                                                onClick = { activeGuideItem = perm }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Navigation Liquid Glass CTAs
            val nextMissingMandatory = mandatoryPermissions.firstOrNull { !it.isGranted(health) }
            val isFinalStep = step == totalSteps - 1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (step > 0) {
                    LiquidButton(
                        onClick = { step-- },
                        style = LiquidButtonStyle.SecondaryGlass,
                        height = 54.dp
                    ) {
                        Text(AppI18n.tr("Back"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                    }
                }
                LiquidButton(
                    onClick = {
                        when {
                            !isFinalStep -> step++
                            allMandatoryGranted -> onComplete(
                                chosenMode,
                                goalMinutes,
                                chosenMode == AccountMode.PARENT || chosenMode == AccountMode.KID
                            )
                            nextMissingMandatory != null -> onRequestPermission(nextMissingMandatory)
                        }
                    },
                    style = when {
                        isFinalStep && allMandatoryGranted -> LiquidButtonStyle.Accent
                        isFullBleedStep -> LiquidButtonStyle.MonochromePrimary
                        else -> LiquidButtonStyle.Accent
                    },
                    height = 54.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = when {
                            !isFinalStep -> AppI18n.tr("Continue")
                            allMandatoryGranted -> AppI18n.tr("Launch SocialBlock")
                            else -> AppI18n.tr("Enable ${nextMissingMandatory?.title ?: "Required Shields"}")
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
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

        if (showGuidedVideo) {
            val initialVideoItem = ShieldPermissionItem.videoGuideItems
                .firstOrNull { !it.isGranted(health) }
                ?: ShieldPermissionItem.APP_BLOCKER
            GuidedVideoFullscreenDialog(
                initialItem = initialVideoItem,
                onDismiss = { showGuidedVideo = false },
                onOpenSettingsForItem = { selected ->
                    if (selected.requiresAccessibilityDisclosure && !selected.isGranted(health)) {
                        pendingVideoSettingsItem = selected
                    } else {
                        selected.launchSettings(context)
                    }
                }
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

        pendingVideoSettingsItem?.let { item ->
            AccessibilityProminentDisclosureDialog(
                item = item,
                onDecline = { pendingVideoSettingsItem = null },
                onAgree = {
                    pendingVideoSettingsItem = null
                    item.launchSettings(context)
                }
            )
        }

        if (showPinDialog) {
            ParentalPinSetupDialog(
                title = AppI18n.tr("Set Parental PIN"),
                subtitle = AppI18n.tr("Required to unlock Parent Controls or exit Kid Mode on this device."),
                pinManager = pinManager,
                onPinSaved = { showPinDialog = false },
                onDismiss = { showPinDialog = false }
            )
        }
    }
}

@Composable
private fun ModeOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        accentRim = selected,
        tint = if (selected) SocialBlockColors.Accent else Color.Unspecified,
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
