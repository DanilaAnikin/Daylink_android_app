// domain/usecases/ProcessAIChatCommandUseCaseTest.kt
package com.danila.voiceassistant.domain.usecases

import com.danila.voiceassistant.data.repository.WorkspaceSettingsRepository
import com.danila.voiceassistant.domain.models.AIAgentSettings
import com.danila.voiceassistant.domain.models.FilteringRules
import com.danila.voiceassistant.domain.models.ForwardingSettings
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

/**
 * Unit tests for ProcessAIChatCommandUseCase
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 8 - User Story 6: Adjust Rules via AI Chat (T101)
 *
 * **Test Coverage**:
 * - Command parsing and settings updates
 * - Confirmation messages generation
 * - Clarifying questions handling
 * - Error handling (API failures, network issues)
 * - Atomic changes (all or nothing)
 * - Multiple setting types updated together
 *
 * **Examples Tested**:
 * - "Block all Facebook notifications" → app blacklist updated
 * - "Forward urgent messages to mobile voice" → forwarding settings + text whitelist updated
 * - "Don't show promotional content" → text blacklist updated
 * - Ambiguous commands → clarifying questions returned
 */
class ProcessAIChatCommandUseCaseTest {

    private lateinit var workspaceSettingsRepository: WorkspaceSettingsRepository
    private lateinit var useCase: ProcessAIChatCommandUseCase

    private val testWorkspaceId = "workspace-123"
    private val testCommand = "Block all Facebook notifications"

    @Before
    fun setUp() {
        workspaceSettingsRepository = mockk(relaxed = true)
        useCase = ProcessAIChatCommandUseCase(workspaceSettingsRepository)
    }

    // ============================================================
    // Test: Simple App Blacklist Command
    // ============================================================

    @Test
    fun `test simple app blacklist command updates filtering rules`() = runTest {
        // Given: Mock backend response with app blacklist update
        val mockResponse = ProcessAIChatCommandUseCase.AIChatCommandResponse(
            updates = ProcessAIChatCommandUseCase.SettingsUpdates(
                filteringRules = FilteringRules(
                    workspaceId = testWorkspaceId,
                    filteringEnabled = true,
                    appWhitelist = emptyList(),
                    appBlacklist = listOf("com.facebook.katana"),
                    textWhitelist = emptyList(),
                    textBlacklist = emptyList(),
                    updatedAt = Instant.now()
                ),
                forwardingSettings = null,
                aiAgentSettings = null
            ),
            confirmationMessage = "I've added Facebook to your notification blacklist",
            clarifyingQuestions = emptyList()
        )

        // Mock API call to return mock response
        useCase.setMockResponse(mockResponse)

        // Mock repository success
        coEvery { workspaceSettingsRepository.updateFilteringRules(any()) } returns Result.success(Unit)

        // When: Process command
        val result = useCase.execute(testWorkspaceId, testCommand)

        // Then: Filtering rules should be updated
        assertTrue("Result should be success", result.isSuccess)
        val response = result.getOrThrow()

        assertEquals("Confirmation message should match", mockResponse.confirmationMessage, response.confirmationMessage)
        assertNotNull("Filtering rules should be updated", response.updates?.filteringRules)
        assertEquals("App blacklist should contain Facebook", listOf("com.facebook.katana"), response.updates?.filteringRules?.appBlacklist)
        assertTrue("Clarifying questions should be empty", response.clarifyingQuestions.isEmpty())

        // Verify repository was called
        coVerify { workspaceSettingsRepository.updateFilteringRules(any()) }
    }

    // ============================================================
    // Test: Text Pattern Whitelist Command
    // ============================================================

    @Test
    fun `test text pattern whitelist command updates filtering rules`() = runTest {
        // Given: Mock response with text whitelist update
        val mockResponse = ProcessAIChatCommandUseCase.AIChatCommandResponse(
            updates = ProcessAIChatCommandUseCase.SettingsUpdates(
                filteringRules = FilteringRules(
                    workspaceId = testWorkspaceId,
                    filteringEnabled = true,
                    appWhitelist = emptyList(),
                    appBlacklist = emptyList(),
                    textWhitelist = listOf("urgent", "important"),
                    textBlacklist = emptyList(),
                    updatedAt = Instant.now()
                ),
                forwardingSettings = null,
                aiAgentSettings = null
            ),
            confirmationMessage = "I've added 'urgent' and 'important' to your text whitelist",
            clarifyingQuestions = emptyList()
        )

        useCase.setMockResponse(mockResponse)
        coEvery { workspaceSettingsRepository.updateFilteringRules(any()) } returns Result.success(Unit)

        // When: Process command
        val result = useCase.execute(testWorkspaceId, "Only show notifications containing urgent or important")

        // Then: Text whitelist should be updated
        assertTrue("Result should be success", result.isSuccess)
        val response = result.getOrThrow()

        assertEquals("Text whitelist should contain patterns", listOf("urgent", "important"), response.updates?.filteringRules?.textWhitelist)
        coVerify { workspaceSettingsRepository.updateFilteringRules(any()) }
    }

    // ============================================================
    // Test: Forwarding Settings Command
    // ============================================================

    @Test
    fun `test forwarding settings command enables channels`() = runTest {
        // Given: Mock response with forwarding settings update
        val mockResponse = ProcessAIChatCommandUseCase.AIChatCommandResponse(
            updates = ProcessAIChatCommandUseCase.SettingsUpdates(
                filteringRules = null,
                forwardingSettings = ForwardingSettings(
                    workspaceId = testWorkspaceId,
                    mobileNotificationEnabled = false,
                    mobileVoiceEnabled = true,
                    browserEnabled = true,
                    updatedAt = Instant.now()
                ),
                aiAgentSettings = null
            ),
            confirmationMessage = "I've enabled browser and mobile voice forwarding",
            clarifyingQuestions = emptyList()
        )

        useCase.setMockResponse(mockResponse)
        coEvery { workspaceSettingsRepository.updateForwardingSettings(any()) } returns Result.success(Unit)

        // When: Process command
        val result = useCase.execute(testWorkspaceId, "Forward all notifications to browser and mobile voice")

        // Then: Forwarding settings should be updated
        assertTrue("Result should be success", result.isSuccess)
        val response = result.getOrThrow()

        assertNotNull("Forwarding settings should be updated", response.updates?.forwardingSettings)
        assertTrue("Browser should be enabled", response.updates?.forwardingSettings?.browserEnabled == true)
        assertTrue("Mobile voice should be enabled", response.updates?.forwardingSettings?.mobileVoiceEnabled == true)
        assertFalse("Mobile notification should be disabled", response.updates?.forwardingSettings?.mobileNotificationEnabled == true)

        coVerify { workspaceSettingsRepository.updateForwardingSettings(any()) }
    }

    // ============================================================
    // Test: Complex Multi-Settings Command
    // ============================================================

    @Test
    fun `test complex command updates multiple settings atomically`() = runTest {
        // Given: Mock response with multiple settings updated
        val mockResponse = ProcessAIChatCommandUseCase.AIChatCommandResponse(
            updates = ProcessAIChatCommandUseCase.SettingsUpdates(
                filteringRules = FilteringRules(
                    workspaceId = testWorkspaceId,
                    filteringEnabled = true,
                    appWhitelist = emptyList(),
                    appBlacklist = listOf("com.facebook.katana"),
                    textWhitelist = listOf("urgent"),
                    textBlacklist = emptyList(),
                    updatedAt = Instant.now()
                ),
                forwardingSettings = ForwardingSettings(
                    workspaceId = testWorkspaceId,
                    mobileNotificationEnabled = false,
                    mobileVoiceEnabled = true,
                    browserEnabled = false,
                    updatedAt = Instant.now()
                ),
                aiAgentSettings = null
            ),
            confirmationMessage = "I've blocked Facebook but will forward urgent Facebook messages to mobile voice",
            clarifyingQuestions = emptyList()
        )

        useCase.setMockResponse(mockResponse)
        coEvery { workspaceSettingsRepository.updateFilteringRules(any()) } returns Result.success(Unit)
        coEvery { workspaceSettingsRepository.updateForwardingSettings(any()) } returns Result.success(Unit)

        // When: Process complex command
        val result = useCase.execute(testWorkspaceId, "Block Facebook but forward urgent ones to mobile voice")

        // Then: Both filtering and forwarding should be updated
        assertTrue("Result should be success", result.isSuccess)
        val response = result.getOrThrow()

        assertNotNull("Filtering rules should be updated", response.updates?.filteringRules)
        assertNotNull("Forwarding settings should be updated", response.updates?.forwardingSettings)
        assertEquals("App blacklist should contain Facebook", listOf("com.facebook.katana"), response.updates?.filteringRules?.appBlacklist)
        assertEquals("Text whitelist should contain urgent", listOf("urgent"), response.updates?.filteringRules?.textWhitelist)
        assertTrue("Mobile voice should be enabled", response.updates?.forwardingSettings?.mobileVoiceEnabled == true)

        // Verify both repositories were called
        coVerify { workspaceSettingsRepository.updateFilteringRules(any()) }
        coVerify { workspaceSettingsRepository.updateForwardingSettings(any()) }
    }

    // ============================================================
    // Test: Clarifying Questions
    // ============================================================

    @Test
    fun `test ambiguous command returns clarifying questions`() = runTest {
        // Given: Mock response with clarifying questions (no updates yet)
        val mockResponse = ProcessAIChatCommandUseCase.AIChatCommandResponse(
            updates = null,
            confirmationMessage = "I need more information before making changes",
            clarifyingQuestions = listOf(
                "Which social media apps do you want to block? Facebook, Twitter, Instagram, or all of them?"
            )
        )

        useCase.setMockResponse(mockResponse)

        // When: Process ambiguous command
        val result = useCase.execute(testWorkspaceId, "Block social media")

        // Then: Should return clarifying questions without making changes
        assertTrue("Result should be success", result.isSuccess)
        val response = result.getOrThrow()

        assertNull("No updates should be made", response.updates)
        assertFalse("Clarifying questions should not be empty", response.clarifyingQuestions.isEmpty())
        assertEquals("Should have 1 clarifying question", 1, response.clarifyingQuestions.size)
        assertTrue("Question should mention social media apps", response.clarifyingQuestions[0].contains("social media"))

        // Verify no repository calls made (no settings updated)
        coVerify(exactly = 0) { workspaceSettingsRepository.updateFilteringRules(any()) }
        coVerify(exactly = 0) { workspaceSettingsRepository.updateForwardingSettings(any()) }
        coVerify(exactly = 0) { workspaceSettingsRepository.updateAIAgentSettings(any()) }
    }

    // ============================================================
    // Test: Error Handling - Repository Failure
    // ============================================================

    @Test
    fun `test repository failure returns error result`() = runTest {
        // Given: Mock response with updates, but repository fails
        val mockResponse = ProcessAIChatCommandUseCase.AIChatCommandResponse(
            updates = ProcessAIChatCommandUseCase.SettingsUpdates(
                filteringRules = FilteringRules(
                    workspaceId = testWorkspaceId,
                    filteringEnabled = true,
                    appWhitelist = emptyList(),
                    appBlacklist = listOf("com.facebook.katana"),
                    textWhitelist = emptyList(),
                    textBlacklist = emptyList(),
                    updatedAt = Instant.now()
                ),
                forwardingSettings = null,
                aiAgentSettings = null
            ),
            confirmationMessage = "I've added Facebook to your blacklist",
            clarifyingQuestions = emptyList()
        )

        useCase.setMockResponse(mockResponse)
        coEvery { workspaceSettingsRepository.updateFilteringRules(any()) } returns Result.failure(Exception("Database error"))

        // When: Process command
        val result = useCase.execute(testWorkspaceId, testCommand)

        // Then: Should return failure result
        assertTrue("Result should be failure", result.isFailure)
        assertTrue("Error message should mention database", result.exceptionOrNull()?.message?.contains("Database") == true)
    }

    // ============================================================
    // Test: Error Handling - API Failure
    // ============================================================

    @Test
    fun `test API failure returns error result`() = runTest {
        // Given: Mock API failure (simulated by use case)
        useCase.setMockError(Exception("API connection timeout"))

        // When: Process command
        val result = useCase.execute(testWorkspaceId, testCommand)

        // Then: Should return failure result
        assertTrue("Result should be failure", result.isFailure)
        assertTrue("Error message should mention API", result.exceptionOrNull()?.message?.contains("API") == true)

        // Verify no repository calls made (API failed before updates)
        coVerify(exactly = 0) { workspaceSettingsRepository.updateFilteringRules(any()) }
    }

    // ============================================================
    // Test: Empty Command Validation
    // ============================================================

    @Test
    fun `test empty command returns error result`() = runTest {
        // When: Process empty command
        val result = useCase.execute(testWorkspaceId, "")

        // Then: Should return failure result
        assertTrue("Result should be failure", result.isFailure)
        assertTrue("Error message should mention empty command", result.exceptionOrNull()?.message?.contains("empty") == true)
    }

    // ============================================================
    // Test: AI Agent Settings Update
    // ============================================================

    @Test
    fun `test AI agent settings command updates system prompt`() = runTest {
        // Given: Mock response with AI agent settings update
        val mockResponse = ProcessAIChatCommandUseCase.AIChatCommandResponse(
            updates = ProcessAIChatCommandUseCase.SettingsUpdates(
                filteringRules = null,
                forwardingSettings = null,
                aiAgentSettings = AIAgentSettings(
                    workspaceId = testWorkspaceId,
                    aiAgentEnabled = true,
                    systemPrompt = "Summarize all notifications to one sentence and mark urgent items with [URGENT]",
                    updatedAt = Instant.now()
                )
            ),
            confirmationMessage = "I've enabled AI agent with your custom prompt",
            clarifyingQuestions = emptyList()
        )

        useCase.setMockResponse(mockResponse)
        coEvery { workspaceSettingsRepository.updateAIAgentSettings(any()) } returns Result.success(Unit)

        // When: Process command
        val result = useCase.execute(testWorkspaceId, "Enable AI agent to summarize notifications")

        // Then: AI agent settings should be updated
        assertTrue("Result should be success", result.isSuccess)
        val response = result.getOrThrow()

        assertNotNull("AI agent settings should be updated", response.updates?.aiAgentSettings)
        assertTrue("AI agent should be enabled", response.updates?.aiAgentSettings?.aiAgentEnabled == true)
        assertTrue("System prompt should be set", response.updates?.aiAgentSettings?.systemPrompt?.isNotEmpty() == true)

        coVerify { workspaceSettingsRepository.updateAIAgentSettings(any()) }
    }
}
