// ui/viewmodels/FilterCreateViewModel.kt
package com.daylink.app.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.repository.AdvancedNotificationFilterRepository
import com.daylink.app.domain.models.AdvancedNotificationFilter
import com.daylink.app.domain.models.FilterAction
import com.daylink.app.domain.models.FilterCriteria
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/**
 * ViewModel for Filter Create/Edit Screen
 *
 * **Feature**: Advanced Notification Filters
 * **Screens**: FilterCreateScreen, FilterEditScreen
 *
 * Manages filter creation and editing:
 * - Load existing filter for edit mode
 * - Create new filter with validation
 * - Update existing filter with validation
 * - Handle form state and validation
 * - Success/error callbacks via SharedFlow
 *
 * **StateFlow Exposed**:
 * - isSaving: Saving/loading state
 * - existingFilter: Filter being edited (null for create mode)
 * - saveResult: One-time event for save success/failure (SharedFlow)
 *
 * **Usage**:
 * ```kotlin
 * val viewModel: FilterCreateViewModel = hiltViewModel()
 * val isSaving by viewModel.isSaving.collectAsState()
 *
 * // Listen for save results
 * LaunchedEffect(Unit) {
 *     viewModel.saveResult.collect { result ->
 *         result.onSuccess { filterId ->
 *             // Navigate back or show success message
 *         }.onFailure { error ->
 *             // Show error message
 *         }
 *     }
 * }
 * ```
 */
@HiltViewModel
class FilterCreateViewModel @Inject constructor(
    private val filterRepository: AdvancedNotificationFilterRepository,
    private val notificationRepository: com.daylink.app.data.repository.NotificationRepository
) : ViewModel() {

    // ============================================================
    // State
    // ============================================================

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _existingFilter = MutableStateFlow<AdvancedNotificationFilter?>(null)
    val existingFilter: StateFlow<AdvancedNotificationFilter?> = _existingFilter.asStateFlow()

    private val _saveResult = MutableSharedFlow<Result<String>>()
    val saveResult: SharedFlow<Result<String>> = _saveResult.asSharedFlow()

    private val _notificationData = MutableStateFlow<com.daylink.app.domain.models.Notification?>(null)
    val notificationData: StateFlow<com.daylink.app.domain.models.Notification?> = _notificationData.asStateFlow()

    private val _availableSourceApps = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val availableSourceApps: StateFlow<List<Pair<String, String>>> = _availableSourceApps.asStateFlow()

    // ============================================================
    // Public Methods
    // ============================================================

    /**
     * Load existing filter for edit mode
     *
     * Fetches filter from repository and updates existingFilter state.
     * If filter is not found, emits failure result.
     *
     * @param filterId Filter UUID to load
     */
    fun loadFilter(filterId: String) {
        Timber.d("Loading filter for edit: $filterId")

        _isSaving.value = true

        viewModelScope.launch {
            try {
                val filter = filterRepository.getFilterById(filterId)

                if (filter == null) {
                    Timber.w("Filter not found: $filterId")
                    _saveResult.emit(Result.failure(Exception("Filter not found")))
                    _isSaving.value = false
                    return@launch
                }

                _existingFilter.value = filter
                _isSaving.value = false

                Timber.i("Loaded filter: ${filter.name}")

            } catch (e: Exception) {
                Timber.e(e, "Failed to load filter: $filterId")
                _saveResult.emit(Result.failure(e))
                _isSaving.value = false
            }
        }
    }

    /**
     * Create new filter
     *
     * Validates input, creates filter in repository, and emits result.
     *
     * @param workspaceId Workspace UUID
     * @param userId User UUID
     * @param name Filter name (required)
     * @param description Filter description (optional)
     * @param action Filter action (ALLOW, BLOCK, NOTIFY)
     * @param priority Filter priority (higher = evaluated first)
     * @param isEnabled Filter enabled state
     * @param criteria Filter criteria (must have at least one criterion)
     */
    fun createFilter(
        workspaceId: String,
        userId: String,
        name: String,
        description: String?,
        action: FilterAction,
        priority: Int,
        isEnabled: Boolean,
        criteria: FilterCriteria
    ) {
        Timber.d("FilterCreateViewModel.createFilter() called - name=$name, workspaceId=$workspaceId, userId=$userId")

        // Validate input
        val validationError = validateFilterInput(name, criteria)
        if (validationError != null) {
            Timber.w("Validation failed: $validationError")
            viewModelScope.launch {
                _saveResult.emit(Result.failure(Exception(validationError)))
            }
            return
        }

        _isSaving.value = true
        Timber.d("Setting isSaving=true, starting coroutine")

        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val filterId = UUID.randomUUID().toString()
                val filter = AdvancedNotificationFilter(
                    id = filterId,
                    workspaceId = workspaceId,
                    userId = userId,
                    name = name.trim(),
                    description = description?.trim(),
                    action = action,
                    priority = priority,
                    isEnabled = isEnabled,
                    criteria = criteria,
                    createdAt = now,
                    updatedAt = now,
                    deletedAt = null
                )

                Timber.d("Constructed filter object with id=$filterId, calling repository.createFilter()")

                val returnedFilterId = filterRepository.createFilter(filter)

                Timber.i("Repository returned filterId=$returnedFilterId, emitting success result")

                // Trigger immediate notification sync to update filteredOut values
                Timber.d("Triggering immediate notification sync after filter creation")
                try {
                    val syncCount = filterRepository.triggerNotificationSync(workspaceId)
                    Timber.i("Synced $syncCount notifications after filter creation")
                } catch (e: Exception) {
                    Timber.w(e, "Failed to sync notifications after filter creation (filter still created)")
                    // Don't fail the operation - filter was created successfully
                }

                _saveResult.emit(Result.success(returnedFilterId))
                _isSaving.value = false

                Timber.d("Filter created successfully, isSaving=false")

            } catch (e: Exception) {
                Timber.e(e, "Failed to create filter: $name")
                _saveResult.emit(Result.failure(e))
                _isSaving.value = false
            }
        }
    }

    /**
     * Save filter (create new or update existing)
     *
     * Determines whether to create or update based on whether filter exists.
     * This is a convenience method for use with filter objects from the UI.
     *
     * @param filter Filter object to save
     */
    fun saveFilter(filter: AdvancedNotificationFilter) {
        Timber.d("Saving filter: ${filter.name}, isNew=${_existingFilter.value == null}")

        // If existingFilter is null, this is a new filter, otherwise it's an update
        if (_existingFilter.value == null) {
            // Create new filter - use repository directly with the complete object
            _isSaving.value = true
            viewModelScope.launch {
                try {
                    val validationError = validateFilterInput(filter.name, filter.criteria)
                    if (validationError != null) {
                        Timber.w("Validation failed: $validationError")
                        _saveResult.emit(Result.failure(Exception(validationError)))
                        _isSaving.value = false
                        return@launch
                    }

                    val filterId = filterRepository.createFilter(filter)
                    Timber.i("Created filter: ${filter.name} (id=$filterId)")

                    // Trigger immediate notification sync to update filteredOut values
                    Timber.d("Triggering immediate notification sync after filter creation")
                    try {
                        val syncCount = filterRepository.triggerNotificationSync(filter.workspaceId)
                        Timber.i("Synced $syncCount notifications after filter creation")
                    } catch (e: Exception) {
                        Timber.w(e, "Failed to sync notifications after filter creation (filter still created)")
                        // Don't fail the operation - filter was created successfully
                    }

                    _saveResult.emit(Result.success(filterId))
                    _isSaving.value = false
                } catch (e: Exception) {
                    Timber.e(e, "Failed to create filter: ${filter.name}")
                    _saveResult.emit(Result.failure(e))
                    _isSaving.value = false
                }
            }
        } else {
            // Update existing filter
            updateFilter(filter)
        }
    }

    /**
     * Update existing filter
     *
     * Validates input, updates filter in repository, and emits result.
     *
     * @param filter Updated filter object
     */
    fun updateFilter(filter: AdvancedNotificationFilter) {
        Timber.d("Updating filter: ${filter.name}")

        // Validate input
        val validationError = validateFilterInput(filter.name, filter.criteria)
        if (validationError != null) {
            Timber.w("Validation failed: $validationError")
            viewModelScope.launch {
                _saveResult.emit(Result.failure(Exception(validationError)))
            }
            return
        }

        _isSaving.value = true

        viewModelScope.launch {
            try {
                filterRepository.updateFilter(filter)

                Timber.i("Updated filter: ${filter.name}")

                // Trigger immediate notification sync to update filteredOut values
                Timber.d("Triggering immediate notification sync after filter update")
                try {
                    val syncCount = filterRepository.triggerNotificationSync(filter.workspaceId)
                    Timber.i("Synced $syncCount notifications after filter update")
                } catch (e: Exception) {
                    Timber.w(e, "Failed to sync notifications after filter update (filter still updated)")
                    // Don't fail the operation - filter was updated successfully
                }

                _saveResult.emit(Result.success(filter.id))
                _isSaving.value = false

            } catch (e: Exception) {
                Timber.e(e, "Failed to update filter: ${filter.name}")
                _saveResult.emit(Result.failure(e))
                _isSaving.value = false
            }
        }
    }

    /**
     * Load notification for pre-population
     *
     * Fetches notification from repository and updates notificationData state.
     * Used for quick filter creation from notification detail screen.
     *
     * @param notificationId Notification UUID to load
     * @param workspaceId Workspace UUID (for decryption)
     */
    fun loadNotification(notificationId: String, workspaceId: String) {
        Timber.d("Loading notification for pre-population: $notificationId")

        _isSaving.value = true

        viewModelScope.launch {
            try {
                val notification = notificationRepository.getNotificationById(notificationId, workspaceId)

                if (notification == null) {
                    Timber.w("Notification not found: $notificationId")
                    _saveResult.emit(Result.failure(Exception("Notification not found")))
                    _isSaving.value = false
                    return@launch
                }

                _notificationData.value = notification
                _isSaving.value = false

                Timber.i("Loaded notification for filter creation: ${notification.id}")

            } catch (e: Exception) {
                Timber.e(e, "Failed to load notification: $notificationId")
                _saveResult.emit(Result.failure(e))
                _isSaving.value = false
            }
        }
    }

    /**
     * Reset existing filter state
     *
     * Clears existingFilter state for create mode.
     */
    fun resetExistingFilter() {
        _existingFilter.value = null
    }

    /**
     * Reset notification data state
     *
     * Clears notificationData state.
     */
    fun resetNotificationData() {
        _notificationData.value = null
    }

    /**
     * Load available source apps for dropdown
     *
     * Fetches distinct source apps from notifications to populate dropdown picker.
     * Should be called when FilterCreateScreen is first shown.
     *
     * @param workspaceId Workspace UUID
     */
    fun loadAvailableSourceApps(workspaceId: String) {
        Timber.d("Loading available source apps for workspace: $workspaceId")

        viewModelScope.launch {
            try {
                val apps = notificationRepository.getAvailableSourceApps(workspaceId)
                _availableSourceApps.value = apps
                Timber.i("Loaded ${apps.size} available source apps")
            } catch (e: Exception) {
                Timber.e(e, "Failed to load available source apps")
                _availableSourceApps.value = emptyList()
            }
        }
    }

    // ============================================================
    // Private Methods
    // ============================================================

    /**
     * Validate filter input
     *
     * @param name Filter name
     * @param criteria Filter criteria
     * @return Error message if validation fails, null if valid
     */
    private fun validateFilterInput(name: String, criteria: FilterCriteria): String? {
        // Validate name
        if (name.isBlank()) {
            return "Filter name is required"
        }

        if (name.length > 100) {
            return "Filter name must be 100 characters or less"
        }

        // Validate criteria (at least one criterion required)
        if (!criteria.hasAnyCriteria()) {
            return "At least one filter criterion is required"
        }

        // Validate text pattern if present
        criteria.textPattern?.let { textPattern ->
            if (textPattern.pattern.isBlank()) {
                return "Text pattern cannot be empty"
            }

            if (textPattern.pattern.length > 500) {
                return "Text pattern must be 500 characters or less"
            }
        }

        // Validate source app if present
        criteria.sourceApp?.let { sourceApp ->
            if (sourceApp.packageName.isBlank()) {
                return "App package name cannot be empty"
            }
        }

        // Validate date range if present
        criteria.dateRange?.let { dateRange ->
            if (dateRange.end < dateRange.start) {
                return "Date range end must be after start"
            }
        }

        // Validate days of week if present
        criteria.daysOfWeek?.let { daysOfWeek ->
            if (daysOfWeek.days.isEmpty()) {
                return "At least one day of week must be selected"
            }
        }

        return null
    }

    override fun onCleared() {
        super.onCleared()
        Timber.d("FilterCreateViewModel cleared")
    }
}
