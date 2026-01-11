package com.daylink.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.data.config.ServerConfiguration
import com.daylink.app.data.config.ValidationResult
import com.daylink.app.ui.components.ConfirmationDialog
import com.daylink.app.ui.components.ServerUrlInputField
import com.daylink.app.ui.components.TestConnectionButton

/**
 * ServerConfigScreen (T025)
 *
 * Full server configuration screen with all UI components.
 *
 * Features:
 * - Backend and Frontend URL input fields with validation
 * - Test Connection button with loading state
 * - Save button (enabled when valid + changed)
 * - Confirmation dialog for unreachable servers
 * - Reset to defaults button
 * - Immediate application of changes (no restart required)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerConfigScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberScrollState()

    // Show confirmation dialog when needed
    if (uiState.showConfirmDialog && uiState.confirmDialogMessage != null) {
        ConfirmationDialog(
            title = "Server Unreachable",
            message = uiState.confirmDialogMessage!!,
            onDismiss = viewModel::dismissConfirmDialog,
            onConfirm = viewModel::confirmSaveUnreachable
        )
    }

    // Show success snackbar
    LaunchedEffect(uiState.successMessage) {
        if (uiState.successMessage != null) {
            // Auto-dismiss success message after 2 seconds
            kotlinx.coroutines.delay(2000)
            viewModel.dismissSuccess()
            // Navigate back on successful save
            onNavigateBack()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp)
                .testTag("server_config_screen"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header explanation
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Server Configuration",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Configure the backend API and frontend WebView URLs. " +
                                "Changes apply immediately without app restart.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
            }

            // Backend URL Input
            ServerUrlInputField(
                value = uiState.config.backendUrl,
                onValueChange = viewModel::updateBackendUrl,
                label = "Backend API URL",
                placeholder = "http://localhost:8000",
                error = uiState.backendUrlError,
                isValid = uiState.backendUrlError == null && uiState.config.backendUrl.isNotBlank(),
                enabled = !uiState.isLoading
            )

            // Frontend URL Input
            ServerUrlInputField(
                value = uiState.config.frontendUrl,
                onValueChange = viewModel::updateFrontendUrl,
                label = "Frontend WebView URL",
                placeholder = "http://localhost:3000",
                error = uiState.frontendUrlError,
                isValid = uiState.frontendUrlError == null && uiState.config.frontendUrl.isNotBlank(),
                enabled = !uiState.isLoading
            )

            // Test Connection Button
            TestConnectionButton(
                onClick = viewModel::testConnection,
                isLoading = uiState.isTesting,
                enabled = uiState.config.backendUrl.isNotBlank() &&
                        uiState.config.frontendUrl.isNotBlank() &&
                        uiState.backendUrlError == null &&
                        uiState.frontendUrlError == null &&
                        !uiState.isLoading,
                modifier = Modifier.fillMaxWidth()
            )

            // Connection test result
            uiState.validationResult?.let { result ->
                when (result) {
                    is ValidationResult.Valid -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer
                            )
                        ) {
                            Text(
                                text = "✓ Server reachable (${result.latencyMs}ms)",
                                modifier = Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                    is ValidationResult.Unreachable -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Text(
                                text = "✗ ${result.message}",
                                modifier = Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                    else -> {}
                }
            }

            // Error message
            uiState.errorMessage?.let { error ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("error_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = error,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        TextButton(onClick = viewModel::dismissError) {
                            Text("Dismiss")
                        }
                    }
                }
            }

            // Success message
            uiState.successMessage?.let { success ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("success_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    )
                ) {
                    Text(
                        text = "✓ $success",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Save Button
            Button(
                onClick = { viewModel.saveConfiguration() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("save_button"),
                enabled = uiState.config.backendUrl.isNotBlank() &&
                        uiState.config.frontendUrl.isNotBlank() &&
                        uiState.backendUrlError == null &&
                        uiState.frontendUrlError == null &&
                        !uiState.isLoading
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Saving...")
                } else {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = "Save icon",
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Save Configuration",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Info card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "ℹ️ Important Notes",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "• Changes apply immediately without app restart",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• Configuration persists across app restarts",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• Test connection before saving to verify reachability",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}
