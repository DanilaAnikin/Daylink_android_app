package com.daylink.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * ServerUrlInputField - URL input field with real-time validation feedback
 *
 * Part of Server Configuration (Feature 009) implementing URL validation with visual
 * feedback for backend and frontend server URLs. Provides immediate validation feedback
 * with color-coded icons and error messages following Material3 design patterns.
 *
 * **Architecture Layer**: UI Layer - Jetpack Compose Components
 * **Design System**: Material3 OutlinedTextField with validation states
 * **Accessibility**: WCAG 2.1 AA compliant with semantic labels and error descriptions
 *
 * **Key Features**:
 * - Real-time URL format validation (debounced 300ms in parent ViewModel)
 * - Three visual states: neutral, valid (green checkmark), error (red X + message)
 * - Format validation: HTTP/HTTPS protocols, no localhost blocking in validation layer
 * - Trailing icons: Error (red) for invalid, Check (green #10B981) for valid
 * - Supporting text shows validation error messages below field
 * - Single-line input with full-width responsive layout
 * - Test tags for UI automation ("server_url_input_$label", "server_url_error")
 * - Semantic content descriptions for accessibility tools
 *
 * **Validation Rules** (FR-001, FR-002):
 * - Must start with http:// or https://
 * - Must contain valid domain or IP address
 * - Localhost validation occurs in connectivity test, not input validation
 *
 * @since 2025-01-12 (Feature 009 - Server Configuration)
 * @see com.daylink.app.ui.screens.ServerConfigScreen
 * @see TestConnectionButton
 */

/**
 * Renders a URL input field with validation feedback
 *
 * Displays a Material3 OutlinedTextField that validates server URLs in real-time
 * and provides visual feedback through trailing icons and error messages. Handles
 * both backend API and frontend WebView URL configurations.
 *
 * **Material3 Components Used**: OutlinedTextField, Icon, Text
 * **User Interactions**: Text input with live validation feedback
 * **State Management**: Stateless component, validation state from parent
 * **Accessibility**: Label, placeholder, content description, error announcement
 *
 * **Usage Example**:
 * ```kotlin
 * @Composable
 * fun ServerConfigForm() {
 *     var backendUrl by remember { mutableStateOf("") }
 *     val (isValid, errorMessage) = validateUrl(backendUrl)
 *
 *     ServerUrlInputField(
 *         value = backendUrl,
 *         onValueChange = { backendUrl = it },
 *         label = "Backend URL",
 *         placeholder = "https://api.example.com",
 *         isValid = isValid,
 *         error = errorMessage
 *     )
 * }
 * ```
 *
 * @param value Current URL input value
 * @param onValueChange Callback when text changes (triggers validation in parent)
 * @param label Field label text (e.g., "Backend URL", "Frontend URL")
 * @param error Optional validation error message (shows red icon + supporting text)
 * @param isValid True if URL passes validation (shows green checkmark)
 * @param modifier Optional Modifier for customization
 * @param placeholder Hint text shown when field empty (default: empty)
 * @param enabled True if field should be interactive (default: true)
 */
@Composable
fun ServerUrlInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String? = null,
    isValid: Boolean = false,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    enabled: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        modifier = modifier
            .fillMaxWidth()
            .testTag("server_url_input_$label")
            .semantics {
                contentDescription = "$label input field"
            },
        enabled = enabled,
        singleLine = true,
        isError = error != null,
        supportingText = if (error != null) {
            {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("server_url_error")
                )
            }
        } else null,
        trailingIcon = {
            when {
                error != null -> {
                    Icon(
                        imageVector = Icons.Default.Error,
                        contentDescription = "Invalid URL",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("error_icon")
                    )
                }
                isValid && value.isNotBlank() -> {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Valid URL",
                        tint = Color(0xFF10B981), // green-500
                        modifier = Modifier.testTag("valid_icon")
                    )
                }
            }
        }
    )
}
