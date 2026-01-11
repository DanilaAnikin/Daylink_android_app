/**
 * GroupRepository.kt - Group Chat data access layer (formerly WorkspaceRepository)
 *
 * NOTE: Renamed from WorkspaceRepository to GroupRepository for terminology clarity.
 * This repository handles CHAT GROUPS (collaborative messaging groups), NOT organizational workspaces.
 * Organizational workspaces are managed by data/repository/WorkspaceRepository.kt
 *
 * Part of the Android Native Refactoring (Feature 017) implementing group chat
 * management with role-based permissions, member management, and real-time messaging.
 * This repository coordinates between ChatApiService (network) and Room DAOs (local storage)
 * for collaborative group chat operations.
 *
 * Architecture Layer: Data Layer - Repository Pattern
 * Dependencies:
 * - ChatApiService (Retrofit) for group chat API calls
 * - Room DAOs (GroupConversationDao, GroupMembershipDao, ChatMessageDao, UserDao)
 * - UnreadStatusDao for unread count tracking
 *
 * Key Features:
 * - Group CRUD operations (create, get, update)
 * - Member management (add, remove, search) with role-based access control
 * - Group messaging with real-time sync
 * - Role validation (owner/admin/editor/viewer permissions)
 * - Member capacity enforcement (max 100 members per group)
 * - Group deactivation handling (FR-018c)
 * - @ mention autocomplete for group members
 * - Unread message tracking per group
 *
 * @since 2025-01-14 (renamed 2025-10-17 for clarity)
 * @see com.daylink.app.network.ChatApiService
 * @see com.daylink.app.data.chat.GroupConversationDao
 */
package com.daylink.app.repository

import android.util.Log
import com.daylink.app.data.chat.*
import com.daylink.app.data.chat.User
import com.daylink.app.data.local.entities.GroupEntity
import com.daylink.app.data.local.entities.GroupMembershipEntity
import com.daylink.app.network.ChatApiService
import com.daylink.app.network.models.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.*

// No conversion functions needed - using GroupEntity directly

/**
 * Repository for group chat operations (formerly called "workspace" in chat context).
 *
 * Manages collaborative group chat features with role-based access control and
 * real-time messaging. Groups support up to 100 members with hierarchical
 * roles (owner > admin > editor > viewer).
 *
 * **Group Roles**:
 * - **Owner**: Full control, can delete group, manage admins
 * - **Admin**: Can add/remove members, manage group settings (cannot delete group)
 * - **Editor**: Can send messages, view all content (cannot manage members)
 * - **Viewer**: Read-only access to group (cannot send messages)
 *
 * **Member Management**:
 * - Maximum 100 members per group (enforced server-side and client-side)
 * - Add/remove members requires admin or owner role
 * - Users can leave group themselves (self-remove)
 * - Removed members retain read-only access to history (FR-062)
 *
 * **Group Messaging**:
 * - Real-time message sync via WebSocket
 * - Offline message queueing (handled by DirectMessagingRepository pattern)
 * - @ mention autocomplete with max 5 suggestions
 * - Unread count tracking per group
 *
 * **Deactivation Handling (FR-018c)**:
 * - Deactivated groups hidden from group list (isActive = false in DAO query)
 * - Direct link access still allowed for audit/archival purposes
 * - Messages remain accessible but sending new messages blocked
 *
 * **Thread Safety**: Most methods are suspend functions safe for coroutines.
 * Flow emissions occur on database query dispatcher.
 *
 * **Usage Example**:
 * ```kotlin
 * val repository = GroupRepository(chatApiService, workspaceDao, membershipDao, userDao, messageDao, unreadDao)
 *
 * // Create group with members
 * repository.createWorkspace("Team Alpha", listOf(userId1, userId2), currentUserId)
 *
 * // Get group members for @ autocomplete
 * val members = repository.searchMembers(workspaceId, "@john")
 *
 * // Send message in group
 * repository.sendWorkspaceMessage(workspaceId, "Hello team!", mentions, currentUserId, isOnline)
 *
 * // Add member (admin only)
 * repository.addMember(workspaceId, newUserId, "editor", currentUserId)
 * ```
 *
 * @property chatApiService Retrofit API service for group chat endpoints
 * @property groupConversationDao Room DAO for group persistence
 * @property groupMembershipDao Room DAO for member-group relationships
 * @property userDao Room DAO for user data
 * @property chatMessageDao Room DAO for message persistence
 * @property unreadStatusDao Room DAO for unread count tracking
 * @constructor Creates repository with injected dependencies
 */
class GroupRepository(
    private val chatApiService: ChatApiService,
    private val groupConversationDao: GroupConversationDao,
    private val groupMembershipDao: GroupMembershipDao,
    private val userDao: com.daylink.app.data.chat.UserDao,
    private val chatMessageDao: com.daylink.app.data.chat.ChatMessageDao,
    private val unreadStatusDao: UnreadStatusDao
) {
    companion object {
        private const val TAG = "GroupRepository"

        // Multiple date formats to handle different ISO 8601 variations
        private val dateFormats = listOf(
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSSSS", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            },
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            },
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            },
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            },
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            },
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
        )
    }

    // ============================================================================
    // Workspaces
    // ============================================================================

    /**
     * Get all groups for current user (Flow for reactive UI)
     * FR-013: List user's groups
     *
     * Note: DAO query filters WHERE isArchived = false (excludes archived groups from list)
     */
    fun getGroups(): Flow<List<GroupEntity>> {
        return groupConversationDao.getAllGroups()
    }

    /**
     * Get group by ID
     * FR-015: View group information
     *
     * Note: Returns group even if isArchived = true (for direct link access per FR-018c)
     */
    suspend fun getGroupById(groupId: String): GroupEntity? {
        return groupConversationDao.getGroupById(groupId)
    }

    /**
     * Create workspace
     * FR-011, FR-012: Create workspace with optional members
     *
     * Validation:
     * - Workspace name: 1-255 characters, non-empty after trim
     * - Member count: max 99 + creator = 100 total
     */
    suspend fun createWorkspace(
        name: String,
        memberIds: List<String>,
        currentUserId: String
    ): Result<GroupEntity> {
        return try {
            // Validate name
            val trimmedName = name.trim()
            if (trimmedName.isEmpty() || trimmedName.length > 255) {
                return Result.failure(Exception("Workspace name must be 1-255 characters"))
            }

            // Validate member count (creator is 100th member)
            if (memberIds.size > 99) {
                return Result.failure(Exception("Workspace at capacity (100 members max)"))
            }

            // Call backend API
            val response = chatApiService.createWorkspace(
                com.daylink.app.network.models.CreateWorkspaceRequest(trimmedName, memberIds)
            )

            if (response.isSuccessful && response.body() != null) {
                val workspaceResponse = response.body()!!

                // Map to GroupEntity
                val group = GroupEntity(
                    id = workspaceResponse.id,
                    name = workspaceResponse.name,
                    createdAt = parseTimestamp(workspaceResponse.createdAt) ?: System.currentTimeMillis(),
                    lastMessageAt = parseTimestamp(workspaceResponse.lastMessageAt),
                    lastMessagePreview = workspaceResponse.lastMessagePreview,
                    memberCount = workspaceResponse.memberCount,
                    myRole = workspaceResponse.myRole,
                    isArchived = workspaceResponse.isArchived
                )

                // Cache in Room
                groupConversationDao.insertGroup(group)

                // IMPORTANT: Also cache the creator's membership (as owner)
                val creatorMembership = GroupMembershipEntity(
                    groupId = group.id,
                    userId = currentUserId,
                    role = workspaceResponse.myRole, // Backend always returns role
                    joinedAt = group.createdAt
                )
                groupMembershipDao.insertMembership(creatorMembership)

                return Result.success(group)
            } else {
                return Result.failure(Exception("Failed to create workspace: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error creating workspace", e)
            return Result.failure(e)
        }
    }

    // ============================================================================
    // Members
    // ============================================================================

    /**
     * Get workspace members (Flow for reactive UI)
     */
    fun getWorkspaceMembers(workspaceId: String): Flow<List<User>> {
        return groupMembershipDao.getGroupMembers(workspaceId)
    }

    /**
     * Search workspace members for @ autocomplete
     * FR-021: Get workspace members for @ mention autocomplete
     *
     * Returns max 5 members filtered by query
     */
    suspend fun searchMembers(workspaceId: String, query: String): List<User> {
        return groupMembershipDao.searchGroupMembers(workspaceId, query)
    }

    /**
     * Add member to workspace
     * FR-017: Admin adds workspace member
     *
     * Validation:
     * - Current user must have admin role
     * - Workspace not at capacity (100 members max)
     */
    suspend fun addMember(
        workspaceId: String,
        userId: String,
        role: String = "editor",
        currentUserId: String
    ): Result<Unit> {
        return try {
            // Check current user role
            val currentUserRole = groupMembershipDao.getUserRole(workspaceId, currentUserId)
            if (currentUserRole != "admin" && currentUserRole != "owner") {
                return Result.failure(Exception("Only admins and owners can add members"))
            }

            // Check workspace capacity
            val workspace = groupConversationDao.getGroupById(workspaceId)
            if (workspace != null && workspace.memberCount >= 100) {
                return Result.failure(Exception("Workspace at capacity (100 members max)"))
            }

            // Call backend API
            val response = chatApiService.addWorkspaceMember(
                workspaceId,
                com.daylink.app.network.models.AddMemberRequest(userId, role)
            )

            if (response.isSuccessful && response.body() != null) {
                val memberResponse = response.body()!!

                // Cache membership in Room
                val membership = GroupMembershipEntity(
                    groupId = workspaceId,
                    userId = userId,
                    role = role,
                    joinedAt = parseTimestamp(memberResponse.joinedAt) ?: System.currentTimeMillis()
                )
                groupMembershipDao.insertMembership(membership)

                // Update workspace member count
                val newCount = groupMembershipDao.getMemberCount(workspaceId)
                groupConversationDao.updateMemberCount(workspaceId, newCount)

                return Result.success(Unit)
            } else {
                return Result.failure(Exception("Failed to add member: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error adding member", e)
            return Result.failure(e)
        }
    }

    /**
     * Remove member from workspace
     * FR-018b: User leaves workspace or admin removes member
     *
     * Validation:
     * - Current user can remove themselves
     * - Only admins can remove others
     */
    suspend fun removeMember(
        workspaceId: String,
        userId: String,
        currentUserId: String
    ): Result<Unit> {
        return try {
            // Check permissions
            if (userId != currentUserId) {
                // Removing someone else, must be admin or owner
                val currentUserRole = groupMembershipDao.getUserRole(workspaceId, currentUserId)
                if (currentUserRole != "admin" && currentUserRole != "owner") {
                    return Result.failure(Exception("Only admins and owners can remove other members"))
                }
            }

            // Call backend API
            val response = chatApiService.removeWorkspaceMember(workspaceId, userId.toIntOrNull() ?: 0)

            if (response.isSuccessful) {
                // Remove from Room
                groupMembershipDao.removeMembership(workspaceId, userId)

                // Update workspace member count
                val newCount = groupMembershipDao.getMemberCount(workspaceId)
                groupConversationDao.updateMemberCount(workspaceId, newCount)

                return Result.success(Unit)
            } else {
                return Result.failure(Exception("Failed to remove member: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error removing member", e)
            return Result.failure(e)
        }
    }

    /**
     * Check if user is removed from workspace (FR-062)
     *
     * Returns true if user no longer has membership (removed member)
     * Used for enforcing read-only access to workspace history
     */
    suspend fun isUserRemovedFromWorkspace(workspaceId: String, userId: String): Boolean {
        // First check if workspace exists in our cache with a valid role
        val workspace = groupConversationDao.getGroupById(workspaceId)
        if (workspace != null) {
            // Get myRole from membership table since GroupEntity doesn't have it
            val myRole = groupMembershipDao.getUserRole(workspaceId, userId)
            if (myRole != null && myRole.isNotEmpty()) {
                // We have the workspace with a role, so user is a member
                return false
            }
        }

        // Fallback: check membership table
        return groupMembershipDao.getUserRole(workspaceId, userId.toString()) == null
    }

    // ============================================================================
    // Messages
    // ============================================================================

    /**
     * Get messages for workspace (Flow for reactive UI)
     * FR-056: Load 50 messages
     */
    fun getWorkspaceMessages(workspaceId: String, limit: Int = 50): Flow<List<com.daylink.app.data.chat.ChatMessage>> {
        return chatMessageDao.getWorkspaceMessages(workspaceId, limit)
    }

    /**
     * Sync workspace messages from backend API to Room database
     * This MUST be called when opening a workspace to load messages
     */
    suspend fun syncWorkspaceMessages(
        workspaceId: String,
        currentUserId: String,
        limit: Int = 50
    ): Result<Int> {
        return try {
            Log.d(TAG, "Syncing workspace messages for workspace $workspaceId")

            // Fetch messages from backend using thread ID (same as workspace ID)
            val response = chatApiService.getMessages(
                threadId = workspaceId,  // Workspace ID = Thread ID
                limit = limit,
                beforeCursor = null
            )

            if (response.isSuccessful && response.body() != null) {
                val messagesResponse = response.body()!!
                Log.d(TAG, "Fetched ${messagesResponse.messages.size} messages for workspace $workspaceId")

                // Insert all messages into Room database
                messagesResponse.messages.forEach { messageResponse ->
                    val message = com.daylink.app.data.chat.ChatMessage(
                        id = messageResponse.id,
                        conversationId = null,
                        workspaceId = workspaceId,
                        senderId = messageResponse.senderId,
                        body = messageResponse.body,
                        timestamp = parseTimestamp(messageResponse.createdAt) ?: System.currentTimeMillis(),
                        isFromMe = messageResponse.senderId == currentUserId,
                        syncStatus = com.daylink.app.data.chat.ChatMessage.SyncStatus.SYNCED,
                        hasMentions = messageResponse.mentions?.isNotEmpty() ?: false
                    )
                    chatMessageDao.insertMessage(message)
                }

                return Result.success(messagesResponse.messages.size)
            } else {
                Log.e(TAG, "Failed to sync workspace messages: ${response.code()}")
                return Result.failure(Exception("Failed to sync messages: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing workspace messages", e)
            return Result.failure(e)
        }
    }

    /**
     * Send message in workspace
     * FR-014: Send message in workspace conversation
     *
     * Note: Message sending logic similar to DirectMessagingRepository
     */
    suspend fun sendWorkspaceMessage(
        workspaceId: String,
        body: String,
        mentions: List<MentionRequest> = emptyList(),
        currentUserId: String,
        isOnline: Boolean
    ): Result<com.daylink.app.data.chat.ChatMessage> {
        return try {
            // Check if user is removed from workspace (FR-062)
            if (isUserRemovedFromWorkspace(workspaceId, currentUserId)) {
                return Result.failure(Exception("You are no longer a member of this workspace"))
            }

            if (isOnline) {
                // Get workspace's thread ID (workspace is linked to chat thread)
                val workspace = groupConversationDao.getGroupById(workspaceId)
                    ?: return Result.failure(Exception("Workspace not found"))

                // Send via API using workspace's thread ID
                // Note: Backend associates workspace with thread via workspace_id field
                val response = chatApiService.sendMessage(
                    threadId = workspace.id, // Workspace ID is also thread ID
                    request = SendMessageRequest(body, mentions)
                )

                if (response.isSuccessful && response.body() != null) {
                    val messageResponse = response.body()!!

                    // Map to Room message
                    val message = com.daylink.app.data.chat.ChatMessage(
                        id = messageResponse.id,
                        conversationId = null,
                        workspaceId = workspaceId,
                        senderId = messageResponse.senderId,
                        body = messageResponse.body,
                        timestamp = parseTimestamp(messageResponse.createdAt) ?: System.currentTimeMillis(),
                        isFromMe = messageResponse.senderId == currentUserId,
                        syncStatus = com.daylink.app.data.chat.ChatMessage.SyncStatus.SYNCED,
                        hasMentions = messageResponse.mentions.isNotEmpty()
                    )

                    // Insert to Room
                    chatMessageDao.insertMessage(message)

                    // Update workspace last message (only 2 parameters)
                    groupConversationDao.updateLastMessage(
                        workspaceId,
                        message.timestamp
                    )

                    return Result.success(message)
                } else {
                    return Result.failure(Exception("Failed to send message: ${response.code()}"))
                }
            } else {
                return Result.failure(Exception("Offline - message queued (handled by DirectMessagingRepository)"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error sending workspace message", e)
            return Result.failure(e)
        }
    }

    /**
     * Get unread count for all workspace conversations
     * FR-037: Unread badge on Workspaces tab
     */
    fun getWorkspacesUnreadCount(userId: String): Flow<Int> {
        return unreadStatusDao.getWorkspacesUnreadCount(userId)
    }

    /**
     * Sync all groups metadata from backend
     */
    suspend fun syncGroups(currentUserId: String): Result<Int> {
        return try {
            // Fetch all workspaces from backend
            val response = chatApiService.getWorkspaces()

            if (response.isSuccessful && response.body() != null) {
                val workspaces = response.body()!!.workspaces

                // Update Room database
                workspaces.forEach { workspaceResponse ->
                    val group = GroupEntity(
                        id = workspaceResponse.id,
                        name = workspaceResponse.name,
                        createdAt = parseTimestamp(workspaceResponse.createdAt) ?: System.currentTimeMillis(),
                        lastMessageAt = parseTimestamp(workspaceResponse.lastMessageAt),
                        lastMessagePreview = workspaceResponse.lastMessagePreview,
                        memberCount = workspaceResponse.memberCount, // Backend always returns count
                        myRole = workspaceResponse.myRole, // Backend always returns role
                        isArchived = false
                    )
                    groupConversationDao.insertGroup(group)

                    // Also sync current user's membership for this group
                    val membership = GroupMembershipEntity(
                        groupId = group.id,
                        userId = currentUserId.toString(),
                        role = workspaceResponse.myRole, // Backend always returns role
                        joinedAt = group.createdAt
                    )
                    groupMembershipDao.insertMembership(membership)
                }

                return Result.success(workspaces.size)
            } else {
                return Result.failure(Exception("Failed to sync workspaces: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing workspaces", e)
            return Result.failure(e)
        }
    }

    // ============================================================================
    // Utility Methods
    // ============================================================================

    /**
     * Parse ISO 8601 timestamp to milliseconds
     * Handles multiple ISO 8601 formats including:
     * - 2024-10-09T12:34:56.123456 (Python isoformat with microseconds)
     * - 2024-10-09T12:34:56 (without microseconds)
     * - 2024-10-09T12:34:56Z (with Z suffix)
     * - 2024-10-09T12:34:56.123456Z (with microseconds and Z)
     */
    private fun parseTimestamp(timestamp: String?): Long? {
        if (timestamp == null) return null

        // Try each date format until one succeeds
        for (format in dateFormats) {
            try {
                return format.parse(timestamp)?.time
            } catch (e: Exception) {
                // Continue to next format
                continue
            }
        }

        // If all formats fail, log the error and return null
        Log.w(TAG, "Failed to parse timestamp: $timestamp")
        return null
    }
}
