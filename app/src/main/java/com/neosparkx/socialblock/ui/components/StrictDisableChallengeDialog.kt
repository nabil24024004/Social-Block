package com.neosparkx.socialblock.ui.components

import com.neosparkx.socialblock.i18n.AppI18n

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.neosparkx.socialblock.data.ScheduleCalculator
import com.neosparkx.socialblock.model.NativeAppTimerRule
import com.neosparkx.socialblock.ui.glass.GlassPillBadge
import com.neosparkx.socialblock.ui.glass.LiquidButton
import com.neosparkx.socialblock.ui.glass.LiquidButtonStyle
import com.neosparkx.socialblock.ui.glass.LiquidGlassCard
import com.neosparkx.socialblock.ui.glass.LiquidGlassSubCard
import com.neosparkx.socialblock.ui.glass.LiquidProgressBar
import com.neosparkx.socialblock.ui.theme.SocialBlockColors
import kotlinx.coroutines.delay
import kotlin.random.Random

/**
 * Pure, immutable anti-bypass guard rules for turning off or weakening Blocking/Sleep locks
 * and changing Hard Mode settings. Cannot be configured, skipped, undone, or disabled.
 */
object StrictDisableChallengeEngine {
    const val REQUIRED_WAIT_SECONDS: Int = 300 // Mandatory 5-minute cooldown
    const val REQUIRED_MATH_PROBLEMS: Int = 10 // Mandatory 10 math problems

    data class StrictMathProblem(
        val a: Int,
        val b: Int,
        val c: Int,
        val useMultiplyFirst: Boolean
    ) {
        val prompt: String
            get() = if (useMultiplyFirst) "($a × $c) + $b = ?" else "($a + $b) × $c = ?"

        val answer: Int
            get() = if (useMultiplyFirst) (a * c) + b else (a + b) * c
    }

    fun generateProblems(
        count: Int = REQUIRED_MATH_PROBLEMS,
        random: Random = Random.Default
    ): List<StrictMathProblem> {
        val safeCount = count.coerceAtLeast(REQUIRED_MATH_PROBLEMS)
        return List(safeCount) { idx ->
            StrictMathProblem(
                a = random.nextInt(12, 40),
                b = random.nextInt(11, 35),
                c = random.nextInt(3, 10),
                useMultiplyFirst = idx % 2 == 1
            )
        }
    }

    fun formatCountdown(remainingSeconds: Int): String {
        val clamped = remainingSeconds.coerceAtLeast(0)
        val mins = clamped / 60
        val secs = clamped % 60
        return "%02d:%02d".format(mins, secs)
    }

    /**
     * Returns true if saving [after] weakens, pauses, or removes any active restriction from [before].
     */
    fun isWeakeningTimerRule(before: NativeAppTimerRule, after: NativeAppTimerRule): Boolean {
        if (!before.enabled) return false
        if (!after.enabled) return true
        if (before.blockAllDay && !after.blockAllDay) return true
        if (before.dailyLimitMinutes > 0 && (after.dailyLimitMinutes == 0 || after.dailyLimitMinutes > before.dailyLimitMinutes)) {
            return true
        }
        if (before.sessionLimitMinutes > 0 && (after.sessionLimitMinutes == 0 || after.sessionLimitMinutes > before.sessionLimitMinutes)) {
            return true
        }
        if (before.cooldownMinutes > 0 && after.cooldownMinutes < before.cooldownMinutes) {
            return true
        }
        if (before.maxDailyOpens > 0 && (after.maxDailyOpens == 0 || after.maxDailyOpens > before.maxDailyOpens)) {
            return true
        }
        return false
    }

    /**
     * Returns true if adjusting bedtime/wake reduces the total protected sleep duration.
     */
    fun isShorteningSleepWindow(
        beforeBedtime: Int,
        beforeWake: Int,
        afterBedtime: Int,
        afterWake: Int
    ): Boolean {
        val beforeDur = ScheduleCalculator.minutesUntil(beforeBedtime, beforeWake)
        val afterDur = ScheduleCalculator.minutesUntil(afterBedtime, afterWake)
        return afterDur < beforeDur
    }
}

data class PendingStrictDisableAction(
    val title: String,
    val description: String,
    val onConfirmed: () -> Unit
)

/**
 * Mandatory two-stage anti-bypass confirmation dialog:
 * Stage 1: Wait 5 full minutes (300 seconds) while active on screen.
 * Stage 2: Solve 10 multi-step math problems in a row.
 *
 * Cannot be dismissed by Back press or tapping outside, and cannot be turned off anywhere.
 */
@Composable
fun StrictDisableChallengeDialog(
    action: PendingStrictDisableAction,
    onDismiss: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var remainingSeconds by remember(action) {
        mutableIntStateOf(StrictDisableChallengeEngine.REQUIRED_WAIT_SECONDS)
    }
    val problems = remember(action) {
        StrictDisableChallengeEngine.generateProblems(StrictDisableChallengeEngine.REQUIRED_MATH_PROBLEMS)
    }
    var problemIndex by remember(action) { mutableIntStateOf(0) }
    var answerInput by remember(action) { mutableStateOf("") }
    var errorMessage by remember(action) { mutableStateOf<String?>(null) }

    LaunchedEffect(action) {
        while (remainingSeconds > 0) {
            delay(1_000L)
            if (isResumed && remainingSeconds > 0) {
                remainingSeconds--
            }
        }
    }

    val waitComplete = remainingSeconds <= 0
    val waitProgress by animateFloatAsState(
        targetValue = 1f - (remainingSeconds.toFloat() / StrictDisableChallengeEngine.REQUIRED_WAIT_SECONDS.toFloat()),
        label = "strictWaitProgress"
    )

    Dialog(
        onDismissRequest = {}, // Non-dismissible: user must either complete challenge or explicitly cancel
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 460.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
            tonalElevation = 0.dp
        ) {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 28.dp,
                elevated = true,
                accentRim = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    GlassPillBadge(accent = true) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = SocialBlockColors.Accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = AppI18n.tr("MANDATORY STRICT LOCK"),
                            style = MaterialTheme.typography.labelSmall,
                            color = SocialBlockColors.Accent,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = action.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = action.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(14.dp))

                    // Two-stage progress pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassPillBadge(
                            accent = !waitComplete,
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (waitComplete) Icons.Rounded.CheckCircle else Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = if (waitComplete) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (waitComplete) AppI18n.tr("1. Wait Done") else AppI18n.tr("1. Wait 5m"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (!waitComplete) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        GlassPillBadge(
                            accent = waitComplete,
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Calculate,
                                    contentDescription = null,
                                    tint = if (waitComplete) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = AppI18n.tr("2. Solve ${StrictDisableChallengeEngine.REQUIRED_MATH_PROBLEMS} Math"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (waitComplete) SocialBlockColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    if (!waitComplete) {
                        // Stage 1: Mandatory 5-minute active wait
                        Box(
                            modifier = Modifier.size(156.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                progress = { waitProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.size(156.dp),
                                color = SocialBlockColors.Accent,
                                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                                strokeWidth = 8.dp
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = StrictDisableChallengeEngine.formatCountdown(remainingSeconds),
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = AppI18n.tr("Cooldown active"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        LiquidGlassSubCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 16.dp
                        ) {
                            Text(
                                text = AppI18n.tr("Keep this screen open until the 5-minute timer finishes, then solve 10 math problems to confirm. Canceling keeps your protection on and resets the timer."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        // Stage 2: Mandatory 10 sequential math problems
                        val current = problems[problemIndex]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = AppI18n.tr("Problem ${problemIndex + 1} of ${problems.size}"),
                                style = MaterialTheme.typography.labelLarge,
                                color = SocialBlockColors.Accent,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = AppI18n.tr("${problemIndex}/${problems.size} solved"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        LiquidProgressBar(
                            progress = problemIndex.toFloat() / problems.size.toFloat(),
                            height = 6.dp
                        )

                        Spacer(Modifier.height(16.dp))
                        LiquidGlassSubCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp,
                            selected = true
                        ) {
                            Text(
                                text = current.prompt,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp, horizontal = 12.dp)
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            value = answerInput,
                            onValueChange = { raw ->
                                answerInput = raw.filter { it.isDigit() || it == '-' }
                                errorMessage = null
                            },
                            label = { Text(AppI18n.tr("Enter answer")) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (errorMessage != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = errorMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = SocialBlockColors.Accent,
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        LiquidButton(
                            onClick = {
                                if (answerInput.trim().toIntOrNull() == current.answer) {
                                    if (problemIndex + 1 >= problems.size) {
                                        action.onConfirmed()
                                        onDismiss()
                                    } else {
                                        problemIndex++
                                        answerInput = ""
                                        errorMessage = null
                                    }
                                } else {
                                    errorMessage = AppI18n.tr("Incorrect answer — check your math and try again.")
                                }
                            },
                            style = LiquidButtonStyle.Accent,
                            height = 48.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (problemIndex + 1 < problems.size) {
                                    AppI18n.tr("Next Problem (${problemIndex + 1}/${problems.size})")
                                } else {
                                    AppI18n.tr("Confirm & Apply Change")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    LiquidButton(
                        onClick = onDismiss,
                        style = if (waitComplete) LiquidButtonStyle.SecondaryGlass else LiquidButtonStyle.Accent,
                        height = 48.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = AppI18n.tr("Cancel & Keep Protection On"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
