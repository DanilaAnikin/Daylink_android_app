// data/local/dao/NotificationDaoPhase3Test.kt
package com.daylink.app.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.daylink.app.data.local.database.AppDatabase
import com.daylink.app.data.local.entities.NotificationEntity
import com.daylink.app.data.local.entities.NotificationSyncStateEntity
import com.daylink.app.security.NotificationEncryptionManager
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
import kotlin.test.assertTrue
import kotlin.system.measureTimeMillis

/**
 * Unit tests for NotificationDao - Phase 3: User Story 1
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 3 - User Story 1: View and Search Notification History (T028)
 *
 * Tests CRUD operations, pagination, FTS5 search, workspace filtering,
 * and lastAccessedAt updates for notification viewing functionality.
 *
 * **Test Coverage**:
 * - CRUD: Insert, update, delete, query by ID
 * - Pagination: 50 items per page, offset calculation
 * - FTS5 Search: 10k+ notifications, < 100ms target, case-insensitive
 * - Workspace Filtering: Multi-workspace isolation
 * - lastAccessedAt: LRU tracking for cleanup
 * - Indexes: Composite index performance verification
 *
 * **Success Criteria**:
 * - SC-008: Pagination loads 50 notifications within 500ms
 * - Search p99 < 500ms for 10k+ notifications
 * - Workspace switch queries < 200ms
 *
 * @see NotificationDao Primary DAO implementation
 * @see NotificationEntity Database entity
 * @see NotificationFtsEntity FTS5 virtual table
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33]) // Android 13+
class NotificationDaoPhase3Test {

    private lateinit var database: AppDatabase
    private lateinit var notificationDao: NotificationDao
    private lateinit var notificationSyncStateDao: NotificationSyncStateDao
    private lateinit var encryptionManager: NotificationEncryptionManager
    private lateinit var context: Context

    private val testWorkspaceId = "workspace-${UUID.randomUUID()}"
    private val testWorkspaceId2 = "workspace-${UUID.randomUUID()}"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        encryptionManager = NotificationEncryptionManager(context)

        // Create in-memory database for testing
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        )
            .allowMainThreadQueries() // For testing only
            .build()

        notificationDao = database.notificationDao()
        notificationSyncStateDao = database.notificationSyncStateDao()
    }

    @After
    fun tearDown() {
        database.close()
        encryptionManager.deleteKey(testWorkspaceId)
        encryptionManager.deleteKey(testWorkspaceId2)
    }

    // ========================================================================
    // CRUD Operations Tests
    // ========================================================================

    @Test
    fun `insert notification saves to database successfully`() = runTest {
        // Given: Notification entity
        val notification = createTestNotification(
            message = "Test notification message",
            workspaceId = testWorkspaceId
        )

        // When: Insert notification
        notificationDao.insert(notification)

        // Then: Should be retrievable
        val retrieved = notificationDao.getById(notification.id)
        assertNotNull(retrieved, "Notification should be retrievable")
        assertEquals(notification.id, retrieved.id)
        assertEquals(testWorkspaceId, retrieved.workspaceId)
    }

    @Test
    fun `getById returns null for non-existent notification`() = runTest {
        // Given: Non-existent ID
        val nonExistentId = UUID.randomUUID().toString()

        // When: Query by ID
        val result = notificationDao.getById(nonExistentId)

        // Then: Should return null
        assertEquals(null, result, "Non-existent notification should return null")
    }

    @Test
    fun `update notification updates fields correctly`() = runTest {
        // Given: Inserted notification
        val notification = createTestNotification(workspaceId = testWorkspaceId)
        notificationDao.insert(notification)

        // When: Update notification
        val updated = notification.copy(
            aiProcessingStatus = "processed",
            aiReasoning = "AI refactored message"
        )
        notificationDao.update(updated)

        // Then: Changes should be persisted
        val retrieved = notificationDao.getById(notification.id)
        assertNotNull(retrieved)
        assertEquals("processed", retrieved.aiProcessingStatus)
        assertEquals("AI refactored message", retrieved.aiReasoning)
    }

    @Test
    fun `updateLastAccessedAt updates timestamp correctly`() = runTest {
        // Given: Inserted notification
        val notification = createTestNotification(workspaceId = testWorkspaceId)
        notificationDao.insert(notification)

        val originalTimestamp = notification.lastAccessedAt
        val newTimestamp = System.currentTimeMillis()

        // When: Update lastAccessedAt
        notificationDao.updateLastAccessedAt(notification.id, newTimestamp)

        // Then: Timestamp should be updated
        val retrieved = notificationDao.getById(notification.id)
        assertNotNull(retrieved)
        assertEquals(newTimestamp, retrieved.lastAccessedAt)
        assertTrue(retrieved.lastAccessedAt > originalTimestamp)
    }

    @Test
    fun `delete soft deletes notification with timestamp`() = runTest {
        // Given: Inserted notification
        val notification = createTestNotification(workspaceId = testWorkspaceId)
        notificationDao.insert(notification)

        val deletedAt = System.currentTimeMillis()

        // When: Soft delete
        notificationDao.delete(notification.id, deletedAt)

        // Then: Should still exist with deletedAt timestamp
        val retrieved = notificationDao.getById(notification.id)
        assertNotNull(retrieved, "Soft-deleted notification should still exist")
        assertEquals(deletedAt, retrieved.deletedAt)
    }

    @Test
    fun `deleteHard removes notification from database`() = runTest {
        // Given: Inserted notification
        val notification = createTestNotification(workspaceId = testWorkspaceId)
        notificationDao.insert(notification)

        // When: Hard delete
        notificationDao.deleteHard(notification.id)

        // Then: Should not be retrievable
        val retrieved = notificationDao.getById(notification.id)
        assertEquals(null, retrieved, "Hard-deleted notification should not exist")
    }

    // ========================================================================
    // Pagination Tests
    // ========================================================================

    @Test
    fun `getByWorkspace returns paginated results with 50 items per page`() = runTest {
        // Given: 150 notifications
        repeat(150) { i ->
            val notification = createTestNotification(
                message = "Notification $i",
                workspaceId = testWorkspaceId,
                createdAt = System.currentTimeMillis() - (i * 1000L) // Oldest first
            )
            notificationDao.insert(notification)
            createSyncState(notification.id)
        }

        // When: Query first page (50 items)
        val page0 = notificationDao.getByWorkspace(testWorkspaceId, page = 0, pageSize = 50)

        // Then: Should return 50 notifications (newest first)
        assertEquals(50, page0.size, "First page should have 50 notifications")
        assertTrue(page0[0].createdAt > page0[49].createdAt, "Should be sorted newest first")

        // When: Query second page
        val page1 = notificationDao.getByWorkspace(testWorkspaceId, page = 1, pageSize = 50)

        // Then: Should return next 50 notifications
        assertEquals(50, page1.size, "Second page should have 50 notifications")
        assertTrue(page0[49].createdAt > page1[0].createdAt, "Page 1 should be older than page 0")

        // When: Query third page
        val page2 = notificationDao.getByWorkspace(testWorkspaceId, page = 2, pageSize = 50)

        // Then: Should return remaining 50 notifications
        assertEquals(50, page2.size, "Third page should have 50 notifications")
        assertTrue(page1[49].createdAt > page2[0].createdAt, "Page 2 should be older than page 1")
    }

    @Test
    fun `getByWorkspace excludes soft-deleted notifications`() = runTest {
        // Given: Mix of deleted and non-deleted notifications
        val notification1 = createTestNotification(message = "Active 1", workspaceId = testWorkspaceId)
        val notification2 = createTestNotification(message = "Active 2", workspaceId = testWorkspaceId)
        val notification3 = createTestNotification(message = "Deleted", workspaceId = testWorkspaceId)

        notificationDao.insert(notification1)
        notificationDao.insert(notification2)
        notificationDao.insert(notification3)

        createSyncState(notification1.id)
        createSyncState(notification2.id)
        createSyncState(notification3.id)

        // Soft delete notification3
        notificationDao.delete(notification3.id, System.currentTimeMillis())

        // When: Query workspace
        val results = notificationDao.getByWorkspace(testWorkspaceId, page = 0, pageSize = 50)

        // Then: Should only return 2 active notifications
        assertEquals(2, results.size, "Should exclude soft-deleted notification")
        assertTrue(results.none { it.id == notification3.id }, "Deleted notification should not be returned")
    }

    @Test
    fun `getByWorkspaceFiltered returns only passed notifications`() = runTest {
        // Given: Mix of passed and filtered notifications
        val passed1 = createTestNotification(
            message = "Passed 1",
            workspaceId = testWorkspaceId,
            filteringStatus = "passed"
        )
        val passed2 = createTestNotification(
            message = "Passed 2",
            workspaceId = testWorkspaceId,
            filteringStatus = "passed"
        )
        val filtered = createTestNotification(
            message = "Filtered",
            workspaceId = testWorkspaceId,
            filteringStatus = "filtered_blacklist"
        )

        notificationDao.insert(passed1)
        notificationDao.insert(passed2)
        notificationDao.insert(filtered)

        createSyncState(passed1.id)
        createSyncState(passed2.id)
        createSyncState(filtered.id)

        // When: Query filtered (only passed)
        val results = notificationDao.getByWorkspaceFiltered(testWorkspaceId, page = 0, pageSize = 50)

        // Then: Should only return passed notifications
        assertEquals(2, results.size, "Should only return passed notifications")
        assertTrue(results.all { it.filteringStatus == "passed" }, "All should be passed")
    }

    @Test
    fun `getCountByWorkspace returns correct total count`() = runTest {
        // Given: 25 notifications
        repeat(25) { i ->
            val notification = createTestNotification(
                message = "Notification $i",
                workspaceId = testWorkspaceId
            )
            notificationDao.insert(notification)
            createSyncState(notification.id)
        }

        // When: Get count
        val count = notificationDao.getCountByWorkspace(testWorkspaceId)

        // Then: Should return 25
        assertEquals(25, count, "Count should be 25")
    }

    @Test
    fun `pagination performance meets 500ms target for 50 items`() = runTest {
        // Given: 1000 notifications
        repeat(1000) { i ->
            val notification = createTestNotification(
                message = "Notification $i",
                workspaceId = testWorkspaceId,
                createdAt = System.currentTimeMillis() - (i * 1000L)
            )
            notificationDao.insert(notification)
            createSyncState(notification.id)
        }

        // When: Measure pagination query time
        val elapsed = measureTimeMillis {
            notificationDao.getByWorkspace(testWorkspaceId, page = 0, pageSize = 50)
        }

        // Then: Should complete within 500ms (SC-008)
        assertTrue(elapsed < 500, "Pagination should complete in <500ms, took ${elapsed}ms")
    }

    // ========================================================================
    // FTS5 Search Tests
    // ========================================================================

    @Test
    fun `search finds notifications matching query in searchableContent`() = runTest {
        // Given: Notifications with different content
        val notifications = listOf(
            createTestNotification(message = "Meeting at 3pm", workspaceId = testWorkspaceId),
            createTestNotification(message = "Code review required", workspaceId = testWorkspaceId),
            createTestNotification(message = "Build failed on main", workspaceId = testWorkspaceId),
            createTestNotification(message = "Invoice from vendor", workspaceId = testWorkspaceId)
        )

        notifications.forEach {
            notificationDao.insert(it)
            createSyncState(it.id)
        }

        // When: Search for "review"
        val results = notificationDao.search(testWorkspaceId, "review", page = 0, pageSize = 50)

        // Then: Should find matching notification
        assertEquals(1, results.size, "Should find 1 notification with 'review'")
        assertTrue(results[0].searchableContent.contains("review", ignoreCase = true))
    }

    @Test
    fun `search is case-insensitive`() = runTest {
        // Given: Notification with lowercase content
        val notification = createTestNotification(
            message = "meeting at 3pm",
            workspaceId = testWorkspaceId
        )
        notificationDao.insert(notification)
        createSyncState(notification.id)

        // When: Search with uppercase query
        val results = notificationDao.search(testWorkspaceId, "MEETING", page = 0, pageSize = 50)

        // Then: Should find notification
        assertEquals(1, results.size, "Case-insensitive search should find notification")
    }

    @Test
    fun `search filters by workspace`() = runTest {
        // Given: Notifications in different workspaces
        val workspace1Notif = createTestNotification(
            message = "Important meeting",
            workspaceId = testWorkspaceId
        )
        val workspace2Notif = createTestNotification(
            message = "Important deadline",
            workspaceId = testWorkspaceId2
        )

        notificationDao.insert(workspace1Notif)
        notificationDao.insert(workspace2Notif)
        createSyncState(workspace1Notif.id)
        createSyncState(workspace2Notif.id)

        // When: Search workspace1
        val results = notificationDao.search(testWorkspaceId, "important", page = 0, pageSize = 50)

        // Then: Should only find workspace1 notification
        assertEquals(1, results.size, "Should only find notifications from workspace1")
        assertEquals(testWorkspaceId, results[0].workspaceId)
    }

    @Test
    fun `search performance with 10000+ notifications meets 100ms target`() = runTest {
        // Given: 10,000 notifications
        repeat(10_000) { i ->
            val message = if (i % 100 == 0) {
                "urgent meeting notification $i"
            } else {
                "regular notification $i"
            }
            val notification = createTestNotification(
                message = message,
                workspaceId = testWorkspaceId,
                createdAt = System.currentTimeMillis() - (i * 1000L)
            )
            notificationDao.insert(notification)
            createSyncState(notification.id)
        }

        // When: Measure search time
        val elapsed = measureTimeMillis {
            notificationDao.search(testWorkspaceId, "urgent", page = 0, pageSize = 50)
        }

        // Then: Should complete within 100ms for local search
        assertTrue(elapsed < 100, "Search should complete in <100ms, took ${elapsed}ms")
    }

    @Test
    fun `search returns paginated results`() = runTest {
        // Given: 150 notifications with "urgent" keyword
        repeat(150) { i ->
            val notification = createTestNotification(
                message = "urgent notification $i",
                workspaceId = testWorkspaceId,
                createdAt = System.currentTimeMillis() - (i * 1000L)
            )
            notificationDao.insert(notification)
            createSyncState(notification.id)
        }

        // When: Query first page
        val page0 = notificationDao.search(testWorkspaceId, "urgent", page = 0, pageSize = 50)

        // Then: Should return 50 results
        assertEquals(50, page0.size, "First page should have 50 results")

        // When: Query second page
        val page1 = notificationDao.search(testWorkspaceId, "urgent", page = 1, pageSize = 50)

        // Then: Should return next 50 results
        assertEquals(50, page1.size, "Second page should have 50 results")
    }

    @Test
    fun `getSearchCount returns correct match count`() = runTest {
        // Given: Mix of matching and non-matching notifications
        repeat(25) { i ->
            val message = if (i < 10) "urgent task $i" else "regular task $i"
            val notification = createTestNotification(message = message, workspaceId = testWorkspaceId)
            notificationDao.insert(notification)
            createSyncState(notification.id)
        }

        // When: Get search count for "urgent"
        val count = notificationDao.getSearchCount(testWorkspaceId, "urgent")

        // Then: Should return 10
        assertEquals(10, count, "Should find 10 matching notifications")
    }

    // ========================================================================
    // Workspace Filtering Tests
    // ========================================================================

    @Test
    fun `getByWorkspace isolates notifications by workspace`() = runTest {
        // Given: Notifications in different workspaces
        repeat(10) { i ->
            val notif1 = createTestNotification(message = "Workspace1 $i", workspaceId = testWorkspaceId)
            val notif2 = createTestNotification(message = "Workspace2 $i", workspaceId = testWorkspaceId2)
            notificationDao.insert(notif1)
            notificationDao.insert(notif2)
            createSyncState(notif1.id)
            createSyncState(notif2.id)
        }

        // When: Query workspace1
        val workspace1Results = notificationDao.getByWorkspace(testWorkspaceId, page = 0, pageSize = 50)

        // Then: Should only return workspace1 notifications
        assertEquals(10, workspace1Results.size, "Should return 10 notifications from workspace1")
        assertTrue(workspace1Results.all { it.workspaceId == testWorkspaceId })

        // When: Query workspace2
        val workspace2Results = notificationDao.getByWorkspace(testWorkspaceId2, page = 0, pageSize = 50)

        // Then: Should only return workspace2 notifications
        assertEquals(10, workspace2Results.size, "Should return 10 notifications from workspace2")
        assertTrue(workspace2Results.all { it.workspaceId == testWorkspaceId2 })
    }

    @Test
    fun `workspace switch query completes within 200ms target`() = runTest {
        // Given: 1000 notifications per workspace
        repeat(1000) { i ->
            val notif1 = createTestNotification(message = "W1 $i", workspaceId = testWorkspaceId, createdAt = System.currentTimeMillis() - (i * 1000L))
            val notif2 = createTestNotification(message = "W2 $i", workspaceId = testWorkspaceId2, createdAt = System.currentTimeMillis() - (i * 1000L))
            notificationDao.insert(notif1)
            notificationDao.insert(notif2)
            createSyncState(notif1.id)
            createSyncState(notif2.id)
        }

        // When: Measure workspace switch query time
        val elapsed = measureTimeMillis {
            notificationDao.getByWorkspace(testWorkspaceId2, page = 0, pageSize = 50)
        }

        // Then: Should complete within 200ms (SC-004)
        assertTrue(elapsed < 200, "Workspace switch should complete in <200ms, took ${elapsed}ms")
    }

    // ========================================================================
    // LRU Cleanup Tests
    // ========================================================================

    @Test
    fun `deleteOldNotifications removes least recently accessed notifications`() = runTest {
        // Given: 10 notifications with different lastAccessedAt timestamps
        val notifications = (0 until 10).map { i ->
            createTestNotification(
                message = "Notification $i",
                workspaceId = testWorkspaceId,
                lastAccessedAt = System.currentTimeMillis() - (i * 10000L) // Older = higher index
            )
        }

        notifications.forEach {
            notificationDao.insert(it)
            createSyncState(it.id, syncStatus = "synced", syncedAt = System.currentTimeMillis())
        }

        // When: Delete 5 oldest notifications
        val deletedCount = notificationDao.deleteOldNotifications(count = 5)

        // Then: Should delete 5 notifications
        assertEquals(5, deletedCount, "Should delete 5 notifications")

        // Verify oldest notifications were deleted (indices 5-9)
        val remaining = notificationDao.getAllNotifications()
        assertEquals(5, remaining.size, "Should have 5 remaining notifications")
        assertTrue(remaining.all { it.lastAccessedAt > notifications[4].lastAccessedAt })
    }

    @Test
    fun `deleteOldNotifications excludes unsynced notifications`() = runTest {
        // Given: Mix of synced and unsynced notifications
        val syncedNotif = createTestNotification(
            message = "Synced",
            workspaceId = testWorkspaceId,
            lastAccessedAt = System.currentTimeMillis() - 100000L
        )
        val unsyncedNotif = createTestNotification(
            message = "Unsynced",
            workspaceId = testWorkspaceId,
            lastAccessedAt = System.currentTimeMillis() - 200000L // Older but unsynced
        )

        notificationDao.insert(syncedNotif)
        notificationDao.insert(unsyncedNotif)
        createSyncState(syncedNotif.id, syncStatus = "synced", syncedAt = System.currentTimeMillis())
        createSyncState(unsyncedNotif.id, syncStatus = "pending")

        // When: Delete oldest notification
        val deletedCount = notificationDao.deleteOldNotifications(count = 1)

        // Then: Should delete synced notification, preserve unsynced
        assertEquals(1, deletedCount, "Should delete 1 notification")
        assertNotNull(notificationDao.getById(unsyncedNotif.id), "Unsynced notification should be preserved")
        assertEquals(null, notificationDao.getById(syncedNotif.id), "Synced notification should be deleted")
    }

    @Test
    fun `deleteOldSynced removes notifications older than retention period`() = runTest {
        // Given: Notifications with different sync timestamps
        val now = System.currentTimeMillis()
        val sevenDaysAgo = now - (7 * 24 * 60 * 60 * 1000L)
        val tenDaysAgo = now - (10 * 24 * 60 * 60 * 1000L)

        val recentNotif = createTestNotification(message = "Recent", workspaceId = testWorkspaceId)
        val oldNotif = createTestNotification(message = "Old", workspaceId = testWorkspaceId)

        notificationDao.insert(recentNotif)
        notificationDao.insert(oldNotif)
        createSyncState(recentNotif.id, syncStatus = "synced", syncedAt = now - 100000L) // Synced recently
        createSyncState(oldNotif.id, syncStatus = "synced", syncedAt = tenDaysAgo) // Synced 10 days ago

        // When: Delete old synced notifications (7-day threshold)
        val deletedCount = notificationDao.deleteOldSynced(retentionThresholdMillis = sevenDaysAgo)

        // Then: Should delete old notification, keep recent
        assertEquals(1, deletedCount, "Should delete 1 old notification")
        assertNotNull(notificationDao.getById(recentNotif.id), "Recent notification should be preserved")
        assertEquals(null, notificationDao.getById(oldNotif.id), "Old notification should be deleted")
    }

    // ========================================================================
    // Helper Methods
    // ========================================================================

    private fun createTestNotification(
        id: String = UUID.randomUUID().toString(),
        workspaceId: String,
        message: String = "Test notification message",
        searchableContent: String = message,
        sourceApp: String? = "com.test.app",
        sourceChannel: String = "mobile_notification",
        filteringStatus: String = "passed",
        filteringReason: String? = null,
        aiProcessingStatus: String = "not_processed",
        aiReasoning: String? = null,
        originalMessage: String? = null,
        forwardedChannels: String = "[]",
        createdAt: Long = System.currentTimeMillis(),
        updatedAt: Long = System.currentTimeMillis(),
        deletedAt: Long? = null,
        lastAccessedAt: Long = System.currentTimeMillis(),
        retentionPeriodDays: Int = 7
    ): NotificationEntity {
        val encrypted = encryptionManager.encrypt(workspaceId, message)
        val sanitized = encryptionManager.sanitizeSearchableContent(searchableContent)

        return NotificationEntity(
            id = id,
            workspaceId = workspaceId,
            encryptedMessage = encrypted,
            searchableContent = sanitized,
            sourceApp = sourceApp,
            sourceChannel = sourceChannel,
            filteringStatus = filteringStatus,
            filteringReason = filteringReason,
            aiProcessingStatus = aiProcessingStatus,
            aiReasoning = aiReasoning,
            originalMessage = originalMessage,
            forwardedChannels = forwardedChannels,
            createdAt = createdAt,
            updatedAt = updatedAt,
            deletedAt = deletedAt,
            lastAccessedAt = lastAccessedAt,
            retentionPeriodDays = retentionPeriodDays
        )
    }

    private suspend fun createSyncState(
        notificationId: String,
        syncStatus: String = "synced",
        retryCount: Int = 0,
        lastError: String? = null,
        lastAttemptAt: Long? = null,
        syncedAt: Long? = System.currentTimeMillis(),
        nextRetryAt: Long? = null
    ) {
        val syncState = NotificationSyncStateEntity(
            notificationId = notificationId,
            syncStatus = syncStatus,
            retryCount = retryCount,
            lastError = lastError,
            lastAttemptAt = lastAttemptAt,
            syncedAt = syncedAt,
            nextRetryAt = nextRetryAt
        )
        notificationSyncStateDao.insert(syncState)
    }
}
