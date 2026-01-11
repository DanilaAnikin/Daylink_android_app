package com.daylink.app.ui.utils

import com.daylink.app.data.local.entities.AiProcessingStatus
import com.daylink.app.data.local.entities.FilteringStatus
import com.daylink.app.data.local.entities.SyncStatus
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Unit tests for NotificationUtils (Phase 22, Task T172).
 *
 * Tests:
 * - Enum label mappings (FilteringStatus, AiProcessingStatus, SyncStatus)
 * - Formatting helpers (list, map, truncation)
 * - Status checks (isFiltered, isAiProcessed)
 * - Severity calculation
 *
 * **Requirements:**
 * - SC-011: Display all notification metadata fields
 * - FR-014: Human-readable enum labels
 *
 * @see NotificationUtils
 */
class NotificationUtilsTest {

    // ============================================================================
    // FilteringStatus Label Mapping Tests
    // ============================================================================

    @Test
    fun `getFilteringStatusLabel returns correct labels for all enum values`() {
        assertEquals(
            "Passed",
            NotificationUtils.getFilteringStatusLabel(FilteringStatus.PASSED),
            "PASSED should map to 'Passed'"
        )

        assertEquals(
            "Filtered (Whitelist)",
            NotificationUtils.getFilteringStatusLabel(FilteringStatus.FILTERED_WHITELIST),
            "FILTERED_WHITELIST should map to 'Filtered (Whitelist)'"
        )

        assertEquals(
            "Filtered (Blacklist)",
            NotificationUtils.getFilteringStatusLabel(FilteringStatus.FILTERED_BLACKLIST),
            "FILTERED_BLACKLIST should map to 'Filtered (Blacklist)'"
        )

        assertEquals(
            "Filtered (AI)",
            NotificationUtils.getFilteringStatusLabel(FilteringStatus.FILTERED_AI),
            "FILTERED_AI should map to 'Filtered (AI)'"
        )
    }

    @Test
    fun `isFiltered returns correct result for FilteringStatus`() {
        assertFalse(
            NotificationUtils.isFiltered(FilteringStatus.PASSED),
            "PASSED should not be filtered"
        )

        assertTrue(
            NotificationUtils.isFiltered(FilteringStatus.FILTERED_WHITELIST),
            "FILTERED_WHITELIST should be filtered"
        )

        assertTrue(
            NotificationUtils.isFiltered(FilteringStatus.FILTERED_BLACKLIST),
            "FILTERED_BLACKLIST should be filtered"
        )

        assertTrue(
            NotificationUtils.isFiltered(FilteringStatus.FILTERED_AI),
            "FILTERED_AI should be filtered"
        )
    }

    // ============================================================================
    // AiProcessingStatus Label Mapping Tests
    // ============================================================================

    @Test
    fun `getAiProcessingStatusLabel returns correct labels for all enum values`() {
        assertEquals(
            "Not Processed",
            NotificationUtils.getAiProcessingStatusLabel(AiProcessingStatus.NOT_PROCESSED),
            "NOT_PROCESSED should map to 'Not Processed'"
        )

        assertEquals(
            "Processing",
            NotificationUtils.getAiProcessingStatusLabel(AiProcessingStatus.PROCESSING),
            "PROCESSING should map to 'Processing'"
        )

        assertEquals(
            "Processed",
            NotificationUtils.getAiProcessingStatusLabel(AiProcessingStatus.PROCESSED),
            "PROCESSED should map to 'Processed'"
        )

        assertEquals(
            "Timeout",
            NotificationUtils.getAiProcessingStatusLabel(AiProcessingStatus.TIMEOUT),
            "TIMEOUT should map to 'Timeout'"
        )

        assertEquals(
            "Error",
            NotificationUtils.getAiProcessingStatusLabel(AiProcessingStatus.ERROR),
            "ERROR should map to 'Error'"
        )
    }

    @Test
    fun `isAiProcessed returns correct result for AiProcessingStatus`() {
        assertFalse(
            NotificationUtils.isAiProcessed(AiProcessingStatus.NOT_PROCESSED),
            "NOT_PROCESSED should not be considered processed"
        )

        assertFalse(
            NotificationUtils.isAiProcessed(AiProcessingStatus.PROCESSING),
            "PROCESSING should not be considered processed"
        )

        assertTrue(
            NotificationUtils.isAiProcessed(AiProcessingStatus.PROCESSED),
            "PROCESSED should be considered processed"
        )

        assertFalse(
            NotificationUtils.isAiProcessed(AiProcessingStatus.TIMEOUT),
            "TIMEOUT should not be considered processed"
        )

        assertFalse(
            NotificationUtils.isAiProcessed(AiProcessingStatus.ERROR),
            "ERROR should not be considered processed"
        )
    }

    // ============================================================================
    // SyncStatus Label Mapping Tests
    // ============================================================================

    @Test
    fun `getSyncStatusLabel returns correct labels for all enum values`() {
        assertEquals(
            "Pending",
            NotificationUtils.getSyncStatusLabel(SyncStatus.PENDING),
            "PENDING should map to 'Pending'"
        )

        assertEquals(
            "Synced",
            NotificationUtils.getSyncStatusLabel(SyncStatus.SYNCED),
            "SYNCED should map to 'Synced'"
        )

        assertEquals(
            "Failed",
            NotificationUtils.getSyncStatusLabel(SyncStatus.FAILED),
            "FAILED should map to 'Failed'"
        )
    }

    // ============================================================================
    // Formatting Helper Tests
    // ============================================================================

    @Test
    fun `formatStringList handles empty list`() {
        assertEquals(
            "None",
            NotificationUtils.formatStringList(emptyList()),
            "Empty list should return 'None'"
        )
    }

    @Test
    fun `formatStringList handles single item`() {
        assertEquals(
            "email",
            NotificationUtils.formatStringList(listOf("email")),
            "Single item list should return item"
        )
    }

    @Test
    fun `formatStringList handles multiple items`() {
        assertEquals(
            "email, slack, telegram",
            NotificationUtils.formatStringList(listOf("email", "slack", "telegram")),
            "Multiple items should be comma-separated"
        )
    }

    @Test
    fun `formatStringMap handles empty map`() {
        assertEquals(
            "None",
            NotificationUtils.formatStringMap(emptyMap()),
            "Empty map should return 'None'"
        )
    }

    @Test
    fun `formatStringMap handles single entry`() {
        val result = NotificationUtils.formatStringMap(mapOf("email" to "sent"))
        assertEquals(
            "email: sent",
            result,
            "Single entry map should format as 'key: value'"
        )
    }

    @Test
    fun `formatStringMap handles multiple entries`() {
        val result = NotificationUtils.formatStringMap(
            mapOf(
                "email" to "sent",
                "slack" to "pending",
                "telegram" to "failed"
            )
        )

        assertTrue(
            result.contains("email: sent"),
            "Result should contain 'email: sent'"
        )
        assertTrue(
            result.contains("slack: pending"),
            "Result should contain 'slack: pending'"
        )
        assertTrue(
            result.contains("telegram: failed"),
            "Result should contain 'telegram: failed'"
        )
    }

    @Test
    fun `truncateMessage handles short messages`() {
        val shortMessage = "Short message"
        assertEquals(
            shortMessage,
            NotificationUtils.truncateMessage(shortMessage, 100),
            "Short message should not be truncated"
        )
    }

    @Test
    fun `truncateMessage handles long messages`() {
        val longMessage = "A".repeat(300)
        val truncated = NotificationUtils.truncateMessage(longMessage, 200)

        assertEquals(
            203, // 200 characters + "..."
            truncated.length,
            "Truncated message should be 203 characters (200 + '...')"
        )

        assertTrue(
            truncated.endsWith("..."),
            "Truncated message should end with '...'"
        )
    }

    @Test
    fun `truncateMessage handles exact length`() {
        val message = "A".repeat(200)
        val result = NotificationUtils.truncateMessage(message, 200)

        assertEquals(
            200,
            result.length,
            "Message exactly at max length should not be truncated"
        )

        assertFalse(
            result.endsWith("..."),
            "Message exactly at max length should not have ellipsis"
        )
    }

    // ============================================================================
    // Severity Calculation Tests
    // ============================================================================

    @Test
    fun `getNotificationSeverity handles PASSED and PROCESSED`() {
        val severity = NotificationUtils.getNotificationSeverity(
            filteringStatus = FilteringStatus.PASSED,
            aiProcessingStatus = AiProcessingStatus.PROCESSED
        )

        assertTrue(
            severity > 5,
            "PASSED and PROCESSED should have above-average severity"
        )
    }

    @Test
    fun `getNotificationSeverity handles FILTERED_AI and NOT_PROCESSED`() {
        val severity = NotificationUtils.getNotificationSeverity(
            filteringStatus = FilteringStatus.FILTERED_AI,
            aiProcessingStatus = AiProcessingStatus.NOT_PROCESSED
        )

        assertTrue(
            severity < 5,
            "FILTERED_AI and NOT_PROCESSED should have below-average severity"
        )
    }

    @Test
    fun `getNotificationSeverity handles FILTERED_BLACKLIST`() {
        val severity = NotificationUtils.getNotificationSeverity(
            filteringStatus = FilteringStatus.FILTERED_BLACKLIST,
            aiProcessingStatus = AiProcessingStatus.NOT_PROCESSED
        )

        assertTrue(
            severity <= 3,
            "FILTERED_BLACKLIST should have very low severity"
        )
    }

    @Test
    fun `getNotificationSeverity is clamped between 0 and 10`() {
        val severityHigh = NotificationUtils.getNotificationSeverity(
            filteringStatus = FilteringStatus.PASSED,
            aiProcessingStatus = AiProcessingStatus.PROCESSED
        )

        val severityLow = NotificationUtils.getNotificationSeverity(
            filteringStatus = FilteringStatus.FILTERED_BLACKLIST,
            aiProcessingStatus = AiProcessingStatus.ERROR
        )

        assertTrue(
            severityHigh in 0..10,
            "High severity should be between 0 and 10"
        )

        assertTrue(
            severityLow in 0..10,
            "Low severity should be between 0 and 10"
        )
    }

    @Test
    fun `getNotificationSeverity handles ERROR status`() {
        val severity = NotificationUtils.getNotificationSeverity(
            filteringStatus = FilteringStatus.PASSED,
            aiProcessingStatus = AiProcessingStatus.ERROR
        )

        assertTrue(
            severity < 8,
            "ERROR status should reduce severity"
        )
    }

    @Test
    fun `getNotificationSeverity handles TIMEOUT status`() {
        val severity = NotificationUtils.getNotificationSeverity(
            filteringStatus = FilteringStatus.PASSED,
            aiProcessingStatus = AiProcessingStatus.TIMEOUT
        )

        assertTrue(
            severity < 8,
            "TIMEOUT status should reduce severity"
        )
    }

    @Test
    fun `getNotificationSeverity handles FILTERED_WHITELIST`() {
        val severity = NotificationUtils.getNotificationSeverity(
            filteringStatus = FilteringStatus.FILTERED_WHITELIST,
            aiProcessingStatus = AiProcessingStatus.NOT_PROCESSED
        )

        assertTrue(
            severity > 4,
            "FILTERED_WHITELIST should have slightly above average severity"
        )
    }
}
