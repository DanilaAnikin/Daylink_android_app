// ui/notifications/NotificationSettingsScreen.kt
package com.daylink.app.ui.notifications

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.ui.notifications.components.AIAgentConfigPanel
import com.daylink.app.ui.notifications.components.FilteringRulesEditor
import com.daylink.app.ui.notifications.components.ForwardingSettingsEditor
import com.daylink.app.ui.viewmodels.NotificationSettingsViewModel
import kotlinx.coroutines.launch

/**
 * Notification Settings Screen
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 5 - User Story 3 - Configure Notification Filtering Rules (T068)
 *
 * Provides UI for configuring notification settings:
 * - Filtering rules (User Story 3)
 * - Forwarding settings (User Story 4 - placeholder)
 * - AI agent settings (User Story 5 - placeholder)
 *
 * **Sections**:
 * 1. Filtering Rules: App/text whitelist/blacklist configuration
 * 2. Forwarding Settings: [TODO: Implement in User Story 4]
 * 3. AI Agent Settings: [TODO: Implement in User Story 5]
 *
 * **Usage**:
 * ```kotlin
 * NotificationSettingsScreen(
 *     workspaceId = currentWorkspaceId,
 *     onNavigateBack = { navController.popBackStack() }
 * )
 * ```
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(
    workspaceId: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NotificationSettingsViewModel = hiltViewModel()
) {
    val filteringRules by viewModel.filteringRules.collectAsState()
    val forwardingSettings by viewModel.forwardingSettings.collectAsState()
    val aiAgentSettings by viewModel.aiAgentSettings.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val hasUnsavedChanges by viewModel.hasUnsavedChanges.collectAsState()

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Load filtering rules, forwarding settings, and AI agent settings on first composition
    LaunchedEffect(workspaceId) {
        viewModel.loadFilteringRules(workspaceId)
        viewModel.loadForwardingSettings(workspaceId)
        viewModel.loadAIAgentSettings(workspaceId)
    }

    // Show error snackbar when error occurs
    LaunchedEffect(errorMessage) {
        errorMessage?.let { error ->
            snackbarHostState.showSnackbar(
                message = error,
                duration = SnackbarDuration.Short
            )
            viewModel.clearError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Notification Settings") },
                navigationIcon = {
                    IconButton(onClick = {
                        if (hasUnsavedChanges) {
                            // TODO: Show confirmation dialog before discarding changes
                            viewModel.discardChanges()
                        }
                        onNavigateBack()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            BottomAppBar(
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Cancel Button
                    OutlinedButton(
                        onClick = {
                            viewModel.discardChanges()
                            onNavigateBack()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cancelButton"),
                        enabled = !isSaving
                    ) {
                        Text("Cancel")
                    }

                    // Save Button
                    Button(
                        onClick = {
                            coroutineScope.launch {
                                val result = viewModel.saveChanges()
                                if (result.isSuccess) {
                                    snackbarHostState.showSnackbar(
                                        message = "Settings saved successfully",
                                        duration = SnackbarDuration.Short
                                    )
                                    onNavigateBack()
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("saveButton"),
                        enabled = hasUnsavedChanges && !isSaving
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .size(16.dp)
                                    .testTag("savingLoadingIndicator"),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(if (isSaving) "Saving..." else "Save")
                    }
                }
            }
        },
        modifier = modifier
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (filteringRules == null) {
                // Loading state
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(32.dp)
                ) {
                    // Section 1: Filtering Rules
                    SettingsSection(title = "Filtering Rules") {
                        FilteringRulesEditor(
                            filteringRules = filteringRules,
                            onFilteringEnabledChange = { enabled ->
                                viewModel.setFilteringEnabled(enabled)
                            },
                            onAddAppToWhitelist = { pkg ->
                                viewModel.addAppToWhitelist(pkg)
                            },
                            onRemoveAppFromWhitelist = { pkg ->
                                viewModel.removeAppFromWhitelist(pkg)
                            },
                            onAddAppToBlacklist = { pkg ->
                                viewModel.addAppToBlacklist(pkg)
                            },
                            onRemoveAppFromBlacklist = { pkg ->
                                viewModel.removeAppFromBlacklist(pkg)
                            },
                            onAddTextToWhitelist = { pattern ->
                                viewModel.addTextToWhitelist(pattern)
                            },
                            onRemoveTextFromWhitelist = { pattern ->
                                viewModel.removeTextFromWhitelist(pattern)
                            },
                            onAddTextToBlacklist = { pattern ->
                                viewModel.addTextToBlacklist(pattern)
                            },
                            onRemoveTextFromBlacklist = { pattern ->
                                viewModel.removeTextFromBlacklist(pattern)
                            }
                        )
                    }

                    // Section 2: Forwarding Settings
                    SettingsSection(title = "Forwarding Settings") {
                        ForwardingSettingsEditor(
                            forwardingSettings = forwardingSettings,
                            onMobileNotificationChange = { enabled ->
                                viewModel.setMobileNotificationEnabled(enabled)
                            },
                            onMobileVoiceChange = { enabled ->
                                viewModel.setMobileVoiceEnabled(enabled)
                            },
                            onBrowserChange = { enabled ->
                                viewModel.setBrowserEnabled(enabled)
                            }
                        )
                    }

                    // Section 3: AI Agent Settings (T093 - Phase 7)
                    SettingsSection(title = "AI Agent Settings") {
                        AIAgentConfigPanel(
                            aiAgentSettings = aiAgentSettings,
                            onAIAgentEnabledChange = { enabled ->
                                viewModel.setAIAgentEnabled(enabled)
                            },
                            onSystemPromptChange = { prompt ->
                                viewModel.setSystemPrompt(prompt)
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Settings section container
 */
@Composable
private fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Divider()
        content()
    }
}
