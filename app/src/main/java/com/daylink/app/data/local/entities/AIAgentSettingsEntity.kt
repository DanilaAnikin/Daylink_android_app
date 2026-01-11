// data/local/entities/AIAgentSettingsEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Room entity for workspace-level AI notification agent configuration
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T012)
 *
 * Stores AI agent enabled status and custom system prompt for notification processing.
 *
 * **Validation**:
 * - systemPrompt length ≤ 2000 characters
 * - If aiAgentEnabled = true, systemPrompt must not be empty
 *
 * **Default System Prompt**:
 * ```
 * Summarize notifications concisely while preserving key information.
 * Mark urgent items with [URGENT] prefix.
 * Filter out spam and promotional content.
 * ```
 *
 * **Relationships**:
 * - One-to-One with WorkspaceEntity (workspaceId)
 *
 * @see WorkspaceEntity Parent workspace
 * @see WorkspaceSettingsDao DAO for settings operations
 */
@Entity(
    tableName = "ai_agent_settings",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["workspace_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class AIAgentSettingsEntity(
    /**
     * Foreign key to workspaces.id (UUID format)
     */
    @PrimaryKey
    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,

    /**
     * Whether AI agent processes notifications
     *
     * Default: false (opt-in feature)
     */
    @ColumnInfo(name = "ai_agent_enabled")
    val aiAgentEnabled: Boolean = false,

    /**
     * Custom instructions for AI notification processing
     *
     * Max length: 2000 characters
     * Default: "" (empty string)
     *
     * Example:
     * ```
     * Summarize notifications concisely while preserving key information.
     * Mark urgent items with [URGENT] prefix.
     * Filter out spam and promotional content.
     * ```
     */
    @ColumnInfo(name = "system_prompt")
    val systemPrompt: String = "",

    /**
     * Last update timestamp (Unix milliseconds)
     */
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
