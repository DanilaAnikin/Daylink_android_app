// data/chat/entity/SpaceAssociationEntity.kt
package com.daylink.app.data.chat.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.local.entities.SpaceEntity

/**
 * Room entity for room-space associations
 *
 * Junction table for many-to-many relationship between rooms and spaces.
 * Supports multi-space room membership and scope-based visibility.
 * Table: space_associations
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * ## Relationships
 * - Belongs to ChatRoomEntity (N:1, required)
 * - Belongs to SpaceEntity (N:1, required)
 * - Junction for N:M relationship between rooms and spaces
 *
 * ## Multi-Space Membership
 * - Rooms can be associated with multiple spaces
 * - Enables cross-space collaboration
 * - Example: Design room visible in both "Product" and "Engineering" spaces
 *
 * ## Scope Types
 * - "primary": Room's main space (default)
 * - "shared": Room shared with additional space
 *
 * ## Constraints
 * - (roomId, spaceId): Unique composite key
 * - scopeType: Must be "primary" or "shared"
 *
 * ## Indexes
 * - idx_space_associations_room_id: List spaces for room
 * - idx_space_associations_space_id: List rooms in space
 * - idx_space_associations_room_space: Unique constraint on (room, space)
 */
@Entity(
    tableName = "space_associations",
    foreignKeys = [
        ForeignKey(
            entity = ChatRoomEntity::class,
            parentColumns = ["id"],
            childColumns = ["room_id"],
            onDelete = ForeignKey.CASCADE  // Delete association when room deleted
        ),
        ForeignKey(
            entity = SpaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["space_id"],
            onDelete = ForeignKey.CASCADE  // Delete association when space deleted
        )
    ],
    indices = [
        Index("room_id"),
        Index("space_id"),
        Index(value = ["room_id", "space_id"], unique = true)  // One association per room-space pair
    ]
)
data class SpaceAssociationEntity(
    @PrimaryKey
    val id: String,  // UUID as String

    @ColumnInfo(name = "room_id")
    val roomId: String,  // Room UUID

    @ColumnInfo(name = "space_id")
    val spaceId: String,  // Space UUID

    @ColumnInfo(name = "scope_type")
    val scopeType: String,  // "primary" or "shared"

    @ColumnInfo(name = "created_at")
    val createdAt: Long  // Unix timestamp (milliseconds) when association created
) {
    init {
        require(scopeType in listOf("primary", "shared")) {
            "Scope type must be 'primary' or 'shared'"
        }
    }
}
