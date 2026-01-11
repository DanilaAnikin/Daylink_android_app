// domain/models/Group.kt
package com.daylink.app.domain.models

import com.daylink.app.data.local.entities.GroupEntity
import java.util.UUID

/**
 * Domain model for group chat conversations
 * 
 * Renamed from WorkspaceConversation to avoid confusion with organizational Workspaces.
 * Represents a team chat thread/channel.
 */
data class Group(
    val id: String,
    val name: String,
    val createdAt: Long,
    val lastMessageAt: Long?,
    val memberCount: Int,
    val myRole: String, // "owner", "admin", "editor", or "viewer"
    val isArchived: Boolean
) {
    init {
        require(name.trim().isNotEmpty()) { "Group name cannot be empty" }
        require(memberCount >= 0) { "Member count cannot be negative" }
    }

    /**
     * Convert domain model to entity for database storage
     */
    fun toEntity(): GroupEntity {
        return GroupEntity(
            id = id,
            name = name,
            createdAt = createdAt,
            lastMessageAt = lastMessageAt,
            memberCount = memberCount,
            myRole = myRole,
            isArchived = isArchived
        )
    }

    companion object {
        /**
         * Convert entity from database to domain model
         */
        fun fromEntity(entity: GroupEntity): Group {
            return Group(
                id = entity.id,
                name = entity.name,
                createdAt = entity.createdAt,
                lastMessageAt = entity.lastMessageAt,
                memberCount = entity.memberCount,
                myRole = entity.myRole,
                isArchived = entity.isArchived
            )
        }

        /**
         * Create a new group with generated ID
         */
        fun create(
            name: String,
            memberCount: Int = 0,
            myRole: String = "owner",
            isArchived: Boolean = false
        ): Group {
            return Group(
                id = UUID.randomUUID().toString(),
                name = name,
                createdAt = System.currentTimeMillis(),
                lastMessageAt = null,
                memberCount = memberCount,
                myRole = myRole,
                isArchived = isArchived
            )
        }
    }
}
