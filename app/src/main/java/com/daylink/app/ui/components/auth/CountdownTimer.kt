/**
 * CountdownTimer.kt - Time-based Countdown Components
 *
 * Part of Android Native Refactoring (Feature 017) implementing countdown timers for
 * OTP expiration, account lockout, and rate limiting (T032). Provides real-time countdown
 * displays with color-coded urgency indicators and formatted time display.
 *
 * **Architecture Layer**: UI Component Layer
 * **Design Pattern**: LaunchedEffect-based Countdown with State Management
 * **Key Features**:
 * - Real-time countdown updating every second
 * - MM:SS format display for readability
 * - Color transitions based on remaining time (red when <1 minute)
 * - Optional timer icon (Material Icons.Default.Timer)
 * - Expiration callbacks for action triggering
 * - Specialized variants for OTP, lockout, and cooldown scenarios
 *
 * **Performance**: Uses LaunchedEffect with 1-second delay loop for efficient updates
 * without excessive recompositions.
 *
 * @since 2025-01-14
 * @see OtpExpirationTimer
 * @see LockoutCountdownTimer
 * @see CooldownTimer
 */
package com.daylink.app.ui.components.auth

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

/**
 * Base countdown timer component with configurable duration and expiration callback.
 *
 * Displays real-time countdown in MM:SS format with color-coded urgency:
 * - Normal: Theme onSurface color
 * - Warning: Light red when < 60 seconds
 * - Expired: Red when timer reaches 0:00
 *
 * **Update Cycle**: Decrements every 1 second via LaunchedEffect coroutine
 * **Expiration**: Invokes onExpired callback when countdown reaches 0
 *
 * **Usage Example**:
 * ```kotlin
 * CountdownTimer(
 *     durationSeconds = 600, // 10 minutes
 *     onExpired = { viewModel.handleOtpExpired() },
 *     showIcon = true
 * )
 * ```
 *
 * @param durationSeconds Total countdown duration in seconds
 * @param onExpired Callback invoked when timer reaches 0:00
 * @param showIcon Whether to display timer icon (default: true)
 * @param modifier Optional modifier for layout positioning
 */
@Composable
fun CountdownTimer(
    durationSeconds: Int,
    onExpired: () -> Unit,
    showIcon: Boolean = true,
    modifier: Modifier = Modifier
) {
    // Track remaining seconds
    var remainingSeconds by remember { mutableStateOf(durationSeconds) }

    // Start countdown
    LaunchedEffect(durationSeconds) {
        remainingSeconds = durationSeconds
        while (remainingSeconds > 0) {
            delay(1.seconds)
            remainingSeconds--
        }
        // Timer expired
        if (remainingSeconds == 0) {
            onExpired()
        }
    }

    // Calculate minutes and seconds
    val minutes = remainingSeconds / 60
    val seconds = remainingSeconds % 60
    val formattedTime = String.format("%d:%02d", minutes, seconds)

    // Determine color based on remaining time
    val timerColor = when {
        remainingSeconds <= 0 -> Color.Red
        remainingSeconds < 60 -> Color(0xFFFF6B6B) // Light red when <1 minute
        else -> MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (showIcon) {
            Icon(
                imageVector = Icons.Default.Timer,
                contentDescription = "Timer",
                tint = timerColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }

        Text(
            text = formattedTime,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.Bold
            ),
            color = timerColor
        )
    }
}

/**
 * Countdown timer with label for OTP code expiration.
 *
 * Displays "Code expires in:" label above the countdown timer. Used in OTP
 * verification screens to show code validity period (typically 5-10 minutes).
 *
 * **Usage Example**:
 * ```kotlin
 * OtpExpirationTimer(
 *     durationSeconds = 600, // 10 minutes
 *     onExpired = { showOtpExpiredDialog() }
 * )
 * ```
 *
 * @param durationSeconds OTP validity period in seconds
 * @param onExpired Callback when OTP expires
 * @param modifier Optional modifier for positioning
 */
@Composable
fun OtpExpirationTimer(
    durationSeconds: Int,
    onExpired: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Code expires in:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        CountdownTimer(
            durationSeconds = durationSeconds,
            onExpired = onExpired,
            showIcon = true
        )
    }
}

/**
 * Countdown timer for account lockout period.
 *
 * Displays "Account locked. Try again in:" message with countdown to unlock time.
 * Used when user exceeds failed authentication attempts and account is temporarily
 * locked (typically 5-30 minutes).
 *
 * **Calculation**: Computes remaining seconds from Unix timestamp difference
 * **Color**: Dark red (#C62828) for warning emphasis
 *
 * **Usage Example**:
 * ```kotlin
 * LockoutCountdownTimer(
 *     unlockAtMillis = lockoutEndTime,
 *     onUnlocked = { enableLoginButton() }
 * )
 * ```
 *
 * @param unlockAtMillis Unix timestamp (milliseconds) when lockout ends
 * @param onUnlocked Callback when lockout period expires
 * @param modifier Optional modifier for positioning
 */
@Composable
fun LockoutCountdownTimer(
    unlockAtMillis: Long,
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Calculate remaining seconds until unlock
    val currentTimeMillis = System.currentTimeMillis()
    val remainingMillis = (unlockAtMillis - currentTimeMillis).coerceAtLeast(0)
    val remainingSeconds = (remainingMillis / 1000).toInt()

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Account locked. Try again in:",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFC62828) // Dark red
        )
        Spacer(modifier = Modifier.height(8.dp))
        CountdownTimer(
            durationSeconds = remainingSeconds,
            onExpired = onUnlocked,
            showIcon = true
        )
    }
}

/**
 * Cooldown timer for rate-limited operations.
 *
 * Displays inline message "Request new code in X:XX" for OTP request throttling.
 * Used to prevent abuse by enforcing cooldown periods between OTP requests
 * (typically 30-60 seconds).
 *
 * **Layout**: Horizontal row with text and countdown (no icon)
 * **Style**: Subtle surface variant color
 *
 * **Usage Example**:
 * ```kotlin
 * if (cooldownActive) {
 *     CooldownTimer(
 *         cooldownSeconds = 30,
 *         onCooldownEnd = { enableResendButton() }
 *     )
 * }
 * ```
 *
 * @param cooldownSeconds Duration of cooldown period in seconds
 * @param onCooldownEnd Callback when cooldown expires
 * @param modifier Optional modifier for positioning
 */
@Composable
fun CooldownTimer(
    cooldownSeconds: Int,
    onCooldownEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Request new code in ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        CountdownTimer(
            durationSeconds = cooldownSeconds,
            onExpired = onCooldownEnd,
            showIcon = false
        )
    }
}
