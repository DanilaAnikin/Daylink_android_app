/**
 * BottomNav.kt - Primary Navigation Component
 *
 * Part of Android Native Refactoring (Feature 017) implementing Material3 bottom navigation.
 * Provides the main navigation bar for the Daylink app with 4 primary sections:
 * Apps, Assistant, Chat, and Notifications.
 *
 * **Architecture Layer**: UI Component Layer
 * **Design Pattern**: Composable UI Component with Enum-based Tab Definition
 * **Key Features**:
 * - Material3 NavigationBar with 4 icon-only tabs
 * - Accessibility support with semantic content descriptions
 * - Visual feedback for selected tab state
 * - Icon-only navigation items for compact design
 * - Light/dark theme support
 *
 * @since 2025-01-14
 * @see BottomNavTab for tab definitions
 */
package com.daylink.app.ui.components.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview

/**
 * Primary bottom navigation bar for the Daylink app.
 *
 * Displays navigation tabs with Material3 styling, providing access to:
 * - Apps: Pluggable modules with dropup menu trigger
 * - Assistant: Voice assistant controls
 * - Chat: Matrix chat with workspace rooms and real-time messaging
 * - Notifications: Notification management
 *
 * **Apps Tab Special Behavior**: The Apps tab triggers a dropup menu instead
 * of navigating to a screen. It shows as "selected" when the dropup is visible.
 *
 * **Accessibility**: Each tab includes semantic content descriptions indicating
 * the tab name and selection state for screen readers.
 *
 * **Usage Example**:
 * ```kotlin
 * var selectedTab by remember { mutableStateOf(BottomNavTab.CHAT) }
 * var showModulesDropup by remember { mutableStateOf(false) }
 * DaylinkBottomNav(
 *     selectedTab = selectedTab,
 *     onTabSelected = { selectedTab = it },
 *     isModulesDropupVisible = showModulesDropup,
 *     onModulesClick = { showModulesDropup = true }
 * )
 * ```
 *
 * @param selectedTab Currently selected navigation tab
 * @param onTabSelected Callback invoked when a tab is clicked (except APPS)
 * @param isModulesDropupVisible Whether the modules dropup is currently visible
 * @param onModulesClick Callback invoked when the Apps tab is clicked
 * @param modifier Optional modifier for the navigation bar
 */
@Composable
fun DaylinkBottomNav(
    selectedTab: BottomNavTab,
    onTabSelected: (BottomNavTab) -> Unit,
    isModulesDropupVisible: Boolean = false,
    onModulesClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    NavigationBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        BottomNavTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = if (tab == BottomNavTab.APPS) {
                    // APPS tab shows as selected when dropup is visible
                    isModulesDropupVisible
                } else {
                    selectedTab == tab
                },
                onClick = {
                    if (tab == BottomNavTab.APPS) {
                        // Trigger dropup instead of navigation
                        onModulesClick()
                    } else {
                        onTabSelected(tab)
                    }
                },
                icon = {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null // Description on whole item
                    )
                },
                label = {},
                modifier = Modifier.semantics {
                    contentDescription = when (tab) {
                        BottomNavTab.APPS -> "Applications tab, opens applications menu${if (isModulesDropupVisible) ", menu open" else ""}"
                        BottomNavTab.ASSISTANT -> "Assistant tab${if (selectedTab == tab) ", selected" else ""}"
                        BottomNavTab.CHAT -> "Chat tab${if (selectedTab == tab) ", selected" else ""}"
                        BottomNavTab.NOTIFICATIONS -> "Notifications tab${if (selectedTab == tab) ", selected" else ""}"
                    }
                }
            )
        }
    }
}

/**
 * Navigation tab definitions for bottom navigation bar.
 *
 * Each tab contains:
 * - **icon**: Material Design icon representing the section
 * - **route**: Navigation route identifier for Compose Navigation
 *
 * **Available Tabs** (in display order):
 * - APPS: Pluggable modules with dropup menu (Feature 050)
 * - ASSISTANT: Voice assistant controls and wake word settings
 * - CHAT: Matrix chat with workspace rooms and real-time messaging (Feature 096)
 * - NOTIFICATIONS: Notification management and filtering
 *
 * **Note**: The APPS tab has special behavior - it triggers a dropup menu
 * instead of navigating to a screen. The route "modules" is provided for
 * consistency but is not used for navigation.
 *
 * @property icon Material icon displayed in navigation item
 * @property route Navigation destination identifier
 */
enum class BottomNavTab(
    val icon: ImageVector,
    val route: String
) {
    APPS(Icons.Default.Extension, "modules"),
    ASSISTANT(Icons.Default.Mic, "voice-session"),
    CHAT(Icons.Default.Chat, "chat"),
    NOTIFICATIONS(Icons.Default.Notifications, "notifications")
}

@Preview(showBackground = true)
@Composable
private fun BottomNavPreview() {
    MaterialTheme {
        DaylinkBottomNav(
            selectedTab = BottomNavTab.CHAT,
            onTabSelected = {}
        )
    }
}

@Preview(showBackground = true, name = "Dark Mode")
@Composable
private fun BottomNavPreviewDark() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        DaylinkBottomNav(
            selectedTab = BottomNavTab.CHAT,
            onTabSelected = {}
        )
    }
}
