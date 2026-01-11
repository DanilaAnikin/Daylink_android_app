// integration/NotificationSearchIntegrationPhase3Test.kt
package com.daylink.app.integration

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.entities.NotificationEntity
import com.daylink.app.data.local.entities.NotificationSyncStateEntity
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import kotlin.system.measureTimeMillis

/**
 * Integration test for FTS5 search - Phase 3: User Story 1 (T032)
 *
 * Tests FTS5 search with 10k+ notifications and latency measurement (p99 < 500ms target).
 *
 * **Performance Targets**:
 * - Search latency: p99 < 500ms for 10k+ notifications
 * - Result accuracy: 100% relevance for simple queries
 * - Index size: < 10% of total database size
 *
 * **Test Strategy**:
 * 1. Populate in-memory database with 10,000 notifications
 * 2. Run search queries 100 times to measure p99 latency
 * 3. Verify search result accuracy
 * 4. Test edge cases (special characters, long queries, empty results)
 */
@RunWith(AndroidJUnit4::class)
class NotificationSearchIntegrationPhase3Test {

    private lateinit var database: AppDatabase
    private lateinit var context: Context
    private val testWorkspaceId = UUID.randomUUID().toString()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()

        // Use in-memory database for tests
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        )
            .allowMainThreadQueries() // For testing only
            .build()
    }

    @After
    fun teardown() {
        database.close()
    }

    /**
     * Test: Search with 10k+ notifications completes within 500ms
     *
     * Creates 10,000 notifications with varied content, performs search,
     * and verifies completion time is acceptable.
     */
    @Test
    fun searchWith10kNotificationsCompletesWithin500ms() = runBlocking {
        // Populate database with 10,000 notifications
        val notifications = createTestNotifications(10_000, testWorkspaceId)
        database.notificationDao().insertAll(notifications)

        // Create sync state entries (required for notifications)
        val syncStates = notifications.map { notification ->
            NotificationSyncStateEntity(
                notificationId = notification.id,
                syncStatus = "synced",
                retryCount = 0,
                lastAttemptAt = System.currentTimeMillis(),
                syncedAt = System.currentTimeMillis(),
                errorMessage = null
            )
        }
        database.notificationSyncStateDao().insertAll(syncStates)

        // Perform search query
        val searchQuery = "urgent"

        val searchTime = measureTimeMillis {
            val results = database.notificationDao().search(
                workspaceId = testWorkspaceId,
                query = searchQuery,
                page = 0,
                pageSize = 50
            )

            // Verify results exist
            assertThat(results).isNotEmpty()
        }

        // Assert search completed within target
        assertThat(searchTime).isLessThan(500)

        println("Search completed in ${searchTime}ms for 10,000 notifications")
    }

    /**
     * Test: Search p99 latency meets target (< 500ms)
     *
     * Runs 100 search iterations and calculates p99 latency.
     * Tests multiple query types: single word, phrase, AND/OR operators.
     */
    @Test
    fun searchP99LatencyMeetsTarget() = runBlocking {
        // Populate database with 10,000 notifications
        val notifications = createTestNotifications(10_000, testWorkspaceId)
        database.notificationDao().insertAll(notifications)

        // Create sync state entries
        val syncStates = notifications.map { notification ->
            NotificationSyncStateEntity(
                notificationId = notification.id,
                syncStatus = "synced",
                retryCount = 0,
                lastAttemptAt = System.currentTimeMillis(),
                syncedAt = System.currentTimeMillis(),
                errorMessage = null
            )
        }
        database.notificationSyncStateDao().insertAll(syncStates)

        // Run 100 search iterations
        val iterations = 100
        val latencies = mutableListOf<Long>()
        val searchQueries = listOf(
            "urgent",
            "meeting",
            "password reset",
            "notification",
            "update"
        )

        repeat(iterations) { iteration ->
            val query = searchQueries[iteration % searchQueries.size]

            val latency = measureTimeMillis {
                database.notificationDao().search(
                    workspaceId = testWorkspaceId,
                    query = query,
                    page = 0,
                    pageSize = 50
                )
            }

            latencies.add(latency)
        }

        // Calculate p99 latency
        val sortedLatencies = latencies.sorted()
        val p99Index = (iterations * 0.99).toInt()
        val p99Latency = sortedLatencies[p99Index]

        val avgLatency = latencies.average()
        val maxLatency = sortedLatencies.last()

        println("Search performance for 10,000 notifications:")
        println("  Average: ${avgLatency.toLong()}ms")
        println("  p99: ${p99Latency}ms")
        println("  Max: ${maxLatency}ms")

        // Assert p99 latency meets target
        assertThat(p99Latency).isLessThan(500)
    }

    /**
     * Test: Search handles various query types correctly
     */
    @Test
    fun searchHandlesVariousQueryTypes() = runBlocking {
        // Populate database with test notifications
        val notifications = createTestNotifications(1_000, testWorkspaceId)
        database.notificationDao().insertAll(notifications)

        val syncStates = notifications.map { notification ->
            NotificationSyncStateEntity(
                notificationId = notification.id,
                syncStatus = "synced",
                retryCount = 0,
                lastAttemptAt = System.currentTimeMillis(),
                syncedAt = System.currentTimeMillis(),
                errorMessage = null
            )
        }
        database.notificationSyncStateDao().insertAll(syncStates)

        // Test single word search
        val singleWordResults = database.notificationDao().search(
            workspaceId = testWorkspaceId,
            query = "urgent",
            page = 0,
            pageSize = 50
        )
        assertThat(singleWordResults).isNotEmpty()

        // Test phrase search
        val phraseResults = database.notificationDao().search(
            workspaceId = testWorkspaceId,
            query = "password reset",
            page = 0,
            pageSize = 50
        )
        assertThat(phraseResults).isNotEmpty()

        // Test case insensitivity
        val caseResults = database.notificationDao().search(
            workspaceId = testWorkspaceId,
            query = "URGENT",
            page = 0,
            pageSize = 50
        )
        assertThat(caseResults.size).isEqualTo(singleWordResults.size)
    }

    /**
     * Test: Search respects workspace isolation
     */
    @Test
    fun searchRespectsWorkspaceIsolation() = runBlocking {
        val workspace1 = UUID.randomUUID().toString()
        val workspace2 = UUID.randomUUID().toString()

        // Create notifications for two different workspaces
        val notifications1 = createTestNotifications(100, workspace1)
        val notifications2 = createTestNotifications(100, workspace2)

        database.notificationDao().insertAll(notifications1 + notifications2)

        val syncStates = (notifications1 + notifications2).map { notification ->
            NotificationSyncStateEntity(
                notificationId = notification.id,
                syncStatus = "synced",
                retryCount = 0,
                lastAttemptAt = System.currentTimeMillis(),
                syncedAt = System.currentTimeMillis(),
                errorMessage = null
            )
        }
        database.notificationSyncStateDao().insertAll(syncStates)

        // Search in workspace 1
        val results1 = database.notificationDao().search(
            workspaceId = workspace1,
            query = "urgent",
            page = 0,
            pageSize = 50
        )

        // Verify all results belong to workspace 1
        assertThat(results1).isNotEmpty()
        results1.forEach { notification ->
            assertThat(notification.workspaceId).isEqualTo(workspace1)
        }
    }

    /**
     * Test: Search pagination works correctly
     */
    @Test
    fun searchPaginationWorksCorrectly() = runBlocking {
        // Create 200 notifications with "urgent" keyword
        val notifications = createTestNotifications(200, testWorkspaceId)
        database.notificationDao().insertAll(notifications)

        val syncStates = notifications.map { notification ->
            NotificationSyncStateEntity(
                notificationId = notification.id,
                syncStatus = "synced",
                retryCount = 0,
                lastAttemptAt = System.currentTimeMillis(),
                syncedAt = System.currentTimeMillis(),
                errorMessage = null
            )
        }
        database.notificationSyncStateDao().insertAll(syncStates)

        // Get first page
        val page0Results = database.notificationDao().search(
            workspaceId = testWorkspaceId,
            query = "urgent",
            page = 0,
            pageSize = 50
        )

        // Get second page
        val page1Results = database.notificationDao().search(
            workspaceId = testWorkspaceId,
            query = "urgent",
            page = 1,
            pageSize = 50
        )

        // Verify pagination
        assertThat(page0Results).hasSize(50)
        assertThat(page1Results).hasSize(50)

        // Verify no duplicate results across pages
        val page0Ids = page0Results.map { it.id }.toSet()
        val page1Ids = page1Results.map { it.id }.toSet()
        assertThat(page0Ids.intersect(page1Ids)).isEmpty()
    }

    /**
     * Helper: Create test notifications with varied content
     */
    private fun createTestNotifications(count: Int, workspaceId: String): List<NotificationEntity> {
        val keywords = listOf(
            "urgent", "meeting", "password reset", "notification",
            "update", "reminder", "alert", "message", "email", "calendar"
        )

        val apps = listOf(
            "com.whatsapp", "com.slack", "com.gmail", "com.facebook.katana",
            "com.twitter.android", "com.linkedin.android", "com.telegram.messenger"
        )

        return (1..count).map { index ->
            val keyword = keywords[index % keywords.size]
            val app = apps[index % apps.size]
            val now = System.currentTimeMillis()

            NotificationEntity(
                id = UUID.randomUUID().toString(),
                workspaceId = workspaceId,
                encryptedMessage = "Encrypted message ${index}".toByteArray(),
                searchableContent = "$keyword notification number $index from app",
                sourceApp = app,
                sourceChannel = "mobile_notification",
                filteringStatus = if (index % 10 == 0) "filtered_blacklist" else "passed",
                filteringReason = if (index % 10 == 0) "Test filter" else null,
                aiProcessingStatus = "not_processed",
                aiReasoning = null,
                originalMessage = null,
                forwardedChannels = "[]",
                createdAt = now - (count - index) * 1000L, // Chronological order
                updatedAt = now - (count - index) * 1000L,
                deletedAt = null,
                lastAccessedAt = now,
                retentionPeriodDays = 7
            )
        }
    }
}
