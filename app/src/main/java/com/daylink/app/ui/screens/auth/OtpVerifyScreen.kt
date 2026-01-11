package com.daylink.app.ui.screens.auth

import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.ui.components.auth.*
import kotlinx.coroutines.delay

private const val TAG = "OtpVerifyScreen"

/**
 * OtpVerifyScreen - T036
 *
 * Screen for entering and verifying 6-digit OTP code.
 * Used for login and two-factor authentication.
 *
 * Features:
 * - 6-digit OTP input field
 * - Countdown timer showing expiration (10 minutes)
 * - "Request New Code" button (enabled after expiration or after cooldown)
 * - Failed attempt counter (3 attempts max)
 * - 60-second lockout after 3 failed attempts
 * - Auto-submit on 6th digit entry
 * - Loading indicator during verification
 * - Timer persists across screen rotations
 *
 * API Integration:
 * - POST /otp/login with email + otp_code for login
 * - Handles 401 (invalid), 410 (expired), 423 (max attempts) responses
 *
 * @param email User's email
 * @param otpExpiresAt OTP expiration timestamp (millis)
 * @param purpose OTP purpose: "login", "two_factor", or "email_verification"
 * @param authState Current authentication state
 * @param onVerifyOtp Callback to verify OTP
 * @param onRequestNewCode Callback to request new OTP
 * @param onNavigateBack Navigate back
 * @param onVerificationSuccess Callback on successful verification
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OtpVerifyScreen(
    email: String,
    otpExpiresAt: Long,
    purpose: String = "login",
    authState: AuthState,
    onVerifyOtp: (String) -> Unit,
    onRequestNewCode: () -> Unit,
    onNavigateBack: () -> Unit,
    onVerificationSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    // State that persists across configuration changes (screen rotation)
    var otpCode by rememberSaveable { mutableStateOf("") }
    var otpError by rememberSaveable { mutableStateOf<String?>(null) }
    var remainingAttempts by rememberSaveable { mutableStateOf(3) }
    var isExpired by rememberSaveable { mutableStateOf(false) }
    var lockoutUntil by rememberSaveable { mutableStateOf<Long?>(null) }
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val tokenStorage = remember { SecureTokenStorage(context) }

    // Ref to prevent duplicate submissions
    var isSubmitting by remember { mutableStateOf(false) }

    // Calculate OTP duration in seconds (use rememberSaveable to persist on rotation)
    val otpDurationSeconds = rememberSaveable(otpExpiresAt) {
        val currentTimeMillis = System.currentTimeMillis()
        val remainingMillis = (otpExpiresAt - currentTimeMillis).coerceAtLeast(0)
        (remainingMillis / 1000).toInt()
    }

    // Lockout countdown
    var lockoutRemainingSeconds by rememberSaveable { mutableStateOf(0) }

    // Handle lockout countdown
    LaunchedEffect(lockoutUntil) {
        if (lockoutUntil != null) {
            while (true) {
                val now = System.currentTimeMillis()
                val remaining = ((lockoutUntil!! - now) / 1000).toInt()
                if (remaining <= 0) {
                    lockoutUntil = null
                    lockoutRemainingSeconds = 0
                    remainingAttempts = 3 // Reset attempts after lockout
                    break
                }
                lockoutRemainingSeconds = remaining
                delay(1000)
            }
        }
    }

    // Handle verification success
    LaunchedEffect(authState) {
        when (authState) {
            is AuthState.Success -> {
                Log.i(TAG, "Authentication success - storing tokens")
                try {
                    // Store tokens BEFORE calling onVerificationSuccess
                    tokenStorage.storeAuthToken(authState.tokens)
                    Log.d(TAG, "Tokens stored successfully")
                    // Reset submission flag
                    isSubmitting = false
                    // Notify MainActivity that auth is complete
                    onVerificationSuccess()
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to store tokens", e)
                    otpError = "Failed to save authentication. Please try again."
                    isSubmitting = false
                }
            }
            is AuthState.Error -> {
                // Reset submission flag on error
                isSubmitting = false

                // Decrement remaining attempts
                if (remainingAttempts > 0) {
                    remainingAttempts -= 1
                }

                // Check if we hit 0 attempts - trigger lockout
                if (remainingAttempts == 0 && lockoutUntil == null) {
                    lockoutUntil = System.currentTimeMillis() + (60 * 1000) // 60 seconds lockout
                    otpError = "Too many failed attempts. Please wait 60 seconds."
                } else {
                    // Check if expired
                    if (authState.message.contains("expired", ignoreCase = true)) {
                        isExpired = true
                    }

                    otpError = authState.message
                }
            }
            is AuthState.Loading -> {
                // Mark as submitting when loading starts
                isSubmitting = true
            }
            else -> {
                // Reset submission flag for other states
                if (authState !is AuthState.Loading) {
                    isSubmitting = false
                }
            }
        }
    }

    // Auto-submit when 6 digits entered
    LaunchedEffect(otpCode) {
        if (otpCode.length == 6 && !isSubmitting && lockoutUntil == null) {
            Log.d(TAG, "Auto-submitting OTP code")
            focusManager.clearFocus()
            onVerifyOtp(otpCode)
        }
    }

    // Check if locked out
    val isLockedOut = lockoutUntil != null && System.currentTimeMillis() < lockoutUntil!!

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Enter Verification Code") },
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
            // Show loading indicator when verifying
            if (authState is AuthState.Loading) {
                AuthLoadingIndicator(message = AuthLoadingMessages.VERIFYING_OTP)
            } else {
                // Main content
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Title
                    Text(
                        text = "Verify Your Code",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Email display
                    Text(
                        text = "Code sent to $email",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Lockout warning or timer
                    if (isLockedOut) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Too Many Failed Attempts",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Please wait ${lockoutRemainingSeconds}s before trying again",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                    } else if (!isExpired) {
                        // OTP expiration timer
                        OtpExpirationTimer(
                            durationSeconds = otpDurationSeconds,
                            onExpired = { isExpired = true }
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                    }

                    // OTP input field
                    OutlinedTextField(
                        value = otpCode,
                        onValueChange = { newValue ->
                            // Only allow digits, max 6 characters
                            if (newValue.all { it.isDigit() } && newValue.length <= 6) {
                                otpCode = newValue
                                otpError = null
                            }
                        },
                        label = { Text("6-Digit Code") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                if (otpCode.length == 6 && !isLockedOut) {
                                    onVerifyOtp(otpCode)
                                }
                            }
                        ),
                        isError = otpError != null,
                        enabled = !isLockedOut && authState !is AuthState.Loading,
                        supportingText = {
                            when {
                                otpError != null -> {
                                    Text(otpError!!, color = MaterialTheme.colorScheme.error)
                                }
                                isLockedOut -> {
                                    Text(
                                        "Locked due to failed attempts",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                remainingAttempts < 3 -> {
                                    Text(
                                        "$remainingAttempts ${if (remainingAttempts == 1) "attempt" else "attempts"} remaining",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Verify button
                    Button(
                        onClick = {
                            if (!isSubmitting) {
                                Log.d(TAG, "Manual verify button clicked")
                                focusManager.clearFocus()
                                if (otpCode.length == 6) {
                                    onVerifyOtp(otpCode)
                                }
                            } else {
                                Log.d(TAG, "Verify button click ignored - submission in progress")
                            }
                        },
                        enabled = otpCode.length == 6 && !isSubmitting && !isLockedOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = if (isLockedOut) "Locked" else if (isSubmitting) "Verifying..." else "Verify",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Request new code button
                    TextButton(
                        onClick = {
                            otpCode = ""
                            otpError = null
                            isExpired = false
                            remainingAttempts = 3
                            lockoutUntil = null
                            onRequestNewCode()
                        },
                        enabled = (isExpired || remainingAttempts == 0) && !isLockedOut
                    ) {
                        Text(
                            text = if (isExpired) "Request New Code" else if (remainingAttempts == 0) "Request New Code (after lockout)" else "Request New Code (after expiration)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Help text
                    Text(
                        text = "Didn't receive the code? Check your spam folder or request a new code after it expires.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // Error banner (positioned at top)
            if (authState is AuthState.Error && !isLockedOut) {
                AuthErrorBanner(
                    message = authState.message,
                    visible = true,
                    onDismiss = { otpError = null },
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
    }
}
