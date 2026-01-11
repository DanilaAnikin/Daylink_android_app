// ui/screens/chat/RoomMemberManagementScreen.kt
package com.daylink.app.ui.screens.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.data.chat.entity.RoomMembershipEntity
import com.daylink.app.ui.viewmodels.chat.RoomMemberManagementViewModel

/**
 * Screen for managing room members
 *
 * Displays list of room members with add/remove capabilities.
 * Only admins/moderators can add or remove other members.
 * Any member can leave the room (remove themselves).
 *
 * ## Feature 096: Android Chat Frontend - Phase 6 (T072, T075, T076)
 * Room member management with admin role checks and Matrix sync.
 *
 * ## Features
 * - T072: Member list with display name, avatar, role
 * - T073: Admin-only add/remove buttons (shown based on isCurrentUserAdmin)
 * - T075: Add member flow (FAB → workspace member selection → confirm)
 * - T076: Remove member flow with confirmation dialog
 *
 * ## UI Components
 * - TopAppBar with back button and title
 * - LazyColumn with member cards
 * - FAB for adding members (admin only)
 * - Confirmation dialog for removing members
 *
 * @param roomId Room UUID
 * @param currentUserMatrixId Current user's Matrix ID
 * @param onBackClick Callback when back button clicked
 * @param onAddMemberClick Callback when add member FAB clicked (T075)
 * @param modifier Compose modifier
 * @param viewModel ViewModel instance (injected via Hilt)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomMemberManagementScreen(
    roomId: String,
    currentUserMatrixId: String,
    onBackClick: () -> Unit,
    onAddMemberClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoomMemberManagementViewModel = hiltViewModel()
) {
    val members by viewModel.members.collectAsState()
    val currentUserMembership by viewModel.currentUserMembership.collectAsState()
    val isCurrentUserAdmin by viewModel.isCurrentUserAdmin.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    // State for remove confirmation dialog (T076)
    var memberToRemove by remember { mutableStateOf<RoomMembershipEntity?>(null) }

    // Load members when screen opens
    LaunchedEffect(roomId) {
        viewModel.loadMembers(roomId, currentUserMatrixId)
    }

    // Show error snackbar
    LaunchedEffect(errorMessage) {
        errorMessage?.let { error ->
            snackbarHostState.showSnackbar(error)
            viewModel.clearError()
        }
    }

    // Remove member confirmation dialog (T076)
    memberToRemove?.let { member ->
        RemoveMemberConfirmationDialog(
            member = member,
            isSelf = member.userMatrixId == currentUserMatrixId,
            onConfirm = {
                viewModel.removeMember(member.userMatrixId)
                memberToRemove = null
            },
            onDismiss = {
                memberToRemove = null
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Room Members",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            // T075: Add member FAB (admin only)
            if (isCurrentUserAdmin) {
                FloatingActionButton(
                    onClick = onAddMemberClick,
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add member",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                // Loading state
                isLoading && members.isEmpty() -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                // Empty state
                !isLoading && members.isEmpty() -> {
                    Text(
                        text = "No members found",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(32.dp)
                    )
                }

                // Member list
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = members,
                            key = { it.id }
                        ) { member ->
                            MemberCard(
                                member = member,
                                isCurrentUser = member.userMatrixId == currentUserMatrixId,
                                canRemove = isCurrentUserAdmin || member.userMatrixId == currentUserMatrixId,
                                onRemoveClick = { memberToRemove = member },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Member card component
 *
 * Displays member info with remove button.
 *
 * @param member Member entity
 * @param isCurrentUser Whether this is the current user
 * @param canRemove Whether current user can remove this member
 * @param onRemoveClick Callback when remove button clicked
 * @param modifier Compose modifier
 */
@Composable
private fun MemberCard(
    member: RoomMembershipEntity,
    isCurrentUser: Boolean,
    canRemove: Boolean,
    onRemoveClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar placeholder (circular)
            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = member.userDisplayName.firstOrNull()?.uppercase() ?: "?",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            // Member info
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = member.userDisplayName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )

                    if (isCurrentUser) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "(You)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Role badge
                Text(
                    text = when (member.role) {
                        "admin" -> "Admin"
                        "moderator" -> "Moderator"
                        else -> "Member"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when (member.role) {
                        "admin" -> MaterialTheme.colorScheme.primary
                        "moderator" -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            // Remove button (admin only, or self)
            if (canRemove) {
                IconButton(onClick = onRemoveClick) {
                    Icon(
                        imageVector = if (isCurrentUser) Icons.Default.Delete else Icons.Default.PersonRemove,
                        contentDescription = if (isCurrentUser) "Leave room" else "Remove member",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

/**
 * Confirmation dialog for removing member (T076)
 *
 * @param member Member to remove
 * @param isSelf Whether removing self (leaving room)
 * @param onConfirm Callback when confirmed
 * @param onDismiss Callback when dismissed
 */
@Composable
private fun RemoveMemberConfirmationDialog(
    member: RoomMembershipEntity,
    isSelf: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isSelf) "Leave Room?" else "Remove Member?",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = if (isSelf) {
                    "Are you sure you want to leave this room? You can be re-invited later."
                } else {
                    "Are you sure you want to remove ${member.userDisplayName} from this room?"
                },
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = if (isSelf) "Leave" else "Remove",
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
