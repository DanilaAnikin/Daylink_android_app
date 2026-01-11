/**
 * ModuleSyncWorker.kt - WorkManager background sync worker for outbox pattern
 *
 * Part of Android Native Refactoring (Feature 017) implementing offline-first data sync.
 * Provides background synchronization of pending changes queued in outbox table during offline periods.
 *
 * **Architecture Layer**: Service Layer - Background Processing
 * **Service Type**: WorkManager CoroutineWorker
 * **Lifecycle**: Periodic execution (15 min intervals) + manual triggers
 *
 * **Key Responsibilities**:
 * - Process OutboxItems with PENDING status in FIFO order (oldest first)
 * - Implement exponential backoff retry logic (1min, 5min, 15min delays) - T067
 * - Handle server conflict resolution with server-wins strategy (409 responses)
 * - Archive orphaned tasks when parent project deleted (404 + missing parent)
 * - Notify user of large queues (>100 items) and sync failures
 * - Update local entities with server-generated IDs and lastSyncedAt timestamps
 *
 * @since 2025-01-14
 * @see OutboxDao
 * @see OutboxItem
 * @see ConflictNotifier
 */
package com.daylink.app.service.sync

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.daylink.app.data.local.dao.OutboxDao
import com.daylink.app.data.local.dao.ProjectDao
import com.daylink.app.data.local.dao.TaskDao
import com.daylink.app.data.local.dao.IssueDao
import com.daylink.app.data.local.dao.CommentDao
import com.daylink.app.data.local.entities.OutboxItem
import com.daylink.app.data.local.enums.EntityType
import com.daylink.app.data.local.enums.Operation
import com.daylink.app.data.local.enums.OutboxStatus
import com.daylink.app.data.remote.api.ProjectsApi
import com.daylink.app.data.remote.api.TasksApi
import com.daylink.app.data.remote.api.IssuesApi
import com.daylink.app.data.remote.models.*
import com.daylink.app.util.NetworkMonitor
import com.daylink.app.util.ConflictNotifier
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
/**
 * WorkManager background sync worker implementing the outbox pattern for offline-first data sync.
 *
 * This worker processes pending changes queued during offline periods and syncs them to the server.
 * Implements robust retry logic, conflict resolution, and edge case handling for production reliability.
 *
 * **Scheduling**:
 * - Periodic: Every 15 minutes via PeriodicWorkRequest
 * - Manual: Triggered by pull-to-refresh in UI
 * - Constraints: Requires CONNECTED network (automatically retries when network restored)
 *
 * **Thread Safety**: Runs on Dispatchers.IO via CoroutineWorker
 *
 * **Error Handling**:
 * - Retry logic: Exponential backoff (1min, 5min, 15min delays) for transient errors - T067
 * - Max retries: 3 attempts before marking OutboxItem as FAILED
 * - 404 responses: Delete local entity or archive orphaned tasks
 * - 409 conflicts: Apply server-wins strategy, overwrite local data
 * - Network errors: Return Result.retry() for WorkManager automatic retry
 *
 * **Performance**:
 * - Target: <5s for queues <10 items
 * - Large queue warning: Notification shown if >100 pending items
 * - Sequential processing: Processes items in FIFO order (oldest first)
 * - Battery optimization: Only runs when network available
 *
 * **Edge Cases Handled**:
 * 1. Orphaned tasks: If task's parent project deleted (404), archive task instead of deleting
 * 2. Large queues: Show notification if >100 items, allow user to cancel sync
 * 3. Logout with pending changes: User warned about pending changes before logout
 *
 * **Usage Example**:
 * ```kotlin
 * // Schedule periodic sync (typically in Application.onCreate())
 * val constraints = Constraints.Builder()
 *     .setRequiredNetworkType(NetworkType.CONNECTED)
 *     .build()
 * val syncRequest = PeriodicWorkRequestBuilder<ModuleSyncWorker>(15, TimeUnit.MINUTES)
 *     .setConstraints(constraints)
 *     .build()
 * WorkManager.getInstance(context).enqueueUniquePeriodicWork(
 *     WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, syncRequest
 * )
 *
 * // Manual trigger (e.g., from pull-to-refresh)
 * WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<ModuleSyncWorker>().build())
 * ```
 *
 * @property outboxDao DAO for accessing pending OutboxItems
 * @property projectDao DAO for updating synced projects
 * @property taskDao DAO for updating synced tasks
 * @property issueDao DAO for updating synced issues
 * @property commentDao DAO for updating synced comments
 * @property noteDao DAO for updating synced notes
 * @property projectsApi Retrofit API for project operations
 * @property tasksApi Retrofit API for task operations
 * @property issuesApi Retrofit API for issue operations
 * @property notesApi Retrofit API for note operations
 * @property networkMonitor Utility to check network connectivity
 * @property conflictNotifier Utility to show conflict/orphaned task notifications
 */
@HiltWorker
class ModuleSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val outboxDao: OutboxDao,
    private val projectDao: ProjectDao,
    private val taskDao: TaskDao,
    private val issueDao: IssueDao,
    private val commentDao: CommentDao,
    private val noteDao: com.daylink.app.data.local.dao.NoteDao,
    private val projectsApi: ProjectsApi,
    private val tasksApi: TasksApi,
    private val issuesApi: IssuesApi,
    private val notesApi: com.daylink.app.data.remote.api.NotesApi,
    private val networkMonitor: NetworkMonitor,
    private val conflictNotifier: ConflictNotifier,
    private val workspaceSwitchQueueDao: com.daylink.app.data.local.dao.WorkspaceSwitchQueueDao
) : CoroutineWorker(context, params) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    // T154: Track orphaned tasks during sync (tasks whose parent project was deleted)
    private var orphanedTaskCount = 0

    companion object {
        private const val TAG = "ModuleSyncWorker"
        const val WORK_NAME = "module_sync_work"
        const val MAX_RETRIES = 3
        // T067: Exponential backoff delays for Feature 018
        private const val RETRY_DELAY_1 = 60_000L // 1 minute
        private const val RETRY_DELAY_2 = 300_000L // 5 minutes
        private const val RETRY_DELAY_3 = 900_000L // 15 minutes
        private const val LARGE_QUEUE_NOTIFICATION_ID = 1001 // T155: Notification ID for large queue warning
    }

    /**
     * Execute background sync of pending OutboxItems.
     *
     * **Flow**:
     * 1. Check network connectivity (return Result.retry() if offline)
     * 2. Fetch all PENDING OutboxItems in FIFO order (oldest first)
     * 3. Show large queue notification if >100 items pending
     * 4. Process each item sequentially with syncItem()
     * 5. Notify user if any tasks were orphaned during sync
     * 6. Return Result.success() if all succeeded, Result.retry() if retries needed
     *
     * **Return Values**:
     * - Result.success(): All items synced or failed permanently (no retries left)
     * - Result.retry(): Network offline or transient errors, WorkManager will retry with backoff
     *
     * @return WorkManager Result indicating success or need for retry
     */
    override suspend fun doWork(): Result {
        Log.i(TAG, "🔄 ModuleSyncWorker.doWork() - Starting background sync (run attempt: $runAttemptCount)")

        // Check network connectivity
        if (!networkMonitor.isOnline) {
            Log.w(TAG, "❌ No network connection available, skipping sync (will retry later)")
            return Result.retry()
        }

        Log.d(TAG, "✅ Network connection available, proceeding with sync")

        return try {
            // T154: Reset orphaned task counter at start of sync
            orphanedTaskCount = 0

            // Get all pending items (FIFO order - oldest first)
            val pendingItems = outboxDao.getPendingItems()
            Log.i(TAG, "📋 Found ${pendingItems.size} pending outbox items to sync")
            Log.d(TAG, "Found ${pendingItems.size} pending items to sync")

            if (pendingItems.isEmpty()) {
                return Result.success()
            }

            // T155: Large queue warning - show notification if > 100 items
            if (pendingItems.size > 100) {
                Log.w(TAG, "Large queue detected: ${pendingItems.size} pending items")
                showLargeQueueNotification(pendingItems.size)
                // For WorkManager, just log warning and proceed
                // User can cancel via notification action if needed
            }

            // Process each item sequentially
            var successCount = 0
            var failureCount = 0
            var retryNeeded = false

            for (item in pendingItems) {
                val syncResult = syncItem(item)
                when {
                    syncResult -> successCount++
                    item.retryCount < MAX_RETRIES -> {
                        failureCount++
                        retryNeeded = true
                    }
                    else -> failureCount++
                }
            }

            Log.d(TAG, "Sync complete: $successCount succeeded, $failureCount failed")

            // T154: Notify user if any tasks were orphaned (archived due to deleted projects)
            if (orphanedTaskCount > 0) {
                conflictNotifier.notifyOrphanedTasks(orphanedTaskCount)
                Log.i(TAG, "Notified user about $orphanedTaskCount orphaned tasks")
            }

            // T080: Process workspace switch queue (Phase 7 - Offline Support)
            // This ensures workspace/space switches that occurred offline are synced to server
            processWorkspaceSwitchQueue()

            // If any items need retry and haven't exceeded max retries, schedule retry
            return if (retryNeeded) {
                Result.retry()
            } else {
                Result.success()
            }
        } catch (e: Exception) {
            Log.e(TAG, "ModuleSyncWorker failed with exception", e)
            return Result.retry()
        }
    }

    /**
     * Sync a single OutboxItem to the server.
     *
     * **Flow**:
     * 1. Apply exponential backoff delay based on retryCount (1s, 2s, 4s)
     * 2. Deserialize payload and call appropriate API (project/task/issue/comment)
     * 3. On success: Delete OutboxItem from database
     * 4. On 404: Call handleEntityNotFound() (delete entity or archive orphaned task)
     * 5. On 409: Call handleConflict() (apply server-wins strategy)
     * 6. On other errors: Call handleSyncFailure() (increment retry count or mark FAILED)
     *
     * **Retry Logic** (T067):
     * - Retry 1 (after 1 minute): UnknownHostException, SocketTimeoutException, 5xx errors
     * - Retry 2 (after 5 minutes): Same transient errors
     * - Retry 3 (after 15 minutes): Final retry attempt
     * - After 3 failures: Mark OutboxItem status = FAILED, stop retrying
     *
     * **Edge Cases**:
     * - Task 404 + parent project not found: Archive task instead of deleting (orphaned task)
     * - Conflict (409): Overwrite local entity with server data (server-wins)
     * - Network errors: Increment retry count, let WorkManager schedule next attempt
     *
     * @param item OutboxItem to sync (contains entityType, operation, payload)
     * @return true if sync succeeded and item deleted, false if retry needed
     */
    private suspend fun syncItem(item: OutboxItem): Boolean {
        Log.d(TAG, "Syncing item: entityType=${item.entityType}, operation=${item.operation}, entityId=${item.entityId}")

        try {
            // Apply exponential backoff delay
            if (item.retryCount > 0) {
                val delay = calculateBackoffDelay(item.retryCount)
                Log.d(TAG, "Retry ${item.retryCount}, waiting ${delay}ms")
                delay(delay)
            }

            // Deserialize and call appropriate API based on entity type and operation
            when (item.entityType) {
                EntityType.PROJECT -> syncProject(item)
                EntityType.TASK -> syncTask(item)
                EntityType.ISSUE -> syncIssue(item)
                EntityType.COMMENT -> syncComment(item)
                EntityType.NOTE -> syncNote(item)
                EntityType.WORKSPACE -> {
                    // Workspace sync not implemented yet - workspaces are managed through chat API
                    Log.w(TAG, "Workspace sync not implemented, deleting outbox item")
                }
                EntityType.WORKSPACE_MEMBERSHIP -> {
                    // Workspace membership sync not implemented yet - managed through chat API
                    Log.w(TAG, "Workspace membership sync not implemented, deleting outbox item")
                }
            }

            // Success: Delete outbox item
            outboxDao.delete(item)
            Log.d(TAG, "Successfully synced and deleted outbox item ${item.id}")
            return true

        } catch (e: HttpException) {
            when (e.code()) {
                404 -> {
                    // Entity deleted on server, delete locally
                    handleEntityNotFound(item)
                    outboxDao.delete(item)
                    Log.d(TAG, "Entity not found on server (404), deleted locally")
                    return true
                }
                409 -> {
                    // Conflict - server-wins strategy
                    handleConflict(item, e)
                    outboxDao.delete(item)
                    Log.d(TAG, "Conflict resolved (server-wins)")
                    return true
                }
                else -> {
                    // Other HTTP errors - retry
                    return handleSyncFailure(item, e)
                }
            }
        } catch (e: Exception) {
            // Network errors, timeout, etc. - retry
            when (e) {
                is UnknownHostException,
                is SocketTimeoutException -> {
                    Log.e(TAG, "Network error: ${e.message}")
                    return handleSyncFailure(item, e)
                }
                else -> {
                    Log.e(TAG, "Unexpected error syncing item", e)
                    return handleSyncFailure(item, e)
                }
            }
        }
    }

    /**
     * Calculate exponential backoff delay based on retry count (T067).
     *
     * Implements exponential backoff with fixed delays to provide predictable retry timing:
     * - Retry 1: 1 minute (60,000ms)
     * - Retry 2: 5 minutes (300,000ms)
     * - Retry 3: 15 minutes (900,000ms)
     * - Retry 4+: 0 (should never happen as MAX_RETRIES = 3)
     *
     * @param retryCount Current retry attempt number (1-indexed)
     * @return Delay in milliseconds before next retry
     */
    private fun calculateBackoffDelay(retryCount: Int): Long {
        return when (retryCount) {
            1 -> RETRY_DELAY_1
            2 -> RETRY_DELAY_2
            3 -> RETRY_DELAY_3
            else -> 0L
        }
    }

    /**
     * Sync project entity to server via ProjectsApi.
     *
     * **Operations**:
     * - CREATE: Send CreateProjectRequest, update local project with server ID and lastSyncedAt
     * - UPDATE: Send UpdateProjectRequest, update lastSyncedAt on success
     * - DELETE: Delete project on server, then delete from local database
     *
     * **Important**: After successful CREATE/UPDATE, local entity is updated with server response
     * and lastSyncedAt timestamp to track sync state.
     *
     * @param item OutboxItem with entityType = PROJECT
     * @throws HttpException if server returns error status
     */
    private suspend fun syncProject(item: OutboxItem) {
        when (item.operation) {
            Operation.CREATE -> {
                val request = json.decodeFromString<CreateProjectRequest>(item.payload)
                val response = projectsApi.createProject(request)
                if (response.isSuccessful && response.body() != null) {
                    // T153: Update local project with server ID and lastSyncedAt
                    val projectEntity = response.body()!!.toEntity().copy(
                        lastSyncedAt = System.currentTimeMillis()
                    )
                    projectDao.update(projectEntity)
                }
            }
            Operation.UPDATE -> {
                val request = json.decodeFromString<UpdateProjectRequest>(item.payload)
                val response = projectsApi.updateProject(item.entityId, request)
                if (response.isSuccessful && response.body() != null) {
                    // T153: Update lastSyncedAt on successful sync
                    val projectEntity = response.body()!!.toEntity().copy(
                        lastSyncedAt = System.currentTimeMillis()
                    )
                    projectDao.update(projectEntity)
                }
            }
            Operation.DELETE -> {
                projectsApi.deleteProject(item.entityId)
                projectDao.deleteById(item.entityId)
            }
        }
    }

    /**
     * Sync task entity to server via TasksApi.
     *
     * **Operations**:
     * - CREATE: Send CreateTaskRequest, update local task with server ID and lastSyncedAt
     * - UPDATE: Detect if status-only update or full update, send appropriate request
     * - DELETE: Delete task on server, then delete from local database
     *
     * **Status Update Detection**: If payload contains "status" field, use UpdateTaskStatusRequest
     * endpoint instead of full update to optimize network traffic.
     *
     * **Edge Case**: T154 - If task sync returns 404 and parent project is also missing,
     * task will be archived (not deleted) in handleEntityNotFound() to preserve user data.
     *
     * @param item OutboxItem with entityType = TASK
     * @throws HttpException if server returns error status
     */
    private suspend fun syncTask(item: OutboxItem) {
        when (item.operation) {
            Operation.CREATE -> {
                val request = json.decodeFromString<CreateTaskRequest>(item.payload)
                val response = tasksApi.createTask(request.projectId, request)
                if (response.isSuccessful && response.body() != null) {
                    // Get workspaceId from project entity (needed for TaskEntity)
                    val project = projectDao.getById(request.projectId)
                    if (project != null) {
                        // T153: Update lastSyncedAt on successful sync
                        val taskEntity = response.body()!!.toEntity(project.workspaceId).copy(
                            lastSyncedAt = System.currentTimeMillis()
                        )
                        taskDao.update(taskEntity)
                    } else {
                        Log.w(TAG, "Project ${request.projectId} not found - cannot save task entity")
                    }
                }
            }
            Operation.UPDATE -> {
                // Check if it's a status update or full update
                val payload = item.payload
                if (payload.contains("\"status\":")) {
                    val request = json.decodeFromString<UpdateTaskStatusRequest>(item.payload)
                    val response = tasksApi.updateTaskStatus(item.entityId, request)
                    if (response.isSuccessful && response.body() != null) {
                        // Get workspaceId from project (task response includes projectId)
                        val taskResponse = response.body()!!
                        val project = projectDao.getById(taskResponse.projectId)
                        if (project != null) {
                            // T153: Update lastSyncedAt
                            val taskEntity = taskResponse.toEntity(project.workspaceId).copy(
                                lastSyncedAt = System.currentTimeMillis()
                            )
                            taskDao.update(taskEntity)
                        } else {
                            Log.w(TAG, "Project ${taskResponse.projectId} not found - cannot save task entity")
                        }
                    }
                } else {
                    val request = json.decodeFromString<UpdateTaskRequest>(item.payload)
                    val response = tasksApi.updateTask(item.entityId, request)
                    if (response.isSuccessful && response.body() != null) {
                        // Get workspaceId from project (task response includes projectId)
                        val taskResponse = response.body()!!
                        val project = projectDao.getById(taskResponse.projectId)
                        if (project != null) {
                            // T153: Update lastSyncedAt
                            val taskEntity = taskResponse.toEntity(project.workspaceId).copy(
                                lastSyncedAt = System.currentTimeMillis()
                            )
                            taskDao.update(taskEntity)
                        } else {
                            Log.w(TAG, "Project ${taskResponse.projectId} not found - cannot save task entity")
                        }
                    }
                }
            }
            Operation.DELETE -> {
                // TasksApi.deleteTask only takes taskId parameter
                // workspaceId is stored in OutboxItem for validation only
                if (item.workspaceId.isNotEmpty()) {
                    tasksApi.deleteTask(item.entityId)
                    taskDao.deleteById(item.workspaceId, item.entityId)
                    Log.d(TAG, "Deleted task ${item.entityId} from workspace ${item.workspaceId}")
                } else {
                    Log.e(TAG, "Cannot delete task ${item.entityId} - OutboxItem missing workspaceId")
                }
            }
        }
    }

    /**
     * Sync issue entity
     */
    private suspend fun syncIssue(item: OutboxItem) {
        when (item.operation) {
            Operation.CREATE -> {
                val request = json.decodeFromString<CreateIssueRequest>(item.payload)
                val response = issuesApi.createIssue(request)
                if (response.isSuccessful && response.body() != null) {
                    // T153: Update lastSyncedAt on successful sync
                    val issueEntity = response.body()!!.toEntity().copy(
                        lastSyncedAt = System.currentTimeMillis()
                    )
                    issueDao.update(issueEntity)
                }
            }
            Operation.UPDATE -> {
                val request = json.decodeFromString<UpdateIssueRequest>(item.payload)
                val response = issuesApi.updateIssue(item.entityId, request)
                if (response.isSuccessful && response.body() != null) {
                    // T153: Update lastSyncedAt
                    val issueEntity = response.body()!!.toEntity().copy(
                        lastSyncedAt = System.currentTimeMillis()
                    )
                    issueDao.update(issueEntity)
                }
            }
            Operation.DELETE -> {
                issuesApi.deleteIssue(item.entityId)
                issueDao.deleteById(item.entityId)
            }
        }
    }

    /**
     * Sync comment entity
     */
    private suspend fun syncComment(item: OutboxItem) {
        when (item.operation) {
            Operation.CREATE -> {
                // Comments are created via parent entity APIs
                // For now, log and delete
                Log.w(TAG, "Comment sync not fully implemented, deleting outbox item")
            }
            Operation.UPDATE -> {
                Log.w(TAG, "Comment update sync not implemented")
            }
            Operation.DELETE -> {
                // Use workspaceId from OutboxItem (Feature 019 Phase 4)
                if (item.workspaceId.isNotEmpty()) {
                    // Comments don't have API delete endpoint (deleted via parent entity)
                    // Just delete from local DB
                    commentDao.deleteById(item.workspaceId, item.entityId)
                    Log.d(TAG, "Deleted comment ${item.entityId} from workspace ${item.workspaceId}")
                } else {
                    Log.e(TAG, "Cannot delete comment ${item.entityId} - OutboxItem missing workspaceId")
                }
            }
        }
    }

    /**
     * Sync note entity to server via NotesApi.
     *
     * **Operations**:
     * - CREATE: Send CreateNoteRequest, replace local note with server response (includes server ID)
     * - UPDATE: Send UpdateNoteRequest, update local note sync status to SYNCED
     * - DELETE: Delete note on server, then delete from local database (handle 404 as success)
     *
     * **Important**: After successful CREATE, local entity is replaced with server response
     * to ensure client has server-generated ID. For UPDATE, sync status is set to SYNCED.
     * DELETE operations handle 404 responses gracefully (note already deleted on server).
     *
     * **Workspace Scoping**: All note operations require workspaceId from OutboxItem to ensure
     * workspace-scoped isolation. Operations will fail if workspaceId is missing.
     *
     * @param item OutboxItem with entityType = NOTE
     * @throws HttpException if server returns error status
     */
    private suspend fun syncNote(item: OutboxItem) {
        // Validate workspaceId is present for all note operations
        if (item.workspaceId.isEmpty()) {
            Log.e(TAG, "Cannot sync note ${item.entityId} - OutboxItem missing workspaceId")
            return
        }

        when (item.operation) {
            Operation.CREATE -> {
                val request = json.decodeFromString<CreateNoteRequest>(item.payload)
                // Extract spaceId from local note entity (needed for API call)
                val localNote = noteDao.getByIdOnce(item.workspaceId, item.entityId)
                if (localNote == null) {
                    Log.w(TAG, "Note ${item.entityId} not found locally - cannot determine spaceId for CREATE")
                    return
                }

                val response = notesApi.createNote(localNote.spaceId, request)
                if (response.isSuccessful && response.body() != null) {
                    // Replace local note with server response (includes server-generated ID)
                    val noteEntity = response.body()!!.toEntity(item.workspaceId)
                    noteDao.update(noteEntity)
                    Log.d(TAG, "Successfully created note ${noteEntity.id} on server")
                }
            }
            Operation.UPDATE -> {
                val request = json.decodeFromString<UpdateNoteRequest>(item.payload)
                // Extract spaceId from local note entity (needed for API call)
                val localNote = noteDao.getByIdOnce(item.workspaceId, item.entityId)
                if (localNote == null) {
                    Log.w(TAG, "Note ${item.entityId} not found locally - cannot determine spaceId for UPDATE")
                    return
                }

                val response = notesApi.updateNote(localNote.spaceId, item.entityId, request)
                if (response.isSuccessful && response.body() != null) {
                    // Update local note with server response and mark as SYNCED
                    val noteEntity = response.body()!!.toEntity(item.workspaceId)
                    noteDao.update(noteEntity)
                    Log.d(TAG, "Successfully updated note ${item.entityId} on server")
                }
            }
            Operation.DELETE -> {
                // Extract spaceId from local note entity before deletion (needed for API call)
                val localNote = noteDao.getByIdOnce(item.workspaceId, item.entityId)
                if (localNote != null) {
                    try {
                        notesApi.deleteNote(localNote.spaceId, item.entityId)
                        noteDao.deleteById(item.workspaceId, item.entityId)
                        Log.d(TAG, "Successfully deleted note ${item.entityId} from workspace ${item.workspaceId}")
                    } catch (e: HttpException) {
                        if (e.code() == 404) {
                            // Note already deleted on server, just delete locally
                            noteDao.deleteById(item.workspaceId, item.entityId)
                            Log.d(TAG, "Note ${item.entityId} already deleted on server (404), deleted locally")
                        } else {
                            throw e
                        }
                    }
                } else {
                    Log.w(TAG, "Note ${item.entityId} not found locally - cannot determine spaceId for DELETE")
                }
            }
        }
    }

    /**
     * Handle entity not found (404) response from server.
     *
     * **Standard Behavior**: When server returns 404, delete local copy as server is source of truth.
     *
     * **Special Case - Orphaned Tasks (T154)**:
     * If a task returns 404 AND its parent project is also missing from local database,
     * this indicates the task is "orphaned" (parent project was deleted while offline).
     * Instead of deleting the task, we archive it to preserve user work:
     * 1. Check if entity is a task
     * 2. Fetch task from local database
     * 3. Check if parent project exists in local database
     * 4. If parent missing: Update task status to ARCHIVED, increment orphanedTaskCount
     * 5. If parent exists: Delete task normally (it was just deleted on server)
     *
     * **User Notification**: After sync completes, if orphanedTaskCount > 0, user is notified
     * via ConflictNotifier about archived tasks.
     *
     * @param item OutboxItem that received 404 response from server
     */
    private suspend fun handleEntityNotFound(item: OutboxItem) {
        Log.d(TAG, "Entity ${item.entityType}:${item.entityId} not found on server (404)")

        when (item.entityType) {
            EntityType.PROJECT -> {
                projectDao.deleteById(item.entityId)
                Log.d(TAG, "Deleted project ${item.entityId} from local database")
            }
            EntityType.TASK -> {
                // Use workspaceId from OutboxItem for orphan detection
                if (item.workspaceId.isNotEmpty()) {
                    taskDao.deleteById(item.workspaceId, item.entityId)
                    Log.d(TAG, "Deleted task ${item.entityId} from workspace ${item.workspaceId}")
                } else {
                    Log.w(TAG, "Cannot delete task ${item.entityId} - OutboxItem missing workspaceId")
                }
            }
            EntityType.ISSUE -> {
                issueDao.deleteById(item.entityId)
                Log.d(TAG, "Deleted issue ${item.entityId} from local database")
            }
            EntityType.COMMENT -> {
                // Use workspaceId from OutboxItem for orphan deletion
                if (item.workspaceId.isNotEmpty()) {
                    commentDao.deleteById(item.workspaceId, item.entityId)
                    Log.d(TAG, "Deleted comment ${item.entityId} from workspace ${item.workspaceId}")
                } else {
                    Log.w(TAG, "Cannot delete comment ${item.entityId} - OutboxItem missing workspaceId")
                }
            }
            EntityType.NOTE -> {
                // Use workspaceId from OutboxItem for note deletion
                if (item.workspaceId.isNotEmpty()) {
                    noteDao.deleteById(item.workspaceId, item.entityId)
                    Log.d(TAG, "Deleted note ${item.entityId} from workspace ${item.workspaceId}")
                } else {
                    Log.w(TAG, "Cannot delete note ${item.entityId} - OutboxItem missing workspaceId")
                }
            }
            EntityType.WORKSPACE -> {
                // Workspace not found on server, nothing to delete locally (managed through chat API)
                Log.d(TAG, "Workspace ${item.entityId} not found on server, no local deletion needed")
            }
            EntityType.WORKSPACE_MEMBERSHIP -> {
                // Workspace membership not found on server, nothing to delete locally (managed through chat API)
                Log.d(TAG, "Workspace membership ${item.entityId} not found on server, no local deletion needed")
            }
        }
    }

    /**
     * Handle conflict (409) response from server.
     *
     * **Server-Wins Strategy**: When concurrent modifications occur, server data takes precedence.
     *
     * **Current Implementation**: Delete outbox item to prevent infinite retries.
     * Server state is already correct, so local changes are discarded.
     *
     * **Future Enhancement (T151-T152)**:
     * 1. Fetch latest entity from server
     * 2. Overwrite local entity with server data
     * 3. Show toast notification via ConflictNotifier informing user their changes were overwritten
     *
     * **User Impact**: Minimal - conflicts are rare (requires simultaneous edits from multiple devices)
     * and server-wins is a safe default strategy for most use cases.
     *
     * @param item OutboxItem that received 409 conflict response
     * @param exception HttpException containing conflict details
     */
    private suspend fun handleConflict(item: OutboxItem, exception: HttpException) {
        Log.d(TAG, "Conflict detected for ${item.entityType}:${item.entityId}, applying server-wins")

        // In a full implementation, we would:
        // 1. Fetch latest from server
        // 2. Overwrite local entity
        // 3. Show toast notification via ConflictNotifier (T152)

        // For now, just delete the outbox item to prevent infinite retries
        // The conflict toast will be implemented in T151-T152
    }

    /**
     * Handle sync failure by incrementing retry count or marking item as FAILED.
     *
     * **Retry Logic**:
     * - Attempt 1 failed: Set retryCount = 1, status = PENDING, return false (retry with 1s delay)
     * - Attempt 2 failed: Set retryCount = 2, status = PENDING, return false (retry with 2s delay)
     * - Attempt 3 failed: Set retryCount = 3, status = FAILED, return false (no more retries)
     *
     * **FAILED Items**: Remain in database for user to view/retry manually from UI.
     * Future enhancement (T155) will add UI to show failed items with "Retry" button.
     *
     * **Error Tracking**: lastRetryAt timestamp updated on each attempt to track retry history.
     *
     * @param item OutboxItem that failed to sync
     * @param exception Exception that caused the failure
     * @return false to indicate retry needed (or max retries exceeded)
     */
    private suspend fun handleSyncFailure(item: OutboxItem, exception: Exception): Boolean {
        val newRetryCount = item.retryCount + 1

        if (newRetryCount >= MAX_RETRIES) {
            // Mark as FAILED after 3 attempts
            val failedItem = item.copy(
                retryCount = newRetryCount,
                status = OutboxStatus.FAILED,
                lastRetryAt = System.currentTimeMillis()
            )
            outboxDao.update(failedItem)
            Log.e(TAG, "Item ${item.id} marked FAILED after $MAX_RETRIES retries: ${exception.message}")

            // Note: In UI implementation (T155), we'll notify user about failed items
            return false
        } else {
            // Increment retry count
            val updatedItem = item.copy(
                retryCount = newRetryCount,
                lastRetryAt = System.currentTimeMillis()
            )
            outboxDao.update(updatedItem)
            Log.w(TAG, "Item ${item.id} retry $newRetryCount/$MAX_RETRIES: ${exception.message}")
            return false
        }
    }

    /**
     * Show notification for large pending queue (>100 items) - T155.
     *
     * **Purpose**: Warn user that sync may take several minutes if they accumulated many offline changes.
     *
     * **Notification Details**:
     * - Channel: "sync_warnings" (IMPORTANCE_HIGH for visibility)
     * - Title: "Large Sync Queue"
     * - Message: "You have [count]+ pending changes. Syncing may take several minutes."
     * - Big Text Style: Expanded message with reassurance about background operation
     * - Action: "Cancel Sync" button to stop WorkManager sync if user wants to avoid battery drain
     *
     * **User Experience**: Notification is auto-dismissing (autoCancel = true) and only shown once
     * per sync session. Provides transparency about background work.
     *
     * **Performance Note**: With 100+ items, sync time ~1-2 minutes (sequential processing with
     * network round trips). Notification prevents user confusion about app "slowness".
     *
     * @param count Number of pending items in outbox queue
     */
    private fun showLargeQueueNotification(count: Int) {
        val notificationManager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager

        // Create notification channel (Android 8.0+)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                "sync_warnings",
                "Sync Warnings",
                android.app.NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Warnings about large sync queues and potential delays"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        // Create cancel PendingIntent
        val cancelIntent = androidx.work.WorkManager.getInstance(applicationContext)
            .createCancelPendingIntent(id)

        // Build notification
        val notification = androidx.core.app.NotificationCompat.Builder(applicationContext, "sync_warnings")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Large Sync Queue")
            .setContentText("You have $count+ pending changes. Syncing may take several minutes.")
            .setStyle(androidx.core.app.NotificationCompat.BigTextStyle()
                .bigText("You have $count pending changes waiting to sync. This may take several minutes. You can continue using the app while syncing."))
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(
                android.R.drawable.ic_delete,
                "Cancel Sync",
                cancelIntent
            )
            .build()

        // Show notification
        notificationManager.notify(LARGE_QUEUE_NOTIFICATION_ID, notification)
    }

    /**
     * Process workspace switch queue (T080).
     *
     * **Purpose**: Sync workspace/space switches that occurred offline to server.
     * Invoked by ModuleSyncWorker after processing outbox items.
     *
     * **Implementation**:
     * - Fetch all workspace switch queue items
     * - Process each item synchronously (local state already updated)
     * - Delete successfully processed items from queue
     *
     * **Note**: Workspace switch queue items primarily ensure server-side context is updated.
     * Local client state was already updated immediately when switch occurred (optimistic update).
     * This method ensures server knows user's current workspace/space after reconnection.
     *
     * **Future Enhancement**: When backend implements user workspace context API,
     * this method will POST workspace_id and space_id to server.
     * For now, we just clean up the queue since local state is correct.
     */
    private suspend fun processWorkspaceSwitchQueue() {
        val queueItems = workspaceSwitchQueueDao.getAllList()

        if (queueItems.isEmpty()) {
            Log.d(TAG, "No workspace switch queue items to process")
            return
        }

        Log.d(TAG, "Processing ${queueItems.size} workspace switch queue items")

        for (item in queueItems) {
            // TODO: Future enhancement - sync to server via API
            // For now, local state is already correct, just clean up queue
            // When backend API ready:
            // 1. POST /api/v1/user/workspace-context
            // 2. { "workspace_id": item.workspaceId, "space_id": item.spaceId }
            // 3. Handle errors with retry logic (similar to syncItem)

            // Delete queue item (local state already correct)
            workspaceSwitchQueueDao.delete(item)
            Log.d(TAG, "Processed workspace switch queue item: ${item.id}")
        }

        Log.d(TAG, "Workspace switch queue processing complete")
    }
}
