package com.daylink.app.ui.components.modules

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daylink.app.data.modules.Module
import com.daylink.app.ui.viewmodels.ModulesUiState
import java.text.SimpleDateFormat
import java.util.*

/**
 * Settings section for managing module visibility.
 *
 * Shows list of all backend-enabled modules with toggle switches
 * to control local visibility. Includes refresh button and sync status.
 *
 * @param uiState Current UI state (Loading, Success, Error)
 * @param onToggleVisibility Callback when visibility toggle is changed
 * @param onRefresh Callback when refresh button is clicked
 * @param isModuleVisible Function to check if module is currently visible
 * @param lastSyncTimestamp Timestamp of last successful sync (milliseconds)
 * @param isLoading Whether a refresh operation is in progress
 */
@Composable
fun ModulesSettingsSection(
    uiState: ModulesUiState,
    onToggleVisibility: (String) -> Unit,
    onRefresh: () -> Unit,
    isModuleVisible: (String) -> Boolean,
    lastSyncTimestamp: Long = 0L,
    isLoading: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        // Section header with refresh button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Applications",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            IconButton(
                onClick = onRefresh,
                enabled = !isLoading
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh applications",
                    tint = if (isLoading) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
        }

        // Description text
        Text(
            text = "Control which applications appear in your navigation. Application visibility is stored locally on this device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        // Last sync info
        if (lastSyncTimestamp > 0) {
            val formattedTime = remember(lastSyncTimestamp) {
                SimpleDateFormat(
                    "MMM dd, yyyy 'at' HH:mm",
                    Locale.getDefault()
                ).format(Date(lastSyncTimestamp))
            }

            Text(
                text = "Last synced: $formattedTime",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Handle different UI states
        when (uiState) {
            is ModulesUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            is ModulesUiState.Error -> {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Failed to load applications",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = uiState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            is ModulesUiState.Success -> {
                val enabledModules = uiState.allModules.filter { it.enabled }

                if (enabledModules.isEmpty()) {
                    Text(
                        text = "No applications available",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        enabledModules.forEach { module ->
                            ModuleToggleItem(
                                module = module,
                                isVisible = uiState.moduleVisibility[module.identifier] ?: false,
                                onToggle = { visible ->
                                    onToggleVisibility(module.identifier)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Additional loading indicator when refreshing
        if (isLoading && uiState is ModulesUiState.Success) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * Individual module toggle item.
 *
 * Displays module icon, name, description, version, and visibility toggle.
 *
 * @param module Module to display
 * @param isVisible Current visibility state
 * @param onToggle Callback when toggle is changed
 */
@Composable
private fun ModuleToggleItem(
    module: Module,
    isVisible: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Module icon
        Icon(
            imageVector = ModuleIconMapper.getIcon(module.icon),
            contentDescription = null,
            modifier = Modifier.size(32.dp),
            tint = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.width(16.dp))

        // Module info
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = module.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.width(8.dp))

                // Version badge
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    tonalElevation = 0.dp
                ) {
                    Text(
                        text = "v${module.version}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (module.description.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = module.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        // Visibility toggle
        Switch(
            checked = isVisible,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.primary,
                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer,
                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }

    // Divider between items (except last)
    HorizontalDivider(
        modifier = Modifier.padding(start = 48.dp),
        color = MaterialTheme.colorScheme.outlineVariant
    )
}
