package com.daylink.app.ui.viewmodels

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.enums.IssueQueue
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.data.repository.IssueRepository
import com.daylink.app.data.remote.models.CommentResponse
import com.daylink.app.data.remote.models.CreateCommentRequest
import com.daylink.app.data.remote.models.CreateIssueRequest
import com.daylink.app.data.remote.models.ConvertIssueRequest
import com.daylink.app.data.remote.models.UpdateIssueStatusRequest
import com.daylink.app.di.IoDispatcher
import com.daylink.app.domain.models.Issue
import com.daylink.app.domain.models.Task
import com.daylink.app.util.ApiResult
import com.daylink.app.util.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import javax.inject.Inject

/**
 * IssueDetailViewModel - ViewModel for Issue Detail Screen
 *
 * Part of Android Native Refactoring (Feature 017) implementing comprehensive issue detail
 * management with comments, image attachments, issue-to-task conversion, and status updates.
 * Manages UI state and user actions for the issue detail screen.
 *
 * **Architecture Layer**: Presentation Layer - MVVM Pattern
 * **Dependencies**: [IssueRepository], [CoroutineDispatcher] (IO)
 * **State Management**: StateFlow for reactive UI updates with separate states per operation
 *
 * **Key Features**:
 * - Issue detail display with real-time updates via Flow
 * - Comment system with @mention support and autocomplete (T100)
 * - Image attachment upload with <5MB compression (T088, NFR-006)
 * - Issue-to-task conversion workflow (T058)
 * - Status updates (OPEN, IN_PROGRESS, RESOLVED, CLOSED)
 * - Severity and impact display for prioritization
 * - Optimistic UI updates for comments
 *
 * @property repository Repository for issue data operations
 * @property ioDispatcher IO dispatcher for background operations (file compression, network calls)
 *
 * @since 2025-01-14
 * @see IssueRepository
 * @see Issue
 * @see CommentResponse
 * @see UiState
 */
@HiltViewModel
class IssueDetailViewModel @Inject constructor(
    private val repository: IssueRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val workspaceManager: com.daylink.app.data.config.WorkspaceManager
) : ViewModel() {

    /**
     * Internal mutable state for issue detail.
     *
     * Updated by [loadIssue] when issue details are fetched from repository.
     * Emits nullable [Issue] to handle not-found scenarios.
     */
    private val _issueState = MutableStateFlow<UiState<Issue?>>(UiState.Loading)

    /**
     * Public immutable state exposed to UI for issue detail.
     *
     * Emits [UiState.Loading], [UiState.Success], or [UiState.Error] updates when
     * issue is loaded or encounters errors.
     * Collected by IssueDetailScreen to render issue details reactively.
     */
    val issueState: StateFlow<UiState<Issue?>> = _issueState.asStateFlow()

    /**
     * Internal mutable state for issue comments list.
     *
     * Updated by [loadComments] when fetching comments and [addComment] after posting.
     * Comments are ordered chronologically (oldest first) for conversation flow.
     */
    private val _commentsState = MutableStateFlow<UiState<List<CommentResponse>>>(UiState.Loading)

    /**
     * Public immutable state for issue comments.
     *
     * Emits list of comments with author info, content, @mentions, and timestamps.
     * Automatically reloaded by repository Flow when new comments are added.
     * Used by UI to display threaded comment list with @mention highlighting.
     */
    val commentsState: StateFlow<UiState<List<CommentResponse>>> = _commentsState.asStateFlow()

    /**
     * Internal mutable state for image upload progress (T088).
     *
     * Updated by [uploadImage] during multipart upload to backend.
     * Emits progress values from 0.0 (not started) to 1.0 (complete).
     */
    private val _uploadProgress = MutableStateFlow<Float>(0f)

    /**
     * Public immutable state for image upload progress indicator.
     *
     * Emits progress from 0.0 to 1.0 during upload.
     * Used by UI to show progress bar during image attachment upload.
     * Reset to 0.0 on success or error.
     *
     * **Progress Values**:
     * - 0.0 = Not started or reset after completion
     * - 0.1 = Upload request initiated
     * - 0.5 = Multipart body created, uploading
     * - 1.0 = Upload complete, attachment URL available
     */
    val uploadProgress: StateFlow<Float> = _uploadProgress.asStateFlow()

    /**
     * Internal mutable state for issue-to-task conversion result (T058).
     *
     * Updated by [convertToTask] when converting issue to actionable task.
     * Emits nullable [ApiResult] - null before conversion, result after conversion attempt.
     */
    private val _convertTaskResult = MutableStateFlow<ApiResult<Task>?>(null)

    /**
     * Public immutable state for conversion result.
     *
     * Emits [ApiResult.Success] with created task, [ApiResult.Error] on failure, or null before conversion.
     * Used by UI to navigate to task detail after successful conversion.
     * Reset by [resetConvertTaskResult] after navigation.
     *
     * **Conversion Workflow (T058)**:
     * 1. User taps "Convert to Task" button in issue detail screen
     * 2. Call [convertToTask] with target projectId
     * 3. Backend creates task linked to issue (sets issue.task_id, status=RESOLVED)
     * 4. Navigate to TaskDetailScreen with created task ID
     */
    val convertTaskResult: StateFlow<ApiResult<Task>?> = _convertTaskResult.asStateFlow()

    /**
     * Internal mutable state for issue creation result.
     *
     * Updated by [createIssue] when creating a new issue.
     * Emits nullable [ApiResult] - null before creation, result after creation attempt.
     */
    private val _createIssueResult = MutableStateFlow<ApiResult<Issue>?>(null)

    /**
     * Public immutable state for issue creation result.
     *
     * Emits [ApiResult.Success] with created issue, [ApiResult.Error] on failure, or null before creation.
     * Used by UI to navigate to issue detail after successful creation or show error message.
     * Reset by [resetCreateIssueResult] after navigation or error handling.
     */
    val createIssueResult: StateFlow<ApiResult<Issue>?> = _createIssueResult.asStateFlow()

    /**
     * Current issue ID for scoped operations.
     *
     * Set by [loadIssue] and used by comment/status/upload operations to identify target issue.
     * Prevents need to pass issueId to every method after initial load.
     */
    private var currentIssueId: String? = null

    /**
     * Create a new issue in the specified workspace.
     *
     * Creates issue with offline-first resilience. If online, attempts API call and saves to Room.
     * If offline or API fails, queues operation to outbox for later retry.
     *
     * **State Updates**: Updates [_createIssueResult] with ApiResult (Success/Error/NetworkError)
     * **Side Effects**:
     * - API POST to /issues with issue data
     * - Room database insert on success
     * - Outbox queue on failure for retry
     * **Error Handling**: Catches exceptions and emits [ApiResult.Error]
     * **Thread Safety**: Runs in viewModelScope on ioDispatcher
     *
     * @param workspaceId UUID of workspace to create issue in
     * @param title Issue title (required)
     * @param description Issue description (optional, markdown supported)
     * @param queue Issue queue (BUGS, SUPPORT_REQUESTS, CHANGE_REQUESTS)
     * @param severity Issue severity (CRITICAL, HIGH, MEDIUM, LOW)
     * @param impact Business impact (HIGH, MEDIUM, LOW)
     */
    fun createIssue(
        workspaceId: String,
        title: String,
        description: String,
        queue: String,
        severity: String,
        impact: String,
        assigneeId: String? = null
    ) {
        viewModelScope.launch(ioDispatcher) {
            try {
                val request = CreateIssueRequest(
                    title = title,
                    workspaceId = workspaceId,  // CRITICAL: Include workspace_id for data isolation
                    description = description,
                    queue = IssueQueue.valueOf(queue),
                    severity = Severity.valueOf(severity),
                    impact = Impact.valueOf(impact),
                    assigneeId = assigneeId  // Optional assignee
                )
                val result = repository.createIssue(request)
                _createIssueResult.value = result
            } catch (e: Exception) {
                _createIssueResult.value = ApiResult.Error(-1, e.message ?: "Failed to create issue")
            }
        }
    }

    /**
     * Reset create issue result to null.
     *
     * Called by UI after navigation to issue detail screen or after handling error.
     * Prevents stale creation result from showing on next create attempt.
     */
    fun resetCreateIssueResult() {
        _createIssueResult.value = null
    }

    /**
     * Load issue details by ID with reactive updates.
     *
     * Fetches issue from repository and subscribes to Flow for real-time updates.
     * Sets [currentIssueId] for subsequent operations and automatically loads comments.
     * Runs on IO dispatcher for background processing.
     *
     * **State Updates**: Updates [_issueState] with Loading → Success/Error
     * **Side Effects**:
     * - Sets [currentIssueId] for scoped operations
     * - Subscribes to repository Flow for continuous updates
     * - Triggers [loadComments] automatically
     * **Error Handling**: Catches exceptions and emits [UiState.Error] with message
     * **Thread Safety**: Runs in viewModelScope on ioDispatcher
     *
     * @param issueId UUID of issue to load
     */
    fun loadIssue(issueId: String) {
        // Store issue ID for subsequent operations (comment, status, upload, convert)
        currentIssueId = issueId

        viewModelScope.launch(ioDispatcher) {
            _issueState.value = UiState.Loading
            try {
                val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
                if (workspaceId == null) {
                    _issueState.value = UiState.Error("No workspace selected")
                    return@launch
                }

                repository.getIssueById(workspaceId, issueId).collect { issue ->
                    _issueState.value = if (issue != null) {
                        UiState.Success(issue)
                    } else {
                        UiState.Error("Issue not found")
                    }
                }
            } catch (e: Exception) {
                _issueState.value = UiState.Error(e.message ?: "Unknown error loading issue")
            }
        }

        // Load comments automatically when issue is loaded
        loadComments(issueId)
    }

    /**
     * Load comments for issue (internal helper).
     *
     * Fetches all comments for the specified issue from repository.
     * Comments include author info, content, @mentions, and timestamps.
     * Subscribes to Flow for real-time comment updates.
     * Called automatically by [loadIssue] and after [addComment].
     *
     * **State Updates**: Updates [_commentsState] with Loading → Success/Error
     * **Side Effects**: Subscribes to repository Flow for continuous updates
     * **Error Handling**: Catches exceptions and emits [UiState.Error] with message
     * **Thread Safety**: Runs in viewModelScope on ioDispatcher
     *
     * @param issueId UUID of issue to load comments from
     */
    private fun loadComments(issueId: String) {
        viewModelScope.launch(ioDispatcher) {
            _commentsState.value = UiState.Loading
            try {
                val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
                if (workspaceId == null) {
                    _commentsState.value = UiState.Error("No workspace selected")
                    return@launch
                }

                repository.getComments(workspaceId, issueId).collect { comments ->
                    _commentsState.value = UiState.Success(comments)
                }
            } catch (e: Exception) {
                _commentsState.value = UiState.Error(e.message ?: "Unknown error loading comments")
            }
        }
    }

    /**
     * Add comment to issue with @mention support (T100).
     *
     * Posts new comment to issue with optional @mentions for user notifications.
     * Mentions should be parsed by MentionParser before calling. Backend sends push
     * notifications to mentioned users. Comments auto-update via repository Flow.
     * Requires [currentIssueId] to be set by [loadIssue].
     *
     * **State Updates**: Updates [_commentsState] with Error on failure (success via Flow)
     * **Side Effects**:
     * - API POST to /issues/{issueId}/comments with content and mentions
     * - Backend creates comment record in database
     * - Push notifications sent to @mentioned users
     * - Repository Flow automatically emits updated comments list
     * **Error Handling**: Catches HTTP and network exceptions, emits [UiState.Error]
     * **Thread Safety**: Runs in viewModelScope on ioDispatcher
     * **Early Return**: Returns silently if [currentIssueId] is null
     *
     * **@Mention Format**:
     * - Content: "Hey @john, can you investigate this issue?"
     * - Mentions: ["john"] (usernames without @ symbol)
     * - MentionParser handles extraction from content string
     *
     * **Offline Support**:
     * - NetworkError case queues comment for sync when connection restored
     *
     * @param content Comment text (may contain @mentions in "Hey @username" format)
     * @param mentions List of mentioned usernames extracted by MentionParser (without @ symbol)
     */
    fun addComment(content: String, mentions: List<String> = emptyList()) {
        currentIssueId?.let { issueId ->
            viewModelScope.launch(ioDispatcher) {
                try {
                    val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
                    if (workspaceId == null) {
                        _commentsState.value = UiState.Error("No workspace selected")
                        return@launch
                    }

                    val request = CreateCommentRequest(
                        content = content,
                        mentions = mentions
                    )
                    val result = repository.addComment(workspaceId, issueId, request)

                    when (result) {
                        is ApiResult.Success -> {
                            // Comments will auto-update via repository Flow
                            // No manual state update needed
                        }
                        is ApiResult.Error -> {
                            _commentsState.value = UiState.Error(result.message ?: "Failed to add comment")
                        }
                        is ApiResult.NetworkError -> {
                            // Offline support: comment queued for sync
                            _commentsState.value = UiState.Error("No internet connection. Comment queued for sync.")
                        }
                    }
                } catch (e: Exception) {
                    _commentsState.value = UiState.Error(e.message ?: "Failed to add comment")
                }
            }
        }
    }

    /**
     * Convert issue to task in a project (T058).
     *
     * Creates actionable task linked to this issue in the specified project.
     * Backend sets issue's task_id and updates status to RESOLVED.
     * UI should navigate to TaskDetailScreen with created task ID after success.
     * Requires [currentIssueId] to be set by [loadIssue].
     *
     * **State Updates**: Updates [_convertTaskResult] with ApiResult (Success/Error)
     * **Side Effects**:
     * - API POST to /issues/{issueId}/convert with projectId
     * - Backend creates task record with issue link
     * - Issue status updated to RESOLVED
     * - Issue task_id field set to created task ID
     * **Error Handling**: Catches exceptions and emits [ApiResult.Error]
     * **Thread Safety**: Runs in viewModelScope on ioDispatcher
     * **Early Return**: Returns silently if [currentIssueId] is null
     *
     * **Conversion Workflow (T058)**:
     * 1. User taps "Convert to Task" button in issue detail screen
     * 2. UI shows project selection dialog
     * 3. Call [convertToTask] with selected projectId
     * 4. Backend creates task with title/description from issue
     * 5. Issue status changes to RESOLVED, task_id set
     * 6. UI navigates to TaskDetailScreen with created task
     *
     * @param projectId UUID of project to create task in
     */
    fun convertToTask(projectId: String) {
        currentIssueId?.let { issueId ->
            viewModelScope.launch(ioDispatcher) {
                try {
                    val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
                    if (workspaceId == null) {
                        _convertTaskResult.value = ApiResult.Error(-1, "No workspace selected")
                        return@launch
                    }

                    val request = ConvertIssueRequest(projectId = projectId)
                    val result = repository.convertIssueToTask(workspaceId, issueId, request)
                    _convertTaskResult.value = result
                } catch (e: Exception) {
                    _convertTaskResult.value = ApiResult.Error(-1, e.message ?: "Failed to convert issue")
                }
            }
        }
    }

    /**
     * Update issue status.
     *
     * Updates issue status to any valid value (OPEN, IN_PROGRESS, RESOLVED, CLOSED).
     * Issue auto-updates via repository Flow after backend success.
     * Requires [currentIssueId] to be set by [loadIssue].
     *
     * **State Updates**: Updates [_issueState] with Error on failure (success via Flow)
     * **Side Effects**:
     * - API PATCH to /issues/{issueId}/status with new status
     * - Database update of issue record
     * - Repository Flow automatically emits updated issue
     * **Error Handling**: Catches exceptions and emits [UiState.Error]
     * **Thread Safety**: Runs in viewModelScope on ioDispatcher
     * **Early Return**: Returns silently if [currentIssueId] is null
     *
     * @param newStatus New status value (e.g., "OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED")
     */
    fun updateStatus(newStatus: String) {
        currentIssueId?.let { issueId ->
            viewModelScope.launch(ioDispatcher) {
                try {
                    val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
                    if (workspaceId == null) {
                        _issueState.value = UiState.Error("No workspace selected")
                        return@launch
                    }

                    val request = UpdateIssueStatusRequest(status = IssueStatus.valueOf(newStatus))
                    repository.updateIssueStatus(workspaceId, issueId, request)
                    // Issue will auto-update via repository Flow
                } catch (e: Exception) {
                    _issueState.value = UiState.Error(e.message ?: "Failed to update status")
                }
            }
        }
    }

    /**
     * Upload image attachment to issue (T088).
     *
     * Uploads compressed image file to backend via multipart/form-data request.
     * Image must be pre-compressed by ImageUploadHelper to meet <5MB requirement (NFR-006).
     * Updates [_uploadProgress] during upload (0.1 → 0.5 → 1.0).
     * Requires [currentIssueId] to be set by [loadIssue].
     *
     * **State Updates**:
     * - Updates [_uploadProgress] with 0.0 → 0.1 → 0.5 → 1.0
     * - Updates [_issueState] with Error on failure
     * **Side Effects**:
     * - Multipart HTTP POST to backend with compressed image file
     * - Backend uploads to S3 and returns permanent URL
     * - Attachment record created in database linked to issue
     * **Error Handling**: Catches HTTP and network exceptions, emits [UiState.Error] and resets progress
     * **Thread Safety**: Runs in viewModelScope on ioDispatcher
     * **Early Return**: Returns silently if [currentIssueId] is null
     *
     * **Image Requirements (NFR-006)**:
     * - Maximum file size: 5MB (compression handled by ImageUploadHelper before calling)
     * - Supported formats: JPEG, PNG, WebP
     * - Quality: 85% JPEG compression recommended
     *
     * **Progress Tracking**:
     * - 0.0 = Not started
     * - 0.1 = Upload initiated
     * - 0.5 = Uploading multipart body
     * - 1.0 = Upload complete
     *
     * @param uri Image URI from gallery/camera picker (used for reference, not uploaded)
     * @param file Compressed image file from ImageUploadHelper (<5MB)
     */
    fun uploadImage(uri: Uri, file: File) {
        currentIssueId?.let { issueId ->
            viewModelScope.launch(ioDispatcher) {
                try {
                    val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
                    if (workspaceId == null) {
                        _issueState.value = UiState.Error("No workspace selected")
                        return@launch
                    }

                    _uploadProgress.value = 0.1f

                    // Create multipart body part for image upload
                    // Content-Type: image/* (supports JPEG, PNG, WebP)
                    val requestBody = file.asRequestBody("image/*".toMediaTypeOrNull())
                    val multipartBody = MultipartBody.Part.createFormData(
                        "file",
                        file.name,
                        requestBody
                    )

                    _uploadProgress.value = 0.5f

                    // Upload to backend (POST /issues/{issueId}/attachments)
                    val result = repository.uploadAttachment(workspaceId, issueId, multipartBody)

                    when (result) {
                        is ApiResult.Success -> {
                            _uploadProgress.value = 1.0f
                            // Attachment URL available in result.data
                            // UI can add comment with image link or display inline
                        }
                        is ApiResult.Error -> {
                            _uploadProgress.value = 0f
                            _issueState.value = UiState.Error(result.message ?: "Failed to upload image")
                        }
                        is ApiResult.NetworkError -> {
                            _uploadProgress.value = 0f
                            _issueState.value = UiState.Error("No internet connection")
                        }
                    }
                } catch (e: Exception) {
                    _uploadProgress.value = 0f
                    _issueState.value = UiState.Error(e.message ?: "Failed to upload image")
                }
            }
        }
    }

    /**
     * Reset convert task result to null.
     *
     * Called by UI after navigation to task detail screen.
     * Prevents stale conversion result from showing on next issue load.
     */
    fun resetConvertTaskResult() {
        _convertTaskResult.value = null
    }

    /**
     * Clean up resources when ViewModel is destroyed
     */
    override fun onCleared() {
        super.onCleared()
        android.util.Log.d("IssueDetailViewModel", "ViewModel cleared, issue detail resources cleaned up")
    }
}
