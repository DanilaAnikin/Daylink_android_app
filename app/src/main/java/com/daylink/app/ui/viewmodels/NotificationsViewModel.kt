package com.daylink.app.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.local.dao.NotificationDao
import com.daylink.app.data.models.CapturedNotification
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.daylink.app.data.local.entities.NotificationEntity

/**
 * ViewModel for Notifications Screen (Phase 21, Task T169).
 *
 * Manages notification list state and search functionality with debounced search.
 *
 * **Features:**
 * - Load notifications from backend API via repository
 * - Search notifications with 300ms debouncing
 * - Filter by filtering_status (show/hide filtered notifications)
 * - Pagination support (load more)
 * - Pull-to-refresh
 *
 * **Requirements:**
 * - FR-013: Search notifications by content
 * - FR-015: Filter by filtering_status
 * - SC-013: Search returns accurate results
 * - SC-028: Search performance <500ms
 *
 * @property notificationRepository Repository for notification data operations
 *
 * @see NotificationsScreen
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val notificationRepository: com.daylink.app.data.repository.NotificationRepository,
    private val workspaceManager: com.daylink.app.data.config.WorkspaceManager
) : ViewModel() {

    // ============================================================================
    // UI State
    // ============================================================================

    private val _uiState = MutableStateFlow(NotificationsUiState())
    val uiState: StateFlow<NotificationsUiState> = _uiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _showFilteredNotifications = MutableStateFlow(false)
    val showFilteredNotifications: StateFlow<Boolean> = _showFilteredNotifications.asStateFlow()

    private val _showOtherApps = MutableStateFlow(true)
    val showOtherApps: StateFlow<Boolean> = _showOtherApps.asStateFlow()

    // ============================================================================
    // Initialization
    // ============================================================================

    init {
        // Setup debounced search (300ms delay)
        viewModelScope.launch {
            _searchQuery
                .debounce(300) // Wait 300ms after user stops typing
                .distinctUntilChanged() // Only trigger if query changed
                .collect { query ->
                    performSearch(query)
                }
        }

        // Continuously observe notifications when workspace or filter toggle changes
        // Using flatMapLatest to automatically cancel previous observation when workspace/filter changes
        viewModelScope.launch {
            workspaceManager.currentWorkspaceId
                .flatMapLatest { workspaceId ->
                    if (workspaceId != null) {
                        // Combine workspace with showOtherApps to react to both changes
                        _showOtherApps.flatMapLatest { showFiltered ->
                            // First fetch from backend, then observe from local DB
                            viewModelScope.launch {
                                notificationRepository.fetchNotificationsFromBackend(
                                    workspaceId = workspaceId,
                                    showFiltered = showFiltered
                                )
                            }

                            // Return the continuous observation Flow
                            notificationRepository.observeNotifications(
                                workspaceId = workspaceId,
                                page = 0,
                                pageSize = 50,
                                showFiltered = showFiltered
                            )
                        }
                    } else {
                        // Return empty Flow if no workspace
                        flowOf(emptyList())
                    }
                }
                .collect { notifications ->
                    // Update UI whenever notifications change
                    // This includes when FCM saves a new notification
                    _uiState.value = _uiState.value.copy(
                        notifications = notifications.map { it.toCapturedNotification() },
                        isLoading = false,
                        error = null
                    )
                }
        }
    }

    // ============================================================================
    // Public API
    // ============================================================================

    /**
     * Load notifications for current workspace.
     *
     * Called on:
     * - Pull-to-refresh
     *
     * Fetches fresh data from backend API. The continuous observation set up in
     * the init block will automatically pick up the changes and update the UI.
     *
     * @param workspaceId Workspace UUID
     */
    fun loadNotifications(workspaceId: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                error = null
            )

            try {
                // Fetch notifications from backend API and save to local database
                // The continuous Flow observation will automatically update the UI
                val result = notificationRepository.fetchNotificationsFromBackend(
                    workspaceId = workspaceId,
                    showFiltered = _showOtherApps.value
                )

                if (result.isFailure) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = "Failed to refresh: ${result.exceptionOrNull()?.message}"
                    )
                } else {
                    // Success - the Flow observer will update the UI automatically
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = null
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = "Failed to refresh: ${e.message}"
                )
            }
        }
    }

    /**
     * Convert domain Notification to CapturedNotification for UI compatibility
     */
    private fun com.daylink.app.domain.models.Notification.toCapturedNotification(): CapturedNotification {
        return CapturedNotification(
            id = this.id.hashCode().toLong(),
            appName = this.friendlySourceApp ?: this.sourceApp ?: "Unknown",
            message = this.message,
            timestamp = java.time.Instant.ofEpochMilli(this.createdAt),
            workspaceId = this.workspaceId,
            syncStatus = CapturedNotification.SYNC_STATUS_SYNCED,
            createdAt = java.time.Instant.ofEpochMilli(this.createdAt),
            filteredOut = this.filteredOut
        )
    }

    /**
     * Update search query (triggers debounced search).
     *
     * Search executes after 300ms delay to avoid excessive database queries
     * while user is typing.
     *
     * @param query Search query (case-insensitive)
     */
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    /**
     * Toggle "Show filtered notifications" filter.
     *
     * When enabled, shows notifications with filtering_status = FILTERED_*.
     * When disabled, only shows notifications with filtering_status = PASSED.
     */
    fun toggleShowFilteredNotifications() {
        _showFilteredNotifications.value = !_showFilteredNotifications.value
        // Re-run search with new filter
        performSearch(_searchQuery.value)
    }

    /**
     * Set "Show other apps" toggle state.
     *
     * When enabled, shows ALL notifications including filtered ones.
     * When disabled, only shows notifications with filtered_out = false.
     *
     * The Flow observation in init will automatically react to this change.
     *
     * @param show Whether to show filtered notifications
     */
    fun setShowOtherApps(show: Boolean) {
        _showOtherApps.value = show
        // Flow observation will automatically re-query with new filter value
    }

    /**
     * Clear search query and show all notifications.
     */
    fun clearSearch() {
        _searchQuery.value = ""
    }

    /**
     * Refresh notifications (pull-to-refresh).
     */
    fun refresh() {
        workspaceManager.currentWorkspaceId.value?.let { workspaceId ->
            loadNotifications(workspaceId)
        }
    }

    // ============================================================================
    // Private Methods
    // ============================================================================

    /**
     * Perform search with current query and filters.
     *
     * Called after 300ms debounce delay from updateSearchQuery().
     *
     * When query is blank, the continuous observation from observeNotificationsForWorkspace()
     * handles the UI updates automatically, so we just clear the searching state.
     *
     * When query has text, we perform a one-time search in the local database.
     *
     * @param query Search query
     */
    private fun performSearch(query: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSearching = true)

            try {
                val workspaceId = workspaceManager.currentWorkspaceId.value ?: run {
                    _uiState.value = _uiState.value.copy(
                        isSearching = false,
                        error = "No workspace selected"
                    )
                    return@launch
                }

                if (query.isBlank()) {
                    // Empty query: The continuous observation will handle the UI update
                    // Just clear the searching state
                    _uiState.value = _uiState.value.copy(
                        isSearching = false,
                        error = null
                    )
                } else {
                    // Search by query using repository (one-time search in local database)
                    val searchResults = notificationRepository.searchNotifications(
                        workspaceId = workspaceId,
                        query = query,
                        page = 0,
                        pageSize = 50
                    )

                    _uiState.value = _uiState.value.copy(
                        notifications = searchResults.map { it.toCapturedNotification() },
                        isSearching = false,
                        error = null
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isSearching = false,
                    error = "Search failed: ${e.message}"
                )
            }
        }
    }
}

/**
 * UI state for NotificationsScreen.
 *
 * @property notifications List of notifications to display
 * @property isLoading True if initial load in progress
 * @property isSearching True if search in progress
 * @property error Error message (null if no error)
 */
data class NotificationsUiState(
    val notifications: List<CapturedNotification> = emptyList(),
    val isLoading: Boolean = false,
    val isSearching: Boolean = false,
    val error: String? = null
)
