/**
 * SpaceDropdown.kt - Space Selector Component
 *
 * Part of Android TopAppBar components implementing space selection.
 * Provides a dropdown menu for switching between workspace spaces with Material3 styling.
 *
 * **Architecture Layer**: UI Component Layer
 * **Design Pattern**: Stateless Composable with State Hoisting
 * **Key Features**:
 * - Material3 DropdownMenu with space list
 * - Visual indicator for selected space
 * - Loading state with spinner
 * - Nested space indentation (for parent/child spaces)
 * - Empty state handling
 * - Light/dark theme support
 *
 * @since 2025-12-18
 */
package com.daylink.app.ui.components.common

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daylink.app.network.models.SpaceDto

/**
 * Space dropdown selector component.
 *
 * Displays current space name with dropdown icon. When clicked, shows a menu
 * with all available spaces in the current workspace. Each space shows an inventory
 * icon and name. Nested spaces (with parentSpaceId) are visually indented. The
 * selected space is highlighted with a checkmark and primary color.
 *
 * **Loading State**: When isLoading is true, shows a spinner and disables the button.
 * This is useful during workspace changes when spaces are being fetched.
 *
 * **State Management**: This is a stateless composable. All state (expanded, selection,
 * loading) is managed by parent component and passed via parameters.
 *
 * **Usage Example**:
 * ```kotlin
 * var expanded by remember { mutableStateOf(false) }
 * SpaceDropdown(
 *     spaces = spaceList,
 *     currentSpace = selectedSpace,
 *     expanded = expanded,
 *     onExpandedChange = { expanded = it },
 *     onSpaceSelect = { space ->
 *         viewModel.selectSpace(space)
 *     },
 *     isLoading = viewModel.isLoadingSpaces
 * )
 * ```
 *
 * @param spaces List of all available spaces in current workspace
 * @param currentSpace Currently selected space (null if none selected)
 * @param expanded Whether dropdown menu is currently visible
 * @param onExpandedChange Callback to update expanded state
 * @param onSpaceSelect Callback invoked when space is selected
 * @param isLoading Whether spaces are currently being loaded
 * @param modifier Optional modifier for the component
 */
@Composable
fun SpaceDropdown(
    spaces: List<SpaceDto>,
    currentSpace: SpaceDto?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSpaceSelect: (SpaceDto) -> Unit,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        // Trigger button
        TextButton(
            onClick = { if (!isLoading) onExpandedChange(!expanded) },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            enabled = !isLoading
        ) {
            Icon(
                imageVector = Icons.Outlined.Inventory2,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(4.dp))

            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(4.dp))
            }

            Text(
                text = currentSpace?.name ?: "Space",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )

            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "Expand",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Dropdown menu
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) }
        ) {
            if (spaces.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("No spaces available") },
                    onClick = { },
                    enabled = false
                )
            } else {
                spaces.forEach { space ->
                    val isSelected = space.id == currentSpace?.id
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Indent for nested spaces
                                if (space.parentSpaceId != null) {
                                    Spacer(modifier = Modifier.width(16.dp))
                                }

                                Icon(
                                    imageVector = Icons.Outlined.Inventory2,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary
                                           else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = space.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        },
                        onClick = { onSpaceSelect(space) },
                        trailingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else null
                    )
                }
            }
        }
    }
}
