// ui/notifications/NotificationDetailScreen.kt
package com.daylink.app.ui.notifications

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.domain.models.ForwardingStatus
import com.daylink.app.domain.models.Notification
import com.daylink.app.ui.viewmodels.NotificationDetailViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Notification detail screen
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 3 - User Story 1: View and Search Notification History (T042)
 *
 * Displays all notification fields:
 * - Message (decrypted)
 * - Original message (if AI processed)
 * - Source app and channel
 * - Filtering status and reason
 * - AI processing status and reasoning
 * - Forwarding channels and status
 * - Timestamps (created, updated, synced)
 * - Sync state
 *
 * **Layout**:
 * - Scrollable Column
 * - Top app bar with back button
 * - Cards for different sections
 *
 * @param notificationId Notification UUID
 * @param workspaceId Workspace UUID (for decryption)
 * @param onNavigateBack Back navigation callback
 * @param viewModel ViewModel instance (injected by Hilt)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationDetailScreen(
    notificationId: String,
    workspaceId: String,
    onNavigateBack: () -> Unit,
    onCreateFilterFromNotification: ((String) -> Unit)? = null,
    viewModel: NotificationDetailViewModel = hiltViewModel()
) {
    // State
    val notification by viewModel.notification.collectAsState()
    val forwardingStatuses by viewModel.forwardingStatuses.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isRetrying by viewModel.isRetrying.collectAsState()
    val isRetryingAI by viewModel.isRetryingAI.collectAsState()
    val isResending by viewModel.isResending.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    // Load notification
    LaunchedEffect(notificationId, workspaceId) {
        viewModel.loadNotification(notificationId, workspaceId)
    }

    // Show error snackbar
    LaunchedEffect(errorMessage) {
        errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Notification Details") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (onCreateFilterFromNotification != null) {
                        IconButton(onClick = { onCreateFilterFromNotification(notificationId) }) {
                            Icon(
                                imageVector = Icons.Default.FilterAlt,
                                contentDescription = "Create filter from notification"
                            )
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                notification != null -> {
                    NotificationDetailContent(
                        notification = notification!!,
                        forwardingStatuses = forwardingStatuses,
                        isRetrying = isRetrying,
                        isRetryingAI = isRetryingAI,
                        isResending = isResending,
                        onRetryForwarding = { channel ->
                            viewModel.retryForwarding(channel)
                        },
                        onRetryAI = {
                            viewModel.retryAIProcessing()
                        },
                        onResend = {
                            viewModel.resendNotification()
                        },
                        onCreateFilter = if (onCreateFilterFromNotification != null) {
                            { onCreateFilterFromNotification(notificationId) }
                        } else null,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                else -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Notification not found",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * Notification detail content
 */
@Composable
private fun NotificationDetailContent(
    notification: Notification,
    forwardingStatuses: List<ForwardingStatus>,
    isRetrying: Boolean,
    isRetryingAI: Boolean,
    isResending: Boolean,
    onRetryForwarding: (com.daylink.app.domain.models.ForwardingChannel) -> Unit,
    onRetryAI: () -> Unit,
    onResend: () -> Unit,
    onCreateFilter: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Source information
        SourceInfoCard(notification)

        // Message
        MessageCard(notification)

        // AI Processing (if applicable)
        if (notification.isAIProcessed || notification.aiProcessingStatus.canRetry()) {
            AIProcessingCard(
                notification = notification,
                isRetryingAI = isRetryingAI,
                onRetryAI = onRetryAI
            )
        }

        // Filtering
        FilteringCard(
            notification = notification,
            isResending = isResending,
            onCreateFilter = onCreateFilter,
            onResend = onResend
        )

        // Forwarding (T085, T086)
        ForwardingCard(
            notification = notification,
            forwardingStatuses = forwardingStatuses,
            isRetrying = isRetrying,
            onRetryForwarding = onRetryForwarding
        )

        // Timestamps
        TimestampsCard(notification)
    }
}

/**
 * Source information card
 */
@Composable
private fun SourceInfoCard(notification: Notification) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = "Source",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            DetailRow(
                label = "App",
                value = notification.friendlySourceApp ?: "N/A"
            )

            DetailRow(
                label = "Channel",
                value = notification.sourceChannel.name
            )
        }
    }
}

/**
 * Message card (T098)
 *
 * Displays current message and collapsible original message section if AI processed.
 */
@Composable
private fun MessageCard(notification: Notification) {
    var showOriginalMessage by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = if (notification.isAIProcessed) "AI-Processed Message" else "Message",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = notification.message,
                style = MaterialTheme.typography.bodyLarge
            )

            // Original message (collapsible if AI processed and different)
            if (notification.originalMessage != null && notification.isAIProcessed) {
                Spacer(modifier = Modifier.height(16.dp))
                Divider()
                Spacer(modifier = Modifier.height(8.dp))

                // Collapsible header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showOriginalMessage = !showOriginalMessage }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Original Message",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Icon(
                        imageVector = if (showOriginalMessage) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (showOriginalMessage) "Collapse" else "Expand"
                    )
                }

                // Collapsible content
                if (showOriginalMessage) {
                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = notification.originalMessage!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * AI processing card (T098, T099)
 *
 * Displays AI processing information:
 * - Refactored message (if AI processed)
 * - Collapsible "Original Message" section (if AI processed and different)
 * - AI processing status badge
 * - AI reasoning text (if processed and reasoning available)
 * - Manual retry button (if TIMEOUT or ERROR) (T099)
 */
@Composable
private fun AIProcessingCard(
    notification: Notification,
    isRetryingAI: Boolean,
    onRetryAI: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AI Processing",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )

                Badge(
                    containerColor = when (notification.aiProcessingStatus) {
                        com.daylink.app.domain.models.AIProcessingStatus.PROCESSED -> MaterialTheme.colorScheme.tertiary
                        com.daylink.app.domain.models.AIProcessingStatus.PROCESSING -> MaterialTheme.colorScheme.primary
                        com.daylink.app.domain.models.AIProcessingStatus.TIMEOUT,
                        com.daylink.app.domain.models.AIProcessingStatus.ERROR -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = notification.aiProcessingStatus.name,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Show refactored message if AI processed
            if (notification.isAIProcessed && notification.originalMessage != null) {
                Text(
                    text = "AI-Processed Message:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = notification.message,
                    style = MaterialTheme.typography.bodyMedium
                )

                Spacer(modifier = Modifier.height(12.dp))
            }

            // AI reasoning
            if (notification.aiReasoning != null) {
                Text(
                    text = "AI Reasoning:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = notification.aiReasoning!!,
                    style = MaterialTheme.typography.bodyMedium
                )

                Spacer(modifier = Modifier.height(12.dp))
            }

            // Retry button for failed AI processing (T099)
            if (notification.aiProcessingStatus.canRetry()) {
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = onRetryAI,
                    enabled = !isRetryingAI,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    if (isRetryingAI) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Retry AI Processing"
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isRetryingAI) "Retrying AI Processing..." else "Retry AI Processing")
                }
            }
        }
    }
}

/**
 * Filtering card
 */
@Composable
private fun FilteringCard(
    notification: Notification,
    isResending: Boolean,
    onCreateFilter: (() -> Unit)? = null,
    onResend: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (notification.isFiltered) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.primaryContainer
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filtering",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )

                Badge(
                    containerColor = when (notification.filteringStatus) {
                        com.daylink.app.domain.models.FilteringStatus.PASSED -> MaterialTheme.colorScheme.primary
                        com.daylink.app.domain.models.FilteringStatus.FILTERED_WHITELIST -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.error
                    }
                ) {
                    Text(
                        text = notification.filteringStatus.name,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            if (notification.filteringReason != null) {
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Reason:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = notification.filteringReason!!,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            // Quick filter creation button and resend button
            if (onCreateFilter != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Divider()
                Spacer(modifier = Modifier.height(8.dp))

                // Create Filter button
                OutlinedButton(
                    onClick = onCreateFilter,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.FilterAlt,
                        contentDescription = "Create filter"
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Create Filter from Notification")
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Resend button (for debugging)
                OutlinedButton(
                    onClick = onResend,
                    enabled = !isResending,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    if (isResending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Icon(
                        imageVector = Icons.Default.Replay,
                        contentDescription = "Resend notification"
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isResending) "Resending..." else "Resend")
                }
            }
        }
    }
}

/**
 * Forwarding card (T085, T086)
 *
 * Displays forwarding status for each channel with retry buttons.
 */
@Composable
private fun ForwardingCard(
    notification: Notification,
    forwardingStatuses: List<ForwardingStatus>,
    isRetrying: Boolean,
    onRetryForwarding: (com.daylink.app.domain.models.ForwardingChannel) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Forwarding Status",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (forwardingStatuses.isEmpty()) {
                Text(
                    text = "No forwarding status available",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                forwardingStatuses.forEach { status ->
                    ForwardingStatusItem(
                        status = status,
                        isRetrying = isRetrying,
                        onRetry = { onRetryForwarding(status.channel) }
                    )

                    if (status != forwardingStatuses.last()) {
                        Divider(modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            }
        }
    }
}

/**
 * Forwarding status item (T085, T086)
 *
 * Shows status badge, attempt count, timestamps, error reason, retry button.
 */
@Composable
private fun ForwardingStatusItem(
    status: ForwardingStatus,
    isRetrying: Boolean,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Channel name + status badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = status.friendlyChannelName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold
            )

            Badge(
                containerColor = when {
                    status.isSuccess -> MaterialTheme.colorScheme.tertiary
                    status.isPending -> MaterialTheme.colorScheme.primary
                    status.isFailed -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                Text(
                    text = status.status.name,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        // Attempt count
        Text(
            text = "Attempts: ${status.attemptCount}/${ForwardingStatus.MAX_RETRY_ATTEMPTS}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Timestamps
        if (status.attemptedAt != null) {
            Text(
                text = "Last attempt: ${formatTimestamp(status.attemptedAt!!)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (status.succeededAt != null) {
            Text(
                text = "Succeeded: ${formatTimestamp(status.succeededAt!!)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }

        // Error reason
        if (status.errorReason != null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Error: ${status.errorReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }

        // Retry button for failed status (T086)
        if (status.isFailed) {
            OutlinedButton(
                onClick = onRetry,
                enabled = !isRetrying,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                if (isRetrying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Retry"
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isRetrying) "Retrying..." else "Retry Forwarding")
            }
        }
    }
}

/**
 * Timestamps card
 */
@Composable
private fun TimestampsCard(notification: Notification) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = "Timestamps",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            DetailRow(
                label = "Created",
                value = formatTimestamp(notification.createdAt)
            )

            DetailRow(
                label = "Updated",
                value = formatTimestamp(notification.updatedAt)
            )

            DetailRow(
                label = "Last Accessed",
                value = formatTimestamp(notification.lastAccessedAt)
            )

            if (notification.deletedAt != null) {
                DetailRow(
                    label = "Deleted",
                    value = formatTimestamp(notification.deletedAt!!)
                )
            }
        }
    }
}

/**
 * Detail row component
 */
@Composable
private fun DetailRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(120.dp)
        )

        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Format timestamp for display
 */
private fun formatTimestamp(timestamp: Long): String {
    val dateFormat = SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.getDefault())
    return dateFormat.format(Date(timestamp))
}
