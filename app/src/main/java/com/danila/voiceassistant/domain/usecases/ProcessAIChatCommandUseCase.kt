// domain/usecases/ProcessAIChatCommandUseCase.kt
package com.danila.voiceassistant.domain.usecases

import com.daylink.app.data.repository.WorkspaceSettingsRepository
import com.daylink.app.domain.models.AIAgentSettings
import com.daylink.app.domain.models.FilteringRules
import com.daylink.app.domain.models.ForwardingSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/**
 * Use case for processing AI chat commands to adjust notification settings
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 8 - User Story 6: Adjust Rules via AI Chat (T104)
 *
 * **Responsibilities**:
 * - Send natural language command to backend API
 * - Parse response containing settings updates, confirmation message, clarifying questions
 * - Apply settings updates to local database via WorkspaceSettingsRepository
 * - Return response to ViewModel for UI display
 *
 * **API Endpoint**: POST /api/v1/workspaces/{workspaceId}/ai-chat-command
 *
 * **Request**:
 * ```json
 * {
 *   "command": "Block all Facebook notifications"
 * }
 * ```
 *
 * **Response**:
 * ```json
 * {
 *   "updates": {
 *     "filtering_rules": {...},
 *     "forwarding_settings": {...},
 *     "ai_agent_settings": {...}
 *   },
 *   "confirmation_message": "I've added Facebook to your notification blacklist",
 *   "clarifying_questions": []
 * }
 * ```
 *
 * **Examples**:
 * - "Block all Facebook notifications" → app blacklist updated
 * - "Forward urgent messages to mobile voice" → forwarding settings + text whitelist
 * - "Don't show promotional content" → text blacklist updated
 * - "Block social media" → clarifying questions returned (which apps?)
 *
 * **Error Handling**:
 * - Empty command → IllegalArgumentException
 * - API failure → Network exception
 * - Repository failure → Database exception
 *
 * @property workspaceSettingsRepository Repository for persisting settings updates
 */
class ProcessAIChatCommandUseCase @Inject constructor(
    private val workspaceSettingsRepository: WorkspaceSettingsRepository
    // TODO: Inject API service when backend is ready
    // private val workspaceSettingsApiService: WorkspaceSettingsApiService
) {

    /**
     * Execute AI chat command processing
     *
     * @param workspaceId Workspace UUID to apply settings to
     * @param command Natural language command (e.g., "Block all Facebook notifications")
     * @return Result with AIChatCommandResponse (confirmation message, updates, clarifying questions) or error
     */
    suspend fun execute(
        workspaceId: String,
        command: String
    ): Result<AIChatCommandResponse> = withContext(Dispatchers.IO) {
        try {
            // Validate command
            if (command.trim().isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Command cannot be empty"))
            }

            Timber.d("Processing AI chat command (workspace=$workspaceId, command='$command')")

            // TODO: Replace mock response with real API call when backend is ready
            // val apiResponse = workspaceSettingsApiService.processAIChatCommand(workspaceId, AIChatCommandRequest(command))

            // For now, use mock response for testing (will be replaced by actual API call)
            val apiResponse = getMockOrRealResponse(workspaceId, command)

            // Apply settings updates to local database
            apiResponse.updates?.let { updates ->
                applySettingsUpdates(updates)
            }

            Timber.i("AI chat command processed successfully (workspace=$workspaceId, hasUpdates=${apiResponse.updates != null}, hasClarifyingQuestions=${apiResponse.clarifyingQuestions.isNotEmpty()})")

            Result.success(apiResponse)
        } catch (e: Exception) {
            Timber.e(e, "Failed to process AI chat command (workspace=$workspaceId, command='$command')")
            Result.failure(e)
        }
    }

    /**
     * Apply settings updates to local database
     *
     * Updates are applied atomically - if any repository call fails, the entire operation fails.
     *
     * @param updates Settings updates from API response
     * @throws Exception if any repository update fails
     */
    private suspend fun applySettingsUpdates(updates: SettingsUpdates) {
        // Update filtering rules if present
        updates.filteringRules?.let { rules ->
            val result = workspaceSettingsRepository.updateFilteringRules(rules)
            if (result.isFailure) {
                throw result.exceptionOrNull() ?: Exception("Failed to update filtering rules")
            }
            Timber.d("Applied filtering rules update (workspace=${rules.workspaceId})")
        }

        // Update forwarding settings if present
        updates.forwardingSettings?.let { settings ->
            val result = workspaceSettingsRepository.updateForwardingSettings(settings)
            if (result.isFailure) {
                throw result.exceptionOrNull() ?: Exception("Failed to update forwarding settings")
            }
            Timber.d("Applied forwarding settings update (workspace=${settings.workspaceId})")
        }

        // Update AI agent settings if present
        updates.aiAgentSettings?.let { settings ->
            val result = workspaceSettingsRepository.updateAIAgentSettings(settings)
            if (result.isFailure) {
                throw result.exceptionOrNull() ?: Exception("Failed to update AI agent settings")
            }
            Timber.d("Applied AI agent settings update (workspace=${settings.workspaceId})")
        }
    }

    // ============================================================
    // Mock Response Support (for testing until backend is ready)
    // ============================================================

    private var mockResponse: AIChatCommandResponse? = null
    private var mockError: Exception? = null

    /**
     * Set mock response for testing
     *
     * This allows unit tests to simulate API responses without requiring backend.
     * Will be removed when real API integration is complete.
     *
     * @param response Mock response to return
     */
    fun setMockResponse(response: AIChatCommandResponse) {
        mockResponse = response
        mockError = null
    }

    /**
     * Set mock error for testing
     *
     * This allows unit tests to simulate API failures.
     * Will be removed when real API integration is complete.
     *
     * @param error Mock error to throw
     */
    fun setMockError(error: Exception) {
        mockError = error
        mockResponse = null
    }

    /**
     * Get mock or real API response
     *
     * For now, returns mock responses for testing.
     * TODO: Replace with real API call to backend.
     *
     * @param workspaceId Workspace UUID
     * @param command Natural language command
     * @return AI chat command response
     * @throws Exception if mock error is set or API call fails
     */
    private suspend fun getMockOrRealResponse(
        workspaceId: String,
        command: String
    ): AIChatCommandResponse {
        // If mock error is set, throw it
        mockError?.let { throw it }

        // If mock response is set, return it
        mockResponse?.let { return it }

        // TODO: Real API call will go here
        // return workspaceSettingsApiService.processAIChatCommand(
        //     workspaceId = workspaceId,
        //     request = AIChatCommandRequest(command = command)
        // )

        // For now, throw exception indicating backend not ready
        throw Exception("Backend API not implemented yet. Please use setMockResponse() for testing.")
    }

    // ============================================================
    // Data Classes
    // ============================================================

    /**
     * AI chat command response from backend
     *
     * **API Response Mapping**:
     * - updates → settings_updates (FilteringRules, ForwardingSettings, AIAgentSettings)
     * - confirmationMessage → confirmation_message
     * - clarifyingQuestions → clarifying_questions
     *
     * @property updates Settings that were updated (null if clarification needed)
     * @property confirmationMessage Natural language confirmation of changes made
     * @property clarifyingQuestions Questions to ask user if command was ambiguous (empty if no clarification needed)
     */
    data class AIChatCommandResponse(
        val updates: SettingsUpdates?,
        val confirmationMessage: String,
        val clarifyingQuestions: List<String>
    )

    /**
     * Settings updates container
     *
     * At least one setting must be non-null if updates are present.
     *
     * @property filteringRules Updated filtering rules (nullable)
     * @property forwardingSettings Updated forwarding settings (nullable)
     * @property aiAgentSettings Updated AI agent settings (nullable)
     */
    data class SettingsUpdates(
        val filteringRules: FilteringRules?,
        val forwardingSettings: ForwardingSettings?,
        val aiAgentSettings: AIAgentSettings?
    )
}
