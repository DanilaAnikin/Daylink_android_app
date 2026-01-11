package com.daylink.app.ui.database

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daylink.app.domain.models.Issue

/**
 * GalleryView.kt - Card grid gallery view for issues
 *
 * Part of Feature 020: Phase 6 - User Story 4 (Manage Projects and Issues)
 * Task: T097
 *
 * Displays issues in a gallery grid with large cards.
 * Features:
 * - 2-column grid layout
 * - Large cards with cover images (placeholder)
 * - Key properties displayed
 * - Click handling for issue selection
 *
 * **Design**: Material3 cards in grid
 * **Performance**: LazyVerticalGrid for efficient rendering
 *
 * @param issues List of issues to display
 * @param onIssueClick Callback when user clicks an issue card
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-10-19
 */
@Composable
fun GalleryView(
    issues: List<Issue>,
    onIssueClick: (Issue) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(issues, key = { it.id }) { issue ->
            IssueGalleryCard(
                issue = issue,
                onClick = { onIssueClick(issue) }
            )
        }
    }
}

/**
 * IssueGalleryCard - Large card for a single issue in gallery view
 *
 * @param issue The issue to display
 * @param onClick Callback when card is clicked
 */
@Composable
private fun IssueGalleryCard(
    issue: Issue,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.75f)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Cover image placeholder (future enhancement: actual images)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Text(
                        text = issue.severity.name.take(1),
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            // Issue details
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = issue.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatusChip(text = issue.status.name)
                    SeverityChip(text = issue.severity.name)
                }
            }
        }
    }
}

@Composable
private fun StatusChip(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun SeverityChip(text: String) {
    val color = when (text) {
        "CRITICAL" -> MaterialTheme.colorScheme.error
        "HIGH" -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }

    Surface(
        color = color,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}
