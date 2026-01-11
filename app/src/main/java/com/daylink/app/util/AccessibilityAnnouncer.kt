package com.daylink.app.util

import android.content.Context
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Accessibility Announcer - Wrapper for AccessibilityManager announcements
 * Announces dynamic updates to screen readers (TalkBack) per FR-069
 *
 * Usage:
 * - Call announce() after operations like "Task created", "Issue assigned"
 * - Integrates with ViewModels to provide feedback for accessibility users
 * - Only announces when TalkBack is enabled
 *
 * Examples:
 * - accessibilityAnnouncer.announce("Project created successfully")
 * - accessibilityAnnouncer.announce("Task marked as done")
 * - accessibilityAnnouncer.announceError("Failed to save project. Please try again.")
 */
@Singleton
class AccessibilityAnnouncer @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private val accessibilityManager: AccessibilityManager? =
        context.getSystemService()

    /**
     * Check if TalkBack or any screen reader is currently enabled
     *
     * @return true if accessibility services are enabled and speaking
     */
    fun isTalkBackEnabled(): Boolean {
        return accessibilityManager?.isEnabled == true &&
                accessibilityManager?.isTouchExplorationEnabled == true
    }

    /**
     * Announce a message to TalkBack users
     * Only announces if TalkBack is enabled
     *
     * @param message Message to announce (should be concise and descriptive)
     * @param priority Priority level (default: TYPE_ANNOUNCEMENT)
     */
    fun announce(
        message: String,
        priority: Int = AccessibilityEvent.TYPE_ANNOUNCEMENT
    ) {
        if (!isTalkBackEnabled()) {
            return // Don't announce if TalkBack is not enabled
        }

        // Create accessibility event
        val event = AccessibilityEvent.obtain(priority).apply {
            text.add(message)
            className = this@AccessibilityAnnouncer::class.java.name
            packageName = context.packageName
        }

        // Send event to accessibility services
        accessibilityManager?.sendAccessibilityEvent(event)

        // Recycle event
        event.recycle()
    }

    /**
     * Announce success message
     * Example: "Project created successfully"
     *
     * @param message Success message to announce
     */
    fun announceSuccess(message: String) {
        announce("Success: $message", AccessibilityEvent.TYPE_ANNOUNCEMENT)
    }

    /**
     * Announce error message
     * Example: "Failed to save project. Please try again."
     *
     * @param message Error message to announce
     */
    fun announceError(message: String) {
        announce("Error: $message", AccessibilityEvent.TYPE_ANNOUNCEMENT)
    }

    /**
     * Announce warning message
     * Example: "You have unsaved changes"
     *
     * @param message Warning message to announce
     */
    fun announceWarning(message: String) {
        announce("Warning: $message", AccessibilityEvent.TYPE_ANNOUNCEMENT)
    }

    /**
     * Announce progress update
     * Example: "Loading projects, 50% complete"
     *
     * @param message Progress message to announce
     */
    fun announceProgress(message: String) {
        announce(message, AccessibilityEvent.TYPE_VIEW_FOCUSED)
    }

    /**
     * Announce navigation change
     * Example: "Navigated to Project Detail screen"
     *
     * @param screenName Name of the screen navigated to
     */
    fun announceNavigation(screenName: String) {
        announce("Navigated to $screenName", AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
    }

    /**
     * Announce list item count
     * Example: "Showing 10 projects"
     *
     * @param itemCount Number of items
     * @param itemType Type of items (e.g., "projects", "tasks", "issues")
     */
    fun announceListCount(itemCount: Int, itemType: String) {
        val message = when (itemCount) {
            0 -> "No $itemType"
            1 -> "1 $itemType"
            else -> "$itemCount $itemType"
        }
        announce(message)
    }

    /**
     * Announce filter applied
     * Example: "Filter applied: Active projects only"
     *
     * @param filterDescription Description of the filter
     */
    fun announceFilter(filterDescription: String) {
        announce("Filter applied: $filterDescription")
    }

    /**
     * Announce sort applied
     * Example: "Sorted by priority, high to low"
     *
     * @param sortDescription Description of the sort
     */
    fun announceSort(sortDescription: String) {
        announce("Sorted by $sortDescription")
    }

    /**
     * Announce form validation error
     * Example: "Error: Title is required"
     *
     * @param fieldName Name of the field with error
     * @param errorMessage Error message
     */
    fun announceValidationError(fieldName: String, errorMessage: String) {
        announceError("$fieldName: $errorMessage")
    }

    /**
     * Announce offline status
     * Example: "You are offline. Changes will sync when connected"
     */
    fun announceOffline() {
        announceWarning("You are offline. Changes will sync when connected")
    }

    /**
     * Announce online status
     * Example: "You are back online. Syncing changes"
     */
    fun announceOnline() {
        announce("You are back online. Syncing changes")
    }

    /**
     * Announce sync completion
     * Example: "Sync complete. All changes saved"
     *
     * @param itemCount Number of items synced
     */
    fun announceSyncComplete(itemCount: Int) {
        val message = when (itemCount) {
            0 -> "Sync complete. No changes to save"
            1 -> "Sync complete. 1 change saved"
            else -> "Sync complete. $itemCount changes saved"
        }
        announceSuccess(message)
    }

    /**
     * Announce bulk operation result
     * Example: "3 issues assigned successfully"
     *
     * @param count Number of items affected
     * @param operation Operation performed
     * @param itemType Type of items
     */
    fun announceBulkOperation(count: Int, operation: String, itemType: String) {
        val message = when (count) {
            0 -> "No $itemType $operation"
            1 -> "1 $itemType $operation"
            else -> "$count $itemType $operation"
        }
        announceSuccess(message)
    }

    /**
     * Announce task status change
     * Example: "Task 'Review budget' marked as done"
     *
     * @param taskTitle Task title
     * @param newStatus New status
     */
    fun announceTaskStatusChange(taskTitle: String, newStatus: String) {
        announce("Task '$taskTitle' marked as $newStatus")
    }

    /**
     * Announce project progress update
     * Example: "Project progress updated to 75%"
     *
     * @param projectTitle Project title
     * @param progress Progress percentage
     */
    fun announceProjectProgress(projectTitle: String, progress: Int) {
        announce("Project '$projectTitle' is now $progress% complete")
    }

    /**
     * Announce issue triage
     * Example: "Issue assigned to you with high severity"
     *
     * @param issueTitle Issue title
     * @param severity Issue severity
     */
    fun announceIssueTriage(issueTitle: String, severity: String) {
        announce("Issue '$issueTitle' assigned with $severity severity")
    }

    /**
     * Announce comment added
     * Example: "Comment added to task 'Review budget'"
     *
     * @param targetTitle Title of task/issue/project
     * @param targetType Type ("task", "issue", "project")
     */
    fun announceCommentAdded(targetTitle: String, targetType: String) {
        announce("Comment added to $targetType '$targetTitle'")
    }

    /**
     * Announce mention received
     * Example: "You were mentioned in a comment by John Doe"
     *
     * @param mentionedBy User who mentioned
     */
    fun announceMentionReceived(mentionedBy: String) {
        announce("You were mentioned in a comment by $mentionedBy")
    }
}
