package com.daylink.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.daylink.app.data.local.entities.WorkspaceSwitchQueueItem
import kotlinx.coroutines.flow.Flow

/**
 * WorkspaceSwitchQueueDao - DAO for workspace switch queue operations
 *
 * Part of Feature 019 Phase 7 (T078) - Offline Support and Sync
 *
 * **Purpose**:
 * Provides database access for queuing workspace/space switches during offline periods.
 * Queue items are processed by WorkspaceSwitchSyncWorker in FIFO order with exponential backoff.
 *
 * **Query Patterns**:
 * - getAll(): Fetch all queue items in FIFO order (timestamp ASC) for background sync
 * - insert(): Add new queue item when offline switch occurs
 * - update(): Update retry count and nextRetryAt after failed sync attempt
 * - delete(): Remove queue item after successful sync
 *
 * **Performance**:
 * - Query ordered by timestamp for FIFO processing
 * - Reactive Flow for real-time queue monitoring
 * - REPLACE conflict strategy for idempotent inserts
 *
 * @see WorkspaceSwitchQueueItem
 * @see com.daylink.app.service.sync.WorkspaceSwitchSyncWorker
 */
@Dao
interface WorkspaceSwitchQueueDao {

    /**
     * Get all queue items in FIFO order (oldest first).
     *
     * **Usage**: Called by WorkspaceSwitchSyncWorker to process pending switches.
     * Items are ordered by timestamp to ensure switches are applied in the order they occurred.
     *
     * @return Flow of all queue items ordered by timestamp ASC (FIFO)
     */
    @Query("SELECT * FROM workspace_switch_queue ORDER BY timestamp ASC")
    fun getAll(): Flow<List<WorkspaceSwitchQueueItem>>

    /**
     * Get all queue items as list (non-reactive) for background worker.
     *
     * **Usage**: Called by WorkManager background sync worker.
     * Returns snapshot of queue for sequential processing.
     *
     * @return List of all queue items ordered by timestamp ASC (FIFO)
     */
    @Query("SELECT * FROM workspace_switch_queue ORDER BY timestamp ASC")
    suspend fun getAllList(): List<WorkspaceSwitchQueueItem>

    /**
     * Insert queue item (REPLACE on conflict for idempotency).
     *
     * **Usage**: Called by WorkspaceManager when offline switch occurs.
     * REPLACE strategy ensures same switch can be queued multiple times without duplicates.
     *
     * @param item Queue item to insert
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: WorkspaceSwitchQueueItem)

    /**
     * Delete queue item after successful sync.
     *
     * **Usage**: Called by WorkspaceSwitchSyncWorker after successful server sync.
     * Removes item from queue to prevent duplicate processing.
     *
     * @param item Queue item to delete
     */
    @Delete
    suspend fun delete(item: WorkspaceSwitchQueueItem)

    /**
     * Update queue item (retry count and next retry timestamp).
     *
     * **Usage**: Called by WorkspaceSwitchSyncWorker after failed sync attempt.
     * Increments retry count and updates nextRetryAt for exponential backoff.
     *
     * @param item Queue item to update
     */
    @Update
    suspend fun update(item: WorkspaceSwitchQueueItem)

    /**
     * Delete all queue items (for testing/debugging).
     *
     * **Usage**: Called during test cleanup or manual queue reset.
     * Removes all pending switches from queue.
     */
    @Query("DELETE FROM workspace_switch_queue")
    suspend fun deleteAll()

    /**
     * Get count of pending queue items.
     *
     * **Usage**: For UI badge display or monitoring queue health.
     * Returns number of pending switches awaiting sync.
     *
     * @return Number of items in queue
     */
    @Query("SELECT COUNT(*) FROM workspace_switch_queue")
    suspend fun getCount(): Int
}
