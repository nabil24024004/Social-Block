package com.neosparkx.socialblock.ui.screens

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.data.ScheduleCalculator
import com.neosparkx.socialblock.data.SleepPhase
import com.neosparkx.socialblock.model.AccountMode
import com.neosparkx.socialblock.model.ThemeMode
import com.neosparkx.socialblock.ui.adaptive.AdaptiveTwoPaneSection
import com.neosparkx.socialblock.ui.adaptive.LocalAdaptiveWindowInfo
import com.neosparkx.socialblock.ui.components.PendingStrictDisableAction
import com.neosparkx.socialblock.ui.components.RuleToggleRow
import com.neosparkx.socialblock.ui.components.StrictDisableChallengeDialog
import com.neosparkx.socialblock.ui.components.StrictDisableChallengeEngine
import com.neosparkx.socialblock.ui.glass.LiquidChip
import com.neosparkx.socialblock.ui.glass.LiquidGlassCard
import com.neosparkx.socialblock.ui.glass.LiquidIconButton
import com.neosparkx.socialblock.ui.glass.LiquidToggle
import com.neosparkx.socialblock.ui.glass.MonochromeGlassCanvas
import com.neosparkx.socialblock.ui.theme.SleepAmbience
import com.neosparkx.socialblock.ui.theme.SocialBlockColors
import java.time.LocalDateTime

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepScreen(
    settings: AppSettingsState,
    completedSleepNights: Int,
    onUpdateSettings: ((AppSettingsState) -> AppSettingsState) -> Unit,
    onScheduleChanged: () -> Unit
) {
    val sleepEval = remember(
        settings.sleepEnabled,
        settings.sleepSchedule,
        settings.sleepWindDownMinutes,
        settings.sleepMorningLockEnabled,
        settings.sleepMorningLockMinutes
    ) {
        ScheduleCalculator.evaluateSleep(
            now = LocalDateTime.now(),
            sleepEnabled = settings.sleepEnabled,
            perDaySchedule = settings.sleepSchedule,
            windDownMinutes = settings.sleepWindDownMinutes,
            morningLockEnabled = settings.sleepMorningLockEnabled,
            morningLockMinutes = settings.sleepMorningLockMinutes
        )
    }

    val isDark = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val useDarkAmbience = sleepEval.phase != SleepPhase.AWAKE || isDark
    val onAmbience = if (useDarkAmbience) Color.White else SocialBlockColors.LightInkPrimary
    val onAmbienceSub = if (useDarkAmbience) Color(0xFFB5B8C6) else SocialBlockColors.LightInkSecondary
    val primaryWindow = settings.sleepSchedule.firstOrNull { it.enabled } ?: settings.sleepSchedule.first()
    val readOnly = settings.accountMode == AccountMode.KID
    var pendingStrictAction by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<PendingStrictDisableAction?>(null)
    }
    val requestStrictChallenge: (String, String, () -> Unit) -> Unit = { title, description, onConfirmed ->
        pendingStrictAction = PendingStrictDisableAction(
            title = title,
            description = description,
            onConfirmed = onConfirmed
        )
    }

    val adaptive = LocalAdaptiveWindowInfo.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = adaptive.screenContentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Sleep Shield",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = onAmbience
                        )
                        Text(
                            text = "$completedSleepNights protected nights completed",
                            style = MaterialTheme.typography.bodySmall,
                            color = onAmbienceSub
                        )
                    }
                    if (!readOnly) {
                        LiquidToggle(
                            checked = settings.sleepEnabled,
                            onCheckedChange = { enabled ->
                                if (settings.sleepEnabled && !enabled) {
                                    requestStrictChallenge(
                                        "Turn Off Sleep Shield",
                                        "Turning off an active Sleep Shield requires a 5-minute wait and 10 math problems."
                                    ) {
                                        onUpdateSettings { it.copy(sleepEnabled = false) }
                                        onScheduleChanged()
                                    }
                                } else {
                                    onUpdateSettings { it.copy(sleepEnabled = enabled) }
                                    onScheduleChanged()
                                }
                            }
                        )
                    }
                }
            }

            item {
                AdaptiveTwoPaneSection(
                    left = {
                        // Atmospheric Hero Status Card (Elevated Liquid Glass)
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 28.dp,
                            elevated = true,
                            accentRim = settings.sleepEnabled && sleepEval.phase != SleepPhase.AWAKE,
                            contentColor = onAmbience
                        ) {
                            Column(modifier = Modifier.padding(22.dp)) {
                                val statusTitle = when (sleepEval.phase) {
                                    SleepPhase.SLEEP_LOCKED -> "Sleep Lock Active"
                                    SleepPhase.WIND_DOWN -> "Wind-Down Active"
                                    SleepPhase.MORNING_LOCK -> "Morning Calm Buffer"
                                    SleepPhase.AWAKE -> if (settings.sleepEnabled) "Armed for Tonight" else "Sleep Lock Paused"
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bedtime,
                                        contentDescription = null,
                                        tint = if (settings.sleepEnabled) SocialBlockColors.Accent else onAmbience,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = statusTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = onAmbience
                                    )
                                }
                                Spacer(Modifier.height(14.dp))

                                val sleepDurationMin = ScheduleCalculator.minutesUntil(
                                    primaryWindow.bedtimeMinutes,
                                    primaryWindow.wakeMinutes
                                )
                                val durH = sleepDurationMin / 60
                                val durM = sleepDurationMin % 60
                                Text(
                                    text = "${durH}h ${durM}m",
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = onAmbience
                                )
                                Text(
                                    text = "Bedtime ${ScheduleCalculator.formatMinutesOfDay(primaryWindow.bedtimeMinutes)} → Wake ${ScheduleCalculator.formatMinutesOfDay(primaryWindow.wakeMinutes)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = onAmbienceSub
                                )
                            }
                        }

                        // Bedtime & Wake-Up Adjusters
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TimeAdjustCard(
                                modifier = Modifier.weight(1f),
                                label = "Bedtime",
                                timeText = ScheduleCalculator.formatMinutesOfDay(primaryWindow.bedtimeMinutes),
                                icon = Icons.Rounded.Bedtime,
                                textColor = onAmbience,
                                enabled = !readOnly,
                                onDelta = { delta ->
                                    val nextBedtime = ((primaryWindow.bedtimeMinutes + delta) % 1440 + 1440) % 1440
                                    val applyChange = {
                                        onUpdateSettings { s ->
                                            s.copy(
                                                sleepSchedule = s.sleepSchedule.map { w ->
                                                    w.copy(bedtimeMinutes = ((w.bedtimeMinutes + delta) % 1440 + 1440) % 1440)
                                                }
                                            )
                                        }
                                        onScheduleChanged()
                                    }
                                    val needsGuard = settings.sleepEnabled && (
                                        sleepEval.phase != SleepPhase.AWAKE ||
                                            StrictDisableChallengeEngine.isShorteningSleepWindow(
                                                primaryWindow.bedtimeMinutes,
                                                primaryWindow.wakeMinutes,
                                                nextBedtime,
                                                primaryWindow.wakeMinutes
                                            )
                                        )
                                    if (needsGuard) {
                                        requestStrictChallenge(
                                            "Adjust Active Bedtime",
                                            "Shortening or changing an active sleep window requires a 5-minute wait and 10 math problems.",
                                            applyChange
                                        )
                                    } else {
                                        applyChange()
                                    }
                                }
                            )
                            TimeAdjustCard(
                                modifier = Modifier.weight(1f),
                                label = "Wake Up",
                                timeText = ScheduleCalculator.formatMinutesOfDay(primaryWindow.wakeMinutes),
                                icon = Icons.Rounded.WbSunny,
                                textColor = onAmbience,
                                enabled = !readOnly,
                                onDelta = { delta ->
                                    val nextWake = ((primaryWindow.wakeMinutes + delta) % 1440 + 1440) % 1440
                                    val applyChange = {
                                        onUpdateSettings { s ->
                                            s.copy(
                                                sleepSchedule = s.sleepSchedule.map { w ->
                                                    w.copy(wakeMinutes = ((w.wakeMinutes + delta) % 1440 + 1440) % 1440)
                                                }
                                            )
                                        }
                                        onScheduleChanged()
                                    }
                                    val needsGuard = settings.sleepEnabled && (
                                        sleepEval.phase != SleepPhase.AWAKE ||
                                            StrictDisableChallengeEngine.isShorteningSleepWindow(
                                                primaryWindow.bedtimeMinutes,
                                                primaryWindow.wakeMinutes,
                                                primaryWindow.bedtimeMinutes,
                                                nextWake
                                            )
                                        )
                                    if (needsGuard) {
                                        requestStrictChallenge(
                                            "Adjust Active Wake-Up Time",
                                            "Shortening or changing an active sleep window requires a 5-minute wait and 10 math problems.",
                                            applyChange
                                        )
                                    } else {
                                        applyChange()
                                    }
                                }
                            )
                        }

                        // Active Days of Week Selector
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 26.dp,
                            contentColor = onAmbience
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(
                                    text = "Active Nights",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = onAmbience
                                )
                                Spacer(Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    settings.sleepSchedule.forEach { day ->
                                        LiquidIconButton(
                                            onClick = {
                                                if (!readOnly) {
                                                    val toggleDay = {
                                                        onUpdateSettings { s ->
                                                            s.copy(
                                                                sleepSchedule = s.sleepSchedule.map {
                                                                    if (it.dayOfWeek == day.dayOfWeek) it.copy(enabled = !it.enabled) else it
                                                                }
                                                            )
                                                        }
                                                        onScheduleChanged()
                                                    }
                                                    if (day.enabled) {
                                                        requestStrictChallenge(
                                                            "Turn Off ${ScheduleCalculator.shortDayLabel(day.dayOfWeek)} Sleep Night",
                                                            "Turning off an active sleep schedule day requires a 5-minute wait and 10 math problems.",
                                                            toggleDay
                                                        )
                                                    } else {
                                                        toggleDay()
                                                    }
                                                }
                                            },
                                            size = 38.dp,
                                            accent = day.enabled,
                                            contentColor = if (day.enabled) Color.White else onAmbienceSub
                                        ) {
                                            Text(
                                                text = ScheduleCalculator.shortDayLabel(day.dayOfWeek),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    right = {
                        if (!readOnly) {
                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 26.dp,
                                contentColor = onAmbience
                            ) {
                                Column(modifier = Modifier.padding(18.dp)) {
                                    Text(
                                        text = "Wind-Down Reminder",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = onAmbience
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf(0, 15, 30, 45, 60).forEach { mins ->
                                            LiquidChip(
                                                label = if (mins == 0) "Off" else "${mins}m",
                                                selected = settings.sleepWindDownMinutes == mins,
                                                onClick = {
                                                    if (mins < settings.sleepWindDownMinutes) {
                                                        requestStrictChallenge(
                                                            if (mins == 0) "Turn Off Wind-Down Reminder" else "Reduce Wind-Down Reminder",
                                                            "Turning off or reducing your Wind-Down Reminder requires a 5-minute wait and 10 math problems."
                                                        ) {
                                                            onUpdateSettings { it.copy(sleepWindDownMinutes = mins) }
                                                            onScheduleChanged()
                                                        }
                                                    } else if (mins != settings.sleepWindDownMinutes) {
                                                        onUpdateSettings { it.copy(sleepWindDownMinutes = mins) }
                                                        onScheduleChanged()
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(14.dp))
                                    RuleToggleRow(
                                        title = "Morning Calm Lock",
                                        subtitle = "Keep distracting apps paused for ${settings.sleepMorningLockMinutes}m after wake-up",
                                        checked = settings.sleepMorningLockEnabled
                                    ) { v ->
                                        if (settings.sleepMorningLockEnabled && !v) {
                                            requestStrictChallenge(
                                                "Turn Off Morning Calm Lock",
                                                "Disabling Morning Calm Lock requires a 5-minute wait and 10 math problems."
                                            ) {
                                                onUpdateSettings { it.copy(sleepMorningLockEnabled = false) }
                                                onScheduleChanged()
                                            }
                                        } else {
                                            onUpdateSettings { it.copy(sleepMorningLockEnabled = v) }
                                            onScheduleChanged()
                                        }
                                    }
                                    if (settings.sleepMorningLockEnabled) {
                                        Spacer(Modifier.height(8.dp))
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            listOf(15, 30, 45, 60).forEach { mins ->
                                                LiquidChip(
                                                    label = "${mins}m",
                                                    selected = settings.sleepMorningLockMinutes == mins,
                                                    onClick = {
                                                        if (mins < settings.sleepMorningLockMinutes) {
                                                            requestStrictChallenge(
                                                                "Reduce Morning Calm Lock",
                                                                "Shortening Morning Calm Lock requires a 5-minute wait and 10 math problems."
                                                            ) {
                                                                onUpdateSettings { it.copy(sleepMorningLockMinutes = mins) }
                                                            }
                                                        } else if (mins != settings.sleepMorningLockMinutes) {
                                                            onUpdateSettings { it.copy(sleepMorningLockMinutes = mins) }
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                )
            }
        }

    pendingStrictAction?.let { action ->
        StrictDisableChallengeDialog(
            action = action,
            onDismiss = { pendingStrictAction = null }
        )
    }
}

@Composable
private fun TimeAdjustCard(
    modifier: Modifier,
    label: String,
    timeText: String,
    icon: ImageVector,
    textColor: Color,
    enabled: Boolean,
    onDelta: (Int) -> Unit
) {
    LiquidGlassCard(
        modifier = modifier,
        cornerRadius = 24.dp,
        contentColor = textColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = textColor, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = textColor.copy(alpha = 0.72f))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = timeText,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
            if (enabled) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LiquidIconButton(
                        onClick = { onDelta(-15) },
                        size = 38.dp,
                        contentColor = textColor
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "-15m", modifier = Modifier.size(18.dp))
                    }
                    LiquidIconButton(
                        onClick = { onDelta(15) },
                        size = 38.dp,
                        contentColor = textColor
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "+15m", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
