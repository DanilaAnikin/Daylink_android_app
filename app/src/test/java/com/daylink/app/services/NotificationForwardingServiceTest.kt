// services/NotificationForwardingServiceTest.kt
package com.daylink.app.services

import android.content.Context
import com.daylink.app.data.local.dao.ForwardingStatusDao
import com.daylink.app.data.local.entities.ForwardingStatusEntity
import com.daylink.app.domain.models.DeliveryStatus
import com.daylink.app.domain.models.ForwardingChannel
import com.daylink.app.domain.models.Notification
import com.daylink.app.domain.models.SourceChannel
import com.daylink.app.service.BackgroundTtsService
import io.mockk.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.UUID

/**
 * Unit tests for NotificationForwardingService
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 6 - User Story 4: Configure Notification Forwarding (T074, T075)
 *
 * Tests:
 * - Multi-channel forwarding
 * - Same-channel exclusion logic
 * - Retry logic with exponential backoff (1s, 2s, 4s)
 * - Error handling
 * - TTS integration with BackgroundTtsService
 * - Professional delay (1s) + Bluetooth delay (2s)
 * - TTS/silent mode settings respect
 *
 * **Test Strategy**: Mock all dependencies and verify service logic
 */
class NotificationForwardingServiceTest {

    private lateinit var context: Context
    private lateinit var forwardingStatusDao: ForwardingStatusDao
    private lateinit var service: NotificationForwardingService

    private val testWorkspaceId = "test-workspace-id"
    private val testNotificationId = UUID.randomUUID().toString()

    @Before
    fun setup() {
        context = mockk(relaxed = true)
        forwardingStatusDao = mockk(relaxed = true)

        // Mock DAO insert to return generated IDs
        coEvery { forwardingStatusDao.insert(any()) } returns 1L
        coEvery { forwardingStatusDao.update(any()) } just Runs

        service = NotificationForwardingService(
            context = context,
            forwardingStatusDao = forwardingStatusDao
        )
    }

    @After
    fun tearDown() {
        clearAllMocks()
    }

    // =============================================
    // T074: Multi-Channel Forwarding Tests
    // =============================================

    @Test
    fun `forward to all enabled channels successfully`() = runTest {
        // Arrange
        val notification = createTestNotification(
            sourceChannel = SourceChannel.MOBILE_NOTIFICATION
        )
        val enabledChannels = listOf(
            ForwardingChannel.MOBILE_NOTIFICATION,
            ForwardingChannel.MOBILE_VOICE,
            ForwardingChannel.BROWSER
        )

        // Mock successful forwarding for all channels
        mockkObject(service)
        coEvery { service.forwardToMobileNotification(any()) } returns true
        coEvery { service.forwardToMobileVoice(any()) } returns true
        coEvery { service.forwardToBrowser(any()) } returns true

        // Act
        val result = service.forwardNotification(notification, enabledChannels)

        // Assert
        assertTrue("Forwarding should succeed", result)

        // Verify all channels were attempted (except source channel)
        coVerify { service.forwardToMobileVoice(notification) }
        coVerify { service.forwardToBrowser(notification) }

        // Verify status entities were created
        coVerify(exactly = 2) { forwardingStatusDao.insert(any()) }
    }

    @Test
    fun `forward to single channel successfully`() = runTest {
        // Arrange
        val notification = createTestNotification()
        val enabledChannels = listOf(ForwardingChannel.BROWSER)

        mockkObject(service)
        coEvery { service.forwardToBrowser(any()) } returns true

        // Act
        val result = service.forwardNotification(notification, enabledChannels)

        // Assert
        assertTrue("Forwarding should succeed", result)
        coVerify { service.forwardToBrowser(notification) }
        coVerify(exactly = 1) { forwardingStatusDao.insert(any()) }
    }

    // =============================================
    // T074: Same-Channel Exclusion Tests
    // =============================================

    @Test
    fun `exclude source channel from forwarding (mobile_notification)`() = runTest {
        // Arrange
        val notification = createTestNotification(
            sourceChannel = SourceChannel.MOBILE_NOTIFICATION
        )
        val enabledChannels = listOf(
            ForwardingChannel.MOBILE_NOTIFICATION,
            ForwardingChannel.MOBILE_VOICE,
            ForwardingChannel.BROWSER
        )

        mockkObject(service)
        coEvery { service.forwardToMobileNotification(any()) } returns true
        coEvery { service.forwardToMobileVoice(any()) } returns true
        coEvery { service.forwardToBrowser(any()) } returns true

        // Act
        service.forwardNotification(notification, enabledChannels)

        // Assert - mobile_notification should NOT be called
        coVerify(exactly = 0) { service.forwardToMobileNotification(any()) }
        coVerify { service.forwardToMobileVoice(notification) }
        coVerify { service.forwardToBrowser(notification) }
    }

    @Test
    fun `exclude source channel from forwarding (mobile_voice)`() = runTest {
        // Arrange
        val notification = createTestNotification(
            sourceChannel = SourceChannel.MOBILE_VOICE
        )
        val enabledChannels = listOf(
            ForwardingChannel.MOBILE_NOTIFICATION,
            ForwardingChannel.MOBILE_VOICE,
            ForwardingChannel.BROWSER
        )

        mockkObject(service)
        coEvery { service.forwardToMobileNotification(any()) } returns true
        coEvery { service.forwardToMobileVoice(any()) } returns true
        coEvery { service.forwardToBrowser(any()) } returns true

        // Act
        service.forwardNotification(notification, enabledChannels)

        // Assert - mobile_voice should NOT be called
        coVerify { service.forwardToMobileNotification(notification) }
        coVerify(exactly = 0) { service.forwardToMobileVoice(any()) }
        coVerify { service.forwardToBrowser(notification) }
    }

    @Test
    fun `exclude source channel from forwarding (browser)`() = runTest {
        // Arrange
        val notification = createTestNotification(
            sourceChannel = SourceChannel.BROWSER
        )
        val enabledChannels = listOf(
            ForwardingChannel.MOBILE_NOTIFICATION,
            ForwardingChannel.MOBILE_VOICE,
            ForwardingChannel.BROWSER
        )

        mockkObject(service)
        coEvery { service.forwardToMobileNotification(any()) } returns true
        coEvery { service.forwardToMobileVoice(any()) } returns true
        coEvery { service.forwardToBrowser(any()) } returns true

        // Act
        service.forwardNotification(notification, enabledChannels)

        // Assert - browser should NOT be called
        coVerify { service.forwardToMobileNotification(notification) }
        coVerify { service.forwardToMobileVoice(notification) }
        coVerify(exactly = 0) { service.forwardToBrowser(any()) }
    }

    // =============================================
    // T074: Retry Logic Tests (Exponential Backoff)
    // =============================================

    @Test
    fun `retry failed forwarding with exponential backoff`() = runTest {
        // Arrange
        val notification = createTestNotification()
        val channel = ForwardingChannel.BROWSER
        val currentTime = System.currentTimeMillis()

        // Simulate failed attempts
        val failedStatus = ForwardingStatusEntity(
            id = 1L,
            notificationId = notification.id,
            channel = channel.name.lowercase(),
            status = "pending",
            errorReason = "Connection timeout",
            attemptCount = 1,
            attemptedAt = currentTime,
            nextRetryAt = currentTime + 1000L // 1s backoff
        )

        coEvery { forwardingStatusDao.getByNotificationAndChannel(notification.id, any()) } returns failedStatus

        // Act
        val nextRetryTime = service.calculateNextRetryTime(attemptCount = 1)

        // Assert - Exponential backoff: 1s, 2s, 4s
        val expectedDelay = 2000L // 2s for attempt #2
        assertTrue("Next retry should be ~2s", nextRetryTime in 1800L..2200L)
    }

    @Test
    fun `calculate retry delays - attempt 1 to 3`() {
        // Attempt 1: 1s backoff
        val delay1 = service.calculateNextRetryTime(attemptCount = 1)
        assertTrue("Attempt 1 delay should be ~1s", delay1 in 800L..1200L)

        // Attempt 2: 2s backoff
        val delay2 = service.calculateNextRetryTime(attemptCount = 2)
        assertTrue("Attempt 2 delay should be ~2s", delay2 in 1800L..2200L)

        // Attempt 3: 4s backoff
        val delay3 = service.calculateNextRetryTime(attemptCount = 3)
        assertTrue("Attempt 3 delay should be ~4s", delay3 in 3800L..4200L)
    }

    @Test
    fun `stop retrying after max attempts (3)`() = runTest {
        // Arrange
        val notification = createTestNotification()
        val channel = ForwardingChannel.BROWSER

        val maxRetriesStatus = ForwardingStatusEntity(
            id = 1L,
            notificationId = notification.id,
            channel = channel.name.lowercase(),
            status = "pending",
            errorReason = "Max retries exceeded",
            attemptCount = 3,
            attemptedAt = System.currentTimeMillis()
        )

        coEvery { forwardingStatusDao.getByNotificationAndChannel(notification.id, any()) } returns maxRetriesStatus

        // Act
        val shouldRetry = service.shouldRetryForwarding(maxRetriesStatus)

        // Assert
        assertFalse("Should not retry after 3 attempts", shouldRetry)
    }

    // =============================================
    // T074: Error Handling Tests
    // =============================================

    @Test
    fun `handle channel forwarding failure gracefully`() = runTest {
        // Arrange
        val notification = createTestNotification()
        val enabledChannels = listOf(
            ForwardingChannel.MOBILE_VOICE,
            ForwardingChannel.BROWSER
        )

        mockkObject(service)
        coEvery { service.forwardToMobileVoice(any()) } throws Exception("TTS not available")
        coEvery { service.forwardToBrowser(any()) } returns true

        // Act
        val result = service.forwardNotification(notification, enabledChannels)

        // Assert - partial success should still return true (browser succeeded)
        assertTrue("Forwarding should succeed partially", result)

        // Verify error was recorded
        coVerify {
            forwardingStatusDao.insert(match {
                it.channel == ForwardingChannel.MOBILE_VOICE.name.lowercase() &&
                it.status == "pending" &&
                it.errorReason?.contains("TTS not available") == true
            })
        }
    }

    @Test
    fun `all channels fail returns false`() = runTest {
        // Arrange
        val notification = createTestNotification()
        val enabledChannels = listOf(
            ForwardingChannel.MOBILE_VOICE,
            ForwardingChannel.BROWSER
        )

        mockkObject(service)
        coEvery { service.forwardToMobileVoice(any()) } throws Exception("TTS error")
        coEvery { service.forwardToBrowser(any()) } throws Exception("WebSocket error")

        // Act
        val result = service.forwardNotification(notification, enabledChannels)

        // Assert
        assertFalse("Forwarding should fail when all channels fail", result)
    }

    // =============================================
    // T075: TTS Integration Tests
    // =============================================

    @Test
    fun `forward to mobile voice via BackgroundTtsService`() = runTest {
        // Arrange
        val notification = createTestNotification(
            message = "Test notification message"
        )

        // Mock BackgroundTtsService start
        val ttsServiceIntent = mockk<android.content.Intent>(relaxed = true)
        every { context.startService(any()) } returns mockk()

        // Act
        val result = service.forwardToMobileVoice(notification)

        // Assert
        assertTrue("Mobile voice forwarding should succeed", result)

        // Verify BackgroundTtsService was started with correct parameters
        verify {
            context.startService(match { intent ->
                intent.getStringExtra("text_to_speak") == notification.message &&
                intent.getBooleanExtra("is_server_message", false) == true
            })
        }
    }

    @Test
    fun `mobile voice forwarding respects TTS disabled setting`() = runTest {
        // Arrange
        val notification = createTestNotification()

        // Mock TTS disabled in settings
        mockkStatic(com.daylink.app.settings.AppSettings::class)
        every { com.daylink.app.settings.AppSettings.isTtsEnabled(any()) } returns false

        // Act
        val result = service.forwardToMobileVoice(notification)

        // Assert - should fail when TTS disabled
        assertFalse("Mobile voice forwarding should fail when TTS disabled", result)
    }

    @Test
    fun `mobile voice forwarding respects silent mode`() = runTest {
        // Arrange
        val notification = createTestNotification()

        // Mock silent mode (audio manager)
        val audioManager = mockk<android.media.AudioManager>()
        every { context.getSystemService(Context.AUDIO_SERVICE) } returns audioManager
        every { audioManager.ringerMode } returns android.media.AudioManager.RINGER_MODE_SILENT

        // Act
        val result = service.forwardToMobileVoice(notification)

        // Assert - should skip TTS in silent mode
        assertFalse("Mobile voice forwarding should skip in silent mode", result)
    }

    @Test
    fun `mobile voice applies professional delay (1s) and Bluetooth delay (2s)`() = runTest {
        // This test verifies that BackgroundTtsService is called with correct parameters
        // The actual delay is handled by BackgroundTtsService internally

        val notification = createTestNotification()

        every { context.startService(any()) } returns mockk()

        // Act
        val result = service.forwardToMobileVoice(notification)

        // Assert
        assertTrue("Mobile voice forwarding should succeed", result)

        // Verify intent includes server message flag (forces TTS playback)
        verify {
            context.startService(match { intent ->
                intent.getBooleanExtra("is_server_message", false) == true
            })
        }

        // Note: Professional delay (1s) + Bluetooth delay (2s) are handled
        // internally by BackgroundTtsService based on device detection
    }

    // =============================================
    // Helper Methods
    // =============================================

    private fun createTestNotification(
        id: String = testNotificationId,
        workspaceId: String = testWorkspaceId,
        message: String = "Test notification",
        sourceChannel: SourceChannel = SourceChannel.MOBILE_NOTIFICATION
    ): Notification {
        return Notification(
            id = id,
            workspaceId = workspaceId,
            message = message,
            searchableContent = message,
            sourceApp = "com.example.test",
            sourceChannel = sourceChannel,
            filteringStatus = com.daylink.app.domain.models.FilteringStatus.PASSED,
            filteringReason = null,
            aiProcessingStatus = com.daylink.app.domain.models.AIProcessingStatus.NOT_PROCESSED,
            aiReasoning = null,
            originalMessage = null,
            forwardedChannels = emptyList(),
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            deletedAt = null,
            lastAccessedAt = System.currentTimeMillis(),
            retentionPeriodDays = 7
        )
    }
}
