/**
 * Entity types for offline sync queue tracking.
 *
 * Defines which entity types can be queued for synchronization with the backend server.
 * Used by SyncQueueEntity to track pending CREATE/UPDATE/DELETE operations.
 *
 * ## Entity Types
 * - **PAGE**: Page entity with blocks
 * - **BLOCK**: Individual content block within page
 * - **SPACE**: Organizational space within workspace
 * - **PROJECT**: Project with tasks and issues
 * - **FAVORITE**: User favorite for quick access
 * - **DATABASE_VIEW**: Database view configuration
 *
 * ## Sync Queue Workflow
 * ```
 * User Edit → Write to Room → Queue to SyncQueueEntity
 *                                   ↓
 *                          (entityType = PAGE/BLOCK/etc.)
 *                                   ↓
 *                          Periodic sync worker
 *                                   ↓
 *                          Send API request
 *                                   ↓
 *                  Success: Delete from queue, mark SYNCED
 *                  Failure: Increment retry_count, exponential backoff
 * ```
 *
 * ## Usage Example
 * ```kotlin
 * val queueItem = SyncQueueEntity(
 *     entityType = SyncEntityType.PAGE,
 *     entityId = "page-123",
 *     operation = SyncOperation.UPDATE,
 *     payload = json.encodeToString(pageEntity),
 *     status = SyncStatus.PENDING_SYNC,
 *     // ... other fields
 * )
 * ```
 *
 * @see SyncQueueEntity
 * @see SyncOperation
 */
package com.daylink.app.data.local.enums

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class SyncEntityType {
    /** Page entity with blocks */
    @SerialName("page")
    PAGE,

    /** Individual content block within page */
    @SerialName("block")
    BLOCK,

    /** Organizational space within workspace */
    @SerialName("space")
    SPACE,

    /** Project with tasks and issues */
    @SerialName("project")
    PROJECT,

    /** User favorite for quick access */
    @SerialName("favorite")
    FAVORITE,

    /** Database view configuration */
    @SerialName("database_view")
    DATABASE_VIEW
}
