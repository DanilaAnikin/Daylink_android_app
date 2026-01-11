// ui/viewmodels/chat/SpaceFilterViewModel.kt
package com.daylink.app.ui.viewmodels.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.network.SpaceApiService
import com.daylink.app.network.models.SpaceDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * ViewModel for managing space filter state (T079 - Phase 7)
 *
 * Shared state for space filtering across chat screens.
 * Manages selected space filter and available spaces list.
 *
 * ## Feature 096: Android Chat Frontend - Phase 7
 * Room filtering by space/project with Material Design 3 UI.
 *
 * ## State Management
 * - Selected space ID (null = "All Rooms")
 * - Available spaces list for dropdown
 * - Loading state for spaces
 *
 * ## Features
 * - T079: Space filter state management
 * - Workspace-scoped space list
 * - "All Rooms" default filter (null)
 *
 * @see SpaceApiService
 */
@HiltViewModel
class SpaceFilterViewModel @Inject constructor(
    private val spaceApiService: SpaceApiService
) : ViewModel() {

    // Selected space filter (null = "All Rooms")
    private val _selectedSpaceId = MutableStateFlow<String?>(null)
    val selectedSpaceId: StateFlow<String?> = _selectedSpaceId.asStateFlow()

    // Available spaces for dropdown
    private val _availableSpaces = MutableStateFlow<List<SpaceDto>>(emptyList())
    val availableSpaces: StateFlow<List<SpaceDto>> = _availableSpaces.asStateFlow()

    // Loading state
    private val _isLoadingSpaces = MutableStateFlow(false)
    val isLoadingSpaces: StateFlow<Boolean> = _isLoadingSpaces.asStateFlow()

    // Current workspace
    private val _currentWorkspaceId = MutableStateFlow<String?>(null)
    val currentWorkspaceId: StateFlow<String?> = _currentWorkspaceId.asStateFlow()

    /**
     * Initialize with workspace ID
     *
     * Loads available spaces for the workspace.
     *
     * @param workspaceId Current workspace UUID
     */
    fun initialize(workspaceId: String) {
        Timber.d("SpaceFilterViewModel: Initializing with workspace $workspaceId")

        if (_currentWorkspaceId.value != workspaceId) {
            _currentWorkspaceId.value = workspaceId
            _selectedSpaceId.value = null // Reset filter on workspace change
            loadSpaces(workspaceId)
        }
    }

    /**
     * Load spaces for workspace
     *
     * Fetches available spaces from backend API for space selector.
     *
     * @param workspaceId Workspace UUID
     */
    private fun loadSpaces(workspaceId: String) {
        viewModelScope.launch {
            try {
                _isLoadingSpaces.value = true
                Timber.d("SpaceFilterViewModel: Loading spaces for workspace $workspaceId")

                val response = spaceApiService.getSpaces(
                    workspaceId = workspaceId,
                    includeArchived = false
                )

                if (response.isSuccessful) {
                    _availableSpaces.value = response.body() ?: emptyList()
                    Timber.d("SpaceFilterViewModel: Loaded ${_availableSpaces.value.size} spaces")
                } else {
                    Timber.w("SpaceFilterViewModel: Failed to load spaces: ${response.code()}")
                    _availableSpaces.value = emptyList()
                }
            } catch (e: Exception) {
                Timber.e(e, "SpaceFilterViewModel: Error loading spaces")
                _availableSpaces.value = emptyList()
            } finally {
                _isLoadingSpaces.value = false
            }
        }
    }

    /**
     * Select a space filter
     *
     * @param spaceId Space UUID or null for "All Rooms"
     */
    fun selectSpace(spaceId: String?) {
        Timber.d("SpaceFilterViewModel: Selected space: $spaceId")
        _selectedSpaceId.value = spaceId
    }

    /**
     * Clear space filter
     *
     * Sets filter to "All Rooms" (null).
     */
    fun clearFilter() {
        Timber.d("SpaceFilterViewModel: Clearing space filter")
        _selectedSpaceId.value = null
    }

    /**
     * Get selected space name
     *
     * @return Space name or "All Rooms" if no filter
     */
    fun getSelectedSpaceName(): String {
        val spaceId = _selectedSpaceId.value ?: return "All Rooms"
        return _availableSpaces.value.find { it.id == spaceId }?.name ?: "All Rooms"
    }

    override fun onCleared() {
        super.onCleared()
        Timber.d("SpaceFilterViewModel: Cleared")
    }
}
