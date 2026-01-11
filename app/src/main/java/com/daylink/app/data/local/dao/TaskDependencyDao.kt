package com.daylink.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.daylink.app.data.local.entities.TaskDependency
import com.daylink.app.data.local.entities.TaskDependencyWithDetails
import kotlinx.coroutines.flow.Flow

/**
 * T128: TaskDependencyDao.kt - DAO for task dependencies with cycle detection
 *
 * Features:
 * - Query dependencies for a task (tasks it depends on)
 * - Query blockers for a task (tasks that depend on it)
 * - Circular dependency detection using breadth-first search
 * - Get detailed dependency information with task titles/status
 */
@Dao
interface TaskDependencyDao {

    /**
     * Get all dependencies for a task (tasks it depends on / blocking tasks)
     * Returns tasks that must be completed before this task can be completed
     */
    @Query("""
        SELECT td.id, td.task_id, t1.title as taskTitle,
               td.depends_on_task_id, t2.title as dependsOnTaskTitle,
               t2.status as dependsOnTaskStatus, td.reason, td.created_at
        FROM task_dependencies td
        INNER JOIN tasks t1 ON td.task_id = t1.id
        INNER JOIN tasks t2 ON td.depends_on_task_id = t2.id
        WHERE td.task_id = :taskId
        ORDER BY td.created_at DESC
    """)
    fun getDependenciesWithDetails(taskId: String): Flow<List<TaskDependencyWithDetails>>

    /**
     * Get all tasks that depend on this task (blocked tasks)
     * Returns tasks that are blocked by this task
     */
    @Query("""
        SELECT td.id, td.task_id, t1.title as taskTitle,
               td.depends_on_task_id, t2.title as dependsOnTaskTitle,
               t2.status as dependsOnTaskStatus, td.reason, td.created_at
        FROM task_dependencies td
        INNER JOIN tasks t1 ON td.task_id = t1.id
        INNER JOIN tasks t2 ON td.depends_on_task_id = t2.id
        WHERE td.depends_on_task_id = :taskId
        ORDER BY td.created_at DESC
    """)
    fun getBlockedTasksWithDetails(taskId: String): Flow<List<TaskDependencyWithDetails>>

    /**
     * Get all dependencies for a task (simple)
     */
    @Query("SELECT * FROM task_dependencies WHERE task_id = :taskId")
    suspend fun getDependencies(taskId: String): List<TaskDependency>

    /**
     * Get all tasks blocked by this task (simple)
     */
    @Query("SELECT * FROM task_dependencies WHERE depends_on_task_id = :taskId")
    suspend fun getBlockedTasks(taskId: String): List<TaskDependency>

    /**
     * Check if a specific dependency exists
     */
    @Query("SELECT COUNT(*) > 0 FROM task_dependencies WHERE task_id = :taskId AND depends_on_task_id = :dependsOnTaskId")
    suspend fun dependencyExists(taskId: String, dependsOnTaskId: String): Boolean

    /**
     * Insert a new dependency
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDependency(dependency: TaskDependency): Long

    /**
     * Delete a specific dependency
     */
    @Delete
    suspend fun deleteDependency(dependency: TaskDependency)

    /**
     * Delete dependency by ID
     */
    @Query("DELETE FROM task_dependencies WHERE id = :dependencyId")
    suspend fun deleteDependencyById(dependencyId: String)

    /**
     * Delete all dependencies for a task
     */
    @Query("DELETE FROM task_dependencies WHERE task_id = :taskId")
    suspend fun deleteAllDependenciesForTask(taskId: String)

    /**
     * Get all dependencies in the dependency chain (for cycle detection)
     * This uses a recursive approach to find all transitive dependencies
     */
    @Query("""
        WITH RECURSIVE dependency_chain AS (
            -- Base case: direct dependencies
            SELECT depends_on_task_id as task_id, 1 as depth
            FROM task_dependencies
            WHERE task_id = :taskId

            UNION ALL

            -- Recursive case: dependencies of dependencies
            SELECT td.depends_on_task_id, dc.depth + 1
            FROM task_dependencies td
            INNER JOIN dependency_chain dc ON td.task_id = dc.task_id
            WHERE dc.depth < 10  -- Limit recursion depth to prevent infinite loops
        )
        SELECT DISTINCT task_id FROM dependency_chain
    """)
    suspend fun getTransitiveDependencies(taskId: String): List<String>

    /**
     * Count total dependencies for a task
     */
    @Query("SELECT COUNT(*) FROM task_dependencies WHERE task_id = :taskId")
    suspend fun getDependencyCount(taskId: String): Int

    /**
     * Count tasks blocked by this task
     */
    @Query("SELECT COUNT(*) FROM task_dependencies WHERE depends_on_task_id = :taskId")
    suspend fun getBlockedTaskCount(taskId: String): Int

    /**
     * Get all task IDs in a project's dependency graph
     * Useful for validating dependencies within a project
     */
    @Query("""
        SELECT DISTINCT td.task_id
        FROM task_dependencies td
        INNER JOIN tasks t ON td.task_id = t.id
        WHERE t.project_id = :projectId
    """)
    suspend fun getAllDependentTasksInProject(projectId: String): List<String>
}

/**
 * Extension functions for cycle detection
 * Uses breadth-first search to detect circular dependencies
 */
suspend fun TaskDependencyDao.wouldCreateCycle(taskId: String, dependsOnTaskId: String): Boolean {
    // Check if adding this dependency would create a cycle
    // A cycle exists if dependsOnTaskId depends on taskId (directly or transitively)

    val visitedTasks = mutableSetOf<String>()
    val queue = ArrayDeque<String>()

    queue.add(dependsOnTaskId)

    while (queue.isNotEmpty()) {
        val currentTask = queue.removeFirst()

        // If we've reached the original task, there's a cycle
        if (currentTask == taskId) {
            return true
        }

        // Skip if already visited
        if (currentTask in visitedTasks) {
            continue
        }

        visitedTasks.add(currentTask)

        // Add all dependencies of current task to queue
        val dependencies = getDependencies(currentTask)
        dependencies.forEach { dep ->
            if (dep.dependsOnTaskId !in visitedTasks) {
                queue.add(dep.dependsOnTaskId)
            }
        }

        // Limit search depth to prevent infinite loops (shouldn't happen with proper validation)
        if (visitedTasks.size > 100) {
            break
        }
    }

    return false
}

/**
 * Validates and adds a dependency
 * Returns true if successful, false if it would create a cycle
 */
suspend fun TaskDependencyDao.addDependencySafe(
    taskId: String,
    dependsOnTaskId: String,
    reason: String? = null
): Boolean {
    // Check for self-dependency
    if (taskId == dependsOnTaskId) {
        return false
    }

    // Check if dependency already exists
    if (dependencyExists(taskId, dependsOnTaskId)) {
        return false
    }

    // Check for circular dependency
    if (wouldCreateCycle(taskId, dependsOnTaskId)) {
        return false
    }

    // Add dependency
    val dependency = TaskDependency.create(
        taskId = taskId,
        dependsOnTaskId = dependsOnTaskId,
        reason = reason
    )
    insertDependency(dependency)

    return true
}
