// data/chat/entity/RoomMembershipEntity.kt
package com.daylink.app.data.chat.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity for room memberships
 *
 * Tracks users who are members of chat rooms. Stores member metadata,
 * roles, and join timestamps for permission management.
 * Table: room_memberships
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * ## Relationships
 * - Belongs to ChatRoomEntity (N:1, required)
 * - One user can be member of multiple rooms (N:M relationship)
 *
 * ## Member Roles
 * - "admin": Full room permissions
 * - "moderator": Can manage messages and members
 * - "member": Standard member permissions
 *
 * ## Matrix Integration
 * - userMatrixId: Member's Matrix user ID (e.g., "@user:daylink.local")
 * - Synced with Matrix room state events
 *
 * ## Constraints
 * - userMatrixId: Required
 * - userDisplayName: Required
 * - role: Must be "admin", "moderator", or "member"
 * - (roomId, userMatrixId): Unique composite key
 *
 * ## Indexes
 * - idx_room_memberships_room_id: List members by room
 * - idx_room_memberships_user_matrix_id: List rooms for user
 * - idx_room_memberships_room_user: Unique constraint on (room, user)
 * - idx_room_memberships_room_role: Filter members by role
 */
@Entity(
    tableName = "room_memberships",
    foreignKeys = [
        ForeignKey(
            entity = ChatRoomEntity::class,
            parentColumns = ["id"],
            childColumns = ["room_id"],
            onDelete = ForeignKey.CASCADE  // Delete membership when room deleted
        )
    ],
    indices = [
        Index("room_id"),
        Index("user_matrix_id"),
        Index(value = ["room_id", "user_matrix_id"], unique = true),  // One membership per user per room
        Index(value = ["room_id", "role"])  // Filter members by role
    ]
)
data class RoomMembershipEntity(
    @PrimaryKey
    val id: String,  // UUID as String

    @ColumnInfo(name = "room_id")
    val roomId: String,  // Parent room UUID

    @ColumnInfo(name = "user_matrix_id")
    val userMatrixId: String,  // Member's Matrix user ID

    @ColumnInfo(name = "user_display_name")
    val userDisplayName: String,  // Member's display name

    @ColumnInfo(name = "user_avatar_url")
    val userAvatarUrl: String? = null,  // Member's avatar URL

    @ColumnInfo(name = "role")
    val role: String,  // "admin", "moderator", "member"

    @ColumnInfo(name = "joined_at")
    val joinedAt: Long,  // Unix timestamp (milliseconds) when user joined room

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long  // Unix timestamp (milliseconds) when membership last updated
) {
    init {
        require(userMatrixId.isNotBlank()) { "User Matrix ID cannot be empty" }
        require(userDisplayName.isNotBlank()) { "User display name cannot be empty" }
        require(role in listOf("admin", "moderator", "member")) {
            "Role must be 'admin', 'moderator', or 'member'"
        }
    }
}
