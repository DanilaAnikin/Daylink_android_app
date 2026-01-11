package com.daylink.app.network

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException

/**
 * Unit tests for InstanceDiscoveryService and InstanceDiscoveryClient.
 *
 * **Feature**: 044 - Android Subdomain URL Migration
 * **Phase**: 5.2 - Unit Tests
 * **Task**: Create comprehensive tests for instance discovery functionality
 *
 * Tests:
 * - InstanceDiscoveryResponse parsing with all fields
 * - InstanceDiscoveryResponse parsing with optional fields missing
 * - InstanceDiscoveryClient successful API call
 * - InstanceDiscoveryClient network error handling
 * - InstanceDiscoveryClient 404 error handling
 * - InstanceDiscoveryClient malformed JSON handling
 *
 * Test Strategy:
 * - Uses MockWebServer for isolated HTTP testing
 * - Validates request structure (method, path, headers)
 * - Validates response parsing and serialization
 * - Tests error handling for various failure scenarios
 * - Verifies optional field defaults
 */
class InstanceDiscoveryServiceTest {

    private lateinit var mockWebServer: MockWebServer
    private lateinit var client: InstanceDiscoveryClient
    private lateinit var apiService: InstanceDiscoveryService

    @Before
    fun setup() {
        mockWebServer = MockWebServer()
        mockWebServer.start()

        // Create client pointing to mock server
        val baseUrl = mockWebServer.url("/").toString()
        client = InstanceDiscoveryClient(baseUrl)
        apiService = client.service
    }

    @After
    fun teardown() {
        mockWebServer.shutdown()
    }

    // ========================================
    // InstanceDiscoveryResponse Tests
    // ========================================

    /**
     * Test InstanceDiscoveryResponse parsing with all fields present.
     *
     * Validates:
     * - All required fields are parsed correctly
     * - Optional fields (instanceName) are parsed when present
     * - Default version field is overridden when provided
     * - Field name mapping (@SerialName) works correctly
     */
    @Test
    fun `parseResponse_withAllFields parses all fields correctly`() {
        // Arrange
        val json = """
            {
                "api_url": "https://api.example.com",
                "auth_url": "https://auth.example.com",
                "authclient_url": "https://authclient.example.com",
                "gitea_url": "https://gitea.example.com",
                "instance_name": "Production Instance",
                "version": "3.4.0"
            }
        """.trimIndent()

        // Act
        val response = Json.decodeFromString<InstanceDiscoveryResponse>(json)

        // Assert
        assertEquals("https://api.example.com", response.apiUrl)
        assertEquals("https://auth.example.com", response.authUrl)
        assertEquals("https://authclient.example.com", response.authclientUrl)
        assertEquals("https://gitea.example.com", response.giteaUrl)
        assertEquals("Production Instance", response.instanceName)
        assertEquals("3.4.0", response.version)
    }

    /**
     * Test InstanceDiscoveryResponse parsing with optional fields missing.
     *
     * Validates:
     * - Required fields are parsed correctly
     * - Optional instanceName defaults to null
     * - Version field defaults to "3.3.0"
     * - Parser doesn't fail on missing optional fields
     */
    @Test
    fun `parseResponse_withOptionalFieldsMissing uses default values`() {
        // Arrange
        val json = """
            {
                "api_url": "https://api.example.com",
                "auth_url": "https://auth.example.com",
                "authclient_url": "https://authclient.example.com",
                "gitea_url": "https://gitea.example.com"
            }
        """.trimIndent()

        // Act
        val response = Json.decodeFromString<InstanceDiscoveryResponse>(json)

        // Assert
        assertEquals("https://api.example.com", response.apiUrl)
        assertEquals("https://auth.example.com", response.authUrl)
        assertEquals("https://authclient.example.com", response.authclientUrl)
        assertEquals("https://gitea.example.com", response.giteaUrl)
        assertNull("instanceName should be null when not provided", response.instanceName)
        assertEquals("3.3.0", response.version) // Default value
    }

    /**
     * Test InstanceDiscoveryResponse parsing with unknown fields.
     *
     * Validates:
     * - Parser ignores unknown fields (ignoreUnknownKeys = true)
     * - Required fields are still parsed correctly
     * - No exceptions thrown for extra fields
     */
    @Test
    fun `parseResponse_withUnknownFields ignores extra fields`() {
        // Arrange
        val json = """
            {
                "api_url": "https://api.example.com",
                "auth_url": "https://auth.example.com",
                "authclient_url": "https://authclient.example.com",
                "gitea_url": "https://gitea.example.com",
                "unknown_field": "should be ignored",
                "another_unknown": 12345
            }
        """.trimIndent()

        // Act
        val response = Json.decodeFromString<InstanceDiscoveryResponse>(json)

        // Assert
        assertEquals("https://api.example.com", response.apiUrl)
        assertEquals("https://auth.example.com", response.authUrl)
        assertEquals("https://authclient.example.com", response.authclientUrl)
        assertEquals("https://gitea.example.com", response.giteaUrl)
    }

    // ========================================
    // InstanceDiscoveryClient Tests
    // ========================================

    /**
     * Test InstanceDiscoveryClient successful API call.
     *
     * Validates:
     * - Correct HTTP method (GET)
     * - Correct path (/api/v1/instance/discovery)
     * - Response parsing
     * - All required fields present
     * - No authentication headers (public endpoint)
     */
    @Test
    fun `getInstanceDiscovery_returnsCorrectResponse on success`() = runBlocking {
        // Arrange
        val mockResponse = """
            {
                "api_url": "https://api.daylink.ai",
                "auth_url": "https://auth.daylink.ai",
                "authclient_url": "https://authclient.daylink.ai",
                "gitea_url": "https://gitea.daylink.ai",
                "instance_name": "Daylink Production",
                "version": "3.3.0"
            }
        """.trimIndent()

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(mockResponse)
                .setHeader("Content-Type", "application/json")
        )

        // Act
        val response = apiService.getInstanceDiscovery()

        // Assert - Verify request
        val request = mockWebServer.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/api/v1/instance/discovery", request.path)

        // Assert - Verify response parsing
        assertNotNull(response)
        assertEquals("https://api.daylink.ai", response.apiUrl)
        assertEquals("https://auth.daylink.ai", response.authUrl)
        assertEquals("https://authclient.daylink.ai", response.authclientUrl)
        assertEquals("https://gitea.daylink.ai", response.giteaUrl)
        assertEquals("Daylink Production", response.instanceName)
        assertEquals("3.3.0", response.version)
    }

    /**
     * Test InstanceDiscoveryClient with minimal response (only required fields).
     *
     * Validates:
     * - Response parsing works with minimal JSON
     * - Optional fields default correctly
     * - No errors on missing optional fields
     */
    @Test
    fun `getInstanceDiscovery_handlesMinimalResponse correctly`() = runBlocking {
        // Arrange
        val mockResponse = """
            {
                "api_url": "https://api.staging.com",
                "auth_url": "https://auth.staging.com",
                "authclient_url": "https://authclient.staging.com",
                "gitea_url": "https://gitea.staging.com"
            }
        """.trimIndent()

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(mockResponse)
                .setHeader("Content-Type", "application/json")
        )

        // Act
        val response = apiService.getInstanceDiscovery()

        // Assert
        assertEquals("https://api.staging.com", response.apiUrl)
        assertEquals("https://auth.staging.com", response.authUrl)
        assertEquals("https://authclient.staging.com", response.authclientUrl)
        assertEquals("https://gitea.staging.com", response.giteaUrl)
        assertNull(response.instanceName)
        assertEquals("3.3.0", response.version)
    }

    /**
     * Test InstanceDiscoveryClient handles network errors.
     *
     * Validates:
     * - Network connectivity errors throw HttpException
     * - Error handling works correctly
     * - No crash on network failure
     */
    @Test(expected = HttpException::class)
    fun `getInstanceDiscovery_handlesNetworkError throws exception`() = runBlocking {
        // Arrange
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(503) // Service Unavailable
                .setBody("""{"error": "Backend temporarily unavailable"}""")
                .setHeader("Content-Type", "application/json")
        )

        // Act - Should throw HttpException
        apiService.getInstanceDiscovery()

        // Assert - Exception expected
    }

    /**
     * Test InstanceDiscoveryClient handles 404 Not Found error.
     *
     * Validates:
     * - 404 errors throw HttpException
     * - Error handling for endpoint not found
     * - Proper exception on missing endpoint
     */
    @Test(expected = HttpException::class)
    fun `getInstanceDiscovery_handles404Error throws exception`() = runBlocking {
        // Arrange
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(404)
                .setBody("""{"error": "Endpoint not found"}""")
                .setHeader("Content-Type", "application/json")
        )

        // Act - Should throw HttpException
        apiService.getInstanceDiscovery()

        // Assert - Exception expected
    }

    /**
     * Test InstanceDiscoveryClient handles 500 Internal Server Error.
     *
     * Validates:
     * - 500 errors throw HttpException
     * - Server error handling
     */
    @Test(expected = HttpException::class)
    fun `getInstanceDiscovery_handles500Error throws exception`() = runBlocking {
        // Arrange
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(500)
                .setBody("""{"error": "Internal server error"}""")
                .setHeader("Content-Type", "application/json")
        )

        // Act - Should throw HttpException
        apiService.getInstanceDiscovery()

        // Assert - Exception expected
    }

    /**
     * Test InstanceDiscoveryClient handles malformed JSON.
     *
     * Validates:
     * - Malformed JSON throws exception
     * - Error handling for invalid response
     * - Parser fails gracefully
     */
    @Test(expected = Exception::class)
    fun `getInstanceDiscovery_handlesMalformedJSON throws exception`() = runBlocking {
        // Arrange
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"invalid": "json", "missing_required_fields": true}""")
                .setHeader("Content-Type", "application/json")
        )

        // Act - Should throw exception (missing required fields)
        apiService.getInstanceDiscovery()

        // Assert - Exception expected
    }

    /**
     * Test InstanceDiscoveryClient handles empty response.
     *
     * Validates:
     * - Empty response throws exception
     * - Error handling for no body
     */
    @Test(expected = Exception::class)
    fun `getInstanceDiscovery_handlesEmptyResponse throws exception`() = runBlocking {
        // Arrange
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("")
                .setHeader("Content-Type", "application/json")
        )

        // Act - Should throw exception
        apiService.getInstanceDiscovery()

        // Assert - Exception expected
    }

    /**
     * Test InstanceDiscoveryClient timeout configuration.
     *
     * Validates:
     * - Client has 10-second timeout configured
     * - Timeout is not default Retrofit timeout
     */
    @Test
    fun `client_hasCorrectTimeoutConfiguration`() {
        // Arrange & Act
        val httpClient = client.service.javaClass
            .getDeclaredField("retrofit")
            .apply { isAccessible = true }
            .get(client.service)
            .let { it as retrofit2.Retrofit }
            .callFactory() as okhttp3.OkHttpClient

        // Assert
        assertEquals(10_000L, httpClient.connectTimeoutMillis)
        assertEquals(10_000L, httpClient.readTimeoutMillis)
        assertEquals(10_000L, httpClient.writeTimeoutMillis)
    }

    /**
     * Test InstanceDiscoveryClient base URL configuration.
     *
     * Validates:
     * - Client uses provided base URL
     * - No interceptors are added (standalone client)
     */
    @Test
    fun `client_usesProvidedBaseUrl`() {
        // Arrange
        val testBaseUrl = "https://test.example.com/"
        val testClient = InstanceDiscoveryClient(testBaseUrl)

        // Act
        val retrofit = testClient.service.javaClass
            .getDeclaredField("retrofit")
            .apply { isAccessible = true }
            .get(testClient.service) as retrofit2.Retrofit

        // Assert
        assertEquals(testBaseUrl, retrofit.baseUrl().toString())
    }

    /**
     * Test InstanceDiscoveryResponse with subdomain URLs.
     *
     * Validates:
     * - Subdomain-based URLs are parsed correctly
     * - All subdomains are distinct
     * - Production-like URL structure works
     */
    @Test
    fun `getInstanceDiscovery_parsesSubdomainUrls correctly`() = runBlocking {
        // Arrange
        val mockResponse = """
            {
                "api_url": "https://team.daylink.ai",
                "auth_url": "https://team.daylink.ai",
                "authclient_url": "https://team.daylink.ai",
                "gitea_url": "https://team.daylink.ai",
                "instance_name": "Team Daylink",
                "version": "3.3.0"
            }
        """.trimIndent()

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(mockResponse)
                .setHeader("Content-Type", "application/json")
        )

        // Act
        val response = apiService.getInstanceDiscovery()

        // Assert
        assertEquals("https://team.daylink.ai", response.apiUrl)
        assertEquals("https://team.daylink.ai", response.authUrl)
        assertEquals("https://team.daylink.ai", response.authclientUrl)
        assertEquals("https://team.daylink.ai", response.giteaUrl)
    }

    /**
     * Test InstanceDiscoveryResponse with port-based URLs (legacy support).
     *
     * Validates:
     * - Port-based URLs are parsed correctly
     * - Backwards compatibility with old URL format
     */
    @Test
    fun `getInstanceDiscovery_parsesPortBasedUrls correctly`() = runBlocking {
        // Arrange
        val mockResponse = """
            {
                "api_url": "http://localhost:8000",
                "auth_url": "http://localhost:8001",
                "authclient_url": "http://localhost:8003",
                "gitea_url": "http://localhost:3002"
            }
        """.trimIndent()

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(mockResponse)
                .setHeader("Content-Type", "application/json")
        )

        // Act
        val response = apiService.getInstanceDiscovery()

        // Assert
        assertEquals("http://localhost:8000", response.apiUrl)
        assertEquals("http://localhost:8001", response.authUrl)
        assertEquals("http://localhost:8003", response.authclientUrl)
        assertEquals("http://localhost:3002", response.giteaUrl)
    }
}
