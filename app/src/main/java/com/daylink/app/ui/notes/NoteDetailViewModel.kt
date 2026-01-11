package com.daylink.app.ui.notes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.local.constants.NoteConstants
import com.daylink.app.data.local.enums.NoteColor
import com.daylink.app.domain.models.Note
import com.daylink.app.domain.repository.NotesRepository
import com.daylink.app.data.config.WorkspaceManager
import com.daylink.app.util.ApiResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * UI state for note detail/editor screen
 */
data class NoteDetailUiState(
    val note: Note? = null,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val error: String? = null,
    val hasUnsavedChanges: Boolean = false,
    val lastSavedAt: Long? = null,
    val showDeleteDialog: Boolean = false,
    val isDeleting: Boolean = false,

    // Editable fields
    val editableTitle: String = "",
    val editableContent: String = "",
    val editableColor: NoteColor = NoteColor.DEFAULT,
    val editableTags: List<String> = emptyList(),
    val editableIsPinned: Boolean = false,

    // Tag input
    val tagInput: String = "",
    val tagSuggestions: List<String> = emptyList(),
    val availableTags: List<String> = emptyList()
) {
    val isNewNote: Boolean get() = note == null
    val titleCharCount: Int get() = editableTitle.length
    val contentCharCount: Int get() = editableContent.length
    val canSave: Boolean get() = editableTitle.isNotBlank() && !isSaving
    val titleError: String? get() = when {
        editableTitle.length > NoteConstants.TITLE_MAX_LENGTH ->
            "Title too long (max ${NoteConstants.TITLE_MAX_LENGTH})"
        else -> null
    }
    val contentError: String? get() = when {
        editableContent.length > NoteConstants.CONTENT_MAX_LENGTH ->
            "Content too long (max ${NoteConstants.CONTENT_MAX_LENGTH})"
        else -> null
    }
    val tagsError: String? get() = when {
        editableTags.size > NoteConstants.MAX_TAGS ->
            "Too many tags (max ${NoteConstants.MAX_TAGS})"
        else -> null
    }
}

sealed class NoteDetailEvent {
    object NavigateBack : NoteDetailEvent()
    data class ShowSnackbar(val message: String) : NoteDetailEvent()
    data class ShowError(val message: String) : NoteDetailEvent()
}

@OptIn(FlowPreview::class)
@HiltViewModel
class NoteDetailViewModel @Inject constructor(
    private val notesRepository: NotesRepository,
    private val workspaceManager: WorkspaceManager,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val noteId: String? = savedStateHandle["noteId"]

    private val _uiState = MutableStateFlow(NoteDetailUiState())
    val uiState: StateFlow<NoteDetailUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<NoteDetailEvent>()
    val events: SharedFlow<NoteDetailEvent> = _events.asSharedFlow()

    private val _autoSaveTrigger = MutableSharedFlow<Unit>()

    init {
        if (noteId != null) {
            loadNote(noteId)
        } else {
            _uiState.update { it.copy(isLoading = false) }
        }
        loadAvailableTags()
        setupAutoSave()
    }

    fun loadNote(id: String) {
        viewModelScope.launch {
            val workspaceId = workspaceManager.currentWorkspaceId.value ?: return@launch

            notesRepository.getNoteById(workspaceId, id)
                .filterNotNull()
                .first()
                .let { note ->
                    _uiState.update {
                        it.copy(
                            note = note,
                            isLoading = false,
                            editableTitle = note.title,
                            editableContent = note.content,
                            editableColor = note.color,
                            editableTags = note.tags,
                            editableIsPinned = note.isPinned
                        )
                    }
                }
        }
    }

    private fun loadAvailableTags() {
        viewModelScope.launch {
            combine(
                workspaceManager.currentWorkspaceId.filterNotNull(),
                workspaceManager.currentSpaceId.filterNotNull()
            ) { workspaceId, spaceId ->
                Pair(workspaceId, spaceId)
            }.flatMapLatest { (workspaceId, spaceId) ->
                notesRepository.getTags(workspaceId, spaceId)
            }.collect { tags ->
                _uiState.update { it.copy(availableTags = tags) }
            }
        }
    }

    private fun setupAutoSave() {
        viewModelScope.launch {
            _autoSaveTrigger
                .debounce(NoteConstants.AUTO_SAVE_DEBOUNCE_MS)
                .collect {
                    if (_uiState.value.hasUnsavedChanges && _uiState.value.canSave) {
                        saveNote()
                    }
                }
        }
    }

    private fun triggerAutoSave() {
        viewModelScope.launch {
            _autoSaveTrigger.emit(Unit)
        }
    }

    // Field update methods
    fun onTitleChange(title: String) {
        if (title.length <= NoteConstants.TITLE_MAX_LENGTH + 10) { // Allow slight over for UX
            _uiState.update { it.copy(editableTitle = title, hasUnsavedChanges = true) }
            triggerAutoSave()
        }
    }

    fun onContentChange(content: String) {
        if (content.length <= NoteConstants.CONTENT_MAX_LENGTH + 100) {
            _uiState.update { it.copy(editableContent = content, hasUnsavedChanges = true) }
            triggerAutoSave()
        }
    }

    fun onColorChange(color: NoteColor) {
        _uiState.update { it.copy(editableColor = color, hasUnsavedChanges = true) }
        triggerAutoSave()
    }

    fun onPinToggle() {
        _uiState.update { it.copy(editableIsPinned = !it.editableIsPinned, hasUnsavedChanges = true) }
        triggerAutoSave()
    }

    // Tag management
    fun onTagInputChange(input: String) {
        val suggestions = if (input.length >= 2) {
            _uiState.value.availableTags
                .filter { it.contains(input, ignoreCase = true) && it !in _uiState.value.editableTags }
                .take(5)
        } else {
            emptyList()
        }
        _uiState.update { it.copy(tagInput = input, tagSuggestions = suggestions) }
    }

    fun onAddTag(tag: String) {
        val cleanTag = tag.trim().take(NoteConstants.TAG_MAX_LENGTH)
        if (cleanTag.isNotBlank() && _uiState.value.editableTags.size < NoteConstants.MAX_TAGS) {
            if (cleanTag !in _uiState.value.editableTags) {
                _uiState.update {
                    it.copy(
                        editableTags = it.editableTags + cleanTag,
                        tagInput = "",
                        tagSuggestions = emptyList(),
                        hasUnsavedChanges = true
                    )
                }
                triggerAutoSave()
            }
        }
    }

    fun onRemoveTag(tag: String) {
        _uiState.update {
            it.copy(
                editableTags = it.editableTags - tag,
                hasUnsavedChanges = true
            )
        }
        triggerAutoSave()
    }

    // Save/Delete operations
    fun saveNote() {
        viewModelScope.launch {
            performSave()
        }
    }

    private suspend fun performSave() {
        val state = _uiState.value
        if (!state.canSave) return

        _uiState.update { it.copy(isSaving = true) }

        val workspaceId = workspaceManager.currentWorkspaceId.value ?: return
        val spaceId = workspaceManager.currentSpaceId.value ?: return

        val result = if (state.isNewNote) {
            notesRepository.createNote(
                workspaceId = workspaceId,
                spaceId = spaceId,
                title = state.editableTitle.trim(),
                content = state.editableContent,
                color = state.editableColor,
                tags = state.editableTags,
                isPinned = state.editableIsPinned
            )
        } else {
            notesRepository.updateNote(
                workspaceId = workspaceId,
                noteId = state.note!!.id,
                title = state.editableTitle.trim(),
                content = state.editableContent,
                color = state.editableColor,
                tags = state.editableTags,
                isPinned = state.editableIsPinned
            )
        }

        when (result) {
            is ApiResult.Success -> {
                _uiState.update {
                    it.copy(
                        note = result.data,
                        isSaving = false,
                        hasUnsavedChanges = false,
                        lastSavedAt = System.currentTimeMillis()
                    )
                }
            }
            is ApiResult.Error -> {
                _uiState.update { it.copy(isSaving = false, error = result.message) }
                _events.emit(NoteDetailEvent.ShowError(result.message ?: "Save failed"))
            }
            is ApiResult.NetworkError -> {
                _uiState.update { it.copy(isSaving = false, error = "No internet connection") }
                _events.emit(NoteDetailEvent.ShowError("No internet connection"))
            }
        }
    }

    fun onDeleteRequest() {
        _uiState.update { it.copy(showDeleteDialog = true) }
    }

    fun onDeleteDismiss() {
        _uiState.update { it.copy(showDeleteDialog = false) }
    }

    fun onDeleteConfirm() {
        viewModelScope.launch {
            val note = _uiState.value.note ?: return@launch
            val workspaceId = workspaceManager.currentWorkspaceId.value ?: return@launch

            _uiState.update { it.copy(isDeleting = true, showDeleteDialog = false) }

            when (val result = notesRepository.deleteNote(workspaceId, note.id)) {
                is ApiResult.Success -> {
                    _events.emit(NoteDetailEvent.ShowSnackbar("Note deleted"))
                    _events.emit(NoteDetailEvent.NavigateBack)
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isDeleting = false) }
                    _events.emit(NoteDetailEvent.ShowError(result.message ?: "Delete failed"))
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(isDeleting = false) }
                    _events.emit(NoteDetailEvent.ShowError("No internet connection"))
                }
            }
        }
    }

    fun onBackPressed() {
        viewModelScope.launch {
            if (_uiState.value.hasUnsavedChanges && _uiState.value.canSave) {
                performSave()
            }
            _events.emit(NoteDetailEvent.NavigateBack)
        }
    }
}
