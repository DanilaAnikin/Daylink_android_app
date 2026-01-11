/**
 * ProjectRepository.kt - Project data access abstraction layer
 *
 * Part of the Android Native Refactoring (Feature 017) implementing the Repository Pattern
 * for project management. This interface defines the contract for offline-first project
 * data operations with reactive UI updates.
 *
 * Architecture Layer: Data Layer - Repository Pattern
 * Dependencies: Room (local), Retrofit (remote), NetworkMonitor, OutboxDao
 *
 * @since 2025-01-14
 * @see ProjectRepositoryImpl for concrete implementation
 * @see com.daylink.app.data.local.dao.ProjectDao for local data access
 * @see com.daylink.app.data.remote.api.ProjectsApi for remote API calls
 */
package com.daylink.app.data.repository

import com.daylink.app.data.remote.models.CreateProjectRequest
import com.daylink.app.data.remote.models.UpdateProjectRequest
import com.daylink.app.domain.models.Project
import com.daylink.app.util.ApiResult
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for project data access operations.
 *
 * This interface implements the offline-first pattern with the following guarantees:
 * - All query methods return Flow for reactive UI updates
 * - All mutation methods try API first, then queue to outbox if offline
 * - Sync methods pull latest data from server to update local cache
 * - Server-wins conflict resolution on sync operations
 *
 * **Offline-First Pattern**:
 * 1. Query operations: Read from Room database (always available offline)
 * 2. Mutation operations: Attempt API call first, queue to outbox on failure
 * 3. Sync operations: Pull server data and update Room cache
 *
 * **Key Responsibilities**:
 * - Project CRUD operations with offline support
 * - Status and priority filtering for project queries
 * - Project archival and deletion with cascade handling
 * - Project statistics aggregation
 * - Network failure handling with automatic queueing
 *
 * **Thread Safety**: All suspend functions are safe to call from any coroutine context.
 * Flow emissions occur on the database query dispatcher.
 *
 * @since 2025-01-14
 */
interface ProjectRepository {

    /**
     * Retrieves all projects in a workspace with reactive updates.
     *
     * This method provides offline-first access to workspace projects by querying
     * the local Room database. The returned Flow automatically emits new values
     * whenever the underlying data changes, enabling reactive UI updates.
     *
     * **Offline Behavior**: Always succeeds, returns cached data from Room database.
     * **Network Behavior**: No network call. Use [syncProjects] to refresh data.
     *
     * @param workspaceId The UUID of the workspace to query
     * @return Flow emitting List of projects, updates when database changes
     * @see syncProjects for refreshing project data from server
     */
    fun getProjectsByWorkspace(workspaceId: String): Flow<List<Project>>

    /**
     * Retrieves a single project by ID with reactive updates.
     *
     * Returns a Flow that emits the project whenever it changes in the database.
     * Emits null if the project does not exist or has been deleted.
     *
     * **Offline Behavior**: Always succeeds, returns cached data.
     * **Network Behavior**: No network call. Use [syncProjects] to refresh.
     *
     * @param projectId The UUID of the project to retrieve
     * @return Flow emitting Project or null, updates on database changes
     */
    fun getProjectById(projectId: String): Flow<Project?>

    /**
     * Retrieves projects filtered by status within a workspace.
     *
     * Valid status values: ACTIVE, ARCHIVED, ON_HOLD, COMPLETED.
     * Returns Flow for reactive updates when projects change.
     *
     * **Offline Behavior**: Always succeeds with cached data.
     *
     * @param workspaceId The UUID of the workspace
     * @param status The project status to filter by
     * @return Flow emitting filtered list of projects
     */
    fun getProjectsByStatus(workspaceId: String, status: String): Flow<List<Project>>

    /**
     * Retrieves projects filtered by priority within a workspace.
     *
     * Valid priority values: LOW, MEDIUM, HIGH, CRITICAL.
     * Returns Flow for reactive updates.
     *
     * **Offline Behavior**: Always succeeds with cached data.
     *
     * @param workspaceId The UUID of the workspace
     * @param priority The priority level to filter by
     * @return Flow emitting filtered list of projects
     */
    fun getProjectsByPriority(workspaceId: String, priority: String): Flow<List<Project>>

    /**
     * Creates a new project in the workspace.
     *
     * Attempts to create the project via API first. On success, saves to Room cache.
     * On network failure or API error, queues operation to outbox for later sync.
     *
     * **Offline Behavior**: Queues to outbox, returns NetworkError.
     * **Network Behavior**: POST to /projects endpoint, validates on server.
     * **Error Handling**: Validation errors return ApiResult.Error with details.
     *
     * @param request The project creation request with title, description, etc.
     * @return ApiResult.Success with created Project, or Error/NetworkError
     * @see com.daylink.app.data.remote.models.CreateProjectRequest
     */
    suspend fun createProject(request: CreateProjectRequest): ApiResult<Project>

    /**
     * Updates an existing project with optimistic UI pattern.
     *
     * Implements optimistic update: updates Room immediately for instant UI feedback,
     * then calls API. On API success, updates Room with server response (server wins).
     * On API failure, rolls back optimistic update and queues to outbox.
     *
     * **Offline Behavior**: Keeps optimistic update, queues to outbox.
     * **Network Behavior**: PUT to /projects/{id}, server response overwrites local.
     * **Error Handling**: Rollback on failure, queues operation for retry.
     *
     * @param projectId The UUID of the project to update
     * @param request The update request with fields to modify
     * @return ApiResult.Success with updated Project, or Error/NetworkError
     */
    suspend fun updateProject(
        projectId: String,
        request: UpdateProjectRequest
    ): ApiResult<Project>

    /**
     * Deletes a project and all associated tasks.
     *
     * Performs soft delete on server (marked deleted, retained for audit).
     * Performs hard delete locally (removed from Room database).
     * Cascade deletes all tasks associated with this project.
     *
     * **Offline Behavior**: Queues to outbox, local delete deferred.
     * **Network Behavior**: DELETE to /projects/{id}.
     * **Error Handling**: On failure, queues operation for retry.
     *
     * @param projectId The UUID of the project to delete
     * @return ApiResult.Success on deletion, or Error/NetworkError
     */
    suspend fun deleteProject(projectId: String): ApiResult<Unit>

    /**
     * Archives a project by changing its status to ARCHIVED.
     *
     * Archived projects are excluded from default project lists but remain
     * accessible via filtered queries.
     *
     * **Offline Behavior**: Returns NetworkError, requires online connection.
     * **Network Behavior**: POST to /projects/{id}/archive.
     *
     * @param projectId The UUID of the project to archive
     * @return ApiResult.Success with archived Project, or Error/NetworkError
     */
    suspend fun archiveProject(projectId: String): ApiResult<Project>

    /**
     * Synchronizes projects from server for a workspace.
     *
     * Pulls latest project data from server and updates Room cache.
     * Implements server-wins conflict resolution: server data overwrites local.
     *
     * **Offline Behavior**: Returns NetworkError immediately.
     * **Network Behavior**: GET /projects?workspace_id={id}&limit=50.
     * **Conflict Resolution**: Server data always overwrites local cache.
     *
     * @param workspaceId The UUID of the workspace to sync
     * @return ApiResult.Success on sync completion, or Error/NetworkError
     */
    suspend fun syncProjects(workspaceId: String): ApiResult<Unit>

    /**
     * Retrieves project statistics including task counts by status.
     *
     * Returns aggregated task counts: total, todo, in_progress, done, archived.
     * Also includes overall project progress percentage.
     *
     * **Offline Behavior**: Returns NetworkError, requires API call.
     * **Network Behavior**: GET /projects/{id}/stats.
     *
     * @param projectId The UUID of the project
     * @return ApiResult.Success with Map of statistic keys to counts, or Error
     */
    suspend fun getProjectStats(projectId: String): ApiResult<Map<String, Int>>
}
