// data/repository/NotificationRepositoryPhase7Test.kt
package com.daylink.app.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.daylink.app.data.local.dao.NotificationDao
import com.daylink.app.data.local.dao.NotificationSyncStateDao
import com.daylink.app.data.local.dao.WorkspaceSettingsDao
import com.daylink.app.data.local.entities.AIAgentSettingsEntity
import com.daylink.app.data.local.entities.NotificationEntity
import com.daylink.app.domain.models.AIProcessingStatus
import com.daylink.app.domain.models.FilteringStatus
import com.daylink.app.domain.models.ForwardingChannel
import com.daylink.app.domain.models.Notification
import com.daylink.app.domain.models.SourceChannel
import com.daylink.app.network.NotificationApiService
import com.daylink.app.network.models.AIProcessResponse
import com.daylink.app.security.NotificationEncryptionManager
import com.google.gson.Gson
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Unit tests for NotificationRepository AI Processing - Phase 7: User Story 5
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 7 - User Story 5: Enable AI Notification Agent (T089)
 *
 * Tests AI processing integration with backend API:
 * - Process AI with system prompt
 * - 10-second timeout handling
 * - Update notification with refactored message
 * - Preserve original message
 * - Handle processing errors
 *
 * **Test Coverage**:
 * - AI Processing: Call backend API, parse response, update notification
 * - Timeout: Verify 10s timeout, mark as timeout status
 * - Error Handling: Network errors, API errors, invalid responses
 * - Original Message: Verify original message preserved when AI processes
 *
 * @see NotificationRepository Repository implementation
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NotificationRepositoryPhase7Test {

    private lateinit var repository: NotificationRepositoryImpl
    private lateinit var notificationDao: NotificationDao
    private lateinit var syncStateDao: NotificationSyncStateDao
    private lateinit var workspaceSettingsDao: WorkspaceSettingsDao
    private lateinit var encryptionManager: NotificationEncryptionManager
    private lateinit var apiService: NotificationApiService
    private lateinit var context: Context
    private val gson = Gson()

    private val testWorkspaceId = "test-workspace-${UUID.randomUUID()}"
    private val testNotificationId = "test-notif-${UUID.randomUUID()}"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()

        // Mock DAOs
        notificationDao = mockk(relaxed = true)
        syncStateDao = mockk(relaxed = true)
        workspaceSettingsDao = mockk(relaxed = true)
        apiService = mockk(relaxed = true)

        // Real encryption manager for testing
        encryptionManager = NotificationEncryptionManager(context)

        // Create repository with mocked dependencies
        repository = NotificationRepositoryImpl(
            notificationDao = notificationDao,
            syncStateDao = syncStateDao,
            encryptionManager = encryptionManager,
            apiService = apiService,
            gson = gson
        )
    }

    @After
    fun tearDown() {
        encryptionManager.deleteKey(testWorkspaceId)
    }

    // ========================================================================
    // AI Processing Tests (T089)
    // ========================================================================

    @Test
    fun `processAI successfully refactors notification message`() = runTest {
        // Given: Notification and AI agent settings
        val originalMessage = "You have a new message from John: Hey, can we meet tomorrow at 3pm for the project review?"
        val refactoredMessage = "[MEETING] John requests meeting tomorrow 3pm for project review"
        val aiReasoning = "Summarized message and marked as meeting with [MEETING] prefix"

        val notification = createTestNotification(
            id = testNotificationId,
            message = originalMessage,
            aiProcessingStatus = AIProcessingStatus.NOT_PROCESSED
        )

        val systemPrompt = "Summarize to one sentence and mark meetings with [MEETING] prefix"

        // Mock AI API response
        coEvery {
            apiService.processAI(testNotificationId, any())
        } returns Response.success(
            AIProcessResponse(
                refactoredMessage = refactoredMessage,
                aiReasoning = aiReasoning,
                filteringDecision = "pass"
            )
        )

        // Mock notification entity retrieval
        val entitySlot = slot<NotificationEntity>()
        coEvery { notificationDao.getById(testNotificationId) } returns createTestEntity(notification)
        coEvery { notificationDao.update(capture(entitySlot)) } returns Unit

        // When: Process AI
        val result = repository.processAI(notification, testWorkspaceId, systemPrompt)

        // Then: Verify API called with system prompt
        coVerify {
            apiService.processAI(testNotificationId, match {
                it.systemPrompt == systemPrompt
            })
        }

        // Then: Verify notification updated with AI response
        assert(result.isSuccess)
        val updatedNotification = result.getOrNull()
        assertNotNull(updatedNotification)
        assertEquals(refactoredMessage, updatedNotification.message)
        assertEquals(originalMessage, updatedNotification.originalMessage)
        assertEquals(aiReasoning, updatedNotification.aiReasoning)
        assertEquals(AIProcessingStatus.PROCESSED, updatedNotification.aiProcessingStatus)

        // Then: Verify database updated
        coVerify { notificationDao.update(any()) }
        val capturedEntity = entitySlot.captured
        assertEquals(AIProcessingStatus.PROCESSED.toDbString(), capturedEntity.aiProcessingStatus)
        assertEquals(originalMessage, capturedEntity.originalMessage)
        assertEquals(aiReasoning, capturedEntity.aiReasoning)
    }

    @Test
    fun `processAI times out after 10 seconds`() = runTest {
        // Given: Notification and slow AI API (takes > 10s)
        val notification = createTestNotification(
            id = testNotificationId,
            aiProcessingStatus = AIProcessingStatus.NOT_PROCESSED
        )

        val systemPrompt = "Summarize notification"

        // Mock AI API with long delay (> 10s)
        coEvery {
            apiService.processAI(testNotificationId, any())
        } coAnswers {
            delay(12000) // 12 seconds - exceeds timeout
            Response.success(
                AIProcessResponse(
                    refactoredMessage = "Refactored",
                    aiReasoning = "Reasoning",
                    filteringDecision = "pass"
                )
            )
        }

        val entitySlot = slot<NotificationEntity>()
        coEvery { notificationDao.getById(testNotificationId) } returns createTestEntity(notification)
        coEvery { notificationDao.update(capture(entitySlot)) } returns Unit

        // When: Process AI (should timeout)
        val result = repository.processAI(notification, testWorkspaceId, systemPrompt, timeoutMs = 10000L)

        // Then: Verify result is failure with timeout
        assert(result.isFailure)

        // Then: Verify notification status updated to timeout
        coVerify { notificationDao.update(any()) }
        val capturedEntity = entitySlot.captured
        assertEquals(AIProcessingStatus.TIMEOUT.toDbString(), capturedEntity.aiProcessingStatus)

        // Then: Original message preserved (not changed)
        assertEquals(notification.message, capturedEntity.originalMessage ?: notification.message)
    }

    @Test
    fun `processAI handles API error gracefully`() = runTest {
        // Given: Notification and failing AI API
        val notification = createTestNotification(
            id = testNotificationId,
            aiProcessingStatus = AIProcessingStatus.NOT_PROCESSED
        )

        val systemPrompt = "Summarize notification"

        // Mock AI API error (500 Internal Server Error)
        coEvery {
            apiService.processAI(testNotificationId, any())
        } returns Response.error(500, "Internal Server Error".toResponseBody())

        val entitySlot = slot<NotificationEntity>()
        coEvery { notificationDao.getById(testNotificationId) } returns createTestEntity(notification)
        coEvery { notificationDao.update(capture(entitySlot)) } returns Unit

        // When: Process AI
        val result = repository.processAI(notification, testWorkspaceId, systemPrompt)

        // Then: Verify result is failure
        assert(result.isFailure)

        // Then: Verify notification status updated to error
        coVerify { notificationDao.update(any()) }
        val capturedEntity = entitySlot.captured
        assertEquals(AIProcessingStatus.ERROR.toDbString(), capturedEntity.aiProcessingStatus)

        // Then: Original message preserved
        assertEquals(notification.message, capturedEntity.originalMessage ?: notification.message)
    }

    @Test
    fun `processAI preserves original message when refactoring`() = runTest {
        // Given: Notification with original message
        val originalMessage = "Your package will arrive tomorrow between 2-4pm"
        val refactoredMessage = "Package delivery tomorrow 2-4pm"
        val aiReasoning = "Shortened delivery notification"

        val notification = createTestNotification(
            id = testNotificationId,
            message = originalMessage,
            aiProcessingStatus = AIProcessingStatus.NOT_PROCESSED
        )

        // Mock AI API response
        coEvery {
            apiService.processAI(testNotificationId, any())
        } returns Response.success(
            AIProcessResponse(
                refactoredMessage = refactoredMessage,
                aiReasoning = aiReasoning,
                filteringDecision = "pass"
            )
        )

        coEvery { notificationDao.getById(testNotificationId) } returns createTestEntity(notification)
        coEvery { notificationDao.update(any()) } returns Unit

        // When: Process AI
        val result = repository.processAI(notification, testWorkspaceId, "Summarize")

        // Then: Verify original message preserved
        assert(result.isSuccess)
        val updatedNotification = result.getOrNull()
        assertNotNull(updatedNotification)

        // Refactored message becomes the new message
        assertEquals(refactoredMessage, updatedNotification.message)

        // Original message preserved in originalMessage field
        assertEquals(originalMessage, updatedNotification.originalMessage)

        // AI reasoning included
        assertEquals(aiReasoning, updatedNotification.aiReasoning)
    }

    @Test
    fun `processAI skips if already processed`() = runTest {
        // Given: Already processed notification
        val notification = createTestNotification(
            id = testNotificationId,
            aiProcessingStatus = AIProcessingStatus.PROCESSED,
            originalMessage = "Original message"
        )

        // When: Attempt to process AI again
        val result = repository.processAI(notification, testWorkspaceId, "Summarize")

        // Then: Verify API not called (skip already processed)
        coVerify(exactly = 0) {
            apiService.processAI(any(), any())
        }

        // Then: Result indicates skipped (success with no changes)
        assert(result.isSuccess)
        val updatedNotification = result.getOrNull()
        assertNotNull(updatedNotification)
        assertEquals(notification, updatedNotification) // No changes
    }

    @Test
    fun `processAI validates system prompt max length`() = runTest {
        // Given: Notification and system prompt exceeding 2000 chars
        val notification = createTestNotification(
            id = testNotificationId,
            aiProcessingStatus = AIProcessingStatus.NOT_PROCESSED
        )

        val longPrompt = "A".repeat(2001) // 2001 characters (exceeds 2000 limit)

        // When: Process AI with long prompt
        val result = repository.processAI(notification, testWorkspaceId, longPrompt)

        // Then: Verify result is failure (validation error)
        assert(result.isFailure)
        val exception = result.exceptionOrNull()
        assertNotNull(exception)
        assert(exception.message?.contains("2000") == true) // Error message mentions limit

        // Then: Verify API not called (validation failed)
        coVerify(exactly = 0) {
            apiService.processAI(any(), any())
        }
    }

    @Test
    fun `processAI validates system prompt not empty`() = runTest {
        // Given: Notification and empty system prompt
        val notification = createTestNotification(
            id = testNotificationId,
            aiProcessingStatus = AIProcessingStatus.NOT_PROCESSED
        )

        val emptyPrompt = "   " // Blank prompt

        // When: Process AI with empty prompt
        val result = repository.processAI(notification, testWorkspaceId, emptyPrompt)

        // Then: Verify result is failure (validation error)
        assert(result.isFailure)
        val exception = result.exceptionOrNull()
        assertNotNull(exception)
        assert(exception.message?.contains("empty") == true || exception.message?.contains("blank") == true)

        // Then: Verify API not called
        coVerify(exactly = 0) {
            apiService.processAI(any(), any())
        }
    }

    // ========================================================================
    // Test Helpers
    // ========================================================================

    private fun createTestNotification(
        id: String = UUID.randomUUID().toString(),
        workspaceId: String = testWorkspaceId,
        message: String = "Test notification message",
        sourceApp: String? = "com.test.app",
        sourceChannel: SourceChannel = SourceChannel.MOBILE_NOTIFICATION,
        filteringStatus: FilteringStatus = FilteringStatus.PASSED,
        aiProcessingStatus: AIProcessingStatus = AIProcessingStatus.NOT_PROCESSED,
        originalMessage: String? = null,
        aiReasoning: String? = null
    ): Notification {
        return Notification(
            id = id,
            workspaceId = workspaceId,
            message = message,
            sourceApp = sourceApp,
            sourceChannel = sourceChannel,
            filteringStatus = filteringStatus,
            filteringReason = null,
            aiProcessingStatus = aiProcessingStatus,
            aiReasoning = aiReasoning,
            originalMessage = originalMessage,
            forwardedChannels = emptyList(),
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            deletedAt = null,
            lastAccessedAt = System.currentTimeMillis(),
            retentionPeriodDays = 7
        )
    }

    private fun createTestEntity(notification: Notification): NotificationEntity {
        val encryptedMessage = encryptionManager.encrypt(notification.workspaceId, notification.message)
        val searchableContent = encryptionManager.sanitizeSearchableContent(notification.message)

        return NotificationEntity(
            id = notification.id,
            workspaceId = notification.workspaceId,
            encryptedMessage = encryptedMessage,
            searchableContent = searchableContent,
            sourceApp = notification.sourceApp,
            sourceChannel = notification.sourceChannel.toDbString(),
            filteringStatus = notification.filteringStatus.toDbString(),
            filteringReason = notification.filteringReason,
            aiProcessingStatus = notification.aiProcessingStatus.toDbString(),
            aiReasoning = notification.aiReasoning,
            originalMessage = notification.originalMessage,
            forwardedChannels = gson.toJson(notification.forwardedChannels.map { it.toDbString() }),
            createdAt = notification.createdAt,
            updatedAt = notification.updatedAt,
            deletedAt = notification.deletedAt,
            lastAccessedAt = notification.lastAccessedAt,
            retentionPeriodDays = notification.retentionPeriodDays
        )
    }
}
