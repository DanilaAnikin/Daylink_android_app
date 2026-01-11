package com.daylink.app.ui.screens.projects

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.*
import com.google.accompanist.swiperefresh.SwipeRefresh
import com.google.accompanist.swiperefresh.rememberSwipeRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import android.content.Context
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.data.local.enums.ProjectStatus
import com.daylink.app.ui.components.ReadOnlyIndicator
import com.daylink.app.ui.components.common.ErrorState
import com.daylink.app.ui.components.common.ErrorType
import com.daylink.app.ui.components.common.OfflineIndicatorBadge
import com.daylink.app.ui.components.common.ProjectCardSkeleton
import com.daylink.app.ui.components.project.ProjectCard
import com.daylink.app.network.models.WorkspaceRole
import com.daylink.app.ui.viewmodels.ProjectsViewModel
import com.daylink.app.ui.viewmodels.WorkspaceViewModel
import com.daylink.app.ui.screens.workspace.WorkspaceSwitcher
import com.daylink.app.util.UiState
import com.daylink.app.util.WorkManagerConfig

/**
 * Projects list screen - Main entry point for projects module.
 * Shows list of projects with pull-to-refresh, filter/sort, and FAB to create new project.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsListScreen(
    workspaceId: String,
    onNavigateToCreateProject: () -> Unit,
    onNavigateToProjectDetail: (String) -> Unit,
    onNavigateToWorkspaceList: () -> Unit = {},
    viewModel: ProjectsViewModel = hiltViewModel(),
    workspaceViewModel: WorkspaceViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
    val isOnline = connectivityManager.activeNetwork != null

    // T060: Get current user role for permission checks
    val currentUserRole by workspaceViewModel.currentUserRole.collectAsState()

    // T062: Show read-only indicator for viewer role
    var showReadOnlyBanner by remember { mutableStateOf(false) }

    // T124: Filter and sort state
    var selectedStatusFilters by remember { mutableStateOf<Set<ProjectStatus>>(emptySet()) }
    var sortOption by remember { mutableStateOf(SortOption.NAME) }
    var showSortDropdown by remember { mutableStateOf(false) }

    // Load projects when workspace changes
    LaunchedEffect(workspaceId) {
        viewModel.loadProjects(workspaceId)
    }

    // T062: Update banner visibility when role changes
    LaunchedEffect(currentUserRole) {
        showReadOnlyBanner = currentUserRole == WorkspaceRole.VIEWER
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    // T042: Show workspace switcher as title
                    Row(
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WorkspaceSwitcher(
                            onNavigateToWorkspaceList = onNavigateToWorkspaceList
                        )
                        Text(
                            text = "/ Projects",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                },
                actions = {
                    // T124: Sort dropdown
                    Box {
                        IconButton(
                            onClick = { showSortDropdown = true },
                            modifier = Modifier.semantics {
                                contentDescription = "Sort projects"
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.FilterList,
                                contentDescription = "Sort"
                            )
                        }

                        DropdownMenu(
                            expanded = showSortDropdown,
                            onDismissRequest = { showSortDropdown = false }
                        ) {
                            SortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        sortOption = option
                                        showSortDropdown = false
                                    },
                                    leadingIcon = if (sortOption == option) {
                                        { Icon(Icons.Default.FilterList, contentDescription = null) }
                                    } else null
                                )
                            }
                        }
                    }

                    // T149: Offline indicator badge
                    OfflineIndicatorBadge(
                        isOnline = isOnline,
                        pendingChangesCount = 0 // TODO: Get from OutboxDao
                    )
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
                onClick = onNavigateToCreateProject,
                containerColor = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Create new project"
                )
            }
        },
        modifier = modifier
    ) { padding ->
        when (val state = uiState) {
            is UiState.Idle -> {
                LoadingState(modifier = Modifier.padding(padding))
            }

            is UiState.Loading -> {
                LoadingState(modifier = Modifier.padding(padding))
            }

            is UiState.Success -> {
                // T124: Apply client-side filtering and sorting
                val filteredAndSortedProjects = state.data
                    .filter { project ->
                        selectedStatusFilters.isEmpty() || project.status in selectedStatusFilters
                    }
                    .let { projects ->
                        when (sortOption) {
                            SortOption.NAME -> projects.sortedBy { it.title }
                            SortOption.PRIORITY -> projects.sortedByDescending { it.priority.ordinal }
                            SortOption.PROGRESS -> projects.sortedByDescending { it.progress }
                        }
                    }

                Column(modifier = Modifier.padding(padding)) {
                    // T062: Show read-only indicator banner
                    ReadOnlyIndicator(
                        visible = showReadOnlyBanner,
                        onDismiss = { showReadOnlyBanner = false }
                    )

                    // T124: Filter chip row
                    FilterChipRow(
                        selectedStatuses = selectedStatusFilters,
                        onStatusToggle = { status ->
                            selectedStatusFilters = if (status in selectedStatusFilters) {
                                selectedStatusFilters - status
                            } else {
                                selectedStatusFilters + status
                            }
                        },
                        onClearAll = { selectedStatusFilters = emptySet() }
                    )

                    ProjectsList(
                        projects = filteredAndSortedProjects,
                        onProjectClick = onNavigateToProjectDetail,
                        onRefresh = {
                            viewModel.loadProjects(workspaceId)
                        }
                    )
                }
            }

            is UiState.Error -> {
                ErrorState(
                    message = state.message,
                    onRetry = {
                        viewModel.loadProjects(workspaceId)
                    },
                    errorType = if (state.message.contains("network", ignoreCase = true))
                        ErrorType.NETWORK else ErrorType.GENERIC,
                    modifier = Modifier.padding(padding)
                )
            }
        }
    }
}

@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(5) {
            ProjectCardSkeleton()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProjectsList(
    projects: List<com.daylink.app.domain.models.Project>,
    onProjectClick: (String) -> Unit,
    onRefresh: () -> Unit,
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
        if (projects.isEmpty()) {
            EmptyProjectsState(modifier = Modifier.fillMaxSize())
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = projects,
                    key = { it.id }
                ) { project ->
                    ProjectCard(
                        project = project,
                        onClick = { onProjectClick(project.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyProjectsState(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Column(
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "No projects yet",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "Tap + to create your first project",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * T124: Filter chip row for project status filtering
 */
@Composable
private fun FilterChipRow(
    selectedStatuses: Set<ProjectStatus>,
    onStatusToggle: (ProjectStatus) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics {
                contentDescription = "Filter projects by status. ${selectedStatuses.size} filters active"
            },
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Show "All" chip when filters are active
        if (selectedStatuses.isNotEmpty()) {
            item {
                FilterChip(
                    selected = false,
                    onClick = onClearAll,
                    label = { Text("All (Clear)") },
                    modifier = Modifier.semantics {
                        contentDescription = "Clear all filters"
                    }
                )
            }
        }

        // Status filter chips
        items(ProjectStatus.entries.toList()) { status ->
            FilterChip(
                selected = status in selectedStatuses,
                onClick = { onStatusToggle(status) },
                label = { Text(status.name.replace('_', ' ')) },
                modifier = Modifier.semantics {
                    contentDescription = if (status in selectedStatuses) {
                        "Remove ${status.name.lowercase()} filter"
                    } else {
                        "Add ${status.name.lowercase()} filter"
                    }
                }
            )
        }
    }
}

/**
 * T124: Sort options for projects
 */
enum class SortOption(val label: String) {
    NAME("Name"),
    PRIORITY("Priority"),
    PROGRESS("Progress")
}
