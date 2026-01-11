package com.daylink.app.ui.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.daylink.app.data.local.entities.PageEntity
import com.daylink.app.data.local.enums.SyncStatus
import java.text.SimpleDateFormat
import java.util.*

/**
 * ConflictResolutionDialog - Dialog for manual conflict resolution
 *
 * Displayed when sync conflicts occur where local and server versions
 * have been modified independently. Allows user to choose which version to keep.
 *
 * ## Features
 * - Side-by-side comparison of local vs server versions
 * - Timestamp display for both versions
 * - Visual diff highlighting (title, content changes)
 * - Three resolution options:
 *   1. Keep Local - Discard server changes, sync local version
 *   2. Use Server - Discard local changes, accept server version
 *   3. Merge (future) - Manual merge editor
 *
 * ## Design
 * - Material3 AlertDialog with custom content
 * - Local version: Blue border (Android icon)
 * - Server version: Green border (Cloud icon)
 * - Warning icon for conflict indicator
 *
 * ## Usage
 * ```kotlin
 * ConflictResolutionDialog(
 *     localVersion = localPage,
 *     serverVersion = serverPage,
 *     onResolve = { chosenVersion ->
 *         viewModel.resolveConflict(chosenVersion)
 *     },
 *     onDismiss = { viewModel.dismissConflict() }
 * )
 * ```
 *
 * Part of Feature 020: Phase 8 - User Story 6 (Sync and Offline Access)
 * Task: T125
 */
@Composable
fun ConflictResolutionDialog(
    localVersion: PageEntity,
    serverVersion: PageEntity,
    onResolve: (PageEntity) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Header
                ConflictHeader()

                Spacer(modifier = Modifier.height(24.dp))

                // Local Version Card
                VersionCard(
                    version = localVersion,
                    label = "Local Version",
                    icon = Icons.Default.PhoneAndroid,
                    borderColor = Color(0xFF2196F3), // Blue
                    isLocal = true
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Server Version Card
                VersionCard(
                    version = serverVersion,
                    label = "Server Version",
                    icon = Icons.Default.CloudDownload,
                    borderColor = Color(0xFF4CAF50), // Green
                    isLocal = false
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Resolution Buttons
                ResolutionButtons(
                    onKeepLocal = { onResolve(localVersion) },
                    onUseServer = { onResolve(serverVersion) },
                    onCancel = onDismiss
                )
            }
        }
    }
}

/**
 * Conflict warning header
 */
@Composable
private fun ConflictHeader() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = "Conflict",
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(32.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "Sync Conflict Detected",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = "This page was modified both locally and on the server. " +
                "Choose which version to keep.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * Version comparison card
 */
@Composable
private fun VersionCard(
    version: PageEntity,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    borderColor: Color,
    isLocal: Boolean
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 2.dp,
                color = borderColor,
                shape = RoundedCornerShape(12.dp)
            ),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = borderColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = borderColor
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = formatTimestamp(version.updatedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Divider()
            Spacer(modifier = Modifier.height(12.dp))

            // Content
            VersionField("Title", version.title)
            Spacer(modifier = Modifier.height(8.dp))
            VersionField("Icon", version.icon ?: "No icon")
            Spacer(modifier = Modifier.height(8.dp))
            VersionField("Status", version.syncStatus.name)
        }
    }
}

/**
 * Version field display
 */
@Composable
private fun VersionField(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Resolution action buttons
 */
@Composable
private fun ResolutionButtons(
    onKeepLocal: () -> Unit,
    onUseServer: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        // Keep Local Button
        Button(
            onClick = onKeepLocal,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF2196F3) // Blue
            )
        ) {
            Icon(
                imageVector = Icons.Default.PhoneAndroid,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Keep Local Version")
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Use Server Button
        Button(
            onClick = onUseServer,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF4CAF50) // Green
            )
        ) {
            Icon(
                imageVector = Icons.Default.CloudDownload,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Use Server Version")
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Cancel Button
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Cancel")
        }
    }
}

/**
 * Format timestamp to readable date
 */
private fun formatTimestamp(timestamp: Long): String {
    val formatter = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
    return formatter.format(Date(timestamp))
}

/**
 * Preview
 */
@Preview(showBackground = true)
@Composable
private fun ConflictResolutionDialogPreview() {
    MaterialTheme {
        ConflictResolutionDialog(
            localVersion = PageEntity(
                id = "page-1",
                workspaceId = "ws-1",
                spaceId = "space-1",
                projectId = null,
                parentPageId = null,
                title = "Local Edit: Meeting Notes",
                icon = "📝",
                coverImageUrl = null,
                nestingLevel = 1,
                isFavorite = false,
                createdAt = System.currentTimeMillis() - 86400000,
                updatedAt = System.currentTimeMillis() - 3600000,
                syncStatus = SyncStatus.PENDING_SYNC
            ),
            serverVersion = PageEntity(
                id = "page-1",
                workspaceId = "ws-1",
                spaceId = "space-1",
                projectId = null,
                parentPageId = null,
                title = "Server Edit: Meeting Notes (Updated)",
                icon = "📋",
                coverImageUrl = null,
                nestingLevel = 1,
                isFavorite = false,
                createdAt = System.currentTimeMillis() - 86400000,
                updatedAt = System.currentTimeMillis(),
                syncStatus = SyncStatus.SYNCED
            ),
            onResolve = {},
            onDismiss = {}
        )
    }
}
