package com.daylink.app.integration

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.AppDatabase
import com.daylink.app.network.WebSocketManager
import com.daylink.app.services.NotificationWebSocketService
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * Integration tests for NotificationWebSocketService (T048).
 *
 * Tests real-time delivery (< 2s), WebSocket reconnection, HTTP polling fallback,
 * and workspace subscription switching with actual backend.
 *
 * Test Coverage:
 * - Real-time notification delivery < 2 seconds (SC-003, SC-009)
 * - WebSocket connection establishment < 2 seconds
 * - WebSocket reconnection with exponential backoff
 * - HTTP polling fallback after max reconnection attempts
 * - Workspace subscription switching
 * - notification_created, notification_updated, notification_deleted event handling
 * - Concurrent notifications (multiple workspaces)
 * - Network interruption recovery
 * - WebSocket message parsing and repository integration
 *
 * Prerequisites:
 * - Backend services running (python3 scripts/deploy.py local up)
 * - User authenticated with valid JWT token
 * - Personal workspace created
 * - Backend WebSocket endpoint: ws://localhost:8000/v1/ws/notifications
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class NotificationWebSocketIntegrationTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var webSocketManager: WebSocketManager
    private lateinit var service: NotificationWebSocketService
    private lateinit var gson: Gson
    private lateinit var okHttpClient: OkHttpClient

    // Test credentials (replace with actual test user credentials)
    private val testJwtToken = "test.jwt.token" // TODO: Get from auth service
    private val testWorkspaceId = "12345678-1234-1234-1234-123456789abc" // TODO: Get from backend

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = AppDatabase.getDatabase(context)
        gson = Gson()

        // Configure OkHttpClient with longer timeouts for testing
        okHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()

        // Create WebSocketManager (using test NetworkMonitor)
        // TODO: Inject test dependencies
    }

    @After
    fun teardown() {
        service.disconnect()
        database.close()
    }

    @Test
    fun test_realtime_notification_delivery_within_2_seconds() = runTest(timeout = 10.seconds) {
        // Given: WebSocket service connected to workspace
        service.connect(testJwtToken, testWorkspaceId)
        service.subscribeToWorkspace(testWorkspaceId)

        // Wait for connection to establish
        delay(1000)

        // Record start time
        val startTime = System.currentTimeMillis()

        // When: Backend sends notification_created event
        // (Simulate by calling backend API to create notification)
        val notificationId = createTestNotification(testWorkspaceId)

        // Then: Notification should be received within 2 seconds (SC-003)
        val notification = withTimeout(2000) {
            // Wait for notification to appear in repository
            database.notificationDao().getById(notificationId)
        }

        val deliveryTime = System.currentTimeMillis() - startTime

        assertNotNull(notification, "Notification should be received")
        assertTrue(deliveryTime < 2000, "Delivery time $deliveryTime ms should be < 2000ms")
    }

    @Test
    fun test_websocket_connection_establishes_within_2_seconds() = runTest(timeout = 5.seconds) {
        // Record start time
        val startTime = System.currentTimeMillis()

        // When: Connecting to WebSocket
        service.connect(testJwtToken, testWorkspaceId)

        // Then: Connection should establish within 2 seconds (SC-009)
        val connectionState = withTimeout(2000) {
            webSocketManager.connectionState.first { it is WebSocketManager.ConnectionState.Connected }
        }

        val connectionTime = System.currentTimeMillis() - startTime

        assertTrue(connectionState is WebSocketManager.ConnectionState.Connected)
        assertTrue(connectionTime < 2000, "Connection time $connectionTime ms should be < 2000ms")
    }

    @Test
    fun test_websocket_reconnection_with_exponential_backoff() = runTest(timeout = 30.seconds) {
        // Given: Service connected to WebSocket
        service.connect(testJwtToken, testWorkspaceId)
        delay(1000)

        // When: Connection is lost (simulate by closing WebSocket)
        service.disconnect()
        delay(500)

        // Reconnect (should trigger exponential backoff)
        service.connect(testJwtToken, testWorkspaceId)

        // Then: Should reconnect with exponential backoff attempts
        // Attempt 1: 1 second delay
        delay(1500)
        var connectionState = webSocketManager.connectionState.value
        assertTrue(
            connectionState is WebSocketManager.ConnectionState.Connected ||
            connectionState is WebSocketManager.ConnectionState.Reconnecting
        )

        // If reconnection failed, verify exponential backoff
        if (connectionState is WebSocketManager.ConnectionState.Reconnecting) {
            val attempt = (connectionState as WebSocketManager.ConnectionState.Reconnecting).attempt
            assertTrue(attempt <= 5, "Should not exceed 5 reconnection attempts")
        }
    }

    @Test
    fun test_http_polling_fallback_after_max_reconnection_attempts() = runTest(timeout = 60.seconds) {
        // Given: Service with max reconnection attempts reached (5 attempts)
        // Simulate by repeatedly disconnecting
        service.connect(testJwtToken, testWorkspaceId)

        repeat(6) { attempt ->
            delay(1000)
            service.disconnect()
            delay(500)
            service.connect(testJwtToken, testWorkspaceId)
        }

        // When: Max reconnection attempts reached
        delay(5000)

        // Then: Service should fallback to HTTP polling every 30 seconds
        // (Verify by checking service internal state or polling activity)
        // TODO: Add polling activity verification
    }

    @Test
    fun test_workspace_subscription_switching() = runTest(timeout = 10.seconds) {
        // Given: Service subscribed to workspace 1
        val workspace1 = "workspace-1111-1111-1111-111111111111"
        val workspace2 = "workspace-2222-2222-2222-222222222222"

        service.connect(testJwtToken, workspace1)
        service.subscribeToWorkspace(workspace1)
        delay(1000)

        // When: Switching to workspace 2
        service.unsubscribeFromWorkspace(workspace1)
        service.subscribeToWorkspace(workspace2)
        delay(1000)

        // Then: Should receive notifications only from workspace 2
        // (Verify by sending test notifications to both workspaces)
        // TODO: Add workspace filtering verification
    }

    @Test
    fun test_notification_created_event_saves_to_repository() = runTest(timeout = 10.seconds) {
        // Given: Service connected and subscribed
        service.connect(testJwtToken, testWorkspaceId)
        service.subscribeToWorkspace(testWorkspaceId)
        delay(1000)

        // When: Backend sends notification_created event
        val notificationId = createTestNotification(testWorkspaceId)

        // Then: Notification should be saved to repository
        delay(2000) // Allow time for processing
        val notification = database.notificationDao().getById(notificationId)

        assertNotNull(notification, "Notification should be saved to database")
        assertEquals(testWorkspaceId, notification.workspaceId)
        assertEquals("passed", notification.filteringStatus)
    }

    @Test
    fun test_notification_updated_event_updates_repository() = runTest(timeout = 10.seconds) {
        // Given: Existing notification in repository
        val notificationId = createTestNotification(testWorkspaceId)
        delay(2000)

        val originalNotification = database.notificationDao().getById(notificationId)
        assertNotNull(originalNotification)

        // When: Backend sends notification_updated event
        updateTestNotification(testWorkspaceId, notificationId, "Updated message")
        delay(2000)

        // Then: Notification should be updated in repository
        val updatedNotification = database.notificationDao().getById(notificationId)
        assertNotNull(updatedNotification)
        // Verify update was applied (check encrypted message or other fields)
    }

    @Test
    fun test_notification_deleted_event_marks_as_deleted() = runTest(timeout = 10.seconds) {
        // Given: Existing notification in repository
        val notificationId = createTestNotification(testWorkspaceId)
        delay(2000)

        val notification = database.notificationDao().getById(notificationId)
        assertNotNull(notification)

        // When: Backend sends notification_deleted event
        deleteTestNotification(testWorkspaceId, notificationId)
        delay(2000)

        // Then: Notification should be marked as deleted
        val deletedNotification = database.notificationDao().getById(notificationId)
        assertNotNull(deletedNotification?.deletedAt, "Notification should have deletedAt timestamp")
    }

    @Test
    fun test_concurrent_notifications_from_multiple_workspaces() = runTest(timeout = 15.seconds) {
        // Given: Service subscribed to multiple workspaces
        val workspace1 = "workspace-1111-1111-1111-111111111111"
        val workspace2 = "workspace-2222-2222-2222-222222222222"

        service.connect(testJwtToken, workspace1)
        service.subscribeToWorkspace(workspace1)
        service.subscribeToWorkspace(workspace2)
        delay(1000)

        // When: Sending notifications to both workspaces concurrently
        val notif1 = createTestNotification(workspace1)
        val notif2 = createTestNotification(workspace2)

        delay(3000)

        // Then: Both notifications should be received and saved
        val notification1 = database.notificationDao().getById(notif1)
        val notification2 = database.notificationDao().getById(notif2)

        assertNotNull(notification1)
        assertNotNull(notification2)
        assertEquals(workspace1, notification1.workspaceId)
        assertEquals(workspace2, notification2.workspaceId)
    }

    @Test
    fun test_network_interruption_recovery() = runTest(timeout = 30.seconds) {
        // Given: Service connected with active WebSocket
        service.connect(testJwtToken, testWorkspaceId)
        service.subscribeToWorkspace(testWorkspaceId)
        delay(1000)

        // When: Network is interrupted (simulate by disconnecting)
        service.disconnect()
        delay(5000)

        // Network is restored
        service.connect(testJwtToken, testWorkspaceId)
        service.subscribeToWorkspace(testWorkspaceId)
        delay(2000)

        // Then: Should reconnect and continue receiving notifications
        val notificationId = createTestNotification(testWorkspaceId)
        delay(2000)

        val notification = database.notificationDao().getById(notificationId)
        assertNotNull(notification, "Should receive notifications after reconnection")
    }

    @Test
    fun test_websocket_message_parsing_accuracy() = runTest(timeout = 10.seconds) {
        // Given: Service connected and subscribed
        service.connect(testJwtToken, testWorkspaceId)
        service.subscribeToWorkspace(testWorkspaceId)
        delay(1000)

        // When: Backend sends notification with specific data
        val testMessage = "Integration test notification message"
        val testSourceApp = "com.test.app"
        val notificationId = createTestNotificationWithDetails(
            workspaceId = testWorkspaceId,
            message = testMessage,
            sourceApp = testSourceApp
        )

        delay(2000)

        // Then: All fields should be parsed correctly
        val notification = database.notificationDao().getById(notificationId)
        assertNotNull(notification)
        assertEquals(testWorkspaceId, notification.workspaceId)
        assertEquals(testSourceApp, notification.sourceApp)
        // Verify message content (after decryption)
    }

    // Helper functions for creating test notifications via backend API

    private suspend fun createTestNotification(workspaceId: String): String {
        // TODO: Implement by calling backend API
        // POST /v1/workspaces/{workspaceId}/notifications
        return "test-notification-id-${System.currentTimeMillis()}"
    }

    private suspend fun createTestNotificationWithDetails(
        workspaceId: String,
        message: String,
        sourceApp: String
    ): String {
        // TODO: Implement by calling backend API with specific data
        return "test-notification-id-${System.currentTimeMillis()}"
    }

    private suspend fun updateTestNotification(
        workspaceId: String,
        notificationId: String,
        updatedMessage: String
    ) {
        // TODO: Implement by calling backend API
        // PATCH /v1/workspaces/{workspaceId}/notifications/{notificationId}
    }

    private suspend fun deleteTestNotification(
        workspaceId: String,
        notificationId: String
    ) {
        // TODO: Implement by calling backend API
        // DELETE /v1/workspaces/{workspaceId}/notifications/{notificationId}
    }
}
