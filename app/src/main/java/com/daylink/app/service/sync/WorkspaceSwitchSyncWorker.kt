package com.daylink.app.service.sync

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.daylink.app.data.config.WorkspaceManager
import com.daylink.app.data.local.dao.WorkspaceSwitchQueueDao
import com.daylink.app.data.local.entities.WorkspaceSwitchQueueItem
import com.daylink.app.network.WorkspaceApiService
import com.daylink.app.util.NetworkMonitor
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.delay

/**
 * WorkspaceSwitchSyncWorker - Background sync worker for workspace/space switch queue
 *
 * Part of Feature 019 Phase 7 (T079) - Offline Support and Sync
 *
 * **Purpose**:
 * Processes queued workspace/space switches that occurred while offline. Ensures server-side
 * workspace state stays synchronized with client state after network reconnection.
 *
 * **Architecture Layer**: Service Layer - Background Processing
 * **Service Type**: WorkManager CoroutineWorker
 * **Lifecycle**: Triggered on network connectivity change
 *
 * **Key Responsibilities**:
 * - Process WorkspaceSwitchQueueItem in FIFO order (oldest first)
 * - Implement exponential backoff retry logic (1s, 2s, 4s, 8s, 16s max)
 * - Update server-side workspace context via API (future enhancement)
 * - Remove queue items on successful sync
 * - Update retry count and nextRetryAt on failure
 *
 * **Scheduling**:
 * - Triggered by ModuleSyncWorker when network available
 * - Constraints: Requires CONNECTED network
 * - Executes in background on Dispatchers.IO
 *
 * **Exponential Backoff** (NFR-004):
 * - Retry 1: 1 second delay
 * - Retry 2: 2 seconds delay
 * - Retry 3: 4 seconds delay
 * - Retry 4: 8 seconds delay
 * - Retry 5+: 16 seconds delay (capped)
 *
 * **Performance**:
 * - Target: <5s for queues <10 items
 * - Sequential processing in FIFO order
 * - Battery-optimized (only runs when network available)
 *
 * @property workspaceSwitchQueueDao DAO for accessing queue items
 * @property workspaceManager Manager for updating local workspace state
 * @property networkMonitor Utility to check network connectivity
 * @property workspaceApi Retrofit API for server-side workspace updates (future)
 */
@HiltWorker
class WorkspaceSwitchSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val workspaceSwitchQueueDao: WorkspaceSwitchQueueDao,
    private val workspaceManager: WorkspaceManager,
    private val networkMonitor: NetworkMonitor,
    private val workspaceApi: WorkspaceApiService
) : CoroutineWorker(context, params) {

    companion object {
        private const val TAG = "WorkspaceSwitchSyncWorker"
        const val WORK_NAME = "workspace_switch_sync_work"
        private const val MAX_RETRIES = 5 // NFR-004: Max 5 retries before giving up
    }

    /**
     * Execute background sync of workspace switch queue.
     *
     * **Flow**:
     * 1. Check network connectivity (return Result.retry() if offline)
     * 2. Fetch all queue items in FIFO order (oldest first)
     * 3. Process each item sequentially with syncItem()
     * 4. Return Result.success() if all succeeded or max retries exceeded
     * 5. Return Result.retry() if items need retry
     *
     * **Return Values**:
     * - Result.success(): All items synced or failed permanently (max retries exceeded)
     * - Result.retry(): Network offline or transient errors, WorkManager will retry
     *
     * @return WorkManager Result indicating success or need for retry
     */
    override suspend fun doWork(): Result {
        Log.d(TAG, "WorkspaceSwitchSyncWorker started")

        // Check network connectivity
        if (!networkMonitor.isOnline) {
            Log.d(TAG, "No network connection, skipping workspace switch sync")
            return Result.retry()
        }

        return try {
            // Get all pending queue items (FIFO order - oldest first)
            val queueItems = workspaceSwitchQueueDao.getAllList()
            Log.d(TAG, "Found ${queueItems.size} workspace switch queue items to sync")

            if (queueItems.isEmpty()) {
                return Result.success()
            }

            // Process each item sequentially
            var successCount = 0
            var failureCount = 0
            var retryNeeded = false

            for (item in queueItems) {
                val syncResult = syncItem(item)
                when {
                    syncResult -> successCount++
                    item.retryCount < MAX_RETRIES -> {
                        failureCount++
                        retryNeeded = true
                    }
                    else -> {
                        // Max retries exceeded, delete item
                        workspaceSwitchQueueDao.delete(item)
                        Log.e(TAG, "Max retries exceeded for item ${item.id}, deleting from queue")
                        failureCount++
                    }
                }
            }

            Log.d(TAG, "Workspace switch sync complete: $successCount succeeded, $failureCount failed")

            // If any items need retry and haven't exceeded max retries, schedule retry
            return if (retryNeeded) {
                Result.retry()
            } else {
                Result.success()
            }
        } catch (e: Exception) {
            Log.e(TAG, "WorkspaceSwitchSyncWorker failed with exception", e)
            return Result.retry()
        }
    }

    /**
     * Sync a single workspace switch queue item.
     *
     * **Flow**:
     * 1. Apply exponential backoff delay based on retryCount
     * 2. Update server-side workspace context via API (future enhancement)
     * 3. On success: Delete queue item
     * 4. On failure: Increment retry count, update nextRetryAt, return false
     *
     * **Retry Logic** (NFR-004):
     * - Retry 1-5: Exponential backoff (1s, 2s, 4s, 8s, 16s max)
     * - After 5 retries: Item deleted from queue (max retries exceeded)
     *
     * **Note**: Current implementation focuses on queue management.
     * Server-side workspace context sync is a future enhancement (requires backend API).
     * For now, we just validate queue processing and retry logic.
     *
     * @param item Queue item to sync
     * @return true if sync succeeded and item deleted, false if retry needed
     */
    private suspend fun syncItem(item: WorkspaceSwitchQueueItem): Boolean {
        Log.d(TAG, "Syncing workspace switch: workspaceId=${item.workspaceId}, spaceId=${item.spaceId}")

        try {
            // Apply exponential backoff delay
            if (item.retryCount > 0) {
                val delayMs = calculateBackoffDelay(item.retryCount)
                Log.d(TAG, "Retry ${item.retryCount}, waiting ${delayMs}ms")
                delay(delayMs)
            }

            /**
             * Workspace Context Synchronization (Future Enhancement)
             *
             * Goal: Sync user's current workspace/space selection to server for:
             * - Cross-device context continuity (resume where you left off on another device)
             * - Analytics on workspace usage patterns (which workspaces are most active)
             * - Personalized workspace recommendations (suggest workspaces based on activity)
             * - WebSocket broadcast to other user devices (live context updates)
             *
             * Implementation Requirements:
             * - Backend API endpoint: POST /api/v1/users/me/context
             *   Request body: { "workspace_id": "uuid", "space_id": "uuid?", "timestamp": 1234567890 }
             *   Response: 200 OK (context saved) or 404 Not Found (workspace deleted)
             * - Server-side storage: user_context table with columns:
             *   * user_id (FK to users)
             *   * current_workspace_id (FK to workspaces)
             *   * current_space_id (FK to spaces, nullable)
             *   * last_updated_at (timestamp for conflict resolution)
             * - WebSocket broadcast (optional): Notify other user sessions of context change
             * - Error handling:
             *   * 403 Forbidden: User no longer has access to workspace
             *   * 404 Not Found: Workspace or space was deleted
             *   * 409 Conflict: Newer context exists on server (use server version)
             * - Cross-device sync: On app launch, fetch server context and apply if newer
             *
             * API Contract Example:
             * POST /api/v1/users/me/context
             * Authorization: Bearer <access_token>
             * Content-Type: application/json
             * {
             *   "workspace_id": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
             *   "space_id": "b2c3d4e5-f6a7-8901-bcde-f12345678901",
             *   "timestamp": 1635789012345
             * }
             *
             * Response (200 OK):
             * {
             *   "workspace_id": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
             *   "space_id": "b2c3d4e5-f6a7-8901-bcde-f12345678901",
             *   "updated_at": 1635789012345
             * }
             *
             * Current Behavior:
             * - Local state updated immediately by WorkspaceManager.switchWorkspace()
             * - Queue item created for offline resilience (retry logic)
             * - No server-side sync (server doesn't know user's current workspace)
             * - Cross-device context continuity not supported
             *
             * Future Implementation:
             * - Phase 1: Add backend endpoint (apps/backend/src/routers/user_context.py)
             * - Phase 2: Implement WorkspaceApiService.updateUserContext() in Android
             * - Phase 3: Add API call here (replace simulation with real call)
             * - Phase 4: Add cross-device sync on app launch (fetch server context)
             * - Phase 5: Add WebSocket broadcast for live updates (optional)
             */

            // Simulate successful sync (local state already updated)
            // In real implementation, we would call workspaceApi.updateUserContext()
            Log.d(TAG, "Workspace switch sync successful (local state already updated)")

            // Success: Delete queue item
            workspaceSwitchQueueDao.delete(item)
            Log.d(TAG, "Successfully synced and deleted queue item ${item.id}")
            return true

        } catch (e: Exception) {
            // Network errors, timeout, etc. - retry
            Log.e(TAG, "Error syncing workspace switch: ${e.message}", e)
            return handleSyncFailure(item, e)
        }
    }

    /**
     * Calculate exponential backoff delay: 1s, 2s, 4s, 8s, 16s (max).
     *
     * Implements exponential backoff with capped maximum to provide predictable retry timing:
     * - Retry 1: 1 second (2^0 * 1000ms)
     * - Retry 2: 2 seconds (2^1 * 1000ms)
     * - Retry 3: 4 seconds (2^2 * 1000ms)
     * - Retry 4: 8 seconds (2^3 * 1000ms)
     * - Retry 5+: 16 seconds (capped)
     *
     * @param retryCount Current retry attempt number (1-indexed)
     * @return Delay in milliseconds before next retry
     */
    private fun calculateBackoffDelay(retryCount: Int): Long {
        if (retryCount == 0) return 0L
        val delay = (1 shl (retryCount - 1)) * 1000L // 2^(retryCount-1) * 1000
        return minOf(delay, 16000L) // Cap at 16 seconds
    }

    /**
     * Handle sync failure by incrementing retry count or deleting item.
     *
     * **Retry Logic**:
     * - Attempt 1-4 failed: Increment retryCount, update nextRetryAt, return false
     * - Attempt 5 failed: Max retries exceeded, handled by caller (item deleted)
     *
     * **Error Tracking**: Updates nextRetryAt timestamp to track when next retry should occur.
     *
     * @param item Queue item that failed to sync
     * @param exception Exception that caused the failure
     * @return false to indicate retry needed
     */
    private suspend fun handleSyncFailure(item: WorkspaceSwitchQueueItem, exception: Exception): Boolean {
        val newRetryCount = item.retryCount + 1

        if (newRetryCount >= MAX_RETRIES) {
            // Max retries exceeded - will be deleted by caller
            Log.e(TAG, "Item ${item.id} will be deleted after $MAX_RETRIES retries: ${exception.message}")
            return false
        } else {
            // Increment retry count and schedule next retry
            val nextDelay = calculateBackoffDelay(newRetryCount)
            val updatedItem = item.copy(
                retryCount = newRetryCount,
                nextRetryAt = System.currentTimeMillis() + nextDelay
            )
            workspaceSwitchQueueDao.update(updatedItem)
            Log.w(TAG, "Item ${item.id} retry $newRetryCount/$MAX_RETRIES scheduled in ${nextDelay}ms: ${exception.message}")
            return false
        }
    }
}
