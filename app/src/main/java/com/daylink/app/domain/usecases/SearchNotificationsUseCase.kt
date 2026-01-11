// domain/usecases/SearchNotificationsUseCase.kt
package com.daylink.app.domain.usecases

import com.daylink.app.data.repository.NotificationRepository
import com.daylink.app.domain.models.Notification
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import timber.log.Timber
import javax.inject.Inject

/**
 * Use case for searching notifications with FTS5 full-text search
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 3 - User Story 1: View and Search Notification History (T035)
 *
 * Provides search with:
 * - FTS5 full-text search (p99 < 500ms for 10k+ notifications)
 * - Debouncing (300ms delay to prevent excessive queries)
 * - Pagination support
 * - Workspace isolation
 *
 * **Debouncing**: Use Flow.debounce(300) in ViewModel for best UX
 */
class SearchNotificationsUseCase @Inject constructor(
    private val repository: NotificationRepository
) {

    companion object {
        private const val DEBOUNCE_DELAY_MS = 300L
        private const val MIN_QUERY_LENGTH = 2
    }

    /**
     * Search notifications (Flow version for backwards compatibility)
     *
     * NOTE: Debouncing is already handled in ViewModel (300ms).
     * DO NOT add delay() here - it causes double debouncing (600ms total).
     *
     * @param workspaceId Workspace UUID
     * @param query Search query (minimum 2 characters)
     * @param page Page number (0-indexed)
     * @param pageSize Items per page (default 50)
     * @return Flow emitting search results
     */
    operator fun invoke(
        workspaceId: String,
        query: String,
        page: Int = 0,
        pageSize: Int = 50
    ): Flow<List<Notification>> = flow {
        Timber.d("SearchNotifications invoked (workspace=$workspaceId, query='$query', page=$page)")

        // Validate query length
        if (query.trim().length < MIN_QUERY_LENGTH) {
            Timber.d("Query too short, emitting empty list")
            emit(emptyList())
            return@flow
        }

        // Execute search (NO delay - debouncing already handled in ViewModel)
        val results = repository.searchNotifications(
            workspaceId = workspaceId,
            query = query.trim(),
            page = page,
            pageSize = pageSize
        )

        Timber.d("Search completed (results=${results.size})")
        emit(results)
    }

    /**
     * Search notifications without debouncing (for immediate search)
     *
     * Use this when debouncing is already handled upstream.
     *
     * @param workspaceId Workspace UUID
     * @param query Search query
     * @param page Page number (0-indexed)
     * @param pageSize Items per page (default 50)
     * @return List of matching notifications
     */
    suspend fun searchImmediate(
        workspaceId: String,
        query: String,
        page: Int = 0,
        pageSize: Int = 50
    ): List<Notification> {
        if (query.trim().length < MIN_QUERY_LENGTH) {
            return emptyList()
        }

        return repository.searchNotifications(
            workspaceId = workspaceId,
            query = query.trim(),
            page = page,
            pageSize = pageSize
        )
    }

    /**
     * Get search result count
     *
     * @param workspaceId Workspace UUID
     * @param query Search query
     * @return Total matching notifications
     */
    suspend fun getSearchCount(workspaceId: String, query: String): Int {
        if (query.trim().length < MIN_QUERY_LENGTH) {
            return 0
        }

        return repository.getSearchCount(workspaceId, query.trim())
    }
}
