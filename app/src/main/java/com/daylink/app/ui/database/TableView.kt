package com.daylink.app.ui.database

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daylink.app.domain.models.Issue

/**
 * TableView.kt - Spreadsheet-like table view for issues
 *
 * Part of Feature 020: Phase 6 - User Story 4 (Manage Projects and Issues)
 * Task: T094
 *
 * Displays issues in a table format with customizable columns.
 * Features:
 * - LazyColumn for virtualized scrolling (handles 100+ issues smoothly)
 * - Header row with column titles
 * - Data rows with issue properties
 * - Configurable visible columns
 * - Click handling for issue selection
 *
 * **Design**: Material3 with card-based rows for clarity
 * **Performance**: Virtualized scrolling with LazyColumn
 *
 * @param issues List of issues to display
 * @param visibleColumns List of column names to show (e.g., ["title", "status", "severity"])
 * @param onIssueClick Callback when user clicks an issue row
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-10-19
 */
@Composable
fun TableView(
    issues: List<Issue>,
    visibleColumns: List<String>,
    onIssueClick: (Issue) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        // Header row
        item {
            TableHeaderRow(visibleColumns)
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Data rows
        items(issues, key = { it.id }) { issue ->
            TableDataRow(
                issue = issue,
                visibleColumns = visibleColumns,
                onClick = { onIssueClick(issue) }
            )
        }
    }
}

/**
 * TableHeaderRow - Header row with column titles
 *
 * @param visibleColumns List of column names to display
 */
@Composable
private fun TableHeaderRow(visibleColumns: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleColumns.forEach { column ->
                Text(
                    text = formatColumnName(column),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * TableDataRow - Data row for a single issue
 *
 * @param issue The issue to display
 * @param visibleColumns List of columns to show
 * @param onClick Callback when row is clicked
 */
@Composable
private fun TableDataRow(
    issue: Issue,
    visibleColumns: List<String>,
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleColumns.forEach { column ->
                Text(
                    text = getColumnValue(issue, column),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * Format column name for display (e.g., "created_at" -> "Created At")
 */
private fun formatColumnName(column: String): String {
    return column
        .split("_")
        .joinToString(" ") { it.replaceFirstChar { char -> char.uppercase() } }
}

/**
 * Get column value from issue based on column name
 */
private fun getColumnValue(issue: Issue, column: String): String {
    return when (column) {
        "title" -> issue.title
        "status" -> issue.status.name
        "severity" -> issue.severity.name
        "impact" -> issue.impact.name
        "queue" -> issue.queue.name
        "assignee" -> issue.assigneeId ?: "Unassigned"
        "created_at" -> formatInstant(issue.createdAt)
        "updated_at" -> formatInstant(issue.updatedAt)
        else -> "-"
    }
}

/**
 * Format timestamp for display (milliseconds to readable date)
 */
private fun formatTimestamp(timestamp: Long): String {
    return try {
        val formatter = java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.getDefault())
        formatter.format(java.util.Date(timestamp))
    } catch (e: Exception) {
        "-"
    }
}

/**
 * Format Instant for display
 * Accepts kotlinx.datetime.Instant
 */
private fun formatInstant(instant: kotlinx.datetime.Instant): String {
    return formatTimestamp(instant.toEpochMilliseconds())
}
