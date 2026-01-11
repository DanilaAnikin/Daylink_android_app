// utils/NotificationFilterEngineTest.kt
package com.daylink.app.utils

import com.daylink.app.domain.models.FilteringRules
import com.daylink.app.domain.models.FilteringStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for NotificationFilterEngine
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 5 - User Story 3 - Configure Notification Filtering Rules (T061)
 *
 * **Test Coverage**:
 * - Whitelist/blacklist precedence logic
 * - Text pattern matching (case-insensitive substring)
 * - App package name filtering
 * - Default pass behavior when no rules match
 * - Filtering disabled behavior
 *
 * **Test-First Development**: This test MUST FAIL initially, then PASS after implementation
 */
class NotificationFilterEngineTest {

    private lateinit var filterEngine: NotificationFilterEngine
    private val testWorkspaceId = "workspace-123"

    @Before
    fun setup() {
        filterEngine = NotificationFilterEngine()
    }

    // ============================================================
    // Test: Filtering Disabled
    // ============================================================

    @Test
    fun `applyFilteringRules returns PASSED when filtering disabled`() {
        // Given: Filtering disabled with rules configured
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = false,
            appBlacklist = listOf("com.facebook.katana"),
            textBlacklist = listOf("promotional"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification
        val result = filterEngine.applyFilteringRules(
            message = "promotional content from Facebook",
            sourceApp = "com.facebook.katana",
            rules = rules
        )

        // Then: Should pass (filtering disabled)
        assertEquals(FilteringStatus.PASSED, result.status)
        assertNull(result.reason)
        assertFalse(result.isFiltered)
    }

    // ============================================================
    // Test: Text Whitelist Precedence (Highest Priority)
    // ============================================================

    @Test
    fun `applyFilteringRules returns FILTERED_WHITELIST when text whitelist matches`() {
        // Given: Rules with text whitelist
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            textWhitelist = listOf("urgent", "password reset"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification with "urgent" text
        val result = filterEngine.applyFilteringRules(
            message = "URGENT: Server is down",
            sourceApp = "com.slack",
            rules = rules
        )

        // Then: Should be whitelisted
        assertEquals(FilteringStatus.FILTERED_WHITELIST, result.status)
        assertTrue(result.reason!!.contains("urgent"))
        assertFalse(result.isFiltered)
        assertTrue(result.isWhitelisted)
    }

    @Test
    fun `applyFilteringRules text whitelist overrides app blacklist`() {
        // Given: Rules with text whitelist AND app blacklist
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            textWhitelist = listOf("urgent"),
            appBlacklist = listOf("com.facebook.katana"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification from blacklisted app BUT with whitelisted text
        val result = filterEngine.applyFilteringRules(
            message = "urgent notification",
            sourceApp = "com.facebook.katana",
            rules = rules
        )

        // Then: Text whitelist should override app blacklist
        assertEquals(FilteringStatus.FILTERED_WHITELIST, result.status)
        assertFalse(result.isFiltered)
    }

    @Test
    fun `applyFilteringRules text whitelist overrides text blacklist`() {
        // Given: Rules with both text whitelist and blacklist
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            textWhitelist = listOf("urgent"),
            textBlacklist = listOf("promotional"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification with both whitelisted and blacklisted text
        val result = filterEngine.applyFilteringRules(
            message = "urgent promotional offer",
            sourceApp = "com.example.app",
            rules = rules
        )

        // Then: Text whitelist should override text blacklist
        assertEquals(FilteringStatus.FILTERED_WHITELIST, result.status)
        assertFalse(result.isFiltered)
    }

    @Test
    fun `applyFilteringRules text pattern matching is case insensitive`() {
        // Given: Rules with lowercase text whitelist
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            textWhitelist = listOf("urgent"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification with uppercase text
        val result = filterEngine.applyFilteringRules(
            message = "URGENT MESSAGE FROM SERVER",
            sourceApp = "com.slack",
            rules = rules
        )

        // Then: Should match case-insensitively
        assertEquals(FilteringStatus.FILTERED_WHITELIST, result.status)
        assertFalse(result.isFiltered)
    }

    @Test
    fun `applyFilteringRules text pattern is substring match not exact match`() {
        // Given: Rules with text whitelist pattern
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            textWhitelist = listOf("password reset"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification containing pattern as substring
        val result = filterEngine.applyFilteringRules(
            message = "Your password reset link expires in 10 minutes",
            sourceApp = "com.example.app",
            rules = rules
        )

        // Then: Should match as substring
        assertEquals(FilteringStatus.FILTERED_WHITELIST, result.status)
        assertFalse(result.isFiltered)
    }

    // ============================================================
    // Test: Text Blacklist
    // ============================================================

    @Test
    fun `applyFilteringRules returns FILTERED_BLACKLIST when text blacklist matches`() {
        // Given: Rules with text blacklist
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            textBlacklist = listOf("promotional", "sale"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification with "promotional" text
        val result = filterEngine.applyFilteringRules(
            message = "promotional offer just for you",
            sourceApp = "com.example.app",
            rules = rules
        )

        // Then: Should be filtered
        assertEquals(FilteringStatus.FILTERED_BLACKLIST, result.status)
        assertTrue(result.reason!!.contains("promotional"))
        assertTrue(result.isFiltered)
        assertFalse(result.isWhitelisted)
    }

    @Test
    fun `applyFilteringRules text blacklist case insensitive`() {
        // Given: Rules with lowercase text blacklist
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            textBlacklist = listOf("sale"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification with uppercase text
        val result = filterEngine.applyFilteringRules(
            message = "SALE NOW ON",
            sourceApp = "com.example.app",
            rules = rules
        )

        // Then: Should match case-insensitively
        assertEquals(FilteringStatus.FILTERED_BLACKLIST, result.status)
        assertTrue(result.isFiltered)
    }

    // ============================================================
    // Test: App Whitelist
    // ============================================================

    @Test
    fun `applyFilteringRules returns FILTERED_WHITELIST when app in whitelist`() {
        // Given: Rules with app whitelist
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            appWhitelist = listOf("com.whatsapp", "com.slack"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification from whitelisted app
        val result = filterEngine.applyFilteringRules(
            message = "New message from colleague",
            sourceApp = "com.whatsapp",
            rules = rules
        )

        // Then: Should be whitelisted
        assertEquals(FilteringStatus.FILTERED_WHITELIST, result.status)
        assertTrue(result.reason!!.contains("whitelisted", ignoreCase = true))
        assertFalse(result.isFiltered)
        assertTrue(result.isWhitelisted)
    }

    @Test
    fun `applyFilteringRules app whitelist overrides text blacklist`() {
        // Given: Rules with app whitelist and text blacklist
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            appWhitelist = listOf("com.whatsapp"),
            textBlacklist = listOf("promotional"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification from whitelisted app with blacklisted text
        val result = filterEngine.applyFilteringRules(
            message = "promotional message",
            sourceApp = "com.whatsapp",
            rules = rules
        )

        // Then: App whitelist should NOT override text blacklist (text has higher precedence)
        // According to spec: Text whitelist > Text blacklist > App whitelist > App blacklist
        assertEquals(FilteringStatus.FILTERED_BLACKLIST, result.status)
        assertTrue(result.isFiltered)
    }

    // ============================================================
    // Test: App Blacklist
    // ============================================================

    @Test
    fun `applyFilteringRules returns FILTERED_BLACKLIST when app in blacklist`() {
        // Given: Rules with app blacklist
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            appBlacklist = listOf("com.facebook.katana", "com.twitter.android"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification from blacklisted app
        val result = filterEngine.applyFilteringRules(
            message = "Someone liked your post",
            sourceApp = "com.facebook.katana",
            rules = rules
        )

        // Then: Should be filtered
        assertEquals(FilteringStatus.FILTERED_BLACKLIST, result.status)
        assertTrue(result.reason!!.contains("blacklisted", ignoreCase = true))
        assertTrue(result.isFiltered)
    }

    @Test
    fun `applyFilteringRules app whitelist overrides app blacklist`() {
        // Given: Rules with both app whitelist and blacklist (same app)
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            appWhitelist = listOf("com.example.app"),
            appBlacklist = listOf("com.example.app"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification from app in both lists
        val result = filterEngine.applyFilteringRules(
            message = "test message",
            sourceApp = "com.example.app",
            rules = rules
        )

        // Then: Whitelist should take precedence
        assertEquals(FilteringStatus.FILTERED_WHITELIST, result.status)
        assertFalse(result.isFiltered)
    }

    // ============================================================
    // Test: Default Pass Behavior
    // ============================================================

    @Test
    fun `applyFilteringRules returns PASSED when no rules match`() {
        // Given: Rules with no matching patterns
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            appBlacklist = listOf("com.facebook.katana"),
            textBlacklist = listOf("promotional"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification that doesn't match any rule
        val result = filterEngine.applyFilteringRules(
            message = "Normal message from colleague",
            sourceApp = "com.slack",
            rules = rules
        )

        // Then: Should pass by default
        assertEquals(FilteringStatus.PASSED, result.status)
        assertNull(result.reason)
        assertFalse(result.isFiltered)
    }

    @Test
    fun `applyFilteringRules returns PASSED when source app is null and no text rules match`() {
        // Given: Rules with app filtering only
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            appBlacklist = listOf("com.facebook.katana"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification with null source app
        val result = filterEngine.applyFilteringRules(
            message = "Message from unknown source",
            sourceApp = null,
            rules = rules
        )

        // Then: Should pass (app rules don't apply)
        assertEquals(FilteringStatus.PASSED, result.status)
        assertNull(result.reason)
        assertFalse(result.isFiltered)
    }

    @Test
    fun `applyFilteringRules returns PASSED when all rule lists are empty`() {
        // Given: Rules with filtering enabled but no configured rules
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification
        val result = filterEngine.applyFilteringRules(
            message = "Any message",
            sourceApp = "com.example.app",
            rules = rules
        )

        // Then: Should pass (no rules to evaluate)
        assertEquals(FilteringStatus.PASSED, result.status)
        assertNull(result.reason)
        assertFalse(result.isFiltered)
    }

    // ============================================================
    // Test: Multiple Patterns
    // ============================================================

    @Test
    fun `applyFilteringRules matches first text whitelist pattern when multiple patterns present`() {
        // Given: Rules with multiple text whitelist patterns
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            textWhitelist = listOf("urgent", "password reset", "security alert"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification matching second pattern
        val result = filterEngine.applyFilteringRules(
            message = "Your password reset link is here",
            sourceApp = "com.example.app",
            rules = rules
        )

        // Then: Should be whitelisted with matched pattern
        assertEquals(FilteringStatus.FILTERED_WHITELIST, result.status)
        assertTrue(result.reason!!.contains("password reset"))
    }

    @Test
    fun `applyFilteringRules matches first text blacklist pattern when multiple patterns present`() {
        // Given: Rules with multiple text blacklist patterns
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            textBlacklist = listOf("promotional", "sale", "discount"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification matching third pattern
        val result = filterEngine.applyFilteringRules(
            message = "Get 50% discount today",
            sourceApp = "com.example.app",
            rules = rules
        )

        // Then: Should be filtered with matched pattern
        assertEquals(FilteringStatus.FILTERED_BLACKLIST, result.status)
        assertTrue(result.reason!!.contains("discount"))
    }

    // ============================================================
    // Test: Edge Cases
    // ============================================================

    @Test
    fun `applyFilteringRules handles empty message`() {
        // Given: Rules with text patterns
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            textBlacklist = listOf("promotional"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to empty message
        val result = filterEngine.applyFilteringRules(
            message = "",
            sourceApp = "com.example.app",
            rules = rules
        )

        // Then: Should pass (no text to match)
        assertEquals(FilteringStatus.PASSED, result.status)
        assertFalse(result.isFiltered)
    }

    @Test
    fun `applyFilteringRules handles whitespace-only message`() {
        // Given: Rules with text patterns
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            textBlacklist = listOf("promotional"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to whitespace-only message
        val result = filterEngine.applyFilteringRules(
            message = "   ",
            sourceApp = "com.example.app",
            rules = rules
        )

        // Then: Should pass (no meaningful text to match)
        assertEquals(FilteringStatus.PASSED, result.status)
        assertFalse(result.isFiltered)
    }

    @Test
    fun `applyFilteringRules handles special characters in patterns`() {
        // Given: Rules with special characters
        val rules = FilteringRules(
            workspaceId = testWorkspaceId,
            filteringEnabled = true,
            textWhitelist = listOf("[URGENT]"),
            updatedAt = System.currentTimeMillis()
        )

        // When: Apply rules to notification with special characters
        val result = filterEngine.applyFilteringRules(
            message = "[URGENT] Server down",
            sourceApp = "com.example.app",
            rules = rules
        )

        // Then: Should match with special characters
        assertEquals(FilteringStatus.FILTERED_WHITELIST, result.status)
    }
}
