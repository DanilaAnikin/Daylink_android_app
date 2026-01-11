// domain/models/AIAgentSettings.kt
package com.daylink.app.domain.models

/**
 * Domain model for workspace AI notification agent settings
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T020)
 *
 * Configures AI processing for notifications with custom system prompt.
 *
 * **AI Processing**:
 * - Backend AI service processes notification message
 * - Custom system prompt (max 2000 chars)
 * - 10-second timeout
 * - Original message preserved
 * - Refactored message displayed
 *
 * @see com.daylink.app.data.local.entities.AIAgentSettingsEntity Database entity
 * @see com.daylink.app.data.repository.NotificationRepository AI processing logic
 */
data class AIAgentSettings(
    /**
     * Workspace UUID
     */
    val workspaceId: String,

    /**
     * Whether AI agent processes notifications
     * - true: Process all notifications with AI
     * - false: Skip AI processing
     */
    val aiAgentEnabled: Boolean = false,

    /**
     * Custom instructions for AI notification processing
     *
     * Example: "Summarize to one sentence and mark urgent with [URGENT]"
     * Max length: 2000 characters
     */
    val systemPrompt: String = "",

    /**
     * Last update timestamp (Unix milliseconds)
     */
    val updatedAt: Long
) {
    /**
     * Check if system prompt is valid
     * - Not empty when AI agent enabled
     * - Within max length (2000 chars)
     */
    val isSystemPromptValid: Boolean
        get() = if (aiAgentEnabled) {
            systemPrompt.isNotBlank() && systemPrompt.length <= 2000
        } else {
            true // No validation when disabled
        }

    /**
     * Get system prompt character count
     */
    val promptLength: Int
        get() = systemPrompt.length

    /**
     * Get remaining character count
     */
    val promptRemaining: Int
        get() = 2000 - systemPrompt.length

    companion object {
        /**
         * Default system prompt template
         */
        const val DEFAULT_SYSTEM_PROMPT = "Summarize notification to one concise sentence while preserving key information."

        /**
         * Max system prompt length
         */
        const val MAX_PROMPT_LENGTH = 2000

        /**
         * Create default AI agent settings (disabled with default prompt)
         */
        fun default(workspaceId: String): AIAgentSettings {
            return AIAgentSettings(
                workspaceId = workspaceId,
                aiAgentEnabled = false,
                systemPrompt = DEFAULT_SYSTEM_PROMPT,
                updatedAt = System.currentTimeMillis()
            )
        }
    }
}
