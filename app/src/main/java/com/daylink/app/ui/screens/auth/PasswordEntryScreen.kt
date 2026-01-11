package com.daylink.app.ui.screens.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.daylink.app.ui.components.auth.AuthErrorBanner
import com.daylink.app.ui.components.auth.AuthLoadingIndicator
import com.daylink.app.ui.components.auth.AuthLoadingMessages

/**
 * PasswordEntryScreen - T034
 *
 * Screen for password entry with show/hide toggle and validation.
 * Used for password_only and password_then_otp authentication methods.
 *
 * Features:
 * - Password input with masked/visible toggle
 * - Remember Me checkbox for extended session (730 days)
 * - Back navigation to email entry
 * - Failed attempt counter (shows after 1st failure)
 * - Account lockout warning (after 5 failed attempts)
 * - Loading indicator during validation
 *
 * API Integration:
 * - POST /otp/login with email + password + remember_me
 * - Handles 401 (invalid), 423 (locked) responses
 *
 * @param email User's email (passed from EmailEntryScreen)
 * @param authState Current authentication state from ViewModel
 * @param onPasswordSubmit Callback when password is submitted
 * @param onNavigateBack Navigate back to email entry
 * @param onNavigateToOtpRequest Navigate to OTP request (if 2FA required)
 * @param onNavigateToEmailVerification Navigate to email verification
 * @param onLoginSuccess Callback when login succeeds (navigate to dashboard)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordEntryScreen(
    email: String,
    authState: AuthState,
    onPasswordSubmit: (password: String, rememberMe: Boolean) -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToOtpRequest: () -> Unit,
    onNavigateToEmailVerification: () -> Unit,
    onLoginSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var rememberMe by remember { mutableStateOf(false) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current

    // Handle navigation based on auth state
    LaunchedEffect(authState) {
        when (authState) {
            is AuthState.Success -> {
                onLoginSuccess()
            }
            is AuthState.OtpRequested -> {
                onNavigateToOtpRequest()
            }
            is AuthState.EmailVerificationRequired -> {
                onNavigateToEmailVerification()
            }
            else -> {} // No navigation needed
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Enter Password") },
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
            // Show loading indicator when validating
            if (authState is AuthState.Loading) {
                AuthLoadingIndicator(message = AuthLoadingMessages.VALIDATING_CREDENTIALS)
            } else {
                // Main content
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Email display
                    Text(
                        text = email,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Enter your password to continue",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(32.dp))

                    // Password input field
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            passwordError = null
                        },
                        label = { Text("Password") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Password icon"
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) 
                                        Icons.Default.Visibility 
                                    else 
                                        Icons.Default.VisibilityOff,
                                    contentDescription = if (passwordVisible) 
                                        "Hide password" 
                                    else 
                                        "Show password"
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) 
                            VisualTransformation.None 
                        else 
                            PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                handlePasswordSubmit(
                                    password = password,
                                    rememberMe = rememberMe,
                                    onPasswordError = { passwordError = it },
                                    onSubmit = { onPasswordSubmit(password, rememberMe) }
                                )
                            }
                        ),
                        isError = passwordError != null,
                        supportingText = passwordError?.let {
                            { Text(it, color = MaterialTheme.colorScheme.error) }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Remember Me checkbox
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = rememberMe,
                            onCheckedChange = { rememberMe = it }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Remember me (730 days)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Login button
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            handlePasswordSubmit(
                                password = password,
                                rememberMe = rememberMe,
                                onPasswordError = { passwordError = it },
                                onSubmit = { onPasswordSubmit(password, rememberMe) }
                            )
                        },
                        enabled = password.isNotBlank() && authState !is AuthState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Login", style = MaterialTheme.typography.bodyLarge)
                    }

                    // Show failed attempts warning if applicable
                    if (authState is AuthState.Error && authState.message.contains("attempts", ignoreCase = true)) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = authState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Error banner (positioned at top)
            if (authState is AuthState.Error) {
                AuthErrorBanner(
                    message = authState.message,
                    visible = true,
                    onDismiss = null,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
    }
}

/**
 * Handle password submission with validation
 */
private fun handlePasswordSubmit(
    password: String,
    rememberMe: Boolean,
    onPasswordError: (String) -> Unit,
    onSubmit: () -> Unit
) {
    // Validate password
    if (password.isBlank()) {
        onPasswordError("Password is required")
        return
    }

    if (password.length < 6) {
        onPasswordError("Password must be at least 6 characters")
        return
    }

    // Submit valid password
    onSubmit()
}
