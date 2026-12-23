package com.neosparkx.socialblock.ui.components

import com.neosparkx.socialblock.i18n.AppI18n

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.neosparkx.socialblock.data.ParentalPinManager
import com.neosparkx.socialblock.ui.glass.LiquidButton
import com.neosparkx.socialblock.ui.glass.LiquidButtonStyle
import com.neosparkx.socialblock.ui.theme.SocialBlockColors

@Composable
fun ParentalPinVerifyDialog(
    title: String = AppI18n.tr("Enter Parental PIN"),
    subtitle: String = AppI18n.tr("Verify your on-device Parental PIN to unlock controls."),
    pinManager: ParentalPinManager,
    onVerified: () -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(28.dp),
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it; error = null },
                    singleLine = true,
                    label = { Text(AppI18n.tr("PIN (4+ digits)")) },
                    shape = RoundedCornerShape(14.dp),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, color = SocialBlockColors.Accent, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            LiquidButton(
                onClick = {
                    val res = pinManager.verifyPin(pin)
                    if (res.success) {
                        onVerified()
                    } else if (res.remainingLockoutSeconds > 0) {
                        error = "Too many attempts. Try again in ${res.remainingLockoutSeconds}s."
                    } else {
                        error = "Incorrect PIN (${res.failedAttempts}/${ParentalPinManager.MAX_ATTEMPTS_BEFORE_LOCKOUT})."
                    }
                },
                style = LiquidButtonStyle.Accent,
                height = 42.dp
            ) {
                Text(AppI18n.tr("Unlock"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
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

@Composable
fun ParentalPinSetupDialog(
    title: String = AppI18n.tr("Set Parental PIN"),
    subtitle: String = AppI18n.tr("Stored securely on this device only using salted SHA-256."),
    pinManager: ParentalPinManager,
    onPinSaved: () -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(28.dp),
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it; error = null },
                    singleLine = true,
                    label = { Text(AppI18n.tr("New PIN (min 4 digits)")) },
                    shape = RoundedCornerShape(14.dp),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it; error = null },
                    singleLine = true,
                    label = { Text(AppI18n.tr("Confirm PIN")) },
                    shape = RoundedCornerShape(14.dp),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, color = SocialBlockColors.Accent, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            LiquidButton(
                onClick = {
                    when {
                        pin.trim().length < ParentalPinManager.MIN_PIN_LENGTH ->
                            error = "PIN must be at least ${ParentalPinManager.MIN_PIN_LENGTH} characters."
                        pin != confirm ->
                            error = "PINs do not match."
                        pinManager.setPin(pin) -> onPinSaved()
                        else -> error = "Could not save PIN."
                    }
                },
                style = LiquidButtonStyle.Accent,
                height = 42.dp
            ) {
                Text(AppI18n.tr("Save PIN"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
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
