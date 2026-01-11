package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.local.enums.ProjectStatus
import com.daylink.app.data.local.enums.Priority

/**
 * ProjectEntity - Local persistence for projects with offline-first caching
 *
 * Relationships:
 * - Belongs to Workspace (foreign key)
 * - Has many Tasks (one-to-many)
 *
 * Indexes:
 * - workspace_id - Filter projects by workspace
 * - status - Filter by status (Active/Archived)
 * - priority - Sort by priority
 * - updated_at - Sort by most recently updated
 */
@Entity(
    tableName = "projects",
    // NOTE: Foreign key to WorkspaceConversation removed - workspace_id comes from backend server
    // and may not exist in local workspace_conversations table during initial sync
    indices = [
        Index("workspace_id"),
        Index("status"),
        Index("priority"),
        Index("updated_at")
    ]
)
data class ProjectEntity(
    @PrimaryKey
    val id: String,  // UUID from server

    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,

    val title: String,
    val description: String?,

    @ColumnInfo(name = "status")
    val status: ProjectStatus,  // ACTIVE, ON_HOLD, COMPLETED, ARCHIVED

    @ColumnInfo(name = "priority")
    val priority: Priority,  // HIGH, MEDIUM, LOW

    val progress: Int,  // 0-100, calculated from task completion

    @ColumnInfo(name = "created_by_user_id")
    val createdByUserId: String,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,  // Unix timestamp (milliseconds)

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,

    // T153: Last synced timestamp for offline sync tracking
    @ColumnInfo(name = "last_synced_at")
    val lastSyncedAt: Long? = null  // Unix timestamp (milliseconds), null if never synced
)
