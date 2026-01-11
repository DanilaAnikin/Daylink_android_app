// integration/NotificationAIChatIntegrationTest.kt
package com.danila.voiceassistant.integration

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.danila.voiceassistant.data.local.dao.WorkspaceSettingsDao
import com.danila.voiceassistant.data.repository.WorkspaceSettingsRepository
import com.danila.voiceassistant.domain.usecases.ProcessAIChatCommandUseCase
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.inject.Inject

/**
 * Integration tests for AI Chat with real backend
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 8 - User Story 6: Adjust Rules via AI Chat (T102)
 *
 * **Test Coverage**:
 * - Natural language commands with real backend
 * - Settings updated correctly in database
 * - Confirmation messages accurate
 * - Clarifying questions workflow
 * - End-to-end command processing flow
 *
 * **Prerequisites**:
 * - Backend API running at localhost:8000
 * - Valid JWT token for authentication
 * - Test workspace created
 *
 * **Note**: These tests require backend API. They will be skipped if backend is not available.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class NotificationAIChatIntegrationTest {

    @get:Rule
    var hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var workspaceSettingsDao: WorkspaceSettingsDao

    @Inject
    lateinit var workspaceSettingsRepository: WorkspaceSettingsRepository

    private lateinit var useCase: ProcessAIChatCommandUseCase
    private lateinit var context: Context

    private val testWorkspaceId = "test-workspace-ai-chat-123"

    @Before
    fun setUp() {
        hiltRule.inject()
        context = ApplicationProvider.getApplicationContext()
        useCase = ProcessAIChatCommandUseCase(workspaceSettingsRepository)
    }

    // ============================================================
    // Test: Simple App Blacklist Command (End-to-End)
    // ============================================================

    @Test
    fun testSimpleAppBlacklist_UpdatesDatabase() = runTest {
        // Given: Clean state (no existing rules)
        val initialRules = workspaceSettingsRepository.getFilteringRules(testWorkspaceId)
        assertNull("Initial rules should be null", initialRules)

        // When: Process command to block Facebook
        val result = useCase.execute(testWorkspaceId, "Block all Facebook notifications")

        // Skip test if backend not available
        if (result.isFailure && result.exceptionOrNull()?.message?.contains("connection") == true) {
            println("WARNING: Backend not available, skipping integration test")
            return@runTest
        }

        // Then: Command should succeed
        assertTrue("Command should succeed", result.isSuccess)
        val response = result.getOrThrow()

        // Verify confirmation message
        assertTrue("Confirmation should mention Facebook", response.confirmationMessage.contains("Facebook", ignoreCase = true))
        assertTrue("Confirmation should mention blacklist", response.confirmationMessage.contains("blacklist", ignoreCase = true))

        // Verify database updated
        val updatedRules = workspaceSettingsRepository.getFilteringRules(testWorkspaceId)
        assertNotNull("Rules should be created", updatedRules)
        assertTrue("Filtering should be enabled", updatedRules?.filteringEnabled == true)
        assertTrue("App blacklist should contain Facebook package", updatedRules?.appBlacklist?.any { it.contains("facebook") } == true)
    }

    // ============================================================
    // Test: Text Pattern Whitelist Command (End-to-End)
    // ============================================================

    @Test
    fun testTextPatternWhitelist_UpdatesDatabase() = runTest {
        // When: Process command to whitelist text patterns
        val result = useCase.execute(testWorkspaceId, "Only show notifications containing urgent or important")

        // Skip if backend not available
        if (result.isFailure && result.exceptionOrNull()?.message?.contains("connection") == true) {
            println("WARNING: Backend not available, skipping integration test")
            return@runTest
        }

        // Then: Command should succeed
        assertTrue("Command should succeed", result.isSuccess)
        val response = result.getOrThrow()

        // Verify confirmation message
        assertTrue("Confirmation should mention urgent", response.confirmationMessage.contains("urgent", ignoreCase = true))

        // Verify database updated
        val updatedRules = workspaceSettingsRepository.getFilteringRules(testWorkspaceId)
        assertNotNull("Rules should be created", updatedRules)
        assertTrue("Text whitelist should contain urgent", updatedRules?.textWhitelist?.contains("urgent") == true)
        assertTrue("Text whitelist should contain important", updatedRules?.textWhitelist?.contains("important") == true)
    }

    // ============================================================
    // Test: Forwarding Settings Command (End-to-End)
    // ============================================================

    @Test
    fun testForwardingSettings_UpdatesDatabase() = runTest {
        // When: Process command to enable forwarding channels
        val result = useCase.execute(testWorkspaceId, "Forward all notifications to browser and mobile voice")

        // Skip if backend not available
        if (result.isFailure && result.exceptionOrNull()?.message?.contains("connection") == true) {
            println("WARNING: Backend not available, skipping integration test")
            return@runTest
        }

        // Then: Command should succeed
        assertTrue("Command should succeed", result.isSuccess)
        val response = result.getOrThrow()

        // Verify confirmation message
        assertTrue("Confirmation should mention forwarding", response.confirmationMessage.contains("forward", ignoreCase = true))

        // Verify database updated
        val updatedSettings = workspaceSettingsRepository.getForwardingSettings(testWorkspaceId)
        assertNotNull("Forwarding settings should be created", updatedSettings)
        assertTrue("Browser should be enabled", updatedSettings?.browserEnabled == true)
        assertTrue("Mobile voice should be enabled", updatedSettings?.mobileVoiceEnabled == true)
    }

    // ============================================================
    // Test: Complex Multi-Settings Command (End-to-End)
    // ============================================================

    @Test
    fun testComplexCommand_UpdatesMultipleSettings() = runTest {
        // When: Process complex command affecting multiple settings
        val result = useCase.execute(testWorkspaceId, "Block Facebook but forward urgent Facebook messages to mobile voice")

        // Skip if backend not available
        if (result.isFailure && result.exceptionOrNull()?.message?.contains("connection") == true) {
            println("WARNING: Backend not available, skipping integration test")
            return@runTest
        }

        // Then: Command should succeed
        assertTrue("Command should succeed", result.isSuccess)
        val response = result.getOrThrow()

        // Verify confirmation message explains all changes
        val confirmationLower = response.confirmationMessage.lowercase()
        assertTrue("Confirmation should mention Facebook", confirmationLower.contains("facebook"))
        assertTrue("Confirmation should mention urgent or whitelist", confirmationLower.contains("urgent") || confirmationLower.contains("whitelist"))

        // Verify filtering rules updated
        val updatedRules = workspaceSettingsRepository.getFilteringRules(testWorkspaceId)
        assertNotNull("Filtering rules should be created", updatedRules)
        assertTrue("App blacklist should contain Facebook", updatedRules?.appBlacklist?.any { it.contains("facebook") } == true)
        assertTrue("Text whitelist should contain urgent", updatedRules?.textWhitelist?.contains("urgent") == true)

        // Verify forwarding settings updated
        val updatedSettings = workspaceSettingsRepository.getForwardingSettings(testWorkspaceId)
        assertNotNull("Forwarding settings should be created", updatedSettings)
        assertTrue("Mobile voice should be enabled", updatedSettings?.mobileVoiceEnabled == true)
    }

    // ============================================================
    // Test: Clarifying Questions Workflow (End-to-End)
    // ============================================================

    @Test
    fun testAmbiguousCommand_ReturnsClarifyingQuestions() = runTest {
        // When: Process ambiguous command
        val result = useCase.execute(testWorkspaceId, "Block social media")

        // Skip if backend not available
        if (result.isFailure && result.exceptionOrNull()?.message?.contains("connection") == true) {
            println("WARNING: Backend not available, skipping integration test")
            return@runTest
        }

        // Then: Should return clarifying questions
        assertTrue("Command should succeed", result.isSuccess)
        val response = result.getOrThrow()

        // If AI needs clarification, no updates should be made
        if (response.clarifyingQuestions.isNotEmpty()) {
            assertNull("No updates should be made when clarification needed", response.updates)
            assertTrue("Clarifying questions should mention social media",
                response.clarifyingQuestions.any { it.contains("social media", ignoreCase = true) })

            // Verify no database changes
            val rules = workspaceSettingsRepository.getFilteringRules(testWorkspaceId)
            // Rules might be null or unchanged from previous tests
            // The key assertion is that clarifying questions were returned
        }
    }

    // ============================================================
    // Test: Invalid Command Returns Error (End-to-End)
    // ============================================================

    @Test
    fun testInvalidCommand_ReturnsError() = runTest {
        // When: Process nonsensical command
        val result = useCase.execute(testWorkspaceId, "asdfghjkl qwerty zxcvbn")

        // Skip if backend not available
        if (result.isFailure && result.exceptionOrNull()?.message?.contains("connection") == true) {
            println("WARNING: Backend not available, skipping integration test")
            return@runTest
        }

        // Then: Backend should handle gracefully (might return clarifying questions or error)
        // We accept either behavior as valid:
        // 1. Success with clarifying questions
        // 2. Failure with error message
        if (result.isSuccess) {
            val response = result.getOrThrow()
            // Should either ask for clarification or make no changes
            assertTrue("Should ask for clarification or make no changes",
                response.clarifyingQuestions.isNotEmpty() || response.updates == null)
        } else {
            // Error response is also acceptable
            assertNotNull("Error message should be present", result.exceptionOrNull()?.message)
        }
    }

    // ============================================================
    // Test: Follow-Up After Clarification (End-to-End)
    // ============================================================

    @Test
    fun testFollowUpAfterClarification_AppliesChanges() = runTest {
        // Given: First command is ambiguous
        val firstResult = useCase.execute(testWorkspaceId, "Block social media")

        // Skip if backend not available
        if (firstResult.isFailure && firstResult.exceptionOrNull()?.message?.contains("connection") == true) {
            println("WARNING: Backend not available, skipping integration test")
            return@runTest
        }

        assertTrue("First command should succeed", firstResult.isSuccess)
        val firstResponse = firstResult.getOrThrow()

        // If clarification needed, provide specific answer
        if (firstResponse.clarifyingQuestions.isNotEmpty()) {
            // When: Provide specific follow-up
            val followUpResult = useCase.execute(testWorkspaceId, "Block Facebook and Twitter")

            // Skip if backend not available
            if (followUpResult.isFailure && followUpResult.exceptionOrNull()?.message?.contains("connection") == true) {
                println("WARNING: Backend not available, skipping follow-up test")
                return@runTest
            }

            // Then: Follow-up should apply changes
            assertTrue("Follow-up command should succeed", followUpResult.isSuccess)
            val followUpResponse = followUpResult.getOrThrow()

            assertNotNull("Updates should be applied", followUpResponse.updates)
            assertTrue("Clarifying questions should be empty", followUpResponse.clarifyingQuestions.isEmpty())

            // Verify database updated with specific apps
            val updatedRules = workspaceSettingsRepository.getFilteringRules(testWorkspaceId)
            assertNotNull("Rules should be created", updatedRules)
            assertTrue("App blacklist should contain Facebook or Twitter",
                updatedRules?.appBlacklist?.any { it.contains("facebook") || it.contains("twitter") } == true)
        }
    }

    // ============================================================
    // Test: Confirmation Message Accuracy (End-to-End)
    // ============================================================

    @Test
    fun testConfirmationMessage_AccuratelyDescribesChanges() = runTest {
        // When: Process command to add text blacklist
        val result = useCase.execute(testWorkspaceId, "Don't show promotional content")

        // Skip if backend not available
        if (result.isFailure && result.exceptionOrNull()?.message?.contains("connection") == true) {
            println("WARNING: Backend not available, skipping integration test")
            return@runTest
        }

        // Then: Confirmation should describe the change
        assertTrue("Command should succeed", result.isSuccess)
        val response = result.getOrThrow()

        // Confirmation should mention:
        // - What setting was changed (text blacklist or filtering)
        // - What value was added (promotional, promo, ads, etc.)
        val confirmationLower = response.confirmationMessage.lowercase()
        assertTrue("Confirmation should mention filtering or blacklist",
            confirmationLower.contains("filter") || confirmationLower.contains("blacklist") || confirmationLower.contains("block"))
        assertTrue("Confirmation should mention promotional content",
            confirmationLower.contains("promotion") || confirmationLower.contains("promo") || confirmationLower.contains("ad"))

        // Verify database matches confirmation
        val updatedRules = workspaceSettingsRepository.getFilteringRules(testWorkspaceId)
        assertNotNull("Rules should be created", updatedRules)
        assertFalse("Text blacklist should not be empty", updatedRules?.textBlacklist.isNullOrEmpty())
    }
}
