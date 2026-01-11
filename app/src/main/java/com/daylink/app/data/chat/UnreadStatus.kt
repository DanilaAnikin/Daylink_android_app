package com.daylink.app.data.chat

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * UnreadStatus entity (T018) - Tracks unread counts per conversation
 *
 * Composite primary key: (conversationId, userId)
 */
@Entity(
    tableName = "unread_status",
    primaryKeys = ["conversation_id", "user_id"]
)
data class UnreadStatus(
    @ColumnInfo(name = "conversation_id")
    val conversationId: String, // DirectConversation or WorkspaceConversation ID

    @ColumnInfo(name = "user_id")
    val userId: String, // Always current user UUID

    @ColumnInfo(name = "unread_count")
    val unreadCount: Int = 0,

    @ColumnInfo(name = "last_read_timestamp")
    val lastReadTimestamp: Long? = null,

    @ColumnInfo(name = "is_muted")
    val isMuted: Boolean = false
)
