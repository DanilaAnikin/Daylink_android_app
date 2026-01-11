// data/local/entities/GroupEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity for group chat conversations
 *
 * Renamed from WorkspaceConversation to avoid confusion with organizational workspaces.
 * Represents a team chat thread/channel (group messaging).
 * Table: group_conversations (renamed from workspace_conversations in MIGRATION_13_14)
 *
 * Member count: 1-100 (spec requirement)
 * FR-018c: isArchived flag for group deactivation
 */
@Entity(
    tableName = "group_conversations",
    indices = [
        Index(value = ["last_message_at"])
    ]
)
data class GroupEntity(
    @PrimaryKey
    val id: String,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "last_message_at")
    val lastMessageAt: Long? = null,

    @ColumnInfo(name = "last_message_preview")
    val lastMessagePreview: String? = null,

    @ColumnInfo(name = "member_count")
    val memberCount: Int = 1,

    @ColumnInfo(name = "my_role")
    val myRole: String, // "owner", "admin", "editor", or "viewer"

    @ColumnInfo(name = "is_archived")
    val isArchived: Boolean = false
) {
    /**
     * Computed property: Can current user add members?
     * Owners and admins can add members
     */
    val canAddMembers: Boolean
        get() = myRole == "owner" || myRole == "admin"
}
