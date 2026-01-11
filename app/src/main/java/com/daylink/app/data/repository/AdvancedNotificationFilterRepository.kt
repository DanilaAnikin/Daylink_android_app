// data/repository/AdvancedNotificationFilterRepository.kt
package com.daylink.app.data.repository

import com.daylink.app.data.local.dao.AdvancedNotificationFilterDao
import com.daylink.app.data.remote.api.AdvancedNotificationFiltersApi
import com.daylink.app.data.remote.models.AdvancedFilterUpdateRequest
import com.daylink.app.data.remote.models.toCreateRequest
import com.daylink.app.data.remote.models.toEntity
import com.daylink.app.data.remote.models.toUpdateRequest
import com.daylink.app.di.IoDispatcher
import com.daylink.app.domain.models.AdvancedNotificationFilter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for advanced notification filter operations.
 *
 * Provides a clean API for filter CRUD operations and encapsulates
 * data access logic for the filter system.
 *
 * Sync Strategy:
 * - Local-first: All operations first modify local database
 * - Background sync: After local success, sync with backend
 * - Error handling: Backend errors logged but don't fail local operations
 * - Periodic sync: Sync all filters from backend on app startup
 *
 * BACKEND SYNC STATUS:
 * - Backend sync is currently DISABLED (ENABLE_BACKEND_SYNC = false)
 * - All filter operations work with local Room database only
 * - To enable backend sync when API is deployed, set ENABLE_BACKEND_SYNC = true
 */
@Singleton
class AdvancedNotificationFilterRepository @Inject constructor(
    private val filterDao: AdvancedNotificationFilterDao,
    private val filterApi: AdvancedNotificationFiltersApi,
    private val notificationRepository: NotificationRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {
    companion object {
        /**
         * Feature flag: Enable/disable backend synchronization
         *
         * Set to false for local-only testing (backend not deployed yet)
         * Set to true when backend API endpoints are ready
         */
        private const val ENABLE_BACKEND_SYNC = true
    }
    /**
     * Get all filters for workspace
     */
    suspend fun getFilters(workspaceId: String): List<AdvancedNotificationFilter> = withContext(ioDispatcher) {
        try {
            filterDao.getByWorkspace(workspaceId).map { AdvancedNotificationFilter.fromEntity(it) }
        } catch (e: Exception) {
            Timber.e(e, "Failed to get filters for workspace $workspaceId")
            emptyList()
        }
    }

    /**
     * Observe filters for workspace (reactive updates)
     */
    fun observeFilters(workspaceId: String): Flow<List<AdvancedNotificationFilter>> {
        return filterDao.observeByWorkspace(workspaceId)
            .map { entities -> entities.map { AdvancedNotificationFilter.fromEntity(it) } }
            .flowOn(ioDispatcher)
    }

    /**
     * Get enabled filters for workspace (for filter evaluation)
     */
    suspend fun getEnabledFilters(workspaceId: String): List<AdvancedNotificationFilter> = withContext(ioDispatcher) {
        try {
            filterDao.getEnabledByWorkspace(workspaceId).map { AdvancedNotificationFilter.fromEntity(it) }
        } catch (e: Exception) {
            Timber.e(e, "Failed to get enabled filters for workspace $workspaceId")
            emptyList()
        }
    }

    /**
     * Get filter by ID
     */
    suspend fun getFilterById(id: String): AdvancedNotificationFilter? = withContext(ioDispatcher) {
        try {
            filterDao.getById(id)?.let { AdvancedNotificationFilter.fromEntity(it) }
        } catch (e: Exception) {
            Timber.e(e, "Failed to get filter by ID $id")
            null
        }
    }

    /**
     * Create new filter (local-first with backend sync)
     */
    suspend fun createFilter(filter: AdvancedNotificationFilter): String = withContext(ioDispatcher) {
        Timber.d("AdvancedNotificationFilterRepository.createFilter() called - id=${filter.id}, name=${filter.name}")

        try {
            // Step 1: Save to local database first (local-first strategy)
            val entity = filter.toEntity()
            Timber.d("Converted filter to entity, calling DAO.insert()")

            val rowId = filterDao.insert(entity)
            Timber.i("DAO.insert() returned rowId=$rowId, filter ${entity.id} saved locally for workspace ${entity.workspaceId}")

            // Track the final ID to return (will be backend ID if sync succeeds, local ID otherwise)
            var finalId = entity.id

            // Step 2: Sync with backend (non-blocking, errors don't fail local operation)
            // BACKEND SYNC DISABLED - Uncomment when backend API is deployed
            if (ENABLE_BACKEND_SYNC) {
                try {
                    val request = filter.toCreateRequest()
                    val response = filterApi.createFilter(filter.workspaceId, request)

                    if (response.isSuccessful) {
                        val backendFilter = response.body()
                        if (backendFilter != null) {
                            // Backend generates its own ID, so we need to replace local filter
                            // Step 2a: Delete the local filter with temporary ID
                            filterDao.hardDelete(entity.id)
                            Timber.d("Deleted local filter ${entity.id} (temporary ID)")

                            // Step 2b: Insert backend filter with backend's ID
                            val backendEntity = backendFilter.toEntity()
                            filterDao.insert(backendEntity)
                            finalId = backendEntity.id
                            Timber.i("Replaced local filter ${entity.id} with backend filter ${backendEntity.id}")
                        }
                    } else {
                        Timber.w("Backend sync failed for filter ${entity.id}: ${response.code()} ${response.message()}")
                    }
                } catch (e: Exception) {
                    Timber.w(e, "Failed to sync filter ${entity.id} with backend (local save succeeded)")
                }
            } else {
                Timber.d("Backend sync skipped for filter ${entity.id} (ENABLE_BACKEND_SYNC = false)")
            }

            Timber.d("Returning filter id: $finalId")
            finalId
        } catch (e: Exception) {
            Timber.e(e, "Failed to create filter for workspace ${filter.workspaceId}")
            throw e
        }
    }

    /**
     * Update existing filter (local-first with backend sync)
     */
    suspend fun updateFilter(filter: AdvancedNotificationFilter) = withContext(ioDispatcher) {
        try {
            // Step 1: Update local database first
            val entity = filter.copy(updatedAt = System.currentTimeMillis()).toEntity()
            filterDao.update(entity)
            Timber.i("Updated filter ${entity.id} locally")

            // Step 2: Sync with backend (non-blocking, errors don't fail local operation)
            // BACKEND SYNC DISABLED - Uncomment when backend API is deployed
            if (ENABLE_BACKEND_SYNC) {
                try {
                    val request = filter.toUpdateRequest()
                    val response = filterApi.updateFilter(filter.workspaceId, filter.id, request)

                    if (response.isSuccessful) {
                        val backendFilter = response.body()
                        if (backendFilter != null) {
                            // Update local entity with backend data
                            val updatedEntity = backendFilter.toEntity()
                            filterDao.update(updatedEntity)
                            Timber.i("Synced filter ${entity.id} update with backend successfully")
                        }
                    } else {
                        Timber.w("Backend sync failed for filter ${entity.id} update: ${response.code()} ${response.message()}")
                    }
                } catch (e: Exception) {
                    Timber.w(e, "Failed to sync filter ${entity.id} update with backend (local update succeeded)")
                }
            } else {
                Timber.d("Backend sync skipped for filter ${entity.id} update (ENABLE_BACKEND_SYNC = false)")
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to update filter ${filter.id}")
            throw e
        }
    }

    /**
     * Toggle filter enabled state
     * Updates local database first (optimistic), then syncs with backend
     */
    suspend fun toggleFilterEnabled(id: String, isEnabled: Boolean) = withContext(ioDispatcher) {
        try {
            // Step 1: Update local database first (local-first strategy)
            val now = System.currentTimeMillis()
            filterDao.toggleEnabled(id, isEnabled, now)
            Timber.i("Toggled filter $id enabled=$isEnabled locally")

            // Step 2: Get filter to extract workspace ID for backend call
            val filter = filterDao.getById(id)
            if (filter == null) {
                Timber.w("Filter $id not found for backend sync")
                return@withContext
            }

            // Step 3: Sync with backend (non-blocking, errors don't fail local operation)
            if (ENABLE_BACKEND_SYNC) {
                try {
                    // Create update request with ONLY isEnabled field (partial update)
                    val request = AdvancedFilterUpdateRequest(isEnabled = isEnabled)
                    val response = filterApi.updateFilter(filter.workspaceId, id, request)

                    if (response.isSuccessful) {
                        val backendFilter = response.body()
                        if (backendFilter != null) {
                            // Update local DB with backend response to ensure consistency
                            val updatedEntity = backendFilter.toEntity()
                            filterDao.update(updatedEntity)
                            Timber.i("Synced filter $id enabled=$isEnabled with backend successfully")
                        }
                    } else {
                        Timber.w("Backend sync failed for filter $id toggle: ${response.code()} ${response.message()}")
                    }
                } catch (e: Exception) {
                    // Log but don't throw - local update already succeeded
                    Timber.w(e, "Failed to sync filter $id toggle with backend (local update succeeded)")
                }
            } else {
                Timber.d("Backend sync skipped for filter $id toggle (ENABLE_BACKEND_SYNC = false)")
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to toggle filter $id")
            throw e
        }
    }

    /**
     * Delete filter (soft delete with backend sync)
     */
    suspend fun deleteFilter(id: String) = withContext(ioDispatcher) {
        try {
            // Step 1: Get filter to extract workspace ID for backend call
            val filter = filterDao.getById(id)
            if (filter == null) {
                Timber.w("Filter $id not found for deletion")
                return@withContext
            }

            // Step 2: Soft delete locally first
            val now = System.currentTimeMillis()
            filterDao.softDelete(id, now)
            Timber.i("Deleted filter $id locally")

            // Step 3: Sync with backend (non-blocking, errors don't fail local operation)
            // BACKEND SYNC DISABLED - Uncomment when backend API is deployed
            if (ENABLE_BACKEND_SYNC) {
                try {
                    val response = filterApi.deleteFilter(filter.workspaceId, id)

                    if (response.isSuccessful) {
                        Timber.i("Synced filter $id deletion with backend successfully")
                    } else {
                        Timber.w("Backend sync failed for filter $id deletion: ${response.code()} ${response.message()}")
                    }
                } catch (e: Exception) {
                    Timber.w(e, "Failed to sync filter $id deletion with backend (local delete succeeded)")
                }
            } else {
                Timber.d("Backend sync skipped for filter $id deletion (ENABLE_BACKEND_SYNC = false)")
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to delete filter $id")
            throw e
        }
    }

    /**
     * Get filter count for workspace
     */
    suspend fun getFilterCount(workspaceId: String): Int = withContext(ioDispatcher) {
        try {
            filterDao.getFilterCount(workspaceId)
        } catch (e: Exception) {
            Timber.e(e, "Failed to get filter count for workspace $workspaceId")
            0
        }
    }

    /**
     * Export filters to JSON string (for backup)
     */
    suspend fun exportFiltersToJson(workspaceId: String): String = withContext(ioDispatcher) {
        try {
            val filters = filterDao.exportFilters(workspaceId).map { AdvancedNotificationFilter.fromEntity(it) }
            Json.encodeToString(filters)
        } catch (e: Exception) {
            Timber.e(e, "Failed to export filters for workspace $workspaceId")
            "[]"
        }
    }

    /**
     * Import filters from JSON string
     * Returns number of successfully imported filters
     */
    suspend fun importFiltersFromJson(workspaceId: String, userId: String, json: String): Int = withContext(ioDispatcher) {
        try {
            val filters = Json.decodeFromString<List<AdvancedNotificationFilter>>(json)
            var importedCount = 0

            filters.forEach { filter ->
                try {
                    val newFilter = filter.copy(
                        id = UUID.randomUUID().toString(),
                        workspaceId = workspaceId,
                        userId = userId,
                        createdAt = System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis(),
                        deletedAt = null
                    )
                    filterDao.insert(newFilter.toEntity())
                    importedCount++
                } catch (e: Exception) {
                    Timber.w(e, "Failed to import individual filter: ${filter.name}")
                }
            }

            Timber.i("Imported $importedCount filters for workspace $workspaceId")
            importedCount
        } catch (e: Exception) {
            Timber.e(e, "Failed to import filters from JSON for workspace $workspaceId")
            0
        }
    }

    /**
     * Sync all filters from backend for a workspace
     *
     * This pulls all filters from the backend and updates the local database.
     * Should be called on app startup or when user switches workspaces.
     *
     * BACKEND SYNC DISABLED: This method returns 0 when ENABLE_BACKEND_SYNC = false
     *
     * @param workspaceId Workspace UUID
     * @return Number of filters synced from backend
     */
    suspend fun syncFiltersFromBackend(workspaceId: String): Int = withContext(ioDispatcher) {
        // BACKEND SYNC DISABLED - Uncomment when backend API is deployed
        if (!ENABLE_BACKEND_SYNC) {
            Timber.d("Backend sync skipped for workspace $workspaceId (ENABLE_BACKEND_SYNC = false)")
            return@withContext 0
        }

        try {
            Timber.i("Syncing filters from backend for workspace $workspaceId")

            val response = filterApi.getFilters(
                workspaceId = workspaceId,
                enabledOnly = false,
                limit = 200,  // Get all filters (max 200 per page)
                offset = 0
            )

            if (!response.isSuccessful) {
                Timber.w("Failed to sync filters from backend: ${response.code()} ${response.message()}")
                return@withContext 0
            }

            val filterListResponse = response.body()
            if (filterListResponse == null) {
                Timber.w("Backend returned null response for filters sync")
                return@withContext 0
            }

            val backendFilters = filterListResponse.filters
            Timber.i("Received ${backendFilters.size} filters from backend")

            // Convert all filters to entities
            val entities = backendFilters.mapNotNull { filterResponse ->
                try {
                    filterResponse.toEntity()
                } catch (e: Exception) {
                    Timber.w(e, "Failed to convert filter ${filterResponse.id} to entity")
                    null
                }
            }

            // Step 1: Delete local filters that no longer exist on backend
            // This ensures deleted filters are removed from local database
            if (entities.isEmpty()) {
                // Backend has no filters - delete all local filters for this workspace
                filterDao.deleteAllForWorkspace(workspaceId)
                Timber.i("Backend has no filters, deleted all local filters for workspace")
            } else {
                // Backend has filters - keep only those that exist on backend
                val backendFilterIds = entities.map { it.id }
                filterDao.deleteNotInList(workspaceId, backendFilterIds)
                Timber.d("Deleted local filters not present in backend response")
            }

            // Step 2: Bulk upsert all filters to local database (REPLACE strategy handles conflicts)
            // Backend is source of truth - local changes will be overwritten
            // This will replace any existing filters with matching IDs (preventing duplicates)
            if (entities.isNotEmpty()) {
                filterDao.insertAll(entities)
                Timber.i("Successfully synced ${entities.size} filters from backend (backend = source of truth)")
            }

            entities.size
        } catch (e: Exception) {
            Timber.e(e, "Failed to sync filters from backend for workspace $workspaceId")
            0
        }
    }

    /**
     * Trigger immediate notification sync after filter changes
     *
     * **Purpose**: When a user creates/updates/deletes a filter, immediately sync notifications
     * from backend to refresh filteredOut values based on new filter state.
     *
     * **Use Case**: Immediate feedback after filter changes (Option A - Backend as Single Source of Truth)
     * - User creates filter → trigger sync → UI shows updated filteredOut state
     * - User updates filter → trigger sync → UI shows updated filteredOut state
     * - User deletes filter → trigger sync → UI shows updated filteredOut state
     * - User toggles filter enabled → trigger sync → UI shows updated filteredOut state
     *
     * **Implementation**: Calls NotificationRepository.syncNotificationsFromBackend() with showFiltered=true
     * to fetch all notifications (including filtered ones) with updated filteredOut values from backend.
     *
     * @param workspaceId Workspace UUID
     * @return Number of notifications synced, or 0 on error
     */
    suspend fun triggerNotificationSync(workspaceId: String): Int = withContext(ioDispatcher) {
        try {
            Timber.i("Triggering immediate notification sync after filter change for workspace $workspaceId")
            val result = notificationRepository.syncNotificationsFromBackend(workspaceId, showFiltered = true)

            if (result.isSuccess) {
                val count = result.getOrDefault(0)
                Timber.i("Successfully synced $count notifications after filter change")
                count
            } else {
                Timber.w("Failed to sync notifications after filter change: ${result.exceptionOrNull()?.message}")
                0
            }
        } catch (e: Exception) {
            Timber.e(e, "Exception during notification sync after filter change")
            0
        }
    }
}
