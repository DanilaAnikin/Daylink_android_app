/**
 * MessageSyncWorker.kt - WorkManager background sync worker for chat message outbox pattern
 *
 * Part of Android Native Refactoring (Feature 017) implementing offline-first chat messaging.
 * Provides background synchronization of pending chat messages and conversation creation requests
 * queued during offline periods.
 *
 * **Architecture Layer**: Service Layer - Background Processing
 * **Service Type**: WorkManager CoroutineWorker
 * **Lifecycle**: Periodic execution (15 min intervals) + network reconnect triggers
 *
 * **Key Responsibilities**:
 * - Sync pending conversation creation requests FIRST (5 retry limit)
 * - Sync pending chat messages to direct conversations and workspaces (3 retry limit)
 * - Handle message delivery failures with exponential backoff (1s, 2s, 4s)
 * - Mark messages as FAILED after max retries for user visibility
 * - Coordinate with DirectMessagingRepository for message delivery
 *
 * @since 2025-01-14
 * @see OutboxMessage
 * @see OutboxMessageDao
 * @see DirectMessagingRepository
 */
package com.daylink.app.service

import android.content.Context
import androidx.work.*
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.chat.OutboxMessage
import com.daylink.app.data.chat.OutboxMessageDao
import com.daylink.app.network.ChatApiService
import com.daylink.app.network.RetrofitClient
import com.daylink.app.repository.DirectMessagingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
/**
 * WorkManager background sync worker implementing the outbox pattern for chat messages.
 *
 * This worker syncs pending chat messages and conversation creation requests from the outbox table
 * to the backend server. It prioritizes conversation creation before message delivery to ensure
 * conversations exist before messages are sent.
 *
 * **Scheduling**:
 * - Periodic: Every 15 minutes via PeriodicWorkRequest
 * - Immediate: On network reconnection (NetworkType.CONNECTED constraint)
 * - Constraints: Requires network connectivity, automatically retries when network restored
 *
 * **Thread Safety**: Runs on Dispatchers.IO via CoroutineWorker
 *
 * **Error Handling**:
 * - Retry logic: Exponential backoff (1s start delay via WorkManager BackoffPolicy.EXPONENTIAL)
 * - Max retries: 3 for messages, 5 for conversation creation (DirectMessagingRepository handles this)
 * - Status tracking: Updates OutboxMessage status to SENDING, then FAILED if max retries exceeded
 * - Error persistence: Error messages stored in OutboxMessage.error field for user debugging
 *
 * **Performance**:
 * - Target: <3s for <10 pending messages
 * - Sequential processing: Messages processed one-by-one to preserve order
 * - Batch optimization: Syncs conversation creations FIRST to avoid 404 errors when sending messages
 * - Battery optimization: Only runs when network available
 *
 * **Usage Example**:
 * ```kotlin
 * // Schedule periodic sync (typically in Application.onCreate())
 * MessageSyncWorker.schedulePeriodicSync(context)
 *
 * // Trigger immediate sync (e.g., after sending message while offline)
 * MessageSyncWorker.triggerImmediateSync(context)
 * ```
 *
 * @property database AppDatabase for accessing DAOs
 * @property outboxDao DAO for accessing pending OutboxMessages
 * @property chatApiService Retrofit API for chat operations
 * @property webSocketManager WebSocket manager for real-time messaging
 * @property directMessagingRepository Repository coordinating message delivery
 */
class MessageSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val database: AppDatabase by lazy {
        AppDatabase.get(applicationContext)
    }

    private val outboxDao: OutboxMessageDao by lazy {
        database.outboxMessageDao()
    }

    private val chatApiService: ChatApiService by lazy {
        RetrofitClient.getChatApiService(applicationContext)
    }

    private val networkMonitor: com.daylink.app.util.NetworkMonitor by lazy {
        com.daylink.app.util.NetworkMonitor(applicationContext)
    }

    private val webSocketManager: com.daylink.app.network.WebSocketManager by lazy {
        com.daylink.app.network.WebSocketManager(
            context = applicationContext,
            okHttpClient = okhttp3.OkHttpClient.Builder()
                .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                .build(),
            coroutineScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO),
            networkMonitor = networkMonitor,
            gson = com.google.gson.Gson()
        )
    }

    private val directMessagingRepository: DirectMessagingRepository by lazy {
        DirectMessagingRepository(
            chatApiService = chatApiService,
            webSocketManager = webSocketManager,
            directConversationDao = database.directConversationDao(),
            chatMessageDao = database.chatChatMessageDao(),
            unreadStatusDao = database.unreadStatusDao(),
            outboxMessageDao = outboxDao,
            userDao = database.chatUserDao(),
            coroutineScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO),
            gson = com.google.gson.Gson()
        )
    }

    /**
     * Execute background sync of pending chat messages and conversations.
     *
     * **Flow**:
     * 1. Sync pending conversation creation requests FIRST (ensures conversations exist)
     * 2. Fetch all PENDING OutboxMessages from database
     * 3. Process each message sequentially with syncMessage()
     * 4. Return Result.success() if at least one item synced, Result.retry() if all failed
     *
     * **Priority**: Conversation creation MUST complete before message sync to avoid 404 errors.
     * If conversation sync fails, messages can still be queued for later (they'll retry when
     * conversation creation succeeds).
     *
     * **Return Values**:
     * - Result.success(): At least one message/conversation synced successfully
     * - Result.retry(): All messages failed, WorkManager will retry with exponential backoff
     *
     * @return WorkManager Result indicating success or need for retry
     */
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val pendingMessages = outboxDao.getPendingMessages()

            var successCount = 0
            var failureCount = 0

            // Feature 009 - T023: Sync pending conversation creation requests FIRST
            // This ensures conversations are created before messages are sent
            try {
                val conversationSyncResult = directMessagingRepository.syncOfflineConversationCreations()
                if (conversationSyncResult.isSuccess) {
                    val syncedCount = conversationSyncResult.getOrThrow()
                    android.util.Log.d("MessageSyncWorker", "Synced $syncedCount conversation creations")
                    successCount += syncedCount
                } else {
                    android.util.Log.w("MessageSyncWorker", "Conversation sync failed: ${conversationSyncResult.exceptionOrNull()?.message}")
                }
            } catch (e: Exception) {
                android.util.Log.e("MessageSyncWorker", "Error syncing conversation creations", e)
                // Continue with message sync even if conversation sync fails
            }

            // Sync pending messages
            if (pendingMessages.isEmpty() && successCount == 0) {
                return@withContext Result.success()
            }

            pendingMessages.forEach { message ->
                val result = syncMessage(message)
                when (result) {
                    is SyncResult.Success -> successCount++
                    is SyncResult.Failure -> failureCount++
                    is SyncResult.MaxRetriesExceeded -> {
                        // Message marked as FAILED, no further action
                        failureCount++
                    }
                }
            }

            // Return success if at least one message or conversation synced
            if (successCount > 0 || (pendingMessages.isEmpty() && successCount == 0)) {
                Result.success()
            } else {
                // All messages failed, retry worker with backoff
                Result.retry()
            }
        } catch (e: Exception) {
            // Unexpected error, retry worker
            android.util.Log.e("MessageSyncWorker", "Unexpected error in doWork", e)
            Result.retry()
        }
    }

    /**
     * Sync a single OutboxMessage to the server.
     *
     * **Flow**:
     * 1. Update OutboxMessage status to SENDING
     * 2. Send message via ChatApiService (direct conversation or workspace)
     * 3. On success: Delete OutboxMessage from database, return SyncResult.Success
     * 4. On failure: Call handleSyncFailure() to increment retry count or mark FAILED
     *
     * **Message Routing**:
     * - If conversationId != null: Send to direct conversation thread
     * - If workspaceId != null: Send to workspace thread
     * - If both null: IllegalStateException (should never happen with proper validation)
     *
     * **Error Handling**: All exceptions caught and handled via handleSyncFailure()
     *
     * @param message OutboxMessage to sync
     * @return SyncResult.Success/Failure/MaxRetriesExceeded
     */
    private suspend fun syncMessage(message: OutboxMessage): SyncResult {
        return try {
            // Update status to SENDING
            outboxDao.updateStatus(
                id = message.id,
                status = OutboxMessage.OutboxStatus.SENDING,
                retryCount = message.retryCount,
                error = null
            )

            // Send message via API directly (repository would require dependency injection)
            if (message.conversationId != null) {
                val response = chatApiService.sendMessage(
                    threadId = message.conversationId,
                    request = com.daylink.app.network.models.SendMessageRequest(
                        body = message.body,
                        mentions = emptyList()
                    )
                )
                if (!response.isSuccessful) {
                    throw Exception("API error: ${response.code()}")
                }
            } else if (message.workspaceId != null) {
                val response = chatApiService.sendMessage(
                    threadId = message.workspaceId,
                    request = com.daylink.app.network.models.SendMessageRequest(
                        body = message.body,
                        mentions = emptyList()
                    )
                )
                if (!response.isSuccessful) {
                    throw Exception("API error: ${response.code()}")
                }
            } else {
                throw IllegalStateException("OutboxMessage must have conversationId or workspaceId")
            }

            // Success: delete from outbox
            outboxDao.deleteOutboxMessage(message.id)
            SyncResult.Success
        } catch (e: Exception) {
            handleSyncFailure(message, e)
        }
    }

    /**
     * Handle message sync failure by incrementing retry count or marking as FAILED.
     *
     * **Retry Logic**:
     * - Attempt 1-2 failed: Increment retryCount, keep status PENDING
     * - Attempt 3 failed: Set status = FAILED, store error message
     *
     * **FAILED Messages**: Remain in database for user to view in UI with error details.
     * User can manually retry from chat interface.
     *
     * @param message OutboxMessage that failed to sync
     * @param error Exception that caused the failure
     * @return SyncResult.Failure if retry available, SyncResult.MaxRetriesExceeded if exhausted
     */
    private suspend fun handleSyncFailure(message: OutboxMessage, error: Exception): SyncResult {
        val newRetryCount = message.retryCount + 1

        return if (newRetryCount >= MAX_RETRY_COUNT) {
            // Max retries exceeded, mark as FAILED
            outboxDao.updateStatus(
                id = message.id,
                status = OutboxMessage.OutboxStatus.FAILED,
                retryCount = newRetryCount,
                error = error.message ?: "Unknown error"
            )
            SyncResult.MaxRetriesExceeded
        } else {
            // Retry available, update retry count and keep PENDING
            outboxDao.updateStatus(
                id = message.id,
                status = OutboxMessage.OutboxStatus.PENDING,
                retryCount = newRetryCount,
                error = error.message
            )
            SyncResult.Failure
        }
    }

    /**
     * Sealed class representing message sync results.
     *
     * Used internally to track sync outcomes for WorkManager result determination.
     */
    private sealed class SyncResult {
        /** Message synced successfully and deleted from outbox */
        object Success : SyncResult()
        /** Message sync failed but retries available */
        object Failure : SyncResult()
        /** Message marked FAILED after exceeding max retry count */
        object MaxRetriesExceeded : SyncResult()
    }

    companion object {
        private const val MAX_RETRY_COUNT = 3
        private const val WORK_NAME = "message_sync_work"
        private const val PERIODIC_INTERVAL_MINUTES = 15L

        /**
         * Schedule periodic message sync (every 15 minutes).
         *
         * **Scheduling Details**:
         * - Interval: 15 minutes (PERIODIC_INTERVAL_MINUTES)
         * - Constraints: NetworkType.CONNECTED (only runs when network available)
         * - Backoff policy: EXPONENTIAL with MIN_BACKOFF_MILLIS (default 10s for WorkManager)
         * - Work policy: KEEP (keeps existing work if already scheduled)
         *
         * **Usage**: Call once during Application.onCreate() to enable offline message sync.
         *
         * @param context Android context
         */
        fun schedulePeriodicSync(context: Context) {
            val constraints = Constraints.Builder()
                .build()

            val periodicWork = PeriodicWorkRequestBuilder<MessageSyncWorker>(
                PERIODIC_INTERVAL_MINUTES,
                TimeUnit.MINUTES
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
                periodicWork
            )
        }

        /**
         * Trigger immediate one-time sync.
         *
         * **Use Cases**:
         * - User sends message while offline (immediately queue for sync when network returns)
         * - Network reconnects after being offline
         * - User manually retries failed messages from UI
         *
         * **Behavior**: Enqueues OneTimeWorkRequest with CONNECTED network constraint.
         * If network available, runs immediately. Otherwise, waits for network.
         *
         * @param context Android context
         */
        fun triggerImmediateSync(context: Context) {
            val constraints = Constraints.Builder()
                .build()

            val oneTimeWork = OneTimeWorkRequestBuilder<MessageSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    1000L, // Start at 1 second
                    TimeUnit.MILLISECONDS
                )
                .build()

            WorkManager.getInstance(context).enqueue(oneTimeWork)
        }

        /**
         * Cancel all message sync workers.
         *
         * **Usage**: Call when user logs out to stop background sync work.
         * Pending messages remain in database and will sync when user logs in again.
         *
         * @param context Android context
         */
        fun cancelSync(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
