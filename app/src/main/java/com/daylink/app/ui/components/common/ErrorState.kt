/**
 * ErrorState.kt - Error Display Components
 *
 * Part of Android Native Refactoring (Feature 017) implementing error state UIs.
 * Provides full-screen and compact error displays with retry functionality for
 * handling network failures, server errors, and other recoverable error conditions.
 *
 * **Architecture Layer**: UI Component Layer
 * **Design Pattern**: Composable Error Components with Typed Error Categories
 * **Key Features**:
 * - Full-screen ErrorState for major failures
 * - Compact inline error display for minor issues
 * - Typed error categories (Network, Server, Not Found, etc.)
 * - Material3 icons and styling
 * - Accessibility support with semantic descriptions
 * - Retry button for user recovery actions
 *
 * @since 2025-01-14
 * @see ErrorType for error category definitions
 */
package com.daylink.app.ui.components.common

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * Full-screen error state component with icon, message, and retry action.
 *
 * Displays a centered error UI suitable for screen-level failures where
 * content cannot be loaded. Includes a large Material icon, error title,
 * descriptive message, and retry button.
 *
 * **Use Cases**:
 * - Failed to load project list from API
 * - Network connection unavailable
 * - Authentication token expired
 * - Server returned 500 error
 *
 * **Accessibility**: Retry button includes semantic content description.
 *
 * **Usage Example**:
 * ```kotlin
 * ErrorState(
 *     message = "Failed to load projects. Check your connection.",
 *     onRetry = { viewModel.retryLoadProjects() },
 *     errorType = ErrorType.NETWORK
 * )
 * ```
 *
 * @param message Detailed error message explaining what went wrong
 * @param onRetry Callback invoked when retry button is clicked
 * @param modifier Optional modifier for layout positioning
 * @param errorType Category of error determining icon and title
 * @param retryText Custom text for retry button (default: "Retry")
 */
@Composable
fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    errorType: ErrorType = ErrorType.GENERIC,
    retryText: String = "Retry"
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = errorType.icon,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.error
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = errorType.title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onRetry,
            modifier = Modifier.semantics {
                contentDescription = "$retryText button"
            }
        ) {
            Text(retryText)
        }
    }
}

/**
 * Compact inline error display with message and retry button.
 *
 * Shows a horizontal row with warning icon, error message, and retry button.
 * Suitable for inline error display within lists, cards, or other content areas
 * where a full-screen error would be inappropriate.
 *
 * **Use Cases**:
 * - Failed to post comment on task
 * - Sync error for individual item
 * - Partial loading failure in a list
 * - Background operation failure notification
 *
 * **Accessibility**: Retry button includes semantic content description.
 *
 * **Usage Example**:
 * ```kotlin
 * if (syncError != null) {
 *     CompactErrorState(
 *         message = "Failed to sync changes",
 *         onRetry = { viewModel.retrySyncForItem(itemId) }
 *     )
 * }
 * ```
 *
 * @param message Brief error message
 * @param onRetry Callback invoked when retry button is clicked
 * @param modifier Optional modifier for layout positioning
 */
@Composable
fun CompactErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(24.dp)
            )

            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        TextButton(
            onClick = onRetry,
            modifier = Modifier.semantics {
                contentDescription = "Retry button"
            }
        ) {
            Text("Retry")
        }
    }
}

/**
 * Categorized error types with associated icons and titles.
 *
 * Defines common error categories for consistent error presentation across the app.
 * Each error type specifies:
 * - **icon**: Material Design icon representing the error category
 * - **title**: Human-readable title displayed in error state
 *
 * **Error Categories**:
 * - GENERIC: Unexpected/uncategorized errors
 * - NETWORK: No internet connection or network timeout
 * - NOT_FOUND: Resource not found (404)
 * - UNAUTHORIZED: Authentication required (401/403)
 * - SERVER_ERROR: Backend server error (500+)
 *
 * @property icon Material icon displayed in error state
 * @property title Error title text
 */
enum class ErrorType(
    val icon: ImageVector,
    val title: String
) {
    GENERIC(Icons.Default.Error, "Something went wrong"),
    NETWORK(Icons.Default.WifiOff, "No internet connection"),
    NOT_FOUND(Icons.Default.Error, "Not found"),
    UNAUTHORIZED(Icons.Default.Warning, "Authentication required"),
    SERVER_ERROR(Icons.Default.Error, "Server error")
}

@Preview(showBackground = true)
@Composable
private fun ErrorStatePreview() {
    MaterialTheme {
        ErrorState(
            message = "Failed to load projects. Please check your connection and try again.",
            onRetry = {},
            errorType = ErrorType.NETWORK
        )
    }
}

@Preview(showBackground = true, name = "Generic Error")
@Composable
private fun ErrorStateGenericPreview() {
    MaterialTheme {
        ErrorState(
            message = "An unexpected error occurred. Please try again.",
            onRetry = {},
            errorType = ErrorType.GENERIC
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CompactErrorStatePreview() {
    MaterialTheme {
        Surface {
            CompactErrorState(
                message = "Failed to sync changes",
                onRetry = {}
            )
        }
    }
}
