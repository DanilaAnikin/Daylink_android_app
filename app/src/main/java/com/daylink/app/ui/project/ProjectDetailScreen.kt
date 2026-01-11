package com.daylink.app.ui.project

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.data.local.enums.DatabaseViewType
import com.daylink.app.ui.database.*
import com.daylink.app.ui.viewmodels.ProjectDetailViewModel
import com.daylink.app.util.UiState

/**
 * ProjectDetailScreen.kt - Project detail screen with database views
 *
 * Part of Feature 020: Phase 6 - User Story 4 (Manage Projects and Issues)
 * Task: T100
 *
 * Displays project details with multiple database views for issues:
 * - Table: Spreadsheet-like view
 * - Board: Kanban board
 * - Calendar: Calendar grid
 * - Gallery: Card gallery
 * - List: Compact list
 *
 * Features:
 * - View switcher for changing between views
 * - Reactive state from ViewModel
 * - Integration with ProjectDetailViewModel
 *
 * **Architecture**: MVVM pattern with Jetpack Compose
 * **Performance**: Lazy loading, virtualized scrolling
 *
 * @param projectId UUID of the project to display
 * @param onNavigateBack Callback to navigate back
 * @param onIssueClick Callback when user clicks an issue
 * @param viewModel Hilt-injected ViewModel
 *
 * @since 2025-10-19
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectDetailScreen(
    projectId: String,
    onNavigateBack: () -> Unit,
    onIssueClick: (String) -> Unit = {},
    viewModel: ProjectDetailViewModel = hiltViewModel()
) {
    // Load project on first composition
    LaunchedEffect(projectId) {
        viewModel.loadProject(projectId)
    }

    // Collect state
    val projectState by viewModel.projectState.collectAsState()
    val currentView by viewModel.currentDatabaseView.collectAsState()
    val filteredIssues by viewModel.filteredIssues.collectAsState()
    val issuesByStatus by viewModel.issuesByStatus.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    when (val state = projectState) {
                        is UiState.Success -> Text(state.data?.title ?: "Project")
                        else -> Text("Project Details")
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // View switcher
            val selectedViewType = currentView?.viewType ?: DatabaseViewType.TABLE
            DatabaseViewSwitcher(
                currentView = selectedViewType,
                onViewChange = { viewType ->
                    viewModel.switchView(viewType)
                }
            )

            // Content based on selected view
            when (selectedViewType) {
                DatabaseViewType.TABLE -> {
                    val visibleColumns = listOf(
                        "title", "status", "severity", "assignee", "created_at"
                    )
                    TableView(
                        issues = filteredIssues,
                        visibleColumns = visibleColumns,
                        onIssueClick = { issue -> onIssueClick(issue.id) }
                    )
                }

                DatabaseViewType.BOARD -> {
                    BoardView(
                        issuesByStatus = issuesByStatus,
                        onIssueMoved = { issueId, newStatus ->
                            viewModel.moveIssue(issueId, newStatus)
                        },
                        onIssueClick = { issue -> onIssueClick(issue.id) }
                    )
                }

                DatabaseViewType.CALENDAR -> {
                    CalendarView(
                        issues = filteredIssues,
                        onDateClick = { date, issues ->
                            // Handle date click (future enhancement)
                        }
                    )
                }

                DatabaseViewType.GALLERY -> {
                    GalleryView(
                        issues = filteredIssues,
                        onIssueClick = { issue -> onIssueClick(issue.id) }
                    )
                }

                DatabaseViewType.LIST -> {
                    ListView(
                        issues = filteredIssues,
                        onIssueClick = { issue -> onIssueClick(issue.id) }
                    )
                }
            }
        }
    }
}
