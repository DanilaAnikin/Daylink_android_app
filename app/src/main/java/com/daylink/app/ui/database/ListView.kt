package com.daylink.app.ui.database

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daylink.app.domain.models.Issue

/**
 * ListView.kt - Compact list view for issues
 *
 * Part of Feature 020: Phase 6 - User Story 4 (Manage Projects and Issues)
 * Task: T098
 *
 * Displays issues in a compact list format with essential fields.
 * Features:
 * - Minimal layout for fast scanning
 * - LazyColumn for virtualized scrolling
 * - Essential fields only (title, status, severity)
 * - Click handling for issue selection
 *
 * **Design**: Material3 list items
 * **Performance**: Optimized for mobile viewing
 *
 * @param issues List of issues to display
 * @param onIssueClick Callback when user clicks an issue
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-10-19
 */
@Composable
fun ListView(
    issues: List<Issue>,
    onIssueClick: (Issue) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(issues, key = { it.id }) { issue ->
            IssueListItem(
                issue = issue,
                onClick = { onIssueClick(issue) }
            )
        }
    }
}

/**
 * IssueListItem - Compact list item for a single issue
 *
 * @param issue The issue to display
 * @param onClick Callback when item is clicked
 */
@Composable
private fun IssueListItem(
    issue: Issue,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Title and metadata
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = issue.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Status badge
                    Text(
                        text = issue.status.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(text = "•", color = MaterialTheme.colorScheme.onSurfaceVariant)

                    // Severity badge
                    Text(
                        text = issue.severity.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (issue.severity.name) {
                            "CRITICAL" -> MaterialTheme.colorScheme.error
                            "HIGH" -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            // Right: Chevron icon
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "View details",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
