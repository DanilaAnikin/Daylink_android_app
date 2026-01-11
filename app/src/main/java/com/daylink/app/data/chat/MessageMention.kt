package com.daylink.app.data.chat

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * MessageMention entity (T017) - Tracks @ mentions
 *
 * Composite primary key: (messageId, mentionedUserId)
 */
@Entity(
    tableName = "message_mentions",
    primaryKeys = ["message_id", "mentioned_user_id"],
    foreignKeys = [
        ForeignKey(
            entity = ChatMessage::class,
            parentColumns = ["id"],
            childColumns = ["message_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["mentioned_user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("message_id"),
        Index("mentioned_user_id")
    ]
)
data class MessageMention(
    @ColumnInfo(name = "message_id")
    val messageId: String,

    @ColumnInfo(name = "mentioned_user_id")
    val mentionedUserId: Int,

    @ColumnInfo(name = "mention_text")
    val mentionText: String, // e.g., "@JohnDoe"

    @ColumnInfo(name = "position")
    val position: Int // Character offset in message body
)
