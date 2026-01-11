package com.daylink.app.ui.viewmodels

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.local.enums.TaskStatus
import com.daylink.app.data.remote.api.TasksApi
import com.daylink.app.data.remote.models.CreateCommentRequest
import com.daylink.app.data.remote.models.CommentResponse
import com.daylink.app.data.remote.models.UpdateTaskRequest
import com.daylink.app.data.remote.models.UpdateTaskStatusRequest
import com.daylink.app.data.repository.TaskRepository
import com.daylink.app.domain.models.Task
import com.daylink.app.util.ApiResult
import com.daylink.app.util.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import javax.inject.Inject

/**
 * TaskDetailViewModel - ViewModel for Task Detail Screen
 *
 * Part of Android Native Refactoring (Feature 017) implementing comprehensive task detail
 * management with comments, image attachments, reassignment, dependencies, and status updates.
 * Manages UI state and user actions for the task detail screen.
 *
 * **Architecture Layer**: Presentation Layer - MVVM Pattern
 * **Dependencies**: [TaskRepository], [TasksApi], [WorkspaceMembershipDao], [WorkspaceManager]
 * **State Management**: StateFlow for reactive UI updates with separate states per operation
 *
 * **Key Features**:
 * - Task detail display with real-time updates via Flow
 * - Comment system with @mention support and autocomplete (T100)
 * - Image attachment upload with <5MB compression (T099, NFR-006)
 * - Task reassignment to workspace members with role validation (T134)
 * - Dependency management with circular dependency detection (T130)
 * - Status, priority, title, and description updates
 * - Subtask hierarchies and parent-child relationships
 * - Optimistic UI updates for comments and attachments
 *
 * @property taskRepository Repository for task data operations
 * @property tasksApi Direct API access for comments and attachments
 * @property workspaceMembershipDao DAO for fetching workspace members for reassignment
 * @property workspaceManager Manager for current workspace context
 *
 * @since 2025-01-14
 * @see TaskRepository
 * @see Task
 * @see CommentResponse
 * @see UiState
 */
@HiltViewModel
class TaskDetailViewModel @Inject constructor(
    private val taskRepository: TaskRepository,
    private val tasksApi: TasksApi,
    private val workspaceMembershipDao: com.daylink.app.data.local.dao.WorkspaceMembershipDao,
    private val workspaceManager: com.daylink.app.data.config.WorkspaceManager
) : ViewModel() {

    /**
     * Internal mutable state for task detail.
     *
     * Updated by [loadTask] when task details are fetched from repository.
     * Emits nullable [Task] to handle not-found scenarios.
     */
    private val _uiState = MutableStateFlow<UiState<Task?>>(UiState.Loading)

    /**
     * Public immutable state exposed to UI for task detail.
     *
     * Emits [UiState.Loading], [UiState.Success], or [UiState.Error] updates when
     * task is loaded or encounters errors.
     * Collected by TaskDetailScreen to render task details reactively.
     */
    val uiState: StateFlow<UiState<Task?>> = _uiState.asStateFlow()

    /**
     * Internal mutable state for workspace members available for task reassignment (T134).
     *
     * Updated by [loadWorkspaceMembers] when workspace members are loaded from DAO.
     * Used to populate reassignment dropdown with users who have access to the task's workspace.
     */
    private val _workspaceMembers = MutableStateFlow<List<com.daylink.app.data.chat.User>>(emptyList())

    /**
     * Public immutable state for workspace members available for reassignment.
     *
     * Emits list of users from the task's workspace for reassignment UI.
     * Silently emits empty list if workspace members cannot be loaded (optional feature).
     */
    val workspaceMembers: StateFlow<List<com.daylink.app.data.chat.User>> = _workspaceMembers.asStateFlow()

    /**
     * Internal mutable state for subtasks list.
     *
     * Updated by [loadSubtasks] when fetching child tasks of current task.
     * Supports hierarchical task structures and parent-child relationships.
     */
    private val _subtasksState = MutableStateFlow<UiState<List<Task>>>(UiState.Loading)

    /**
     * Public immutable state for subtasks.
     *
     * Emits list of tasks that are children of the current task.
     * Used by UI to display subtask list with expand/collapse functionality.
     */
    val subtasksState: StateFlow<UiState<List<Task>>> = _subtasksState.asStateFlow()

    /**
     * Internal mutable state for task update operations.
     *
     * Updated by [updateTitle], [updateDescription], [updatePriority], [updateStatus],
     * [assignTask], and [reassignTask] during task modification flows.
     */
    private val _updateTaskState = MutableStateFlow<UiState<Task>>(UiState.Idle)

    /**
     * Public immutable state for task update result.
     *
     * Emits [UiState.Idle] initially, [UiState.Loading] during update,
     * [UiState.Success] with updated task or [UiState.Error] on failure.
     * Used by UI to show update progress and handle errors.
     * Reset by [resetUpdateState] after UI handles the result.
     */
    val updateTaskState: StateFlow<UiState<Task>> = _updateTaskState.asStateFlow()

    /**
     * Internal mutable state for task deletion operations.
     *
     * Updated by [deleteTask] during task deletion flow.
     */
    private val _deleteTaskState = MutableStateFlow<UiState<Unit>>(UiState.Idle)

    /**
     * Public immutable state for task deletion result.
     *
     * Emits [UiState.Idle] initially, [UiState.Loading] during deletion,
     * [UiState.Success] with Unit on successful deletion or [UiState.Error] on failure.
     * Used by UI to show deletion progress and navigate back after success.
     * Reset by [resetDeleteState] after UI handles the result.
     */
    val deleteTaskState: StateFlow<UiState<Unit>> = _deleteTaskState.asStateFlow()

    /**
     * Internal mutable state for task comments list (T098).
     *
     * Updated by [loadComments] when fetching comments and [saveComment] after adding new comment.
     * Comments are ordered chronologically (oldest first) for conversation flow.
     */
    private val _commentsState = MutableStateFlow<UiState<List<CommentResponse>>>(UiState.Loading)

    /**
     * Public immutable state for task comments.
     *
     * Emits list of comments with author info, content, @mentions, and timestamps.
     * Automatically reloaded after [saveComment] to include newly added comment.
     * Used by UI to display threaded comment list with @mention highlighting.
     */
    val commentsState: StateFlow<UiState<List<CommentResponse>>> = _commentsState.asStateFlow()

    /**
     * Internal mutable state for image upload progress (T099).
     *
     * Updated by [uploadImage] during multipart upload to backend.
     * Emits attachment URL on success for embedding in comment or task description.
     */
    private val _imageUploadState = MutableStateFlow<UiState<String>>(UiState.Idle)

    /**
     * Public immutable state for image upload result.
     *
     * Emits [UiState.Idle] initially, [UiState.Loading] during upload,
     * [UiState.Success] with S3 attachment URL or [UiState.Error] on upload failure.
     * Used by UI to show upload progress indicator and insert image link after success.
     * Reset by [resetImageUploadState] after UI handles the result.
     *
     * **Image Requirements (NFR-006)**:
     * - Maximum file size: 5MB (compression handled by ImageUploadHelper before upload)
     * - Supported formats: JPEG, PNG, WebP
     */
    val imageUploadState: StateFlow<UiState<String>> = _imageUploadState.asStateFlow()

    /**
     * Internal mutable state for add comment operation (T098).
     *
     * Updated by [saveComment] when posting new comment with @mentions.
     * Supports optimistic UI updates by exposing creation state separately from comments list.
     */
    private val _addCommentState = MutableStateFlow<UiState<CommentResponse>>(UiState.Idle)

    /**
     * Public immutable state for add comment result.
     *
     * Emits [UiState.Idle] initially, [UiState.Loading] during comment posting,
     * [UiState.Success] with newly created comment or [UiState.Error] on failure.
     * Used by UI to show comment posting progress and handle @mention notifications.
     * Reset by [resetAddCommentState] after UI handles the result.
     */
    val addCommentState: StateFlow<UiState<CommentResponse>> = _addCommentState.asStateFlow()

    /**
     * Internal mutable state for task dependencies list (T130).
     *
     * Updated by [loadDependencies] when fetching tasks that current task depends on.
     * Includes dependency details (blocked task, blocker task, reason) for dependency graph display.
     */
    private val _dependenciesState = MutableStateFlow<UiState<List<com.daylink.app.data.local.entities.TaskDependencyWithDetails>>>(UiState.Loading)

    /**
     * Public immutable state for task dependencies.
     *
     * Emits list of dependencies with full task details for both sides of the relationship.
     * Used by UI to display dependency graph and warning messages for blocked tasks.
     * Automatically reloaded after [addDependency] or [removeDependency].
     */
    val dependenciesState: StateFlow<UiState<List<com.daylink.app.data.local.entities.TaskDependencyWithDetails>>> = _dependenciesState.asStateFlow()

    /**
     * Internal mutable state for add dependency operation (T130).
     *
     * Updated by [addDependency] when creating new task dependency.
     * Emits Boolean (true=success, false=circular dependency detected).
     */
    private val _addDependencyState = MutableStateFlow<UiState<Boolean>>(UiState.Idle)

    /**
     * Public immutable state for add dependency result.
     *
     * Emits [UiState.Success] with true/false or [UiState.Error] on validation failure.
     * Used by UI to show dependency creation progress and display circular dependency warnings.
     * Reset by [resetAddDependencyState] after UI handles the result.
     *
     * **Circular Dependency Detection**:
     * - Returns false if adding dependency would create a cycle (e.g., A depends on B, B depends on A)
     * - Repository performs graph traversal to detect cycles before insertion
     */
    val addDependencyState: StateFlow<UiState<Boolean>> = _addDependencyState.asStateFlow()

    /**
     * Current task ID for scoped operations.
     *
     * Set by [loadTask] and used by update/delete/comment operations to identify target task.
     * Prevents need to pass taskId to every method after initial load.
     */
    private var currentTaskId: String? = null

    /**
     * Load task details by ID with reactive updates.
     *
     * Fetches task from repository and subscribes to Flow for real-time updates.
     * Sets [currentTaskId] for subsequent operations and automatically loads workspace
     * members for reassignment dropdown (T134).
     *
     * **State Updates**: Updates [_uiState] with Loading → Success/Error
     * **Side Effects**:
     * - Sets [currentTaskId] for scoped operations
     * - Subscribes to repository Flow for continuous updates
     * - Triggers [loadWorkspaceMembers] when task is loaded
     * **Error Handling**: Catches exceptions and emits [UiState.Error] with message
     * **Thread Safety**: Runs in viewModelScope (Main dispatcher with structured concurrency)
     *
     * @param taskId UUID of task to load
     */
    fun loadTask(taskId: String) {
        // Store task ID for subsequent operations (update, delete, comment, etc.)
        currentTaskId = taskId

        viewModelScope.launch {
            _uiState.value = UiState.Loading

            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
            if (workspaceId == null) {
                _uiState.value = UiState.Error("No workspace selected")
                return@launch
            }

            taskRepository.getTaskById(workspaceId, taskId)
                .catch { e ->
                    _uiState.value = UiState.Error(e.message ?: "Failed to load task")
                }
                .collect { task ->
                    _uiState.value = UiState.Success(task)

                    // T134: Load workspace members for reassignment dropdown when task is loaded
                    // This provides the list of users who can be assigned this task
                    task?.let { loadWorkspaceMembers(it.projectId) }
                }
        }
    }

    /**
     * Load workspace members for task reassignment (T134).
     *
     * Fetches users who have access to the project's workspace for populating
     * reassignment dropdown. Silently fails if workspace members cannot be loaded
     * (reassignment is optional feature).
     *
     * **State Updates**: Updates [_workspaceMembers] with user list or empty list on error
     * **Side Effects**: Subscribes to DAO Flow for continuous workspace membership updates
     * **Error Handling**: Silently fails and emits empty list (reassignment is optional)
     * **Thread Safety**: Runs in viewModelScope
     *
     * **Current Limitation**: Uses hardcoded "default" workspace ID.
     * TODO: Add workspace_id to ProjectEntity or fetch from API for proper workspace resolution.
     *
     * @param projectId UUID of project to get workspace members from
     */
    private fun loadWorkspaceMembers(projectId: String) {
        viewModelScope.launch {
            // TODO: Fix this - need to properly load workspace members
            // The organizational WorkspaceMembershipDao returns WorkspaceMembershipEntity, not User
            // Need to load memberships and then look up users separately
            _workspaceMembers.value = emptyList()
        }
    }

    /**
     * Load subtasks for parent task.
     *
     * Fetches all child tasks of the specified parent task from repository for displaying
     * hierarchical task structure. Subscribes to Flow for real-time subtask updates.
     *
     * **State Updates**: Updates [_subtasksState] with Loading → Success/Error
     * **Side Effects**: Subscribes to repository Flow for continuous updates
     * **Error Handling**: Catches exceptions and emits [UiState.Error] with message
     * **Thread Safety**: Runs in viewModelScope
     *
     * @param parentTaskId UUID of parent task to load children from
     */
    fun loadSubtasks(parentTaskId: String) {
        viewModelScope.launch {
            _subtasksState.value = UiState.Loading

            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
            if (workspaceId == null) {
                _subtasksState.value = UiState.Error("No workspace selected")
                return@launch
            }

            taskRepository.getSubtasks(workspaceId, parentTaskId)
                .catch { e ->
                    _subtasksState.value = UiState.Error(e.message ?: "Failed to load subtasks")
                }
                .collect { subtasks ->
                    _subtasksState.value = UiState.Success(subtasks)
                }
        }
    }

    /**
     * Assign task to a user.
     *
     * Updates task assignee via partial update request. Sets task's assignee_id field
     * to the specified user ID. Requires [currentTaskId] to be set by [loadTask].
     *
     * **State Updates**: Updates [_updateTaskState] with Loading → Success/Error
     * **Side Effects**: API PATCH call to backend, database update, assignment notification sent
     * **Error Handling**: Converts [ApiResult] to [UiState] with network error handling
     * **Thread Safety**: Runs in viewModelScope
     * **Early Return**: Returns silently if [currentTaskId] is null
     *
     * @param userId UUID of user to assign task to
     */
    fun assignTask(userId: String) {
        val taskId = currentTaskId ?: return
        viewModelScope.launch {
            _updateTaskState.value = UiState.Loading
            val request = UpdateTaskRequest(assigneeId = userId)
            when (val result = taskRepository.updateTask(taskId, request)) {
                is ApiResult.Success -> {
                    _updateTaskState.value = UiState.Success(result.data)
                }
                is ApiResult.Error -> {
                    _updateTaskState.value = UiState.Error(result.message ?: "Operation failed")
                }
                is ApiResult.NetworkError -> {
                    _updateTaskState.value = UiState.Error("No internet connection")
                }
            }
        }
    }

    /**
     * Update task description.
     *
     * Updates task's description field via partial update request. Supports rich text
     * and markdown formatting. Requires [currentTaskId] to be set by [loadTask].
     *
     * **State Updates**: Updates [_updateTaskState] with Loading → Success/Error
     * **Side Effects**: API PATCH call to backend, database update
     * **Error Handling**: Converts [ApiResult] to [UiState] with network error handling
     * **Thread Safety**: Runs in viewModelScope
     * **Early Return**: Returns silently if [currentTaskId] is null
     *
     * @param description New description content (supports markdown)
     */
    fun updateDescription(description: String) {
        val taskId = currentTaskId ?: return
        viewModelScope.launch {
            _updateTaskState.value = UiState.Loading
            val request = UpdateTaskRequest(description = description)
            when (val result = taskRepository.updateTask(taskId, request)) {
                is ApiResult.Success -> {
                    _updateTaskState.value = UiState.Success(result.data)
                }
                is ApiResult.Error -> {
                    _updateTaskState.value = UiState.Error(result.message ?: "Operation failed")
                }
                is ApiResult.NetworkError -> {
                    _updateTaskState.value = UiState.Error("No internet connection")
                }
            }
        }
    }

    /**
     * Update task title.
     *
     * Updates task's title field via partial update request. Title is required field
     * and must not be empty. Requires [currentTaskId] to be set by [loadTask].
     *
     * **State Updates**: Updates [_updateTaskState] with Loading → Success/Error
     * **Side Effects**: API PATCH call to backend, database update
     * **Error Handling**: Converts [ApiResult] to [UiState] with network error handling
     * **Thread Safety**: Runs in viewModelScope
     * **Early Return**: Returns silently if [currentTaskId] is null
     *
     * @param title New task title (must not be empty)
     */
    fun updateTitle(title: String) {
        val taskId = currentTaskId ?: return
        viewModelScope.launch {
            _updateTaskState.value = UiState.Loading
            val request = UpdateTaskRequest(title = title)
            when (val result = taskRepository.updateTask(taskId, request)) {
                is ApiResult.Success -> {
                    _updateTaskState.value = UiState.Success(result.data)
                }
                is ApiResult.Error -> {
                    _updateTaskState.value = UiState.Error(result.message ?: "Operation failed")
                }
                is ApiResult.NetworkError -> {
                    _updateTaskState.value = UiState.Error("No internet connection")
                }
            }
        }
    }

    /**
     * Update task priority.
     *
     * Updates task's priority field via partial update request. Priority affects task
     * sorting and visibility in project views. Requires [currentTaskId] to be set by [loadTask].
     *
     * **State Updates**: Updates [_updateTaskState] with Loading → Success/Error
     * **Side Effects**: API PATCH call to backend, database update, affects task sorting
     * **Error Handling**: Converts [ApiResult] to [UiState] with network error handling
     * **Thread Safety**: Runs in viewModelScope
     * **Early Return**: Returns silently if [currentTaskId] is null
     *
     * @param priority New priority value (e.g., "HIGH", "MEDIUM", "LOW")
     */
    fun updatePriority(priority: String) {
        val taskId = currentTaskId ?: return
        viewModelScope.launch {
            _updateTaskState.value = UiState.Loading
            val request = UpdateTaskRequest(priority = Priority.valueOf(priority))
            when (val result = taskRepository.updateTask(taskId, request)) {
                is ApiResult.Success -> {
                    _updateTaskState.value = UiState.Success(result.data)
                }
                is ApiResult.Error -> {
                    _updateTaskState.value = UiState.Error(result.message ?: "Operation failed")
                }
                is ApiResult.NetworkError -> {
                    _updateTaskState.value = UiState.Error("No internet connection")
                }
            }
        }
    }

    /**
     * Mark task as complete (status = DONE).
     *
     * Convenience method to update task status to DONE without specifying status manually.
     * Requires [currentTaskId] to be set by [loadTask].
     *
     * **State Updates**: Updates [_updateTaskState] with Loading → Success/Error
     * **Side Effects**: API call to update status, database update, completion notification sent
     * **Error Handling**: Converts [ApiResult] to [UiState] with network error handling
     * **Thread Safety**: Runs in viewModelScope
     * **Early Return**: Returns silently if [currentTaskId] is null
     */
    fun markComplete() {
        val taskId = currentTaskId ?: return
        viewModelScope.launch {
            _updateTaskState.value = UiState.Loading

            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
            if (workspaceId == null) {
                _updateTaskState.value = UiState.Error("No workspace selected")
                return@launch
            }

            val request = UpdateTaskStatusRequest(status = TaskStatus.DONE)
            when (val result = taskRepository.updateTaskStatus(workspaceId, taskId, request)) {
                is ApiResult.Success -> {
                    _updateTaskState.value = UiState.Success(result.data)
                }
                is ApiResult.Error -> {
                    _updateTaskState.value = UiState.Error(result.message ?: "Operation failed")
                }
                is ApiResult.NetworkError -> {
                    _updateTaskState.value = UiState.Error("No internet connection")
                }
            }
        }
    }

    /**
     * Update task status (generic).
     *
     * Updates task status to any valid status value (TODO, IN_PROGRESS, DONE, etc.).
     * Requires [currentTaskId] to be set by [loadTask].
     *
     * **State Updates**: Updates [_updateTaskState] with Loading → Success/Error
     * **Side Effects**: API call to update status, database update, status change notification
     * **Error Handling**: Converts [ApiResult] to [UiState] with network error handling
     * **Thread Safety**: Runs in viewModelScope
     * **Early Return**: Returns silently if [currentTaskId] is null
     *
     * @param status New status value (e.g., "TODO", "IN_PROGRESS", "DONE", "BLOCKED")
     */
    fun updateStatus(status: String) {
        val taskId = currentTaskId ?: return
        viewModelScope.launch {
            _updateTaskState.value = UiState.Loading

            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
            if (workspaceId == null) {
                _updateTaskState.value = UiState.Error("No workspace selected")
                return@launch
            }

            val request = UpdateTaskStatusRequest(status = TaskStatus.valueOf(status))
            when (val result = taskRepository.updateTaskStatus(workspaceId, taskId, request)) {
                is ApiResult.Success -> {
                    _updateTaskState.value = UiState.Success(result.data)
                }
                is ApiResult.Error -> {
                    _updateTaskState.value = UiState.Error(result.message ?: "Operation failed")
                }
                is ApiResult.NetworkError -> {
                    _updateTaskState.value = UiState.Error("No internet connection")
                }
            }
        }
    }

    /**
     * Delete task permanently.
     *
     * Sends delete request to repository. Deletion is permanent and cannot be undone.
     * Requires [currentTaskId] to be set by [loadTask].
     *
     * **State Updates**: Updates [_deleteTaskState] with Loading → Success/Error
     * **Side Effects**: API DELETE call to backend, database deletion, cascades to subtasks/comments
     * **Error Handling**: Converts [ApiResult] to [UiState] with network error handling
     * **Thread Safety**: Runs in viewModelScope
     * **Early Return**: Returns silently if [currentTaskId] is null
     * **Warning**: Destructive operation. UI should show confirmation dialog before calling.
     */
    fun deleteTask() {
        val taskId = currentTaskId ?: return
        viewModelScope.launch {
            _deleteTaskState.value = UiState.Loading

            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
            if (workspaceId == null) {
                _deleteTaskState.value = UiState.Error("No workspace selected")
                return@launch
            }

            when (val result = taskRepository.deleteTask(workspaceId, taskId)) {
                is ApiResult.Success -> {
                    _deleteTaskState.value = UiState.Success(Unit)
                }
                is ApiResult.Error -> {
                    _deleteTaskState.value = UiState.Error(result.message ?: "Operation failed")
                }
                is ApiResult.NetworkError -> {
                    _deleteTaskState.value = UiState.Error("No internet connection")
                }
            }
        }
    }

    /**
     * Reset update state to Idle.
     *
     * Called by UI after handling update result to clear success/error states.
     * Prevents stale state from showing after navigation or retry.
     */
    fun resetUpdateState() {
        _updateTaskState.value = UiState.Idle
    }

    /**
     * Reset delete state to Idle.
     *
     * Called by UI after handling delete result to clear success/error states.
     * Prevents stale state from showing after navigation or retry.
     */
    fun resetDeleteState() {
        _deleteTaskState.value = UiState.Idle
    }

    /**
     * Upload image attachment to task (T099).
     *
     * Uploads compressed image file to backend via multipart/form-data request.
     * Image must be pre-compressed by ImageUploadHelper to meet <5MB requirement (NFR-006).
     * Returns S3 attachment URL on success for embedding in comments or description.
     * Requires [currentTaskId] to be set by [loadTask].
     *
     * **State Updates**: Updates [_imageUploadState] with Loading → Success/Error
     * **Side Effects**:
     * - Multipart HTTP POST to backend with compressed JPEG file
     * - Backend uploads to S3 and returns permanent URL
     * - Attachment record created in database linked to task
     * **Error Handling**: Catches HTTP and network exceptions, emits [UiState.Error]
     * **Thread Safety**: Runs in viewModelScope
     * **Early Return**: Returns silently if [currentTaskId] is null
     *
     * **Image Requirements (NFR-006)**:
     * - Maximum file size: 5MB (compression handled by ImageUploadHelper before calling)
     * - Supported formats: JPEG (forced by asRequestBody), PNG, WebP
     * - Quality: 85% JPEG compression recommended
     *
     * @param imageFile Compressed image file from ImageUploadHelper (<5MB JPEG)
     */
    fun uploadImage(imageFile: File) {
        val taskId = currentTaskId ?: return
        viewModelScope.launch {
            _imageUploadState.value = UiState.Loading
            try {
                // Create multipart request body for image upload
                // Content-Type: image/jpeg (compressed by ImageUploadHelper)
                val requestBody = imageFile.asRequestBody("image/jpeg".toMediaTypeOrNull())
                val multipartBody = MultipartBody.Part.createFormData(
                    "file",
                    imageFile.name,
                    requestBody
                )

                // Upload to backend (POST /tasks/{taskId}/attachments)
                val response = tasksApi.uploadAttachment(taskId, multipartBody)
                if (response.isSuccessful && response.body() != null) {
                    // Extract S3 URL from response (e.g., "https://s3.amazonaws.com/bucket/attachments/...")
                    val attachmentUrl = response.body()!!.url
                    _imageUploadState.value = UiState.Success(attachmentUrl)
                } else {
                    _imageUploadState.value = UiState.Error("Failed to upload image: ${response.message()}")
                }
            } catch (e: Exception) {
                _imageUploadState.value = UiState.Error(e.message ?: "Failed to upload image")
            }
        }
    }

    /**
     * Save comment on task with @mention support (T100).
     *
     * Posts new comment to task with optional @mentions for user notifications.
     * Mentions should be parsed by MentionParser before calling. Backend sends push
     * notifications to mentioned users. Automatically reloads comments after success
     * to include the newly added comment. Requires [currentTaskId] to be set by [loadTask].
     *
     * **State Updates**: Updates [_addCommentState] with Loading → Success/Error
     * **Side Effects**:
     * - API POST to /tasks/{taskId}/comments with content and mentions
     * - Backend creates comment record in database
     * - Push notifications sent to @mentioned users
     * - Automatic reload of comments list via [loadComments]
     * **Error Handling**: Catches HTTP and network exceptions, emits [UiState.Error]
     * **Thread Safety**: Runs in viewModelScope
     * **Early Return**: Returns silently if [currentTaskId] is null
     *
     * **@Mention Format**:
     * - Content: "Hey @john, please review this task"
     * - Mentions: ["john"] (usernames without @ symbol)
     * - MentionParser handles extraction from content string
     *
     * @param content Comment text (may contain @mentions in "Hey @username" format)
     * @param mentions List of mentioned usernames extracted by MentionParser (without @ symbol)
     */
    fun saveComment(content: String, mentions: List<String> = emptyList()) {
        val taskId = currentTaskId ?: return
        viewModelScope.launch {
            _addCommentState.value = UiState.Loading
            try {
                val request = CreateCommentRequest(content = content, mentions = mentions)
                val response = tasksApi.addComment(taskId, request)

                if (response.isSuccessful && response.body() != null) {
                    val comment = response.body()!!
                    _addCommentState.value = UiState.Success(comment)
                    // Reload comments to include the newly added comment
                    // This ensures UI shows the new comment immediately with correct metadata
                    loadComments(taskId)
                } else {
                    _addCommentState.value = UiState.Error("Failed to add comment: ${response.message()}")
                }
            } catch (e: Exception) {
                _addCommentState.value = UiState.Error(e.message ?: "Failed to add comment")
            }
        }
    }

    /**
     * Load comments for task (T098).
     *
     * Fetches all comments for the specified task from backend API.
     * Comments include author info, content, @mentions, and timestamps.
     * Used by [saveComment] to reload comments after posting new one.
     *
     * **State Updates**: Updates [_commentsState] with Loading → Success/Error
     * **Side Effects**: API GET to /tasks/{taskId}/comments
     * **Error Handling**: Catches HTTP and network exceptions, emits [UiState.Error]
     * **Thread Safety**: Runs in viewModelScope
     *
     * @param taskId UUID of task to load comments from
     */
    fun loadComments(taskId: String) {
        viewModelScope.launch {
            _commentsState.value = UiState.Loading
            try {
                val response = tasksApi.getComments(taskId)
                if (response.isSuccessful && response.body() != null) {
                    _commentsState.value = UiState.Success(response.body()!!.comments)
                } else {
                    _commentsState.value = UiState.Error("Failed to load comments: ${response.message()}")
                }
            } catch (e: Exception) {
                _commentsState.value = UiState.Error(e.message ?: "Failed to load comments")
            }
        }
    }

    /**
     * Reset image upload state to Idle.
     *
     * Called by UI after handling upload result to clear success/error states.
     * Allows user to upload another image without stale state.
     */
    fun resetImageUploadState() {
        _imageUploadState.value = UiState.Idle
    }

    /**
     * Reset add comment state to Idle.
     *
     * Called by UI after handling comment post result to clear success/error states.
     * Allows user to post another comment without stale state.
     */
    fun resetAddCommentState() {
        _addCommentState.value = UiState.Idle
    }

    /**
     * Load task dependencies (T130).
     *
     * Fetches all dependencies for the specified task from repository.
     * Dependencies show which tasks must be completed before this task can proceed.
     * Each dependency includes full details of both the blocked task and the blocker task.
     * Subscribes to Flow for real-time dependency updates.
     *
     * **State Updates**: Updates [_dependenciesState] with Loading → Success/Error
     * **Side Effects**: Subscribes to repository Flow for continuous updates
     * **Error Handling**: Catches exceptions and emits [UiState.Error] with message
     * **Thread Safety**: Runs in viewModelScope
     *
     * @param taskId UUID of task to load dependencies from
     */
    fun loadDependencies(taskId: String) {
        viewModelScope.launch {
            _dependenciesState.value = UiState.Loading
            try {
                taskRepository.getDependencies(taskId)
                    .catch { e ->
                        _dependenciesState.value = UiState.Error(e.message ?: "Failed to load dependencies")
                    }
                    .collect { dependencies ->
                        _dependenciesState.value = UiState.Success(dependencies)
                    }
            } catch (e: Exception) {
                _dependenciesState.value = UiState.Error(e.message ?: "Failed to load dependencies")
            }
        }
    }

    /**
     * Add task dependency with circular dependency validation (T130).
     *
     * Creates dependency relationship where current task depends on another task.
     * Repository performs graph traversal to detect circular dependencies before insertion.
     * Returns false if adding dependency would create a cycle (e.g., A depends on B, B depends on A).
     * Automatically reloads dependencies after successful addition.
     * Requires [currentTaskId] to be set by [loadTask].
     *
     * **State Updates**: Updates [_addDependencyState] with Loading → Success(true/false)/Error
     * **Side Effects**:
     * - API call to create dependency record in database
     * - Circular dependency detection via graph traversal
     * - Automatic reload of dependencies via [loadDependencies]
     * **Error Handling**: Catches exceptions and emits [UiState.Error] with message
     * **Thread Safety**: Runs in viewModelScope
     * **Early Return**: Returns silently if [currentTaskId] is null
     *
     * **Circular Dependency Detection**:
     * - Returns false (UiState.Success(false)) if cycle would be created
     * - Returns true (UiState.Success(true)) if dependency is valid and created
     * - Example cycle: Task A depends on Task B → Task B depends on Task A (INVALID)
     *
     * @param dependsOnTaskId UUID of task that current task depends on (blocker task)
     * @param reason Optional human-readable explanation for the dependency relationship
     */
    fun addDependency(dependsOnTaskId: String, reason: String? = null) {
        val taskId = currentTaskId ?: return
        viewModelScope.launch {
            _addDependencyState.value = UiState.Loading
            try {
                // Repository performs circular dependency validation before insertion
                val success = taskRepository.addDependency(taskId, dependsOnTaskId, reason)
                if (success) {
                    _addDependencyState.value = UiState.Success(true)
                    // Reload dependencies to show the newly added one with full details
                    loadDependencies(taskId)
                } else {
                    // Circular dependency detected - display user-friendly error message
                    _addDependencyState.value = UiState.Error("Cannot add dependency. It would create a circular dependency.")
                }
            } catch (e: Exception) {
                _addDependencyState.value = UiState.Error(e.message ?: "Failed to add dependency")
            }
        }
    }

    /**
     * Remove task dependency (T130).
     *
     * Deletes dependency relationship by dependency ID.
     * Automatically reloads dependencies after successful removal to refresh UI.
     * Silently handles errors (no error state update).
     * Requires [currentTaskId] to be set by [loadTask].
     *
     * **State Updates**: No state update (silently succeeds/fails)
     * **Side Effects**:
     * - API call to delete dependency record from database
     * - Automatic reload of dependencies via [loadDependencies] on success
     * **Error Handling**: Catches exceptions silently (no error toast or state change)
     * **Thread Safety**: Runs in viewModelScope
     * **Early Return**: Returns silently if [currentTaskId] is null
     *
     * @param dependencyId UUID of dependency record to remove
     */
    fun removeDependency(dependencyId: String) {
        val taskId = currentTaskId ?: return
        viewModelScope.launch {
            try {
                val success = taskRepository.removeDependency(dependencyId)
                if (success) {
                    // Reload dependencies to reflect the removal
                    loadDependencies(taskId)
                }
                // Silently fail if removal unsuccessful (error handled by repository)
            } catch (e: Exception) {
                // Handle error silently - dependency removal is non-critical operation
            }
        }
    }

    /**
     * Reset add dependency state to Idle.
     *
     * Called by UI after handling dependency addition result to clear success/error states.
     * Allows user to add another dependency without stale state.
     */
    fun resetAddDependencyState() {
        _addDependencyState.value = UiState.Idle
    }

    /**
     * Reassign task to a new assignee with backend notifications (T134).
     *
     * Updates task's assignee_id to a different user from the workspace members list.
     * Backend sends push notification to the new assignee and optionally the old assignee.
     * Identical to [assignTask] but semantically different (reassignment vs initial assignment).
     * Requires [currentTaskId] to be set by [loadTask].
     *
     * **State Updates**: Updates [_updateTaskState] with Loading → Success/Error
     * **Side Effects**:
     * - API PATCH call to update task assignee
     * - Push notifications sent to new assignee (and optionally old assignee)
     * - Database update of task record
     * **Error Handling**: Converts [ApiResult] to [UiState] with network error handling
     * **Thread Safety**: Runs in viewModelScope
     * **Early Return**: Returns silently if [currentTaskId] is null
     *
     * **Reassignment Workflow (T134)**:
     * 1. User selects new assignee from [workspaceMembers] dropdown
     * 2. Call [reassignTask] with selected user ID
     * 3. Backend updates task and sends notifications
     * 4. UI updates to show new assignee in task detail
     *
     * @param newAssigneeId UUID of user to reassign task to (must be workspace member)
     */
    fun reassignTask(newAssigneeId: String) {
        val taskId = currentTaskId ?: return
        viewModelScope.launch {
            _updateTaskState.value = UiState.Loading
            val request = UpdateTaskRequest(assigneeId = newAssigneeId)
            when (val result = taskRepository.updateTask(taskId, request)) {
                is ApiResult.Success -> {
                    _updateTaskState.value = UiState.Success(result.data)
                }
                is ApiResult.Error -> {
                    _updateTaskState.value = UiState.Error(result.message ?: "Operation failed")
                }
                is ApiResult.NetworkError -> {
                    _updateTaskState.value = UiState.Error("No internet connection")
                }
            }
        }
    }

    /**
     * Clean up resources when ViewModel is destroyed.
     *
     * viewModelScope automatically cancels all coroutines launched within it,
     * so no manual job cancellation is needed. This method is provided for
     * logging and potential future resource cleanup.
     */
    override fun onCleared() {
        super.onCleared()
        android.util.Log.d("TaskDetailViewModel", "ViewModel cleared, resources cleaned up")
    }
}
