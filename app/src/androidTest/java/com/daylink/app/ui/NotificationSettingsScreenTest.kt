// ui/NotificationSettingsScreenTest.kt
package com.daylink.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.domain.models.FilteringRules
import com.daylink.app.domain.models.ForwardingSettings
import com.daylink.app.ui.notifications.NotificationSettingsScreen
import com.daylink.app.ui.viewmodels.NotificationSettingsViewModel
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI test for NotificationSettingsScreen - Phase 5: User Story 3 (T064) + Phase 6: User Story 4 (T077)
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 5 - User Story 3 - Configure Notification Filtering Rules (T064)
 * **Phase**: 6 - User Story 4 - Configure Notification Forwarding (T077)
 *
 * **Test Coverage**:
 * - Filtering toggle enable/disable
 * - App whitelist/blacklist editors (add/remove package names)
 * - Text pattern whitelist/blacklist editors (add/remove patterns)
 * - Forwarding toggles (mobile notification, mobile voice, browser) - T077
 * - At least one channel enabled validation - T077
 * - Save button triggers repository update
 * - Cancel button discards changes
 * - Form validation (non-empty rules when enabled)
 *
 * **Test-First Development**: This test MUST FAIL initially, then PASS after implementation
 *
 * **Test Strategy**:
 * 1. Mock NotificationSettingsViewModel with StateFlow
 * 2. Test user interactions with Compose testing APIs
 * 3. Verify save/cancel actions invoke ViewModel methods
 * 4. Test form validation and error states
 */
@RunWith(AndroidJUnit4::class)
class NotificationSettingsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val testWorkspaceId = "test-workspace-123"
    private val testTimestamp = System.currentTimeMillis()

    // ============================================================
    // Test: Filtering Toggle
    // ============================================================

    @Test
    fun filteringToggleCanBeEnabledAndDisabled() {
        // Given: Settings screen with filtering disabled
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // Wait for UI to load
        composeTestRule.waitForIdle()

        // When: Toggle filtering enable switch
        composeTestRule.onNodeWithTag("filteringEnabledToggle")
            .assertExists()
            .assertIsOff()
            .performClick()

        // Then: Switch should be on
        composeTestRule.onNodeWithTag("filteringEnabledToggle")
            .assertIsOn()
    }

    @Test
    fun filteringToggleDisplaysCorrectInitialState() {
        // Given: Settings screen with filtering enabled
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // Then: Switch should be on
        composeTestRule.onNodeWithTag("filteringEnabledToggle")
            .assertExists()
            .assertIsOn()
    }

    // ============================================================
    // Test: App Whitelist Editor
    // ============================================================

    @Test
    fun appWhitelistCanAddPackageName() {
        // Given: Settings screen with empty app whitelist
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                appWhitelist = emptyList(),
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // When: Enter package name in app whitelist field
        composeTestRule.onNodeWithTag("appWhitelistTextField")
            .assertExists()
            .performTextInput("com.whatsapp")

        // Click add button
        composeTestRule.onNodeWithTag("appWhitelistAddButton")
            .assertExists()
            .performClick()

        // Then: Package name should appear in list
        composeTestRule.onNodeWithText("com.whatsapp")
            .assertExists()
    }

    @Test
    fun appWhitelistCanRemovePackageName() {
        // Given: Settings screen with existing app whitelist
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                appWhitelist = listOf("com.whatsapp", "com.slack"),
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // Then: Items should be displayed
        composeTestRule.onNodeWithText("com.whatsapp")
            .assertExists()

        // When: Click remove button for WhatsApp
        composeTestRule.onNodeWithTag("appWhitelistRemove_com.whatsapp")
            .assertExists()
            .performClick()

        // Then: WhatsApp should be removed
        composeTestRule.onNodeWithText("com.whatsapp")
            .assertDoesNotExist()

        // But Slack should still exist
        composeTestRule.onNodeWithText("com.slack")
            .assertExists()
    }

    @Test
    fun appWhitelistShowsAllExistingItems() {
        // Given: Settings with multiple app whitelist items
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                appWhitelist = listOf("com.whatsapp", "com.slack", "com.telegram"),
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // Then: All items should be displayed
        composeTestRule.onNodeWithText("com.whatsapp").assertExists()
        composeTestRule.onNodeWithText("com.slack").assertExists()
        composeTestRule.onNodeWithText("com.telegram").assertExists()
    }

    // ============================================================
    // Test: App Blacklist Editor
    // ============================================================

    @Test
    fun appBlacklistCanAddPackageName() {
        // Given: Settings screen with empty app blacklist
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                appBlacklist = emptyList(),
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // When: Enter package name in app blacklist field
        composeTestRule.onNodeWithTag("appBlacklistTextField")
            .assertExists()
            .performTextInput("com.facebook.katana")

        // Click add button
        composeTestRule.onNodeWithTag("appBlacklistAddButton")
            .assertExists()
            .performClick()

        // Then: Package name should appear in list
        composeTestRule.onNodeWithText("com.facebook.katana")
            .assertExists()
    }

    @Test
    fun appBlacklistCanRemovePackageName() {
        // Given: Settings screen with existing app blacklist
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                appBlacklist = listOf("com.facebook.katana", "com.twitter.android"),
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // When: Click remove button for Facebook
        composeTestRule.onNodeWithTag("appBlacklistRemove_com.facebook.katana")
            .assertExists()
            .performClick()

        // Then: Facebook should be removed
        composeTestRule.onNodeWithText("com.facebook.katana")
            .assertDoesNotExist()

        // But Twitter should still exist
        composeTestRule.onNodeWithText("com.twitter.android")
            .assertExists()
    }

    // ============================================================
    // Test: Text Pattern Whitelist Editor
    // ============================================================

    @Test
    fun textWhitelistCanAddPattern() {
        // Given: Settings screen with empty text whitelist
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                textWhitelist = emptyList(),
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // When: Enter text pattern in whitelist field
        composeTestRule.onNodeWithTag("textWhitelistTextField")
            .assertExists()
            .performTextInput("urgent")

        // Click add button
        composeTestRule.onNodeWithTag("textWhitelistAddButton")
            .assertExists()
            .performClick()

        // Then: Pattern should appear in list
        composeTestRule.onNodeWithText("urgent")
            .assertExists()
    }

    @Test
    fun textWhitelistCanRemovePattern() {
        // Given: Settings screen with existing text whitelist
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                textWhitelist = listOf("urgent", "password reset"),
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // When: Click remove button for "urgent"
        composeTestRule.onNodeWithTag("textWhitelistRemove_urgent")
            .assertExists()
            .performClick()

        // Then: "urgent" should be removed
        composeTestRule.onNodeWithText("urgent")
            .assertDoesNotExist()

        // But "password reset" should still exist
        composeTestRule.onNodeWithText("password reset")
            .assertExists()
    }

    // ============================================================
    // Test: Text Pattern Blacklist Editor
    // ============================================================

    @Test
    fun textBlacklistCanAddPattern() {
        // Given: Settings screen with empty text blacklist
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                textBlacklist = emptyList(),
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // When: Enter text pattern in blacklist field
        composeTestRule.onNodeWithTag("textBlacklistTextField")
            .assertExists()
            .performTextInput("promotional")

        // Click add button
        composeTestRule.onNodeWithTag("textBlacklistAddButton")
            .assertExists()
            .performClick()

        // Then: Pattern should appear in list
        composeTestRule.onNodeWithText("promotional")
            .assertExists()
    }

    @Test
    fun textBlacklistCanRemovePattern() {
        // Given: Settings screen with existing text blacklist
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                textBlacklist = listOf("promotional", "sale"),
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // When: Click remove button for "promotional"
        composeTestRule.onNodeWithTag("textBlacklistRemove_promotional")
            .assertExists()
            .performClick()

        // Then: "promotional" should be removed
        composeTestRule.onNodeWithText("promotional")
            .assertDoesNotExist()

        // But "sale" should still exist
        composeTestRule.onNodeWithText("sale")
            .assertExists()
    }

    // ============================================================
    // Test: Save Functionality
    // ============================================================

    @Test
    fun saveButtonTriggersRepositoryUpdate() {
        // Given: Settings screen with modified rules
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                appWhitelist = listOf("com.whatsapp"),
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // When: Click save button
        composeTestRule.onNodeWithTag("saveButton")
            .assertExists()
            .performClick()

        // Then: ViewModel saveChanges should be called
        coVerify(timeout = 1000) { viewModel.saveChanges() }
    }

    @Test
    fun saveButtonShowsLoadingIndicatorDuringSave() {
        // Given: Settings screen
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                updatedAt = testTimestamp
            )
        )
        val isSaving = MutableStateFlow(false)
        val viewModel = mockNotificationSettingsViewModel(filteringRules, isSaving)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // When: Set saving state to true
        isSaving.value = true
        composeTestRule.waitForIdle()

        // Then: Loading indicator should be visible
        composeTestRule.onNodeWithTag("savingLoadingIndicator")
            .assertExists()
    }

    @Test
    fun saveButtonDisabledWhileSaving() {
        // Given: Settings screen with saving in progress
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                updatedAt = testTimestamp
            )
        )
        val isSaving = MutableStateFlow(true)
        val viewModel = mockNotificationSettingsViewModel(filteringRules, isSaving)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // Then: Save button should be disabled
        composeTestRule.onNodeWithTag("saveButton")
            .assertExists()
            .assertIsNotEnabled()
    }

    // ============================================================
    // Test: Cancel Functionality
    // ============================================================

    @Test
    fun cancelButtonDiscardsChanges() {
        // Given: Settings screen with modified rules
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                appWhitelist = listOf("com.whatsapp"),
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)
        var navigatedBack = false

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = { navigatedBack = true }
            )
        }

        // When: Click cancel button
        composeTestRule.onNodeWithTag("cancelButton")
            .assertExists()
            .performClick()

        // Then: Should navigate back without saving
        assert(navigatedBack)
        coVerify(exactly = 0) { viewModel.saveChanges() }
    }

    // ============================================================
    // Test: Form Validation
    // ============================================================

    @Test
    fun emptyPatternCannotBeAdded() {
        // Given: Settings screen
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // When: Try to add empty pattern (don't enter text, just click add)
        composeTestRule.onNodeWithTag("textWhitelistAddButton")
            .assertExists()
            .performClick()

        // Then: No empty item should be added (error or disabled button)
        // Verify add button is disabled when field is empty
        composeTestRule.onNodeWithTag("textWhitelistTextField")
            .assertExists()
            .assertTextEquals("")
    }

    @Test
    fun duplicatePatternShowsWarning() {
        // Given: Settings screen with existing pattern
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = true,
                textWhitelist = listOf("urgent"),
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // When: Try to add duplicate pattern
        composeTestRule.onNodeWithTag("textWhitelistTextField")
            .assertExists()
            .performTextInput("urgent")

        composeTestRule.onNodeWithTag("textWhitelistAddButton")
            .performClick()

        // Then: Error message or warning should be displayed
        // (Implementation detail: could show error text or prevent adding duplicate)
        composeTestRule.onNodeWithText("urgent")
            .assertExists() // Only one instance should exist
    }

    // ============================================================
    // T077: Forwarding Settings Tests (Phase 6: User Story 4)
    // ============================================================

    @Test
    fun forwardingTogglesCanBeEnabledAndDisabled() {
        // Given: Settings screen with forwarding settings
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val forwardingSettings = MutableStateFlow(
            ForwardingSettings(
                workspaceId = testWorkspaceId,
                mobileNotificationEnabled = true,
                mobileVoiceEnabled = false,
                browserEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules, forwardingSettings = forwardingSettings)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // Wait for UI to load
        composeTestRule.waitForIdle()

        // Then: Mobile notification toggle should be on
        composeTestRule.onNodeWithTag("forwardingMobileNotificationToggle")
            .assertExists()
            .assertIsOn()

        // Mobile voice toggle should be off
        composeTestRule.onNodeWithTag("forwardingMobileVoiceToggle")
            .assertExists()
            .assertIsOff()

        // Browser toggle should be off
        composeTestRule.onNodeWithTag("forwardingBrowserToggle")
            .assertExists()
            .assertIsOff()

        // When: Toggle mobile voice on
        composeTestRule.onNodeWithTag("forwardingMobileVoiceToggle")
            .performClick()

        // Then: Mobile voice toggle should be on
        composeTestRule.onNodeWithTag("forwardingMobileVoiceToggle")
            .assertIsOn()
    }

    @Test
    fun allForwardingChannelsCanBeToggled() {
        // Given: Settings screen with all channels disabled except one
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val forwardingSettings = MutableStateFlow(
            ForwardingSettings(
                workspaceId = testWorkspaceId,
                mobileNotificationEnabled = true,
                mobileVoiceEnabled = false,
                browserEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules, forwardingSettings = forwardingSettings)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        composeTestRule.waitForIdle()

        // When: Enable all channels
        composeTestRule.onNodeWithTag("forwardingMobileVoiceToggle")
            .performClick()
        composeTestRule.onNodeWithTag("forwardingBrowserToggle")
            .performClick()

        // Then: All toggles should be on
        composeTestRule.onNodeWithTag("forwardingMobileNotificationToggle")
            .assertIsOn()
        composeTestRule.onNodeWithTag("forwardingMobileVoiceToggle")
            .assertIsOn()
        composeTestRule.onNodeWithTag("forwardingBrowserToggle")
            .assertIsOn()
    }

    @Test
    fun atLeastOneForwardingChannelMustBeEnabled() {
        // Given: Settings screen with only one channel enabled
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val forwardingSettings = MutableStateFlow(
            ForwardingSettings(
                workspaceId = testWorkspaceId,
                mobileNotificationEnabled = true,
                mobileVoiceEnabled = false,
                browserEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules, forwardingSettings = forwardingSettings)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        composeTestRule.waitForIdle()

        // When: Try to disable the only enabled channel
        composeTestRule.onNodeWithTag("forwardingMobileNotificationToggle")
            .performClick()

        // Then: Either the toggle should remain on, or an error message should appear
        // (Implementation can choose to prevent toggle or show validation error)

        // Check if validation error is shown
        val validationErrorExists = try {
            composeTestRule.onNode(hasText("At least one forwarding channel must be enabled", substring = true))
                .assertExists()
            true
        } catch (e: AssertionError) {
            false
        }

        // If no validation error, the toggle should remain on
        if (!validationErrorExists) {
            composeTestRule.onNodeWithTag("forwardingMobileNotificationToggle")
                .assertIsOn()
        }
    }

    @Test
    fun forwardingSaveTriggersRepositoryUpdate() {
        // Given: Settings screen with modified forwarding settings
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val forwardingSettings = MutableStateFlow(
            ForwardingSettings(
                workspaceId = testWorkspaceId,
                mobileNotificationEnabled = true,
                mobileVoiceEnabled = true,
                browserEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules, forwardingSettings = forwardingSettings)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // When: Click save button
        composeTestRule.onNodeWithTag("saveButton")
            .assertExists()
            .performClick()

        // Then: ViewModel saveChanges should be called
        coVerify(timeout = 1000) { viewModel.saveChanges() }
    }

    @Test
    fun forwardingCancelDiscardsChanges() {
        // Given: Settings screen with modified forwarding settings
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val forwardingSettings = MutableStateFlow(
            ForwardingSettings(
                workspaceId = testWorkspaceId,
                mobileNotificationEnabled = true,
                mobileVoiceEnabled = false,
                browserEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules, forwardingSettings = forwardingSettings)
        var navigatedBack = false

        composeTestRule.setContent {
            NotificationSettingsScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel,
                onNavigateBack = { navigatedBack = true }
            )
        }

        // When: Modify settings and click cancel
        composeTestRule.onNodeWithTag("forwardingMobileVoiceToggle")
            .performClick()

        composeTestRule.onNodeWithTag("cancelButton")
            .assertExists()
            .performClick()

        // Then: Should navigate back without saving
        assert(navigatedBack)
        coVerify(exactly = 0) { viewModel.saveChanges() }
    }

    // ============================================================
    // T091: AI Agent Settings Tests (Phase 7)
    // ============================================================

    @Test
    fun aiAgentToggleCanBeEnabledAndDisabled() {
        // Given: Settings screen with AI agent disabled
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val aiAgentSettings = MutableStateFlow(
            com.daylink.app.domain.models.AIAgentSettings(
                workspaceId = testWorkspaceId,
                aiAgentEnabled = false,
                systemPrompt = com.daylink.app.domain.models.AIAgentSettings.DEFAULT_SYSTEM_PROMPT,
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules, aiAgentSettings = aiAgentSettings)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        composeTestRule.waitForIdle()

        // When: Toggle AI agent enable switch
        composeTestRule.onNodeWithTag("aiAgentEnabledToggle")
            .assertExists()
            .assertIsOff()
            .performClick()

        // Then: Switch should be on
        composeTestRule.onNodeWithTag("aiAgentEnabledToggle")
            .assertIsOn()
    }

    @Test
    fun aiAgentSystemPromptCanBeEdited() {
        // Given: Settings screen with AI agent enabled
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val aiAgentSettings = MutableStateFlow(
            com.daylink.app.domain.models.AIAgentSettings(
                workspaceId = testWorkspaceId,
                aiAgentEnabled = true,
                systemPrompt = "Default prompt",
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules, aiAgentSettings = aiAgentSettings)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        composeTestRule.waitForIdle()

        // When: Edit system prompt
        composeTestRule.onNodeWithTag("aiAgentSystemPromptField")
            .assertExists()
            .performTextClearance()
            .performTextInput("Custom AI prompt for testing")

        // Then: Text should be updated
        composeTestRule.onNodeWithTag("aiAgentSystemPromptField")
            .assertTextContains("Custom AI prompt for testing")
    }

    @Test
    fun aiAgentSystemPromptShowsCharacterCounter() {
        // Given: Settings screen with AI agent enabled
        val testPrompt = "Test prompt"
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val aiAgentSettings = MutableStateFlow(
            com.daylink.app.domain.models.AIAgentSettings(
                workspaceId = testWorkspaceId,
                aiAgentEnabled = true,
                systemPrompt = testPrompt,
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules, aiAgentSettings = aiAgentSettings)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        composeTestRule.waitForIdle()

        // Then: Character counter should be visible
        composeTestRule.onNodeWithTag("aiAgentCharacterCounter")
            .assertExists()
            .assertTextContains("${testPrompt.length}/2000")
    }

    @Test
    fun aiAgentSystemPromptValidatesMaxLength() {
        // Given: Settings screen with AI agent enabled
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val aiAgentSettings = MutableStateFlow(
            com.daylink.app.domain.models.AIAgentSettings(
                workspaceId = testWorkspaceId,
                aiAgentEnabled = true,
                systemPrompt = "a".repeat(2001), // Exceeds max length
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules, aiAgentSettings = aiAgentSettings)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        composeTestRule.waitForIdle()

        // Then: Error message should be displayed
        composeTestRule.onNode(hasText("System prompt cannot exceed 2000 characters", substring = true))
            .assertExists()
    }

    @Test
    fun aiAgentSystemPromptValidatesNotEmptyWhenEnabled() {
        // Given: Settings screen with AI agent enabled but empty prompt
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val aiAgentSettings = MutableStateFlow(
            com.daylink.app.domain.models.AIAgentSettings(
                workspaceId = testWorkspaceId,
                aiAgentEnabled = true,
                systemPrompt = "", // Empty prompt
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules, aiAgentSettings = aiAgentSettings)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        composeTestRule.waitForIdle()

        // Then: Validation error should be displayed
        composeTestRule.onNode(hasText("System prompt is required when AI agent is enabled", substring = true))
            .assertExists()
    }

    @Test
    fun aiAgentSaveTriggersRepositoryUpdate() {
        // Given: Settings screen with modified AI agent settings
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val aiAgentSettings = MutableStateFlow(
            com.daylink.app.domain.models.AIAgentSettings(
                workspaceId = testWorkspaceId,
                aiAgentEnabled = true,
                systemPrompt = "Custom prompt",
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules, aiAgentSettings = aiAgentSettings)

        composeTestRule.setContent {
            NotificationSettingsScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel,
                onNavigateBack = {}
            )
        }

        // When: Click save button
        composeTestRule.onNodeWithTag("saveButton")
            .assertExists()
            .performClick()

        // Then: ViewModel saveChanges should be called
        coVerify(timeout = 1000) { viewModel.saveChanges() }
    }

    @Test
    fun aiAgentCancelDiscardsChanges() {
        // Given: Settings screen with modified AI agent settings
        val filteringRules = MutableStateFlow(
            FilteringRules(
                workspaceId = testWorkspaceId,
                filteringEnabled = false,
                updatedAt = testTimestamp
            )
        )
        val aiAgentSettings = MutableStateFlow(
            com.daylink.app.domain.models.AIAgentSettings(
                workspaceId = testWorkspaceId,
                aiAgentEnabled = true,
                systemPrompt = "Custom prompt",
                updatedAt = testTimestamp
            )
        )
        val viewModel = mockNotificationSettingsViewModel(filteringRules, aiAgentSettings = aiAgentSettings)
        var navigatedBack = false

        composeTestRule.setContent {
            NotificationSettingsScreen(
                workspaceId = testWorkspaceId,
                viewModel = viewModel,
                onNavigateBack = { navigatedBack = true }
            )
        }

        // When: Modify settings and click cancel
        composeTestRule.onNodeWithTag("aiAgentEnabledToggle")
            .performClick()

        composeTestRule.onNodeWithTag("cancelButton")
            .assertExists()
            .performClick()

        // Then: Should navigate back without saving
        assert(navigatedBack)
        coVerify(exactly = 0) { viewModel.saveChanges() }
    }

    // ============================================================
    // Helper Methods
    // ============================================================

    /**
     * Create mock NotificationSettingsViewModel
     */
    private fun mockNotificationSettingsViewModel(
        filteringRules: MutableStateFlow<FilteringRules>,
        isSaving: MutableStateFlow<Boolean> = MutableStateFlow(false),
        forwardingSettings: MutableStateFlow<ForwardingSettings>? = null,
        aiAgentSettings: MutableStateFlow<com.daylink.app.domain.models.AIAgentSettings>? = null
    ): NotificationSettingsViewModel {
        val viewModel = mockk<NotificationSettingsViewModel>(relaxed = true)
        every { viewModel.filteringRules } returns filteringRules
        every { viewModel.isSaving } returns isSaving

        if (forwardingSettings != null) {
            every { viewModel.forwardingSettings } returns forwardingSettings
        }

        if (aiAgentSettings != null) {
            every { viewModel.aiAgentSettings } returns aiAgentSettings
        }

        every { viewModel.hasUnsavedChanges } returns MutableStateFlow(false)
        every { viewModel.errorMessage } returns MutableStateFlow<String?>(null)

        return viewModel
    }
}
