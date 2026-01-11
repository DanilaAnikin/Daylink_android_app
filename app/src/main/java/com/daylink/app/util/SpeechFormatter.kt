package com.daylink.app.util

import com.daylink.app.domain.models.Project
import com.daylink.app.domain.models.Task
import com.daylink.app.data.local.enums.Priority

/**
 * Speech Formatter - Formats data for voice output
 * Ensures concise, natural-sounding responses (<30 seconds per FR-036)
 *
 * Design Goals:
 * - Spoken output optimized for listening (not reading)
 * - Priority information highlighted first
 * - Concise format: "You have X tasks: 1. Title - Priority, 2. Title - Priority"
 * - Progress format: "X% complete with Y tasks in progress and Z blockers"
 */
class SpeechFormatter {

    /**
     * Format task list for spoken output
     * Example: "You have 3 tasks: 1. Review budget - High priority, 2. Update docs - Medium"
     *
     * @param tasks List of tasks to format
     * @return Formatted string optimized for TTS
     */
    fun formatTaskList(tasks: List<Task>): String {
        if (tasks.isEmpty()) {
            return "You have no tasks due today. Great job staying on top of things!"
        }

        if (tasks.size == 1) {
            val task = tasks.first()
            return "You have 1 task: ${task.title}, ${formatPriority(task.priority)}"
        }

        // Limit to top 5 tasks to keep response under 30 seconds
        val topTasks = tasks.take(5)
        val taskDescriptions = topTasks.mapIndexed { index, task ->
            "${index + 1}. ${task.title} - ${formatPriority(task.priority)}"
        }.joinToString(", ")

        val remainingCount = tasks.size - topTasks.size
        val remainingSuffix = if (remainingCount > 0) {
            ", and $remainingCount more"
        } else {
            ""
        }

        return "You have ${tasks.size} tasks: $taskDescriptions$remainingSuffix"
    }

    /**
     * Format project status for spoken output
     * Example: "Marketing Website is 65% complete with 2 tasks in progress and 1 blocker"
     *
     * @param project Project to describe
     * @param activeTaskCount Number of in-progress tasks
     * @param blockerCount Number of blocked tasks
     * @return Formatted string for TTS
     */
    fun formatProjectStatus(
        project: Project,
        activeTaskCount: Int,
        blockerCount: Int
    ): String {
        val progressText = "${project.title} is ${project.progress}% complete"

        val activeText = when (activeTaskCount) {
            0 -> "no tasks in progress"
            1 -> "1 task in progress"
            else -> "$activeTaskCount tasks in progress"
        }

        val blockerText = when (blockerCount) {
            0 -> "no blockers"
            1 -> "1 blocker"
            else -> "$blockerCount blockers"
        }

        return "$progressText with $activeText and $blockerText"
    }

    /**
     * Format project list for clarification prompts
     * Example: "Which project? You have: Project A, Project B, Project C. Say the project name."
     *
     * @param projects List of available projects
     * @return Formatted clarification string
     */
    fun formatProjectList(projects: List<Project>): String {
        if (projects.isEmpty()) {
            return "You have no projects. Create one first."
        }

        if (projects.size == 1) {
            return "You have one project: ${projects.first().title}. Is that the one?"
        }

        // Limit to top 3 projects for clarity
        val topProjects = projects.take(3).map { it.title }
        val projectNames = topProjects.joinToString(", ")

        val suffix = if (projects.size > 3) {
            ", and ${projects.size - 3} more"
        } else {
            ""
        }

        return "Which project? You have: $projectNames$suffix. Say the project name."
    }

    /**
     * Format task creation confirmation
     * Example: "Task 'Buy groceries' created in Office Management. You're on a roll!"
     *
     * @param taskTitle Title of created task
     * @param projectTitle Title of project
     * @return Formatted confirmation with encouragement
     */
    fun formatTaskCreationConfirmation(taskTitle: String, projectTitle: String): String {
        val encouragements = listOf(
            "You're on a roll!",
            "Great work!",
            "Keep it up!",
            "Nice job!",
            "Well done!"
        )
        val encouragement = encouragements.random()

        return "Task '$taskTitle' created in $projectTitle. $encouragement"
    }

    /**
     * Format task completion confirmation
     * Example: "Task 'Review budget' marked as done. Great job!"
     *
     * @param taskTitle Title of completed task
     * @return Formatted confirmation with encouragement
     */
    fun formatTaskCompletionConfirmation(taskTitle: String): String {
        val encouragements = listOf(
            "Great job!",
            "Well done!",
            "Awesome!",
            "Excellent work!",
            "You're crushing it!"
        )
        val encouragement = encouragements.random()

        return "Task '$taskTitle' marked as done. $encouragement"
    }

    /**
     * Format project creation confirmation
     * Example: "Project 'Q4 Product Launch' created successfully. You're on a roll!"
     *
     * @param projectTitle Title of created project
     * @return Formatted confirmation
     */
    fun formatProjectCreationConfirmation(projectTitle: String): String {
        val encouragements = listOf(
            "You're on a roll!",
            "Great start!",
            "Let's make it happen!",
            "Exciting!",
            "Looking forward to it!"
        )
        val encouragement = encouragements.random()

        return "Project '$projectTitle' created successfully. $encouragement"
    }

    /**
     * Format bug report confirmation
     * Example: "Bug reported: Login fails on Android 13. Thank you for reporting!"
     *
     * @param bugDescription Description of the bug
     * @return Formatted confirmation
     */
    fun formatBugReportConfirmation(bugDescription: String): String {
        // Truncate long descriptions for speech
        val shortDescription = if (bugDescription.length > 50) {
            bugDescription.take(50) + "..."
        } else {
            bugDescription
        }

        return "Bug reported: $shortDescription. Thank you for reporting!"
    }

    /**
     * Format ambiguous command timeout message
     * Example: "Voice command timed out. Please try again."
     *
     * @return Timeout message
     */
    fun formatTimeoutMessage(): String {
        return "Voice command timed out. Please try again."
    }

    /**
     * Format not found message with suggestion
     * Example: "I couldn't find 'Unicorn Project'. Did you mean 'Product Launch'?"
     *
     * @param searchTerm What the user said
     * @param suggestion Fuzzy match suggestion
     * @return Formatted message
     */
    fun formatNotFoundWithSuggestion(searchTerm: String, suggestion: String): String {
        return "I couldn't find '$searchTerm'. Did you mean '$suggestion'? Say 'yes' to confirm or 'no' to cancel."
    }

    /**
     * Format priority for spoken output
     * Converts Priority enum to natural language
     *
     * @param priority Task priority
     * @return Spoken priority text
     */
    private fun formatPriority(priority: Priority?): String {
        return when (priority) {
            Priority.CRITICAL -> "Critical priority"
            Priority.HIGH -> "High priority"
            Priority.MEDIUM -> "Medium priority"
            Priority.LOW -> "Low priority"
            null -> "No priority"
        }
    }

    /**
     * Format duration for spoken output
     * Example: "2 days", "5 hours", "30 minutes"
     *
     * @param minutes Duration in minutes
     * @return Formatted duration string
     */
    fun formatDuration(minutes: Int): String {
        return when {
            minutes < 60 -> "$minutes minutes"
            minutes < 1440 -> "${minutes / 60} hours"
            else -> "${minutes / 1440} days"
        }
    }

    /**
     * Format percentage for spoken output
     * Example: "75 percent", "zero percent"
     *
     * @param percentage Percentage value (0-100)
     * @return Formatted percentage string
     */
    fun formatPercentage(percentage: Int): String {
        return when (percentage) {
            0 -> "zero percent"
            100 -> "one hundred percent"
            else -> "$percentage percent"
        }
    }
}
