package com.daylink.app.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.remote.models.CreateTaskRequest
import com.daylink.app.data.remote.models.UpdateTaskRequest
import com.daylink.app.data.remote.models.UpdateTaskStatusRequest
import com.daylink.app.data.repository.TaskRepository
import com.daylink.app.domain.models.Task
import com.daylink.app.util.UiState
import com.daylink.app.util.toUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * TasksViewModel - ViewModel for Tasks List Screen
 *
 * Part of Android Native Refactoring (Feature 017) implementing task management with
 * project-scoped task lists, status transitions, subtask hierarchies, and assignee filtering.
 * Manages UI state and user actions for the Tasks list screen.
 *
 * **Architecture Layer**: Presentation Layer - MVVM Pattern
 * **Dependencies**: [TaskRepository], [WorkspaceManager]
 * **State Management**: StateFlow for reactive UI updates with separate states per operation
 *
 * **Key Features**:
 * - Project-scoped task listing with reactive updates
 * - Status transitions (TODO → IN_PROGRESS → DONE)
 * - Subtask hierarchy support (parent-child relationships)
 * - Lightweight status-only updates for quick status changes
 * - Assignee filtering for task ownership filtering
 * - CRUD operations (Create, Update, Delete)
 *
 * **Task Status Workflow**:
 * - TODO: Task created, not started
 * - IN_PROGRESS: Task actively being worked on
 * - DONE: Task completed
 * - ARCHIVED: Task archived (soft deleted)
 *
 * @since 2025-01-14
 * @see TaskRepository
 * @see Task
 * @see UiState
 */
@HiltViewModel
class TasksViewModel @Inject constructor(
    private val taskRepository: TaskRepository,
    private val workspaceManager: com.daylink.app.data.config.WorkspaceManager
) : ViewModel() {

    /**
     * Internal mutable state for main tasks list.
     *
     * Updated by [loadTasks] and [filterByAssignee] when tasks are fetched.
     */
    private val _uiState = MutableStateFlow<UiState<List<Task>>>(UiState.Loading)

    /**
     * Public immutable state exposed to UI components for main tasks list.
     *
     * Emits [UiState.Loading], [UiState.Success], or [UiState.Error] updates when
     * tasks are loaded, filtered, or encounter errors.
     * Collected by TasksScreen to render task list reactively.
     */
    val uiState: StateFlow<UiState<List<Task>>> = _uiState.asStateFlow()

    /**
     * Internal mutable state for task creation operations.
     *
     * Updated by [createTask] during task creation flow.
     */
    private val _createTaskState = MutableStateFlow<UiState<Task>>(UiState.Idle)

    /**
     * Public immutable state for task creation result.
     *
     * Emits [UiState.Idle] initially, [UiState.Loading] during creation,
     * [UiState.Success] with newly created task or [UiState.Error] on failure.
     */
    val createTaskState: StateFlow<UiState<Task>> = _createTaskState.asStateFlow()

    /**
     * Internal mutable state for full task update operations.
     *
     * Updated by [updateTask] when modifying task details (title, description, assignee, etc.).
     */
    private val _updateTaskState = MutableStateFlow<UiState<Task>>(UiState.Idle)

    /**
     * Public immutable state for task update result.
     *
     * Emits [UiState.Idle] initially, [UiState.Loading] during update,
     * [UiState.Success] with updated task or [UiState.Error] on failure.
     */
    val updateTaskState: StateFlow<UiState<Task>> = _updateTaskState.asStateFlow()

    /**
     * Internal mutable state for lightweight status-only updates.
     *
     * Updated by [updateTaskStatus] for quick status transitions without full task update.
     * Optimized for faster status changes (TODO → IN_PROGRESS → DONE).
     */
    private val _updateTaskStatusState = MutableStateFlow<UiState<Task>>(UiState.Idle)

    /**
     * Public immutable state for task status update result.
     *
     * Emits [UiState.Idle] initially, [UiState.Loading] during status update,
     * [UiState.Success] with updated task or [UiState.Error] on failure.
     * Used for status badge updates and quick status transitions in UI.
     */
    val updateTaskStatusState: StateFlow<UiState<Task>> = _updateTaskStatusState.asStateFlow()

    /**
     * Internal mutable state for subtasks list.
     *
     * Updated by [loadSubtasks] when fetching child tasks of a parent task.
     */
    private val _subtasksState = MutableStateFlow<UiState<List<Task>>>(UiState.Loading)

    /**
     * Public immutable state for subtasks list.
     *
     * Emits subtasks (child tasks) for a specific parent task.
     * Used to display task hierarchy and parent-child relationships.
     */
    val subtasksState: StateFlow<UiState<List<Task>>> = _subtasksState.asStateFlow()

    /**
     * Load all tasks for a project with reactive updates.
     *
     * Fetches tasks scoped to the specified project and collects repository Flow
     * for real-time updates. Sets state to [UiState.Loading] initially, then emits
     * [UiState.Success] with task list or [UiState.Error] on failure.
     *
     * **State Updates**: Updates [_uiState] with Loading → Success/Error
     * **Side Effects**: Subscribes to repository Flow for continuous updates
     * **Error Handling**: Catches exceptions and emits [UiState.Error] with message
     * **Thread Safety**: Runs in viewModelScope
     *
     * @param projectId UUID of project to load tasks from
     */
    fun loadTasks(projectId: String) {
        viewModelScope.launch {
            _uiState.value = UiState.Loading

            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
            if (workspaceId == null) {
                _uiState.value = UiState.Error("No workspace selected")
                return@launch
            }

            try {
                taskRepository.getTasksByProject(workspaceId, projectId)
                    .catch { e ->
                        _uiState.value = UiState.Error(e.message ?: "Unknown error")
                    }
                    .collect { tasks ->
                        _uiState.value = UiState.Success(tasks)
                    }
            } catch (e: Exception) {
                _uiState.value = UiState.Error(e.message ?: "Failed to load tasks")
            }
        }
    }

    /**
     * Create new task in project.
     *
     * Sends task creation request to repository and updates [_createTaskState] with result.
     * Supports subtask creation by providing parent_task_id in request.
     *
     * **State Updates**: Updates [_createTaskState] with Loading → Success/Error
     * **Side Effects**: API call to backend, database insertion
     * **Error Handling**: Converts [ApiResult] to [UiState] using [toUiState] extension
     * **Thread Safety**: Runs in viewModelScope
     *
     * @param request [CreateTaskRequest] containing task details (title, description, project_id, parent_task_id, etc.)
     */
    fun createTask(request: CreateTaskRequest) {
        viewModelScope.launch {
            _createTaskState.value = UiState.Loading
            val result = taskRepository.createTask(request)
            _createTaskState.value = result.toUiState()
        }
    }

    /**
     * Update existing task details (full update).
     *
     * Sends task update request to repository with partial update support.
     * Use [updateTaskStatus] for lightweight status-only changes.
     *
     * **State Updates**: Updates [_updateTaskState] with Loading → Success/Error
     * **Side Effects**: API PATCH call to backend, database update
     * **Error Handling**: Converts [ApiResult] to [UiState] using [toUiState] extension
     * **Thread Safety**: Runs in viewModelScope
     * **Performance**: For status-only changes, prefer [updateTaskStatus] for better performance
     *
     * @param taskId UUID of task to update
     * @param request [UpdateTaskRequest] with fields to update (nullable fields remain unchanged)
     */
    fun updateTask(taskId: String, request: UpdateTaskRequest) {
        viewModelScope.launch {
            _updateTaskState.value = UiState.Loading
            val result = taskRepository.updateTask(taskId, request)
            _updateTaskState.value = result.toUiState()
        }
    }

    /**
     * Update task status only (lightweight operation).
     *
     * Optimized endpoint for quick status transitions without full task update.
     * Sends only status field to minimize payload and improve response time.
     * Ideal for drag-and-drop status changes and quick status badge updates.
     *
     * **State Updates**: Updates [_updateTaskStatusState] with Loading → Success/Error
     * **Side Effects**: Lightweight API call (status-only), database update
     * **Error Handling**: Converts [ApiResult] to [UiState] using [toUiState] extension
     * **Thread Safety**: Runs in viewModelScope
     * **Performance**: Faster than [updateTask] for status-only changes
     *
     * **Status Transitions**:
     * - TODO → IN_PROGRESS (task started)
     * - IN_PROGRESS → DONE (task completed)
     * - DONE → TODO (task reopened)
     * - Any → ARCHIVED (task archived)
     *
     * @param taskId UUID of task to update status
     * @param request [UpdateTaskStatusRequest] containing new status value
     */
    fun updateTaskStatus(taskId: String, request: UpdateTaskStatusRequest) {
        viewModelScope.launch {
            _updateTaskStatusState.value = UiState.Loading

            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
            if (workspaceId == null) {
                _updateTaskStatusState.value = UiState.Error("No workspace selected")
                return@launch
            }

            val result = taskRepository.updateTaskStatus(workspaceId, taskId, request)
            _updateTaskStatusState.value = result.toUiState()
        }
    }

    /**
     * Delete task permanently.
     *
     * Sends delete request to repository. Deletion is permanent and cannot be undone.
     * Consider archiving tasks instead by updating status to ARCHIVED.
     *
     * **State Updates**: No dedicated state (fire-and-forget operation)
     * **Side Effects**: API DELETE call to backend, database deletion
     * **Error Handling**: Errors handled silently (no UI feedback)
     * **Thread Safety**: Runs in viewModelScope
     * **Warning**: Destructive operation - consider confirmation dialog in UI
     *
     * @param taskId UUID of task to delete permanently
     */
    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync() ?: return@launch
            taskRepository.deleteTask(workspaceId, taskId)
        }
    }

    /**
     * Load subtasks for a parent task (child tasks in hierarchy).
     *
     * Fetches all tasks where parent_task_id matches the specified parent task.
     * Used to display task hierarchies and subtask lists in UI.
     *
     * **State Updates**: Updates [_subtasksState] with Loading → Success/Error
     * **Side Effects**: Subscribes to repository Flow for subtasks
     * **Error Handling**: Catches exceptions and emits [UiState.Error] with message
     * **Thread Safety**: Runs in viewModelScope
     * **Use Case**: Expandable task lists, task detail screen with subtasks section
     *
     * @param parentTaskId UUID of parent task to load subtasks for
     */
    fun loadSubtasks(parentTaskId: String) {
        viewModelScope.launch {
            _subtasksState.value = UiState.Loading

            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
            if (workspaceId == null) {
                _subtasksState.value = UiState.Error("No workspace selected")
                return@launch
            }

            try {
                taskRepository.getSubtasks(workspaceId, parentTaskId)
                    .catch { e ->
                        _subtasksState.value = UiState.Error(e.message ?: "Unknown error")
                    }
                    .collect { tasks ->
                        _subtasksState.value = UiState.Success(tasks)
                    }
            } catch (e: Exception) {
                _subtasksState.value = UiState.Error(e.message ?: "Failed to load subtasks")
            }
        }
    }

    /**
     * Filter tasks by assignee (show only tasks assigned to specific user).
     *
     * Fetches tasks where assignee_id matches the specified user and updates
     * main [_uiState] with filtered results. Useful for "My Tasks" views and
     * user-specific task filtering.
     *
     * **State Updates**: Updates [_uiState] with Loading → Success/Error
     * **Side Effects**: Subscribes to repository Flow for assignee-filtered tasks
     * **Error Handling**: Catches exceptions and emits [UiState.Error] with message
     * **Thread Safety**: Runs in viewModelScope
     * **Use Case**: "My Tasks" screen, assignee dropdown filter
     *
     * @param assigneeId UUID of user to filter tasks by
     */
    fun filterByAssignee(assigneeId: String) {
        viewModelScope.launch {
            _uiState.value = UiState.Loading

            val workspaceId = workspaceManager.getCurrentWorkspaceIdSync()
            if (workspaceId == null) {
                _uiState.value = UiState.Error("No workspace selected")
                return@launch
            }

            try {
                taskRepository.getTasksByAssignee(workspaceId, assigneeId)
                    .catch { e ->
                        _uiState.value = UiState.Error(e.message ?: "Unknown error")
                    }
                    .collect { tasks ->
                        _uiState.value = UiState.Success(tasks)
                    }
            } catch (e: Exception) {
                _uiState.value = UiState.Error(e.message ?: "Failed to filter tasks")
            }
        }
    }
}
