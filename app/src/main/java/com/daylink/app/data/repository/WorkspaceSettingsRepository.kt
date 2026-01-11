// data/repository/WorkspaceSettingsRepository.kt
package com.daylink.app.data.repository

import com.daylink.app.data.local.dao.WorkspaceSettingsDao
import com.daylink.app.data.local.entities.AIAgentSettingsEntity
import com.daylink.app.data.local.entities.FilteringRulesEntity
import com.daylink.app.data.local.entities.ForwardingSettingsEntity
import com.daylink.app.domain.models.AIAgentSettings
import com.daylink.app.domain.models.FilteringRules
import com.daylink.app.domain.models.ForwardingSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for workspace notification settings
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 5 - User Story 3 - Configure Notification Filtering Rules (T073)
 *
 * **Responsibilities**:
 * - Fetch filtering/forwarding/AI settings from local database
 * - Save settings to local database
 * - Sync settings to backend API (deferred to later phases)
 * - Convert between entities and domain models
 *
 * **Data Flow**:
 * 1. getFilteringRules: DAO → Entity → Domain Model
 * 2. updateFilteringRules: Domain Model → Entity → DAO [→ API sync]
 * 3. getForwardingSettings: DAO → Entity → Domain Model (T087)
 * 4. updateForwardingSettings: Domain Model → Entity → DAO [→ API sync] (T087)
 *
 * **Note**: Backend API sync is deferred to later phases. Currently only local persistence.
 *
 * @see WorkspaceSettingsDao Local database access
 * @see FilteringRules Domain model
 * @see FilteringRulesEntity Database entity
 * @see ForwardingSettings Domain model (T087)
 * @see ForwardingSettingsEntity Database entity (T087)
 */
@Singleton
class WorkspaceSettingsRepository @Inject constructor(
    private val workspaceSettingsDao: WorkspaceSettingsDao
    // TODO: Inject WorkspaceSettingsApiService when backend API is ready
    // private val workspaceSettingsApiService: WorkspaceSettingsApiService
) {

    // ============================================================
    // Filtering Rules Operations
    // ============================================================

    /**
     * Get filtering rules for workspace
     *
     * Returns null if no rules configured (caller should use defaults).
     *
     * @param workspaceId Workspace UUID
     * @return FilteringRules domain model or null
     */
    suspend fun getFilteringRules(workspaceId: String): FilteringRules? = withContext(Dispatchers.IO) {
        try {
            val entity = workspaceSettingsDao.getFilteringRules(workspaceId)
                ?: return@withContext null

            // Convert entity to domain model
            val rules = FilteringRules(
                workspaceId = entity.workspaceId,
                filteringEnabled = entity.filteringEnabled,
                appWhitelist = parseJsonArray(entity.appWhitelist),
                appBlacklist = parseJsonArray(entity.appBlacklist),
                textWhitelist = parseJsonArray(entity.textWhitelist),
                textBlacklist = parseJsonArray(entity.textBlacklist),
                updatedAt = entity.updatedAt
            )

            Timber.d("Loaded filtering rules for workspace $workspaceId: enabled=${rules.filteringEnabled}")
            rules
        } catch (e: Exception) {
            Timber.e(e, "Failed to get filtering rules for workspace $workspaceId")
            null
        }
    }

    /**
     * Update filtering rules for workspace
     *
     * Saves to local database. Backend API sync will be added in later phases.
     *
     * @param rules Filtering rules domain model
     * @return Result indicating success or failure
     */
    suspend fun updateFilteringRules(rules: FilteringRules): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // Convert domain model to entity
            val entity = FilteringRulesEntity(
                workspaceId = rules.workspaceId,
                filteringEnabled = rules.filteringEnabled,
                appWhitelist = encodeJsonArray(rules.appWhitelist),
                appBlacklist = encodeJsonArray(rules.appBlacklist),
                textWhitelist = encodeJsonArray(rules.textWhitelist),
                textBlacklist = encodeJsonArray(rules.textBlacklist),
                updatedAt = rules.updatedAt
            )

            // Save to local database
            workspaceSettingsDao.insertFilteringRules(entity)

            Timber.i("Saved filtering rules for workspace ${rules.workspaceId}: enabled=${rules.filteringEnabled}")

            // TODO: Sync to backend API when available
            // try {
            //     workspaceSettingsApiService.updateFilteringRules(rules.workspaceId, toDto(rules))
            // } catch (apiError: Exception) {
            //     Timber.w(apiError, "Failed to sync filtering rules to backend (local save succeeded)")
            //     // Don't fail the operation if API sync fails - local data is source of truth
            // }

            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to update filtering rules for workspace ${rules.workspaceId}")
            Result.failure(e)
        }
    }

    // ============================================================
    // Forwarding Settings Operations (T087 - Phase 6)
    // ============================================================

    /**
     * Get forwarding settings for workspace
     *
     * Returns null if no settings configured (caller should use defaults).
     *
     * @param workspaceId Workspace UUID
     * @return ForwardingSettings domain model or null
     */
    suspend fun getForwardingSettings(workspaceId: String): ForwardingSettings? = withContext(Dispatchers.IO) {
        try {
            val entity = workspaceSettingsDao.getForwardingSettings(workspaceId)
                ?: return@withContext null

            // Convert entity to domain model
            val settings = ForwardingSettings(
                workspaceId = entity.workspaceId,
                mobileNotificationEnabled = entity.mobileNotificationEnabled,
                mobileVoiceEnabled = entity.mobileVoiceEnabled,
                browserEnabled = entity.browserEnabled,
                updatedAt = entity.updatedAt
            )

            Timber.d("Loaded forwarding settings for workspace $workspaceId")
            settings
        } catch (e: Exception) {
            Timber.e(e, "Failed to get forwarding settings for workspace $workspaceId")
            null
        }
    }

    /**
     * Update forwarding settings for workspace
     *
     * Saves to local database. Backend API sync will be added in later phases.
     *
     * **Validation**: At least one channel must be enabled (enforced in UI layer)
     *
     * @param settings Forwarding settings domain model
     * @return Result indicating success or failure
     */
    suspend fun updateForwardingSettings(settings: ForwardingSettings): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // Validate at least one channel enabled
            if (!settings.hasEnabledChannels) {
                val error = "At least one forwarding channel must be enabled"
                Timber.e(error)
                return@withContext Result.failure(IllegalArgumentException(error))
            }

            // Convert domain model to entity
            val entity = ForwardingSettingsEntity(
                workspaceId = settings.workspaceId,
                mobileNotificationEnabled = settings.mobileNotificationEnabled,
                mobileVoiceEnabled = settings.mobileVoiceEnabled,
                browserEnabled = settings.browserEnabled,
                updatedAt = settings.updatedAt
            )

            // Save to local database
            workspaceSettingsDao.insertForwardingSettings(entity)

            Timber.i("Saved forwarding settings for workspace ${settings.workspaceId}")

            // TODO: Sync to backend API when available
            // try {
            //     workspaceSettingsApiService.updateForwardingSettings(settings.workspaceId, toDto(settings))
            // } catch (apiError: Exception) {
            //     Timber.w(apiError, "Failed to sync forwarding settings to backend (local save succeeded)")
            //     // Don't fail the operation if API sync fails - local data is source of truth
            // }

            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to update forwarding settings for workspace ${settings.workspaceId}")
            Result.failure(e)
        }
    }

    // ============================================================
    // JSON Conversion Helpers
    // ============================================================

    /**
     * Parse JSON array string to list of strings
     *
     * Example: `["com.whatsapp", "com.slack"]` → `listOf("com.whatsapp", "com.slack")`
     *
     * @param jsonString JSON array string
     * @return List of strings (empty list if parsing fails)
     */
    private fun parseJsonArray(jsonString: String): List<String> {
        return try {
            val jsonArray = JSONArray(jsonString)
            List(jsonArray.length()) { jsonArray.getString(it) }
        } catch (e: Exception) {
            Timber.w(e, "Failed to parse JSON array: $jsonString")
            emptyList()
        }
    }

    /**
     * Encode list of strings to JSON array string
     *
     * Example: `listOf("com.whatsapp", "com.slack")` → `["com.whatsapp","com.slack"]`
     *
     * @param list List of strings
     * @return JSON array string
     */
    private fun encodeJsonArray(list: List<String>): String {
        return try {
            val jsonArray = JSONArray(list)
            jsonArray.toString()
        } catch (e: Exception) {
            Timber.w(e, "Failed to encode JSON array: $list")
            "[]"
        }
    }

    // ============================================================
    // AI Agent Settings Operations (T100 - Phase 7)
    // ============================================================

    /**
     * Get AI agent settings for workspace
     *
     * Returns null if no settings configured (caller should use defaults).
     *
     * @param workspaceId Workspace UUID
     * @return AIAgentSettings domain model or null
     */
    suspend fun getAIAgentSettings(workspaceId: String): AIAgentSettings? = withContext(Dispatchers.IO) {
        try {
            val entity = workspaceSettingsDao.getAIAgentSettings(workspaceId)
                ?: return@withContext null

            // Convert entity to domain model
            val settings = AIAgentSettings(
                workspaceId = entity.workspaceId,
                aiAgentEnabled = entity.aiAgentEnabled,
                systemPrompt = entity.systemPrompt,
                updatedAt = entity.updatedAt
            )

            Timber.d("Loaded AI agent settings for workspace $workspaceId: enabled=${settings.aiAgentEnabled}")
            settings
        } catch (e: Exception) {
            Timber.e(e, "Failed to get AI agent settings for workspace $workspaceId")
            null
        }
    }

    /**
     * Update AI agent settings for workspace
     *
     * Saves to local database. Backend API sync will be added in later phases.
     *
     * **Validation**: System prompt not empty when AI agent enabled (enforced in UI layer)
     *
     * @param settings AI agent settings domain model
     * @return Result indicating success or failure
     */
    suspend fun updateAIAgentSettings(settings: AIAgentSettings): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // Validate system prompt
            if (!settings.isSystemPromptValid) {
                val error = "Invalid AI agent settings: System prompt is required when AI agent is enabled"
                Timber.e(error)
                return@withContext Result.failure(IllegalArgumentException(error))
            }

            // Convert domain model to entity
            val entity = AIAgentSettingsEntity(
                workspaceId = settings.workspaceId,
                aiAgentEnabled = settings.aiAgentEnabled,
                systemPrompt = settings.systemPrompt,
                updatedAt = settings.updatedAt
            )

            // Save to local database
            workspaceSettingsDao.insertAIAgentSettings(entity)

            Timber.i("Saved AI agent settings for workspace ${settings.workspaceId}: enabled=${settings.aiAgentEnabled}")

            // TODO: Sync to backend API when available
            // try {
            //     workspaceSettingsApiService.updateAIAgentSettings(settings.workspaceId, toDto(settings))
            // } catch (apiError: Exception) {
            //     Timber.w(apiError, "Failed to sync AI agent settings to backend (local save succeeded)")
            //     // Don't fail the operation if API sync fails - local data is source of truth
            // }

            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to update AI agent settings for workspace ${settings.workspaceId}")
            Result.failure(e)
        }
    }
}
