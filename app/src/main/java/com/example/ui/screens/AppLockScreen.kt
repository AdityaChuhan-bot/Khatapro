package com.example.ui.screens

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.ui.theme.KhataTokens
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.pressScale
import kotlinx.coroutines.delay

private const val MAX_PIN_ATTEMPTS = 5
private const val LOCKOUT_DURATION_MS = 30_000L

@Composable
fun AppLockScreen(
    businessName: String,
    biometricEnabled: Boolean,
    onVerifyPin: (String) -> Boolean,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val khataColors = LocalKhataColors.current

    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockoutUntilMillis by remember { mutableLongStateOf(0L) }
    var remainingLockSeconds by remember { mutableIntStateOf(0) }

    val isLockedOut = remainingLockSeconds > 0

    LaunchedEffect(lockoutUntilMillis) {
        if (lockoutUntilMillis > 0L) {
            while (true) {
                val diff = lockoutUntilMillis - System.currentTimeMillis()
                if (diff <= 0L) {
                    remainingLockSeconds = 0
                    lockoutUntilMillis = 0L
                    failedAttempts = 0
                    errorMessage = null
                    break
                }
                remainingLockSeconds = ((diff + 999L) / 1000L).toInt()
                delay(500L)
            }
        }
    }

    val canUseBiometric = remember(context, biometricEnabled) {
        biometricEnabled &&
            BiometricManager.from(context).canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
            ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun launchBiometric() {
        val activity = context as? FragmentActivity ?: return
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    failedAttempts = 0
                    onUnlocked()
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Khata Pro")
            .setSubtitle(businessName.ifBlank { "Authenticate to view your ledger" })
            .setNegativeButtonText("Use PIN")
            .build()
        prompt.authenticate(promptInfo)
    }

    fun recordFailedPinAttempt() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        failedAttempts++
        enteredPin = ""
        if (failedAttempts >= MAX_PIN_ATTEMPTS) {
            lockoutUntilMillis = System.currentTimeMillis() + LOCKOUT_DURATION_MS
            remainingLockSeconds = (LOCKOUT_DURATION_MS / 1000L).toInt()
            errorMessage = "Too many failed attempts. Try again in ${remainingLockSeconds}s."
        } else {
            val left = MAX_PIN_ATTEMPTS - failedAttempts
            errorMessage = "Incorrect PIN. $left attempt${if (left == 1) "" else "s"} remaining."
        }
    }

    fun submitCurrentPin() {
        if (isLockedOut || enteredPin.length < 4) return
        if (onVerifyPin(enteredPin)) {
            failedAttempts = 0
            onUnlocked()
        } else {
            recordFailedPinAttempt()
        }
    }

    fun onDigitPressed(digit: String) {
        if (isLockedOut || enteredPin.length >= 6) return
        enteredPin += digit
        errorMessage = null
        if (enteredPin.length >= 4 && onVerifyPin(enteredPin)) {
            failedAttempts = 0
            onUnlocked()
        } else if (enteredPin.length == 6) {
            // Maximum PIN length reached without matching
            recordFailedPinAttempt()
        }
    }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric) {
            launchBiometric()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 360.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(KhataTokens.HeroRadius))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.Lock,
                        contentDescription = "App lock security",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Text(
                    businessName.ifBlank { "Khata Pro" },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Enter your PIN to unlock ledger",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // PIN Dots Indicator
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    val dotCount = maxOf(4, enteredPin.length)
                    repeat(dotCount) { index ->
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(
                                    if (index < enteredPin.length) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                )
                        )
                    }
                }

                val statusText = when {
                    isLockedOut -> "Too many failed attempts. Try again in ${remainingLockSeconds}s."
                    errorMessage != null -> errorMessage
                    else -> null
                }
                if (statusText != null) {
                    Text(
                        statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = khataColors.payable,
                        modifier = Modifier.testTag("pin_error_message")
                    )
                } else {
                    Spacer(Modifier.height(16.dp))
                }

                // Numeric Keypad
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9")
                )
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        row.forEach { digit ->
                            KeypadButton(
                                label = digit,
                                enabled = !isLockedOut,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pin_key_$digit"),
                                onClick = { onDigitPressed(digit) }
                            )
                        }
                    }
                }

                val okInteraction = remember { MutableInteractionSource() }
                val backInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    FilledTonalButton(
                        enabled = !isLockedOut && enteredPin.length >= 4,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            submitCurrentPin()
                        },
                        interactionSource = okInteraction,
                        shape = RoundedCornerShape(KhataTokens.ControlRadius),
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .pressScale(okInteraction)
                            .testTag("pin_submit_button")
                    ) {
                        Text("OK", fontWeight = FontWeight.Bold)
                    }

                    KeypadButton(
                        label = "0",
                        enabled = !isLockedOut,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pin_key_0"),
                        onClick = { onDigitPressed("0") }
                    )

                    FilledTonalButton(
                        enabled = !isLockedOut && enteredPin.isNotEmpty(),
                        onClick = {
                            if (enteredPin.isNotEmpty()) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                enteredPin = enteredPin.dropLast(1)
                                errorMessage = null
                            }
                        },
                        interactionSource = backInteraction,
                        shape = RoundedCornerShape(KhataTokens.ControlRadius),
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .pressScale(backInteraction)
                            .testTag("pin_backspace_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Backspace, contentDescription = "Delete digit")
                    }
                }

                if (canUseBiometric) {
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            launchBiometric()
                        },
                        modifier = Modifier.testTag("pin_biometric_button")
                    ) {
                        Icon(Icons.Outlined.Fingerprint, contentDescription = "Biometric unlock", modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(KhataTokens.SpaceSm))
                        Text("Unlock with Biometrics")
                    }
                }
            }
        }
    }
}

@Composable
private fun KeypadButton(
    label: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    FilledTonalButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(KhataTokens.ControlRadius),
        modifier = modifier
            .height(58.dp)
            .pressScale(interactionSource)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}
