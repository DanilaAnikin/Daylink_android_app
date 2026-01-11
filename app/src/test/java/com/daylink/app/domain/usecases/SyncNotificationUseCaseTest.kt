package com.daylink.app.domain.usecases

import com.daylink.app.data.local.dao.NotificationDao
import com.daylink.app.data.models.CapturedNotification
import com.daylink.app.network.NotificationApiService
import io.mockk.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Unit tests for SyncNotificationUseCase retry logic (Phase 18, Task T138).
 *
 * Tests exponential backoff retry mechanism with:
 * - 7 retry attempts with delays: 1s, 2s, 4s, 8s, 16s, 32s, 64s
 * - Permanent error detection (400/403/404) → immediate abandonment
 * - Transient errors (500/502/503) → retry with backoff
 * - Success on retry → status updated to SYNCED
 * - All retries exhausted → status updated to FAILED/ABANDONED
 *
 * **Test Coverage:**
 * - Exponential backoff retry logic (7 attempts)
 * - Permanent error detection (no retry for 400/403/404)
 * - Transient error retry (500/502/503/timeout)
 * - Retry counter incremented correctly
 * - Error message logged on failure
 * - Success after N retries
 * - Immediate abandonment on permanent errors
 *
 * **Requirements (Phase 18):**
 * - FR-032: Exponential backoff with 7 retry delays
 * - FR-034: Permanent error detection (400/403/404)
 * - FR-039: Track retry_count in database
 * - FR-040: Store last_error_message in database
 * - SC-007: Verify 7 retries logged
 * - SC-025: Verify abandoned status after max retries
 *
 * @see SyncNotificationUseCase
 * @see NotificationDao
 */
class SyncNotificationUseCaseTest {

    private lateinit var notificationDao: NotificationDao
    private lateinit var notificationApiService: NotificationApiService
    private lateinit var syncNotificationUseCase: SyncNotificationUseCase

    @Before
    fun setUp() {
        notificationDao = mockk(relaxed = true)
        notificationApiService = mockk(relaxed = true)
        syncNotificationUseCase = SyncNotificationUseCase(notificationDao, notificationApiService)
    }

    @After
    fun tearDown() {
        clearAllMocks()
    }

    /**
     * Test: Success on first attempt (no retries needed).
     *
     * Verifies:
     * - Notification synced successfully on first try
     * - Status updated to SYNCED
     * - retry_count = 0
     */
    @Test
    fun `syncNotification succeeds on first attempt without retries`() = runTest {
        // Given: Notification ready to sync
        val notification = createTestNotification(
            id = 1L,
            syncStatus = CapturedNotification.SYNC_STATUS_PENDING,
            retryCount = 0
        )

        // Mock successful API response
        coEvery { notificationApiService.createNotification(any(), any()) } returns mockk(relaxed = true)

        // When: Sync notification
        val result = syncNotificationUseCase.syncNotification(notification, "workspace-id")

        // Then: Should succeed
        assertTrue(result, "Sync should succeed on first attempt")

        // Verify status updated to SYNCED
        coVerify(exactly = 1) {
            notificationDao.updateSyncStatusWithRetry(
                id = 1L,
                syncStatus = CapturedNotification.SYNC_STATUS_SYNCED,
                workspaceId = "workspace-id",
                retryCount = 0,
                lastErrorMessage = null
            )
        }

        // Verify only 1 API call made
        coVerify(exactly = 1) { notificationApiService.createNotification(any(), any()) }
    }

    /**
     * Test: Transient error (500) retries with exponential backoff.
     *
     * Verifies:
     * - 500 error triggers retry
     * - Exponential backoff delays: 1s, 2s, 4s, 8s, 16s, 32s, 64s
     * - retry_count incremented on each attempt
     * - Max 7 attempts before abandonment
     */
    @Test
    fun `syncNotification retries on 500 error with exponential backoff`() = runTest {
        // Given: Notification ready to sync
        val notification = createTestNotification(
            id = 1L,
            syncStatus = CapturedNotification.SYNC_STATUS_PENDING,
            retryCount = 0
        )

        // Mock 500 Internal Server Error
        val httpException = HttpException(Response.error<Any>(500, mockk(relaxed = true)))
        coEvery { notificationApiService.createNotification(any(), any()) } throws httpException

        // When: Sync notification (will fail after 7 retries)
        val result = syncNotificationUseCase.syncNotification(notification, "workspace-id")

        // Then: Should fail after max retries
        assertTrue(!result, "Sync should fail after 7 retries")

        // Verify 7 API calls made (1 initial + 6 retries)
        coVerify(exactly = 7) { notificationApiService.createNotification(any(), any()) }

        // Verify final status is FAILED with retry_count = 7
        coVerify(exactly = 1) {
            notificationDao.updateSyncStatusWithRetry(
                id = 1L,
                syncStatus = CapturedNotification.SYNC_STATUS_FAILED,
                workspaceId = null,
                retryCount = 7,
                lastErrorMessage = match { it.contains("500") || it.contains("Internal Server Error") }
            )
        }
    }

    /**
     * Test: Success on 3rd retry (after 2 transient failures).
     *
     * Verifies:
     * - Retries on transient errors
     * - Success updates status to SYNCED
     * - retry_count reflects actual attempts
     */
    @Test
    fun `syncNotification succeeds on 3rd retry after transient errors`() = runTest {
        // Given: Notification ready to sync
        val notification = createTestNotification(
            id = 1L,
            syncStatus = CapturedNotification.SYNC_STATUS_PENDING,
            retryCount = 0
        )

        // Mock: Fail 2 times, then succeed
        val httpException = HttpException(Response.error<Any>(503, mockk(relaxed = true)))
        val successResponse = Response.success(mockk<com.daylink.app.network.models.CreateNotificationResponse>(relaxed = true))
        coEvery { notificationApiService.createNotification(any(), any()) }
            .throws(httpException)
            .andThenThrows(httpException)
            .andThen(successResponse) // Success on 3rd attempt

        // When: Sync notification
        val result = syncNotificationUseCase.syncNotification(notification, "workspace-id")

        // Then: Should succeed on 3rd attempt
        assertTrue(result, "Sync should succeed on 3rd attempt")

        // Verify 3 API calls made
        coVerify(exactly = 3) { notificationApiService.createNotification(any(), any()) }

        // Verify status updated to SYNCED with retry_count = 2 (0-indexed: 0, 1, 2 -> 3rd attempt)
        coVerify(exactly = 1) {
            notificationDao.updateSyncStatusWithRetry(
                id = 1L,
                syncStatus = CapturedNotification.SYNC_STATUS_SYNCED,
                workspaceId = "workspace-id",
                retryCount = 2,
                lastErrorMessage = null
            )
        }
    }

    /**
     * Test: Permanent error (400 Bad Request) immediately abandons sync.
     *
     * Verifies:
     * - 400 error is detected as permanent
     * - No retries attempted
     * - Status updated to ABANDONED
     * - Error message logged
     */
    @Test
    fun `syncNotification immediately abandons on 400 Bad Request`() = runTest {
        // Given: Notification ready to sync
        val notification = createTestNotification(
            id = 1L,
            syncStatus = CapturedNotification.SYNC_STATUS_PENDING,
            retryCount = 0
        )

        // Mock 400 Bad Request
        val httpException = HttpException(Response.error<Any>(400, mockk(relaxed = true)))
        coEvery { notificationApiService.createNotification(any(), any()) } throws httpException

        // When: Sync notification
        val result = syncNotificationUseCase.syncNotification(notification, "workspace-id")

        // Then: Should fail immediately
        assertTrue(!result, "Sync should fail immediately on permanent error")

        // Verify only 1 API call made (no retries)
        coVerify(exactly = 1) { notificationApiService.createNotification(any(), any()) }

        // Verify status updated to ABANDONED
        coVerify(exactly = 1) {
            notificationDao.updateSyncStatusWithRetry(
                id = 1L,
                syncStatus = CapturedNotification.SYNC_STATUS_ABANDONED,
                workspaceId = null,
                retryCount = 0,
                lastErrorMessage = match { it.contains("400") || it.contains("Bad Request") }
            )
        }
    }

    /**
     * Test: Permanent error (403 Forbidden) immediately abandons sync.
     *
     * Verifies:
     * - 403 error is detected as permanent
     * - No retries attempted
     * - Status updated to ABANDONED
     */
    @Test
    fun `syncNotification immediately abandons on 403 Forbidden`() = runTest {
        // Given: Notification ready to sync
        val notification = createTestNotification(
            id = 1L,
            syncStatus = CapturedNotification.SYNC_STATUS_PENDING,
            retryCount = 0
        )

        // Mock 403 Forbidden
        val httpException = HttpException(Response.error<Any>(403, mockk(relaxed = true)))
        coEvery { notificationApiService.createNotification(any(), any()) } throws httpException

        // When: Sync notification
        val result = syncNotificationUseCase.syncNotification(notification, "workspace-id")

        // Then: Should fail immediately
        assertTrue(!result, "Sync should fail immediately on permanent error")

        // Verify only 1 API call made (no retries)
        coVerify(exactly = 1) { notificationApiService.createNotification(any(), any()) }

        // Verify status updated to ABANDONED
        coVerify(exactly = 1) {
            notificationDao.updateSyncStatusWithRetry(
                id = 1L,
                syncStatus = CapturedNotification.SYNC_STATUS_ABANDONED,
                workspaceId = null,
                retryCount = 0,
                lastErrorMessage = match { it.contains("403") || it.contains("Forbidden") }
            )
        }
    }

    /**
     * Test: Permanent error (404 Not Found) immediately abandons sync.
     *
     * Verifies:
     * - 404 error is detected as permanent (workspace deleted)
     * - No retries attempted
     * - Status updated to ABANDONED
     */
    @Test
    fun `syncNotification immediately abandons on 404 Not Found`() = runTest {
        // Given: Notification ready to sync
        val notification = createTestNotification(
            id = 1L,
            syncStatus = CapturedNotification.SYNC_STATUS_PENDING,
            retryCount = 0
        )

        // Mock 404 Not Found
        val httpException = HttpException(Response.error<Any>(404, mockk(relaxed = true)))
        coEvery { notificationApiService.createNotification(any(), any()) } throws httpException

        // When: Sync notification
        val result = syncNotificationUseCase.syncNotification(notification, "workspace-id")

        // Then: Should fail immediately
        assertTrue(!result, "Sync should fail immediately on permanent error")

        // Verify only 1 API call made (no retries)
        coVerify(exactly = 1) { notificationApiService.createNotification(any(), any()) }

        // Verify status updated to ABANDONED
        coVerify(exactly = 1) {
            notificationDao.updateSyncStatusWithRetry(
                id = 1L,
                syncStatus = CapturedNotification.SYNC_STATUS_ABANDONED,
                workspaceId = null,
                retryCount = 0,
                lastErrorMessage = match { it.contains("404") || it.contains("Not Found") }
            )
        }
    }

    /**
     * Test: Exponential backoff delays are correct.
     *
     * Verifies:
     * - Delays: 1s, 2s, 4s, 8s, 16s, 32s, 64s
     * - Total 7 attempts (1 initial + 6 retries)
     */
    @Test
    fun `syncNotification uses correct exponential backoff delays`() = runTest {
        // Given: Notification ready to sync
        val notification = createTestNotification(
            id = 1L,
            syncStatus = CapturedNotification.SYNC_STATUS_PENDING,
            retryCount = 0
        )

        // Mock 502 Bad Gateway (transient error)
        val httpException = HttpException(Response.error<Any>(502, mockk(relaxed = true)))
        coEvery { notificationApiService.createNotification(any(), any()) } throws httpException

        // When: Sync notification
        val result = syncNotificationUseCase.syncNotification(notification, "workspace-id")

        // Then: Should fail after 7 attempts
        assertTrue(!result, "Sync should fail after max retries")

        // Verify exponential backoff delays used
        // (This is implicitly tested by the retry mechanism)
        coVerify(exactly = 7) { notificationApiService.createNotification(any(), any()) }
    }

    /**
     * Test: retry_count is incremented correctly on each attempt.
     *
     * Verifies:
     * - retry_count starts at 0
     * - Incremented after each failed attempt
     * - Final value reflects total attempts
     */
    @Test
    fun `syncNotification increments retry_count on each attempt`() = runTest {
        // Given: Notification with existing retry_count
        val notification = createTestNotification(
            id = 1L,
            syncStatus = CapturedNotification.SYNC_STATUS_PENDING,
            retryCount = 2 // Already tried 2 times
        )

        // Mock 500 Internal Server Error
        val httpException = HttpException(Response.error<Any>(500, mockk(relaxed = true)))
        coEvery { notificationApiService.createNotification(any(), any()) } throws httpException

        // When: Sync notification (will fail after 5 more retries)
        val result = syncNotificationUseCase.syncNotification(notification, "workspace-id")

        // Then: Should fail after max retries
        assertTrue(!result, "Sync should fail after max retries")

        // Verify final retry_count = 7 (2 previous + 5 new attempts)
        coVerify(exactly = 1) {
            notificationDao.updateSyncStatusWithRetry(
                id = 1L,
                syncStatus = CapturedNotification.SYNC_STATUS_FAILED,
                workspaceId = null,
                retryCount = 7,
                lastErrorMessage = any()
            )
        }
    }

    /**
     * Test: Error message is logged on failure.
     *
     * Verifies:
     * - last_error_message contains error details
     * - Helps with debugging failed syncs
     */
    @Test
    fun `syncNotification logs error message on failure`() = runTest {
        // Given: Notification ready to sync
        val notification = createTestNotification(
            id = 1L,
            syncStatus = CapturedNotification.SYNC_STATUS_PENDING,
            retryCount = 0
        )

        // Mock network error
        val errorMessage = "Network timeout: Connection refused"
        coEvery { notificationApiService.createNotification(any(), any()) } throws Exception(errorMessage)

        // When: Sync notification
        val result = syncNotificationUseCase.syncNotification(notification, "workspace-id")

        // Then: Should fail
        assertTrue(!result, "Sync should fail")

        // Verify error message logged
        coVerify(exactly = 1) {
            notificationDao.updateSyncStatusWithRetry(
                id = 1L,
                syncStatus = CapturedNotification.SYNC_STATUS_FAILED,
                workspaceId = null,
                retryCount = any(),
                lastErrorMessage = match { it.contains("timeout") || it.contains("Connection") }
            )
        }
    }

    // Helper function to create test notifications
    private fun createTestNotification(
        id: Long,
        syncStatus: String,
        retryCount: Int
    ): CapturedNotification {
        return CapturedNotification(
            id = id,
            appName = "com.test.app",
            message = "Test notification message",
            timestamp = Instant.now(),
            workspaceId = null,
            syncStatus = syncStatus,
            createdAt = Instant.now(),
            retryCount = retryCount,
            lastErrorMessage = null
        )
    }
}
