package com.daylink.app.e2e

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.chat.User
import com.daylink.app.data.chat.UserDao
import com.daylink.app.data.local.dao.WorkspaceDao
import com.daylink.app.data.local.dao.WorkspaceMembershipDao
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.data.local.entities.WorkspaceMembershipEntity
import com.daylink.app.data.local.enums.WorkspaceRole
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.inject.Inject
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * T093: WorkspaceMembersTest - Workspace members screen functionality tests
 *
 * This test suite verifies the workspace members screen shows all members
 * with correct roles, permissions, and filtering capabilities.
 *
 * **Key Test Scenarios**:
 * 1. Workspace members screen shows all members (US6-AC4)
 * 2. Member roles displayed correctly (Owner, Admin, Editor, Viewer)
 * 3. Only owner/admin can add members (US6-AC5)
 * 4. Member search/filter functionality
 * 5. Member list updates when new member added
 *
 * **Requirements**: US6-AC4, US6-AC5 from Feature 019 Phase 9
 *
 * **Architecture**:
 * - Tests WorkspaceMembershipDao for member queries
 * - Tests role-based permission checks
 * - Validates member filtering and search
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class WorkspaceMembersTest {

    @get:Rule
    var hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var database: AppDatabase

    @Inject
    lateinit var workspaceDao: WorkspaceDao

    @Inject
    lateinit var workspaceMembershipDao: WorkspaceMembershipDao

    @Inject
    lateinit var userDao: UserDao

    private val testWorkspaceId = "workspace-test"
    private val ownerId = "owner-123"
    private val adminId = "admin-456"
    private val editorId = "editor-789"
    private val viewerId = "viewer-101"

    @Before
    fun setup() {
        hiltRule.inject()

        // Clear all data before each test
        runBlocking {
            database.clearAllTables()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            database.clearAllTables()
        }
    }

    /**
     * Test 1: Workspace members screen shows all members
     *
     * Acceptance Criteria: US6-AC4
     * - Given workspace has multiple members
     * - When user opens members screen
     * - Then all members are displayed
     */
    @Test
    fun testWorkspaceMembersScreenShowsAllMembers() = runBlocking {
        // Arrange: Create workspace with 4 members (owner, admin, editor, viewer)
        val workspace = createTestWorkspace(testWorkspaceId, "Team Workspace", ownerId)
        workspaceDao.insert(workspace)

        // Create users
        createTestUser(ownerId, "Alice Owner", "alice@example.com")
        createTestUser(adminId, "Bob Admin", "bob@example.com")
        createTestUser(editorId, "Charlie Editor", "charlie@example.com")
        createTestUser(viewerId, "Diana Viewer", "diana@example.com")

        // Create memberships
        createTestMembership(testWorkspaceId, ownerId, WorkspaceRole.OWNER.value)
        createTestMembership(testWorkspaceId, adminId, WorkspaceRole.ADMIN.value)
        createTestMembership(testWorkspaceId, editorId, WorkspaceRole.EDITOR.value)
        createTestMembership(testWorkspaceId, viewerId, WorkspaceRole.VIEWER.value)

        // Act: Get all members for workspace
        val members = workspaceMembershipDao.getMembersByWorkspaceSync(testWorkspaceId)

        // Assert: All 4 members are returned
        assertEquals(4, members.size, "Workspace has 4 members")

        // Verify all user IDs present
        val userIds = members.map { it.userId }
        assertTrue(userIds.contains(ownerId), "Owner is in member list")
        assertTrue(userIds.contains(adminId), "Admin is in member list")
        assertTrue(userIds.contains(editorId), "Editor is in member list")
        assertTrue(userIds.contains(viewerId), "Viewer is in member list")
    }

    /**
     * Test 2: Member roles displayed correctly
     *
     * - Given workspace has members with different roles
     * - When members are loaded
     * - Then each member has correct role (Owner, Admin, Editor, Viewer)
     */
    @Test
    fun testMemberRolesDisplayedCorrectly() = runBlocking {
        // Arrange: Create workspace with members
        val workspace = createTestWorkspace(testWorkspaceId, "Role Test Workspace", ownerId)
        workspaceDao.insert(workspace)

        createTestMembership(testWorkspaceId, ownerId, WorkspaceRole.OWNER.value)
        createTestMembership(testWorkspaceId, adminId, WorkspaceRole.ADMIN.value)
        createTestMembership(testWorkspaceId, editorId, WorkspaceRole.EDITOR.value)
        createTestMembership(testWorkspaceId, viewerId, WorkspaceRole.VIEWER.value)

        // Act: Get individual roles
        val ownerRole = workspaceMembershipDao.getUserRole(testWorkspaceId, ownerId)
        val adminRole = workspaceMembershipDao.getUserRole(testWorkspaceId, adminId)
        val editorRole = workspaceMembershipDao.getUserRole(testWorkspaceId, editorId)
        val viewerRole = workspaceMembershipDao.getUserRole(testWorkspaceId, viewerId)

        // Assert: Roles are correct
        assertEquals(WorkspaceRole.OWNER.value, ownerRole, "Owner has owner role")
        assertEquals(WorkspaceRole.ADMIN.value, adminRole, "Admin has admin role")
        assertEquals(WorkspaceRole.EDITOR.value, editorRole, "Editor has editor role")
        assertEquals(WorkspaceRole.VIEWER.value, viewerRole, "Viewer has viewer role")
    }

    /**
     * Test 3: Only owner/admin can add members
     *
     * Acceptance Criteria: US6-AC5
     * - Given user's role in workspace
     * - When checking add member permission
     * - Then only owner and admin have permission
     */
    @Test
    fun testOnlyOwnerAdminCanAddMembers() = runBlocking {
        // Arrange: Create workspace with all role types
        val workspace = createTestWorkspace(testWorkspaceId, "Permission Workspace", ownerId)
        workspaceDao.insert(workspace)

        createTestMembership(testWorkspaceId, ownerId, WorkspaceRole.OWNER.value)
        createTestMembership(testWorkspaceId, adminId, WorkspaceRole.ADMIN.value)
        createTestMembership(testWorkspaceId, editorId, WorkspaceRole.EDITOR.value)
        createTestMembership(testWorkspaceId, viewerId, WorkspaceRole.VIEWER.value)

        // Act: Check admin access for each role
        val ownerCanAdd = workspaceMembershipDao.hasAdminAccess(testWorkspaceId, ownerId)
        val adminCanAdd = workspaceMembershipDao.hasAdminAccess(testWorkspaceId, adminId)
        val editorCanAdd = workspaceMembershipDao.hasAdminAccess(testWorkspaceId, editorId)
        val viewerCanAdd = workspaceMembershipDao.hasAdminAccess(testWorkspaceId, viewerId)

        // Assert: Only owner and admin can add members
        assertTrue(ownerCanAdd, "Owner can add members")
        assertTrue(adminCanAdd, "Admin can add members")
        assertFalse(editorCanAdd, "Editor cannot add members")
        assertFalse(viewerCanAdd, "Viewer cannot add members")
    }

    /**
     * Test 4: Member search/filter functionality
     *
     * - Given workspace has multiple members
     * - When user searches for member by name
     * - Then only matching members are shown
     */
    @Test
    fun testMemberSearchFilterFunctionality() = runBlocking {
        // Arrange: Create workspace with members
        val workspace = createTestWorkspace(testWorkspaceId, "Search Workspace", ownerId)
        workspaceDao.insert(workspace)

        createTestUser(ownerId, "Alice Owner", "alice@example.com")
        createTestUser(adminId, "Bob Admin", "bob@example.com")
        createTestUser(editorId, "Alice Editor", "alice2@example.com")

        createTestMembership(testWorkspaceId, ownerId, WorkspaceRole.OWNER.value)
        createTestMembership(testWorkspaceId, adminId, WorkspaceRole.ADMIN.value)
        createTestMembership(testWorkspaceId, editorId, WorkspaceRole.EDITOR.value)

        // Act: Get all members and filter by name (client-side)
        val allMembers = workspaceMembershipDao.getMembersByWorkspaceSync(testWorkspaceId)
        val memberUserIds = allMembers.map { it.userId }

        // Fetch user details
        val users = memberUserIds.mapNotNull { userDao.getUserById(it.toIntOrNull() ?: -1) }

        // Filter users with "Alice" in name
        val filteredUsers = users.filter { it.displayName.contains("Alice", ignoreCase = true) }

        // Assert: Only 2 users match "Alice"
        assertEquals(2, filteredUsers.size, "2 members match 'Alice'")

        val names = filteredUsers.map { it.displayName }.sorted()
        assertEquals(listOf("Alice Editor", "Alice Owner"), names)
    }

    /**
     * Test 5: Member list updates when new member added
     *
     * - Given workspace has existing members
     * - When new member is added
     * - Then member list reflects new member
     */
    @Test
    fun testMemberListUpdatesWhenNewMemberAdded() = runBlocking {
        // Arrange: Create workspace with 2 members
        val workspace = createTestWorkspace(testWorkspaceId, "Update Workspace", ownerId)
        workspaceDao.insert(workspace)

        createTestMembership(testWorkspaceId, ownerId, WorkspaceRole.OWNER.value)
        createTestMembership(testWorkspaceId, adminId, WorkspaceRole.ADMIN.value)

        // Act: Get initial member count
        val initialMembers = workspaceMembershipDao.getMembersByWorkspaceSync(testWorkspaceId)
        val initialCount = initialMembers.size

        // Add new member
        createTestMembership(testWorkspaceId, editorId, WorkspaceRole.EDITOR.value)

        // Get updated member count
        val updatedMembers = workspaceMembershipDao.getMembersByWorkspaceSync(testWorkspaceId)
        val updatedCount = updatedMembers.size

        // Assert: Member count increased by 1
        assertEquals(2, initialCount, "Initially 2 members")
        assertEquals(3, updatedCount, "After adding, 3 members")

        // Verify new member is in list
        val newMember = updatedMembers.find { it.userId == editorId }
        assertNotNull(newMember, "New member found in list")
        assertEquals(WorkspaceRole.EDITOR.value, newMember.role)
    }

    /**
     * Test 6: Member count is accurate
     *
     * - Given workspace has N members
     * - When counting members
     * - Then count equals N
     */
    @Test
    fun testMemberCountIsAccurate() = runBlocking {
        // Arrange: Create workspace with 3 members
        val workspace = createTestWorkspace(testWorkspaceId, "Count Workspace", ownerId)
        workspaceDao.insert(workspace)

        createTestMembership(testWorkspaceId, ownerId, WorkspaceRole.OWNER.value)
        createTestMembership(testWorkspaceId, adminId, WorkspaceRole.ADMIN.value)
        createTestMembership(testWorkspaceId, editorId, WorkspaceRole.EDITOR.value)

        // Act: Count members
        val memberCount = workspaceMembershipDao.countMembers(testWorkspaceId)

        // Assert: Count is 3
        assertEquals(3, memberCount, "Workspace has exactly 3 members")
    }

    /**
     * Test 7: Workspace has exactly one owner
     *
     * - Given workspace is created with owner
     * - When querying owners
     * - Then exactly 1 owner is found
     */
    @Test
    fun testWorkspaceHasExactlyOneOwner() = runBlocking {
        // Arrange: Create workspace with owner and other members
        val workspace = createTestWorkspace(testWorkspaceId, "Owner Workspace", ownerId)
        workspaceDao.insert(workspace)

        createTestMembership(testWorkspaceId, ownerId, WorkspaceRole.OWNER.value)
        createTestMembership(testWorkspaceId, adminId, WorkspaceRole.ADMIN.value)
        createTestMembership(testWorkspaceId, editorId, WorkspaceRole.EDITOR.value)

        // Act: Get owners
        val owners = workspaceMembershipDao.getOwners(testWorkspaceId)

        // Assert: Exactly 1 owner
        assertEquals(1, owners.size, "Workspace has exactly 1 owner")
        assertEquals(ownerId, owners[0].userId, "Owner is correct user")
    }

    /**
     * Test 8: Member role can be updated
     *
     * - Given member has a role in workspace
     * - When role is updated (e.g., editor → admin)
     * - Then member has new role
     */
    @Test
    fun testMemberRoleCanBeUpdated() = runBlocking {
        // Arrange: Create workspace with editor
        val workspace = createTestWorkspace(testWorkspaceId, "Role Update Workspace", ownerId)
        workspaceDao.insert(workspace)

        createTestMembership(testWorkspaceId, ownerId, WorkspaceRole.OWNER.value)
        createTestMembership(testWorkspaceId, editorId, WorkspaceRole.EDITOR.value)

        // Act: Get initial role
        val initialRole = workspaceMembershipDao.getUserRole(testWorkspaceId, editorId)
        assertEquals(WorkspaceRole.EDITOR.value, initialRole, "Initial role is editor")

        // Update role to admin
        val membership = workspaceMembershipDao.getMembershipByWorkspaceAndUser(testWorkspaceId, editorId)
        assertNotNull(membership, "Membership exists")

        val updatedMembership = membership.copy(role = WorkspaceRole.ADMIN.value)
        workspaceMembershipDao.update(updatedMembership)

        // Get updated role
        val newRole = workspaceMembershipDao.getUserRole(testWorkspaceId, editorId)

        // Assert: Role changed to admin
        assertEquals(WorkspaceRole.ADMIN.value, newRole, "Role updated to admin")
    }

    /**
     * Test 9: Viewer has read-only permissions
     *
     * - Given user has viewer role
     * - When checking edit permissions
     * - Then viewer cannot edit
     */
    @Test
    fun testViewerHasReadOnlyPermissions() = runBlocking {
        // Arrange: Create workspace with viewer
        val workspace = createTestWorkspace(testWorkspaceId, "Viewer Workspace", ownerId)
        workspaceDao.insert(workspace)

        createTestMembership(testWorkspaceId, ownerId, WorkspaceRole.OWNER.value)
        createTestMembership(testWorkspaceId, viewerId, WorkspaceRole.VIEWER.value)

        // Act: Check viewer permissions
        val canEdit = workspaceMembershipDao.canEdit(testWorkspaceId, viewerId)
        val hasAdminAccess = workspaceMembershipDao.hasAdminAccess(testWorkspaceId, viewerId)

        // Assert: Viewer has no edit or admin permissions
        assertFalse(canEdit, "Viewer cannot edit")
        assertFalse(hasAdminAccess, "Viewer has no admin access")
    }

    /**
     * Test 10: Member list sorted by join date
     *
     * - Given workspace has members who joined at different times
     * - When loading member list
     * - Then members are sorted by joined_at (oldest first)
     */
    @Test
    fun testMemberListSortedByJoinDate() = runBlocking {
        // Arrange: Create workspace with members joining at different times
        val workspace = createTestWorkspace(testWorkspaceId, "Sort Workspace", ownerId)
        workspaceDao.insert(workspace)

        // Create memberships with different timestamps
        val now = System.currentTimeMillis()

        // Owner joins first (oldest)
        createTestMembershipWithTimestamp(testWorkspaceId, ownerId, WorkspaceRole.OWNER.value, now - 3000)

        // Admin joins second
        createTestMembershipWithTimestamp(testWorkspaceId, adminId, WorkspaceRole.ADMIN.value, now - 2000)

        // Editor joins third (newest)
        createTestMembershipWithTimestamp(testWorkspaceId, editorId, WorkspaceRole.EDITOR.value, now - 1000)

        // Act: Get members (sorted by joined_at ASC in query)
        val members = workspaceMembershipDao.getMembersByWorkspaceSync(testWorkspaceId)

        // Assert: Members are sorted oldest to newest
        assertEquals(3, members.size, "3 members total")
        assertEquals(ownerId, members[0].userId, "Owner joined first")
        assertEquals(adminId, members[1].userId, "Admin joined second")
        assertEquals(editorId, members[2].userId, "Editor joined third")

        // Verify timestamps are in ascending order
        assertTrue(members[0].joinedAt < members[1].joinedAt, "First joined before second")
        assertTrue(members[1].joinedAt < members[2].joinedAt, "Second joined before third")
    }

    // ========== Helper Functions ==========

    private fun createTestWorkspace(
        id: String,
        name: String,
        ownerId: String,
        isArchived: Boolean = false
    ): WorkspaceEntity {
        return WorkspaceEntity(
            id = id,
            name = name,
            storageQuotaGb = 100.0,
            ownerId = ownerId,
            createdAt = System.currentTimeMillis(),
            isArchived = isArchived,
            lastFetchedAt = null
        )
    }

    private suspend fun createTestMembership(
        workspaceId: String,
        userId: String,
        role: String
    ) {
        val membership = WorkspaceMembershipEntity(
            workspaceId = workspaceId,
            userId = userId,
            role = role,
            joinedAt = System.currentTimeMillis()
        )
        workspaceMembershipDao.insert(membership)
    }

    private suspend fun createTestMembershipWithTimestamp(
        workspaceId: String,
        userId: String,
        role: String,
        joinedAt: Long
    ) {
        val membership = WorkspaceMembershipEntity(
            workspaceId = workspaceId,
            userId = userId,
            role = role,
            joinedAt = joinedAt
        )
        workspaceMembershipDao.insert(membership)
    }

    private suspend fun createTestUser(userId: String, displayName: String, email: String) {
        val user = User(
            id = userId.toIntOrNull() ?: 1,
            email = email,
            displayName = displayName,
            createdAt = System.currentTimeMillis()
        )
        userDao.insertUser(user)
    }
}
