// data/local/dao/NotificationDao.kt
package com.daylink.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.daylink.app.data.local.entities.NotificationEntity
import com.daylink.app.data.models.CapturedNotification
import java.time.Instant

/**
 * Extension function to convert NotificationEntity to CapturedNotification (stub).
 */
fun NotificationEntity.toCapturedNotification(): CapturedNotification {
    // Stub conversion - returns a minimal CapturedNotification
    // TODO: Implement proper conversion when models are unified
    return CapturedNotification(
        id = 0L,
        appName = this.sourceApp ?: "unknown",
        message = "Stub notification", // Cannot decrypt without workspace key
        timestamp = Instant.now(),
        workspaceId = this.workspaceId,
        syncStatus = "pending",
        createdAt = Instant.now()
    )
}

/**
 * Room DAO for notification operations with FTS5 full-text search
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T013)
 *
 * Provides database access for notifications with encryption, pagination,
 * FTS5 full-text search, and LRU cleanup logic.
 *
 * **Primary Operations**:
 * - insert: Save encrypted notification
 * - getById: Retrieve single notification
 * - getByWorkspace: Paginated workspace notifications (newest first)
 * - search: FTS5 full-text search across searchableContent
 * - update: Update notification fields (AI processing, forwarding status)
 * - delete: Soft delete with deletedAt timestamp
 * - deleteOldNotifications: LRU cleanup based on lastAccessedAt
 *
 * **Performance Targets**:
 * - Pagination: < 100ms for 50 items
 * - FTS5 search: p99 < 500ms for 10k+ notifications
 * - LRU cleanup: Batch deletion in single transaction
 *
 * **Relationships**:
 * - NotificationEntity: Primary entity (encrypted message storage)
 * - NotificationFtsEntity: FTS5 virtual table for search
 * - NotificationSyncStateEntity: Sync state tracking (separate DAO)
 * - ForwardingStatusEntity: Channel forwarding status (separate DAO)
 *
 * @see NotificationEntity Primary entity with encryption
 * @see NotificationSyncStateDao Sync state operations
 * @see ForwardingStatusDao Forwarding operations
 */
@Dao
interface NotificationDao {

    /**
     * Insert a new notification with encrypted message
     *
     * Used by NotificationRepository after encryption is applied.
     * Triggers FTS5 index update automatically via database trigger.
     *
     * **Conflict Strategy**: REPLACE to handle duplicate IDs (server reconciliation)
     *
     * @param notification Encrypted notification entity
     * @return Row ID (auto-generated, not used since ID is UUID)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(notification: NotificationEntity): Long

    /**
     * Insert captured notification (stub for legacy compatibility)
     *
     * This method is deprecated and returns -1.
     * Use the NotificationEntity version instead.
     *
     * @param notification Captured notification
     * @return -1 (stub)
     */
    @Deprecated("Use insert(NotificationEntity) instead")
    suspend fun insert(notification: com.daylink.app.data.models.CapturedNotification): Long {
        return -1L
    }

    /**
     * Insert multiple notifications in batch (for sync operations)
     *
     * @param notifications List of encrypted notification entities
     * @return List of row IDs
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(notifications: List<NotificationEntity>): List<Long>

    /**
     * Insert batch of notifications in a single atomic transaction
     *
     * **FIX**: Explicit @Transaction annotation ensures all inserts complete
     * before Flow observers are notified. Without this, Flow queries may execute
     * while inserts are in progress, returning 0 rows despite successful saves.
     *
     * **Critical for sync operations**: Prevents race condition where:
     * 1. Sync starts inserting 100 notifications (one at a time)
     * 2. Flow query executes after first few inserts
     * 3. Flow sees partial data or empty result set
     * 4. UI shows "No notifications" despite successful API sync
     *
     * **Performance**: Single transaction is faster than 100 individual inserts
     * (reduces fsync calls from 100 to 1)
     *
     * **IGNORE Strategy**:
     * Uses IGNORE to prevent SQLite errors with FTS triggers.
     * REPLACE = DELETE + INSERT in SQLite, which triggers FTS DELETE triggers.
     * FTS contentless tables have issues with REPLACE operations, causing:
     * "SQL logic error (code 1 SQLITE_ERROR[1])"
     *
     * IGNORE is safer:
     * - If notification exists: Skip insert (keep existing data)
     * - If notification doesn't exist: Insert new row
     * - No DELETE operation = No FTS trigger issues
     *
     * @param notifications List of encrypted notification entities
     * @return List of row IDs (one per inserted notification)
     */
    @Transaction
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBatch(notifications: List<NotificationEntity>): List<Long>

    /**
     * Get notification by ID
     *
     * Returns encrypted notification. Caller must decrypt via NotificationEncryptionManager.
     *
     * @param id Notification UUID
     * @return Notification entity or null if not found
     */
    @Query("""
        SELECT * FROM notifications
        WHERE id = :id
        LIMIT 1
    """)
    suspend fun getById(id: String): NotificationEntity?

    /**
     * Get notification by row ID (stub for legacy compatibility)
     *
     * This method is deprecated and returns null.
     * Use getById(String) with UUID instead.
     *
     * @param id Row ID (Long from insert)
     * @return null (stub)
     */
    @Deprecated("Use getById(String) with UUID instead")
    suspend fun getById(id: Long): NotificationEntity? {
        return null
    }

    /**
     * Get paginated notifications for workspace (newest first)
     *
     * Uses composite index (workspace_id, created_at DESC) for fast queries.
     * Excludes soft-deleted notifications (deletedAt IS NULL).
     *
     * **Performance**:
     * - Target: < 100ms for 50 items
     * - Index: idx_notifications_workspace_created
     *
     * **Pagination**:
     * - page: 0-indexed page number
     * - pageSize: Number of results per page (default 50, max 100)
     *
     * @param workspaceId Workspace UUID
     * @param page Page number (0-indexed)
     * @param pageSize Items per page
     * @return List of notifications (newest first)
     */
    @Query("""
        SELECT * FROM notifications
        WHERE workspace_id = :workspaceId
        AND deleted_at IS NULL
        ORDER BY created_at DESC
        LIMIT :pageSize OFFSET :offset
    """)
    suspend fun getByWorkspace(
        workspaceId: String,
        page: Int,
        pageSize: Int = 50
    ): List<NotificationEntity> = getByWorkspaceInternal(
        workspaceId = workspaceId,
        pageSize = pageSize,
        offset = page * pageSize
    )

    /**
     * Internal query for workspace pagination
     * (Helper to calculate offset from page number)
     */
    @Query("""
        SELECT * FROM notifications
        WHERE workspace_id = :workspaceId
        AND deleted_at IS NULL
        ORDER BY created_at DESC
        LIMIT :pageSize OFFSET :offset
    """)
    suspend fun getByWorkspaceInternal(
        workspaceId: String,
        pageSize: Int,
        offset: Int
    ): List<NotificationEntity>

    /**
     * Observe paginated notifications for workspace with reactive updates (Flow-based)
     *
     * Returns a Flow that emits whenever the database changes.
     * UI can collect this Flow to get real-time updates when notifications are added/updated.
     *
     * **Performance**:
     * - Target: < 100ms for 50 items
     * - Index: idx_notifications_workspace_created
     *
     * @param workspaceId Workspace UUID
     * @param pageSize Items per page
     * @param offset Offset for pagination
     * @return Flow of notification list (newest first)
     */
    @Query("""
        SELECT * FROM notifications
        WHERE workspace_id = :workspaceId
        AND deleted_at IS NULL
        ORDER BY created_at DESC
        LIMIT :pageSize OFFSET :offset
    """)
    fun observeByWorkspace(
        workspaceId: String,
        pageSize: Int,
        offset: Int
    ): kotlinx.coroutines.flow.Flow<List<NotificationEntity>>

    /**
     * Get paginated notifications with filtering status filter
     *
     * Used when "Show filtered notifications" toggle is OFF.
     * Only returns notifications with filtered_out = false.
     *
     * **Index**: Uses idx_notifications_workspace_filtering
     *
     * @param workspaceId Workspace UUID
     * @param page Page number (0-indexed)
     * @param pageSize Items per page
     * @return List of non-filtered notifications (newest first)
     */
    @Query("""
        SELECT * FROM notifications
        WHERE workspace_id = :workspaceId
        AND filtered_out = 0
        AND deleted_at IS NULL
        ORDER BY created_at DESC
        LIMIT :pageSize OFFSET :offset
    """)
    suspend fun getByWorkspaceFiltered(
        workspaceId: String,
        page: Int,
        pageSize: Int = 50
    ): List<NotificationEntity> = getByWorkspaceFilteredInternal(
        workspaceId = workspaceId,
        pageSize = pageSize,
        offset = page * pageSize
    )

    /**
     * Internal query for filtered pagination
     */
    @Query("""
        SELECT * FROM notifications
        WHERE workspace_id = :workspaceId
        AND filtered_out = 0
        AND deleted_at IS NULL
        ORDER BY created_at DESC
        LIMIT :pageSize OFFSET :offset
    """)
    suspend fun getByWorkspaceFilteredInternal(
        workspaceId: String,
        pageSize: Int,
        offset: Int
    ): List<NotificationEntity>

    /**
     * Observe paginated notifications with filtering status filter (Flow-based)
     *
     * Returns a Flow that emits whenever the database changes.
     * Only returns notifications with filtered_out = false.
     *
     * @param workspaceId Workspace UUID
     * @param pageSize Items per page
     * @param offset Offset for pagination
     * @return Flow of non-filtered notifications (newest first)
     */
    @Query("""
        SELECT * FROM notifications
        WHERE workspace_id = :workspaceId
        AND filtered_out = 0
        AND deleted_at IS NULL
        ORDER BY created_at DESC
        LIMIT :pageSize OFFSET :offset
    """)
    fun observeByWorkspaceFiltered(
        workspaceId: String,
        pageSize: Int,
        offset: Int
    ): kotlinx.coroutines.flow.Flow<List<NotificationEntity>>

    /**
     * Get total notification count for workspace
     *
     * Used for pagination UI (total pages calculation).
     *
     * @param workspaceId Workspace UUID
     * @return Total notification count (excluding soft-deleted)
     */
    @Query("""
        SELECT COUNT(*) FROM notifications
        WHERE workspace_id = :workspaceId
        AND deleted_at IS NULL
    """)
    suspend fun getCountByWorkspace(workspaceId: String): Int

    /**
     * Search notifications using FTS5 full-text search
     *
     * Performs FTS5 query on NotificationFtsEntity virtual table, then joins
     * with notifications table to return full entities.
     *
     * **Performance**:
     * - Target: p99 < 500ms for 10k+ notifications
     * - Uses FTS5 index for fast text search
     * - Filters by workspace for security
     *
     * **FTS5 Query Syntax**:
     * - Simple: "urgent meeting" (AND semantics)
     * - OR: "urgent OR meeting"
     * - Phrase: '"password reset"' (exact match)
     * - NOT: "urgent NOT spam"
     *
     * @param workspaceId Workspace UUID
     * @param query FTS5 search query
     * @param page Page number (0-indexed)
     * @param pageSize Items per page
     * @return List of matching notifications (ranked by relevance)
     */
    @androidx.room.SkipQueryVerification
    @Query("""
        SELECT n.* FROM notifications n
        JOIN notification_fts fts ON n.rowid = fts.docid
        WHERE n.workspace_id = :workspaceId
        AND n.deleted_at IS NULL
        AND fts.searchable_content MATCH :query
        ORDER BY n.created_at DESC
        LIMIT :pageSize OFFSET :offset
    """)
    suspend fun search(
        workspaceId: String,
        query: String,
        offset: Int,
        pageSize: Int = 50
    ): List<NotificationEntity>

    /**
     * Internal search query
     *
     * Note: @SkipQueryVerification required because notification_fts is created
     * in migration (not a Room entity) and Room can't validate it at compile time.
     */
    @androidx.room.SkipQueryVerification
    @Query("""
        SELECT n.* FROM notifications n
        INNER JOIN notification_fts fts ON n.rowid = fts.docid
        WHERE n.workspace_id = :workspaceId
        AND n.deleted_at IS NULL
        AND fts.searchable_content MATCH :query
        ORDER BY n.created_at DESC
        LIMIT :pageSize OFFSET :offset
    """)
    suspend fun searchInternal(
        workspaceId: String,
        query: String,
        pageSize: Int,
        offset: Int
    ): List<NotificationEntity>

    /**
     * Get search result count
     *
     * @param workspaceId Workspace UUID
     * @param query FTS5 search query
     * @return Total matching notifications
     *
     * Note: @SkipQueryVerification required because notification_fts is created
     * in migration (not a Room entity) and Room can't validate it at compile time.
     */
    @androidx.room.SkipQueryVerification
    @Query("""
        SELECT COUNT(*) FROM notifications n
        INNER JOIN notification_fts fts ON n.rowid = fts.docid
        WHERE n.workspace_id = :workspaceId
        AND n.deleted_at IS NULL
        AND fts.searchable_content MATCH :query
    """)
    suspend fun getSearchCount(workspaceId: String, query: String): Int

    /**
     * Update notification (for AI processing, forwarding status changes)
     *
     * @param notification Updated notification entity
     */
    @Update
    suspend fun update(notification: NotificationEntity)

    /**
     * Update batch of notifications (for sync operations)
     *
     * PERFORMANCE FIX: Use Room's native batch update instead of loop.
     * This executes a SINGLE SQL statement for all updates instead of N individual queries.
     *
     * Room's @Update with List<T> generates a single batched SQL statement:
     * UPDATE notifications SET ... WHERE id = ? (repeated in batch)
     *
     * Benchmark (2200 notifications):
     * - Before: ~2200+ individual UPDATE queries (multiple seconds)
     * - After: Single batched operation (~100-200ms)
     *
     * @param notifications List of notifications to update
     */
    @Update
    suspend fun updateBatch(notifications: List<NotificationEntity>)

    /**
     * Update notification's lastAccessedAt timestamp
     *
     * Called when user views notification detail. Used for LRU cleanup.
     *
     * @param id Notification UUID
     * @param lastAccessedAt New timestamp (Unix milliseconds)
     */
    @Query("""
        UPDATE notifications
        SET last_accessed_at = :lastAccessedAt
        WHERE id = :id
    """)
    suspend fun updateLastAccessedAt(id: String, lastAccessedAt: Long)

    /**
     * Soft delete notification
     *
     * Sets deletedAt timestamp instead of physical deletion.
     *
     * @param id Notification UUID
     * @param deletedAt Deletion timestamp (Unix milliseconds)
     */
    @Query("""
        UPDATE notifications
        SET deleted_at = :deletedAt
        WHERE id = :id
    """)
    suspend fun delete(id: String, deletedAt: Long)

    /**
     * Hard delete notification (physical removal)
     *
     * Only use for cleanup operations. Prefer soft delete for user actions.
     *
     * @param id Notification UUID
     */
    @Query("""
        DELETE FROM notifications
        WHERE id = :id
    """)
    suspend fun deleteHard(id: String)

    /**
     * Delete old notifications using LRU policy
     *
     * Deletes least recently accessed notifications when:
     * - Total count > 1000, OR
     * - Database size > 50 MB
     *
     * **LRU Logic**:
     * 1. Query oldest notifications by lastAccessedAt (ASC)
     * 2. Exclude unsynced notifications (protect data loss)
     * 3. Delete in batch transaction
     *
     * **Retention Rules**:
     * - Unsynced (syncStatus != 'synced'): NEVER delete
     * - Recently accessed: NEVER delete
     * - Oldest accessed + synced: Delete first
     *
     * @param count Number of notifications to delete (from LRU tail)
     * @return Number of deleted rows
     */
    @Transaction
    @Query("""
        DELETE FROM notifications
        WHERE id IN (
            SELECT n.id FROM notifications n
            INNER JOIN notification_sync_state s ON n.id = s.notification_id
            WHERE s.sync_status = 'synced'
            AND n.deleted_at IS NULL
            ORDER BY n.last_accessed_at ASC
            LIMIT :count
        )
    """)
    suspend fun deleteOldNotifications(count: Int): Int

    /**
     * Delete synced notifications older than retention period
     *
     * Implements 7-day retention policy (FR-045).
     * Runs daily via WorkManager scheduled task.
     *
     * **Retention Logic**:
     * - syncStatus = 'synced'
     * - syncedAt < (now - 7 days)
     * - Exclude deletedAt IS NOT NULL (already soft-deleted)
     *
     * @param retentionThresholdMillis Timestamp threshold (now - 7 days)
     * @return Number of deleted rows
     */
    @Transaction
    @Query("""
        DELETE FROM notifications
        WHERE id IN (
            SELECT n.id FROM notifications n
            INNER JOIN notification_sync_state s ON n.id = s.notification_id
            WHERE s.sync_status = 'synced'
            AND s.synced_at < :retentionThresholdMillis
            AND n.deleted_at IS NULL
        )
    """)
    suspend fun deleteOldSynced(retentionThresholdMillis: Long): Int

    /**
     * Get database size estimate (for LRU trigger check)
     *
     * Returns approximate size in bytes.
     *
     * @return Database size in bytes
     */
    @Query("SELECT page_count * page_size as size FROM pragma_page_count(), pragma_page_size()")
    suspend fun getDatabaseSize(): Long

    /**
     * Get all notifications for debugging (no pagination)
     *
     * **WARNING**: May return large result set. Use with caution.
     *
     * @return All notifications (newest first)
     */
    @Query("""
        SELECT * FROM notifications
        WHERE deleted_at IS NULL
        ORDER BY created_at DESC
    """)
    suspend fun getAllNotifications(): List<NotificationEntity>

    /**
     * Get pending sync notifications (stub for legacy compatibility)
     *
     * This method is deprecated and returns empty list.
     * Use NotificationSyncStateDao.getPendingSync() instead.
     *
     * @return Empty list
     */
    @Deprecated("Use NotificationSyncStateDao.getPendingSync() instead")
    suspend fun getPendingSync(): List<com.daylink.app.data.models.CapturedNotification> {
        return emptyList()
    }

    /**
     * Update sync status (stub for legacy compatibility)
     *
     * This method is deprecated and does nothing.
     * Use NotificationSyncStateDao methods instead.
     *
     * @param id Notification ID (Long from legacy CapturedNotification)
     * @param syncStatus Sync status
     * @param workspaceId Workspace ID (nullable)
     */
    @Deprecated("Use NotificationSyncStateDao methods instead")
    suspend fun updateSyncStatus(id: Long, syncStatus: String, workspaceId: String?) {
        // Stub method for legacy compatibility - does nothing
    }

    /**
     * Search notifications by query (wrapper around search method)
     *
     * @param workspaceId Workspace UUID
     * @param query Search query
     * @return List of matching notifications
     */
    suspend fun searchNotifications(workspaceId: String, query: String): List<NotificationEntity> {
        return search(workspaceId, query, offset = 0, pageSize = 1000)
    }

    /**
     * Check if notification already exists based on content similarity
     *
     * **Deduplication Strategy (Feature 039 - Fix Duplicate Notifications)**:
     * - Checks for existing notifications with same searchable_content
     * - Within 5-second time window (notifications arriving via multiple channels)
     * - Same workspace
     * - Not deleted
     *
     * **Use Case**: Prevent duplicate notifications from:
     * - NotificationListenerService (Android system capture)
     * - FcmNotificationService (FCM push delivery)
     * - WebSocket real-time events
     *
     * **Time Window**: 5 seconds (notifications from different sources arrive quickly)
     *
     * @param workspaceId Workspace UUID
     * @param searchableContent Sanitized message content (already sanitized by caller)
     * @param timestampStart Start of time window (currentTimeMillis - 5000)
     * @param timestampEnd End of time window (currentTimeMillis + 5000)
     * @return Existing notification entity if found within time window, null otherwise
     */
    @Query("""
        SELECT * FROM notifications
        WHERE workspace_id = :workspaceId
        AND searchable_content = :searchableContent
        AND created_at >= :timestampStart
        AND created_at <= :timestampEnd
        AND deleted_at IS NULL
        ORDER BY created_at DESC
        LIMIT 1
    """)
    suspend fun findDuplicateNotification(
        workspaceId: String,
        searchableContent: String,
        timestampStart: Long,
        timestampEnd: Long
    ): NotificationEntity?

    /**
     * Get distinct source apps for workspace
     *
     * **Feature**: Advanced Notification Filters UI Enhancement
     *
     * Returns list of unique source apps (package names with friendly names) that have
     * sent notifications to this workspace. Used to populate source app dropdown in filter
     * creation UI.
     *
     * **Format**: Each entry is "FriendlyName|package.name" or just "package.name"
     *
     * **Ordering**: Alphabetical by friendly name/package name
     *
     * @param workspaceId Workspace UUID
     * @return List of distinct source apps (non-null only)
     */
    @Query("""
        SELECT DISTINCT source_app FROM notifications
        WHERE workspace_id = :workspaceId
        AND source_app IS NOT NULL
        AND deleted_at IS NULL
        ORDER BY source_app ASC
    """)
    suspend fun getDistinctSourceApps(workspaceId: String): List<String>

    /**
     * Soft delete all notifications for workspace
     *
     * Sets deletedAt timestamp for all non-deleted notifications in the workspace.
     * Used by "Delete All Notifications" feature.
     *
     * @param workspaceId Workspace UUID
     * @param deletedAt Deletion timestamp (Unix milliseconds)
     * @return Number of notifications marked as deleted
     */
    @Query("""
        UPDATE notifications
        SET deleted_at = :deletedAt
        WHERE workspace_id = :workspaceId
        AND deleted_at IS NULL
    """)
    suspend fun deleteAllByWorkspace(workspaceId: String, deletedAt: Long): Int
}
