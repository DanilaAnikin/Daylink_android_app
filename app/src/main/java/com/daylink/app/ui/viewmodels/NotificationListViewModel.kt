// ui/viewmodels/NotificationListViewModel.kt
package com.daylink.app.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.domain.models.Notification
import com.daylink.app.domain.models.SyncProgress
import com.daylink.app.domain.usecases.GetNotificationsUseCase
import com.daylink.app.domain.usecases.SearchNotificationsUseCase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/**
 * ViewModel for notification list screen
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 3 & 4 - User Story 1 & 2: View, Search, and Real-Time Updates (T036, T057)
 *
 * **Phase 3 Features**:
 * - Paginated notification loading (50 items per page)
 * - FTS5 full-text search with debouncing (300ms)
 * - Workspace switching (< 200ms target)
 * - Pull-to-refresh support
 * - Infinite scroll pagination
 *
 * **Phase 4 Features (T057)**:
 * - Unread notification counter per workspace
 * - Increment on notification_created WebSocket message
 * - Reset when user views workspace
 *
 * **Filter Handling**:
 * - Backend provides `filteredOut` field (Boolean) on each notification
 * - Client reads this field directly - no client-side filter evaluation
 * - `showFiltered` defaults to true to support 3-column filter visualization UI
 * - When true, all notifications (including filtered) are loaded for display in columns
 *
 * **Performance Targets**:
 * - Workspace switch: p99 < 200ms
 * - Search debouncing: 300ms
 * - List render: 60 FPS (< 16.67ms per frame)
 * - Real-time delivery: < 2s (SC-003)
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class NotificationListViewModel @Inject constructor(
    private val getNotificationsUseCase: GetNotificationsUseCase,
    private val searchNotificationsUseCase: SearchNotificationsUseCase,
    private val webSocketService: com.daylink.app.services.NotificationWebSocketService,
    private val notificationRepository: com.daylink.app.data.repository.NotificationRepository,
    private val ttsManager: com.daylink.app.audio.AudioRoutingTtsManager,
    private val ttsDeduplicationManager: com.daylink.app.audio.TtsDeduplicationManager
) : ViewModel() {

    companion object {
        private const val PAGE_SIZE = 50
        private const val SEARCH_DEBOUNCE_MS = 300L
    }

    // State flows
    private val _notifications = MutableStateFlow<List<Notification>>(emptyList())
    val notifications: StateFlow<List<Notification>> = _notifications.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _showFiltered = MutableStateFlow(true)
    val showFiltered: StateFlow<Boolean> = _showFiltered.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _currentWorkspace = MutableStateFlow<String?>(null)
    val currentWorkspace: StateFlow<String?> = _currentWorkspace.asStateFlow()

    private val _currentPage = MutableStateFlow(0)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    private val _hasMorePages = MutableStateFlow(true)
    val hasMorePages: StateFlow<Boolean> = _hasMorePages.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    // Phase 4: Unread notification counter per workspace (T057)
    private val _unreadCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val unreadCounts: StateFlow<Map<String, Int>> = _unreadCounts.asStateFlow()

    // Delete all confirmation dialog state
    private val _showDeleteAllConfirmation = MutableStateFlow(false)
    val showDeleteAllConfirmation: StateFlow<Boolean> = _showDeleteAllConfirmation.asStateFlow()

    private val _isDeletingAll = MutableStateFlow(false)
    val isDeletingAll: StateFlow<Boolean> = _isDeletingAll.asStateFlow()

    // Sync progress for incremental sync
    private val _syncProgress = MutableStateFlow<SyncProgress?>(null)
    val syncProgress: StateFlow<SyncProgress?> = _syncProgress.asStateFlow()

    // Jobs
    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var webSocketJob: Job? = null

    // Track if a load is already in progress to prevent duplicate calls
    private var isLoadInProgress = false

    init {
        android.util.Log.d("NotificationListVM", "=== VIEWMODEL INIT ===")
        Timber.d("NotificationListViewModel initialized")

        // Setup search debouncing
        setupSearchDebouncing()

        // Phase 4: Connect to WebSocket for real-time updates (T059)
        connectWebSocket()

        android.util.Log.d("NotificationListVM", "=== VIEWMODEL INIT COMPLETE ===")
    }

    /**
     * Connect to WebSocket service for real-time notification updates
     *
     * **Phase 4 (T059)**: Collects notificationEvents SharedFlow from WebSocketService
     * and handles Created/Updated/Deleted events to update UI in real-time.
     *
     * **Event Handling**:
     * - notification_created: Add to list with fade-in animation, increment unread count for other workspaces
     * - notification_updated: Update existing notification in list
     * - notification_deleted: Remove from list with fade-out animation
     * - error: Show error message
     *
     * **Performance Target**: Real-time delivery < 2s (SC-003)
     *
     * **Note**: Changed from StateFlow to SharedFlow with replay=0 to prevent duplicate TTS
     * when ViewModel is recreated (e.g., configuration changes). SharedFlow only emits new events.
     */
    private fun connectWebSocket() {
        webSocketJob = viewModelScope.launch {
            webSocketService.notificationEvents.collect { event ->
                when (event) {
                    is com.daylink.app.services.NotificationWebSocketService.NotificationEvent.Created -> {
                        handleNotificationCreated(event.notification, event.shouldAnimateFadeIn)
                    }
                    is com.daylink.app.services.NotificationWebSocketService.NotificationEvent.Updated -> {
                        handleNotificationUpdated(event.notification)
                    }
                    is com.daylink.app.services.NotificationWebSocketService.NotificationEvent.Deleted -> {
                        handleNotificationDeleted(event.notificationId, event.shouldAnimateFadeOut)
                    }
                    is com.daylink.app.services.NotificationWebSocketService.NotificationEvent.Error -> {
                        _errorMessage.value = event.message
                    }
                }
            }
        }
    }


    /**
     * Handle notification_created event from WebSocket
     *
     * **Phase 4 (T059)**: Add notification to list if it belongs to current workspace,
     * otherwise increment unread count for the notification's workspace.
     *
     * **Feature 039 - Fix Duplicate Notifications**:
     * Check if notification already exists in the list before adding.
     * Prevents WebSocket events from creating UI duplicates when notification
     * was already added by NotificationListenerService or FcmNotificationService.
     *
     * **Filter Handling**:
     * Backend provides `filteredOut` field - no client-side evaluation needed.
     * TTS skips filtered notifications (filteredOut = true).
     */
    private fun handleNotificationCreated(notification: Notification, shouldAnimateFadeIn: Boolean) {
        Timber.d("Notification created via WebSocket: ${notification.id} (workspace=${notification.workspaceId})")

        if (notification.workspaceId == _currentWorkspace.value) {
            // Feature 039: Check if notification already exists in the list
            val existingNotification = _notifications.value.find { it.id == notification.id }
            if (existingNotification != null) {
                Timber.w("Duplicate notification detected in WebSocket event, skipping UI update (id=${notification.id})")
                return
            }

            // Add notification to list
            val updatedList = listOf(notification) + _notifications.value
            _notifications.value = updatedList
            Timber.i("Added notification to current workspace: ${notification.id}")

            // Read notification aloud via TTS (with deduplication check)
            // Skip TTS for filtered notifications
            if (!notification.isFiltered && ttsDeduplicationManager.shouldSpeak(notification.message)) {
                try {
                    Timber.d("Reading notification aloud: ${notification.message}")
                    ttsManager.speak(notification.message, isServerMessage = false)
                } catch (e: Exception) {
                    Timber.e(e, "Failed to speak notification: ${notification.id}")
                }
            } else if (notification.isFiltered) {
                Timber.d("Skipping TTS for filtered notification: ${notification.id}")
            } else {
                Timber.d("Skipping duplicate TTS for notification: ${notification.id}")
            }
        } else {
            // Increment unread count for other workspace
            incrementUnreadCount(notification.workspaceId)
            Timber.d("Incremented unread count for workspace: ${notification.workspaceId}")
        }
    }

    /**
     * Handle notification_updated event from WebSocket
     *
     * **Phase 4 (T059)**: Update existing notification in list if it belongs to current workspace.
     */
    private fun handleNotificationUpdated(notification: Notification) {
        Timber.d("Notification updated via WebSocket: ${notification.id}")

        if (notification.workspaceId == _currentWorkspace.value) {
            // Find and replace notification in list
            val updatedList = _notifications.value.map { existing ->
                if (existing.id == notification.id) notification else existing
            }
            _notifications.value = updatedList
            Timber.i("Updated notification in current workspace: ${notification.id}")
        }
    }

    /**
     * Handle notification_deleted event from WebSocket
     *
     * **Phase 4 (T059)**: Remove notification from list if it belongs to current workspace.
     */
    private fun handleNotificationDeleted(notificationId: String, shouldAnimateFadeOut: Boolean) {
        Timber.d("Notification deleted via WebSocket: $notificationId")

        // Remove from list if present
        val updatedList = _notifications.value.filter { it.id != notificationId }
        if (updatedList.size < _notifications.value.size) {
            _notifications.value = updatedList
            Timber.i("Removed notification from current workspace: $notificationId")
        }
    }

    /**
     * Load notifications for workspace from backend API
     *
     * **Architecture Change**: Backend-first - fetches directly from API, NO local database sync
     * Clears existing list and loads first page from backend.
     * Phase 4: Resets unread count for workspace (T057)
     *
     * **Filter Handling**: Backend provides `filteredOut` field - no client-side evaluation needed.
     *
     * **Deduplication**: Prevents duplicate calls by checking if a load is already in progress
     * for the same workspace. This fixes the race condition where second call cancels the first.
     *
     * **Fixed Loading Indicator**: Works like refresh() - syncs first, then observes Flow.
     * Loading indicator is controlled by sync completion, not arbitrary delays.
     */
    fun loadNotifications(workspaceId: String) {
        android.util.Log.d("NotificationLoad", "=== loadNotifications() called for workspace: $workspaceId ===")
        android.util.Log.d("NotificationLoad", "  isLoadInProgress: $isLoadInProgress")
        android.util.Log.d("NotificationLoad", "  currentWorkspace: ${_currentWorkspace.value}")

        // CRITICAL FIX: Prevent duplicate calls when load is already in progress for same workspace
        if (isLoadInProgress && _currentWorkspace.value == workspaceId) {
            android.util.Log.w("NotificationLoad", "Load already in progress for workspace $workspaceId, ignoring duplicate call")
            Timber.d("Ignoring duplicate loadNotifications call (workspace=$workspaceId, already in progress)")
            return
        }

        android.util.Log.d("NotificationLoad", "Proceeding with notification load")
        Timber.d("Loading notifications (workspace=$workspaceId)")

        // Cancel previous load ONLY if switching workspaces
        if (_currentWorkspace.value != workspaceId) {
            android.util.Log.d("NotificationLoad", "Workspace changed, cancelling previous load")
            loadJob?.cancel()
        }

        // Reset state
        _currentWorkspace.value = workspaceId
        _currentPage.value = 0
        _hasMorePages.value = true
        // Do not clear _notifications immediately to avoid flicker if DB has data
        _errorMessage.value = null

        // Phase 4: Reset unread count for workspace (T057)
        resetUnreadCount(workspaceId)

        // Mark load as in progress
        isLoadInProgress = true

        // FIX: Work like refresh() - sync first, then observe Flow
        // Loading indicator controlled by sync completion, not timing delays
        loadJob = viewModelScope.launch {
            _isLoading.value = true

            try {
                // 1. Start observing the database Flow (will update UI when data changes)
                android.util.Log.d("NotificationLoad", "Starting Flow observation...")
                val flowJob = launch {
                    getNotificationsUseCase(
                        workspaceId = workspaceId,
                        page = 0,
                        pageSize = PAGE_SIZE,
                        showFiltered = _showFiltered.value
                    )
                        .distinctUntilChanged() // Only emit when list actually changes
                        .collect { notificationList ->
                            // DEBUG: Log filtered_out distribution in received data
                            val filteredCount = notificationList.count { it.filteredOut }
                            val unfilteredCount = notificationList.size - filteredCount
                            android.util.Log.d("NotificationLoad", "Local DB returned ${notificationList.size} notifications (filtered: $filteredCount, unfiltered: $unfilteredCount)")
                            android.util.Log.d("NotificationListVM", "=== FLOW EMISSION: Received ${notificationList.size} notifications ===")
                            android.util.Log.d("NotificationListVM", "  Filtered: $filteredCount, Unfiltered: $unfilteredCount")
                            android.util.Log.d("NotificationListVM", "  showFiltered setting: ${_showFiltered.value}")

                            // PERFORMANCE FIX: Removed excessive per-notification logging loop
                            // Only log first 3 notifications for debugging
                            notificationList.take(3).forEach { notif ->
                                android.util.Log.d("NotificationListVM", "  Sample - ID: ${notif.id.take(8)}..., filteredOut=${notif.filteredOut}, filteringStatus=${notif.filteringStatus.toDbString()}")
                            }

                            // Deduplicate by notification ID to prevent UI duplicates
                            val deduplicated = notificationList.distinctBy { it.id }

                            if (deduplicated.size != notificationList.size) {
                                Timber.w("Removed ${notificationList.size - deduplicated.size} duplicate notifications from list")
                                android.util.Log.w("NotificationLoad", "Removed ${notificationList.size - deduplicated.size} duplicate notifications")
                            }

                            _notifications.value = deduplicated
                            _hasMorePages.value = deduplicated.size >= PAGE_SIZE

                            android.util.Log.d("NotificationLoad", "Flow emission: ${deduplicated.size} notifications")
                            Timber.d("Observed ${deduplicated.size} notifications from DB (${notificationList.size} before deduplication)")
                        }
                }

                // 2. Sync from backend and WAIT for completion (like refresh())
                android.util.Log.d("NotificationLoad", "Starting sync from backend API...")
                withContext(kotlinx.coroutines.Dispatchers.IO) {
                    notificationRepository.syncNotificationsFromBackend(
                        workspaceId = workspaceId,
                        showFiltered = _showFiltered.value
                    )
                }
                android.util.Log.d("NotificationLoad", "Sync completed successfully")

                // 3. Turn off loading indicator after sync completes
                // The Flow will automatically update UI when database changes
                _isLoading.value = false
                android.util.Log.d("NotificationLoad", "=== Load complete, loading indicator turned off ===")

            } catch (e: kotlinx.coroutines.CancellationException) {
                // CancellationException is part of normal coroutine lifecycle - re-throw it
                android.util.Log.d("NotificationLoad", "Load cancelled (normal operation)")
                Timber.d("loadNotifications cancelled (normal operation during refresh/workspace switch)")
                throw e
            } catch (e: Exception) {
                android.util.Log.e("NotificationLoad", "Failed to load notifications: ${e.message}", e)
                Timber.e(e, "Failed to load notifications")
                _errorMessage.value = e.message
                _isLoading.value = false
            } finally {
                // Always reset the flag when done (whether success, error, or cancellation)
                isLoadInProgress = false
                android.util.Log.d("NotificationLoad", "Load job finished, isLoadInProgress reset to false")
            }
        }
    }

    /**
     * Load next page (infinite scroll)
     *
     * **Filter Handling**: Backend provides `filteredOut` field - no client-side evaluation needed.
     */
    fun loadNextPage() {
        val workspaceId = _currentWorkspace.value
        if (workspaceId == null) {
            Timber.w("Cannot load next page: No workspace selected")
            return
        }

        if (_isLoading.value || !_hasMorePages.value) {
            Timber.d("Skipping loadNextPage (loading=${_isLoading.value}, hasMore=${_hasMorePages.value})")
            return
        }

        val nextPage = _currentPage.value + 1
        Timber.d("Loading next page (page=$nextPage, workspace=$workspaceId)")

        // Update current page
        _currentPage.value = nextPage

        // Re-observe with larger limit (cumulative)
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _isLoading.value = true
            val hasEmittedOnce = java.util.concurrent.atomic.AtomicBoolean(false)

            try {
                // Observe from 0 to (nextPage + 1) * PAGE_SIZE
                launch {
                    getNotificationsUseCase(
                        workspaceId = workspaceId,
                        page = 0,
                        pageSize = (nextPage + 1) * PAGE_SIZE,
                        showFiltered = _showFiltered.value
                    )
                        .debounce(500) // PERFORMANCE FIX: Increased from 100ms to 500ms to reduce excessive emissions
                        .distinctUntilChanged() // Only emit when list actually changes
                        .collect { notificationList ->
                            // Deduplicate by notification ID to prevent UI duplicates
                            val deduplicated = notificationList.distinctBy { it.id }

                            if (deduplicated.size != notificationList.size) {
                                Timber.w("Removed ${notificationList.size - deduplicated.size} duplicate notifications from list (pagination)")
                            }

                            _notifications.value = deduplicated
                            // If we got fewer items than requested, we reached the end
                            _hasMorePages.value = deduplicated.size >= (nextPage + 1) * PAGE_SIZE

                            // CRITICAL FIX: Turn off loading indicator on first emission
                            if (hasEmittedOnce.compareAndSet(false, true)) {
                                _isLoading.value = false
                            }

                            Timber.d("Observed ${deduplicated.size} notifications (cumulative, ${notificationList.size} before deduplication)")
                        }
                }

                // CRITICAL FIX: Wait for first emission or timeout
                kotlinx.coroutines.delay(100)
                if (!hasEmittedOnce.get()) {
                    // No emission after 100ms - turn off loading indicator
                    _isLoading.value = false
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // CancellationException is part of normal coroutine lifecycle - re-throw it
                Timber.d("loadNextPage cancelled (normal operation during refresh/workspace switch)")
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to load next page")
                _errorMessage.value = e.message
                _isLoading.value = false
            }
        }
    }

    /**
     * Refresh notifications (pull-to-refresh)
     *
     * **Architecture**: Uses incremental sync with concurrent database observation.
     * - Starts observing database Flow FIRST
     * - Then runs incremental sync which saves batches
     * - As each batch is saved, Room Flow emits and UI updates immediately
     */
    fun refresh() {
        val workspaceId = _currentWorkspace.value
        if (workspaceId.isNullOrEmpty()) {
            Timber.w("refresh: No workspace selected, skipping refresh")
            return
        }

        // Cancel any existing load job to prevent conflicts
        loadJob?.cancel()

        viewModelScope.launch {
            _isRefreshing.value = true
            _syncProgress.value = null

            // Reset pagination state at the start
            _currentPage.value = 0
            _hasMorePages.value = true
            isLoadInProgress = false

            Timber.d("refresh: Starting incremental sync for workspace $workspaceId")

            try {
                // 1. Start observing the database Flow FIRST
                // This ensures UI updates as soon as batches are saved to the database
                val observeJob = launch {
                    getNotificationsUseCase(
                        workspaceId = workspaceId,
                        page = 0,
                        pageSize = PAGE_SIZE,
                        showFiltered = _showFiltered.value
                    )
                        .distinctUntilChanged()
                        .collect { notificationList ->
                            val deduplicated = notificationList.distinctBy { it.id }
                            _notifications.value = deduplicated
                            _hasMorePages.value = deduplicated.size >= PAGE_SIZE
                            Timber.d("refresh: UI updated with ${deduplicated.size} notifications")
                        }
                }

                // 2. Run incremental sync (saves batches which triggers Flow emissions above)
                notificationRepository.syncNotificationsIncremental(
                    workspaceId = workspaceId,
                    showFiltered = _showFiltered.value,
                    batchSize = 100
                ).collect { progress ->
                    _syncProgress.value = progress

                    when (progress) {
                        is SyncProgress.Progress -> {
                            Timber.d("refresh: Synced batch ${progress.batchNumber} - ${progress.syncedCount}/${progress.totalCount ?: "?"}")
                        }
                        is SyncProgress.Complete -> {
                            Timber.d("refresh: Sync completed - ${progress.totalSynced} notifications in ${progress.durationMs}ms")
                        }
                        is SyncProgress.Error -> {
                            Timber.e(progress.error, "refresh: Sync failed after ${progress.syncedBeforeError} notifications")
                            _errorMessage.value = progress.error.message ?: "Sync failed"
                        }
                    }
                }

                // Keep the observe job as the new loadJob for future pagination
                loadJob = observeJob

            } catch (e: Exception) {
                Timber.e(e, "refresh: Exception during incremental sync")
                _errorMessage.value = e.message ?: "Refresh failed"
            } finally {
                _isRefreshing.value = false
                _syncProgress.value = null
            }
        }
    }

    /**
     * Search notifications
     *
     * Debouncing is handled by setupSearchDebouncing().
     */
    fun search(query: String) {
        Timber.d("Search query updated: '$query'")
        _searchQuery.value = query
    }

    /**
     * Switch workspace
     *
     * Target: < 200ms
     */
    fun switchWorkspace(workspaceId: String) {
        Timber.d("Switching workspace (from=${_currentWorkspace.value}, to=$workspaceId)")

        // Cancel previous operations
        loadJob?.cancel()
        searchJob?.cancel()

        // Clear search query
        _searchQuery.value = ""

        // Load notifications for new workspace
        loadNotifications(workspaceId)
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _errorMessage.value = null
    }

    /**
     * Increment unread notification counter for workspace
     *
     * **Phase 4 (T057)**: Called when notification_created WebSocket message received
     * for non-active workspace. Increments badge count for workspace switcher.
     *
     * @param workspaceId Workspace UUID to increment counter for
     */
    fun incrementUnreadCount(workspaceId: String) {
        // Only increment if it's not the current workspace
        if (workspaceId == _currentWorkspace.value) {
            Timber.d("Skipping unread increment for active workspace: $workspaceId")
            return
        }

        val currentCounts = _unreadCounts.value.toMutableMap()
        val currentCount = currentCounts[workspaceId] ?: 0
        currentCounts[workspaceId] = currentCount + 1

        _unreadCounts.value = currentCounts
        Timber.d("Incremented unread count for workspace $workspaceId: ${currentCount + 1}")
    }

    /**
     * Reset unread notification counter for workspace
     *
     * **Phase 4 (T057)**: Called when user views workspace (switches to it).
     * Clears badge count from workspace switcher.
     *
     * @param workspaceId Workspace UUID to reset counter for
     */
    fun resetUnreadCount(workspaceId: String) {
        val currentCounts = _unreadCounts.value.toMutableMap()
        if (currentCounts.containsKey(workspaceId)) {
            currentCounts.remove(workspaceId)
            _unreadCounts.value = currentCounts
            Timber.d("Reset unread count for workspace: $workspaceId")
        }
    }

    /**
     * Toggle whether to show filtered/blocked notifications in the list
     *
     * **Filter Handling**: Controls visibility of notifications where `filteredOut` is true.
     * When showFiltered is true, filtered notifications are visible (with visual indication).
     * When false, they are hidden.
     *
     * Automatically reloads notifications for current workspace after toggling.
     */
    fun toggleShowFiltered() {
        _showFiltered.value = !_showFiltered.value
        val workspaceId = _currentWorkspace.value
        if (workspaceId != null) {
            loadNotifications(workspaceId)
        }
        Timber.d("Show filtered notifications toggled: ${_showFiltered.value}")
    }

    /**
     * Get unread count for specific workspace
     *
     * **Phase 4 (T057)**: Helper for UI to query badge count.
     *
     * @param workspaceId Workspace UUID
     * @return Unread count (0 if no unread notifications)
     */
    fun getUnreadCount(workspaceId: String): Int {
        return _unreadCounts.value[workspaceId] ?: 0
    }

    /**
     * Setup search debouncing (300ms)
     *
     * Automatically triggers search when query changes.
     */
    private fun setupSearchDebouncing() {
        viewModelScope.launch {
            _searchQuery
                .debounce(SEARCH_DEBOUNCE_MS)
                .distinctUntilChanged()
                .collect { query ->
                    performSearch(query)
                }
        }
    }

    /**
     * Perform search operation
     *
     * **Filter Handling**: Backend provides `filteredOut` field - no client-side evaluation needed.
     */
    private fun performSearch(query: String) {
        val workspaceId = _currentWorkspace.value
        if (workspaceId == null) {
            Timber.w("Cannot search: No workspace selected")
            return
        }

        // Cancel BOTH jobs to prevent race conditions
        searchJob?.cancel()
        loadJob?.cancel()  // Critical: Prevents loadJob from overwriting search results

        // Empty query = load regular notifications
        if (query.trim().isEmpty()) {
            Timber.d("Empty search query, loading regular notifications")
            loadNotifications(workspaceId)
            return
        }

        Timber.d("Performing search (workspace=$workspaceId, query='$query')")

        searchJob = viewModelScope.launch {
            _isLoading.value = true

            try {
                // Use searchImmediate (suspend function) instead of Flow.first()
                val results = searchNotificationsUseCase.searchImmediate(
                    workspaceId = workspaceId,
                    query = query,
                    page = 0,
                    pageSize = PAGE_SIZE
                )

                _notifications.value = results
                _currentPage.value = 0
                _hasMorePages.value = results.size >= PAGE_SIZE

                Timber.d("Search completed: ${results.size} results for query '$query'")
            } catch (e: kotlinx.coroutines.CancellationException) {
                Timber.d("Search cancelled for query: '$query'")
                throw e  // Re-throw to propagate cancellation
            } catch (e: Exception) {
                Timber.e(e, "Search failed for query: '$query'")
                _errorMessage.value = e.message ?: "Search failed"
                FirebaseCrashlytics.getInstance().recordException(e)
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Show delete all confirmation dialog
     */
    fun showDeleteAllConfirmationDialog() {
        _showDeleteAllConfirmation.value = true
        Timber.d("Delete all confirmation dialog shown")
    }

    /**
     * Dismiss delete all confirmation dialog
     */
    fun dismissDeleteAllConfirmationDialog() {
        _showDeleteAllConfirmation.value = false
        Timber.d("Delete all confirmation dialog dismissed")
    }

    /**
     * Delete all notifications for current workspace
     *
     * Confirms and executes deletion of all notifications. Dismisses dialog,
     * calls repository deleteAllNotifications, clears local list on success.
     */
    fun confirmDeleteAllNotifications() {
        // Dismiss dialog first
        _showDeleteAllConfirmation.value = false

        val workspaceId = _currentWorkspace.value
        if (workspaceId == null) {
            Timber.e("Cannot delete all notifications: No workspace selected")
            _errorMessage.value = "No workspace selected"
            return
        }

        Timber.d("Deleting all notifications for workspace: $workspaceId")
        _isDeletingAll.value = true

        viewModelScope.launch {
            try {
                // Call repository to delete all notifications
                withContext(kotlinx.coroutines.Dispatchers.IO) {
                    notificationRepository.deleteAllNotifications(workspaceId)
                }

                // On success: clear local notifications list
                _notifications.value = emptyList()
                _currentPage.value = 0
                _hasMorePages.value = false

                Timber.i("Successfully deleted all notifications for workspace: $workspaceId")
                _errorMessage.value = null
            } catch (e: Exception) {
                Timber.e(e, "Failed to delete all notifications for workspace: $workspaceId")
                _errorMessage.value = e.message ?: "Failed to delete all notifications"
                FirebaseCrashlytics.getInstance().recordException(e)
            } finally {
                _isDeletingAll.value = false
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        loadJob?.cancel()
        searchJob?.cancel()
        webSocketJob?.cancel()
        ttsManager.shutdown()
    }
}
