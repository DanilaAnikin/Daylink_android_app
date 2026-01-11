// ui/viewmodels/NotificationSettingsViewModel.kt
package com.daylink.app.ui.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.daylink.app.data.repository.WorkspaceSettingsRepository
import com.daylink.app.domain.models.AIAgentSettings
import com.daylink.app.domain.models.FilteringRules
import com.daylink.app.domain.models.ForwardingSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * ViewModel for NotificationSettingsScreen
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 5 - User Story 3 - Configure Notification Filtering Rules (T066)
 *
 * Manages notification filtering rules configuration:
 * - Load filtering rules from repository
 * - Update filtering rules (add/remove whitelist/blacklist items)
 * - Save changes to backend API via repository
 * - Handle loading and error states
 *
 * **StateFlow Exposed**:
 * - filteringRules: Current filtering rules
 * - forwardingSettings: Current forwarding settings
 * - isSaving: Save operation in progress
 * - errorMessage: Error message if save fails
 * - hasUnsavedChanges: Whether user has modified rules
 *
 * **Usage**:
 * ```kotlin
 * val viewModel: NotificationSettingsViewModel = hiltViewModel()
 * val filteringRules by viewModel.filteringRules.collectAsState()
 * ```
 */
@HiltViewModel
class NotificationSettingsViewModel @Inject constructor(
    private val workspaceSettingsRepository: WorkspaceSettingsRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    // ============================================================
    // State
    // ============================================================

    private val _filteringRules = MutableStateFlow<FilteringRules?>(null)
    val filteringRules: StateFlow<FilteringRules?> = _filteringRules.asStateFlow()

    private val _forwardingSettings = MutableStateFlow<ForwardingSettings?>(null)
    val forwardingSettings: StateFlow<ForwardingSettings?> = _forwardingSettings.asStateFlow()

    private val _aiAgentSettings = MutableStateFlow<AIAgentSettings?>(null)
    val aiAgentSettings: StateFlow<AIAgentSettings?> = _aiAgentSettings.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _hasUnsavedChanges = MutableStateFlow(false)
    val hasUnsavedChanges: StateFlow<Boolean> = _hasUnsavedChanges.asStateFlow()

    // Track original rules to detect changes
    private var originalRules: FilteringRules? = null
    private var originalForwardingSettings: ForwardingSettings? = null
    private var originalAIAgentSettings: AIAgentSettings? = null

    // Current workspace ID
    private var currentWorkspaceId: String? = null

    // T105: Manual sync state
    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncTime = MutableStateFlow<Long?>(null)
    val lastSyncTime: StateFlow<Long?> = _lastSyncTime.asStateFlow()

    // ============================================================
    // Public Methods
    // ============================================================

    /**
     * Load filtering rules for workspace
     *
     * @param workspaceId Workspace UUID
     */
    fun loadFilteringRules(workspaceId: String) {
        currentWorkspaceId = workspaceId

        viewModelScope.launch {
            try {
                val rules = workspaceSettingsRepository.getFilteringRules(workspaceId)
                    ?: FilteringRules.default(workspaceId)

                originalRules = rules
                _filteringRules.value = rules
                _hasUnsavedChanges.value = false
                _errorMessage.value = null

                Timber.d("Loaded filtering rules for workspace: $workspaceId, enabled=${rules.filteringEnabled}")
            } catch (e: Exception) {
                Timber.e(e, "Failed to load filtering rules for workspace: $workspaceId")
                _errorMessage.value = "Failed to load filtering rules: ${e.message}"

                // Use default rules as fallback
                val defaultRules = FilteringRules.default(workspaceId)
                originalRules = defaultRules
                _filteringRules.value = defaultRules
            }
        }
    }

    /**
     * Toggle filtering enabled/disabled
     *
     * @param enabled Whether filtering should be enabled
     */
    fun setFilteringEnabled(enabled: Boolean) {
        _filteringRules.value = _filteringRules.value?.copy(
            filteringEnabled = enabled,
            updatedAt = System.currentTimeMillis()
        )
        markAsChanged()
    }

    /**
     * Add app package to whitelist
     *
     * @param packageName App package name (e.g., "com.whatsapp")
     */
    fun addAppToWhitelist(packageName: String) {
        if (packageName.isBlank()) return

        _filteringRules.value = _filteringRules.value?.let { rules ->
            val updatedList = rules.appWhitelist.toMutableList()
            if (!updatedList.contains(packageName)) {
                updatedList.add(packageName)
                rules.copy(
                    appWhitelist = updatedList,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                Timber.w("App already in whitelist: $packageName")
                rules
            }
        }
        markAsChanged()
    }

    /**
     * Remove app package from whitelist
     *
     * @param packageName App package name to remove
     */
    fun removeAppFromWhitelist(packageName: String) {
        _filteringRules.value = _filteringRules.value?.let { rules ->
            rules.copy(
                appWhitelist = rules.appWhitelist - packageName,
                updatedAt = System.currentTimeMillis()
            )
        }
        markAsChanged()
    }

    /**
     * Add app package to blacklist
     *
     * @param packageName App package name (e.g., "com.facebook.katana")
     */
    fun addAppToBlacklist(packageName: String) {
        if (packageName.isBlank()) return

        _filteringRules.value = _filteringRules.value?.let { rules ->
            val updatedList = rules.appBlacklist.toMutableList()
            if (!updatedList.contains(packageName)) {
                updatedList.add(packageName)
                rules.copy(
                    appBlacklist = updatedList,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                Timber.w("App already in blacklist: $packageName")
                rules
            }
        }
        markAsChanged()
    }

    /**
     * Remove app package from blacklist
     *
     * @param packageName App package name to remove
     */
    fun removeAppFromBlacklist(packageName: String) {
        _filteringRules.value = _filteringRules.value?.let { rules ->
            rules.copy(
                appBlacklist = rules.appBlacklist - packageName,
                updatedAt = System.currentTimeMillis()
            )
        }
        markAsChanged()
    }

    /**
     * Add text pattern to whitelist
     *
     * @param pattern Text pattern (case-insensitive substring, e.g., "urgent")
     */
    fun addTextToWhitelist(pattern: String) {
        if (pattern.isBlank()) return

        _filteringRules.value = _filteringRules.value?.let { rules ->
            val updatedList = rules.textWhitelist.toMutableList()
            if (!updatedList.contains(pattern)) {
                updatedList.add(pattern)
                rules.copy(
                    textWhitelist = updatedList,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                Timber.w("Pattern already in whitelist: $pattern")
                rules
            }
        }
        markAsChanged()
    }

    /**
     * Remove text pattern from whitelist
     *
     * @param pattern Text pattern to remove
     */
    fun removeTextFromWhitelist(pattern: String) {
        _filteringRules.value = _filteringRules.value?.let { rules ->
            rules.copy(
                textWhitelist = rules.textWhitelist - pattern,
                updatedAt = System.currentTimeMillis()
            )
        }
        markAsChanged()
    }

    /**
     * Add text pattern to blacklist
     *
     * @param pattern Text pattern (case-insensitive substring, e.g., "promotional")
     */
    fun addTextToBlacklist(pattern: String) {
        if (pattern.isBlank()) return

        _filteringRules.value = _filteringRules.value?.let { rules ->
            val updatedList = rules.textBlacklist.toMutableList()
            if (!updatedList.contains(pattern)) {
                updatedList.add(pattern)
                rules.copy(
                    textBlacklist = updatedList,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                Timber.w("Pattern already in blacklist: $pattern")
                rules
            }
        }
        markAsChanged()
    }

    /**
     * Remove text pattern from blacklist
     *
     * @param pattern Text pattern to remove
     */
    fun removeTextFromBlacklist(pattern: String) {
        _filteringRules.value = _filteringRules.value?.let { rules ->
            rules.copy(
                textBlacklist = rules.textBlacklist - pattern,
                updatedAt = System.currentTimeMillis()
            )
        }
        markAsChanged()
    }

    /**
     * Save changes to repository and backend API
     *
     * @return Result indicating success or failure
     */
    suspend fun saveChanges(): Result<Unit> {
        val rules = _filteringRules.value
        val forwardingSettings = _forwardingSettings.value
        val aiAgentSettings = _aiAgentSettings.value

        if (rules == null && forwardingSettings == null && aiAgentSettings == null) {
            val error = "No settings to save"
            Timber.e(error)
            _errorMessage.value = error
            return Result.failure(IllegalStateException(error))
        }

        if (!_hasUnsavedChanges.value) {
            Timber.d("No unsaved changes, skipping save")
            return Result.success(Unit)
        }

        _isSaving.value = true
        _errorMessage.value = null

        return try {
            var filteringResult: Result<Unit> = Result.success(Unit)
            var forwardingResult: Result<Unit> = Result.success(Unit)
            var aiAgentResult: Result<Unit> = Result.success(Unit)

            // Save filtering rules if changed
            if (rules != null && rules != originalRules) {
                filteringResult = workspaceSettingsRepository.updateFilteringRules(rules)
                if (filteringResult.isSuccess) {
                    originalRules = rules
                    Timber.i("Successfully saved filtering rules for workspace: ${rules.workspaceId}")
                } else {
                    val error = filteringResult.exceptionOrNull()?.message ?: "Unknown error"
                    Timber.e("Failed to save filtering rules: $error")
                }
            }

            // Save forwarding settings if changed
            if (forwardingSettings != null && forwardingSettings != originalForwardingSettings) {
                forwardingResult = workspaceSettingsRepository.updateForwardingSettings(forwardingSettings)
                if (forwardingResult.isSuccess) {
                    originalForwardingSettings = forwardingSettings
                    Timber.i("Successfully saved forwarding settings for workspace: ${forwardingSettings.workspaceId}")
                } else {
                    val error = forwardingResult.exceptionOrNull()?.message ?: "Unknown error"
                    Timber.e("Failed to save forwarding settings: $error")
                }
            }

            // Save AI agent settings if changed
            if (aiAgentSettings != null && aiAgentSettings != originalAIAgentSettings) {
                // Validate AI agent settings
                if (!aiAgentSettings.isSystemPromptValid) {
                    val error = "Invalid AI agent settings: System prompt is required when AI agent is enabled"
                    Timber.e(error)
                    _errorMessage.value = error
                    return Result.failure(IllegalArgumentException(error))
                }

                aiAgentResult = workspaceSettingsRepository.updateAIAgentSettings(aiAgentSettings)
                if (aiAgentResult.isSuccess) {
                    originalAIAgentSettings = aiAgentSettings
                    Timber.i("Successfully saved AI agent settings for workspace: ${aiAgentSettings.workspaceId}")
                } else {
                    val error = aiAgentResult.exceptionOrNull()?.message ?: "Unknown error"
                    Timber.e("Failed to save AI agent settings: $error")
                }
            }

            // Check if all succeeded
            val allSuccess = filteringResult.isSuccess && forwardingResult.isSuccess && aiAgentResult.isSuccess
            if (allSuccess) {
                _hasUnsavedChanges.value = false
                Result.success(Unit)
            } else {
                val error = listOfNotNull(
                    filteringResult.exceptionOrNull()?.message,
                    forwardingResult.exceptionOrNull()?.message,
                    aiAgentResult.exceptionOrNull()?.message
                ).joinToString("; ")
                _errorMessage.value = "Failed to save some settings: $error"
                Result.failure(IllegalStateException(error))
            }
        } catch (e: Exception) {
            Timber.e(e, "Exception while saving settings")
            _errorMessage.value = "Failed to save: ${e.message}"
            Result.failure(e)
        } finally {
            _isSaving.value = false
        }
    }

    /**
     * Discard unsaved changes and reset to original rules
     */
    fun discardChanges() {
        _filteringRules.value = originalRules
        _forwardingSettings.value = originalForwardingSettings
        _aiAgentSettings.value = originalAIAgentSettings
        _hasUnsavedChanges.value = false
        _errorMessage.value = null
        Timber.d("Discarded unsaved changes")
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _errorMessage.value = null
    }

    // ============================================================
    // Forwarding Settings Methods (Phase 6 - T079)
    // ============================================================

    /**
     * Load forwarding settings for workspace
     *
     * @param workspaceId Workspace UUID
     */
    fun loadForwardingSettings(workspaceId: String) {
        currentWorkspaceId = workspaceId

        viewModelScope.launch {
            try {
                val settings = workspaceSettingsRepository.getForwardingSettings(workspaceId)
                    ?: ForwardingSettings.default(workspaceId)

                originalForwardingSettings = settings
                _forwardingSettings.value = settings
                _hasUnsavedChanges.value = false

                Timber.d("Loaded forwarding settings for workspace: $workspaceId")
            } catch (e: Exception) {
                Timber.e(e, "Failed to load forwarding settings for workspace: $workspaceId")
                _errorMessage.value = "Failed to load forwarding settings: ${e.message}"

                // Use default settings as fallback
                val defaultSettings = ForwardingSettings.default(workspaceId)
                originalForwardingSettings = defaultSettings
                _forwardingSettings.value = defaultSettings
            }
        }
    }

    /**
     * Toggle mobile notification forwarding
     *
     * @param enabled Whether mobile notification forwarding should be enabled
     */
    fun setMobileNotificationEnabled(enabled: Boolean) {
        _forwardingSettings.value = _forwardingSettings.value?.let { settings ->
            // Validation: Prevent disabling if it's the only enabled channel
            val enabledCount = listOf(
                enabled,
                settings.mobileVoiceEnabled,
                settings.browserEnabled
            ).count { it }

            if (enabledCount == 0) {
                Timber.w("Cannot disable mobile notification - at least one channel must be enabled")
                _errorMessage.value = "At least one forwarding channel must be enabled"
                return
            }

            settings.copy(
                mobileNotificationEnabled = enabled,
                updatedAt = System.currentTimeMillis()
            )
        }
        markAsChanged()
    }

    /**
     * Toggle mobile voice (TTS) forwarding
     *
     * @param enabled Whether mobile voice forwarding should be enabled
     */
    fun setMobileVoiceEnabled(enabled: Boolean) {
        _forwardingSettings.value = _forwardingSettings.value?.let { settings ->
            // Validation: Prevent disabling if it's the only enabled channel
            val enabledCount = listOf(
                settings.mobileNotificationEnabled,
                enabled,
                settings.browserEnabled
            ).count { it }

            if (enabledCount == 0) {
                Timber.w("Cannot disable mobile voice - at least one channel must be enabled")
                _errorMessage.value = "At least one forwarding channel must be enabled"
                return
            }

            settings.copy(
                mobileVoiceEnabled = enabled,
                updatedAt = System.currentTimeMillis()
            )
        }
        markAsChanged()
    }

    /**
     * Toggle browser forwarding
     *
     * @param enabled Whether browser forwarding should be enabled
     */
    fun setBrowserEnabled(enabled: Boolean) {
        _forwardingSettings.value = _forwardingSettings.value?.let { settings ->
            // Validation: Prevent disabling if it's the only enabled channel
            val enabledCount = listOf(
                settings.mobileNotificationEnabled,
                settings.mobileVoiceEnabled,
                enabled
            ).count { it }

            if (enabledCount == 0) {
                Timber.w("Cannot disable browser - at least one channel must be enabled")
                _errorMessage.value = "At least one forwarding channel must be enabled"
                return
            }

            settings.copy(
                browserEnabled = enabled,
                updatedAt = System.currentTimeMillis()
            )
        }
        markAsChanged()
    }

    // ============================================================
    // Private Methods
    // ============================================================

    /**
     * Mark rules as changed (unsaved)
     */
    private fun markAsChanged() {
        _hasUnsavedChanges.value = _filteringRules.value != originalRules ||
                _forwardingSettings.value != originalForwardingSettings ||
                _aiAgentSettings.value != originalAIAgentSettings
    }

    // ============================================================
    // AI Agent Settings Methods (Phase 7 - T093)
    // ============================================================

    /**
     * Load AI agent settings for workspace
     *
     * @param workspaceId Workspace UUID
     */
    fun loadAIAgentSettings(workspaceId: String) {
        currentWorkspaceId = workspaceId

        viewModelScope.launch {
            try {
                val settings = workspaceSettingsRepository.getAIAgentSettings(workspaceId)
                    ?: AIAgentSettings.default(workspaceId)

                originalAIAgentSettings = settings
                _aiAgentSettings.value = settings
                _hasUnsavedChanges.value = false

                Timber.d("Loaded AI agent settings for workspace: $workspaceId, enabled=${settings.aiAgentEnabled}")
            } catch (e: Exception) {
                Timber.e(e, "Failed to load AI agent settings for workspace: $workspaceId")
                _errorMessage.value = "Failed to load AI agent settings: ${e.message}"

                // Use default settings as fallback
                val defaultSettings = AIAgentSettings.default(workspaceId)
                originalAIAgentSettings = defaultSettings
                _aiAgentSettings.value = defaultSettings
            }
        }
    }

    /**
     * Toggle AI agent enabled/disabled
     *
     * @param enabled Whether AI agent should be enabled
     */
    fun setAIAgentEnabled(enabled: Boolean) {
        _aiAgentSettings.value = _aiAgentSettings.value?.copy(
            aiAgentEnabled = enabled,
            updatedAt = System.currentTimeMillis()
        )
        markAsChanged()
    }

    /**
     * Update system prompt for AI agent
     *
     * @param prompt New system prompt text
     */
    fun setSystemPrompt(prompt: String) {
        _aiAgentSettings.value = _aiAgentSettings.value?.copy(
            systemPrompt = prompt,
            updatedAt = System.currentTimeMillis()
        )
        markAsChanged()
    }

    // ============================================================
    // App Filter Sync Methods (Feature 039 - T105)
    // ============================================================

    /**
     * Trigger manual app filter sync - REMOVED
     *
     * **DEPRECATED**: App Filters feature removed. This method is now a no-op.
     *
     * App filtering was replaced with Advanced Notification Filters which use
     * server-side filter evaluation instead of client-side app package filtering.
     */
    @Deprecated(
        message = "App Filters feature removed. Use Advanced Notification Filters instead.",
        level = DeprecationLevel.WARNING
    )
    fun triggerManualSync() {
        Timber.w("triggerManualSync() called but App Filters feature has been removed")
        _errorMessage.value = "App Filters feature has been removed. Use Advanced Notification Filters instead."
    }
}
