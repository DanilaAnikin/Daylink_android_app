package com.danila.voiceassistant.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * ChatMessage - AI bot conversation history (legacy)
 *
 * **DEPRECATED**: This entity stores AI bot chat history (user messages and assistant responses).
 * It is NOT used for the native chat feature (Feature 006) which uses
 * [com.danila.voiceassistant.data.chat.ChatMessage] (imported as ChatThreadMessage in AppDatabase).
 *
 * **Naming Collision Warning**:
 * - This entity: [com.danila.voiceassistant.data.ChatMessage] (AI bot history, table: chat_messages)
 * - Native chat: [com.danila.voiceassistant.data.chat.ChatMessage] (user-to-user messages, table: chat_thread_messages)
 *
 * **Used By**:
 * - ConversationHistoryViewModel (displays AI bot chat history)
 * - ChatMessageDao (legacy DAO for AI bot messages)
 *
 * **Migration Plan**: Consider renaming to "AiBotMessage" in future database schema version
 * to eliminate naming confusion with native chat messages.
 *
 * @property id Unique message ID (UUID)
 * @property userMessage User's question/prompt
 * @property assistantResponse AI assistant's response
 * @property timestamp Message timestamp (epoch milliseconds)
 * @property userId User ID (not UUID - legacy integer-based user ID)
 * @property sessionId Optional chat session ID
 * @property category Optional message category
 */
@Entity(
    tableName = "chat_messages",
    indices = [
        androidx.room.Index(value = ["userId"]),
        androidx.room.Index(value = ["timestamp"]),
        androidx.room.Index(value = ["userId", "timestamp"])
    ]
)
data class ChatMessage(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val userMessage: String,
    val assistantResponse: String,
    val timestamp: Long = System.currentTimeMillis(),
    val userId: String,
    val sessionId: String? = null,
    val category: String? = null
)