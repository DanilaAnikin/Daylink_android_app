// ui/notifications/components/FilterToggle.kt
package com.daylink.app.ui.notifications.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Filter toggle component
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 3 - User Story 1: View and Search Notification History (T040)
 *
 * Provides:
 * - Material3 Switch
 * - Label: "Show other apps"
 * - Toggle callback
 *
 * **Behavior**:
 * - ON (true): Show all notifications (including from other apps)
 * - OFF (false): Show only enabled app notifications
 *
 * @param showFiltered Current toggle state
 * @param onToggle Toggle callback
 * @param modifier Modifier
 */
@Composable
fun FilterToggle(
    showFiltered: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Show all statuses",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )

        Spacer(modifier = Modifier.width(16.dp))

        Switch(
            checked = showFiltered,
            onCheckedChange = onToggle
        )
    }
}
