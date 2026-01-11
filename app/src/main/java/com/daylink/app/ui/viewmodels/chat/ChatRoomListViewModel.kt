// ui/viewmodels/chat/ChatRoomListViewModel.kt
package com.daylink.app.ui.viewmodels.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.chat.entity.ChatRoomEntity
import com.daylink.app.data.chat.repository.ChatRoomRepository
import com.daylink.app.data.chat.repository.MatrixAuthRepository
import com.daylink.app.sync.MatrixSyncManager
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * ViewModel for chat room list screen
 *
 * Manages room list state with activity-based sorting and unread tracking.
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## State Management
 * - Reactive room list sorted by lastActivity (newest first)
 * - Real-time unread badge updates (T045)
 * - Loading and error states
 * - Workspace filtering
 *
 * ## Features
 * - T032: Room list with StateFlow
 * - T045: Real-time unread badge updates (<1s latency)
 * - Workspace-scoped room filtering
 * - Space-based filtering support
 *
 * ## Performance
 * - Flow-based reactive updates (automatic UI refresh)
 * - Efficient database queries with compound indexes
 * - Minimal re-compositions
 *
 * @see ChatRoomRepository
 * @see MatrixSyncManager
 */
@HiltViewModel
class ChatRoomListViewModel @Inject constructor(
    private val chatRoomRepository: ChatRoomRepository,
    private val matrixSyncManager: MatrixSyncManager,
    private val matrixAuthRepository: MatrixAuthRepository,
    private val fetchRoomsUseCase: com.daylink.app.domain.chat.usecase.FetchRoomsUseCase
) : ViewModel() {

    // State flows
    private val _rooms = MutableStateFlow<List<ChatRoomEntity>>(emptyList())
    val rooms: StateFlow<List<ChatRoomEntity>> = _rooms.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _currentWorkspaceId = MutableStateFlow<String?>(null)
    val currentWorkspaceId: StateFlow<String?> = _currentWorkspaceId.asStateFlow()

    private val _selectedSpaceId = MutableStateFlow<String?>(null)
    val selectedSpaceId: StateFlow<String?> = _selectedSpaceId.asStateFlow()

    // Matrix authentication state
    private val _authState = MutableStateFlow<AuthState>(AuthState.Unknown)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    // Sync state
    val syncState: StateFlow<MatrixSyncManager.SyncState> = matrixSyncManager.syncState

    // Failed auto-join state (T089 - Phase 8)
    val failedAutoJoin: StateFlow<MatrixSyncManager.FailedAutoJoinInfo?> = matrixSyncManager.failedAutoJoin

    /**
     * Matrix authentication state
     *
     * Tracks the authentication process with Matrix homeserver.
     */
    sealed class AuthState {
        object Unknown : AuthState()
        object NeedsAuthentication : AuthState()  // User needs to sign in to Matrix via SSO
        object Authenticating : AuthState()
        object Authenticated : AuthState()
        data class Error(val message: String) : AuthState()
    }

    /**
     * Load rooms for a workspace (T081 - Phase 7: Updated to support space filter)
     *
     * Starts observing room list for the given workspace.
     * Rooms are sorted by lastActivity (newest first).
     * Flow automatically updates when data changes (T045 - real-time updates).
     *
     * ## Matrix Authentication (Feature 096)
     * Checks if Matrix credentials exist:
     * - If credentials exist: Start sync and load rooms
     * - If credentials don't exist: Set auth state to show "Sign in to Chat" button
     *
     * @param workspaceId Workspace UUID
     * @param spaceId Optional space UUID to filter by (null for all rooms)
     */
    fun loadRooms(workspaceId: String, spaceId: String? = null) {
        Timber.d("ChatRoomListViewModel: Loading rooms for workspace $workspaceId, spaceId=$spaceId")

        _currentWorkspaceId.value = workspaceId
        _selectedSpaceId.value = spaceId
        _isLoading.value = true
        _errorMessage.value = null

        viewModelScope.launch {
            try {
                // Check if Matrix credentials exist
                if (!matrixAuthRepository.hasCredentials()) {
                    Timber.d("ChatRoomListViewModel: No Matrix credentials found")
                    _authState.value = AuthState.NeedsAuthentication
                    _isLoading.value = false
                    return@launch
                }

                _authState.value = AuthState.Authenticated
                Timber.d("ChatRoomListViewModel: Matrix credentials exist")

                // Fetch rooms from backend API first (faster than waiting for Matrix sync)
                Timber.d("ChatRoomListViewModel: Fetching rooms from backend")
                val fetchResult = fetchRoomsUseCase(workspaceId, spaceId)
                if (fetchResult.isFailure) {
                    Timber.w("ChatRoomListViewModel: Failed to fetch rooms from backend: ${fetchResult.exceptionOrNull()?.message}")
                    // Continue anyway - rooms may be in local DB from previous fetch
                }

                // Start Matrix sync if not already running (for real-time updates)
                if (!matrixSyncManager.isSyncActive()) {
                    Timber.d("ChatRoomListViewModel: Starting Matrix sync")
                    matrixSyncManager.startSync()
                }

                // Observe rooms for workspace with optional space filter (T078, T081)
                chatRoomRepository.getRoomsByActivity(workspaceId, spaceId)
                    .catch { error ->
                        Timber.e(error, "ChatRoomListViewModel: Error loading rooms")
                        FirebaseCrashlytics.getInstance().log("ChatRoomListViewModel: Error loading rooms for workspace $workspaceId, spaceId=$spaceId")
                        FirebaseCrashlytics.getInstance().recordException(error)
                        _errorMessage.value = error.message ?: "Failed to load rooms"
                        _isLoading.value = false
                    }
                    .collect { roomList ->
                        Timber.d("ChatRoomListViewModel: Received ${roomList.size} rooms")
                        _rooms.value = roomList
                        _isLoading.value = false
                    }
            } catch (e: Exception) {
                Timber.e(e, "ChatRoomListViewModel: Failed to load rooms")
                FirebaseCrashlytics.getInstance().log("ChatRoomListViewModel: Exception loading rooms for workspace $workspaceId, spaceId=$spaceId")
                FirebaseCrashlytics.getInstance().recordException(e)
                _errorMessage.value = e.message ?: "Failed to load rooms"
                _isLoading.value = false
            }
        }
    }

    /**
     * Handle successful Matrix SSO authentication
     *
     * Called after MatrixSsoActivity completes successfully.
     * Exchanges the login token for Matrix credentials and starts sync.
     *
     * @param loginToken Login token from Matrix SSO callback
     */
    fun onMatrixSsoSuccess(loginToken: String) {
        viewModelScope.launch {
            try {
                _authState.value = AuthState.Authenticating
                Timber.d("ChatRoomListViewModel: Processing Matrix SSO success")

                // Get Matrix homeserver URL
                val matrixUrl = matrixAuthRepository.getMatrixHomeserverUrl()

                // Exchange login token for Matrix access token
                val result = matrixAuthRepository.exchangeLoginToken(loginToken, matrixUrl)
                if (result.isFailure) {
                    val errorMessage = "Failed to complete Matrix authentication: ${result.exceptionOrNull()?.message}"
                    Timber.e("ChatRoomListViewModel: $errorMessage")
                    _authState.value = AuthState.Error(errorMessage)
                    _errorMessage.value = "Authentication failed. Please try again."
                    FirebaseCrashlytics.getInstance().log("ChatRoomListViewModel: Matrix SSO token exchange failed")
                    FirebaseCrashlytics.getInstance().recordException(result.exceptionOrNull() ?: Exception(errorMessage))
                    return@launch
                }

                _authState.value = AuthState.Authenticated
                Timber.i("ChatRoomListViewModel: Matrix SSO authentication completed successfully")

                // Reload rooms now that we're authenticated
                _currentWorkspaceId.value?.let { workspaceId ->
                    loadRooms(workspaceId, _selectedSpaceId.value)
                }
            } catch (e: Exception) {
                Timber.e(e, "ChatRoomListViewModel: Failed to process SSO success")
                _authState.value = AuthState.Error(e.message ?: "Authentication failed")
                FirebaseCrashlytics.getInstance().recordException(e)
            }
        }
    }

    /**
     * Filter rooms by space (T078, T081 - Phase 7)
     *
     * Applies space filter to room list.
     * Only shows rooms belonging to the selected space.
     *
     * @param spaceId Space UUID, or null to show all rooms
     */
    fun filterBySpace(spaceId: String?) {
        Timber.d("ChatRoomListViewModel: Filtering by space: $spaceId")

        // Use unified loadRooms method with space filter (T081)
        _currentWorkspaceId.value?.let { workspaceId ->
            loadRooms(workspaceId, spaceId)
        }
    }

    /**
     * Clear space filter
     *
     * Shows all rooms for current workspace.
     */
    fun clearFilter() {
        Timber.d("ChatRoomListViewModel: Clearing space filter")
        filterBySpace(null)
    }

    /**
     * Refresh room list
     *
     * Fetches rooms from backend and triggers Matrix sync to update room data.
     */
    fun refresh() {
        Timber.d("ChatRoomListViewModel: Refreshing room list")

        // Fetch from backend API
        viewModelScope.launch {
            _currentWorkspaceId.value?.let { workspaceId ->
                val fetchResult = fetchRoomsUseCase(workspaceId, _selectedSpaceId.value)
                if (fetchResult.isFailure) {
                    Timber.w("ChatRoomListViewModel: Failed to fetch rooms during refresh: ${fetchResult.exceptionOrNull()?.message}")
                }
            }
        }

        // Also trigger Matrix sync for real-time updates
        if (!matrixSyncManager.isSyncActive()) {
            matrixSyncManager.startSync()
        } else {
            matrixSyncManager.restartSync()
        }
    }

    /**
     * Get total unread count for workspace
     *
     * @return Total unread message count across all rooms
     */
    suspend fun getTotalUnreadCount(): Int {
        return _currentWorkspaceId.value?.let { workspaceId ->
            chatRoomRepository.getTotalUnreadCount(workspaceId)
        } ?: 0
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _errorMessage.value = null
    }

    /**
     * Retry failed auto-join (T089 - Phase 8)
     *
     * Manual retry for failed auto-join. Called from error banner.
     *
     * @param roomId Matrix room ID to retry
     */
    fun retryAutoJoin(roomId: String) {
        Timber.d("ChatRoomListViewModel: Retrying auto-join for $roomId")

        viewModelScope.launch {
            try {
                matrixSyncManager.retryAutoJoin(roomId)
            } catch (e: Exception) {
                Timber.e(e, "ChatRoomListViewModel: Failed to retry auto-join")
                FirebaseCrashlytics.getInstance().log("ChatRoomListViewModel: Exception retrying auto-join for $roomId")
                FirebaseCrashlytics.getInstance().recordException(e)
            }
        }
    }

    /**
     * Dismiss auto-join error banner (T089 - Phase 8)
     */
    fun dismissAutoJoinError() {
        Timber.d("ChatRoomListViewModel: Dismissing auto-join error banner")
        matrixSyncManager.clearFailedAutoJoin()
    }

    override fun onCleared() {
        super.onCleared()
        Timber.d("ChatRoomListViewModel: Cleared")
    }
}
