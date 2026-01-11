package com.daylink.app.ui.notes.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

/**
 * Tag chip input component with autocomplete suggestions.
 *
 * Features:
 * - Display existing tags as removable chips
 * - Input field with IME action for adding tags
 * - Autocomplete suggestions (minimum 2 chars typed)
 * - Maximum tags limit (default: 10)
 * - Maximum tag length limit (default: 30)
 * - Material 3 styling with InputChip
 *
 * @param tags Current list of tags
 * @param suggestions List of autocomplete suggestions
 * @param tagInput Current input text
 * @param onTagInputChange Callback when input changes
 * @param onTagAdd Callback when a tag should be added
 * @param onTagRemove Callback when a tag should be removed
 * @param modifier Modifier for the component
 * @param maxTags Maximum number of tags allowed
 * @param maxTagLength Maximum characters per tag
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TagChipInput(
    tags: List<String>,
    suggestions: List<String>,
    tagInput: String,
    onTagInputChange: (String) -> Unit,
    onTagAdd: (String) -> Unit,
    onTagRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
    maxTags: Int = 10,
    maxTagLength: Int = 30
) {
    var isFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    // Show suggestions when:
    // 1. Input field is focused
    // 2. At least 2 characters typed
    // 3. There are suggestions available
    val showSuggestions = isFocused && tagInput.length >= 2 && suggestions.isNotEmpty()

    // Calculate if max tags reached
    val isMaxTagsReached = tags.size >= maxTags
    val tagsRemaining = maxTags - tags.size

    Column(modifier = modifier) {
        // Existing tags as chips
        if (tags.isNotEmpty()) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tags.forEach { tag ->
                    InputChip(
                        selected = false,
                        onClick = { },
                        label = { Text(tag) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove tag",
                                modifier = Modifier.clickable { onTagRemove(tag) }
                            )
                        }
                    )
                }
            }
        }

        // Input field for new tags
        Box {
            OutlinedTextField(
                value = tagInput,
                onValueChange = { newValue ->
                    // Enforce max tag length during input
                    if (newValue.length <= maxTagLength) {
                        onTagInputChange(newValue)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focusState ->
                        isFocused = focusState.isFocused
                    },
                label = { Text("Add tags") },
                placeholder = { Text("Type to add tags...") },
                enabled = !isMaxTagsReached,
                supportingText = {
                    when {
                        isMaxTagsReached -> {
                            Text(
                                text = "Maximum $maxTags tags reached",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        tagsRemaining <= 3 && tags.isNotEmpty() -> {
                            Text(
                                text = "$tagsRemaining tag${if (tagsRemaining != 1) "s" else ""} remaining",
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        tagInput.length >= maxTagLength -> {
                            Text(
                                text = "Maximum $maxTagLength characters per tag",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        else -> {
                            Text("Press Done to add tag")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        val trimmedTag = tagInput.trim()
                        if (trimmedTag.isNotEmpty() &&
                            !tags.contains(trimmedTag) &&
                            tags.size < maxTags &&
                            trimmedTag.length <= maxTagLength
                        ) {
                            onTagAdd(trimmedTag)
                            focusManager.clearFocus()
                        }
                    }
                )
            )

            // Autocomplete suggestions dropdown
            if (showSuggestions) {
                Popup(
                    onDismissRequest = { isFocused = false },
                    properties = PopupProperties(
                        focusable = false,
                        dismissOnBackPress = true,
                        dismissOnClickOutside = true
                    )
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .padding(horizontal = 8.dp),
                        shape = RoundedCornerShape(8.dp),
                        shadowElevation = 8.dp,
                        tonalElevation = 2.dp
                    ) {
                        LazyColumn {
                            items(suggestions) { suggestion ->
                                SuggestionItem(
                                    suggestion = suggestion,
                                    onClick = {
                                        // Only add if not duplicate and within limits
                                        if (!tags.contains(suggestion) && tags.size < maxTags) {
                                            onTagAdd(suggestion)
                                        }
                                        onTagInputChange("")
                                        focusManager.clearFocus()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Single suggestion item in the autocomplete dropdown.
 */
@Composable
private fun SuggestionItem(
    suggestion: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = suggestion,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
