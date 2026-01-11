package com.daylink.app.ui.screens.notifications

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.domain.models.AdvancedNotificationFilter
import com.daylink.app.domain.models.FilterAction
import com.daylink.app.ui.viewmodels.FilterListViewModel

/**
 * Filter List Screen (Phase 23, Advanced Notification Filters).
 *
 * **Features:**
 * - List all advanced notification filters sorted by priority
 * - Each filter shows: name, description, action badge, priority badge, enabled toggle
 * - Delete button with confirmation dialog
 * - FAB to create new filter
 * - Empty state when no filters
 * - Loading state
 * - Click on filter opens edit screen
 * - Pull-to-refresh to sync from backend
 * - Auto-sync from backend when screen opens
 *
 * **Requirements:**
 * - Display all filters with proper badges and colors
 * - ACCEPT action: Green (0xFF4CAF50)
 * - DENY action: Red (0xFFF44336)
 * - Priority badge with primary color
 * - Material3 design components
 *
 * @param workspaceId Current workspace ID
 * @param onNavigateBack Back navigation callback
 * @param onFilterClick Callback when filter is clicked for editing
 * @param onCreateFilter Callback to create new filter
 * @param viewModel FilterListViewModel (injected via Hilt)
 *
 * @see AdvancedNotificationFilter
 * @see FilterListViewModel
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterialApi::class)
@Composable
fun FilterListScreen(
    workspaceId: String,
    onNavigateBack: () -> Unit,
    onFilterClick: (String) -> Unit,
    onCreateFilter: () -> Unit,
    viewModel: FilterListViewModel = hiltViewModel()
) {
    val filters by viewModel.filters.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var filterToDelete by remember { mutableStateOf<AdvancedNotificationFilter?>(null) }

    // Sync from backend and load filters when screen opens
    LaunchedEffect(workspaceId) {
        viewModel.loadFilters(workspaceId, forceSync = true)
    }

    // Show error snackbar
    LaunchedEffect(errorMessage) {
        errorMessage?.let { message ->
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
            viewModel.clearError()
        }
    }

    // Pull-to-refresh state
    val pullRefreshState = rememberPullRefreshState(
        refreshing = isLoading,
        onRefresh = { viewModel.syncFromBackend(workspaceId) }
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Notification Filters") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateFilter,
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Create filter"
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .pullRefresh(pullRefreshState)
        ) {
            when {
                isLoading && filters.isEmpty() -> {
                    // Initial loading state
                    LoadingState(modifier = Modifier.align(Alignment.Center))
                }
                filters.isEmpty() -> {
                    // Empty state
                    EmptyState(
                        message = "No notification filters yet.\n\nTap the + button to create your first filter.",
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                else -> {
                    // Filter list
                    FilterList(
                        filters = filters,
                        onFilterClick = onFilterClick,
                        onToggleEnabled = { filter, enabled ->
                            viewModel.toggleFilterEnabled(filter, enabled)
                        },
                        onDeleteClick = { filter ->
                            filterToDelete = filter
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Pull-to-refresh indicator
            PullRefreshIndicator(
                refreshing = isLoading,
                state = pullRefreshState,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }

    // Delete confirmation dialog
    filterToDelete?.let { filter ->
        DeleteConfirmationDialog(
            filterName = filter.name,
            onConfirm = {
                viewModel.deleteFilter(filter)
                filterToDelete = null
            },
            onDismiss = {
                filterToDelete = null
            }
        )
    }
}

/**
 * Filter list component.
 */
@Composable
private fun FilterList(
    filters: List<AdvancedNotificationFilter>,
    onFilterClick: (String) -> Unit,
    onToggleEnabled: (AdvancedNotificationFilter, Boolean) -> Unit,
    onDeleteClick: (AdvancedNotificationFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(
            items = filters,
            key = { it.id }
        ) { filter ->
            FilterCard(
                filter = filter,
                onClick = { onFilterClick(filter.id) },
                onToggleEnabled = { enabled -> onToggleEnabled(filter, enabled) },
                onDeleteClick = { onDeleteClick(filter) }
            )
        }
    }
}

/**
 * Filter card component.
 *
 * Displays filter with:
 * - Name and description
 * - Action badge (ACCEPT/DENY with colors)
 * - Priority badge
 * - Enabled toggle switch
 * - Delete button
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterCard(
    filter: AdvancedNotificationFilter,
    onClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onDeleteClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header: Name + Delete button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = filter.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete filter",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            // Description (if present)
            if (!filter.description.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = filter.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Badges row
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Action badge
                ActionBadge(action = filter.action)

                // Priority badge
                PriorityBadge(priority = filter.priority)
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Enabled toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Enabled",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Switch(
                    checked = filter.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.primary,
                        checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
            }
        }
    }
}

/**
 * Action badge component.
 *
 * Colors:
 * - ACCEPT: Green (0xFF4CAF50)
 * - DENY: Red (0xFFF44336)
 */
@Composable
private fun ActionBadge(action: FilterAction) {
    val (text, color) = when (action) {
        FilterAction.ACCEPT -> "ACCEPT" to Color(0xFF4CAF50)
        FilterAction.DENY -> "DENY" to Color(0xFFF44336)
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = color.copy(alpha = 0.12f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

/**
 * Priority badge component.
 */
@Composable
private fun PriorityBadge(priority: Int) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    ) {
        Text(
            text = "Priority $priority",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

/**
 * Delete confirmation dialog.
 */
@Composable
private fun DeleteConfirmationDialog(
    filterName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Delete Filter")
        },
        text = {
            Text("Are you sure you want to delete the filter \"$filterName\"? This action cannot be undone.")
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Loading state component.
 */
@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator()
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Loading filters...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Empty state component.
 */
@Composable
private fun EmptyState(
    message: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}
