package com.daylink.app.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.config.ServerConfiguration
import com.daylink.app.data.config.ValidationResult
import com.daylink.app.repository.ServerConfigRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * SettingsViewModel (T024)
 *
 * ViewModel for server configuration state management.
 * Exposes configuration state and user actions.
 *
 * Features:
 * - Real-time URL format validation
 * - Connectivity testing
 * - Save flow with unreachable server confirmation
 * - Configuration persistence
 * - Immediate application of changes (no restart)
 */
data class SettingsUiState(
    val config: ServerConfiguration = ServerConfiguration(),
    val validationResult: ValidationResult? = null,
    val isLoading: Boolean = false,
    val isTesting: Boolean = false,
    val showConfirmDialog: Boolean = false,
    val confirmDialogMessage: String? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val backendUrlError: String? = null,
    val frontendUrlError: String? = null
)

@OptIn(FlowPreview::class)
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val serverConfigRepository: ServerConfigRepository
) : ViewModel() {

    private val TAG = "SettingsViewModel"

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _backendUrlInput = MutableStateFlow("")
    private val _frontendUrlInput = MutableStateFlow("")

    init {
        // Load current configuration
        loadCurrentConfiguration()

        // Setup debounced validation for backend URL
        viewModelScope.launch {
            _backendUrlInput
                .debounce(300) // Wait 300ms after user stops typing
                .collect { url ->
                    validateBackendUrl(url)
                }
        }

        // Setup debounced validation for frontend URL
        viewModelScope.launch {
            _frontendUrlInput
                .debounce(300) // Wait 300ms after user stops typing
                .collect { url ->
                    validateFrontendUrl(url)
                }
        }
    }

    /**
     * Load current configuration from repository
     */
    private fun loadCurrentConfiguration() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val result = serverConfigRepository.getCurrentConfiguration()
            result.fold(
                onSuccess = { config ->
                    _uiState.update {
                        it.copy(
                            config = config,
                            isLoading = false
                        )
                    }
                    _backendUrlInput.value = config.backendUrl
                    _frontendUrlInput.value = config.frontendUrl
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            errorMessage = "Failed to load configuration: ${error.message}",
                            isLoading = false
                        )
                    }
                }
            )
        }
    }

    /**
     * Update backend URL (called on text input)
     *
     * @param url New backend URL entered by user
     */
    fun updateBackendUrl(url: String) {
        _backendUrlInput.value = url
        _uiState.update {
            it.copy(
                config = it.config.copy(backendUrl = url),
                backendUrlError = null // Clear error on input
            )
        }
    }

    /**
     * Update frontend URL (called on text input)
     *
     * @param url New frontend URL entered by user
     */
    fun updateFrontendUrl(url: String) {
        _frontendUrlInput.value = url
        _uiState.update {
            it.copy(
                config = it.config.copy(frontendUrl = url),
                frontendUrlError = null // Clear error on input
            )
        }
    }

    /**
     * Validate backend URL format (debounced)
     */
    private suspend fun validateBackendUrl(url: String) {
        if (url.isBlank()) {
            _uiState.update { it.copy(backendUrlError = null) }
            return
        }

        val result = serverConfigRepository.testConnection(url)
        when (result) {
            is ValidationResult.InvalidFormat -> {
                _uiState.update {
                    it.copy(backendUrlError = result.message)
                }
            }
            else -> {
                _uiState.update { it.copy(backendUrlError = null) }
            }
        }
    }

    /**
     * Validate frontend URL format (debounced)
     */
    private suspend fun validateFrontendUrl(url: String) {
        if (url.isBlank()) {
            _uiState.update { it.copy(frontendUrlError = null) }
            return
        }

        val result = serverConfigRepository.testConnection(url)
        when (result) {
            is ValidationResult.InvalidFormat -> {
                _uiState.update {
                    it.copy(frontendUrlError = result.message)
                }
            }
            else -> {
                _uiState.update { it.copy(frontendUrlError = null) }
            }
        }
    }

    /**
     * Test connection to both backend and frontend
     *
     * Displays loading state and results in UI.
     */
    fun testConnection() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTesting = true,
                    errorMessage = null,
                    successMessage = null
                )
            }

            val (backendResult, frontendResult) = serverConfigRepository.testBothUrls(_uiState.value.config)

            val successMessage = when {
                backendResult is ValidationResult.Valid && frontendResult is ValidationResult.Valid ->
                    "Both servers reachable"
                backendResult is ValidationResult.Valid ->
                    "Backend reachable (Frontend: ${(frontendResult as? ValidationResult.Unreachable)?.message})"
                else -> null
            }

            val errorMessage = when {
                backendResult is ValidationResult.Unreachable ->
                    "Backend unreachable: ${backendResult.message}"
                frontendResult is ValidationResult.Unreachable ->
                    "Frontend unreachable: ${frontendResult.message}"
                else -> null
            }

            _uiState.update {
                it.copy(
                    isTesting = false,
                    validationResult = backendResult,
                    successMessage = successMessage,
                    errorMessage = errorMessage
                )
            }
        }
    }

    /**
     * Save configuration (with validation)
     *
     * Flow:
     * 1. Validate format → show error if invalid
     * 2. Test connectivity → show dialog if unreachable
     * 3. Save if valid or user confirms
     * 4. Apply immediately (FR-007a)
     *
     * @param force If true, skip validation (user confirmed unreachable)
     */
    fun saveConfiguration(force: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    successMessage = null
                )
            }

            val result = serverConfigRepository.validateAndSave(
                config = _uiState.value.config,
                forceUnreachable = force
            )

            when (result) {
                is ValidationResult.Valid -> {
                    // Success - configuration saved and applied
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            successMessage = "Configuration saved successfully",
                            validationResult = result
                        )
                    }
                }

                is ValidationResult.Unreachable -> {
                    // Show confirmation dialog for unreachable server
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            showConfirmDialog = true,
                            confirmDialogMessage = "The server at ${_uiState.value.config.backendUrl} could not be reached. Save anyway?",
                            validationResult = result
                        )
                    }
                }

                is ValidationResult.DomainMismatchWarning -> {
                    // Show confirmation dialog for domain mismatch
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            showConfirmDialog = true,
                            confirmDialogMessage = result.message,
                            validationResult = result
                        )
                    }
                }

                is ValidationResult.InvalidFormat -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = result.message,
                            validationResult = result
                        )
                    }
                }

                is ValidationResult.Timeout -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            showConfirmDialog = true,
                            confirmDialogMessage = "Connection timed out. Save anyway?",
                            validationResult = result
                        )
                    }
                }
            }
        }
    }

    /**
     * Confirm save unreachable configuration
     *
     * Called when user taps "Save Anyway" in confirmation dialog.
     */
    fun confirmSaveUnreachable() {
        _uiState.update { it.copy(showConfirmDialog = false) }
        saveConfiguration(force = true)
    }

    /**
     * Dismiss confirmation dialog
     *
     * Called when user taps "Cancel" in confirmation dialog.
     */
    fun dismissConfirmDialog() {
        _uiState.update {
            it.copy(
                showConfirmDialog = false,
                confirmDialogMessage = null
            )
        }
    }

    /**
     * Clear error message
     */
    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    /**
     * Clear success message
     */
    fun dismissSuccess() {
        _uiState.update { it.copy(successMessage = null) }
    }

    /**
     * Reset to default configuration
     */
    fun resetToDefaults() {
        val defaultConfig = ServerConfiguration() // Uses companion object defaults
        _uiState.update { it.copy(config = defaultConfig) }
        _backendUrlInput.value = defaultConfig.backendUrl
        _frontendUrlInput.value = defaultConfig.frontendUrl
    }

    /**
     * Check if current configuration has changes compared to saved
     */
    fun hasUnsavedChanges(): Boolean {
        // This would require comparing with the saved configuration
        // For now, simplified: assume changes if URLs don't match defaults
        return _uiState.value.config != ServerConfiguration()
    }
}
