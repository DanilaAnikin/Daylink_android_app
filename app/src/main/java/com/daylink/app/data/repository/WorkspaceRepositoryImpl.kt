/**
 * WorkspaceRepositoryImpl.kt - Concrete implementation of offline-first workspace repository
 *
 * Part of Phase 5: User Story 3 (Feature 018-fix-android-app) implementing personal workspace
 * auto-creation and multi-workspace management. This class coordinates between local Room database,
 * remote REST API, and offline queue (outbox) for resilient workspace operations.
 *
 * Architecture Layer: Data Layer - Repository Pattern Implementation
 * Dependencies:
 * - Room Database (WorkspaceDao, WorkspaceMembershipDao, OutboxDao)
 * - Retrofit API (WorkspaceApiService)
 * - AuthRepository for user authentication context
 * - NetworkMonitor for connectivity awareness
 * - Hilt for dependency injection
 *
 * Key Features:
 * - Personal workspace detection and sync (FR-016a through FR-016d)
 * - Multi-workspace management with role-based permissions
 * - Offline-first with outbox pattern for mutations
 * - Server-wins conflict resolution on sync operations
 *
 * @since 2025-10-16
 * @see WorkspaceRepository for interface contract
 * @see com.daylink.app.data.local.dao.WorkspaceDao
 * @see com.daylink.app.network.WorkspaceApiService
 */
package com.daylink.app.data.repository

import android.content.Context
import android.util.Log
import com.daylink.app.data.local.dao.OutboxDao
import com.daylink.app.data.local.dao.WorkspaceDao
import com.daylink.app.data.local.dao.WorkspaceMembershipDao
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.data.local.entities.WorkspaceMembershipEntity
import com.daylink.app.data.local.enums.EntityType
import com.daylink.app.data.local.enums.Operation
import com.daylink.app.data.local.entities.OutboxItem
import com.daylink.app.data.local.enums.OutboxStatus
import com.daylink.app.network.WorkspaceApiService
import com.daylink.app.network.models.*
import com.daylink.app.repository.AuthRepository
import com.daylink.app.settings.AppSettings
import com.daylink.app.util.ApiResult
import com.daylink.app.util.NetworkMonitor
import com.daylink.app.util.safeApiCall
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import javax.inject.Inject

/**
 * Repository implementation for offline-first workspace operations.
 *
 * This implementation provides resilient workspace management with the following patterns:
 *
 * **Offline-First Architecture**:
 * - Query operations read from Room database (always available offline)
 * - Mutation operations attempt API call, queue to outbox on failure
 * - Outbox operations retry automatically when network returns
 * - Server-wins conflict resolution on sync operations
 *
 * **Personal Workspace Detection Flow** (FR-016a through FR-016d):
 * 1. Fetch all workspaces from API on app launch
 * 2. Filter workspaces to find where owner_id == current_user.id
 * 3. Insert personal workspace to Room database
 * 4. Create WorkspaceMembership with role="owner"
 * 5. Return workspace for setting as active context
 *
 * **Thread Safety**: All operations use coroutine-safe Room and Retrofit calls.
 * Flow emissions occur on the database query dispatcher.
 *
 * **Usage Example**:
 * ```kotlin
 * val repository = WorkspaceRepositoryImpl(...)
 *
 * // Sync personal workspace on app launch
 * val result = repository.syncPersonalWorkspace()
 * when (result) {
 *     is ApiResult.Success -> setActiveWorkspace(result.data.id)
 *     is ApiResult.Error -> showError(result.message)
 *     is ApiResult.NetworkError -> showOfflineMode()
 * }
 *
 * // Reactive workspace queries
 * repository.observeWorkspaces().collect { workspaces ->
 *     updateUI(workspaces)
 * }
 * ```
 *
 * @property workspaceDao Room DAO for local workspace persistence
 * @property membershipDao Room DAO for workspace membership persistence
 * @property outboxDao Room DAO for offline operation queueing
 * @property workspaceApi Retrofit API service for remote workspace operations
 * @property authRepository Authentication repository for user context
 * @property networkMonitor Service for real-time network connectivity monitoring
 * @constructor Creates repository with injected dependencies via Hilt
 */
class WorkspaceRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workspaceDao: WorkspaceDao,
    private val membershipDao: WorkspaceMembershipDao,
    private val outboxDao: OutboxDao,
    private val workspaceApi: WorkspaceApiService,
    private val authRepository: AuthRepository,
    private val networkMonitor: NetworkMonitor
) : WorkspaceRepository {

    companion object {
        private const val TAG = "WorkspaceRepository"
        private const val CACHE_TTL_MINUTES = 5 // T071: 5-minute cache TTL
        private const val CACHE_TTL_MS = CACHE_TTL_MINUTES * 60 * 1000L

        /**
         * Convert ISO 8601 timestamp string to Unix timestamp (milliseconds)
         */
        private fun parseTimestamp(isoString: String): Long {
            return try {
                Instant.parse(isoString).toEpochMilli()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to parse timestamp: $isoString", e)
                System.currentTimeMillis() // Fallback to current time
            }
        }
    }

    /**
     * Last fetched timestamp for workspace list cache (T071).
     * Tracks when workspace list was last fetched from API for cache TTL validation.
     */
    private var lastFetchedAt: Long = 0L

    // ============================================================================
    // Query Operations (Offline-First)
    // ============================================================================

    /**
     * Get all workspaces for the authenticated user with reactive updates.
     *
     * Reads from Room database - always available offline.
     */
    override fun observeWorkspaces(): Flow<List<WorkspaceEntity>> {
        return workspaceDao.observeWorkspaces()
    }

    /**
     * Get active (non-archived) workspaces with reactive updates.
     */
    override fun observeActiveWorkspaces(): Flow<List<WorkspaceEntity>> {
        return workspaceDao.observeActiveWorkspaces()
    }

    /**
     * Get a single workspace by ID with reactive updates.
     */
    override fun getWorkspaceByIdFlow(workspaceId: String): Flow<WorkspaceEntity?> {
        return workspaceDao.getByIdFlow(workspaceId)
    }

    /**
     * Get a single workspace by ID as suspend function (one-time fetch).
     */
    override suspend fun getWorkspaceById(workspaceId: String): WorkspaceEntity? {
        return workspaceDao.getById(workspaceId)
    }

    /**
     * Get personal workspace for authenticated user (FR-016b).
     * Finds workspace where workspace.owner_id == user.id.
     */
    override suspend fun getPersonalWorkspace(userId: String): WorkspaceEntity? {
        return workspaceDao.getPersonalWorkspace(userId)
    }

    /**
     * Check if workspace exists in local database (FR-054).
     */
    override suspend fun workspaceExists(workspaceId: String): Boolean {
        return workspaceDao.exists(workspaceId)
    }

    /**
     * Get user's role in specific workspace (FR-012).
     */
    override suspend fun getUserRole(workspaceId: String, userId: String): String? {
        return membershipDao.getUserRole(workspaceId, userId)
    }

    /**
     * Get user's role as Flow (reactive updates).
     */
    override fun getUserRoleFlow(workspaceId: String, userId: String): Flow<String?> {
        return membershipDao.getUserRoleFlow(workspaceId, userId)
    }

    /**
     * Check if user can edit in workspace (owner, admin, or editor roles).
     */
    override suspend fun canEdit(workspaceId: String, userId: String): Boolean {
        return membershipDao.canEdit(workspaceId, userId)
    }

    // ============================================================================
    // Sync Operations (Personal Workspace Auto-Creation)
    // ============================================================================

    /**
     * Synchronize personal workspace from server on app launch (FR-016a through FR-016d).
     *
     * **Implementation Flow**:
     * 1. Check network availability (return NetworkError if offline)
     * 2. Get current authenticated user from AuthRepository
     * 3. Fetch all workspaces from server via GET /api/v1/workspaces (FR-016a)
     * 4. Find workspace where workspace.owner_id == user.id (FR-016b)
     * 5. If personal workspace not found, log error to Crashlytics and return Error
     * 6. Convert WorkspaceDto to WorkspaceEntity and insert to Room (FR-016c)
     * 7. Check if membership already exists to avoid duplicate constraint errors
     * 8. Create WorkspaceMembershipEntity with role="owner" and insert to Room (FR-016c)
     * 9. Return personal workspace for setting as active (FR-016d)
     *
     * **Error Handling**:
     * - Offline: Returns NetworkError immediately
     * - No authenticated user: Returns Error with message
     * - No personal workspace found: Logs to Crashlytics, returns Error
     * - API errors: Returns Error with server message
     *
     * **Why This Matters**:
     * This method is critical for first-time app launch after registration. The backend
     * automatically creates a personal workspace during user registration, and this method
     * detects and syncs it to the local database.
     *
     * @return ApiResult.Success with WorkspaceEntity, or Error/NetworkError
     */
    override suspend fun syncPersonalWorkspace(): ApiResult<WorkspaceEntity> {
        // Check network availability first (offline-first pattern)
        if (!networkMonitor.isOnline) {
            Log.d(TAG, "Cannot sync personal workspace: offline")
            return ApiResult.NetworkError
        }

        try {
            // Get current authenticated user
            Log.d(TAG, "Getting current user for personal workspace sync")
            val userResult = authRepository.getCurrentUser()
            if (userResult.isFailure) {
                val errorMsg = "Failed to get current user: ${userResult.exceptionOrNull()?.message}"
                Log.e(TAG, errorMsg)
                return ApiResult.Error(-1, errorMsg)
            }

            val currentUser = userResult.getOrNull()
            if (currentUser == null) {
                val errorMsg = "No authenticated user found"
                Log.e(TAG, errorMsg)
                return ApiResult.Error(-1, errorMsg)
            }

            Log.d(TAG, "Current user: ${currentUser.email}, ID: ${currentUser.id}")

            // Fetch all workspaces from server (FR-016a)
            Log.d(TAG, "Fetching all workspaces from server")
            val workspacesResult = safeApiCall { workspaceApi.getWorkspaces() }

            when (workspacesResult) {
                is ApiResult.Success -> {
                    val workspaces = workspacesResult.data.workspaces
                    Log.d(TAG, "Fetched ${workspaces.size} workspaces from server")

                    // Find personal workspace where owner_id == user.id (FR-016b)
                    // First, try to find an owned workspace (personal workspace)
                    val ownedWorkspace = workspaces.find { workspace ->
                        workspace.ownerId == currentUser.id.toString()
                    }

                    // If no owned workspace, use the first workspace the user is a member of
                    val personalWorkspaceDto = ownedWorkspace ?: workspaces.firstOrNull()

                    if (personalWorkspaceDto == null) {
                        val errorMsg = "No workspaces found for user ${currentUser.id}"
                        Log.e(TAG, errorMsg)
                        // TODO: Log to Crashlytics when integrated
                        return ApiResult.Error(-1, errorMsg)
                    }

                    // Log which type of workspace was found
                    if (ownedWorkspace != null) {
                        Log.d(TAG, "Found owned workspace: ${personalWorkspaceDto.name} (ID: ${personalWorkspaceDto.id})")
                    } else {
                        Log.d(TAG, "Using member workspace as personal: ${personalWorkspaceDto.name} (ID: ${personalWorkspaceDto.id})")
                    }

                    // Convert DTO to Entity and insert to Room (FR-016c)
                    val workspaceEntity = WorkspaceEntity(
                        id = personalWorkspaceDto.id,
                        name = personalWorkspaceDto.name,
                        storageQuotaGb = personalWorkspaceDto.storageQuotaGb,
                        ownerId = personalWorkspaceDto.ownerId,
                        createdAt = parseTimestamp(personalWorkspaceDto.createdAt),
                        isArchived = personalWorkspaceDto.isArchived,
                        isPersonal = personalWorkspaceDto.isPersonal
                    )

                    // Insert workspace (REPLACE strategy handles existing workspaces)
                    workspaceDao.insert(workspaceEntity)
                    Log.d(TAG, "Inserted personal workspace to Room database")

                    // Create WorkspaceMembership with role="owner" (FR-016c)
                    // Check if membership already exists to avoid duplicate errors
                    val existingMembership = membershipDao.getMembershipByWorkspaceAndUser(
                        workspaceId = personalWorkspaceDto.id,
                        userId = currentUser.id.toString()
                    )

                    if (existingMembership == null) {
                        val membershipEntity = WorkspaceMembershipEntity(
                            workspaceId = personalWorkspaceDto.id,
                            userId = currentUser.id.toString(),
                            role = "owner",
                            joinedAt = System.currentTimeMillis()
                        )
                        membershipDao.insert(membershipEntity)
                        Log.d(TAG, "Created workspace membership with role=owner")
                    } else {
                        Log.d(TAG, "Workspace membership already exists, skipping creation")
                    }

                    // Cache personal workspace ID for notification system (Feature 033)
                    // This enables NotificationListenerService to save notifications with correct workspace_id
                    com.daylink.app.services.NotificationListenerService.cachePersonalWorkspaceId(
                        context = context,
                        workspaceId = personalWorkspaceDto.id
                    )
                    Log.d(TAG, "Cached personal workspace ID for notification system: ${personalWorkspaceDto.id}")

                    // Return personal workspace for setting as active (FR-016d)
                    return ApiResult.Success(workspaceEntity)
                }

                is ApiResult.Error -> {
                    Log.e(TAG, "API error syncing workspaces: ${workspacesResult.message}")
                    return workspacesResult
                }

                is ApiResult.NetworkError -> {
                    Log.e(TAG, "Network error syncing workspaces")
                    return ApiResult.NetworkError
                }
            }
        } catch (e: Exception) {
            val errorMsg = "Exception during personal workspace sync: ${e.message}"
            Log.e(TAG, errorMsg, e)
            // TODO: Log to Crashlytics when integrated
            return ApiResult.Error(-1, errorMsg)
        }
    }

    /**
     * Synchronize all workspaces from server.
     * Pulls latest workspace data and updates Room cache.
     *
     * **Conflict Resolution**: Server data always overwrites local cache.
     * **Cache TTL** (T071): Updates lastFetchedAt timestamp on successful sync.
     */
    override suspend fun syncWorkspaces(): ApiResult<Unit> {
        if (!networkMonitor.isOnline) {
            Log.d(TAG, "Cannot sync workspaces: offline")
            return ApiResult.NetworkError
        }

        Log.d("DAYLINK_DEBUG", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.d("DAYLINK_DEBUG", "📡 WorkspaceRepository.syncWorkspaces() CALLED")
        Log.d("DAYLINK_DEBUG", "Network online: ${networkMonitor.isOnline}")

        // Log server configuration before API call
        val serverUrl = AppSettings.getServerUrl(context)
        Log.d("DAYLINK_DEBUG", "Server URL from AppSettings: $serverUrl")

        return when (val result = safeApiCall { workspaceApi.getWorkspaces() }) {
            is ApiResult.Success -> {
                val workspaces = result.data.workspaces
                Log.d(TAG, "Synced ${workspaces.size} workspaces from server")
                Log.d("DAYLINK_DEBUG", "✅ API RESPONSE SUCCESS - Received ${workspaces.size} workspaces")
                workspaces.forEachIndexed { index, ws ->
                    Log.d("DAYLINK_DEBUG", "  Workspace $index: ID=${ws.id}, Name='${ws.name}', Owner=${ws.ownerId}, IsPersonal=${ws.isPersonal}")
                }

                // T071: Update lastFetchedAt timestamp for cache TTL
                val now = System.currentTimeMillis()
                lastFetchedAt = now

                // Convert DTOs to entities and insert to Room (server-wins)
                val entities = workspaces.map { dto ->
                    WorkspaceEntity(
                        id = dto.id,
                        name = dto.name,
                        storageQuotaGb = dto.storageQuotaGb,
                        ownerId = dto.ownerId,
                        createdAt = parseTimestamp(dto.createdAt),
                        isArchived = dto.isArchived,
                        isPersonal = dto.isPersonal,
                        lastFetchedAt = now // T071: Set cache timestamp
                    )
                }
                workspaceDao.insertAll(entities)

                // Cache personal workspace ID for notification system (Feature 033)
                // Find and cache personal workspace if user is authenticated
                try {
                    val userResult = authRepository.getCurrentUser()
                    val currentUser = userResult.getOrNull()
                    if (currentUser != null) {
                        // First, try to find an owned workspace (personal workspace)
                        val personalWorkspace = workspaces.find { workspace ->
                            workspace.ownerId == currentUser.id.toString()
                        }

                        // If no owned workspace, use the first workspace the user is a member of
                        val workspaceToCache = personalWorkspace ?: workspaces.firstOrNull()

                        if (workspaceToCache != null) {
                            com.daylink.app.services.NotificationListenerService.cachePersonalWorkspaceId(
                                context = context,
                                workspaceId = workspaceToCache.id
                            )

                            // Log which type of workspace was cached
                            if (personalWorkspace != null) {
                                Log.d(TAG, "Cached owned workspace ID during sync: ${workspaceToCache.id}")
                            } else {
                                Log.d(TAG, "Cached member workspace ID during sync (no owned workspace found): ${workspaceToCache.id}")
                            }
                        } else {
                            Log.w(TAG, "No workspaces found to cache for user ${currentUser.id}")
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to cache personal workspace ID during sync: ${e.message}")
                    // Don't fail the sync operation if caching fails
                }

                Log.d("DAYLINK_DEBUG", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                ApiResult.Success(Unit)
            }
            is ApiResult.Error -> {
                Log.e(TAG, "API error syncing workspaces: ${result.message}")
                Log.e("DAYLINK_DEBUG", "❌ API ERROR - Code: ${result.code}, Message: ${result.message}")
                Log.d("DAYLINK_DEBUG", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                result
            }
            is ApiResult.NetworkError -> {
                Log.e(TAG, "Network error syncing workspaces")
                Log.e("DAYLINK_DEBUG", "❌ NETWORK ERROR during workspace sync")
                Log.d("DAYLINK_DEBUG", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                ApiResult.NetworkError
            }
        }
    }

    /**
     * Check if workspace cache is valid (<5 minutes old) - T071.
     *
     * **Logic**:
     * - If lastFetchedAt is 0 (never fetched), cache is invalid
     * - If cache age >= 5 minutes, cache is stale
     * - Otherwise, cache is fresh
     *
     * @return true if cache is fresh (<5 minutes), false if stale or never fetched
     */
    private fun isCacheValid(): Boolean {
        if (lastFetchedAt == 0L) {
            Log.d(TAG, "Cache invalid: never fetched")
            return false
        }

        val now = System.currentTimeMillis()
        val cacheAge = now - lastFetchedAt

        val isValid = cacheAge < CACHE_TTL_MS
        if (isValid) {
            Log.d(TAG, "Cache valid: age ${cacheAge}ms < ${CACHE_TTL_MS}ms")
        } else {
            Log.d(TAG, "Cache stale: age ${cacheAge}ms >= ${CACHE_TTL_MS}ms")
        }

        return isValid
    }

    /**
     * Invalidate workspace cache (T073).
     *
     * Called on:
     * - Workspace switch (force refresh to ensure data isolation)
     * - Manual refresh (pull-to-refresh)
     *
     * Next call to observeWorkspaces() or syncWorkspaces() will fetch from API.
     */
    fun invalidateCache() {
        Log.d(TAG, "Cache invalidated")
        lastFetchedAt = 0L
    }

    // ============================================================================
    // Mutation Operations (Offline-First with Outbox Pattern)
    // ============================================================================

    /**
     * Create new workspace with members (T045: Optimistic Insert Pattern).
     *
     * **Implementation Flow**:
     * 1. Create temporary WorkspaceEntity with generated UUID
     * 2. Insert to Room database immediately (optimistic insert)
     * 3. Create OutboxItem with operation=CREATE, entityType=WORKSPACE
     * 4. Attempt API call
     * 5. On success: Delete OutboxItem, return Success
     * 6. On failure: Leave OutboxItem for background retry, return entity with "syncing" state
     *
     * **Acceptance Criteria** (T045):
     * - Workspace appears in list with "Syncing..." badge immediately
     * - On API success: OutboxItem deleted, badge changes to "Synced" for 3s
     * - On API failure after 3 retries: PersistentToast shown with Retry/Dismiss
     *
     * @return ApiResult.Success with entity (may be temporary ID if offline)
     */
    override suspend fun createWorkspace(
        name: String,
        memberIds: List<String>?
    ): ApiResult<WorkspaceEntity> {
        // 1. Get current user for ownerId
        val userResult = authRepository.getCurrentUser()
        val currentUser = userResult.getOrNull()
        val userId = currentUser?.id?.toString() ?: "unknown"

        // 2. Create temporary workspace entity with generated UUID
        val tempId = java.util.UUID.randomUUID().toString()
        val tempEntity = WorkspaceEntity(
            id = tempId,
            name = name,
            storageQuotaGb = 100.0, // Default quota (Double type)
            ownerId = userId,
            createdAt = System.currentTimeMillis(),
            isArchived = false
        )

        // 3. Insert to Room database immediately (optimistic insert - T045)
        workspaceDao.insert(tempEntity)
        Log.d(TAG, "Optimistically inserted workspace: $name (ID: $tempId)")

        // 4. Create outbox item for background sync
        val request = CreateOrgWorkspaceRequest(name, memberIds)
        val outboxItem = OutboxItem(
            entityType = EntityType.WORKSPACE,
            entityId = tempId,
            operation = Operation.CREATE,
            payload = Json.encodeToString(request),
            status = OutboxStatus.PENDING,
            retryCount = 0,
            createdAt = System.currentTimeMillis(),
            lastRetryAt = null
        )
        outboxDao.insert(outboxItem)
        Log.d(TAG, "Queued workspace creation to outbox")

        // 5. Attempt immediate API call if online
        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { workspaceApi.createWorkspace(request) }) {
                is ApiResult.Success -> {
                    val dto = result.data
                    // Replace temporary entity with server entity
                    workspaceDao.deleteById(tempId)
                    val serverEntity = WorkspaceEntity(
                        id = dto.id,
                        name = dto.name,
                        storageQuotaGb = dto.storageQuotaGb,
                        ownerId = dto.ownerId,
                        createdAt = parseTimestamp(dto.createdAt),
                        isArchived = dto.isArchived,
                        isPersonal = dto.isPersonal
                    )
                    workspaceDao.insert(serverEntity)

                    // Delete outbox item on success
                    outboxDao.deleteById(outboxItem.id)
                    Log.d(TAG, "Workspace creation synced successfully, outbox item deleted")

                    ApiResult.Success(serverEntity)
                }
                is ApiResult.Error -> {
                    // Leave outbox item for retry, but return temporary entity
                    Log.w(TAG, "Workspace creation API error: ${result.message}, queued for retry")
                    ApiResult.Success(tempEntity) // UI shows "Syncing..." badge
                }
                is ApiResult.NetworkError -> {
                    // Leave outbox item for retry
                    Log.d(TAG, "Workspace creation network error, queued for retry")
                    ApiResult.Success(tempEntity) // UI shows "Syncing..." badge
                }
            }
        } else {
            // Offline - return temporary entity with outbox item
            Log.d(TAG, "Offline - workspace creation queued")
            ApiResult.Success(tempEntity) // UI shows "Syncing..." badge
        }
    }

    /**
     * Update workspace properties (owner only).
     */
    override suspend fun updateWorkspace(
        workspaceId: String,
        name: String?,
        isArchived: Boolean?
    ): ApiResult<WorkspaceEntity> {
        val request = UpdateWorkspaceRequest(name, isArchived)

        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { workspaceApi.updateWorkspace(workspaceId, request) }) {
                is ApiResult.Success -> {
                    val dto = result.data
                    val entity = WorkspaceEntity(
                        id = dto.id,
                        name = dto.name,
                        storageQuotaGb = dto.storageQuotaGb,
                        ownerId = dto.ownerId,
                        createdAt = parseTimestamp(dto.createdAt),
                        isArchived = dto.isArchived,
                        isPersonal = dto.isPersonal
                    )
                    workspaceDao.update(entity)
                    Log.d(TAG, "Updated workspace: ${entity.name}")
                    ApiResult.Success(entity)
                }
                is ApiResult.Error -> {
                    queueToOutbox(EntityType.WORKSPACE, Operation.UPDATE, request, workspaceId)
                    result
                }
                is ApiResult.NetworkError -> {
                    queueToOutbox(EntityType.WORKSPACE, Operation.UPDATE, request, workspaceId)
                    ApiResult.NetworkError
                }
            }
        } else {
            queueToOutbox(EntityType.WORKSPACE, Operation.UPDATE, request, workspaceId)
            ApiResult.NetworkError
        }
    }

    /**
     * Delete workspace (owner only, soft delete server-side).
     *
     * OPTIMISTIC DELETE: Deletes from local database immediately for instant UI feedback.
     * Queues operation for server sync regardless of online status.
     */
    override suspend fun deleteWorkspace(workspaceId: String): ApiResult<Unit> {
        // OPTIMISTIC DELETE: Delete from local database immediately for instant UI feedback
        workspaceDao.deleteById(workspaceId)
        Log.d(TAG, "Optimistically deleted workspace: $workspaceId")

        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { workspaceApi.deleteWorkspace(workspaceId) }) {
                is ApiResult.Success -> {
                    // API delete succeeded - local already deleted above
                    Log.d(TAG, "Server confirmed deletion of workspace: $workspaceId")
                    ApiResult.Success(Unit)
                }
                is ApiResult.Error -> {
                    // API error - queue for retry but keep local delete
                    queueToOutboxNoPayload(EntityType.WORKSPACE, Operation.DELETE, workspaceId)
                    // Return success to user since local delete succeeded
                    ApiResult.Success(Unit)
                }
                is ApiResult.NetworkError -> {
                    // Network error - queue for retry but keep local delete
                    queueToOutboxNoPayload(EntityType.WORKSPACE, Operation.DELETE, workspaceId)
                    // Return success to user since local delete succeeded
                    ApiResult.Success(Unit)
                }
            }
        } else {
            // Offline - queue delete operation for later execution
            // Local already deleted above
            queueToOutboxNoPayload(EntityType.WORKSPACE, Operation.DELETE, workspaceId)
            ApiResult.Success(Unit)
        }
    }

    /**
     * Add member to workspace (owner/admin only).
     */
    override suspend fun addMember(
        workspaceId: String,
        userId: String,
        role: String
    ): ApiResult<WorkspaceMembershipEntity> {
        val request = AddOrgMemberRequest(userId, role)

        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { workspaceApi.addMember(workspaceId, request) }) {
                is ApiResult.Success -> {
                    val dto = result.data
                    val entity = WorkspaceMembershipEntity(
                        workspaceId = workspaceId,
                        userId = dto.userId,
                        role = dto.role,
                        joinedAt = parseTimestamp(dto.joinedAt)
                    )
                    membershipDao.insert(entity)
                    Log.d(TAG, "Added member $userId to workspace $workspaceId with role $role")
                    ApiResult.Success(entity)
                }
                is ApiResult.Error -> {
                    queueToOutbox(EntityType.WORKSPACE_MEMBERSHIP, Operation.CREATE, request, workspaceId)
                    result
                }
                is ApiResult.NetworkError -> {
                    queueToOutbox(EntityType.WORKSPACE_MEMBERSHIP, Operation.CREATE, request, workspaceId)
                    ApiResult.NetworkError
                }
            }
        } else {
            queueToOutbox(EntityType.WORKSPACE_MEMBERSHIP, Operation.CREATE, request, workspaceId)
            ApiResult.NetworkError
        }
    }

    /**
     * Remove member from workspace (owner/admin only).
     */
    override suspend fun removeMember(workspaceId: String, userId: String): ApiResult<Unit> {
        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { workspaceApi.removeMember(workspaceId, userId) }) {
                is ApiResult.Success -> {
                    membershipDao.deleteByWorkspaceAndUser(workspaceId, userId)
                    Log.d(TAG, "Removed member $userId from workspace $workspaceId")
                    ApiResult.Success(Unit)
                }
                is ApiResult.Error -> {
                    queueToOutboxNoPayload(EntityType.WORKSPACE_MEMBERSHIP, Operation.DELETE, "$workspaceId:$userId")
                    result
                }
                is ApiResult.NetworkError -> {
                    queueToOutboxNoPayload(EntityType.WORKSPACE_MEMBERSHIP, Operation.DELETE, "$workspaceId:$userId")
                    ApiResult.NetworkError
                }
            }
        } else {
            queueToOutboxNoPayload(EntityType.WORKSPACE_MEMBERSHIP, Operation.DELETE, "$workspaceId:$userId")
            ApiResult.NetworkError
        }
    }

    /**
     * Get member count for workspace.
     */
    override suspend fun getMemberCount(workspaceId: String): Int {
        return membershipDao.countMembers(workspaceId)
    }

    // ============================================================================
    // Private Helper Methods
    // ============================================================================

    /**
     * Queues a failed operation to outbox for later retry (with payload).
     */
    private suspend inline fun <reified T : Any> queueToOutbox(
        entityType: EntityType,
        operation: Operation,
        payload: T,
        entityId: String?
    ) {
        val outboxItem = OutboxItem(
            entityType = entityType,
            entityId = entityId ?: java.util.UUID.randomUUID().toString(),
            operation = operation,
            payload = Json.encodeToString(kotlinx.serialization.serializer(), payload),
            status = OutboxStatus.PENDING,
            retryCount = 0,
            createdAt = System.currentTimeMillis(),
            lastRetryAt = null
        )
        outboxDao.insert(outboxItem)
        Log.d(TAG, "Queued $operation operation for $entityType to outbox")
    }

    /**
     * Queues a failed operation to outbox without payload (e.g., DELETE).
     */
    private suspend fun queueToOutboxNoPayload(
        entityType: EntityType,
        operation: Operation,
        entityId: String
    ) {
        val outboxItem = OutboxItem(
            entityType = entityType,
            entityId = entityId,
            operation = operation,
            payload = "",
            status = OutboxStatus.PENDING,
            retryCount = 0,
            createdAt = System.currentTimeMillis(),
            lastRetryAt = null
        )
        outboxDao.insert(outboxItem)
        Log.d(TAG, "Queued $operation operation for $entityType to outbox")
    }
}
