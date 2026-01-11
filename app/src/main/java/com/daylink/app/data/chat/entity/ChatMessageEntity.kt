// data/chat/entity/ChatMessageEntity.kt
package com.daylink.app.data.chat.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.local.enums.MessageDeliveryStatus

/**
 * Room entity for chat messages
 *
 * Represents messages within Matrix chat rooms. Stores message content, metadata,
 * and delivery status for offline-first messaging.
 * Table: chat_messages
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * ## Relationships
 * - Belongs to ChatRoomEntity (N:1, required)
 * - Referenced by UnreadStatusEntity (1:1, optional)
 *
 * ## Message Types
 * - Text messages with optional formatting
 * - Sender information (Matrix user ID, display name, avatar)
 * - Delivery status tracking
 *
 * ## Matrix Integration
 * - matrixEventId: Unique Matrix event identifier
 * - senderMatrixId: Sender's Matrix user ID (e.g., "@user:daylink.local")
 * - Synced with Matrix Synapse homeserver
 *
 * ## Offline Support
 * - Local cache of messages for offline viewing
 * - Delivery status for sent messages
 * - isFromMe flag for message bubbles
 *
 * ## Constraints
 * - body: Required
 * - matrixEventId: Unique across all messages
 * - deliveryStatus: Must be valid MessageDeliveryStatus enum value
 *
 * ## Indexes
 * - idx_chat_messages_room_id: Filter messages by room
 * - idx_chat_messages_matrix_event_id: Unique lookup by Matrix event ID
 * - idx_chat_messages_room_timestamp: Chronological message ordering
 * - idx_chat_messages_room_status: Filter by delivery status
 * - idx_chat_messages_sender: Filter messages by sender
 */
@Entity(
    tableName = "matrix_chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatRoomEntity::class,
            parentColumns = ["id"],
            childColumns = ["room_id"],
            onDelete = ForeignKey.CASCADE  // Delete messages when room deleted
        )
    ],
    indices = [
        Index("room_id"),
        Index(value = ["matrix_event_id"], unique = true),
        Index(value = ["room_id", "timestamp"]),  // Compound for chronological ordering
        Index(value = ["room_id", "delivery_status"]),  // Compound for status filtering
        Index("sender_matrix_id")
    ]
)
data class ChatMessageEntity(
    @PrimaryKey
    val id: String,  // UUID as String

    @ColumnInfo(name = "matrix_event_id")
    val matrixEventId: String,  // Matrix event ID (e.g., "$abc123:daylink.local")

    @ColumnInfo(name = "room_id")
    val roomId: String,  // Parent room UUID

    @ColumnInfo(name = "sender_matrix_id")
    val senderMatrixId: String,  // Sender's Matrix user ID

    @ColumnInfo(name = "sender_display_name")
    val senderDisplayName: String,  // Sender's display name

    @ColumnInfo(name = "sender_avatar_url")
    val senderAvatarUrl: String? = null,  // Sender's avatar URL

    @ColumnInfo(name = "body")
    val body: String,  // Message text content

    @ColumnInfo(name = "formatted_body")
    val formattedBody: String? = null,  // HTML formatted message (optional)

    @ColumnInfo(name = "timestamp")
    val timestamp: Long,  // Unix timestamp (milliseconds) when message was sent

    @ColumnInfo(name = "delivery_status")
    val deliveryStatus: MessageDeliveryStatus,  // Message delivery status

    @ColumnInfo(name = "is_from_me")
    val isFromMe: Boolean,  // True if sent by current user

    @ColumnInfo(name = "created_at")
    val createdAt: Long,  // Unix timestamp (milliseconds) when locally created

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long  // Unix timestamp (milliseconds) when last updated
) {
    init {
        require(body.isNotBlank()) { "Message body cannot be empty" }
        require(matrixEventId.isNotBlank()) { "Matrix event ID cannot be empty" }
        require(senderMatrixId.isNotBlank()) { "Sender Matrix ID cannot be empty" }
        require(senderDisplayName.isNotBlank()) { "Sender display name cannot be empty" }
    }
}
