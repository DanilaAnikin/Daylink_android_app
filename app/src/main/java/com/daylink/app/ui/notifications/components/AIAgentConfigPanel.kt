// ui/notifications/components/AIAgentConfigPanel.kt
package com.daylink.app.ui.notifications.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.daylink.app.domain.models.AIAgentSettings

/**
 * AI Agent Config Panel Component
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 7 - User Story 5: AI-Powered Notification Processing (T092)
 *
 * Provides UI controls for configuring AI notification processing:
 * - Toggle for AI agent enabled/disabled
 * - Multi-line text field for system prompt (max 2000 chars)
 * - Character counter showing X/2000
 * - Default prompt pre-filled
 * - Validation (not empty when enabled)
 *
 * **Default Prompt**:
 * ```
 * Summarize notification to one concise sentence while preserving key information.
 * ```
 *
 * **Usage**:
 * ```kotlin
 * AIAgentConfigPanel(
 *     aiAgentSettings = aiAgentSettings,
 *     onAIAgentEnabledChange = { enabled -> viewModel.setAIAgentEnabled(enabled) },
 *     onSystemPromptChange = { prompt -> viewModel.setSystemPrompt(prompt) }
 * )
 * ```
 *
 * @param aiAgentSettings Current AI agent settings (nullable during loading)
 * @param onAIAgentEnabledChange Callback when AI agent toggle changes
 * @param onSystemPromptChange Callback when system prompt text changes
 * @param modifier Compose Modifier
 */
@Composable
fun AIAgentConfigPanel(
    aiAgentSettings: AIAgentSettings?,
    onAIAgentEnabledChange: (Boolean) -> Unit,
    onSystemPromptChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (aiAgentSettings == null) {
        // Loading state
        CircularProgressIndicator(modifier = modifier)
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Configure AI agent to process and summarize notifications",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // AI Agent Enable Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Enable AI Agent",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Process notifications with AI to summarize and highlight key information",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Switch(
                checked = aiAgentSettings.aiAgentEnabled,
                onCheckedChange = onAIAgentEnabledChange,
                modifier = Modifier.testTag("aiAgentEnabledToggle")
            )
        }

        Divider()

        // System Prompt Editor (only when AI agent enabled)
        if (aiAgentSettings.aiAgentEnabled) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "System Prompt",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Customize how the AI agent processes your notifications",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Multi-line text field
                OutlinedTextField(
                    value = aiAgentSettings.systemPrompt,
                    onValueChange = { newValue ->
                        // Enforce max length
                        if (newValue.length <= AIAgentSettings.MAX_PROMPT_LENGTH) {
                            onSystemPromptChange(newValue)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .testTag("aiAgentSystemPromptField"),
                    label = { Text("System Prompt") },
                    placeholder = { Text(AIAgentSettings.DEFAULT_SYSTEM_PROMPT) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text
                    ),
                    maxLines = 10,
                    minLines = 5,
                    isError = aiAgentSettings.systemPrompt.isBlank() || aiAgentSettings.systemPrompt.length > AIAgentSettings.MAX_PROMPT_LENGTH
                )

                // Character counter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "${aiAgentSettings.promptLength}/${AIAgentSettings.MAX_PROMPT_LENGTH}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (aiAgentSettings.promptLength > AIAgentSettings.MAX_PROMPT_LENGTH) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.testTag("aiAgentCharacterCounter")
                    )
                }

                // Validation errors
                if (aiAgentSettings.systemPrompt.isBlank()) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "System prompt is required when AI agent is enabled",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (aiAgentSettings.systemPrompt.length > AIAgentSettings.MAX_PROMPT_LENGTH) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "System prompt cannot exceed ${AIAgentSettings.MAX_PROMPT_LENGTH} characters",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        // Info card
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "AI Processing:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "• 10-second timeout per notification\n" +
                            "• Original message preserved\n" +
                            "• Refactored message displayed in UI\n" +
                            "• Manual retry available for failures",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
