// ui/screens/chat/components/ConnectionStatusBar.kt
package com.daylink.app.ui.screens.chat.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp

/**
 * Connection status bar component
 *
 * Displays current connection state with animated transitions.
 * Shows at top of chat screen when not in CONNECTED state.
 *
 * ## Feature 096: Android Chat Frontend - Phase 5 (T058)
 * User Story 3: Connection Status and Offline Support
 *
 * ## States
 * - CONNECTED: Hidden (no banner shown)
 * - SYNCING: Yellow banner with spinner, "Syncing messages..."
 * - DISCONNECTED: Red banner with error icon, "No connection"
 *
 * ## Animation
 * - expandVertically when appearing
 * - shrinkVertically when disappearing
 * - Smooth transitions between states
 *
 * ## Material Design 3
 * - Uses tertiary color for syncing
 * - Uses error color for disconnected
 * - Follows Material Design elevation guidelines
 *
 * @param connectionState Current connection state
 * @param modifier Compose modifier
 */
@Composable
fun ConnectionStatusBar(
    connectionState: ConnectionState,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = connectionState != ConnectionState.CONNECTED,
        enter = expandVertically(),
        exit = shrinkVertically(),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(getBackgroundColor(connectionState))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                // Icon or spinner
                when (connectionState) {
                    ConnectionState.SYNCING -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = getTextColor(connectionState)
                        )
                    }
                    ConnectionState.DISCONNECTED -> {
                        // Error icon (Material Icons doesn't have a direct import, so we'll use text)
                        Text(
                            text = "⚠",
                            style = MaterialTheme.typography.bodyMedium,
                            color = getTextColor(connectionState)
                        )
                    }
                    ConnectionState.CONNECTED -> {
                        // Not shown
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Status text
                Text(
                    text = getStatusText(connectionState),
                    style = MaterialTheme.typography.bodyMedium,
                    color = getTextColor(connectionState)
                )
            }
        }
    }
}

/**
 * Connection state enum
 */
enum class ConnectionState {
    /** Connected and synced */
    CONNECTED,

    /** Syncing messages */
    SYNCING,

    /** No network connection */
    DISCONNECTED
}

/**
 * Get background color for connection state
 */
@Composable
private fun getBackgroundColor(state: ConnectionState): Color {
    return when (state) {
        ConnectionState.CONNECTED -> Color.Transparent
        ConnectionState.SYNCING -> MaterialTheme.colorScheme.tertiaryContainer
        ConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.errorContainer
    }
}

/**
 * Get text color for connection state
 */
@Composable
private fun getTextColor(state: ConnectionState): Color {
    return when (state) {
        ConnectionState.CONNECTED -> MaterialTheme.colorScheme.onSurface
        ConnectionState.SYNCING -> MaterialTheme.colorScheme.onTertiaryContainer
        ConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.onErrorContainer
    }
}

/**
 * Get status text for connection state
 */
private fun getStatusText(state: ConnectionState): String {
    return when (state) {
        ConnectionState.CONNECTED -> ""
        ConnectionState.SYNCING -> "Syncing messages..."
        ConnectionState.DISCONNECTED -> "No connection"
    }
}
