package com.daylink.app

import android.net.Uri
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.launch
import com.daylink.app.audio.SpeechRecognizerManager
import com.daylink.app.audio.TtsManager
import com.daylink.app.audio.TtsInterface
import com.daylink.app.ui.screens.ChatScreen
import com.daylink.app.ui.screens.ChatListScreen as AiBotChatListScreen
import com.daylink.app.ui.screens.ConversationHistoryScreen
import com.daylink.app.ui.screens.HistoryScreen
import com.daylink.app.ui.screens.SettingsScreen
import com.daylink.app.ui.screens.ServerConfigScreen
import com.daylink.app.ui.screens.StatisticsScreen
import com.daylink.app.ui.theme.AppTheme
// Matrix chat screens (Feature 096)
import com.daylink.app.ui.screens.chat.ChatRoomListScreen
import com.daylink.app.ui.screens.chat.ChatConversationScreen
import com.daylink.app.ui.screens.chat.CreateRoomScreen
// Native chat feature screens (Feature 006 - DEPRECATED)
import com.daylink.app.ui.screens.chat.ChatListScreen as NativeChatListScreen
import com.daylink.app.ui.screens.chat.ConversationScreen
import com.daylink.app.ui.screens.chat.UserSearchScreen
import com.daylink.app.ui.screens.chat.WorkspaceCreationScreen
// Workspace management screens (Feature 019)
import com.daylink.app.ui.screens.workspace.WorkspaceListScreen
import com.daylink.app.ui.screens.workspace.CreateWorkspaceScreen
// Project and Task screens (Feature 017 - Phase 3)
import com.daylink.app.ui.screens.projects.ProjectsListScreen
import com.daylink.app.ui.screens.projects.CreateProjectScreen
import com.daylink.app.ui.screens.projects.ProjectDetailScreen
import com.daylink.app.ui.screens.projects.CreateTaskScreen
import com.daylink.app.ui.screens.projects.TaskDetailScreen
// Issues screens (Feature 017 - Phase 4)
import com.daylink.app.ui.screens.issues.IssuesListScreen
import com.daylink.app.ui.screens.issues.CreateIssueScreen
import com.daylink.app.ui.screens.issues.IssueDetailScreen
import com.daylink.app.ui.screens.issues.TriageScreen
// Notifications screens (Feature 033)
import com.daylink.app.ui.notifications.NotificationListScreen
import com.daylink.app.ui.notifications.NotificationDetailScreen
// Advanced Filters screens (Phase 23)
import com.daylink.app.ui.screens.notifications.FilterListScreen
import com.daylink.app.ui.screens.notifications.FilterCreateScreen
import com.daylink.app.ui.screens.notifications.NotificationsFilterTabScreen
import com.daylink.app.ui.viewmodels.NotificationListViewModel
import androidx.compose.ui.platform.LocalContext
import com.daylink.app.settings.AppSettings
import timber.log.Timber
// Bottom navigation (Feature 017)
import com.daylink.app.ui.components.common.BottomNavTab
import com.daylink.app.ui.components.common.DaylinkBottomNav
import com.daylink.app.ui.components.common.AiInputBar
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
// Workspace ViewModel
import com.daylink.app.ui.viewmodels.WorkspaceViewModel
// Space ViewModel
import com.daylink.app.ui.viewmodels.SpaceViewModel
// Setup Wizard
import com.daylink.app.ui.wizard.SetupWizardScreen
import com.daylink.app.ui.wizard.MigrationHelper
// Beautiful design inspired by Next.js frontend (Feature 021)
// Chat data models
import com.daylink.app.data.chat.User
// Top App Bar
import com.daylink.app.ui.components.common.DaylinkTopAppBar
import com.daylink.app.network.models.SpaceDto
// Modules system (Feature 050)
import com.daylink.app.ui.components.modules.ModulesDropup
import com.daylink.app.ui.viewmodels.ModulesViewModel
import com.daylink.app.ui.viewmodels.ModulesUiState
import com.daylink.app.ui.screens.modules.ModulePlaceholderScreen
// Voice Assistant (Feature 070)
import com.daylink.app.ui.screens.voice.VoiceSessionScreen

@Composable
fun DaylinkApp(
    speech: SpeechRecognizerManager,
    tts: TtsInterface,
    mainViewModel: MainViewModel = viewModel()
) {
    val colorTheme by mainViewModel.colorTheme.collectAsState()
    val themeMode by mainViewModel.themeMode.collectAsState()

    AppTheme(
        userMainColor = androidx.compose.ui.graphics.Color(colorTheme),
        themeMode = themeMode
    ) {
        val nav = rememberNavController()
        AppNavHost(nav, speech, tts, mainViewModel)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppNavHost(
    nav: NavHostController,
    speech: SpeechRecognizerManager,
    tts: TtsInterface,
    mainViewModel: MainViewModel
) {
    val context = LocalContext.current

    // Perform migration for existing users first (runs once per composition)
    LaunchedEffect(Unit) {
        MigrationHelper.migrateExistingUserIfNeeded(context)
    }

    // Determine start destination based on setup wizard completion
    val startDestination = if (!AppSettings.isSetupWizardCompleted(context)) {
        SETUP_WIZARD_ROUTE
    } else {
        "main_app"
    }

    // Root-level NavHost that determines wizard vs main app
    NavHost(navController = nav, startDestination = startDestination) {
        // ============================================================
        // SETUP WIZARD - Full screen, no scaffold
        // ============================================================
        composable(SETUP_WIZARD_ROUTE) {
            SetupWizardScreen(
                onSetupComplete = {
                    // Navigate to main app (starts at Chat tab)
                    nav.navigate("main_app") {
                        popUpTo(SETUP_WIZARD_ROUTE) { inclusive = true }
                    }
                }
            )
        }

        // ============================================================
        // MAIN APP - With scaffold, top bar, and bottom navigation
        // ============================================================
        composable("main_app") {
            // Create a nested nav controller for the main app screens
            val mainAppNav = rememberNavController()
            MainAppScaffold(mainAppNav, speech, tts, mainViewModel)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainAppScaffold(
    nav: NavHostController,
    speech: SpeechRecognizerManager,
    tts: TtsInterface,
    mainViewModel: MainViewModel
) {
    val ttsEnabledState by mainViewModel.ttsEnabled.collectAsState()

    // Get WorkspaceViewModel for workspace management
    val workspaceViewModel: WorkspaceViewModel = hiltViewModel()
    val currentWorkspaceId by workspaceViewModel.currentWorkspaceId.collectAsState()
    val workspaces by workspaceViewModel.workspaces.collectAsState()

    // Get SpaceViewModel for space management
    val spaceViewModel: SpaceViewModel = hiltViewModel()
    val spaces by spaceViewModel.spaces.collectAsState()
    val selectedSpace by spaceViewModel.selectedSpace.collectAsState()
    val isLoadingSpaces by spaceViewModel.isLoading.collectAsState()

    // Get ModulesViewModel for modules system
    val modulesViewModel: ModulesViewModel = hiltViewModel()
    val modulesUiState by modulesViewModel.uiState.collectAsState()
    val isModulesDropupVisible by modulesViewModel.isDropupVisible.collectAsState()

    // Get current workspace
    val currentWorkspace = remember(workspaces, currentWorkspaceId) {
        workspaces.firstOrNull { it.id == currentWorkspaceId }
    }

    // Load user information from OIDC token storage
    val context = LocalContext.current
    var userName by remember { mutableStateOf<String?>(null) }
    var userEmail by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val oidcTokenStorage = com.daylink.app.auth.oidc.OidcTokenStorage(context)
        val authState = oidcTokenStorage.loadAuthState()
        if (authState != null) {
            userName = authState.userName
            userEmail = authState.userEmail
        }
    }

    // Get user initial for avatar
    val userInitial = remember(userName) {
        userName?.firstOrNull()?.uppercaseChar()?.toString() ?: "U"
    }

    // Bottom navigation state
    val navBackStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // AI input bar state
    var aiQuery by remember { mutableStateOf("") }

    // Get visible modules for the dropup
    val visibleModules = when (val state = modulesUiState) {
        is ModulesUiState.Success -> state.visibleModules
        else -> emptyList()
    }

    // Determine selected tab based on current route
    // Note: APPS tab shows as selected when on a module screen
    val selectedTab = when {
        currentRoute?.startsWith("native_chat_list") == true ||
        currentRoute?.startsWith("conversation/") == true ||
        currentRoute?.startsWith("workspace/") == true ||
        currentRoute?.startsWith("user_search") == true ||
        currentRoute?.startsWith("workspace_creation") == true ||
        currentRoute?.startsWith("chat/") == true -> BottomNavTab.CHAT

        currentRoute?.startsWith("voice-session") == true -> BottomNavTab.ASSISTANT

        currentRoute?.startsWith("notifications") == true -> BottomNavTab.NOTIFICATIONS

        // Module routes (notes, etc.) should show APPS tab as selected
        currentRoute?.startsWith("notes") == true ||
        currentRoute?.startsWith("module/") == true -> BottomNavTab.APPS

        else -> BottomNavTab.CHAT // Default to Chat tab
    }

    // Wrap entire Scaffold in Box to allow ModulesDropup to render on top of everything
    Box(modifier = Modifier.fillMaxSize()) {
        // Clean scaffold with top and bottom navigation (Feature 021 - Beautiful Design)
        Scaffold(
            topBar = {
                // Show top app bar on all main screens except settings
                val shouldShowTopBar = currentRoute != "settings" && currentRoute != "server_config" &&
                    currentRoute != "statistics" && currentRoute != "conversation_history" &&
                    currentRoute != "history"

                if (shouldShowTopBar) {
                    DaylinkTopAppBar(
                        userInitial = userInitial,
                        userName = userName,
                        userEmail = userEmail,
                        onUserClick = {
                            nav.navigate("settings")
                        },
                        workspaces = workspaces,
                        currentWorkspace = currentWorkspace,
                        onWorkspaceSelect = { workspace ->
                            workspaceViewModel.switchWorkspace(workspace.id)
                        },
                        spaces = spaces,
                        currentSpace = selectedSpace,
                        onSpaceSelect = { space ->
                            spaceViewModel.selectSpace(space.id)
                        },
                        isLoadingSpaces = isLoadingSpaces,
                        onSettingsClick = {
                            nav.navigate("settings")
                        }
                    )
                }
            },
            bottomBar = {
                // Show bottom navigation on all main screens except settings
                val shouldShowBottomNav = currentRoute != "settings" && currentRoute != "server_config" &&
                    currentRoute != "statistics" && currentRoute != "conversation_history" &&
                    currentRoute != "history"

                if (shouldShowBottomNav) {
                    Column {
                        // AI Input Bar - always visible above nav
                        AiInputBar(
                            query = aiQuery,
                            onQueryChange = { aiQuery = it },
                            onVoiceClick = {
                                // Navigate to Voice Assistant session
                                nav.navigate("voice-session") {
                                    popUpTo("voice-session") { inclusive = false }
                                    launchSingleTop = true
                                }
                            },
                            onSubmit = {
                                // Navigate to Chat with query (text-based interaction)
                                if (aiQuery.isNotBlank()) {
                                    val encodedMessage = Uri.encode(aiQuery)
                                    nav.navigate("chat/default?initialMessage=$encodedMessage") {
                                        launchSingleTop = true
                                    }
                                    aiQuery = ""  // Clear after navigation
                                }
                            }
                        )

                        // Bottom navigation bar only (no dropup here)
                        DaylinkBottomNav(
                            selectedTab = selectedTab,
                            onTabSelected = { tab ->
                                when (tab) {
                                    BottomNavTab.APPS -> {
                                        // Toggle modules dropup instead of navigating
                                        modulesViewModel.toggleDropup()
                                    }
                                    BottomNavTab.ASSISTANT -> nav.navigate("voice-session") {
                                        popUpTo("voice-session") { inclusive = false }
                                        launchSingleTop = true
                                    }
                                    BottomNavTab.CHAT -> nav.navigate("chat") {
                                        popUpTo("chat") { inclusive = false }
                                        launchSingleTop = true
                                    }
                                    BottomNavTab.NOTIFICATIONS -> {
                                        android.util.Log.d("DaylinkApp", "🔥 NOTIFICATIONS TAB CLICKED! currentWorkspaceId=$currentWorkspaceId")
                                        val workspaceId = currentWorkspaceId
                                        if (workspaceId == null) {
                                            android.util.Log.w("DaylinkApp", "❌ No workspace selected, cannot navigate to notifications")
                                            return@DaylinkBottomNav
                                        }
                                        android.util.Log.d("DaylinkApp", "✅ Navigating to notifications with workspace: $workspaceId")
                                        nav.navigate("notifications/$workspaceId") {
                                            popUpTo("notifications/$workspaceId") { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            },
                            isModulesDropupVisible = isModulesDropupVisible,
                            onModulesClick = { modulesViewModel.toggleDropup() }
                        )
                    }
                }
            }
        ) { paddingValues ->
            // Main content area
            Box(modifier = Modifier.padding(paddingValues)) {
                MainNavHost(nav, speech, tts, mainViewModel, modulesViewModel, currentWorkspaceId, selectedTab)
            }
        }

        // ModulesDropup OUTSIDE Scaffold - renders on top of everything including bottomBar
        // This ensures proper z-ordering so the dropup appears above the navigation bar
        ModulesDropup(
            modules = visibleModules,
            isVisible = isModulesDropupVisible,
            onDismiss = { modulesViewModel.setDropupVisible(false) },
            onModuleClick = { module ->
                nav.navigate("module/${module.identifier}")
                modulesViewModel.setDropupVisible(false)
            }
        )
    }
}

// Route constants
const val SETUP_WIZARD_ROUTE = "setup_wizard"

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
        timber.log.Timber.e(e, "DaylinkApp: Failed to derive Matrix URL from API URL: $apiUrl")
        // Fallback to .local for local dev
        return "https://matrix.daylink.local"
    }
}

@Composable
private fun MainNavHost(
    nav: NavHostController,
    speech: SpeechRecognizerManager,
    tts: TtsInterface,
    mainViewModel: MainViewModel,
    modulesViewModel: ModulesViewModel,
    currentWorkspaceId: String?,
    selectedTab: BottomNavTab
) {
    val ttsEnabledState by mainViewModel.ttsEnabled.collectAsState()

    // Start at Chat tab (Matrix chat)
    NavHost(navController = nav, startDestination = "chat") {

        // ============================================================
        // CHAT TAB - Matrix chat with workspace rooms (Feature 096)
        // ============================================================
        composable("chat") {
            val context = LocalContext.current
            val workspaceId = AppSettings.getCurrentWorkspaceId(context)

            // Get ViewModel to handle SSO callback
            val chatRoomListViewModel: com.daylink.app.ui.viewmodels.chat.ChatRoomListViewModel = hiltViewModel()

            // LaunchedEffect to log composable lifecycle
            LaunchedEffect(Unit) {
                timber.log.Timber.d("MainNavHost: chat composable CREATED")
            }
            androidx.compose.runtime.DisposableEffect(Unit) {
                timber.log.Timber.d("MainNavHost: chat composable ENTERED")
                onDispose {
                    timber.log.Timber.d("MainNavHost: chat composable DISPOSED")
                }
            }

            // Activity result launcher for Matrix SSO
            val matrixSsoLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
            ) { result ->
                timber.log.Timber.d("MainNavHost: *** ACTIVITY RESULT CALLBACK TRIGGERED ***")
                timber.log.Timber.d("MainNavHost: resultCode = ${result.resultCode} (RESULT_OK = ${android.app.Activity.RESULT_OK})")
                if (result.resultCode == android.app.Activity.RESULT_OK) {
                    val loginToken = result.data?.getStringExtra("login_token")
                    timber.log.Timber.d("MainNavHost: loginToken = ${if (loginToken.isNullOrBlank()) "NULL/BLANK" else "present (${loginToken.length} chars)"}")
                    if (!loginToken.isNullOrBlank()) {
                        timber.log.Timber.d("MainNavHost: Matrix SSO success, exchanging token")
                        chatRoomListViewModel.onMatrixSsoSuccess(loginToken)
                    } else {
                        timber.log.Timber.e("MainNavHost: Matrix SSO returned success but no login token")
                    }
                } else {
                    timber.log.Timber.w("MainNavHost: Matrix SSO cancelled or failed, resultCode = ${result.resultCode}")
                }
            }

            timber.log.Timber.d("MainNavHost: matrixSsoLauncher created: $matrixSsoLauncher")

            // Show error screen if no workspace ID is set
            if (workspaceId == null) {
                timber.log.Timber.e("MainNavHost: No workspace ID found when navigating to chat screen")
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

            timber.log.Timber.d("MainNavHost: Opening chat with workspaceId: $workspaceId")
            ChatRoomListScreen(
                workspaceId = workspaceId,
                onRoomClick = { roomId ->
                    nav.navigate("chat/$roomId")
                },
                onCreateRoomClick = {
                    nav.navigate("chat/create")
                },
                onSignInToMatrixClick = {
                    timber.log.Timber.d("MainNavHost: Sign in to Matrix clicked!")
                    try {
                        // Get Matrix homeserver URL from settings
                        val backendUrl = AppSettings.getServerUrl(context)
                        timber.log.Timber.d("MainNavHost: Backend URL: $backendUrl")

                        // Derive Matrix URL (same logic as MatrixAuthRepository)
                        val matrixUrl = deriveMatrixUrl(backendUrl)
                        timber.log.Timber.d("MainNavHost: Matrix URL: $matrixUrl")

                        // Create and launch MatrixSsoActivity
                        val intent = com.daylink.app.ui.screens.chat.MatrixSsoActivity.createIntent(context, matrixUrl)
                        timber.log.Timber.d("MainNavHost: Created intent, launching...")

                        matrixSsoLauncher.launch(intent)
                        timber.log.Timber.d("MainNavHost: MatrixSsoActivity launched")
                    } catch (e: Exception) {
                        timber.log.Timber.e(e, "MainNavHost: Failed to launch Matrix SSO")
                    }
                },
                viewModel = chatRoomListViewModel
            )
        }

        // Create room screen (Feature 096 - Phase 4)
        composable("chat/create") {
            val context = LocalContext.current
            val workspaceId = AppSettings.getCurrentWorkspaceId(context) ?: return@composable

            CreateRoomScreen(
                workspaceId = workspaceId,
                onRoomCreated = {
                    // Navigate back to room list after successful creation
                    nav.popBackStack()
                },
                onNavigateBack = { nav.navigateUp() }
            )
        }

        // Chat conversation screen (Feature 096)
        composable("chat/{roomId}") { backStackEntry ->
            val context = LocalContext.current
            val roomId = backStackEntry.arguments?.getString("roomId") ?: return@composable
            val currentUserId = AppSettings.getCurrentUserId(context) ?: return@composable
            val currentUserName = AppSettings.getCurrentUsername(context)

            ChatConversationScreen(
                roomId = roomId,
                currentUserId = currentUserId,
                currentUserDisplayName = currentUserName,
                onBackClick = { nav.navigateUp() }
            )
        }

        // OLD CHAT - Native chat with DMs and workspace conversations (DEPRECATED)
        // Kept for backward compatibility but not accessible from bottom nav
        composable("native_chat_list") {
            NativeChatListScreen(navController = nav)
        }

        composable(
            route = "conversation/{conversationId}",
            arguments = listOf(navArgument("conversationId") { type = NavType.StringType })
        ) { backStackEntry ->
            ConversationScreen(navController = nav)
        }

        composable(
            route = "workspace/{workspaceId}",
            arguments = listOf(navArgument("workspaceId") { type = NavType.StringType })
        ) { backStackEntry ->
            ConversationScreen(navController = nav)
        }

        composable("user_search") {
            UserSearchScreen(navController = nav)
        }

        composable("workspace_creation") {
            WorkspaceCreationScreen(navController = nav)
        }

        // ============================================================
        // ASSISTANT TAB - Voice Assistant (Feature 070)
        // ============================================================
        composable("voice-session") {
            VoiceSessionScreen(
                onNavigateBack = { nav.popBackStack() }
            )
        }

        // ============================================================
        // PROJECTS TAB - Project management with Notion sidebar
        // ============================================================
        composable(
            route = "projects/{workspaceId}",
            arguments = listOf(navArgument("workspaceId") { type = NavType.StringType })
        ) { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: "default"
            ProjectsListScreen(
                workspaceId = workspaceId,
                onNavigateToCreateProject = { nav.navigate("create_project/$workspaceId") },
                onNavigateToProjectDetail = { projectId -> nav.navigate("project/$projectId") },
                onNavigateToWorkspaceList = { nav.navigate("workspaces") }
            )
        }

        composable(
            route = "create_project/{workspaceId}",
            arguments = listOf(navArgument("workspaceId") { type = NavType.StringType })
        ) { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: "default"
            CreateProjectScreen(
                workspaceId = workspaceId,
                onNavigateBack = { nav.popBackStack() },
                onProjectCreated = { projectId -> nav.navigate("project/$projectId") }
            )
        }

        composable(
            route = "project/{projectId}",
            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
        ) { backStackEntry ->
            val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
            ProjectDetailScreen(
                projectId = projectId,
                onNavigateBack = { nav.popBackStack() },
                onNavigateToCreateTask = { nav.navigate("create_task/$projectId") },
                onNavigateToTaskDetail = { taskId -> nav.navigate("task/$taskId") }
            )
        }

        composable(
            route = "create_task/{projectId}",
            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
        ) { backStackEntry ->
            val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
            // TODO: Load workspace members for task assignment
            val workspaceMembers = emptyList<User>()

            CreateTaskScreen(
                projectId = projectId,
                workspaceMembers = workspaceMembers,
                onNavigateBack = { nav.popBackStack() },
                onTaskCreated = { taskId -> nav.navigate("task/$taskId") }
            )
        }

        composable(
            route = "task/{taskId}",
            arguments = listOf(navArgument("taskId") { type = NavType.StringType })
        ) { backStackEntry ->
            val taskId = backStackEntry.arguments?.getString("taskId") ?: ""
            TaskDetailScreen(
                taskId = taskId,
                onNavigateBack = { nav.popBackStack() },
                onEditTask = { nav.navigate("task/$taskId/edit") },
                onNavigateToSubtask = { subtaskId -> nav.navigate("task/$subtaskId") }
            )
        }

        // ============================================================
        // ISSUES TAB - Issue management with Notion sidebar
        // ============================================================
        composable(
            route = "issues/{workspaceId}",
            arguments = listOf(navArgument("workspaceId") { type = NavType.StringType })
        ) { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: "default"
            IssuesListScreen(
                workspaceId = workspaceId,
                onNavigateToCreateIssue = { nav.navigate("create_issue/$workspaceId") },
                onNavigateToIssueDetail = { issueId -> nav.navigate("issue/$issueId") },
                onNavigateToTriage = { nav.navigate("triage/$workspaceId") },
                onNavigateToWorkspaceList = { nav.navigate("workspaces") }
            )
        }

        composable(
            route = "create_issue/{workspaceId}",
            arguments = listOf(navArgument("workspaceId") { type = NavType.StringType })
        ) { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: "default"
            CreateIssueScreen(
                workspaceId = workspaceId,
                onNavigateBack = { nav.popBackStack() },
                onIssueCreated = { issueId -> nav.navigate("issue/$issueId") }
            )
        }

        composable(
            route = "issue/{issueId}",
            arguments = listOf(navArgument("issueId") { type = NavType.StringType })
        ) { backStackEntry ->
            val issueId = backStackEntry.arguments?.getString("issueId") ?: ""
            var showConvertDialog by remember { mutableStateOf(false) }

            IssueDetailScreen(
                issueId = issueId,
                onNavigateBack = { nav.popBackStack() },
                onNavigateToConvertDialog = { showConvertDialog = true }
            )

            // Convert issue to task dialog (shown as overlay)
            if (showConvertDialog) {
                // TODO: Implement ConvertIssueToTaskDialog composable
                // For now, navigate to a convert screen route
                LaunchedEffect(Unit) {
                    nav.navigate("issue/$issueId/convert")
                    showConvertDialog = false
                }
            }
        }

        composable(
            route = "triage/{workspaceId}",
            arguments = listOf(navArgument("workspaceId") { type = NavType.StringType })
        ) { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: "default"
            TriageScreen(
                workspaceId = workspaceId,
                onNavigateBack = { nav.popBackStack() },
                onNavigateToIssueDetail = { issueId -> nav.navigate("issue/$issueId") }
            )
        }

        // ============================================================
        // NOTES TAB - Notes management (Google Keep-style)
        // ============================================================
        composable("notes") {
            com.daylink.app.ui.notes.NotesListScreen(
                onNavigateToNoteDetail = { noteId ->
                    nav.navigate("notes/$noteId")
                },
                onNavigateToNoteCreate = {
                    nav.navigate("notes/create")
                }
            )
        }

        composable(
            route = "notes/{noteId}",
            arguments = listOf(navArgument("noteId") { type = NavType.StringType })
        ) { backStackEntry ->
            val noteId = backStackEntry.arguments?.getString("noteId") ?: ""
            com.daylink.app.ui.notes.NoteDetailScreen(
                noteId = noteId,
                onNavigateBack = { nav.popBackStack() }
            )
        }

        composable("notes/create") {
            com.daylink.app.ui.notes.NoteDetailScreen(
                noteId = null,
                onNavigateBack = { nav.popBackStack() }
            )
        }

        // ============================================================
        // NOTIFICATIONS TAB - Notification management (Feature 033)
        // ============================================================
        composable(
            route = "notifications/{workspaceId}",
            arguments = listOf(navArgument("workspaceId") { type = NavType.StringType })
        ) { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: "default"
            android.util.Log.d("DaylinkApp", "🔥🔥🔥 notifications/{workspaceId} route TRIGGERED with workspaceId: $workspaceId")
            NotificationListScreen(
                workspaceId = workspaceId,
                onNotificationClick = { notificationId ->
                    nav.navigate("notification/$workspaceId/$notificationId")
                },
                onManageFiltersClick = {
                    nav.navigate("notifications/$workspaceId/filters")
                },
                onFilterClick = { filterId ->
                    android.util.Log.d("DaylinkApp", "Filter clicked! Navigating to: notifications/$workspaceId/filters/$filterId/edit")
                    nav.navigate("notifications/$workspaceId/filters/$filterId/edit")
                },
                mainViewModel = mainViewModel
            )
        }

        composable(
            route = "notification/{workspaceId}/{notificationId}",
            arguments = listOf(
                navArgument("workspaceId") { type = NavType.StringType },
                navArgument("notificationId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: "default"
            val notificationId = backStackEntry.arguments?.getString("notificationId") ?: ""
            NotificationDetailScreen(
                notificationId = notificationId,
                workspaceId = workspaceId,
                onNavigateBack = { nav.popBackStack() },
                onCreateFilterFromNotification = { notifId ->
                    android.util.Log.d("DaylinkApp", "Filter icon clicked! Navigating to: notifications/$workspaceId/filters/create?notificationId=$notifId")
                    nav.navigate("notifications/$workspaceId/filters/create?notificationId=$notifId")
                }
            )
        }

        // Filter list screen - manage advanced notification filters (Phase 23)
        composable(
            route = "notifications/{workspaceId}/filters",
            arguments = listOf(navArgument("workspaceId") { type = NavType.StringType })
        ) { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: "default"
            FilterListScreen(
                workspaceId = workspaceId,
                onNavigateBack = { nav.popBackStack() },
                onFilterClick = { filterId ->
                    nav.navigate("notifications/$workspaceId/filters/$filterId/edit")
                },
                onCreateFilter = {
                    android.util.Log.d("DaylinkApp", "CREATE FILTER CLICKED! Navigating to: notifications/$workspaceId/filters/create")
                    nav.navigate("notifications/$workspaceId/filters/create")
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
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: "default"
            val notificationId = backStackEntry.arguments?.getString("notificationId")

            // Get userId from WorkspaceViewModel
            val workspaceViewModel: WorkspaceViewModel = hiltViewModel()
            var userId by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
                userId = workspaceViewModel.getCurrentUserId()
            }

            // Show loading while fetching userId
            if (userId == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
                return@composable
            }

            // Get FilterCreateViewModel to call saveFilter
            val filterCreateViewModel: com.daylink.app.ui.viewmodels.FilterCreateViewModel = hiltViewModel()
            val coroutineScope = rememberCoroutineScope()

            // Listen for save results
            LaunchedEffect(Unit) {
                filterCreateViewModel.saveResult.collect { result ->
                    result.onSuccess { filterId ->
                        android.util.Log.d("DaylinkApp", "Filter saved successfully: $filterId")
                        nav.popBackStack()
                    }.onFailure { error ->
                        android.util.Log.e("DaylinkApp", "Failed to save filter", error)
                        // TODO: Show error message to user
                    }
                }
            }

            FilterCreateScreen(
                workspaceId = workspaceId,
                userId = userId!!,
                notificationId = notificationId,
                initialData = null,
                viewModel = filterCreateViewModel,
                onNavigateBack = { nav.popBackStack() },
                onSave = { filter ->
                    android.util.Log.d("DaylinkApp", "onSave called with filter: ${filter.name}")
                    // Call ViewModel to save the filter to database
                    filterCreateViewModel.saveFilter(filter)
                }
            )
        }

        // Filter edit screen - edit existing advanced notification filter (Phase 23)
        composable(
            route = "notifications/{workspaceId}/filters/{filterId}/edit",
            arguments = listOf(
                navArgument("workspaceId") { type = NavType.StringType },
                navArgument("filterId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: "default"
            val filterId = backStackEntry.arguments?.getString("filterId") ?: return@composable

            // Get userId from WorkspaceViewModel (same pattern as create route)
            val workspaceViewModel: WorkspaceViewModel = hiltViewModel()
            var userId by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
                userId = workspaceViewModel.getCurrentUserId()
            }

            // Show loading while fetching userId
            if (userId == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
                return@composable
            }

            // Get FilterCreateViewModel to call saveFilter
            val filterCreateViewModel: com.daylink.app.ui.viewmodels.FilterCreateViewModel = hiltViewModel()
            val coroutineScope = rememberCoroutineScope()

            // Listen for save results
            LaunchedEffect(Unit) {
                filterCreateViewModel.saveResult.collect { result ->
                    result.onSuccess { filterId ->
                        android.util.Log.d("DaylinkApp", "Filter updated successfully: $filterId")
                        nav.popBackStack()
                    }.onFailure { error ->
                        android.util.Log.e("DaylinkApp", "Failed to update filter", error)
                        // TODO: Show error message to user
                    }
                }
            }

            FilterCreateScreen(
                workspaceId = workspaceId,
                userId = userId!!,
                filterId = filterId, // Pass filterId to load existing filter
                viewModel = filterCreateViewModel,
                onNavigateBack = { nav.popBackStack() },
                onSave = { filter ->
                    android.util.Log.d("DaylinkApp", "onSave called for edit with filter: ${filter.name}")
                    // Call ViewModel to update the filter in database
                    filterCreateViewModel.saveFilter(filter)
                }
            )
        }

        // Filter view screen - view notifications filtered by advanced filters (Phase 23)
        composable(
            route = "notifications/{workspaceId}/filter-view",
            arguments = listOf(navArgument("workspaceId") { type = NavType.StringType })
        ) { backStackEntry ->
            val workspaceId = backStackEntry.arguments?.getString("workspaceId") ?: "default"

            // Use NotificationListViewModel to get notifications
            val viewModel: NotificationListViewModel = hiltViewModel()
            val notifications by viewModel.notifications.collectAsState()

            NotificationsFilterTabScreen(
                workspaceId = workspaceId,
                notifications = notifications,
                onNotificationClick = { notificationId ->
                    nav.navigate("notification/$workspaceId/$notificationId")
                },
                onManageFiltersClick = {
                    nav.navigate("notifications/$workspaceId/filters")
                }
            )
        }

        // ============================================================
        // VOICE TAB - AI chat with ChatGPT
        // ============================================================
        composable(
            route = "chat/{chatId}?initialMessage={initialMessage}",
            arguments = listOf(
                navArgument("chatId") { type = NavType.StringType },
                navArgument("initialMessage") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val chatId = backStackEntry.arguments?.getString("chatId") ?: "default"
            val initialMessage = backStackEntry.arguments?.getString("initialMessage")

            ChatScreen(
                initialMessage = initialMessage,
                chatId = chatId,
                onOpenSettings = { nav.navigate("settings") },
                onOpenHistory = { nav.navigate("conversation_history") },
                onOpenStatistics = { nav.navigate("statistics") },
                onOpenChatList = { nav.navigate("native_chat_list") },
                speech = speech,
                tts = tts,
                mainViewModel = mainViewModel
            )
        }

        // Legacy AI bot screens (kept for backward compatibility)
        composable("chat_list") {
            AiBotChatListScreen(
                onChatSelected = { chatId -> nav.navigate("chat/$chatId") }
            )
        }

        // ============================================================
        // WORKSPACE MANAGEMENT
        // ============================================================
        composable("workspaces") {
            WorkspaceListScreen(
                onNavigateToCreate = { nav.navigate("create_workspace") },
                onWorkspaceSelected = { workspaceId ->
                    nav.navigate("projects/$workspaceId")
                }
            )
        }

        composable("create_workspace") {
            CreateWorkspaceScreen(
                onNavigateBack = { nav.popBackStack() }
            )
        }

        // ============================================================
        // SETTINGS AND UTILITIES
        // ============================================================
        composable("settings") {
            SettingsScreen(
                navController = nav,
                mainViewModel = mainViewModel,
                modulesViewModel = modulesViewModel, // Pass shared instance from AppNavHost
                ttsEnabled = ttsEnabledState,
                onTtsEnabledChange = { mainViewModel.setTtsEnabled(it) },
                onColorThemeChange = { mainViewModel.setColorTheme(it) }
            )
        }

        composable("server_config") {
            ServerConfigScreen(
                onNavigateBack = { nav.popBackStack() }
            )
        }

        composable("statistics") {
            StatisticsScreen(
                onBackClick = { nav.popBackStack() }
            )
        }

        composable("history") {
            HistoryScreen(
                navController = nav,
                tts = tts
            )
        }

        composable("conversation_history") {
            ConversationHistoryScreen(
                onBackClick = { nav.popBackStack() }
            )
        }

        // ============================================================
        // MATRIX CHAT - Matrix-based chat system (Feature 096)
        // ============================================================
        composable(
            route = "chat_room/{roomId}",
            arguments = listOf(navArgument("roomId") { type = NavType.StringType })
        ) { backStackEntry ->
            val roomId = backStackEntry.arguments?.getString("roomId") ?: return@composable
            val context = androidx.compose.ui.platform.LocalContext.current
            val currentUserId = com.daylink.app.settings.AppSettings.getCurrentUserId(context)
            val currentUserName = com.daylink.app.settings.AppSettings.getCurrentUsername(context)

            if (currentUserId != null) {
                com.daylink.app.ui.screens.chat.ChatConversationScreen(
                    roomId = roomId,
                    currentUserId = currentUserId,
                    currentUserDisplayName = currentUserName,
                    onBackClick = { nav.popBackStack() }
                )
            } else {
                // Show error if no user ID
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    androidx.compose.material3.Text(
                        text = "User not authenticated",
                        style = androidx.compose.material3.MaterialTheme.typography.headlineMedium
                    )
                }
            }
        }

        // ============================================================
        // MODULES - Pluggable modules system (Feature 050)
        // ============================================================
        composable(
            route = "module/{identifier}",
            arguments = listOf(navArgument("identifier") { type = NavType.StringType })
        ) { backStackEntry ->
            val identifier = backStackEntry.arguments?.getString("identifier") ?: return@composable

            // Route to native implementations for modules with Android screens
            when (identifier) {
                "notes" -> {
                    com.daylink.app.ui.notes.NotesListScreen(
                        onNavigateToNoteDetail = { noteId ->
                            nav.navigate("notes/$noteId")
                        },
                        onNavigateToNoteCreate = {
                            nav.navigate("notes/create")
                        }
                    )
                }
                "chat" -> {
                    // Matrix Chat (Feature 096: Android Chat Frontend)
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val workspaceId = com.daylink.app.settings.AppSettings.getCurrentWorkspaceId(context)

                    // Get ViewModel to handle SSO callback
                    val chatRoomListViewModel: com.daylink.app.ui.viewmodels.chat.ChatRoomListViewModel = hiltViewModel()

                    // Activity result launcher for Matrix SSO
                    val matrixSsoLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
                    ) { result ->
                        if (result.resultCode == android.app.Activity.RESULT_OK) {
                            val loginToken = result.data?.getStringExtra("login_token")
                            if (!loginToken.isNullOrBlank()) {
                                timber.log.Timber.d("DaylinkApp: Matrix SSO success (module/chat), exchanging token")
                                chatRoomListViewModel.onMatrixSsoSuccess(loginToken)
                            } else {
                                timber.log.Timber.e("DaylinkApp: Matrix SSO returned success but no login token (module/chat)")
                            }
                        } else {
                            timber.log.Timber.w("DaylinkApp: Matrix SSO cancelled or failed (module/chat)")
                        }
                    }

                    if (workspaceId != null) {
                        com.daylink.app.ui.screens.chat.ChatRoomListScreen(
                            workspaceId = workspaceId,
                            onRoomClick = { roomId ->
                                nav.navigate("chat_room/$roomId")
                            },
                            onSignInToMatrixClick = {
                                timber.log.Timber.d("DaylinkApp: Sign in to Matrix clicked (module/chat)!")
                                try {
                                    // Get Matrix homeserver URL from settings
                                    val backendUrl = com.daylink.app.settings.AppSettings.getServerUrl(context)
                                    timber.log.Timber.d("DaylinkApp: Backend URL: $backendUrl")

                                    // Derive Matrix URL (same logic as main chat route)
                                    val matrixUrl = deriveMatrixUrl(backendUrl)
                                    timber.log.Timber.d("DaylinkApp: Matrix URL: $matrixUrl")

                                    // Create and launch MatrixSsoActivity
                                    val intent = com.daylink.app.ui.screens.chat.MatrixSsoActivity.createIntent(context, matrixUrl)
                                    timber.log.Timber.d("DaylinkApp: Created intent, launching... (module/chat)")

                                    matrixSsoLauncher.launch(intent)
                                    timber.log.Timber.d("DaylinkApp: MatrixSsoActivity launched (module/chat)")
                                } catch (e: Exception) {
                                    timber.log.Timber.e(e, "DaylinkApp: Failed to launch Matrix SSO (module/chat)")
                                }
                            },
                            viewModel = chatRoomListViewModel
                        )
                    } else {
                        // Show error if no workspace
                        androidx.compose.foundation.layout.Box(
                            modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            androidx.compose.foundation.layout.Column(
                                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                                modifier = androidx.compose.ui.Modifier.padding(32.dp)
                            ) {
                                androidx.compose.material3.Text(
                                    text = "Workspace Not Available",
                                    style = androidx.compose.material3.MaterialTheme.typography.headlineMedium
                                )
                                androidx.compose.material3.Text(
                                    text = "Please wait for workspace sync to complete",
                                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = androidx.compose.ui.Modifier.padding(top = 8.dp)
                                )
                            }
                        }
                    }
                }
                else -> {
                    // Show placeholder for modules without native implementation
                    ModulePlaceholderScreen(
                        identifier = identifier,
                        navController = nav
                    )
                }
            }
        }
    }
}
