// data/local/entities/WorkspaceMembershipEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Room entity for workspace membership (organizational workspaces)
 * 
 * Links users to workspaces with role-based permissions.
 * Composite primary key ensures one role per user per workspace.
 * Table: workspace_memberships
 */
@Entity(
    tableName = "workspace_memberships",
    primaryKeys = ["workspace_id", "user_id"],
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["workspace_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["workspace_id"])
    ]
)
data class WorkspaceMembershipEntity(
    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,

    @ColumnInfo(name = "user_id")
    val userId: String,

    @ColumnInfo(name = "role")
    val role: String, // "owner", "admin", "editor", "viewer"

    @ColumnInfo(name = "joined_at")
    val joinedAt: Long
)
