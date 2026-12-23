package com.neosparkx.socialblock.ui.screens

import com.neosparkx.socialblock.i18n.AppI18n

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.data.ParentalPinManager
import com.neosparkx.socialblock.data.ScheduleCalculator
import com.neosparkx.socialblock.data.db.KidProfileEntity
import com.neosparkx.socialblock.model.HardcoreChallengeType
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.ui.adaptive.LocalAdaptiveWindowInfo
import com.neosparkx.socialblock.ui.components.ParentalPinSetupDialog
import com.neosparkx.socialblock.ui.components.ParentalPinVerifyDialog
import com.neosparkx.socialblock.ui.components.PendingStrictDisableAction
import com.neosparkx.socialblock.ui.components.RuleToggleRow
import com.neosparkx.socialblock.ui.components.StrictDisableChallengeDialog
import com.neosparkx.socialblock.ui.glass.GlassPillBadge
import com.neosparkx.socialblock.ui.glass.LiquidButton
import com.neosparkx.socialblock.ui.glass.LiquidButtonStyle
import com.neosparkx.socialblock.ui.glass.LiquidChip
import com.neosparkx.socialblock.ui.glass.LiquidGlassCard
import com.neosparkx.socialblock.ui.glass.LiquidIconButton
import com.neosparkx.socialblock.ui.glass.LiquidSlider
import com.neosparkx.socialblock.ui.theme.SocialBlockColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilyScreen(
    settings: AppSettingsState,
    pinManager: ParentalPinManager,
    kidProfiles: List<KidProfileEntity>,
    onSaveKidProfile: (KidProfileEntity) -> Unit,
    onDeleteKidProfile: (Long) -> Unit,
    onActivateKidMode: (KidProfileEntity) -> Unit,
    onUpdateSettings: ((AppSettingsState) -> AppSettingsState) -> Unit
) {
    var pinConfigured by remember { mutableStateOf(pinManager.isPinConfigured()) }
    var unlocked by remember { mutableStateOf(false) }
    var showPinSetup by remember { mutableStateOf(false) }
    var showPinVerify by remember { mutableStateOf(false) }
    var showAddKidDialog by remember { mutableStateOf(false) }
    var pendingStrictAction by remember { mutableStateOf<PendingStrictDisableAction?>(null) }

    val adaptive = LocalAdaptiveWindowInfo.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = adaptive.screenContentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = AppI18n.tr("Family & Parental Shield"),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = AppI18n.tr("100% on-device parental controls protected by your salted SHA-256 Parental PIN."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!pinConfigured) {
            item {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 26.dp,
                    elevated = true
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = SocialBlockColors.Accent,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = AppI18n.tr("Set Your On-Device Parental PIN"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = AppI18n.tr("Create a local PIN to lock Kid Mode, bedtime rules, and web filters without needing any cloud account."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(18.dp))
                        LiquidButton(
                            onClick = { showPinSetup = true },
                            style = LiquidButtonStyle.Accent,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(AppI18n.tr("Create Parental PIN"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else if (!unlocked) {
            item {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 26.dp,
                    elevated = true
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = SocialBlockColors.Accent,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = AppI18n.tr("Parent Controls Locked"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = AppI18n.tr("Verify your Parental PIN to manage kid profiles, rule locks, or switch this device into Kid Mode."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(18.dp))
                        LiquidButton(
                            onClick = { showPinVerify = true },
                            style = LiquidButtonStyle.Accent,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(AppI18n.tr("Unlock with Parental PIN"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            // Unlocked Parent Dashboard
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassPillBadge(accent = true) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = SocialBlockColors.Accent, modifier = Modifier.size(15.dp))
                        Text(AppI18n.tr("Session Unlocked"), style = MaterialTheme.typography.labelMedium, color = SocialBlockColors.Accent, fontWeight = FontWeight.SemiBold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LiquidButton(
                            onClick = { showPinSetup = true },
                            style = LiquidButtonStyle.SecondaryGlass,
                            height = 38.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Text(AppI18n.tr("Change PIN"), style = MaterialTheme.typography.labelMedium)
                        }
                        LiquidButton(
                            onClick = { unlocked = false },
                            style = LiquidButtonStyle.SecondaryGlass,
                            height = 38.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Text(AppI18n.tr("Lock"), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Kid Profiles Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(AppI18n.tr("Kid Profiles"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    LiquidButton(
                        onClick = { showAddKidDialog = true },
                        style = LiquidButtonStyle.Accent,
                        height = 40.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(AppI18n.tr("Add Profile"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (kidProfiles.isEmpty()) {
                item {
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 24.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Rounded.ChildCare, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(36.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(AppI18n.tr("No kid profiles yet"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                AppI18n.tr("Create a profile with age-appropriate web filters, daily time caps, and bedtime lock."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(kidProfiles, key = { it.id }) { profile ->
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 24.dp
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(SocialBlockColors.Accent.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = profile.name.take(1).uppercase(),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = SocialBlockColors.Accent,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = AppI18n.tr("${profile.name} (Age ${profile.age})"),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = AppI18n.tr("${profile.dailyLimitMinutes}m/day • Sleep ${ScheduleCalculator.formatMinutesOfDay(profile.bedtimeMinutes)}–${ScheduleCalculator.formatMinutesOfDay(profile.wakeMinutes)}"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                LiquidIconButton(
                                    onClick = { onDeleteKidProfile(profile.id) },
                                    size = 36.dp
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = AppI18n.tr("Delete profile"), modifier = Modifier.size(18.dp))
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            LiquidButton(
                                onClick = { onActivateKidMode(profile) },
                                style = LiquidButtonStyle.Accent,
                                height = 46.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    AppI18n.tr("Switch Device into ${profile.name}'s Kid Mode"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Parent Enforced Safeguards
            item {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 26.dp
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(AppI18n.tr("Enforced Kid Safeguards"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(10.dp))
                        RuleToggleRow(
                            title = AppI18n.tr("Force PIN for Hard Mode"),
                            subtitle = AppI18n.tr("Use Parental PIN instead of Math/Hold for override challenges"),
                            checked = settings.hardcoreChallengeType == HardcoreChallengeType.PIN
                        ) { v ->
                            val nextType = if (v) HardcoreChallengeType.PIN else HardcoreChallengeType.MATH
                            if (nextType != settings.hardcoreChallengeType) {
                                pendingStrictAction = PendingStrictDisableAction(
                                    title = AppI18n.tr("Change Hard Mode Challenge"),
                                    description = AppI18n.tr("Changing Hard Mode unlock friction to ${nextType.title} requires a 5-minute wait and 10 math problems.")
                                ) {
                                    onUpdateSettings {
                                        it.copy(
                                            hardcoreMode = true,
                                            hardcoreChallengeType = nextType
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingStrictAction?.let { action ->
        StrictDisableChallengeDialog(
            action = action,
            onDismiss = { pendingStrictAction = null }
        )
    }

    if (showPinSetup) {
        ParentalPinSetupDialog(
            pinManager = pinManager,
            onPinSaved = {
                pinConfigured = true
                unlocked = true
                showPinSetup = false
            },
            onDismiss = { showPinSetup = false }
        )
    }

    if (showPinVerify) {
        ParentalPinVerifyDialog(
            pinManager = pinManager,
            onVerified = {
                unlocked = true
                showPinVerify = false
            },
            onDismiss = { showPinVerify = false }
        )
    }

    if (showAddKidDialog) {
        AddKidProfileDialog(
            onSave = { entity ->
                onSaveKidProfile(entity)
                showAddKidDialog = false
            },
            onDismiss = { showAddKidDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddKidProfileDialog(
    onSave: (KidProfileEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var age by remember { mutableIntStateOf(12) }
    var dailyLimit by remember { mutableIntStateOf(45) }
    var selectedPlatforms by remember {
        mutableStateOf(setOf(Platform.YOUTUBE.key, Platform.INSTAGRAM.key))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(28.dp),
        title = { Text(AppI18n.tr("New Kid Profile"), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(AppI18n.tr("Child's Name")) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(AppI18n.tr("Age: $age"), style = MaterialTheme.typography.labelLarge)
                LiquidSlider(value = age.toFloat(), onValueChange = { age = it.toInt() }, valueRange = 6f..17f, stepSize = 1f)

                Text(AppI18n.tr("Daily Limit: $dailyLimit min"), style = MaterialTheme.typography.labelLarge)
                LiquidSlider(value = dailyLimit.toFloat(), onValueChange = { dailyLimit = (it.toInt() / 5) * 5 }, valueRange = 15f..180f, stepSize = 5f)

                Text(AppI18n.tr("Allowed Sanitized Web Apps:"), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Platform.primarySeven.forEach { p ->
                        val sel = p.key in selectedPlatforms
                        LiquidChip(
                            label = p.displayName.substringBefore(" "),
                            selected = sel,
                            onClick = {
                                selectedPlatforms = if (sel) selectedPlatforms - p.key else selectedPlatforms + p.key
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            LiquidButton(
                onClick = {
                    val cleanName = name.trim().ifBlank { AppI18n.tr("Kid") }
                    onSave(
                        KidProfileEntity(
                            name = cleanName,
                            age = age,
                            avatarColorHex = 0xFF8839EF,
                            dailyLimitMinutes = dailyLimit,
                            bedtimeMinutes = 21 * 60 + 30,
                            wakeMinutes = 7 * 60,
                            enabledPlatformsCsv = selectedPlatforms.joinToString(","),
                            blockedNativePackagesCsv = Platform.entries.flatMap { it.nativePackages }.joinToString(","),
                            lockedRulesJson = "{}"
                        )
                    )
                },
                style = LiquidButtonStyle.Accent,
                height = 42.dp
            ) {
                Text(AppI18n.tr("Create"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            LiquidButton(
                onClick = onDismiss,
                style = LiquidButtonStyle.SubtleGlass,
                height = 42.dp
            ) {
                Text(AppI18n.tr("Cancel"), style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}
