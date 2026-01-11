package com.daylink.app.domain.models

/**
 * Represents the progress state of an incremental notification sync operation.
 * Used with Flow to emit progress updates as batches are synced.
 */
sealed class SyncProgress {
    /**
     * Indicates sync progress with batch information.
     * @param syncedCount Number of notifications synced so far
     * @param totalCount Total notifications to sync (null if unknown)
     * @param batchNumber Current batch number (1-indexed)
     * @param isComplete Whether this is the final batch
     */
    data class Progress(
        val syncedCount: Int,
        val totalCount: Int?,
        val batchNumber: Int,
        val isComplete: Boolean = false
    ) : SyncProgress() {
        val progressPercentage: Float?
            get() = totalCount?.let { total ->
                if (total > 0) (syncedCount.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                else null
            }
    }

    /**
     * Indicates sync completed successfully.
     * @param totalSynced Total number of notifications synced
     * @param durationMs Time taken for the sync operation in milliseconds
     */
    data class Complete(
        val totalSynced: Int,
        val durationMs: Long
    ) : SyncProgress()

    /**
     * Indicates sync failed with an error.
     * @param error The exception that caused the failure
     * @param syncedBeforeError Number of notifications synced before the error occurred
     * @param canRetry Whether the sync can be retried
     */
    data class Error(
        val error: Throwable,
        val syncedBeforeError: Int,
        val canRetry: Boolean = true
    ) : SyncProgress()
}
