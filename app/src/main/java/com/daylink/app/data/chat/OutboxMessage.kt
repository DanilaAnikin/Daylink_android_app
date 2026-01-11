package com.daylink.app.data.chat

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * OutboxMessage entity (T019 + T002) - Offline message and conversation creation queue
 *
 * Queues messages and conversation creation requests sent while offline or failed to send for retry.
 *
 * Message queue: Max retry count: 3 (per spec FR-004c)
 * Conversation creation queue: Max retry count: 5 (per spec 009 NFR-002)
 */
@Entity(
    tableName = "outbox_messages",
    indices = [
        Index(value = ["request_type", "status"], name = "index_outbox_request_type")
    ]
)
data class OutboxMessage(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0, // Local-only ID

    // For message queueing (existing)
    @ColumnInfo(name = "conversation_id")
    val conversationId: String? = null,

    @ColumnInfo(name = "workspace_id")
    val workspaceId: String? = null,

    @ColumnInfo(name = "body")
    val body: String,

    // NEW: For conversation creation queueing (Feature 009)
    @ColumnInfo(name = "request_type")
    val requestType: String = "MESSAGE", // "MESSAGE" or "CREATE_CONVERSATION"

    @ColumnInfo(name = "target_user_id")
    val targetUserId: String? = null, // For CREATE_CONVERSATION: other user UUID

    // Common fields
    @ColumnInfo(name = "timestamp")
    val timestamp: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "retry_count")
    val retryCount: Int = 0,

    @ColumnInfo(name = "status")
    val status: OutboxStatus = OutboxStatus.PENDING,

    @ColumnInfo(name = "error_message")
    val errorMessage: String? = null
) {
    enum class OutboxStatus {
        PENDING,   // Waiting to send
        SENDING,   // Currently sending
        FAILED     // Failed after max retries (3 for messages, 5 for conversation creation)
    }

    companion object {
        const val REQUEST_TYPE_MESSAGE = "MESSAGE"
        const val REQUEST_TYPE_CREATE_CONVERSATION = "CREATE_CONVERSATION"

        const val MAX_RETRIES_MESSAGE = 3
        const val MAX_RETRIES_CONVERSATION = 5
    }
}
