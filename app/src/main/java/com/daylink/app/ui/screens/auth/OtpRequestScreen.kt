package com.daylink.app.ui.screens.auth

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.daylink.app.ui.components.auth.*

/**
 * OtpRequestScreen - T035
 *
 * Screen for requesting OTP code delivery via email.
 * Used for otp_only and password_then_otp (2FA) authentication methods.
 *
 * Features:
 * - Display user's email
 * - "Send Code" button to request OTP
 * - Cooldown timer (60 seconds) between requests
 * - Rate limit handling (429 response)
 * - Loading indicator during OTP request
 * - Auto-navigate to OtpVerifyScreen on success
 *
 * API Integration:
 * - POST /otp/request-login-otp?email=X&delivery_method=email
 * - Returns expires_at, cooldown_seconds
 *
 * @param email User's email
 * @param authState Current authentication state
 * @param onRequestOtp Callback to request OTP
 * @param onNavigateBack Navigate back
 * @param onNavigateToOtpVerify Navigate to OTP verification screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OtpRequestScreen(
    email: String,
    authState: AuthState,
    onRequestOtp: () -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToOtpVerify: () -> Unit,
    modifier: Modifier = Modifier
) {
    var cooldownSeconds by remember { mutableStateOf(0) }
    var isRequestDisabled by remember { mutableStateOf(false) }

    // Handle navigation on successful OTP request
    LaunchedEffect(authState) {
        when (authState) {
            is AuthState.OtpRequested -> {
                onNavigateToOtpVerify()
            }
            is AuthState.Error -> {
                // Extract cooldown from error if rate limited
                if (authState.message.contains("wait", ignoreCase = true)) {
                    // Parse cooldown seconds from error message
                    val cooldownMatch = Regex("(\\d+) seconds").find(authState.message)
                    cooldownSeconds = cooldownMatch?.groupValues?.get(1)?.toIntOrNull() ?: 60
                    isRequestDisabled = true
                }
            }
            else -> {}
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Verify Your Identity") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        },
        modifier = modifier.fillMaxSize()
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Show loading indicator when requesting OTP
            if (authState is AuthState.Loading) {
                AuthLoadingIndicator(message = AuthLoadingMessages.SENDING_OTP)
            } else {
                // Main content
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Email icon
                    Icon(
                        imageVector = Icons.Default.Email,
                        contentDescription = "Email",
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Title
                    Text(
                        text = "We'll send you a code",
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
                        text = "A 6-digit verification code will be sent to your email address. The code will expire in 10 minutes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    Spacer(modifier = Modifier.height(32.dp))

                    // Send Code button
                    Button(
                        onClick = onRequestOtp,
                        enabled = !isRequestDisabled && authState !is AuthState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Send Code", style = MaterialTheme.typography.bodyLarge)
                    }

                    // Cooldown timer
                    if (isRequestDisabled && cooldownSeconds > 0) {
                        Spacer(modifier = Modifier.height(16.dp))
                        CooldownTimer(
                            cooldownSeconds = cooldownSeconds,
                            onCooldownEnd = {
                                isRequestDisabled = false
                                cooldownSeconds = 0
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Info note
                    Text(
                        text = "Check your spam folder if you don't receive the code within a few minutes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                }
            }

            // Error banner (positioned at top)
            if (authState is AuthState.Error) {
                val severity = if (authState.message.contains("wait", ignoreCase = true)) {
                    ErrorSeverity.WARNING
                } else {
                    ErrorSeverity.ERROR
                }

                AuthErrorBanner(
                    message = authState.message,
                    severity = severity,
                    visible = true,
                    onDismiss = null,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
    }
}
