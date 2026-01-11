package com.daylink.app.util

import android.content.Context
import androidx.work.*
import com.daylink.app.service.sync.ModuleSyncWorker
import java.util.concurrent.TimeUnit

/**
 * WorkManagerConfig - Configuration for background sync workers
 *
 * Responsibilities:
 * - Configure PeriodicWorkRequest for ModuleSyncWorker
 * - Set sync interval (15 minutes per FR-046)
 * - Define network constraints (CONNECTED required)
 * - Provide manual sync trigger function
 *
 * Usage in Application.onCreate():
 * ```kotlin
 * WorkManagerConfig.setupPeriodicSync(applicationContext)
 * ```
 *
 * Manual sync trigger:
 * ```kotlin
 * WorkManagerConfig.triggerManualSync(context)
 * ```
 */
object WorkManagerConfig {

    /**
     * Sync interval in minutes (FR-046: 15 minutes)
     */
    private const val SYNC_INTERVAL_MINUTES = 15L

    /**
     * Setup periodic background sync
     *
     * Called from Application.onCreate()
     * Schedules ModuleSyncWorker to run every 15 minutes
     */
    fun setupPeriodicSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED) // Only sync when connected
            .setRequiresBatteryNotLow(true) // Optional: preserve battery
            .build()

        val periodicSyncRequest = PeriodicWorkRequestBuilder<ModuleSyncWorker>(
            repeatInterval = SYNC_INTERVAL_MINUTES,
            repeatIntervalTimeUnit = TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                java.time.Duration.ofMinutes(1)
            )
            .addTag(ModuleSyncWorker.WORK_NAME)
            .build()

        // Enqueue unique periodic work (replaces existing if already scheduled)
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            ModuleSyncWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP, // Keep existing schedule
            periodicSyncRequest
        )
    }

    /**
     * Trigger manual sync immediately
     *
     * Used for:
     * - Pull-to-refresh in list screens (T150)
     * - User-initiated sync from settings
     * - Network reconnection events
     */
    fun triggerManualSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val manualSyncRequest = OneTimeWorkRequestBuilder<ModuleSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                java.time.Duration.ofSeconds(30)
            )
            .addTag("manual_sync")
            .build()

        // Enqueue unique one-time work (replaces existing manual sync if pending)
        WorkManager.getInstance(context).enqueueUniqueWork(
            "manual_sync",
            ExistingWorkPolicy.REPLACE, // Replace pending manual sync
            manualSyncRequest
        )
    }

    /**
     * Cancel all sync work
     *
     * Used when user logs out or disables background sync
     */
    fun cancelAllSync(context: Context) {
        WorkManager.getInstance(context).cancelAllWorkByTag(ModuleSyncWorker.WORK_NAME)
        WorkManager.getInstance(context).cancelUniqueWork("manual_sync")
    }

    /**
     * Check if periodic sync is scheduled
     */
    fun isSyncScheduled(context: Context): Boolean {
        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosByTag(ModuleSyncWorker.WORK_NAME)
            .get()
        return workInfos.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }
    }

    /**
     * Get pending outbox items count (for UI badge)
     *
     * Note: This should be called from a repository/ViewModel, not directly
     * Returns number of items waiting to sync
     */
    suspend fun getPendingSyncCount(context: Context): Int {
        // This will be implemented when we integrate with OutboxDao
        // For now, return 0
        return 0
    }
}
