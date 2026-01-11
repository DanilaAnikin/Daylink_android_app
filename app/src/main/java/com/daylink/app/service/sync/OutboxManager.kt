package com.daylink.app.service.sync

import com.daylink.app.data.local.dao.OutboxDao
import com.daylink.app.util.logging.CrashlyticsLogger
import javax.inject.Inject

/**
 * OutboxManager.kt - Manages outbox cleanup and monitoring
 *
 * Part of Phase 10: Polish & Cross-Cutting Concerns (Feature 018-fix-android-app).
 * Handles outbox item cleanup, retention policy, and accumulation monitoring.
 *
 * **Component Type**: Service - Background Worker
 * **Dependencies**: OutboxDao, CrashlyticsLogger
 *
 * **Key Responsibilities** (T066):
 * - Delete successfully synced outbox items (status=SYNCED)
 * - Delete FAILED items older than 7 days (retention policy)
 * - Monitor queue size and log warnings if threshold exceeded
 * - Prevent outbox accumulation (SC-017: <100 items target)
 *
 * **Success Criteria**:
 * - SC-009: Outbox items sync within 1 minute of connectivity restoration
 * - SC-017: 95% of time, outbox has <100 items
 *
 * **Cleanup Policy**:
 * - SYNCED items: Delete immediately after successful API call
 * - FAILED items: Retain for 7 days then delete (allows manual retry)
 * - PENDING items: Keep indefinitely (will be retried by ModuleSyncWorker)
 *
 * **Threshold Monitoring**:
 * - Normal: <100 items (SC-017 target)
 * - Warning: 100-500 items (logged to Crashlytics)
 * - Critical: >500 items (triggers CrashlyticsLogger.logOutboxAccumulation)
 *
 * **Usage**:
 * ```kotlin
 * // In OutboxCleanupWorker
 * val outboxManager = OutboxManager(outboxDao)
 * outboxManager.cleanupOutbox()
 * ```
 *
 * @since 2025-10-17
 * @see OutboxCleanupWorker for scheduled execution
 * @see ModuleSyncWorker for sync logic
 */
class OutboxManager @Inject constructor(
    private val outboxDao: OutboxDao
) {

    /**
     * Clean up outbox items according to retention policy (T066).
     *
     * **Cleanup Steps**:
     * 1. Delete all SYNCED items (successfully processed)
     * 2. Delete FAILED items older than 7 days (retention policy)
     * 3. Log warning if queue size exceeds 500 items (critical threshold)
     *
     * **Thread Safety**: Safe to call from background worker.
     *
     * **Performance**: Uses bulk delete queries for efficiency.
     *
     * **Side Effects**:
     * - Database modifications (delete operations)
     * - Crashlytics logging if queue size > 500
     *
     * **Return**: No return value (fire-and-forget cleanup)
     */
    suspend fun cleanupOutbox() {
        // Step 1: Delete successfully synced items (SC-009)
        // These items have been successfully processed by the server and no longer needed
        outboxDao.deleteByStatus("SYNCED")

        // Step 2: Delete FAILED items older than 7 days (retention policy)
        // Allows user to manually retry within 7 days, then cleanup
        val sevenDaysAgo = System.currentTimeMillis() - 7 * 24 * 60 * 60 * 1000
        outboxDao.deleteFailedOlderThan(sevenDaysAgo)

        // Step 3: Monitor queue size and log if threshold exceeded (SC-017)
        val queueSize = outboxDao.getCount()
        if (queueSize > 500) {
            // Critical threshold exceeded - log to Crashlytics
            CrashlyticsLogger.logOutboxAccumulation(queueSize)
        } else if (queueSize > 100) {
            // Warning threshold exceeded - log locally for debugging
            android.util.Log.w(TAG, "Outbox queue size ($queueSize) exceeds healthy threshold (100)")
        }
    }

    /**
     * Get current outbox queue size.
     *
     * Useful for displaying pending changes count in UI.
     *
     * @return Number of items currently in outbox (all statuses)
     */
    suspend fun getQueueSize(): Int {
        return outboxDao.getCount()
    }

    /**
     * Get count of pending (not yet synced) items.
     *
     * @return Number of items with status=PENDING
     */
    suspend fun getPendingCount(): Int {
        return outboxDao.getCountByStatus("PENDING")
    }

    /**
     * Get count of failed (retry exhausted) items.
     *
     * @return Number of items with status=FAILED
     */
    suspend fun getFailedCount(): Int {
        return outboxDao.getCountByStatus("FAILED")
    }

    companion object {
        private const val TAG = "OutboxManager"
    }
}
