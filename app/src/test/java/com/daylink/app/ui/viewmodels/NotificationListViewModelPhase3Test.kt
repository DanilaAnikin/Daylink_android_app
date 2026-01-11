// ui/viewmodels/NotificationListViewModelPhase3Test.kt
package com.daylink.app.ui.viewmodels

import app.cash.turbine.test
import com.daylink.app.domain.models.AIProcessingStatus
import com.daylink.app.domain.models.FilteringStatus
import com.daylink.app.domain.models.Notification
import com.daylink.app.domain.models.SourceChannel
import com.daylink.app.domain.usecases.GetNotificationsUseCase
import com.daylink.app.domain.usecases.SearchNotificationsUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID
import kotlin.system.measureTimeMillis
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Unit tests for NotificationListViewModel - Phase 3: User Story 1 (T031)
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 3 - User Story 1: View and Search Notification History
 *
 * Tests notification list loading, search debouncing (300ms), filter toggle, pagination,
 * and workspace switching (< 200ms target).
 *
 * **Test Coverage**:
 * - Load Notifications: Initial load, page loading
 * - Search: Debouncing (300ms), query updates, result filtering
 * - Filter Toggle: Show all vs passed only
 * - Pagination: Infinite scroll, has more pages detection
 * - Workspace Switching: Cancel previous, load new workspace
 * - Performance: Workspace switch < 200ms, search debounce exactly 300ms
 *
 * @see NotificationListViewModel ViewModel implementation
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NotificationListViewModelPhase3Test {

    private lateinit var viewModel: NotificationListViewModel
    private lateinit var getNotificationsUseCase: GetNotificationsUseCase
    private lateinit var searchNotificationsUseCase: SearchNotificationsUseCase
    private val testDispatcher = StandardTestDispatcher()

    private val testWorkspaceId = "test-workspace-${UUID.randomUUID()}"

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        // Mock use cases
        getNotificationsUseCase = mockk(relaxed = true)
        searchNotificationsUseCase = mockk(relaxed = true)

        // Create viewModel
        viewModel = NotificationListViewModel(
            getNotificationsUseCase = getNotificationsUseCase,
            searchNotificationsUseCase = searchNotificationsUseCase
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ========================================================================
    // Load Notifications Tests
    // ========================================================================

    @Test
    fun `loadNotifications updates StateFlow with notifications`() = runTest(testDispatcher) {
        // Given: Use case returns notifications
        val notifications = createTestNotifications(count = 10)
        val flow = flowOf(notifications)

        coEvery {
            getNotificationsUseCase(testWorkspaceId, 0, 50, true)
        } returns flow

        // When: Load notifications
        viewModel.loadNotifications(testWorkspaceId)
        advanceUntilIdle()

        // Then: Notifications StateFlow should be updated
        viewModel.notifications.test {
            val items = awaitItem()
            assertEquals(10, items.size, "Should have 10 notifications")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `loadNotifications sets isLoading to true during load`() = runTest(testDispatcher) {
        // Given: Use case with delayed response
        val notifications = createTestNotifications(count = 5)
        val flow = flow {
            delay(100)
            emit(notifications)
        }

        coEvery {
            getNotificationsUseCase(testWorkspaceId, 0, 50, true)
        } returns flow

        // When: Load notifications
        viewModel.isLoading.test {
            // Initial state should be false
            assertFalse(awaitItem(), "Initial loading state should be false")

            viewModel.loadNotifications(testWorkspaceId)
            advanceTimeBy(50)

            // Should be true while loading
            assertTrue(awaitItem(), "Loading state should be true during load")

            advanceUntilIdle()

            // Should be false after load completes
            assertFalse(awaitItem(), "Loading state should be false after load")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `loadNotifications resets current page to 0`() = runTest(testDispatcher) {
        // Given: Current page is 2
        viewModel.loadNextPage()
        viewModel.loadNextPage()
        advanceUntilIdle()

        val notifications = createTestNotifications(count = 10)
        coEvery {
            getNotificationsUseCase(any(), any(), any(), any())
        } returns flowOf(notifications)

        // When: Load notifications for new workspace
        viewModel.loadNotifications(testWorkspaceId)
        advanceUntilIdle()

        // Then: Current page should be reset to 0
        viewModel.currentPage.test {
            assertEquals(0, awaitItem(), "Current page should be reset to 0")
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ========================================================================
    // Search Debouncing Tests
    // ========================================================================

    @Test
    fun `searchNotifications debounces queries with 300ms delay`() = runTest(testDispatcher) {
        // Given: Search use case configured
        val searchResults = createTestNotifications(count = 3)
        coEvery {
            searchNotificationsUseCase(any(), any(), any(), any())
        } returns searchResults

        // When: Update search query multiple times rapidly
        viewModel.setSearchQuery("ur")
        advanceTimeBy(100) // 100ms

        viewModel.setSearchQuery("urg")
        advanceTimeBy(100) // 200ms total

        viewModel.setSearchQuery("urgent")
        advanceTimeBy(100) // 300ms total

        // Then: Search should not have been executed yet (still debouncing)
        coVerify(exactly = 0) {
            searchNotificationsUseCase(any(), any(), any(), any())
        }

        // When: Wait for debounce to complete
        advanceTimeBy(300) // 600ms total (300ms after last query)
        advanceUntilIdle()

        // Then: Search should be executed exactly once with final query
        coVerify(exactly = 1) {
            searchNotificationsUseCase(testWorkspaceId, "urgent", 0, 50)
        }
    }

    @Test
    fun `searchNotifications updates notifications StateFlow with search results`() = runTest(testDispatcher) {
        // Given: Search results
        val searchResults = createTestNotifications(count = 5)
        coEvery {
            searchNotificationsUseCase(testWorkspaceId, "meeting", 0, 50)
        } returns searchResults

        // Load initial workspace
        coEvery {
            getNotificationsUseCase(testWorkspaceId, 0, 50, true)
        } returns flowOf(createTestNotifications(count = 10))

        viewModel.loadNotifications(testWorkspaceId)
        advanceUntilIdle()

        // When: Set search query
        viewModel.setSearchQuery("meeting")
        advanceTimeBy(300) // Wait for debounce
        advanceUntilIdle()

        // Then: Notifications should be search results
        viewModel.notifications.test {
            val items = awaitItem()
            assertEquals(5, items.size, "Should have 5 search results")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `clearSearch reloads all notifications`() = runTest(testDispatcher) {
        // Given: Search results displayed
        val allNotifications = createTestNotifications(count = 10)
        val searchResults = createTestNotifications(count = 3)

        coEvery {
            getNotificationsUseCase(testWorkspaceId, 0, 50, true)
        } returns flowOf(allNotifications)

        coEvery {
            searchNotificationsUseCase(testWorkspaceId, "meeting", 0, 50)
        } returns searchResults

        viewModel.loadNotifications(testWorkspaceId)
        advanceUntilIdle()

        viewModel.setSearchQuery("meeting")
        advanceTimeBy(300)
        advanceUntilIdle()

        // When: Clear search
        viewModel.clearSearch()
        advanceUntilIdle()

        // Then: Should reload all notifications
        viewModel.notifications.test {
            val items = awaitItem()
            assertEquals(10, items.size, "Should show all notifications again")
            cancelAndIgnoreRemainingEvents()
        }

        // Search query should be empty
        viewModel.searchQuery.test {
            assertEquals("", awaitItem(), "Search query should be empty")
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ========================================================================
    // Filter Toggle Tests (REMOVED - Feature 039)
    // ========================================================================
    // Note: toggleFilter() function and UI toggle have been removed as part of Feature 039.
    // The showFiltered state is now always true (show all notifications).
    // Test removed to prevent compilation errors.

    // @Test
    // fun `toggleFilter updates filter state and reloads notifications`() = runTest(testDispatcher) {
    //     // REMOVED: toggleFilter() function no longer exists
    // }

    // ========================================================================
    // Pagination Tests
    // ========================================================================

    @Test
    fun `loadNextPage appends results to existing list`() = runTest(testDispatcher) {
        // Given: First page loaded
        val page0Notifications = createTestNotifications(count = 50)
        val page1Notifications = createTestNotifications(count = 50)

        coEvery {
            getNotificationsUseCase(testWorkspaceId, 0, 50, true)
        } returns flowOf(page0Notifications)

        coEvery {
            getNotificationsUseCase(testWorkspaceId, 1, 50, true)
        } returns flowOf(page1Notifications)

        viewModel.loadNotifications(testWorkspaceId)
        advanceUntilIdle()

        // When: Load next page
        viewModel.loadNextPage()
        advanceUntilIdle()

        // Then: Should have 100 notifications (page 0 + page 1)
        viewModel.notifications.test {
            val items = awaitItem()
            assertEquals(100, items.size, "Should have 100 notifications (2 pages)")
            cancelAndIgnoreRemainingEvents()
        }

        // Current page should be 1
        viewModel.currentPage.test {
            assertEquals(1, awaitItem(), "Current page should be 1")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `loadNextPage sets hasMorePages to false when page is not full`() = runTest(testDispatcher) {
        // Given: First page loaded
        val page0Notifications = createTestNotifications(count = 50)
        val page1Notifications = createTestNotifications(count = 20) // Not full page

        coEvery {
            getNotificationsUseCase(testWorkspaceId, 0, 50, true)
        } returns flowOf(page0Notifications)

        coEvery {
            getNotificationsUseCase(testWorkspaceId, 1, 50, true)
        } returns flowOf(page1Notifications)

        viewModel.loadNotifications(testWorkspaceId)
        advanceUntilIdle()

        // When: Load next page (returns partial page)
        viewModel.loadNextPage()
        advanceUntilIdle()

        // Then: hasMorePages should be false
        viewModel.hasMorePages.test {
            assertFalse(awaitItem(), "hasMorePages should be false for partial page")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `loadNextPage does not load if already loading`() = runTest(testDispatcher) {
        // Given: First page loading
        val notifications = createTestNotifications(count = 50)
        val flow = flow {
            delay(1000) // Long delay to simulate loading
            emit(notifications)
        }

        coEvery {
            getNotificationsUseCase(any(), any(), any(), any())
        } returns flow

        viewModel.loadNotifications(testWorkspaceId)
        advanceTimeBy(100) // Start loading

        // When: Try to load next page while loading
        viewModel.loadNextPage()
        advanceUntilIdle()

        // Then: Should not call use case for page 1 (still loading page 0)
        coVerify(exactly = 1) {
            getNotificationsUseCase(any(), any(), any(), any())
        }
    }

    // ========================================================================
    // Workspace Switching Tests
    // ========================================================================

    @Test
    fun `switchWorkspace cancels previous request and loads new workspace within 200ms`() = runTest(testDispatcher) {
        // Given: First workspace loaded
        val workspace1Notifications = createTestNotifications(count = 10)
        val workspace2Notifications = createTestNotifications(count = 15)

        coEvery {
            getNotificationsUseCase("workspace-1", 0, 50, true)
        } returns flowOf(workspace1Notifications)

        coEvery {
            getNotificationsUseCase("workspace-2", 0, 50, true)
        } returns flowOf(workspace2Notifications)

        viewModel.loadNotifications("workspace-1")
        advanceUntilIdle()

        // When: Switch workspace and measure time
        val elapsed = measureTimeMillis {
            viewModel.loadNotifications("workspace-2")
            advanceUntilIdle()
        }

        // Then: Should complete within 200ms (SC-004 target)
        assertTrue(elapsed < 200, "Workspace switch should complete in <200ms, took ${elapsed}ms")

        // Should have new workspace notifications
        viewModel.notifications.test {
            val items = awaitItem()
            assertEquals(15, items.size, "Should have workspace-2 notifications")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `switchWorkspace clears previous list before loading new workspace`() = runTest(testDispatcher) {
        // Given: First workspace loaded
        val workspace1Notifications = createTestNotifications(count = 10)
        val workspace2Notifications = createTestNotifications(count = 15)

        coEvery {
            getNotificationsUseCase("workspace-1", 0, 50, true)
        } returns flowOf(workspace1Notifications)

        coEvery {
            getNotificationsUseCase("workspace-2", 0, 50, true)
        } returns flow {
            delay(100) // Simulate loading delay
            emit(workspace2Notifications)
        }

        viewModel.loadNotifications("workspace-1")
        advanceUntilIdle()

        // When: Switch workspace
        viewModel.notifications.test {
            // Initial state: workspace-1 notifications
            assertEquals(10, awaitItem().size)

            viewModel.loadNotifications("workspace-2")
            advanceTimeBy(10) // Small delay

            // Then: List should be cleared immediately
            assertEquals(0, awaitItem().size, "List should be cleared when switching workspace")

            advanceUntilIdle()

            // New workspace notifications should load
            assertEquals(15, awaitItem().size, "New workspace notifications should load")
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ========================================================================
    // Refresh Tests
    // ========================================================================

    @Test
    fun `refresh reloads first page and updates list`() = runTest(testDispatcher) {
        // Given: Notifications loaded
        val initialNotifications = createTestNotifications(count = 10)
        val refreshedNotifications = createTestNotifications(count = 12)

        coEvery {
            getNotificationsUseCase(testWorkspaceId, 0, 50, true)
        } returnsMany listOf(flowOf(initialNotifications), flowOf(refreshedNotifications))

        viewModel.loadNotifications(testWorkspaceId)
        advanceUntilIdle()

        // When: Refresh
        viewModel.refresh()
        advanceUntilIdle()

        // Then: Should have refreshed notifications
        viewModel.notifications.test {
            val items = awaitItem()
            assertEquals(12, items.size, "Should have refreshed notifications")
            cancelAndIgnoreRemainingEvents()
        }

        // isRefreshing should be false after refresh
        viewModel.isRefreshing.test {
            assertFalse(awaitItem(), "isRefreshing should be false after refresh")
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ========================================================================
    // Error Handling Tests
    // ========================================================================

    @Test
    fun `loadNotifications handles errors gracefully`() = runTest(testDispatcher) {
        // Given: Use case throws exception
        coEvery {
            getNotificationsUseCase(testWorkspaceId, 0, 50, true)
        } throws RuntimeException("Network error")

        // When: Load notifications
        viewModel.loadNotifications(testWorkspaceId)
        advanceUntilIdle()

        // Then: Error message should be set
        viewModel.errorMessage.test {
            val error = awaitItem()
            assertTrue(error != null && error.contains("Network error"), "Error message should be set")
            cancelAndIgnoreRemainingEvents()
        }

        // isLoading should be false
        viewModel.isLoading.test {
            assertFalse(awaitItem(), "isLoading should be false after error")
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ========================================================================
    // Helper Methods
    // ========================================================================

    private fun createTestNotifications(count: Int): List<Notification> {
        return (0 until count).map { i ->
            Notification(
                id = UUID.randomUUID().toString(),
                workspaceId = testWorkspaceId,
                message = "Test notification $i",
                sourceApp = "com.test.app",
                sourceChannel = SourceChannel.MOBILE_NOTIFICATION,
                filteringStatus = FilteringStatus.PASSED,
                filteringReason = null,
                aiProcessingStatus = AIProcessingStatus.NOT_PROCESSED,
                aiReasoning = null,
                originalMessage = null,
                forwardedChannels = emptyList(),
                createdAt = System.currentTimeMillis() - (i * 1000L),
                updatedAt = System.currentTimeMillis(),
                deletedAt = null,
                lastAccessedAt = System.currentTimeMillis(),
                retentionPeriodDays = 7
            )
        }
    }
}
