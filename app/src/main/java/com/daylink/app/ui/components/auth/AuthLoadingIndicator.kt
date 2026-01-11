/**
 * AuthLoadingIndicator.kt - Authentication Loading States
 *
 * Part of Android Native Refactoring (Feature 017) implementing loading indicators for
 * authentication flows (T030). Provides Material3 circular progress indicators with
 * contextual messages for credential validation, OTP operations, and token refresh.
 *
 * **Architecture Layer**: UI Component Layer
 * **Design Pattern**: Reusable Loading Component with Message Context
 * **Key Features**:
 * - Material3 CircularProgressIndicator with theme colors
 * - Contextual loading messages for different auth operations
 * - Centered layout suitable for full-screen or dialog use
 * - Pre-defined loading messages via AuthLoadingMessages object
 * - 48dp indicator size with 4dp stroke width
 *
 * **Use Cases**:
 * - Email/password validation
 * - OTP generation and verification
 * - Token refresh operations
 * - Email verification
 * - Logout operations
 *
 * @since 2025-01-14
 * @see AuthLoadingMessages for standard message constants
 */
package com.daylink.app.ui.components.auth

import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Reusable loading indicator for authentication flows.
 *
 * Displays centered Material3 circular progress spinner with contextual message
 * below. Suitable for use in screens, dialogs, or bottom sheets during async
 * authentication operations.
 *
 * **Visual Structure**:
 * - 48dp circular progress indicator
 * - 16dp spacing
 * - Centered message text with horizontal padding
 *
 * **Usage Example**:
 * ```kotlin
 * if (uiState.isLoading) {
 *     AuthLoadingIndicator(
 *         message = AuthLoadingMessages.VALIDATING_CREDENTIALS
 *     )
 * }
 * ```
 *
 * @param message Contextual message explaining the loading operation
 * @param modifier Optional modifier for custom positioning/sizing
 */
@Composable
fun AuthLoadingIndicator(
    message: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Material3 circular progress indicator
            CircularProgressIndicator(
                modifier = Modifier.size(48.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 4.dp
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Contextual message
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
        }
    }
}

/**
 * Common loading messages for authentication flows.
 *
 * Provides standard message constants for consistent user feedback across
 * different authentication operations. Use these constants instead of
 * hardcoded strings for maintainability.
 *
 * **Available Messages**:
 * - CHECKING_CONFIG: Server configuration validation
 * - VALIDATING_CREDENTIALS: Email/password verification
 * - SENDING_OTP: OTP generation and delivery
 * - VERIFYING_OTP: OTP code validation
 * - VERIFYING_EMAIL: Email verification link processing
 * - REFRESHING_TOKEN: JWT token refresh operation
 * - LOGGING_OUT: Session termination
 */
object AuthLoadingMessages {
    const val CHECKING_CONFIG = "Checking authentication configuration..."
    const val VALIDATING_CREDENTIALS = "Validating credentials..."
    const val SENDING_OTP = "Sending verification code..."
    const val VERIFYING_OTP = "Verifying code..."
    const val VERIFYING_EMAIL = "Verifying email..."
    const val REFRESHING_TOKEN = "Refreshing session..."
    const val LOGGING_OUT = "Logging out..."
}
