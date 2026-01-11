// ui/notifications/components/AIChatInput.kt
package com.danila.voiceassistant.ui.notifications.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * AI chat input component with text field and send button
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 8 - User Story 6: Adjust Rules via AI Chat (T106)
 *
 * **Components**:
 * - Text field for command input
 * - Send button (enabled when text not empty and not loading)
 * - Loading indicator (shown when processing command)
 *
 * **UI Design**:
 * - Row layout with text field + send button
 * - Send button shows loading spinner when processing
 * - Text field expands to fill available width
 * - Placeholder text guides user input
 *
 * **Test Tags**:
 * - ai_chat_input: Text field
 * - ai_chat_send_button: Send button
 * - ai_chat_loading: Loading indicator
 *
 * @param value Current input text
 * @param onValueChange Callback when input text changes
 * @param onSend Callback when send button clicked
 * @param isLoading True if command is being processed
 * @param placeholder Placeholder text for input field
 * @param modifier Modifier for customization
 */
@Composable
fun AIChatInput(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    isLoading: Boolean,
    placeholder: String = "Ask me to adjust your settings...",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        // Text input field
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .testTag("ai_chat_input"),
            placeholder = {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            enabled = !isLoading,
            singleLine = false,
            maxLines = 4,
            textStyle = MaterialTheme.typography.bodyMedium,
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            )
        )

        // Send button or loading indicator
        if (isLoading) {
            // Loading indicator
            CircularProgressIndicator(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .testTag("ai_chat_loading"),
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            // Send button
            IconButton(
                onClick = onSend,
                enabled = value.trim().isNotEmpty() && !isLoading,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .testTag("ai_chat_send_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = "Send command",
                    tint = if (value.trim().isNotEmpty()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    }
                )
            }
        }
    }
}
