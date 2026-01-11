package com.daylink.app.domain.models

import com.daylink.app.data.chat.User
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.local.entities.TaskEntity
import com.daylink.app.data.local.enums.TaskStatus
import kotlinx.datetime.Instant
import kotlinx.datetime.Clock

/**
 * Task domain model - Business logic layer
 *
 * Computed fields (not in entity):
 * - subtasks: List of child tasks (recursive query)
 * - assignee: User object (joined query)
 * - isOverdue: True if dueDate < now
 */
data class Task(
    val id: String,
    val projectId: String,
    val parentTaskId: String?,
    val title: String,
    val description: String?,
    val status: TaskStatus,
    val priority: Priority,
    val assigneeId: String?,
    val dueDate: Instant?,
    val estimatedHours: Float?,
    val sortOrder: Int,
    val createdAt: Instant,
    val updatedAt: Instant,
    val subtasks: List<Task> = emptyList(),  // Computed field (recursive query)
    val assignee: User? = null,  // Computed field (joined query)
    val isOverdue: Boolean = dueDate?.let { it < Clock.System.now() } ?: false  // Computed field
)

/**
 * Extension functions for mapping between entity and domain model
 */

fun TaskEntity.toDomain(): Task = Task(
    id = id,
    projectId = projectId,
    parentTaskId = parentTaskId,
    title = title,
    description = description,
    status = status,
    priority = priority,
    assigneeId = assigneeId,
    dueDate = dueDate?.let { Instant.fromEpochMilliseconds(it) },
    estimatedHours = estimatedHours,
    sortOrder = sortOrder,
    createdAt = Instant.fromEpochMilliseconds(createdAt),
    updatedAt = Instant.fromEpochMilliseconds(updatedAt)
)

fun Task.toEntity(workspaceId: String): TaskEntity = TaskEntity(
    id = id,
    workspaceId = workspaceId,
    projectId = projectId,
    parentTaskId = parentTaskId,
    title = title,
    description = description,
    status = status,
    priority = priority,
    assigneeId = assigneeId,
    dueDate = dueDate?.toEpochMilliseconds(),
    estimatedHours = estimatedHours,
    sortOrder = sortOrder,
    createdAt = createdAt.toEpochMilliseconds(),
    updatedAt = updatedAt.toEpochMilliseconds(),
    lastSyncedAt = null  // Not synced when creating from domain model
)
