/**
 * CRUD operation types for offline sync outbox pattern.
 *
 * Identifies the type of operation that failed and needs to be retried when
 * processing [OutboxItem] entries. Used by [ModuleSyncWorker] to determine
 * the correct API method (POST/PUT/DELETE) during retry.
 *
 * ## Operation Types
 * - **CREATE**: Entity creation failed, needs POST to server
 * - **UPDATE**: Entity update failed, needs PUT to server
 * - **DELETE**: Entity deletion failed, needs DELETE to server
 *
 * ## HTTP Method Mapping
 * - **CREATE** → `POST /api/{entity-type}`
 * - **UPDATE** → `PUT /api/{entity-type}/{id}`
 * - **DELETE** → `DELETE /api/{entity-type}/{id}`
 *
 * ## Usage in Offline Sync
 * When a repository operation fails due to network issues:
 * 1. App creates [OutboxItem] with appropriate Operation
 * 2. [ModuleSyncWorker] retries using operation-specific API call
 * 3. On success, removes OutboxItem and updates local entity
 * 4. On 404 (entity deleted remotely), removes both OutboxItem and local entity
 * 5. On other errors, increments retry count
 *
 * ## Example
 * ```kotlin
 * // Task update failed offline
 * try {
 *     taskRepository.updateTask(updatedTask)
 * } catch (e: NetworkException) {
 *     // Queue UPDATE operation for retry
 *     val outboxItem = OutboxItem(
 *         entityType = EntityType.TASK,
 *         entityId = updatedTask.id,
 *         operation = Operation.UPDATE,  // Will trigger PUT request
 *         payload = gson.toJson(updatedTask),
 *         status = OutboxStatus.PENDING,
 *         retryCount = 0,
 *         createdAt = System.currentTimeMillis(),
 *         lastRetryAt = null
 *     )
 *     outboxDao.insert(outboxItem)
 * }
 *
 * // Later, ModuleSyncWorker processes
 * when (outboxItem.operation) {
 *     Operation.CREATE -> api.createTask(task)  // POST
 *     Operation.UPDATE -> api.updateTask(task.id, task)  // PUT
 *     Operation.DELETE -> api.deleteTask(task.id)  // DELETE
 * }
 * ```
 *
 * ## Conflict Resolution
 * - **CREATE**: If 409 Conflict (entity exists), convert to UPDATE
 * - **UPDATE**: If 404 Not Found, entity deleted remotely - remove local copy
 * - **DELETE**: If 404 Not Found, already deleted - consider success
 *
 * ## Retry Strategy
 * All operations use exponential backoff:
 * - Attempt 1: immediate
 * - Attempt 2: +1 second
 * - Attempt 3: +2 seconds
 * - Attempt 4: +4 seconds
 * - After 3 failures: mark as FAILED, notify user
 *
 * ## Storage
 * Stored in Room database as String (enum name) via TypeConverter.
 * See [Converters.fromOperation] and [Converters.toOperation].
 *
 * @see OutboxItem
 * @see EntityType
 * @see OutboxStatus
 */
package com.daylink.app.data.local.enums

enum class Operation {
    /** Entity creation failed, needs POST to server */
    CREATE,

    /** Entity update failed, needs PUT to server */
    UPDATE,

    /** Entity deletion failed, needs DELETE to server */
    DELETE
}
