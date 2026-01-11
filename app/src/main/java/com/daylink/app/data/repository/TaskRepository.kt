/**
 * TaskRepository.kt - Task data access abstraction layer
 *
 * Part of the Android Native Refactoring (Feature 017) implementing the Repository Pattern
 * for task management with support for subtask hierarchies and task dependencies.
 * This interface defines the contract for offline-first task operations with foreign key
 * validation and dependency graph management.
 *
 * Architecture Layer: Data Layer - Repository Pattern
 * Dependencies: Room (local), Retrofit (remote), NetworkMonitor, OutboxDao
 *
 * Key Features:
 * - Subtask hierarchy support (max 3 levels deep)
 * - Task dependency management with circular dependency prevention
 * - Foreign key validation for project assignments
 * - Lightweight status update endpoint
 * - Task reordering within projects
 *
 * @since 2025-01-14
 * @see TaskRepositoryImpl for concrete implementation
 * @see com.daylink.app.data.local.dao.TaskDao for local data access
 * @see com.daylink.app.data.remote.api.TasksApi for remote API calls
 */
package com.daylink.app.data.repository

import com.daylink.app.data.remote.models.CreateTaskRequest
import com.daylink.app.data.remote.models.UpdateTaskRequest
import com.daylink.app.data.remote.models.UpdateTaskStatusRequest
import com.daylink.app.domain.models.Task
import com.daylink.app.util.ApiResult
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for task data access operations.
 *
 * This interface implements the offline-first pattern with additional support for:
 * - Hierarchical task structures (parent-child relationships)
 * - Task dependency graphs with cycle detection
 * - Project foreign key validation
 * - Optimized status-only updates
 * - Manual task reordering
 *
 * **Subtask Hierarchy**:
 * Tasks can have parent-child relationships up to 3 levels deep:
 * - Level 1: Root task (parent_task_id = null)
 * - Level 2: Subtask of root task
 * - Level 3: Subtask of level 2 subtask
 * Backend enforces maximum depth limit.
 *
 * **Task Dependencies** (T129):
 * Tasks can depend on other tasks creating a dependency graph:
 * - Circular dependencies are prevented via validation
 * - Dependencies can have optional reason/description
 * - Dependencies block task completion until resolved
 *
 * **Thread Safety**: All suspend functions safe to call from any coroutine context.
 * Flow emissions occur on the database query dispatcher.
 *
 * @since 2025-01-14
 */
interface TaskRepository {

    /**
     * Retrieves all tasks in a project from local database.
     *
     * Queries Room database for reactive task list updates. Flow automatically
     * emits new values when tasks are created, updated, or deleted.
     *
     * **Offline Behavior**: Always available, queries local Room database
     * **Network Behavior**: No network call, use syncTasks() to fetch from server
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param projectId UUID of the project
     * @return Flow emitting task lists on database changes
     */
    fun getTasksByProject(workspaceId: String, projectId: String): Flow<List<Task>>

    /**
     * Retrieves a single task by ID from local database.
     *
     * Returns Flow for reactive updates when task changes. Emits null if task
     * not found or deleted from local cache.
     *
     * **Offline Behavior**: Always available from Room cache
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param taskId UUID of the task
     * @return Flow emitting Task or null on database changes
     */
    fun getTaskById(workspaceId: String, taskId: String): Flow<Task?>

    /**
     * Retrieves subtasks for a parent task.
     *
     * Returns all tasks where parent_task_id equals the specified task ID.
     * Supports hierarchical task structures up to 3 levels deep.
     *
     * **Hierarchy Levels**:
     * - Level 1: Root task (parent_task_id = null)
     * - Level 2: Subtask of root task
     * - Level 3: Subtask of level 2 subtask
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param parentTaskId UUID of the parent task
     * @return Flow emitting subtask lists
     */
    fun getSubtasks(workspaceId: String, parentTaskId: String): Flow<List<Task>>

    /**
     * Retrieves root tasks (no parent) in a project.
     *
     * Returns tasks where parent_task_id is null. Use this for top-level
     * task lists, then fetch subtasks for each root task.
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param projectId UUID of the project
     * @return Flow emitting root task lists
     */
    fun getRootTasks(workspaceId: String, projectId: String): Flow<List<Task>>

    /**
     * Retrieves tasks assigned to a specific user.
     *
     * Filters tasks by assignee_id across all projects. Useful for
     * "My Tasks" views and assignee-specific workload views.
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param assigneeId UUID of the user assigned to tasks
     * @return Flow emitting assigned task lists
     */
    fun getTasksByAssignee(workspaceId: String, assigneeId: String): Flow<List<Task>>

    /**
     * Retrieves tasks filtered by status within a project.
     *
     * Filters tasks by status enum (TODO, IN_PROGRESS, DONE, ARCHIVED).
     * Used for task boards and status-specific views.
     *
     * **Status Values**: TODO, IN_PROGRESS, DONE, ARCHIVED
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param projectId UUID of the project
     * @param status Task status filter
     * @return Flow emitting filtered task lists
     */
    fun getTasksByProjectAndStatus(workspaceId: String, projectId: String, status: String): Flow<List<Task>>

    /**
     * Retrieves overdue tasks for current user.
     *
     * Returns tasks where due_date is in the past and status is not DONE or ARCHIVED.
     * Sorted by due date (oldest first) for prioritization.
     *
     * **Overdue Criteria**: due_date < current_time AND status IN (TODO, IN_PROGRESS)
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param assigneeId UUID of the user to check for overdue tasks
     * @return Flow emitting overdue task lists sorted by due date
     */
    fun getOverdueTasks(workspaceId: String, assigneeId: String): Flow<List<Task>>

    /**
     * Creates a new task in a project with offline-first resilience.
     *
     * Validates project foreign key exists locally before creation. If creating
     * a subtask, validates parent_task_id and enforces max hierarchy depth (3 levels).
     *
     * **Implementation Flow**:
     * 1. Validate project_id exists in local database (foreign key check)
     * 2. If subtask: Validate parent_task_id exists and depth < 3 levels
     * 3. If online: Attempt API call with server-side validation
     * 4. On API success: Save response to Room cache
     * 5. On API failure or offline: Queue operation to outbox for later retry
     *
     * **Offline Behavior**: Operation queued to outbox, retries when online
     * **Error Handling**: Returns ApiResult.Error if project not found locally
     *
     * @param request Task creation request with title, project_id, optional parent_task_id
     * @return ApiResult.Success with created task, or Error/NetworkError
     */
    suspend fun createTask(request: CreateTaskRequest): ApiResult<Task>

    /**
     * Updates an existing task using optimistic UI pattern.
     *
     * Implements optimistic updates for instant UI feedback. Updates Room cache
     * immediately, then syncs with server. Server response overwrites optimistic
     * changes (server-wins conflict resolution).
     *
     * **Optimistic Update Pattern**:
     * 1. Store original task for rollback
     * 2. Apply changes to Room immediately (user sees update instantly)
     * 3. Attempt API call with server-side validation
     * 4. On success: Replace optimistic update with server response
     * 5. On failure: Rollback to original state
     *
     * **Partial Updates**: Only fields present in request are updated
     *
     * @param taskId UUID of the task to update
     * @param request Update request with fields to modify (null fields unchanged)
     * @return ApiResult.Success with updated task, or Error/NetworkError
     */
    suspend fun updateTask(taskId: String, request: UpdateTaskRequest): ApiResult<Task>

    /**
     * Updates task status only (lightweight endpoint).
     *
     * Optimized endpoint for status-only updates (e.g., TODO → IN_PROGRESS → DONE).
     * Reduces payload size and server processing compared to full updateTask().
     *
     * **Use Cases**: Kanban board drag-drop, quick status toggles, task completion
     *
     * **Status Transitions**:
     * - TODO → IN_PROGRESS (task started)
     * - IN_PROGRESS → DONE (task completed)
     * - DONE → TODO (task reopened)
     * - Any → ARCHIVED (task archived)
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param taskId UUID of the task
     * @param request Status update request with new status value
     * @return ApiResult.Success with updated task, or Error/NetworkError
     */
    suspend fun updateTaskStatus(
        workspaceId: String,
        taskId: String,
        request: UpdateTaskStatusRequest
    ): ApiResult<Task>

    /**
     * Deletes a task from server and local database.
     *
     * Server performs soft delete (marked deleted, retained for audit).
     * Local database performs hard delete. Subtasks are orphaned
     * (parent_task_id set to NULL via SET_NULL foreign key constraint).
     *
     * **Cascade Behavior**: Subtasks remain in project, parent_task_id set to NULL
     * **Offline Behavior**: Queues operation, local delete deferred until sync
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param taskId UUID of the task to delete
     * @return ApiResult.Success on deletion, or Error/NetworkError
     */
    suspend fun deleteTask(workspaceId: String, taskId: String): ApiResult<Unit>

    /**
     * Reorders tasks within a project by updating sort_order.
     *
     * Updates sort_order field for all tasks based on position in provided list.
     * Used for manual task ordering, priority drag-drop, and custom sorting.
     *
     * **Implementation**: taskIds[0] gets sort_order=0, taskIds[1] gets sort_order=1, etc.
     *
     * **Offline Behavior**: Not supported offline (requires online connection)
     *
     * @param projectId UUID of the project
     * @param taskIds List of task UUIDs in desired order
     * @return ApiResult.Success on reorder completion, or Error/NetworkError
     */
    suspend fun reorderTasks(projectId: String, taskIds: List<String>): ApiResult<Unit>

    /**
     * Synchronizes tasks from server for a project.
     *
     * Fetches up to 100 tasks from server and updates local Room cache.
     * Uses server-wins conflict resolution - server data overwrites local changes.
     *
     * **Server-Wins Strategy**: All server data replaces local cache unconditionally
     * **Pending Changes**: Local changes in outbox remain queued for eventual consistency
     *
     * @param projectId UUID of the project to sync
     * @return ApiResult.Success on sync completion, or Error/NetworkError
     */
    suspend fun syncTasks(projectId: String): ApiResult<Unit>

    /**
     * Counts tasks by status for progress calculation.
     *
     * Returns count of tasks in specified status (TODO, IN_PROGRESS, DONE, ARCHIVED).
     * Used for project progress bars, task statistics, and completion percentages.
     *
     * **Performance**: Optimized Room query using COUNT aggregate
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param projectId UUID of the project
     * @param status Task status to count
     * @return Number of tasks in specified status
     */
    suspend fun countTasksByStatus(workspaceId: String, projectId: String, status: String): Int

    /**
     * Counts all tasks in project.
     *
     * Returns total task count including all statuses. Used for project
     * statistics, capacity planning, and progress calculations.
     *
     * @param workspaceId UUID of the workspace for data isolation
     * @param projectId UUID of the project
     * @return Total number of tasks in project
     */
    suspend fun countAllTasks(workspaceId: String, projectId: String): Int

    /**
     * Retrieves dependencies for a task (tasks it depends on / blocking tasks).
     *
     * Returns tasks that must be completed before this task can proceed.
     * Includes dependency details like reason and creation timestamp.
     *
     * **Dependency Graph**: Task A depends on Task B means Task A is blocked until Task B is DONE
     *
     * @param taskId UUID of the task
     * @return Flow emitting list of dependencies with task details
     */
    fun getDependencies(taskId: String): Flow<List<com.daylink.app.data.local.entities.TaskDependencyWithDetails>>

    /**
     * Adds dependency between tasks with circular dependency validation.
     *
     * Creates dependency relationship where taskId depends on dependsOnTaskId.
     * Validates that adding dependency would not create circular dependency cycle.
     *
     * **Circular Dependency Prevention**:
     * - Checks if dependsOnTaskId already depends on taskId (direct cycle)
     * - Checks transitive dependencies for indirect cycles (A→B→C→A)
     *
     * **Validation**: Returns false if circular dependency detected, true on success
     *
     * @param taskId UUID of the task that depends on another
     * @param dependsOnTaskId UUID of the task to depend on
     * @param reason Optional reason/description for dependency
     * @return true if dependency added successfully, false if cycle detected
     */
    suspend fun addDependency(taskId: String, dependsOnTaskId: String, reason: String? = null): Boolean

    /**
     * Removes dependency by ID.
     *
     * Deletes dependency relationship from database. Task is no longer
     * blocked by the removed dependency.
     *
     * @param dependencyId UUID of the dependency to remove
     * @return true if removed successfully, false on error
     */
    suspend fun removeDependency(dependencyId: String): Boolean

    /**
     * Retrieves tasks blocked by this task.
     *
     * Returns tasks that depend on this task (inverse of getDependencies).
     * Useful for understanding impact of changes or delays to this task.
     *
     * **Blocked Tasks**: Tasks that cannot proceed until this task is completed
     *
     * @param taskId UUID of the task
     * @return Flow emitting list of blocked tasks with dependency details
     */
    fun getBlockedTasks(taskId: String): Flow<List<com.daylink.app.data.local.entities.TaskDependencyWithDetails>>
}
