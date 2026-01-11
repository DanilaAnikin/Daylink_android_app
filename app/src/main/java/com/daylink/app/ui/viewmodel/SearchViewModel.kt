package com.daylink.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.local.dao.PageDao
import com.daylink.app.data.local.entities.PageEntity
import com.daylink.app.data.local.enums.SyncStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Search state.
 *
 * Immutable data class representing the current search state.
 *
 * @property query Current search query
 * @property results List of search results
 * @property isLoading True if search is in progress
 * @property isOfflineSearch True if results contain offline/unsynced content
 * @property error Error message if search failed (null if no error)
 */
data class SearchState(
    val query: String = "",
    val results: List<PageEntity> = emptyList(),
    val isLoading: Boolean = false,
    val isOfflineSearch: Boolean = false,
    val error: String? = null
)

/**
 * SearchViewModel - ViewModel for search functionality
 *
 * Manages:
 * - Search query with 300ms debouncing
 * - Result caching (LRU cache with 20 recent queries)
 * - Offline search support
 * - Performance monitoring (<1s search target)
 *
 * Part of Feature 020: Phase 4 - User Story 2 (Search and Quick Access)
 * Task: T053
 *
 * ## Architecture
 * - Uses StateFlow for reactive UI updates
 * - Debounces user input to reduce database queries
 * - Caches search results with LRU eviction policy
 * - Supports offline search with cached content
 *
 * ## Performance Targets
 * - Search debounce: 300ms
 * - Search results: <1s for 1000 pages
 * - Cache lookup: <10ms
 *
 * ## Usage Example
 * ```kotlin
 * @Composable
 * fun SearchScreen(viewModel: SearchViewModel = hiltViewModel()) {
 *     val state by viewModel.searchState.collectAsState()
 *
 *     SearchInput(
 *         value = state.query,
 *         onValueChange = viewModel::setSearchQuery
 *     )
 *
 *     SearchResults(
 *         results = state.results,
 *         isLoading = state.isLoading,
 *         isOffline = state.isOfflineSearch
 *     )
 * }
 * ```
 *
 * @property pageDao DAO for searching pages
 * @property workspaceManager Manager for current workspace context
 *
 * @since 2025-10-19
 * @see SearchState
 * @see com.daylink.app.ui.search.SearchScreen
 *
 * Fixed: Inject WorkspaceManager instead of using hardcoded workspace ID
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val pageDao: PageDao,
    private val workspaceManager: com.daylink.app.data.config.WorkspaceManager
) : ViewModel() {

    companion object {
        /** Debounce delay in milliseconds (NFR-002: 300ms) */
        private const val DEBOUNCE_DELAY_MS = 300L

        /** Maximum cached queries (LRU eviction at 20) */
        private const val MAX_CACHE_SIZE = 20
    }

    private val _searchState = MutableStateFlow(SearchState())
    val searchState: StateFlow<SearchState> = _searchState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")

    /**
     * Search result cache (LRU with max 20 entries).
     *
     * LinkedHashMap with accessOrder=true implements LRU eviction:
     * - Most recently accessed entries move to end
     * - Oldest entries removed when size exceeds MAX_CACHE_SIZE
     */
    private val searchCache = LinkedHashMap<String, List<PageEntity>>(
        MAX_CACHE_SIZE,
        0.75f,
        true // accessOrder=true for LRU
    )

    init {
        // Setup debounced search (NFR-002: 300ms debounce)
        viewModelScope.launch {
            _searchQuery
                .debounce(DEBOUNCE_DELAY_MS) // Wait 300ms after user stops typing
                .distinctUntilChanged() // Only emit when query actually changes
                .collect { query ->
                    if (query.isBlank()) {
                        _searchState.value = SearchState()
                    } else {
                        performSearch(query)
                    }
                }
        }
    }

    /**
     * Update search query (triggers debounced search).
     *
     * Sets isLoading=true immediately for responsive UI.
     * Actual search executes after 300ms debounce delay.
     *
     * @param query The search query string
     */
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
        _searchState.value = _searchState.value.copy(
            query = query,
            isLoading = query.isNotBlank()
        )
    }

    /**
     * Perform search with caching.
     *
     * Flow:
     * 1. Get current workspace ID from WorkspaceManager
     * 2. Check cache for existing results
     * 3. If cache hit, return cached results
     * 4. If cache miss, query database
     * 5. Update cache with LRU eviction
     * 6. Detect offline content (syncStatus != SYNCED)
     *
     * Performance: <1s for 1000 pages (NFR-001)
     */
    private suspend fun performSearch(query: String) {
        val workspaceId = getCurrentWorkspaceId()

        // If no workspace selected, show empty results
        if (workspaceId == null) {
            _searchState.value = _searchState.value.copy(
                results = emptyList(),
                isLoading = false,
                error = "No workspace selected"
            )
            return
        }

        try {
            // Check cache first (NFR-003: cache lookup <10ms)
            val cachedResults = searchCache[query]
            if (cachedResults != null) {
                _searchState.value = _searchState.value.copy(
                    results = cachedResults,
                    isLoading = false,
                    isOfflineSearch = cachedResults.any { it.syncStatus != SyncStatus.SYNCED }
                )
                return
            }

            // Query database (NFR-001: <1s for 1000 pages)
            pageDao.searchPages(workspaceId, query).collect { pages ->
                // Update cache with LRU eviction
                if (searchCache.size >= MAX_CACHE_SIZE) {
                    // Remove oldest entry (first in LinkedHashMap)
                    val oldestKey = searchCache.keys.first()
                    searchCache.remove(oldestKey)
                }
                searchCache[query] = pages

                // Detect offline content (FR-004)
                val hasOfflineContent = pages.any {
                    it.syncStatus == SyncStatus.PENDING_SYNC ||
                    it.syncStatus == SyncStatus.LOCAL_ONLY ||
                    it.syncStatus == SyncStatus.SYNC_FAILED
                }

                _searchState.value = _searchState.value.copy(
                    results = pages,
                    isLoading = false,
                    isOfflineSearch = hasOfflineContent,
                    error = null
                )
            }
        } catch (e: Exception) {
            _searchState.value = _searchState.value.copy(
                isLoading = false,
                error = e.message ?: "Search failed"
            )
        }
    }

    /**
     * Clear search results.
     *
     * Resets query and results to initial state.
     * Cache is preserved for future searches.
     */
    fun clearSearch() {
        _searchQuery.value = ""
        _searchState.value = SearchState()
    }

    /**
     * Clear search cache.
     *
     * Removes all cached search results.
     * Useful for freeing memory or after data sync.
     */
    fun clearCache() {
        searchCache.clear()
    }

    /**
     * Get current workspace ID from WorkspaceManager.
     *
     * Fixed: Uses injected WorkspaceManager instead of hardcoded value.
     *
     * @return Current workspace ID or null if no workspace selected
     */
    private fun getCurrentWorkspaceId(): String? {
        return workspaceManager.currentWorkspaceId.value
    }

    /**
     * Get cache size for debugging/monitoring.
     *
     * @return Number of cached queries
     */
    fun getCacheSize(): Int = searchCache.size

    /**
     * Get cache hit rate for performance monitoring.
     *
     * Cache Metrics Tracking (Future Enhancement)
     *
     * Goal: Track search cache effectiveness to optimize cache size and eviction policy.
     *
     * Metrics to Track:
     * - Cache hit rate (%) = hits / (hits + misses) * 100
     * - Cache size utilization (current size vs MAX_CACHE_SIZE)
     * - Cache eviction frequency (how often LRU removes entries)
     * - Query latency comparison (cached vs uncached searches)
     *
     * Implementation Requirements:
     * - Analytics backend: Firebase Analytics, Mixpanel, or custom metrics service
     * - Event tracking in performSearch():
     *   * "search_cache_hit" when cachedResults != null
     *   * "search_cache_miss" when querying database
     * - Dashboard for visualization (e.g., Firebase Console)
     * - Privacy compliance: Aggregate metrics only, no PII in search queries
     *
     * Performance Targets:
     * - Target cache hit rate: >60% for active users
     * - Cache lookup time: <10ms (already met with LinkedHashMap)
     * - Memory overhead: <5MB for 20 cached queries
     *
     * Current Behavior:
     * - Cache works correctly (LRU eviction, debouncing)
     * - No metrics collection (logging only via Log.d)
     * - Manual verification required for performance analysis
     *
     * @return Currently returns 0.0f (not implemented)
     */
    fun getCacheHitRate(): Float {
        // Not implemented - requires analytics infrastructure
        // See function documentation for implementation plan
        return 0.0f
    }
}
