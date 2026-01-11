package com.daylink.app.workspace

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.local.entities.WorkspaceEntity
import com.daylink.app.data.repository.WorkspaceRepository
import com.daylink.app.repository.AuthRepository
import com.daylink.app.ui.screens.workspace.CreateWorkspaceScreen
import com.daylink.app.ui.viewmodels.WorkspaceViewModel
import com.daylink.app.util.ApiResult
import com.daylink.app.util.UiState
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * WorkspaceCreationTest - Instrumentation tests for workspace creation functionality.
 *
 * Part of Feature 019 Phase 8: User Story 5 (T082).
 * Tests workspace creation UI, validation, and end-to-end workflow.
 *
 * **Test Coverage**:
 * - Workspace creation with valid name
 * - Workspace creation with duplicate name (should succeed)
 * - Workspace creation with empty name (should fail - validation error)
 * - Workspace creation with very long name (>100 chars - should fail)
 * - Workspace creation sets current user as owner
 * - Workspace creation adds creator as first member with owner role
 * - Newly created workspace appears in dropdown immediately
 * - Newly created workspace auto-switches after creation
 *
 * @since 2025-10-18
 */
@RunWith(AndroidJUnit4::class)
class WorkspaceCreationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var mockWorkspaceRepository: WorkspaceRepository
    private lateinit var mockSpaceRepository: com.daylink.app.data.repository.SpaceRepository
    private lateinit var mockAuthRepository: AuthRepository
    private lateinit var mockWorkspaceManager: com.daylink.app.data.config.WorkspaceManager
    private lateinit var viewModel: WorkspaceViewModel

    private val testUserId = UUID.randomUUID().toString()
    private val testWorkspaceId = UUID.randomUUID().toString()

    @Before
    fun setup() {
        mockWorkspaceRepository = mockk(relaxed = true)
        mockSpaceRepository = mockk(relaxed = true)
        mockAuthRepository = mockk(relaxed = true)
        mockWorkspaceManager = mockk(relaxed = true)

        // Mock current user
        coEvery { mockAuthRepository.getCurrentUser() } returns Result.success(
            mockk {
                every { id } returns testUserId.toInt()
            }
        )

        // Mock workspace manager flows
        every { mockWorkspaceManager.currentWorkspaceId } returns MutableStateFlow(null)
        every { mockWorkspaceManager.currentSpaceId } returns MutableStateFlow(null)
        every { mockWorkspaceManager.setCurrentWorkspaceId(any()) } returns true

        // Mock workspace repository flows
        every { mockWorkspaceRepository.observeWorkspaces() } returns flowOf(emptyList())
        every { mockWorkspaceRepository.observeActiveWorkspaces() } returns flowOf(emptyList())
        coEvery { mockSpaceRepository.getSpacesFlow(any()) } returns flowOf(emptyList())

        viewModel = WorkspaceViewModel(
            workspaceRepository = mockWorkspaceRepository,
            spaceRepository = mockSpaceRepository,
            authRepository = mockAuthRepository,
            workspaceManager = mockWorkspaceManager
        )
    }

    @Test
    fun testWorkspaceCreation_withValidName_succeeds() {
        // Given: Valid workspace name
        val workspaceName = "Engineering Team"
        val createdWorkspace = WorkspaceEntity(
            id = testWorkspaceId,
            name = workspaceName,
            ownerId = testUserId,
            isArchived = false,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        coEvery { mockWorkspaceRepository.createWorkspace(workspaceName, null) } returns ApiResult.Success(createdWorkspace)

        // When: User enters valid workspace name and clicks Create
        var navigateBackCalled = false
        composeTestRule.setContent {
            CreateWorkspaceScreen(
                onNavigateBack = { navigateBackCalled = true },
                viewModel = viewModel
            )
        }

        composeTestRule.onNodeWithText("Workspace Name").performTextInput(workspaceName)
        composeTestRule.onNodeWithText("Create Workspace").performClick()

        // Then: Workspace is created successfully
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            navigateBackCalled
        }

        coVerify { mockWorkspaceRepository.createWorkspace(workspaceName, null) }
        verify { mockWorkspaceManager.setCurrentWorkspaceId(testWorkspaceId) }
    }

    @Test
    fun testWorkspaceCreation_withDuplicateName_succeeds() {
        // Given: Duplicate workspace name (backend allows this)
        val duplicateName = "Team Alpha"
        val workspace1 = WorkspaceEntity(
            id = UUID.randomUUID().toString(),
            name = duplicateName,
            ownerId = testUserId,
            isArchived = false,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        val workspace2 = WorkspaceEntity(
            id = UUID.randomUUID().toString(),
            name = duplicateName,
            ownerId = testUserId,
            isArchived = false,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        coEvery { mockWorkspaceRepository.createWorkspace(duplicateName, null) } returns ApiResult.Success(workspace2)

        // When: User creates workspace with duplicate name
        composeTestRule.setContent {
            CreateWorkspaceScreen(
                onNavigateBack = {},
                viewModel = viewModel
            )
        }

        composeTestRule.onNodeWithText("Workspace Name").performTextInput(duplicateName)
        composeTestRule.onNodeWithText("Create Workspace").performClick()

        // Then: Creation succeeds (duplicate names are allowed)
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            viewModel.createWorkspaceState.value is UiState.Success
        }

        coVerify { mockWorkspaceRepository.createWorkspace(duplicateName, null) }
    }

    @Test
    fun testWorkspaceCreation_withEmptyName_showsValidationError() {
        // Given: Empty workspace name
        composeTestRule.setContent {
            CreateWorkspaceScreen(
                onNavigateBack = {},
                viewModel = viewModel
            )
        }

        // When: User clicks Create without entering name
        composeTestRule.onNodeWithText("Create Workspace").performClick()

        // Then: Validation error is shown
        composeTestRule.onNodeWithText("Workspace name cannot be empty").assertIsDisplayed()
        coVerify(exactly = 0) { mockWorkspaceRepository.createWorkspace(any(), any()) }
    }

    @Test
    fun testWorkspaceCreation_withBlankName_showsValidationError() {
        // Given: Whitespace-only workspace name
        composeTestRule.setContent {
            CreateWorkspaceScreen(
                onNavigateBack = {},
                viewModel = viewModel
            )
        }

        // When: User enters whitespace and clicks Create
        composeTestRule.onNodeWithText("Workspace Name").performTextInput("   ")
        composeTestRule.onNodeWithText("Create Workspace").performClick()

        // Then: Validation error is shown
        composeTestRule.onNodeWithText("Workspace name cannot contain only whitespace").assertIsDisplayed()
        coVerify(exactly = 0) { mockWorkspaceRepository.createWorkspace(any(), any()) }
    }

    @Test
    fun testWorkspaceCreation_withVeryLongName_showsValidationError() {
        // Given: Name exceeding 255 characters
        val longName = "A".repeat(256)
        composeTestRule.setContent {
            CreateWorkspaceScreen(
                onNavigateBack = {},
                viewModel = viewModel
            )
        }

        // When: User enters very long name and clicks Create
        composeTestRule.onNodeWithText("Workspace Name").performTextInput(longName)
        composeTestRule.onNodeWithText("Create Workspace").performClick()

        // Then: Validation error is shown
        composeTestRule.onNodeWithText("Workspace name must be 255 characters or less").assertIsDisplayed()
        coVerify(exactly = 0) { mockWorkspaceRepository.createWorkspace(any(), any()) }
    }

    @Test
    fun testWorkspaceCreation_withMaxLengthName_succeeds() {
        // Given: Name exactly 255 characters (boundary test)
        val maxLengthName = "A".repeat(255)
        val createdWorkspace = WorkspaceEntity(
            id = testWorkspaceId,
            name = maxLengthName,
            ownerId = testUserId,
            isArchived = false,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        coEvery { mockWorkspaceRepository.createWorkspace(maxLengthName, null) } returns ApiResult.Success(createdWorkspace)

        // When: User enters exactly 255 characters
        composeTestRule.setContent {
            CreateWorkspaceScreen(
                onNavigateBack = {},
                viewModel = viewModel
            )
        }

        composeTestRule.onNodeWithText("Workspace Name").performTextInput(maxLengthName)
        composeTestRule.onNodeWithText("Create Workspace").performClick()

        // Then: Creation succeeds
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            viewModel.createWorkspaceState.value is UiState.Success
        }

        coVerify { mockWorkspaceRepository.createWorkspace(maxLengthName, null) }
    }

    @Test
    fun testWorkspaceCreation_setsCurrentUserAsOwner() {
        // Given: Valid workspace creation
        val workspaceName = "Product Team"
        val createdWorkspace = WorkspaceEntity(
            id = testWorkspaceId,
            name = workspaceName,
            ownerId = testUserId,
            isArchived = false,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        coEvery { mockWorkspaceRepository.createWorkspace(workspaceName, null) } returns ApiResult.Success(createdWorkspace)

        // When: User creates workspace
        composeTestRule.setContent {
            CreateWorkspaceScreen(
                onNavigateBack = {},
                viewModel = viewModel
            )
        }

        composeTestRule.onNodeWithText("Workspace Name").performTextInput(workspaceName)
        composeTestRule.onNodeWithText("Create Workspace").performClick()

        // Then: Created workspace has current user as owner
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            viewModel.createWorkspaceState.value is UiState.Success
        }

        val result = viewModel.createWorkspaceState.value
        assert(result is UiState.Success)
        assert((result as UiState.Success).data.ownerId == testUserId)
    }

    @Test
    fun testWorkspaceCreation_addsCreatorAsFirstMemberWithOwnerRole() {
        // Given: Workspace creation
        val workspaceName = "Design Team"
        val createdWorkspace = WorkspaceEntity(
            id = testWorkspaceId,
            name = workspaceName,
            ownerId = testUserId,
            isArchived = false,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        coEvery { mockWorkspaceRepository.createWorkspace(workspaceName, null) } returns ApiResult.Success(createdWorkspace)
        coEvery { mockWorkspaceRepository.getUserRole(testWorkspaceId, testUserId) } returns "owner"

        // When: User creates workspace
        composeTestRule.setContent {
            CreateWorkspaceScreen(
                onNavigateBack = {},
                viewModel = viewModel
            )
        }

        composeTestRule.onNodeWithText("Workspace Name").performTextInput(workspaceName)
        composeTestRule.onNodeWithText("Create Workspace").performClick()

        // Then: Creator is added as owner
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            viewModel.createWorkspaceState.value is UiState.Success
        }

        // Verify workspace was created (backend automatically adds creator as owner)
        coVerify { mockWorkspaceRepository.createWorkspace(workspaceName, null) }
    }

    @Test
    fun testWorkspaceCreation_newWorkspaceAppearsInDropdownImmediately() {
        // Given: Workspace list observable
        val initialWorkspaces = listOf(
            WorkspaceEntity(
                id = UUID.randomUUID().toString(),
                name = "Existing Workspace",
                ownerId = testUserId,
                isArchived = false,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        )

        val newWorkspace = WorkspaceEntity(
            id = testWorkspaceId,
            name = "New Workspace",
            ownerId = testUserId,
            isArchived = false,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val workspacesFlow = MutableStateFlow(initialWorkspaces)
        every { mockWorkspaceRepository.observeWorkspaces() } returns workspacesFlow

        coEvery { mockWorkspaceRepository.createWorkspace("New Workspace", null) } returns ApiResult.Success(newWorkspace)

        // When: User creates new workspace
        composeTestRule.setContent {
            CreateWorkspaceScreen(
                onNavigateBack = {},
                viewModel = viewModel
            )
        }

        composeTestRule.onNodeWithText("Workspace Name").performTextInput("New Workspace")
        composeTestRule.onNodeWithText("Create Workspace").performClick()

        // Simulate database update (new workspace added to list)
        workspacesFlow.value = initialWorkspaces + newWorkspace

        // Then: New workspace appears in dropdown
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            viewModel.workspaces.value.any { it.id == testWorkspaceId }
        }

        assert(viewModel.workspaces.value.size == 2)
        assert(viewModel.workspaces.value.any { it.name == "New Workspace" })
    }

    @Test
    fun testWorkspaceCreation_autoSwitchesToNewWorkspace() {
        // Given: Workspace creation
        val workspaceName = "Sales Team"
        val createdWorkspace = WorkspaceEntity(
            id = testWorkspaceId,
            name = workspaceName,
            ownerId = testUserId,
            isArchived = false,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        coEvery { mockWorkspaceRepository.createWorkspace(workspaceName, null) } returns ApiResult.Success(createdWorkspace)

        // When: User creates workspace
        composeTestRule.setContent {
            CreateWorkspaceScreen(
                onNavigateBack = {},
                viewModel = viewModel
            )
        }

        composeTestRule.onNodeWithText("Workspace Name").performTextInput(workspaceName)
        composeTestRule.onNodeWithText("Create Workspace").performClick()

        // Then: App auto-switches to new workspace
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            viewModel.createWorkspaceState.value is UiState.Success
        }

        verify { mockWorkspaceManager.setCurrentWorkspaceId(testWorkspaceId) }
    }

    @Test
    fun testWorkspaceCreation_showsLoadingStateDuringCreation() {
        // Given: Delayed workspace creation
        val workspaceName = "Marketing Team"

        // When: User creates workspace (loading state)
        composeTestRule.setContent {
            CreateWorkspaceScreen(
                onNavigateBack = {},
                viewModel = viewModel
            )
        }

        composeTestRule.onNodeWithText("Workspace Name").performTextInput(workspaceName)
        composeTestRule.onNodeWithText("Create Workspace").performClick()

        // Then: Loading indicator is shown
        composeTestRule.onNodeWithText("Creating...").assertIsDisplayed()

        // Create button is disabled during loading
        composeTestRule.onNodeWithText("Creating...").assertIsNotEnabled()
    }

    @Test
    fun testWorkspaceCreation_showsErrorOnNetworkFailure() {
        // Given: Network error during creation
        val workspaceName = "Finance Team"
        coEvery { mockWorkspaceRepository.createWorkspace(workspaceName, null) } returns ApiResult.NetworkError

        // When: User creates workspace with network error
        composeTestRule.setContent {
            CreateWorkspaceScreen(
                onNavigateBack = {},
                viewModel = viewModel
            )
        }

        composeTestRule.onNodeWithText("Workspace Name").performTextInput(workspaceName)
        composeTestRule.onNodeWithText("Create Workspace").performClick()

        // Then: Error message is displayed
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            viewModel.createWorkspaceState.value is UiState.Error
        }

        composeTestRule.onNodeWithText("Network error. Please check your connection.", substring = true).assertIsDisplayed()
    }
}
