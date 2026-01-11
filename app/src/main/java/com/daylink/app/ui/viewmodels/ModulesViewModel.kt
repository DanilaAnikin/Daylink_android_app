package com.daylink.app.ui.viewmodels

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.modules.Module
import com.daylink.app.repository.ModuleRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ModulesViewModel - ViewModel for managing pluggable modules state.
 *
 * Part of Feature 050: Pluggable Modules System for Android.
 * This ViewModel manages module state, visibility toggles, and dropup visibility.
 *
 * **Architecture Layer**: Presentation Layer - MVVM Pattern
 * **Dependencies**: [ModuleRepository]
 * **State Management**: StateFlow for reactive UI updates
 *
 * **Key Features**:
 * - Fetches modules from backend via ModuleRepository
 * - Manages module visibility toggles (local preferences)
 * - Provides visible modules list for navigation dropup
 * - Controls dropup visibility state
 * - Offline-first with 24-hour cache fallback
 *
 * **Integration Points**:
 * - ModulesDropup composable subscribes to uiState and isDropupVisible
 * - ModulesSettingsSection subscribes to uiState for toggle controls
 * - MainActivity manages dropup visibility via setDropupVisible()
 *
 * **Usage Example**:
 * ```kotlin
 * @Composable
 * fun MainScreen(modulesViewModel: ModulesViewModel = hiltViewModel()) {
 *     val uiState by modulesViewModel.uiState.collectAsState()
 *     val isDropupVisible by modulesViewModel.isDropupVisible.collectAsState()
 *
 *     ModulesDropup(
 *         visible = isDropupVisible,
 *         modules = (uiState as? ModulesUiState.Success)?.visibleModules ?: emptyList(),
 *         onDismiss = { modulesViewModel.setDropupVisible(false) }
 *     )
 * }
 * ```
 *
 * @since 2025-12-10
 * @see ModuleRepository
 * @see Module
 * @see ModulesUiState
 */
sealed class ModulesUiState {
    /**
     * Loading state - initial data fetch or refresh in progress.
     */
    object Loading : ModulesUiState()

    /**
     * Success state - modules loaded successfully.
     *
     * @property allModules All modules from backend (enabled and disabled)
     * @property visibleModules Filtered modules for navigation (enabled=true, userVisible=true, sorted by navOrder)
     * @property moduleVisibility Map of module identifier to visibility state (for settings UI)
     * @property updateTimestamp Timestamp of last update (forces Compose recomposition on changes)
     */
    data class Success(
        val allModules: List<Module>,
        val visibleModules: List<Module>,
        val moduleVisibility: Map<String, Boolean> = emptyMap(),
        val updateTimestamp: Long = System.currentTimeMillis()
    ) : ModulesUiState()

    /**
     * Error state - failed to load modules from backend and no cache available.
     *
     * @property message Human-readable error message
     */
    data class Error(val message: String) : ModulesUiState()
}

@HiltViewModel
class ModulesViewModel @Inject constructor(
    private val moduleRepository: ModuleRepository
) : ViewModel() {

    companion object {
        private const val TAG = "ModulesViewModel"
    }

    /**
     * UI state combining all modules and visible modules.
     *
     * **State Transitions**:
     * 1. Loading (initial)
     * 2. Success (modules loaded) OR Error (load failed, no cache)
     * 3. Success (after visibility toggle or refresh)
     *
     * **Observers**: ModulesDropup, ModulesSettingsSection
     */
    private val _uiState = MutableStateFlow<ModulesUiState>(ModulesUiState.Loading)
    val uiState: StateFlow<ModulesUiState> = _uiState.asStateFlow()

    /**
     * Dropup visibility state.
     *
     * **Updates**: Set by setDropupVisible() from MainActivity when Modules tab clicked
     * **Default**: false (dropup hidden)
     *
     * **Observers**: ModulesDropup composable
     */
    private val _isDropupVisible = MutableStateFlow(false)
    val isDropupVisible: StateFlow<Boolean> = _isDropupVisible.asStateFlow()

    init {
        Log.d(TAG, "ModulesViewModel initialized")
        loadModules(forceRefresh = false)
    }

    /**
     * Load modules from repository.
     *
     * Fetches modules from backend or cache based on forceRefresh flag.
     * Updates uiState with Loading → Success/Error transition.
     *
     * **Behavior**:
     * - forceRefresh=false: Load from cache, refresh if cache stale (>24h)
     * - forceRefresh=true: Always fetch from backend, fallback to cache on error
     *
     * **Cache Strategy** (from plan section 6.1):
     * - Success: Save to cache, update UI
     * - API Error: Fallback to cache if available, show error if cache empty
     * - Network Error: Immediately load from cache
     *
     * @param forceRefresh Force refresh from backend regardless of cache age
     */
    fun loadModules(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            try {
                Log.d(TAG, "Loading modules (forceRefresh=$forceRefresh)...")
                _uiState.value = ModulesUiState.Loading

                val result = if (forceRefresh) {
                    moduleRepository.fetchModules(forceRefresh = true)
                } else {
                    // Load cached modules first for offline-first experience
                    val cachedModules = moduleRepository.getCachedModules()
                    if (cachedModules.isNotEmpty() && !moduleRepository.isCacheStale()) {
                        Log.d(TAG, "Using cached modules (${cachedModules.size} items)")
                        Result.success(cachedModules)
                    } else {
                        moduleRepository.fetchModules(forceRefresh = false)
                    }
                }

                result.onSuccess { modules ->
                    Log.d(TAG, "Modules loaded successfully: ${modules.size} items")
                    updateSuccessState()
                }.onFailure { exception ->
                    Log.e(TAG, "Failed to load modules", exception)

                    // Try fallback to cache
                    val cachedModules = moduleRepository.getCachedModules()
                    if (cachedModules.isNotEmpty()) {
                        Log.w(TAG, "Using stale cached modules as fallback (${cachedModules.size} items)")
                        updateSuccessState()
                    } else {
                        _uiState.value = ModulesUiState.Error(
                            exception.message ?: "Failed to load modules. Please check your connection."
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Exception loading modules", e)
                _uiState.value = ModulesUiState.Error(
                    e.message ?: "An unexpected error occurred"
                )
            }
        }
    }

    /**
     * Toggle module visibility preference.
     *
     * Updates local SharedPreferences and refreshes visible modules list.
     * Does NOT make backend API call (visibility is local-only).
     *
     * **Use Case**: User toggles switch in Settings → Modules section
     *
     * **UI Update**: Immediate (optimistic) - no loading state shown
     *
     * @param identifier Module identifier (e.g., "agents")
     */
    fun toggleModuleVisibility(identifier: String) {
        val currentVisibility = moduleRepository.isModuleVisible(identifier)
        val newVisibility = !currentVisibility
        Log.d(TAG, "Toggling module visibility: $identifier from $currentVisibility to $newVisibility")
        moduleRepository.setModuleVisible(identifier, newVisibility)

        // Verify the change was persisted
        val actualVisibility = moduleRepository.isModuleVisible(identifier)
        Log.d(TAG, "After toggle: $identifier visibility is now $actualVisibility (expected $newVisibility)")

        updateSuccessState()
    }

    /**
     * Set module visibility preference to a specific value.
     *
     * Updates local SharedPreferences and refreshes visible modules list.
     * Does NOT make backend API call (visibility is local-only).
     *
     * **Use Case**: Programmatically setting visibility state
     *
     * **UI Update**: Immediate (optimistic) - no loading state shown
     *
     * @param identifier Module identifier (e.g., "agents")
     * @param visible New visibility state (true = show in dropup, false = hide)
     */
    fun setModuleVisibility(identifier: String, visible: Boolean) {
        Log.d(TAG, "Setting module visibility: $identifier = $visible")
        moduleRepository.setModuleVisible(identifier, visible)
        updateSuccessState()
    }

    /**
     * Set dropup visibility state.
     *
     * Called from MainActivity when Modules tab clicked or dropup dismissed.
     *
     * **Usage**:
     * - Modules tab click: setDropupVisible(true)
     * - Outside click / back press / close button: setDropupVisible(false)
     *
     * @param visible Dropup visibility (true = show, false = hide)
     */
    fun setDropupVisible(visible: Boolean) {
        Log.d(TAG, "Setting dropup visible: $visible")
        _isDropupVisible.value = visible
    }

    /**
     * Toggle dropup visibility.
     *
     * Convenience method to toggle dropup state.
     * Useful for keyboard shortcuts or testing.
     */
    fun toggleDropup() {
        _isDropupVisible.value = !_isDropupVisible.value
        Log.d(TAG, "Toggled dropup visibility to: ${_isDropupVisible.value}")
    }

    /**
     * Check if a module is currently visible in navigation.
     *
     * Queries ModuleRepository for local visibility preference.
     *
     * **Use Case**: Settings screen toggles need current state
     *
     * @param identifier Module identifier
     * @return true if module is visible (will appear in dropup)
     */
    fun isModuleVisible(identifier: String): Boolean {
        return moduleRepository.isModuleVisible(identifier)
    }

    /**
     * Update UI state with current modules and visibility filters.
     *
     * Fetches all modules and visible modules from repository and updates uiState.
     *
     * **Called After**:
     * - Successful module fetch (loadModules)
     * - Visibility toggle (toggleModuleVisibility)
     * - Cache fallback
     *
     * **Filtering** (from plan section 6.1):
     * - allModules: All cached modules
     * - visibleModules: Filter where enabled=true AND userVisible=true, sorted by navOrder ascending
     * - moduleVisibility: Map of module identifier to visibility state for reactive UI updates
     */
    private fun updateSuccessState() {
        val allModules = moduleRepository.getCachedModules()
        val visibleModules = allModules
            .filter { it.enabled } // Only backend-enabled modules
            .filter { moduleRepository.isModuleVisible(it.identifier) } // Only user-visible modules
            .sortedBy { it.navOrder } // Sort by navigation order

        // Create visibility map for reactive UI updates in settings
        val moduleVisibility = allModules.associate { module ->
            module.identifier to moduleRepository.isModuleVisible(module.identifier)
        }

        // Create new Success state with current timestamp to force recomposition
        val newState = ModulesUiState.Success(
            allModules = allModules,
            visibleModules = visibleModules,
            moduleVisibility = moduleVisibility,
            updateTimestamp = System.currentTimeMillis()
        )

        Log.d(
            TAG,
            "Updated success state: ${allModules.size} total modules, ${visibleModules.size} visible, timestamp=${newState.updateTimestamp}"
        )

        // Debug logging to trace visibility changes
        allModules.forEach { module ->
            val isVisible = moduleRepository.isModuleVisible(module.identifier)
            Log.d(TAG, "  Module '${module.identifier}': enabled=${module.enabled}, userVisible=$isVisible, inDropup=${visibleModules.contains(module)}")
        }

        _uiState.value = newState
    }
}
