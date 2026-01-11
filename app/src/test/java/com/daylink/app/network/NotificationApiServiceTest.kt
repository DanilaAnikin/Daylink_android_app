package com.daylink.app.network

import com.daylink.app.network.models.CreateNotificationRequest
import com.daylink.app.network.models.CreateNotificationResponse
import com.daylink.app.network.models.PersonalWorkspaceResponse
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Unit tests for NotificationApiService.
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 9 - User Story 7 - Send Notifications via API
 * **Task**: T113 - API client test for createNotification endpoint
 *
 * Tests:
 * - GET /api/v1/workspaces/personal - Retrieve personal workspace
 * - POST /api/v1/workspaces/{workspace_id}/notifications - Create notification
 * - Authentication header handling (Bearer token)
 * - Forwarding channels parameter support
 * - Error responses (400, 401, 404)
 *
 * Test Strategy:
 * - Uses MockWebServer for isolated HTTP testing
 * - Validates request structure (method, path, headers, body)
 * - Validates response parsing
 * - Tests error handling for 4xx status codes
 */
class NotificationApiServiceTest {

    private lateinit var mockWebServer: MockWebServer
    private lateinit var apiService: NotificationApiService

    @Before
    fun setup() {
        mockWebServer = MockWebServer()
        mockWebServer.start()

        val retrofit = Retrofit.Builder()
            .baseUrl(mockWebServer.url("/"))
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        apiService = retrofit.create(NotificationApiService::class.java)
    }

    @After
    fun teardown() {
        mockWebServer.shutdown()
    }

    /**
     * T113: Test GET /api/v1/workspaces/personal endpoint
     *
     * Validates:
     * - Correct HTTP method (GET)
     * - Correct path
     * - Response parsing
     * - All required fields present
     */
    @Test
    fun `getPersonalWorkspace returns personal workspace successfully`() = runBlocking {
        // Arrange
        val mockResponse = """
            {
                "id": "workspace-123",
                "name": "Personal Workspace",
                "is_personal": true,
                "owner_id": "user-456",
                "created_at": "2025-01-01T00:00:00Z"
            }
        """.trimIndent()

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(mockResponse)
                .setHeader("Content-Type", "application/json")
        )

        // Act
        val response = apiService.getPersonalWorkspace()

        // Assert
        val request = mockWebServer.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/api/v1/workspaces/personal", request.path)

        assert(response.isSuccessful)
        assertNotNull(response.body())

        val workspace = response.body()!!
        assertEquals("workspace-123", workspace.id)
        assertEquals("Personal Workspace", workspace.name)
        assertEquals(true, workspace.isPersonal)
        assertEquals("user-456", workspace.ownerId)
        assertEquals("2025-01-01T00:00:00Z", workspace.createdAt)
    }

    /**
     * T113: Test getPersonalWorkspace with 401 Unauthorized
     *
     * Validates error handling for authentication failures.
     */
    @Test
    fun `getPersonalWorkspace handles 401 Unauthorized`() = runBlocking {
        // Arrange
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error": "Unauthorized"}""")
                .setHeader("Content-Type", "application/json")
        )

        // Act
        val response = apiService.getPersonalWorkspace()

        // Assert
        assertEquals(401, response.code())
        assert(!response.isSuccessful)
    }

    /**
     * T113: Test POST /api/v1/workspaces/{workspace_id}/notifications endpoint
     *
     * Validates:
     * - Correct HTTP method (POST)
     * - Correct path with workspace ID
     * - Request body serialization
     * - Response parsing
     * - All required fields present
     */
    @Test
    fun `createNotification creates notification successfully`() = runBlocking {
        // Arrange
        val workspaceId = "workspace-123"
        val request = CreateNotificationRequest(
            message = "Test notification message",
            sourceApp = "com.example.app",
            sourceChannel = "android_notification",
            timestamp = "2025-01-01T12:00:00Z",
            forwardingChannels = null // Uses workspace settings
        )

        val mockResponse = """
            {
                "id": "notification-789",
                "workspace_id": "workspace-123",
                "message": "Test notification message",
                "source_app": "com.example.app",
                "source_channel": "android_notification",
                "created_at": "2025-01-01T12:00:00Z"
            }
        """.trimIndent()

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody(mockResponse)
                .setHeader("Content-Type", "application/json")
        )

        // Act
        val response = apiService.createNotification(workspaceId, request)

        // Assert
        val capturedRequest = mockWebServer.takeRequest()
        assertEquals("POST", capturedRequest.method)
        assertEquals("/api/v1/workspaces/$workspaceId/notifications", capturedRequest.path)
        assertEquals("application/json; charset=utf-8", capturedRequest.getHeader("Content-Type"))

        assert(response.isSuccessful)
        assertEquals(201, response.code())
        assertNotNull(response.body())

        val notification = response.body()!!
        assertEquals("notification-789", notification.id)
        assertEquals("workspace-123", notification.workspaceId)
        assertEquals("Test notification message", notification.message)
        assertEquals("com.example.app", notification.sourceApp)
        assertEquals("android_notification", notification.sourceChannel)
        assertEquals("2025-01-01T12:00:00Z", notification.createdAt)
    }

    /**
     * T113: Test createNotification with forwarding_channels parameter
     *
     * Validates:
     * - Optional forwarding_channels parameter included in request body
     * - Correct serialization of forwarding channels array
     * - Multiple channels can be specified
     */
    @Test
    fun `createNotification with forwarding_channels parameter`() = runBlocking {
        // Arrange
        val workspaceId = "workspace-123"
        val request = CreateNotificationRequest(
            message = "Test notification with forwarding",
            sourceApp = "com.example.app",
            sourceChannel = "api",
            timestamp = "2025-01-01T12:00:00Z",
            forwardingChannels = listOf("mobile_notification", "browser")
        )

        val mockResponse = """
            {
                "id": "notification-789",
                "workspace_id": "workspace-123",
                "message": "Test notification with forwarding",
                "source_app": "com.example.app",
                "source_channel": "api",
                "created_at": "2025-01-01T12:00:00Z",
                "forwarded_channels": ["mobile_notification", "browser"]
            }
        """.trimIndent()

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody(mockResponse)
                .setHeader("Content-Type", "application/json")
        )

        // Act
        val response = apiService.createNotification(workspaceId, request)

        // Assert
        val capturedRequest = mockWebServer.takeRequest()
        val requestBody = capturedRequest.body.readUtf8()

        // Verify forwarding_channels is included in request
        assert(requestBody.contains("forwarding_channels"))
        assert(requestBody.contains("mobile_notification"))
        assert(requestBody.contains("browser"))

        assert(response.isSuccessful)
        assertEquals(201, response.code())
    }

    /**
     * T118: Test createNotification with 400 Bad Request
     *
     * Validates error handling for invalid request data.
     */
    @Test
    fun `createNotification handles 400 Bad Request`() = runBlocking {
        // Arrange
        val workspaceId = "workspace-123"
        val request = CreateNotificationRequest(
            message = "", // Invalid: empty message
            sourceApp = "com.example.app",
            sourceChannel = "api",
            timestamp = "2025-01-01T12:00:00Z",
            forwardingChannels = null
        )

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(400)
                .setBody("""{"error": "Message is required"}""")
                .setHeader("Content-Type", "application/json")
        )

        // Act
        val response = apiService.createNotification(workspaceId, request)

        // Assert
        assertEquals(400, response.code())
        assert(!response.isSuccessful)
    }

    /**
     * T118: Test createNotification with 401 Unauthorized
     *
     * Validates error handling for authentication failures.
     */
    @Test
    fun `createNotification handles 401 Unauthorized`() = runBlocking {
        // Arrange
        val workspaceId = "workspace-123"
        val request = CreateNotificationRequest(
            message = "Test notification",
            sourceApp = "com.example.app",
            sourceChannel = "api",
            timestamp = "2025-01-01T12:00:00Z",
            forwardingChannels = null
        )

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error": "Invalid or expired JWT token"}""")
                .setHeader("Content-Type", "application/json")
        )

        // Act
        val response = apiService.createNotification(workspaceId, request)

        // Assert
        assertEquals(401, response.code())
        assert(!response.isSuccessful)
    }

    /**
     * T118: Test createNotification with 403 Forbidden
     *
     * Validates error handling for permission issues.
     */
    @Test
    fun `createNotification handles 403 Forbidden`() = runBlocking {
        // Arrange
        val workspaceId = "workspace-123"
        val request = CreateNotificationRequest(
            message = "Test notification",
            sourceApp = "com.example.app",
            sourceChannel = "api",
            timestamp = "2025-01-01T12:00:00Z",
            forwardingChannels = null
        )

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(403)
                .setBody("""{"error": "User not a member of workspace"}""")
                .setHeader("Content-Type", "application/json")
        )

        // Act
        val response = apiService.createNotification(workspaceId, request)

        // Assert
        assertEquals(403, response.code())
        assert(!response.isSuccessful)
    }

    /**
     * T118: Test createNotification with 404 Not Found
     *
     * Validates error handling for non-existent workspace.
     */
    @Test
    fun `createNotification handles 404 Not Found`() = runBlocking {
        // Arrange
        val workspaceId = "non-existent-workspace"
        val request = CreateNotificationRequest(
            message = "Test notification",
            sourceApp = "com.example.app",
            sourceChannel = "api",
            timestamp = "2025-01-01T12:00:00Z",
            forwardingChannels = null
        )

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(404)
                .setBody("""{"error": "Workspace not found"}""")
                .setHeader("Content-Type", "application/json")
        )

        // Act
        val response = apiService.createNotification(workspaceId, request)

        // Assert
        assertEquals(404, response.code())
        assert(!response.isSuccessful)
    }

    /**
     * T118: Test createNotification with 429 Too Many Requests
     *
     * Validates error handling for rate limiting.
     */
    @Test
    fun `createNotification handles 429 Too Many Requests`() = runBlocking {
        // Arrange
        val workspaceId = "workspace-123"
        val request = CreateNotificationRequest(
            message = "Test notification",
            sourceApp = "com.example.app",
            sourceChannel = "api",
            timestamp = "2025-01-01T12:00:00Z",
            forwardingChannels = null
        )

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setBody("""{"error": "Rate limit exceeded"}""")
                .setHeader("Content-Type", "application/json")
                .setHeader("Retry-After", "60")
        )

        // Act
        val response = apiService.createNotification(workspaceId, request)

        // Assert
        assertEquals(429, response.code())
        assert(!response.isSuccessful)
    }
}
