package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.auth.BiometricAvailability
import com.example.auth.BiometricLockHelper
import com.example.data.repository.PinVerifyOutcome
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLedgerColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class PinMode { UNLOCK, SETUP }

/**
 * Full-screen Passcode & Fingerprint Lock screen.
 * - Strictly enforces 3 failed PIN attempts and 5 failed fingerprint attempts silently
 *   WITHOUT revealing how many attempts were used or remain.
 * - Supports PIN-only, Fingerprint-only, or PIN + Fingerprint combined unlock.
 */
@Composable
fun PinLockScreen(
    mode: PinMode,
    pinEnabled: Boolean = true,
    fingerprintEnabled: Boolean = false,
    onVerifyPin: suspend (String) -> PinVerifyOutcome,
    onBiometricFailedAttempt: suspend () -> Boolean = { false },
    onBiometricHardwareLockout: suspend () -> Unit = {},
    onBiometricSucceeded: suspend () -> Unit = {},
    onSetupComplete: suspend (String) -> Unit,
    onUnlocked: () -> Unit,
    onCancelSetup: (() -> Unit)? = null
) {
    if (mode == PinMode.SETUP && onCancelSetup != null) {
        BackHandler { onCancelSetup() }
    } else if (mode == PinMode.UNLOCK) {
        // Prevent dismissing lock screen with system Back button
        BackHandler(enabled = true) { /* Consume back press while locked */ }
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ledgerColors = LocalLedgerColors.current
    val biometricAvailability = remember(context) { BiometricLockHelper.checkAvailability(context) }
    val canUseFingerprint = mode == PinMode.UNLOCK &&
        fingerprintEnabled &&
        biometricAvailability == BiometricAvailability.AVAILABLE

    var entered by remember { mutableStateOf("") }
    var firstSetupPin by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    var activePrompt by remember { mutableStateOf<BiometricPrompt?>(null) }
    val shakeOffset = remember { Animatable(0f) }

    fun triggerErrorShake() {
        scope.launch {
            listOf(-14f, 14f, -10f, 10f, -5f, 0f).forEach { target ->
                shakeOffset.animateTo(target, animationSpec = tween(durationMillis = 42))
            }
        }
    }

    fun launchFingerprintPrompt() {
        if (!canUseFingerprint) return
        val activity = BiometricLockHelper.findFragmentActivity(context) ?: return
        errorMessage = null
        activePrompt?.cancelAuthentication()
        activePrompt = BiometricLockHelper.showFingerprintPrompt(
            activity = activity,
            title = "Unlock RupeeLedger",
            subtitle = "Verify with your fingerprint",
            negativeButtonText = if (pinEnabled) "Use Passcode" else "Cancel",
            onSucceeded = {
                activePrompt = null
                scope.launch {
                    onBiometricSucceeded()
                    onUnlocked()
                }
            },
            onFailedAttempt = {
                // Track silently without displaying remaining or failed attempt counts
                scope.launch {
                    val lockedOut = onBiometricFailedAttempt()
                    if (lockedOut) {
                        activePrompt?.cancelAuthentication()
                        activePrompt = null
                    } else {
                        errorMessage = "Fingerprint not recognized. Please try again."
                        triggerErrorShake()
                    }
                }
            },
            onHardwareLockout = {
                activePrompt = null
                scope.launch {
                    onBiometricHardwareLockout()
                }
            },
            onCancelledOrError = { msg ->
                activePrompt = null
                if (!msg.isNullOrBlank()) {
                    errorMessage = msg
                }
            }
        )
    }

    // Auto-launch fingerprint prompt once when unlock screen opens with fingerprint enabled
    LaunchedEffect(canUseFingerprint) {
        if (canUseFingerprint) {
            launchFingerprintPrompt()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activePrompt?.cancelAuthentication()
            activePrompt = null
        }
    }

    val headline = when {
        mode == PinMode.UNLOCK && !pinEnabled && fingerprintEnabled -> "Fingerprint Lock"
        mode == PinMode.UNLOCK -> "Unlock RupeeLedger"
        firstSetupPin == null -> "Create 4-Digit Passcode"
        else -> "Confirm Passcode"
    }
    val subtitle = when {
        mode == PinMode.UNLOCK && !pinEnabled && fingerprintEnabled -> "Verify your fingerprint to open your ledger"
        mode == PinMode.UNLOCK && canUseFingerprint -> "Enter your 4-digit passcode or use fingerprint"
        mode == PinMode.UNLOCK -> "Enter your 4-digit passcode to access your ledger"
        firstSetupPin == null -> "Choose a 4-digit passcode to protect your financial records"
        else -> "Re-enter the same 4 digits to confirm"
    }

    fun handleDigit(digit: String) {
        if (entered.length >= 4 || isVerifying) return
        errorMessage = null
        val next = entered + digit
        entered = next

        if (next.length == 4) {
            isVerifying = true
            scope.launch {
                try {
                    if (mode == PinMode.UNLOCK) {
                        when (onVerifyPin(next)) {
                            PinVerifyOutcome.SUCCESS -> {
                                onUnlocked()
                            }
                            PinVerifyOutcome.WRONG_PIN -> {
                                // Intentionally neutral — never reveal remaining attempt count
                                errorMessage = "Incorrect passcode. Please try again."
                                entered = ""
                                triggerErrorShake()
                            }
                            PinVerifyOutcome.LOCKED_OUT -> {
                                activePrompt?.cancelAuthentication()
                                activePrompt = null
                                entered = ""
                            }
                        }
                    } else {
                        if (firstSetupPin == null) {
                            firstSetupPin = next
                            entered = ""
                        } else if (firstSetupPin == next) {
                            onSetupComplete(next)
                        } else {
                            errorMessage = "Passcodes did not match. Start again."
                            firstSetupPin = null
                            entered = ""
                            triggerErrorShake()
                        }
                    }
                } finally {
                    isVerifying = false
                }
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (mode == PinMode.UNLOCK && !pinEnabled && fingerprintEnabled) {
                                Icons.Rounded.Fingerprint
                            } else {
                                Icons.Rounded.Lock
                            },
                            contentDescription = "App lock",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                if (mode == PinMode.SETUP || pinEnabled) {
                    // 4 Passcode Dots with shake animation on wrong entry
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier
                            .offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
                            .padding(vertical = 8.dp)
                    ) {
                        repeat(4) { idx ->
                            val filled = idx < entered.length
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            errorMessage != null -> ledgerColors.expense.copy(alpha = 0.25f)
                                            filled -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    )
                            )
                        }
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = ledgerColors.expense,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("lock_error_message")
                    )
                } else {
                    Spacer(modifier = Modifier.height(16.dp))
                }

                if (mode == PinMode.SETUP || pinEnabled) {
                    // Numeric Keypad with optional Fingerprint shortcut in bottom-left slot
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("FP", "0", "⌫")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        rows.forEach { row ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                row.forEach { key ->
                                    if (key == "FP") {
                                        if (canUseFingerprint) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                                modifier = Modifier
                                                    .size(72.dp)
                                                    .clickable { launchFingerprintPrompt() }
                                                    .testTag("pin_fingerprint_button")
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Fingerprint,
                                                        contentDescription = "Unlock with fingerprint",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(30.dp)
                                                    )
                                                }
                                            }
                                        } else {
                                            Spacer(modifier = Modifier.size(72.dp))
                                        }
                                    } else {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, ledgerColors.cardBorder),
                                            modifier = Modifier
                                                .size(72.dp)
                                                .clickable(enabled = !isVerifying) {
                                                    if (key == "⌫") {
                                                        if (entered.isNotEmpty()) entered = entered.dropLast(1)
                                                    } else {
                                                        handleDigit(key)
                                                    }
                                                }
                                                .testTag("pin_key_$key")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                if (key == "⌫") {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                                        contentDescription = "Backspace"
                                                    )
                                                } else {
                                                    Text(
                                                        text = key,
                                                        fontFamily = JetBrainsMonoFamily,
                                                        fontSize = 24.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Fingerprint-only unlock mode
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { launchFingerprintPrompt() },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("fingerprint_unlock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Touch Fingerprint to Unlock",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (mode == PinMode.SETUP && onCancelSetup != null) {
                    TextButton(onClick = onCancelSetup, modifier = Modifier.testTag("pin_setup_cancel")) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}

/**
 * Shown when the app has been locked after failed Passcode or Fingerprint authentication.
 * Requires re-verifying identity with the exact same Google account email.
 * All local & cloud ledger data remains completely safe and untouched.
 */
@Composable
fun SecurityLockoutScreen(
    expectedEmail: String,
    isVerifying: Boolean,
    errorMessage: String?,
    onReauthenticateWithEmail: (email: String, password: String) -> Unit
) {
    BackHandler(enabled = true) { /* Keep locked */ }
    val ledgerColors = LocalLedgerColors.current
    var emailInput by remember(expectedEmail) { mutableStateOf(expectedEmail) }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = ledgerColors.expense.copy(alpha = 0.14f),
                    border = BorderStroke(1.5.dp, ledgerColors.expense.copy(alpha = 0.35f)),
                    modifier = Modifier.size(76.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.GppBad,
                            contentDescription = "App locked",
                            tint = ledgerColors.expense,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "App Locked",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "For your security, RupeeLedger has been locked. Please sign in again with your registered email and password to continue.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                if (expectedEmail.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, ledgerColors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Registered Account",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = expectedEmail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ledgerColors.positive.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, ledgerColors.positive.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = ledgerColors.positive,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Your financial data is completely safe and will never be deleted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                OutlinedTextField(
                    value = emailInput,
                    onValueChange = { emailInput = it },
                    label = { Text("Registered Email") },
                    leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                    singleLine = true,
                    enabled = !isVerifying,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lockout_email_input")
                )

                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text("Password") },
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    enabled = !isVerifying,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lockout_password_input")
                )

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ledgerColors.expense,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("lockout_error_text")
                    )
                }

                Button(
                    onClick = { onReauthenticateWithEmail(emailInput, passwordInput) },
                    enabled = !isVerifying,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("lockout_email_relogin_button")
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Verifying Account...")
                    } else {
                        Text(
                            text = "Sign In with Email to Unlock",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
