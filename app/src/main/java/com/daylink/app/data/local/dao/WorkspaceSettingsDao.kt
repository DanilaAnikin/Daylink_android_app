// data/local/dao/WorkspaceSettingsDao.kt
package com.daylink.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.daylink.app.data.local.entities.AIAgentSettingsEntity
import com.daylink.app.data.local.entities.FilteringRulesEntity
import com.daylink.app.data.local.entities.ForwardingSettingsEntity

/**
 * Room DAO for workspace-level notification settings
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T016)
 *
 * Manages notification configuration at workspace level:
 * - Filtering rules (app/text whitelist/blacklist)
 * - Forwarding settings (channel enable/disable)
 * - AI agent settings (system prompt)
 *
 * **Primary Operations**:
 * - getFilteringRules/updateFilteringRules: App/text whitelist/blacklist
 * - getForwardingSettings/updateForwardingSettings: Channel forwarding config
 * - getAIAgentSettings/updateAIAgentSettings: AI processing config
 *
 * **Cache Strategy**:
 * - Settings cached locally for offline access
 * - Updated via backend API sync
 * - No TTL (settings change infrequently)
 *
 * **Relationships**:
 * - One-to-One with WorkspaceEntity (workspaceId)
 * - Each workspace has one set of filtering/forwarding/AI settings
 *
 * @see FilteringRulesEntity Filtering configuration
 * @see ForwardingSettingsEntity Forwarding configuration
 * @see AIAgentSettingsEntity AI agent configuration
 */
@Dao
interface WorkspaceSettingsDao {

    // ============================================================
    // Filtering Rules Operations
    // ============================================================

    /**
     * Get filtering rules for workspace
     *
     * Returns null if no filtering rules configured (use defaults).
     *
     * @param workspaceId Workspace UUID
     * @return Filtering rules entity or null
     */
    @Query("""
        SELECT * FROM filtering_rules
        WHERE workspace_id = :workspaceId
        LIMIT 1
    """)
    suspend fun getFilteringRules(workspaceId: String): FilteringRulesEntity?

    /**
     * Insert filtering rules for workspace
     *
     * @param rules Filtering rules entity
     * @return Row ID (not used since primary key is workspaceId)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFilteringRules(rules: FilteringRulesEntity): Long

    /**
     * Update filtering rules for workspace
     *
     * @param rules Updated filtering rules entity
     */
    @Update
    suspend fun updateFilteringRules(rules: FilteringRulesEntity)

    /**
     * Delete filtering rules for workspace
     *
     * @param workspaceId Workspace UUID
     */
    @Query("""
        DELETE FROM filtering_rules
        WHERE workspace_id = :workspaceId
    """)
    suspend fun deleteFilteringRules(workspaceId: String)

    // ============================================================
    // Forwarding Settings Operations
    // ============================================================

    /**
     * Get forwarding settings for workspace
     *
     * Returns null if no forwarding settings configured (use defaults).
     *
     * @param workspaceId Workspace UUID
     * @return Forwarding settings entity or null
     */
    @Query("""
        SELECT * FROM forwarding_settings
        WHERE workspace_id = :workspaceId
        LIMIT 1
    """)
    suspend fun getForwardingSettings(workspaceId: String): ForwardingSettingsEntity?

    /**
     * Insert forwarding settings for workspace
     *
     * @param settings Forwarding settings entity
     * @return Row ID (not used since primary key is workspaceId)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertForwardingSettings(settings: ForwardingSettingsEntity): Long

    /**
     * Update forwarding settings for workspace
     *
     * @param settings Updated forwarding settings entity
     */
    @Update
    suspend fun updateForwardingSettings(settings: ForwardingSettingsEntity)

    /**
     * Delete forwarding settings for workspace
     *
     * @param workspaceId Workspace UUID
     */
    @Query("""
        DELETE FROM forwarding_settings
        WHERE workspace_id = :workspaceId
    """)
    suspend fun deleteForwardingSettings(workspaceId: String)

    // ============================================================
    // AI Agent Settings Operations
    // ============================================================

    /**
     * Get AI agent settings for workspace
     *
     * Returns null if no AI agent settings configured (use defaults).
     *
     * @param workspaceId Workspace UUID
     * @return AI agent settings entity or null
     */
    @Query("""
        SELECT * FROM ai_agent_settings
        WHERE workspace_id = :workspaceId
        LIMIT 1
    """)
    suspend fun getAIAgentSettings(workspaceId: String): AIAgentSettingsEntity?

    /**
     * Insert AI agent settings for workspace
     *
     * @param settings AI agent settings entity
     * @return Row ID (not used since primary key is workspaceId)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAIAgentSettings(settings: AIAgentSettingsEntity): Long

    /**
     * Update AI agent settings for workspace
     *
     * @param settings Updated AI agent settings entity
     */
    @Update
    suspend fun updateAIAgentSettings(settings: AIAgentSettingsEntity)

    /**
     * Delete AI agent settings for workspace
     *
     * @param workspaceId Workspace UUID
     */
    @Query("""
        DELETE FROM ai_agent_settings
        WHERE workspace_id = :workspaceId
    """)
    suspend fun deleteAIAgentSettings(workspaceId: String)

    // ============================================================
    // Bulk Operations (for testing/debugging)
    // ============================================================

    /**
     * Get all workspace IDs with filtering rules configured
     *
     * @return List of workspace UUIDs
     */
    @Query("""
        SELECT workspace_id FROM filtering_rules
    """)
    suspend fun getAllWorkspaceIdsWithFilteringRules(): List<String>

    /**
     * Get all workspace IDs with forwarding settings configured
     *
     * @return List of workspace UUIDs
     */
    @Query("""
        SELECT workspace_id FROM forwarding_settings
    """)
    suspend fun getAllWorkspaceIdsWithForwardingSettings(): List<String>

    /**
     * Get all workspace IDs with AI agent settings configured
     *
     * @return List of workspace UUIDs
     */
    @Query("""
        SELECT workspace_id FROM ai_agent_settings
    """)
    suspend fun getAllWorkspaceIdsWithAIAgentSettings(): List<String>

    /**
     * Delete all settings for workspace (cascade cleanup)
     *
     * Used when workspace is deleted or reset.
     *
     * @param workspaceId Workspace UUID
     */
    @Transaction
    suspend fun deleteAllSettingsForWorkspace(workspaceId: String) {
        deleteFilteringRules(workspaceId)
        deleteForwardingSettings(workspaceId)
        deleteAIAgentSettings(workspaceId)
    }
}
