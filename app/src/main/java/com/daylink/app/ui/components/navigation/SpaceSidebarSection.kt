package com.daylink.app.ui.components.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * SpaceSidebarSection - Hardcoded space dropdown matching frontend
 *
 * Spaces in Android (like frontend) are just UI navigation sections, NOT organizational units.
 * Hardcoded to "Personal" and "Work" like apps/frontend/components/dashboard/sidebar.tsx
 */
@Composable
fun SpaceSidebarSection(
    spaceName: String?,
    spaceId: String?,
    onSpaceClick: () -> Unit,
    onNewSpaceClick: () -> Unit
) {
    // Hardcoded space name (matches frontend - "Personal" or "Work")
    val displayName = "Personal"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = "SPACE",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        // Simple space display (not clickable since we only have one hardcoded space)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
