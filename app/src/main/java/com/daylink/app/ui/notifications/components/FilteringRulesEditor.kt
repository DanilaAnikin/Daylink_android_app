// ui/notifications/components/FilteringRulesEditor.kt
package com.daylink.app.ui.notifications.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.daylink.app.domain.models.FilteringRules

/**
 * Filtering Rules Editor Component
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 5 - User Story 3 - Configure Notification Filtering Rules (T067)
 *
 * Provides UI for editing notification filtering rules:
 * - Toggle for filtering enabled/disabled
 * - App whitelist editor (add/remove package names)
 * - App blacklist editor (add/remove package names)
 * - Text pattern whitelist editor (add/remove patterns)
 * - Text pattern blacklist editor (add/remove patterns)
 *
 * **Usage**:
 * ```kotlin
 * FilteringRulesEditor(
 *     filteringRules = filteringRules,
 *     onFilteringEnabledChange = { enabled -> viewModel.setFilteringEnabled(enabled) },
 *     onAddAppToWhitelist = { pkg -> viewModel.addAppToWhitelist(pkg) },
 *     onRemoveAppFromWhitelist = { pkg -> viewModel.removeAppFromWhitelist(pkg) },
 *     // ... other callbacks
 * )
 * ```
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilteringRulesEditor(
    filteringRules: FilteringRules?,
    onFilteringEnabledChange: (Boolean) -> Unit,
    onAddAppToWhitelist: (String) -> Unit,
    onRemoveAppFromWhitelist: (String) -> Unit,
    onAddAppToBlacklist: (String) -> Unit,
    onRemoveAppFromBlacklist: (String) -> Unit,
    onAddTextToWhitelist: (String) -> Unit,
    onRemoveTextFromWhitelist: (String) -> Unit,
    onAddTextToBlacklist: (String) -> Unit,
    onRemoveTextFromBlacklist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Filtering Enabled Toggle
        FilteringEnabledToggle(
            enabled = filteringRules?.filteringEnabled ?: false,
            onEnabledChange = onFilteringEnabledChange
        )

        if (filteringRules?.filteringEnabled == true) {
            // App Whitelist Section
            ListEditorSection(
                title = "App Whitelist",
                description = "Apps that always pass filtering",
                items = filteringRules.appWhitelist,
                onAddItem = onAddAppToWhitelist,
                onRemoveItem = onRemoveAppFromWhitelist,
                textFieldLabel = "Package name (e.g., com.whatsapp)",
                testTagPrefix = "appWhitelist"
            )

            // App Blacklist Section
            ListEditorSection(
                title = "App Blacklist",
                description = "Apps that are always filtered out",
                items = filteringRules.appBlacklist,
                onAddItem = onAddAppToBlacklist,
                onRemoveItem = onRemoveAppFromBlacklist,
                textFieldLabel = "Package name (e.g., com.facebook.katana)",
                testTagPrefix = "appBlacklist"
            )

            // Text Whitelist Section
            ListEditorSection(
                title = "Text Whitelist",
                description = "Text patterns that always pass (case-insensitive)",
                items = filteringRules.textWhitelist,
                onAddItem = onAddTextToWhitelist,
                onRemoveItem = onRemoveTextFromWhitelist,
                textFieldLabel = "Pattern (e.g., urgent)",
                testTagPrefix = "textWhitelist"
            )

            // Text Blacklist Section
            ListEditorSection(
                title = "Text Blacklist",
                description = "Text patterns that are always filtered out",
                items = filteringRules.textBlacklist,
                onAddItem = onAddTextToBlacklist,
                onRemoveItem = onRemoveTextFromBlacklist,
                textFieldLabel = "Pattern (e.g., promotional)",
                testTagPrefix = "textBlacklist"
            )
        }
    }
}

/**
 * Toggle for enabling/disabling filtering
 */
@Composable
private fun FilteringEnabledToggle(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("filteringEnabledToggle"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Enable Filtering",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Apply whitelist/blacklist rules to notifications",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Switch(
            checked = enabled,
            onCheckedChange = onEnabledChange
        )
    }
}

/**
 * Generic list editor section for app/text patterns
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListEditorSection(
    title: String,
    description: String,
    items: List<String>,
    onAddItem: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    textFieldLabel: String,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Section Header
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Input Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = { Text(textFieldLabel) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("${testTagPrefix}TextField"),
                singleLine = true
            )

            IconButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        onAddItem(inputText.trim())
                        inputText = "" // Clear input after adding
                    }
                },
                modifier = Modifier.testTag("${testTagPrefix}AddButton"),
                enabled = inputText.isNotBlank()
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add")
            }
        }

        // Items List
        if (items.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    items.forEach { item ->
                        ItemRow(
                            text = item,
                            onRemove = { onRemoveItem(item) },
                            testTag = "${testTagPrefix}Remove_$item"
                        )
                    }
                }
            }
        } else {
            Text(
                text = "No items added",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }
}

/**
 * Individual item row with remove button
 */
@Composable
private fun ItemRow(
    text: String,
    onRemove: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )

        IconButton(
            onClick = onRemove,
            modifier = Modifier.testTag(testTag)
        ) {
            Icon(
                Icons.Default.Close,
                contentDescription = "Remove",
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}
