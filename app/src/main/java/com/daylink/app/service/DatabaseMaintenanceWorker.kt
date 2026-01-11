package com.daylink.app.service

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.daylink.app.data.AppDatabase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * DatabaseMaintenanceWorker - Monthly database vacuum and optimization
 *
 * Features:
 * - Executes VACUUM to reclaim space and defragment
 * - Runs ANALYZE to update query planner statistics
 * - Scheduled monthly with WorkManager
 * - Battery and WiFi constraints for efficiency
 *
 * Part of Feature 020: Phase 9 - T131 (Database Vacuum)
 *
 * Performance Benefits:
 * - Reduced database file size
 * - Improved query performance
 * - Better cache locality
 */
@HiltWorker
class DatabaseMaintenanceWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val database: AppDatabase
) : CoroutineWorker(context, params) {

    companion object {
        private const val TAG = "DatabaseMaintenance"
        const val WORK_NAME = "DatabaseMaintenance"

        /**
         * Schedule monthly database maintenance
         *
         * Constraints:
         * - Battery not low (vacuum can be intensive)
         * - WiFi preferred (no constraint, but ideal)
         * - Device idle (if API 23+)
         */
        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .setRequiresDeviceIdle(true) // Run when device idle (API 23+)
                .build()

            val maintenanceRequest = PeriodicWorkRequestBuilder<DatabaseMaintenanceWorker>(
                repeatInterval = 30, // 30 days
                repeatIntervalTimeUnit = TimeUnit.DAYS
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkRequest.MIN_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS
                )
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                maintenanceRequest
            )

            Log.i(TAG, "Database maintenance scheduled (monthly)")
        }

        /**
         * Trigger immediate maintenance (for testing or manual trigger)
         */
        fun triggerNow(context: Context) {
            val immediateRequest = OneTimeWorkRequestBuilder<DatabaseMaintenanceWorker>()
                .build()

            WorkManager.getInstance(context).enqueue(immediateRequest)

            Log.i(TAG, "Immediate database maintenance triggered")
        }
    }

    override suspend fun doWork(): Result {
        return try {
            Log.i(TAG, "Starting database maintenance...")

            val startTime = System.currentTimeMillis()

            // Step 1: Get database size before vacuum
            val sizeBeforeBytes = getDatabaseSize()
            val sizeBeforeMB = sizeBeforeBytes / (1024.0 * 1024.0)

            Log.i(TAG, "Database size before: %.2f MB".format(sizeBeforeMB))

            // Step 2: Execute VACUUM
            // Note: VACUUM reclaims space and defragments the database
            // Cannot be run in a transaction
            database.openHelper.writableDatabase.execSQL("VACUUM")

            Log.i(TAG, "VACUUM completed")

            // Step 3: Execute ANALYZE
            // Updates statistics for query optimizer
            database.openHelper.writableDatabase.execSQL("ANALYZE")

            Log.i(TAG, "ANALYZE completed")

            // Step 4: Get database size after vacuum
            val sizeAfterBytes = getDatabaseSize()
            val sizeAfterMB = sizeAfterBytes / (1024.0 * 1024.0)
            val savedMB = sizeBeforeMB - sizeAfterMB

            Log.i(TAG, "Database size after: %.2f MB (saved: %.2f MB)".format(sizeAfterMB, savedMB))

            val duration = System.currentTimeMillis() - startTime

            Log.i(TAG, "Database maintenance completed in ${duration}ms")

            // Output data for WorkInfo observers
            val outputData = workDataOf(
                "size_before_mb" to sizeBeforeMB,
                "size_after_mb" to sizeAfterMB,
                "saved_mb" to savedMB,
                "duration_ms" to duration
            )

            return Result.success(outputData)
        } catch (e: Exception) {
            Log.e(TAG, "Database maintenance failed", e)

            // Retry if first attempt
            return if (runAttemptCount < 2) {
                Result.retry()
            } else {
                Result.failure(workDataOf("error" to e.message))
            }
        }
    }

    /**
     * Get current database file size in bytes
     */
    private fun getDatabaseSize(): Long {
        val dbFile = applicationContext.getDatabasePath("voice_assistant.db")
        return if (dbFile.exists()) dbFile.length() else 0L
    }
}
