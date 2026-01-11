/**
 * SearchableAppSelector.kt - App Selection Dialog Component
 *
 * Part of Advanced Notification Filters implementing searchable app selection
 * for source app filtering in filter creation/editing.
 *
 * **Architecture Layer**: UI Component Layer
 * **Design Pattern**: Material3 AlertDialog with Search and Selection
 * **Key Features**:
 * - Searchable app list (filters by app name and package name)
 * - Single-selection mode with visual feedback
 * - App package names displayed as secondary text
 * - Device count badge when app is on multiple devices
 * - Empty state handling ("No apps found")
 * - Real-time search filtering
 * - Accessibility support with semantic descriptions
 * - Check icon for selected app
 * - Custom input fallback option
 *
 * **Use Cases**:
 * - Select source app for notification filter
 * - Filter by specific installed application
 * - Custom package name input for apps not in list
 *
 * @since 2025-12-10
 */
package com.daylink.app.ui.components.notifications

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Data class representing an app in the selector
 *
 * @param friendlyName User-friendly app name (e.g., "WhatsApp")
 * @param packageName Android package name (e.g., "com.whatsapp")
 * @param deviceCount Number of devices this app is installed on (optional)
 */
data class AppInfo(
    val friendlyName: String,
    val packageName: String,
    val deviceCount: Int? = null
)

/**
 * Dialog for selecting a single app from a searchable list.
 *
 * Displays installed apps with names and package identifiers. Includes real-time
 * search filtering by both app name and package name. Highlights the currently
 * selected app. Used for notification filter source app selection.
 *
 * **Search**: Filters by friendly name or package name (case-insensitive)
 * **Selection**: Shows check icon and primary container color for selected app
 * **Accessibility**: All interactive elements have semantic content descriptions
 *
 * **Usage Example**:
 * ```kotlin
 * var showAppSelector by remember { mutableStateOf(false) }
 *
 * if (showAppSelector) {
 *     SearchableAppSelectorDialog(
 *         apps = availableApps.map { (name, pkg) -> AppInfo(name, pkg) },
 *         selectedPackageName = currentPackageName,
 *         onAppSelected = { app ->
 *             onPackageNameChange(app.packageName)
 *             onFriendlyNameChange(app.friendlyName)
 *             showAppSelector = false
 *         },
 *         onCustomInput = {
 *             showAppSelector = false
 *             // Switch to custom input mode
 *         },
 *         onDismiss = { showAppSelector = false }
 *     )
 * }
 * ```
 *
 * @param apps List of apps to choose from
 * @param selectedPackageName Package name of currently selected app (if any)
 * @param onAppSelected Callback when app is selected
 * @param onCustomInput Callback when user wants to enter custom package name
 * @param onDismiss Callback when dialog is dismissed
 * @param modifier Optional modifier for dialog customization
 * @param title Dialog title (default: "Select App")
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchableAppSelectorDialog(
    apps: List<AppInfo>,
    selectedPackageName: String?,
    onAppSelected: (AppInfo) -> Unit,
    onCustomInput: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Select App"
) {
    var searchQuery by remember { mutableStateOf("") }

    BasicAlertDialog(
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
                            contentDescription = "Search apps text field"
                        },
                    placeholder = { Text("Search by app name or package...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    singleLine = true
                )

                // Apps List
                val filteredApps = if (searchQuery.isBlank()) {
                    apps
                } else {
                    apps.filter {
                        it.friendlyName.contains(searchQuery, ignoreCase = true) ||
                        it.packageName.contains(searchQuery, ignoreCase = true)
                    }
                }

                if (filteredApps.isEmpty() && apps.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "No apps found",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Try a different search term",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (apps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No apps available",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(400.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = filteredApps,
                            key = { it.packageName }
                        ) { app ->
                            AppItem(
                                app = app,
                                isSelected = selectedPackageName == app.packageName,
                                onClick = {
                                    onAppSelected(app)
                                }
                            )
                        }
                    }
                }

                // Custom Input Button
                HorizontalDivider()

                OutlinedButton(
                    onClick = onCustomInput,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = "Enter custom package name button"
                        }
                ) {
                    Text("Enter Custom Package Name")
                }
            }
        }
    }
}

/**
 * Individual app item card in the selection list.
 *
 * Displays app icon placeholder, friendly name, package name, and selection indicator.
 * Optionally shows device count badge if app is on multiple devices.
 * Uses primary container background color when selected for visual feedback.
 *
 * @param app App data to display
 * @param isSelected Whether this app is currently selected
 * @param onClick Callback when app is clicked
 * @param modifier Optional modifier for card customization
 */
@Composable
private fun AppItem(
    app: AppInfo,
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
                    "Selected app: ${app.friendlyName}, ${app.packageName}"
                } else {
                    "Select app: ${app.friendlyName}, ${app.packageName}"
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
            // App Icon Placeholder
            Surface(
                modifier = Modifier.size(40.dp),
                shape = MaterialTheme.shapes.small,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                Box(
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Apps,
                        contentDescription = null,
                        tint = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // App Info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = app.friendlyName,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )

                    // Device count badge (if applicable)
                    app.deviceCount?.let { count ->
                        if (count > 1) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                }
                            ) {
                                Text(
                                    text = "$count devices",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = app.packageName,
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
