/**
 * WorkspaceRepository.kt - Workspace data access abstraction layer
 *
 * Part of Phase 5: User Story 3 (Feature 018-fix-android-app) implementing personal workspace
 * auto-creation and multi-workspace management. This interface defines the contract for
 * offline-first workspace operations with reactive UI updates.
 *
 * Architecture Layer: Data Layer - Repository Pattern
 * Dependencies: Room (local), Retrofit (remote), NetworkMonitor, OutboxDao, AuthRepository
 *
 * @since 2025-10-16
 * @see WorkspaceRepositoryImpl for concrete implementation
 * @see com.daylink.app.data.local.dao.WorkspaceDao for local data access
 * @see com.daylink.app.network.WorkspaceApiService for remote API calls
 */
package com.daylink.app.data.repository

import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.data.local.entities.WorkspaceMembershipEntity
import com.daylink.app.util.ApiResult
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for workspace data access operations.
 *
 * This interface implements the offline-first pattern with the following guarantees:
 * - All query methods return Flow for reactive UI updates
 * - Personal workspace detection on app launch (FR-016a through FR-016d)
 * - All mutation methods try API first, then queue to outbox if offline
 * - Server-wins conflict resolution on sync operations
 *
 * **Offline-First Pattern**:
 * 1. Query operations: Read from Room database (always available offline)
 * 2. Mutation operations: Attempt API call first, queue to outbox on failure
 * 3. Sync operations: Pull server data and update Room cache
 *
 * **Key Responsibilities**:
 * - Personal workspace detection by owner_id match (FR-016b)
 * - Workspace CRUD operations with offline support
 * - Workspace member management
 * - Workspace switching with data isolation
 * - Network failure handling with automatic queueing
 *
 * **Thread Safety**: All suspend functions are safe to call from any coroutine context.
 * Flow emissions occur on the database query dispatcher.
 *
 * @since 2025-10-16
 */
interface WorkspaceRepository {

    /**
     * Get all workspaces for the authenticated user with reactive updates.
     *
     * **Offline Behavior**: Always succeeds, returns cached data from Room database.
     * **Network Behavior**: No network call. Use [syncWorkspaces] to refresh data.
     *
     * @return Flow emitting List of workspaces, updates when database changes
     * @see syncWorkspaces for refreshing workspace data from server
     */
    fun observeWorkspaces(): Flow<List<WorkspaceEntity>>

    /**
     * Get active (non-archived) workspaces with reactive updates.
     *
     * @return Flow emitting List of active workspaces
     */
    fun observeActiveWorkspaces(): Flow<List<WorkspaceEntity>>

    /**
     * Get a single workspace by ID with reactive updates.
     *
     * @param workspaceId The UUID of the workspace to retrieve
     * @return Flow emitting WorkspaceEntity or null, updates on database changes
     */
    fun getWorkspaceByIdFlow(workspaceId: String): Flow<WorkspaceEntity?>

    /**
     * Get a single workspace by ID as suspend function (one-time fetch).
     *
     * @param workspaceId The UUID of the workspace
     * @return WorkspaceEntity or null if not found
     */
    suspend fun getWorkspaceById(workspaceId: String): WorkspaceEntity?

    /**
     * Get personal workspace for authenticated user (FR-016b).
     * Finds workspace where workspace.owner_id == user.id.
     *
     * @param userId The UUID of the authenticated user
     * @return WorkspaceEntity or null if not found
     */
    suspend fun getPersonalWorkspace(userId: String): WorkspaceEntity?

    /**
     * Check if workspace exists in local database (FR-054).
     * Used for validation before project/issue creation.
     *
     * @param workspaceId The UUID of the workspace
     * @return true if workspace exists, false otherwise
     */
    suspend fun workspaceExists(workspaceId: String): Boolean

    /**
     * Get user's role in specific workspace (FR-012).
     *
     * @param workspaceId The UUID of the workspace
     * @param userId The UUID of the user
     * @return Role string ("owner", "admin", "editor", "viewer") or null if not a member
     */
    suspend fun getUserRole(workspaceId: String, userId: String): String?

    /**
     * Get user's role as Flow (reactive updates).
     *
     * @param workspaceId The UUID of the workspace
     * @param userId The UUID of the user
     * @return Flow emitting role string or null
     */
    fun getUserRoleFlow(workspaceId: String, userId: String): Flow<String?>

    /**
     * Check if user can edit in workspace (owner, admin, or editor roles).
     *
     * @param workspaceId The UUID of the workspace
     * @param userId The UUID of the user
     * @return true if user has edit permissions, false otherwise
     */
    suspend fun canEdit(workspaceId: String, userId: String): Boolean

    /**
     * Synchronize personal workspace from server on app launch (FR-016a through FR-016d).
     *
     * **Implementation Flow**:
     * 1. Fetch all workspaces from server via GET /api/v1/workspaces (FR-016a)
     * 2. Find workspace where workspace.owner_id == user.id (FR-016b)
     * 3. Insert workspace to local database via WorkspaceDao (FR-016c)
     * 4. Create WorkspaceMembership entry with role="owner" (FR-016c)
     * 5. Return personal workspace for setting as active (FR-016d)
     *
     * **Offline Behavior**: Returns NetworkError immediately.
     * **Network Behavior**: GET /api/v1/workspaces, filters by owner_id client-side.
     * **Error Handling**: Logs to Crashlytics if no personal workspace found.
     *
     * @return ApiResult.Success with WorkspaceEntity, or Error/NetworkError
     */
    suspend fun syncPersonalWorkspace(): ApiResult<WorkspaceEntity>

    /**
     * Synchronize all workspaces from server.
     * Pulls latest workspace data and updates Room cache.
     *
     * **Offline Behavior**: Returns NetworkError immediately.
     * **Network Behavior**: GET /api/v1/workspaces.
     * **Conflict Resolution**: Server data always overwrites local cache.
     *
     * @return ApiResult.Success on sync completion, or Error/NetworkError
     */
    suspend fun syncWorkspaces(): ApiResult<Unit>

    /**
     * Create new workspace with members.
     *
     * Attempts to create workspace via API first. On success, saves to Room cache.
     * On network failure or API error, queues operation to outbox for later sync.
     *
     * **Offline Behavior**: Queues to outbox, returns NetworkError (FR-043, FR-046).
     * **Network Behavior**: POST to /api/v1/workspaces endpoint.
     * **Error Handling**: Validation errors return ApiResult.Error with details.
     *
     * @param name Workspace name (1-255 characters)
     * @param memberIds Optional list of member UUIDs to add
     * @return ApiResult.Success with created WorkspaceEntity, or Error/NetworkError
     */
    suspend fun createWorkspace(name: String, memberIds: List<String>? = null): ApiResult<WorkspaceEntity>

    /**
     * Update workspace properties (owner only).
     *
     * **Offline Behavior**: Queues to outbox, keeps optimistic update.
     * **Network Behavior**: PUT to /api/v1/workspaces/{id}.
     *
     * @param workspaceId The UUID of the workspace
     * @param name New name (optional)
     * @param isArchived Archive/unarchive status (optional)
     * @return ApiResult.Success with updated WorkspaceEntity, or Error/NetworkError
     */
    suspend fun updateWorkspace(
        workspaceId: String,
        name: String? = null,
        isArchived: Boolean? = null
    ): ApiResult<WorkspaceEntity>

    /**
     * Delete workspace (owner only, soft delete server-side).
     *
     * **Offline Behavior**: Queues to outbox, local delete deferred.
     * **Network Behavior**: DELETE to /api/v1/workspaces/{id}.
     *
     * @param workspaceId The UUID of the workspace
     * @return ApiResult.Success on deletion, or Error/NetworkError
     */
    suspend fun deleteWorkspace(workspaceId: String): ApiResult<Unit>

    /**
     * Add member to workspace (owner/admin only).
     *
     * **Offline Behavior**: Queues to outbox, returns NetworkError.
     * **Network Behavior**: POST to /api/v1/workspaces/{id}/members.
     *
     * @param workspaceId The UUID of the workspace
     * @param userId The UUID of the user to add
     * @param role The role to assign ("admin", "editor", "viewer")
     * @return ApiResult.Success with WorkspaceMembershipEntity, or Error/NetworkError
     */
    suspend fun addMember(
        workspaceId: String,
        userId: String,
        role: String
    ): ApiResult<WorkspaceMembershipEntity>

    /**
     * Remove member from workspace (owner/admin only).
     *
     * **Offline Behavior**: Queues to outbox, local delete deferred.
     * **Network Behavior**: DELETE to /api/v1/workspaces/{id}/members/{userId}.
     *
     * @param workspaceId The UUID of the workspace
     * @param userId The UUID of the user to remove
     * @return ApiResult.Success on removal, or Error/NetworkError
     */
    suspend fun removeMember(workspaceId: String, userId: String): ApiResult<Unit>

    /**
     * Get member count for workspace.
     *
     * @param workspaceId The UUID of the workspace
     * @return Count of members in workspace
     */
    suspend fun getMemberCount(workspaceId: String): Int

    // ============================================================================
    // Workspace-level group chat - Deferred to Phase 6
    // ============================================================================

    /**
     * Note: Workspace-level group chat functionality deferred to Phase 6.
     *
     * This feature will be implemented in GroupConversationRepository when backend
     * API endpoints are ready. Current chat functionality supports:
     * - Direct messages (1-on-1)
     * - Group conversations
     *
     * Workspace-level chat (all members in workspace) requires:
     * - Backend API endpoints (not yet implemented)
     * - WebSocket integration for real-time messaging
     * - UI components for workspace chat
     *
     * See ChatApiService for available chat endpoints.
     * See DirectMessagingRepository and GroupRepository for current chat features.
     */
}
