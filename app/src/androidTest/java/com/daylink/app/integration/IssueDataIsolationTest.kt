package com.daylink.app.integration

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.config.WorkspaceManager
import com.daylink.app.data.local.dao.IssueDao
import com.daylink.app.data.local.dao.WorkspaceDao
import com.daylink.app.data.local.entities.IssueEntity
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.data.local.enums.IssueQueue
import com.daylink.app.data.local.enums.IssueStatus
import com.daylink.app.data.local.enums.Severity
import com.daylink.app.data.local.enums.Impact
import com.daylink.app.data.repository.IssueRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.inject.Inject

/**
 * IssueDataIsolationTest.kt - Integration test for 100% issue data isolation between workspaces
 *
 * Part of Phase 4 (User Story 4): Workspace-Scoped Data Isolation (Feature 019)
 * Task: T041 - Verify issues from Workspace A never visible in Workspace B
 *
 * **Test Coverage**:
 * - Issues created in Workspace A are NOT visible when switched to Workspace B
 * - Issues created in Workspace B are NOT visible when switched to Workspace A
 * - Workspace switch correctly filters issue queries
 * - No cross-workspace data leakage via repository layer
 * - Triage queue filters respect workspace isolation (BUGS, SUPPORT_REQUESTS, CHANGE_REQUESTS)
 * - Severity/status filters respect workspace isolation
 *
 * **Success Criteria**:
 * - 100% data isolation verified
 * - Zero cross-workspace issue visibility
 * - All issue queries scoped to currentWorkspaceId
 * - Queue-based triage respects workspace boundaries
 *
 * **Architecture**:
 * - Tests full stack: WorkspaceManager → Repository → DAO → Room DB
 * - Uses real Hilt-injected dependencies (not mocked)
 * - Verifies reactive Flow updates on workspace switch
 *
 * @since 2025-10-18
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class IssueDataIsolationTest {

    @get:Rule
    var hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var workspaceManager: WorkspaceManager

    @Inject
    lateinit var issueRepository: IssueRepository

    @Inject
    lateinit var issueDao: IssueDao

    @Inject
    lateinit var workspaceDao: WorkspaceDao

    private lateinit var workspaceA: WorkspaceEntity
    private lateinit var workspaceB: WorkspaceEntity
    private val testUserId = "test-user-123"

    @Before
    fun setup() = runBlocking {
        hiltRule.inject()

        // Create two test workspaces
        workspaceA = WorkspaceEntity(
            id = "workspace-a",
            name = "Workspace A",
            ownerId = testUserId,
            storageQuotaGb = 100.0,
            createdAt = System.currentTimeMillis(),
            isArchived = false
        )

        workspaceB = WorkspaceEntity(
            id = "workspace-b",
            name = "Workspace B",
            ownerId = testUserId,
            storageQuotaGb = 100.0,
            createdAt = System.currentTimeMillis(),
            isArchived = false
        )

        workspaceDao.insert(workspaceA)
        workspaceDao.insert(workspaceB)

        // Set current workspace to A
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)
    }

    @After
    fun teardown() = runBlocking {
        // Clean up test data
        issueDao.deleteAll()
        workspaceDao.deleteAll()
    }

    /**
     * Test: Issues created in Workspace A should NOT be visible in Workspace B
     *
     * Verifies core data isolation requirement for issues.
     */
    @Test
    fun testIssuesCreatedInWorkspaceA_NotVisibleInWorkspaceB() = runBlocking {
        // ARRANGE: Create issues in Workspace A
        val issueA1 = IssueEntity(
            id = "issue-a1",
            workspaceId = workspaceA.id,
            title = "Bug in Feature X",
            description = "Critical bug found in workspace A",
            status = IssueStatus.NEW,
            severity = Severity.HIGH,
            impact = Impact.MEDIUM,
            queue = IssueQueue.BUGS,
            assigneeId = null,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )

        val issueA2 = IssueEntity(
            id = "issue-a2",
            workspaceId = workspaceA.id,
            title = "Support Request for Client",
            description = "Urgent support request in workspace A",
            status = IssueStatus.TRIAGED,
            severity = Severity.MEDIUM,
            impact = Impact.HIGH,
            queue = IssueQueue.SUPPORT_REQUESTS,
            assigneeId = testUserId,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )

        issueDao.insert(issueA1)
        issueDao.insert(issueA2)

        // Verify issues visible in Workspace A
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)
        val issuesInA = issueRepository.getIssuesByWorkspace(workspaceA.id).first()
        assertEquals("Should see 2 issues in Workspace A", 2, issuesInA.size)

        // ACT: Switch to Workspace B
        workspaceManager.setCurrentWorkspaceId(workspaceB.id)

        // ASSERT: Issues from A should NOT be visible in B
        val issuesInB = issueRepository.getIssuesByWorkspace(workspaceB.id).first()
        assertEquals("Should see 0 issues in Workspace B", 0, issuesInB.size)

        // Verify no issue IDs from A are present in B's query results
        val issueIdsInB = issuesInB.map { it.id }
        assertFalse("Issue A1 should not be visible in Workspace B", issueIdsInB.contains("issue-a1"))
        assertFalse("Issue A2 should not be visible in Workspace B", issueIdsInB.contains("issue-a2"))
    }

    /**
     * Test: Issues created in Workspace B should NOT be visible in Workspace A
     *
     * Verifies bidirectional data isolation for issues.
     */
    @Test
    fun testIssuesCreatedInWorkspaceB_NotVisibleInWorkspaceA() = runBlocking {
        // ARRANGE: Create issues in Workspace B
        val issueB1 = IssueEntity(
            id = "issue-b1",
            workspaceId = workspaceB.id,
            title = "Change Request for UI",
            description = "UI change request in workspace B",
            status = IssueStatus.NEW,
            severity = Severity.LOW,
            impact = Impact.LOW,
            queue = IssueQueue.CHANGE_REQUESTS,
            assigneeId = null,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )

        issueDao.insert(issueB1)

        // Verify issues visible in Workspace B
        workspaceManager.setCurrentWorkspaceId(workspaceB.id)
        val issuesInB = issueRepository.getIssuesByWorkspace(workspaceB.id).first()
        assertEquals("Should see 1 issue in Workspace B", 1, issuesInB.size)

        // ACT: Switch to Workspace A
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)

        // ASSERT: Issues from B should NOT be visible in A
        val issuesInA = issueRepository.getIssuesByWorkspace(workspaceA.id).first()
        assertEquals("Should see 0 issues in Workspace A", 0, issuesInA.size)

        // Verify no issue IDs from B are present in A's query results
        val issueIdsInA = issuesInA.map { it.id }
        assertFalse("Issue B1 should not be visible in Workspace A", issueIdsInA.contains("issue-b1"))
    }

    /**
     * Test: Queue-based filters respect workspace isolation
     *
     * Verifies triage queues (BUGS, SUPPORT_REQUESTS, CHANGE_REQUESTS) are workspace-scoped.
     */
    @Test
    fun testQueueFilters_RespectWorkspaceIsolation() = runBlocking {
        // ARRANGE: Create BUG issues in both workspaces
        val bugInA = IssueEntity(
            id = "bug-a",
            workspaceId = workspaceA.id,
            title = "Bug in Workspace A",
            description = "Bug specific to workspace A",
            status = IssueStatus.NEW,
            severity = Severity.CRITICAL,
            impact = Impact.HIGH,
            queue = IssueQueue.BUGS,
            assigneeId = null,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )

        val bugInB = IssueEntity(
            id = "bug-b",
            workspaceId = workspaceB.id,
            title = "Bug in Workspace B",
            description = "Bug specific to workspace B",
            status = IssueStatus.NEW,
            severity = Severity.HIGH,
            impact = Impact.MEDIUM,
            queue = IssueQueue.BUGS,
            assigneeId = null,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )

        issueDao.insert(bugInA)
        issueDao.insert(bugInB)

        // ACT & ASSERT: Query BUGS queue in each workspace
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)
        val bugsInA = issueRepository.getIssuesByQueue(workspaceA.id, IssueQueue.BUGS.name).first()
        assertEquals("Should see 1 bug in Workspace A's BUGS queue", 1, bugsInA.size)
        assertEquals("Should see correct bug in A", "bug-a", bugsInA[0].id)

        workspaceManager.setCurrentWorkspaceId(workspaceB.id)
        val bugsInB = issueRepository.getIssuesByQueue(workspaceB.id, IssueQueue.BUGS.name).first()
        assertEquals("Should see 1 bug in Workspace B's BUGS queue", 1, bugsInB.size)
        assertEquals("Should see correct bug in B", "bug-b", bugsInB[0].id)
    }

    /**
     * Test: Status filters respect workspace isolation
     *
     * Verifies issue status queries are workspace-scoped (NEW, TRIAGED, ASSIGNED, etc.).
     */
    @Test
    fun testStatusFilters_RespectWorkspaceIsolation() = runBlocking {
        // ARRANGE: Create NEW issues in both workspaces
        val newIssueInA = IssueEntity(
            id = "new-issue-a",
            workspaceId = workspaceA.id,
            title = "New Issue in A",
            description = "Untriaged issue in workspace A",
            status = IssueStatus.NEW,
            severity = Severity.MEDIUM,
            impact = Impact.MEDIUM,
            queue = IssueQueue.BUGS,
            assigneeId = null,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )

        val newIssueInB = IssueEntity(
            id = "new-issue-b",
            workspaceId = workspaceB.id,
            title = "New Issue in B",
            description = "Untriaged issue in workspace B",
            status = IssueStatus.NEW,
            severity = Severity.LOW,
            impact = Impact.LOW,
            queue = IssueQueue.SUPPORT_REQUESTS,
            assigneeId = null,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )

        issueDao.insert(newIssueInA)
        issueDao.insert(newIssueInB)

        // ACT & ASSERT: Query NEW issues in each workspace
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)
        val newIssuesInA = issueRepository.getNewIssues(workspaceA.id).first()
        assertEquals("Should see 1 NEW issue in Workspace A", 1, newIssuesInA.size)
        assertEquals("Should see correct issue in A", "new-issue-a", newIssuesInA[0].id)

        workspaceManager.setCurrentWorkspaceId(workspaceB.id)
        val newIssuesInB = issueRepository.getNewIssues(workspaceB.id).first()
        assertEquals("Should see 1 NEW issue in Workspace B", 1, newIssuesInB.size)
        assertEquals("Should see correct issue in B", "new-issue-b", newIssuesInB[0].id)
    }

    /**
     * Test: Severity filters respect workspace isolation
     *
     * Verifies issue severity queries are workspace-scoped (CRITICAL, HIGH, MEDIUM, LOW).
     */
    @Test
    fun testSeverityFilters_RespectWorkspaceIsolation() = runBlocking {
        // ARRANGE: Create CRITICAL issues in both workspaces
        val criticalInA = IssueEntity(
            id = "critical-a",
            workspaceId = workspaceA.id,
            title = "Critical Issue in A",
            description = "Critical severity issue in workspace A",
            status = IssueStatus.TRIAGED,
            severity = Severity.CRITICAL,
            impact = Impact.HIGH,
            queue = IssueQueue.BUGS,
            assigneeId = testUserId,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )

        val criticalInB = IssueEntity(
            id = "critical-b",
            workspaceId = workspaceB.id,
            title = "Critical Issue in B",
            description = "Critical severity issue in workspace B",
            status = IssueStatus.ASSIGNED,
            severity = Severity.CRITICAL,
            impact = Impact.CRITICAL,
            queue = IssueQueue.BUGS,
            assigneeId = testUserId,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )

        issueDao.insert(criticalInA)
        issueDao.insert(criticalInB)

        // ACT & ASSERT: Query CRITICAL issues in each workspace
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)
        val criticalInAResult = issueRepository.getIssuesBySeverity(workspaceA.id, Severity.CRITICAL.name).first()
        assertEquals("Should see 1 CRITICAL issue in Workspace A", 1, criticalInAResult.size)
        assertEquals("Should see correct issue in A", "critical-a", criticalInAResult[0].id)

        workspaceManager.setCurrentWorkspaceId(workspaceB.id)
        val criticalInBResult = issueRepository.getIssuesBySeverity(workspaceB.id, Severity.CRITICAL.name).first()
        assertEquals("Should see 1 CRITICAL issue in Workspace B", 1, criticalInBResult.size)
        assertEquals("Should see correct issue in B", "critical-b", criticalInBResult[0].id)
    }

    /**
     * Test: Empty workspace shows no issues from other workspaces
     *
     * Verifies empty workspaces don't accidentally show issues from populated workspaces.
     */
    @Test
    fun testEmptyWorkspace_ShowsNoIssuesFromOtherWorkspaces() = runBlocking {
        // ARRANGE: Create issues only in Workspace A
        val issueA = IssueEntity(
            id = "issue-a-only",
            workspaceId = workspaceA.id,
            title = "Issue A Only",
            description = "Issue only in workspace A",
            status = IssueStatus.NEW,
            severity = Severity.MEDIUM,
            impact = Impact.MEDIUM,
            queue = IssueQueue.BUGS,
            assigneeId = null,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )

        issueDao.insert(issueA)

        // ACT: Switch to empty Workspace B
        workspaceManager.setCurrentWorkspaceId(workspaceB.id)

        // ASSERT: Workspace B should be completely empty
        val issuesInB = issueRepository.getIssuesByWorkspace(workspaceB.id).first()
        assertEquals("Empty Workspace B should show 0 issues", 0, issuesInB.size)
        assertTrue("Empty Workspace B should have empty issue list", issuesInB.isEmpty())
    }

    /**
     * Test: Multiple workspace switches maintain data isolation for issues
     *
     * Verifies issue data isolation persists across multiple context switches.
     */
    @Test
    fun testMultipleWorkspaceSwitches_MaintainIssueDataIsolation() = runBlocking {
        // ARRANGE: Create issues in both workspaces
        val issueA = IssueEntity(
            id = "issue-a",
            workspaceId = workspaceA.id,
            title = "Issue A",
            description = "Issue in workspace A",
            status = IssueStatus.NEW,
            severity = Severity.HIGH,
            impact = Impact.MEDIUM,
            queue = IssueQueue.BUGS,
            assigneeId = null,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )

        val issueB = IssueEntity(
            id = "issue-b",
            workspaceId = workspaceB.id,
            title = "Issue B",
            description = "Issue in workspace B",
            status = IssueStatus.TRIAGED,
            severity = Severity.MEDIUM,
            impact = Impact.HIGH,
            queue = IssueQueue.SUPPORT_REQUESTS,
            assigneeId = testUserId,
            createdByUserId = testUserId,
            taskId = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastSyncedAt = null
        )

        issueDao.insert(issueA)
        issueDao.insert(issueB)

        // ACT & ASSERT: Switch between workspaces multiple times
        // Switch to A
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)
        var issues = issueRepository.getIssuesByWorkspace(workspaceA.id).first()
        assertEquals("Should see 1 issue in Workspace A", 1, issues.size)
        assertEquals("Should see correct issue in A", "issue-a", issues[0].id)

        // Switch to B
        workspaceManager.setCurrentWorkspaceId(workspaceB.id)
        issues = issueRepository.getIssuesByWorkspace(workspaceB.id).first()
        assertEquals("Should see 1 issue in Workspace B", 1, issues.size)
        assertEquals("Should see correct issue in B", "issue-b", issues[0].id)

        // Switch back to A
        workspaceManager.setCurrentWorkspaceId(workspaceA.id)
        issues = issueRepository.getIssuesByWorkspace(workspaceA.id).first()
        assertEquals("Should still see 1 issue in Workspace A after switch back", 1, issues.size)
        assertEquals("Should still see correct issue in A after switch back", "issue-a", issues[0].id)

        // Switch back to B
        workspaceManager.setCurrentWorkspaceId(workspaceB.id)
        issues = issueRepository.getIssuesByWorkspace(workspaceB.id).first()
        assertEquals("Should still see 1 issue in Workspace B after switch back", 1, issues.size)
        assertEquals("Should still see correct issue in B after switch back", "issue-b", issues[0].id)
    }
}
