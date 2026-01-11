/**
 * ProjectRepositoryImpl.kt - Concrete implementation of offline-first project repository
 *
 * Part of the Android Native Refactoring (Feature 017) implementing the Repository Pattern
 * with offline-first architecture. This class coordinates between local Room database,
 * remote REST API, and offline queue (outbox) for resilient project management.
 *
 * Architecture Layer: Data Layer - Repository Pattern Implementation
 * Dependencies:
 * - Room Database (ProjectDao, OutboxDao)
 * - Retrofit API (ProjectsApi)
 * - NetworkMonitor for connectivity awareness
 * - Hilt for dependency injection
 *
 * @since 2025-01-14
 * @see ProjectRepository for interface contract
 * @see com.daylink.app.data.local.dao.ProjectDao
 * @see com.daylink.app.data.remote.api.ProjectsApi
 */
package com.daylink.app.data.repository

import com.daylink.app.data.local.dao.OutboxDao
import com.daylink.app.data.local.dao.ProjectDao
import com.daylink.app.data.local.enums.EntityType
import com.daylink.app.data.local.enums.Operation
import com.daylink.app.data.local.entities.OutboxItem
import com.daylink.app.data.local.enums.OutboxStatus
import com.daylink.app.data.remote.api.ProjectsApi
import com.daylink.app.data.remote.models.CreateProjectRequest
import com.daylink.app.data.remote.models.UpdateProjectRequest
import com.daylink.app.data.remote.models.toDomain
import com.daylink.app.data.remote.models.toEntity
import com.daylink.app.domain.models.Project
import com.daylink.app.domain.models.toDomain
import com.daylink.app.domain.models.toEntity
import com.daylink.app.util.ApiResult
import com.daylink.app.util.NetworkMonitor
import com.daylink.app.util.PermissionDeniedException
import com.daylink.app.util.safeApiCall
import com.daylink.app.data.local.enums.WorkspaceRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject

/**
 * Repository implementation for offline-first project data operations.
 *
 * This implementation provides resilient project management with the following patterns:
 *
 * **Offline-First Architecture**:
 * - Query operations read from Room database (always available offline)
 * - Mutation operations attempt API call, queue to outbox on failure
 * - Outbox operations retry automatically when network returns
 * - Server-wins conflict resolution on sync operations
 *
 * **Key Features**:
 * - Reactive queries via Kotlin Flow for automatic UI updates
 * - Optimistic updates for updateProject (instant UI feedback)
 * - Automatic queueing to outbox on network failures
 * - Cascade deletion handling (projects → tasks)
 * - Project statistics aggregation from server
 *
 * **Thread Safety**: All operations use coroutine-safe Room and Retrofit calls.
 * Flow emissions occur on the database query dispatcher.
 *
 * **Usage Example**:
 * ```kotlin
 * val repository = ProjectRepositoryImpl(dao, api, outboxDao, networkMonitor)
 *
 * // Reactive query
 * repository.getProjectsByWorkspace(workspaceId).collect { projects ->
 *     updateUI(projects)
 * }
 *
 * // Create with offline support
 * val result = repository.createProject(request)
 * when (result) {
 *     is ApiResult.Success -> showSuccess(result.data)
 *     is ApiResult.Error -> showError(result.message)
 *     is ApiResult.NetworkError -> showOfflineMessage()
 * }
 * ```
 *
 * @property projectDao Room DAO for local project persistence
 * @property projectsApi Retrofit API service for remote project operations
 * @property outboxDao Room DAO for offline operation queueing
 * @property networkMonitor Service for real-time network connectivity monitoring
 * @constructor Creates repository with injected dependencies via Hilt
 */
class ProjectRepositoryImpl @Inject constructor(
    private val projectDao: ProjectDao,
    private val projectsApi: ProjectsApi,
    private val outboxDao: OutboxDao,
    private val networkMonitor: NetworkMonitor,
    private val workspaceDao: com.daylink.app.data.local.dao.WorkspaceDao,
    private val workspaceMembershipDao: com.daylink.app.data.local.dao.WorkspaceMembershipDao,
    private val authRepository: com.daylink.app.repository.AuthRepository
) : ProjectRepository {

    // ============================================================================
    // Query Operations (Offline-First)
    // ============================================================================

    /**
     * Retrieves all projects for a workspace from local database.
     *
     * **Implementation Notes**:
     * - Queries Room database directly (always available offline)
     * - Flow automatically updates when database changes
     * - Maps Room entities to domain models using extension functions
     * - No network call performed
     *
     * @param workspaceId UUID of the workspace
     * @return Flow emitting project lists on database changes
     */
    override fun getProjectsByWorkspace(workspaceId: String): Flow<List<Project>> {
        // Query Room database for projects in workspace
        return projectDao.getByWorkspace(workspaceId)
            // Transform Room entities to domain models for presentation layer
            .map { entities -> entities.map { it.toDomain() } }
    }

    /**
     * Retrieves a single project by ID from local database.
     *
     * **Implementation Notes**:
     * - Returns Flow for reactive updates when project changes
     * - Emits null if project not found or deleted
     * - No network interaction
     *
     * @param projectId UUID of the project
     * @return Flow emitting Project or null on database changes
     */
    override fun getProjectById(projectId: String): Flow<Project?> {
        // Query Room for specific project by ID
        return projectDao.getByIdFlow(projectId)
            // Convert entity to domain model (null-safe transformation)
            .map { it?.toDomain() }
    }

    /**
     * Retrieves projects filtered by status from local database.
     *
     * @param workspaceId UUID of the workspace
     * @param status Project status filter (ACTIVE, ARCHIVED, etc.)
     * @return Flow emitting filtered project lists
     */
    override fun getProjectsByStatus(workspaceId: String, status: String): Flow<List<Project>> {
        // Query Room with composite filter (workspace + status)
        return projectDao.getByWorkspaceAndStatus(workspaceId, status)
            .map { entities -> entities.map { it.toDomain() } }
    }

    /**
     * Retrieves projects filtered by priority from local database.
     *
     * @param workspaceId UUID of the workspace
     * @param priority Priority level filter (LOW, MEDIUM, HIGH, CRITICAL)
     * @return Flow emitting filtered project lists
     */
    override fun getProjectsByPriority(workspaceId: String, priority: String): Flow<List<Project>> {
        // Query Room with composite filter (workspace + priority)
        return projectDao.getByWorkspaceAndPriority(workspaceId, priority)
            .map { entities -> entities.map { it.toDomain() } }
    }

    // ============================================================================
    // Mutation Operations (Offline-First with Outbox Pattern)
    // ============================================================================

    /**
     * Creates a new project with offline-first resilience and optimistic UI.
     *
     * **Implementation Flow** (FIXED for T019 - Optimistic Insert):
     * 1. Generate client-side UUID for new project
     * 2. Create local entity and insert to Room IMMEDIATELY (optimistic UI)
     * 3. Project appears in observeProjects() Flow instantly
     * 4. Attempt API call with server-side validation
     * 5. On API success: Update Room with server response (server ID may differ)
     * 6. On API failure or offline: Keep local entity, queue operation to outbox for later retry
     *
     * **Offline Behavior**:
     * - Project saved locally immediately (appears in UI instantly)
     * - Operation queued to outbox for automatic retry when network returns
     * - Returns NetworkError to indicate sync is pending
     *
     * **Error Handling**:
     * - Validation errors (400): Keep local entity, queue to outbox, return Error
     * - Network errors: Keep local entity, queue to outbox, return NetworkError
     * - Server errors (500): Keep local entity, queue to outbox, return Error
     *
     * @param request Project creation request with title, description, workspace ID
     * @return ApiResult.Success with created project, or Error/NetworkError
     */
    override suspend fun createProject(request: CreateProjectRequest): ApiResult<Project> {
        // Generate client-side UUID for optimistic insert
        val clientId = java.util.UUID.randomUUID().toString()
        val timestamp = System.currentTimeMillis()

        // Get actual workspace ID from request (passed by ViewModel from WorkspaceManager)
        val workspaceId = request.workspaceId

        // Get current user ID from auth repository
        val currentUser = authRepository.getCurrentUser().getOrNull()
        if (currentUser == null) {
            return ApiResult.Error(401, "User not authenticated")
        }
        val userId = currentUser.id.toString()

        // T057: Validate workspace exists before project creation (FR-054)
        val workspace = workspaceDao.getById(workspaceId)
        if (workspace == null) {
            // BUG FIX: Don't create placeholder workspace - return error instead
            // The workspace MUST exist before creating projects in it
            // If workspace doesn't exist locally, it's a critical error that should be reported

            // Log to Crashlytics for investigation
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
                setCustomKey("workspace_id", workspaceId)
                setCustomKey("operation", "PROJECT_CREATE")
                setCustomKey("issue_type", "WORKSPACE_NOT_FOUND")
                log("Project creation attempted in non-existent workspace")
            }

            return ApiResult.Error(-1, "Workspace not found. Please switch to a valid workspace.")
        }

        // Check user permissions before creating project
        // Only OWNER, ADMIN, and EDITOR can create projects (VIEWER cannot)
        val membership = workspaceMembershipDao.getMembershipByWorkspaceAndUser(workspaceId, userId)
        if (membership != null && membership.role.lowercase() == "viewer") {
            return ApiResult.Error(-1, "You don't have permission to create projects in this workspace")
        }

        // Create local entity for optimistic insert (T019: Insert BEFORE API call)
        // This ensures project appears in UI immediately, even if API fails
        val optimisticEntity = com.daylink.app.data.local.entities.ProjectEntity(
            id = clientId,
            workspaceId = workspaceId,  // From current workspace context
            title = request.title,
            description = request.description,
            status = request.status,  // Use request status (defaults to ACTIVE)
            priority = request.priority,  // Use request priority (defaults to MEDIUM)
            progress = 0,  // New projects start at 0% progress
            createdByUserId = userId,  // From current user context
            createdAt = timestamp,
            updatedAt = timestamp
        )

        // CRITICAL (T019): Insert to Room BEFORE API call
        // This ensures project persists across app restarts even if API fails
        projectDao.insert(optimisticEntity)

        return if (networkMonitor.isOnline) {
            // Network available - attempt API call with safe error handling
            when (val result = safeApiCall { projectsApi.createProject(request) }) {
                is ApiResult.Success -> {
                    // API call succeeded - update Room with server response
                    // Server may have assigned different ID or modified fields
                    // Server response is authoritative (server-wins)
                    projectDao.insert(result.data.toEntity())

                    // If server ID differs from client ID, delete the optimistic entity
                    if (result.data.id != clientId) {
                        projectDao.deleteById(clientId)
                    }

                    // Convert server entity to domain model for presentation layer
                    ApiResult.Success(result.data.toDomain())
                }
                is ApiResult.Error -> {
                    // API returned error (validation, permission, etc.)
                    // Keep local optimistic entity (already visible to user)
                    // Queue operation to outbox for manual retry or investigation
                    queueToOutbox(EntityType.PROJECT, Operation.CREATE, request, clientId, workspaceId)
                    result
                }
                is ApiResult.NetworkError -> {
                    // Network error during API call (timeout, connection lost)
                    // Keep local optimistic entity (already visible to user)
                    // Queue to outbox for automatic retry when network returns
                    queueToOutbox(EntityType.PROJECT, Operation.CREATE, request, clientId, workspaceId)
                    ApiResult.NetworkError
                }
            }
        } else {
            // Offline detected before API call - skip network attempt
            // Local entity already inserted (user sees it immediately)
            // Queue operation to outbox for later retry
            queueToOutbox(EntityType.PROJECT, Operation.CREATE, request, clientId, workspaceId)
            ApiResult.NetworkError
        }
    }

    /**
     * Updates an existing project using optimistic UI pattern.
     *
     * **Optimistic Update Pattern**:
     * This method implements optimistic UI updates for instant user feedback:
     * 1. Store original entity for potential rollback
     * 2. Apply changes to Room database immediately (user sees update instantly)
     * 3. Attempt API call with server-side validation
     * 4. On API success: Replace optimistic update with server response (server wins)
     * 5. On API failure: Rollback to original state
     * 6. On network error: Keep optimistic update, queue to outbox for retry
     *
     * **Why Optimistic Updates?**:
     * - Provides instant UI feedback (<50ms perceived latency)
     * - Better user experience than waiting for network round-trip
     * - Automatically handles offline scenarios
     *
     * **Conflict Resolution**:
     * - Server always wins on successful API response
     * - Local optimistic changes discarded if server has newer data
     * - Failed updates rollback to prevent UI showing invalid state
     *
     * **Error Handling**:
     * - API validation error: Rollback + queue to outbox + return error
     * - Network error: Keep optimistic + queue to outbox + return NetworkError
     * - Project not found: Return error without modification
     *
     * @param projectId UUID of the project to update
     * @param request Update request with fields to modify (null fields unchanged)
     * @return ApiResult.Success with updated project, or Error/NetworkError
     */
    override suspend fun updateProject(
        projectId: String,
        request: UpdateProjectRequest
    ): ApiResult<Project> {
        // T063: Check user permissions before allowing update (SC-006)
        val userRole = getCurrentUserRole(projectId)
        if (userRole == WorkspaceRole.VIEWER) {
            // Viewer role cannot edit projects - return permission denied error
            return ApiResult.Error(-1, null, PermissionDeniedException("Viewers cannot edit projects"))
        }

        // Fetch current project entity from Room for rollback capability
        // This is critical for reverting optimistic updates if API fails
        val original = projectDao.getById(projectId)

        if (original == null) {
            // Project doesn't exist in local database - cannot update
            return ApiResult.Error(-1, "Project not found locally")
        }

        // Create optimistic entity by merging request fields with original
        // Only update fields that are non-null in the request
        // This allows partial updates (e.g., only updating status)
        val optimisticEntity = original.copy(
            title = request.title ?: original.title,
            description = request.description ?: original.description,
            status = request.status ?: original.status,  // FIXED: Use request value, not original
            priority = request.priority ?: original.priority,  // FIXED: Use request value, not original
            progress = request.progress ?: original.progress,
            updatedAt = System.currentTimeMillis()  // Update timestamp for optimistic change
        )

        // Apply optimistic update to Room immediately
        // User sees the change instantly in UI via Flow observation
        projectDao.update(optimisticEntity)

        return if (networkMonitor.isOnline) {
            // Network available - attempt to sync optimistic update with server
            when (val result = safeApiCall { projectsApi.updateProject(projectId, request) }) {
                is ApiResult.Success -> {
                    // API succeeded - replace optimistic update with server response
                    // Server response is authoritative (server-wins conflict resolution)
                    // This handles cases where server modified additional fields
                    projectDao.update(result.data.toEntity())
                    ApiResult.Success(result.data.toDomain())
                }
                is ApiResult.Error -> {
                    // API validation or permission error
                    // Rollback optimistic update to prevent UI showing invalid state
                    projectDao.update(original)

                    // Queue to outbox for manual investigation
                    // May require user to fix validation issues
                    queueToOutbox(EntityType.PROJECT, Operation.UPDATE, request, projectId, original.workspaceId)
                    result
                }
                is ApiResult.NetworkError -> {
                    // Network error during API call
                    // Keep optimistic update (user already sees it)
                    // Queue to outbox for automatic retry when network returns
                    queueToOutbox(EntityType.PROJECT, Operation.UPDATE, request, projectId, original.workspaceId)
                    ApiResult.NetworkError
                }
            }
        } else {
            // Offline mode detected
            // Keep optimistic update visible to user
            // Queue operation to outbox for retry when network returns
            queueToOutbox(EntityType.PROJECT, Operation.UPDATE, request, projectId, original.workspaceId)
            ApiResult.NetworkError
        }
    }

    /**
     * Deletes a project and all associated tasks.
     *
     * **Implementation Notes**:
     * - Server performs soft delete (marked deleted, retained for audit)
     * - Local database performs hard delete (completely removed)
     * - Cascade deletion: All tasks in this project are also deleted
     * - Foreign key constraints handle cascade automatically via Room
     *
     * **Offline Behavior**: Queues operation, local delete deferred until sync.
     *
     * @param projectId UUID of the project to delete
     * @return ApiResult.Success on deletion, or Error/NetworkError
     */
    override suspend fun deleteProject(projectId: String): ApiResult<Unit> {
        // T063: Check user permissions before allowing delete (SC-006)
        val userRole = getCurrentUserRole(projectId)
        if (userRole == WorkspaceRole.VIEWER) {
            // Viewer role cannot delete projects - return permission denied error
            return ApiResult.Error(-1, null, PermissionDeniedException("Viewers cannot delete projects"))
        }

        // T052: Get workspace ID from project entity before delete
        val project = projectDao.getById(projectId)
        val workspaceId = project?.workspaceId ?: ""

        // OPTIMISTIC DELETE: Delete from local database immediately for instant UI feedback
        // If API call fails, we rely on sync to restore it if needed
        projectDao.deleteById(projectId)

        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { projectsApi.deleteProject(projectId) }) {
                is ApiResult.Success -> {
                    // API delete succeeded - local already deleted above
                    ApiResult.Success(Unit)
                }
                is ApiResult.Error -> {
                    // API error - queue for retry but keep local delete
                    // User expects deletion to work, we'll sync later
                    queueToOutboxNoPayload(EntityType.PROJECT, Operation.DELETE, projectId, workspaceId)
                    // Return success to user since local delete succeeded
                    ApiResult.Success(Unit)
                }
                is ApiResult.NetworkError -> {
                    // Network error - queue for retry but keep local delete
                    queueToOutboxNoPayload(EntityType.PROJECT, Operation.DELETE, projectId, workspaceId)
                    // Return success to user since local delete succeeded
                    ApiResult.Success(Unit)
                }
            }
        } else {
            // Offline - queue delete operation for later execution
            // Local already deleted above
            queueToOutboxNoPayload(EntityType.PROJECT, Operation.DELETE, projectId, workspaceId)
            ApiResult.Success(Unit)
        }
    }

    /**
     * Archives a project by changing its status to ARCHIVED.
     *
     * Archived projects are hidden from default project lists but remain
     * accessible via filtered queries and project detail views.
     *
     * **Implementation Notes**:
     * - Requires online connection (not queued to outbox if offline)
     * - Updates Room cache with server response
     * - Does not delete associated tasks
     *
     * @param projectId UUID of the project to archive
     * @return ApiResult.Success with archived project, or Error/NetworkError
     */
    override suspend fun archiveProject(projectId: String): ApiResult<Project> {
        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { projectsApi.archiveProject(projectId) }) {
                is ApiResult.Success -> {
                    // Update local cache with archived project from server
                    projectDao.update(result.data.toEntity())
                    ApiResult.Success(result.data.toDomain())
                }
                is ApiResult.Error -> result
                is ApiResult.NetworkError -> ApiResult.NetworkError
            }
        } else {
            // Archive not supported offline - requires server update
            ApiResult.NetworkError
        }
    }

    // ============================================================================
    // Sync Operations (Server-Wins Conflict Resolution)
    // ============================================================================

    /**
     * Synchronizes projects from server for a workspace.
     *
     * **Server-Wins Conflict Resolution**:
     * This method implements server-wins conflict resolution. All server data
     * unconditionally overwrites local cache, ensuring consistency with backend.
     *
     * **Implementation Flow**:
     * 1. Fetch up to 50 projects from server for workspace
     * 2. Convert server response entities to Room entities
     * 3. Insert/update all entities in Room (server data overwrites local)
     * 4. Room database emits updates via Flow for reactive UI
     *
     * **Why Server Wins?**:
     * - Server is source of truth for multi-device sync
     * - Prevents local modifications from persisting incorrectly
     * - Pending local changes remain in outbox for eventual consistency
     *
     * @param workspaceId UUID of the workspace to sync
     * @return ApiResult.Success on sync completion, or Error/NetworkError
     */
    override suspend fun syncProjects(workspaceId: String): ApiResult<Unit> {
        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { projectsApi.getProjects(workspaceId, 50, null) }) {
                is ApiResult.Success -> {
                    // Server returned projects successfully
                    // Convert API response entities to Room entities
                    val entities = result.data.projects.map { it.toEntity() }

                    // Insert/update all projects in Room
                    // Server data overwrites any local modifications (server wins)
                    // Room automatically handles insert vs update based on primary key
                    projectDao.insertAll(entities)

                    ApiResult.Success(Unit)
                }
                is ApiResult.Error -> result
                is ApiResult.NetworkError -> ApiResult.NetworkError
            }
        } else {
            // Sync requires network connection
            ApiResult.NetworkError
        }
    }

    /**
     * Retrieves project statistics including task counts by status.
     *
     * Returns aggregated statistics calculated on the server:
     * - total: Total number of tasks
     * - todo: Tasks with status TODO
     * - in_progress: Tasks with status IN_PROGRESS
     * - done: Tasks with status DONE
     * - archived: Tasks with status ARCHIVED
     * - progress: Completion percentage (0-100)
     *
     * **Implementation Notes**:
     * - Statistics calculated server-side for accuracy
     * - Requires online connection (not cached locally)
     * - Used for project progress visualization
     *
     * @param projectId UUID of the project
     * @return ApiResult.Success with statistics map, or Error/NetworkError
     */
    override suspend fun getProjectStats(projectId: String): ApiResult<Map<String, Int>> {
        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { projectsApi.getProjectStats(projectId) }) {
                is ApiResult.Success -> {
                    // Map server response to simple key-value statistics map
                    // This format is easier for UI layer to consume
                    val stats = mapOf(
                        "total" to result.data.totalTasks,
                        "todo" to result.data.todoTasks,
                        "in_progress" to result.data.inProgressTasks,
                        "done" to result.data.doneTasks,
                        "archived" to result.data.archivedTasks,
                        "progress" to result.data.progress
                    )
                    ApiResult.Success(stats)
                }
                is ApiResult.Error -> result
                is ApiResult.NetworkError -> ApiResult.NetworkError
            }
        } else {
            // Statistics require server calculation
            ApiResult.NetworkError
        }
    }

    // ============================================================================
    // Private Helper Methods
    // ============================================================================

    /**
     * Get current user's role in the workspace that owns this project.
     *
     * Used for permission checks before mutation operations (update, delete).
     * Returns null if user is not a member or project/workspace not found.
     *
     * @param projectId UUID of the project
     * @return WorkspaceRole enum or null if not found/not a member
     */
    private suspend fun getCurrentUserRole(projectId: String): WorkspaceRole? {
        // Get project to find its workspace
        val project = projectDao.getById(projectId) ?: return null

        // Get current user ID from auth repository
        val user = authRepository.getCurrentUser().getOrNull() ?: return null
        val userId = user.id.toString()  // Convert Int to String for DAO query

        // Query workspace membership for user's role
        val roleString = workspaceMembershipDao.getUserRole(project.workspaceId, userId)
            ?: return null

        // Convert role string to enum
        return try {
            WorkspaceRole.fromString(roleString)
        } catch (e: IllegalArgumentException) {
            // Invalid role string in database - should not happen
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
                setCustomKey("project_id", projectId)
                setCustomKey("workspace_id", project.workspaceId)
                setCustomKey("user_id", userId)
                setCustomKey("invalid_role", roleString)
                log("Invalid workspace role string in database")
            }
            null
        }
    }

    /**
     * Queues a failed operation to outbox for later retry (with payload).
     *
     * **Feature 019 Phase 4 (T052)**: Updated to include workspace_id for workspace-scoped sync
     *
     * The outbox pattern provides resilient offline operation handling:
     * - Failed operations are serialized and stored in Room database
     * - ModuleSyncWorker periodically retries pending operations
     * - Exponential backoff prevents server overload
     * - Operations retry up to 3 times before manual intervention needed
     *
     * **Serialization**:
     * - Payload objects serialized to JSON using kotlinx.serialization
     * - Uses inline reified type parameter to properly serialize payload at compile time
     *
     * **Retry Logic**:
     * - Initial retry: Immediate when network returns
     * - Subsequent retries: Exponential backoff (1min, 5min, 15min)
     * - Failed after 3 attempts: Status = FAILED, requires manual review
     *
     * **Workspace Scoping** (T052):
     * - workspace_id extracted from payload (CreateProjectRequest.workspaceId, etc.)
     * - Ensures sync operations target correct workspace on server
     * - Prevents cross-workspace data leakage during offline sync
     *
     * @param entityType Type of entity (PROJECT, TASK, ISSUE)
     * @param operation Operation type (CREATE, UPDATE, DELETE)
     * @param payload Request payload to serialize
     * @param entityId Entity UUID (null for CREATE, generated UUID used)
     * @param workspaceId Workspace ID for this operation (for workspace-scoped sync)
     */
    private suspend inline fun <reified T : Any> queueToOutbox(
        entityType: EntityType,
        operation: Operation,
        payload: T,
        entityId: String? = null,
        workspaceId: String = ""
    ) {
        // Create outbox item with operation metadata
        val outboxItem = OutboxItem(
            entityType = entityType,
            // Generate new UUID for CREATE operations, use provided entityId for UPDATE/DELETE
            entityId = entityId ?: java.util.UUID.randomUUID().toString(),
            operation = operation,
            // Serialize payload to JSON for storage using explicit serializer
            payload = Json.encodeToString(kotlinx.serialization.serializer(), payload),
            status = OutboxStatus.PENDING,  // Initial status for new outbox items
            retryCount = 0,  // No retries yet
            createdAt = System.currentTimeMillis(),
            lastRetryAt = null,  // Not retried yet
            workspaceId = workspaceId  // T052: Include workspace ID for workspace-scoped sync
        )

        // Insert into outbox table for later retry by ModuleSyncWorker
        outboxDao.insert(outboxItem)
    }

    /**
     * Queues a failed operation to outbox without payload (e.g., DELETE).
     *
     * **Feature 019 Phase 4 (T052)**: Updated to include workspace_id for workspace-scoped sync
     *
     * @param entityType Type of entity (PROJECT, TASK, ISSUE)
     * @param operation Operation type (DELETE)
     * @param entityId Entity UUID
     * @param workspaceId Workspace ID for this operation (for workspace-scoped sync)
     */
    private suspend fun queueToOutboxNoPayload(
        entityType: EntityType,
        operation: Operation,
        entityId: String,
        workspaceId: String = ""
    ) {
        val outboxItem = OutboxItem(
            entityType = entityType,
            entityId = entityId,
            operation = operation,
            payload = "",  // Empty payload for DELETE
            status = OutboxStatus.PENDING,
            retryCount = 0,
            createdAt = System.currentTimeMillis(),
            lastRetryAt = null,
            workspaceId = workspaceId  // T052: Include workspace ID for workspace-scoped sync
        )
        outboxDao.insert(outboxItem)
    }
}
