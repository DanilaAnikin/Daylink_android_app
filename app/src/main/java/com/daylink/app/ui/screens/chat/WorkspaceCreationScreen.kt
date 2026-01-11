package com.daylink.app.ui.screens.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController

/**
 * WorkspaceCreationScreen for creating new group chats
 *
 * Features:
 * - TextField for group name (required, max 255 chars)
 * - Member selection with search field (max 99 + creator = 100)
 * - Selected members list (show count, removable chips)
 * - "Create" button (disabled if name empty or >99 members)
 * - Error handling with Snackbar
 * - Capacity validation: "Group at capacity (100 members max)"
 *
 * Requirements: FR-011, FR-012
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceCreationScreen(
    navController: NavController,
    viewModel: WorkspaceCreationViewModel = hiltViewModel()
) {
    val workspaceName by viewModel.workspaceName.collectAsState()
    val selectedMembers by viewModel.selectedMembers.collectAsState()
    val nameError by viewModel.nameError.collectAsState()
    val error by viewModel.error.collectAsState()
    val isCreating by viewModel.isCreating.collectAsState()
    val isWorkspaceNameValid by viewModel.isWorkspaceNameValid.collectAsState()
    val canAddMoreMembers by viewModel.canAddMoreMembers.collectAsState()
    val memberCountDisplay by viewModel.memberCountDisplay.collectAsState()
    val isCreateButtonEnabled by viewModel.isCreateButtonEnabled.collectAsState()
    val memberSearchQuery by viewModel.memberSearchQuery.collectAsState()
    val memberSearchResults by viewModel.memberSearchResults.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Create Group", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = memberCountDisplay,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )

                    Button(
                        onClick = {
                            viewModel.createWorkspaceAndNavigate(
                                onSuccess = { workspaceId ->
                                    navController.navigate("workspace/$workspaceId") {
                                        popUpTo("chat_list") { inclusive = false }
                                    }
                                },
                                onError = { errorMsg ->
                                    // Error will be shown via snackbar from error state
                                }
                            )
                        },
                        enabled = isCreateButtonEnabled && !isCreating
                    ) {
                        if (isCreating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Create")
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(16.dp))

                // Group name field
                OutlinedTextField(
                    value = workspaceName,
                    onValueChange = { viewModel.updateWorkspaceName(it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Group Name") },
                    placeholder = { Text("e.g., Project Team") },
                    isError = nameError != null,
                    supportingText = {
                        if (nameError != null) {
                            Text(nameError!!, color = MaterialTheme.colorScheme.error)
                        } else {
                            Text("Required, max 255 characters")
                        }
                    },
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Member selection section
                Text(
                    text = "Add Members",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "You can add up to 99 members (you'll be added automatically as the group creator)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Member search field
                OutlinedTextField(
                    value = memberSearchQuery,
                    onValueChange = { viewModel.updateMemberSearchQuery(it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Search members...") },
                    enabled = canAddMoreMembers,
                    placeholder = { Text("Type to search users") },
                    singleLine = true
                )

                if (!canAddMoreMembers) {
                    Text(
                        text = "Group at capacity (100 members max)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            // Member search results
            if (memberSearchQuery.isNotEmpty() && memberSearchResults.isNotEmpty()) {
                item {
                    Text(
                        text = "Search Results",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                items(memberSearchResults) { user ->
                    MemberSearchResultItem(
                        user = user,
                        isAlreadySelected = selectedMembers.contains(user.id.toString()),
                        onSelect = {
                            viewModel.addMember(user.id.toString())
                            viewModel.updateMemberSearchQuery("") // Clear search after selection
                        },
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))

                // Selected members section
                if (selectedMembers.isNotEmpty()) {
                    Text(
                        text = "Selected Members (${selectedMembers.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // Selected members list
            items(selectedMembers) { userId ->
                SelectedMemberChip(
                    userId = userId,
                    onRemove = { viewModel.removeMember(userId) }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            item {
                if (selectedMembers.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = { viewModel.clearMembers() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear All")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // Show error snackbar
        error?.let { errorMsg ->
            LaunchedEffect(errorMsg) {
                snackbarHostState.showSnackbar(
                    message = errorMsg,
                    duration = SnackbarDuration.Short
                )
                viewModel.clearError()
            }
        }
    }
}

@Composable
private fun MemberSearchResultItem(
    user: com.daylink.app.data.chat.User,
    isAlreadySelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (!isAlreadySelected) {
                    Modifier.clickable(onClick = onSelect)
                } else {
                    Modifier
                }
            ),
        shape = MaterialTheme.shapes.small,
        color = if (isAlreadySelected) {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        tonalElevation = if (!isAlreadySelected) 1.dp else 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // User avatar placeholder
            Surface(
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = user.firstName.firstOrNull()?.uppercase() ?: "?",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = user.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }

            if (isAlreadySelected) {
                Text(
                    text = "Selected",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun SelectedMemberChip(
    userId: String,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // TODO: Fetch user name from UserDao
            Text(
                text = "User $userId", // Placeholder
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove",
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
