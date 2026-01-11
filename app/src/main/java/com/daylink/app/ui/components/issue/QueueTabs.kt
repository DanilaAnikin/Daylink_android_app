package com.daylink.app.ui.components.issue

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.daylink.app.data.local.enums.IssueQueue

/**
 * T077: QueueTabs.kt - TabRow for issue queues
 *
 * Features:
 * - 3 tabs: Bugs, Support Requests, Change Requests
 * - Material3 TabRow component
 * - Color-coded tab indicators
 * - Accessibility support
 */
@Composable
fun QueueTabs(
    selectedQueue: IssueQueue?,
    onQueueSelected: (IssueQueue?) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = listOf(
        "All" to null,
        "Bugs" to IssueQueue.BUGS,
        "Support" to IssueQueue.SUPPORT_REQUESTS,
        "Changes" to IssueQueue.CHANGE_REQUESTS
    )

    TabRow(
        selectedTabIndex = tabs.indexOfFirst { it.second == selectedQueue }.coerceAtLeast(0),
        modifier = modifier.semantics {
            contentDescription = "Issue queue filter tabs"
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        tabs.forEachIndexed { index, (label, queue) ->
            Tab(
                selected = selectedQueue == queue,
                onClick = { onQueueSelected(queue) },
                text = {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge
                    )
                },
                modifier = Modifier.semantics {
                    contentDescription = if (selectedQueue == queue) {
                        "$label tab selected"
                    } else {
                        "$label tab"
                    }
                }
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun QueueTabsPreview() {
    MaterialTheme {
        QueueTabs(
            selectedQueue = IssueQueue.BUGS,
            onQueueSelected = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun QueueTabsAllSelectedPreview() {
    MaterialTheme {
        QueueTabs(
            selectedQueue = null,
            onQueueSelected = {}
        )
    }
}
