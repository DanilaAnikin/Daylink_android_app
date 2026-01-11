package com.danila.voiceassistant.data.chat

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.chat.User

/**
 * ChatMessage entity (T016) - Single text message
 *
 * Exactly one of conversationId OR workspaceId must be non-null
 *
 * NOTE: Table name changed from "chat_messages" to "chat_thread_messages" to avoid conflict
 * with existing com.danila.voiceassistant.data.ChatMessage entity
 */
@Entity(
    tableName = "chat_thread_messages",
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["sender_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("conversation_id"),
        Index("workspace_id"),
        Index("sender_id"),
        Index("timestamp")
    ]
)
data class ChatMessage(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String, // UUID from backend

    @ColumnInfo(name = "conversation_id")
    val conversationId: String? = null, // For direct messages

    @ColumnInfo(name = "workspace_id")
    val workspaceId: String? = null, // For workspace messages

    @ColumnInfo(name = "sender_id")
    val senderId: String,

    @ColumnInfo(name = "body")
    val body: String,

    @ColumnInfo(name = "timestamp")
    val timestamp: Long,

    @ColumnInfo(name = "is_from_me")
    val isFromMe: Boolean,

    @ColumnInfo(name = "sync_status")
    val syncStatus: SyncStatus = SyncStatus.SYNCED,

    @ColumnInfo(name = "has_mentions")
    val hasMentions: Boolean = false,

    @ColumnInfo(name = "delivered_at")
    val deliveredAt: Long? = null,  // Timestamp when message was delivered to recipient

    @ColumnInfo(name = "read_at")
    val readAt: Long? = null  // Timestamp when message was read by recipient
) {
    enum class SyncStatus {
        SYNCED,   // Successfully synced with backend
        PENDING,  // Waiting for sync
        FAILED    // Sync failed, needs retry
    }

    /**
     * Get the delivery status for display
     * - SENT: Message sent but not delivered (1 gray check)
     * - DELIVERED: Message delivered but not read (2 gray checks)
     * - READ: Message read by recipient (2 blue checks)
     */
    enum class DeliveryStatus {
        SENT,       // Message sent but not delivered
        DELIVERED,  // Message delivered but not read
        READ        // Message read by recipient
    }

    fun getDeliveryStatus(): DeliveryStatus {
        return when {
            readAt != null -> DeliveryStatus.READ
            deliveredAt != null -> DeliveryStatus.DELIVERED
            else -> DeliveryStatus.SENT
        }
    }
}
