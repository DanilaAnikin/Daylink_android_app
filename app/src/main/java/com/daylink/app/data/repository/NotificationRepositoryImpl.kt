// data/repository/NotificationRepositoryImpl.kt
package com.daylink.app.data.repository

import com.daylink.app.data.local.dao.NotificationDao
import com.daylink.app.data.local.dao.NotificationSyncStateDao
import com.daylink.app.data.local.entities.NotificationEntity
import com.daylink.app.data.local.entities.NotificationSyncStateEntity
import com.daylink.app.domain.models.AIProcessingStatus
import com.daylink.app.domain.models.FilteringStatus
import com.daylink.app.domain.models.ForwardingChannel
import com.daylink.app.domain.models.Notification
import com.daylink.app.domain.models.SourceChannel
import com.daylink.app.domain.models.SyncProgress
import com.daylink.app.network.NotificationApiService
import com.daylink.app.network.models.toDomain
import com.daylink.app.security.NotificationEncryptionManager
import com.daylink.app.utils.NotificationRetryPolicy
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import androidx.room.withTransaction

/**
 * Implementation of NotificationRepository with encryption and offline-first pattern
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 3 - User Story 1: View and Search Notification History (T024)
 *
 * Provides notification data operations with:
 * - AES-256-GCM encryption for all messages
 * - FTS5 full-text search (p99 < 500ms for 10k+ notifications)
 * - Pagination with 50 items per page
 * - Workspace isolation for security
 * - LRU cleanup for storage management
 * - Exponential backoff retry for sync operations
 *
 * **Thread Safety**: All suspend functions are safe for concurrent use.
 * Database queries run on Room's query executor.
 */
@Singleton
class NotificationRepositoryImpl @Inject constructor(
    private val notificationDao: NotificationDao,
    private val syncStateDao: NotificationSyncStateDao,
    private val encryptionManager: NotificationEncryptionManager,
    private val apiService: NotificationApiService,
    private val workspaceSettingsRepository: WorkspaceSettingsRepository,
    private val installedAppsApi: com.daylink.app.data.remote.api.InstalledAppsApi,
    private val gson: Gson,
    private val database: com.daylink.app.data.AppDatabase
) : NotificationRepository {

    companion object {
        private const val DEFAULT_PAGE_SIZE = 50
        private const val MAX_RETRY_ATTEMPTS = 7
        private const val DEFAULT_RETENTION_DAYS = 7
        private const val MAX_LRU_COUNT = 1000
        private const val MAX_DATABASE_SIZE_MB = 50L
    }

    /**
     * Observe paginated notifications for workspace from backend API
     *
     * **Architecture Change**: Backend-first - fetches directly from API, NO local database
     * Returns Flow that emits notifications fetched from backend API on each collection.
     *
     * **FIX**: Use .catch() operator instead of try-catch with emit() to prevent
     * Flow exception transparency violations when Flow is cancelled.
     */
    override fun observeNotifications(
        workspaceId: String,
        page: Int,
        pageSize: Int,
        showFiltered: Boolean
    ): Flow<List<Notification>> {
        Timber.d("Observing notifications (workspace=$workspaceId, page=$page, showFiltered=$showFiltered)")
        val offset = page * pageSize

        // Use appropriate DAO method based on showFiltered parameter:
        // - showFiltered = true: Show ALL notifications including filtered ones (observeByWorkspace)
        // - showFiltered = false: Show only notifications with filtered_out = false (observeByWorkspaceFiltered)
        val flow = if (showFiltered) {
            notificationDao.observeByWorkspace(workspaceId, pageSize, offset)
        } else {
            notificationDao.observeByWorkspaceFiltered(workspaceId, pageSize, offset)
        }

        return flow
            .map { entities ->
                // Summary logging only
                val filteredCount = entities.count { it.filteredOut }
                Timber.d("Flow emitted ${entities.size} entities (filtered=$filteredCount, unfiltered=${entities.size - filteredCount})")

                entities.map { entity ->
                    entityToDomain(entity, workspaceId)
                }
            }
            .flowOn(Dispatchers.IO)
    }

    /**
     * Get single notification by ID
     *
     * Updates lastAccessedAt timestamp for LRU tracking.
     *
     * **Architecture Change**: Added backend API fallback for backend-first architecture.
     * If notification not found in local DB, fetches from backend API before returning null.
     */
    override suspend fun getNotificationById(id: String, workspaceId: String): Notification? {
        Timber.d("Getting notification by ID (id=$id, workspace=$workspaceId)")

        // Try local database first
        val entity = notificationDao.getById(id)
        if (entity != null) {
            updateLastAccessedAt(id)
            return entityToDomain(entity, workspaceId)
        }

        // Fallback: Try backend API if not found locally
        Timber.d("Notification not in local DB, fetching from API: $id")
        try {
            val response = apiService.getNotificationById(workspaceId, id)
            if (response.isSuccessful && response.body() != null) {
                val notification = response.body()!!.toDomain().copy(
                    workspaceId = workspaceId,
                    isFromBackend = true
                )
                Timber.d("Successfully fetched notification from API: $id")
                return notification
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to fetch notification from API: $id")
        }

        Timber.w("Notification not found in local DB or API: $id")
        return null
    }

    override suspend fun searchNotifications(
        workspaceId: String,
        query: String,
        page: Int,
        pageSize: Int
    ): List<Notification> {
        Timber.d("Searching notifications locally (workspace=$workspaceId, query='$query', page=$page)")

        // Sanitize query for FTS5 (prevent injection)
        val sanitizedQuery = sanitizeFtsQuery(query)
        if (sanitizedQuery.isBlank()) {
            Timber.w("Empty search query after sanitization")
            return emptyList()
        }

        // Add wildcards for partial matching (FTS4 supports prefix matching 'term*', but not '*term*')
        val ftsQuery = sanitizedQuery.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { "$it*" }

        val offset = page * pageSize
        val entities = notificationDao.search(workspaceId, ftsQuery, offset, pageSize)

        Timber.d("Found ${entities.size} notifications for query: $sanitizedQuery")

        return entities.map { entity ->
            entityToDomain(entity, workspaceId)
        }
    }

    override suspend fun syncAllNotifications(workspaceId: String, showFiltered: Boolean) {
        Timber.i("Starting full sync (workspace=$workspaceId, showFiltered=$showFiltered)")
        try {
            var offset = 0
            // PERFORMANCE FIX: Increased page size from 100 to 500
            // Reduces round trips for 2200 notifications from 22 to 5 API calls
            val pageSize = 500
            var hasMore = true
            val maxSyncLimit = 5000 // Increased from 1000 to fetch more notifications

            var totalSynced = 0

            while (hasMore && offset < maxSyncLimit) {
                // Yield to allow UI updates and other coroutines to run
                yield()

                val response = apiService.getNotifications(
                    workspaceId = workspaceId,
                    limit = pageSize,
                    offset = offset,
                    showFiltered = showFiltered
                )

                if (response.isSuccessful) {
                    val list = response.body()?.notifications ?: emptyList()
                    Timber.d("Received ${list.size} notifications from API (offset=$offset)")

                    if (list.isEmpty()) {
                        hasMore = false
                    } else {

                        val entities = list.mapNotNull { dto ->
                            try {
                                dtoToEntity(dto, workspaceId)
                            } catch (e: Exception) {
                                Timber.e(e, "Failed to convert DTO to entity: ${dto.id}")
                                null
                            }
                        }

                        // Use IGNORE strategy to avoid FTS trigger issues
                        val insertedIds = notificationDao.insertBatch(entities)
                        val newCount = insertedIds.count { it != -1L }

                        // Update existing notifications (ignored in insert)
                        val existingEntities = entities.filterIndexed { index, _ ->
                            insertedIds[index] == -1L
                        }
                        if (existingEntities.isNotEmpty()) {
                            notificationDao.updateBatch(existingEntities)
                        }

                        totalSynced += entities.size
                        offset += list.size

                        // Check if we've reached the end
                        if (list.size < pageSize) {
                            hasMore = false
                        }
                    }
                } else {
                    Timber.e("Sync failed at offset $offset: HTTP ${response.code()}")
                    hasMore = false
                }
            }

            Timber.i("Full sync completed: $totalSynced notifications synced")
        } catch (e: Exception) {
            Timber.e(e, "Exception during full sync")
        }
    }

    /**
     * Get total notification count for workspace
     */
    override suspend fun getNotificationCount(workspaceId: String): Int {
        return notificationDao.getCountByWorkspace(workspaceId)
    }

    /**
     * Get search result count
     */
    override suspend fun getSearchCount(workspaceId: String, query: String): Int {
        val sanitizedQuery = sanitizeFtsQuery(query)
        if (sanitizedQuery.isBlank()) return 0
        return notificationDao.getSearchCount(workspaceId, sanitizedQuery)
    }

    /**
     * Save new notification with encryption
     */
    override suspend fun saveNotification(notification: Notification, workspaceId: String) {
        Timber.d("Saving notification (id=${notification.id}, workspace=$workspaceId, isFromBackend=${notification.isFromBackend})")

        try {
            // Only encrypt locally captured notifications
            // Backend notifications are already decrypted by server, store as plaintext
            val encryptedMessage = if (notification.isFromBackend) {
                notification.message.toByteArray(Charsets.UTF_8)
            } else {
                encryptionManager.encrypt(workspaceId, notification.message)
            }

            // Sanitize searchable content (include app name for search)
            val searchableContent = encryptionManager.sanitizeSearchableContent(
                content = notification.message,
                sourceApp = notification.sourceApp,
                appLabel = null  // App label not available in domain model, will be set during capture
            )

            // Convert to entity
            val entity = domainToEntity(notification, encryptedMessage, searchableContent)

            // Save to database
            notificationDao.insert(entity)

            // Create sync state entry
            val syncState = NotificationSyncStateEntity(
                notificationId = notification.id,
                syncStatus = "pending",
                retryCount = 0,
                lastError = null,
                lastAttemptAt = null,
                syncedAt = null,
                nextRetryAt = System.currentTimeMillis()
            )
            syncStateDao.insert(syncState)

            Timber.i("Notification saved successfully: ${notification.id}")

        } catch (e: Exception) {
            Timber.e(e, "Failed to save notification: ${notification.id}")
            FirebaseCrashlytics.getInstance().recordException(e)
            throw e
        }
    }

    /**
     * Save notification with deduplication check
     *
     * **Feature**: 039 - Fix Duplicate Notifications
     *
     * Prevents duplicate notifications from multiple sources (NotificationListenerService,
     * FcmNotificationService, WebSocket) by checking for existing notifications with same
     * content within a 5-second time window.
     *
     * **Implementation**:
     * 1. Sanitize message content for comparison
     * 2. Check database for existing notification with same content in time window
     * 3. If duplicate found: Log and return existing ID
     * 4. If not duplicate: Save new notification and return new ID
     *
     * @param notification Notification with plaintext message
     * @param workspaceId Workspace UUID (for encryption key)
     * @return Notification ID (existing if duplicate, new if saved)
     */
    override suspend fun saveNotificationWithDeduplication(notification: Notification, workspaceId: String): String {
        Timber.d("Saving notification with deduplication (id=${notification.id}, workspace=$workspaceId)")

        // Validate workspace ID
        require(workspaceId.isNotEmpty()) { "Workspace ID cannot be empty" }
        require(notification.workspaceId == workspaceId) {
            "Workspace ID mismatch: notification.workspaceId=${notification.workspaceId} != provided=$workspaceId"
        }

        try {
            // Sanitize searchable content for deduplication check (include app name)
            val searchableContent = encryptionManager.sanitizeSearchableContent(
                content = notification.message,
                sourceApp = notification.sourceApp,
                appLabel = null  // App label not available in domain model, will be set during capture
            )

            // Define time window for duplicate detection (5 seconds before and after)
            // IMPORTANT: Use notification's timestamp as center, not current time.
            // This fixes the bug where older notifications from backend sync (e.g., 2 hours old)
            // would be outside the window if we used System.currentTimeMillis().
            // Example: If notification.createdAt = 2 hours ago, and we use currentTime,
            // the window [now-5s, now+5s] won't find it because the timestamp is far outside.
            val timeWindowMs = 5000L
            val timestampStart = notification.createdAt - timeWindowMs
            val timestampEnd = notification.createdAt + timeWindowMs

            Timber.d("Deduplication window: [${timestampStart}, ${timestampEnd}] (centered at ${notification.createdAt})")

            // Check for duplicate notification
            val existingNotification = notificationDao.findDuplicateNotification(
                workspaceId = workspaceId,
                searchableContent = searchableContent,
                timestampStart = timestampStart,
                timestampEnd = timestampEnd
            )

            if (existingNotification != null) {
                Timber.w("Duplicate notification detected, skipping save (existing_id=${existingNotification.id}, existing_time=${existingNotification.createdAt}, new_id=${notification.id}, new_time=${notification.createdAt})")
                return existingNotification.id
            }

            // No duplicate found - save new notification
            saveNotification(notification, workspaceId)
            Timber.i("Notification saved (no duplicate found): ${notification.id}")

            return notification.id

        } catch (e: Exception) {
            Timber.e(e, "Failed to save notification with deduplication: ${notification.id}")
            FirebaseCrashlytics.getInstance().recordException(e)
            throw e
        }
    }

    /**
     * Update notification (for AI processing, forwarding status changes)
     */
    override suspend fun updateNotification(notification: Notification, workspaceId: String) {
        Timber.d("Updating notification (id=${notification.id}, workspace=$workspaceId, isFromBackend=${notification.isFromBackend})")

        try {
            // Only encrypt locally captured notifications
            // Backend notifications are already decrypted by server, store as plaintext
            val encryptedMessage = if (notification.isFromBackend) {
                notification.message.toByteArray(Charsets.UTF_8)
            } else {
                encryptionManager.encrypt(workspaceId, notification.message)
            }

            // Sanitize searchable content (include app name for search)
            val searchableContent = encryptionManager.sanitizeSearchableContent(
                content = notification.message,
                sourceApp = notification.sourceApp,
                appLabel = null  // App label not available in domain model, will be set during capture
            )

            // Convert to entity
            val entity = domainToEntity(notification, encryptedMessage, searchableContent)

            // Update in database
            notificationDao.update(entity)

            Timber.i("Notification updated successfully: ${notification.id}")

        } catch (e: Exception) {
            Timber.e(e, "Failed to update notification: ${notification.id}")
            FirebaseCrashlytics.getInstance().recordException(e)
            throw e
        }
    }

    /**
     * Update lastAccessedAt timestamp
     *
     * Called when user views notification detail (T044)
     */
    override suspend fun updateLastAccessedAt(id: String) {
        val timestamp = System.currentTimeMillis()
        notificationDao.updateLastAccessedAt(id, timestamp)
        Timber.d("Updated lastAccessedAt for notification: $id")
    }

    /**
     * Soft delete notification
     */
    override suspend fun deleteNotification(id: String) {
        val timestamp = System.currentTimeMillis()
        notificationDao.delete(id, timestamp)
        Timber.i("Soft deleted notification: $id")
    }

    /**
     * Sync notifications from backend API to local database
     *
     * Fetches ALL notifications from backend with pagination and stores them locally.
     *
     * **FIX**: Added pagination to fetch ALL notifications, not just first 200.
     * Now fetches in pages of 200 until all notifications are retrieved.
     */
    override suspend fun syncNotificationsFromBackend(workspaceId: String, showFiltered: Boolean): Result<Int> {
        Timber.d("Syncing notifications from backend (workspace=$workspaceId, showFiltered=$showFiltered)")

        return try {
            var totalFetched = 0
            var currentOffset = 0
            // PERFORMANCE FIX: Increased page size from 200 to 500
            // Reduces round trips for 2200 notifications from 11 to 5 API calls
            // Backend can handle larger pages, and network latency is the bottleneck
            val pageSize = 500
            val maxSyncLimit = 10000 // Safety limit to prevent infinite loops
            var hasMore = true

            // Collect all entities from all pages before batch insert
            val allEntitiesToSave = mutableListOf<Pair<NotificationEntity, NotificationSyncStateEntity>>()

            // Fetch ALL notifications with pagination
            while (hasMore && totalFetched < maxSyncLimit) {

                val response = apiService.getNotifications(
                    workspaceId = workspaceId,
                    limit = pageSize,
                    offset = currentOffset,
                    showFiltered = showFiltered
                )

                if (!response.isSuccessful) {
                    val errorMsg = "Failed to sync notifications: HTTP ${response.code()}"
                    Timber.e(errorMsg)
                    return Result.failure(Exception(errorMsg))
                }

                val notificationList = response.body()

                if (notificationList == null) {
                    val errorMsg = "Empty response body from notifications API"
                    Timber.e(errorMsg)
                    return Result.failure(Exception(errorMsg))
                }

                val pageNotifications = notificationList.notifications
                Timber.d("Received ${pageNotifications.size} notifications from API (page offset=$currentOffset, total available=${notificationList.total})")

                // If no notifications returned, we've reached the end
                if (pageNotifications.isEmpty()) {
                    hasMore = false
                    break
                }

                // Count filtered vs unfiltered in this page for summary
                val filteredCount = pageNotifications.count { it.filteredOut == true }
                Timber.d("Page stats: filtered=$filteredCount, unfiltered=${pageNotifications.size - filteredCount}")

                // Convert DTOs to entities for this page
                for (dto in pageNotifications) {
                    try {
                        // Convert DTO to domain model
                        // BUG FIX: Explicitly set workspaceId to match the one we're syncing for
                        // The backend DTO might have different/null workspace_id
                        // Mark as backend notification to prevent re-encryption
                        val notification = dto.toDomain().copy(
                            workspaceId = workspaceId,
                            isFromBackend = true
                        )

                        // Backend notifications are already decrypted, store as plaintext
                        // Local notifications would need encryption, but sync only receives backend data
                        val encryptedMessage = notification.message.toByteArray(Charsets.UTF_8)

                        // Sanitize searchable content (include app name for search)
                        val searchableContent = encryptionManager.sanitizeSearchableContent(
                            content = notification.message,
                            sourceApp = notification.sourceApp,
                            appLabel = null  // App label not available from backend DTO
                        )

                        // Convert to entity
                        val entity = domainToEntity(notification, encryptedMessage, searchableContent)

                        // Create sync state entry
                        val syncState = NotificationSyncStateEntity(
                            notificationId = notification.id,
                            syncStatus = "pending",
                            retryCount = 0,
                            lastError = null,
                            lastAttemptAt = null,
                            syncedAt = null,
                            nextRetryAt = System.currentTimeMillis()
                        )

                        allEntitiesToSave.add(entity to syncState)

                    } catch (e: Exception) {
                        Timber.e(e, "Failed to prepare notification ${dto.id}")
                        FirebaseCrashlytics.getInstance().recordException(e)
                    }
                }

                // Update pagination variables
                totalFetched += pageNotifications.size
                currentOffset += pageNotifications.size

                // Check if we've fetched all available notifications
                if (pageNotifications.size < pageSize) {
                    hasMore = false
                }

                // Yield to allow UI updates and other coroutines to run
                yield()
            }

            Timber.i("Pagination complete. Total notifications fetched: $totalFetched")

            // Get local notification count BEFORE sync (for debugging)
            val localCountBefore = notificationDao.getCountByWorkspace(workspaceId)

            // Batch save all entities in a SINGLE TRANSACTION for atomic visibility
            // This ensures Flow observers see all-or-nothing, preventing empty query results
            // NOTE: Using IGNORE + UPDATE strategy to avoid FTS trigger issues
            // IGNORE inserts new notifications, UPDATE overwrites existing ones
            val savedCount = saveBatchInTransaction(allEntitiesToSave)

            // Yield to ensure coroutine context switch (allows Flow to observe changes)
            kotlinx.coroutines.yield()

            // VERIFICATION: Query database to confirm data is visible
            val verificationCount = notificationDao.getCountByWorkspace(workspaceId)
            if (verificationCount == 0 && savedCount > 0) {
                Timber.e("Data visibility issue: saved=$savedCount, verified=$verificationCount")
            }

            Timber.i("Successfully synced $savedCount notifications from backend")
            return Result.success(savedCount)

        } catch (e: Exception) {
            e.printStackTrace()
            Timber.e(e, "Failed to sync notifications from backend")
            FirebaseCrashlytics.getInstance().recordException(e)
            return Result.failure(e)
        }
    }

    /**
     * Syncs notifications from backend incrementally, emitting progress after each batch.
     * Each batch is saved to the database immediately, triggering Flow observers to update the UI.
     */
    override fun syncNotificationsIncremental(
        workspaceId: String,
        showFiltered: Boolean,
        batchSize: Int
    ): Flow<SyncProgress> = channelFlow {
        val startTime = System.currentTimeMillis()
        var totalSynced = 0
        var batchNumber = 0
        var currentOffset = 0
        var totalCount: Int? = null
        val maxSyncLimit = 10000 // Safety limit

        Timber.d("Starting incremental sync for workspace $workspaceId with batch size $batchSize")

        try {
            var hasMore = true

            while (hasMore && totalSynced < maxSyncLimit) {
                batchNumber++

                // Fetch batch from API
                val response = withContext(Dispatchers.IO) {
                    apiService.getNotifications(
                        workspaceId = workspaceId,
                        limit = batchSize,
                        offset = currentOffset,
                        showFiltered = showFiltered
                    )
                }

                // Check if response was successful
                if (!response.isSuccessful) {
                    throw Exception("API error: HTTP ${response.code()} - ${response.message()}")
                }

                val responseBody = response.body()
                    ?: throw Exception("Empty response body from notifications API")

                // Get total count from first response
                if (totalCount == null) {
                    totalCount = responseBody.total
                    Timber.d("Incremental sync: Total notifications to sync: $totalCount")
                }

                val notifications = responseBody.notifications

                if (notifications.isEmpty()) {
                    hasMore = false
                    continue
                }

                // Convert DTOs to entities
                val entitiesToSave = notifications.mapNotNull { dto ->
                    try {
                        val entity = dtoToEntity(dto, workspaceId)
                        val syncState = NotificationSyncStateEntity(
                            notificationId = entity.id,
                            syncStatus = "synced",
                            syncedAt = System.currentTimeMillis()
                        )
                        Pair(entity, syncState)
                    } catch (e: Exception) {
                        Timber.e(e, "Failed to convert notification ${dto.id}")
                        null
                    }
                }

                // Save batch immediately (triggers Flow observers)
                if (entitiesToSave.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        saveBatchInTransaction(entitiesToSave)
                    }
                    totalSynced += entitiesToSave.size

                    Timber.d("Incremental sync: Saved batch $batchNumber with ${entitiesToSave.size} notifications (total: $totalSynced)")
                }

                // Emit progress
                val isComplete = notifications.size < batchSize || totalSynced >= (totalCount ?: Int.MAX_VALUE)
                send(SyncProgress.Progress(
                    syncedCount = totalSynced,
                    totalCount = totalCount,
                    batchNumber = batchNumber,
                    isComplete = isComplete
                ))

                // Check if more pages available
                if (notifications.size < batchSize) {
                    hasMore = false
                } else {
                    currentOffset += batchSize
                }
            }

            // Emit completion
            val durationMs = System.currentTimeMillis() - startTime
            send(SyncProgress.Complete(
                totalSynced = totalSynced,
                durationMs = durationMs
            ))

            Timber.d("Incremental sync completed: $totalSynced notifications in ${durationMs}ms")

        } catch (e: Exception) {
            Timber.e(e, "Incremental sync failed after syncing $totalSynced notifications")
            send(SyncProgress.Error(
                error = e,
                syncedBeforeError = totalSynced,
                canRetry = true
            ))
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Save batch of notifications in a single transaction
     *
     * **FLOW EMISSION OPTIMIZATION**: Wraps ALL database operations in a single
     * database.withTransaction {} block to ensure ONLY ONE Flow emission after
     * all batch operations complete.
     *
     * **Problem Before**: Each DAO operation triggered separate Flow emissions:
     * - insertBatch() -> Flow emission #1
     * - updateBatch() -> Flow emission #2
     * - syncStateDao.insertAll() -> Flow emission #3
     * Result: 15-30+ Flow emissions during a single sync (3 emissions per page)
     *
     * **Solution**: Room's withTransaction {} defers invalidation until transaction
     * commits, resulting in a SINGLE Flow emission after all operations complete.
     *
     * **FTS TRIGGER FIX**: Uses two-step approach to avoid FTS trigger issues:
     * 1. First, try to insert all notifications with IGNORE strategy
     * 2. Then, update existing notifications that were ignored
     *
     * This avoids the SQL logic error caused by REPLACE strategy, which in SQLite
     * is implemented as DELETE + INSERT, triggering FTS DELETE triggers.
     * FTS contentless tables have issues with these triggers.
     *
     * The two-step strategy:
     * - If notification exists: INSERT is ignored, then UPDATE overwrites all fields
     * - If notification doesn't exist: INSERT succeeds, UPDATE is skipped
     * - All fields are guaranteed to be updated to match backend data
     * - No DELETE operations = No FTS trigger issues
     *
     * @param entities List of (NotificationEntity, NotificationSyncStateEntity) pairs
     * @return Number of successfully saved notifications
     */
    private suspend fun saveBatchInTransaction(
        entities: List<Pair<NotificationEntity, NotificationSyncStateEntity>>
    ): Int {
        if (entities.isEmpty()) {
            return 0
        }

        try {
            // Extract notification entities for batch insert
            val notificationEntities = entities.map { it.first }

            // Log filtered_out values before insert for debugging
            Timber.d("Starting batch save of ${notificationEntities.size} notifications in SINGLE transaction")
            notificationEntities.take(3)            // Stats before insert
            val filteredCountPreInsert = notificationEntities.count { it.filteredOut }

            // CRITICAL FIX: Wrap ALL operations in a SINGLE database transaction
            // This ensures Flow observers receive ONLY ONE invalidation event after
            // all inserts/updates complete, instead of 3 separate emissions.
            val (newCount, updateCount) = database.withTransaction {
                // STEP 1: Batch insert with IGNORE strategy (new notifications only)
                // This will skip existing notifications without triggering DELETE
                val insertedIds = notificationDao.insertBatch(notificationEntities)
                val inserted = insertedIds.count { it != -1L }

                // STEP 2: Update existing notifications (ignored in step 1)
                // Only update if insert returned -1 (conflict/ignored)
                val existingNotifications = notificationEntities.filterIndexed { index, _ ->
                    insertedIds[index] == -1L
                }
                if (existingNotifications.isNotEmpty()) {
                    notificationDao.updateBatch(existingNotifications)
                } else {
                }

                // STEP 3: Batch insert sync state entities
                // Extract all sync states for batch operation
                val syncStates = entities.map { it.second }

                try {
                    syncStateDao.insertAll(syncStates)
                } catch (e: Exception) {
                    Timber.e(e, "Failed to batch save sync states, falling back to individual inserts")

                    // Fallback: Insert individually if batch fails
                    entities.forEach { (_, syncState) ->
                        try {
                            syncStateDao.insert(syncState)
                        } catch (individualError: Exception) {
                            Timber.e(individualError, "Failed to save sync state: ${syncState.notificationId}")
                        }
                    }
                }

                // Return counts for logging
                Pair(inserted, existingNotifications.size)
            }
            // Transaction committed here - Flow observers receive SINGLE invalidation event

            Timber.i("Batch save completed in single transaction: ${notificationEntities.size} notifications (new=$newCount, updated=$updateCount)")

            return notificationEntities.size

        } catch (e: Exception) {
            Timber.e(e, "Failed to batch save notifications")
            FirebaseCrashlytics.getInstance().recordException(e)
            return 0
        }
    }

    /**
     * DEPRECATED: This function is no longer used.
     * Timestamp parsing is now handled by NotificationModels.kt parseIsoTimestamp()
     * which has better error handling and logging.
     *
     * Kept for reference only - remove in future cleanup.
     */
    @Deprecated("Use NotificationModels.parseIsoTimestamp() instead", ReplaceWith("NotificationModels.parseIsoTimestamp()"))
    private fun parseIsoTimestamp(isoString: String): Long {
        return try {
            java.time.Instant.parse(isoString).toEpochMilli()
        } catch (e: Exception) {
            Timber.w(e, "Failed to parse timestamp: $isoString")
            System.currentTimeMillis()
        }
    }

    /**
     * Sync pending notifications to backend
     *
     * Uses exponential backoff retry logic: 1s, 2s, 4s, 8s, 16s, 32s, 64s
     */
    override suspend fun syncPendingNotifications(): Int {
        Timber.d("Syncing pending notifications")

        var successCount = 0

        try {
            // Get pending sync states (ready for retry)
            val currentTimeMillis = System.currentTimeMillis()
            val pendingStates = syncStateDao.getPendingSync(currentTimeMillis)
            Timber.d("Found ${pendingStates.size} pending notifications to sync")

            for (state in pendingStates) {
                // Check if max retries exceeded
                if (state.retryCount >= MAX_RETRY_ATTEMPTS) {
                    Timber.w("Max retries exceeded for notification: ${state.notificationId}")
                    syncStateDao.update(state.copy(
                        syncStatus = "abandoned",
                        lastError = "Max retry attempts exceeded"
                    ))
                    continue
                }

                // Calculate backoff delay
                val backoffDelay = NotificationRetryPolicy.calculateNextRetryDelay(state.retryCount).inWholeMilliseconds
                if (state.lastAttemptAt != null) {
                    val timeSinceLastAttempt = System.currentTimeMillis() - state.lastAttemptAt
                    if (timeSinceLastAttempt < backoffDelay) {
                        Timber.d("Skipping notification (backoff): ${state.notificationId}")
                        continue
                    }
                }

                try {
                    // Get notification entity
                    val entity = notificationDao.getById(state.notificationId)
                    if (entity == null) {
                        Timber.w("Notification not found for sync: ${state.notificationId}")
                        syncStateDao.update(state.copy(
                            syncStatus = "failed",
                            lastError = "Notification not found"
                        ))
                        continue
                    }

                    // Sync to backend (API call would go here)
                    // For now, we'll mark as synced immediately
                    // TODO: Implement actual API call when backend is ready

                    val now = System.currentTimeMillis()
                    syncStateDao.update(state.copy(
                        syncStatus = "synced",
                        syncedAt = now,
                        lastAttemptAt = now,
                        lastError = null
                    ))

                    successCount++
                    Timber.i("Successfully synced notification: ${state.notificationId}")

                } catch (e: Exception) {
                    Timber.e(e, "Failed to sync notification: ${state.notificationId}")

                    val nextRetryAt = NotificationRetryPolicy.calculateNextRetryTimestamp(state.retryCount + 1)
                    syncStateDao.update(state.copy(
                        retryCount = state.retryCount + 1,
                        lastAttemptAt = System.currentTimeMillis(),
                        lastError = e.message,
                        nextRetryAt = nextRetryAt
                    ))

                    FirebaseCrashlytics.getInstance().recordException(e)
                }
            }

            Timber.i("Sync completed (success=$successCount, pending=${pendingStates.size})")

        } catch (e: Exception) {
            Timber.e(e, "Sync operation failed")
            FirebaseCrashlytics.getInstance().recordException(e)
        }

        return successCount
    }

    /**
     * Delete old notifications using LRU policy
     *
     * Never deletes unsynced notifications (data loss protection)
     */
    override suspend fun deleteOldNotifications(count: Int): Int {
        Timber.d("Deleting $count old notifications via LRU policy")

        val deletedCount = notificationDao.deleteOldNotifications(count)

        Timber.i("Deleted $deletedCount old notifications")

        return deletedCount
    }

    /**
     * Delete synced notifications older than retention period
     *
     * Default retention: 7 days (FR-045)
     */
    override suspend fun deleteOldSyncedNotifications(retentionDays: Int): Int {
        Timber.d("Deleting synced notifications older than $retentionDays days")

        val retentionThreshold = System.currentTimeMillis() - (retentionDays * 24 * 60 * 60 * 1000L)
        val deletedCount = notificationDao.deleteOldSynced(retentionThreshold)

        Timber.i("Deleted $deletedCount old synced notifications")

        return deletedCount
    }

    /**
     * Convert NotificationEntity to Notification domain model
     *
     * Decrypts message and parses all fields.
     *
     * **CRITICAL: This function MUST preserve original timestamps from database entity**
     * Do NOT replace createdAt with System.currentTimeMillis() - this causes "Just now" bug after refresh
     */
    private fun entityToDomain(entity: NotificationEntity, workspaceId: String): Notification {
        // Decrypt message or read plaintext based on source
        val message = if (entity.isFromBackend) {
            // Backend notifications stored as plaintext ByteArray
            String(entity.encryptedMessage, Charsets.UTF_8)
        } else {
            // Locally captured notifications need decryption
            try {
                encryptionManager.decrypt(workspaceId, entity.encryptedMessage)
            } catch (e: SecurityException) {
                Timber.e(e, "Failed to decrypt notification ${entity.id}")
                "Error: Could not decrypt message"
            }
        }

        // Parse forwarded channels JSON
        val forwardedChannels = parseForwardedChannels(entity.forwardedChannels)

        // TIMESTAMP VALIDATION: Verify we're preserving original timestamps from database
        val notification = Notification(
            id = entity.id,
            workspaceId = entity.workspaceId,
            message = message,
            sourceApp = entity.sourceApp,
            sourceChannel = SourceChannel.fromDbString(entity.sourceChannel),
            filteringStatus = FilteringStatus.fromDbString(entity.filteringStatus),
            filteringReason = entity.filteringReason,
            filteredOut = entity.filteredOut,
            aiProcessingStatus = AIProcessingStatus.fromDbString(entity.aiProcessingStatus),
            aiReasoning = entity.aiReasoning,
            originalMessage = entity.originalMessage,
            forwardedChannels = forwardedChannels,
            createdAt = entity.createdAt,  // PRESERVE original timestamp from database
            updatedAt = entity.updatedAt,
            deletedAt = entity.deletedAt,
            lastAccessedAt = entity.lastAccessedAt,
            retentionPeriodDays = entity.retentionPeriodDays,
            isFromBackend = entity.isFromBackend
        )

        // Log timestamp preservation for debugging
        val now = System.currentTimeMillis()
        

        return notification
    }

    /**
     * Convert Notification domain model to NotificationEntity
     *
     * **CRITICAL: This function MUST preserve original timestamps from domain model**
     * Do NOT replace createdAt with System.currentTimeMillis() - this causes "Just now" bug after refresh
     */
    private fun domainToEntity(
        notification: Notification,
        encryptedMessage: ByteArray,
        searchableContent: String
    ): NotificationEntity {
        // Serialize forwarded channels to JSON
        val forwardedChannelsJson = gson.toJson(
            notification.forwardedChannels.map { it.toDbString() }
        )

        // TIMESTAMP VALIDATION: Verify we're preserving original timestamps from domain model
        val now = System.currentTimeMillis()
        

        val entity = NotificationEntity(
            id = notification.id,
            workspaceId = notification.workspaceId,
            encryptedMessage = encryptedMessage,
            searchableContent = searchableContent,
            sourceApp = notification.sourceApp,
            sourceChannel = notification.sourceChannel.toDbString(),
            filteringStatus = notification.filteringStatus.toDbString(),
            filteringReason = notification.filteringReason,
            filteredOut = notification.filteredOut,
            aiProcessingStatus = notification.aiProcessingStatus.toDbString(),
            aiReasoning = notification.aiReasoning,
            originalMessage = notification.originalMessage,
            forwardedChannels = forwardedChannelsJson,
            createdAt = notification.createdAt,  // PRESERVE original timestamp from domain model
            updatedAt = notification.updatedAt,
            deletedAt = notification.deletedAt,
            lastAccessedAt = notification.lastAccessedAt,
            retentionPeriodDays = notification.retentionPeriodDays,
            isFromBackend = notification.isFromBackend
        )

        // Verify timestamp was preserved correctly
        

        return entity
    }

    /**
     * Convert NotificationDto to NotificationEntity
     *
     * Helper to convert API DTO directly to database entity.
     * Handles encryption and sanitization.
     */
    private fun dtoToEntity(dto: com.daylink.app.network.models.NotificationDto, workspaceId: String): NotificationEntity {
        // 1. Convert DTO to Domain (handles parsing)
        // Mark as backend notification to prevent re-encryption
        val domain = dto.toDomain().copy(
            workspaceId = workspaceId,
            isFromBackend = true
        )

        // 2. Backend notifications are already decrypted, store as plaintext
        val encryptedMessage = domain.message.toByteArray(Charsets.UTF_8)

        // 3. Sanitize searchable content (include app name for search)
        val searchableContent = encryptionManager.sanitizeSearchableContent(
            content = domain.message,
            sourceApp = domain.sourceApp,
            appLabel = null  // App label not available from backend DTO
        )

        // 4. Convert to Entity
        return domainToEntity(domain, encryptedMessage, searchableContent)
    }

    /**
     * Parse forwarded channels JSON array
     */
    private fun parseForwardedChannels(json: String): List<ForwardingChannel> {
        return try {
            val type = object : TypeToken<List<String>>() {}.type
            val channelStrings: List<String> = gson.fromJson(json, type)
            channelStrings.map { ForwardingChannel.fromDbString(it) }
        } catch (e: Exception) {
            Timber.e(e, "Failed to parse forwarded channels JSON: $json")
            emptyList()
        }
    }

    /**
     * Sanitize FTS5 query to prevent injection
     *
     * Removes special FTS5 characters and limits length.
     */
    private fun sanitizeFtsQuery(query: String): String {
        // Remove special FTS5 characters except spaces and quotes
        var sanitized = query.replace(Regex("[^a-zA-Z0-9\\s\"]"), " ")

        // Collapse multiple spaces
        sanitized = sanitized.replace(Regex("\\s+"), " ").trim()

        // Limit length to 1000 characters
        if (sanitized.length > 1000) {
            sanitized = sanitized.substring(0, 1000)
        }

        return sanitized
    }

    /**
     * Process notification with AI agent (T094-T097)
     *
     * **Feature**: Phase 7 - User Story 5: Enable AI Notification Agent
     *
     * Sends notification to backend AI for refactoring with custom system prompt.
     * Handles success, timeout, and error cases gracefully.
     */
    override suspend fun processAI(
        notification: Notification,
        workspaceId: String,
        systemPrompt: String,
        timeoutMs: Long
    ): Result<Notification> {
        Timber.d("Processing notification with AI (id=${notification.id}, promptLength=${systemPrompt.length})")

        try {
            // T094: Validate system prompt
            if (systemPrompt.isBlank()) {
                val error = "System prompt cannot be empty"
                Timber.e(error)
                return Result.failure(IllegalArgumentException(error))
            }

            if (systemPrompt.length > 2000) {
                val error = "System prompt exceeds max length of 2000 characters (actual: ${systemPrompt.length})"
                Timber.e(error)
                return Result.failure(IllegalArgumentException(error))
            }

            // Skip if already processed
            if (notification.aiProcessingStatus == com.daylink.app.domain.models.AIProcessingStatus.PROCESSED) {
                Timber.d("Notification already processed, skipping: ${notification.id}")
                return Result.success(notification)
            }

            // T094: Call backend API with timeout
            val result = try {
                kotlinx.coroutines.withTimeout(timeoutMs) {
                    apiService.processAI(
                        notification.id,
                        com.daylink.app.network.models.AIProcessRequest(systemPrompt)
                    )
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                // T096: Handle timeout
                Timber.w("AI processing timed out after ${timeoutMs}ms for notification: ${notification.id}")

                val timeoutNotification = notification.copy(
                    aiProcessingStatus = com.daylink.app.domain.models.AIProcessingStatus.TIMEOUT,
                    originalMessage = notification.originalMessage ?: notification.message,
                    updatedAt = System.currentTimeMillis()
                )

                // Update in database
                updateNotification(timeoutNotification, workspaceId)

                FirebaseCrashlytics.getInstance().recordException(e)
                return Result.failure(e)
            }

            // T097: Handle API errors
            if (!result.isSuccessful || result.body() == null) {
                val errorMessage = "AI processing failed: HTTP ${result.code()} - ${result.message()}"
                Timber.e(errorMessage)

                val errorNotification = notification.copy(
                    aiProcessingStatus = com.daylink.app.domain.models.AIProcessingStatus.ERROR,
                    originalMessage = notification.originalMessage ?: notification.message,
                    updatedAt = System.currentTimeMillis()
                )

                // Update in database
                updateNotification(errorNotification, workspaceId)

                return Result.failure(Exception(errorMessage))
            }

            // T095: Handle successful AI processing response
            val response = result.body()!!
            Timber.i("AI processing successful for notification: ${notification.id}")

            val processedNotification = notification.copy(
                message = response.refactoredMessage,
                originalMessage = notification.originalMessage ?: notification.message, // Preserve original
                aiReasoning = response.aiReasoning,
                aiProcessingStatus = com.daylink.app.domain.models.AIProcessingStatus.PROCESSED,
                updatedAt = System.currentTimeMillis()
            )

            // Update in database
            updateNotification(processedNotification, workspaceId)

            Timber.i("Notification AI processing complete: ${notification.id}")
            return Result.success(processedNotification)

        } catch (e: Exception) {
            // T097: Handle unexpected errors
            Timber.e(e, "Unexpected error during AI processing for notification: ${notification.id}")

            val errorNotification = notification.copy(
                aiProcessingStatus = com.daylink.app.domain.models.AIProcessingStatus.ERROR,
                originalMessage = notification.originalMessage ?: notification.message,
                updatedAt = System.currentTimeMillis()
            )

            // Update in database
            updateNotification(errorNotification, workspaceId)

            FirebaseCrashlytics.getInstance().recordException(e)
            return Result.failure(e)
        }
    }

    /**
     * Retry AI processing for notification (T099)
     *
     * Fetches notification, gets AI agent settings, then retries processAI.
     */
    override suspend fun retryAIProcessing(notificationId: String, workspaceId: String): Result<Notification> {
        Timber.d("Retrying AI processing for notification $notificationId in workspace $workspaceId")

        try {
            // Get notification
            val notification = getNotificationById(notificationId, workspaceId)
            if (notification == null) {
                val error = "Notification not found: $notificationId"
                Timber.e(error)
                return Result.failure(IllegalArgumentException(error))
            }

            // Check if retry is allowed
            if (!notification.aiProcessingStatus.canRetry()) {
                val error = "Cannot retry AI processing: Status is ${notification.aiProcessingStatus}"
                Timber.e(error)
                return Result.failure(IllegalStateException(error))
            }

            // Get AI agent settings for workspace
            val aiSettings = workspaceSettingsRepository.getAIAgentSettings(workspaceId)
                ?: com.daylink.app.domain.models.AIAgentSettings.default(workspaceId)

            if (!aiSettings.aiAgentEnabled) {
                val error = "AI agent is disabled for workspace $workspaceId"
                Timber.e(error)
                return Result.failure(IllegalStateException(error))
            }

            if (!aiSettings.isSystemPromptValid) {
                val error = "Invalid system prompt: ${aiSettings.systemPrompt}"
                Timber.e(error)
                return Result.failure(IllegalArgumentException(error))
            }

            // Reset AI processing status to NOT_PROCESSED before retry
            val resetNotification = notification.copy(
                aiProcessingStatus = com.daylink.app.domain.models.AIProcessingStatus.NOT_PROCESSED,
                updatedAt = System.currentTimeMillis()
            )

            updateNotification(resetNotification, workspaceId)

            // Retry AI processing
            Timber.i("Retrying AI processing with system prompt (length=${aiSettings.systemPrompt.length})")
            return processAI(resetNotification, workspaceId, aiSettings.systemPrompt)

        } catch (e: Exception) {
            Timber.e(e, "Failed to retry AI processing for notification $notificationId")
            FirebaseCrashlytics.getInstance().recordException(e)
            return Result.failure(e)
        }
    }

    /**
     * Fetch notifications from backend API and save to local database
     *
     * Fetches paginated notifications from backend (already decrypted by backend),
     * converts to domain models, and saves to local encrypted database.
     *
     * **IMPORTANT**: This function is deprecated. Use syncNotificationsFromBackend() instead.
     * This function uses individual REPLACE inserts which can delete local-only notifications.
     * syncNotificationsFromBackend() uses batch IGNORE inserts which preserve local data.
     */
    @Deprecated("Use syncNotificationsFromBackend() instead - this uses REPLACE and can delete local-only notifications")
    override suspend fun fetchNotificationsFromBackend(workspaceId: String, showFiltered: Boolean): Result<Int> {
        Timber.w("fetchNotificationsFromBackend is deprecated - calling syncNotificationsFromBackend instead")
        // Delegate to the safer batch sync implementation with showFiltered parameter
        return syncNotificationsFromBackend(workspaceId, showFiltered)
    }

    /**
     * Get available source apps for filter creation
     *
     * Fetches distinct source apps from multiple sources for dropdown display.
     *
     * **Sources** (in priority order):
     * 1. Backend API: Installed apps synced from device (installedAppsApi.getUniqueApps)
     * 2. Local notifications database: Apps from captured notifications (getDistinctSourceApps)
     * 3. Legacy: Previously also checked notification_filters table (removed in migration 36-37)
     *
     * **Format Handling**:
     * - Enhanced format: "AppLabel|com.package.name" → ("AppLabel", "com.package.name")
     * - Legacy format: "com.package.name" → ("Packagename", "com.package.name")
     *
     * **Deduplication**: Combines apps by package name (prevents duplicates)
     *
     * **Ordering**: Alphabetical by friendly name
     *
     * **Fallback**: If API call fails, falls back to local notification data only
     */
    override suspend fun getAvailableSourceApps(workspaceId: String): List<Pair<String, String>> {
        Timber.d("Getting available source apps for workspace $workspaceId (from API + local)")

        try {
            // Source 1: Try to fetch from backend API first
            val appsFromApi = try {
                Timber.d("Fetching installed apps from backend API")
                val response = installedAppsApi.getUniqueApps(workspaceId, search = null)

                if (response.isSuccessful && response.body() != null) {
                    val uniqueApps = response.body()!!.apps
                    Timber.d("Successfully fetched ${uniqueApps.size} apps from API")

                    uniqueApps.mapNotNull { app ->
                        val friendlyName = app.appName
                        val packageName = app.appPackageName

                        if (friendlyName.isNotBlank() && packageName.isNotBlank()) {
                            Pair(friendlyName, packageName)
                        } else {
                            Timber.w("Skipping API app with empty name/package: $app")
                            null
                        }
                    }
                } else {
                    Timber.w("API call failed: HTTP ${response.code()}")
                    emptyList()
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to fetch apps from API, falling back to local data")
                FirebaseCrashlytics.getInstance().recordException(e)
                emptyList()
            }

            Timber.d("Found ${appsFromApi.size} apps from backend API")

            // Source 2: Apps from local notifications database
            val distinctApps = notificationDao.getDistinctSourceApps(workspaceId)

            val appsFromNotifications = distinctApps.mapNotNull { sourceApp ->
                val friendlyName = com.daylink.app.utils.AppNameParser.getFriendlyName(sourceApp)
                val packageName = com.daylink.app.utils.AppNameParser.getPackageName(sourceApp)

                if (friendlyName != null && packageName != null) {
                    Pair(friendlyName, packageName)
                } else {
                    null
                }
            }

            Timber.d("Found ${appsFromNotifications.size} apps from local notifications database")

            // Source 3: Legacy filters (removed in migration 36-37, keeping for compatibility)
            val appsFromFilters = emptyList<Pair<String, String>>()

            Timber.d("Legacy app filters: 0 (feature removed in migration 36-37)")

            // Combine and deduplicate by package name
            // Priority: API > Notifications > Filters
            val combinedAppsMap = mutableMapOf<String, String>()

            // Add from filters first (lowest priority)
            appsFromFilters            // Add from notifications (medium priority, overwrites filters)
            appsFromNotifications            // Add from API (highest priority, overwrites everything)
            appsFromApi            // Convert map back to list of pairs and sort alphabetically by friendly name
            val result = combinedAppsMap.map { (packageName, friendlyName) ->
                Pair(friendlyName, packageName)
            }.sortedBy { it.first }

            Timber.d("Combined and deduplicated: ${result.size} total apps (${appsFromApi.size} from API, ${appsFromNotifications.size} from notifications, ${appsFromFilters.size} from filters)")

            return result

        } catch (e: Exception) {
            Timber.e(e, "Failed to get available source apps")
            FirebaseCrashlytics.getInstance().recordException(e)
            return emptyList()
        }
    }

    /**
     * Resend notification (for debugging purposes)
     *
     * Calls backend API to resend an existing notification, then saves it to local database
     * and triggers a sync to refresh the notification list.
     *
     * **Fix**: Added local database save and sync trigger to ensure resent notification
     * appears in Android app notification list (not just backend/frontend).
     */
    override suspend fun resendNotification(workspaceId: String, notificationId: String): Result<Notification> {
        Timber.d("Resending notification (workspace=$workspaceId, id=$notificationId)")

        return try {
            // Call backend API to resend notification
            val response = apiService.resendNotification(workspaceId, notificationId)

            if (response.isSuccessful) {
                val responseBody = response.body()
                if (responseBody != null) {
                    // Convert response to domain model
                    // Mark as backend notification since it comes from API
                    val notification = responseBody.toDomain().copy(
                        workspaceId = workspaceId,
                        isFromBackend = true
                    )

                    Timber.i("Notification resent successfully: ${notification.id}")

                    // FIX: Save the resent notification to local database
                    // This ensures it appears in the Android app notification list
                    try {
                        Timber.d("Saving resent notification to local database: ${notification.id}")
                        saveNotification(notification, workspaceId)
                        Timber.d("Resent notification saved locally")
                    } catch (saveError: Exception) {
                        Timber.e(saveError, "Failed to save resent notification locally, but resend succeeded on backend")
                        FirebaseCrashlytics.getInstance().recordException(saveError)
                        // Don't fail the operation - notification exists on backend
                    }

                    // FIX: Trigger a sync to ensure UI reflects the new notification
                    // This handles race conditions where FCM push arrives before local save completes
                    try {
                        Timber.d("Triggering sync after resend to refresh notification list")
                        // Use syncNotificationsFromBackend with current filter state
                        // Note: ViewModel should call this, but we trigger it here as a safety measure
                        val syncResult = syncNotificationsFromBackend(workspaceId, showFiltered = true)
                        if (syncResult.isSuccess) {
                            Timber.d("Post-resend sync completed successfully")
                        } else {
                            Timber.w("Post-resend sync failed: ${syncResult.exceptionOrNull()?.message}")
                        }
                    } catch (syncError: Exception) {
                        Timber.e(syncError, "Failed to sync after resend, but notification exists locally")
                        FirebaseCrashlytics.getInstance().recordException(syncError)
                        // Don't fail the operation - notification was saved locally
                    }

                    Result.success(notification)
                } else {
                    val error = "Empty response body from resend API"
                    Timber.e(error)
                    Result.failure(Exception(error))
                }
            } else {
                val error = "Failed to resend notification: ${response.code()} ${response.message()}"
                Timber.e(error)
                Result.failure(Exception(error))
            }
        } catch (e: Exception) {
            Timber.e(e, "Exception while resending notification")
            FirebaseCrashlytics.getInstance().recordException(e)
            Result.failure(e)
        }
    }

    /**
     * Delete all notifications for workspace
     *
     * Calls backend API to delete all notifications, then clears local database on success.
     * Follows the same pattern as deleteNotification (backend-first, then local sync).
     */
    override suspend fun deleteAllNotifications(workspaceId: String): Result<Int> {
        Timber.d("Deleting all notifications (workspace=$workspaceId)")

        return try {
            // Call backend API to delete all notifications
            val response = apiService.deleteAllNotifications(workspaceId)

            if (response.isSuccessful) {
                val responseBody = response.body()
                if (responseBody != null) {
                    val deletedCount = responseBody.deletedCount
                    Timber.i("Backend deleted $deletedCount notifications successfully")

                    // Clear local database on success
                    try {
                        val timestamp = System.currentTimeMillis()
                        val localDeletedCount = notificationDao.deleteAllByWorkspace(workspaceId, timestamp)
                        Timber.d("Local database cleared: $localDeletedCount notifications marked as deleted")
                    } catch (dbError: Exception) {
                        Timber.e(dbError, "Failed to clear local database after backend delete, but backend deletion succeeded")
                        FirebaseCrashlytics.getInstance().recordException(dbError)
                        // Don't fail the operation - backend deletion was successful
                    }

                    Result.success(deletedCount)
                } else {
                    val error = "Empty response body from delete all API"
                    Timber.e(error)
                    Result.failure(Exception(error))
                }
            } else {
                val error = "Failed to delete all notifications: ${response.code()} ${response.message()}"
                Timber.e(error)
                Result.failure(Exception(error))
            }
        } catch (e: Exception) {
            Timber.e(e, "Exception while deleting all notifications")
            FirebaseCrashlytics.getInstance().recordException(e)
            Result.failure(e)
        }
    }
}
