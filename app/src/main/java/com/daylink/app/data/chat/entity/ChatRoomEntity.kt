// data/chat/entity/ChatRoomEntity.kt
package com.daylink.app.data.chat.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.local.entities.SpaceEntity
import com.daylink.app.data.local.entities.WorkspaceEntity

/**
 * Room entity for Matrix chat rooms
 *
 * Represents a chat room within the Matrix protocol integrated with Daylink workspaces.
 * Rooms can be workspace-level, space-level, or general purpose.
 * Table: chat_rooms
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * ## Relationships
 * - Belongs to WorkspaceEntity (N:1, required)
 * - Belongs to SpaceEntity (N:1, optional)
 * - Has many ChatMessageEntity (1:N)
 *
 * ## Room Types
 * - "space": Space-specific room (linked to SpaceEntity)
 * - "workspace": Workspace-level room
 * - "general": General purpose room
 *
 * ## Matrix Integration
 * - matrixRoomId: Matrix room identifier (e.g., "!abcdefgh:daylink.local")
 * - Synced with Matrix Synapse homeserver
 * - lastSyncedAt tracks sync status with Matrix server
 *
 * ## Offline Support
 * - Local cache with lastSyncedAt timestamp
 * - Unread count tracked locally
 * - Last message preview for room list
 *
 * ## Constraints
 * - name: Required, max 200 characters
 * - matrixRoomId: Unique across all rooms
 * - roomType: Must be "space", "workspace", or "general"
 * - memberCount: Non-negative integer
 * - unreadCount: Non-negative integer
 *
 * ## Indexes
 * - idx_chat_rooms_workspace_id: Filter rooms by workspace
 * - idx_chat_rooms_space_id: Filter rooms by space
 * - idx_chat_rooms_matrix_room_id: Unique lookup by Matrix ID
 * - idx_chat_rooms_workspace_activity: Sort rooms by last activity
 * - idx_chat_rooms_workspace_unread: Aggregate unread counts
 */
@Entity(
    tableName = "chat_rooms",
    // Note: Foreign keys removed to allow rooms to be synced independently
    // The backend enforces referential integrity, so data consistency is maintained
    foreignKeys = [],
    indices = [
        Index("workspace_id"),
        Index("space_id"),
        Index(value = ["matrix_room_id"], unique = true),
        Index(value = ["workspace_id", "last_activity"]),  // Compound for room list sorting
        Index(value = ["workspace_id", "unread_count"])     // Compound for unread aggregation
    ]
)
data class ChatRoomEntity(
    @PrimaryKey
    val id: String,  // UUID as String (consistent with WorkspaceEntity pattern)

    @ColumnInfo(name = "matrix_room_id")
    val matrixRoomId: String,  // Matrix room ID (e.g., "!abcdefgh:daylink.local")

    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,  // Parent workspace UUID

    @ColumnInfo(name = "space_id")
    val spaceId: String? = null,  // Optional parent space UUID

    @ColumnInfo(name = "name")
    val name: String,  // Room display name

    @ColumnInfo(name = "topic")
    val topic: String? = null,  // Room topic/description

    @ColumnInfo(name = "room_type")
    val roomType: String,  // "space", "workspace", "general"

    @ColumnInfo(name = "member_count")
    val memberCount: Int = 0,  // Number of room members

    @ColumnInfo(name = "unread_count")
    val unreadCount: Int = 0,  // Unread message count

    @ColumnInfo(name = "last_activity")
    val lastActivity: Long,  // Unix timestamp (milliseconds) of last room activity

    @ColumnInfo(name = "last_message_preview")
    val lastMessagePreview: String? = null,  // Preview text for room list

    @ColumnInfo(name = "created_at")
    val createdAt: Long,  // Unix timestamp (milliseconds) when room was created

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,  // Unix timestamp (milliseconds) when room was last updated

    @ColumnInfo(name = "last_synced_at")
    val lastSyncedAt: Long? = null  // Unix timestamp (milliseconds) of last Matrix sync
) {
    init {
        require(name.isNotBlank()) { "Room name cannot be empty" }
        require(name.length <= 200) { "Room name max 200 characters" }
        require(matrixRoomId.isNotBlank()) { "Matrix room ID cannot be empty" }
        require(roomType in listOf("space", "workspace", "general")) {
            "Room type must be 'space', 'workspace', or 'general'"
        }
        require(memberCount >= 0) { "Member count must be non-negative" }
        require(unreadCount >= 0) { "Unread count must be non-negative" }
    }
}
