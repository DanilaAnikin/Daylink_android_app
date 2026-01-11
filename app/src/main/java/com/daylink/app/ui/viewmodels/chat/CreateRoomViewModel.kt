// ui/viewmodels/chat/CreateRoomViewModel.kt
package com.daylink.app.ui.viewmodels.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.chat.entity.ChatRoomEntity
import com.daylink.app.data.repository.WorkspaceRepository
import com.daylink.app.domain.chat.usecase.CreateRoomUseCase
import com.daylink.app.network.SpaceApiService
import com.daylink.app.network.models.SpaceDto
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * ViewModel for create room screen
 *
 * Manages form state, validation, and room creation with workspace/space selection.
 *
 * ## Feature 096: Android Chat Frontend - Phase 4
 * Room creation and management with Material Design 3 UI.
 *
 * ## State Management
 * - Form input state (name, topic, space, retention)
 * - Form validation errors
 * - Loading and error states
 * - Workspace and space selection
 *
 * ## Features
 * - T049: Form state with StateFlow
 * - T051: Input validation (name required, max lengths)
 * - T052: Workspace/space selector
 * - T053: Room creation flow
 *
 * ## Validation Rules
 * - name: Required, max 200 characters
 * - topic: Optional, max 500 characters
 * - workspaceId: Required
 * - spaceId: Optional
 *
 * @see CreateRoomUseCase
 * @see WorkspaceRepository
 */
@HiltViewModel
class CreateRoomViewModel @Inject constructor(
    private val createRoomUseCase: CreateRoomUseCase,
    private val workspaceRepository: WorkspaceRepository,
    private val spaceApiService: SpaceApiService
) : ViewModel() {

    // Form input state
    private val _roomName = MutableStateFlow("")
    val roomName: StateFlow<String> = _roomName.asStateFlow()

    private val _roomTopic = MutableStateFlow("")
    val roomTopic: StateFlow<String> = _roomTopic.asStateFlow()

    private val _selectedWorkspaceId = MutableStateFlow<String?>(null)
    val selectedWorkspaceId: StateFlow<String?> = _selectedWorkspaceId.asStateFlow()

    private val _selectedSpaceId = MutableStateFlow<String?>(null)
    val selectedSpaceId: StateFlow<String?> = _selectedSpaceId.asStateFlow()

    private val _retentionPolicyDays = MutableStateFlow<Int?>(null)
    val retentionPolicyDays: StateFlow<Int?> = _retentionPolicyDays.asStateFlow()

    // Validation errors (T051)
    private val _nameError = MutableStateFlow<String?>(null)
    val nameError: StateFlow<String?> = _nameError.asStateFlow()

    private val _topicError = MutableStateFlow<String?>(null)
    val topicError: StateFlow<String?> = _topicError.asStateFlow()

    // UI state
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _createdRoom = MutableStateFlow<ChatRoomEntity?>(null)
    val createdRoom: StateFlow<ChatRoomEntity?> = _createdRoom.asStateFlow()

    // Workspace and space data (T052)
    private val _availableSpaces = MutableStateFlow<List<SpaceDto>>(emptyList())
    val availableSpaces: StateFlow<List<SpaceDto>> = _availableSpaces.asStateFlow()

    /**
     * Initialize with workspace ID (T084 - Phase 7: Updated to support active space filter)
     *
     * Loads available spaces for workspace selection.
     * Auto-selects space if activeSpaceId is provided.
     *
     * @param workspaceId Current workspace UUID
     * @param activeSpaceId Optional active space filter to auto-select
     */
    fun initialize(workspaceId: String, activeSpaceId: String? = null) {
        Timber.d("CreateRoomViewModel: Initializing with workspace $workspaceId, activeSpaceId=$activeSpaceId")
        _selectedWorkspaceId.value = workspaceId

        // T084: Auto-select space if active filter is provided
        if (activeSpaceId != null) {
            _selectedSpaceId.value = activeSpaceId
            Timber.d("CreateRoomViewModel: Auto-selected space from active filter: $activeSpaceId")
        }

        loadSpaces(workspaceId)
    }

    /**
     * Load spaces for workspace (T052)
     *
     * Fetches available spaces from backend API for space selector.
     *
     * @param workspaceId Workspace UUID
     */
    private fun loadSpaces(workspaceId: String) {
        viewModelScope.launch {
            try {
                Timber.d("CreateRoomViewModel: Loading spaces for workspace $workspaceId")

                val response = spaceApiService.getSpaces(
                    workspaceId = workspaceId,
                    includeArchived = false
                )

                if (response.isSuccessful) {
                    _availableSpaces.value = response.body() ?: emptyList()
                    Timber.d("CreateRoomViewModel: Loaded ${_availableSpaces.value.size} spaces")
                } else {
                    Timber.w("CreateRoomViewModel: Failed to load spaces: ${response.code()}")
                    FirebaseCrashlytics.getInstance().log("CreateRoomViewModel: Failed to load spaces, HTTP ${response.code()}")
                    _availableSpaces.value = emptyList()
                }
            } catch (e: Exception) {
                Timber.e(e, "CreateRoomViewModel: Error loading spaces")
                FirebaseCrashlytics.getInstance().log("CreateRoomViewModel: Exception loading spaces for workspace $workspaceId")
                FirebaseCrashlytics.getInstance().recordException(e)
                _availableSpaces.value = emptyList()
            }
        }
    }

    /**
     * Update room name input
     *
     * Clears validation error on change.
     *
     * @param name New room name
     */
    fun updateRoomName(name: String) {
        _roomName.value = name
        _nameError.value = null // Clear error on change
    }

    /**
     * Update room topic input
     *
     * Clears validation error on change.
     *
     * @param topic New room topic
     */
    fun updateRoomTopic(topic: String) {
        _roomTopic.value = topic
        _topicError.value = null // Clear error on change
    }

    /**
     * Select a space for the room
     *
     * @param spaceId Space UUID or null for workspace-level room
     */
    fun selectSpace(spaceId: String?) {
        Timber.d("CreateRoomViewModel: Selected space: $spaceId")
        _selectedSpaceId.value = spaceId
    }

    /**
     * Select retention policy
     *
     * @param days Number of days to retain messages, or null for no limit
     */
    fun selectRetentionPolicy(days: Int?) {
        Timber.d("CreateRoomViewModel: Selected retention: $days days")
        _retentionPolicyDays.value = days
    }

    /**
     * Validate form inputs (T051)
     *
     * Checks all validation rules and sets error messages.
     *
     * @return true if form is valid, false otherwise
     */
    private fun validateForm(): Boolean {
        var isValid = true

        // Validate name (required, max 200 chars)
        val name = _roomName.value.trim()
        when {
            name.isEmpty() -> {
                _nameError.value = "Room name is required"
                isValid = false
            }
            name.length > 200 -> {
                _nameError.value = "Room name max 200 characters"
                isValid = false
            }
            else -> {
                _nameError.value = null
            }
        }

        // Validate topic (optional, max 500 chars)
        val topic = _roomTopic.value.trim()
        if (topic.length > 500) {
            _topicError.value = "Room topic max 500 characters"
            isValid = false
        } else {
            _topicError.value = null
        }

        return isValid
    }

    /**
     * Create room (T053)
     *
     * Validates form, calls use case, handles success/error.
     */
    fun createRoom() {
        Timber.d("CreateRoomViewModel: Creating room")

        // Validate form
        if (!validateForm()) {
            Timber.w("CreateRoomViewModel: Form validation failed")
            return
        }

        val workspaceId = _selectedWorkspaceId.value
        if (workspaceId == null) {
            _errorMessage.value = "Workspace not selected"
            return
        }

        _isLoading.value = true
        _errorMessage.value = null

        viewModelScope.launch {
            try {
                val name = _roomName.value.trim()
                val topic = _roomTopic.value.trim().takeIf { it.isNotEmpty() }
                val spaceId = _selectedSpaceId.value
                val retention = _retentionPolicyDays.value

                Timber.d("CreateRoomViewModel: Calling use case with name='$name'")

                val result = createRoomUseCase(
                    workspaceId = workspaceId,
                    name = name,
                    topic = topic,
                    spaceId = spaceId,
                    retentionPolicyDays = retention
                )

                if (result.isSuccess) {
                    val room = result.getOrThrow()
                    Timber.d("CreateRoomViewModel: Room created successfully: ${room.id}")
                    _createdRoom.value = room
                    _isLoading.value = false
                } else {
                    val error = result.exceptionOrNull()
                    Timber.e(error, "CreateRoomViewModel: Failed to create room")
                    FirebaseCrashlytics.getInstance().log("CreateRoomViewModel: Failed to create room in workspace $workspaceId")
                    if (error != null) {
                        FirebaseCrashlytics.getInstance().recordException(error)
                    }
                    _errorMessage.value = error?.message ?: "Failed to create room"
                    _isLoading.value = false
                }
            } catch (e: Exception) {
                Timber.e(e, "CreateRoomViewModel: Exception during room creation")
                FirebaseCrashlytics.getInstance().log("CreateRoomViewModel: Exception creating room in workspace $workspaceId")
                FirebaseCrashlytics.getInstance().recordException(e)
                _errorMessage.value = e.message ?: "Failed to create room"
                _isLoading.value = false
            }
        }
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _errorMessage.value = null
    }

    /**
     * Reset form state
     */
    fun resetForm() {
        _roomName.value = ""
        _roomTopic.value = ""
        _selectedSpaceId.value = null
        _retentionPolicyDays.value = null
        _nameError.value = null
        _topicError.value = null
        _errorMessage.value = null
        _createdRoom.value = null
    }

    override fun onCleared() {
        super.onCleared()
        Timber.d("CreateRoomViewModel: Cleared")
    }
}
