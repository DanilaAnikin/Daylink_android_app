package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * T127: TaskDependency.kt - Junction table for task dependencies
 *
 * Represents a dependency relationship between two tasks:
 * - task_id: The task that has a dependency
 * - depends_on_task_id: The task that must be completed first
 *
 * Example: If Task A depends on Task B, then:
 * - task_id = A
 * - depends_on_task_id = B
 *
 * This means Task A is "blocked by" Task B and cannot be completed until B is done.
 *
 * Features:
 * - Foreign keys to TaskEntity with CASCADE delete
 * - Indexes for efficient querying
 * - Circular dependency validation (enforced in DAO layer)
 * - Supports up to 3 levels of dependencies per FR-014
 */
@Entity(
    tableName = "task_dependencies",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["task_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["depends_on_task_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["task_id"]),
        Index(value = ["depends_on_task_id"]),
        Index(value = ["task_id", "depends_on_task_id"], unique = true) // Prevent duplicate dependencies
    ]
)
data class TaskDependency(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String = UUID.randomUUID().toString(),

    /**
     * The task that has a dependency (the blocked task)
     */
    @ColumnInfo(name = "task_id")
    val taskId: String,

    /**
     * The task that must be completed first (the blocking task)
     */
    @ColumnInfo(name = "depends_on_task_id")
    val dependsOnTaskId: String,

    /**
     * Timestamp when dependency was created
     */
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    /**
     * Optional reason/description for the dependency
     */
    @ColumnInfo(name = "reason")
    val reason: String? = null
) {
    /**
     * Validates that a task is not dependent on itself
     */
    fun isValid(): Boolean {
        return taskId != dependsOnTaskId
    }

    companion object {
        /**
         * Creates a new task dependency
         */
        fun create(
            taskId: String,
            dependsOnTaskId: String,
            reason: String? = null
        ): TaskDependency {
            require(taskId != dependsOnTaskId) {
                "A task cannot depend on itself"
            }
            return TaskDependency(
                taskId = taskId,
                dependsOnTaskId = dependsOnTaskId,
                reason = reason
            )
        }
    }
}

/**
 * Domain model for task dependency with task details
 */
data class TaskDependencyWithDetails(
    val id: String,
    @ColumnInfo(name = "task_id")
    val taskId: String,
    val taskTitle: String,
    @ColumnInfo(name = "depends_on_task_id")
    val dependsOnTaskId: String,
    val dependsOnTaskTitle: String,
    val dependsOnTaskStatus: String,
    val reason: String?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
) {
    /**
     * Checks if the dependency is blocking (blocking task not completed)
     */
    fun isBlocking(): Boolean {
        return dependsOnTaskStatus != "DONE" && dependsOnTaskStatus != "CANCELLED"
    }
}
