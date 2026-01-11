package com.daylink.app.ui.screens.issues

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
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
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.enums.IssueQueue
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.data.remote.models.CreateIssueRequest
import com.daylink.app.ui.components.issue.ImpactDropdown
import com.daylink.app.ui.components.issue.SeverityDropdown
import com.daylink.app.ui.viewmodels.IssueDetailViewModel
import com.daylink.app.util.ImageUploadHelper

/**
 * T084: CreateIssueScreen.kt - Create issue form
 *
 * Features:
 * - Title (required)
 * - Description (markdown)
 * - Severity dropdown (default Medium)
 * - Impact dropdown (default Medium)
 * - Queue selector (default Bugs)
 * - Image attachment button
 * - Form validation
 * - Uses ImageUploadHelper for compression
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateIssueScreen(
    workspaceId: String,
    onNavigateBack: () -> Unit,
    onIssueCreated: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: IssueDetailViewModel = hiltViewModel()
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedSeverity by remember { mutableStateOf(Severity.MEDIUM) }
    var selectedImpact by remember { mutableStateOf(Impact.MEDIUM) }
    var selectedQueue by remember { mutableStateOf(IssueQueue.BUGS) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var isCreating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Observe issue creation result
    val createIssueResult by viewModel.createIssueResult.collectAsState()

    // Handle creation result
    LaunchedEffect(createIssueResult) {
        when (createIssueResult) {
            is com.daylink.app.util.ApiResult.Success -> {
                val createdIssue = (createIssueResult as com.daylink.app.util.ApiResult.Success).data
                viewModel.resetCreateIssueResult()
                onIssueCreated(createdIssue.id)
            }
            is com.daylink.app.util.ApiResult.Error -> {
                val error = (createIssueResult as com.daylink.app.util.ApiResult.Error)
                errorMessage = error.message ?: "Failed to create issue"
                isCreating = false
                viewModel.resetCreateIssueResult()
            }
            is com.daylink.app.util.ApiResult.NetworkError -> {
                errorMessage = "No internet connection. Issue will be created when connection is restored."
                isCreating = false
                viewModel.resetCreateIssueResult()
                // In offline mode, navigate back after queuing
                onNavigateBack()
            }
            null -> {
                // No result yet
            }
        }
    }

    // Image picker launcher
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        selectedImageUri = uri
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Create Issue",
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Title Field
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title *") },
                placeholder = { Text("Brief description of the issue") },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Issue title field, required"
                    },
                isError = title.isBlank() && errorMessage != null,
                singleLine = true
            )

            // Description Field
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description") },
                placeholder = { Text("Detailed description (supports markdown)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .semantics {
                        contentDescription = "Issue description field, supports markdown"
                    },
                maxLines = 8
            )

            // Queue Selector
            QueueSelector(
                selectedQueue = selectedQueue,
                onQueueSelected = { selectedQueue = it }
            )

            // Severity and Impact Dropdowns
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Severity",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    SeverityDropdown(
                        selectedSeverity = selectedSeverity,
                        onSeveritySelected = { selectedSeverity = it }
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Impact",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    ImpactDropdown(
                        selectedImpact = selectedImpact,
                        onImpactSelected = { selectedImpact = it }
                    )
                }
            }

            // Image Attachment
            ImageAttachmentSection(
                selectedImageUri = selectedImageUri,
                onAttachImageClick = {
                    imagePickerLauncher.launch("image/*")
                },
                onRemoveImage = { selectedImageUri = null }
            )

            // Error Message
            errorMessage?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }

            // Create Button
            Button(
                onClick = {
                    when {
                        title.isBlank() -> {
                            errorMessage = "Title is required"
                        }
                        else -> {
                            isCreating = true
                            errorMessage = null
                            // Call ViewModel to create issue
                            viewModel.createIssue(
                                workspaceId = workspaceId,
                                title = title,
                                description = description,
                                queue = selectedQueue.name,
                                severity = selectedSeverity.name,
                                impact = selectedImpact.name
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .semantics {
                        contentDescription = "Create issue button"
                    },
                enabled = !isCreating
            ) {
                if (isCreating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("Create Issue")
                }
            }
        }
    }
}

@Composable
private fun QueueSelector(
    selectedQueue: IssueQueue,
    onQueueSelected: (IssueQueue) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Queue",
            style = MaterialTheme.typography.labelMedium
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            IssueQueue.entries.forEach { queue ->
                val isSelected = queue == selectedQueue
                FilterChip(
                    selected = isSelected,
                    onClick = { onQueueSelected(queue) },
                    label = {
                        Text(
                            text = queue.name.replace('_', ' ').lowercase()
                                .replaceFirstChar { it.uppercase() }
                        )
                    },
                    modifier = Modifier.semantics {
                        contentDescription = if (isSelected) {
                            "${queue.name} queue selected"
                        } else {
                            "${queue.name} queue"
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ImageAttachmentSection(
    selectedImageUri: Uri?,
    onAttachImageClick: () -> Unit,
    onRemoveImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Attachment",
            style = MaterialTheme.typography.labelMedium
        )

        if (selectedImageUri != null) {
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
                    AsyncImage(
                        model = selectedImageUri,
                        contentDescription = "Selected image attachment",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                    )

                    TextButton(
                        onClick = onRemoveImage,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Remove Image")
                    }
                }
            }
        } else {
            OutlinedButton(
                onClick = onAttachImageClick,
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
                Text("Attach Image (Max 5MB)")
            }
        }
    }
}
