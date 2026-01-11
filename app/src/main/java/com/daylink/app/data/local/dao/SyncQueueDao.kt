// data/local/dao/SyncQueueDao.kt
package com.daylink.app.data.local.dao

import androidx.room.*
import com.daylink.app.data.local.entities.SyncQueueEntity
import kotlinx.coroutines.flow.Flow

/**
 * SyncQueueDao - Data Access Object for SyncQueueEntity
 *
 * Provides queries for:
 * - Fetching pending sync items (status = PENDING_SYNC, retry_count < 3)
 * - Tracking failed items
 * - CRUD operations
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Manages offline edit queue with exponential backoff retry logic.
 *
 * ## Retry Logic
 * - Max retries: 3 attempts
 * - Backoff: Exponential (1s, 2s, 4s)
 * - Query filters: status = PENDING_SYNC AND retry_count < 3
 */
@Dao
interface SyncQueueDao {

    /**
     * Get pending sync items (not yet synced, retry count < 3)
     * Ordered by timestamp (oldest first - FIFO)
     */
    @Query("""
        SELECT * FROM sync_queue
        WHERE status = 'PENDING_SYNC'
            AND retry_count < 3
        ORDER BY timestamp ASC
    """)
    suspend fun getPendingItems(): List<SyncQueueEntity>

    /**
     * Get pending sync items as Flow (reactive updates)
     */
    @Query("""
        SELECT * FROM sync_queue
        WHERE status = 'PENDING_SYNC'
            AND retry_count < 3
        ORDER BY timestamp ASC
    """)
    fun getPendingItemsFlow(): Flow<List<SyncQueueEntity>>

    /**
     * Get failed sync items (retry_count >= 3 or status = SYNC_FAILED)
     */
    @Query("""
        SELECT * FROM sync_queue
        WHERE status = 'SYNC_FAILED'
            OR retry_count >= 3
        ORDER BY timestamp DESC
    """)
    suspend fun getFailedItems(): List<SyncQueueEntity>

    /**
     * Get count of failed items (for UI badge)
     */
    @Query("""
        SELECT COUNT(*) FROM sync_queue
        WHERE status = 'SYNC_FAILED'
            OR retry_count >= 3
    """)
    suspend fun getFailedItemsCount(): Int

    /**
     * Get count of pending items (for UI badge)
     */
    @Query("""
        SELECT COUNT(*) FROM sync_queue
        WHERE status = 'PENDING_SYNC'
            AND retry_count < 3
    """)
    suspend fun getPendingItemsCount(): Int

    /**
     * Get sync queue items by entity type
     */
    @Query("SELECT * FROM sync_queue WHERE entity_type = :entityType ORDER BY timestamp ASC")
    suspend fun getByEntityType(entityType: String): List<SyncQueueEntity>

    /**
     * Get sync queue items for specific entity
     */
    @Query("SELECT * FROM sync_queue WHERE entity_id = :entityId ORDER BY timestamp ASC")
    suspend fun getByEntityId(entityId: String): List<SyncQueueEntity>

    /**
     * Get a single sync queue item by ID
     */
    @Query("SELECT * FROM sync_queue WHERE id = :id")
    suspend fun getById(id: Int): SyncQueueEntity?

    /**
     * Insert sync queue item
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SyncQueueEntity)

    /**
     * Insert multiple sync queue items
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<SyncQueueEntity>)

    /**
     * Update sync queue item (e.g., increment retry_count, update status)
     */
    @Update
    suspend fun update(item: SyncQueueEntity)

    /**
     * Delete sync queue item (after successful sync)
     */
    @Delete
    suspend fun delete(item: SyncQueueEntity)

    /**
     * Delete sync queue item by ID
     */
    @Query("DELETE FROM sync_queue WHERE id = :id")
    suspend fun deleteById(id: Int)

    /**
     * Delete all sync queue items for specific entity
     * Used when entity is deleted locally
     */
    @Query("DELETE FROM sync_queue WHERE entity_id = :entityId")
    suspend fun deleteByEntityId(entityId: String)

    /**
     * Delete all successfully synced items
     */
    @Query("DELETE FROM sync_queue WHERE status = 'SYNCED'")
    suspend fun deleteSynced()

    /**
     * Delete all failed items (for manual cleanup)
     */
    @Query("DELETE FROM sync_queue WHERE status = 'SYNC_FAILED' OR retry_count >= 3")
    suspend fun deleteFailed()

    /**
     * Clear all sync queue items (for workspace switch or logout)
     */
    @Query("DELETE FROM sync_queue")
    suspend fun deleteAll()

    /**
     * Get total count of items in sync queue
     */
    @Query("SELECT COUNT(*) FROM sync_queue")
    suspend fun getTotalCount(): Int

    /**
     * Increment retry count for item
     */
    @Query("UPDATE sync_queue SET retry_count = retry_count + 1 WHERE id = :id")
    suspend fun incrementRetryCount(id: Int)

    /**
     * Update status for item
     */
    @Query("UPDATE sync_queue SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Int, status: String)

    /**
     * Update error message for item
     */
    @Query("UPDATE sync_queue SET error_message = :errorMessage WHERE id = :id")
    suspend fun updateErrorMessage(id: Int, errorMessage: String?)
}
