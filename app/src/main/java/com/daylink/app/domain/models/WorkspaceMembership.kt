// domain/models/WorkspaceMembership.kt
package com.daylink.app.domain.models

import com.daylink.app.data.local.entities.WorkspaceMembershipEntity

/**
 * Domain model for workspace membership linking users to organizational workspaces
 */
data class WorkspaceMembership(
    val workspaceId: String,
    val userId: String,
    val role: WorkspaceRole,
    val joinedAt: Long
) {
    /**
     * Convert domain model to entity for database storage
     */
    fun toEntity(): WorkspaceMembershipEntity {
        return WorkspaceMembershipEntity(
            workspaceId = workspaceId,
            userId = userId,
            role = role.name.lowercase(),
            joinedAt = joinedAt
        )
    }

    companion object {
        /**
         * Convert entity from database to domain model
         */
        fun fromEntity(entity: WorkspaceMembershipEntity): WorkspaceMembership {
            return WorkspaceMembership(
                workspaceId = entity.workspaceId,
                userId = entity.userId,
                role = WorkspaceRole.valueOf(entity.role.uppercase()),
                joinedAt = entity.joinedAt
            )
        }
    }
}

/**
 * Role-based permissions for workspace members
 */
enum class WorkspaceRole {
    OWNER,   // Full control, can delete workspace
    ADMIN,   // Can manage members and settings
    EDITOR,  // Can create/edit/delete content
    VIEWER;  // Read-only access

    fun canEdit(): Boolean = this in listOf(OWNER, ADMIN, EDITOR)
    fun canManageMembers(): Boolean = this in listOf(OWNER, ADMIN)
    fun canDelete(): Boolean = this == OWNER
}
