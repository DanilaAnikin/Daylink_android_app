/**
 * Sync status values for offline-first synchronization tracking.
 *
 * Tracks the synchronization state of entities with the backend server.
 * Used in conjunction with SyncQueueEntity for offline edit queue management.
 *
 * ## Status Values
 * - **SYNCED**: Entity is fully synchronized with server
 * - **PENDING_SYNC**: Entity has local changes queued for sync
 * - **SYNC_FAILED**: Sync failed after max retries (3 attempts)
 * - **LOCAL_ONLY**: Entity created offline, not yet synced
 *
 * ## State Transitions
 * ```
 * LOCAL_ONLY → PENDING_SYNC → SYNCED
 *                          ↓
 *                    SYNC_FAILED
 *                          ↓
 *                   (manual retry)
 *                          ↓
 *                    PENDING_SYNC
 * ```
 *
 * ## Usage Example
 * ```kotlin
 * val page = PageEntity(
 *     id = "page-123",
 *     title = "Meeting Notes",
 *     syncStatus = SyncStatus.LOCAL_ONLY,
 *     // ... other fields
 * )
 *
 * // After queuing for sync
 * page.copy(syncStatus = SyncStatus.PENDING_SYNC)
 *
 * // After successful sync
 * page.copy(syncStatus = SyncStatus.SYNCED)
 * ```
 *
 * @see SyncQueueEntity
 * @see PageEntity
 * @see SpaceEntity
 */
package com.daylink.app.data.local.enums

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class SyncStatus {
    /** Entity is fully synchronized with server */
    @SerialName("synced")
    SYNCED,

    /** Entity has local changes queued for sync */
    @SerialName("pending_sync")
    PENDING_SYNC,

    /** Sync failed after max retries (3 attempts) */
    @SerialName("sync_failed")
    SYNC_FAILED,

    /** Entity created offline, not yet synced */
    @SerialName("local_only")
    LOCAL_ONLY,

    /** Sync conflict detected, requires manual resolution */
    @SerialName("conflict")
    CONFLICT
}
