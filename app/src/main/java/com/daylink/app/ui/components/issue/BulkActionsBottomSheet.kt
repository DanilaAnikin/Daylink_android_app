package com.daylink.app.ui.components.issue

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.daylink.app.data.chat.User
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.ui.components.common.WorkspaceMemberPickerDialog

/**
 * BulkActionsBottomSheet - Modal bottom sheet for bulk issue operations
 *
 * Part of Issues Module (Phase 4) implementing efficient bulk operations for
 * issue triage workflows. Provides three action types (comment, assign, status change)
 * in a single bottom sheet with tab-based navigation and member picker integration.
 *
 * **Architecture Layer**: UI Layer - Jetpack Compose Components
 * **Design System**: Material3 ModalBottomSheet with FilterChip tabs
 * **Accessibility**: WCAG 2.1 AA compliant with detailed content descriptions per action
 *
 * **Key Features**:
 * - Three bulk actions: Comment (multiline text), Assign (member picker), Status (dropdown)
 * - FilterChip tab navigation for action selection
 * - Selected count indicator in header ("Bulk Actions (5 issues)")
 * - Workspace member picker dialog for bulk assignment
 * - Real-time enable/disable of Apply button based on input validity
 * - Auto-dismiss on successful action application
 * - Close button in header for explicit dismissal
 * - Semantic content descriptions for all interactive elements
 * - Material3 bottom sheet with drag handle and backdrop dismiss
 *
 * **Action Details**:
 * - Comment: 3-6 line multiline TextField, "Add Comment to All" button
 * - Assign: Member picker button + WorkspaceMemberPickerDialog, "Assign All" button
 * - Status: ExposedDropdownMenu with all IssueStatus options, "Update All" button
 *
 * @since 2025-01-08 (Phase 4 - Issues Module, T137)
 * @see IssueCard
 * @see WorkspaceMemberPickerDialog
 * @see IssueStatus
 */

/**
 * Renders a modal bottom sheet for bulk operations on selected issues
 *
 * Displays a Material3 ModalBottomSheet anchored to the bottom of the screen
 * with tab-based action selection and contextual UI for each bulk operation type.
 * Integrates with workspace member picker for bulk assignment workflows.
 *
 * **Material3 Components Used**: ModalBottomSheet, FilterChip, OutlinedTextField, Button, ExposedDropdownMenu
 * **User Interactions**: Tab selection, text input, member picker, dropdown, apply/close buttons
 * **State Management**: Local state for action selection, input values, dialogs; callbacks for parent updates
 * **Accessibility**: Detailed content descriptions including selected count and action context
 *
 * **Usage Example**:
 * ```kotlin
 * @Composable
 * fun IssueTriageScreen() {
 *     var showBulkActions by remember { mutableStateOf(false) }
 *     val selectedIssues = remember { mutableStateListOf<String>() }
 *
 *     if (showBulkActions && selectedIssues.isNotEmpty()) {
 *         BulkActionsBottomSheet(
 *             selectedCount = selectedIssues.size,
 *             workspaceMembers = viewModel.members,
 *             onDismiss = { showBulkActions = false },
 *             onBulkComment = { comment ->
 *                 viewModel.addCommentToIssues(selectedIssues, comment)
 *                 selectedIssues.clear()
 *             },
 *             onBulkAssign = { assigneeId ->
 *                 viewModel.assignIssues(selectedIssues, assigneeId)
 *                 selectedIssues.clear()
 *             },
 *             onBulkStatusChange = { status ->
 *                 viewModel.updateIssueStatus(selectedIssues, status)
 *                 selectedIssues.clear()
 *             }
 *         )
 *     }
 * }
 * ```
 *
 * @param selectedCount Number of issues selected for bulk operation (displayed in header)
 * @param workspaceMembers List of workspace members for bulk assignment picker
 * @param onDismiss Callback when bottom sheet dismissed (close button or backdrop tap)
 * @param onBulkComment Callback with comment text when "Add Comment to All" applied
 * @param onBulkAssign Callback with assignee user ID when "Assign All" applied
 * @param onBulkStatusChange Callback with new status when "Update All" applied
 * @param modifier Optional Modifier for customization
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BulkActionsBottomSheet(
    selectedCount: Int,
    workspaceMembers: List<User>,
    onDismiss: () -> Unit,
    onBulkComment: (String) -> Unit,
    onBulkAssign: (String) -> Unit,
    onBulkStatusChange: (IssueStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    var bulkCommentText by remember { mutableStateOf("") }
    var selectedAssignee by remember { mutableStateOf<User?>(null) }
    var selectedStatus by remember { mutableStateOf<IssueStatus?>(null) }
    var showStatusDropdown by remember { mutableStateOf(false) }
    var showMemberPicker by remember { mutableStateOf(false) }
    var activeAction by remember { mutableStateOf<BulkAction?>(null) }

    val sheetState = rememberModalBottomSheetState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier.semantics {
            contentDescription = "Bulk actions for $selectedCount selected issues"
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Bulk Actions ($selectedCount issues)",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.semantics {
                        contentDescription = "Close bulk actions bottom sheet"
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close"
                    )
                }
            }

            HorizontalDivider()

            // Action Tabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = activeAction == BulkAction.COMMENT,
                    onClick = { activeAction = BulkAction.COMMENT },
                    label = { Text("Comment") },
                    modifier = Modifier.semantics {
                        contentDescription = "Bulk comment action"
                    }
                )

                FilterChip(
                    selected = activeAction == BulkAction.ASSIGN,
                    onClick = { activeAction = BulkAction.ASSIGN },
                    label = { Text("Assign") },
                    modifier = Modifier.semantics {
                        contentDescription = "Bulk assign action"
                    }
                )

                FilterChip(
                    selected = activeAction == BulkAction.STATUS,
                    onClick = { activeAction = BulkAction.STATUS },
                    label = { Text("Status") },
                    modifier = Modifier.semantics {
                        contentDescription = "Bulk status change action"
                    }
                )
            }

            // Action Content
            when (activeAction) {
                BulkAction.COMMENT -> {
                    BulkCommentSection(
                        commentText = bulkCommentText,
                        onCommentTextChanged = { bulkCommentText = it },
                        onApply = {
                            if (bulkCommentText.isNotBlank()) {
                                onBulkComment(bulkCommentText)
                                onDismiss()
                            }
                        }
                    )
                }

                BulkAction.ASSIGN -> {
                    BulkAssignSection(
                        selectedAssignee = selectedAssignee,
                        onSelectAssignee = { showMemberPicker = true },
                        onApply = {
                            selectedAssignee?.let { user ->
                                onBulkAssign(user.id.toString())
                                onDismiss()
                            }
                        }
                    )
                }

                BulkAction.STATUS -> {
                    BulkStatusSection(
                        selectedStatus = selectedStatus,
                        showDropdown = showStatusDropdown,
                        onToggleDropdown = { showStatusDropdown = !showStatusDropdown },
                        onStatusSelected = { status ->
                            selectedStatus = status
                            showStatusDropdown = false
                        },
                        onApply = {
                            selectedStatus?.let { status ->
                                onBulkStatusChange(status)
                                onDismiss()
                            }
                        }
                    )
                }

                null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Select an action above",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    // Member Picker Dialog
    if (showMemberPicker) {
        WorkspaceMemberPickerDialog(
            members = workspaceMembers,
            selectedUserId = selectedAssignee?.id?.toString(),
            onMemberSelected = { user ->
                selectedAssignee = user
                showMemberPicker = false
            },
            onDismiss = { showMemberPicker = false },
            title = "Assign Issues To"
        )
    }
}

/**
 * Renders the bulk comment action UI section
 *
 * Displays a multiline text field for entering a comment that will be added
 * to all selected issues, with an apply button enabled only when text is non-empty.
 *
 * @param commentText Current comment input value
 * @param onCommentTextChanged Callback when comment text changes
 * @param onApply Callback when "Add Comment to All" button clicked
 */
@Composable
private fun BulkCommentSection(
    commentText: String,
    onCommentTextChanged: (String) -> Unit,
    onApply: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Add Comment to All Selected Issues",
            style = MaterialTheme.typography.labelLarge
        )

        OutlinedTextField(
            value = commentText,
            onValueChange = onCommentTextChanged,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "Bulk comment text field"
                },
            placeholder = { Text("Enter comment text...") },
            minLines = 3,
            maxLines = 6
        )

        Button(
            onClick = onApply,
            enabled = commentText.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "Apply bulk comment button"
                }
        ) {
            Text("Add Comment to All")
        }
    }
}

/**
 * Renders the bulk assignment action UI section
 *
 * Displays a button to open member picker and shows selected assignee name.
 * Apply button enabled only when an assignee is selected.
 *
 * @param selectedAssignee Currently selected user for bulk assignment (null if none)
 * @param onSelectAssignee Callback to show WorkspaceMemberPickerDialog
 * @param onApply Callback when "Assign All" button clicked
 */
@Composable
private fun BulkAssignSection(
    selectedAssignee: User?,
    onSelectAssignee: () -> Unit,
    onApply: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Assign All Selected Issues To",
            style = MaterialTheme.typography.labelLarge
        )

        OutlinedButton(
            onClick = onSelectAssignee,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = if (selectedAssignee != null) {
                        "Selected assignee: ${selectedAssignee.displayName}. Tap to change."
                    } else {
                        "Select assignee for bulk assignment"
                    }
                }
        ) {
            Text(selectedAssignee?.displayName ?: "Select Team Member")
        }

        Button(
            onClick = onApply,
            enabled = selectedAssignee != null,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "Apply bulk assignment button"
                }
        ) {
            Text("Assign All")
        }
    }
}

/**
 * Renders the bulk status change action UI section
 *
 * Displays an ExposedDropdownMenu with all IssueStatus options and shows
 * selected status name. Apply button enabled only when a status is selected.
 *
 * @param selectedStatus Currently selected status for bulk update (null if none)
 * @param showDropdown True if dropdown menu is currently expanded
 * @param onToggleDropdown Callback to toggle dropdown visibility
 * @param onStatusSelected Callback when status option selected from dropdown
 * @param onApply Callback when "Update All" button clicked
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BulkStatusSection(
    selectedStatus: IssueStatus?,
    showDropdown: Boolean,
    onToggleDropdown: () -> Unit,
    onStatusSelected: (IssueStatus) -> Unit,
    onApply: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Change Status for All Selected Issues",
            style = MaterialTheme.typography.labelLarge
        )

        ExposedDropdownMenuBox(
            expanded = showDropdown,
            onExpandedChange = { onToggleDropdown() }
        ) {
            OutlinedButton(
                onClick = onToggleDropdown,
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor()
                    .semantics {
                        contentDescription = if (selectedStatus != null) {
                            "Selected status: ${selectedStatus.name.replace('_', ' ')}. Tap to change."
                        } else {
                            "Select status for bulk update"
                        }
                    }
            ) {
                Text(selectedStatus?.name?.replace('_', ' ') ?: "Select Status")
            }

            ExposedDropdownMenu(
                expanded = showDropdown,
                onDismissRequest = { onToggleDropdown() }
            ) {
                IssueStatus.entries.forEach { status ->
                    DropdownMenuItem(
                        text = { Text(status.name.replace('_', ' ')) },
                        onClick = { onStatusSelected(status) },
                        modifier = Modifier.semantics {
                            contentDescription = "Select ${status.name.replace('_', ' ')} status"
                        }
                    )
                }
            }
        }

        Button(
            onClick = onApply,
            enabled = selectedStatus != null,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "Apply bulk status change button"
                }
        ) {
            Text("Update All")
        }
    }
}

/**
 * Enum representing bulk action types for FilterChip tab selection
 *
 * Defines the three available bulk operations that can be performed on
 * multiple selected issues simultaneously.
 */
private enum class BulkAction {
    /** Add comment to all selected issues */
    COMMENT,
    /** Assign all selected issues to a team member */
    ASSIGN,
    /** Change status for all selected issues */
    STATUS
}
