package com.danila.voiceassistant.network.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Request/Response models for ChatApiService (T024)
 *
 * Based on contracts/android-chat-api.yaml schemas
 */

// ============================================================================
// Common Models
// ============================================================================

@Serializable
data class ThreadMember(
    @SerialName("user_id") val userId: String,
    @SerialName("email") val email: String,
    @SerialName("username") val username: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("last_name") val lastName: String,
    @SerialName("avatar_url") val avatarUrl: String?,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("joined_at") val joinedAt: String
) {
    /**
     * Convert ThreadMember to User entity for caching in Room database
     */
    fun toUserEntity(): com.daylink.app.data.chat.User {
        return com.daylink.app.data.chat.User(
            id = userId,
            username = username,
            email = email,
            firstName = firstName,
            lastName = lastName,
            avatarUrl = avatarUrl,
            isActive = isActive,
            cachedAt = System.currentTimeMillis()
        )
    }
}

// ============================================================================
// Direct Messages
// ============================================================================

@Serializable
data class ChatThreadsResponse(
    @SerialName("threads") val threads: List<WorkspaceChatThreadResponse>,
    @SerialName("total") val total: Int,
    @SerialName("has_more") val hasMore: Boolean
)

@Serializable
data class WorkspaceChatThreadResponse(
    @SerialName("id") val id: String,
    @SerialName("workspace_id") val workspaceId: String?,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String?,
    @SerialName("last_message_at") val lastMessageAt: String?,
    @SerialName("last_message_preview") val lastMessagePreview: String?,
    @SerialName("member_count") val memberCount: Int,
    @SerialName("members") val members: List<ThreadMember>
)

/**
 * Request model for creating direct message thread (Feature 009)
 */
@Serializable
data class CreateDirectThreadRequest(
    @SerialName("other_user_id")
    val otherUserId: String
)

/**
 * Response model for direct message thread (Feature 009)
 * Maps to backend DirectThreadResponse schema
 */
@Serializable
data class ChatThreadResponse(
    @SerialName("id")
    val id: String,

    @SerialName("participant1_id")
    val participant1Id: String,

    @SerialName("participant2_id")
    val participant2Id: String,

    @SerialName("created_at")
    val createdAt: String, // ISO 8601 timestamp

    @SerialName("last_message_at")
    val lastMessageAt: String? = null, // ISO 8601 timestamp, nullable

    @SerialName("last_message_preview")
    val lastMessagePreview: String? = null, // First 50 chars, nullable

    @SerialName("is_existing")
    val isExisting: Boolean = false // True if conversation already existed
)

// ============================================================================
// Workspaces
// ============================================================================

@Serializable
data class WorkspacesResponse(
    @SerialName("workspaces") val workspaces: List<WorkspaceResponse>,
    @SerialName("total") val total: Int
)

@Serializable
data class WorkspaceResponse(
    @SerialName("id") val id: String,
    @SerialName("name") val name: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String?,
    @SerialName("last_message_at") val lastMessageAt: String?,
    @SerialName("last_message_preview") val lastMessagePreview: String?,
    @SerialName("member_count") val memberCount: Int,
    @SerialName("my_role") val myRole: String, // "admin" or "member"
    @SerialName("is_archived") val isArchived: Boolean
)

@Serializable
data class CreateWorkspaceRequest(
    @SerialName("name") val name: String,
    @SerialName("member_ids") val memberIds: List<String>
)

@Serializable
data class WorkspaceMembersResponse(
    @SerialName("members") val members: List<WorkspaceMemberResponse>
)

@Serializable
data class WorkspaceMemberResponse(
    @SerialName("user_id") val userId: String,
    @SerialName("username") val username: String,
    @SerialName("email") val email: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("last_name") val lastName: String,
    @SerialName("avatar_url") val avatarUrl: String?,
    @SerialName("workspace_id") val workspaceId: String,
    @SerialName("role") val role: String, // "admin" or "member"
    @SerialName("joined_at") val joinedAt: String
)

@Serializable
data class AddMemberRequest(
    @SerialName("user_id") val userId: String,
    @SerialName("role") val role: String = "member"
)

// ============================================================================
// Messages
// ============================================================================

@Serializable
data class MessagesResponse(
    @SerialName("messages") val messages: List<ChatMessageResponse>,
    @SerialName("has_more") val hasMore: Boolean,
    @SerialName("next_cursor") val nextCursor: String?
)

@Serializable
data class ChatMessageResponse(
    @SerialName("id") val id: String,
    @SerialName("thread_id") val threadId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("sender_username") val senderUsername: String,
    @SerialName("sender_avatar_url") val senderAvatarUrl: String?,
    @SerialName("body") val body: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("mentions") val mentions: List<MentionResponse>,
    @SerialName("delivered_at") val deliveredAt: String? = null,
    @SerialName("read_at") val readAt: String? = null
)

@Serializable
data class MentionResponse(
    @SerialName("user_id") val userId: String,
    @SerialName("username") val username: String,
    @SerialName("position") val position: Int
)

@Serializable
data class SendMessageRequest(
    @SerialName("body") val body: String,
    @SerialName("mentions") val mentions: List<MentionRequest> = emptyList()
)

@Serializable
data class MentionRequest(
    @SerialName("user_id") val userId: String,
    @SerialName("position") val position: Int
)

// ============================================================================
// Search
// ============================================================================

@Serializable
data class UserSearchResponse(
    @SerialName("users") val users: List<UserSearchResult>,
    @SerialName("query") val query: String
)

@Serializable
data class UserSearchResult(
    @SerialName("id") val id: String,
    @SerialName("firstName") val firstName: String,  // Backend uses camelCase
    @SerialName("lastName") val lastName: String,    // Backend uses camelCase
    @SerialName("avatarUrl") val avatarUrl: String?  // Backend uses camelCase
) {
    /**
     * Convert to local User entity for caching
     * Note: username and email are set to firstName for display purposes
     */
    fun toUserEntity(): com.daylink.app.data.chat.User {
        return com.daylink.app.data.chat.User(
            id = id,
            username = "$firstName $lastName",  // Use full name as username
            email = "",  // Email not provided by search API for privacy
            firstName = firstName,
            lastName = lastName,
            avatarUrl = avatarUrl,
            isActive = true,
            cachedAt = System.currentTimeMillis()
        )
    }
}

// ============================================================================
// Unread Counts
// ============================================================================

@Serializable
data class UnreadCountsResponse(
    @SerialName("total_unread") val totalUnread: Int,
    @SerialName("direct_messages_unread") val directMessagesUnread: Int,
    @SerialName("workspaces_unread") val workspacesUnread: Int,
    @SerialName("conversations") val conversations: List<ConversationUnreadStatus>
)

@Serializable
data class ConversationUnreadStatus(
    @SerialName("thread_id") val threadId: String,
    @SerialName("unread_count") val unreadCount: Int,
    @SerialName("is_muted") val isMuted: Boolean
)

@Serializable
data class MuteThreadRequest(
    @SerialName("is_muted") val isMuted: Boolean
)
