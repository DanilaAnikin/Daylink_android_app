// ui/screens/chat/components/MessageInput.kt
package com.daylink.app.ui.screens.chat.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Multi-line expandable text input for chat messages
 *
 * Provides message composition with:
 * - Multi-line text support
 * - Auto-expanding height (up to 5 lines)
 * - Send button
 * - Character count indicator (near limit)
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## Features (T035)
 * - Multi-line TextField with automatic expansion
 * - Send button (enabled when text is not empty)
 * - Placeholder text
 * - Maximum character limit (10,000 per SC-012)
 * - Warning when approaching limit (9,000+)
 *
 * ## Usage
 * ```kotlin
 * MessageInput(
 *     onSendMessage = { text ->
 *         viewModel.sendMessage(text, ...)
 *     }
 * )
 * ```
 *
 * @param onSendMessage Callback when send button clicked
 * @param snackbarHostState Optional SnackbarHostState for showing warnings (T096)
 * @param modifier Compose modifier
 */
@Composable
fun MessageInput(
    onSendMessage: (String) -> Unit,
    snackbarHostState: SnackbarHostState? = null,
    modifier: Modifier = Modifier
) {
    var text by remember { mutableStateOf("") }
    var hasShownWarning by remember { mutableStateOf(false) }
    val maxLength = 10_000 // SC-012
    val warningThreshold = 9_000 // T096: Warn at 9,000 chars
    val coroutineScope = rememberCoroutineScope()

    // T096: Show warning Snackbar when approaching character limit
    LaunchedEffect(text.length) {
        if (text.length >= warningThreshold && !hasShownWarning && snackbarHostState != null) {
            hasShownWarning = true
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    message = "Approaching maximum message length (${maxLength} characters)",
                    duration = SnackbarDuration.Short
                )
            }
        }
        // Reset warning flag if user deletes text below threshold
        if (text.length < warningThreshold) {
            hasShownWarning = false
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            // Text input field
            TextField(
                value = text,
                onValueChange = { newText ->
                    if (newText.length <= maxLength) {
                        text = newText
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                placeholder = {
                    Text(
                        text = "Type a message...",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                supportingText = {
                    // Show character count when approaching limit
                    if (text.length >= warningThreshold) {
                        Text(
                            text = "${text.length} / $maxLength",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (text.length >= maxLength) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                },
                maxLines = 5, // Allow up to 5 lines before scrolling
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Default
                ),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent
                ),
                textStyle = MaterialTheme.typography.bodyMedium
            )

            // Send button
            IconButton(
                onClick = {
                    if (text.isNotBlank()) {
                        onSendMessage(text.trim())
                        text = ""
                    }
                },
                enabled = text.isNotBlank()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send message",
                    tint = if (text.isNotBlank()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    }
                )
            }
        }
    }
}
