package com.daylink.app.ui.screens.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.daylink.app.ui.components.auth.*

/**
 * EmailVerificationScreen - T037
 *
 * Screen for verifying email address after password-based login.
 * Required when user's email is not yet verified (is_email_verified = false).
 *
 * Features:
 * - Display email verification message
 * - 6-digit verification code input
 * - "Resend Code" button with cooldown (60 seconds)
 * - Failed attempt counter (3 attempts max)
 * - Auto-navigate to dashboard on success
 *
 * API Integration:
 * - POST /otp/verify with email + otp_code + purpose="email_verification"
 * - Handles 401 (invalid), 410 (expired), 423 (max attempts) responses
 *
 * @param email User's email to verify
 * @param authState Current authentication state
 * @param onVerifyCode Callback to verify email code
 * @param onResendCode Callback to resend verification code
 * @param onVerificationSuccess Callback on successful verification (navigate to dashboard)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmailVerificationScreen(
    email: String,
    authState: AuthState,
    onVerifyCode: (String) -> Unit,
    onResendCode: () -> Unit,
    onVerificationSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    var verificationCode by remember { mutableStateOf("") }
    var codeError by remember { mutableStateOf<String?>(null) }
    var remainingAttempts by remember { mutableStateOf(3) }
    var cooldownSeconds by remember { mutableStateOf(0) }
    var hasSubmitted by remember { mutableStateOf(false) }  // Track if code has been submitted
    val focusManager = LocalFocusManager.current

    // Handle verification success
    LaunchedEffect(authState) {
        when (authState) {
            is AuthState.Success -> {
                hasSubmitted = true  // Mark as submitted to prevent any more submissions
                onVerificationSuccess()
            }
            is AuthState.Error -> {
                // Reset submission flag on error so user can try again
                hasSubmitted = false

                // Extract remaining attempts from error
                val attemptsMatch = Regex("(\\d+) attempts? remaining").find(authState.message)
                remainingAttempts = attemptsMatch?.groupValues?.get(1)?.toIntOrNull() ?: remainingAttempts - 1

                // Extract cooldown if rate limited
                if (authState.message.contains("wait", ignoreCase = true)) {
                    val cooldownMatch = Regex("(\\d+) seconds").find(authState.message)
                    cooldownSeconds = cooldownMatch?.groupValues?.get(1)?.toIntOrNull() ?: 60
                }

                codeError = authState.message
            }
            else -> {}
        }
    }

    // Auto-submit when 6 digits entered (only once)
    LaunchedEffect(verificationCode) {
        if (verificationCode.length == 6 &&
            !hasSubmitted &&  // Only submit if we haven't submitted yet
            authState !is AuthState.Loading &&
            authState !is AuthState.Success) {
            focusManager.clearFocus()
            hasSubmitted = true  // Mark as submitted immediately
            onVerifyCode(verificationCode)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize()
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Show loading indicator when verifying
            if (authState is AuthState.Loading) {
                AuthLoadingIndicator(message = AuthLoadingMessages.VERIFYING_EMAIL)
            } else {
                // Main content
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Icon
                    Icon(
                        imageVector = if (authState is AuthState.Success)
                            Icons.Default.MarkEmailRead
                        else
                            Icons.Default.Email,
                        contentDescription = "Email verification",
                        modifier = Modifier.size(72.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Title
                    Text(
                        text = "Verify Your Email",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Email display
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Description
                    Text(
                        text = "We've sent a 6-digit verification code to your email address. Please enter it below to verify your account.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    Spacer(modifier = Modifier.height(32.dp))

                    // Verification code input
                    OutlinedTextField(
                        value = verificationCode,
                        onValueChange = { newValue ->
                            // Only allow digits, max 6 characters
                            if (newValue.all { it.isDigit() } && newValue.length <= 6) {
                                verificationCode = newValue
                                codeError = null
                            }
                        },
                        label = { Text("Verification Code") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                if (verificationCode.length == 6 && !hasSubmitted) {
                                    hasSubmitted = true
                                    onVerifyCode(verificationCode)
                                }
                            }
                        ),
                        isError = codeError != null,
                        supportingText = {
                            if (codeError != null) {
                                Text(codeError!!, color = MaterialTheme.colorScheme.error)
                            } else if (remainingAttempts < 3) {
                                Text(
                                    "$remainingAttempts attempts remaining",
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Verify button
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            if (verificationCode.length == 6 && !hasSubmitted) {
                                hasSubmitted = true
                                onVerifyCode(verificationCode)
                            }
                        },
                        enabled = verificationCode.length == 6 &&
                                  !hasSubmitted &&  // Disable if already submitted
                                  authState !is AuthState.Loading &&
                                  authState !is AuthState.Success,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Verify Email", style = MaterialTheme.typography.bodyLarge)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Resend code section
                    if (cooldownSeconds > 0) {
                        CooldownTimer(
                            cooldownSeconds = cooldownSeconds,
                            onCooldownEnd = { cooldownSeconds = 0 }
                        )
                    } else {
                        TextButton(
                            onClick = {
                                verificationCode = ""
                                codeError = null
                                remainingAttempts = 3
                                cooldownSeconds = 60
                                hasSubmitted = false  // Reset submission flag for new code
                                onResendCode()
                            },
                            enabled = authState !is AuthState.Loading
                        ) {
                            Text(
                                text = "Resend Verification Code",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Help text
                    Text(
                        text = "Check your spam folder if you don't see the email. The code will expire in 10 minutes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // Error banner (positioned at top)
            if (authState is AuthState.Error) {
                AuthErrorBanner(
                    message = authState.message,
                    visible = true,
                    onDismiss = { codeError = null },
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
    }
}
