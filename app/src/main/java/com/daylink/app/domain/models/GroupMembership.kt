// domain/models/GroupMembership.kt
package com.daylink.app.domain.models

import com.daylink.app.data.local.entities.GroupMembershipEntity

/**
 * Domain model for group chat membership
 * 
 * Renamed from WorkspaceMembership (chat) to GroupMembership to avoid confusion
 * with organizational workspace memberships.
 */
data class GroupMembership(
    val groupId: String,
    val userId: String,
    val role: GroupRole,
    val joinedAt: Long
) {
    /**
     * Convert domain model to entity for database storage
     */
    fun toEntity(): GroupMembershipEntity {
        return GroupMembershipEntity(
            groupId = groupId,
            userId = userId,
            role = role.name.lowercase(),
            joinedAt = joinedAt
        )
    }

    companion object {
        /**
         * Convert entity from database to domain model
         */
        fun fromEntity(entity: GroupMembershipEntity): GroupMembership {
            return GroupMembership(
                groupId = entity.groupId,
                userId = entity.userId,
                role = GroupRole.valueOf(entity.role.uppercase()),
                joinedAt = entity.joinedAt
            )
        }
    }
}

/**
 * Role for group chat members (simpler than workspace roles)
 */
enum class GroupRole {
    OWNER,   // Group creator, can delete group
    MEMBER;  // Regular member

    fun canManage(): Boolean = this == OWNER
}
