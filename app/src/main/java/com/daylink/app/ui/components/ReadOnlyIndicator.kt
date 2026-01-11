package com.daylink.app.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * ReadOnlyIndicator.kt - Banner component for view-only workspace access
 *
 * Part of Phase 9: User Story 7 (Feature 018-fix-android-app) implementing role-based permissions.
 * Displayed when user has VIEWER role in current workspace.
 *
 * **Component Type**: UI Component - Informational Banner
 * **Usage**: ProjectListScreen, IssueListScreen
 *
 * **Features**:
 * - Shows banner when user has view-only access (T062)
 * - Dismissible for current session (not persistent across restarts)
 * - Animated entry/exit with fade and slide
 * - WCAG 2.1 AA compliant with semantic descriptions
 *
 * **Acceptance Criteria** (T062):
 * - Banner text: "You have view-only access to this workspace"
 * - Eye icon displayed
 * - Dismissible with close button
 * - Hidden for current session after dismiss
 * - Reappears on app restart
 * - Only shown for Viewer role
 *
 * **Example Usage**:
 * ```kotlin
 * var showReadOnlyBanner by remember { mutableStateOf(false) }
 *
 * LaunchedEffect(currentRole) {
 *     showReadOnlyBanner = currentRole == WorkspaceRole.VIEWER
 * }
 *
 * ReadOnlyIndicator(
 *     visible = showReadOnlyBanner,
 *     onDismiss = { showReadOnlyBanner = false }
 * )
 * ```
 *
 * @param visible Whether to show the banner
 * @param onDismiss Callback when user dismisses the banner
 * @param modifier Optional modifier for styling
 *
 * @since 2025-10-17
 * @see com.daylink.app.network.models.WorkspaceRole
 */
@Composable
fun ReadOnlyIndicator(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = modifier
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .semantics {
                    contentDescription = "View-only access banner. You cannot edit in this workspace."
                },
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Eye icon
                Icon(
                    imageVector = Icons.Default.RemoveRedEye,
                    contentDescription = null, // Decorative, described by card semantics
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )

                // Banner text
                Text(
                    text = "You have view-only access to this workspace",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )

                // Dismiss button
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.semantics {
                        contentDescription = "Dismiss view-only access banner"
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
