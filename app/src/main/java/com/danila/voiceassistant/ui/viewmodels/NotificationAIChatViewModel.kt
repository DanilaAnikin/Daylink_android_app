// ui/viewmodels/NotificationAIChatViewModel.kt
package com.danila.voiceassistant.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.domain.usecases.ProcessAIChatCommandUseCase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.Instant
import javax.inject.Inject

/**
 * ViewModel for AI chat interface to adjust notification settings
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 8 - User Story 6: Adjust Rules via AI Chat (T105, T109, T110)
 *
 * **Responsibilities**:
 * - Manage chat message history (user + AI messages)
 * - Handle command sending to ProcessAIChatCommandUseCase
 * - Display confirmation messages from AI
 * - Handle clarifying questions workflow
 * - Manage loading state during command processing
 * - Display error messages
 *
 * **State Management**:
 * - messages: List of ChatMessage (user/AI/system messages)
 * - currentInput: Current text in input field
 * - isLoading: Command processing in progress
 * - errorMessage: Error message to display (null if no error)
 *
 * **Message Flow**:
 * 1. User types command → sendCommand()
 * 2. Add user message to history
 * 3. Call ProcessAIChatCommandUseCase
 * 4. Add AI response to history (confirmation or clarifying questions)
 * 5. If clarifying questions → wait for user response → send follow-up
 *
 * **UI Updates**:
 * - Settings updates shown as system messages with checkmark
 * - Clarifying questions shown as AI messages
 * - Errors shown as error messages
 */
@HiltViewModel
class NotificationAIChatViewModel @Inject constructor(
    private val processAIChatCommandUseCase: ProcessAIChatCommandUseCase
) : ViewModel() {

    // State flows
    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _currentInput = MutableStateFlow("")
    val currentInput: StateFlow<String> = _currentInput.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var currentWorkspaceId: String? = null

    init {
        // Add welcome message
        addSystemMessage("Ask me to adjust your notification settings")
    }

    /**
     * Set workspace ID for commands
     *
     * Should be called when screen is initialized with workspace context.
     *
     * @param workspaceId Workspace UUID
     */
    fun setWorkspace(workspaceId: String) {
        if (currentWorkspaceId != workspaceId) {
            currentWorkspaceId = workspaceId
            Timber.d("Workspace set for AI chat: $workspaceId")

            // Clear messages when switching workspaces
            _messages.value = emptyList()
            addSystemMessage("Ask me to adjust your notification settings for this workspace")
        }
    }

    /**
     * Update current input text
     *
     * @param text New input text
     */
    fun updateInput(text: String) {
        _currentInput.value = text
    }

    /**
     * Send command to AI
     *
     * **Phase 8 (T109)**: Command sending implementation
     * 1. Add user message to history
     * 2. Call ProcessAIChatCommandUseCase
     * 3. Add AI confirmation to history
     * 4. Show error if command failed
     * 5. Display settings updates as system messages
     *
     * @param command Natural language command (uses currentInput if null)
     */
    fun sendCommand(command: String? = null) {
        val workspaceId = currentWorkspaceId
        if (workspaceId == null) {
            Timber.w("Cannot send command: No workspace set")
            _errorMessage.value = "No workspace selected"
            return
        }

        val commandText = command ?: _currentInput.value.trim()
        if (commandText.isEmpty()) {
            Timber.w("Cannot send empty command")
            return
        }

        Timber.d("Sending AI chat command (workspace=$workspaceId, command='$commandText')")

        // Add user message to history
        addUserMessage(commandText)

        // Clear input field
        _currentInput.value = ""

        // Clear previous error
        _errorMessage.value = null

        // Process command
        viewModelScope.launch {
            _isLoading.value = true

            try {
                val result = processAIChatCommandUseCase.execute(workspaceId, commandText)

                if (result.isSuccess) {
                    val response = result.getOrThrow()
                    handleCommandResponse(response)
                } else {
                    val error = result.exceptionOrNull()
                    Timber.e(error, "Failed to process AI chat command")
                    _errorMessage.value = error?.message ?: "Failed to process command"
                    addErrorMessage("Failed to process command: ${error?.message ?: "Unknown error"}")
                    FirebaseCrashlytics.getInstance().recordException(error ?: Exception("Unknown AI chat error"))
                }
            } catch (e: Exception) {
                Timber.e(e, "Exception during AI chat command processing")
                _errorMessage.value = e.message ?: "Failed to process command"
                addErrorMessage("Failed to process command: ${e.message ?: "Unknown error"}")
                FirebaseCrashlytics.getInstance().recordException(e)
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Handle command response from use case
     *
     * **Phase 8 (T109, T110, T112)**: Response handling
     * - Add AI confirmation message
     * - Display clarifying questions (if any)
     * - Show settings update indicators
     *
     * @param response AI chat command response
     */
    private fun handleCommandResponse(response: ProcessAIChatCommandUseCase.AIChatCommandResponse) {
        Timber.d("Handling AI chat response (hasUpdates=${response.updates != null}, hasClarifyingQuestions=${response.clarifyingQuestions.isNotEmpty()})")

        // Add AI confirmation message
        addAIMessage(response.confirmationMessage)

        // Display clarifying questions (Phase 8 - T110)
        if (response.clarifyingQuestions.isNotEmpty()) {
            response.clarifyingQuestions.forEach { question ->
                addAIMessage(question)
            }
        }

        // Display settings updates (Phase 8 - T112)
        response.updates?.let { updates ->
            displaySettingsUpdates(updates)
        }
    }

    /**
     * Display settings updates as system messages
     *
     * **Phase 8 (T112)**: Settings update indicators
     * Shows checkmark with description of what changed.
     *
     * Examples:
     * - "✓ Filtering rules updated: Facebook added to blacklist"
     * - "✓ Forwarding settings updated: Mobile voice enabled"
     * - "✓ AI agent settings updated: Custom prompt configured"
     *
     * @param updates Settings updates from AI response
     */
    private fun displaySettingsUpdates(updates: ProcessAIChatCommandUseCase.SettingsUpdates) {
        updates.filteringRules?.let { rules ->
            val description = buildFilteringRulesDescription(rules)
            addSystemMessage("✓ Filtering rules updated: $description", isSettingsUpdate = true)
        }

        updates.forwardingSettings?.let { settings ->
            val description = buildForwardingSettingsDescription(settings)
            addSystemMessage("✓ Forwarding settings updated: $description", isSettingsUpdate = true)
        }

        updates.aiAgentSettings?.let { settings ->
            val description = buildAIAgentSettingsDescription(settings)
            addSystemMessage("✓ AI agent settings updated: $description", isSettingsUpdate = true)
        }
    }

    /**
     * Build human-readable description of filtering rules changes
     */
    private fun buildFilteringRulesDescription(rules: com.daylink.app.domain.models.FilteringRules): String {
        val parts = mutableListOf<String>()

        if (rules.appBlacklist.isNotEmpty()) {
            parts.add("${rules.appBlacklist.size} app(s) blacklisted")
        }
        if (rules.appWhitelist.isNotEmpty()) {
            parts.add("${rules.appWhitelist.size} app(s) whitelisted")
        }
        if (rules.textBlacklist.isNotEmpty()) {
            parts.add("${rules.textBlacklist.size} text pattern(s) blacklisted")
        }
        if (rules.textWhitelist.isNotEmpty()) {
            parts.add("${rules.textWhitelist.size} text pattern(s) whitelisted")
        }
        if (!rules.filteringEnabled) {
            parts.add("filtering disabled")
        }

        return parts.joinToString(", ").ifEmpty { "rules updated" }
    }

    /**
     * Build human-readable description of forwarding settings changes
     */
    private fun buildForwardingSettingsDescription(settings: com.daylink.app.domain.models.ForwardingSettings): String {
        val enabledChannels = mutableListOf<String>()

        if (settings.mobileNotificationEnabled) enabledChannels.add("mobile notification")
        if (settings.mobileVoiceEnabled) enabledChannels.add("mobile voice")
        if (settings.browserEnabled) enabledChannels.add("browser")

        return if (enabledChannels.isNotEmpty()) {
            "enabled ${enabledChannels.joinToString(", ")}"
        } else {
            "all channels disabled"
        }
    }

    /**
     * Build human-readable description of AI agent settings changes
     */
    private fun buildAIAgentSettingsDescription(settings: com.daylink.app.domain.models.AIAgentSettings): String {
        return if (settings.aiAgentEnabled) {
            "AI agent enabled with custom prompt"
        } else {
            "AI agent disabled"
        }
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _errorMessage.value = null
    }

    // ============================================================
    // Message Management
    // ============================================================

    /**
     * Add user message to chat history
     */
    private fun addUserMessage(text: String) {
        val message = ChatMessage(
            id = generateMessageId(),
            type = ChatMessageType.USER,
            text = text,
            timestamp = Instant.now()
        )
        _messages.value = _messages.value + message
        Timber.d("Added user message: $text")
    }

    /**
     * Add AI message to chat history
     */
    private fun addAIMessage(text: String) {
        val message = ChatMessage(
            id = generateMessageId(),
            type = ChatMessageType.AI,
            text = text,
            timestamp = Instant.now()
        )
        _messages.value = _messages.value + message
        Timber.d("Added AI message: $text")
    }

    /**
     * Add system message to chat history
     *
     * @param text Message text
     * @param isSettingsUpdate True if this is a settings update indicator (Phase 8 - T112)
     */
    private fun addSystemMessage(text: String, isSettingsUpdate: Boolean = false) {
        val message = ChatMessage(
            id = generateMessageId(),
            type = if (isSettingsUpdate) ChatMessageType.SETTINGS_UPDATE else ChatMessageType.SYSTEM,
            text = text,
            timestamp = Instant.now()
        )
        _messages.value = _messages.value + message
        Timber.d("Added system message: $text (isSettingsUpdate=$isSettingsUpdate)")
    }

    /**
     * Add error message to chat history
     */
    private fun addErrorMessage(text: String) {
        val message = ChatMessage(
            id = generateMessageId(),
            type = ChatMessageType.ERROR,
            text = text,
            timestamp = Instant.now()
        )
        _messages.value = _messages.value + message
        Timber.w("Added error message: $text")
    }

    /**
     * Generate unique message ID
     */
    private fun generateMessageId(): String {
        return "msg_${System.currentTimeMillis()}_${(0..999).random()}"
    }

    // ============================================================
    // Data Classes
    // ============================================================

    /**
     * Chat message model
     *
     * @property id Unique message ID
     * @property type Message type (user, AI, system, error, settings update)
     * @property text Message text content
     * @property timestamp Message timestamp
     */
    data class ChatMessage(
        val id: String,
        val type: ChatMessageType,
        val text: String,
        val timestamp: Instant
    )

    /**
     * Chat message types
     *
     * - USER: Message from user (right-aligned, blue background)
     * - AI: Message from AI (left-aligned, gray background)
     * - SYSTEM: System message (centered, italic)
     * - ERROR: Error message (centered, red text)
     * - SETTINGS_UPDATE: Settings update indicator (centered, green checkmark)
     */
    enum class ChatMessageType {
        USER,
        AI,
        SYSTEM,
        ERROR,
        SETTINGS_UPDATE
    }
}
