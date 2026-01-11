package com.daylink.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.daylink.app.settings.AppSettings
import com.daylink.app.ui.content.PageContentScreen
import com.daylink.app.ui.screens.SettingsScreen
import com.daylink.app.ui.screens.projects.ProjectDetailScreen
import com.daylink.app.ui.screens.issues.IssueDetailScreen
import com.daylink.app.ui.search.SearchScreen
import com.daylink.app.ui.screens.chat.ChatRoomListScreen
import com.daylink.app.ui.screens.chat.ChatConversationScreen
import com.daylink.app.ui.notifications.NotificationListScreen
import com.daylink.app.ui.notifications.NotificationDetailScreen
import com.daylink.app.ui.notifications.NotificationAIChatScreen
import com.daylink.app.ui.screens.notifications.FilterListScreen
import com.daylink.app.ui.screens.notifications.FilterCreateScreen
import com.daylink.app.ui.screens.notifications.NotificationsFilterTabScreen
import com.daylink.app.ui.viewmodels.NotificationListViewModel
import com.daylink.app.MainViewModel
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * Derive Matrix homeserver URL from backend API URL
 *
 * Transforms API URL to Matrix URL by replacing subdomain:
 * - https://api.staging.daylink.ai -> https://matrix.staging.daylink.ai
 * - https://api.team.daylink.ai -> https://matrix.team.daylink.ai
 * - http://localhost:8000 -> https://matrix.daylink.local (local dev)
 *
 * @param apiUrl The backend API URL
 * @return Matrix homeserver URL
 */
private fun deriveMatrixUrl(apiUrl: String): String {
    return try {
        val url = java.net.URL(apiUrl)
        val host = url.host

        // Handle localhost case - use .local domain for local dev
        if (host.contains("localhost") || host.contains("127.0.0.1")) {
            return "https://matrix.daylink.local"
        }

        // Handle subdomain pattern: api.X.daylink.ai -> matrix.X.daylink.ai
        if (host.startsWith("api.")) {
            val newHost = "matrix." + host.substring(4)  // Remove 'api.' and prepend 'matrix.'
            return "${url.protocol}://$newHost"
        }

        // If no api. prefix, prepend matrix.
        val newHost = "matrix.$host"
        return "${url.protocol}://$newHost"
    } catch (e: Exception) {
        timber.log.Timber.e(e, "NavigationHost: Failed to derive Matrix URL from API URL: $apiUrl")
        // Fallback to .local for local dev
        return "https://matrix.daylink.local"
    }
}

/**
 * NavigationHost - Navigation host with swipe-back gesture support
 *
 * Part of Feature 020: Phase 3 - User Story 1 (Navigate Workspace Hierarchy)
 *
 * ## Navigation Structure
 * - home: Main landing screen
 * - page/{pageId}: Page content screen
 * - search: Full-screen search (Feature 020: Phase 4 - T056)
 * - project/{projectId}: Project detail screen with database views (Feature 020: Phase 6 - T100)
 * - issue/{issueId}: Issue detail screen with properties editor (Feature 020: Phase 6 - T101)
 *
 * ## Swipe-Back Gesture
 * - Automatically handled by NavHost with predictive back gesture (Android 13+)
 * - For Android 12 and below, BackHandler is used
 *
 * ## Adding Search Icon to TopAppBar (T056)
 * To enable search navigation, add a search icon to your TopAppBar:
 *
 * ```kotlin
 * import androidx.compose.material.icons.Icons
 * import androidx.compose.material.icons.filled.Search
 *
 * @OptIn(ExperimentalMaterial3Api::class)
 * @Composable
 * fun TopBar(navController: NavHostController) {
 *     TopAppBar(
 *         title = { Text("Daylink") },
 *         actions = {
 *             IconButton(onClick = { navController.navigate(Screen.Search.route) }) {
 *                 Icon(Icons.Default.Search, contentDescription = "Search")
 *             }
 *         }
 *     )
 * }
 * ```
 *
 * ## Usage Example
 * ```kotlin
 * @Composable
 * fun MainScreen() {
 *     val navController = rememberNavController()
 *
 *     Scaffold(
 *         topBar = { TopBar(navController = navController) }
 *     ) { paddingValues ->
 *         NavigationHost(
 *             navController = navController,
 *             modifier = Modifier.padding(paddingValues)
 *         )
 *     }
 * }
 * ```
 *
 * @param navController Navigation controller for managing navigation stack
 * @param modifier Optional modifier for the component
 *
 * @since 2025-10-19
 * @see HamburgerMenuScreen
 * @see com.daylink.app.ui.search.SearchScreen
 */
@Composable
fun NavigationHost(
    navController: NavHostController = rememberNavController(),
    mainViewModel: MainViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = "home",
        modifier = modifier
    ) {
        // Home screen - workspace overview
        composable("home") {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Welcome to Daylink",
                    style = MaterialTheme.typography.headlineMedium
                )
            }
        }

        // Page content screen with block editor
        composable("page/{pageId}") { backStackEntry ->
            val pageId = backStackEntry.arguments?.getString("pageId") ?: return@composable
            PageContentScreen(
                pageId = pageId,
                onNavigateBack = { navController.navigateUp() }
            )
        }

        // Search screen (Feature 020: Phase 4 - T056)
        composable("search") {
            SearchScreen(
                onNavigateBack = { navController.navigateUp() },
                onPageClick = { pageId ->
                    navController.navigate("page/$pageId")
                }
            )
        }

        // Settings screen
        composable("settings") {
            // Note: SettingsScreen requires additional parameters
            // This is a placeholder - actual implementation needs mainViewModel, tts state, etc.
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium
                )
            }
        }

        // Voice session screen (Feature 070: Voice Assistant Refactor)
        composable("voice-session") {
            com.daylink.app.ui.screens.voice.VoiceSessionScreen(
                onNavigateBack = { navController.navigateUp() }
            )
        }

        // Chat room list screen (Feature 096: Android Chat Frontend - Phase 3)
        composable("chat") {
            val context = LocalContext.current
            val workspaceId = AppSettings.getCurrentWorkspaceId(context)

            // Get ViewModel to handle SSO callback
            val chatRoomListViewModel: com.daylink.app.ui.viewmodels.chat.ChatRoomListViewModel = hiltViewModel()

            // Activity result launcher for Matrix SSO
            val matrixSsoLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == android.app.Activity.RESULT_OK) {
                    val loginToken = result.data?.getStringExtra("login_token")
                    if (!loginToken.isNullOrBlank()) {
                        timber.log.Timber.d("NavigationHost: Matrix SSO success, exchanging token")
                        chatRoomListViewModel.onMatrixSsoSuccess(loginToken)
                    } else {
                        timber.log.Timber.e("NavigationHost: Matrix SSO returned success but no login token")
                    }
                } else {
                    timber.log.Timber.w("NavigationHost: Matrix SSO cancelled or failed")
                }
            }

            // Show error screen if no workspace ID is set
            if (workspaceId == null) {
                timber.log.Timber.e("NavigationHost: No workspace ID found when navigating to chat screen")
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Text(
                            text = "Workspace Not Available",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = "Please wait for workspace sync to complete or restart the app",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
                return@composable
            }

            timber.log.Timber.d("NavigationHost: Opening chat with workspaceId: $workspaceId")

            ChatRoomListScreen(
                workspaceId = workspaceId,
                onRoomClick = { roomId ->
                    navController.navigate("chat/$roomId")
                },
                onSignInToMatrixClick = {
                    timber.log.Timber.d("NavigationHost: Sign in to Matrix clicked!")
                    try {
                        // Get Matrix homeserver URL from settings
                        val backendUrl = com.daylink.app.settings.AppSettings.getServerUrl(context)
                        timber.log.Timber.d("NavigationHost: Backend URL: $backendUrl")

                        val matrixUrl = deriveMatrixUrl(backendUrl)
                        timber.log.Timber.d("NavigationHost: Matrix URL: $matrixUrl")

                        // Create and launch MatrixSsoActivity
                        val intent = com.daylink.app.ui.screens.chat.MatrixSsoActivity.createIntent(context, matrixUrl)
                        timber.log.Timber.d("NavigationHost: Created intent, launching...")

                        matrixSsoLauncher.launch(intent)
                        timber.log.Timber.d("NavigationHost: MatrixSsoActivity launched")
                    } catch (e: Exception) {
                        timber.log.Timber.e(e, "NavigationHost: Failed to launch Matrix SSO")
                    }
                },
                viewModel = chatRoomListViewModel
            )
        }

        // Chat conversation screen (Feature 096: Android Chat Frontend - Phase 3)
        composable("chat/{roomId}") { backStackEntry ->
            val context = LocalContext.current
            val roomId = backStackEntry.arguments?.getString("roomId") ?: return@composable
            val currentUserId = AppSettings.getCurrentUserId(context) ?: return@composable
            val currentUserName = AppSettings.getCurrentUsername(context)

            ChatConversationScreen(
                roomId = roomId,
                currentUserId = currentUserId,
                currentUserDisplayName = currentUserName,
                onBackClick = { navController.navigateUp() }
            )
        }

        // Notes list screen
        composable("notes") {
            com.daylink.app.ui.notes.NotesListScreen(
                onNavigateToNoteDetail = { noteId ->
                    navController.navigate("notes/$noteId")
                },
                onNavigateToNoteCreate = {
                    navController.navigate("notes/create")
                }
            )
        }

        // Note detail screen (edit existing note)
        composable("notes/{noteId}") { backStackEntry ->
            val noteId = backStackEntry.arguments?.getString("noteId") ?: return@composable
            com.daylink.app.ui.notes.NoteDetailScreen(
                noteId = noteId,
                onNavigateBack = { navController.navigateUp() }
            )
        }

        // Note create screen (create new note)
        composable("notes/create") {
            com.daylink.app.ui.notes.NoteDetailScreen(
                noteId = null,
                onNavigateBack = { navController.navigateUp() }
            )
        }

        // Project detail screen (Feature 020: Phase 6 - T100, T102)
        composable("project/{projectId}") { backStackEntry ->
            val projectId = backStackEntry.arguments?.getString("projectId") ?: return@composable
            ProjectDetailScreen(
                projectId = projectId,
                onNavigateBack = { navController.navigateUp() },
                onNavigateToCreateTask = { navController.navigate("project/$projectId/create-task") },
                onNavigateToTaskDetail = { taskId ->
                    navController.navigate("task/$taskId")
                }
            )
        }

        // Issue detail screen (Feature 020: Phase 6 - T101, T102)
        composable("issue/{issueId}") { backStackEntry ->
            val issueId = backStackEntry.arguments?.getString("issueId") ?: return@composable
            IssueDetailScreen(
                issueId = issueId,
                onNavigateBack = { navController.navigateUp() },
                onNavigateToConvertDialog = {
                    // Navigate to convert issue to task screen
                    navController.navigate("issue/$issueId/convert")
                }
            )
        }

        // Notification list screen (Feature 033: Phase 3 - T045)
        composable("notifications/{workspaceId}") { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: return@composable
            NotificationListScreen(
                workspaceId = workspaceId,
                onNotificationClick = { notificationId ->
                    navController.navigate("notifications/$workspaceId/$notificationId")
                },
                onManageFiltersClick = {
                    navController.navigate("notifications/$workspaceId/filters")
                },
                onFilterClick = { filterId ->
                    navController.navigate("notifications/$workspaceId/filters/$filterId/edit")
                },
                mainViewModel = mainViewModel
            )
        }

        // Notification detail screen (Feature 033: Phase 3 - T045)
        composable("notifications/{workspaceId}/{notificationId}") { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: return@composable
            val notificationId = backStackEntry.arguments?.getString("notificationId") ?: return@composable
            NotificationDetailScreen(
                notificationId = notificationId,
                workspaceId = workspaceId,
                onNavigateBack = { navController.navigateUp() },
                onCreateFilterFromNotification = { notifId ->
                    navController.navigate("notifications/$workspaceId/filters/create?notificationId=$notifId")
                }
            )
        }

        // AI chat screen for adjusting notification settings (Feature 033: Phase 8 - T111)
        composable("notifications/{workspaceId}/ai-chat") { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: return@composable
            NotificationAIChatScreen(
                workspaceId = workspaceId,
                onNavigateBack = { navController.navigateUp() }
            )
        }

        // Filter list screen - manage advanced notification filters (Phase 23)
        composable("notifications/{workspaceId}/filters") { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: return@composable
            FilterListScreen(
                workspaceId = workspaceId,
                onNavigateBack = { navController.navigateUp() },
                onFilterClick = { filterId ->
                    navController.navigate("notifications/$workspaceId/filters/$filterId/edit")
                },
                onCreateFilter = {
                    navController.navigate("notifications/$workspaceId/filters/create")
                }
            )
        }

        // Filter create screen - create new advanced notification filter (Phase 23)
        // Supports optional notificationId query parameter for quick filter creation from notification detail
        composable(
            route = "notifications/{workspaceId}/filters/create?notificationId={notificationId}",
            arguments = listOf(
                navArgument("workspaceId") { type = NavType.StringType },
                navArgument("notificationId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: return@composable
            val notificationId = backStackEntry.arguments?.getString("notificationId")
            val context = LocalContext.current
            val userId = AppSettings.getCurrentUserId(context) ?: return@composable
            val viewModel: com.daylink.app.ui.viewmodels.FilterCreateViewModel = hiltViewModel()

            // Listen for save results to navigate back only after successful save
            LaunchedEffect(Unit) {
                viewModel.saveResult.collect { result ->
                    result.onSuccess { filterId ->
                        timber.log.Timber.i("Filter created successfully: $filterId")
                        // Navigate back to list on success
                        navController.navigateUp()
                    }.onFailure { error ->
                        timber.log.Timber.e(error, "Failed to create filter")
                        // Error handling could show a Snackbar here
                        // For now, still navigate back to let user retry
                        navController.navigateUp()
                    }
                }
            }

            FilterCreateScreen(
                workspaceId = workspaceId,
                userId = userId,
                notificationId = notificationId,
                initialData = null,
                onNavigateBack = { navController.navigateUp() },
                onSave = { filter ->
                    // Save the filter using ViewModel
                    // For create screen (no filterId), always create new filter
                    // Navigation happens in LaunchedEffect after save completes
                    viewModel.createFilter(
                        workspaceId = filter.workspaceId,
                        userId = filter.userId,
                        name = filter.name,
                        description = filter.description,
                        action = filter.action,
                        priority = filter.priority,
                        isEnabled = filter.isEnabled,
                        criteria = filter.criteria
                    )
                }
            )
        }

        // Filter edit screen - edit existing advanced notification filter (Phase 23)
        composable("notifications/{workspaceId}/filters/{filterId}/edit") { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: return@composable
            val filterId = backStackEntry.arguments?.getString("filterId") ?: return@composable
            val context = LocalContext.current
            val userId = AppSettings.getCurrentUserId(context) ?: return@composable
            val viewModel: com.daylink.app.ui.viewmodels.FilterCreateViewModel = hiltViewModel()

            // Listen for save results to navigate back only after successful save
            LaunchedEffect(Unit) {
                viewModel.saveResult.collect { result ->
                    result.onSuccess { filterId ->
                        timber.log.Timber.i("Filter updated successfully: $filterId")
                        // Navigate back to list on success
                        navController.navigateUp()
                    }.onFailure { error ->
                        timber.log.Timber.e(error, "Failed to update filter")
                        // Error handling could show a Snackbar here
                        // For now, still navigate back to let user retry
                        navController.navigateUp()
                    }
                }
            }

            FilterCreateScreen(
                workspaceId = workspaceId,
                userId = userId,
                filterId = filterId, // Pass filterId to load existing filter
                onNavigateBack = { navController.navigateUp() },
                onSave = { filter ->
                    // Save the filter using ViewModel
                    // Navigation happens in LaunchedEffect after save completes
                    viewModel.updateFilter(filter)
                }
            )
        }

        // Filter view screen - view notifications filtered by advanced filters (Phase 23)
        composable("notifications/{workspaceId}/filter-view") { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: return@composable

            // Use NotificationListViewModel to get notifications
            val viewModel: NotificationListViewModel = hiltViewModel()
            val notifications by viewModel.notifications.collectAsState()

            NotificationsFilterTabScreen(
                workspaceId = workspaceId,
                notifications = notifications,
                onNotificationClick = { notificationId ->
                    navController.navigate("notifications/$workspaceId/$notificationId")
                },
                onManageFiltersClick = {
                    navController.navigate(Screen.FilterList.createRoute(workspaceId))
                }
            )
        }
    }

    // Note: Swipe-back gesture is handled automatically by NavHost
    // with predictive back gesture (Android 13+)
    // For Android 12 and below, BackHandler composable can be used:
    //
    // BackHandler(enabled = navController.previousBackStackEntry != null) {
    //     navController.popBackStack()
    // }
}
