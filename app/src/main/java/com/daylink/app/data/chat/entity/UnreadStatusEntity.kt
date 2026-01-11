// data/chat/entity/UnreadStatusEntity.kt
package com.daylink.app.data.chat.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity for unread status tracking
 *
 * Tracks read receipts and unread message status per room. One row per room.
 * Table: chat_unread_status
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * ## Relationships
 * - Belongs to ChatRoomEntity (1:1, required)
 * - References ChatMessageEntity for last read message (N:1, optional)
 *
 * ## Read Receipts
 * - lastReadMessageId: Last message marked as read
 * - lastReadTimestamp: Timestamp of last read message
 * - Used to calculate unread count in ChatRoomEntity
 *
 * ## Matrix Integration
 * - Synced with Matrix read receipts (m.read events)
 * - Updated when user views conversation
 *
 * ## Constraints
 * - roomId: Primary key (one status per room)
 *
 * ## Indexes
 * - idx_chat_unread_status_last_read_message_id: Join with messages
 * - idx_chat_unread_status_updated_at: Track sync freshness
 */
@Entity(
    tableName = "chat_unread_status",
    foreignKeys = [
        ForeignKey(
            entity = ChatRoomEntity::class,
            parentColumns = ["id"],
            childColumns = ["room_id"],
            onDelete = ForeignKey.CASCADE  // Delete status when room deleted
        ),
        ForeignKey(
            entity = ChatMessageEntity::class,
            parentColumns = ["id"],
            childColumns = ["last_read_message_id"],
            onDelete = ForeignKey.SET_NULL  // Null out when message deleted
        )
    ],
    indices = [
        Index("last_read_message_id"),
        Index("updated_at")
    ]
)
data class UnreadStatusEntity(
    @PrimaryKey
    @ColumnInfo(name = "room_id")
    val roomId: String,  // Room UUID (primary key, one status per room)

    @ColumnInfo(name = "last_read_message_id")
    val lastReadMessageId: String? = null,  // UUID of last read message

    @ColumnInfo(name = "last_read_timestamp")
    val lastReadTimestamp: Long? = null,  // Unix timestamp (milliseconds) of last read message

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long  // Unix timestamp (milliseconds) when status last updated
)
