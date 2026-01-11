// data/chat/entity/OutboxMessageEntity.kt
package com.daylink.app.data.chat.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.chat.entity.ChatRoomEntity

/**
 * Room entity for outbound message queue
 *
 * Manages messages waiting to be sent to Matrix server. Provides reliable
 * message delivery with retry logic and exponential backoff.
 * Table: chat_outbox
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * ## Relationships
 * - Belongs to ChatRoomEntity (N:1, required)
 *
 * ## Retry Logic
 * - retryCount: Number of send attempts
 * - nextRetryAt: Timestamp for next retry attempt
 * - Exponential backoff: 5s, 10s, 30s, 1m, 5m
 * - Max retries: 5 attempts before marking as failed
 *
 * ## Transaction IDs
 * - transactionId: Client-generated unique ID for idempotency
 * - Prevents duplicate sends if retry occurs
 *
 * ## FIFO Queue
 * - Messages processed in order of creation (createdAt)
 * - Ensures chronological message ordering
 *
 * ## Constraints
 * - body: Required
 * - transactionId: Required, unique per message
 * - retryCount: Non-negative integer
 *
 * ## Indexes
 * - idx_chat_outbox_room_id: Filter by room
 * - idx_chat_outbox_created_at: FIFO ordering
 * - idx_chat_outbox_retry_count: Find failed messages
 * - idx_chat_outbox_next_retry_at: Find messages ready for retry
 */
@Entity(
    tableName = "chat_outbox",
    foreignKeys = [
        ForeignKey(
            entity = ChatRoomEntity::class,
            parentColumns = ["id"],
            childColumns = ["room_id"],
            onDelete = ForeignKey.CASCADE  // Delete outbox when room deleted
        )
    ],
    indices = [
        Index("room_id"),
        Index("created_at"),  // FIFO ordering
        Index("retry_count"),  // Find failed messages
        Index("next_retry_at")  // Find messages ready for retry
    ]
)
data class OutboxMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,  // Auto-increment primary key

    @ColumnInfo(name = "room_id")
    val roomId: String,  // Target room UUID

    @ColumnInfo(name = "body")
    val body: String,  // Message text content

    @ColumnInfo(name = "transaction_id")
    val transactionId: String,  // Client-generated transaction ID for idempotency

    @ColumnInfo(name = "retry_count")
    val retryCount: Int = 0,  // Number of send attempts

    @ColumnInfo(name = "created_at")
    val createdAt: Long,  // Unix timestamp (milliseconds) when queued

    @ColumnInfo(name = "next_retry_at")
    val nextRetryAt: Long? = null  // Unix timestamp (milliseconds) for next retry
) {
    init {
        require(body.isNotBlank()) { "Message body cannot be empty" }
        require(transactionId.isNotBlank()) { "Transaction ID cannot be empty" }
        require(retryCount >= 0) { "Retry count must be non-negative" }
    }
}
