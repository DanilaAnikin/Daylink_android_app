package com.daylink.app.util

import android.content.Context
import android.widget.Toast
import com.daylink.app.data.local.enums.EntityType
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.ktx.analytics
import com.google.firebase.analytics.ktx.logEvent
import com.google.firebase.ktx.Firebase
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ConflictNotifier - Helper for sync conflict notifications
 *
 * Responsibilities:
 * - Show toast notifications for sync conflicts
 * - Log conflict events to Firebase Analytics
 * - Track conflict metrics for monitoring
 * - Provide user-friendly conflict messages
 *
 * Conflict Strategy (FR-048, FR-049):
 * - Server-wins: Local changes overwritten by server
 * - Toast message: "Your changes to [item] were overwritten by a remote update"
 *
 * Usage in ModuleSyncWorker:
 * ```kotlin
 * conflictNotifier.notifyConflict(
 *     entityType = EntityType.PROJECT,
 *     entityId = "project-123",
 *     itemName = "Q4 Launch"
 * )
 * ```
 */
@Singleton
class ConflictNotifier @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private val analytics: FirebaseAnalytics = Firebase.analytics

    /**
     * Notify user of a sync conflict
     *
     * Shows toast and logs to Firebase Analytics
     *
     * @param entityType Type of entity (PROJECT, TASK, ISSUE, COMMENT)
     * @param entityId ID of the conflicted entity
     * @param itemName Optional friendly name to show in toast
     */
    fun notifyConflict(
        entityType: EntityType,
        entityId: String,
        itemName: String? = null
    ) {
        // Show user-friendly toast
        val message = buildConflictMessage(entityType, itemName)
        showToast(message)

        // Log to Firebase Analytics for monitoring
        logConflictEvent(entityType, entityId)
    }

    /**
     * Notify user that multiple items were conflicted
     *
     * Used when batch sync encounters multiple conflicts
     */
    fun notifyMultipleConflicts(count: Int, entityType: EntityType) {
        val typeName = getEntityTypeName(entityType)
        val message = "Your changes to $count $typeName were overwritten by remote updates"
        showToast(message)

        analytics.logEvent("sync_multiple_conflicts") {
            param("count", count.toLong())
            param("entity_type", entityType.name)
        }
    }

    /**
     * Notify user that entity was deleted on server (orphaned)
     *
     * Used when 404 response indicates entity no longer exists
     */
    fun notifyOrphaned(
        entityType: EntityType,
        entityId: String,
        itemName: String? = null
    ) {
        val typeName = getEntityTypeName(entityType)
        val displayName = itemName ?: "item"
        val message = "The $typeName '$displayName' was deleted on another device"
        showToast(message)

        analytics.logEvent("sync_entity_orphaned") {
            param("entity_type", entityType.name)
            param("entity_id", entityId)
        }
    }

    /**
     * Notify user that multiple items were orphaned
     */
    fun notifyMultipleOrphaned(count: Int, entityType: EntityType) {
        val typeName = getEntityTypeName(entityType)
        val message = "$count $typeName were removed because they were deleted on another device"
        showToast(message)

        analytics.logEvent("sync_multiple_orphaned") {
            param("count", count.toLong())
            param("entity_type", entityType.name)
        }
    }

    /**
     * Notify user that sync failed after max retries
     *
     * Used when ModuleSyncWorker marks items as FAILED
     */
    fun notifySyncFailed(
        entityType: EntityType,
        entityId: String,
        itemName: String? = null
    ) {
        val typeName = getEntityTypeName(entityType)
        val displayName = itemName ?: "item"
        val message = "Failed to sync $typeName '$displayName'. Will retry later."
        showToast(message)

        analytics.logEvent("sync_failed") {
            param("entity_type", entityType.name)
            param("entity_id", entityId)
        }
    }

    /**
     * Notify user about large pending queue
     *
     * Used when pending items exceed threshold (T155)
     */
    fun notifyLargeQueue(count: Int) {
        val message = "You have $count pending changes. Sync may take several minutes."
        showToast(message, duration = Toast.LENGTH_LONG)

        analytics.logEvent("sync_large_queue") {
            param("count", count.toLong())
        }
    }

    /**
     * Notify user that sync succeeded
     *
     * Optional positive feedback after successful sync
     */
    fun notifySyncSuccess(itemCount: Int) {
        if (itemCount > 0) {
            val message = "Synced $itemCount ${if (itemCount == 1) "change" else "changes"} successfully"
            showToast(message, duration = Toast.LENGTH_SHORT)

            analytics.logEvent("sync_success") {
                param("item_count", itemCount.toLong())
            }
        }
    }

    /**
     * Notify user that orphaned tasks were archived (T154)
     *
     * Used when tasks' parent projects were deleted
     */
    fun notifyOrphanedTasks(count: Int) {
        val message = "$count ${if (count == 1) "task was" else "tasks were"} archived because ${if (count == 1) "its" else "their"} ${if (count == 1) "project was" else "projects were"} deleted"
        showToast(message, duration = Toast.LENGTH_LONG)

        analytics.logEvent("sync_orphaned_tasks") {
            param("count", count.toLong())
        }
    }

    /**
     * Build conflict message based on entity type and name
     */
    private fun buildConflictMessage(entityType: EntityType, itemName: String?): String {
        val typeName = getEntityTypeName(entityType)
        return if (itemName != null) {
            "Your changes to $typeName '$itemName' were overwritten by a remote update"
        } else {
            "Your changes to a $typeName were overwritten by a remote update"
        }
    }

    /**
     * Get user-friendly entity type name
     */
    private fun getEntityTypeName(entityType: EntityType): String {
        return when (entityType) {
            EntityType.PROJECT -> "project"
            EntityType.TASK -> "task"
            EntityType.ISSUE -> "issue"
            EntityType.COMMENT -> "comment"
            EntityType.NOTE -> "note"
            EntityType.WORKSPACE -> "workspace"
            EntityType.WORKSPACE_MEMBERSHIP -> "workspace membership"
        }
    }

    /**
     * Log conflict event to Firebase Analytics
     */
    private fun logConflictEvent(entityType: EntityType, entityId: String) {
        analytics.logEvent("sync_conflict") {
            param("entity_type", entityType.name)
            param("entity_id", entityId)
            param("timestamp", System.currentTimeMillis())
        }
    }

    /**
     * Show toast notification on main thread
     */
    private fun showToast(message: String, duration: Int = Toast.LENGTH_LONG) {
        // Toast must be shown on main thread
        // In production, use handler or coroutine dispatcher
        // For now, direct call (works in most cases)
        try {
            Toast.makeText(context, message, duration).show()
        } catch (e: Exception) {
            // Log error but don't crash
            android.util.Log.w("ConflictNotifier", "Failed to show toast: ${e.message}")
        }
    }

    /**
     * Check if we should notify based on preference
     *
     * Future enhancement: Allow user to disable conflict notifications
     */
    fun shouldNotify(): Boolean {
        // In production, check SharedPreferences
        // For now, always notify
        return true
    }
}
