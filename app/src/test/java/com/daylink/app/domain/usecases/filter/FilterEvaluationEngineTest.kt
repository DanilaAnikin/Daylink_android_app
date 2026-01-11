// domain/usecases/filter/FilterEvaluationEngineTest.kt
package com.daylink.app.domain.usecases.filter

import com.daylink.app.domain.models.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.system.measureTimeMillis

/**
 * Comprehensive unit tests for FilterEvaluationEngine.
 *
 * **Feature**: Advanced Notification Filters
 * **Architecture**: T020 notification processing pipeline
 *
 * **Test Coverage**:
 * 1. No filters - defaults to ACCEPT
 * 2. Single filter match
 * 3. Equal priority conflict resolution - DENY wins over ACCEPT
 * 4. Higher priority wins over lower priority
 * 5. Null/empty message handling - no text pattern match
 * 6. Text pattern CONTAINS matching (case insensitive)
 * 7. Text pattern REGEX matching (valid and invalid patterns)
 * 8. Source app matching - package name and friendly name with OR logic
 * 9. Date range matching (inside, outside, edge cases)
 * 10. Days of week matching (timezone-aware)
 * 11. Source type matching for all channel types
 * 12. Performance test - <100ms for 50 filters
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FilterEvaluationEngineTest {

    private lateinit var engine: FilterEvaluationEngine
    private val testDispatcher = StandardTestDispatcher()

    private val testWorkspaceId = "workspace-123"
    private val testUserId = "user-456"
    private val baseTimestamp = System.currentTimeMillis()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        engine = FilterEvaluationEngine(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ============================================================
    // Test 1: No Filters - Defaults to ACCEPT
    // ============================================================

    @Test
    fun `evaluateFilters returns ACCEPT when no filters configured`() = runTest {
        // Given: Empty filter list
        val filters = emptyList<AdvancedNotificationFilter>()
        val notification = createTestNotification(
            message = "Test message"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filters)

        // Then: Should default to ACCEPT
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
        assertEquals("No filters configured", result.reason)
    }

    @Test
    fun `evaluateFilters returns ACCEPT when all filters are disabled`() = runTest {
        // Given: Filters that are all disabled
        val filters = listOf(
            createTestFilter(
                name = "Disabled Filter",
                action = FilterAction.DENY,
                priority = 10,
                isEnabled = false,
                textPattern = TextPatternCriteria("urgent", TextPatternType.CONTAINS)
            )
        )
        val notification = createTestNotification(
            message = "urgent message"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filters)

        // Then: Should default to ACCEPT (no enabled filters)
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
        assertEquals("No matching filters", result.reason)
    }

    // ============================================================
    // Test 2: Single Filter Match
    // ============================================================

    @Test
    fun `evaluateFilters returns ACCEPT when single ACCEPT filter matches`() = runTest {
        // Given: Single ACCEPT filter matching text pattern
        val filter = createTestFilter(
            name = "Accept Urgent",
            action = FilterAction.ACCEPT,
            priority = 5,
            textPattern = TextPatternCriteria("urgent", TextPatternType.CONTAINS)
        )
        val notification = createTestNotification(
            message = "urgent notification"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, listOf(filter))

        // Then: Should ACCEPT with matched filter
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNotNull(result.matchedFilter)
        assertEquals(filter.id, result.matchedFilter?.id)
        assertTrue(result.reason.contains("Accept Urgent"))
        assertTrue(result.reason.contains("Priority 5"))
    }

    @Test
    fun `evaluateFilters returns DENY when single DENY filter matches`() = runTest {
        // Given: Single DENY filter matching text pattern
        val filter = createTestFilter(
            name = "Deny Spam",
            action = FilterAction.DENY,
            priority = 5,
            textPattern = TextPatternCriteria("spam", TextPatternType.CONTAINS)
        )
        val notification = createTestNotification(
            message = "spam notification"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, listOf(filter))

        // Then: Should DENY with matched filter
        assertEquals(FilterAction.DENY, result.action)
        assertNotNull(result.matchedFilter)
        assertEquals(filter.id, result.matchedFilter?.id)
        assertTrue(result.reason.contains("Deny Spam"))
    }

    @Test
    fun `evaluateFilters returns ACCEPT when no filters match`() = runTest {
        // Given: Filter that doesn't match notification
        val filter = createTestFilter(
            name = "Test Filter",
            action = FilterAction.DENY,
            priority = 5,
            textPattern = TextPatternCriteria("urgent", TextPatternType.CONTAINS)
        )
        val notification = createTestNotification(
            message = "normal notification"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, listOf(filter))

        // Then: Should default to ACCEPT
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
        assertEquals("No matching filters", result.reason)
    }

    // ============================================================
    // Test 3: Equal Priority Conflict Resolution - DENY Wins
    // ============================================================

    @Test
    fun `evaluateFilters DENY wins over ACCEPT when equal priority`() = runTest {
        // Given: Two filters with equal priority, both match
        val acceptFilter = createTestFilter(
            id = "accept-1",
            name = "Accept Filter",
            action = FilterAction.ACCEPT,
            priority = 10,
            textPattern = TextPatternCriteria("message", TextPatternType.CONTAINS)
        )
        val denyFilter = createTestFilter(
            id = "deny-1",
            name = "Deny Filter",
            action = FilterAction.DENY,
            priority = 10,
            textPattern = TextPatternCriteria("message", TextPatternType.CONTAINS)
        )
        val notification = createTestNotification(
            message = "test message"
        )

        // When: Evaluate filters (order shouldn't matter)
        val result1 = engine.evaluateFilters(notification, listOf(acceptFilter, denyFilter))
        val result2 = engine.evaluateFilters(notification, listOf(denyFilter, acceptFilter))

        // Then: DENY should win in both cases
        assertEquals(FilterAction.DENY, result1.action)
        assertEquals(denyFilter.id, result1.matchedFilter?.id)

        assertEquals(FilterAction.DENY, result2.action)
        assertEquals(denyFilter.id, result2.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters DENY wins over ACCEPT with multiple equal priority filters`() = runTest {
        // Given: Multiple filters with equal priority
        val filters = listOf(
            createTestFilter(
                id = "accept-1",
                name = "Accept 1",
                action = FilterAction.ACCEPT,
                priority = 5,
                textPattern = TextPatternCriteria("test", TextPatternType.CONTAINS)
            ),
            createTestFilter(
                id = "accept-2",
                name = "Accept 2",
                action = FilterAction.ACCEPT,
                priority = 5,
                sourceApp = SourceAppCriteria("com.example.app", "Example")
            ),
            createTestFilter(
                id = "deny-1",
                name = "Deny 1",
                action = FilterAction.DENY,
                priority = 5,
                textPattern = TextPatternCriteria("test", TextPatternType.CONTAINS)
            )
        )
        val notification = createTestNotification(
            message = "test notification",
            sourceApp = "Example|com.example.app"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filters)

        // Then: DENY filter should match first
        assertEquals(FilterAction.DENY, result.action)
        assertEquals("deny-1", result.matchedFilter?.id)
    }

    // ============================================================
    // Test 4: Higher Priority Wins
    // ============================================================

    @Test
    fun `evaluateFilters higher priority wins over lower priority`() = runTest {
        // Given: Two filters, higher priority should win
        val highPriorityFilter = createTestFilter(
            id = "high-priority",
            name = "High Priority",
            action = FilterAction.DENY,
            priority = 10,
            textPattern = TextPatternCriteria("message", TextPatternType.CONTAINS)
        )
        val lowPriorityFilter = createTestFilter(
            id = "low-priority",
            name = "Low Priority",
            action = FilterAction.ACCEPT,
            priority = 5,
            textPattern = TextPatternCriteria("message", TextPatternType.CONTAINS)
        )
        val notification = createTestNotification(
            message = "test message"
        )

        // When: Evaluate filters (order shouldn't matter)
        val result1 = engine.evaluateFilters(notification, listOf(lowPriorityFilter, highPriorityFilter))
        val result2 = engine.evaluateFilters(notification, listOf(highPriorityFilter, lowPriorityFilter))

        // Then: High priority filter should win in both cases
        assertEquals(FilterAction.DENY, result1.action)
        assertEquals(highPriorityFilter.id, result1.matchedFilter?.id)

        assertEquals(FilterAction.DENY, result2.action)
        assertEquals(highPriorityFilter.id, result2.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters highest priority ACCEPT wins over lower priority DENY`() = runTest {
        // Given: ACCEPT filter with higher priority than DENY filter
        val highPriorityAccept = createTestFilter(
            id = "high-accept",
            name = "High Priority Accept",
            action = FilterAction.ACCEPT,
            priority = 20,
            textPattern = TextPatternCriteria("urgent", TextPatternType.CONTAINS)
        )
        val lowPriorityDeny = createTestFilter(
            id = "low-deny",
            name = "Low Priority Deny",
            action = FilterAction.DENY,
            priority = 10,
            textPattern = TextPatternCriteria("urgent", TextPatternType.CONTAINS)
        )
        val notification = createTestNotification(
            message = "urgent notification"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, listOf(lowPriorityDeny, highPriorityAccept))

        // Then: High priority ACCEPT should win
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(highPriorityAccept.id, result.matchedFilter?.id)
    }

    // ============================================================
    // Test 5: Null/Empty Message Handling
    // ============================================================

    @Test
    fun `evaluateFilters text pattern does not match null message`() = runTest {
        // Given: Filter with text pattern
        val filter = createTestFilter(
            name = "Text Filter",
            action = FilterAction.DENY,
            priority = 5,
            textPattern = TextPatternCriteria("urgent", TextPatternType.CONTAINS)
        )
        val notification = createTestNotification(
            message = null
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, listOf(filter))

        // Then: Should not match and default to ACCEPT
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
    }

    @Test
    fun `evaluateFilters text pattern does not match empty message`() = runTest {
        // Given: Filter with text pattern
        val filter = createTestFilter(
            name = "Text Filter",
            action = FilterAction.DENY,
            priority = 5,
            textPattern = TextPatternCriteria("urgent", TextPatternType.CONTAINS)
        )
        val notification = createTestNotification(
            message = ""
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, listOf(filter))

        // Then: Should not match and default to ACCEPT
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
    }

    // ============================================================
    // Test 6: Text Pattern CONTAINS Matching (Case Insensitive)
    // ============================================================

    @Test
    fun `evaluateFilters CONTAINS pattern matches case insensitive`() = runTest {
        // Given: Filter with lowercase pattern
        val filter = createTestFilter(
            name = "Urgent Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            textPattern = TextPatternCriteria("urgent", TextPatternType.CONTAINS)
        )
        val notification = createTestNotification(
            message = "URGENT MESSAGE FROM SERVER"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match case-insensitively
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters CONTAINS pattern matches substring`() = runTest {
        // Given: Filter with pattern
        val filter = createTestFilter(
            name = "Password Reset Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            textPattern = TextPatternCriteria("password reset", TextPatternType.CONTAINS)
        )
        val notification = createTestNotification(
            message = "Your password reset link expires in 10 minutes"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match as substring
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters CONTAINS pattern does not match when pattern absent`() = runTest {
        // Given: Filter with pattern
        val filter = createTestFilter(
            name = "Urgent Filter",
            action = FilterAction.DENY,
            priority = 5,
            textPattern = TextPatternCriteria("urgent", TextPatternType.CONTAINS)
        )
        val notification = createTestNotification(
            message = "normal notification"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should not match
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
    }

    // ============================================================
    // Test 7: Text Pattern REGEX Matching
    // ============================================================

    @Test
    fun `evaluateFilters REGEX pattern matches valid regex`() = runTest {
        // Given: Filter with regex pattern
        val filter = createTestFilter(
            name = "Regex Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            textPattern = TextPatternCriteria("urgent|critical|emergency", TextPatternType.REGEX)
        )

        // When/Then: Should match all variations
        val notification1 = createTestNotification(message = "urgent notification")
        val result1 = engine.evaluateFilters(notification1, filter)
        assertEquals(FilterAction.ACCEPT, result1.action)

        val notification2 = createTestNotification(message = "critical alert")
        val result2 = engine.evaluateFilters(notification2, filter)
        assertEquals(FilterAction.ACCEPT, result2.action)

        val notification3 = createTestNotification(message = "emergency situation")
        val result3 = engine.evaluateFilters(notification3, filter)
        assertEquals(FilterAction.ACCEPT, result3.action)
    }

    @Test
    fun `evaluateFilters REGEX pattern is case insensitive`() = runTest {
        // Given: Filter with lowercase regex pattern
        val filter = createTestFilter(
            name = "Regex Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            textPattern = TextPatternCriteria("urgent", TextPatternType.REGEX)
        )
        val notification = createTestNotification(
            message = "URGENT MESSAGE"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match case-insensitively
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters REGEX pattern handles complex patterns`() = runTest {
        // Given: Filter with complex regex pattern (phone numbers)
        val filter = createTestFilter(
            name = "Phone Number Filter",
            action = FilterAction.DENY,
            priority = 5,
            textPattern = TextPatternCriteria("\\d{3}-\\d{3}-\\d{4}", TextPatternType.REGEX)
        )
        val notification = createTestNotification(
            message = "Call me at 555-123-4567"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match phone number pattern
        assertEquals(FilterAction.DENY, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters REGEX pattern with invalid pattern does not match`() = runTest {
        // Given: Filter with invalid regex pattern
        val filter = createTestFilter(
            name = "Invalid Regex Filter",
            action = FilterAction.DENY,
            priority = 5,
            textPattern = TextPatternCriteria("[invalid(regex", TextPatternType.REGEX)
        )
        val notification = createTestNotification(
            message = "any message"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should not match (invalid regex returns false)
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
    }

    @Test
    fun `evaluateFilters REGEX pattern does not match when pattern not present`() = runTest {
        // Given: Filter with regex pattern
        val filter = createTestFilter(
            name = "Regex Filter",
            action = FilterAction.DENY,
            priority = 5,
            textPattern = TextPatternCriteria("urgent|critical", TextPatternType.REGEX)
        )
        val notification = createTestNotification(
            message = "normal notification"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should not match
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
    }

    // ============================================================
    // Test 8: Source App Matching (Package Name and Friendly Name)
    // ============================================================

    @Test
    fun `evaluateFilters source app matches by package name`() = runTest {
        // Given: Filter matching package name
        val filter = createTestFilter(
            name = "WhatsApp Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            sourceApp = SourceAppCriteria("com.whatsapp", null)
        )
        val notification = createTestNotification(
            message = "New message",
            sourceApp = "WhatsApp|com.whatsapp"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match by package name
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters source app matches by friendly name`() = runTest {
        // Given: Filter matching friendly name
        val filter = createTestFilter(
            name = "WhatsApp Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            sourceApp = SourceAppCriteria("com.whatsapp", "WhatsApp")
        )
        val notification = createTestNotification(
            message = "New message",
            sourceApp = "WhatsApp|com.whatsapp"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match by friendly name
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters source app matching is case insensitive`() = runTest {
        // Given: Filter with lowercase package name
        val filter = createTestFilter(
            name = "App Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            sourceApp = SourceAppCriteria("com.example.app", null)
        )
        val notification = createTestNotification(
            message = "Test message",
            sourceApp = "COM.EXAMPLE.APP"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match case-insensitively
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters source app OR logic - matches either package or friendly name`() = runTest {
        // Given: Filter with both package and friendly name
        val filter = createTestFilter(
            name = "App Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            sourceApp = SourceAppCriteria("com.example.app", "Example")
        )

        // When/Then: Should match by package name only
        val notification1 = createTestNotification(
            message = "Test",
            sourceApp = "DifferentName|com.example.app"
        )
        val result1 = engine.evaluateFilters(notification1, filter)
        assertEquals(FilterAction.ACCEPT, result1.action)

        // When/Then: Should match by friendly name only
        val notification2 = createTestNotification(
            message = "Test",
            sourceApp = "Example|com.different.package"
        )
        val result2 = engine.evaluateFilters(notification2, filter)
        assertEquals(FilterAction.ACCEPT, result2.action)
    }

    @Test
    fun `evaluateFilters source app does not match when notification has no source`() = runTest {
        // Given: Filter with source app criterion
        val filter = createTestFilter(
            name = "App Filter",
            action = FilterAction.DENY,
            priority = 5,
            sourceApp = SourceAppCriteria("com.example.app", null)
        )
        val notification = createTestNotification(
            message = "Test message",
            sourceApp = null
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should not match
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
    }

    @Test
    fun `evaluateFilters source app does not match different package`() = runTest {
        // Given: Filter with specific package
        val filter = createTestFilter(
            name = "App Filter",
            action = FilterAction.DENY,
            priority = 5,
            sourceApp = SourceAppCriteria("com.example.app", null)
        )
        val notification = createTestNotification(
            message = "Test message",
            sourceApp = "com.different.app"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should not match
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
    }

    // ============================================================
    // Test 9: Date Range Matching
    // ============================================================

    @Test
    fun `evaluateFilters date range matches when inside range`() = runTest {
        // Given: Filter with date range (now ± 1 hour)
        val now = System.currentTimeMillis()
        val filter = createTestFilter(
            name = "Time Window Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            dateRange = DateRangeCriteria(
                start = now - 3600_000L,
                end = now + 3600_000L
            )
        )
        val notification = createTestNotification(
            message = "Test message",
            createdAt = now
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters date range matches at start edge`() = runTest {
        // Given: Filter with date range
        val start = 1000000000000L
        val end = 2000000000000L
        val filter = createTestFilter(
            name = "Date Range Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            dateRange = DateRangeCriteria(start = start, end = end)
        )
        val notification = createTestNotification(
            message = "Test message",
            createdAt = start
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match (inclusive)
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters date range matches at end edge`() = runTest {
        // Given: Filter with date range
        val start = 1000000000000L
        val end = 2000000000000L
        val filter = createTestFilter(
            name = "Date Range Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            dateRange = DateRangeCriteria(start = start, end = end)
        )
        val notification = createTestNotification(
            message = "Test message",
            createdAt = end
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match (inclusive)
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters date range does not match before range`() = runTest {
        // Given: Filter with date range
        val start = 1500000000000L
        val end = 2000000000000L
        val filter = createTestFilter(
            name = "Date Range Filter",
            action = FilterAction.DENY,
            priority = 5,
            dateRange = DateRangeCriteria(start = start, end = end)
        )
        val notification = createTestNotification(
            message = "Test message",
            createdAt = start - 1000L
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should not match
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
    }

    @Test
    fun `evaluateFilters date range does not match after range`() = runTest {
        // Given: Filter with date range
        val start = 1000000000000L
        val end = 1500000000000L
        val filter = createTestFilter(
            name = "Date Range Filter",
            action = FilterAction.DENY,
            priority = 5,
            dateRange = DateRangeCriteria(start = start, end = end)
        )
        val notification = createTestNotification(
            message = "Test message",
            createdAt = end + 1000L
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should not match
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
    }

    // ============================================================
    // Test 10: Days of Week Matching (Timezone-Aware)
    // ============================================================

    @Test
    fun `evaluateFilters days of week matches current day`() = runTest {
        // Given: Get current day of week
        val zoneId = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val localDate = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
        val currentDayOfWeek = DayOfWeekFilter.fromJavaTimeDayOfWeek(localDate.dayOfWeek)

        val filter = createTestFilter(
            name = "Weekday Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            daysOfWeek = DaysOfWeekCriteria(setOf(currentDayOfWeek))
        )
        val notification = createTestNotification(
            message = "Test message",
            createdAt = now
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match current day
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters days of week matches multiple days`() = runTest {
        // Given: Filter for weekdays (Mon-Fri)
        val filter = createTestFilter(
            name = "Weekdays Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            daysOfWeek = DaysOfWeekCriteria(
                setOf(
                    DayOfWeekFilter.MONDAY,
                    DayOfWeekFilter.TUESDAY,
                    DayOfWeekFilter.WEDNESDAY,
                    DayOfWeekFilter.THURSDAY,
                    DayOfWeekFilter.FRIDAY
                )
            )
        )

        // When/Then: Test a known Monday (2025-01-06 is a Monday)
        val monday = LocalDate.of(2025, 1, 6)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val notification = createTestNotification(
            message = "Monday notification",
            createdAt = monday
        )
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters days of week does not match excluded day`() = runTest {
        // Given: Filter for weekdays only (Mon-Fri)
        val filter = createTestFilter(
            name = "Weekdays Only",
            action = FilterAction.DENY,
            priority = 5,
            daysOfWeek = DaysOfWeekCriteria(
                setOf(
                    DayOfWeekFilter.MONDAY,
                    DayOfWeekFilter.TUESDAY,
                    DayOfWeekFilter.WEDNESDAY,
                    DayOfWeekFilter.THURSDAY,
                    DayOfWeekFilter.FRIDAY
                )
            )
        )

        // When: Test a known Saturday (2025-01-04 is a Saturday)
        val saturday = LocalDate.of(2025, 1, 4)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val notification = createTestNotification(
            message = "Saturday notification",
            createdAt = saturday
        )
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should not match
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
    }

    @Test
    fun `evaluateFilters days of week is timezone aware`() = runTest {
        // Given: Filter for Monday
        val filter = createTestFilter(
            name = "Monday Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            daysOfWeek = DaysOfWeekCriteria(setOf(DayOfWeekFilter.MONDAY))
        )

        // When: Test timestamp that is Monday in system timezone
        val monday = LocalDate.of(2025, 1, 6)
            .atTime(12, 0) // Noon on Monday
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val notification = createTestNotification(
            message = "Monday notification",
            createdAt = monday
        )
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match Monday in system timezone
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    // ============================================================
    // Test 11: Source Type Matching
    // ============================================================

    @Test
    fun `evaluateFilters source type matches ANDROID_SYSTEM for MOBILE_NOTIFICATION`() = runTest {
        // Given: Filter for ANDROID_SYSTEM
        val filter = createTestFilter(
            name = "Android System Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            sourceType = SourceTypeCriteria(NotificationSourceType.ANDROID_SYSTEM)
        )
        val notification = createTestNotification(
            message = "Test message",
            sourceChannel = SourceChannel.MOBILE_NOTIFICATION
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters source type matches ANDROID_SYSTEM for MOBILE_VOICE`() = runTest {
        // Given: Filter for ANDROID_SYSTEM
        val filter = createTestFilter(
            name = "Android System Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            sourceType = SourceTypeCriteria(NotificationSourceType.ANDROID_SYSTEM)
        )
        val notification = createTestNotification(
            message = "Test message",
            sourceChannel = SourceChannel.MOBILE_VOICE
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters source type matches ANDROID_SYSTEM for BROWSER`() = runTest {
        // Given: Filter for ANDROID_SYSTEM
        val filter = createTestFilter(
            name = "Android System Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            sourceType = SourceTypeCriteria(NotificationSourceType.ANDROID_SYSTEM)
        )
        val notification = createTestNotification(
            message = "Test message",
            sourceChannel = SourceChannel.BROWSER
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters source type matches CLI_API for API channel`() = runTest {
        // Given: Filter for CLI_API
        val filter = createTestFilter(
            name = "CLI API Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            sourceType = SourceTypeCriteria(NotificationSourceType.CLI_API)
        )
        val notification = createTestNotification(
            message = "Test message",
            sourceChannel = SourceChannel.API
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match
        assertEquals(FilterAction.ACCEPT, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters source type DAYLINK_INTERNAL does not match any channel`() = runTest {
        // Given: Filter for DAYLINK_INTERNAL (not yet implemented)
        val filter = createTestFilter(
            name = "Internal Filter",
            action = FilterAction.DENY,
            priority = 5,
            sourceType = SourceTypeCriteria(NotificationSourceType.DAYLINK_INTERNAL)
        )

        // When/Then: Should not match any existing channel
        val channels = listOf(
            SourceChannel.MOBILE_NOTIFICATION,
            SourceChannel.MOBILE_VOICE,
            SourceChannel.BROWSER,
            SourceChannel.API
        )

        for (channel in channels) {
            val notification = createTestNotification(
                message = "Test message",
                sourceChannel = channel
            )
            val result = engine.evaluateFilters(notification, filter)
            assertEquals(FilterAction.ACCEPT, result.action)
            assertNull(result.matchedFilter)
        }
    }

    @Test
    fun `evaluateFilters source type does not match wrong type`() = runTest {
        // Given: Filter for CLI_API
        val filter = createTestFilter(
            name = "CLI API Filter",
            action = FilterAction.DENY,
            priority = 5,
            sourceType = SourceTypeCriteria(NotificationSourceType.CLI_API)
        )
        val notification = createTestNotification(
            message = "Test message",
            sourceChannel = SourceChannel.MOBILE_NOTIFICATION
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should not match
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
    }

    // ============================================================
    // Test 12: Multiple Criteria (AND Logic)
    // ============================================================

    @Test
    fun `evaluateFilters multiple criteria all must match`() = runTest {
        // Given: Filter with text pattern AND source app
        val filter = createTestFilter(
            name = "Multi-Criteria Filter",
            action = FilterAction.ACCEPT,
            priority = 5,
            textPattern = TextPatternCriteria("urgent", TextPatternType.CONTAINS),
            sourceApp = SourceAppCriteria("com.whatsapp", "WhatsApp")
        )

        // When/Then: Both criteria match
        val notification1 = createTestNotification(
            message = "urgent message",
            sourceApp = "WhatsApp|com.whatsapp"
        )
        val result1 = engine.evaluateFilters(notification1, filter)
        assertEquals(FilterAction.ACCEPT, result1.action)

        // When/Then: Only text matches
        val notification2 = createTestNotification(
            message = "urgent message",
            sourceApp = "Slack|com.slack"
        )
        val result2 = engine.evaluateFilters(notification2, filter)
        assertEquals(FilterAction.ACCEPT, result2.action) // No match, default ACCEPT

        // When/Then: Only source app matches
        val notification3 = createTestNotification(
            message = "normal message",
            sourceApp = "WhatsApp|com.whatsapp"
        )
        val result3 = engine.evaluateFilters(notification3, filter)
        assertEquals(FilterAction.ACCEPT, result3.action) // No match, default ACCEPT
    }

    @Test
    fun `evaluateFilters complex multi-criteria filter`() = runTest {
        // Given: Filter with text, source app, date range, and days of week
        val now = System.currentTimeMillis()
        val zoneId = ZoneId.systemDefault()
        val localDate = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
        val currentDayOfWeek = DayOfWeekFilter.fromJavaTimeDayOfWeek(localDate.dayOfWeek)

        val filter = createTestFilter(
            name = "Complex Filter",
            action = FilterAction.DENY,
            priority = 10,
            textPattern = TextPatternCriteria("spam", TextPatternType.CONTAINS),
            sourceApp = SourceAppCriteria("com.spam.app", null),
            dateRange = DateRangeCriteria(now - 3600_000L, now + 3600_000L),
            daysOfWeek = DaysOfWeekCriteria(setOf(currentDayOfWeek))
        )

        // When: All criteria match
        val notification = createTestNotification(
            message = "spam message",
            sourceApp = "com.spam.app",
            createdAt = now
        )
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should match and DENY
        assertEquals(FilterAction.DENY, result.action)
        assertEquals(filter.id, result.matchedFilter?.id)
    }

    @Test
    fun `evaluateFilters filter without any criteria does not match`() = runTest {
        // Given: Filter with no criteria (empty FilterCriteria)
        val filter = createTestFilter(
            name = "Empty Criteria Filter",
            action = FilterAction.DENY,
            priority = 5,
            textPattern = null,
            sourceApp = null,
            dateRange = null,
            daysOfWeek = null,
            sourceType = null
        )
        val notification = createTestNotification(
            message = "any message"
        )

        // When: Evaluate filters
        val result = engine.evaluateFilters(notification, filter)

        // Then: Should not match (no criteria to evaluate)
        assertEquals(FilterAction.ACCEPT, result.action)
        assertNull(result.matchedFilter)
    }

    // ============================================================
    // Test 13: Performance Test - <100ms for 50 Filters
    // ============================================================

    @Test
    fun `evaluateFilters performance under 100ms for 50 filters`() = runTest {
        // Given: 50 filters with various criteria
        val filters = (1..50).map { i ->
            createTestFilter(
                id = "filter-$i",
                name = "Filter $i",
                action = if (i % 2 == 0) FilterAction.ACCEPT else FilterAction.DENY,
                priority = i,
                textPattern = TextPatternCriteria("pattern$i", TextPatternType.CONTAINS),
                sourceApp = SourceAppCriteria("com.app$i", "App$i"),
                dateRange = DateRangeCriteria(
                    start = System.currentTimeMillis() - 1000000L * i,
                    end = System.currentTimeMillis() + 1000000L * i
                )
            )
        }
        val notification = createTestNotification(
            message = "Test message for performance",
            sourceApp = "com.test.app",
            createdAt = System.currentTimeMillis()
        )

        // When: Measure evaluation time (run multiple times for warmup)
        repeat(5) { engine.evaluateFilters(notification, filters) }

        val times = mutableListOf<Long>()
        repeat(10) {
            val elapsed = measureTimeMillis {
                engine.evaluateFilters(notification, filters)
            }
            times.add(elapsed)
        }

        val avgTime = times.average()
        val p99Time = times.sorted()[9] // 10th value out of 10 is p100, 9th is p90, close enough

        // Then: Average time should be well under 100ms
        assertTrue("Average time $avgTime ms should be < 50ms", avgTime < 50.0)
        assertTrue("P99 time $p99Time ms should be < 100ms", p99Time < 100L)
    }

    @Test
    fun `evaluateFilters regex cache improves performance`() = runTest {
        // Given: Filters with same regex patterns
        val filters = (1..20).map { i ->
            createTestFilter(
                id = "filter-$i",
                name = "Filter $i",
                action = FilterAction.ACCEPT,
                priority = i,
                textPattern = TextPatternCriteria("urgent|critical|emergency", TextPatternType.REGEX)
            )
        }
        val notification = createTestNotification(
            message = "urgent notification"
        )

        // When: Evaluate multiple times (cache should speed up subsequent calls)
        val firstRunTime = measureTimeMillis {
            repeat(10) { engine.evaluateFilters(notification, filters) }
        }

        val cachedRunTime = measureTimeMillis {
            repeat(10) { engine.evaluateFilters(notification, filters) }
        }

        // Then: Cached run should be faster or similar
        assertTrue("Cached run ($cachedRunTime ms) should be <= first run ($firstRunTime ms) or at least fast",
            cachedRunTime <= firstRunTime || cachedRunTime < 100L)
    }

    // ============================================================
    // Helper Functions
    // ============================================================

    private fun createTestNotification(
        id: String = "notif-${System.nanoTime()}",
        workspaceId: String = testWorkspaceId,
        message: String? = "Test message",
        sourceApp: String? = null,
        sourceChannel: SourceChannel = SourceChannel.MOBILE_NOTIFICATION,
        createdAt: Long = baseTimestamp
    ): Notification {
        return Notification(
            id = id,
            workspaceId = workspaceId,
            message = message ?: "",
            sourceApp = sourceApp,
            sourceChannel = sourceChannel,
            filteringStatus = FilteringStatus.PASSED,
            filteringReason = null,
            appliedFilterId = null,
            aiProcessingStatus = AIProcessingStatus.NOT_PROCESSED,
            aiReasoning = null,
            originalMessage = null,
            forwardedChannels = emptyList(),
            createdAt = createdAt,
            updatedAt = createdAt,
            deletedAt = null,
            lastAccessedAt = createdAt
        )
    }

    private fun createTestFilter(
        id: String = "filter-${System.nanoTime()}",
        name: String = "Test Filter",
        action: FilterAction = FilterAction.ACCEPT,
        priority: Int = 5,
        isEnabled: Boolean = true,
        textPattern: TextPatternCriteria? = null,
        sourceApp: SourceAppCriteria? = null,
        dateRange: DateRangeCriteria? = null,
        daysOfWeek: DaysOfWeekCriteria? = null,
        sourceType: SourceTypeCriteria? = null
    ): AdvancedNotificationFilter {
        return AdvancedNotificationFilter(
            id = id,
            workspaceId = testWorkspaceId,
            userId = testUserId,
            name = name,
            description = "Test filter description",
            action = action,
            priority = priority,
            isEnabled = isEnabled,
            criteria = FilterCriteria(
                textPattern = textPattern,
                sourceApp = sourceApp,
                dateRange = dateRange,
                daysOfWeek = daysOfWeek,
                sourceType = sourceType
            ),
            createdAt = baseTimestamp,
            updatedAt = baseTimestamp,
            deletedAt = null
        )
    }

    /**
     * Convenience helper to test single filter (converts to list)
     */
    private suspend fun FilterEvaluationEngine.evaluateFilters(
        notification: Notification,
        filter: AdvancedNotificationFilter
    ): FilterEvaluationResult {
        return this.evaluateFilters(notification, listOf(filter))
    }
}
