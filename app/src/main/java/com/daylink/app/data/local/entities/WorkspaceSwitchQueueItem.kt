package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * WorkspaceSwitchQueueItem - Room entity for queuing workspace/space switches during offline periods
 *
 * Part of Feature 019 Phase 7 (T077) - Offline Support and Sync
 *
 * **Purpose**:
 * When user switches workspace or space while offline, the switch is applied immediately to local
 * state for instant UI feedback. However, we also queue the switch operation for background sync
 * when network returns. This ensures server-side state stays synchronized with client state.
 *
 * **Queue Processing**:
 * - Items processed in FIFO order (oldest first) by WorkspaceSwitchSyncWorker
 * - Exponential backoff on retry: 1s, 2s, 4s, 8s, 16s (max)
 * - Queue persists across app restarts via Room database
 * - Successful sync removes item from queue
 *
 * **Acceptance Criteria** (NFR-003):
 * - Queue survives app restart
 * - Exponential backoff prevents network spam
 * - FIFO processing ensures correct order of operations
 *
 * @property id Unique queue item ID (UUID)
 * @property workspaceId Workspace ID being switched to
 * @property spaceId Space ID being switched to (null for workspace-only switch)
 * @property timestamp Creation timestamp for FIFO ordering
 * @property retryCount Number of sync attempts made (for exponential backoff)
 * @property nextRetryAt Timestamp when next retry should occur (based on exponential backoff)
 */
@Entity(tableName = "workspace_switch_queue")
data class WorkspaceSwitchQueueItem(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),

    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,

    @ColumnInfo(name = "space_id")
    val spaceId: String? = null,

    @ColumnInfo(name = "timestamp")
    val timestamp: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "retry_count")
    val retryCount: Int = 0,

    @ColumnInfo(name = "next_retry_at")
    val nextRetryAt: Long = 0L
)
