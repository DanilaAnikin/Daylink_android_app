# Offline Sync

## Table of Contents
1. [Overview](#overview)
2. [Outbox Pattern](#outbox-pattern)
3. [ModuleSyncWorker](#modulesyncworker)
4. [Sync Strategy](#sync-strategy)
5. [Conflict Resolution](#conflict-resolution)
6. [Edge Cases](#edge-cases)
7. [NetworkMonitor](#networkmonitor)
8. [Code Examples](#code-examples)

## Overview

The Offline Sync system enables full app functionality without network connection using an outbox pattern with background synchronization. All operations work offline and automatically sync when connection returns.

### Key Features

- **Outbox Pattern** - Queue failed operations for later retry
- **Periodic Sync** - ModuleSyncWorker runs every 15 minutes
- **Exponential Backoff** - Retry delays: 1s, 2s, 4s
- **Server-Wins Conflict Resolution** - Server data overwrites local on conflicts
- **NetworkMonitor** - Real-time connectivity detection
- **Orphaned Task Handling** - Archive tasks when parent project deleted
- **Large Queue Warnings** - Notify when >100 pending items

## Outbox Pattern

### OutboxItem Entity

```kotlin
@Entity(tableName = "outbox")
data class OutboxItem(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    @ColumnInfo(name = "entity_type") val entityType: EntityType,
    @ColumnInfo(name = "entity_id") val entityId: String,
    val operation: Operation,
    val payload: String, // JSON serialized request
    val status: OutboxStatus,
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "last_retry_at") val lastRetryAt: Long? = null
)

enum class EntityType {
    PROJECT,
    TASK,
    ISSUE,
    COMMENT
}

enum class Operation {
    CREATE,
    UPDATE,
    DELETE
}

enum class OutboxStatus {
    PENDING,
    FAILED
}
```

### OutboxDao

```kotlin
@Dao
interface OutboxDao {
    @Query("SELECT * FROM outbox WHERE status = 'PENDING' ORDER BY created_at ASC")
    suspend fun getPendingItems(): List<OutboxItem>

    @Query("SELECT * FROM outbox WHERE status = 'FAILED'")
    suspend fun getFailedItems(): List<OutboxItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: OutboxItem)

    @Update
    suspend fun update(item: OutboxItem)

    @Delete
    suspend fun delete(item: OutboxItem)

    @Query("UPDATE outbox SET retry_count = retry_count + 1, last_retry_at = :timestamp WHERE id = :id")
    suspend fun incrementRetry(id: String, timestamp: Long)
}
```

### Queue Operation

```kotlin
private suspend fun queueToOutbox(
    entityType: EntityType,
    operation: Operation,
    payload: Any?,
    entityId: String? = null
) {
    val outboxItem = OutboxItem(
        entityType = entityType,
        entityId = entityId ?: UUID.randomUUID().toString(),
        operation = operation,
        payload = if (payload != null) Json.encodeToString(payload) else "",
        status = OutboxStatus.PENDING,
        retryCount = 0,
        createdAt = System.currentTimeMillis(),
        lastRetryAt = null
    )
    outboxDao.insert(outboxItem)
}
```

## ModuleSyncWorker

### Implementation

```kotlin
@HiltWorker
class ModuleSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val outboxDao: OutboxDao,
    private val projectDao: ProjectDao,
    private val taskDao: TaskDao,
    private val issueDao: IssueDao,
    private val projectsApi: ProjectsApi,
    private val tasksApi: TasksApi,
    private val issuesApi: IssuesApi,
    private val networkMonitor: NetworkMonitor
) : CoroutineWorker(context, params) {

    companion object {
        const val WORK_NAME = "module_sync_work"
        const val MAX_RETRIES = 3
        private const val RETRY_DELAY_1 = 1000L // 1 second
        private const val RETRY_DELAY_2 = 2000L // 2 seconds
        private const val RETRY_DELAY_3 = 4000L // 4 seconds
    }

    override suspend fun doWork(): Result {
        // Check network connectivity
        if (!networkMonitor.isOnline) {
            return Result.retry()
        }

        return try {
            val pendingItems = outboxDao.getPendingItems()
            Log.d(TAG, "Found ${pendingItems.size} pending items to sync")

            if (pendingItems.isEmpty()) {
                return Result.success()
            }

            // Show notification if large queue
            if (pendingItems.size > 100) {
                showLargeQueueNotification(pendingItems.size)
            }

            // Process each item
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

            if (retryNeeded) Result.retry() else Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "ModuleSyncWorker failed", e)
            Result.retry()
        }
    }

    private suspend fun syncItem(item: OutboxItem): Boolean {
        try {
            // Apply exponential backoff
            if (item.retryCount > 0) {
                val delay = calculateBackoffDelay(item.retryCount)
                delay(delay)
            }

            // Call appropriate API
            when (item.entityType) {
                EntityType.PROJECT -> syncProject(item)
                EntityType.TASK -> syncTask(item)
                EntityType.ISSUE -> syncIssue(item)
                EntityType.COMMENT -> syncComment(item)
            }

            // Success: Delete outbox item
            outboxDao.delete(item)
            return true

        } catch (e: HttpException) {
            return handleHttpException(item, e)
        } catch (e: Exception) {
            return handleSyncFailure(item, e)
        }
    }

    private fun calculateBackoffDelay(retryCount: Int): Long {
        return when (retryCount) {
            1 -> RETRY_DELAY_1
            2 -> RETRY_DELAY_2
            3 -> RETRY_DELAY_3
            else -> 0L
        }
    }

    private suspend fun handleHttpException(item: OutboxItem, e: HttpException): Boolean {
        return when (e.code()) {
            404 -> {
                // Entity deleted on server
                handleEntityNotFound(item)
                outboxDao.delete(item)
                true
            }
            409 -> {
                // Conflict - server wins
                handleConflict(item, e)
                outboxDao.delete(item)
                true
            }
            else -> handleSyncFailure(item, e)
        }
    }

    private suspend fun handleSyncFailure(item: OutboxItem, exception: Exception): Boolean {
        val newRetryCount = item.retryCount + 1

        if (newRetryCount >= MAX_RETRIES) {
            // Mark as FAILED
            val failedItem = item.copy(
                retryCount = newRetryCount,
                status = OutboxStatus.FAILED,
                lastRetryAt = System.currentTimeMillis()
            )
            outboxDao.update(failedItem)
            return false
        } else {
            // Increment retry count
            val updatedItem = item.copy(
                retryCount = newRetryCount,
                lastRetryAt = System.currentTimeMillis()
            )
            outboxDao.update(updatedItem)
            return false
        }
    }
}
```

### Scheduling

```kotlin
fun schedulePeriodicSync(context: Context) {
    val syncWorkRequest = PeriodicWorkRequestBuilder<ModuleSyncWorker>(
        repeatInterval = 15,
        repeatIntervalTimeUnit = TimeUnit.MINUTES
    )
    .setConstraints(
        Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
    )
    .build()

    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        ModuleSyncWorker.WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        syncWorkRequest
    )
}
```

## Sync Strategy

### Repository Offline-First Pattern

```kotlin
override suspend fun createProject(request: CreateProjectRequest): ApiResult<Project> {
    return if (networkMonitor.isOnline) {
        when (val result = safeApiCall { projectsApi.createProject(request) }) {
            is ApiResult.Success -> {
                // Save to Room cache
                projectDao.insert(result.data.toEntity())
                ApiResult.Success(result.data.toDomain())
            }
            is ApiResult.Error -> {
                // Queue to outbox for retry
                queueToOutbox(EntityType.PROJECT, Operation.CREATE, request)
                result
            }
            is ApiResult.NetworkError -> {
                queueToOutbox(EntityType.PROJECT, Operation.CREATE, request)
                ApiResult.NetworkError
            }
        }
    } else {
        // Offline: queue to outbox immediately
        queueToOutbox(EntityType.PROJECT, Operation.CREATE, request)
        ApiResult.NetworkError
    }
}
```

### Optimistic UI Updates

```kotlin
override suspend fun updateProject(
    projectId: String,
    request: UpdateProjectRequest
): ApiResult<Project> {
    // Get current entity for rollback
    val original = projectDao.getById(projectId) ?: return ApiResult.Error(-1, "Not found")

    // Optimistic update (update Room immediately)
    val optimisticEntity = original.copy(
        title = request.title ?: original.title,
        updatedAt = System.currentTimeMillis()
    )
    projectDao.update(optimisticEntity)

    return if (networkMonitor.isOnline) {
        when (val result = safeApiCall { projectsApi.updateProject(projectId, request) }) {
            is ApiResult.Success -> {
                // Update Room with server response (server wins)
                projectDao.update(result.data.toEntity())
                ApiResult.Success(result.data.toDomain())
            }
            is ApiResult.Error -> {
                // Rollback optimistic update
                projectDao.update(original)
                queueToOutbox(EntityType.PROJECT, Operation.UPDATE, request, projectId)
                result
            }
            is ApiResult.NetworkError -> {
                // Keep optimistic update, queue to outbox
                queueToOutbox(EntityType.PROJECT, Operation.UPDATE, request, projectId)
                ApiResult.NetworkError
            }
        }
    } else {
        queueToOutbox(EntityType.PROJECT, Operation.UPDATE, request, projectId)
        ApiResult.NetworkError
    }
}
```

## Conflict Resolution

### Server-Wins Strategy

When a conflict occurs (HTTP 409):

1. **Fetch Latest** - Get current server state
2. **Overwrite Local** - Replace Room entity with server data
3. **Notify User** - Show toast notification about the conflict
4. **Delete Outbox Item** - Remove queued operation

```kotlin
private suspend fun handleConflict(item: OutboxItem, exception: HttpException) {
    Log.d(TAG, "Conflict detected for ${item.entityType}:${item.entityId}")

    // Fetch latest from server and overwrite local
    when (item.entityType) {
        EntityType.PROJECT -> {
            val serverProject = projectsApi.getProject(item.entityId)
            projectDao.update(serverProject.toEntity())
        }
        EntityType.TASK -> {
            val serverTask = tasksApi.getTask(item.entityId)
            taskDao.update(serverTask.toEntity())
        }
        EntityType.ISSUE -> {
            val serverIssue = issuesApi.getIssue(item.entityId)
            issueDao.update(serverIssue.toEntity())
        }
    }

    // Show notification
    conflictNotifier.notifyConflictResolved(item.entityType, item.entityId)
}
```

## Edge Cases

### Orphaned Tasks

When a parent project is deleted on the server, tasks are archived instead of deleted:

```kotlin
private suspend fun handleEntityNotFound(item: OutboxItem) {
    when (item.entityType) {
        EntityType.TASK -> {
            val task = taskDao.getById(item.entityId)
            if (task != null) {
                // Check if parent project exists
                val parentProject = projectDao.getById(task.projectId)
                if (parentProject == null) {
                    // Orphaned task - archive instead of delete
                    val archivedTask = task.copy(
                        status = TaskStatus.ARCHIVED
                    )
                    taskDao.update(archivedTask)
                    orphanedTaskCount++
                } else {
                    // Parent exists - delete task
                    taskDao.deleteById(item.entityId)
                }
            }
        }
        else -> {
            // Delete other entity types normally
            when (item.entityType) {
                EntityType.PROJECT -> projectDao.deleteById(item.entityId)
                EntityType.ISSUE -> issueDao.deleteById(item.entityId)
                EntityType.COMMENT -> commentDao.deleteById(item.entityId)
                else -> {}
            }
        }
    }
}
```

### Large Queues

When the pending queue exceeds 100 items, show a warning notification:

```kotlin
private fun showLargeQueueNotification(count: Int) {
    val notification = NotificationCompat.Builder(context, "sync_warnings")
        .setSmallIcon(R.drawable.ic_sync_warning)
        .setContentTitle("Large Sync Queue")
        .setContentText("You have $count pending changes. Syncing may take several minutes.")
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .build()

    notificationManager.notify(LARGE_QUEUE_NOTIFICATION_ID, notification)
}
```

### Logout with Pending Changes

When user logs out with pending outbox items:

```kotlin
suspend fun handleLogoutWithPendingChanges(outboxDao: OutboxDao): LogoutResult {
    val pendingItems = outboxDao.getPendingItems()

    return if (pendingItems.isNotEmpty()) {
        // Show confirmation dialog
        LogoutResult.ConfirmationRequired(pendingItems.size)
    } else {
        // Safe to logout
        LogoutResult.Safe
    }
}

sealed class LogoutResult {
    object Safe : LogoutResult()
    data class ConfirmationRequired(val pendingCount: Int) : LogoutResult()
}
```

## NetworkMonitor

### Implementation

```kotlin
@Singleton
class NetworkMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    val isOnline: Boolean
        get() {
            val network = connectivityManager.activeNetwork ?: return false
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
            return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }

    fun observeConnectivity(): Flow<Boolean> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(true)
            }

            override fun onLost(network: Network) {
                trySend(false)
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        connectivityManager.registerNetworkCallback(request, callback)

        // Send initial state
        trySend(isOnline)

        awaitClose {
            connectivityManager.unregisterNetworkCallback(callback)
        }
    }
}
```

### Usage

```kotlin
@HiltViewModel
class SyncViewModel @Inject constructor(
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    val isOnline = networkMonitor.observeConnectivity()
        .stateIn(viewModelScope, SharingStarted.Lazily, false)

    fun syncNow() {
        viewModelScope.launch {
            if (networkMonitor.isOnline) {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    "manual_sync",
                    ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<ModuleSyncWorker>().build()
                )
            } else {
                showMessage("Cannot sync while offline")
            }
        }
    }
}
```

## Code Examples

### Complete Offline Create Flow

```kotlin
// User creates project offline
viewModelScope.launch {
    val request = CreateProjectRequest(
        workspaceId = workspaceId,
        title = "Offline Project",
        description = "Created while offline",
        status = ProjectStatus.PLANNING,
        priority = Priority.MEDIUM
    )

    when (val result = projectRepository.createProject(request)) {
        is ApiResult.Success -> {
            // Unlikely if truly offline, but handle anyway
            showMessage("Project created successfully")
        }
        is ApiResult.NetworkError -> {
            // Expected when offline
            showMessage("Project queued for sync when online")
        }
        is ApiResult.Error -> {
            showMessage("Failed: ${result.message}")
        }
    }
}

// ModuleSyncWorker processes when online
// 1. Fetches pending items from outbox
// 2. Calls projectsApi.createProject(request)
// 3. Updates Room with server response
// 4. Deletes outbox item
// 5. UI updates automatically via Flow
```

### Manual Sync Trigger

```kotlin
@Composable
fun SyncButton(viewModel: SyncViewModel = hiltViewModel()) {
    val isOnline by viewModel.isOnline.collectAsState()

    IconButton(
        onClick = { viewModel.syncNow() },
        enabled = isOnline
    ) {
        Icon(
            Icons.Default.Sync,
            contentDescription = "Sync Now",
            tint = if (isOnline) MaterialTheme.colorScheme.primary else Color.Gray
        )
    }
}
```

## Summary

The Offline Sync system provides:

- **Outbox Pattern** - Queue failed operations for automatic retry
- **Periodic Sync** - Background sync every 15 minutes via WorkManager
- **Exponential Backoff** - Retry delays: 1s, 2s, 4s (max 3 retries)
- **Server-Wins Resolution** - Overwrite local data on conflicts
- **Orphaned Task Handling** - Archive tasks when parent project deleted
- **Large Queue Warnings** - Notify when >100 pending items
- **Real-Time Connectivity** - NetworkMonitor with Flow-based reactivity

This enables seamless offline functionality with automatic synchronization when connection returns, following modern Android best practices.
