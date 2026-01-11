package com.daylink.app.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.dao.IssueDao
import com.daylink.app.data.local.entities.IssueEntity
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.enums.IssueQueue
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.Severity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class IssueDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var issueDao: IssueDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).build()
        issueDao = database.issueDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertAndQueryIssue() = runTest {
        // Arrange
        val issue = IssueEntity(
            id = "issue-1",
            workspaceId = "workspace-1",
            title = "Test Bug",
            description = "Test Description",
            status = IssueStatus.NEW,
            severity = Severity.HIGH,
            impact = Impact.MEDIUM,
            queue = IssueQueue.BUGS,
            reporterId = "user-1",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )

        // Act
        issueDao.insert(issue)
        val result = issueDao.getById(issue.id).first()

        // Assert
        assertNotNull(result)
        assertEquals(issue.id, result.id)
        assertEquals(issue.title, result.title)
        assertEquals(issue.status, result.status)
    }

    @Test
    fun getByWorkspaceReturnsWorkspaceIssues() = runTest {
        // Arrange
        val workspaceId = "workspace-1"
        val issue1 = IssueEntity(
            id = "issue-1",
            workspaceId = workspaceId,
            title = "Issue 1",
            description = "Description 1",
            status = IssueStatus.NEW,
            severity = Severity.HIGH,
            impact = Impact.MEDIUM,
            queue = IssueQueue.BUGS,
            reporterId = "user-1",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )
        val issue2 = IssueEntity(
            id = "issue-2",
            workspaceId = workspaceId,
            title = "Issue 2",
            description = "Description 2",
            status = IssueStatus.TRIAGED,
            severity = Severity.MEDIUM,
            impact = Impact.LOW,
            queue = IssueQueue.SUPPORT_REQUESTS,
            reporterId = "user-2",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )
        val issue3 = IssueEntity(
            id = "issue-3",
            workspaceId = "workspace-2",
            title = "Issue 3",
            description = "Description 3",
            status = IssueStatus.NEW,
            severity = Severity.LOW,
            impact = Impact.LOW,
            queue = IssueQueue.BUGS,
            reporterId = "user-1",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )

        // Act
        issueDao.insert(issue1)
        issueDao.insert(issue2)
        issueDao.insert(issue3)
        val results = issueDao.getByWorkspace(workspaceId).first()

        // Assert
        assertEquals(2, results.size)
        assertTrue(results.all { it.workspaceId == workspaceId })
    }

    @Test
    fun getByQueueFiltersCorrectly() = runTest {
        // Arrange
        val workspaceId = "workspace-1"
        val issue1 = IssueEntity(
            id = "issue-1",
            workspaceId = workspaceId,
            title = "Bug Issue",
            description = "Bug Description",
            status = IssueStatus.NEW,
            severity = Severity.HIGH,
            impact = Impact.MEDIUM,
            queue = IssueQueue.BUGS,
            reporterId = "user-1",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )
        val issue2 = IssueEntity(
            id = "issue-2",
            workspaceId = workspaceId,
            title = "Support Issue",
            description = "Support Description",
            status = IssueStatus.NEW,
            severity = Severity.MEDIUM,
            impact = Impact.LOW,
            queue = IssueQueue.SUPPORT_REQUESTS,
            reporterId = "user-2",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )

        // Act
        issueDao.insert(issue1)
        issueDao.insert(issue2)
        val bugsResults = issueDao.getByQueue(workspaceId, IssueQueue.BUGS).first()
        val supportResults = issueDao.getByQueue(workspaceId, IssueQueue.SUPPORT_REQUESTS).first()

        // Assert
        assertEquals(1, bugsResults.size)
        assertEquals(IssueQueue.BUGS, bugsResults[0].queue)
        assertEquals(1, supportResults.size)
        assertEquals(IssueQueue.SUPPORT_REQUESTS, supportResults[0].queue)
    }

    @Test
    fun updateIssueUpdatesFields() = runTest {
        // Arrange
        val issue = IssueEntity(
            id = "issue-1",
            workspaceId = "workspace-1",
            title = "Original Title",
            description = "Original Description",
            status = IssueStatus.NEW,
            severity = Severity.MEDIUM,
            impact = Impact.MEDIUM,
            queue = IssueQueue.BUGS,
            reporterId = "user-1",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )
        issueDao.insert(issue)

        // Act
        val updatedIssue = issue.copy(
            title = "Updated Title",
            status = IssueStatus.TRIAGED,
            severity = Severity.CRITICAL,
            impact = Impact.HIGH,
            assigneeId = "user-2",
            updatedAt = Instant.now()
        )
        issueDao.update(updatedIssue)
        val result = issueDao.getById(issue.id).first()

        // Assert
        assertNotNull(result)
        assertEquals("Updated Title", result.title)
        assertEquals(IssueStatus.TRIAGED, result.status)
        assertEquals(Severity.CRITICAL, result.severity)
        assertEquals(Impact.HIGH, result.impact)
        assertEquals("user-2", result.assigneeId)
    }

    @Test
    fun deleteIssueRemovesFromDatabase() = runTest {
        // Arrange
        val issue = IssueEntity(
            id = "issue-1",
            workspaceId = "workspace-1",
            title = "Test Bug",
            description = "Test Description",
            status = IssueStatus.NEW,
            severity = Severity.HIGH,
            impact = Impact.MEDIUM,
            queue = IssueQueue.BUGS,
            reporterId = "user-1",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )
        issueDao.insert(issue)

        // Act
        issueDao.delete(issue)
        val result = issueDao.getById(issue.id).first()

        // Assert
        assertNull(result)
    }

    @Test
    fun filterByStatusReturnsCorrectIssues() = runTest {
        // Arrange
        val workspaceId = "workspace-1"
        val issue1 = IssueEntity(
            id = "issue-1",
            workspaceId = workspaceId,
            title = "New Issue",
            description = "Description",
            status = IssueStatus.NEW,
            severity = Severity.HIGH,
            impact = Impact.MEDIUM,
            queue = IssueQueue.BUGS,
            reporterId = "user-1",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )
        val issue2 = IssueEntity(
            id = "issue-2",
            workspaceId = workspaceId,
            title = "Triaged Issue",
            description = "Description",
            status = IssueStatus.TRIAGED,
            severity = Severity.MEDIUM,
            impact = Impact.LOW,
            queue = IssueQueue.BUGS,
            reporterId = "user-2",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )

        // Act
        issueDao.insert(issue1)
        issueDao.insert(issue2)
        val newIssues = issueDao.filterByStatus(workspaceId, IssueStatus.NEW).first()

        // Assert
        assertEquals(1, newIssues.size)
        assertEquals(IssueStatus.NEW, newIssues[0].status)
    }

    @Test
    fun filterBySeverityReturnsCorrectIssues() = runTest {
        // Arrange
        val workspaceId = "workspace-1"
        val issue1 = IssueEntity(
            id = "issue-1",
            workspaceId = workspaceId,
            title = "Critical Issue",
            description = "Description",
            status = IssueStatus.NEW,
            severity = Severity.CRITICAL,
            impact = Impact.HIGH,
            queue = IssueQueue.BUGS,
            reporterId = "user-1",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )
        val issue2 = IssueEntity(
            id = "issue-2",
            workspaceId = workspaceId,
            title = "Low Severity Issue",
            description = "Description",
            status = IssueStatus.NEW,
            severity = Severity.LOW,
            impact = Impact.LOW,
            queue = IssueQueue.BUGS,
            reporterId = "user-2",
            assigneeId = null,
            taskId = null,
            createdAt = Instant.now(),
            updatedAt = Instant.now()
        )

        // Act
        issueDao.insert(issue1)
        issueDao.insert(issue2)
        val criticalIssues = issueDao.filterBySeverity(workspaceId, Severity.CRITICAL).first()

        // Assert
        assertEquals(1, criticalIssues.size)
        assertEquals(Severity.CRITICAL, criticalIssues[0].severity)
    }

    @Test
    fun indexPerformanceOnWorkspaceQuery() = runTest {
        // Arrange - Insert 100 issues across different workspaces
        val issues = (1..100).map { i ->
            IssueEntity(
                id = "issue-$i",
                workspaceId = if (i % 3 == 0) "workspace-1" else "workspace-other",
                title = "Issue $i",
                description = "Description $i",
                status = IssueStatus.NEW,
                severity = Severity.MEDIUM,
                impact = Impact.MEDIUM,
                queue = IssueQueue.BUGS,
                reporterId = "user-1",
                assigneeId = null,
                taskId = null,
                createdAt = Instant.now(),
                updatedAt = Instant.now()
            )
        }
        issues.forEach { issueDao.insert(it) }

        // Act - Query should be fast due to workspace_id index
        val startTime = System.currentTimeMillis()
        val results = issueDao.getByWorkspace("workspace-1").first()
        val endTime = System.currentTimeMillis()

        // Assert - Should return correct results quickly (indexed query)
        val expectedCount = issues.count { it.workspaceId == "workspace-1" }
        assertEquals(expectedCount, results.size)

        // Query should complete in reasonable time (< 100ms even with 100 rows)
        val queryTime = endTime - startTime
        assertTrue(queryTime < 100, "Query took ${queryTime}ms, expected < 100ms")
    }
}
