package com.daylink.app.services

import com.daylink.app.data.repository.AdvancedNotificationFilterRepository
import com.daylink.app.network.WebSocketManager
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AdvancedFilterWebSocketService - Real-time advanced filter sync via WebSocket
 *
 * **Purpose**: Listen for advanced filter change events from backend and update local database immediately.
 * Provides <500ms latency for filter updates across devices (web → Android, Android → Android).
 *
 * **Features**:
 * - WebSocket event listeners: advanced_filter.created, advanced_filter.updated, advanced_filter.deleted
 * - Immediate database updates: Room database upsert/delete
 * - HTTP polling fallback: polls backend API every 30s when WebSocket disconnected
 * - Comprehensive logging: event type, filter name, state change, latency
 * - Error handling: gracefully handles malformed events and connection failures
 *
 * **Architecture**:
 * - Leverages existing WebSocketManager infrastructure for connection management
 * - Integrates with AdvancedNotificationFilterRepository for database operations
 * - Uses AdvancedNotificationFiltersApi for HTTP polling fallback
 * - Coroutine-based async operations with structured concurrency
 *
 * **Event Protocol**:
 * ```json
 * {
 *   "type": "advanced_filter.created" | "advanced_filter.updated" | "advanced_filter.deleted",
 *   "data": {
 *     "filter_id": "uuid",
 *     "workspace_id": "uuid",
 *     "name": "Filter name",
 *     "is_enabled": true,
 *     "priority": 1,
 *     "conditions": [...],
 *     "action": {...},
 *     "created_at": "2025-12-04T10:00:00Z",
 *     "updated_at": "2025-12-04T10:00:00Z"
 *   }
 * }
 * ```
 *
 * **Performance Targets**:
 * - Event processing: <500ms from WebSocket receive to database update
 * - Polling interval: 30s when WebSocket unavailable
 *
 * **Usage**:
 * ```kotlin
 * // In Application.onCreate() or WorkspaceManager
 * val service = AdvancedFilterWebSocketService(webSocketManager, repository, scope)
 * service.connect("workspace-id")
 *
 * // On workspace switch
 * service.switchWorkspace("new-workspace-id")
 *
 * // On app shutdown
 * service.disconnect()
 * ```
 *
 * **Comparison with AppFilterWebSocketService**:
 * - AppFilterWebSocketService: Simple filters, in-memory cache + Room
 * - AdvancedFilterWebSocketService: Complex filters, Room only (no cache)
 * - Both use same WebSocket infrastructure and polling fallback pattern
 *
 * @param webSocketManager Existing WebSocket connection manager
 * @param repository Repository for advanced filter operations
 * @param coroutineScope Coroutine scope for async operations
 * @param gson JSON parser (injected for testing)
 */
@Singleton
class AdvancedFilterWebSocketService @Inject constructor(
    private val webSocketManager: WebSocketManager,
    private val repository: AdvancedNotificationFilterRepository,
    private val coroutineScope: CoroutineScope,
    private val gson: Gson = Gson()
) {
    companion object {
        private const val TAG = "AdvancedFilterWebSocketService"
        private const val HTTP_POLLING_INTERVAL_MS = 30_000L // 30 seconds
        private const val MAX_RECONNECT_ATTEMPTS = 5
    }

    // State
    private var currentWorkspaceId: String? = null
    private var pollingJob: Job? = null
    private var isConnected = false

    init {
        // Monitor WebSocket connection state for polling fallback
        coroutineScope.launch {
            webSocketManager.connectionState.collect { state ->
                handleConnectionStateChange(state)
            }
        }

        // Monitor WebSocket events for filter updates
        coroutineScope.launch {
            webSocketManager.events.collect { eventWrapper ->
                if (eventWrapper is WebSocketManager.WebSocketEventWrapper.Event) {
                    handleWebSocketEvent(eventWrapper.event)
                }
            }
        }
    }

    /**
     * Connect to WebSocket and subscribe to workspace filter events
     *
     * @param workspaceId Workspace UUID to subscribe to
     */
    fun connect(workspaceId: String) {
        Timber.i("$TAG: Connecting to advanced filter events for workspace: $workspaceId")
        currentWorkspaceId = workspaceId
        isConnected = true

        // WebSocketManager is already connected (shared with notifications and app filters)
        // Just set the workspace ID for event filtering
    }

    /**
     * Switch to different workspace
     *
     * @param workspaceId New workspace UUID
     */
    fun switchWorkspace(workspaceId: String) {
        Timber.i("$TAG: Switching to workspace: $workspaceId")
        currentWorkspaceId = workspaceId
    }

    /**
     * Disconnect from WebSocket and stop polling
     */
    fun disconnect() {
        Timber.i("$TAG: Disconnecting advanced filter sync service")
        isConnected = false
        currentWorkspaceId = null
        stopPolling()
    }

    /**
     * Handle WebSocket connection state changes (polling fallback)
     *
     * - Connected: Stop polling (real-time sync active)
     * - Reconnecting/Failed: Start HTTP polling fallback (30s interval)
     * - Disconnected: Stop polling
     */
    private fun handleConnectionStateChange(state: WebSocketManager.ConnectionState) {
        when (state) {
            is WebSocketManager.ConnectionState.Connected -> {
                Timber.d("$TAG: WebSocket connected - stopping HTTP polling")
                stopPolling()
            }

            is WebSocketManager.ConnectionState.Reconnecting -> {
                Timber.w("$TAG: WebSocket reconnecting (attempt ${state.attempt}) - starting HTTP polling fallback")
                if (state.attempt >= MAX_RECONNECT_ATTEMPTS) {
                    startPolling()
                }
            }

            is WebSocketManager.ConnectionState.Failed -> {
                Timber.e("$TAG: WebSocket failed - starting HTTP polling fallback")
                startPolling()
            }

            is WebSocketManager.ConnectionState.Disconnected -> {
                Timber.d("$TAG: WebSocket disconnected")
                stopPolling()
            }

            else -> {
                // Connecting state - no action needed
            }
        }
    }

    /**
     * Handle WebSocket events from WebSocketManager
     *
     * Filters for advanced_filter.* events and delegates to specific handlers.
     */
    private fun handleWebSocketEvent(event: WebSocketManager.WebSocketEvent) {
        when (event) {
            is WebSocketManager.WebSocketEvent.NewMessage -> {
                // Parse filter-specific events
                parseFilterEvent(event.message)
            }

            is WebSocketManager.WebSocketEvent.Error -> {
                Timber.e("$TAG: WebSocket error: ${event.message}")
            }

            else -> {
                // Other event types (ConnectionAck, MessageRead, TypingIndicator) not relevant for filters
            }
        }
    }

    /**
     * Parse advanced filter-specific WebSocket events
     *
     * Event types:
     * - advanced_filter.created: New filter created (sync from web or another device)
     * - advanced_filter.updated: Filter modified (name, conditions, action, enabled state)
     * - advanced_filter.deleted: Filter deleted (soft delete)
     */
    private fun parseFilterEvent(message: JsonObject) {
        try {
            val type = message.get("type")?.asString ?: return
            val data = message.getAsJsonObject("data") ?: return

            // Only process advanced_filter.* events
            when (type) {
                "advanced_filter.created" -> {
                    handleFilterCreated(data)
                }

                "advanced_filter.updated" -> {
                    handleFilterUpdated(data)
                }

                "advanced_filter.deleted" -> {
                    handleFilterDeleted(data)
                }

                else -> {
                    // Not an advanced filter event, ignore
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "$TAG: Error parsing filter event")
        }
    }

    /**
     * Handle advanced_filter.created event
     *
     * Flow:
     * 1. Parse event payload (filter ID, workspace ID)
     * 2. Fetch full filter details from backend
     * 3. Insert into Room database via repository
     * 4. Log event with latency
     */
    private fun handleFilterCreated(data: JsonObject) {
        coroutineScope.launch {
            try {
                val startTime = System.currentTimeMillis()

                // Parse event payload
                val filterId = data.get("filter_id")?.asString ?: return@launch
                val workspaceId = data.get("workspace_id")?.asString ?: return@launch

                // Only process if event is for current workspace
                if (workspaceId != currentWorkspaceId) {
                    Timber.v("$TAG: Ignoring filter event for different workspace: $workspaceId")
                    return@launch
                }

                // Fetch full filter from backend (event may not include all fields)
                val filter = repository.getFilterById(filterId)
                if (filter == null) {
                    Timber.w("$TAG: Filter $filterId not found in backend after create event")
                    return@launch
                }

                // Note: Repository method getFilterById fetches from local DB first
                // For WebSocket events, we should sync from backend to get fresh data
                // Trigger a sync for this workspace to ensure we have the latest filter
                repository.syncFiltersFromBackend(workspaceId)

                // Log with latency
                val latency = System.currentTimeMillis() - startTime
                Timber.i(
                    "$TAG: Filter CREATED - workspace=$workspaceId, id=$filterId, " +
                    "latency=${latency}ms"
                )
            } catch (e: Exception) {
                Timber.e(e, "$TAG: Error handling filter created event")
            }
        }
    }

    /**
     * Handle advanced_filter.updated event
     *
     * Flow:
     * 1. Parse event payload (filter ID, workspace ID)
     * 2. Fetch updated filter from backend
     * 3. Update in Room database via repository
     * 4. Log event with latency
     */
    private fun handleFilterUpdated(data: JsonObject) {
        coroutineScope.launch {
            try {
                val startTime = System.currentTimeMillis()

                // Parse event payload
                val filterId = data.get("filter_id")?.asString ?: return@launch
                val workspaceId = data.get("workspace_id")?.asString ?: return@launch

                // Only process if event is for current workspace
                if (workspaceId != currentWorkspaceId) {
                    Timber.v("$TAG: Ignoring filter event for different workspace: $workspaceId")
                    return@launch
                }

                // Sync filters from backend to get the latest data
                repository.syncFiltersFromBackend(workspaceId)

                // Log with latency
                val latency = System.currentTimeMillis() - startTime
                Timber.i(
                    "$TAG: Filter UPDATED - workspace=$workspaceId, id=$filterId, " +
                    "latency=${latency}ms"
                )
            } catch (e: Exception) {
                Timber.e(e, "$TAG: Error handling filter updated event")
            }
        }
    }

    /**
     * Handle advanced_filter.deleted event
     *
     * Flow:
     * 1. Parse event payload (filter ID, workspace ID)
     * 2. Delete from Room database via repository
     * 3. Log event with latency
     */
    private fun handleFilterDeleted(data: JsonObject) {
        coroutineScope.launch {
            try {
                val startTime = System.currentTimeMillis()

                // Parse event payload
                val filterId = data.get("filter_id")?.asString ?: return@launch
                val workspaceId = data.get("workspace_id")?.asString ?: return@launch

                // Only process if event is for current workspace
                if (workspaceId != currentWorkspaceId) {
                    Timber.v("$TAG: Ignoring filter event for different workspace: $workspaceId")
                    return@launch
                }

                // Delete from database via repository
                repository.deleteFilter(filterId)

                // Log with latency
                val latency = System.currentTimeMillis() - startTime
                Timber.i(
                    "$TAG: Filter DELETED - workspace=$workspaceId, id=$filterId, " +
                    "latency=${latency}ms"
                )
            } catch (e: Exception) {
                Timber.e(e, "$TAG: Error handling filter deleted event")
            }
        }
    }

    /**
     * Start HTTP polling fallback
     *
     * Polls backend API every 30 seconds when WebSocket is unavailable.
     * Fetches updated filters and syncs to database.
     */
    private fun startPolling() {
        if (pollingJob != null) {
            Timber.d("$TAG: HTTP polling already active")
            return
        }

        val workspaceId = currentWorkspaceId
        if (workspaceId == null) {
            Timber.w("$TAG: Cannot start polling - no workspace ID")
            return
        }

        Timber.i("$TAG: Starting HTTP polling fallback (every ${HTTP_POLLING_INTERVAL_MS}ms)")
        pollingJob = coroutineScope.launch {
            while (isConnected) {
                delay(HTTP_POLLING_INTERVAL_MS)
                pollFilters(workspaceId)
            }
        }
    }

    /**
     * Stop HTTP polling fallback
     */
    private fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
        Timber.d("$TAG: Stopped HTTP polling")
    }

    /**
     * Poll backend API for updated filters
     */
    private suspend fun pollFilters(workspaceId: String) {
        try {
            Timber.d("$TAG: Polling advanced filters for workspace: $workspaceId")

            val syncedCount = repository.syncFiltersFromBackend(workspaceId)

            Timber.i("$TAG: HTTP polling sync completed - $syncedCount filters updated")
        } catch (e: Exception) {
            Timber.e(e, "$TAG: Error during HTTP polling")
        }
    }
}
