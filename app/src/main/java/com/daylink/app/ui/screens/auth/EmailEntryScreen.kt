package com.daylink.app.ui.screens.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
// AuthState is defined in AuthViewModel.kt in this same package
import com.daylink.app.ui.components.auth.AuthErrorBanner
import com.daylink.app.ui.components.auth.AuthLoadingIndicator
import com.daylink.app.ui.components.auth.AuthLoadingMessages
import kotlinx.coroutines.launch

/**
 * EmailEntryScreen - T033 + Feature 016 Backend URL Configuration
 *
 * Initial authentication screen where user enters their email address.
 * Checks user's auth configuration (password_only, otp_only, etc) and navigates accordingly.
 *
 * Features:
 * - Backend URL configuration before authentication (Feature 016)
 * - Email input with validation
 * - Checks auth config via POST /otp/check-auth-config
 * - Navigates to appropriate screen based on authentication_method
 * - Loading indicator during API call
 * - Error banner for network/validation errors
 *
 * Navigation Flow:
 * - password_only → PasswordEntryScreen
 * - otp_only → OtpRequestScreen
 * - password_or_otp → MethodChoiceScreen
 * - password_then_otp → PasswordEntryScreen (then OTP)
 *
 * @param authState Current authentication state from ViewModel
 * @param authViewModel ViewModel for accessing backend URL state and methods (Feature 016)
 * @param onEmailSubmit Callback when email is submitted (triggers auth config check)
 * @param onNavigateToPassword Navigate to password entry screen
 * @param onNavigateToOtpRequest Navigate to OTP request screen
 * @param onNavigateToMethodChoice Navigate to method choice screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmailEntryScreen(
    authState: AuthState,
    authViewModel: AuthViewModel,
    onEmailSubmit: (String) -> Unit,
    onNavigateToPassword: () -> Unit,
    onNavigateToOtpRequest: () -> Unit,
    onNavigateToMethodChoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    var email by remember { mutableStateOf("") }
    var emailError by remember { mutableStateOf<String?>(null) }
    var serverIp by remember { mutableStateOf("") }
    var showPendingMessagesDialog by remember { mutableStateOf(false) }
    var pendingMessageCount by remember { mutableStateOf(0) }
    var showUnreachableConfirmDialog by remember { mutableStateOf(false) } // T028
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // T012: Load saved server IP on screen mount
    LaunchedEffect(Unit) {
        val serverConfigRepo = com.daylink.app.repository.ServerConfigRepository(
            context = context,
            connectivityTester = com.daylink.app.network.ConnectivityTester(
                okHttpClient = okhttp3.OkHttpClient.Builder()
                    .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                    .build()
            )
        )

        val currentConfig = serverConfigRepo.getCurrentConfiguration().getOrNull()
        serverIp = currentConfig?.serverIp
            ?: com.daylink.app.data.config.ServerConfiguration.DEFAULT_SERVER_IP

        // Trigger initial validation
        authViewModel.validateServerIp(serverIp)
    }

    // Observe backend URL validation state
    val backendUrlState by authViewModel.backendUrlState.collectAsState()

    // Handle navigation based on auth state
    LaunchedEffect(authState) {
        when (authState) {
            is AuthState.EmailEntered -> {
                // Backend returns lowercase with underscores: "password_only", "otp_only", etc.
                val authMethod = authState.config.authenticationMethod?.lowercase()
                when (authMethod) {
                    "password_only", "password_then_otp" -> {
                        android.util.Log.d("EmailEntryScreen", "Navigating to password entry for method: ${authState.config.authenticationMethod}")
                        onNavigateToPassword()
                    }
                    "otp_only" -> {
                        android.util.Log.d("EmailEntryScreen", "Navigating to OTP request for method: ${authState.config.authenticationMethod}")
                        onNavigateToOtpRequest()
                    }
                    "password_or_otp" -> {
                        android.util.Log.d("EmailEntryScreen", "Navigating to method choice for method: ${authState.config.authenticationMethod}")
                        onNavigateToMethodChoice()
                    }
                    null -> {
                        android.util.Log.e("EmailEntryScreen", "Authentication method is null! Backend returned invalid config.")
                    }
                    else -> {
                        android.util.Log.w("EmailEntryScreen", "Unknown authentication method: ${authState.config.authenticationMethod}")
                    }
                }
            }
            is AuthState.OidcAuthenticationRequired -> {
                // T005: OIDC authentication required - launch Chrome Custom Tabs (Feature 029)
                android.util.Log.d("EmailEntryScreen", "OIDC authentication required for email: ${authState.email}")

                // Get Activity context to launch Chrome Custom Tabs
                val activity = context as? android.app.Activity
                if (activity != null) {
                    android.util.Log.d("EmailEntryScreen", "Launching OIDC authentication flow")
                    authViewModel.startOidcAuthentication(activity)
                } else {
                    android.util.Log.e("EmailEntryScreen", "Cannot launch OIDC: context is not an Activity")
                }
            }
            else -> {} // No navigation needed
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
            // Show loading indicator when checking config
            if (authState is AuthState.Loading) {
                AuthLoadingIndicator(message = AuthLoadingMessages.CHECKING_CONFIG)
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
                        text = "Welcome Back",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Subtitle
                    Text(
                        text = "Enter your email to continue",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(32.dp))

                    // Server IP Address input field
                    OutlinedTextField(
                        value = serverIp,
                        onValueChange = { newIp ->
                            serverIp = newIp
                            // Real-time validation on IP changes
                            authViewModel.validateServerIp(newIp)
                        },
                        label = { Text("Your Server Address") },
                        placeholder = { Text("company.daylink.ai") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Server IP icon"
                            )
                        },
                        isError = backendUrlState is BackendUrlState.InvalidFormat,
                        supportingText = {
                            when (val state = backendUrlState) {
                                is BackendUrlState.InvalidFormat -> {
                                    Text(
                                        text = state.reason,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                is BackendUrlState.Valid -> {
                                    Text(
                                        text = "✓ Valid IP address",
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                else -> null
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Next
                        )
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Test Connection button
                    Button(
                        onClick = {
                            authViewModel.testServerIp(serverIp)
                        },
                        enabled = backendUrlState is BackendUrlState.Valid &&
                                  backendUrlState !is BackendUrlState.Testing,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        when (val state = backendUrlState) {
                            is BackendUrlState.Testing -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Testing...")
                            }
                            is BackendUrlState.Reachable -> {
                                Text("✓ Server reachable (${state.latencyMs}ms)")
                            }
                            is BackendUrlState.Unreachable -> {
                                Text("⚠ Server unreachable - Test again")
                            }
                            else -> {
                                Text("Test Connection")
                            }
                        }
                    }

                    // T024: Display connectivity test results
                    when (val state = backendUrlState) {
                        is BackendUrlState.Unreachable -> {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = state.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        else -> {}
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Email input field
                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            emailError = null // Clear error on input
                        },
                        label = { Text("Email") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Email,
                                contentDescription = "Email icon"
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = {
                                focusManager.clearFocus()
                                handleEmailSubmit(
                                    email = email,
                                    onEmailError = { emailError = it },
                                    onSubmit = { onEmailSubmit(email) }
                                )
                            }
                        ),
                        isError = emailError != null,
                        supportingText = emailError?.let {
                            { Text(it, color = MaterialTheme.colorScheme.error) }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Continue button (T024: Updated to handle Testing state and Unreachable confirmation)
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            handleEmailSubmit(
                                email = email,
                                onEmailError = { emailError = it },
                                onSubmit = {
                                    // T028: Check if backend URL is unreachable
                                    if (backendUrlState is BackendUrlState.Unreachable) {
                                        // Show unreachable confirmation dialog
                                        showUnreachableConfirmDialog = true
                                    } else {
                                        // T018: Check for pending messages before saving server IP
                                        coroutineScope.launch {
                                            // CRITICAL: Save server IP FIRST before checking auth config
                                            // This ensures OIDC flow uses the correct IP from configuration
                                            val saveSuccess = authViewModel.saveServerIp(serverIp)
                                            if (!saveSuccess) {
                                                emailError = "Failed to save server IP. Please try again."
                                                return@launch
                                            }

                                            // Query pending message count
                                            pendingMessageCount = authViewModel.getPendingMessageCount()

                                            if (pendingMessageCount > 0) {
                                                // Show confirmation dialog if pending messages exist
                                                showPendingMessagesDialog = true
                                            } else {
                                                // No pending messages - proceed with email submission
                                                onEmailSubmit(email)
                                            }
                                        }
                                    }
                                }
                            )
                        },
                        // T024: Disable during connectivity test
                        enabled = email.isNotBlank() &&
                                  authState !is AuthState.Loading &&
                                  (backendUrlState is BackendUrlState.Valid ||
                                   backendUrlState is BackendUrlState.Reachable ||
                                   backendUrlState is BackendUrlState.Unreachable) &&
                                  backendUrlState !is BackendUrlState.Testing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Continue", style = MaterialTheme.typography.bodyLarge)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Privacy note
                    Text(
                        text = "By continuing, you agree to our Terms of Service and Privacy Policy",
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
                    onDismiss = null, // No dismiss - user must retry
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
    }

    // T018: Pending messages confirmation dialog (Feature 016 - User Story 2)
    if (showPendingMessagesDialog) {
        AlertDialog(
            onDismissRequest = {
                // Dismiss dialog without proceeding
                showPendingMessagesDialog = false
            },
            icon = {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Warning icon"
                )
            },
            title = {
                Text(
                    text = "Pending Messages Warning",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = "You have $pendingMessageCount pending message${if (pendingMessageCount > 1) "s" else ""}. " +
                           "Changing servers will delete these messages. Continue?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        // User confirmed - proceed with email submission
                        // Note: Server IP already saved before showing this dialog
                        showPendingMessagesDialog = false
                        onEmailSubmit(email)
                    }
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        // User canceled - keep old URL
                        showPendingMessagesDialog = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // T028: Unreachable URL confirmation dialog (Feature 016 - User Story 3)
    if (showUnreachableConfirmDialog) {
        AlertDialog(
            onDismissRequest = {
                // Dismiss dialog without proceeding
                showUnreachableConfirmDialog = false
            },
            icon = {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Warning icon"
                )
            },
            title = {
                Text(
                    text = "Server Unreachable",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                val reason = (backendUrlState as? BackendUrlState.Unreachable)?.reason
                    ?: "Server could not be reached"
                Text(
                    text = "$reason. Continue anyway?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        // User confirmed - proceed despite unreachable server
                        showUnreachableConfirmDialog = false
                        coroutineScope.launch {
                            // CRITICAL: Save server IP FIRST before checking auth config
                            val saveSuccess = authViewModel.saveServerIp(serverIp)
                            if (!saveSuccess) {
                                emailError = "Failed to save server IP. Please try again."
                                return@launch
                            }

                            // Check for pending messages after saving IP
                            pendingMessageCount = authViewModel.getPendingMessageCount()

                            if (pendingMessageCount > 0) {
                                // Show pending messages dialog after unreachable confirmation
                                showPendingMessagesDialog = true
                            } else {
                                // No pending messages - proceed with email submission
                                onEmailSubmit(email)
                            }
                        }
                    }
                ) {
                    Text("Continue Anyway")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        // User canceled - stay on login screen
                        showUnreachableConfirmDialog = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Handle email submission with validation
 */
private fun handleEmailSubmit(
    email: String,
    onEmailError: (String) -> Unit,
    onSubmit: () -> Unit
) {
    // Validate email format
    if (email.isBlank()) {
        onEmailError("Email is required")
        return
    }

    if (!isValidEmail(email)) {
        onEmailError("Invalid email format")
        return
    }

    // Submit valid email
    onSubmit()
}

/**
 * Email validation regex
 */
private fun isValidEmail(email: String): Boolean {
    return android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()
}
