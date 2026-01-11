package com.daylink.app.ui.screens.auth

import android.app.Activity
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import com.daylink.app.ui.theme.CoralPrimary
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daylink.app.ui.theme.AppTheme
import com.daylink.app.settings.AppSettings
import com.daylink.app.R
import kotlinx.coroutines.launch

/**
 * OidcLoginScreen - Modern login screen with OAuth 2.0/OIDC authentication
 *
 * Purpose: Provides single-button login experience using Chrome Custom Tabs for OIDC authentication.
 * Implements User Story 1: First-Time Authentication with Password Manager integration.
 *
 * Features:
 * - Single "Sign in with Daylink" button (launches Chrome Custom Tabs)
 * - Modern Material Design 3 UI with Daylink branding
 * - Loading states during authentication flow
 * - Error handling with user-friendly messages
 * - Password manager integration via Chrome Custom Tabs
 *
 * Authentication Flow:
 * 1. User taps "Sign in with Daylink" button
 * 2. OidcAuthManager prepares authorization request with PKCE
 * 3. Chrome Custom Tabs launches with auth service login page
 * 4. User authenticates (password manager suggests credentials)
 * 5. Auth service redirects to callback URI (deep link)
 * 6. OidcCallbackActivity handles callback and exchanges code for tokens
 * 7. App navigates to MainActivity (authenticated)
 *
 * Performance: Chrome Custom Tabs launch < 500ms (SC-002)
 *
 * Feature: 029-android-oidc-authentication (User Story 1)
 * Reference: specs/029-android-oidc-authentication/spec.md
 *
 * @param onLoginSuccess Callback invoked after successful authentication
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OidcLoginScreen(
    onLoginSuccess: () -> Unit,
    viewModel: OidcLoginViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity

    // Get current theme color
    val currentColor = AppSettings.getMainColor(context)

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val serverHistory by viewModel.serverHistory.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    // State for custom instance URL
    var instanceUrl by remember { mutableStateOf("") }

    // State for dropdown expansion
    var historyDropdownExpanded by remember { mutableStateOf(false) }

    // Check for migration on first composition (Phase 5 - User Story 3)
    LaunchedEffect(Unit) {
        viewModel.checkForMigration(context)
    }

    // Navigate to main screen when authentication succeeds
    LaunchedEffect(uiState.isAuthenticated) {
        if (uiState.isAuthenticated) {
            onLoginSuccess()
        }
    }

    // Show migration message if needed (Phase 5 - User Story 3)
    if (uiState.showMigrationMessage) {
        MigrationMessageScreen(
            onContinue = {
                if (activity != null) {
                    viewModel.continueMigration(context, activity)
                }
            }
        )
        return
    }

    AppTheme(userMainColor = Color(currentColor)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF000000))  // Pure black background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Logo at the top
                Image(
                    painter = painterResource(id = R.mipmap.ic_launcher_adaptive_fore),
                    contentDescription = "Daylink Logo",
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Fit
                )

                Spacer(modifier = Modifier.height(16.dp))

                // App name in Daylink Orange
                Text(
                    text = "Daylink",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = CoralPrimary
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Tagline
                Text(
                    text = "Voice Assistant",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.7f)
                )

                Spacer(modifier = Modifier.height(48.dp))

                // Card containing login form
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    tonalElevation = 8.dp,
                    color = Color(0xFF1A1A1A)  // Very dark gray card
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Welcome Back - Large headline
                        Text(
                            text = "Welcome Back",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Subtitle
                        Text(
                            text = "Sign in to your Daylink workspace",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.6f)
                        )

                        Spacer(modifier = Modifier.height(32.dp))

                        // Server URL input with history dropdown
                        ExposedDropdownMenuBox(
                            expanded = historyDropdownExpanded,
                            onExpandedChange = { historyDropdownExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = instanceUrl,
                                onValueChange = { instanceUrl = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryEditable),
                                label = { Text("Server Address") },
                                placeholder = { Text("company.daylink.ai") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Cloud,
                                        contentDescription = null,
                                        tint = if (uiState.urlValidationError != null)
                                            MaterialTheme.colorScheme.error
                                        else
                                            Color.White.copy(alpha = 0.6f)
                                    )
                                },
                                trailingIcon = {
                                    if (serverHistory.isNotEmpty()) {
                                        ExposedDropdownMenuDefaults.TrailingIcon(
                                            expanded = historyDropdownExpanded
                                        )
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri
                                ),
                                isError = uiState.urlValidationError != null,
                                shape = RoundedCornerShape(8.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CoralPrimary,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                                    focusedLabelColor = CoralPrimary,
                                    unfocusedLabelColor = Color.White.copy(alpha = 0.6f),
                                    cursorColor = CoralPrimary,
                                    focusedLeadingIconColor = CoralPrimary,
                                    unfocusedLeadingIconColor = Color.White.copy(alpha = 0.6f),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedPlaceholderColor = Color.White.copy(alpha = 0.4f),
                                    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.4f),
                                    focusedTrailingIconColor = CoralPrimary,
                                    unfocusedTrailingIconColor = Color.White.copy(alpha = 0.6f)
                                )
                            )

                            // Dropdown menu for history
                            if (serverHistory.isNotEmpty()) {
                                ExposedDropdownMenu(
                                    expanded = historyDropdownExpanded,
                                    onDismissRequest = { historyDropdownExpanded = false }
                                ) {
                                    serverHistory.forEach { url ->
                                        DropdownMenuItem(
                                            text = {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        Icons.Default.History,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp),
                                                        tint = CoralPrimary.copy(alpha = 0.7f)
                                                    )
                                                    Spacer(modifier = Modifier.width(12.dp))
                                                    Text(
                                                        url,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = Color.White
                                                    )
                                                }
                                            },
                                            onClick = {
                                                instanceUrl = url
                                                historyDropdownExpanded = false
                                            },
                                            contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                                        )
                                    }
                                }
                            }
                        }

                        // URL validation error
                        AnimatedVisibility(
                            visible = uiState.urlValidationError != null,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Error,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = uiState.urlValidationError ?: "",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        // Error Message
                        AnimatedVisibility(
                            visible = uiState.error != null,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Error,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = uiState.error ?: "",
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }

                        // Discovery loading indicator
                        AnimatedVisibility(
                            visible = uiState.isDiscoveringInstance,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = CoralPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Discovering instance...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.6f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(if (uiState.error != null || uiState.isDiscoveringInstance) 16.dp else 0.dp))

                        // Sign in button - Daylink Orange, full width
                        Button(
                            onClick = {
                                if (activity != null) {
                                    android.util.Log.d("DAYLINK_DEBUG", "=== OidcLoginScreen - Sign In Button Clicked ===")
                                    android.util.Log.d("DAYLINK_DEBUG", "instanceUrl text field value: '$instanceUrl'")
                                    android.util.Log.d("DAYLINK_DEBUG", "instanceUrl.ifBlank { null }: '${instanceUrl.ifBlank { null }}'")
                                    android.util.Log.d("DAYLINK_DEBUG", "About to call viewModel.startOidcLogin with customInstanceUrl='${instanceUrl.ifBlank { null }}'")

                                    coroutineScope.launch {
                                        viewModel.startOidcLogin(
                                            activity = activity,
                                            customInstanceUrl = instanceUrl.ifBlank { null }
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            enabled = !uiState.isLoading && !uiState.isDiscoveringInstance,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CoralPrimary,
                                contentColor = Color.White,
                                disabledContainerColor = CoralPrimary.copy(alpha = 0.5f),
                                disabledContentColor = Color.White.copy(alpha = 0.7f)
                            ),
                            elevation = ButtonDefaults.buttonElevation(
                                defaultElevation = 2.dp,
                                pressedElevation = 4.dp,
                                disabledElevation = 0.dp
                            )
                        ) {
                            if (uiState.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    "Opening sign in...",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else {
                                Icon(
                                    Icons.Default.Login,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "Sign in with Daylink",
                                    style = MaterialTheme.typography.titleMedium,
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
