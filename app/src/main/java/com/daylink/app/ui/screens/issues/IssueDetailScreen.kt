package com.daylink.app.ui.screens.issues

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.data.remote.models.CommentResponse
import com.daylink.app.domain.models.Issue
import com.daylink.app.ui.components.common.CommentThread
import com.daylink.app.ui.components.common.ErrorState
import com.daylink.app.ui.components.common.ErrorType
import com.daylink.app.ui.components.issue.ImpactDropdown
import com.daylink.app.ui.components.issue.QueueBadge
import com.daylink.app.ui.components.issue.SeverityDropdown
import com.daylink.app.ui.viewmodels.IssueDetailViewModel
import com.daylink.app.util.ApiResult
import com.daylink.app.util.MentionParser
import com.daylink.app.util.UiState

/**
 * T083: IssueDetailScreen.kt - Issue detail screen
 *
 * Features:
 * - Issue header (title, severity dropdown, impact dropdown, assignee chip, status badge)
 * - Description (markdown)
 * - CommentThread
 * - Add comment TextField with @mention autocomplete
 * - "Convert to Task" button
 * - Uses IssueDetailViewModel
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IssueDetailScreen(
    issueId: String,
    onNavigateBack: () -> Unit,
    onNavigateToConvertDialog: (String) -> Unit,
    viewModel: IssueDetailViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val issueState by viewModel.issueState.collectAsState()
    val commentsState by viewModel.commentsState.collectAsState()
    val convertTaskResult by viewModel.convertTaskResult.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // Load issue
    LaunchedEffect(issueId) {
        viewModel.loadIssue(issueId)
    }

    // Handle convert to task result
    LaunchedEffect(convertTaskResult) {
        convertTaskResult?.let { result ->
            when (result) {
                is ApiResult.Success -> {
                    snackbarHostState.showSnackbar("Issue converted to task successfully")
                    viewModel.resetConvertTaskResult()
                }
                is ApiResult.Error -> {
                    snackbarHostState.showSnackbar("Failed to convert: ${result.message}")
                    viewModel.resetConvertTaskResult()
                }
                is ApiResult.NetworkError -> {
                    snackbarHostState.showSnackbar("No internet connection")
                    viewModel.resetConvertTaskResult()
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Issue Details",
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
        when (val state = issueState) {
            is UiState.Idle -> {
                LoadingState(modifier = Modifier.padding(padding))
            }

            is UiState.Loading -> {
                LoadingState(modifier = Modifier.padding(padding))
            }

            is UiState.Success -> {
                state.data?.let { issue ->
                    IssueDetailContent(
                        issue = issue,
                        commentsState = commentsState,
                        onSeverityChanged = { severity ->
                            viewModel.updateStatus(severity.name)
                        },
                        onImpactChanged = { impact ->
                            viewModel.updateStatus(impact.name)
                        },
                        onAddComment = { content, mentions ->
                            viewModel.addComment(content, mentions)
                        },
                        onConvertToTask = {
                            onNavigateToConvertDialog(issueId)
                        },
                        modifier = Modifier.padding(padding)
                    )
                } ?: run {
                    ErrorState(
                        message = "Issue not found",
                        onRetry = { viewModel.loadIssue(issueId) },
                        errorType = ErrorType.GENERIC,
                        modifier = Modifier.padding(padding)
                    )
                }
            }

            is UiState.Error -> {
                ErrorState(
                    message = state.message,
                    onRetry = { viewModel.loadIssue(issueId) },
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
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun IssueDetailContent(
    issue: Issue,
    commentsState: UiState<List<CommentResponse>>,
    onSeverityChanged: (Severity) -> Unit,
    onImpactChanged: (Impact) -> Unit,
    onAddComment: (String, List<String>) -> Unit,
    onConvertToTask: () -> Unit,
    modifier: Modifier = Modifier
) {
    var commentText by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Issue Header
        IssueHeader(
            issue = issue,
            onSeverityChanged = onSeverityChanged,
            onImpactChanged = onImpactChanged
        )

        Divider()

        // Description
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Description",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = issue.description ?: "No description provided",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Convert to Task Button
        if (issue.taskId == null) {
            Button(
                onClick = onConvertToTask,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Convert to Task")
            }
        } else {
            Text(
                text = "Converted to task: ${issue.taskId}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Divider()

        // Comments Section
        Text(
            text = "Comments",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )

        when (commentsState) {
            is UiState.Idle -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Success -> {
                CommentThread(comments = commentsState.data)
            }

            is UiState.Error -> {
                Text(
                    text = "Failed to load comments: ${commentsState.message}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        // Add Comment TextField
        AddCommentField(
            commentText = commentText,
            onCommentTextChanged = { commentText = it },
            onSendComment = {
                if (commentText.isNotBlank()) {
                    val mentions = MentionParser.extractMentions(commentText)
                    onAddComment(commentText, mentions)
                    commentText = ""
                }
            }
        )
    }
}

@Composable
private fun IssueHeader(
    issue: Issue,
    onSeverityChanged: (Severity) -> Unit,
    onImpactChanged: (Impact) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Title and Queue Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = issue.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )

            Spacer(modifier = Modifier.width(8.dp))

            QueueBadge(queue = issue.queue)
        }

        // Severity and Impact Dropdowns
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            SeverityDropdown(
                selectedSeverity = issue.severity,
                onSeveritySelected = onSeverityChanged,
                modifier = Modifier.weight(1f)
            )

            ImpactDropdown(
                selectedImpact = issue.impact,
                onImpactSelected = onImpactChanged,
                modifier = Modifier.weight(1f)
            )
        }

        // Status and Assignee
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusChip(status = issue.status)

            // Display assignee name if available, otherwise show generic "Assigned" text
            if (issue.assignee != null) {
                Text(
                    text = "Assigned to ${issue.assignee.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (issue.assigneeId != null) {
                // Fallback if assignee data not yet loaded
                Text(
                    text = "Assigned",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatusChip(
    status: com.daylink.app.data.local.enums.IssueStatus,
    modifier: Modifier = Modifier
) {
    val (backgroundColor, textColor) = when (status) {
        com.daylink.app.data.local.enums.IssueStatus.NEW -> androidx.compose.ui.graphics.Color(0xFFFFCC00) to androidx.compose.ui.graphics.Color.Black
        com.daylink.app.data.local.enums.IssueStatus.TRIAGED -> androidx.compose.ui.graphics.Color(0xFF007AFF) to androidx.compose.ui.graphics.Color.White
        com.daylink.app.data.local.enums.IssueStatus.ASSIGNED -> androidx.compose.ui.graphics.Color(0xFF34C759) to androidx.compose.ui.graphics.Color.White
        com.daylink.app.data.local.enums.IssueStatus.IN_PROGRESS -> androidx.compose.ui.graphics.Color(0xFFFF9500) to androidx.compose.ui.graphics.Color.White
        com.daylink.app.data.local.enums.IssueStatus.RESOLVED -> androidx.compose.ui.graphics.Color(0xFF8E8E93) to androidx.compose.ui.graphics.Color.White
        com.daylink.app.data.local.enums.IssueStatus.CLOSED -> androidx.compose.ui.graphics.Color(0xFF8E8E93) to androidx.compose.ui.graphics.Color.White
    }

    Surface(
        color = backgroundColor,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Text(
            text = status.name.replace('_', ' '),
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun AddCommentField(
    commentText: String,
    onCommentTextChanged: (String) -> Unit,
    onSendComment: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = commentText,
                onValueChange = onCommentTextChanged,
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = "Add comment text field. Use @ to mention team members"
                    },
                placeholder = { Text("Add comment (use @username to mention)") },
                maxLines = 4
            )

            IconButton(
                onClick = onSendComment,
                enabled = commentText.isNotBlank(),
                modifier = Modifier.semantics {
                    contentDescription = "Send comment button"
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = "Send comment"
                )
            }
        }
    }
}
