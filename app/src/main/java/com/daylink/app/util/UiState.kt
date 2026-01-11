package com.daylink.app.util

/**
 * UiState sealed class - Represents ViewModel state for UI rendering
 *
 * Usage in ViewModels:
 * ```kotlin
 * private val _uiState = MutableStateFlow<UiState<List<Project>>>(UiState.Idle)
 * val uiState: StateFlow<UiState<List<Project>>> = _uiState.asStateFlow()
 * ```
 *
 * Usage in UI:
 * ```kotlin
 * when (val state = uiState.collectAsState().value) {
 *     is UiState.Idle -> EmptyState()
 *     is UiState.Loading -> SkeletonLoader()
 *     is UiState.Success -> LazyColumn { items(state.data) { ProjectCard(it) } }
 *     is UiState.Error -> ErrorState(state.message) { retry() }
 * }
 * ```
 */
sealed class UiState<out T> {
    /**
     * Idle state - no operation started yet
     */
    object Idle : UiState<Nothing>()

    /**
     * Loading state - show skeleton loader or progress indicator
     */
    object Loading : UiState<Nothing>()

    /**
     * Success state - show data
     * @param data The successfully loaded data
     */
    data class Success<T>(val data: T) : UiState<T>()

    /**
     * Error state - show error message with retry button
     * @param message User-friendly error message
     * @param code Optional HTTP error code for debugging
     */
    data class Error(
        val message: String,
        val code: Int? = null
    ) : UiState<Nothing>()
}

/**
 * Extension function to check if UiState is idle
 */
fun <T> UiState<T>.isIdle(): Boolean = this is UiState.Idle

/**
 * Extension function to check if UiState is loading
 */
fun <T> UiState<T>.isLoading(): Boolean = this is UiState.Loading

/**
 * Extension function to check if UiState is successful
 */
fun <T> UiState<T>.isSuccess(): Boolean = this is UiState.Success

/**
 * Extension function to check if UiState is error
 */
fun <T> UiState<T>.isError(): Boolean = this is UiState.Error

/**
 * Extension function to get data from UiState (null if not successful)
 */
fun <T> UiState<T>.dataOrNull(): T? = when (this) {
    is UiState.Success -> data
    else -> null
}

/**
 * Extension function to convert ApiResult to UiState
 * Useful for ViewModel layer to transform repository responses
 */
fun <T> ApiResult<T>.toUiState(): UiState<T> = when (this) {
    is ApiResult.Success -> UiState.Success(data)
    is ApiResult.Error -> UiState.Error(message ?: "Unknown error", code)
    is ApiResult.NetworkError -> UiState.Error("No internet connection")
}
