// data/local/entities/WorkspaceEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity for organizational workspaces
 * 
 * Represents an organizational workspace containing projects, issues, and members.
 * Table: workspaces
 */
@Entity(tableName = "workspaces")
data class WorkspaceEntity(
    @PrimaryKey
    val id: String,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "icon")
    val icon: String? = null, // Emoji icon for workspace (e.g., "🏢", "📁")

    @ColumnInfo(name = "storage_quota_gb")
    val storageQuotaGb: Double,

    @ColumnInfo(name = "owner_id")
    val ownerId: String,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "is_archived")
    val isArchived: Boolean,

    @ColumnInfo(name = "is_personal")
    val isPersonal: Boolean = false, // Whether workspace is user's personal workspace

    @ColumnInfo(name = "last_fetched_at")
    val lastFetchedAt: Long? = null // T071: Cache TTL timestamp (5 minutes)
)
