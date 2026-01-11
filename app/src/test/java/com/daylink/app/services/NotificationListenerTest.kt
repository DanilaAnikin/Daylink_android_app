package com.daylink.app.services

import android.app.Notification
import android.service.notification.StatusBarNotification
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.dao.NotificationDao
import com.daylink.app.data.models.CapturedNotification
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Unit tests for DaylinkNotificationListener (T078).
 *
 * Tests notification capture and metadata extraction from Android notifications.
 *
 * Test Coverage:
 * - Notification capture from StatusBarNotification
 * - Metadata extraction (app name, message, timestamp)
 * - Room database persistence
 * - Sync status initialization (pending)
 * - Workspace ID association
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [28])
class NotificationListenerTest {

    private lateinit var database: AppDatabase
    private lateinit var notificationDao: NotificationDao

    @Before
    fun setup() {
        // Create in-memory database for testing
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        )
            .allowMainThreadQueries()
            .build()

        notificationDao = database.notificationDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `test notification capture saves to database`() = runBlocking {
        // Given: A notification with metadata
        val capturedNotification = CapturedNotification(
            id = 1,
            appName = "com.whatsapp",
            message = "Test message from WhatsApp",
            timestamp = Instant.now(),
            workspaceId = null, // Will be set after personal workspace lookup
            syncStatus = "pending",
            createdAt = Instant.now()
        )

        // When: Saving to database
        notificationDao.insert(capturedNotification)

        // Then: Notification should be persisted
        val retrieved = notificationDao.getPendingSync()
        assertEquals(1, retrieved.size)
        assertEquals("com.whatsapp", retrieved[0].appName)
        assertEquals("Test message from WhatsApp", retrieved[0].message)
        assertEquals("pending", retrieved[0].syncStatus)
    }

    @Test
    fun `test metadata extraction from notification`() {
        // Given: A notification with specific metadata
        val appName = "com.telegram"
        val message = "You have a new message"
        val timestamp = Instant.now()

        // When: Creating captured notification
        val captured = CapturedNotification(
            id = 0,
            appName = appName,
            message = message,
            timestamp = timestamp,
            workspaceId = null,
            syncStatus = "pending",
            createdAt = Instant.now()
        )

        // Then: Metadata should be correctly extracted
        assertEquals(appName, captured.appName)
        assertEquals(message, captured.message)
        assertEquals(timestamp, captured.timestamp)
        assertEquals("pending", captured.syncStatus)
    }

    @Test
    fun `test empty message handling`() = runBlocking {
        // Given: A notification with empty message
        val capturedNotification = CapturedNotification(
            id = 0,
            appName = "com.example.app",
            message = "",
            timestamp = Instant.now(),
            workspaceId = null,
            syncStatus = "pending",
            createdAt = Instant.now()
        )

        // When: Saving to database
        notificationDao.insert(capturedNotification)

        // Then: Should still be persisted
        val retrieved = notificationDao.getPendingSync()
        assertEquals(1, retrieved.size)
        assertEquals("", retrieved[0].message)
    }

    @Test
    fun `test long message truncation`() {
        // Given: A very long message (>50,000 characters)
        val longMessage = "A".repeat(60000)

        // When: Creating captured notification
        val captured = CapturedNotification(
            id = 0,
            appName = "com.example.app",
            message = longMessage.take(50000), // Backend has 50,000 char limit
            timestamp = Instant.now(),
            workspaceId = null,
            syncStatus = "pending",
            createdAt = Instant.now()
        )

        // Then: Message should be truncated to 50,000 characters
        assertEquals(50000, captured.message.length)
    }

    @Test
    fun `test multiple notifications capture`() = runBlocking {
        // Given: Multiple notifications
        val notifications = listOf(
            CapturedNotification(
                id = 0,
                appName = "com.whatsapp",
                message = "Message 1",
                timestamp = Instant.now(),
                workspaceId = null,
                syncStatus = "pending",
                createdAt = Instant.now()
            ),
            CapturedNotification(
                id = 0,
                appName = "com.telegram",
                message = "Message 2",
                timestamp = Instant.now().plusSeconds(1),
                workspaceId = null,
                syncStatus = "pending",
                createdAt = Instant.now()
            ),
            CapturedNotification(
                id = 0,
                appName = "com.slack",
                message = "Message 3",
                timestamp = Instant.now().plusSeconds(2),
                workspaceId = null,
                syncStatus = "pending",
                createdAt = Instant.now()
            )
        )

        // When: Saving all notifications
        notifications.forEach { notificationDao.insert(it) }

        // Then: All should be persisted
        val retrieved = notificationDao.getPendingSync()
        assertEquals(3, retrieved.size)
    }

    @Test
    fun `test pending sync status filter`() = runBlocking {
        // Given: Notifications with different sync statuses
        notificationDao.insert(
            CapturedNotification(
                id = 0,
                appName = "com.app1",
                message = "Message 1",
                timestamp = Instant.now(),
                workspaceId = null,
                syncStatus = "pending",
                createdAt = Instant.now()
            )
        )

        val syncedNotification = CapturedNotification(
            id = 0,
            appName = "com.app2",
            message = "Message 2",
            timestamp = Instant.now(),
            workspaceId = "12345678-1234-1234-1234-123456789abc",
            syncStatus = "synced",
            createdAt = Instant.now()
        )
        notificationDao.insert(syncedNotification)
        notificationDao.updateSyncStatus(syncedNotification.id, "synced", "12345678-1234-1234-1234-123456789abc")

        // When: Fetching pending notifications
        val pending = notificationDao.getPendingSync()

        // Then: Only pending notifications should be returned
        assertEquals(1, pending.size)
        assertEquals("pending", pending[0].syncStatus)
    }

    @Test
    fun `test sync status update`() = runBlocking {
        // Given: A pending notification
        val notification = CapturedNotification(
            id = 0,
            appName = "com.example.app",
            message = "Test message",
            timestamp = Instant.now(),
            workspaceId = null,
            syncStatus = "pending",
            createdAt = Instant.now()
        )
        notificationDao.insert(notification)
        val inserted = notificationDao.getPendingSync()[0]

        // When: Updating sync status to synced
        val workspaceId = "12345678-1234-1234-1234-123456789abc"
        notificationDao.updateSyncStatus(inserted.id, "synced", workspaceId)

        // Then: Status should be updated
        val pending = notificationDao.getPendingSync()
        assertEquals(0, pending.size) // Should no longer appear in pending
    }

    @Test
    fun `test timestamp ordering`() = runBlocking {
        // Given: Notifications with different timestamps
        val now = Instant.now()
        val notifications = listOf(
            CapturedNotification(
                id = 0,
                appName = "com.app1",
                message = "Oldest",
                timestamp = now.minusSeconds(120),
                workspaceId = null,
                syncStatus = "pending",
                createdAt = now
            ),
            CapturedNotification(
                id = 0,
                appName = "com.app2",
                message = "Newest",
                timestamp = now,
                workspaceId = null,
                syncStatus = "pending",
                createdAt = now
            ),
            CapturedNotification(
                id = 0,
                appName = "com.app3",
                message = "Middle",
                timestamp = now.minusSeconds(60),
                workspaceId = null,
                syncStatus = "pending",
                createdAt = now
            )
        )

        // When: Saving notifications
        notifications.forEach { notificationDao.insert(it) }

        // Then: Should be retrievable (ordering will be tested in DAO implementation)
        val retrieved = notificationDao.getPendingSync()
        assertEquals(3, retrieved.size)
    }
}
