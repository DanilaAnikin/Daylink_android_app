// ui/screens/chat/CreateRoomScreen.kt
package com.daylink.app.ui.screens.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.ui.viewmodels.chat.CreateRoomViewModel
import com.daylink.app.ui.viewmodels.chat.SpaceFilterViewModel
import timber.log.Timber

/**
 * Create room screen
 *
 * Material Design 3 form for creating new chat rooms with:
 * - Name input (required, max 200 chars)
 * - Topic input (optional, max 500 chars)
 * - Workspace/space dropdown selector
 * - Retention policy selector
 * - Form validation with error display
 *
 * ## Feature 096: Android Chat Frontend - Phase 4
 * Room creation and management UI.
 *
 * ## Features
 * - T050: Material Design 3 UI components
 * - T051: Form validation display
 * - T052: Workspace/space selector
 * - T053: Room creation flow with success navigation
 *
 * ## UI Components
 * - TextField for name (required, with error state)
 * - TextField for topic (optional)
 * - DropdownMenu for space selection
 * - SegmentedButton for retention policy
 * - Loading state during creation
 * - Snackbar for error messages
 *
 * @param workspaceId Current workspace UUID
 * @param onRoomCreated Callback when room is created successfully (navigates back)
 * @param onNavigateBack Callback to navigate back to room list
 * @param modifier Compose modifier
 * @param viewModel ViewModel instance (injected via Hilt)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateRoomScreen(
    workspaceId: String,
    onRoomCreated: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CreateRoomViewModel = hiltViewModel(),
    spaceFilterViewModel: SpaceFilterViewModel = hiltViewModel()
) {
    // Collect state
    val roomName by viewModel.roomName.collectAsState()
    val roomTopic by viewModel.roomTopic.collectAsState()
    val selectedSpaceId by viewModel.selectedSpaceId.collectAsState()
    val retentionPolicyDays by viewModel.retentionPolicyDays.collectAsState()
    val nameError by viewModel.nameError.collectAsState()
    val topicError by viewModel.topicError.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val createdRoom by viewModel.createdRoom.collectAsState()
    val availableSpaces by viewModel.availableSpaces.collectAsState()

    // Get active space filter (T084 - Phase 7)
    val activeSpaceId by spaceFilterViewModel.selectedSpaceId.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    // Initialize ViewModel with active space filter (T084)
    LaunchedEffect(workspaceId) {
        viewModel.initialize(workspaceId, activeSpaceId)
    }

    // Navigate back on successful creation (T053)
    LaunchedEffect(createdRoom) {
        createdRoom?.let {
            Timber.d("CreateRoomScreen: Room created, navigating back")
            onRoomCreated()
        }
    }

    // Show error snackbar
    LaunchedEffect(errorMessage) {
        errorMessage?.let { error ->
            snackbarHostState.showSnackbar(error)
            viewModel.clearError()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Create Room",
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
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
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Room name input (required, max 200 chars) - T051
            OutlinedTextField(
                value = roomName,
                onValueChange = { viewModel.updateRoomName(it) },
                label = { Text("Room Name *") },
                placeholder = { Text("e.g., Engineering Team") },
                supportingText = {
                    if (nameError != null) {
                        Text(nameError!!)
                    } else {
                        Text("Required, max 200 characters")
                    }
                },
                isError = nameError != null,
                singleLine = true,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            )

            // Room topic input (optional, max 500 chars) - T051
            OutlinedTextField(
                value = roomTopic,
                onValueChange = { viewModel.updateRoomTopic(it) },
                label = { Text("Topic") },
                placeholder = { Text("e.g., Discuss engineering projects") },
                supportingText = {
                    if (topicError != null) {
                        Text(topicError!!)
                    } else {
                        Text("Optional, max 500 characters")
                    }
                },
                isError = topicError != null,
                maxLines = 3,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            )

            // Space selector (T052)
            var spaceDropdownExpanded by remember { mutableStateOf(false) }

            ExposedDropdownMenuBox(
                expanded = spaceDropdownExpanded,
                onExpandedChange = { spaceDropdownExpanded = !spaceDropdownExpanded }
            ) {
                OutlinedTextField(
                    value = availableSpaces.find { it.id == selectedSpaceId }?.name ?: "Workspace-level room",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Space") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = spaceDropdownExpanded) },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor()
                )

                ExposedDropdownMenu(
                    expanded = spaceDropdownExpanded,
                    onDismissRequest = { spaceDropdownExpanded = false }
                ) {
                    // Workspace-level option
                    DropdownMenuItem(
                        text = { Text("Workspace-level room") },
                        onClick = {
                            viewModel.selectSpace(null)
                            spaceDropdownExpanded = false
                        }
                    )

                    // Space options
                    availableSpaces.forEach { space ->
                        DropdownMenuItem(
                            text = { Text(space.name) },
                            onClick = {
                                viewModel.selectSpace(space.id)
                                spaceDropdownExpanded = false
                            }
                        )
                    }
                }
            }

            // Retention policy selector
            Text(
                text = "Message Retention",
                style = MaterialTheme.typography.titleMedium
            )

            val retentionOptions = listOf(
                null to "Forever",
                30 to "30 days",
                90 to "90 days",
                365 to "1 year"
            )

            retentionOptions.forEach { (days, label) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RadioButton(
                        selected = retentionPolicyDays == days,
                        onClick = { viewModel.selectRetentionPolicy(days) },
                        enabled = !isLoading
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Create button (T053)
            Button(
                onClick = { viewModel.createRoom() },
                enabled = !isLoading && roomName.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Creating...")
                } else {
                    Text("Create Room")
                }
            }
        }
    }
}
