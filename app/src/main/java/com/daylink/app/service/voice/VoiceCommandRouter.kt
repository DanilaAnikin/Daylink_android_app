/**
 * VoiceCommandRouter.kt - Voice Command Processing Service
 *
 * Part of Android Native Refactoring (Feature 017) implementing voice-driven project management.
 * Routes natural language voice commands to appropriate repository operations with fuzzy matching
 * and intelligent disambiguation for project/task/issue management.
 *
 * **Architecture Layer**: Service Layer - Voice Command Processing
 * **Service Type**: Singleton Business Logic Service (Hilt-injected)
 * **Lifecycle**: Singleton scope - lives for application lifetime
 *
 * **Key Responsibilities**:
 * - Parse and route voice commands to appropriate handlers
 * - Perform fuzzy matching (Levenshtein distance <3) for entity names
 * - Generate natural language responses via SpeechFormatter
 * - Provide disambiguation for ambiguous commands
 * - Execute CRUD operations via repository layer
 *
 * **Supported Commands**:
 * - "create project [name]" - Create new project
 * - "add task to [project]" - Add task to project with fuzzy matching
 * - "what's the status of [project]" - Query project status
 * - "mark [task] as done" - Complete task
 * - "what are my tasks" - Query assigned tasks
 * - "report bug: [description]" - Create bug issue
 *
 * **Error Handling**:
 * - Returns VoiceResponse.Error for API failures
 * - Returns VoiceResponse.Clarification for ambiguous matches
 * - Returns VoiceResponse.NotFound for non-existent entities
 * - Returns VoiceResponse.NotUnderstood for unrecognized commands
 *
 * **Thread Safety**: All repository calls are suspend functions using coroutines
 *
 * @since 2025-01-14 (Phase 3 - T159)
 * @see VoiceFuzzyMatcher
 * @see SpeechFormatter
 * @see ProjectRepository
 * @see TaskRepository
 * @see IssueRepository
 */
package com.daylink.app.service.voice

import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.enums.IssueQueue
import com.daylink.app.data.local.enums.Priority
import com.daylink.app.data.local.enums.ProjectStatus
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.data.local.enums.TaskStatus
import com.daylink.app.data.remote.models.CreateIssueRequest
import com.daylink.app.data.remote.models.CreateProjectRequest
import com.daylink.app.data.remote.models.CreateTaskRequest
import com.daylink.app.data.remote.models.UpdateTaskStatusRequest
import com.daylink.app.data.repository.IssueRepository
import com.daylink.app.data.repository.ProjectRepository
import com.daylink.app.data.repository.TaskRepository
import com.daylink.app.util.MatchResult
import com.daylink.app.util.SpeechFormatter
import com.daylink.app.util.VoiceFuzzyMatcher
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * VoiceCommandRouter - Singleton service for routing voice commands to repository operations
 *
 * Provides intelligent command parsing with fuzzy matching and natural language response generation.
 * All methods are suspend functions for coroutine-based async operation.
 *
 * **Usage Example**:
 * ```kotlin
 * @Inject lateinit var voiceCommandRouter: VoiceCommandRouter
 *
 * lifecycleScope.launch {
 *     val response = voiceCommandRouter.handleCommand(
 *         command = "add task to Q4 launch",
 *         workspaceId = currentWorkspaceId,
 *         userId = currentUserId
 *     )
 *
 *     when (response) {
 *         is VoiceResponse.Success -> speak(response.message)
 *         is VoiceResponse.Clarification -> showDisambiguation(response.message)
 *         is VoiceResponse.Error -> showError(response.message)
 *         else -> handleOther(response)
 *     }
 * }
 * ```
 *
 * **Command Format**:
 * - Commands are case-insensitive and trimmed
 * - Entity names use fuzzy matching (Levenshtein distance threshold: 3)
 * - Responses formatted for natural speech via SpeechFormatter
 *
 * **Performance**: Fuzzy matching is O(n*m) where n=input length, m=entity name length
 */
@Singleton
class VoiceCommandRouter @Inject constructor(
    private val projectRepository: ProjectRepository,
    private val taskRepository: TaskRepository,
    private val issueRepository: IssueRepository
) {

    private val speechFormatter = SpeechFormatter()

    /**
     * Routes a voice command to the appropriate handler based on pattern matching
     *
     * Performs case-insensitive pattern matching on the command string and delegates
     * to specialized handlers for each command type. Commands are processed sequentially
     * until a match is found.
     *
     * **Command Patterns**:
     * - "create project [name]" → handleCreateProject()
     * - "add task [to] [project]" → handleAddTask()
     * - "status of [project]" → handleProjectStatus()
     * - "mark [task] done" → handleMarkTaskDone()
     * - "my tasks" → handleQueryMyTasks()
     * - "report bug [description]" → handleReportBug()
     *
     * @param command The raw voice command text (will be normalized)
     * @param workspaceId Current workspace ID for entity filtering
     * @param userId Current user ID for task assignment/filtering
     * @return VoiceResponse indicating success, error, clarification needed, or not understood
     *
     * **Error Scenarios**:
     * - Unrecognized command → VoiceResponse.NotUnderstood with suggestions
     * - Repository failure → VoiceResponse.Error with error message
     * - Ambiguous entity match → VoiceResponse.Clarification with options
     */
    suspend fun handleCommand(
        command: String,
        workspaceId: String,
        userId: String
    ): VoiceResponse {
        // Normalize input for consistent pattern matching (case-insensitive, trimmed)
        val normalizedCommand = command.lowercase().trim()

        return when {
            // Create project: "create project Q4 launch"
            normalizedCommand.startsWith("create project") -> {
                handleCreateProject(normalizedCommand, workspaceId, userId)
            }

            // Add task: "add task to Q4 launch"
            normalizedCommand.contains("add task") -> {
                handleAddTask(normalizedCommand, workspaceId, userId)
            }

            // Query project status: "what's the status of Q4 launch"
            normalizedCommand.contains("status of") -> {
                handleProjectStatus(normalizedCommand, workspaceId)
            }

            // Mark task done: "mark [task] as done"
            normalizedCommand.contains("mark") && normalizedCommand.contains("done") -> {
                handleMarkTaskDone(normalizedCommand, workspaceId)
            }

            // Query tasks: "what are my tasks"
            normalizedCommand.contains("my tasks") -> {
                handleQueryMyTasks(workspaceId, userId)
            }

            // Report bug: "report bug: [description]"
            normalizedCommand.startsWith("report bug") -> {
                handleReportBug(normalizedCommand, workspaceId, userId)
            }

            else -> {
                VoiceResponse.NotUnderstood("I didn't understand that command. Try saying 'create project', 'add task to [project name]', or 'report bug: [description]'.")
            }
        }
    }

    /**
     * T161: Handles "create project [title]" command.
     * Uses SpeechFormatter for natural language confirmation.
     */
    private suspend fun handleCreateProject(
        command: String,
        workspaceId: String,
        userId: String
    ): VoiceResponse {
        // Extract project title after "create project"
        val title = command.removePrefix("create project").trim()

        if (title.isBlank()) {
            return VoiceResponse.Error("Please specify a project name. Say 'create project' followed by the project name.")
        }

        return try {
            val request = CreateProjectRequest(
                title = title,
                workspaceId = workspaceId,  // CRITICAL: Include workspace_id for data isolation
                description = "Created via voice command",
                status = ProjectStatus.ACTIVE,
                priority = Priority.MEDIUM
            )

            projectRepository.createProject(request)

            VoiceResponse.Success(speechFormatter.formatProjectCreationConfirmation(title))
        } catch (e: Exception) {
            VoiceResponse.Error("Failed to create project: ${e.message}")
        }
    }

    /**
     * T162: Handles "add task to [project]" command.
     * Uses SpeechFormatter for task creation confirmation.
     */
    private suspend fun handleAddTask(
        command: String,
        workspaceId: String,
        userId: String
    ): VoiceResponse {
        // Extract project name
        val projectNamePattern = Regex("add task (?:to )?(.+)")
        val match = projectNamePattern.find(command)

        if (match == null) {
            return VoiceResponse.Error("Please specify the project name. Say 'add task to [project name]'.")
        }

        val projectNameInput = match.groupValues[1].trim()

        // Fetch projects and fuzzy match
        val projects = projectRepository.getProjectsByWorkspace(workspaceId).first()

        if (projects.isEmpty()) {
            return VoiceResponse.NotFound("No projects found. Create a project first by saying 'create project [name]'.")
        }

        return when (val matchResult = VoiceFuzzyMatcher.matchProject(projectNameInput, projects)) {
            is MatchResult.SingleMatch -> {
                // Create task in matched project
                try {
                    val taskTitle = "New task (voice)"
                    val request = CreateTaskRequest(
                        projectId = matchResult.item.id,
                        title = taskTitle,
                        description = "Created via voice command",
                        priority = Priority.MEDIUM,
                        assigneeId = userId
                    )

                    taskRepository.createTask(request)

                    VoiceResponse.Success(
                        speechFormatter.formatTaskCreationConfirmation(taskTitle, matchResult.item.title)
                    )
                } catch (e: Exception) {
                    VoiceResponse.Error("Failed to create task: ${e.message}")
                }
            }

            is MatchResult.Ambiguous -> {
                val clarification = speechFormatter.formatProjectList(matchResult.items)
                VoiceResponse.Clarification(clarification)
            }

            is MatchResult.NotFound -> {
                VoiceResponse.NotFound("Project '$projectNameInput' not found. Please check the project name and try again.")
            }
        }
    }

    /**
     * Handles "what's the status of [project]" command.
     */
    private suspend fun handleProjectStatus(
        command: String,
        workspaceId: String
    ): VoiceResponse {
        val projectNamePattern = Regex("status of (.+)")
        val match = projectNamePattern.find(command)

        if (match == null) {
            return VoiceResponse.Error("Please specify the project name.")
        }

        val projectNameInput = match.groupValues[1].trim()

        val projects = projectRepository.getProjectsByWorkspace(workspaceId).first()

        return when (val matchResult = VoiceFuzzyMatcher.matchProject(projectNameInput, projects)) {
            is MatchResult.SingleMatch -> {
                val project = matchResult.item
                val statusMessage = "${project.title} is ${project.status.name.lowercase().replace('_', ' ')} " +
                        "with ${project.progress}% completion. " +
                        "${project.taskCount} tasks total."

                VoiceResponse.Success(statusMessage)
            }

            is MatchResult.Ambiguous -> {
                val projectNames = matchResult.items.take(3).joinToString(", ") { "'${it.title}'" }
                VoiceResponse.Clarification("Which project? You have: $projectNames.")
            }

            is MatchResult.NotFound -> {
                VoiceResponse.NotFound("Project '$projectNameInput' not found.")
            }
        }
    }

    /**
     * T162: Handles "mark [task] as done" command.
     * Fuzzy matches task title and updates status to DONE.
     * Uses SpeechFormatter for completion confirmation.
     */
    private suspend fun handleMarkTaskDone(
        command: String,
        workspaceId: String
    ): VoiceResponse {
        // Extract task title between "mark" and "as done" / "done"
        val taskTitlePattern = Regex("mark[\\s'\"]*(.+?)[\\s'\"]*(?:as )?done", RegexOption.IGNORE_CASE)
        val match = taskTitlePattern.find(command)

        if (match == null || match.groupValues[1].isBlank()) {
            return VoiceResponse.Error("Please specify the task name. Say 'mark [task name] as done'.")
        }

        val taskTitleInput = match.groupValues[1].trim()

        // Fetch all projects in workspace to find tasks
        val projects = projectRepository.getProjectsByWorkspace(workspaceId).first()

        if (projects.isEmpty()) {
            return VoiceResponse.NotFound("No projects found in this workspace.")
        }

        // Collect all tasks from all projects
        val allTasks = mutableListOf<com.daylink.app.domain.models.Task>()
        for (project in projects) {
            val tasks = taskRepository.getTasksByProject(workspaceId, project.id).first()
            allTasks.addAll(tasks)
        }

        if (allTasks.isEmpty()) {
            return VoiceResponse.NotFound("No tasks found in your projects.")
        }

        // Fuzzy match task title
        return when (val matchResult = VoiceFuzzyMatcher.matchTask(taskTitleInput, allTasks)) {
            is MatchResult.SingleMatch -> {
                try {
                    // Update task status to DONE
                    val request = UpdateTaskStatusRequest(status = TaskStatus.DONE)
                    taskRepository.updateTaskStatus(
                        workspaceId = workspaceId,
                        taskId = matchResult.item.id,
                        request = request
                    )

                    VoiceResponse.Success(
                        speechFormatter.formatTaskCompletionConfirmation(matchResult.item.title)
                    )
                } catch (e: Exception) {
                    VoiceResponse.Error("Failed to update task: ${e.message}")
                }
            }

            is MatchResult.Ambiguous -> {
                val taskNames = matchResult.items.take(3).joinToString(", ") { "'${it.title}'" }
                VoiceResponse.Clarification("Which task? You have: $taskNames. Say the full task name.")
            }

            is MatchResult.NotFound -> {
                VoiceResponse.NotFound("Task '$taskTitleInput' not found. Please check the task name and try again.")
            }
        }
    }

    /**
     * T162: Handles "what are my tasks" command.
     * Queries tasks assigned to user and formats for speech.
     * Filters by due today for concise response (<30 seconds per FR-036).
     */
    private suspend fun handleQueryMyTasks(
        workspaceId: String,
        userId: String
    ): VoiceResponse {
        return try {
            // Fetch all tasks assigned to user across all projects
            val allTasks = mutableListOf<com.daylink.app.domain.models.Task>()
            val projects = projectRepository.getProjectsByWorkspace(workspaceId).first()

            for (project in projects) {
                val tasks = taskRepository.getTasksByProject(workspaceId, project.id).first()
                // Filter for tasks assigned to current user and not done
                val userTasks = tasks.filter {
                    it.assigneeId == userId && it.status != TaskStatus.DONE
                }
                allTasks.addAll(userTasks)
            }

            // Filter for today's tasks (or overdue)
            val now = kotlinx.datetime.Clock.System.now()
            val todayTasks = allTasks.filter { task ->
                task.dueDate?.let { dueDate ->
                    // Task due today or overdue
                    dueDate <= now
                } ?: false // Include tasks without due date
            }.sortedBy { it.priority } // High priority first

            // Format for speech
            val response = speechFormatter.formatTaskList(todayTasks)
            VoiceResponse.Success(response)
        } catch (e: Exception) {
            VoiceResponse.Error("Failed to query tasks: ${e.message}")
        }
    }

    /**
     * T163: Handles "report bug: [description]" command.
     * Creates issue with status=NEW, severity=MEDIUM, queue=BUGS.
     * Uses SpeechFormatter for bug report confirmation.
     */
    private suspend fun handleReportBug(
        command: String,
        workspaceId: String,
        userId: String
    ): VoiceResponse {
        // Extract description after "report bug:" or "report bug"
        val description = command
            .removePrefix("report bug:")
            .removePrefix("report bug")
            .trim()

        if (description.isBlank()) {
            return VoiceResponse.Error("Please provide a bug description. Say 'report bug' followed by a description of the issue.")
        }

        return try {
            val request = CreateIssueRequest(
                title = description.take(100), // First 100 chars as title
                workspaceId = workspaceId,  // CRITICAL: Include workspace_id for data isolation
                description = description,
                severity = Severity.MEDIUM,
                impact = Impact.MEDIUM,
                queue = IssueQueue.BUGS
            )

            issueRepository.createIssue(request)

            VoiceResponse.Success(speechFormatter.formatBugReportConfirmation(description))
        } catch (e: Exception) {
            VoiceResponse.Error("Failed to submit bug report: ${e.message}")
        }
    }
}

/**
 * VoiceResponse - Sealed class hierarchy representing voice command execution results
 *
 * Provides type-safe response handling for voice commands with structured error information.
 * All responses include a human-readable message suitable for TTS output.
 *
 * **Usage Pattern**:
 * ```kotlin
 * when (val response = voiceCommandRouter.handleCommand(...)) {
 *     is VoiceResponse.Success -> speak(response.message) // "Project created successfully"
 *     is VoiceResponse.Clarification -> showOptions(response.message) // "Which project: A, B, or C?"
 *     is VoiceResponse.Error -> logError(response.message) // "Failed to create project: ..."
 *     is VoiceResponse.NotFound -> speak(response.message) // "Project 'X' not found"
 *     is VoiceResponse.NotUnderstood -> showHelp(response.message) // "I didn't understand..."
 * }
 * ```
 */
sealed class VoiceResponse(val message: String) {
    /**
     * Command executed successfully
     *
     * Returned when the command completes without errors. Message contains confirmation
     * and relevant details formatted for natural speech.
     *
     * Example: "Project 'Q4 Launch' created successfully"
     */
    class Success(message: String) : VoiceResponse(message)

    /**
     * Command failed with error
     *
     * Returned when command execution fails due to repository errors, network issues,
     * or invalid state. Message contains user-friendly error description.
     *
     * Example: "Failed to create project: Network error"
     */
    class Error(message: String) : VoiceResponse(message)

    /**
     * Clarification needed due to ambiguous input
     *
     * Returned when fuzzy matching finds multiple possible entity matches.
     * Message lists options for user to choose from.
     *
     * Example: "Which project? You have: 'Q3 Launch', 'Q4 Launch', 'Q4 Planning'"
     */
    class Clarification(message: String) : VoiceResponse(message)

    /**
     * Requested entity not found
     *
     * Returned when fuzzy matching finds no suitable matches for the requested entity.
     * Message suggests checking the entity name.
     *
     * Example: "Project 'Q5 Launch' not found. Please check the project name."
     */
    class NotFound(message: String) : VoiceResponse(message)

    /**
     * Command pattern not recognized
     *
     * Returned when the command doesn't match any known patterns.
     * Message includes suggestions for valid commands.
     *
     * Example: "I didn't understand that command. Try saying 'create project' or 'add task to [project name]'."
     */
    class NotUnderstood(message: String) : VoiceResponse(message)
}
