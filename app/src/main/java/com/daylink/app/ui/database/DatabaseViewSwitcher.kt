package com.daylink.app.ui.database

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.daylink.app.data.local.enums.DatabaseViewType

/**
 * DatabaseViewSwitcher.kt - Composable for switching between database views
 *
 * Part of Feature 020: Phase 6 - User Story 4 (Manage Projects and Issues)
 * Task: T093
 *
 * Displays a row of icon buttons for switching between 5 database view types:
 * - Table: Spreadsheet-like rows/columns
 * - Board: Kanban board with status columns
 * - Calendar: Calendar grid by due date
 * - Gallery: Card grid with images
 * - List: Compact list view
 *
 * **Design**: Material3 IconButtons with selected state highlighting
 * **Performance**: Stateless component, instant view switching
 *
 * @param currentView The currently selected database view type
 * @param onViewChange Callback when user selects a different view
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-10-19
 */
@Composable
fun DatabaseViewSwitcher(
    currentView: DatabaseViewType,
    onViewChange: (DatabaseViewType) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Table View Button
            ViewIconButton(
                icon = Icons.Default.TableChart,
                label = "Table",
                isSelected = currentView == DatabaseViewType.TABLE,
                onClick = { onViewChange(DatabaseViewType.TABLE) }
            )

            // Board View Button
            ViewIconButton(
                icon = Icons.Default.ViewColumn,
                label = "Board",
                isSelected = currentView == DatabaseViewType.BOARD,
                onClick = { onViewChange(DatabaseViewType.BOARD) }
            )

            // Calendar View Button
            ViewIconButton(
                icon = Icons.Default.CalendarToday,
                label = "Calendar",
                isSelected = currentView == DatabaseViewType.CALENDAR,
                onClick = { onViewChange(DatabaseViewType.CALENDAR) }
            )

            // Gallery View Button
            ViewIconButton(
                icon = Icons.Default.GridView,
                label = "Gallery",
                isSelected = currentView == DatabaseViewType.GALLERY,
                onClick = { onViewChange(DatabaseViewType.GALLERY) }
            )

            // List View Button
            ViewIconButton(
                icon = Icons.Default.List,
                label = "List",
                isSelected = currentView == DatabaseViewType.LIST,
                onClick = { onViewChange(DatabaseViewType.LIST) }
            )
        }
    }
}

/**
 * ViewIconButton - Icon button for a single database view option
 *
 * Displays an icon with visual feedback for selected state.
 * Uses Material3 filled tonal IconButton for selected view.
 *
 * @param icon Material icon for the view type
 * @param label Accessibility label for the button
 * @param isSelected Whether this view is currently active
 * @param onClick Callback when button is clicked
 */
@Composable
private fun ViewIconButton(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    if (isSelected) {
        FilledTonalIconButton(
            onClick = onClick
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    } else {
        IconButton(
            onClick = onClick
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
