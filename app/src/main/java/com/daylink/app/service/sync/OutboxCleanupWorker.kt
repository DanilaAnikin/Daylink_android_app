package com.daylink.app.service.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * OutboxCleanupWorker.kt - Background worker for daily outbox cleanup
 *
 * Part of Phase 10: Polish & Cross-Cutting Concerns (Feature 018-fix-android-app).
 * Runs daily to clean up old/synced outbox items and monitor queue health.
 *
 * **Component Type**: Background Worker - WorkManager PeriodicWork
 * **Dependencies**: OutboxManager (via Hilt injection)
 *
 * **Schedule**: Daily (every 24 hours)
 * **Constraints**: None (runs regardless of network/battery)
 * **Retry Policy**: No retry on failure (next run will clean up)
 *
 * **What It Does** (T066):
 * 1. Deletes successfully synced outbox items (status=SYNCED)
 * 2. Deletes FAILED items older than 7 days
 * 3. Logs warning if queue size > 500 items (critical threshold)
 *
 * **Scheduling**:
 * ```kotlin
 * // In Application.onCreate()
 * OutboxCleanupWorker.schedule(context)
 * ```
 *
 * **Manual Trigger** (for testing):
 * ```kotlin
 * val request = OneTimeWorkRequestBuilder<OutboxCleanupWorker>().build()
 * WorkManager.getInstance(context).enqueue(request)
 * ```
 *
 * @since 2025-10-17
 * @see OutboxManager for cleanup logic
 * @see ModuleSyncWorker for sync logic
 */
@HiltWorker
class OutboxCleanupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val outboxManager: OutboxManager
) : CoroutineWorker(context, params) {

    /**
     * Execute outbox cleanup (T066).
     *
     * **Execution Flow**:
     * 1. Call outboxManager.cleanupOutbox()
     * 2. Return Result.success() on completion
     * 3. Return Result.failure() on exception (logged by WorkManager)
     *
     * **Performance**: Typically completes in <1 second
     *
     * **Error Handling**: Failures are logged but don't affect user experience
     * (next daily run will retry cleanup)
     *
     * @return Result.success() on successful cleanup, Result.failure() on exception
     */
    override suspend fun doWork(): Result {
        return try {
            android.util.Log.d(TAG, "Starting daily outbox cleanup")

            // Perform cleanup (T066)
            outboxManager.cleanupOutbox()

            android.util.Log.d(TAG, "Outbox cleanup completed successfully")
            return Result.success()
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Outbox cleanup failed", e)
            // Return failure (WorkManager will log this, but won't retry)
            return Result.failure()
        }
    }

    companion object {
        private const val TAG = "OutboxCleanupWorker"
        private const val WORK_NAME = "outbox_cleanup"

        /**
         * Schedule daily outbox cleanup (T066).
         *
         * Called once during application initialization. Uses ExistingPeriodicWorkPolicy.KEEP
         * to avoid rescheduling if already scheduled.
         *
         * **Schedule**: Every 24 hours
         * **Constraints**: None (runs in all conditions)
         * **Policy**: KEEP (don't replace existing schedule)
         *
         * @param context Application context
         */
        fun schedule(context: Context) {
            val cleanupRequest = PeriodicWorkRequestBuilder<OutboxCleanupWorker>(
                repeatInterval = 1,
                repeatIntervalTimeUnit = TimeUnit.DAYS
            )
                .addTag(TAG)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                cleanupRequest
            )

            android.util.Log.d(TAG, "Daily outbox cleanup scheduled")
        }

        /**
         * Cancel scheduled cleanup (for testing/debugging).
         *
         * @param context Application context
         */
        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            android.util.Log.d(TAG, "Daily outbox cleanup cancelled")
        }
    }
}
