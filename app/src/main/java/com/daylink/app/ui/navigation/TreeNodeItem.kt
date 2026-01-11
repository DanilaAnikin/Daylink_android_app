package com.daylink.app.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * TreeNodeItem - Single tree node in hierarchical navigation
 *
 * Layout:
 * [Indent] [Arrow] [Icon] [Title] [More Menu]
 *
 * - Height: 40dp
 * - Indent: 16dp per level
 * - Arrow: 24dp (▶ collapsed, ▼ expanded)
 * - Icon: 20dp emoji
 * - Title: bodyMedium, ellipsis overflow
 * - More Menu: ⋮ (24dp)
 *
 * Part of Feature 020: Phase 3 - User Story 1 (Navigate Workspace Hierarchy)
 *
 * ## Usage Example
 * ```kotlin
 * TreeNodeItem(
 *     id = "space-123",
 *     name = "Projects",
 *     icon = "🗂️",
 *     nestingLevel = 0,
 *     isExpanded = false,
 *     hasChildren = true,
 *     onExpandToggle = { id, expand -> viewModel.toggleNode(id, expand) },
 *     onClick = { navigateToSpace(id) }
 * )
 * ```
 *
 * @param id Unique identifier for the node (space/project/page ID)
 * @param name Display name of the node
 * @param icon Emoji icon (e.g., "📁", "🗂️", "📄")
 * @param nestingLevel Indentation level (0-3, where 0 is top-level)
 * @param isExpanded True if node is currently expanded
 * @param hasChildren True if node has child nodes (shows arrow)
 * @param onExpandToggle Callback when expand/collapse arrow is clicked
 * @param onClick Callback when node title is clicked
 * @param modifier Optional modifier for the component
 *
 * @since 2025-10-19
 * @see WorkspaceTree
 */
@Composable
fun TreeNodeItem(
    id: String,
    name: String,
    icon: String,
    nestingLevel: Int,
    isExpanded: Boolean,
    hasChildren: Boolean,
    onExpandToggle: (String, Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clickable { onClick() }
            .padding(start = (nestingLevel * 16).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Expand/Collapse Arrow
        if (hasChildren) {
            IconButton(
                onClick = { onExpandToggle(id, !isExpanded) },
                modifier = Modifier
                    .size(24.dp)
                    .semantics {
                        contentDescription = if (isExpanded) "Collapse $name" else "Expand $name"
                    }
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ArrowDropDown else Icons.Default.ArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            Spacer(modifier = Modifier.width(24.dp))
        }

        // Emoji Icon
        Text(
            text = icon,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .size(20.dp)
        )

        // Title
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        // More Menu (⋮)
        IconButton(
            onClick = { /* TODO: Show context menu */ },
            modifier = Modifier.size(24.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = "More options for $name",
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
