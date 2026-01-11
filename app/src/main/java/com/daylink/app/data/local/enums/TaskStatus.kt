/**
 * Status values for task workflow management.
 *
 * Tracks the current state of a task through its lifecycle from creation to completion.
 * Supports Kanban-style workflow with states for blocking and review.
 *
 * ## Status Values
 * - **TODO**: Task is ready to be started (default for new tasks)
 * - **IN_PROGRESS**: Task is actively being worked on
 * - **BLOCKED**: Task cannot proceed due to dependencies or impediments
 * - **IN_REVIEW**: Task work is complete, awaiting review/approval
 * - **DONE**: Task is completed and accepted
 * - **ARCHIVED**: Task is no longer relevant and hidden from default views
 *
 * ## Typical Workflow Transitions
 * ```
 * TODO → IN_PROGRESS → IN_REVIEW → DONE
 *   ↓         ↓
 * ARCHIVED  BLOCKED → IN_PROGRESS
 * ```
 *
 * ## Usage Example
 * ```kotlin
 * val task = TaskEntity(
 *     id = "task-123",
 *     title = "Implement user authentication",
 *     status = TaskStatus.TODO,
 *     // ... other fields
 * )
 *
 * // Update task status as work progresses
 * taskDao.updateStatus(
 *     taskId = task.id,
 *     status = TaskStatus.IN_PROGRESS.name,
 *     updatedAt = System.currentTimeMillis()
 * )
 * ```
 *
 * ## Progress Calculation
 * Project progress is calculated as: (DONE tasks / total tasks) * 100
 * ARCHIVED tasks are excluded from progress calculations.
 *
 * ## Storage
 * Stored in Room database as String (enum name) via TypeConverter.
 * See [Converters.fromTaskStatus] and [Converters.toTaskStatus].
 *
 * @see TaskEntity
 * @see TaskDao.updateStatus
 */
package com.daylink.app.data.local.enums

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class TaskStatus {
    /** Task is ready to be started */
    @SerialName("to_do")
    TODO,

    /** Task is actively being worked on */
    @SerialName("in_progress")
    IN_PROGRESS,

    /** Task cannot proceed due to dependencies or impediments */
    @SerialName("blocked")
    BLOCKED,

    /** Task work is complete, awaiting review/approval */
    @SerialName("in_review")
    IN_REVIEW,

    /** Task is completed and accepted */
    @SerialName("done")
    DONE,

    /** Task is no longer relevant and hidden from default views */
    @SerialName("archived")
    ARCHIVED
}
