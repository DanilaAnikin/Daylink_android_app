package com.daylink.app.ui.screens.issues

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.*
import com.google.accompanist.swiperefresh.SwipeRefresh
import com.google.accompanist.swiperefresh.rememberSwipeRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.data.local.enums.IssueQueue
import com.daylink.app.ui.components.ReadOnlyIndicator
import com.daylink.app.ui.components.common.ErrorState
import com.daylink.app.ui.components.common.ErrorType
import com.daylink.app.ui.components.common.OfflineIndicatorBadge
import com.daylink.app.ui.components.issue.BulkActionsBottomSheet
import com.daylink.app.ui.components.issue.ImpactBadge
import com.daylink.app.ui.components.issue.QueueBadge
import com.daylink.app.ui.components.issue.QueueTabs
import com.daylink.app.ui.components.issue.SeverityBadge
import com.daylink.app.network.models.WorkspaceRole
import com.daylink.app.ui.viewmodels.IssuesViewModel
import com.daylink.app.ui.viewmodels.WorkspaceViewModel
import com.daylink.app.ui.screens.workspace.WorkspaceSwitcher
import com.daylink.app.util.UiState
import com.daylink.app.util.WorkManagerConfig

/**
 * T081: IssuesListScreen.kt - Main issues list screen
 *
 * Features:
 * - QueueTabs at top (All, Bugs, Support, Change Requests)
 * - Filtered LazyColumn of IssueCards
 * - FAB "Submit Issue"
 * - Sort button (by severity)
 * - Pull-to-refresh
 * - Uses IssuesViewModel
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IssuesListScreen(
    workspaceId: String,
    onNavigateToCreateIssue: () -> Unit,
    onNavigateToIssueDetail: (String) -> Unit,
    onNavigateToTriage: () -> Unit,
    onNavigateToWorkspaceList: () -> Unit = {},
    viewModel: IssuesViewModel = hiltViewModel(),
    workspaceViewModel: WorkspaceViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.issuesState.collectAsState()
    var selectedQueue by remember { mutableStateOf<IssueQueue?>(null) }
    val context = LocalContext.current
    val connectivityManager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
    val isOnline = connectivityManager.activeNetwork != null

    // T061: Get current user role for permission checks
    val currentUserRole by workspaceViewModel.currentUserRole.collectAsState()

    // T062: Show read-only indicator for viewer role
    var showReadOnlyBanner by remember { mutableStateOf(false) }

    // T136: Selection mode state
    val selectedIssueIds by viewModel.selectedIssueIds.collectAsState()
    val isSelectionMode = selectedIssueIds.isNotEmpty()
    var showBulkActionsSheet by remember { mutableStateOf(false) }

    // T136: Workspace members for bulk assign
    val workspaceMembers by viewModel.workspaceMembers.collectAsState()

    // T149: Pending changes count for offline indicator
    val pendingChanges by viewModel.pendingChangesCount.collectAsState()

    // Load issues when workspace or queue changes
    LaunchedEffect(workspaceId, selectedQueue) {
        val queueString = selectedQueue?.name
        viewModel.loadIssues(workspaceId, queueString)
    }

    // T136: Load workspace members
    LaunchedEffect(workspaceId) {
        viewModel.loadWorkspaceMembers(workspaceId)
    }

    // T062: Update banner visibility when role changes
    LaunchedEffect(currentUserRole) {
        showReadOnlyBanner = currentUserRole == WorkspaceRole.VIEWER
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (isSelectionMode) {
                        // T136: Show selection count when in selection mode
                        Text(
                            text = "${selectedIssueIds.size} selected",
                            modifier = Modifier.semantics { heading() }
                        )
                    } else {
                        // T042: Show workspace switcher as title
                        Row(
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WorkspaceSwitcher(
                                onNavigateToWorkspaceList = onNavigateToWorkspaceList
                            )
                            Text(
                                text = "/ Issues",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { heading() }
                            )
                        }
                    }
                },
                navigationIcon = {
                    // T136: Close selection mode button
                    if (isSelectionMode) {
                        IconButton(
                            onClick = { viewModel.clearSelection() },
                            modifier = Modifier.semantics {
                                contentDescription = "Exit selection mode"
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Exit selection"
                            )
                        }
                    }
                },
                actions = {
                    // T136: Bulk actions button in selection mode
                    if (isSelectionMode) {
                        TextButton(
                            onClick = { showBulkActionsSheet = true },
                            modifier = Modifier.semantics {
                                contentDescription = "Open bulk actions for ${selectedIssueIds.size} issues"
                            }
                        ) {
                            Text("Bulk Actions")
                        }
                    } else {
                        // Sort by severity button
                        IconButton(
                            onClick = { viewModel.sortBySeverity() },
                            modifier = Modifier.semantics {
                                contentDescription = "Sort issues by severity"
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sort,
                                contentDescription = "Sort by severity"
                            )
                        }

                        // Triage button
                        TextButton(
                            onClick = onNavigateToTriage,
                            modifier = Modifier.semantics {
                                contentDescription = "Go to triage screen"
                            }
                        ) {
                            Text("Triage")
                        }

                        // T149: Offline indicator badge
                        OfflineIndicatorBadge(
                            isOnline = isOnline,
                            pendingChangesCount = pendingChanges
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        floatingActionButton = {
            // Always show create button - permission enforcement happens on backend
            // (Removed role check as it was blocking UI when workspace membership is missing)
            FloatingActionButton(
                onClick = onNavigateToCreateIssue,
                containerColor = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Create new issue"
                )
            }
        },
        modifier = modifier
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // T062: Show read-only indicator banner
            ReadOnlyIndicator(
                visible = showReadOnlyBanner,
                onDismiss = { showReadOnlyBanner = false }
            )

            // Queue tabs
            QueueTabs(
                selectedQueue = selectedQueue,
                onQueueSelected = { queue ->
                    selectedQueue = queue
                }
            )

            // Issues list
            when (val state = uiState) {
                is UiState.Idle -> {
                    LoadingState()
                }

                is UiState.Loading -> {
                    LoadingState()
                }

                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        EmptyIssuesState(selectedQueue = selectedQueue)
                    } else {
                        IssuesList(
                            issues = state.data,
                            onIssueClick = onNavigateToIssueDetail,
                            onRefresh = {
                                val queueString = selectedQueue?.name
                                viewModel.loadIssues(workspaceId, queueString)
                            },
                            selectedIssueIds = selectedIssueIds,
                            isSelectionMode = isSelectionMode,
                            onToggleSelection = { issueId ->
                                viewModel.toggleSelection(issueId)
                            },
                            onLongPress = { issueId ->
                                // Enter selection mode and select this issue
                                viewModel.toggleSelection(issueId)
                            }
                        )
                    }
                }

                is UiState.Error -> {
                    ErrorState(
                        message = state.message,
                        onRetry = {
                            val queueString = selectedQueue?.name
                            viewModel.loadIssues(workspaceId, queueString)
                        },
                        errorType = if (state.message.contains("network", ignoreCase = true))
                            ErrorType.NETWORK else ErrorType.GENERIC
                    )
                }
            }
        }
    }

    // T137: Bulk Actions Bottom Sheet
    if (showBulkActionsSheet && isSelectionMode) {
        BulkActionsBottomSheet(
            selectedCount = selectedIssueIds.size,
            workspaceMembers = workspaceMembers,
            onDismiss = { showBulkActionsSheet = false },
            onBulkComment = { comment ->
                viewModel.bulkComment(selectedIssueIds.toList(), comment)
                showBulkActionsSheet = false
            },
            onBulkAssign = { assigneeId ->
                viewModel.bulkAssign(selectedIssueIds.toList(), assigneeId)
                showBulkActionsSheet = false
            },
            onBulkStatusChange = { status ->
                viewModel.bulkUpdateStatus(selectedIssueIds.toList(), status.name)
                showBulkActionsSheet = false
            }
        )
    }
}

@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IssuesList(
    issues: List<com.daylink.app.domain.models.Issue>,
    onIssueClick: (String) -> Unit,
    onRefresh: () -> Unit,
    selectedIssueIds: Set<String>,
    isSelectionMode: Boolean,
    onToggleSelection: (String) -> Unit,
    onLongPress: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    // T150: Pull-to-refresh state
    var isRefreshing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val swipeRefreshState = rememberSwipeRefreshState(isRefreshing)

    // T150: Pull-to-refresh with manual sync
    SwipeRefresh(
        state = swipeRefreshState,
        onRefresh = {
            isRefreshing = true
            // Trigger manual sync via WorkManager
            WorkManagerConfig.triggerManualSync(context)
            // Also reload data from repository
            onRefresh()
            // Stop refreshing after a delay (WorkManager will continue in background)
            scope.launch {
                kotlinx.coroutines.delay(1000)
                isRefreshing = false
            }
        },
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = issues,
                key = { it.id }
            ) { issue ->
                SelectableIssueCard(
                    issue = issue,
                    isSelected = selectedIssueIds.contains(issue.id),
                    isSelectionMode = isSelectionMode,
                    onClick = {
                        if (isSelectionMode) {
                            onToggleSelection(issue.id)
                        } else {
                            onIssueClick(issue.id)
                        }
                    },
                    onLongClick = {
                        onLongPress(issue.id)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SelectableIssueCard(
    issue: com.daylink.app.domain.models.Issue,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .semantics {
                contentDescription = if (isSelected) {
                    "Selected issue: ${issue.title}"
                } else {
                    "Issue: ${issue.title}, Severity: ${issue.severity.name}, Impact: ${issue.impact.name}"
                }
            },
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // T136: Checkbox in selection mode
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = null, // Handled by card click
                    modifier = Modifier.semantics {
                        contentDescription = if (isSelected) "Issue selected" else "Issue not selected"
                    }
                )
            }

            // Issue content
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header: Title and Severity Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = issue.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    SeverityBadge(severity = issue.severity)
                }

                // Badges Row: Queue, Impact, Status
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    QueueBadge(queue = issue.queue)
                    ImpactBadge(impact = issue.impact)
                }

                // Timestamp and Comment Count
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formatTimestamp(issue.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )

                    if (issue.commentCount > 0) {
                        Text(
                            text = "${issue.commentCount} comments",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun formatTimestamp(timestamp: kotlinx.datetime.Instant): String {
    val date = java.util.Date(timestamp.toEpochMilliseconds())
    val now = java.util.Date()
    val diffMs = now.time - date.time

    return when {
        diffMs < 60_000 -> "Just now"
        diffMs < 3600_000 -> "${diffMs / 60_000}m ago"
        diffMs < 86400_000 -> "${diffMs / 3600_000}h ago"
        diffMs < 604800_000 -> "${diffMs / 86400_000}d ago"
        else -> java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault()).format(date)
    }
}

@Composable
private fun EmptyIssuesState(
    selectedQueue: IssueQueue?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Column(
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Text(
                text = if (selectedQueue != null) {
                    "No ${selectedQueue.name.lowercase().replace('_', ' ')} issues"
                } else {
                    "No issues yet"
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "Tap + to create your first issue",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
