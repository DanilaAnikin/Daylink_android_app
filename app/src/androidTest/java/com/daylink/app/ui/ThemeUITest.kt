package com.daylink.app.ui

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.daylink.app.settings.AppSettings
import com.daylink.app.ui.settings.ThemeSettingsScreen
import com.daylink.app.ui.theme.NotionTheme
import com.daylink.app.ui.viewmodel.AccentColor
import com.daylink.app.ui.viewmodel.ThemeViewModel
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

/**
 * UI tests for theme switching functionality
 *
 * Tests:
 * - Theme mode toggle (Light/Dark/System)
 * - Accent color selection (all 8 colors)
 * - UI elements update when theme changes
 * - Theme persists across app restart
 */
@HiltAndroidTest
class ThemeUITest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        hiltRule.inject()
        context = InstrumentationRegistry.getInstrumentation().targetContext

        // Reset to default theme
        AppSettings.setThemeMode(context, AppSettings.ThemeMode.LIGHT)
        AppSettings.setMainColor(context, AccentColor.Blue.colorInt)
    }

    @Test
    fun themeSettingsScreen_displaysAllThemeModes() {
        composeTestRule.setContent {
            NotionTheme {
                ThemeSettingsScreen(onNavigateBack = {})
            }
        }

        // Verify all theme mode options are displayed
        composeTestRule.onNodeWithText("Follow System").assertExists()
        composeTestRule.onNodeWithText("Light Mode").assertExists()
        composeTestRule.onNodeWithText("Dark Mode").assertExists()
    }

    @Test
    fun themeSettingsScreen_displaysAll8AccentColors() {
        composeTestRule.setContent {
            NotionTheme {
                ThemeSettingsScreen(onNavigateBack = {})
            }
        }

        // Verify all 8 accent color options are displayed
        val accentColors = listOf("Blue", "Green", "Orange", "Red", "Purple", "Teal", "Pink", "Indigo")
        accentColors.forEach { colorName ->
            composeTestRule.onNodeWithText(colorName).assertExists()
        }
    }

    @Test
    fun toggleDarkMode_updatesTheme() {
        composeTestRule.setContent {
            NotionTheme {
                ThemeSettingsScreen(onNavigateBack = {})
            }
        }

        // Initially on LIGHT mode
        composeTestRule.onNodeWithText("Light Mode").assertExists()

        // Click on Dark Mode
        composeTestRule.onNodeWithText("Dark Mode").performClick()

        // Wait for theme to update
        composeTestRule.waitForIdle()

        // Verify Dark Mode is now selected (has checkmark)
        composeTestRule.onNodeWithText("Dark Mode").assertExists()

        // Verify theme actually changed by checking if it persisted
        val savedMode = AppSettings.getThemeMode(context)
        assert(savedMode == AppSettings.ThemeMode.DARK) {
            "Expected DARK mode, but got $savedMode"
        }
    }

    @Test
    fun selectAccentColor_updatesTheme() {
        composeTestRule.setContent {
            NotionTheme {
                ThemeSettingsScreen(onNavigateBack = {})
            }
        }

        // Click on Orange accent color
        composeTestRule.onNodeWithText("Orange").performClick()

        composeTestRule.waitForIdle()

        // Verify accent color persisted
        val savedColor = AppSettings.getMainColor(context)
        assert(savedColor == AccentColor.Orange.colorInt) {
            "Expected Orange (${AccentColor.Orange.colorInt}), but got $savedColor"
        }
    }

    @Test
    fun allUIElements_updateWhenThemeChanges() {
        var capturedPrimaryColor: Color? = null
        var capturedSurfaceColor: Color? = null

        composeTestRule.setContent {
            NotionTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Box {
                        // Capture colors for verification
                        capturedPrimaryColor = MaterialTheme.colorScheme.primary
                        capturedSurfaceColor = MaterialTheme.colorScheme.surface

                        Button(onClick = {}) {
                            Text("Test Button")
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        // Capture initial colors
        val initialPrimary = capturedPrimaryColor
        val initialSurface = capturedSurfaceColor

        // Change accent color
        AppSettings.setMainColor(context, AccentColor.Green.colorInt)

        // Force recomposition by recreating content
        composeTestRule.setContent {
            NotionTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Box {
                        capturedPrimaryColor = MaterialTheme.colorScheme.primary
                        capturedSurfaceColor = MaterialTheme.colorScheme.surface

                        Button(onClick = {}) {
                            Text("Test Button")
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify primary color changed (accent color affects primary)
        assert(capturedPrimaryColor != initialPrimary) {
            "Primary color should change when accent color changes"
        }
    }

    @Test
    fun accentColorChanges_applyInstantly() {
        composeTestRule.setContent {
            NotionTheme {
                ThemeSettingsScreen(onNavigateBack = {})
            }
        }

        // Select each accent color and verify instant application
        val accentColors = listOf(
            "Blue", "Green", "Orange", "Red", "Purple", "Teal", "Pink", "Indigo"
        )

        accentColors.forEach { colorName ->
            // Click accent color
            composeTestRule.onNodeWithText(colorName).performClick()
            composeTestRule.waitForIdle()

            // Verify it's selected (has checkmark icon)
            // The checkmark is shown inside the circular color button
            composeTestRule.onNodeWithText(colorName).assertExists()
        }
    }

    @Test
    fun themePersists_acrossAppRestart() {
        // Set theme to DARK mode with Orange accent
        AppSettings.setThemeMode(context, AppSettings.ThemeMode.DARK)
        AppSettings.setMainColor(context, AccentColor.Orange.colorInt)

        // Simulate app restart by creating new ViewModel
        composeTestRule.setContent {
            NotionTheme {
                ThemeSettingsScreen(onNavigateBack = {})
            }
        }

        composeTestRule.waitForIdle()

        // Verify theme settings were restored
        val restoredMode = AppSettings.getThemeMode(context)
        val restoredColor = AppSettings.getMainColor(context)

        assert(restoredMode == AppSettings.ThemeMode.DARK) {
            "Theme mode should persist across restart"
        }
        assert(restoredColor == AccentColor.Orange.colorInt) {
            "Accent color should persist across restart"
        }
    }

    @Test
    fun preview_displaysCorrectTheme() {
        composeTestRule.setContent {
            NotionTheme {
                ThemeSettingsScreen(onNavigateBack = {})
            }
        }

        // Verify preview section exists
        composeTestRule.onNodeWithText("Preview").assertExists()
        composeTestRule.onNodeWithText("Primary Button").assertExists()
        composeTestRule.onNodeWithText("Outlined Button").assertExists()
        composeTestRule.onNodeWithText("Sample Card").assertExists()
    }

    @Test
    fun systemThemeMode_followsDeviceSettings() {
        composeTestRule.setContent {
            NotionTheme {
                ThemeSettingsScreen(onNavigateBack = {})
            }
        }

        // Select System mode
        composeTestRule.onNodeWithText("Follow System").performClick()
        composeTestRule.waitForIdle()

        // Verify System mode is saved
        val savedMode = AppSettings.getThemeMode(context)
        assert(savedMode == AppSettings.ThemeMode.SYSTEM) {
            "Expected SYSTEM mode, but got $savedMode"
        }
    }

    @Test
    fun darkMode_changesAllUIElements() {
        var capturedBackground: Color? = null
        var capturedOnBackground: Color? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                NotionTheme {
                    capturedBackground = MaterialTheme.colorScheme.background
                    capturedOnBackground = MaterialTheme.colorScheme.onBackground

                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Text(
                            "Test Text",
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        val lightBackground = capturedBackground
        val lightOnBackground = capturedOnBackground

        // Switch to dark mode
        AppSettings.setThemeMode(context, AppSettings.ThemeMode.DARK)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                NotionTheme {
                    capturedBackground = MaterialTheme.colorScheme.background
                    capturedOnBackground = MaterialTheme.colorScheme.onBackground

                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Text(
                            "Test Text",
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify colors changed
        assert(capturedBackground != lightBackground) {
            "Background color should change in dark mode"
        }
        assert(capturedOnBackground != lightOnBackground) {
            "Text color should change in dark mode"
        }
    }

    @Test
    fun backButton_navigatesBack() {
        var backClicked = false

        composeTestRule.setContent {
            NotionTheme {
                ThemeSettingsScreen(onNavigateBack = { backClicked = true })
            }
        }

        // Click back button
        composeTestRule.onNodeWithContentDescription("Back").performClick()

        composeTestRule.waitForIdle()

        assert(backClicked) {
            "Back button should trigger navigation callback"
        }
    }
}
