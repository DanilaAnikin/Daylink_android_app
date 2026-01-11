// domain/usecases/GetNotificationsUseCase.kt
package com.daylink.app.domain.usecases

import com.daylink.app.data.repository.NotificationRepository
import com.daylink.app.domain.models.Notification
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * Use case for retrieving paginated notifications for a workspace
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 3 - User Story 1: View and Search Notification History (T034)
 *
 * **Architecture Change**: Backend-first - fetches directly from backend API, NO local database
 *
 * Provides notification listing with:
 * - Direct backend API access via Flow
 * - Pagination (50 items per page)
 * - Filter toggle (show all vs passed only)
 * - Workspace isolation
 *
 * **Performance**: < 500ms for 50 items (SC-008)
 */
class GetNotificationsUseCase @Inject constructor(
    private val repository: NotificationRepository
) {

    /**
     * Get paginated notifications for workspace from backend API
     *
     * **Architecture Change**: Fetches directly from backend, NO local database
     *
     * @param workspaceId Workspace UUID
     * @param page Page number (0-indexed)
     * @param pageSize Items per page (default 50)
     * @param showFiltered true = all notifications, false = only passed
     * @return Flow emitting list of notifications from backend API
     */
    operator fun invoke(
        workspaceId: String,
        page: Int = 0,
        pageSize: Int = 50,
        showFiltered: Boolean = true
    ): Flow<List<Notification>> {
        return repository.observeNotifications(
            workspaceId = workspaceId,
            page = page,
            pageSize = pageSize,
            showFiltered = showFiltered
        )
    }

    /**
     * Get total notification count for workspace
     *
     * @param workspaceId Workspace UUID
     * @return Total notification count
     */
    suspend fun getCount(workspaceId: String): Int {
        return repository.getNotificationCount(workspaceId)
    }
}
