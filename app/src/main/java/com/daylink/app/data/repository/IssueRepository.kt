/**
 * IssueRepository.kt - Issue data access abstraction layer
 *
 * Part of the Android Native Refactoring (Feature 017) implementing the Repository Pattern
 * for issue tracking and triage workflows. This interface defines the contract for offline-first
 * issue operations with support for queue-based triage, severity/impact matrix, and
 * issue-to-task conversion.
 *
 * Architecture Layer: Data Layer - Repository Pattern
 * Dependencies: Room (local), Retrofit (remote), NetworkMonitor, OutboxDao
 *
 * Key Features:
 * - Issue queue filtering (BUGS, SUPPORT_REQUESTS, CHANGE_REQUESTS)
 * - Triage workflow (NEW → TRIAGED → ASSIGNED → RESOLVED)
 * - Severity/Impact matrix for prioritization
 * - Issue-to-task conversion with project assignment
 * - Comment system with @mentions and notifications
 * - Image attachment support via file uploads
 *
 * @since 2025-01-14
 * @see IssueRepositoryImpl for concrete implementation
 * @see com.daylink.app.data.local.dao.IssueDao for local data access
 * @see com.daylink.app.data.remote.api.IssuesApi for remote API calls
 */
package com.daylink.app.data.repository

import com.daylink.app.data.remote.models.*
import com.daylink.app.domain.models.Issue
import com.daylink.app.util.ApiResult
import kotlinx.coroutines.flow.Flow
import okhttp3.MultipartBody

/**
 * Repository interface for issue tracking and triage operations.
 *
 * This interface implements the offline-first pattern with additional support for:
 * - Queue-based issue triage (separate queues for bugs, support, change requests)
 * - Severity/Impact matrix prioritization (CRITICAL/HIGH/MEDIUM/LOW × HIGH/MEDIUM/LOW)
 * - Workflow state management (NEW → TRIAGED → ASSIGNED → RESOLVED)
 * - Issue-to-task conversion for project management integration
 * - Collaborative commenting with @mentions
 *
 * **Triage Workflow**:
 * Issues progress through standardized workflow states:
 * 1. NEW: Just created, awaiting triage
 * 2. TRIAGED: Severity and impact assigned by team lead
 * 3. ASSIGNED: Assigned to specific developer
 * 4. IN_PROGRESS: Developer actively working on issue
 * 5. RESOLVED: Converted to task or marked resolved
 *
 * **Severity/Impact Matrix**:
 * - Severity: How serious is the problem? (CRITICAL, HIGH, MEDIUM, LOW)
 * - Impact: How many users affected? (HIGH, MEDIUM, LOW)
 * - Priority = f(Severity, Impact) calculated server-side
 *
 * **Thread Safety**: All suspend functions safe to call from any coroutine context.
 * Flow emissions occur on the database query dispatcher.
 *
 * @since 2025-01-14
 */
interface IssueRepository {

    /**
     * Retrieves all issues in a workspace from local database.
     *
     * Queries Room database for reactive issue list updates across all queues.
     *
     * **Offline Behavior**: Always available, queries local Room database
     *
     * @param workspaceId UUID of the workspace
     * @return Flow emitting issue lists on database changes
     */
    fun getIssuesByWorkspace(workspaceId: String): Flow<List<Issue>>

    /**
     * Retrieves a single issue by ID from local database.
     *
     * Returns Flow for reactive updates when issue changes.
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param issueId UUID of the issue
     * @return Flow emitting Issue or null on database changes
     */
    fun getIssueById(workspaceId: String, issueId: String): Flow<Issue?>

    /**
     * Retrieves issues filtered by queue type.
     *
     * Separates issues into dedicated queues for workflow management:
     * - BUGS: Software defects and errors
     * - SUPPORT_REQUESTS: User support tickets and questions
     * - CHANGE_REQUESTS: Feature requests and enhancements
     *
     * @param workspaceId UUID of the workspace
     * @param queue Queue type filter (BUGS, SUPPORT_REQUESTS, CHANGE_REQUESTS)
     * @return Flow emitting filtered issue lists
     */
    fun getIssuesByQueue(workspaceId: String, queue: String): Flow<List<Issue>>

    /**
     * Retrieves issues filtered by workflow status.
     *
     * **Status Values**: NEW, TRIAGED, ASSIGNED, IN_PROGRESS, RESOLVED, CLOSED
     *
     * @param workspaceId UUID of the workspace
     * @param status Issue status filter
     * @return Flow emitting filtered issue lists
     */
    fun getIssuesByStatus(workspaceId: String, status: String): Flow<List<Issue>>

    /**
     * Retrieves issues filtered by severity level.
     *
     * **Severity Levels**: CRITICAL, HIGH, MEDIUM, LOW
     *
     * @param workspaceId UUID of the workspace
     * @param severity Severity level filter
     * @return Flow emitting filtered issue lists
     */
    fun getIssuesBySeverity(workspaceId: String, severity: String): Flow<List<Issue>>

    /**
     * Retrieves issues assigned to a specific user.
     *
     * Used for assignee workload views and "My Issues" lists.
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param assigneeId UUID of the assigned user
     * @return Flow emitting assigned issue lists
     */
    fun getIssuesByAssignee(workspaceId: String, assigneeId: String): Flow<List<Issue>>

    /**
     * Retrieves NEW issues awaiting triage.
     *
     * Convenience method filtering issues with status=NEW.
     * Used for triage queue dashboards.
     *
     * @param workspaceId UUID of the workspace
     * @return Flow emitting new issue lists
     */
    fun getNewIssues(workspaceId: String): Flow<List<Issue>>

    /**
     * Retrieves issues sorted by severity (CRITICAL → HIGH → MEDIUM → LOW).
     *
     * Used for team lead prioritization views and executive dashboards.
     *
     * @param workspaceId UUID of the workspace
     * @return Flow emitting severity-sorted issue lists
     */
    fun getIssuesSortedBySeverity(workspaceId: String): Flow<List<Issue>>

    /**
     * Creates a new issue with offline-first resilience.
     *
     * **Implementation Flow**:
     * 1. If online: Attempt API call with server-side validation
     * 2. On API success: Save response to Room cache
     * 3. On API failure or offline: Queue operation to outbox for later retry
     *
     * @param request Issue creation request with title, description, queue, workspace_id
     * @return ApiResult.Success with created issue, or Error/NetworkError
     */
    suspend fun createIssue(request: CreateIssueRequest): ApiResult<Issue>

    /**
     * Updates an existing issue.
     *
     * Supports partial updates - only provided fields are modified.
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param issueId UUID of the issue to update
     * @param request Update request with fields to modify
     * @return ApiResult.Success with updated issue, or Error/NetworkError
     */
    suspend fun updateIssue(workspaceId: String, issueId: String, request: UpdateIssueRequest): ApiResult<Issue>

    /**
     * Updates issue status only (lightweight endpoint).
     *
     * Optimized for workflow state transitions without modifying other fields.
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param issueId UUID of the issue
     * @param request Status update request
     * @return ApiResult.Success with updated issue, or Error/NetworkError
     */
    suspend fun updateIssueStatus(
        workspaceId: String,
        issueId: String,
        request: UpdateIssueStatusRequest
    ): ApiResult<Issue>

    /**
     * Triages issue by assigning severity and impact.
     *
     * Updates status to TRIAGED automatically. Server calculates priority
     * from severity×impact matrix.
     *
     * **Triage Matrix**:
     * - CRITICAL×HIGH = P0 (immediate action)
     * - HIGH×HIGH = P1 (urgent)
     * - MEDIUM×MEDIUM = P2 (normal)
     * - LOW×LOW = P3 (backlog)
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param issueId UUID of the issue
     * @param severity Severity level (CRITICAL, HIGH, MEDIUM, LOW)
     * @param impact Impact level (HIGH, MEDIUM, LOW)
     * @return ApiResult.Success with triaged issue, or Error/NetworkError
     */
    suspend fun triageIssue(
        workspaceId: String,
        issueId: String,
        severity: String,
        impact: String
    ): ApiResult<Issue>

    /**
     * Assigns issue to a user.
     *
     * Updates status to ASSIGNED automatically and sets assignee_id.
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param issueId UUID of the issue
     * @param request Assignment request with assignee_id
     * @return ApiResult.Success with assigned issue, or Error/NetworkError
     */
    suspend fun assignIssue(workspaceId: String, issueId: String, request: AssignIssueRequest): ApiResult<Issue>

    /**
     * Converts issue to task in a project.
     *
     * Creates task via TasksApi and links issue to task. Updates issue
     * with task_id and sets status=RESOLVED.
     *
     * **Integration**: Issue remains in database for audit trail, linked to task
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param issueId UUID of the issue
     * @param request Conversion request with project_id, task title/description
     * @return ApiResult.Success with created task, or Error/NetworkError
     */
    suspend fun convertIssueToTask(
        workspaceId: String,
        issueId: String,
        request: ConvertIssueRequest
    ): ApiResult<com.daylink.app.domain.models.Task>

    /**
     * Deletes an issue from server and local database.
     *
     * Server performs soft delete (retained for audit).
     * Local database performs hard delete.
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param issueId UUID of the issue to delete
     * @return ApiResult.Success on deletion, or Error/NetworkError
     */
    suspend fun deleteIssue(workspaceId: String, issueId: String): ApiResult<Unit>

    /**
     * Adds comment to an issue.
     *
     * Parses @mentions in comment body and triggers notifications to mentioned users.
     * Supports Markdown formatting.
     *
     * **@Mentions**: Use @username syntax to mention users (triggers notification)
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param issueId UUID of the issue
     * @param request Comment creation request with content and mentions
     * @return ApiResult.Success on comment added, or Error/NetworkError
     */
    suspend fun addComment(workspaceId: String, issueId: String, request: CreateCommentRequest): ApiResult<Unit>

    /**
     * Retrieves comments for an issue from local database.
     *
     * Returns Flow for reactive comment list updates.
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param issueId UUID of the issue
     * @return Flow emitting comment lists
     */
    fun getComments(workspaceId: String, issueId: String): Flow<List<CommentResponse>>

    /**
     * Uploads image attachment to issue.
     *
     * Supports image files for screenshots, diagrams, error messages.
     * Server returns attachment URL for embedding in issue description.
     *
     * **Supported Formats**: PNG, JPG, GIF (max 5MB)
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param issueId UUID of the issue
     * @param file Multipart file upload
     * @return ApiResult.Success with attachment URL, or Error/NetworkError
     */
    suspend fun uploadAttachment(
        workspaceId: String,
        issueId: String,
        file: MultipartBody.Part
    ): ApiResult<String>  // Returns attachment URL

    /**
     * Synchronizes issues from server for a workspace.
     *
     * Fetches up to 50 issues from server and updates local Room cache.
     * Uses server-wins conflict resolution.
     *
     * @param workspaceId UUID of the workspace to sync
     * @return ApiResult.Success on sync completion, or Error/NetworkError
     */
    suspend fun syncIssues(workspaceId: String): ApiResult<Unit>

    /**
     * Counts issues by status for statistics.
     *
     * Used for triage dashboard metrics and status distribution charts.
     *
     * @param workspaceId UUID of the workspace
     * @param status Issue status to count
     * @return Number of issues in specified status
     */
    suspend fun countIssuesByStatus(workspaceId: String, status: String): Int
}
