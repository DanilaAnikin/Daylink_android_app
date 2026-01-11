package com.daylink.app.data.local.dao

import androidx.room.*
import com.daylink.app.data.local.entities.CommentEntity
import kotlinx.coroutines.flow.Flow

/**
 * CommentDao - Data Access Object for CommentEntity
 *
 * Part of Feature 019: Workspace scoping added to all queries
 *
 * Provides queries for:
 * - Fetching comments by workspace, issue, or project
 * - Mention tracking for notifications
 * - CRUD operations with reactive updates
 * - Workspace-scoped queries for data isolation
 */
@Dao
interface CommentDao {

    /**
     * Get all comments in a workspace, ordered by most recent
     * Used for workspace-wide activity views
     */
    @Query("SELECT * FROM comments WHERE workspace_id = :workspaceId ORDER BY created_at DESC")
    fun getByWorkspace(workspaceId: String): Flow<List<CommentEntity>>

    /**
     * Get all comments for an issue, ordered chronologically
     * Includes workspace_id for data isolation
     */
    @Query("SELECT * FROM comments WHERE workspace_id = :workspaceId AND issue_id = :issueId ORDER BY created_at ASC")
    fun getByIssue(workspaceId: String, issueId: String): Flow<List<CommentEntity>>

    /**
     * Get all comments for a project, ordered chronologically
     * Includes workspace_id for data isolation
     */
    @Query("SELECT * FROM comments WHERE workspace_id = :workspaceId AND project_id = :projectId ORDER BY created_at ASC")
    fun getByProject(workspaceId: String, projectId: String): Flow<List<CommentEntity>>

    /**
     * Get a single comment by ID
     * Includes workspace_id for data isolation
     */
    @Query("SELECT * FROM comments WHERE workspace_id = :workspaceId AND id = :commentId")
    suspend fun getById(workspaceId: String, commentId: String): CommentEntity?

    /**
     * Get comments by user (author) in workspace
     */
    @Query("SELECT * FROM comments WHERE workspace_id = :workspaceId AND user_id = :userId ORDER BY created_at DESC")
    fun getByUser(workspaceId: String, userId: String): Flow<List<CommentEntity>>

    /**
     * Get comments that mention a specific user (workspace-scoped)
     * Note: mentions is a comma-separated list, so we use LIKE with wildcards
     */
    @Query("SELECT * FROM comments WHERE workspace_id = :workspaceId AND mentions LIKE '%' || :userId || '%' ORDER BY created_at DESC")
    fun getByMentionedUser(workspaceId: String, userId: String): Flow<List<CommentEntity>>

    /**
     * Insert or replace comment
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(comment: CommentEntity)

    /**
     * Insert multiple comments (for bulk sync)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(comments: List<CommentEntity>)

    /**
     * Update existing comment
     */
    @Update
    suspend fun update(comment: CommentEntity)

    /**
     * Delete comment
     */
    @Delete
    suspend fun delete(comment: CommentEntity)

    /**
     * Delete comment by ID (workspace-scoped for security)
     */
    @Query("DELETE FROM comments WHERE workspace_id = :workspaceId AND id = :commentId")
    suspend fun deleteById(workspaceId: String, commentId: String)

    /**
     * Delete all comments for an issue (cascade handles this, but exposed for manual cleanup)
     */
    @Query("DELETE FROM comments WHERE workspace_id = :workspaceId AND issue_id = :issueId")
    suspend fun deleteByIssue(workspaceId: String, issueId: String)

    /**
     * Delete all comments for a project
     */
    @Query("DELETE FROM comments WHERE workspace_id = :workspaceId AND project_id = :projectId")
    suspend fun deleteByProject(workspaceId: String, projectId: String)

    /**
     * Delete all comments in workspace (for workspace cleanup)
     */
    @Query("DELETE FROM comments WHERE workspace_id = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)

    /**
     * Count comments for an issue
     */
    @Query("SELECT COUNT(*) FROM comments WHERE workspace_id = :workspaceId AND issue_id = :issueId")
    suspend fun countByIssue(workspaceId: String, issueId: String): Int

    /**
     * Count comments for a project
     */
    @Query("SELECT COUNT(*) FROM comments WHERE workspace_id = :workspaceId AND project_id = :projectId")
    suspend fun countByProject(workspaceId: String, projectId: String): Int

    /**
     * Count all comments in workspace
     */
    @Query("SELECT COUNT(*) FROM comments WHERE workspace_id = :workspaceId")
    suspend fun countByWorkspace(workspaceId: String): Int
}
