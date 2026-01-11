package com.daylink.app.ui.components.project

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daylink.app.data.local.entities.TaskDependencyWithDetails

/**
 * T131: DependencyGraph.kt - Visual representation of task dependencies
 *
 * Displays:
 * - List of tasks this task depends on (blocking tasks)
 * - Visual indicator if dependency is blocking (task not completed)
 * - Tap to navigate to blocking task
 * - Remove dependency button
 */
@Composable
fun DependencyGraph(
    dependencies: List<TaskDependencyWithDetails>,
    onNavigateToTask: (String) -> Unit,
    onRemoveDependency: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (dependencies.isEmpty()) {
        // Show empty state
        Card(
            modifier = modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "No dependencies. This task can be started anytime."
                },
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "No dependencies. This task can be started anytime.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "${dependencies.size} dependencies. Some may be blocking."
                },
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            dependencies.forEach { dependency ->
                DependencyItem(
                    dependency = dependency,
                    onNavigateToTask = { onNavigateToTask(dependency.dependsOnTaskId) },
                    onRemove = { onRemoveDependency(dependency.id) }
                )
            }
        }
    }
}

/**
 * Individual dependency item
 */
@Composable
private fun DependencyItem(
    dependency: TaskDependencyWithDetails,
    onNavigateToTask: () -> Unit,
    onRemove: () -> Unit
) {
    val isBlocking = dependency.isBlocking()
    val statusColor = if (isBlocking) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onNavigateToTask)
            .semantics {
                contentDescription = if (isBlocking) {
                    "Blocked by: ${dependency.dependsOnTaskTitle}. Status: ${dependency.dependsOnTaskStatus}. Tap to view."
                } else {
                    "Dependency completed: ${dependency.dependsOnTaskTitle}. Tap to view."
                }
            },
        colors = CardDefaults.cardColors(
            containerColor = if (isBlocking) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Dependency info
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Icon - warning for blocking, check for completed
                Icon(
                    imageVector = if (isBlocking) Icons.Default.Warning else Icons.Default.Link,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(20.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Task title
                    Text(
                        text = dependency.dependsOnTaskTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Status and reason
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Status badge
                        Surface(
                            color = statusColor.copy(alpha = 0.2f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = dependency.dependsOnTaskStatus.replace('_', ' '),
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        // Reason (if provided)
                        dependency.reason?.let { reason ->
                            Text(
                                text = "• $reason",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Remove button
            IconButton(
                onClick = onRemove,
                modifier = Modifier.semantics {
                    contentDescription = "Remove dependency on ${dependency.dependsOnTaskTitle}"
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove dependency",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
