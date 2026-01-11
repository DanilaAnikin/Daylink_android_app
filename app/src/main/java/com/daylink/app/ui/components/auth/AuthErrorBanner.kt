/**
 * AuthErrorBanner.kt - Authentication Error Display Components
 *
 * Part of Android Native Refactoring (Feature 017) implementing error banners for
 * authentication flows (T031). Provides dismissible error messages with severity-based
 * styling and animated transitions for validation failures, network errors, and rate limiting.
 *
 * **Architecture Layer**: UI Component Layer
 * **Design Pattern**: Animated Banner Component with Severity Types
 * **Key Features**:
 * - Three severity levels: ERROR, WARNING, INFO
 * - Animated slide-in/slide-out transitions (300ms)
 * - Dismissible with close button
 * - Semantic colors per Material Design guidelines
 * - Error-specific icons (Error, Warning)
 * - Multi-line text support with ellipsis overflow
 * - Convenience functions for common errors (Network, RateLimit, AccountLocked)
 *
 * **Color System**:
 * - ERROR: Light red background with dark red icon/text
 * - WARNING: Light amber background with dark amber icon/text
 * - INFO: Light blue background with dark blue icon/text
 *
 * @since 2025-01-14
 * @see ErrorSeverity for severity level definitions
 */
package com.daylink.app.ui.components.auth

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Dismissible error banner for authentication error messages.
 *
 * Displays prominent error, warning, or info messages with animated visibility
 * transitions. Includes severity-appropriate icon, message text, and optional
 * dismiss button. Used for validation errors, network failures, and rate limiting.
 *
 * **Animation**: 300ms slide-in from top with fade-in, slide-out to top with fade-out
 * **Text Handling**: Maximum 3 lines with ellipsis overflow
 * **Dismissal**: Shows close button only when onDismiss callback is provided
 *
 * **Usage Example**:
 * ```kotlin
 * var errorVisible by remember { mutableStateOf(true) }
 * if (errorVisible) {
 *     AuthErrorBanner(
 *         message = "Invalid email or password",
 *         severity = ErrorSeverity.ERROR,
 *         onDismiss = { errorVisible = false }
 *     )
 * }
 * ```
 *
 * @param message Error message to display (max 3 lines)
 * @param severity Error severity level (ERROR, WARNING, INFO)
 * @param visible Whether the banner is visible (for animation control)
 * @param onDismiss Optional callback when banner is dismissed (enables close button)
 * @param modifier Optional modifier for positioning
 */
@Composable
fun AuthErrorBanner(
    message: String,
    severity: ErrorSeverity = ErrorSeverity.ERROR,
    visible: Boolean = true,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = tween(300)
        ) + fadeIn(animationSpec = tween(300)),
        exit = slideOutVertically(
            targetOffsetY = { -it },
            animationSpec = tween(300)
        ) + fadeOut(animationSpec = tween(300)),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            shape = RoundedCornerShape(8.dp),
            color = severity.backgroundColor,
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Icon based on severity
                Icon(
                    imageVector = severity.icon,
                    contentDescription = "${severity.name} icon",
                    tint = severity.iconColor,
                    modifier = Modifier.size(24.dp)
                )

                Spacer(modifier = Modifier.width(12.dp))

                // Error message
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = severity.textColor,
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                // Dismiss button (if onDismiss provided)
                if (onDismiss != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss",
                            tint = severity.textColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Error severity levels with associated visual styling.
 *
 * Defines three severity categories for consistent error presentation:
 * - **ERROR**: Critical failures requiring user attention (invalid credentials,
 *   account locked, authentication failures)
 * - **WARNING**: Important but non-blocking issues (rate limits, cooldowns,
 *   approaching expiration)
 * - **INFO**: Informational messages not indicating problems (verification sent,
 *   password requirements)
 *
 * **Color Palette** (Material Design compliant):
 * - ERROR: Red tones (#FFEBEE background, #C62828 icon, #5F2120 text)
 * - WARNING: Amber tones (#FFF8E1 background, #F57F17 icon, #5D4037 text)
 * - INFO: Blue tones (#E3F2FD background, #1565C0 icon, #0D47A1 text)
 *
 * @property icon Material Design icon for severity level
 * @property backgroundColor Surface color for banner background
 * @property iconColor Icon tint color
 * @property textColor Text color for message content
 */
enum class ErrorSeverity(
    val icon: ImageVector,
    val backgroundColor: Color,
    val iconColor: Color,
    val textColor: Color
) {
    ERROR(
        icon = Icons.Default.Error,
        backgroundColor = Color(0xFFFFEBEE), // Light red
        iconColor = Color(0xFFC62828), // Dark red
        textColor = Color(0xFF5F2120) // Very dark red
    ),
    WARNING(
        icon = Icons.Default.Warning,
        backgroundColor = Color(0xFFFFF8E1), // Light amber
        iconColor = Color(0xFFF57F17), // Dark amber
        textColor = Color(0xFF5D4037) // Dark brown
    ),
    INFO(
        icon = Icons.Default.Warning, // Could use Info icon if available
        backgroundColor = Color(0xFFE3F2FD), // Light blue
        iconColor = Color(0xFF1565C0), // Dark blue
        textColor = Color(0xFF0D47A1) // Very dark blue
    )
}

/**
 * Convenience banner for network connectivity errors.
 *
 * Pre-configured error banner for offline/network failure scenarios. Shows
 * standard "No internet connection" message with ERROR severity.
 *
 * **Usage Example**:
 * ```kotlin
 * if (!isOnline && authAttempted) {
 *     NetworkErrorBanner(
 *         visible = true,
 *         onDismiss = { clearAuthError() }
 *     )
 * }
 * ```
 *
 * @param visible Whether the banner is visible
 * @param onDismiss Optional callback when banner is dismissed
 * @param modifier Optional modifier for positioning
 */
@Composable
fun NetworkErrorBanner(
    visible: Boolean = true,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    AuthErrorBanner(
        message = "No internet connection. Please check your network and try again.",
        severity = ErrorSeverity.ERROR,
        visible = visible,
        onDismiss = onDismiss,
        modifier = modifier
    )
}

/**
 * Convenience banner for rate limit errors.
 *
 * Pre-configured warning banner for rate-limited operations (e.g., OTP requests).
 * Shows cooldown period and WARNING severity.
 *
 * **Usage Example**:
 * ```kotlin
 * if (rateLimitActive) {
 *     RateLimitErrorBanner(
 *         cooldownSeconds = remainingCooldown,
 *         visible = true
 *     )
 * }
 * ```
 *
 * @param cooldownSeconds Remaining cooldown period in seconds
 * @param visible Whether the banner is visible
 * @param onDismiss Optional callback when banner is dismissed
 * @param modifier Optional modifier for positioning
 */
@Composable
fun RateLimitErrorBanner(
    cooldownSeconds: Int,
    visible: Boolean = true,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    AuthErrorBanner(
        message = "Too many attempts. Please wait $cooldownSeconds seconds before trying again.",
        severity = ErrorSeverity.WARNING,
        visible = visible,
        onDismiss = onDismiss,
        modifier = modifier
    )
}

/**
 * Convenience banner for account lockout errors.
 *
 * Pre-configured error banner for temporarily locked accounts due to excessive
 * failed authentication attempts. Shows unlock time with ERROR severity.
 *
 * **Usage Example**:
 * ```kotlin
 * if (accountLocked) {
 *     AccountLockedBanner(
 *         lockedUntilTime = formatTime(unlockTimestamp),
 *         visible = true
 *     )
 * }
 * ```
 *
 * @param lockedUntilTime Formatted time string when account will be unlocked
 * @param visible Whether the banner is visible
 * @param onDismiss Optional callback when banner is dismissed
 * @param modifier Optional modifier for positioning
 */
@Composable
fun AccountLockedBanner(
    lockedUntilTime: String,
    visible: Boolean = true,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    AuthErrorBanner(
        message = "Account locked due to multiple failed attempts. Try again at $lockedUntilTime.",
        severity = ErrorSeverity.ERROR,
        visible = visible,
        onDismiss = onDismiss,
        modifier = modifier
    )
}
