/**
 * Entity types for offline sync outbox pattern.
 *
 * Identifies the type of entity in an [OutboxItem] for polymorphic offline queue
 * processing. Used by [ModuleSyncWorker] to route failed operations to the correct
 * API endpoints during retry.
 *
 * ## Entity Types
 * - **PROJECT**: Project entity operations
 * - **TASK**: Task entity operations (including subtasks)
 * - **ISSUE**: Issue entity operations (bugs, support, change requests)
 * - **COMMENT**: Comment entity operations (on issues or projects)
 * - **NOTE**: Note entity operations (personal or shared notes)
 *
 * ## Usage in Offline Sync
 * When a create/update/delete operation fails due to network issues, the app:
 * 1. Creates an [OutboxItem] with appropriate EntityType
 * 2. Serializes the entity to JSON in payload field
 * 3. Queues item for retry by [ModuleSyncWorker]
 * 4. Worker uses EntityType to determine which repository/API to call
 *
 * ## Example
 * ```kotlin
 * // Task creation failed offline
 * try {
 *     taskRepository.createTask(task)
 * } catch (e: NetworkException) {
 *     // Queue for offline sync
 *     val outboxItem = OutboxItem(
 *         entityType = EntityType.TASK,
 *         entityId = task.id,
 *         operation = Operation.CREATE,
 *         payload = gson.toJson(task),
 *         status = OutboxStatus.PENDING,
 *         retryCount = 0,
 *         createdAt = System.currentTimeMillis(),
 *         lastRetryAt = null
 *     )
 *     outboxDao.insert(outboxItem)
 * }
 *
 * // Later, ModuleSyncWorker processes the queue
 * val pendingItems = outboxDao.getPendingItems()
 * for (item in pendingItems) {
 *     when (item.entityType) {
 *         EntityType.TASK -> {
 *             val task = gson.fromJson(item.payload, TaskEntity::class.java)
 *             taskRepository.syncTask(task, item.operation)
 *         }
 *         EntityType.PROJECT -> { /* ... */ }
 *         EntityType.ISSUE -> { /* ... */ }
 *         EntityType.COMMENT -> { /* ... */ }
 *         EntityType.NOTE -> { /* ... */ }
 *     }
 * }
 * ```
 *
 * ## API Endpoint Mapping
 * - **PROJECT**: `POST /api/projects`, `PUT /api/projects/{id}`, `DELETE /api/projects/{id}`
 * - **TASK**: `POST /api/tasks`, `PUT /api/tasks/{id}`, `DELETE /api/tasks/{id}`
 * - **ISSUE**: `POST /api/issues`, `PUT /api/issues/{id}`, `DELETE /api/issues/{id}`
 * - **COMMENT**: `POST /api/comments`, `PUT /api/comments/{id}`, `DELETE /api/comments/{id}`
 * - **NOTE**: `POST /api/notes`, `PUT /api/notes/{id}`, `DELETE /api/notes/{id}`
 *
 * ## Storage
 * Stored in Room database as String (enum name) via TypeConverter.
 * See [Converters.fromEntityType] and [Converters.toEntityType].
 *
 * @see OutboxItem
 * @see Operation
 * @see OutboxStatus
 */
package com.daylink.app.data.local.enums

enum class EntityType {
    /** Project entity operations */
    PROJECT,

    /** Task entity operations (including subtasks) */
    TASK,

    /** Issue entity operations (bugs, support, change requests) */
    ISSUE,

    /** Comment entity operations (on issues or projects) */
    COMMENT,

    /** Note entity operations (personal or shared notes) */
    NOTE,

    /** Workspace entity operations (organizational workspaces) */
    WORKSPACE,

    /** Workspace membership entity operations (user-to-workspace associations) */
    WORKSPACE_MEMBERSHIP
}
