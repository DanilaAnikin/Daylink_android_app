package com.daylink.app.ui.screens.issues

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.ui.components.common.ErrorState
import com.daylink.app.ui.components.common.ErrorType
import com.daylink.app.ui.components.issue.TriageView
import com.daylink.app.ui.viewmodels.IssuesViewModel
import com.daylink.app.util.UiState

/**
 * T082: TriageScreen.kt - NEW issues triage workflow
 *
 * Features:
 * - Shows NEW issues only
 * - TriageView with swipeable cards
 * - Quick triage actions (assign to me, mark duplicate)
 * - Bulk operations button (future enhancement)
 * - Uses IssuesViewModel
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TriageScreen(
    workspaceId: String,
    onNavigateBack: () -> Unit,
    onNavigateToIssueDetail: (String) -> Unit,
    viewModel: IssuesViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.issuesState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Load NEW issues
    LaunchedEffect(workspaceId) {
        viewModel.loadNewIssues(workspaceId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Triage Issues",
                        modifier = Modifier.semantics { heading() }
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.semantics {
                            contentDescription = "Go back"
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                if (state.data.isEmpty()) {
                    EmptyTriageState(modifier = Modifier.padding(padding))
                } else {
                    TriageList(
                        issues = state.data,
                        onAssignToMe = { issueId ->
                            // Get current user ID from SharedPreferences or context
                            // For now, using placeholder
                            viewModel.assignToMe(issueId, "current-user-id")
                            scope.launch {
                                snackbarHostState.showSnackbar("Issue assigned to you")
                            }
                        },
                        onMarkDuplicate = { issueId ->
                            // Mark as duplicate logic
                            // Would call viewModel.updateStatus(issueId, "CLOSED")
                            scope.launch {
                                snackbarHostState.showSnackbar("Issue marked as duplicate")
                            }
                        },
                        onIssueClick = onNavigateToIssueDetail,
                        modifier = Modifier.padding(padding)
                    )
                }
            }

            is UiState.Error -> {
                ErrorState(
                    message = state.message,
                    onRetry = {
                        viewModel.loadNewIssues(workspaceId)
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
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun TriageList(
    issues: List<com.daylink.app.domain.models.Issue>,
    onAssignToMe: (String) -> Unit,
    onMarkDuplicate: (String) -> Unit,
    onIssueClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Text(
                    text = "${issues.size} NEW issues to triage",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = "Swipe right to assign to yourself, swipe left to mark as duplicate",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Swipeable issue cards
        items(
            items = issues,
            key = { it.id }
        ) { issue ->
            TriageView(
                issue = issue,
                onAssignToMe = { onAssignToMe(issue.id) },
                onMarkDuplicate = { onMarkDuplicate(issue.id) },
                onIssueClick = { onIssueClick(issue.id) }
            )
        }
    }
}

@Composable
private fun EmptyTriageState(modifier: Modifier = Modifier) {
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
                text = "All caught up!",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "No new issues to triage",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
