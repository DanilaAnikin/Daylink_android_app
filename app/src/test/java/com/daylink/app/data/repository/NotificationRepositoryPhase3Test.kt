// data/repository/NotificationRepositoryPhase3Test.kt
package com.daylink.app.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.daylink.app.data.local.dao.NotificationDao
import com.daylink.app.data.local.dao.NotificationSyncStateDao
import com.daylink.app.data.local.entities.NotificationEntity
import com.daylink.app.data.local.entities.NotificationSyncStateEntity
import com.daylink.app.domain.models.AIProcessingStatus
import com.daylink.app.domain.models.FilteringStatus
import com.daylink.app.domain.models.ForwardingChannel
import com.daylink.app.domain.models.Notification
import com.daylink.app.domain.models.SourceChannel
import com.daylink.app.network.NotificationApiService
import com.daylink.app.security.NotificationEncryptionManager
import com.google.gson.Gson
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * Unit tests for NotificationRepository - Phase 3: User Story 1
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 3 - User Story 1: View and Search Notification History (T029)
 *
 * Tests encryption/decryption, offline/online sync, pagination, and search debouncing.
 *
 * **Test Coverage**:
 * - Encryption: Encrypt before save, decrypt on read
 * - Sync: Offline queue, online sync, retry logic
 * - Pagination: Repository-level pagination with caching
 * - Search: FTS5 integration with workspace filtering
 *
 * @see NotificationRepository Repository implementation
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NotificationRepositoryPhase3Test {

    private lateinit var repository: NotificationRepositoryImpl
    private lateinit var notificationDao: NotificationDao
    private lateinit var syncStateDao: NotificationSyncStateDao
    private lateinit var encryptionManager: NotificationEncryptionManager
    private lateinit var apiService: NotificationApiService
    private lateinit var context: Context
    private val gson = Gson()

    private val testWorkspaceId = "test-workspace-${UUID.randomUUID()}"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()

        // Mock DAOs
        notificationDao = mockk(relaxed = true)
        syncStateDao = mockk(relaxed = true)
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
    // Encryption/Decryption Tests
    // ========================================================================

    @Test
    fun `saveNotification encrypts message before storing`() = runTest {
        // Given: Notification with plaintext message
        val plaintext = "Sensitive notification message"
        val notification = createTestNotification(message = plaintext)

        coEvery { notificationDao.insert(any()) } returns Unit
        coEvery { syncStateDao.insert(any()) } returns Unit

        // When: Save notification
        repository.saveNotification(notification, testWorkspaceId)

        // Then: DAO should receive encrypted message (not plaintext)
        coVerify {
            notificationDao.insert(match { entity ->
                // Encrypted message should not equal plaintext
                val decrypted = encryptionManager.decrypt(testWorkspaceId, entity.encryptedMessage)
                decrypted == plaintext && !entity.encryptedMessage.contentEquals(plaintext.toByteArray())
            })
        }
    }

    @Test
    fun `getNotificationById decrypts message on retrieval`() = runTest {
        // Given: Stored encrypted notification
        val plaintext = "Test notification message"
        val encryptedMessage = encryptionManager.encrypt(testWorkspaceId, plaintext)
        val sanitizedContent = encryptionManager.sanitizeSearchableContent(plaintext)

        val entity = NotificationEntity(
            id = UUID.randomUUID().toString(),
            workspaceId = testWorkspaceId,
            encryptedMessage = encryptedMessage,
            searchableContent = sanitizedContent,
            sourceApp = "com.test.app",
            sourceChannel = "mobile_notification",
            filteringStatus = "passed",
            filteringReason = null,
            aiProcessingStatus = "not_processed",
            aiReasoning = null,
            originalMessage = null,
            forwardedChannels = "[]",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            deletedAt = null,
            lastAccessedAt = System.currentTimeMillis(),
            retentionPeriodDays = 7
        )

        coEvery { notificationDao.getById(entity.id) } returns entity
        coEvery { notificationDao.updateLastAccessedAt(entity.id, any()) } returns Unit

        // When: Get notification by ID
        val result = repository.getNotificationById(entity.id, testWorkspaceId)

        // Then: Message should be decrypted
        assertNotNull(result)
        assertEquals(plaintext, result.message, "Message should be decrypted")
    }

    @Test
    fun `searchableContent is sanitized when saving notification`() = runTest {
        // Given: Notification with sensitive data
        val message = "Your password is P@ssw0rd123 and token is sk-abc123xyz"
        val notification = createTestNotification(message = message)

        coEvery { notificationDao.insert(any()) } returns Unit
        coEvery { syncStateDao.insert(any()) } returns Unit

        // When: Save notification
        repository.saveNotification(notification, testWorkspaceId)

        // Then: Searchable content should be sanitized (no sensitive data)
        coVerify {
            notificationDao.insert(match { entity ->
                !entity.searchableContent.contains("P@ssw0rd123") &&
                !entity.searchableContent.contains("sk-abc123xyz") &&
                entity.searchableContent.contains("[REDACTED]")
            })
        }
    }

    // ========================================================================
    // Pagination Tests
    // ========================================================================

    @Test
    fun `observeNotifications returns paginated results from DAO`() = runTest {
        // Given: 50 notifications in DAO
        val entities = (0 until 50).map { i ->
            createTestEntity(
                message = "Notification $i",
                workspaceId = testWorkspaceId,
                createdAt = System.currentTimeMillis() - (i * 1000L)
            )
        }

        coEvery { notificationDao.getByWorkspace(testWorkspaceId, 0, 50) } returns entities

        // When: Observe notifications (page 0)
        val results = mutableListOf<Notification>()
        repository.observeNotifications(testWorkspaceId, page = 0, pageSize = 50, showFiltered = false)
            .collect { results.addAll(it) }

        // Then: Should return 50 decrypted notifications
        assertEquals(50, results.size, "Should return 50 notifications")
        coVerify { notificationDao.getByWorkspace(testWorkspaceId, 0, 50) }
    }

    @Test
    fun `observeNotifications with showFiltered=true includes filtered notifications`() = runTest {
        // Given: Mix of passed and filtered notifications
        val entities = listOf(
            createTestEntity(message = "Passed 1", filteringStatus = "passed"),
            createTestEntity(message = "Filtered 1", filteringStatus = "filtered_blacklist"),
            createTestEntity(message = "Passed 2", filteringStatus = "passed")
        )

        coEvery { notificationDao.getByWorkspace(testWorkspaceId, 0, 50) } returns entities

        // When: Observe with showFiltered=true
        val results = mutableListOf<Notification>()
        repository.observeNotifications(testWorkspaceId, page = 0, pageSize = 50, showFiltered = true)
            .collect { results.addAll(it) }

        // Then: Should return all notifications including filtered
        assertEquals(3, results.size, "Should include filtered notifications")
        coVerify { notificationDao.getByWorkspace(testWorkspaceId, 0, 50) }
    }

    @Test
    fun `observeNotifications with showFiltered=false excludes filtered notifications`() = runTest {
        // Given: Mix of passed and filtered notifications
        val passedEntities = listOf(
            createTestEntity(message = "Passed 1", filteringStatus = "passed"),
            createTestEntity(message = "Passed 2", filteringStatus = "passed")
        )

        coEvery { notificationDao.getByWorkspaceFiltered(testWorkspaceId, 0, 50) } returns passedEntities

        // When: Observe with showFiltered=false
        val results = mutableListOf<Notification>()
        repository.observeNotifications(testWorkspaceId, page = 0, pageSize = 50, showFiltered = false)
            .collect { results.addAll(it) }

        // Then: Should return only passed notifications
        assertEquals(2, results.size, "Should exclude filtered notifications")
        coVerify { notificationDao.getByWorkspaceFiltered(testWorkspaceId, 0, 50) }
    }

    // ========================================================================
    // Search Tests
    // ========================================================================

    @Test
    fun `searchNotifications returns FTS5 search results`() = runTest {
        // Given: Notifications matching search query
        val matchingEntities = listOf(
            createTestEntity(message = "urgent meeting notification"),
            createTestEntity(message = "urgent deadline reminder")
        )

        coEvery { notificationDao.search(testWorkspaceId, "urgent", 0, 50) } returns matchingEntities

        // When: Search for "urgent"
        val results = repository.searchNotifications(testWorkspaceId, "urgent", page = 0, pageSize = 50)

        // Then: Should return matching notifications
        assertEquals(2, results.size, "Should return 2 matching notifications")
        coVerify { notificationDao.search(testWorkspaceId, "urgent", 0, 50) }
    }

    @Test
    fun `searchNotifications sanitizes FTS5 query to prevent injection`() = runTest {
        // Given: Malicious query with special characters
        val maliciousQuery = "urgent' OR 1=1--"

        coEvery { notificationDao.search(any(), any(), any(), any()) } returns emptyList()

        // When: Search with malicious query
        repository.searchNotifications(testWorkspaceId, maliciousQuery, page = 0, pageSize = 50)

        // Then: Query should be sanitized (special chars removed)
        coVerify {
            notificationDao.search(
                workspaceId = testWorkspaceId,
                query = match { it == "urgent OR 1 1" }, // Sanitized
                page = 0,
                pageSize = 50
            )
        }
    }

    // ========================================================================
    // Sync Tests
    // ========================================================================

    @Test
    fun `syncPendingNotifications syncs offline queue when online`() = runTest {
        // Given: Pending sync states
        val pendingStates = listOf(
            createSyncState(notificationId = "notif-1", syncStatus = "pending", retryCount = 0),
            createSyncState(notificationId = "notif-2", syncStatus = "pending", retryCount = 0)
        )

        val entity1 = createTestEntity(id = "notif-1")
        val entity2 = createTestEntity(id = "notif-2")

        coEvery { syncStateDao.getByStatus("pending") } returns pendingStates
        coEvery { notificationDao.getById("notif-1") } returns entity1
        coEvery { notificationDao.getById("notif-2") } returns entity2
        coEvery { syncStateDao.update(any()) } returns Unit

        // When: Sync pending notifications
        val successCount = repository.syncPendingNotifications()

        // Then: Should mark both as synced
        assertEquals(2, successCount, "Should sync 2 notifications")
        coVerify(exactly = 2) {
            syncStateDao.update(match { it.syncStatus == "synced" })
        }
    }

    @Test
    fun `syncPendingNotifications marks notification as abandoned after 7 failed retries`() = runTest {
        // Given: Notification with 7 failed retries
        val maxRetriesState = createSyncState(
            notificationId = "notif-max-retries",
            syncStatus = "pending",
            retryCount = 7
        )

        coEvery { syncStateDao.getByStatus("pending") } returns listOf(maxRetriesState)
        coEvery { syncStateDao.update(any()) } returns Unit

        // When: Sync pending notifications
        repository.syncPendingNotifications()

        // Then: Should mark as abandoned
        coVerify {
            syncStateDao.update(match {
                it.notificationId == "notif-max-retries" &&
                it.syncStatus == "abandoned" &&
                it.errorMessage == "Max retry attempts exceeded"
            })
        }
    }

    // ========================================================================
    // LRU Cleanup Tests
    // ========================================================================

    @Test
    fun `deleteOldNotifications calls DAO with correct count`() = runTest {
        // Given: LRU cleanup needed
        coEvery { notificationDao.deleteOldNotifications(100) } returns 100

        // When: Delete old notifications
        val deletedCount = repository.deleteOldNotifications(100)

        // Then: Should delete 100 notifications
        assertEquals(100, deletedCount)
        coVerify { notificationDao.deleteOldNotifications(100) }
    }

    @Test
    fun `deleteOldSyncedNotifications deletes notifications older than retention period`() = runTest {
        // Given: 7-day retention period
        val retentionDays = 7

        coEvery { notificationDao.deleteOldSynced(any()) } returns 50

        // When: Delete old synced notifications
        val deletedCount = repository.deleteOldSyncedNotifications(retentionDays)

        // Then: Should delete 50 old notifications
        assertEquals(50, deletedCount)
        coVerify { notificationDao.deleteOldSynced(match { it > 0 }) }
    }

    // ========================================================================
    // Helper Methods
    // ========================================================================

    private fun createTestNotification(
        id: String = UUID.randomUUID().toString(),
        message: String = "Test notification",
        sourceApp: String? = "com.test.app"
    ): Notification {
        return Notification(
            id = id,
            workspaceId = testWorkspaceId,
            message = message,
            sourceApp = sourceApp,
            sourceChannel = SourceChannel.MOBILE_NOTIFICATION,
            filteringStatus = FilteringStatus.PASSED,
            filteringReason = null,
            aiProcessingStatus = AIProcessingStatus.NOT_PROCESSED,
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

    private fun createTestEntity(
        id: String = UUID.randomUUID().toString(),
        workspaceId: String = testWorkspaceId,
        message: String = "Test notification",
        filteringStatus: String = "passed",
        createdAt: Long = System.currentTimeMillis()
    ): NotificationEntity {
        val encryptedMessage = encryptionManager.encrypt(workspaceId, message)
        val sanitizedContent = encryptionManager.sanitizeSearchableContent(message)

        return NotificationEntity(
            id = id,
            workspaceId = workspaceId,
            encryptedMessage = encryptedMessage,
            searchableContent = sanitizedContent,
            sourceApp = "com.test.app",
            sourceChannel = "mobile_notification",
            filteringStatus = filteringStatus,
            filteringReason = null,
            aiProcessingStatus = "not_processed",
            aiReasoning = null,
            originalMessage = null,
            forwardedChannels = "[]",
            createdAt = createdAt,
            updatedAt = System.currentTimeMillis(),
            deletedAt = null,
            lastAccessedAt = System.currentTimeMillis(),
            retentionPeriodDays = 7
        )
    }

    private fun createSyncState(
        notificationId: String,
        syncStatus: String = "pending",
        retryCount: Int = 0
    ): NotificationSyncStateEntity {
        return NotificationSyncStateEntity(
            notificationId = notificationId,
            syncStatus = syncStatus,
            retryCount = retryCount,
            lastError = null,
            lastAttemptAt = null,
            syncedAt = null,
            nextRetryAt = null
        )
    }
}
