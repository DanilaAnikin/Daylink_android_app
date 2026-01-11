package com.daylink.app.data.local.dao

import androidx.room.*
import com.daylink.app.data.local.entities.OutboxItem
import kotlinx.coroutines.flow.Flow

/**
 * OutboxDao - Data Access Object for OutboxItem
 *
 * Provides queries for:
 * - Fetching pending items for sync (ModuleSyncWorker)
 * - Retry tracking and failure handling
 * - CRUD operations for offline queue management
 */
@Dao
interface OutboxDao {

    /**
     * Get all pending items, ordered by oldest first (FIFO)
     */
    @Query("SELECT * FROM outbox WHERE status = 'PENDING' ORDER BY created_at ASC")
    suspend fun getPendingItems(): List<OutboxItem>

    /**
     * Get pending items as Flow (for reactive UI updates)
     */
    @Query("SELECT * FROM outbox WHERE status = 'PENDING' ORDER BY created_at ASC")
    fun getPendingItemsFlow(): Flow<List<OutboxItem>>

    /**
     * Get a single outbox item by ID
     */
    @Query("SELECT * FROM outbox WHERE id = :id")
    suspend fun getById(id: Long): OutboxItem?

    /**
     * Get items by entity type (for debugging/monitoring)
     */
    @Query("SELECT * FROM outbox WHERE entity_type = :entityType ORDER BY created_at ASC")
    fun getByEntityType(entityType: String): Flow<List<OutboxItem>>

    /**
     * Get failed items (retry_count >= 3)
     */
    @Query("SELECT * FROM outbox WHERE status = 'FAILED' ORDER BY created_at ASC")
    fun getFailedItems(): Flow<List<OutboxItem>>

    /**
     * Get items by operation (for analytics)
     */
    @Query("SELECT * FROM outbox WHERE operation = :operation ORDER BY created_at ASC")
    fun getByOperation(operation: String): Flow<List<OutboxItem>>

    /**
     * Get item by entity ID and type (check if entity already queued)
     */
    @Query("SELECT * FROM outbox WHERE entity_id = :entityId AND entity_type = :entityType AND status = 'PENDING' LIMIT 1")
    suspend fun getByEntityIdAndType(entityId: String, entityType: String): OutboxItem?

    /**
     * Insert outbox item
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: OutboxItem): Long

    /**
     * Insert multiple outbox items
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<OutboxItem>)

    /**
     * Update outbox item (for retry tracking)
     */
    @Update
    suspend fun update(item: OutboxItem)

    /**
     * Delete outbox item (on successful sync)
     */
    @Delete
    suspend fun delete(item: OutboxItem)

    /**
     * Delete outbox item by ID
     */
    @Query("DELETE FROM outbox WHERE id = :id")
    suspend fun deleteById(id: Long)

    /**
     * Delete all pending items for an entity (when entity deleted locally)
     */
    @Query("DELETE FROM outbox WHERE entity_id = :entityId AND entity_type = :entityType")
    suspend fun deleteByEntity(entityId: String, entityType: String)

    /**
     * Delete all synced items (cleanup)
     */
    @Query("DELETE FROM outbox WHERE status = 'SYNCED'")
    suspend fun deleteSyncedItems()

    /**
     * Clear all outbox items (for logout or reset)
     */
    @Query("DELETE FROM outbox")
    suspend fun clearAll()

    /**
     * Count pending items
     */
    @Query("SELECT COUNT(*) FROM outbox WHERE status = 'PENDING'")
    suspend fun countPending(): Int

    /**
     * Count pending items as Flow (for UI badge)
     */
    @Query("SELECT COUNT(*) FROM outbox WHERE status = 'PENDING'")
    fun countPendingFlow(): Flow<Int>

    /**
     * Count failed items
     */
    @Query("SELECT COUNT(*) FROM outbox WHERE status = 'FAILED'")
    suspend fun countFailed(): Int

    /**
     * Delete items by status
     */
    @Query("DELETE FROM outbox WHERE status = :status")
    suspend fun deleteByStatus(status: String)

    /**
     * Delete failed items older than timestamp
     */
    @Query("DELETE FROM outbox WHERE status = 'FAILED' AND created_at < :timestamp")
    suspend fun deleteFailedOlderThan(timestamp: Long)

    /**
     * Get total count of all items
     */
    @Query("SELECT COUNT(*) FROM outbox")
    suspend fun getCount(): Int

    /**
     * Get count by status
     */
    @Query("SELECT COUNT(*) FROM outbox WHERE status = :status")
    suspend fun getCountByStatus(status: String): Int

    /**
     * Get count by entity type (for offline indicator badges)
     */
    @Query("SELECT COUNT(*) FROM outbox WHERE entity_type = :entityType AND status = 'PENDING'")
    fun getCountByEntityTypeFlow(entityType: String): Flow<Int>
}
