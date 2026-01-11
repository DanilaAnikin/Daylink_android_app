/**
 * Operation types for sync queue entries.
 *
 * Defines the type of operation to perform when syncing an entity with the backend server.
 * Used in conjunction with SyncEntityType and SyncStatus for offline-first sync management.
 *
 * ## Operations
 *
 * ### CREATE
 * - **Purpose**: Create new entity on server
 * - **HTTP Method**: POST
 * - **Payload**: Full entity JSON
 * - **Success**: Entity gets server-assigned ID, marked as SYNCED
 * - **Failure**: Retry with exponential backoff
 *
 * ### UPDATE
 * - **Purpose**: Update existing entity on server
 * - **HTTP Method**: PUT/PATCH
 * - **Payload**: Full or partial entity JSON
 * - **Success**: Entity marked as SYNCED, local timestamps updated
 * - **Failure**: Conflict detection if server version newer
 *
 * ### DELETE
 * - **Purpose**: Delete entity from server
 * - **HTTP Method**: DELETE
 * - **Payload**: Entity ID only
 * - **Success**: Remove from local database and queue
 * - **Failure**: If entity already deleted on server, mark as success
 *
 * ## Retry Logic
 * - Max retries: 3 attempts
 * - Backoff: Exponential (1s, 2s, 4s, 8s)
 * - Failure: After 3 retries, mark as SYNC_FAILED
 *
 * ## Usage Example
 * ```kotlin
 * val queueItem = SyncQueueEntity(
 *     entityType = SyncEntityType.PAGE,
 *     entityId = "page-123",
 *     operation = SyncOperation.UPDATE,
 *     payload = json.encodeToString(pageEntity),
 *     timestamp = System.currentTimeMillis(),
 *     retryCount = 0,
 *     status = SyncStatus.PENDING_SYNC
 * )
 * ```
 *
 * @see SyncQueueEntity
 * @see SyncEntityType
 * @see SyncStatus
 */
package com.daylink.app.data.local.enums

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class SyncOperation {
    /** Create new entity on server (POST) */
    @SerialName("create")
    CREATE,

    /** Update existing entity on server (PUT/PATCH) */
    @SerialName("update")
    UPDATE,

    /** Delete entity from server (DELETE) */
    @SerialName("delete")
    DELETE
}
