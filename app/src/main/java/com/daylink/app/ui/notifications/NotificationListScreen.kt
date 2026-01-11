// ui/notifications/NotificationListScreen.kt
package com.daylink.app.ui.notifications

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daylink.app.domain.models.FilterAction
import com.daylink.app.domain.models.Notification
import com.daylink.app.domain.models.SyncProgress
import com.daylink.app.repository.AuthRepository
import com.daylink.app.ui.notifications.components.FilterToggle
import com.daylink.app.ui.notifications.components.NotificationListItem
import com.daylink.app.ui.notifications.components.NotificationSearchBar
import com.daylink.app.ui.viewmodels.NotificationListViewModel
import com.daylink.app.MainViewModel
import com.daylink.app.service.BackgroundTtsService
import android.content.Intent
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Notification list screen
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 3 - User Story 1: View and Search Notification History (T041)
 * **Phase**: 23 - Advanced Notification Filters
 *
 * Provides:
 * - LazyColumn with notification items (virtualized rendering for 10k+ notifications)
 * - NotificationSearchBar at top
 * - Infinite scroll pagination (detectScrolledToEnd → loadNextPage)
 * - Pull-to-refresh using SwipeRefresh
 * - Empty state when no notifications
 * - Loading indicator
 * - Error snackbar
 * - Advanced Filters button in top bar (Phase 23)
 *
 * **Performance**:
 * - Target: 60 FPS (< 16.67ms per frame)
 * - Virtualized list with LazyColumn
 * - Efficient recomposition with StateFlow
 *
 * @param workspaceId Current workspace UUID
 * @param onNotificationClick Navigation callback to detail screen
 * @param onManageFiltersClick Navigation callback to advanced filters management (Phase 23)
 * @param onFilterClick Navigation callback to filter edit screen when clicking middle column (Phase 23)
 * @param viewModel ViewModel instance (injected by Hilt)
 */
@OptIn(ExperimentalMaterialApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NotificationListScreen(
    workspaceId: String,
    onNotificationClick: (String) -> Unit,
    onManageFiltersClick: () -> Unit = {},
    onFilterClick: (String) -> Unit = {},
    viewModel: NotificationListViewModel = hiltViewModel(),
    mainViewModel: MainViewModel
) {
    android.util.Log.d("NotificationListScreen", "=== SCREEN COMPOSING ===")
    android.util.Log.d("NotificationListScreen", "workspaceId: $workspaceId")

    // State
    val notifications by viewModel.notifications.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val showFiltered by viewModel.showFiltered.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val syncProgress by viewModel.syncProgress.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val currentWorkspace by viewModel.currentWorkspace.collectAsState()
    val showDeleteAllConfirmation by viewModel.showDeleteAllConfirmation.collectAsStateWithLifecycle()
    val isDeletingAll by viewModel.isDeletingAll.collectAsStateWithLifecycle()
    val silentMode by mainViewModel.silentMode.collectAsState()

    android.util.Log.d("NotificationListScreen", "State collected:")
    android.util.Log.d("NotificationListScreen", "  notifications.size: ${notifications.size}")
    android.util.Log.d("NotificationListScreen", "  isLoading: $isLoading")
    android.util.Log.d("NotificationListScreen", "  currentWorkspace: $currentWorkspace")

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var showMenu by remember { mutableStateOf(false) }
    var isSearchExpanded by remember { mutableStateOf(false) }

    // Get current user email for conditional trash icon visibility
    val context = LocalContext.current
    val authRepository = remember { AuthRepository(context) }
    var currentUserEmail by remember { mutableStateOf<String?>(null) }

    // Fetch current user email
    LaunchedEffect(Unit) {
        coroutineScope.launch {
            val result = authRepository.getCurrentUser()
            if (result.isSuccess) {
                currentUserEmail = result.getOrNull()?.email
                android.util.Log.d("NotificationListScreen", "Current user email: $currentUserEmail")
            }
        }
    }

    // Load notifications when workspace changes or screen is first opened
    // Uses refresh() to ensure latest data from backend (same as pull-to-refresh)
    LaunchedEffect(workspaceId) {
        android.util.Log.d("NotificationListScreen", "LaunchedEffect triggered")
        android.util.Log.d("NotificationListScreen", "  workspaceId: $workspaceId")
        android.util.Log.d("NotificationListScreen", "  currentWorkspace: $currentWorkspace")
        android.util.Log.d("NotificationListScreen", "  notifications.size: ${notifications.size}")

        // Set current workspace if it hasn't been set yet or has changed
        if (currentWorkspace != workspaceId) {
            android.util.Log.d("NotificationListScreen", "Setting workspace to $workspaceId")
            viewModel.loadNotifications(workspaceId)
            // Wait briefly to ensure workspace is set before refreshing
            kotlinx.coroutines.delay(100)
        }

        // Always trigger refresh when opening the screen to ensure latest data
        // This uses the same logic as pull-to-refresh
        android.util.Log.d("NotificationListScreen", "Triggering automatic refresh on screen open")
        viewModel.refresh()
    }

    // Show error snackbar
    LaunchedEffect(errorMessage) {
        errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearError()
        }
    }

    // Detect scroll to end for infinite scroll
    val shouldLoadMore by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleItem = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0

            totalItems > 0 && lastVisibleItem >= totalItems - 5
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && !isLoading) {
            viewModel.loadNextPage()
        }
    }

    // Pull-to-refresh state
    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = { viewModel.refresh() }
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Notifications") },
                actions = {
                    // Silent Mode toggle button (speaker icon)
                    IconButton(onClick = {
                        val isNowSilent = mainViewModel.toggleSilentMode()
                        if (isNowSilent) {
                            // Stop TTS service when muting
                            val stopIntent = Intent(context, BackgroundTtsService::class.java)
                            context.stopService(stopIntent)
                        }
                    }) {
                        Icon(
                            imageVector = if (silentMode) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                            contentDescription = if (silentMode) "Sound muted" else "Sound enabled",
                            tint = if (silentMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }

                    // Search button
                    IconButton(onClick = {
                        isSearchExpanded = !isSearchExpanded
                        if (!isSearchExpanded) {
                            viewModel.search("") // Clear search when closing
                        }
                    }) {
                        Icon(
                            imageVector = if (isSearchExpanded) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = if (isSearchExpanded) "Close search" else "Search notifications"
                        )
                    }

                    // Delete All button - only show for specific user
                    if (currentUserEmail == "danila.anikin@cloudevelops.com") {
                        IconButton(
                            onClick = { viewModel.showDeleteAllConfirmationDialog() }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Delete all notifications",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Advanced Filters button
                    IconButton(onClick = onManageFiltersClick) {
                        Icon(
                            imageVector = Icons.Default.FilterList,
                            contentDescription = "Advanced Filters"
                        )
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
                .pullRefresh(pullRefreshState)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // Search bar - collapsible with animation
                AnimatedVisibility(
                    visible = isSearchExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    NotificationSearchBar(
                        query = searchQuery,
                        onQueryChange = { viewModel.search(it) }
                    )
                }

                // Filter toggle - show/hide filtered notifications
                FilterToggle(
                    showFiltered = showFiltered,
                    onToggle = { viewModel.toggleShowFiltered() }
                )

                // Notification list - 3-column layout
                when {
                    notifications.isEmpty() && !isLoading -> {
                        // Empty state
                        EmptyState(
                            searchQuery = searchQuery,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    else -> {
                        // Header row with column titles
                        FilterVisualizationHeader(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        )

                        HorizontalDivider()

                        // 3-column content
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = notifications,
                                key = { it.id }
                            ) { notification ->
                                FilterVisualizationRow(
                                    notification = notification,
                                    workspaceId = workspaceId,
                                    onNotificationClick = onNotificationClick
                                )
                            }

                            // Loading indicator at bottom (infinite scroll)
                            if (isLoading && notifications.isNotEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Pull-to-refresh indicator
            PullRefreshIndicator(
                refreshing = isRefreshing,
                state = pullRefreshState,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // Sync progress indicator
            AnimatedVisibility(
                visible = syncProgress is SyncProgress.Progress,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut() + slideOutVertically(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 60.dp)
            ) {
                val progress = syncProgress as? SyncProgress.Progress
                if (progress != null) {
                    Surface(
                        modifier = Modifier
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        tonalElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = if (progress.totalCount != null) {
                                    "Syncing ${progress.syncedCount} of ${progress.totalCount}"
                                } else {
                                    "Syncing ${progress.syncedCount} notifications..."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            // Initial loading indicator (centered)
            if (isLoading && notifications.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        }
    }

    // Delete All Confirmation Dialog
    if (showDeleteAllConfirmation) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDeleteAllConfirmationDialog() },
            title = { Text("Delete All Notifications") },
            text = { Text("Are you sure you want to delete all notifications? This action cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.confirmDeleteAllNotifications() },
                    enabled = !isDeletingAll
                ) {
                    if (isDeletingAll) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp))
                    } else {
                        Text("Yes, Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissDeleteAllConfirmationDialog() },
                    enabled = !isDeletingAll
                ) {
                    Text("No, Cancel")
                }
            }
        )
    }
}

/**
 * Empty state component
 */
@Composable
private fun EmptyState(
    searchQuery: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = if (searchQuery.isNotEmpty()) {
                    "No notifications found for \"$searchQuery\""
                } else {
                    "No notifications yet"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            if (searchQuery.isEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Notifications will appear here when received",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Header row with column titles for 3-column layout
 */
@Composable
private fun FilterVisualizationHeader(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Column 1: Incoming
        Text(
            text = "Incoming",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )

        // Column 2: Matched Filter
        Text(
            text = "Filter",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.6f)
        )

        // Column 3: Result
        Text(
            text = "Result",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * Single row displaying incoming notification, matched filter, and result
 */
@Composable
private fun FilterVisualizationRow(
    notification: Notification,
    workspaceId: String,
    onNotificationClick: (String) -> Unit
) {
    // DEBUG: Log notification being rendered
    android.util.Log.d("NotificationDebug", "Rendering notification ${notification.id}: filteredOut=${notification.filteredOut}")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Column 1: Incoming notification
        NotificationCard(
            notification = notification,
            borderColor = getSourceBorderColor(notification.sourceChannel.toDbString()),
            onClick = { onNotificationClick(notification.id) },
            modifier = Modifier.weight(1f)
        )

        // Column 2: Matched filter indicator
        FilterMatchIndicator(
            filteredOut = notification.filteredOut,
            modifier = Modifier.weight(0.6f)
        )

        // Column 3: Result
        if (!notification.filteredOut) {
            NotificationCard(
                notification = notification,
                borderColor = getSourceBorderColor(notification.sourceChannel.toDbString()),
                onClick = { onNotificationClick(notification.id) },
                modifier = Modifier.weight(1f)
            )
        } else {
            FilteredPlaceholder(
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Notification card component - compact version for 3-column layout
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationCard(
    notification: Notification,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.border(
            BorderStroke(2.dp, borderColor),
            shape = MaterialTheme.shapes.medium
        ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Source app
            Text(
                text = notification.friendlySourceApp ?: notification.sourceChannel.name,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = borderColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Message preview (truncated to 2 lines)
            Text(
                text = notification.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Timestamp
            Text(
                text = formatTimestamp(notification.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Filter match indicator - compact and minimal design
 * Shows whether notification was filtered out by backend
 */
@Composable
private fun FilterMatchIndicator(
    filteredOut: Boolean,
    modifier: Modifier = Modifier
) {
    // DEBUG: Log filteredOut value in UI
    android.util.Log.d("NotificationDebug", "UI FilterMatchIndicator: filteredOut=$filteredOut")

    val icon = if (filteredOut) Icons.Default.Block else Icons.Default.Remove
    val iconColor = if (filteredOut) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val textColor = if (filteredOut) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val displayText = if (filteredOut) "Filtered Out" else "No filter"

    // Non-clickable indicator
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(16.dp)
        )

        Spacer(modifier = Modifier.size(4.dp))

        Text(
            text = displayText,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
            color = textColor,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Placeholder shown when notification is filtered out
 */
@Composable
private fun FilteredPlaceholder(
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp)
            )

            Text(
                text = "[FILTERED]",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )

            Text(
                text = "Filtered by advanced filters",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Get border color based on source channel
 *
 * @param sourceChannel Source channel identifier
 * @return Border color
 */
private fun getSourceBorderColor(sourceChannel: String): Color {
    return when (sourceChannel.lowercase()) {
        "mobile_notification", "mobile_voice", "browser" -> Color(0xFF4CAF50) // Green
        "api" -> Color(0xFF2196F3) // Blue
        "internal" -> Color(0xFF9C27B0) // Purple
        else -> Color(0xFF757575) // Gray (fallback)
    }
}

/**
 * Format timestamp to human-readable relative time
 */
private fun formatTimestamp(createdAt: Long): String {
    val instant = Instant.ofEpochMilli(createdAt)
    val now = Instant.now()
    val duration = java.time.Duration.between(instant, now)

    return when {
        duration.toMinutes() < 1 -> "Just now"
        duration.toMinutes() < 60 -> "${duration.toMinutes()}m ago"
        duration.toHours() < 24 -> "${duration.toHours()}h ago"
        duration.toDays() < 7 -> "${duration.toDays()}d ago"
        else -> {
            val formatter = DateTimeFormatter.ofPattern("MMM d, yyyy")
            instant.atZone(ZoneId.systemDefault()).format(formatter)
        }
    }
}
