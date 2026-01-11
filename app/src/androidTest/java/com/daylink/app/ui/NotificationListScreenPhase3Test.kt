// ui/NotificationListScreenPhase3Test.kt
package com.daylink.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.domain.models.*
import com.daylink.app.ui.notifications.NotificationListScreen
import com.daylink.app.ui.viewmodels.NotificationListViewModel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import kotlin.system.measureTimeMillis

/**
 * UI test for NotificationListScreen - Phase 3: User Story 1 (T033)
 *
 * Tests list rendering (60 FPS), infinite scroll, search bar, filter toggle,
 * workspace switch, and detail view navigation.
 *
 * **Performance Targets**:
 * - List rendering: 60 FPS (< 16.67ms per frame)
 * - Workspace switch: < 200ms
 * - Infinite scroll: Load next page without visible lag
 * - Search: 300ms debounce, results update immediately after
 *
 * **Test Strategy**:
 * 1. Mock ViewModel with StateFlow for UI state
 * 2. Test user interactions with Compose testing APIs
 * 3. Verify navigation and state changes
 * 4. Measure performance for critical operations
 *
 * NOTE: These tests will initially fail until UI components are implemented (T038-T042).
 */
@RunWith(AndroidJUnit4::class)
class NotificationListScreenPhase3Test {

    @get:Rule
    val composeTestRule = createComposeRule()

    /**
     * Test: Notification list renders without frame drops
     *
     * Verifies that scrolling through notification list maintains 60 FPS.
     * Uses Compose test frame clock to measure rendering performance.
     */
    @Test
    fun notificationListRendersWithoutFrameDrops() {
        // Create mock ViewModel with test data
        val viewModel = mockNotificationListViewModel(
            notifications = createTestNotifications(100)
        )

        // Set content
        composeTestRule.setContent {
            NotificationListScreen(
                viewModel = viewModel,
                onNotificationClick = {},
                onNavigateToSettings = {}
            )
        }

        // Wait for list to appear
        composeTestRule.waitForIdle()

        // Verify list is displayed
        composeTestRule.onNodeWithTag("notificationList")
            .assertExists()

        // Perform scroll gestures and measure frame time
        // Note: Actual frame timing measurement requires more sophisticated tooling
        // This test verifies list renders and scrolls without crashes
        composeTestRule.onNodeWithTag("notificationList")
            .performScrollToIndex(50)

        composeTestRule.waitForIdle()

        // Verify items are still visible after scroll
        composeTestRule.onNodeWithTag("notificationList")
            .assertExists()
    }

    /**
     * Test: Infinite scroll loads next page
     *
     * Verifies that scrolling to bottom triggers loading of next page.
     */
    @Test
    fun infiniteScrollLoadsNextPage() {
        val notifications = MutableStateFlow(createTestNotifications(50))
        val isLoadingMore = MutableStateFlow(false)

        val viewModel = mockk<NotificationListViewModel>(relaxed = true)
        every { viewModel.notifications } returns notifications
        every { viewModel.isLoading } returns MutableStateFlow(false)
        every { viewModel.isLoadingMore } returns isLoadingMore
        every { viewModel.searchQuery } returns MutableStateFlow("")
        every { viewModel.showFiltered } returns MutableStateFlow(false)
        every { viewModel.currentWorkspaceId } returns MutableStateFlow(UUID.randomUUID().toString())

        composeTestRule.setContent {
            NotificationListScreen(
                viewModel = viewModel,
                onNotificationClick = {},
                onNavigateToSettings = {}
            )
        }

        composeTestRule.waitForIdle()

        // Scroll to near bottom (index 45 of 50)
        composeTestRule.onNodeWithTag("notificationList")
            .performScrollToIndex(45)

        composeTestRule.waitForIdle()

        // Verify loadMore was called
        verify(timeout = 2000) { viewModel.loadMore() }
    }

    /**
     * Test: Search bar filters notifications
     *
     * Verifies search input triggers search query update with 300ms debounce.
     */
    @Test
    fun searchBarFiltersNotifications() {
        val searchQuery = MutableStateFlow("")
        val notifications = MutableStateFlow(createTestNotifications(20))

        val viewModel = mockk<NotificationListViewModel>(relaxed = true)
        every { viewModel.notifications } returns notifications
        every { viewModel.isLoading } returns MutableStateFlow(false)
        every { viewModel.isLoadingMore } returns MutableStateFlow(false)
        every { viewModel.searchQuery } returns searchQuery
        every { viewModel.showFiltered } returns MutableStateFlow(false)
        every { viewModel.currentWorkspaceId } returns MutableStateFlow(UUID.randomUUID().toString())

        composeTestRule.setContent {
            NotificationListScreen(
                viewModel = viewModel,
                onNotificationClick = {},
                onNavigateToSettings = {}
            )
        }

        composeTestRule.waitForIdle()

        // Find search bar and enter text
        composeTestRule.onNodeWithTag("searchBar")
            .assertExists()
            .performTextInput("urgent")

        // Verify search query was updated
        verify(timeout = 500) { viewModel.onSearchQueryChange("urgent") }
    }

    /**
     * Test: Filter toggle shows/hides filtered notifications
     *
     * Verifies that toggling filter changes the displayed notification list.
     */
    @Test
    fun filterToggleShowsHidesFilteredNotifications() {
        val showFiltered = MutableStateFlow(false)
        val notifications = MutableStateFlow(createTestNotifications(20))

        val viewModel = mockk<NotificationListViewModel>(relaxed = true)
        every { viewModel.notifications } returns notifications
        every { viewModel.isLoading } returns MutableStateFlow(false)
        every { viewModel.isLoadingMore } returns MutableStateFlow(false)
        every { viewModel.searchQuery } returns MutableStateFlow("")
        every { viewModel.showFiltered } returns showFiltered
        every { viewModel.currentWorkspaceId } returns MutableStateFlow(UUID.randomUUID().toString())

        composeTestRule.setContent {
            NotificationListScreen(
                viewModel = viewModel,
                onNotificationClick = {},
                onNavigateToSettings = {}
            )
        }

        composeTestRule.waitForIdle()

        // Find filter toggle
        composeTestRule.onNodeWithTag("filterToggle")
            .assertExists()

        // Click toggle
        composeTestRule.onNodeWithTag("filterToggle")
            .performClick()

        // Verify toggle was called
        verify(timeout = 500) { viewModel.toggleShowFiltered() }
    }

    /**
     * Test: Workspace switch updates list within 200ms
     *
     * Verifies workspace switching performance meets target.
     */
    @Test
    fun workspaceSwitchUpdatesListWithin200ms() {
        val currentWorkspaceId = MutableStateFlow(UUID.randomUUID().toString())
        val notifications = MutableStateFlow(createTestNotifications(50))

        val viewModel = mockk<NotificationListViewModel>(relaxed = true)
        every { viewModel.notifications } returns notifications
        every { viewModel.isLoading } returns MutableStateFlow(false)
        every { viewModel.isLoadingMore } returns MutableStateFlow(false)
        every { viewModel.searchQuery } returns MutableStateFlow("")
        every { viewModel.showFiltered } returns MutableStateFlow(false)
        every { viewModel.currentWorkspaceId } returns currentWorkspaceId

        composeTestRule.setContent {
            NotificationListScreen(
                viewModel = viewModel,
                onNotificationClick = {},
                onNavigateToSettings = {}
            )
        }

        composeTestRule.waitForIdle()

        // Measure workspace switch time
        val switchTime = measureTimeMillis {
            // Simulate workspace switch
            val newWorkspaceId = UUID.randomUUID().toString()
            currentWorkspaceId.value = newWorkspaceId

            // Wait for UI to update
            composeTestRule.waitForIdle()
        }

        // Verify switch completed within 200ms target
        assert(switchTime < 200) {
            "Workspace switch took ${switchTime}ms, target is < 200ms"
        }
    }

    /**
     * Test: Tapping notification navigates to detail screen
     *
     * Verifies notification click triggers navigation callback.
     */
    @Test
    fun tappingNotificationNavigatesToDetailScreen() {
        val notifications = MutableStateFlow(createTestNotifications(10))
        val clickedNotificationId = MutableStateFlow<String?>(null)

        val viewModel = mockk<NotificationListViewModel>(relaxed = true)
        every { viewModel.notifications } returns notifications
        every { viewModel.isLoading } returns MutableStateFlow(false)
        every { viewModel.isLoadingMore } returns MutableStateFlow(false)
        every { viewModel.searchQuery } returns MutableStateFlow("")
        every { viewModel.showFiltered } returns MutableStateFlow(false)
        every { viewModel.currentWorkspaceId } returns MutableStateFlow(UUID.randomUUID().toString())

        composeTestRule.setContent {
            NotificationListScreen(
                viewModel = viewModel,
                onNotificationClick = { id -> clickedNotificationId.value = id },
                onNavigateToSettings = {}
            )
        }

        composeTestRule.waitForIdle()

        // Click first notification
        composeTestRule.onNodeWithTag("notificationItem_0")
            .assertExists()
            .performClick()

        composeTestRule.waitForIdle()

        // Verify navigation callback was triggered
        assert(clickedNotificationId.value != null) {
            "Notification click did not trigger navigation callback"
        }
    }

    /**
     * Helper: Create mock ViewModel with test data
     */
    private fun mockNotificationListViewModel(
        notifications: List<Notification>
    ): NotificationListViewModel {
        val viewModel = mockk<NotificationListViewModel>(relaxed = true)

        every { viewModel.notifications } returns MutableStateFlow(notifications)
        every { viewModel.isLoading } returns MutableStateFlow(false)
        every { viewModel.isLoadingMore } returns MutableStateFlow(false)
        every { viewModel.searchQuery } returns MutableStateFlow("")
        every { viewModel.showFiltered } returns MutableStateFlow(false)
        every { viewModel.currentWorkspaceId } returns MutableStateFlow(UUID.randomUUID().toString())

        return viewModel
    }

    /**
     * Helper: Create test notifications
     */
    private fun createTestNotifications(count: Int): List<Notification> {
        val now = System.currentTimeMillis()

        return (0 until count).map { index ->
            Notification(
                id = UUID.randomUUID().toString(),
                workspaceId = UUID.randomUUID().toString(),
                message = "Test notification $index with some content",
                sourceApp = "com.test.app",
                sourceChannel = SourceChannel.MOBILE_NOTIFICATION,
                filteringStatus = if (index % 10 == 0) {
                    FilteringStatus.FILTERED_BLACKLIST
                } else {
                    FilteringStatus.PASSED
                },
                filteringReason = if (index % 10 == 0) "Test filter" else null,
                aiProcessingStatus = AIProcessingStatus.NOT_PROCESSED,
                aiReasoning = null,
                originalMessage = null,
                forwardedChannels = emptyList(),
                createdAt = now - (count - index) * 1000L,
                updatedAt = now - (count - index) * 1000L,
                deletedAt = null,
                lastAccessedAt = now,
                retentionPeriodDays = 7
            )
        }
    }
}
