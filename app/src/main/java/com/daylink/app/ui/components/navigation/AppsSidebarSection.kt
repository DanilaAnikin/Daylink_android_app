package com.daylink.app.ui.components.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.daylink.app.ui.models.SidebarItem

/**
 * AppsSidebarSection - Apps section in sidebar navigation.
 *
 * Part of Feature 019 Phase 6: User Story 3 (T061).
 * Bottom section of sidebar showing navigation items (Projects, Issues, etc.).
 *
 * **Features**:
 * - Renders list of navigation items
 * - Highlights active item with Material3 colors
 * - Click handler for navigation
 * - Icon + label layout for each item
 *
 * **Design**:
 * - Vertical list of items
 * - Each item: [Icon] [Label]
 * - Active item: background = primaryContainer, text = onPrimaryContainer
 * - Inactive item: transparent background, text = onSurfaceVariant
 * - 8dp rounded corners for active highlight
 *
 * **Acceptance Criteria**:
 * - Renders all app items
 * - Active item is highlighted
 * - Clicking item invokes callback with route
 * - Visual feedback on hover/click
 *
 * **Usage Example**:
 * ```
 * AppsSidebarSection(
 *     items = listOf(
 *         SidebarItem(id = "projects", label = "Projects", icon = Icons.Default.Folder, route = "projects", isActive = true),
 *         SidebarItem(id = "issues", label = "Issues", icon = Icons.Default.BugReport, route = "issues", isActive = false)
 *     ),
 *     onItemClick = { route -> navController.navigate(route) }
 * )
 * ```
 *
 * @param items List of navigation items to display
 * @param onItemClick Callback when item is clicked (receives route)
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-10-18
 * @see SidebarItem
 * @see com.daylink.app.ui.models.SidebarSection.AppsSection
 */
@Composable
fun AppsSidebarSection(
    items: List<SidebarItem>,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { item ->
            AppItem(
                item = item,
                onClick = { onItemClick(item.route) }
            )
        }
    }
}

/**
 * AppItem - Individual navigation item in apps section.
 *
 * Renders a single sidebar item with icon, label, and active state highlighting.
 *
 * @param item Sidebar item to render
 * @param onClick Callback when item is clicked
 */
@Composable
private fun AppItem(
    item: SidebarItem,
    onClick: () -> Unit
) {
    val backgroundColor = if (item.isActive) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }

    val contentColor = if (item.isActive) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Item icon
        Icon(
            imageVector = item.icon,
            contentDescription = item.label,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )

        // Item label
        Text(
            text = item.label,
            style = MaterialTheme.typography.bodyMedium,
            color = contentColor
        )
    }
}
