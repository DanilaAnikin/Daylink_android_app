// data/repository/NotificationRepository.kt
package com.daylink.app.data.repository

import com.daylink.app.domain.models.Notification
import com.daylink.app.domain.models.SyncProgress
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for notification data access operations
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 3 - User Story 1: View and Search Notification History (T024)
 *
 * This interface implements the offline-first pattern with encrypted storage:
 * - All notifications encrypted at rest with AES-256-GCM
 * - FTS5 full-text search for fast queries (p99 < 500ms for 10k+ notifications)
 * - Pagination with 50 items per page
 * - Workspace isolation for security
 * - LRU cleanup for storage management
 *
 * **Offline-First Pattern**:
 * 1. Query operations: Read from encrypted Room database (always available offline)
 * 2. Mutation operations: Save locally encrypted, sync to backend when online
 * 3. Sync operations: Pull server data, decrypt, update cache
 *
 * **Key Responsibilities**:
 * - Notification CRUD with encryption/decryption
 * - Paginated notification listing for workspace
 * - FTS5 full-text search with debouncing
 * - lastAccessedAt tracking for LRU cleanup
 * - Offline queue management with retry logic
 *
 * **Thread Safety**: All suspend functions are safe to call from any coroutine context.
 * Flow emissions occur on the database query dispatcher.
 *
 * @see com.daylink.app.data.local.dao.NotificationDao
 * @see com.daylink.app.security.NotificationEncryptionManager
 */
interface NotificationRepository {

    /**
     * Get paginated notifications for workspace from backend API
     *
     * **Architecture Change**: Backend-first - fetches directly from API, NO local database
     * **Performance**: < 500ms for 50 items (SC-008)
     * **Filtering**: Optional filter for passed/all notifications
     *
     * @param workspaceId Workspace UUID
     * @param page Page number (0-indexed)
     * @param pageSize Items per page (default 50)
     * @param showFiltered true = all notifications, false = only passed
     * @return Flow emitting List of notifications from backend API
     */
    fun observeNotifications(
        workspaceId: String,
        page: Int = 0,
        pageSize: Int = 50,
        showFiltered: Boolean = true
    ): Flow<List<Notification>>

    /**
     * Get single notification by ID
     *
     * **Side Effect**: Updates lastAccessedAt timestamp for LRU tracking
     *
     * @param id Notification UUID
     * @param workspaceId Workspace UUID (for key lookup)
     * @return Decrypted notification or null if not found
     */
    suspend fun getNotificationById(id: String, workspaceId: String): Notification?

    /**
     * Search notifications with FTS5 full-text search
     *
     * **Performance**: p99 < 500ms for 10k+ notifications
     * **Debouncing**: Caller should debounce queries (300ms recommended)
     * **Case-Insensitive**: FTS5 handles case-insensitivity
     *
     * @param workspaceId Workspace UUID
     * @param query FTS5 search query (AND semantics by default)
     * @param page Page number (0-indexed)
     * @param pageSize Items per page (default 50)
     * @return List of matching decrypted notifications
     */
    suspend fun searchNotifications(
        workspaceId: String,
        query: String,
        page: Int = 0,
        pageSize: Int = 50
    ): List<Notification>

    /**
     * Get total notification count for workspace
     *
     * **Use Case**: Pagination UI (total pages calculation)
     *
     * @param workspaceId Workspace UUID
     * @return Total notification count (excluding soft-deleted)
     */
    suspend fun getNotificationCount(workspaceId: String): Int

    /**
     * Get search result count
     *
     * @param workspaceId Workspace UUID
     * @param query FTS5 search query
     * @return Total matching notifications
     */
    suspend fun getSearchCount(workspaceId: String, query: String): Int

    /**
     * Save new notification with encryption
     *
     * **Encryption**: Message encrypted with workspace-specific key before storage
     * **Sanitization**: Searchable content sanitized (removes passwords, tokens, etc.)
     * **Sync**: Creates sync state entry with status = "pending"
     *
     * @param notification Notification with plaintext message
     * @param workspaceId Workspace UUID (for encryption key)
     */
    suspend fun saveNotification(notification: Notification, workspaceId: String)

    /**
     * Save notification with deduplication check
     *
     * **Feature**: 039 - Fix Duplicate Notifications
     *
     * **Deduplication Strategy**:
     * - Checks if notification already exists with same content
     * - Within 5-second time window (multi-source arrival tolerance)
     * - If duplicate found: Skips save, returns existing notification ID
     * - If not duplicate: Saves new notification, returns new ID
     *
     * **Use Case**: Prevent duplicates from:
     * - NotificationListenerService (Android system capture)
     * - FcmNotificationService (FCM push delivery)
     * - WebSocket real-time events
     *
     * @param notification Notification with plaintext message
     * @param workspaceId Workspace UUID (for encryption key)
     * @return Notification ID (existing if duplicate, new if saved)
     */
    suspend fun saveNotificationWithDeduplication(notification: Notification, workspaceId: String): String

    /**
     * Update notification (for AI processing, forwarding status changes)
     *
     * **Re-Encryption**: Message re-encrypted if changed
     *
     * @param notification Updated notification
     * @param workspaceId Workspace UUID (for encryption key)
     */
    suspend fun updateNotification(notification: Notification, workspaceId: String)

    /**
     * Update lastAccessedAt timestamp
     *
     * **Use Case**: Called when user views notification detail (T044)
     * **Purpose**: LRU cleanup tracking
     *
     * @param id Notification UUID
     */
    suspend fun updateLastAccessedAt(id: String)

    /**
     * Soft delete notification
     *
     * **Behavior**: Sets deletedAt timestamp, preserves data
     *
     * @param id Notification UUID
     */
    suspend fun deleteNotification(id: String)

    /**
     * Sync notifications from backend API to local database
     *
     * **Feature**: 033 - Android Notifications System (Phase 3 - Pull-to-Refresh Sync)
     * **Backend Endpoint**: GET /api/v1/workspaces/{workspace_id}/notifications
     *
     * Fetches notifications from backend and stores them in local encrypted database.
     * Called on:
     * - Pull-to-refresh
     * - App launch (if local database is empty)
     * - Workspace switch
     *
     * **Sync Strategy**:
     * 1. Fetch notifications from API (limit=100, offset=0)
     * 2. Decrypt messages from API (already decrypted by backend)
     * 3. Encrypt messages with local workspace key
     * 4. Insert/update in local Room database
     * 5. Return success/failure with count
     *
     * @param workspaceId Workspace UUID to sync
     * @param showFiltered If true, sync filtered notifications; if false, sync only passed notifications (default: true)
     * @return Result with count of synced notifications, or error
     */
    suspend fun syncNotificationsFromBackend(workspaceId: String, showFiltered: Boolean = true): Result<Int>

    /**
     * Syncs notifications from backend incrementally, emitting progress after each batch.
     * Unlike [syncNotificationsFromBackend], this method emits progress updates as each batch
     * is saved to the database, allowing the UI to update progressively.
     *
     * @param workspaceId The workspace to sync notifications for
     * @param showFiltered Whether to include filtered notifications
     * @param batchSize Number of notifications to fetch and save per batch (default: 100)
     * @return Flow of [SyncProgress] indicating sync progress, completion, or error
     */
    fun syncNotificationsIncremental(
        workspaceId: String,
        showFiltered: Boolean = true,
        batchSize: Int = 100
    ): Flow<SyncProgress>

    /**
     * Sync pending notifications to backend
     *
     * **Retry Logic**: Exponential backoff (1s, 2s, 4s, 8s, 16s, 32s, 64s)
     * **Max Retries**: 7 attempts, then status = "abandoned"
     * **Success Rate**: 99% within 7 attempts (SC-013)
     *
     * @return Number of successfully synced notifications
     */
    suspend fun syncPendingNotifications(): Int

    /**
     * Delete old notifications using LRU policy
     *
     * **Trigger**: Called when count > 1000 or database > 50 MB
     * **Safety**: Never deletes unsynced notifications
     *
     * @param count Number of notifications to delete (from LRU tail)
     * @return Number of deleted notifications
     */
    suspend fun deleteOldNotifications(count: Int): Int

    /**
     * Delete synced notifications older than retention period
     *
     * **Retention**: 7 days (FR-045)
     * **Schedule**: Daily WorkManager task
     *
     * @param retentionDays Days to retain (default 7)
     * @return Number of deleted notifications
     */
    suspend fun deleteOldSyncedNotifications(retentionDays: Int = 7): Int

    /**
     * Process notification with AI agent
     *
     * **Feature**: Phase 7 - User Story 5: Enable AI Notification Agent (T094-T097)
     * **Backend Endpoint**: POST /api/notifications/{id}/process-ai
     * **Timeout**: 10 seconds (default, configurable for testing)
     *
     * Sends notification to backend AI for refactoring with custom system prompt.
     * Updates notification with refactored message while preserving original.
     *
     * **Processing Flow**:
     * 1. Validate system prompt (not empty, max 2000 chars)
     * 2. Skip if already processed (status = PROCESSED)
     * 3. Call backend API with system prompt
     * 4. On success: Update notification with refactored message, AI reasoning, status = PROCESSED
     * 5. On timeout: Set status = TIMEOUT, preserve original message
     * 6. On error: Set status = ERROR, preserve original message
     *
     * **Original Message Preservation**:
     * - Before AI processing: `message` contains original, `originalMessage` is null
     * - After AI processing: `message` contains refactored, `originalMessage` contains original
     *
     * @param notification Notification to process
     * @param workspaceId Workspace UUID (for encryption key)
     * @param systemPrompt Custom AI instructions (max 2000 chars)
     * @param timeoutMs Timeout in milliseconds (default 10000ms, configurable for testing)
     * @return Result containing updated notification or error
     */
    suspend fun processAI(
        notification: Notification,
        workspaceId: String,
        systemPrompt: String,
        timeoutMs: Long = 10000L
    ): Result<Notification>

    /**
     * Retry AI processing for notification
     *
     * **Feature**: Phase 7 - User Story 5: Manual Retry for AI Processing (T099)
     *
     * Retries AI processing for notifications with TIMEOUT or ERROR status.
     * Fetches AI agent settings, then calls processAI with system prompt.
     *
     * @param notificationId Notification UUID
     * @param workspaceId Workspace UUID (for encryption key and settings)
     * @return Result indicating success or failure
     */
    suspend fun retryAIProcessing(notificationId: String, workspaceId: String): Result<Notification>

    /**
     * Fetch notifications from backend API and save to local database
     *
     * **Use Case**: Initial sync to populate local database with existing backend notifications
     *
     * Fetches paginated notifications from backend (already decrypted by backend),
     * converts to domain models, and saves to local encrypted database.
     *
     * **Processing Flow**:
     * 1. Call backend API: GET /api/v1/workspaces/{workspace_id}/notifications
     * 2. Backend returns decrypted notifications with pagination
     * 3. Convert each NotificationDto to domain Notification
     * 4. Save each notification to local database (with encryption)
     * 5. Return count of successfully saved notifications
     *
     * **Error Handling**:
     * - Network errors: Return failure Result with exception
     * - Individual save errors: Log and continue with next notification
     * - Empty response: Return success with count = 0
     *
     * **Performance**: Fetches up to 100 notifications per call
     *
     * @param workspaceId Workspace UUID to fetch notifications for
     * @param showFiltered If true, include filtered notifications; if false, only fetch passed notifications
     * @return Result with count of successfully saved notifications, or failure with exception
     */
    suspend fun fetchNotificationsFromBackend(workspaceId: String, showFiltered: Boolean = true): Result<Int>

    /**
     * Sync all notifications from backend to local database
     *
     * Fetches notifications in pages and saves them locally.
     * Used for initial sync to populate local DB for search.
     *
     * @param workspaceId Workspace UUID
     * @param showFiltered If true, sync filtered notifications; if false, sync only passed notifications (default: true)
     */
    suspend fun syncAllNotifications(workspaceId: String, showFiltered: Boolean = true)

    /**
     * Get available source apps for filter creation
     *
     * **Feature**: Advanced Notification Filters UI Enhancement
     *
     * Returns list of distinct source apps that have sent notifications to this workspace.
     * Each entry contains both friendly name and package name for display in dropdown.
     *
     * **Format**: Tuple of (friendlyName, packageName) for each unique app
     *
     * **Ordering**: Alphabetical by friendly name
     *
     * @param workspaceId Workspace UUID
     * @return List of pairs (friendlyName, packageName)
     */
    suspend fun getAvailableSourceApps(workspaceId: String): List<Pair<String, String>>

    /**
     * Resend notification (for debugging purposes)
     *
     * **Backend Endpoint**: POST /api/v1/workspaces/{workspace_id}/notifications/{notification_id}/resend
     *
     * Resends an existing notification by creating a new notification with the same content.
     * Used for debugging and testing notification processing pipeline.
     *
     * **Processing Flow**:
     * 1. Call backend API to resend notification
     * 2. Backend creates new notification with same content
     * 3. Return created notification details or error
     *
     * @param workspaceId Workspace UUID
     * @param notificationId Notification UUID to resend
     * @return Result containing created notification or error
     */
    suspend fun resendNotification(workspaceId: String, notificationId: String): Result<Notification>

    /**
     * Delete all notifications for workspace
     *
     * **Backend Endpoint**: DELETE /api/v1/workspaces/{workspace_id}/notifications
     *
     * Deletes all notifications in the specified workspace by calling backend API first,
     * then clearing local database on success.
     *
     * **Processing Flow**:
     * 1. Call backend API to delete all notifications
     * 2. If successful, soft-delete all notifications in local database
     * 3. Return count of deleted notifications
     *
     * @param workspaceId Workspace UUID
     * @return Result with count of deleted notifications, or error
     */
    suspend fun deleteAllNotifications(workspaceId: String): Result<Int>
}
