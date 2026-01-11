/**
 * AiInputBar.kt - Persistent AI Input Component
 *
 * Provides a persistent input bar for AI queries and search functionality that sits
 * above the bottom navigation bar. Features a rounded pill-shaped text field with
 * integrated voice input button.
 *
 * **Architecture Layer**: UI Component Layer
 * **Design Pattern**: Composable UI Component with Material3 Design System
 * **Key Features**:
 * - Pill-shaped text input field with rounded corners
 * - Integrated microphone button for voice input
 * - Surface elevation for visual separation
 * - Light/dark theme support
 * - Accessibility support with semantic content descriptions
 * - Search action on keyboard IME
 *
 * @since 2025-12-17
 */
package com.daylink.app.ui.components.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * Persistent AI input bar component that sits above the bottom navigation.
 *
 * Provides a search/query input field with voice input capability. The component
 * uses Material3 styling with a pill-shaped text field and subtle elevation to
 * visually separate it from the content and navigation bar.
 *
 * **Material3 Components Used**: Surface, OutlinedTextField, IconButton, Icon
 * **User Interactions**: Text input, voice button click, submit on search IME action
 * **State Management**: Stateless component, state managed by parent
 * **Accessibility**: Content descriptions for screen readers, semantic labels
 *
 * **Usage Example**:
 * ```kotlin
 * @Composable
 * fun MainScreen() {
 *     var aiQuery by remember { mutableStateOf("") }
 *     Scaffold(
 *         bottomBar = {
 *             Column {
 *                 AiInputBar(
 *                     query = aiQuery,
 *                     onQueryChange = { aiQuery = it },
 *                     onVoiceClick = { /* Handle voice input */ },
 *                     onSubmit = { /* Process query */ }
 *                 )
 *                 DaylinkBottomNav(...)
 *             }
 *         }
 *     ) { /* Content */ }
 * }
 * ```
 *
 * **Design Specifications**:
 * - Height: 56dp (Material3 touch target height)
 * - Corner radius: 24dp (pill shape)
 * - Elevation: 4dp (subtle shadow)
 * - Padding: 16dp horizontal, 8dp vertical
 * - Background: Surface color from theme
 *
 * @param query Current text in the input field
 * @param onQueryChange Callback invoked when text changes
 * @param onVoiceClick Callback invoked when microphone button is clicked
 * @param onSubmit Callback invoked when user submits (search IME action)
 * @param modifier Optional modifier for the component
 * @param placeholder Hint text shown when field is empty (default: "Ask AI or search...")
 * @param enabled True if input field should be interactive (default: true)
 */
@Composable
fun AiInputBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onVoiceClick: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Ask AI or search...",
    enabled: Boolean = true
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text(placeholder) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_input_field")
                    .semantics {
                        contentDescription = "AI query input field"
                    },
                shape = RoundedCornerShape(24.dp),
                singleLine = true,
                enabled = enabled,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = { if (query.isNotBlank()) onSubmit() }
                )
            )

            // Send button - enabled only when query is not blank
            IconButton(
                onClick = onSubmit,
                enabled = enabled && query.isNotBlank(),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("send_button")
                    .semantics {
                        contentDescription = "Send message button"
                    }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = null, // Description on button
                    tint = if (query.isNotBlank())
                        MaterialTheme.colorScheme.primary
                    else
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                )
            }

            // Voice/Mic button - always visible
            IconButton(
                onClick = onVoiceClick,
                enabled = enabled,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("voice_input_button")
                    .semantics {
                        contentDescription = "Voice input button"
                    }
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = null, // Description on button
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/**
 * Preview of AiInputBar in light theme with empty state
 */
@Preview(showBackground = true)
@Composable
private fun AiInputBarPreview() {
    MaterialTheme {
        var query by remember { mutableStateOf("") }
        AiInputBar(
            query = query,
            onQueryChange = { query = it },
            onVoiceClick = {},
            onSubmit = {}
        )
    }
}

/**
 * Preview of AiInputBar in dark theme with text
 */
@Preview(showBackground = true, name = "Dark Mode with Text")
@Composable
private fun AiInputBarPreviewDark() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        var query by remember { mutableStateOf("What's the weather today?") }
        AiInputBar(
            query = query,
            onQueryChange = { query = it },
            onVoiceClick = {},
            onSubmit = {}
        )
    }
}

/**
 * Preview of AiInputBar in disabled state
 */
@Preview(showBackground = true, name = "Disabled State")
@Composable
private fun AiInputBarPreviewDisabled() {
    MaterialTheme {
        AiInputBar(
            query = "Example query",
            onQueryChange = {},
            onVoiceClick = {},
            onSubmit = {},
            enabled = false
        )
    }
}
