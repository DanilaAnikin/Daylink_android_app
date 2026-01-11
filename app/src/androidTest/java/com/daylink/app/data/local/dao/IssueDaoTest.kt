package com.daylink.app.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.entities.IssueEntity
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.local.enums.IssueQueue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * T024: IssueDaoTest.kt - Integration test for IssueDao workspace filtering
 *
 * Tests workspace-scoped data isolation for issues module. Verifies that issues
 * are properly filtered by workspace_id with no cross-workspace data leakage.
 *
 * **CRITICAL**: These tests MUST FAIL initially if workspace_id foreign key
 * hasn't been added to IssueEntity yet. This is Test-First Development per
 * Constitution - tests written BEFORE implementation.
 *
 * **Test Coverage**:
 * - getByWorkspace() filters by workspace_id correctly
 * - getByQueue() filters by workspace_id AND queue
 * - getByStatus() filters by workspace_id AND status
 * - getBySeverity() filters by workspace_id AND severity
 * - getByAssignee() filters by workspace_id AND assignee_id
 * - Empty workspace returns empty list (not null)
 * - Overlapping issue titles in different workspaces
 * - No cross-workspace data leakage
 *
 * **Acceptance Criteria** (User Story 1):
 * - AC-007: 100% workspace-scoped data isolation for issues
 * - AC-008: Issues from Workspace A never appear in Workspace B queries
 *
 * Feature: 019-implement-frontend-workspace
 * Phase: 3 (User Story 1 - Workspace Switcher Navigation)
 * Priority: P (Primary - blocking task)
 */
@RunWith(AndroidJUnit4::class)
class IssueDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var issueDao: IssueDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        issueDao = database.issueDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    // ========================================
    // T024: WORKSPACE FILTERING TESTS
    // ========================================

    /**
     * T024 Test Case 1: getByWorkspace() filters by workspace_id correctly
     *
     * Expected: Issues from Workspace A should NOT appear when querying Workspace B.
     * This verifies 100% data isolation between workspaces (AC-007).
     *
     * **WILL FAIL**: If workspace_id foreign key not added to IssueEntity yet.
     */
    @Test
    fun test_getByWorkspace_filtersCorrectly_noDataLeakage() = runTest {
        // Given: Create issues in Workspace A and Workspace B
        val workspaceA = "workspace-a"
        val workspaceB = "workspace-b"

        val issuesA = listOf(
            createTestIssueEntity(id = "issue-a1", workspaceId = workspaceA, title = "Bug A1"),
            createTestIssueEntity(id = "issue-a2", workspaceId = workspaceA, title = "Bug A2"),
            createTestIssueEntity(id = "issue-a3", workspaceId = workspaceA, title = "Bug A3")
        )

        val issuesB = listOf(
            createTestIssueEntity(id = "issue-b1", workspaceId = workspaceB, title = "Bug B1"),
            createTestIssueEntity(id = "issue-b2", workspaceId = workspaceB, title = "Bug B2")
        )

        // Insert all issues
        issueDao.insertAll(issuesA + issuesB)

        // When: Query issues for Workspace A
        val resultA = issueDao.getByWorkspace(workspaceA).first()

        // Then: Should return ONLY Workspace A issues (AC-007: 100% data isolation)
        assertEquals(
            "Workspace A should have exactly 3 issues",
            3,
            resultA.size
        )
        assertTrue(
            "All issues should belong to Workspace A",
            resultA.all { it.workspaceId == workspaceA }
        )
        assertTrue(
            "Should contain Bug A1",
            resultA.any { it.title == "Bug A1" }
        )
        assertTrue(
            "Should contain Bug A2",
            resultA.any { it.title == "Bug A2" }
        )
        assertTrue(
            "Should contain Bug A3",
            resultA.any { it.title == "Bug A3" }
        )

        // Critical: Verify NO issues from Workspace B appear in Workspace A
        assertTrue(
            "Workspace A should NOT contain Bug B1 (data leakage check)",
            resultA.none { it.title == "Bug B1" }
        )
        assertTrue(
            "Workspace A should NOT contain Bug B2 (data leakage check)",
            resultA.none { it.title == "Bug B2" }
        )

        // When: Query issues for Workspace B
        val resultB = issueDao.getByWorkspace(workspaceB).first()

        // Then: Should return ONLY Workspace B issues
        assertEquals(
            "Workspace B should have exactly 2 issues",
            2,
            resultB.size
        )
        assertTrue(
            "All issues should belong to Workspace B",
            resultB.all { it.workspaceId == workspaceB }
        )

        // Critical: Verify NO issues from Workspace A appear in Workspace B
        assertTrue(
            "Workspace B should NOT contain Bug A1 (data leakage check)",
            resultB.none { it.title == "Bug A1" }
        )
        assertTrue(
            "Workspace B should NOT contain Bug A2 (data leakage check)",
            resultB.none { it.title == "Bug A2" }
        )
        assertTrue(
            "Workspace B should NOT contain Bug A3 (data leakage check)",
            resultB.none { it.title == "Bug A3" }
        )
    }

    /**
     * T024 Test Case 2: getByQueue() filters by workspace AND queue
     *
     * Expected: Should only return issues matching BOTH workspace_id AND queue.
     */
    @Test
    fun test_getByQueue_filtersCorrectly() = runTest {
        // Given: Create issues in Workspace A with different queues
        val workspaceA = "workspace-a"
        val workspaceB = "workspace-b"

        val issuesA = listOf(
            createTestIssueEntity(
                id = "i-a1",
                workspaceId = workspaceA,
                queue = IssueQueue.BUGS
            ),
            createTestIssueEntity(
                id = "i-a2",
                workspaceId = workspaceA,
                queue = IssueQueue.SUPPORT
            ),
            createTestIssueEntity(
                id = "i-a3",
                workspaceId = workspaceA,
                queue = IssueQueue.BUGS
            )
        )

        // Create issue in Workspace B with BUGS queue (should not appear in Workspace A query)
        val issueB = createTestIssueEntity(
            id = "i-b1",
            workspaceId = workspaceB,
            queue = IssueQueue.BUGS
        )

        issueDao.insertAll(issuesA + issueB)

        // When: Query Workspace A for BUGS queue
        val result = issueDao.getByQueue(workspaceA, IssueQueue.BUGS.name).first()

        // Then: Should return only BUGS issues from Workspace A
        assertEquals("Workspace A should have 2 BUGS issues", 2, result.size)
        assertTrue(
            "All issues should belong to Workspace A",
            result.all { it.workspaceId == workspaceA }
        )
        assertTrue(
            "All issues should be in BUGS queue",
            result.all { it.queue == IssueQueue.BUGS }
        )

        // Critical: Verify Workspace B's BUGS issue is NOT included
        assertTrue(
            "Should NOT include Workspace B's BUGS issue (data leakage check)",
            result.none { it.id == "i-b1" }
        )
    }

    /**
     * T024 Test Case 3: getByStatus() filters by workspace AND status
     *
     * Expected: Should only return issues matching BOTH workspace_id AND status.
     */
    @Test
    fun test_getByStatus_filtersCorrectly() = runTest {
        // Given: Create issues in different workspaces with different statuses
        val workspaceA = "workspace-a"
        val workspaceB = "workspace-b"

        val issuesA = listOf(
            createTestIssueEntity(
                id = "i-a1",
                workspaceId = workspaceA,
                status = IssueStatus.NEW
            ),
            createTestIssueEntity(
                id = "i-a2",
                workspaceId = workspaceA,
                status = IssueStatus.TRIAGED
            ),
            createTestIssueEntity(
                id = "i-a3",
                workspaceId = workspaceA,
                status = IssueStatus.NEW
            )
        )

        val issueB = createTestIssueEntity(
            id = "i-b1",
            workspaceId = workspaceB,
            status = IssueStatus.NEW
        )

        issueDao.insertAll(issuesA + issueB)

        // When: Query Workspace A for NEW issues
        val result = issueDao.getByStatus(workspaceA, IssueStatus.NEW.name).first()

        // Then: Should return only NEW issues from Workspace A
        assertEquals("Workspace A should have 2 NEW issues", 2, result.size)
        assertTrue(
            "All issues should belong to Workspace A",
            result.all { it.workspaceId == workspaceA }
        )
        assertTrue(
            "All issues should have NEW status",
            result.all { it.status == IssueStatus.NEW }
        )

        // Critical: Verify Workspace B's NEW issue is NOT included
        assertTrue(
            "Should NOT include Workspace B's NEW issue",
            result.none { it.id == "i-b1" }
        )
    }

    /**
     * T024 Test Case 4: getBySeverity() filters by workspace AND severity
     *
     * Expected: Should only return issues matching BOTH workspace_id AND severity.
     */
    @Test
    fun test_getBySeverity_filtersCorrectly() = runTest {
        // Given: Create issues with different severities
        val workspaceA = "workspace-a"
        val workspaceB = "workspace-b"

        val issuesA = listOf(
            createTestIssueEntity(
                id = "i-a1",
                workspaceId = workspaceA,
                severity = Severity.CRITICAL
            ),
            createTestIssueEntity(
                id = "i-a2",
                workspaceId = workspaceA,
                severity = Severity.LOW
            ),
            createTestIssueEntity(
                id = "i-a3",
                workspaceId = workspaceA,
                severity = Severity.CRITICAL
            )
        )

        val issueB = createTestIssueEntity(
            id = "i-b1",
            workspaceId = workspaceB,
            severity = Severity.CRITICAL
        )

        issueDao.insertAll(issuesA + issueB)

        // When: Query Workspace A for CRITICAL severity
        val result = issueDao.getBySeverity(workspaceA, Severity.CRITICAL.name).first()

        // Then: Should return only CRITICAL issues from Workspace A
        assertEquals("Workspace A should have 2 CRITICAL issues", 2, result.size)
        assertTrue(
            "All issues should belong to Workspace A",
            result.all { it.workspaceId == workspaceA }
        )
        assertTrue(
            "All issues should have CRITICAL severity",
            result.all { it.severity == Severity.CRITICAL }
        )

        // Critical: Verify Workspace B's CRITICAL issue is NOT included
        assertTrue(
            "Should NOT include Workspace B's CRITICAL issue",
            result.none { it.id == "i-b1" }
        )
    }

    /**
     * T024 Test Case 5: getByAssignee() filters by workspace AND assignee
     *
     * Expected: Should only return issues matching BOTH workspace_id AND assignee_id.
     */
    @Test
    fun test_getByAssignee_filtersCorrectly() = runTest {
        // Given: Create issues assigned to different users
        val workspaceA = "workspace-a"
        val workspaceB = "workspace-b"
        val assigneeAlice = "user-alice"
        val assigneeBob = "user-bob"

        val issuesA = listOf(
            createTestIssueEntity(
                id = "i-a1",
                workspaceId = workspaceA,
                assigneeId = assigneeAlice
            ),
            createTestIssueEntity(
                id = "i-a2",
                workspaceId = workspaceA,
                assigneeId = assigneeBob
            ),
            createTestIssueEntity(
                id = "i-a3",
                workspaceId = workspaceA,
                assigneeId = assigneeAlice
            )
        )

        // Issue in Workspace B assigned to Alice (should NOT appear in Workspace A query)
        val issueB = createTestIssueEntity(
            id = "i-b1",
            workspaceId = workspaceB,
            assigneeId = assigneeAlice
        )

        issueDao.insertAll(issuesA + issueB)

        // When: Query Workspace A for Alice's issues
        val result = issueDao.getByAssignee(workspaceA, assigneeAlice).first()

        // Then: Should return only Alice's issues from Workspace A
        assertEquals("Workspace A should have 2 issues assigned to Alice", 2, result.size)
        assertTrue(
            "All issues should belong to Workspace A",
            result.all { it.workspaceId == workspaceA }
        )
        assertTrue(
            "All issues should be assigned to Alice",
            result.all { it.assigneeId == assigneeAlice }
        )

        // Critical: Verify Workspace B's Alice issue is NOT included
        assertTrue(
            "Should NOT include Workspace B's Alice issue (workspace isolation)",
            result.none { it.id == "i-b1" }
        )
    }

    /**
     * T024 Test Case 6: Empty workspace returns empty list (not null)
     *
     * Expected: Querying a workspace with no issues should return empty list, not null.
     */
    @Test
    fun test_getByWorkspace_emptyWorkspaceReturnsEmptyList() = runTest {
        // Given: Create issue in Workspace A only
        val workspaceA = "workspace-a"
        val workspaceB = "workspace-b-empty"

        val issueA = createTestIssueEntity(id = "issue-a", workspaceId = workspaceA)
        issueDao.insert(issueA)

        // When: Query empty Workspace B
        val result = issueDao.getByWorkspace(workspaceB).first()

        // Then: Should return empty list (not null)
        assertNotNull("Result should not be null", result)
        assertEquals("Empty workspace should return empty list", 0, result.size)
        assertTrue("Result should be empty list", result.isEmpty())
    }

    /**
     * T024 Test Case 7: Multiple workspaces with overlapping issue titles
     *
     * Expected: Issues with same title in different workspaces should be isolated.
     */
    @Test
    fun test_getByWorkspace_overlappingIssueTitles() = runTest {
        // Given: Create issues with SAME title in different workspaces
        val workspaceA = "workspace-a"
        val workspaceB = "workspace-b"
        val issueTitle = "Login button not working"

        val issueA = createTestIssueEntity(
            id = "issue-a-common",
            workspaceId = workspaceA,
            title = issueTitle
        )
        val issueB = createTestIssueEntity(
            id = "issue-b-common",
            workspaceId = workspaceB,
            title = issueTitle
        )

        issueDao.insert(issueA)
        issueDao.insert(issueB)

        // When: Query Workspace A
        val resultA = issueDao.getByWorkspace(workspaceA).first()

        // Then: Should return only Workspace A's issue (even though titles match)
        assertEquals("Workspace A should have 1 issue", 1, resultA.size)
        assertEquals(
            "Should be Workspace A's issue ID",
            "issue-a-common",
            resultA.first().id
        )
        assertEquals(
            "Should belong to Workspace A",
            workspaceA,
            resultA.first().workspaceId
        )

        // When: Query Workspace B
        val resultB = issueDao.getByWorkspace(workspaceB).first()

        // Then: Should return only Workspace B's issue
        assertEquals("Workspace B should have 1 issue", 1, resultB.size)
        assertEquals(
            "Should be Workspace B's issue ID",
            "issue-b-common",
            resultB.first().id
        )
        assertEquals(
            "Should belong to Workspace B",
            workspaceB,
            resultB.first().workspaceId
        )
    }

    /**
     * T024 Test Case 8: getNewIssues() filters by workspace (triage workflow)
     *
     * Expected: Only NEW issues from specified workspace should be returned.
     */
    @Test
    fun test_getNewIssues_filtersCorrectly() = runTest {
        // Given: Create NEW and TRIAGED issues across workspaces
        val workspaceA = "workspace-a"
        val workspaceB = "workspace-b"

        val issuesA = listOf(
            createTestIssueEntity(
                id = "i-a1",
                workspaceId = workspaceA,
                status = IssueStatus.NEW
            ),
            createTestIssueEntity(
                id = "i-a2",
                workspaceId = workspaceA,
                status = IssueStatus.TRIAGED
            ),
            createTestIssueEntity(
                id = "i-a3",
                workspaceId = workspaceA,
                status = IssueStatus.NEW
            )
        )

        val issueB = createTestIssueEntity(
            id = "i-b1",
            workspaceId = workspaceB,
            status = IssueStatus.NEW
        )

        issueDao.insertAll(issuesA + issueB)

        // When: Query Workspace A for NEW issues (triage workflow)
        val result = issueDao.getNewIssues(workspaceA).first()

        // Then: Should return only NEW issues from Workspace A
        assertEquals("Workspace A should have 2 NEW issues", 2, result.size)
        assertTrue(
            "All issues should belong to Workspace A",
            result.all { it.workspaceId == workspaceA }
        )
        assertTrue(
            "All issues should have NEW status",
            result.all { it.status == IssueStatus.NEW }
        )

        // Critical: Verify Workspace B's NEW issue is NOT included
        assertTrue(
            "Should NOT include Workspace B's NEW issue",
            result.none { it.id == "i-b1" }
        )
    }

    // ========================================
    // TEST HELPERS
    // ========================================

    private fun createTestIssueEntity(
        id: String = "issue-${System.currentTimeMillis()}",
        workspaceId: String = "workspace-default",
        title: String = "Test Issue",
        status: IssueStatus = IssueStatus.NEW,
        severity: Severity = Severity.MEDIUM,
        queue: IssueQueue = IssueQueue.BUGS,
        assigneeId: String? = null
    ): IssueEntity {
        return IssueEntity(
            id = id,
            workspaceId = workspaceId,
            title = title,
            description = "Test issue description",
            status = status,
            severity = severity,
            impact = Impact.MEDIUM,
            queue = queue,
            assigneeId = assigneeId,
            reportedBy = "user-reporter",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }
}
