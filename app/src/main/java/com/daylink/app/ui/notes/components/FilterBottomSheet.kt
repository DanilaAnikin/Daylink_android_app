package com.daylink.app.ui.notes.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.daylink.app.data.local.enums.NoteColor
import com.daylink.app.domain.models.NoteFilterOptions
import com.daylink.app.domain.models.NoteSortOption

/**
 * Modal bottom sheet for filtering and sorting notes.
 *
 * Features:
 * - Color filter (multiselect)
 * - Tag filter (multiselect)
 * - Pinned only toggle
 * - Sort options (Updated, Created, Title)
 * - Clear all filters
 *
 * @param sheetState Sheet state for controlling visibility
 * @param filterOptions Current filter options
 * @param availableTags List of available tags for filtering
 * @param onFilterChange Callback when filter options change
 * @param onDismiss Callback when sheet is dismissed
 * @param modifier Optional modifier
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterBottomSheet(
    sheetState: SheetState,
    filterOptions: NoteFilterOptions,
    availableTags: List<String>,
    onFilterChange: (NoteFilterOptions) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Local state for filter changes before applying
    var localFilterOptions by remember(filterOptions) {
        mutableStateOf(filterOptions)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filters",
                    style = MaterialTheme.typography.headlineSmall
                )

                TextButton(
                    onClick = {
                        localFilterOptions = NoteFilterOptions()
                    }
                ) {
                    Text("Clear All")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Color Filter Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                Text(
                    text = "Color",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NoteColor.entries.forEach { color ->
                        ColorFilterChip(
                            color = color,
                            isSelected = color in localFilterOptions.colors,
                            onClick = {
                                localFilterOptions = if (color in localFilterOptions.colors) {
                                    localFilterOptions.copy(
                                        colors = localFilterOptions.colors - color
                                    )
                                } else {
                                    localFilterOptions.copy(
                                        colors = localFilterOptions.colors + color
                                    )
                                }
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(24.dp))

            // Tags Filter Section
            if (availableTags.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                ) {
                    Text(
                        text = "Tags",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        availableTags.forEach { tag ->
                            FilterChip(
                                selected = tag in localFilterOptions.tags,
                                onClick = {
                                    localFilterOptions = if (tag in localFilterOptions.tags) {
                                        localFilterOptions.copy(
                                            tags = localFilterOptions.tags - tag
                                        )
                                    } else {
                                        localFilterOptions.copy(
                                            tags = localFilterOptions.tags + tag
                                        )
                                    }
                                },
                                label = { Text(tag) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(24.dp))
            }

            // Pinned Only Section
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .clickable {
                        localFilterOptions = localFilterOptions.copy(
                            pinnedOnly = !localFilterOptions.pinnedOnly
                        )
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pinned Only",
                    style = MaterialTheme.typography.titleMedium
                )

                Switch(
                    checked = localFilterOptions.pinnedOnly,
                    onCheckedChange = { checked ->
                        localFilterOptions = localFilterOptions.copy(
                            pinnedOnly = checked
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(24.dp))

            // Sort By Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                Text(
                    text = "Sort By",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                NoteSortOption.entries.forEach { sortOption ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                localFilterOptions = localFilterOptions.copy(
                                    sortBy = sortOption
                                )
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = localFilterOptions.sortBy == sortOption,
                            onClick = {
                                localFilterOptions = localFilterOptions.copy(
                                    sortBy = sortOption
                                )
                            }
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        Text(
                            text = when (sortOption) {
                                NoteSortOption.UPDATED -> "Last Updated"
                                NoteSortOption.CREATED -> "Date Created"
                                NoteSortOption.TITLE -> "Title"
                            },
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Apply Button
            Button(
                onClick = {
                    onFilterChange(localFilterOptions)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                Text("Apply Filters")
            }
        }
    }
}

/**
 * Color filter chip displaying a colored circle with optional checkmark.
 *
 * @param color Note color to display
 * @param isSelected Whether the color is currently selected
 * @param onClick Callback when the chip is clicked
 * @param modifier Optional modifier
 */
@Composable
private fun ColorFilterChip(
    color: NoteColor,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor = NoteColorPalette.getColor(color)
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    }

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(backgroundColor)
            .border(
                width = if (isSelected) 3.dp else 1.dp,
                color = borderColor,
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
