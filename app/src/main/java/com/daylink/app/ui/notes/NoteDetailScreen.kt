package com.daylink.app.ui.notes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.data.local.enums.NoteColor
import com.daylink.app.ui.notes.components.ColorPicker
import com.daylink.app.ui.notes.components.TagChipInput
import java.text.SimpleDateFormat
import java.util.*

/**
 * NoteDetailScreen - Note editor with auto-save
 *
 * Features:
 * - TopAppBar with back, done, pin, delete actions
 * - Title TextField
 * - Content TextField (multiline)
 * - Color picker
 * - Tag input with chips
 * - Save status indicator
 * - Delete confirmation dialog
 * - Done button (checkmark) saves and navigates back
 *
 * @param noteId Note ID for editing existing note, null for creating new note
 * @param onNavigateBack Navigate back to notes list
 * @param viewModel NoteDetailViewModel for state management
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteDetailScreen(
    noteId: String?,
    onNavigateBack: () -> Unit,
    viewModel: NoteDetailViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    var showDeleteDialog by remember { mutableStateOf(false) }
    val isNewNote = noteId == null

    // Load note if editing existing
    LaunchedEffect(noteId) {
        if (noteId != null) {
            viewModel.loadNote(noteId)
        }
    }

    // Handle navigation after delete
    LaunchedEffect(uiState) {
        if (uiState.note == null && !isNewNote && !uiState.isLoading) {
            // Note was deleted, navigate back
            onNavigateBack()
        }
    }

    // Handle events (NavigateBack, etc.)
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is NoteDetailEvent.NavigateBack -> onNavigateBack()
                is NoteDetailEvent.ShowSnackbar -> {
                    // Snackbar would be shown here if we had a SnackbarHost
                }
                is NoteDetailEvent.ShowError -> {
                    // Error would be shown here
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isNewNote) "New Note" else "Edit Note",
                        modifier = Modifier.semantics { heading() }
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.semantics {
                            contentDescription = "Navigate back"
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    // Done button
                    IconButton(
                        onClick = { viewModel.onBackPressed() },
                        enabled = uiState.canSave,
                        modifier = Modifier.semantics {
                            contentDescription = "Save and finish"
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Done",
                            tint = if (uiState.canSave) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                            }
                        )
                    }

                    // Pin button
                    if (!isNewNote) {
                        val isPinned = uiState.editableIsPinned
                        IconButton(
                            onClick = { viewModel.onPinToggle() },
                            modifier = Modifier.semantics {
                                contentDescription = if (isPinned) "Unpin note" else "Pin note"
                            }
                        ) {
                            Icon(
                                imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (isPinned) "Unpin" else "Pin",
                                tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Delete button
                    if (!isNewNote) {
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier.semantics {
                                contentDescription = "Delete note"
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        modifier = modifier
    ) { padding ->
        when {
            uiState.isLoading -> {
                LoadingState(modifier = Modifier.padding(padding))
            }
            uiState.error != null && uiState.note == null -> {
                ErrorState(
                    message = uiState.error ?: "Unknown error",
                    onRetry = { if (noteId != null) viewModel.loadNote(noteId) },
                    modifier = Modifier.padding(padding)
                )
            }
            else -> {
                NoteEditorContent(
                    uiState = uiState,
                    onTitleChange = { viewModel.onTitleChange(it) },
                    onContentChange = { viewModel.onContentChange(it) },
                    onColorChange = { viewModel.onColorChange(it) },
                    onPinToggle = { viewModel.onPinToggle() },
                    onTagInputChange = { viewModel.onTagInputChange(it) },
                    onAddTag = { viewModel.onAddTag(it) },
                    onRemoveTag = { viewModel.onRemoveTag(it) },
                    modifier = Modifier.padding(padding)
                )
            }
        }

        // Delete confirmation dialog
        if (showDeleteDialog) {
            ConfirmDeleteDialog(
                onConfirm = {
                    viewModel.onDeleteConfirm()
                    showDeleteDialog = false
                },
                onDismiss = { showDeleteDialog = false }
            )
        }
    }
}

/**
 * Note editor content with title, content, color picker, and tags
 */
@Composable
private fun NoteEditorContent(
    uiState: NoteDetailUiState,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onColorChange: (NoteColor) -> Unit,
    onPinToggle: () -> Unit,
    onTagInputChange: (String) -> Unit,
    onAddTag: (String) -> Unit,
    onRemoveTag: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            // Save status indicator
            SaveStatusIndicator(
                isDirty = uiState.hasUnsavedChanges,
                isSaving = uiState.isSaving,
                lastSavedAt = uiState.lastSavedAt
            )
        }

        item {
            // Title field
            OutlinedTextField(
                value = uiState.editableTitle,
                onValueChange = onTitleChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Note title" },
                placeholder = { Text("Title") },
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                isError = uiState.titleError != null,
                supportingText = uiState.titleError?.let { { Text(it) } }
            )
        }

        item {
            // Content field
            OutlinedTextField(
                value = uiState.editableContent,
                onValueChange = onContentChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp)
                    .semantics { contentDescription = "Note content" },
                placeholder = { Text("Start typing...") },
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                isError = uiState.contentError != null,
                supportingText = uiState.contentError?.let { { Text(it) } }
            )
        }

        item {
            // Color picker
            Text(
                text = "Color",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            ColorPicker(
                selectedColor = uiState.editableColor,
                onColorSelected = onColorChange
            )
        }

        item {
            // Tag input
            Text(
                text = "Tags",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            TagChipInput(
                tags = uiState.editableTags,
                suggestions = uiState.tagSuggestions,
                tagInput = uiState.tagInput,
                onTagInputChange = onTagInputChange,
                onTagAdd = onAddTag,
                onTagRemove = onRemoveTag
            )
        }

        item {
            // Metadata
            if (uiState.note != null) {
                NoteMetadata(
                    createdAt = uiState.note.createdAt,
                    updatedAt = uiState.note.updatedAt
                )
            }
        }
    }
}

/**
 * Save status indicator
 */
@Composable
private fun SaveStatusIndicator(
    isDirty: Boolean,
    isSaving: Boolean,
    lastSavedAt: Long?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        when {
            isSaving -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Saving...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            isDirty -> {
                Text(
                    text = "Unsaved changes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            lastSavedAt != null -> {
                Text(
                    text = "Saved at ${formatTime(lastSavedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Note metadata (created/updated timestamps)
 */
@Composable
private fun NoteMetadata(
    createdAt: Long,
    updatedAt: Long,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "Created: ${formatDateTime(createdAt)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Updated: ${formatDateTime(updatedAt)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Delete confirmation dialog
 */
@Composable
private fun ConfirmDeleteDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete Note") },
        text = { Text("Are you sure you want to delete this note? This action cannot be undone.") },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Loading state
 */
@Composable
private fun LoadingState(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}

/**
 * Error state with retry button
 */
@Composable
private fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error
            )
            Button(onClick = onRetry) {
                Text("Retry")
            }
        }
    }
}

/**
 * Format timestamp as time (HH:mm)
 */
private fun formatTime(timestamp: Long): String {
    val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
    return formatter.format(Date(timestamp))
}

/**
 * Format timestamp as date and time
 */
private fun formatDateTime(timestamp: Long): String {
    val formatter = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
    return formatter.format(Date(timestamp))
}
