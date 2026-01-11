package com.daylink.app.ui.screens.projects

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Edit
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
import coil3.compose.AsyncImage
import com.daylink.app.data.chat.User
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.local.enums.TaskStatus
import com.daylink.app.domain.models.Task
import com.daylink.app.ui.components.common.CommentThread
import com.daylink.app.ui.components.common.OfflineIndicatorBadge
import com.daylink.app.ui.components.project.AssigneeAvatar
import com.daylink.app.ui.components.project.PriorityBadge
import com.daylink.app.ui.components.project.TaskItem
import com.daylink.app.ui.viewmodels.TaskDetailViewModel
import com.daylink.app.util.ImageUploadHelper
import com.daylink.app.util.MentionParser
import com.daylink.app.util.UiState
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * T062: TaskDetailScreen.kt - Detail screen with subtasks
 *
 * Features:
 * - Task header (title, status dropdown, assignee)
 * - Description display (markdown rendering placeholder)
 * - Subtasks list (recursive up to 3 levels per FR-013)
 * - Comments section (placeholder)
 * - Edit task functionality
 * - Status change dropdown
 * - Accessibility support
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailScreen(
    taskId: String,
    onNavigateBack: () -> Unit,
    onEditTask: () -> Unit,
    onNavigateToSubtask: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TaskDetailViewModel = hiltViewModel()
) {
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var commentText by remember { mutableStateOf("") }
    var isUploadingImage by remember { mutableStateOf(false) }
    var uploadedImageUrl by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val connectivityManager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
    val isOnline = connectivityManager.activeNetwork != null

    // Image picker launcher
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            // Compress image
            val compressedFile = ImageUploadHelper.compressImage(context, it)
            if (compressedFile != null) {
                isUploadingImage = true
                viewModel.uploadImage(compressedFile)
            }
        }
    }

    // Load task details and comments
    LaunchedEffect(taskId) {
        viewModel.loadTask(taskId)
        viewModel.loadComments(taskId)
    }

    val taskState by viewModel.uiState.collectAsState()
    val commentsState by viewModel.commentsState.collectAsState()
    val imageUploadState by viewModel.imageUploadState.collectAsState()
    val addCommentState by viewModel.addCommentState.collectAsState()

    // T134: Workspace members for reassignment
    val workspaceMembers by viewModel.workspaceMembers.collectAsState()
    val reassignState by viewModel.updateTaskState.collectAsState()

    // Handle image upload result
    LaunchedEffect(imageUploadState) {
        when (val state = imageUploadState) {
            is UiState.Success -> {
                isUploadingImage = false
                uploadedImageUrl = state.data
                snackbarHostState.showSnackbar("Image uploaded successfully")
                viewModel.resetImageUploadState()
            }
            is UiState.Error -> {
                isUploadingImage = false
                snackbarHostState.showSnackbar("Failed to upload image: ${state.message}")
                viewModel.resetImageUploadState()
            }
            else -> {}
        }
    }

    // Handle add comment result
    LaunchedEffect(addCommentState) {
        when (val state = addCommentState) {
            is UiState.Success -> {
                commentText = ""
                snackbarHostState.showSnackbar("Comment added successfully")
                viewModel.resetAddCommentState()
            }
            is UiState.Error -> {
                snackbarHostState.showSnackbar("Failed to add comment: ${state.message}")
                viewModel.resetAddCommentState()
            }
            else -> {}
        }
    }

    // T134: Handle reassignment result
    LaunchedEffect(reassignState) {
        when (val state = reassignState) {
            is UiState.Success -> {
                val assigneeName = state.data.assignee?.displayName ?: "Unknown"
                snackbarHostState.showSnackbar("Task reassigned to $assigneeName")
                viewModel.resetUpdateState()
            }
            is UiState.Error -> {
                snackbarHostState.showSnackbar("Failed to reassign task: ${state.message}")
                viewModel.resetUpdateState()
            }
            else -> {}
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Task Details",
                        modifier = Modifier.semantics {
                            contentDescription = "Task Details screen"
                            heading()
                        }
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.semantics {
                            contentDescription = "Back button"
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onEditTask,
                        modifier = Modifier.semantics {
                            contentDescription = "Edit task button"
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit task"
                        )
                    }

                    // T149: Offline indicator badge
                    OfflineIndicatorBadge(
                        isOnline = isOnline,
                        pendingChangesCount = 0 // TODO: Get from OutboxDao
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when (val state = taskState) {
                is UiState.Idle -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = androidx.compose.ui.Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                is UiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = androidx.compose.ui.Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                is UiState.Error -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = androidx.compose.ui.Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "Error: ${state.message}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                            Button(onClick = { viewModel.loadTask(taskId) }) {
                                Text("Retry")
                            }
                        }
                    }
                }

                is UiState.Success -> {
                    val task = state.data
                    if (task != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(24.dp)
                        ) {
                            // Task Header
                            TaskHeader(
                                task = task,
                                onStatusChange = { newStatus ->
                                    viewModel.updateStatus(newStatus.name)
                                },
                                onReassignTask = { newAssigneeId ->
                                    viewModel.reassignTask(newAssigneeId)
                                },
                                workspaceMembers = workspaceMembers
                            )

                            HorizontalDivider()

                            // Task Details Section
                            TaskDetailsSection(task = task)

                            // Description Section
                            if (!task.description.isNullOrBlank()) {
                                DescriptionSection(description = task.description)
                            }

                            // Subtasks Section (recursive up to 3 levels)
                            if (task.subtasks.isNotEmpty()) {
                                SubtasksSection(
                                    subtasks = task.subtasks,
                                    onSubtaskClick = onNavigateToSubtask,
                                    level = 0,
                                    maxLevel = 3
                                )
                            }

                            HorizontalDivider()

                            // T099: Attachments Section
                            AttachmentsSection(
                                uploadedImageUrl = uploadedImageUrl,
                                isUploadingImage = isUploadingImage,
                                onAttachImageClick = {
                                    imagePickerLauncher.launch("image/*")
                                }
                            )

                            HorizontalDivider()

                            // T100: Comments Section
                            CommentsSection(
                                commentsState = commentsState,
                                commentText = commentText,
                                onCommentTextChanged = { commentText = it },
                                onSendComment = {
                                    if (commentText.isNotBlank()) {
                                        val mentions = MentionParser.extractMentions(commentText)
                                        viewModel.saveComment(commentText, mentions)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskHeader(
    task: Task,
    onStatusChange: (TaskStatus) -> Unit,
    onReassignTask: (String) -> Unit,
    workspaceMembers: List<User>
) {
    var showStatusDropdown by remember { mutableStateOf(false) }
    var showMemberPicker by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Title
        Text(
            text = task.title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics {
                heading()
                contentDescription = "Task title: ${task.title}"
            }
        )

        // Status, Priority, and Assignee Row
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            // Status Dropdown
            ExposedDropdownMenuBox(
                expanded = showStatusDropdown,
                onExpandedChange = { showStatusDropdown = !showStatusDropdown }
            ) {
                OutlinedButton(
                    onClick = { showStatusDropdown = !showStatusDropdown },
                    modifier = Modifier.menuAnchor()
                ) {
                    Text(task.status.name.replace('_', ' '))
                }

                ExposedDropdownMenu(
                    expanded = showStatusDropdown,
                    onDismissRequest = { showStatusDropdown = false }
                ) {
                    TaskStatus.entries.forEach { status ->
                        DropdownMenuItem(
                            text = { Text(status.name.replace('_', ' ')) },
                            onClick = {
                                onStatusChange(status)
                                showStatusDropdown = false
                            }
                        )
                    }
                }
            }

            // Priority Badge
            PriorityBadge(priority = task.priority)

            Spacer(modifier = Modifier.weight(1f))

            // T134: Tappable Assignee Chip
            if (task.assignee != null) {
                Card(
                    onClick = { showMemberPicker = true },
                    modifier = Modifier.semantics {
                        contentDescription = "Assigned to ${task.assignee.displayName}. Tap to reassign."
                    },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Text(
                            text = task.assignee.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        AssigneeAvatar(user = task.assignee, size = 32)
                    }
                }
            } else {
                // Unassigned - show assign button
                OutlinedButton(
                    onClick = { showMemberPicker = true },
                    modifier = Modifier.semantics {
                        contentDescription = "Task unassigned. Tap to assign."
                    }
                ) {
                    Text("Assign")
                }
            }
        }
    }

    // T134: Member Picker Dialog
    if (showMemberPicker) {
        com.daylink.app.ui.components.common.WorkspaceMemberPickerDialog(
            members = workspaceMembers,
            selectedUserId = task.assignee?.id?.toString(),
            onMemberSelected = { user ->
                onReassignTask(user.id.toString())
                showMemberPicker = false
            },
            onDismiss = { showMemberPicker = false },
            title = "Assign Task To"
        )
    }
}

@Composable
private fun TaskDetailsSection(task: Task) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Details",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )

        // Due Date
        if (task.dueDate != null) {
            DetailRow(
                label = "Due Date",
                value = task.dueDate.toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
            )
        }

        // Estimated Hours
        if (task.estimatedHours != null) {
            DetailRow(
                label = "Estimated Hours",
                value = "${task.estimatedHours}h"
            )
        }

        // Created/Updated
        DetailRow(
            label = "Created",
            value = task.createdAt.toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
        )
        DetailRow(
            label = "Last Updated",
            value = task.updatedAt.toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun DescriptionSection(description: String) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Description",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            // TODO: Add markdown rendering support
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Composable
private fun SubtasksSection(
    subtasks: List<Task>,
    onSubtaskClick: (String) -> Unit,
    level: Int,
    maxLevel: Int
) {
    if (level >= maxLevel) return

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (level == 0) "Subtasks (${subtasks.size})" else "Nested Subtasks",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(start = (level * 16).dp)
                .semantics { heading() }
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = (level * 16).dp)
        ) {
            Column {
                subtasks.forEachIndexed { index, subtask ->
                    TaskItem(
                        task = subtask,
                        onTaskClick = { onSubtaskClick(subtask.id) },
                        onStatusToggle = { /* Handle status toggle */ },
                        showAssignee = true
                    )

                    // Show nested subtasks recursively
                    if (subtask.subtasks.isNotEmpty() && level < maxLevel - 1) {
                        SubtasksSection(
                            subtasks = subtask.subtasks,
                            onSubtaskClick = onSubtaskClick,
                            level = level + 1,
                            maxLevel = maxLevel
                        )
                    }

                    if (index < subtasks.size - 1) {
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

/**
 * T099: Attachments Section with image upload
 */
@Composable
private fun AttachmentsSection(
    uploadedImageUrl: String?,
    isUploadingImage: Boolean,
    onAttachImageClick: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Attachments",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )

        // Attach Image Button
        OutlinedButton(
            onClick = onAttachImageClick,
            enabled = !isUploadingImage,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "Attach image button. Max size 5MB"
                }
        ) {
            Icon(
                imageVector = Icons.Default.AttachFile,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (isUploadingImage) "Uploading..." else "Attach Image (Max 5MB)")
        }

        // Upload Progress Indicator
        if (isUploadingImage) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Display uploaded image thumbnail
        uploadedImageUrl?.let { url ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Uploaded Image:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AsyncImage(
                        model = url,
                        contentDescription = "Uploaded task attachment",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                    )
                }
            }
        }
    }
}

/**
 * T100: Comments Section with @mention support
 */
@Composable
private fun CommentsSection(
    commentsState: UiState<List<com.daylink.app.data.remote.models.CommentResponse>>,
    commentText: String,
    onCommentTextChanged: (String) -> Unit,
    onSendComment: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Comments",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )

        // Comments List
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
                if (commentsState.data.isEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Text(
                            text = "No comments yet. Be the first to comment!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    CommentThread(comments = commentsState.data)
                }
            }

            is UiState.Error -> {
                Text(
                    text = "Failed to load comments: ${commentsState.message}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        // Add Comment TextField with @mention support
        Card(
            modifier = Modifier.fillMaxWidth(),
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
}
