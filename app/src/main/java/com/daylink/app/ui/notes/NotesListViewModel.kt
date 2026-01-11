package com.daylink.app.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.config.WorkspaceManager
import com.daylink.app.data.local.constants.NoteConstants
import com.daylink.app.data.local.enums.NoteColor
import com.daylink.app.domain.models.Note
import com.daylink.app.domain.models.NoteFilterOptions
import com.daylink.app.domain.models.NoteListItem
import com.daylink.app.domain.models.NoteSortOption
import com.daylink.app.domain.repository.NotesRepository
import com.daylink.app.util.ApiResult
import com.daylink.app.util.NetworkMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * UI state for notes list screen
 */
data class NotesListUiState(
    val notes: List<NoteListItem> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val filterOptions: NoteFilterOptions = NoteFilterOptions(),
    val availableTags: List<String> = emptyList(),
    val isFilterSheetOpen: Boolean = false,
    val viewMode: ViewMode = ViewMode.GRID,
    val pendingSyncCount: Int = 0,
    val isOnline: Boolean = true
) {
    val isEmpty: Boolean get() = notes.isEmpty() && !isLoading
    val showEmptyState: Boolean get() = isEmpty && !filterOptions.isActive
    val showNoResults: Boolean get() = isEmpty && filterOptions.isActive
}

enum class ViewMode { LIST, GRID }

/**
 * One-time events for UI to handle
 */
sealed class NotesListEvent {
    data class NavigateToNote(val noteId: String) : NotesListEvent()
    object NavigateToCreate : NotesListEvent()
    data class ShowSnackbar(val message: String) : NotesListEvent()
    data class ShowError(val message: String) : NotesListEvent()
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class NotesListViewModel @Inject constructor(
    private val notesRepository: NotesRepository,
    private val workspaceManager: WorkspaceManager,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotesListUiState())
    val uiState: StateFlow<NotesListUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<NotesListEvent>()
    val events: SharedFlow<NotesListEvent> = _events.asSharedFlow()

    private val _searchQuery = MutableStateFlow("")

    init {
        observeNetworkState()
        observeNotes()
        observeTags()
        observeSearchDebounce()
        performInitialSync()
    }

    /**
     * Perform initial sync when ViewModel is created.
     * This ensures notes from server are fetched on first load.
     */
    private fun performInitialSync() {
        viewModelScope.launch {
            val workspaceId = workspaceManager.currentWorkspaceId.value
            val spaceId = workspaceManager.currentSpaceId.value

            if (workspaceId != null && spaceId != null && networkMonitor.isOnline) {
                android.util.Log.d("NotesListViewModel", "Performing initial sync for space $spaceId")
                when (val result = notesRepository.syncNotes(workspaceId, spaceId)) {
                    is ApiResult.Success -> {
                        android.util.Log.d("NotesListViewModel", "Initial sync completed successfully")
                    }
                    is ApiResult.Error -> {
                        android.util.Log.e("NotesListViewModel", "Initial sync failed: ${result.message}")
                    }
                    is ApiResult.NetworkError -> {
                        android.util.Log.e("NotesListViewModel", "Initial sync failed: network error")
                    }
                }
            }
        }
    }

    private fun observeNetworkState() {
        viewModelScope.launch {
            networkMonitor.isConnectedFlow.collect { isOnline ->
                _uiState.update { it.copy(isOnline = isOnline) }
            }
        }
    }

    private fun observeNotes() {
        viewModelScope.launch {
            combine(
                workspaceManager.currentWorkspaceId.filterNotNull(),
                workspaceManager.currentSpaceId.filterNotNull(),
                _uiState.map { it.filterOptions }.distinctUntilChanged()
            ) { workspaceId, spaceId, options ->
                android.util.Log.d("NotesListViewModel", "Combined flow triggered - search: ${options.search}")
                Triple(workspaceId, spaceId, options)
            }.flatMapLatest { (workspaceId, spaceId, options) ->
                android.util.Log.d("NotesListViewModel", "Calling getNotesFiltered with search: ${options.search}")
                notesRepository.getNotesFiltered(workspaceId, spaceId, options)
            }.catch { e ->
                android.util.Log.e("NotesListViewModel", "Error in observeNotes", e)
                _uiState.update { it.copy(error = e.message, isLoading = false) }
            }.collect { notes ->
                android.util.Log.d("NotesListViewModel", "Received ${notes.size} notes from repository")
                _uiState.update {
                    it.copy(
                        notes = notes.map { note -> NoteListItem.fromNote(note) },
                        isLoading = false,
                        error = null,
                        pendingSyncCount = notes.count { note -> note.isPendingSync }
                    )
                }
            }
        }
    }

    private fun observeTags() {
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

    private fun observeSearchDebounce() {
        viewModelScope.launch {
            _searchQuery
                .debounce(NoteConstants.SEARCH_DEBOUNCE_MS)
                .collect { query ->
                    android.util.Log.d("NotesListViewModel", "Debounced search query: '$query'")
                    val searchValue = query.takeIf { it.isNotBlank() }
                    android.util.Log.d("NotesListViewModel", "Search value (null if blank): ${searchValue ?: "null"}")
                    _uiState.update {
                        it.copy(
                            filterOptions = it.filterOptions.copy(
                                search = searchValue
                            )
                        )
                    }
                }
        }
    }

    // User actions
    fun onSearchQueryChange(query: String) {
        android.util.Log.d("NotesListViewModel", "onSearchQueryChange: '$query'")
        _searchQuery.value = query
    }

    fun onRefresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }

            val workspaceId = workspaceManager.currentWorkspaceId.value
            val spaceId = workspaceManager.currentSpaceId.value

            if (workspaceId != null && spaceId != null) {
                when (val result = notesRepository.syncNotes(workspaceId, spaceId)) {
                    is ApiResult.Success -> {
                        _uiState.update { it.copy(isRefreshing = false, error = null) }
                    }
                    is ApiResult.Error -> {
                        _uiState.update { it.copy(isRefreshing = false, error = result.message) }
                        _events.emit(NotesListEvent.ShowError(result.message ?: "Sync failed"))
                    }
                    is ApiResult.NetworkError -> {
                        _uiState.update { it.copy(isRefreshing = false, error = "No internet connection") }
                        _events.emit(NotesListEvent.ShowError("No internet connection"))
                    }
                }
            } else {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun onNoteClick(noteId: String) {
        viewModelScope.launch {
            _events.emit(NotesListEvent.NavigateToNote(noteId))
        }
    }

    fun onCreateClick() {
        viewModelScope.launch {
            _events.emit(NotesListEvent.NavigateToCreate)
        }
    }

    fun onDeleteNote(noteId: String) {
        viewModelScope.launch {
            val workspaceId = workspaceManager.currentWorkspaceId.value ?: return@launch

            when (val result = notesRepository.deleteNote(workspaceId, noteId)) {
                is ApiResult.Success -> {
                    _events.emit(NotesListEvent.ShowSnackbar("Note deleted"))
                }
                is ApiResult.Error -> {
                    _events.emit(NotesListEvent.ShowError(result.message ?: "Delete failed"))
                }
                is ApiResult.NetworkError -> {
                    _events.emit(NotesListEvent.ShowError("No internet connection"))
                }
            }
        }
    }

    fun onTogglePin(noteId: String) {
        viewModelScope.launch {
            val workspaceId = workspaceManager.currentWorkspaceId.value ?: return@launch
            notesRepository.togglePin(workspaceId, noteId)
        }
    }

    fun onFilterColorToggle(color: NoteColor) {
        _uiState.update { state ->
            val currentColors = state.filterOptions.colors.toMutableList()
            if (color in currentColors) {
                currentColors.remove(color)
            } else {
                currentColors.add(color)
            }
            state.copy(filterOptions = state.filterOptions.copy(colors = currentColors))
        }
    }

    fun onFilterTagToggle(tag: String) {
        _uiState.update { state ->
            val currentTags = state.filterOptions.tags.toMutableList()
            if (tag in currentTags) {
                currentTags.remove(tag)
            } else {
                currentTags.add(tag)
            }
            state.copy(filterOptions = state.filterOptions.copy(tags = currentTags))
        }
    }

    fun onFilterPinnedToggle() {
        _uiState.update { state ->
            state.copy(filterOptions = state.filterOptions.copy(pinnedOnly = !state.filterOptions.pinnedOnly))
        }
    }

    fun onSortChange(sortBy: NoteSortOption) {
        _uiState.update { it.copy(filterOptions = it.filterOptions.copy(sortBy = sortBy)) }
    }

    fun onFilterOptionsChange(options: NoteFilterOptions) {
        _uiState.update { it.copy(filterOptions = options) }
        // Update search query to match
        _searchQuery.value = options.search ?: ""
    }

    fun onClearFilters() {
        _searchQuery.value = ""
        _uiState.update { it.copy(filterOptions = NoteFilterOptions()) }
    }

    fun onToggleFilterSheet() {
        _uiState.update { it.copy(isFilterSheetOpen = !it.isFilterSheetOpen) }
    }

    fun onViewModeToggle() {
        _uiState.update { state ->
            state.copy(viewMode = if (state.viewMode == ViewMode.GRID) ViewMode.LIST else ViewMode.GRID)
        }
    }
}
