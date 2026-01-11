package com.daylink.app.data.chat

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * DirectConversation entity (T013) - 1-to-1 private chat
 *
 * Represents direct messaging between two users.
 * Foreign keys ensure referential integrity.
 */
@Entity(
    tableName = "direct_conversations",
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["participant1_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["participant2_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("participant1_id"),
        Index("participant2_id"),
        Index("last_message_at")
    ]
)
data class DirectConversation(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String, // UUID from backend

    @ColumnInfo(name = "participant1_id")
    val participant1Id: String, // Current user UUID

    @ColumnInfo(name = "participant2_id")
    val participant2Id: String, // Other user UUID

    @ColumnInfo(name = "last_message_at")
    val lastMessageAt: Long? = null,

    @ColumnInfo(name = "last_message_preview")
    val lastMessagePreview: String? = null,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "is_archived")
    val isArchived: Boolean = false
)
