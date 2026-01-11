package com.daylink.app.ui.screens.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.network.ChatApiService
import com.daylink.app.network.models.UserSearchResult
import com.daylink.app.repository.AuthRepository
import com.daylink.app.repository.DirectMessagingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for UserSearchScreen (Feature 009 - T021)
 *
 * Manages user search with debounce, prioritization, and conversation creation
 * Search results are prioritized by recent messaging activity
 *
 * Requirements: FR-006, FR-006b, FR-006c, FR-008
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class UserSearchViewModel @Inject constructor(
    private val chatApiService: ChatApiService,
    private val repository: DirectMessagingRepository,
    private val authRepository: com.daylink.app.repository.AuthRepository
) : ViewModel() {

    /**
     * MutableStateFlow for search query input
     */
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    /**
     * StateFlow of search results
     * Max 10 users, prioritized by recent activity
     * Requirement: FR-006b - ORDER BY last_message_sent_at DESC NULLS LAST, id ASC for tie-breaking
     */
    val searchResults: StateFlow<List<UserSearchResult>> = _searchQuery
        .debounce(300) // Requirement: NFR-002 - 300ms debounce to optimize network calls
        .filter { it.isNotBlank() } // Only search non-empty queries
        .distinctUntilChanged()
        .flatMapLatest { query ->
            flow<List<UserSearchResult>> {
                try {
                    _isLoading.value = true
                    _errorMessage.value = null
                    val response = chatApiService.searchUsers(query, limit = 10)
                    if (response.isSuccessful && response.body() != null) {
                        emit(response.body()!!.users)
                    } else {
                        emit(emptyList())
                    }
                } catch (e: Exception) {
                    _errorMessage.value = "Search failed: ${e.message}"
                    android.util.Log.e("UserSearchViewModel", "Search error", e)
                    emit(emptyList())
                } finally {
                    _isLoading.value = false
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /**
     * Loading state
     */
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /**
     * Error message state
     */
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    /**
     * Empty state message
     * Requirement: FR-006c - Display "No users found. Try a different search." for empty results
     */
    val emptyStateMessage: StateFlow<String> = combine(
        searchQuery,
        searchResults,
        isLoading
    ) { query, results, loading ->
        when {
            loading -> ""
            query.isBlank() -> "No users found. Try a different search."
            results.isEmpty() -> "No users found. Try a different search."
            else -> ""
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = "No users found. Try a different search."
    )

    /**
     * Update search query
     * Triggers debounced API call
     */
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    /**
     * Create a direct conversation with selected user (Feature 009 - T021)
     * Requirement: FR-008 - Create new direct conversation
     *
     * Uses AuthRepository (OIDC-aware) to get current user ID
     * Handles offline queueing and retry logic through repository
     *
     * @param userId The user ID to create conversation with
     * @return The conversation ID of the created or existing conversation
     * @throws IllegalArgumentException if user is not authenticated
     */
    suspend fun createConversation(userId: String): String {
        return try {
            _errorMessage.value = null

            // Get current user from AuthRepository (supports OIDC and legacy)
            val currentUserResult = authRepository.getCurrentUser()
            val currentUser = currentUserResult.getOrNull()

            if (currentUser == null) {
                throw IllegalArgumentException("Session expired. Please log in again.")
            }

            val currentUserId = currentUser.id

            // Create conversation (handles offline queue internally)
            val result = repository.createDirectConversation(userId, currentUserId)

            if (result.isSuccess) {
                result.getOrThrow().id
            } else {
                val error = result.exceptionOrNull()
                throw error ?: Exception("Failed to create conversation")
            }
        } catch (e: IllegalArgumentException) {
            // Authentication errors
            _errorMessage.value = e.message ?: "Session expired. Please log in again."
            android.util.Log.e("UserSearchViewModel", "Auth error", e)
            throw e
        } catch (e: Exception) {
            // Network errors, offline queue, etc.
            val message = e.message ?: "Failed to create conversation"
            _errorMessage.value = message
            android.util.Log.e("UserSearchViewModel", "Error creating conversation", e)
            throw e
        }
    }

    /**
     * Create conversation and navigate (non-suspend version for UI)
     * Feature 009 - T021: Enhanced error handling with user-friendly messages
     */
    fun createConversationAndNavigate(
        userId: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val conversationId = createConversation(userId)
                onSuccess(conversationId)
            } catch (e: IllegalArgumentException) {
                // Session expired - clear error and navigate to login
                onError(e.message ?: "Session expired. Please log in again.")
            } catch (e: Exception) {
                // Offline or network error - show user-friendly message
                val message = when {
                    e.message?.contains("offline", ignoreCase = true) == true ->
                        "You're offline. Conversation will be created when online."
                    e.message?.contains("not found", ignoreCase = true) == true ->
                        "User not found. Please try a different search."
                    else -> "Failed to create conversation. Please try again."
                }
                onError(message)
            }
        }
    }

    /**
     * Clear search query
     */
    fun clearSearch() {
        _searchQuery.value = ""
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _errorMessage.value = null
    }

    /**
     * Clean up resources when ViewModel is destroyed
     */
    override fun onCleared() {
        super.onCleared()
        android.util.Log.d("UserSearchViewModel", "ViewModel cleared, search resources cleaned up")
    }
}
