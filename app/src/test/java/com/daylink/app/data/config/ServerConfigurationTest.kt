package com.daylink.app.data.config

import com.daylink.app.data.config.ServerConfiguration.InstanceDiscoveryResponse
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for ServerConfiguration data class
 *
 * Tests the new instance discovery functions added in Phase 5.1 of the
 * Android app migration from port-based to subdomain-based URLs.
 *
 * Test Coverage:
 * - normalizeInstanceUrl() - URL normalization and validation
 * - fromInstanceDiscovery() - ServerConfiguration creation from discovery response
 *
 * Related: Phase 5.1 - Android Instance Discovery
 */
class ServerConfigurationTest {

    // ========================================
    // normalizeInstanceUrl() Tests
    // ========================================

    @Test
    fun `normalizeInstanceUrl - prepends https when missing`() {
        // Given: URL without protocol
        val input = "team.daylink.ai"

        // When: Normalize URL
        val result = ServerConfiguration.normalizeInstanceUrl(input)

        // Then: Should prepend https://
        assertEquals("https://team.daylink.ai", result)
    }

    @Test
    fun `normalizeInstanceUrl - preserves https when present`() {
        // Given: URL with https protocol
        val input = "https://team.daylink.ai"

        // When: Normalize URL
        val result = ServerConfiguration.normalizeInstanceUrl(input)

        // Then: Should preserve https://
        assertEquals("https://team.daylink.ai", result)
    }

    @Test
    fun `normalizeInstanceUrl - preserves http when present`() {
        // Given: URL with http protocol
        val input = "http://team.daylink.ai"

        // When: Normalize URL
        val result = ServerConfiguration.normalizeInstanceUrl(input)

        // Then: Should preserve http://
        assertEquals("http://team.daylink.ai", result)
    }

    @Test
    fun `normalizeInstanceUrl - removes trailing slash`() {
        // Given: URL with trailing slash
        val input = "team.daylink.ai/"

        // When: Normalize URL
        val result = ServerConfiguration.normalizeInstanceUrl(input)

        // Then: Should remove trailing slash and prepend https://
        assertEquals("https://team.daylink.ai", result)
    }

    @Test
    fun `normalizeInstanceUrl - removes multiple trailing slashes`() {
        // Given: URL with multiple trailing slashes
        val input = "team.daylink.ai///"

        // When: Normalize URL
        val result = ServerConfiguration.normalizeInstanceUrl(input)

        // Then: Should remove all trailing slashes and prepend https://
        assertEquals("https://team.daylink.ai", result)
    }

    @Test
    fun `normalizeInstanceUrl - trims whitespace`() {
        // Given: URL with leading and trailing whitespace
        val input = "  team.daylink.ai  "

        // When: Normalize URL
        val result = ServerConfiguration.normalizeInstanceUrl(input)

        // Then: Should trim whitespace and prepend https://
        assertEquals("https://team.daylink.ai", result)
    }

    @Test
    fun `normalizeInstanceUrl - trims whitespace and removes trailing slash`() {
        // Given: URL with whitespace and trailing slash
        val input = "  team.daylink.ai/  "

        // When: Normalize URL
        val result = ServerConfiguration.normalizeInstanceUrl(input)

        // Then: Should trim whitespace, remove trailing slash, and prepend https://
        assertEquals("https://team.daylink.ai", result)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `normalizeInstanceUrl - throws for empty string`() {
        // Given: Empty string
        val input = ""

        // When/Then: Should throw IllegalArgumentException
        ServerConfiguration.normalizeInstanceUrl(input)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `normalizeInstanceUrl - throws for whitespace only`() {
        // Given: Whitespace-only string
        val input = "   "

        // When/Then: Should throw IllegalArgumentException
        ServerConfiguration.normalizeInstanceUrl(input)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `normalizeInstanceUrl - throws for invalid domain without TLD`() {
        // Given: Domain without TLD
        val input = "invalid-domain"

        // When/Then: Should throw IllegalArgumentException
        ServerConfiguration.normalizeInstanceUrl(input)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `normalizeInstanceUrl - throws for localhost`() {
        // Given: localhost URL
        val input = "localhost"

        // When/Then: Should throw IllegalArgumentException
        ServerConfiguration.normalizeInstanceUrl(input)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `normalizeInstanceUrl - throws for localhost with protocol`() {
        // Given: localhost URL with protocol
        val input = "https://localhost"

        // When/Then: Should throw IllegalArgumentException
        ServerConfiguration.normalizeInstanceUrl(input)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `normalizeInstanceUrl - throws for IP address`() {
        // Given: IP address
        val input = "185.120.71.223"

        // When/Then: Should throw IllegalArgumentException
        ServerConfiguration.normalizeInstanceUrl(input)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `normalizeInstanceUrl - throws for IP address with protocol`() {
        // Given: IP address with protocol
        val input = "https://185.120.71.223"

        // When/Then: Should throw IllegalArgumentException
        ServerConfiguration.normalizeInstanceUrl(input)
    }

    @Test
    fun `normalizeInstanceUrl - handles subdomain correctly`() {
        // Given: URL with subdomain
        val input = "staging.team.daylink.ai"

        // When: Normalize URL
        val result = ServerConfiguration.normalizeInstanceUrl(input)

        // Then: Should preserve subdomain and prepend https://
        assertEquals("https://staging.team.daylink.ai", result)
    }

    @Test
    fun `normalizeInstanceUrl - handles multiple subdomains correctly`() {
        // Given: URL with multiple subdomains
        val input = "api.v2.staging.team.daylink.ai"

        // When: Normalize URL
        val result = ServerConfiguration.normalizeInstanceUrl(input)

        // Then: Should preserve all subdomains and prepend https://
        assertEquals("https://api.v2.staging.team.daylink.ai", result)
    }

    @Test
    fun `normalizeInstanceUrl - handles https with trailing slash`() {
        // Given: URL with https and trailing slash
        val input = "https://team.daylink.ai/"

        // When: Normalize URL
        val result = ServerConfiguration.normalizeInstanceUrl(input)

        // Then: Should remove trailing slash
        assertEquals("https://team.daylink.ai", result)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `normalizeInstanceUrl - throws for malformed URL`() {
        // Given: Malformed URL
        val input = "https://not a valid url"

        // When/Then: Should throw IllegalArgumentException
        ServerConfiguration.normalizeInstanceUrl(input)
    }

    // ========================================
    // fromInstanceDiscovery() Tests
    // ========================================

    @Test
    fun `fromInstanceDiscovery - creates config with discovered URLs`() {
        // Given: Instance URL and discovery response
        val instanceUrl = "https://team.daylink.ai"
        val discoveryResponse = InstanceDiscoveryResponse(
            backendUrl = "https://api.team.daylink.ai",
            frontendUrl = "https://team.daylink.ai",
            authUrl = "https://auth.team.daylink.ai",
            authclientUrl = "https://authclient.team.daylink.ai",
            giteaUrl = "https://gitea.team.daylink.ai"
        )

        // When: Create configuration from discovery
        val config = ServerConfiguration.fromInstanceDiscovery(instanceUrl, discoveryResponse)

        // Then: All URLs should be set correctly
        assertEquals("https://api.team.daylink.ai", config.backendUrl)
        assertEquals("https://team.daylink.ai", config.frontendUrl)
        assertEquals("https://auth.team.daylink.ai", config.authUrl)
        assertEquals("https://authclient.team.daylink.ai", config.authclientUrl)
        assertEquals("https://gitea.team.daylink.ai", config.giteaUrl)
    }

    @Test
    fun `fromInstanceDiscovery - sets usesInstanceDiscovery to true`() {
        // Given: Instance URL and discovery response
        val instanceUrl = "https://team.daylink.ai"
        val discoveryResponse = InstanceDiscoveryResponse(
            backendUrl = "https://api.team.daylink.ai",
            frontendUrl = "https://team.daylink.ai",
            authUrl = "https://auth.team.daylink.ai",
            authclientUrl = "https://authclient.team.daylink.ai",
            giteaUrl = "https://gitea.team.daylink.ai"
        )

        // When: Create configuration from discovery
        val config = ServerConfiguration.fromInstanceDiscovery(instanceUrl, discoveryResponse)

        // Then: usesInstanceDiscovery should be true
        assertTrue(config.usesInstanceDiscovery)
    }

    @Test
    fun `fromInstanceDiscovery - sets protocol to HTTPS`() {
        // Given: Instance URL and discovery response
        val instanceUrl = "https://team.daylink.ai"
        val discoveryResponse = InstanceDiscoveryResponse(
            backendUrl = "https://api.team.daylink.ai",
            frontendUrl = "https://team.daylink.ai",
            authUrl = "https://auth.team.daylink.ai",
            authclientUrl = "https://authclient.team.daylink.ai",
            giteaUrl = "https://gitea.team.daylink.ai"
        )

        // When: Create configuration from discovery
        val config = ServerConfiguration.fromInstanceDiscovery(instanceUrl, discoveryResponse)

        // Then: Protocol should be HTTPS
        assertEquals(ServerConfiguration.Protocol.HTTPS, config.protocol)
    }

    @Test
    fun `fromInstanceDiscovery - sets lastValidated timestamp`() {
        // Given: Instance URL and discovery response
        val instanceUrl = "https://team.daylink.ai"
        val discoveryResponse = InstanceDiscoveryResponse(
            backendUrl = "https://api.team.daylink.ai",
            frontendUrl = "https://team.daylink.ai",
            authUrl = "https://auth.team.daylink.ai",
            authclientUrl = "https://authclient.team.daylink.ai",
            giteaUrl = "https://gitea.team.daylink.ai"
        )

        // When: Create configuration from discovery
        val beforeTimestamp = System.currentTimeMillis()
        val config = ServerConfiguration.fromInstanceDiscovery(instanceUrl, discoveryResponse)
        val afterTimestamp = System.currentTimeMillis()

        // Then: lastValidated should be set to current timestamp
        assertNotNull(config.lastValidated)
        assertTrue(config.lastValidated!! >= beforeTimestamp)
        assertTrue(config.lastValidated!! <= afterTimestamp)
    }

    @Test
    fun `fromInstanceDiscovery - sets instanceUrl correctly`() {
        // Given: Instance URL and discovery response
        val instanceUrl = "https://team.daylink.ai"
        val discoveryResponse = InstanceDiscoveryResponse(
            backendUrl = "https://api.team.daylink.ai",
            frontendUrl = "https://team.daylink.ai",
            authUrl = "https://auth.team.daylink.ai",
            authclientUrl = "https://authclient.team.daylink.ai",
            giteaUrl = "https://gitea.team.daylink.ai"
        )

        // When: Create configuration from discovery
        val config = ServerConfiguration.fromInstanceDiscovery(instanceUrl, discoveryResponse)

        // Then: instanceUrl should match input
        assertEquals(instanceUrl, config.instanceUrl)
    }

    @Test
    fun `fromInstanceDiscovery - sets serverIp to empty string`() {
        // Given: Instance URL and discovery response
        val instanceUrl = "https://team.daylink.ai"
        val discoveryResponse = InstanceDiscoveryResponse(
            backendUrl = "https://api.team.daylink.ai",
            frontendUrl = "https://team.daylink.ai",
            authUrl = "https://auth.team.daylink.ai",
            authclientUrl = "https://authclient.team.daylink.ai",
            giteaUrl = "https://gitea.team.daylink.ai"
        )

        // When: Create configuration from discovery
        val config = ServerConfiguration.fromInstanceDiscovery(instanceUrl, discoveryResponse)

        // Then: serverIp should be empty (legacy field not used for new configs)
        assertEquals("", config.serverIp)
    }

    @Test
    fun `fromInstanceDiscovery - handles staging environment`() {
        // Given: Staging instance URL and discovery response
        val instanceUrl = "https://staging.daylink.ai"
        val discoveryResponse = InstanceDiscoveryResponse(
            backendUrl = "https://api.staging.daylink.ai",
            frontendUrl = "https://staging.daylink.ai",
            authUrl = "https://auth.staging.daylink.ai",
            authclientUrl = "https://authclient.staging.daylink.ai",
            giteaUrl = "https://gitea.staging.daylink.ai"
        )

        // When: Create configuration from discovery
        val config = ServerConfiguration.fromInstanceDiscovery(instanceUrl, discoveryResponse)

        // Then: All staging URLs should be set correctly
        assertEquals("https://api.staging.daylink.ai", config.backendUrl)
        assertEquals("https://staging.daylink.ai", config.frontendUrl)
        assertEquals("https://auth.staging.daylink.ai", config.authUrl)
        assertEquals("https://authclient.staging.daylink.ai", config.authclientUrl)
        assertEquals("https://gitea.staging.daylink.ai", config.giteaUrl)
        assertTrue(config.usesInstanceDiscovery)
        assertEquals(ServerConfiguration.Protocol.HTTPS, config.protocol)
    }

    @Test
    fun `fromInstanceDiscovery - preserves instanceUrl format`() {
        // Given: Instance URL without trailing slash
        val instanceUrl = "https://team.daylink.ai"
        val discoveryResponse = InstanceDiscoveryResponse(
            backendUrl = "https://api.team.daylink.ai",
            frontendUrl = "https://team.daylink.ai",
            authUrl = "https://auth.team.daylink.ai",
            authclientUrl = "https://authclient.team.daylink.ai",
            giteaUrl = "https://gitea.team.daylink.ai"
        )

        // When: Create configuration from discovery
        val config = ServerConfiguration.fromInstanceDiscovery(instanceUrl, discoveryResponse)

        // Then: instanceUrl should preserve format (no trailing slash added)
        assertEquals("https://team.daylink.ai", config.instanceUrl)
        assertFalse(config.instanceUrl!!.endsWith("/"))
    }

    // ========================================
    // Integration Tests
    // ========================================

    @Test
    fun `normalizeInstanceUrl and fromInstanceDiscovery - integration test`() {
        // Given: User-entered URL with whitespace and trailing slash
        val userInput = "  team.daylink.ai/  "

        // When: Normalize URL and create config from discovery
        val normalizedUrl = ServerConfiguration.normalizeInstanceUrl(userInput)
        val discoveryResponse = InstanceDiscoveryResponse(
            backendUrl = "https://api.team.daylink.ai",
            frontendUrl = "https://team.daylink.ai",
            authUrl = "https://auth.team.daylink.ai",
            authclientUrl = "https://authclient.team.daylink.ai",
            giteaUrl = "https://gitea.team.daylink.ai"
        )
        val config = ServerConfiguration.fromInstanceDiscovery(normalizedUrl, discoveryResponse)

        // Then: Config should have normalized URL and all discovered URLs
        assertEquals("https://team.daylink.ai", config.instanceUrl)
        assertEquals("https://api.team.daylink.ai", config.backendUrl)
        assertEquals("https://team.daylink.ai", config.frontendUrl)
        assertEquals("https://auth.team.daylink.ai", config.authUrl)
        assertEquals("https://authclient.team.daylink.ai", config.authclientUrl)
        assertEquals("https://gitea.team.daylink.ai", config.giteaUrl)
        assertTrue(config.usesInstanceDiscovery)
        assertEquals(ServerConfiguration.Protocol.HTTPS, config.protocol)
        assertNotNull(config.lastValidated)
    }

    @Test
    fun `InstanceDiscoveryResponse - data class properties are accessible`() {
        // Given: Discovery response
        val response = InstanceDiscoveryResponse(
            backendUrl = "https://api.team.daylink.ai",
            frontendUrl = "https://team.daylink.ai",
            authUrl = "https://auth.team.daylink.ai",
            authclientUrl = "https://authclient.team.daylink.ai",
            giteaUrl = "https://gitea.team.daylink.ai"
        )

        // Then: All properties should be accessible
        assertNotNull(response.backendUrl)
        assertNotNull(response.frontendUrl)
        assertNotNull(response.authUrl)
        assertNotNull(response.authclientUrl)
        assertNotNull(response.giteaUrl)
    }

    @Test
    fun `ServerConfiguration - new instance discovery config vs legacy config`() {
        // Given: New instance discovery config
        val discoveryConfig = ServerConfiguration.fromInstanceDiscovery(
            "https://team.daylink.ai",
            InstanceDiscoveryResponse(
                backendUrl = "https://api.team.daylink.ai",
                frontendUrl = "https://team.daylink.ai",
                authUrl = "https://auth.team.daylink.ai",
                authclientUrl = "https://authclient.team.daylink.ai",
                giteaUrl = "https://gitea.team.daylink.ai"
            )
        )

        // And: Legacy port-based config
        val legacyConfig = ServerConfiguration(
            serverIp = "185.120.71.223",
            backendUrl = "http://185.120.71.223:8000/",
            frontendUrl = "http://185.120.71.223:3000",
            protocol = ServerConfiguration.Protocol.HTTP,
            usesInstanceDiscovery = false
        )

        // Then: Configs should have different characteristics
        // New config uses instance discovery
        assertTrue(discoveryConfig.usesInstanceDiscovery)
        assertNotNull(discoveryConfig.instanceUrl)
        assertNotNull(discoveryConfig.authUrl)
        assertNotNull(discoveryConfig.authclientUrl)
        assertNotNull(discoveryConfig.giteaUrl)
        assertEquals(ServerConfiguration.Protocol.HTTPS, discoveryConfig.protocol)

        // Legacy config does not use instance discovery
        assertFalse(legacyConfig.usesInstanceDiscovery)
        assertNull(legacyConfig.instanceUrl)
        assertNull(legacyConfig.authUrl)
        assertNull(legacyConfig.authclientUrl)
        assertNull(legacyConfig.giteaUrl)
        assertEquals(ServerConfiguration.Protocol.HTTP, legacyConfig.protocol)
    }
}
