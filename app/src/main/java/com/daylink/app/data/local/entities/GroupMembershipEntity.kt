// data/local/entities/GroupMembershipEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Room entity for group chat membership
 * 
 * Renamed from WorkspaceMembership (chat) to avoid confusion with organizational workspace memberships.
 * Table: group_memberships (renamed from workspace_memberships in MIGRATION_13_14)
 */
@Entity(
    tableName = "group_memberships",
    primaryKeys = ["group_id", "user_id"],
    foreignKeys = [
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["group_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["group_id"]),
        Index(value = ["user_id"])
    ]
)
data class GroupMembershipEntity(
    @ColumnInfo(name = "group_id")
    val groupId: String,

    @ColumnInfo(name = "user_id")
    val userId: String,

    @ColumnInfo(name = "role")
    val role: String, // "owner", "member"

    @ColumnInfo(name = "joined_at")
    val joinedAt: Long
)
