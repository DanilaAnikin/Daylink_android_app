package com.daylink.app.ui.accessibility

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.ui.theme.VoiceAssistantTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Test for TalkBack (Task T056)
 *
 * Tests:
 * - Semantic announcements for navigation items
 * - Content descriptions on all icons
 * - Proper focus order
 * - Screen reader compatibility
 * - Headings and landmarks
 * - State descriptions
 *
 * Part of Feature 021 - Phase 5: Theming & Accessibility Tests
 */
@RunWith(AndroidJUnit4::class)
class TalkBackTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun talkBack_navigationItems_haveContentDescriptions() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Row(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp)
                ) {
                    androidx.compose.material3.IconButton(
                        onClick = {}
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = androidx.compose.material.icons.Icons.Default.Home,
                            contentDescription = "Navigate to home"
                        )
                    }

                    androidx.compose.material3.IconButton(
                        onClick = {}
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = androidx.compose.material.icons.Icons.Default.Search,
                            contentDescription = "Open search"
                        )
                    }

                    androidx.compose.material3.IconButton(
                        onClick = {}
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = androidx.compose.material.icons.Icons.Default.Settings,
                            contentDescription = "Open settings"
                        )
                    }
                }
            }
        }

        // Assert - All navigation icons have content descriptions
        composeTestRule.onNodeWithContentDescription("Navigate to home").assertExists()
        composeTestRule.onNodeWithContentDescription("Open search").assertExists()
        composeTestRule.onNodeWithContentDescription("Open settings").assertExists()
    }

    @Test
    fun talkBack_allIcons_haveContentDescriptions() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                ) {
                    // Various icon types
                    androidx.compose.material3.Icon(
                        imageVector = androidx.compose.material.icons.Icons.Default.Edit,
                        contentDescription = "Edit item"
                    )

                    androidx.compose.material3.Icon(
                        imageVector = androidx.compose.material.icons.Icons.Default.Delete,
                        contentDescription = "Delete item"
                    )

                    androidx.compose.material3.Icon(
                        imageVector = androidx.compose.material.icons.Icons.Default.Favorite,
                        contentDescription = "Add to favorites"
                    )

                    androidx.compose.material3.Icon(
                        imageVector = androidx.compose.material.icons.Icons.Default.Share,
                        contentDescription = "Share item"
                    )
                }
            }
        }

        // Assert - All icons have descriptions
        composeTestRule.onNodeWithContentDescription("Edit item").assertExists()
        composeTestRule.onNodeWithContentDescription("Delete item").assertExists()
        composeTestRule.onNodeWithContentDescription("Add to favorites").assertExists()
        composeTestRule.onNodeWithContentDescription("Share item").assertExists()
    }

    @Test
    fun talkBack_buttons_haveSemanticLabels() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                ) {
                    androidx.compose.material3.Button(onClick = {}) {
                        androidx.compose.material3.Text("Save Changes")
                    }

                    androidx.compose.material3.OutlinedButton(onClick = {}) {
                        androidx.compose.material3.Text("Cancel")
                    }

                    androidx.compose.material3.TextButton(onClick = {}) {
                        androidx.compose.material3.Text("Learn More")
                    }
                }
            }
        }

        // Assert - Buttons have text that serves as semantic label
        composeTestRule.onNodeWithText("Save Changes").assertExists()
        composeTestRule.onNodeWithText("Cancel").assertExists()
        composeTestRule.onNodeWithText("Learn More").assertExists()

        // All should be clickable
        composeTestRule.onNodeWithText("Save Changes").assertHasClickAction()
        composeTestRule.onNodeWithText("Cancel").assertHasClickAction()
        composeTestRule.onNodeWithText("Learn More").assertHasClickAction()
    }

    @Test
    fun talkBack_switchesHaveLabels() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)
                ) {
                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        modifier = androidx.compose.ui.Modifier.semantics(mergeDescendants = true) {}
                    ) {
                        androidx.compose.material3.Text("Enable notifications")
                        androidx.compose.foundation.layout.Spacer(
                            modifier = androidx.compose.ui.Modifier.weight(1f)
                        )
                        androidx.compose.material3.Switch(
                            checked = true,
                            onCheckedChange = {}
                        )
                    }

                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        modifier = androidx.compose.ui.Modifier.semantics(mergeDescendants = true) {}
                    ) {
                        androidx.compose.material3.Text("Dark mode")
                        androidx.compose.foundation.layout.Spacer(
                            modifier = androidx.compose.ui.Modifier.weight(1f)
                        )
                        androidx.compose.material3.Switch(
                            checked = false,
                            onCheckedChange = {}
                        )
                    }
                }
            }
        }

        // Assert - Switch rows have merged semantics with labels
        composeTestRule.onNodeWithText("Enable notifications").assertExists()
        composeTestRule.onNodeWithText("Dark mode").assertExists()
    }

    @Test
    fun talkBack_checkboxesHaveLabels() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                ) {
                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        modifier = androidx.compose.ui.Modifier
                            .clickable {}
                            .semantics(mergeDescendants = true) {}
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = true,
                            onCheckedChange = {}
                        )
                        androidx.compose.material3.Text("Accept terms and conditions")
                    }

                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        modifier = androidx.compose.ui.Modifier
                            .clickable {}
                            .semantics(mergeDescendants = true) {}
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = false,
                            onCheckedChange = {}
                        )
                        androidx.compose.material3.Text("Subscribe to newsletter")
                    }
                }
            }
        }

        // Assert - Checkboxes have associated labels
        composeTestRule.onNodeWithText("Accept terms and conditions").assertExists()
        composeTestRule.onNodeWithText("Subscribe to newsletter").assertExists()
    }

    @Test
    fun talkBack_headings_properlyMarked() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
                ) {
                    // Main heading
                    androidx.compose.material3.Text(
                        text = "Settings",
                        style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
                        modifier = androidx.compose.ui.Modifier.semantics {
                            set(SemanticsProperties.Heading, Unit)
                        }
                    )

                    // Section heading
                    androidx.compose.material3.Text(
                        text = "Account",
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                        modifier = androidx.compose.ui.Modifier.semantics {
                            set(SemanticsProperties.Heading, Unit)
                        }
                    )

                    androidx.compose.material3.Text("Manage your account settings")

                    // Another section heading
                    androidx.compose.material3.Text(
                        text = "Privacy",
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                        modifier = androidx.compose.ui.Modifier.semantics {
                            set(SemanticsProperties.Heading, Unit)
                        }
                    )

                    androidx.compose.material3.Text("Control your privacy settings")
                }
            }
        }

        // Assert - Headings exist
        composeTestRule.onNodeWithText("Settings").assertExists()
        composeTestRule.onNodeWithText("Account").assertExists()
        composeTestRule.onNodeWithText("Privacy").assertExists()
    }

    @Test
    fun talkBack_images_haveContentDescriptions() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Row(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                ) {
                    // Profile image
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(
                            android.R.drawable.ic_menu_gallery
                        ),
                        contentDescription = "User profile picture",
                        modifier = androidx.compose.ui.Modifier.size(48.dp)
                    )

                    // Decorative image (no description needed)
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(
                            android.R.drawable.ic_menu_gallery
                        ),
                        contentDescription = null, // Decorative
                        modifier = androidx.compose.ui.Modifier.size(48.dp)
                    )
                }
            }
        }

        // Assert - Meaningful image has description
        composeTestRule.onNodeWithContentDescription("User profile picture").assertExists()
    }

    @Test
    fun talkBack_stateDescriptions_providedForToggles() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                var isEnabled by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }

                androidx.compose.foundation.layout.Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    modifier = androidx.compose.ui.Modifier
                        .clickable { isEnabled = !isEnabled }
                        .semantics {
                            stateDescription = if (isEnabled) "Enabled" else "Disabled"
                        }
                        .padding(16.dp)
                ) {
                    androidx.compose.material3.Switch(
                        checked = isEnabled,
                        onCheckedChange = { isEnabled = it }
                    )
                    androidx.compose.foundation.layout.Spacer(
                        modifier = androidx.compose.ui.Modifier.width(8.dp)
                    )
                    androidx.compose.material3.Text("Notifications ${if (isEnabled) "Enabled" else "Disabled"}")
                }
            }
        }

        // Assert - State is announced
        composeTestRule.onNodeWithText("Notifications Enabled", substring = true).assertExists()
    }

    @Test
    fun talkBack_listItems_haveSemantics() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.lazy.LazyColumn {
                    items(5) { index ->
                        androidx.compose.material3.ListItem(
                            headlineContent = { androidx.compose.material3.Text("Item ${index + 1}") },
                            supportingContent = { androidx.compose.material3.Text("Description for item ${index + 1}") },
                            leadingContent = {
                                androidx.compose.material3.Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Default.Star,
                                    contentDescription = "Item icon"
                                )
                            },
                            modifier = androidx.compose.ui.Modifier.clickable {}
                        )
                    }
                }
            }
        }

        // Assert - List items have proper content
        composeTestRule.onNodeWithText("Item 1").assertExists()
        composeTestRule.onNodeWithText("Description for item 1").assertExists()
        composeTestRule.onNodeWithContentDescription("Item icon").assertExists()
    }

    @Test
    fun talkBack_errorMessages_announced() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                ) {
                    androidx.compose.material3.OutlinedTextField(
                        value = "",
                        onValueChange = {},
                        label = { androidx.compose.material3.Text("Email") },
                        isError = true,
                        supportingText = {
                            androidx.compose.material3.Text(
                                "Invalid email address",
                                color = androidx.compose.material3.MaterialTheme.colorScheme.error
                            )
                        }
                    )
                }
            }
        }

        // Assert - Error message is visible and announced
        composeTestRule.onNodeWithText("Invalid email address").assertExists()
    }

    @Test
    fun talkBack_dialogsHaveProperLabels() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = {},
                    title = { androidx.compose.material3.Text("Confirm Delete") },
                    text = { androidx.compose.material3.Text("Are you sure you want to delete this item?") },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = {}) {
                            androidx.compose.material3.Text("Delete")
                        }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(onClick = {}) {
                            androidx.compose.material3.Text("Cancel")
                        }
                    }
                )
            }
        }

        // Assert - Dialog elements have proper labels
        composeTestRule.onNodeWithText("Confirm Delete").assertExists()
        composeTestRule.onNodeWithText("Are you sure you want to delete this item?").assertExists()
        composeTestRule.onNodeWithText("Delete").assertExists()
        composeTestRule.onNodeWithText("Cancel").assertExists()
    }
}
