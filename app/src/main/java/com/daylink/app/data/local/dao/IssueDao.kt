package com.daylink.app.data.local.dao

import androidx.room.*
import com.daylink.app.data.local.entities.IssueEntity
import kotlinx.coroutines.flow.Flow

/**
 * IssueDao - Data Access Object for IssueEntity
 *
 * Provides queries for:
 * - Fetching issues by workspace with filtering (queue, status, severity)
 * - Triage workflow support (status transitions)
 * - CRUD operations with reactive updates
 * - Assignee filtering and sorting
 */
@Dao
interface IssueDao {

    /**
     * Get all issues in a workspace, ordered by newest first
     */
    @Query("SELECT * FROM issues WHERE workspace_id = :workspaceId ORDER BY created_at DESC")
    fun getByWorkspace(workspaceId: String): Flow<List<IssueEntity>>

    /**
     * Get a single issue by ID (suspend for one-time fetch)
     * Note: Single-item lookup doesn't require workspace filter for efficiency
     */
    @Query("SELECT * FROM issues WHERE id = :issueId")
    suspend fun getById(issueId: String): IssueEntity?

    /**
     * Get a single issue by ID as Flow (reactive updates)
     * Note: Single-item lookup doesn't require workspace filter for efficiency
     */
    @Query("SELECT * FROM issues WHERE id = :issueId")
    fun getByIdFlow(issueId: String): Flow<IssueEntity?>

    /**
     * Get issues by queue
     */
    @Query("SELECT * FROM issues WHERE workspace_id = :workspaceId AND queue = :queue ORDER BY created_at DESC")
    fun getByQueue(workspaceId: String, queue: String): Flow<List<IssueEntity>>

    /**
     * Get issues by status
     */
    @Query("SELECT * FROM issues WHERE workspace_id = :workspaceId AND status = :status ORDER BY created_at DESC")
    fun getByStatus(workspaceId: String, status: String): Flow<List<IssueEntity>>

    /**
     * Get issues by severity
     */
    @Query("SELECT * FROM issues WHERE workspace_id = :workspaceId AND severity = :severity ORDER BY created_at DESC")
    fun getBySeverity(workspaceId: String, severity: String): Flow<List<IssueEntity>>

    /**
     * Get issues by assignee (workspace-scoped for security)
     */
    @Query("SELECT * FROM issues WHERE workspace_id = :workspaceId AND assignee_id = :assigneeId ORDER BY severity DESC, created_at DESC")
    fun getByAssignee(workspaceId: String, assigneeId: String): Flow<List<IssueEntity>>

    /**
     * Get NEW issues for triage (status = NEW)
     */
    @Query("SELECT * FROM issues WHERE workspace_id = :workspaceId AND status = 'NEW' ORDER BY severity DESC, created_at ASC")
    fun getNewIssues(workspaceId: String): Flow<List<IssueEntity>>

    /**
     * Get issues filtered by queue and status
     */
    @Query("SELECT * FROM issues WHERE workspace_id = :workspaceId AND queue = :queue AND status = :status ORDER BY created_at DESC")
    fun getByQueueAndStatus(workspaceId: String, queue: String, status: String): Flow<List<IssueEntity>>

    /**
     * Get issues sorted by severity (for team lead view)
     */
    @Query("""
        SELECT * FROM issues
        WHERE workspace_id = :workspaceId
        ORDER BY
            CASE severity
                WHEN 'CRITICAL' THEN 1
                WHEN 'HIGH' THEN 2
                WHEN 'MEDIUM' THEN 3
                WHEN 'LOW' THEN 4
            END,
            created_at DESC
    """)
    fun getSortedBySeverity(workspaceId: String): Flow<List<IssueEntity>>

    /**
     * Insert or replace issue
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(issue: IssueEntity)

    /**
     * Insert multiple issues (for bulk sync)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(issues: List<IssueEntity>)

    /**
     * Update existing issue
     */
    @Update
    suspend fun update(issue: IssueEntity)

    /**
     * Update issue status (for triage workflow)
     */
    @Query("UPDATE issues SET status = :status, updated_at = :updatedAt WHERE id = :issueId")
    suspend fun updateStatus(issueId: String, status: String, updatedAt: Long)

    /**
     * Update issue severity and impact (for triage)
     */
    @Query("UPDATE issues SET severity = :severity, impact = :impact, updated_at = :updatedAt WHERE id = :issueId")
    suspend fun updateSeverityAndImpact(issueId: String, severity: String, impact: String, updatedAt: Long)

    /**
     * Assign issue to user
     */
    @Query("UPDATE issues SET assignee_id = :assigneeId, status = 'ASSIGNED', updated_at = :updatedAt WHERE id = :issueId")
    suspend fun assignToUser(issueId: String, assigneeId: String, updatedAt: Long)

    /**
     * Link issue to task (when converted)
     */
    @Query("UPDATE issues SET task_id = :taskId, status = 'RESOLVED', updated_at = :updatedAt WHERE id = :issueId")
    suspend fun linkToTask(issueId: String, taskId: String, updatedAt: Long)

    /**
     * Delete issue
     */
    @Delete
    suspend fun delete(issue: IssueEntity)

    /**
     * Delete issue by ID
     */
    @Query("DELETE FROM issues WHERE id = :issueId")
    suspend fun deleteById(issueId: String)

    /**
     * Count issues in workspace
     */
    @Query("SELECT COUNT(*) FROM issues WHERE workspace_id = :workspaceId")
    suspend fun countByWorkspace(workspaceId: String): Int

    /**
     * Count issues by status
     */
    @Query("SELECT COUNT(*) FROM issues WHERE workspace_id = :workspaceId AND status = :status")
    suspend fun countByStatus(workspaceId: String, status: String): Int
}
