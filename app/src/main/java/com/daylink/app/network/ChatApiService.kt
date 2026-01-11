package com.daylink.app.network

import com.daylink.app.network.models.*
import com.daylink.app.network.models.CreateNotificationRequest
import com.daylink.app.network.models.CreateNotificationResponse
import retrofit2.Response
import retrofit2.http.*

/**
 * ChatApiService (T024) - Retrofit interface for chat REST endpoints
 *
 * Implements 14 endpoints from contracts/android-chat-api.yaml:
 * - Direct Messages: GET/POST /api/chat/threads, GET /api/chat/threads/{id}
 * - Workspaces: GET/POST /api/workspaces, GET /api/workspaces/{id}, GET/POST /api/workspaces/{id}/members
 * - Messages: GET/POST /api/chat/threads/{id}/messages, POST /api/chat/messages/{id}/read
 * - Search: GET /api/users/search
 * - Unread: GET /api/chat/unread, POST /api/chat/threads/{id}/mute
 *
 * All endpoints require JWT Bearer token (handled by AuthInterceptor in T026)
 */
interface ChatApiService {

    // ============================================================================
    // Direct Messages
    // ============================================================================

    /**
     * Get all chat threads for current user
     * FR-004, FR-007: List direct message conversations
     */
    @GET("/api/chat/threads")
    suspend fun getChatThreads(
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0
    ): Response<ChatThreadsResponse>

    /**
     * Create new direct message thread (Feature 009 - T017)
     * FR-005, FR-008: Start direct conversation
     *
     * Endpoint: POST /api/chat/direct-threads
     * Idempotent: Returns existing conversation if already exists (200 OK)
     * Creates new conversation if none exists (201 Created)
     */
    @Headers("Content-Type: application/json")
    @POST("/api/chat/direct-threads")
    suspend fun createDirectThread(
        @Body request: CreateDirectThreadRequest
    ): Response<ChatThreadResponse>

    /**
     * Get chat thread details
     * FR-007: View conversation history metadata
     */
    @GET("/api/chat/threads/{thread_id}")
    suspend fun getChatThread(
        @Path("thread_id") threadId: String
    ): Response<ChatThreadResponse>

    /**
     * Send message in direct message thread
     * FR-008: Send message in direct conversation
     */
    @Headers("Content-Type: application/json")
    @POST("/api/chat/direct-threads/{thread_id}/messages")
    suspend fun sendDirectMessage(
        @Path("thread_id") threadId: String,
        @Body request: SendMessageRequest
    ): Response<ChatMessageResponse>

    /**
     * Get messages from direct message thread
     * FR-056, FR-057: Load 50 messages, scroll for more
     */
    @GET("/api/chat/direct-threads/{thread_id}/messages")
    suspend fun getDirectMessages(
        @Path("thread_id") threadId: String,
        @Query("limit") limit: Int = 50,
        @Query("cursor") cursor: String? = null
    ): Response<MessagesResponse>

    // ============================================================================
    // Workspaces
    // ============================================================================

    /**
     * Get all workspaces for current user
     * FR-013: List user's workspaces
     * UPDATED: Changed from /api/workspaces to /api/v1/workspaces (correct endpoint)
     */
    @GET("/api/v1/workspaces")
    suspend fun getWorkspaces(
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0
    ): Response<WorkspacesResponse>

    /**
     * Create new workspace
     * FR-011, FR-012: Create workspace with optional members
     * UPDATED: Changed from /api/workspaces to /api/v1/workspaces (correct endpoint)
     */
    @Headers("Content-Type: application/json")
    @POST("/api/v1/workspaces")
    suspend fun createWorkspace(
        @Body request: CreateWorkspaceRequest
    ): Response<WorkspaceResponse>

    /**
     * Get workspace details
     * FR-015: View workspace information
     * UPDATED: Changed from /api/workspaces to /api/v1/workspaces (correct endpoint)
     */
    @GET("/api/v1/workspaces/{workspace_id}")
    suspend fun getWorkspace(
        @Path("workspace_id") workspaceId: String
    ): Response<WorkspaceResponse>

    /**
     * Get workspace members
     * FR-021: Get workspace members for @ mention autocomplete
     * UPDATED: Changed from /api/workspaces to /api/v1/workspaces (correct endpoint)
     */
    @GET("/api/v1/workspaces/{workspace_id}/members")
    suspend fun getWorkspaceMembers(
        @Path("workspace_id") workspaceId: String,
        @Query("query") query: String? = null,
        @Query("limit") limit: Int = 5
    ): Response<WorkspaceMembersResponse>

    /**
     * Add member to workspace
     * FR-017: Admin adds workspace member
     * UPDATED: Changed from /api/workspaces to /api/v1/workspaces (correct endpoint)
     */
    @Headers("Content-Type: application/json")
    @POST("/api/v1/workspaces/{workspace_id}/members")
    suspend fun addWorkspaceMember(
        @Path("workspace_id") workspaceId: String,
        @Body request: AddMemberRequest
    ): Response<WorkspaceMemberResponse>

    /**
     * Remove member from workspace or leave workspace
     * FR-018b: User leaves workspace
     * UPDATED: Changed from /api/workspaces to /api/v1/workspaces (correct endpoint)
     */
    @DELETE("/api/v1/workspaces/{workspace_id}/members/{user_id}")
    suspend fun removeWorkspaceMember(
        @Path("workspace_id") workspaceId: String,
        @Path("user_id") userId: Int
    ): Response<Unit>

    // ============================================================================
    // Messages
    // ============================================================================

    /**
     * Get messages for chat thread
     * FR-056, FR-057: Load 50 messages, scroll for more
     */
    @GET("/api/chat/threads/{thread_id}/messages")
    suspend fun getMessages(
        @Path("thread_id") threadId: String,
        @Query("limit") limit: Int = 50,
        @Query("before_cursor") beforeCursor: String? = null
    ): Response<MessagesResponse>

    /**
     * Send message in chat thread
     * FR-008, FR-014: Send message in direct/workspace conversation
     * FR-009: Real-time delivery <1s via WebSocket
     */
    @Headers("Content-Type: application/json")
    @POST("/api/chat/threads/{thread_id}/messages")
    suspend fun sendMessage(
        @Path("thread_id") threadId: String,
        @Body request: SendMessageRequest
    ): Response<ChatMessageResponse>

    /**
     * Mark message as delivered
     * Called when recipient's device receives the message
     */
    @POST("/api/v1/chat/threads/{thread_id}/messages/{message_id}/delivered")
    suspend fun markMessageDelivered(
        @Path("thread_id") threadId: String,
        @Path("message_id") messageId: String
    ): Response<ChatMessageResponse>

    /**
     * Mark message as read
     * FR-033: Mark messages as read when conversation opens
     * Automatically marks as delivered if not already
     */
    @POST("/api/v1/chat/threads/{thread_id}/messages/{message_id}/read")
    suspend fun markMessageAsRead(
        @Path("thread_id") threadId: String,
        @Path("message_id") messageId: String
    ): Response<ChatMessageResponse>

    // ============================================================================
    // Search
    // ============================================================================

    /**
     * Search for users
     * FR-006, FR-006b, FR-006c: User search with priority and limits
     */
    @GET("/api/users/search")
    suspend fun searchUsers(
        @Query("query") query: String,
        @Query("limit") limit: Int = 10
    ): Response<UserSearchResponse>

    // ============================================================================
    // Unread Counts
    // ============================================================================

    /**
     * Get unread message counts
     * FR-029, FR-031: Display unread counts per conversation
     */
    @GET("/api/chat/unread")
    suspend fun getUnreadCounts(): Response<UnreadCountsResponse>

    /**
     * Mute/unmute conversation
     * FR-037b: Mute conversation to suppress push notifications
     */
    @Headers("Content-Type: application/json")
    @POST("/api/chat/threads/{thread_id}/mute")
    suspend fun muteThread(
        @Path("thread_id") threadId: String,
        @Body request: MuteThreadRequest
    ): Response<Unit>

    // ============================================================================
    // Notifications
    // ============================================================================

    /**
     * Create notification in workspace (authenticated endpoint)
     * FR-NOTIF-001: Save captured notifications to backend database
     *
     * **Backend Endpoint**: POST /api/v1/workspaces/{workspace_id}/notifications
     * **Authentication**: Requires JWT Bearer token (handled by AuthInterceptor)
     * **Success Response**: 201 Created
     *
     * This endpoint is authenticated and requires valid JWT token.
     * Used by NotificationListenerService to save captured Android notifications.
     *
     * @param workspaceId Workspace UUID where notification should be saved
     * @param request Notification creation request with message, source app, channel, timestamp
     * @return Created notification response with notification ID
     */
    @Headers("Content-Type: application/json")
    @POST("/api/v1/workspaces/{workspace_id}/notifications")
    suspend fun createNotification(
        @Path("workspace_id") workspaceId: String,
        @Body request: CreateNotificationRequest
    ): Response<CreateNotificationResponse>

    // ============================================================================
    // Chat Rooms (Feature 096 - Phase 4)
    // ============================================================================

    /**
     * List all rooms for a workspace
     * Feature 096 - Phase 3: Room list and management
     *
     * **Backend Endpoint**: GET /api/v1/applications/chat/rooms
     * **Headers**: X-Workspace-Id (workspace UUID)
     * **Authentication**: Requires JWT Bearer token (handled by AuthInterceptor)
     * **Success Response**: 200 OK
     *
     * Returns all Matrix rooms linked to the workspace.
     *
     * @param workspaceId Workspace UUID (sent in X-Workspace-Id header)
     * @param spaceId Optional space UUID to filter rooms by space
     * @param roomType Optional room type filter (space, workspace, general)
     * @return List of room info
     */
    @GET("/api/v1/applications/chat/rooms")
    suspend fun getRooms(
        @Header("X-Workspace-Id") workspaceId: String,
        @Query("space_id") spaceId: String? = null,
        @Query("room_type") roomType: String? = null
    ): Response<List<com.daylink.app.domain.chat.usecase.RoomInfo>>

    /**
     * Create a new chat room in workspace
     * Feature 096 - Phase 4: Room creation and management
     *
     * **Backend Endpoint**: POST /api/v1/applications/chat/rooms
     * **Headers**: X-Workspace-Id (workspace UUID)
     * **Authentication**: Requires JWT Bearer token (handled by AuthInterceptor)
     * **Success Response**: 201 Created
     *
     * Creates a new Matrix room linked to the workspace. The room is private
     * and linked to the workspace's Matrix space.
     *
     * @param workspaceId Workspace UUID (sent in X-Workspace-Id header)
     * @param request Room creation request with name, topic, and optional space
     * @return Created room info with Matrix room ID
     */
    @Headers("Content-Type: application/json")
    @POST("/api/v1/applications/chat/rooms")
    suspend fun createRoom(
        @Header("X-Workspace-Id") workspaceId: String,
        @Body request: com.daylink.app.domain.chat.usecase.CreateRoomRequest
    ): Response<com.daylink.app.domain.chat.usecase.RoomInfo>

    // ============================================================================
    // Room Members (Feature 096 - Phase 6)
    // ============================================================================

    /**
     * Get members of a chat room
     * Feature 096 - Phase 6: Room member management
     *
     * **Backend Endpoint**: GET /api/v1/applications/chat/rooms/{roomId}/members
     * **Authentication**: Requires JWT Bearer token (handled by AuthInterceptor)
     * **Success Response**: 200 OK
     *
     * Returns list of all members in the room with their roles.
     *
     * @param roomId Room UUID
     * @return List of member info
     */
    @GET("/api/v1/applications/chat/rooms/{room_id}/members")
    suspend fun getRoomMembers(
        @Path("room_id") roomId: String
    ): Response<List<com.daylink.app.domain.chat.usecase.MemberInfo>>

    /**
     * Add member to chat room
     * Feature 096 - Phase 6: Room member management (T069)
     *
     * **Backend Endpoint**: POST /api/v1/applications/chat/rooms/{roomId}/members
     * **Authentication**: Requires JWT Bearer token (handled by AuthInterceptor)
     * **Success Response**: 201 Created
     *
     * Invites a user to the room. Only admins/moderators can add members.
     *
     * @param roomId Room UUID
     * @param request Member add request with user Matrix ID and role
     * @return Created member info
     */
    @Headers("Content-Type: application/json")
    @POST("/api/v1/applications/chat/rooms/{room_id}/members")
    suspend fun addRoomMember(
        @Path("room_id") roomId: String,
        @Body request: com.daylink.app.domain.chat.usecase.AddMemberRequest
    ): Response<com.daylink.app.domain.chat.usecase.MemberInfo>

    /**
     * Remove member from chat room
     * Feature 096 - Phase 6: Room member management (T070)
     *
     * **Backend Endpoint**: DELETE /api/v1/applications/chat/rooms/{roomId}/members/{userId}
     * **Authentication**: Requires JWT Bearer token (handled by AuthInterceptor)
     * **Success Response**: 204 No Content
     *
     * Removes a user from the room. Only admins/moderators can remove other members.
     * Any member can remove themselves (leave room).
     *
     * @param roomId Room UUID
     * @param userMatrixId User's Matrix ID to remove
     * @return Unit on success
     */
    @DELETE("/api/v1/applications/chat/rooms/{room_id}/members/{user_matrix_id}")
    suspend fun removeRoomMember(
        @Path("room_id") roomId: String,
        @Path("user_matrix_id") userMatrixId: String
    ): Response<Unit>

    // ============================================================================
// TEMPORARILY DISABLED:     // Application Modules
// TEMPORARILY DISABLED:     // ============================================================================
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Get all modules for workspace
// TEMPORARILY DISABLED:      * Returns enabled modules and available modules list
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @GET("/api/workspaces/{workspace_id}/modules")
// TEMPORARILY DISABLED:     suspend fun getWorkspaceModules(
// TEMPORARILY DISABLED:         @Path("workspace_id") workspaceId: String
// TEMPORARILY DISABLED:     ): Response<com.daylink.app.modules.base.ModuleListResponse>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Enable module for workspace
// TEMPORARILY DISABLED:      * Activates a module (projects, issues) with optional settings
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @Headers("Content-Type: application/json")
// TEMPORARILY DISABLED:     @POST("/api/workspaces/{workspace_id}/modules/{key}/enable")
// TEMPORARILY DISABLED:     suspend fun enableModule(
// TEMPORARILY DISABLED:         @Path("workspace_id") workspaceId: String,
// TEMPORARILY DISABLED:         @Path("key") moduleKey: String,
// TEMPORARILY DISABLED:         @Body settings: Map<String, Any> = emptyMap()
// TEMPORARILY DISABLED:     ): Response<com.daylink.app.modules.base.ModuleApiModel>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Disable module for workspace
// TEMPORARILY DISABLED:      * Deactivates a module and removes its data access
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @DELETE("/api/workspaces/{workspace_id}/modules/{key}")
// TEMPORARILY DISABLED:     suspend fun disableModule(
// TEMPORARILY DISABLED:         @Path("workspace_id") workspaceId: String,
// TEMPORARILY DISABLED:         @Path("key") moduleKey: String
// TEMPORARILY DISABLED:     ): Response<Unit>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Update module settings
// TEMPORARILY DISABLED:      * Patches module-specific configuration
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @Headers("Content-Type: application/json")
// TEMPORARILY DISABLED:     @PATCH("/api/workspaces/{workspace_id}/modules/{key}")
// TEMPORARILY DISABLED:     suspend fun updateModuleSettings(
// TEMPORARILY DISABLED:         @Path("workspace_id") workspaceId: String,
// TEMPORARILY DISABLED:         @Path("key") moduleKey: String,
// TEMPORARILY DISABLED:         @Body settings: Map<String, Any>
// TEMPORARILY DISABLED:     ): Response<com.daylink.app.modules.base.ModuleApiModel>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Get module details
// TEMPORARILY DISABLED:      * Returns current state and settings for a specific module
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @GET("/api/workspaces/{workspace_id}/modules/{key}")
// TEMPORARILY DISABLED:     suspend fun getModule(
// TEMPORARILY DISABLED:         @Path("workspace_id") workspaceId: String,
// TEMPORARILY DISABLED:         @Path("key") moduleKey: String
// TEMPORARILY DISABLED:     ): Response<com.daylink.app.modules.base.ModuleApiModel>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     // ============================================================================
// TEMPORARILY DISABLED:     // Projects Module
// TEMPORARILY DISABLED:     // ============================================================================
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * List all projects in workspace
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @GET("/api/modules/projects")
// TEMPORARILY DISABLED:     suspend fun listProjects(
// TEMPORARILY DISABLED:         @Query("workspace_id") workspaceId: String,
// TEMPORARILY DISABLED:         @Query("status") status: String? = null,
// TEMPORARILY DISABLED:         @Query("cursor") cursor: String? = null,
// TEMPORARILY DISABLED:         @Query("limit") limit: Int = 20
// TEMPORARILY DISABLED:     ): Response<List<ProjectResponse>>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Create a new project
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @Headers("Content-Type: application/json")
// TEMPORARILY DISABLED:     @POST("/api/modules/projects")
// TEMPORARILY DISABLED:     suspend fun createProject(
// TEMPORARILY DISABLED:         @Body request: CreateProjectRequest
// TEMPORARILY DISABLED:     ): Response<ProjectResponse>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Get project details
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @GET("/api/modules/projects/{id}")
// TEMPORARILY DISABLED:     suspend fun getProject(
// TEMPORARILY DISABLED:         @Path("id") projectId: String
// TEMPORARILY DISABLED:     ): Response<ProjectResponse>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Update project
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @Headers("Content-Type: application/json")
// TEMPORARILY DISABLED:     @PUT("/api/modules/projects/{id}")
// TEMPORARILY DISABLED:     suspend fun updateProject(
// TEMPORARILY DISABLED:         @Path("id") projectId: String,
// TEMPORARILY DISABLED:         @Body request: UpdateProjectRequest
// TEMPORARILY DISABLED:     ): Response<ProjectResponse>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Archive project
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @DELETE("/api/modules/projects/{id}")
// TEMPORARILY DISABLED:     suspend fun archiveProject(
// TEMPORARILY DISABLED:         @Path("id") projectId: String
// TEMPORARILY DISABLED:     ): Response<Unit>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * List project tasks
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @GET("/api/modules/projects/{id}/tasks")
// TEMPORARILY DISABLED:     suspend fun listProjectTasks(
// TEMPORARILY DISABLED:         @Path("id") projectId: String,
// TEMPORARILY DISABLED:         @Query("status") status: String? = null,
// TEMPORARILY DISABLED:         @Query("assignee_id") assigneeId: Int? = null
// TEMPORARILY DISABLED:     ): Response<List<TaskResponse>>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Create task in project
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @Headers("Content-Type: application/json")
// TEMPORARILY DISABLED:     @POST("/api/modules/projects/{id}/tasks")
// TEMPORARILY DISABLED:     suspend fun createTask(
// TEMPORARILY DISABLED:         @Path("id") projectId: String,
// TEMPORARILY DISABLED:         @Body request: CreateTaskRequest
// TEMPORARILY DISABLED:     ): Response<TaskResponse>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Update task
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @Headers("Content-Type: application/json")
// TEMPORARILY DISABLED:     @PUT("/api/modules/tasks/{id}")
// TEMPORARILY DISABLED:     suspend fun updateTask(
// TEMPORARILY DISABLED:         @Path("id") taskId: String,
// TEMPORARILY DISABLED:         @Body request: UpdateTaskRequest
// TEMPORARILY DISABLED:     ): Response<TaskResponse>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Update task status
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @Headers("Content-Type: application/json")
// TEMPORARILY DISABLED:     @POST("/api/modules/tasks/{id}/status")
// TEMPORARILY DISABLED:     suspend fun updateTaskStatus(
// TEMPORARILY DISABLED:         @Path("id") taskId: String,
// TEMPORARILY DISABLED:         @Query("status") status: String
// TEMPORARILY DISABLED:     ): Response<Unit>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Delete task
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @DELETE("/api/modules/tasks/{id}")
// TEMPORARILY DISABLED:     suspend fun deleteTask(
// TEMPORARILY DISABLED:         @Path("id") taskId: String
// TEMPORARILY DISABLED:     ): Response<Unit>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     // ============================================================================
// TEMPORARILY DISABLED:     // Issues Module
// TEMPORARILY DISABLED:     // ============================================================================
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * List all issues in workspace
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @GET("/api/modules/issues")
// TEMPORARILY DISABLED:     suspend fun listIssues(
// TEMPORARILY DISABLED:         @Query("workspace_id") workspaceId: String,
// TEMPORARILY DISABLED:         @Query("status") status: String? = null,
// TEMPORARILY DISABLED:         @Query("queue") queue: String? = null,
// TEMPORARILY DISABLED:         @Query("severity") severity: String? = null,
// TEMPORARILY DISABLED:         @Query("assignee_id") assigneeId: Int? = null,
// TEMPORARILY DISABLED:         @Query("reporter_id") reporterId: Int? = null,
// TEMPORARILY DISABLED:         @Query("cursor") cursor: String? = null,
// TEMPORARILY DISABLED:         @Query("limit") limit: Int = 20
// TEMPORARILY DISABLED:     ): IssueListResponse
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Create a new issue
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @Headers("Content-Type: application/json")
// TEMPORARILY DISABLED:     @POST("/api/modules/issues")
// TEMPORARILY DISABLED:     suspend fun createIssue(
// TEMPORARILY DISABLED:         @Body request: CreateIssueRequest
// TEMPORARILY DISABLED:     ): IssueResponse
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Get issue details
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @GET("/api/modules/issues/{id}")
// TEMPORARILY DISABLED:     suspend fun getIssue(
// TEMPORARILY DISABLED:         @Path("id") issueId: String
// TEMPORARILY DISABLED:     ): IssueResponse
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Update issue
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @Headers("Content-Type: application/json")
// TEMPORARILY DISABLED:     @PUT("/api/modules/issues/{id}")
// TEMPORARILY DISABLED:     suspend fun updateIssue(
// TEMPORARILY DISABLED:         @Path("id") issueId: String,
// TEMPORARILY DISABLED:         @Body request: UpdateIssueRequest
// TEMPORARILY DISABLED:     ): IssueResponse
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Delete issue
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @DELETE("/api/modules/issues/{id}")
// TEMPORARILY DISABLED:     suspend fun deleteIssue(
// TEMPORARILY DISABLED:         @Path("id") issueId: String
// TEMPORARILY DISABLED:     ): Response<Unit>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Triage an issue (set severity, impact, queue)
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @Headers("Content-Type: application/json")
// TEMPORARILY DISABLED:     @POST("/api/modules/issues/{id}/triage")
// TEMPORARILY DISABLED:     suspend fun triageIssue(
// TEMPORARILY DISABLED:         @Path("id") issueId: String,
// TEMPORARILY DISABLED:         @Body request: TriageIssueRequest
// TEMPORARILY DISABLED:     ): IssueResponse
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Assign issue to team member
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @Headers("Content-Type: application/json")
// TEMPORARILY DISABLED:     @POST("/api/modules/issues/{id}/assign")
// TEMPORARILY DISABLED:     suspend fun assignIssue(
// TEMPORARILY DISABLED:         @Path("id") issueId: String,
// TEMPORARILY DISABLED:         @Body request: AssignIssueRequest
// TEMPORARILY DISABLED:     ): IssueResponse
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Convert issue to task
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @Headers("Content-Type: application/json")
// TEMPORARILY DISABLED:     @POST("/api/modules/issues/{id}/convert-to-task")
// TEMPORARILY DISABLED:     suspend fun convertIssueToTask(
// TEMPORARILY DISABLED:         @Path("id") issueId: String,
// TEMPORARILY DISABLED:         @Body request: ConvertToTaskRequest
// TEMPORARILY DISABLED:     ): Map<String, String>
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * List issue comments
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @GET("/api/modules/issues/{id}/comments")
// TEMPORARILY DISABLED:     suspend fun listIssueComments(
// TEMPORARILY DISABLED:         @Path("id") issueId: String
// TEMPORARILY DISABLED:     ): CommentListResponse
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Add comment to issue
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @Headers("Content-Type: application/json")
// TEMPORARILY DISABLED:     @POST("/api/modules/issues/{id}/comments")
// TEMPORARILY DISABLED:     suspend fun addIssueComment(
// TEMPORARILY DISABLED:         @Path("id") issueId: String,
// TEMPORARILY DISABLED:         @Body request: AddCommentRequest
// TEMPORARILY DISABLED:     ): CommentResponse
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * List available queues
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @GET("/api/modules/issues/queues")
// TEMPORARILY DISABLED:     suspend fun listQueues(
// TEMPORARILY DISABLED:         @Query("workspace_id") workspaceId: String
// TEMPORARILY DISABLED:     ): QueuesResponse
// TEMPORARILY DISABLED: 
// TEMPORARILY DISABLED:     /**
// TEMPORARILY DISABLED:      * Bulk update issues
// TEMPORARILY DISABLED:      */
// TEMPORARILY DISABLED:     @Headers("Content-Type: application/json")
// TEMPORARILY DISABLED:     @POST("/api/modules/issues/bulk")
// TEMPORARILY DISABLED:     suspend fun bulkUpdateIssues(
// TEMPORARILY DISABLED:         @Body request: BulkIssueUpdateRequest
// TEMPORARILY DISABLED:     ): Map<String, Int>
}
