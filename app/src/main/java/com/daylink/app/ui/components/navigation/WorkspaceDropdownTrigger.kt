package com.daylink.app.ui.components.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daylink.app.ui.components.common.WorkspaceAvatar

/**
 * WorkspaceDropdownTrigger - Trigger button for workspace dropdown menu.
 *
 * Part of Feature 019 User Story 1: Workspace Switcher Navigation.
 * Displays current workspace name, avatar, and chevron icon.
 *
 * **Features**:
 * - Displays workspace avatar (24.dp size)
 * - Truncates workspace name at 30 characters
 * - Chevron icon indicating expandable state
 * - Click handler for opening dropdown
 *
 * **Design**:
 * - Horizontal layout: [Avatar] [Name] [Chevron]
 * - Material3 typography and colors
 * - Responsive padding and spacing
 *
 * **Acceptance Criteria** (US1-AC1):
 * - Shows current workspace name and avatar
 * - Tappable to open workspace dropdown
 * - Visual feedback on tap
 *
 * **Usage**:
 * ```
 * WorkspaceDropdownTrigger(
 *     workspaceName = "Engineering Team",
 *     onClick = { showDropdown = true }
 * )
 * ```
 *
 * @param workspaceName Name of current workspace (truncated at 30 chars)
 * @param onClick Callback when trigger is clicked
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-10-18
 */
@Composable
fun WorkspaceDropdownTrigger(
    workspaceName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Workspace avatar (24.dp size)
            WorkspaceAvatar(
                workspaceName = workspaceName,
                size = 24.dp
            )

            // Workspace name (truncated at 30 characters)
            Text(
                text = if (workspaceName.length > 30) {
                    workspaceName.take(27) + "..."
                } else {
                    workspaceName
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            // Chevron icon (expand indicator)
            Icon(
                imageVector = Icons.Default.ExpandMore,
                contentDescription = "Expand workspace menu",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
