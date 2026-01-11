package com.daylink.app.ui.project

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * IssueDetailScreen.kt - Issue detail screen with properties editor
 *
 * Part of Feature 020: Phase 6 - User Story 4 (Manage Projects and Issues)
 * Task: T101
 *
 * Displays issue details with editable properties:
 * - Title, description
 * - Status, severity, impact, queue
 * - Assignee
 * - Created/updated timestamps
 *
 * Features:
 * - Properties editor for all fields
 * - Save/cancel actions
 * - Status transition validation
 *
 * **Architecture**: MVVM pattern with Jetpack Compose
 * **Future**: Full property editing implementation
 *
 * @param issueId UUID of the issue to display
 * @param onNavigateBack Callback to navigate back
 *
 * @since 2025-10-19
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IssueDetailScreen(
    issueId: String,
    onNavigateBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Issue Details") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Issue ID
            Text(
                text = "Issue: $issueId",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Placeholder content
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Issue Properties",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "This is a placeholder for the issue detail screen. " +
                                "Full implementation will include editable properties for " +
                                "title, description, status, severity, impact, queue, and assignee.",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Divider()

                    Text(
                        text = "Planned Features:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            "Edit title and description",
                            "Change status with validation",
                            "Update severity and impact",
                            "Assign to user",
                            "Add comments",
                            "Upload attachments",
                            "View audit history"
                        ).forEach { feature ->
                            Row {
                                Text("• ", style = MaterialTheme.typography.bodyMedium)
                                Text(feature, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            // Action buttons (placeholder)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }

                Button(
                    onClick = { /* Save changes */ },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save")
                }
            }
        }
    }
}
