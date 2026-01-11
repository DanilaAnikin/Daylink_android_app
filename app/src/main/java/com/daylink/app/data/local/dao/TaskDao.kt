package com.daylink.app.data.local.dao

import androidx.room.*
import com.daylink.app.data.local.entities.TaskEntity
import kotlinx.coroutines.flow.Flow

/**
 * TaskDao - Data Access Object for TaskEntity
 *
 * Part of Feature 019: Workspace scoping added to all queries
 *
 * Provides queries for:
 * - Fetching tasks by workspace and project with reactive updates
 * - Fetching subtasks (recursive hierarchy support)
 * - CRUD operations with status updates
 * - Assignee filtering and due date queries
 * - Workspace-scoped queries for data isolation
 */
@Dao
interface TaskDao {

    /**
     * Get all tasks in a workspace, ordered by most recently updated
     * Used for workspace-wide task views
     */
    @Query("SELECT * FROM tasks WHERE workspace_id = :workspaceId ORDER BY updated_at DESC")
    fun getByWorkspace(workspaceId: String): Flow<List<TaskEntity>>

    /**
     * Get all tasks in a project, ordered by sort_order
     * Includes workspace_id for data isolation
     */
    @Query("SELECT * FROM tasks WHERE workspace_id = :workspaceId AND project_id = :projectId ORDER BY sort_order ASC")
    fun getByProject(workspaceId: String, projectId: String): Flow<List<TaskEntity>>

    /**
     * Get a single task by ID (suspend for one-time fetch)
     * Includes workspace_id for data isolation
     */
    @Query("SELECT * FROM tasks WHERE workspace_id = :workspaceId AND id = :taskId")
    suspend fun getById(workspaceId: String, taskId: String): TaskEntity?

    /**
     * Get a single task by ID as Flow (reactive updates)
     * Includes workspace_id for data isolation
     */
    @Query("SELECT * FROM tasks WHERE workspace_id = :workspaceId AND id = :taskId")
    fun getByIdFlow(workspaceId: String, taskId: String): Flow<TaskEntity?>

    /**
     * Get subtasks for a parent task
     * Includes workspace_id for data isolation
     */
    @Query("SELECT * FROM tasks WHERE workspace_id = :workspaceId AND parent_task_id = :parentTaskId ORDER BY sort_order ASC")
    fun getSubtasks(workspaceId: String, parentTaskId: String): Flow<List<TaskEntity>>

    /**
     * Get root tasks (no parent) in a project
     * Includes workspace_id for data isolation
     */
    @Query("SELECT * FROM tasks WHERE workspace_id = :workspaceId AND project_id = :projectId AND parent_task_id IS NULL ORDER BY sort_order ASC")
    fun getRootTasks(workspaceId: String, projectId: String): Flow<List<TaskEntity>>

    /**
     * Get tasks by assignee (workspace-scoped)
     */
    @Query("SELECT * FROM tasks WHERE workspace_id = :workspaceId AND assignee_id = :assigneeId ORDER BY due_date ASC")
    fun getByAssignee(workspaceId: String, assigneeId: String): Flow<List<TaskEntity>>

    /**
     * Get tasks by status in a project
     */
    @Query("SELECT * FROM tasks WHERE workspace_id = :workspaceId AND project_id = :projectId AND status = :status ORDER BY sort_order ASC")
    fun getByProjectAndStatus(workspaceId: String, projectId: String, status: String): Flow<List<TaskEntity>>

    /**
     * Get overdue tasks for current user (workspace-scoped)
     */
    @Query("SELECT * FROM tasks WHERE workspace_id = :workspaceId AND assignee_id = :assigneeId AND due_date < :currentTime AND status != 'DONE' ORDER BY due_date ASC")
    fun getOverdueTasks(workspaceId: String, assigneeId: String, currentTime: Long): Flow<List<TaskEntity>>

    /**
     * Insert or replace task
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TaskEntity)

    /**
     * Insert multiple tasks (for bulk operations)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<TaskEntity>)

    /**
     * Update existing task
     */
    @Update
    suspend fun update(task: TaskEntity)

    /**
     * Update task status (lightweight operation)
     * Includes workspace_id for data isolation
     */
    @Query("UPDATE tasks SET status = :status, updated_at = :updatedAt WHERE workspace_id = :workspaceId AND id = :taskId")
    suspend fun updateStatus(workspaceId: String, taskId: String, status: String, updatedAt: Long)

    /**
     * Delete task (cascade will orphan subtasks due to SET_NULL)
     */
    @Delete
    suspend fun delete(task: TaskEntity)

    /**
     * Delete task by ID (workspace-scoped for security)
     */
    @Query("DELETE FROM tasks WHERE workspace_id = :workspaceId AND id = :taskId")
    suspend fun deleteById(workspaceId: String, taskId: String)

    /**
     * Delete all tasks in workspace (for workspace cleanup)
     */
    @Query("DELETE FROM tasks WHERE workspace_id = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)

    /**
     * Count tasks in project by status
     */
    @Query("SELECT COUNT(*) FROM tasks WHERE workspace_id = :workspaceId AND project_id = :projectId AND status = :status")
    suspend fun countByProjectAndStatus(workspaceId: String, projectId: String, status: String): Int

    /**
     * Count all tasks in project
     */
    @Query("SELECT COUNT(*) FROM tasks WHERE workspace_id = :workspaceId AND project_id = :projectId")
    suspend fun countByProject(workspaceId: String, projectId: String): Int

    /**
     * Count all tasks in workspace
     */
    @Query("SELECT COUNT(*) FROM tasks WHERE workspace_id = :workspaceId")
    suspend fun countByWorkspace(workspaceId: String): Int
}
