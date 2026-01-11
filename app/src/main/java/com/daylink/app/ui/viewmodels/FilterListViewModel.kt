// ui/viewmodels/FilterListViewModel.kt
package com.daylink.app.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.repository.AdvancedNotificationFilterRepository
import com.daylink.app.domain.models.AdvancedNotificationFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * ViewModel for Advanced Filter List Screen
 *
 * **Feature**: Advanced Notification Filters
 * **Screens**: FilterListScreen
 *
 * Manages the list of advanced notification filters for a workspace:
 * - Load filters from repository (observes database)
 * - Toggle filter enabled/disabled state
 * - Delete filters
 * - Navigate to edit/create screens
 * - Handle workspace switching
 * - Error handling and loading states
 *
 * **StateFlow Exposed**:
 * - filters: List of advanced notification filters
 * - isLoading: Loading state
 * - errorMessage: Error message if operation fails
 *
 * **Usage**:
 * ```kotlin
 * val viewModel: FilterListViewModel = hiltViewModel()
 * val filters by viewModel.filters.collectAsState()
 * val isLoading by viewModel.isLoading.collectAsState()
 * ```
 */
@HiltViewModel
class FilterListViewModel @Inject constructor(
    private val filterRepository: AdvancedNotificationFilterRepository
) : ViewModel() {

    // ============================================================
    // State
    // ============================================================

    private val _filters = MutableStateFlow<List<AdvancedNotificationFilter>>(emptyList())
    val filters: StateFlow<List<AdvancedNotificationFilter>> = _filters.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var currentWorkspaceId: String? = null

    // ============================================================
    // Public Methods
    // ============================================================

    /**
     * Load filters for workspace from repository
     *
     * Observes filter changes reactively from the database.
     * Any updates to filters will automatically update the UI.
     *
     * @param workspaceId Workspace UUID
     * @param forceSync If true, sync from backend before loading (default: false)
     */
    fun loadFilters(workspaceId: String, forceSync: Boolean = false) {
        if (currentWorkspaceId == workspaceId && _filters.value.isNotEmpty() && !forceSync) {
            Timber.d("Filters already loaded for workspace: $workspaceId (${_filters.value.size} filters)")
            return
        }

        currentWorkspaceId = workspaceId
        _isLoading.value = true
        _errorMessage.value = null

        Timber.d("FilterListViewModel.loadFilters() called - workspaceId=$workspaceId, forceSync=$forceSync")

        viewModelScope.launch {
            try {
                // Sync from backend if requested
                if (forceSync) {
                    Timber.d("Syncing filters from backend before loading")
                    try {
                        val syncedCount = filterRepository.syncFiltersFromBackend(workspaceId)
                        Timber.i("Synced $syncedCount filters from backend")
                    } catch (e: Exception) {
                        Timber.w(e, "Backend sync failed, continuing with local filters")
                        // Don't fail the entire operation if sync fails
                    }
                }

                Timber.d("Starting to observe filters from repository")
                // Observe filters reactively from database
                filterRepository.observeFilters(workspaceId).collect { filtersList ->
                    _filters.value = filtersList.sortedByDescending { it.priority }
                    _isLoading.value = false

                    Timber.i("FilterListViewModel: Received ${filtersList.size} filters from repository for workspace: $workspaceId")
                    filtersList.forEach { filter ->
                        Timber.d("  - Filter: id=${filter.id}, name=${filter.name}, priority=${filter.priority}, enabled=${filter.isEnabled}")
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to load filters for workspace: $workspaceId")
                _errorMessage.value = "Failed to load filters: ${e.message}"
                _filters.value = emptyList()
                _isLoading.value = false
            }
        }
    }

    /**
     * Toggle filter enabled state
     *
     * Uses optimistic update: UI updates immediately, then syncs to database.
     * If database update fails, the change is reverted.
     *
     * @param filter Filter to toggle
     * @param enabled New enabled state
     */
    fun toggleFilterEnabled(filter: AdvancedNotificationFilter, enabled: Boolean) {
        viewModelScope.launch {
            // Store original filter for rollback
            val originalFilters = _filters.value

            try {
                // 1. Optimistic update: Update in-memory state first
                _filters.value = _filters.value.map {
                    if (it.id == filter.id) it.copy(
                        isEnabled = enabled,
                        updatedAt = System.currentTimeMillis()
                    ) else it
                }

                Timber.i("Optimistic update: ${filter.name} -> enabled=$enabled")

                // 2. Update database
                filterRepository.toggleFilterEnabled(filter.id, enabled)

                Timber.i("Database update successful: ${filter.name} -> enabled=$enabled")

                // 3. Trigger immediate notification sync to update filteredOut values
                if (currentWorkspaceId != null) {
                    Timber.d("Triggering immediate notification sync after filter toggle")
                    try {
                        val syncCount = filterRepository.triggerNotificationSync(currentWorkspaceId!!)
                        Timber.i("Synced $syncCount notifications after filter toggle")
                    } catch (syncError: Exception) {
                        Timber.w(syncError, "Failed to sync notifications after filter toggle (filter still toggled)")
                        // Don't fail the operation - filter was toggled successfully
                    }
                }

            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle filter: ${filter.name}")
                _errorMessage.value = "Failed to update filter: ${e.message}"

                // Revert optimistic update
                _filters.value = originalFilters
            }
        }
    }

    /**
     * Delete filter
     *
     * Performs soft delete (sets deletedAt timestamp).
     * Uses optimistic update for immediate UI feedback.
     *
     * @param filter Filter to delete
     */
    fun deleteFilter(filter: AdvancedNotificationFilter) {
        viewModelScope.launch {
            // Store original filters for rollback
            val originalFilters = _filters.value

            try {
                // 1. Optimistic update: Remove from in-memory state
                _filters.value = _filters.value.filter { it.id != filter.id }

                Timber.i("Optimistic delete: ${filter.name}")

                // 2. Soft delete in database
                filterRepository.deleteFilter(filter.id)

                Timber.i("Database delete successful: ${filter.name}")

                // 3. Trigger immediate notification sync to update filteredOut values
                if (currentWorkspaceId != null) {
                    Timber.d("Triggering immediate notification sync after filter deletion")
                    try {
                        val syncCount = filterRepository.triggerNotificationSync(currentWorkspaceId!!)
                        Timber.i("Synced $syncCount notifications after filter deletion")
                    } catch (syncError: Exception) {
                        Timber.w(syncError, "Failed to sync notifications after filter deletion (filter still deleted)")
                        // Don't fail the operation - filter was deleted successfully
                    }
                }

            } catch (e: Exception) {
                Timber.e(e, "Failed to delete filter: ${filter.name}")
                _errorMessage.value = "Failed to delete filter: ${e.message}"

                // Revert optimistic update
                _filters.value = originalFilters
            }
        }
    }

    /**
     * Sync filters from backend
     *
     * Syncs all filters from backend API to local database.
     * This is a lightweight operation that can be called frequently.
     * Shows loading state while syncing.
     *
     * @param workspaceId Workspace UUID (uses current workspace if not provided)
     */
    fun syncFromBackend(workspaceId: String? = null) {
        val targetWorkspaceId = workspaceId ?: currentWorkspaceId
        if (targetWorkspaceId == null) {
            Timber.w("Cannot sync: No workspace loaded")
            return
        }

        Timber.d("Syncing filters from backend for workspace: $targetWorkspaceId")
        _isLoading.value = true
        _errorMessage.value = null

        viewModelScope.launch {
            try {
                val syncedCount = filterRepository.syncFiltersFromBackend(targetWorkspaceId)
                Timber.i("Successfully synced $syncedCount filters from backend")

                _isLoading.value = false
            } catch (e: Exception) {
                Timber.e(e, "Failed to sync filters from backend")
                _errorMessage.value = "Failed to sync filters: ${e.message}"
                _isLoading.value = false
            }
        }
    }

    /**
     * Refresh filters from repository
     *
     * Re-loads filters for current workspace.
     * Used when returning from edit/create screens.
     */
    fun refresh() {
        val workspaceId = currentWorkspaceId
        if (workspaceId == null) {
            Timber.w("Cannot refresh: No workspace loaded")
            return
        }

        Timber.d("Refreshing filters for workspace: $workspaceId")

        // Force reload by clearing current workspace ID
        currentWorkspaceId = null
        loadFilters(workspaceId)
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _errorMessage.value = null
    }

    /**
     * Get filter count
     *
     * @return Number of filters in current list
     */
    fun getFilterCount(): Int {
        return _filters.value.size
    }

    /**
     * Get enabled filter count
     *
     * @return Number of enabled filters in current list
     */
    fun getEnabledFilterCount(): Int {
        return _filters.value.count { it.isEnabled }
    }

    override fun onCleared() {
        super.onCleared()
        Timber.d("FilterListViewModel cleared")
    }
}
