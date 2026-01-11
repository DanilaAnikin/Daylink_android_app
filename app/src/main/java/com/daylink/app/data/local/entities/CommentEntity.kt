package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverters
import com.daylink.app.data.local.database.Converters

/**
 * CommentEntity - Threaded comments on issues or projects with @mentions support
 *
 * Relationships:
 * - Belongs to Workspace (foreign key) - Feature 019
 * - Belongs to Issue OR Project (polymorphic, exactly one non-null foreign key)
 * - Created by User
 * - Mentions Users (triggers push notifications)
 *
 * Indexes:
 * - workspace_id - Critical for data isolation (Feature 019)
 * - issue_id - Query comments for issue
 * - project_id - Query comments for project
 * - user_id - Filter comments by author
 * - created_at - Sort chronologically
 *
 * Business Rules:
 * - Markdown rendering for rich text (bold, italics, lists, code blocks)
 * - @mentions extracted client-side and stored in mentions array
 * - Push notification sent to mentioned users via FCM
 */
@Entity(
    tableName = "comments",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["workspace_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = IssueEntity::class,
            parentColumns = ["id"],
            childColumns = ["issue_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["project_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("workspace_id"),      // NEW - Feature 019
        Index("issue_id"),
        Index("project_id"),
        Index("user_id"),
        Index("created_at")
    ]
)
data class CommentEntity(
    @PrimaryKey
    val id: String,

    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,                  // NEW - Feature 019: FK to WorkspaceEntity

    @ColumnInfo(name = "issue_id")
    val issueId: String?,  // Nullable: comment on issue OR project (not both)

    @ColumnInfo(name = "project_id")
    val projectId: String?,

    @ColumnInfo(name = "user_id")
    val userId: String,

    val content: String,  // Markdown text

    @ColumnInfo(name = "mentions")
    @TypeConverters(Converters::class)
    val mentions: List<String>,  // Array of mentioned user IDs (extracted from @mentions)

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)

/**
 * Extension function to convert CommentEntity to CommentResponse
 */
fun CommentEntity.toResponse(): com.daylink.app.data.remote.models.CommentResponse {
    return com.daylink.app.data.remote.models.CommentResponse(
        id = id,
        issueId = issueId,
        projectId = projectId,
        userId = userId,
        content = content,
        mentions = mentions,
        createdAt = java.time.Instant.ofEpochMilli(createdAt).toString(),
        updatedAt = java.time.Instant.ofEpochMilli(updatedAt).toString()
    )
}
