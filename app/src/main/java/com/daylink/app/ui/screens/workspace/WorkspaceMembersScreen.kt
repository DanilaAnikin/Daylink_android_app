package com.daylink.app.ui.screens.workspace

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.daylink.app.data.local.enums.WorkspaceRole
import com.daylink.app.ui.viewmodels.WorkspaceMembersViewModel

/**
 * T097: WorkspaceMembersScreen - Display all members of a workspace
 *
 * Shows a list of workspace members with their roles and permissions.
 * Allows owners/admins to add new members via FAB.
 *
 * **Features**:
 * - LazyColumn displaying all workspace members
 * - Member card showing: avatar, name, email, role badge
 * - Search/filter text field at top
 * - "Add member" FAB (visible only to Owner/Admin) - US6-AC5
 * - Role badges with color coding:
 *   - Owner: Purple
 *   - Admin: Blue
 *   - Editor: Green
 *   - Viewer: Gray
 *
 * **Acceptance Criteria**:
 * - US6-AC4: Workspace members screen shows all members
 * - US6-AC5: Only owner/admin can add members
 *
 * **Requirements**: US6-AC4, US6-AC5 from Feature 019 Phase 9
 *
 * @param navController Navigation controller for back navigation
 * @param viewModel WorkspaceMembersViewModel (Hilt injected with AssistedInject)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceMembersScreen(
    navController: NavController,
    viewModel: WorkspaceMembersViewModel = hiltViewModel()
) {
    val members by viewModel.members.collectAsState()
    val currentUserRole by viewModel.currentUserRole.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val workspace by viewModel.workspace.collectAsState()

    var localSearchQuery by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Workspace Members",
                            fontWeight = FontWeight.SemiBold
                        )
                        workspace?.let { ws ->
                            Text(
                                text = ws.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                },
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
        floatingActionButton = {
            // US6-AC5: Only owner/admin can add members
            if (viewModel.canAddMembers()) {
                FloatingActionButton(
                    onClick = {
                        // TODO: Navigate to add member screen
                        // navController.navigate(Screen.AddWorkspaceMember.route)
                    },
                    modifier = Modifier.testTag("add_member_fab"),
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add member"
                    )
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Search/filter text field
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            ) {
                TextField(
                    value = localSearchQuery,
                    onValueChange = { query ->
                        localSearchQuery = query
                        viewModel.filterMembers(query)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("member_search_field"),
                    placeholder = { Text("Search members...") },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = "Search")
                    },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    shape = MaterialTheme.shapes.medium
                )
            }

            Divider()

            // Loading indicator
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            // Member count header
            if (members.isNotEmpty()) {
                Text(
                    text = "${members.size} member${if (members.size != 1) "s" else ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            // Members list
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("members_list"),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(members) { member ->
                    WorkspaceMemberCard(
                        member = member,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                // Empty state
                if (members.isEmpty() && !isLoading) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (searchQuery.isNotEmpty()) {
                                    "No members match \"$searchQuery\""
                                } else {
                                    "No members in this workspace"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * WorkspaceMemberCard - Display a single workspace member
 *
 * Shows member avatar, name, email, and role badge.
 *
 * @param member WorkspaceMemberWithUser entity
 * @param modifier Modifier for the card
 */
@Composable
private fun WorkspaceMemberCard(
    member: WorkspaceMemberWithUser,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.testTag("member_card_${member.userId}"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Avatar and member info
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                // Avatar (placeholder)
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "Member avatar",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Member name and email
                Column {
                    Text(
                        text = member.displayName ?: member.email,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = member.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }

            // Right: Role badge
            RoleBadge(role = member.role)
        }
    }
}

/**
 * RoleBadge - Display role badge with color coding
 *
 * - Owner: Purple
 * - Admin: Blue
 * - Editor: Green
 * - Viewer: Gray
 *
 * @param role Workspace role string
 */
@Composable
private fun RoleBadge(role: String) {
    val (badgeColor, textColor) = when (role.lowercase()) {
        "owner" -> MaterialTheme.colorScheme.tertiary to MaterialTheme.colorScheme.onTertiary
        "admin" -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        "editor" -> Color(0xFF4CAF50) to Color.White // Green
        "viewer" -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.onSurface
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = badgeColor,
        modifier = Modifier.testTag("role_badge_$role")
    ) {
        Text(
            text = role.replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * Data class for member with user details
 *
 * Combines WorkspaceMembershipEntity with User entity for display.
 * This is typically returned from ViewModel after joining tables.
 */
data class WorkspaceMemberWithUser(
    val workspaceId: String,
    val userId: String,
    val role: String,
    val joinedAt: Long,
    val displayName: String?,
    val email: String
)
