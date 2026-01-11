// ui/viewmodels/chat/RoomMemberManagementViewModel.kt
package com.daylink.app.ui.viewmodels.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.chat.entity.RoomMembershipEntity
import com.daylink.app.data.chat.repository.ChatRoomRepository
import com.daylink.app.data.chat.repository.RoomMemberRepository
import com.daylink.app.domain.chat.usecase.AddMemberUseCase
import com.daylink.app.domain.chat.usecase.RemoveMemberUseCase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * ViewModel for room member management screen
 *
 * Manages state for viewing and modifying room members.
 * Provides admin role checks and member operations (add/remove).
 *
 * ## Feature 096: Android Chat Frontend - Phase 6 (T071, T073)
 * Room member management with admin role checks and Matrix sync.
 *
 * ## State
 * - members: List of room members (reactive)
 * - currentUserMembership: Current user's membership in room
 * - isCurrentUserAdmin: Whether current user can manage members
 * - isLoading: Loading state for operations
 * - errorMessage: Error message to display
 *
 * ## Operations
 * - loadMembers: Load member list for room
 * - addMember: Add new member to room (admin only)
 * - removeMember: Remove member from room (admin only, or self)
 * - checkAdminRole: Verify current user's admin status
 *
 * @see RoomMemberRepository
 * @see AddMemberUseCase
 * @see RemoveMemberUseCase
 */
@HiltViewModel
class RoomMemberManagementViewModel @Inject constructor(
    private val roomMemberRepository: RoomMemberRepository,
    private val chatRoomRepository: ChatRoomRepository,
    private val addMemberUseCase: AddMemberUseCase,
    private val removeMemberUseCase: RemoveMemberUseCase
) : ViewModel() {

    private val _members = MutableStateFlow<List<RoomMembershipEntity>>(emptyList())
    val members: StateFlow<List<RoomMembershipEntity>> = _members.asStateFlow()

    private val _currentUserMembership = MutableStateFlow<RoomMembershipEntity?>(null)
    val currentUserMembership: StateFlow<RoomMembershipEntity?> = _currentUserMembership.asStateFlow()

    private val _isCurrentUserAdmin = MutableStateFlow(false)
    val isCurrentUserAdmin: StateFlow<Boolean> = _isCurrentUserAdmin.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var currentRoomId: String? = null
    private var currentMatrixRoomId: String? = null
    private var currentUserMatrixId: String? = null

    /**
     * Load members for a room
     *
     * Loads member list and checks current user's admin status (T073).
     *
     * @param roomId Room UUID
     * @param currentUserMatrixId Current user's Matrix ID
     */
    fun loadMembers(roomId: String, currentUserMatrixId: String) {
        viewModelScope.launch {
            try {
                Timber.d("RoomMemberManagementViewModel: Loading members for room $roomId")
                _isLoading.value = true
                _errorMessage.value = null

                this@RoomMemberManagementViewModel.currentRoomId = roomId
                this@RoomMemberManagementViewModel.currentUserMatrixId = currentUserMatrixId

                // Get Matrix room ID from ChatRoomEntity
                val room = chatRoomRepository.getRoomById(roomId)
                if (room == null) {
                    _errorMessage.value = "Room not found"
                    _isLoading.value = false
                    return@launch
                }
                currentMatrixRoomId = room.matrixRoomId

                // Load members (reactive)
                roomMemberRepository.getMembersByRoomFlow(roomId).collect { memberList ->
                    _members.value = memberList
                    Timber.d("RoomMemberManagementViewModel: Loaded ${memberList.size} members")

                    // Find current user's membership
                    val userMembership = memberList.find { it.userMatrixId == currentUserMatrixId }
                    _currentUserMembership.value = userMembership

                    // Check if current user is admin/moderator (T073)
                    val isAdmin = userMembership?.role in listOf("admin", "moderator")
                    _isCurrentUserAdmin.value = isAdmin
                    Timber.d("RoomMemberManagementViewModel: Current user is admin: $isAdmin (role: ${userMembership?.role})")

                    _isLoading.value = false
                }
            } catch (e: Exception) {
                Timber.e(e, "RoomMemberManagementViewModel: Failed to load members")
                FirebaseCrashlytics.getInstance().log("RoomMemberManagementViewModel: Exception loading members for room $roomId")
                FirebaseCrashlytics.getInstance().recordException(e)
                _errorMessage.value = e.message ?: "Failed to load members"
                _isLoading.value = false
            }
        }
    }

    /**
     * Add a member to the room
     *
     * Calls AddMemberUseCase to add member via Matrix SDK + backend API.
     * Only available to admins/moderators (checked by UI).
     *
     * @param userMatrixId User's Matrix ID to add
     * @param userDisplayName User's display name
     * @param userAvatarUrl User's avatar URL (optional)
     * @param role Role to assign ("admin", "moderator", "member")
     */
    fun addMember(
        userMatrixId: String,
        userDisplayName: String,
        userAvatarUrl: String? = null,
        role: String = "member"
    ) {
        viewModelScope.launch {
            try {
                if (!_isCurrentUserAdmin.value) {
                    _errorMessage.value = "Only admins can add members"
                    return@launch
                }

                val roomId = currentRoomId ?: run {
                    _errorMessage.value = "Room not loaded"
                    return@launch
                }

                val matrixRoomId = currentMatrixRoomId ?: run {
                    _errorMessage.value = "Matrix room ID not available"
                    return@launch
                }

                Timber.d("RoomMemberManagementViewModel: Adding member $userMatrixId")
                _isLoading.value = true
                _errorMessage.value = null

                val result = addMemberUseCase(
                    roomId = roomId,
                    matrixRoomId = matrixRoomId,
                    userMatrixId = userMatrixId,
                    userDisplayName = userDisplayName,
                    userAvatarUrl = userAvatarUrl,
                    role = role
                )

                if (result.isFailure) {
                    val error = result.exceptionOrNull()
                    Timber.e(error, "RoomMemberManagementViewModel: Failed to add member")
                    FirebaseCrashlytics.getInstance().log("RoomMemberManagementViewModel: Failed to add member $userMatrixId to room $roomId")
                    if (error != null) {
                        FirebaseCrashlytics.getInstance().recordException(error)
                    }
                    _errorMessage.value = error?.message ?: "Failed to add member"
                } else {
                    Timber.d("RoomMemberManagementViewModel: Member added successfully")
                    // Member list will update automatically via Flow
                }

                _isLoading.value = false
            } catch (e: Exception) {
                Timber.e(e, "RoomMemberManagementViewModel: Failed to add member")
                FirebaseCrashlytics.getInstance().log("RoomMemberManagementViewModel: Exception adding member $userMatrixId to room ${currentRoomId}")
                FirebaseCrashlytics.getInstance().recordException(e)
                _errorMessage.value = e.message ?: "Failed to add member"
                _isLoading.value = false
            }
        }
    }

    /**
     * Remove a member from the room
     *
     * Calls RemoveMemberUseCase to remove member via Matrix SDK + backend API.
     * Only available to admins/moderators (checked by use case).
     * Any member can remove themselves.
     *
     * @param userMatrixId User's Matrix ID to remove
     */
    fun removeMember(userMatrixId: String) {
        viewModelScope.launch {
            try {
                val roomId = currentRoomId ?: run {
                    _errorMessage.value = "Room not loaded"
                    return@launch
                }

                val matrixRoomId = currentMatrixRoomId ?: run {
                    _errorMessage.value = "Matrix room ID not available"
                    return@launch
                }

                val currentUserId = currentUserMatrixId ?: run {
                    _errorMessage.value = "Current user not set"
                    return@launch
                }

                Timber.d("RoomMemberManagementViewModel: Removing member $userMatrixId")
                _isLoading.value = true
                _errorMessage.value = null

                val result = removeMemberUseCase(
                    roomId = roomId,
                    matrixRoomId = matrixRoomId,
                    userMatrixId = userMatrixId,
                    currentUserMatrixId = currentUserId
                )

                if (result.isFailure) {
                    val error = result.exceptionOrNull()
                    Timber.e(error, "RoomMemberManagementViewModel: Failed to remove member")
                    FirebaseCrashlytics.getInstance().log("RoomMemberManagementViewModel: Failed to remove member $userMatrixId from room $roomId")
                    if (error != null) {
                        FirebaseCrashlytics.getInstance().recordException(error)
                    }
                    _errorMessage.value = error?.message ?: "Failed to remove member"
                } else {
                    Timber.d("RoomMemberManagementViewModel: Member removed successfully")
                    // Member list will update automatically via Flow
                }

                _isLoading.value = false
            } catch (e: Exception) {
                Timber.e(e, "RoomMemberManagementViewModel: Failed to remove member")
                FirebaseCrashlytics.getInstance().log("RoomMemberManagementViewModel: Exception removing member $userMatrixId from room ${currentRoomId}")
                FirebaseCrashlytics.getInstance().recordException(e)
                _errorMessage.value = e.message ?: "Failed to remove member"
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
}
