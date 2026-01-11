/**
 * WorkspaceMemberPicker.kt - Member Selection Dialog Component
 *
 * Part of Android Native Refactoring (Feature 017) implementing workspace member selection
 * for task assignments, issue triage, and project collaborator management (T134).
 *
 * **Architecture Layer**: UI Component Layer
 * **Design Pattern**: Material3 AlertDialog with Search and Selection
 * **Key Features**:
 * - Searchable member list (filters by display name, email, username)
 * - Single-selection mode with visual feedback
 * - User avatars and display names
 * - Empty state handling ("No members found")
 * - Real-time search filtering
 * - Accessibility support with semantic descriptions
 * - Check icon for selected member
 *
 * **Use Cases**:
 * - Assign task to team member
 * - Change issue assignee
 * - Add project collaborator
 * - Reassign ownership
 *
 * @since 2025-01-14
 * @see User
 * @see AssigneeAvatar
 */
package com.daylink.app.ui.components.common

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.daylink.app.data.chat.User
import com.daylink.app.ui.components.project.AssigneeAvatar

/**
 * Dialog for selecting a single workspace member from a searchable list.
 *
 * Displays workspace members with avatars, names, and emails. Includes real-time
 * search filtering and highlights the currently selected member. Used for task
 * assignment, issue triage, and project collaboration.
 *
 * **Search**: Filters by display name, email, or username (case-insensitive)
 * **Selection**: Shows check icon and primary container color for selected member
 * **Accessibility**: All interactive elements have semantic content descriptions
 *
 * **Usage Example**:
 * ```kotlin
 * if (showMemberPicker) {
 *     WorkspaceMemberPickerDialog(
 *         members = workspaceMembers,
 *         selectedUserId = task.assigneeId,
 *         onMemberSelected = { user ->
 *             viewModel.assignTask(task.id, user.id)
 *             showMemberPicker = false
 *         },
 *         onDismiss = { showMemberPicker = false },
 *         title = "Assign Task"
 *     )
 * }
 * ```
 *
 * @param members List of workspace members to choose from
 * @param selectedUserId ID of currently selected member (if any)
 * @param onMemberSelected Callback when member is selected
 * @param onDismiss Callback when dialog is dismissed
 * @param modifier Optional modifier for dialog customization
 * @param title Dialog title (default: "Select Team Member")
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceMemberPickerDialog(
    members: List<User>,
    selectedUserId: String?,
    onMemberSelected: (User) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Select Team Member"
) {
    var searchQuery by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.semantics {
            contentDescription = "$title dialog"
        }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge
                    )

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.semantics {
                            contentDescription = "Close dialog button"
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close"
                        )
                    }
                }

                // Search TextField
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = "Search team members text field"
                        },
                    placeholder = { Text("Search members...") },
                    singleLine = true
                )

                // Members List
                val filteredMembers = if (searchQuery.isBlank()) {
                    members
                } else {
                    members.filter {
                        it.displayName.contains(searchQuery, ignoreCase = true) ||
                        it.email.contains(searchQuery, ignoreCase = true) ||
                        it.username.contains(searchQuery, ignoreCase = true)
                    }
                }

                if (filteredMembers.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No members found",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = filteredMembers,
                            key = { it.id }
                        ) { member ->
                            MemberItem(
                                member = member,
                                isSelected = selectedUserId == member.id.toString(),
                                onClick = {
                                    onMemberSelected(member)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Individual member item card in the selection list.
 *
 * Displays user avatar, display name, email, and selection indicator.
 * Uses primary container background color when selected for visual feedback.
 *
 * @param member User data to display
 * @param isSelected Whether this member is currently selected
 * @param onClick Callback when member is clicked
 * @param modifier Optional modifier for card customization
 */
@Composable
private fun MemberItem(
    member: User,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = if (isSelected) {
                    "Selected member: ${member.displayName}, ${member.email}"
                } else {
                    "Select member: ${member.displayName}, ${member.email}"
                }
            },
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
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
            AssigneeAvatar(user = member, size = 40)

            // Member Info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = member.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )

                Text(
                    text = member.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            // Selection Indicator
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}
