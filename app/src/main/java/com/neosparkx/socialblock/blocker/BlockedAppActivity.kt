package com.neosparkx.socialblock.blocker

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import com.neosparkx.socialblock.i18n.AppI18n
import com.neosparkx.socialblock.i18n.LocalAppLanguage
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.neosparkx.socialblock.MainActivity
import com.neosparkx.socialblock.R
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.model.HardcoreChallengeType
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.model.ThemeMode
import com.neosparkx.socialblock.ui.glass.GlassPillBadge
import com.neosparkx.socialblock.ui.glass.LiquidButton
import com.neosparkx.socialblock.ui.glass.LiquidButtonStyle
import com.neosparkx.socialblock.ui.glass.LiquidGlassCard
import com.neosparkx.socialblock.ui.glass.LiquidGlassSubCard
import com.neosparkx.socialblock.ui.glass.MonochromeGlassCanvas
import com.neosparkx.socialblock.ui.theme.SocialBlockColors
import com.neosparkx.socialblock.ui.theme.SocialBlockTheme
import kotlinx.coroutines.delay
import kotlin.random.Random

class BlockedAppActivity : ComponentActivity() {

    private var blockedPkgState = mutableStateOf("")
    private var reasonState = mutableStateOf(REASON_FOCUS)
    private var hardModeState = mutableStateOf(true)
    private var platformKeyState = mutableStateOf("")
    private var remainingMinutesState = mutableIntStateOf(0)
    private var startInChallengeState = mutableStateOf(false)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppI18n.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyIntentExtras(intent)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                returnToLauncher()
            }
        })

        val app = if (SocialBlockApplication.isInitialized()) SocialBlockApplication.instance else null
        val settings = app?.settingsStore?.current

        setContent {
            val blockedPkg by blockedPkgState
            val reason by reasonState
            val hardMode by hardModeState
            val platformKey by platformKeyState
            val remainingMinutes by remainingMinutesState
            val startInChallenge by startInChallengeState
            val platform = Platform.fromKey(platformKey) ?: Platform.fromPackage(blockedPkg)

            val activeLang = AppI18n.resolveActiveLanguageTag(this)
            CompositionLocalProvider(
                LocalAppLanguage provides activeLang,
                LocalLayoutDirection provides AppI18n.layoutDirection(activeLang)
            ) {
            SocialBlockTheme(themeMode = ThemeMode.DARK) {
                val view = LocalView.current
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = false
                    controller.isAppearanceLightNavigationBars = false
                }
                BlockedOverlayScreen(
                    blockedPackage = blockedPkg,
                    platform = platform,
                    reason = reason,
                    hardMode = hardMode,
                    remainingMinutes = remainingMinutes,
                    startInChallenge = startInChallenge,
                    challengeType = settings?.hardcoreChallengeType ?: HardcoreChallengeType.MATH,
                    customPhrase = settings?.hardcoreCustomPhrase ?: AppI18n.tr("I choose focus over endless scrolling"),
                    useClassicIcons = settings?.useClassicIcons ?: false,
                    onOpenInSocialBlock = { p ->
                        val deep = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("socialblock://open?platform=${p.key}"),
                            this,
                            MainActivity::class.java
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        startActivity(deep)
                        finishAndRemoveTask()
                    },
                    onReturnHome = { returnToLauncher() },
                    onVerifyPin = { pin ->
                        app?.pinManager?.verifyPin(pin)?.success ?: true
                    },
                    onUnlockPostMode = {
                        app?.settingsStore?.grantPostModeTenMinutes(blockedPkg)
                        val launch = packageManager.getLaunchIntentForPackage(blockedPkg)
                        if (launch != null) {
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(launch)
                        }
                        finishAndRemoveTask()
                    }
                )
            }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        isVisible = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyIntentExtras(intent)
    }

    override fun onResume() {
        super.onResume()
        isVisible = true
        // If an OEM (e.g. Samsung Labs "Multi window for all apps") forced BlockedAppActivity into
        // split screen or pop-up view, immediately collapse multi-window and relaunch fullscreen.
        if (isInMultiWindowMode) {
            AppBlockerService.requestCollapseMultiWindow()
            finishAndRemoveTask()
        }
    }

    override fun onStop() {
        isVisible = false
        super.onStop()
    }

    override fun onDestroy() {
        isVisible = false
        super.onDestroy()
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        if (isInMultiWindowMode) {
            AppBlockerService.requestCollapseMultiWindow()
            finishAndRemoveTask()
        }
    }

    private fun applyIntentExtras(src: Intent?) {
        if (src == null) return
        blockedPkgState.value = src.getStringExtra(EXTRA_PACKAGE).orEmpty()
        reasonState.value = src.getStringExtra(EXTRA_REASON) ?: REASON_FOCUS
        // Strict Lock (Hard Mode Challenge) is always enforced and cannot be disabled.
        hardModeState.value = true
        platformKeyState.value = src.getStringExtra(EXTRA_PLATFORM_KEY).orEmpty()
        remainingMinutesState.intValue = src.getIntExtra(EXTRA_REMAINING_MINUTES, 0)
        startInChallengeState.value = src.getBooleanExtra(EXTRA_START_IN_CHALLENGE, false)
    }

    private fun returnToLauncher() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { startActivity(home) }
        finishAndRemoveTask()
    }

    companion object {
        @Volatile
        var isVisible: Boolean = false
            private set

        const val EXTRA_PACKAGE = "extra_blocked_package"
        const val EXTRA_REASON = "extra_blocked_reason"
        const val EXTRA_HARD_MODE = "extra_hard_mode"
        const val EXTRA_PLATFORM_KEY = "extra_platform_key"
        const val EXTRA_REMAINING_MINUTES = "extra_remaining_minutes"
        const val EXTRA_START_IN_CHALLENGE = "extra_start_in_challenge"

        const val REASON_SLEEP = "sleep"
        const val REASON_MORNING_LOCK = "morning_lock"
        const val REASON_FOCUS = "focus"
        const val REASON_BLOCK_BOX = "block_box"
        const val REASON_DAILY_LIMIT = "daily_limit"
        const val REASON_SESSION_LIMIT = "session_limit"
        const val REASON_COOLDOWN = "cooldown"
        const val REASON_OPEN_LIMIT = "open_limit"
        const val REASON_NATIVE_BLOCKED = "native_blocked"
        const val REASON_KID_MODE = "kid_mode"
    }
}

@Composable
private fun BlockedOverlayScreen(
    blockedPackage: String,
    platform: Platform?,
    reason: String,
    hardMode: Boolean,
    remainingMinutes: Int,
    startInChallenge: Boolean,
    challengeType: HardcoreChallengeType,
    customPhrase: String,
    useClassicIcons: Boolean,
    onOpenInSocialBlock: (Platform) -> Unit,
    onReturnHome: () -> Unit,
    onVerifyPin: (String) -> Boolean,
    onUnlockPostMode: () -> Unit
) {
    var showChallenge by remember(blockedPackage, startInChallenge) { mutableStateOf(startInChallenge) }

    val (badgeLabel, headline, bodyText) = when (reason) {
        BlockedAppActivity.REASON_SLEEP -> Triple(
            AppI18n.tr("SLEEP LOCK"),
            AppI18n.tr("Rest comes first."),
            AppI18n.tr("This app is paused until your wake-up time so your brain can wind down deeply.")
        )
        BlockedAppActivity.REASON_MORNING_LOCK -> Triple(
            AppI18n.tr("MORNING LOCK"),
            AppI18n.tr("Own your morning first."),
            AppI18n.tr("Social feeds stay quiet during your morning buffer window.")
        )
        BlockedAppActivity.REASON_BLOCK_BOX -> Triple(
            AppI18n.tr("BLOCK BOX ACTIVE"),
            AppI18n.tr("Locked inside Block Box."),
            AppI18n.tr("Strict shield is protecting your attention right now.")
        )
        BlockedAppActivity.REASON_DAILY_LIMIT -> Triple(
            AppI18n.tr("DAILY TIMER REACHED"),
            AppI18n.tr("You hit today's limit."),
            AppI18n.tr("Step back for today, or open the distraction-free web version inside SocialBlock.")
        )
        BlockedAppActivity.REASON_SESSION_LIMIT -> Triple(
            AppI18n.tr("SESSION LIMIT"),
            AppI18n.tr("Time for a quick breather."),
            AppI18n.tr("You reached your continuous session limit for this app to prevent endless binge-scrolling.")
        )
        BlockedAppActivity.REASON_COOLDOWN -> Triple(
            AppI18n.tr("COOLDOWN BREAK"),
            AppI18n.tr("Cooling down."),
            if (remainingMinutes > 0) {
                AppI18n.tr("This app is resting in its mandatory cooldown break ($remainingMinutes min left).")
            } else {
                AppI18n.tr("This app is resting in its mandatory cooldown break before you reopen it.")
            }
        )
        BlockedAppActivity.REASON_OPEN_LIMIT -> Triple(
            AppI18n.tr("DAILY OPENS REACHED"),
            AppI18n.tr("Launch limit reached."),
            AppI18n.tr("You've opened this app the maximum number of times allowed today.")
        )
        BlockedAppActivity.REASON_KID_MODE -> Triple(
            AppI18n.tr("FAMILY SHIELD"),
            AppI18n.tr("Protected by Family Mode."),
            AppI18n.tr("Native social apps are blocked on this profile. Use SocialBlock Web Apps or ask a parent.")
        )
        BlockedAppActivity.REASON_NATIVE_BLOCKED -> Triple(
            AppI18n.tr("NATIVE SHIELD"),
            AppI18n.tr("Skip the infinite scroll."),
            AppI18n.tr("Open the clean, reels-free version inside SocialBlock instead of the native app.")
        )
        else -> Triple(
            AppI18n.tr("FOCUS SESSION"),
            AppI18n.tr("Stay in the zone."),
            AppI18n.tr("Your Focus Shield is blocking distractions so you can finish what matters.")
        )
    }

    MonochromeGlassCanvas(
        modifier = Modifier.fillMaxSize(),
        forceDark = true
    ) { _ ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            GlassPillBadge(accent = true) {
                Icon(
                    imageVector = if (hardMode) Icons.Rounded.Lock else Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = SocialBlockColors.Accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = SocialBlockColors.Accent,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(24.dp))

            if (platform != null) {
                Image(
                    painter = painterResource(
                        if (useClassicIcons) platform.classicIconRes else platform.paintedIconRes
                    ),
                    contentDescription = platform.displayName,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(24.dp))
                )
            } else {
                Image(
                    painter = painterResource(R.drawable.sociallite_logo_dark),
                    contentDescription = "SocialBlock",
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(24.dp))
                )
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = headline,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = bodyText,
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFA0A4AE),
                textAlign = TextAlign.Center
            )

            if (remainingMinutes > 0) {
                Spacer(Modifier.height(18.dp))
                GlassPillBadge {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = Color(0xFFB5BAC4),
                        modifier = Modifier.size(18.dp)
                    )
                    val hours = remainingMinutes / 60
                    val mins = remainingMinutes % 60
                    val fmt = if (hours > 0) AppI18n.tr("${hours}h ${mins}m remaining") else AppI18n.tr("${mins}m remaining")
                    Text(
                        text = fmt,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                }
            }

            Spacer(Modifier.height(32.dp))

            if (!showChallenge) {
                if (platform != null && reason != BlockedAppActivity.REASON_SLEEP && reason != BlockedAppActivity.REASON_MORNING_LOCK) {
                    LiquidButton(
                        onClick = { onOpenInSocialBlock(platform) },
                        style = LiquidButtonStyle.Accent,
                        height = 54.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = AppI18n.tr("Open ${platform.displayName} in SocialBlock"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }

                LiquidButton(
                    onClick = onReturnHome,
                    style = LiquidButtonStyle.SecondaryGlass,
                    height = 52.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        text = AppI18n.tr("Return to Home Screen"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (blockedPackage.isNotEmpty()) {
                    // Strict Lock (Hard Mode Challenge) is always enforced and cannot be bypassed.
                    val requiresChallenge = true
                    val challengeLabel = if (reason == BlockedAppActivity.REASON_KID_MODE) {
                        AppI18n.tr("Parental PIN")
                    } else {
                        AppI18n.tr(challengeType.title)
                    }
                    Spacer(Modifier.height(12.dp))
                    LiquidButton(
                        onClick = {
                            if (requiresChallenge) {
                                showChallenge = true
                            } else {
                                onUnlockPostMode()
                            }
                        },
                        style = LiquidButtonStyle.SubtleGlass,
                        height = 48.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (requiresChallenge) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = Color(0xFFB5BAC4),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = if (requiresChallenge) {
                                AppI18n.tr("10-Min Emergency Unlock")
                            } else {
                                AppI18n.tr("Allow 10-Min Post Mode")
                            },
                            color = Color(0xFFD0D4DC),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (requiresChallenge) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = AppI18n.tr("Requires $challengeLabel challenge"),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF7D828E),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                val effectiveType = if (reason == BlockedAppActivity.REASON_KID_MODE) {
                    HardcoreChallengeType.PIN
                } else {
                    challengeType
                }
                HardModeChallengeCard(
                    type = effectiveType,
                    customPhrase = customPhrase,
                    onVerifyPin = onVerifyPin,
                    onSuccess = onUnlockPostMode,
                    onCancel = { showChallenge = false }
                )
            }
        }
        }
    }
}

@Composable
private fun HardModeChallengeCard(
    type: HardcoreChallengeType,
    customPhrase: String,
    onVerifyPin: (String) -> Boolean,
    onSuccess: () -> Unit,
    onCancel: () -> Unit
) {
    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 26.dp,
        elevated = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = AppI18n.tr(type.title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = type.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF9EA3AE),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))

            when (type) {
                HardcoreChallengeType.MATH -> {
                    var step by remember { mutableIntStateOf(1) }
                    var a by remember { mutableIntStateOf(Random.nextInt(14, 39)) }
                    var b by remember { mutableIntStateOf(Random.nextInt(12, 29)) }
                    var c by remember { mutableIntStateOf(Random.nextInt(3, 9)) }
                    var answer by remember { mutableStateOf("") }
                    var error by remember { mutableStateOf<String?>(null) }
                    val expected = (a + b) * c

                    Text(
                        text = AppI18n.tr("Problem $step of 3"),
                        style = MaterialTheme.typography.labelMedium,
                        color = SocialBlockColors.Accent,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "($a + $b) × $c = ?",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = answer,
                        onValueChange = { answer = it.filter { ch -> ch.isDigit() || ch == '-' }; error = null },
                        singleLine = true,
                        label = { Text(AppI18n.tr("Answer")) },
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(error!!, color = SocialBlockColors.Accent, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(14.dp))
                    LiquidButton(
                        onClick = {
                            if (answer.trim().toIntOrNull() == expected) {
                                if (step >= 3) {
                                    onSuccess()
                                } else {
                                    step++
                                    a = Random.nextInt(14, 39)
                                    b = Random.nextInt(12, 29)
                                    c = Random.nextInt(3, 9)
                                    answer = ""
                                }
                            } else {
                                error = "Incorrect — double check your math."
                            }
                        },
                        style = LiquidButtonStyle.Accent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (step < 3) AppI18n.tr("Next Problem") else AppI18n.tr("Unlock 10-Min Post Mode"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                HardcoreChallengeType.HOLD_60S -> {
                    var holding by remember { mutableStateOf(false) }
                    var elapsedMs by remember { mutableIntStateOf(0) }
                    val totalMs = 60_000
                    LaunchedEffect(holding) {
                        if (!holding) {
                            elapsedMs = 0
                            return@LaunchedEffect
                        }
                        while (holding && elapsedMs < totalMs) {
                            delay(100L)
                            elapsedMs += 100
                        }
                        if (elapsedMs >= totalMs) onSuccess()
                    }
                    val progress by animateFloatAsState(
                        targetValue = (elapsedMs.toFloat() / totalMs).coerceIn(0f, 1f),
                        label = "hold60"
                    )
                    val remainingSec = ((totalMs - elapsedMs + 999) / 1000).coerceAtLeast(0)
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        holding = true
                                        tryAwaitRelease()
                                        holding = false
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxSize(),
                            color = SocialBlockColors.Accent,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            strokeWidth = 8.dp
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${remainingSec}s",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = if (holding) AppI18n.tr("Keep holding") else AppI18n.tr("Press & Hold"),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB5BAC4)
                            )
                        }
                    }
                }

                HardcoreChallengeType.PHRASE -> {
                    var typed by remember { mutableStateOf("") }
                    var error by remember { mutableStateOf<String?>(null) }
                    LiquidGlassSubCard(
                        cornerRadius = 14.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = customPhrase,
                            modifier = Modifier.padding(12.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it; error = null },
                        label = { Text(AppI18n.tr("Type pledge verbatim")) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(error!!, color = SocialBlockColors.Accent, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(12.dp))
                    LiquidButton(
                        onClick = {
                            if (typed.trim().equals(customPhrase.trim(), ignoreCase = false)) {
                                onSuccess()
                            } else {
                                error = "Must match the pledge exactly (case-sensitive)."
                            }
                        },
                        style = LiquidButtonStyle.Accent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(AppI18n.tr("Verify Pledge"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }

                HardcoreChallengeType.PIN -> {
                    var pin by remember { mutableStateOf("") }
                    var error by remember { mutableStateOf<String?>(null) }
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it; error = null },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        label = { Text(AppI18n.tr("Parental PIN")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(error!!, color = SocialBlockColors.Accent, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(12.dp))
                    LiquidButton(
                        onClick = {
                            if (onVerifyPin(pin)) {
                                onSuccess()
                            } else {
                                error = "Incorrect PIN or lockout active."
                            }
                        },
                        style = LiquidButtonStyle.Accent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(AppI18n.tr("Verify PIN"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            LiquidButton(
                onClick = onCancel,
                style = LiquidButtonStyle.SubtleGlass,
                height = 40.dp
            ) {
                Text(AppI18n.tr("Cancel & Stay Focused"), color = Color(0xFF9EA3AE), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
