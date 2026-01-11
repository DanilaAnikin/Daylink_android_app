package com.daylink.app.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * TestConnectionButton - Server connectivity test button component
 *
 * Part of Server Configuration (Feature 009) implementing real-time connectivity testing
 * for backend and frontend URLs. Provides visual feedback during 5-second timeout tests
 * with loading indicator and dynamic text updates.
 *
 * **Architecture Layer**: UI Layer - Jetpack Compose Components
 * **Design System**: Material3 Button with loading state animations
 * **Accessibility**: WCAG 2.1 AA compliant with semantic content descriptions
 *
 * **Key Features**:
 * - Three button states: enabled, disabled, loading
 * - Loading state with CircularProgressIndicator (20.dp, 2.dp stroke)
 * - Dynamic button text: "Test Connection" → "Testing..."
 * - Automatic disable during connectivity tests (prevents double-tap)
 * - Sync icon (Icons.Default.Sync) in enabled state
 * - Test tag support for UI testing ("test_connection_button", "loading_indicator")
 * - Semantic content descriptions for accessibility tools
 *
 * **Performance**: <3s UI response per NFR-003, 5s network timeout per FR-004
 *
 * @since 2025-01-12 (Feature 009 - Server Configuration)
 * @see com.daylink.app.ui.screens.ServerConfigScreen
 */

/**
 * Renders a button for testing server connectivity
 *
 * Displays a Material3 primary button that triggers connectivity tests for configured
 * server URLs. Shows loading indicator during test execution and dynamically updates
 * accessibility descriptions based on current state.
 *
 * **Material3 Components Used**: Button, Icon, Text, CircularProgressIndicator, Spacer
 * **User Interactions**: onClick triggers connectivity test (disabled during loading)
 * **State Management**: Stateless component, state controlled by parent ServerConfigScreen
 * **Accessibility**: Dynamic contentDescription updates for screen readers
 *
 * **Usage Example**:
 * ```kotlin
 * @Composable
 * fun ServerConfigScreen() {
 *     var isTestingConnection by remember { mutableStateOf(false) }
 *     val isUrlValid = backendUrl.isNotBlank() && frontendUrl.isNotBlank()
 *
 *     TestConnectionButton(
 *         onClick = {
 *             isTestingConnection = true
 *             viewModel.testConnection(backendUrl, frontendUrl) { result ->
 *                 isTestingConnection = false
 *                 showTestResult(result)
 *             }
 *         },
 *         isLoading = isTestingConnection,
 *         enabled = isUrlValid
 *     )
 * }
 * ```
 *
 * @param onClick Callback invoked when button clicked (not called if disabled or loading)
 * @param isLoading True when connectivity test in progress (shows CircularProgressIndicator)
 * @param enabled True if button should be interactive (false for invalid URLs)
 * @param modifier Optional Modifier for customization
 */
@Composable
fun TestConnectionButton(
    onClick: () -> Unit,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        modifier = modifier
            .testTag("test_connection_button")
            .semantics {
                contentDescription = if (isLoading) {
                    "Testing connection..."
                } else {
                    "Test connection"
                }
            }
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(20.dp)
                    .testTag("loading_indicator"),
                strokeWidth = 2.dp,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onPrimary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Testing...")
        } else {
            Icon(
                imageVector = Icons.Default.Sync,
                contentDescription = "Test connection icon",
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Test Connection")
        }
    }
}
