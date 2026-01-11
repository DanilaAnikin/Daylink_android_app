// workers/OfflineMessageWorker.kt
package com.daylink.app.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.daylink.app.domain.chat.RetryOfflineMessagesUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import timber.log.Timber

/**
 * Worker for retrying offline messages periodically
 *
 * Processes outbox queue and attempts to send pending messages.
 * Scheduled to run periodically (every 15 minutes) and when network is restored.
 *
 * ## Feature 096: Android Chat Frontend - Phase 5 (T062)
 * User Story 3: Connection Status and Offline Support
 *
 * ## Responsibilities
 * - Process outbox queue via RetryOfflineMessagesUseCase
 * - Retry messages with exponential backoff
 * - Report success/failure statistics
 * - Work only when network is available (constraint)
 *
 * ## Scheduling
 * - Periodic: Every 15 minutes
 * - Constraint: Requires network connectivity
 * - Backoff: Linear, 30 seconds retry delay on failure
 *
 * ## WorkManager Configuration
 * ```kotlin
 * val constraints = Constraints.Builder()
 *     .setRequiredNetworkType(NetworkType.CONNECTED)
 *     .build()
 *
 * val workRequest = PeriodicWorkRequestBuilder<OfflineMessageWorker>(
 *     repeatInterval = 15,
 *     repeatIntervalTimeUnit = TimeUnit.MINUTES
 * )
 *     .setConstraints(constraints)
 *     .setBackoffCriteria(
 *         BackoffPolicy.LINEAR,
 *         30,
 *         TimeUnit.SECONDS
 *     )
 *     .build()
 *
 * WorkManager.getInstance(context)
 *     .enqueueUniquePeriodicWork(
 *         "offline_message_retry",
 *         ExistingPeriodicWorkPolicy.KEEP,
 *         workRequest
 *     )
 * ```
 *
 * ## Usage
 * Worker is automatically scheduled by WorkManager.
 * Can also be manually triggered:
 * ```kotlin
 * val oneTimeWork = OneTimeWorkRequestBuilder<OfflineMessageWorker>()
 *     .setConstraints(constraints)
 *     .build()
 *
 * WorkManager.getInstance(context).enqueue(oneTimeWork)
 * ```
 *
 * @see RetryOfflineMessagesUseCase
 * @see OfflineQueueRepository
 */
@HiltWorker
class OfflineMessageWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val retryOfflineMessagesUseCase: RetryOfflineMessagesUseCase
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val WORK_NAME = "offline_message_retry"
        const val TAG = "OfflineMessageWorker"
    }

    /**
     * Execute worker
     *
     * Processes outbox queue and retries pending messages.
     *
     * @return Result.success() if all messages processed successfully,
     *         Result.retry() if some messages failed and should be retried,
     *         Result.failure() on catastrophic error
     */
    override suspend fun doWork(): Result {
        Timber.d("OfflineMessageWorker: Starting offline message retry")

        return try {
            // Retry all messages ready for retry
            val results = retryOfflineMessagesUseCase()

            // Calculate statistics
            val successCount = results.count { it.value is RetryOfflineMessagesUseCase.RetryResult.Success }
            val scheduledCount = results.count { it.value is RetryOfflineMessagesUseCase.RetryResult.RetryScheduled }
            val failedCount = results.count { it.value is RetryOfflineMessagesUseCase.RetryResult.PermanentFailure }

            Timber.d("OfflineMessageWorker: Retry complete - $successCount succeeded, $scheduledCount scheduled, $failedCount failed")

            // If any messages were scheduled for retry, consider this a success
            // (they'll be retried on next worker run)
            if (successCount > 0 || scheduledCount > 0) {
                Result.success()
            } else if (failedCount > 0) {
                // All messages permanently failed
                Timber.w("OfflineMessageWorker: All messages permanently failed")
                Result.success() // Don't retry the worker itself
            } else {
                // No messages to process
                Timber.d("OfflineMessageWorker: No messages to process")
                Result.success()
            }
        } catch (e: Exception) {
            Timber.e(e, "OfflineMessageWorker: Failed to retry messages")

            // Retry the worker itself
            if (runAttemptCount < 3) {
                Timber.d("OfflineMessageWorker: Scheduling worker retry (attempt ${runAttemptCount + 1})")
                Result.retry()
            } else {
                Timber.e("OfflineMessageWorker: Max worker retries exceeded")
                Result.failure()
            }
        }
    }
}
