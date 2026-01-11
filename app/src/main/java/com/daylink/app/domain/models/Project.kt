package com.daylink.app.domain.models

import com.daylink.app.data.chat.User
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.local.entities.ProjectEntity
import com.daylink.app.data.local.enums.ProjectStatus
import kotlinx.datetime.Instant

/**
 * Project domain model - Business logic layer
 *
 * Used by ViewModels and UI. Abstracts away database/network implementation details.
 *
 * Computed fields (not in entity):
 * - taskCount: Total number of tasks in project
 * - assignees: List of users assigned to project tasks
 */
data class Project(
    val id: String,
    val workspaceId: String,
    val title: String,
    val description: String?,
    val status: ProjectStatus,
    val priority: Priority,
    val progress: Int,  // 0-100
    val createdByUserId: String,
    val createdAt: Instant,  // kotlinx.datetime.Instant instead of Long
    val updatedAt: Instant,
    val taskCount: Int = 0,  // Computed field (not in entity)
    val assignees: List<User> = emptyList()  // Computed field (joined query)
)

/**
 * Extension functions for mapping between entity and domain model
 */

fun ProjectEntity.toDomain(): Project = Project(
    id = id,
    workspaceId = workspaceId,
    title = title,
    description = description,
    status = status,
    priority = priority,
    progress = progress,
    createdByUserId = createdByUserId,
    createdAt = Instant.fromEpochMilliseconds(createdAt),
    updatedAt = Instant.fromEpochMilliseconds(updatedAt)
)

fun Project.toEntity(): ProjectEntity = ProjectEntity(
    id = id,
    workspaceId = workspaceId,
    title = title,
    description = description,
    status = status,
    priority = priority,
    progress = progress,
    createdByUserId = createdByUserId,
    createdAt = createdAt.toEpochMilliseconds(),
    updatedAt = updatedAt.toEpochMilliseconds()
)
