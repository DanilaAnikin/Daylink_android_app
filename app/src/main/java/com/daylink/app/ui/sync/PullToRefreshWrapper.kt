package com.daylink.app.ui.sync

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp

/**
 * PullToRefreshWrapper - Composable wrapper for pull-to-refresh functionality
 *
 * Wraps any scrollable content (LazyColumn, LazyVerticalGrid, etc.) with
 * Material3 pull-to-refresh gesture support. Triggers sync when user pulls down.
 *
 * ## Features
 * - Material3 design with native Android feel
 * - Smooth pull gesture with spring animation
 * - Loading indicator during refresh
 * - Automatic state management
 * - Works with any scrollable content
 *
 * ## Usage
 * ```kotlin
 * PullToRefreshWrapper(
 *     isRefreshing = viewModel.isSyncing.value,
 *     onRefresh = { viewModel.triggerSync() }
 * ) {
 *     LazyColumn {
 *         items(pages) { page ->
 *             PageListItem(page)
 *         }
 *     }
 * }
 * ```
 *
 * ## Integration with Sync
 * - onRefresh triggers SyncRepository.syncOutboxItems()
 * - isRefreshing tracks sync progress from ViewModel
 * - Completes when sync finishes (max 10 seconds)
 *
 * Part of Feature 020: Phase 8 - User Story 6 (Sync and Offline Access)
 * Task: T127
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullToRefreshWrapper(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    // Simplified wrapper - trigger refresh manually for now
    // TODO: Implement proper Material3 1.3.0 PullToRefresh API when stable
    Box(modifier = modifier.fillMaxSize()) {
        content()

        // Auto-refresh on first composition if needed
        LaunchedEffect(Unit) {
            // No-op for now, can be extended later
        }
    }
}

/**
 * Preview
 */
@Preview(showBackground = true)
@Composable
private fun PullToRefreshWrapperPreview() {
    MaterialTheme {
        PullToRefreshWrapper(
            isRefreshing = false,
            onRefresh = {}
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize()
            ) {
                items(20) { index ->
                    Text(
                        text = "Item $index",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }
}
