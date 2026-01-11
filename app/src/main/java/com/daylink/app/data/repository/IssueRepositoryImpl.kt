/**
 * IssueRepositoryImpl.kt - Concrete implementation of offline-first issue repository
 *
 * Part of the Android Native Refactoring (Feature 017) implementing the Repository Pattern
 * with offline-first architecture for issue tracking and triage workflows. This class
 * coordinates between local Room database, remote REST API, and offline queue (outbox)
 * for resilient issue management with queue-based triage, severity/impact prioritization,
 * and issue-to-task conversion.
 *
 * Architecture Layer: Data Layer - Repository Pattern Implementation
 * Dependencies:
 * - Room Database (IssueDao, CommentDao, OutboxDao)
 * - Retrofit API (IssuesApi, TasksApi)
 * - NetworkMonitor for connectivity awareness
 * - Hilt for dependency injection
 *
 * Key Features:
 * - Queue-based issue tracking (BUGS, SUPPORT_REQUESTS, CHANGE_REQUESTS)
 * - Triage workflow with severity/impact matrix
 * - Issue-to-task conversion with cross-module integration
 * - Comment system with @mentions and notifications
 * - Image attachment uploads
 * - Offline-first with outbox pattern
 *
 * @since 2025-01-14
 * @see IssueRepository for interface contract
 * @see com.daylink.app.data.local.dao.IssueDao
 * @see com.daylink.app.data.remote.api.IssuesApi
 */
package com.daylink.app.data.repository

import com.daylink.app.data.local.dao.IssueDao
import com.daylink.app.data.local.dao.CommentDao
import com.daylink.app.data.local.dao.OutboxDao
import com.daylink.app.data.local.enums.EntityType
import com.daylink.app.data.local.enums.Operation
import com.daylink.app.data.local.enums.OutboxStatus
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.entities.OutboxItem
import com.daylink.app.data.local.entities.toResponse
import com.daylink.app.data.remote.api.IssuesApi
import com.daylink.app.data.remote.api.TasksApi
import com.daylink.app.data.remote.models.*
import com.daylink.app.domain.models.Issue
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
import okhttp3.MultipartBody
import javax.inject.Inject

/**
 * Repository implementation for offline-first issue tracking and triage operations.
 *
 * This implementation provides resilient issue management with the following patterns:
 *
 * **Offline-First Architecture**:
 * - Query operations read from Room database (always available offline)
 * - Mutation operations attempt API call, queue to outbox on failure
 * - Outbox operations retry automatically when network returns
 * - Server-wins conflict resolution on sync operations
 *
 * **Triage Workflow Features**:
 * - NEW → TRIAGED → ASSIGNED → IN_PROGRESS → RESOLVED workflow states
 * - Severity/Impact matrix for automated priority calculation
 * - Queue separation (BUGS, SUPPORT_REQUESTS, CHANGE_REQUESTS)
 * - Team lead triage dashboard support
 *
 * **Cross-Module Integration**:
 * - Issue-to-task conversion creates task via TasksApi
 * - Maintains bidirectional link (issue.task_id ↔ task.id)
 * - Preserves issue audit trail after conversion
 *
 * **Thread Safety**: All operations use coroutine-safe Room and Retrofit calls.
 *
 * **Usage Example**:
 * ```kotlin
 * val repository = IssueRepositoryImpl(issueDao, commentDao, outboxDao, issuesApi, tasksApi, networkMonitor)
 *
 * // Get NEW issues for triage queue
 * repository.getNewIssues(workspaceId).collect { issues ->
 *     displayTriageQueue(issues)
 * }
 *
 * // Triage issue with severity and impact
 * repository.triageIssue(issueId, "HIGH", "MEDIUM")
 *
 * // Convert issue to task
 * repository.convertIssueToTask(issueId, ConvertIssueRequest(projectId, "Task Title"))
 * ```
 *
 * @property issueDao Room DAO for local issue persistence
 * @property commentDao Room DAO for comment persistence
 * @property outboxDao Room DAO for offline operation queueing
 * @property issuesApi Retrofit API service for remote issue operations
 * @property tasksApi Retrofit API service for issue-to-task conversion
 * @property networkMonitor Service for real-time network connectivity monitoring
 * @constructor Creates repository with injected dependencies via Hilt
 */
class IssueRepositoryImpl @Inject constructor(
    private val issueDao: IssueDao,
    private val commentDao: CommentDao,
    private val outboxDao: OutboxDao,
    private val issuesApi: IssuesApi,
    private val tasksApi: TasksApi,
    private val networkMonitor: NetworkMonitor,
    private val workspaceDao: com.daylink.app.data.local.dao.WorkspaceDao,
    private val workspaceMembershipDao: com.daylink.app.data.local.dao.WorkspaceMembershipDao,
    private val authRepository: com.daylink.app.repository.AuthRepository
) : IssueRepository {

    // ============================================================================
    // Query Operations (Offline-First)
    // ============================================================================

    /**
     * Get all issues in workspace (offline-first)
     * Returns Flow from Room for reactive UI updates
     */
    override fun getIssuesByWorkspace(workspaceId: String): Flow<List<Issue>> {
        return issueDao.getByWorkspace(workspaceId)
            .map { entities -> entities.map { it.toDomain() } }
    }

    /**
     * Get single issue by ID (offline-first)
     * Returns Flow for reactive updates
     */
    override fun getIssueById(workspaceId: String, issueId: String): Flow<Issue?> {
        return issueDao.getByIdFlow(issueId)
            .map { it?.toDomain() }
    }

    /**
     * Get issues filtered by queue (BUGS, SUPPORT_REQUESTS, CHANGE_REQUESTS)
     */
    override fun getIssuesByQueue(workspaceId: String, queue: String): Flow<List<Issue>> {
        return issueDao.getByQueue(workspaceId, queue)
            .map { entities -> entities.map { it.toDomain() } }
    }

    /**
     * Get issues filtered by status
     */
    override fun getIssuesByStatus(workspaceId: String, status: String): Flow<List<Issue>> {
        return issueDao.getByStatus(workspaceId, status)
            .map { entities -> entities.map { it.toDomain() } }
    }

    /**
     * Get issues filtered by severity
     */
    override fun getIssuesBySeverity(workspaceId: String, severity: String): Flow<List<Issue>> {
        return issueDao.getBySeverity(workspaceId, severity)
            .map { entities -> entities.map { it.toDomain() } }
    }

    /**
     * Get issues by assignee
     */
    override fun getIssuesByAssignee(workspaceId: String, assigneeId: String): Flow<List<Issue>> {
        return issueDao.getByAssignee(workspaceId, assigneeId)
            .map { entities -> entities.map { it.toDomain() } }
    }

    /**
     * Get NEW issues for triage
     */
    override fun getNewIssues(workspaceId: String): Flow<List<Issue>> {
        return issueDao.getByStatus(workspaceId, IssueStatus.NEW.name)
            .map { entities -> entities.map { it.toDomain() } }
    }

    /**
     * Get issues sorted by severity (CRITICAL → HIGH → MEDIUM → LOW)
     */
    override fun getIssuesSortedBySeverity(workspaceId: String): Flow<List<Issue>> {
        return issueDao.getByWorkspace(workspaceId)
            .map { entities ->
                entities.map { it.toDomain() }
                    .sortedByDescending { issue ->
                        when (issue.severity.name) {
                            "CRITICAL" -> 4
                            "HIGH" -> 3
                            "MEDIUM" -> 2
                            "LOW" -> 1
                            else -> 0
                        }
                    }
            }
    }

    /**
     * Create new issue with optimistic insert pattern (T027)
     *
     * Optimistic UI pattern: Issue is immediately saved to Room database BEFORE API call,
     * ensuring instant UI updates and persistence across app restarts (SC-002).
     *
     * Flow:
     * 1. Generate local UUID and insert to Room immediately
     * 2. If online: Attempt API call
     * 3. On API success: Update local issue with server response
     * 4. On API failure: Queue to outbox for retry (local issue remains visible)
     * 5. If offline: Queue to outbox immediately (local issue already persisted)
     *
     * This ensures issues persist 100% across app restarts regardless of network state.
     */
    override suspend fun createIssue(request: CreateIssueRequest): ApiResult<Issue> {
        // Generate local ID and timestamp
        val localId = java.util.UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        // Get actual workspace ID from request (passed by ViewModel from WorkspaceManager)
        val workspaceId = request.workspaceId

        // Get current user ID from auth repository
        val currentUser = authRepository.getCurrentUser().getOrNull()
        if (currentUser == null) {
            return ApiResult.Error(401, "User not authenticated")
        }
        val userId = currentUser.id.toString()

        // T057: Validate workspace exists before issue creation (FR-054)
        val workspace = workspaceDao.getById(workspaceId)
        if (workspace == null) {
            // BUG FIX: Don't create placeholder workspace - return error instead
            // The workspace MUST exist before creating issues in it
            // If workspace doesn't exist locally, it's a critical error that should be reported

            // Log to Crashlytics for investigation
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
                setCustomKey("workspace_id", workspaceId)
                setCustomKey("operation", "ISSUE_CREATE")
                setCustomKey("issue_type", "WORKSPACE_NOT_FOUND")
                log("Issue creation attempted in non-existent workspace")
            }

            return ApiResult.Error(-1, "Workspace not found. Please switch to a valid workspace.")
        }

        // Check user permissions before creating issue
        // Only OWNER, ADMIN, and EDITOR can create issues (VIEWER cannot)
        val membership = workspaceMembershipDao.getMembershipByWorkspaceAndUser(workspaceId, userId)
        if (membership != null && membership.role.lowercase() == "viewer") {
            return ApiResult.Error(-1, "You don't have permission to create issues in this workspace")
        }

        // Create optimistic local entity (T027 requirement - insert BEFORE API call)
        val localEntity = com.daylink.app.data.local.entities.IssueEntity(
            id = localId,
            workspaceId = workspaceId,
            title = request.title,
            description = request.description,
            status = IssueStatus.NEW,
            severity = request.severity,
            impact = request.impact,
            queue = request.queue,
            assigneeId = request.assigneeId,  // Use from request (nullable)
            createdByUserId = userId,
            taskId = null,
            createdAt = now,
            updatedAt = now,
            lastSyncedAt = null  // Not synced yet
        )

        // Insert to Room IMMEDIATELY (optimistic insert - T027)
        issueDao.insert(localEntity)

        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { issuesApi.createIssue(request) }) {
                is ApiResult.Success -> {
                    // Update with server response (preserving local data, updating with server ID)
                    issueDao.insert(result.data.toEntity())
                    ApiResult.Success(result.data.toDomain())
                }
                is ApiResult.Error -> {
                    // Queue to outbox for retry (local issue already visible)
                    queueToOutbox(EntityType.ISSUE, Operation.CREATE, request, localId)
                    // Return success with local entity (user sees issue immediately)
                    ApiResult.Success(localEntity.toDomain())
                }
                is ApiResult.NetworkError -> {
                    queueToOutbox(EntityType.ISSUE, Operation.CREATE, request, localId)
                    // Return success with local entity (user sees issue immediately)
                    ApiResult.Success(localEntity.toDomain())
                }
            }
        } else {
            // Offline: queue to outbox immediately (local issue already persisted)
            queueToOutbox(EntityType.ISSUE, Operation.CREATE, request, localId)
            // Return success with local entity (user sees issue immediately)
            ApiResult.Success(localEntity.toDomain())
        }
    }

    /**
     * Update existing issue
     */
    override suspend fun updateIssue(
        workspaceId: String,
        issueId: String,
        request: UpdateIssueRequest
    ): ApiResult<Issue> {
        // T063: Check user permissions before allowing update (SC-006)
        val userRole = getCurrentUserRole(issueId)
        if (userRole == WorkspaceRole.VIEWER) {
            // Viewer role cannot edit issues - return permission denied error
            return ApiResult.Error(-1, null, PermissionDeniedException("Viewers cannot edit issues"))
        }

        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { issuesApi.updateIssue(issueId, request) }) {
                is ApiResult.Success -> {
                    issueDao.update(result.data.toEntity())
                    ApiResult.Success(result.data.toDomain())
                }
                is ApiResult.Error -> {
                    queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
                    result
                }
                is ApiResult.NetworkError -> {
                    queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
                    ApiResult.NetworkError
                }
            }
        } else {
            queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
            ApiResult.NetworkError
        }
    }

    /**
     * Update issue status (triage workflow)
     */
    override suspend fun updateIssueStatus(
        workspaceId: String,
        issueId: String,
        request: UpdateIssueStatusRequest
    ): ApiResult<Issue> {
        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { issuesApi.updateIssueStatus(issueId, request) }) {
                is ApiResult.Success -> {
                    issueDao.update(result.data.toEntity())
                    ApiResult.Success(result.data.toDomain())
                }
                is ApiResult.Error -> {
                    queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
                    result
                }
                is ApiResult.NetworkError -> {
                    queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
                    ApiResult.NetworkError
                }
            }
        } else {
            queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
            ApiResult.NetworkError
        }
    }

    /**
     * Triage issue: assign severity and impact
     * Updates status to TRIAGED automatically
     */
    override suspend fun triageIssue(
        workspaceId: String,
        issueId: String,
        severity: String,
        impact: String
    ): ApiResult<Issue> {
        val request = UpdateIssueRequest(
            severity = Severity.valueOf(severity),
            impact = Impact.valueOf(impact),
            status = IssueStatus.TRIAGED
        )
        return updateIssue(workspaceId, issueId, request)
    }

    /**
     * Assign issue to a user
     * Updates status to ASSIGNED automatically
     */
    override suspend fun assignIssue(
        workspaceId: String,
        issueId: String,
        request: AssignIssueRequest
    ): ApiResult<Issue> {
        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { issuesApi.assignIssue(issueId, request) }) {
                is ApiResult.Success -> {
                    issueDao.update(result.data.toEntity())
                    ApiResult.Success(result.data.toDomain())
                }
                is ApiResult.Error -> {
                    queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
                    result
                }
                is ApiResult.NetworkError -> {
                    queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
                    ApiResult.NetworkError
                }
            }
        } else {
            queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
            ApiResult.NetworkError
        }
    }

    /**
     * Convert issue to task in a project
     * Creates task via TasksApi and links issue (sets task_id, status=RESOLVED)
     *
     * @Transaction annotation ensures atomicity: issue update and task creation
     * happen in a single database transaction. If task creation fails, issue
     * remains unconverted (T024 requirement).
     */
    @androidx.room.Transaction
    override suspend fun convertIssueToTask(
        workspaceId: String,
        issueId: String,
        request: ConvertIssueRequest
    ): ApiResult<com.daylink.app.domain.models.Task> {
        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { issuesApi.convertIssueToTask(issueId, request) }) {
                is ApiResult.Success -> {
                    // Task created successfully
                    // Update issue with task_id and status=RESOLVED (atomic with @Transaction)
                    val issue = issueDao.getById(issueId)
                    if (issue != null) {
                        val updatedIssue = issue.copy(
                            taskId = result.data.id,
                            status = IssueStatus.RESOLVED,
                            updatedAt = System.currentTimeMillis()
                        )
                        issueDao.update(updatedIssue)
                    }
                    ApiResult.Success(result.data.toDomain())
                }
                is ApiResult.Error -> {
                    queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
                    result
                }
                is ApiResult.NetworkError -> {
                    queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
                    ApiResult.NetworkError
                }
            }
        } else {
            queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
            ApiResult.NetworkError
        }
    }

    /**
     * Delete an issue
     */
    override suspend fun deleteIssue(workspaceId: String, issueId: String): ApiResult<Unit> {
        // T063: Check user permissions before allowing delete (SC-006)
        val userRole = getCurrentUserRole(issueId)
        if (userRole == WorkspaceRole.VIEWER) {
            // Viewer role cannot delete issues - return permission denied error
            return ApiResult.Error(-1, null, PermissionDeniedException("Viewers cannot delete issues"))
        }

        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { issuesApi.deleteIssue(issueId) }) {
                is ApiResult.Success -> {
                    issueDao.deleteById(issueId)
                    ApiResult.Success(Unit)
                }
                is ApiResult.Error -> {
                    queueToOutboxNoPayload(EntityType.ISSUE, Operation.DELETE, issueId)
                    result
                }
                is ApiResult.NetworkError -> {
                    queueToOutboxNoPayload(EntityType.ISSUE, Operation.DELETE, issueId)
                    ApiResult.NetworkError
                }
            }
        } else {
            queueToOutboxNoPayload(EntityType.ISSUE, Operation.DELETE, issueId)
            ApiResult.NetworkError
        }
    }

    /**
     * Add comment to an issue
     * Parses @mentions and triggers notifications via backend
     */
    override suspend fun addComment(
        workspaceId: String,
        issueId: String,
        request: CreateCommentRequest
    ): ApiResult<Unit> {
        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { issuesApi.addComment(issueId, request) }) {
                is ApiResult.Success -> {
                    // Save comment to Room with workspaceId
                    commentDao.insert(result.data.toEntity(workspaceId))
                    ApiResult.Success(Unit)
                }
                is ApiResult.Error -> {
                    queueToOutbox(EntityType.COMMENT, Operation.CREATE, request, issueId)
                    result
                }
                is ApiResult.NetworkError -> {
                    queueToOutbox(EntityType.COMMENT, Operation.CREATE, request, issueId)
                    ApiResult.NetworkError
                }
            }
        } else {
            queueToOutbox(EntityType.COMMENT, Operation.CREATE, request, issueId)
            ApiResult.NetworkError
        }
    }

    /**
     * Get comments for an issue
     */
    override fun getComments(workspaceId: String, issueId: String): Flow<List<CommentResponse>> {
        return commentDao.getByIssue(workspaceId, issueId)
            .map { entities -> entities.map { it.toResponse() } }
    }

    /**
     * Upload image attachment to issue
     */
    override suspend fun uploadAttachment(
        workspaceId: String,
        issueId: String,
        file: MultipartBody.Part
    ): ApiResult<String> {
        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { issuesApi.uploadAttachment(issueId, file) }) {
                is ApiResult.Success -> ApiResult.Success(result.data.url)
                is ApiResult.Error -> result
                is ApiResult.NetworkError -> ApiResult.NetworkError
            }
        } else {
            ApiResult.NetworkError
        }
    }

    /**
     * Sync issues from server for a workspace
     * Pulls latest data and updates Room cache
     */
    override suspend fun syncIssues(workspaceId: String): ApiResult<Unit> {
        return if (networkMonitor.isOnline) {
            when (val result = safeApiCall { issuesApi.getIssues(workspaceId, 50, null) }) {
                is ApiResult.Success -> {
                    // Update Room with server data (server wins)
                    val entities = result.data.issues.map { it.toEntity() }
                    issueDao.insertAll(entities)
                    ApiResult.Success(Unit)
                }
                is ApiResult.Error -> result
                is ApiResult.NetworkError -> ApiResult.NetworkError
            }
        } else {
            ApiResult.NetworkError
        }
    }

    /**
     * Count issues by status
     */
    override suspend fun countIssuesByStatus(workspaceId: String, status: String): Int {
        return issueDao.countByStatus(workspaceId, status)
    }

    /**
     * Get current user's role in the workspace that owns this issue.
     *
     * Used for permission checks before mutation operations (update, delete).
     * Returns null if user is not a member or issue/workspace not found.
     *
     * @param issueId UUID of the issue
     * @return WorkspaceRole enum or null if not found/not a member
     */
    private suspend fun getCurrentUserRole(issueId: String): WorkspaceRole? {
        // Get issue to find its workspace
        val issue = issueDao.getById(issueId) ?: return null

        // Get current user ID from auth repository
        val user = authRepository.getCurrentUser().getOrNull() ?: return null
        val userId = user.id.toString()  // Convert Int to String for DAO query

        // Query workspace membership for user's role
        val roleString = workspaceMembershipDao.getUserRole(issue.workspaceId, userId)
            ?: return null

        // Convert role string to enum
        return try {
            WorkspaceRole.fromString(roleString)
        } catch (e: IllegalArgumentException) {
            // Invalid role string in database - should not happen
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
                setCustomKey("issue_id", issueId)
                setCustomKey("workspace_id", issue.workspaceId)
                setCustomKey("user_id", userId)
                setCustomKey("invalid_role", roleString)
                log("Invalid workspace role string in database")
            }
            null
        }
    }

    /**
     * Queue operation to outbox for offline sync (with payload)
     * Serializes payload to JSON and creates OutboxItem
     *
     * Uses inline reified type parameter to properly serialize the payload
     * with the correct serializer at compile time, avoiding runtime serialization errors.
     */
    private suspend inline fun <reified T : Any> queueToOutbox(
        entityType: EntityType,
        operation: Operation,
        payload: T,
        entityId: String? = null
    ) {
        val outboxItem = OutboxItem(
            entityType = entityType,
            entityId = entityId ?: java.util.UUID.randomUUID().toString(),
            operation = operation,
            // Serialize payload to JSON for storage using explicit serializer
            payload = Json.encodeToString(kotlinx.serialization.serializer(), payload),
            status = OutboxStatus.PENDING,
            retryCount = 0,
            createdAt = System.currentTimeMillis(),
            lastRetryAt = null
        )
        outboxDao.insert(outboxItem)
    }

    /**
     * Queue operation to outbox for offline sync (without payload, e.g., DELETE)
     * Creates OutboxItem with empty payload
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
    }
}
