package com.daylink.app.ui.navigation

/**
 * Sealed class representing all navigation destinations in the app.
 * Each screen has a route and optional arguments for deep linking.
 */
sealed class Screen(val route: String) {
    // Home & Main
    object Home : Screen("home")
    object Voice : Screen("voice")
    object VoiceSession : Screen("voice-session")

    // Chat (Feature 096: Android Chat Frontend)
    object ChatRoomList : Screen("chat")
    data class ChatConversation(val roomId: String) : Screen("chat/{roomId}") {
        companion object {
            const val route = "chat/{roomId}"
            fun createRoute(roomId: String) = "chat/$roomId"
        }
    }

    // Projects Module
    object Projects : Screen("projects")
    object CreateProject : Screen("projects/create")
    data class ProjectDetail(val projectId: String) : Screen("projects/{projectId}") {
        companion object {
            const val route = "projects/{projectId}"
            fun createRoute(projectId: String) = "projects/$projectId"
        }
    }

    data class CreateTask(val projectId: String) : Screen("projects/{projectId}/tasks/create") {
        companion object {
            const val route = "projects/{projectId}/tasks/create"
            fun createRoute(projectId: String) = "projects/$projectId/tasks/create"
        }
    }

    data class TaskDetail(val taskId: String) : Screen("tasks/{taskId}") {
        companion object {
            const val route = "tasks/{taskId}"
            fun createRoute(taskId: String) = "tasks/$taskId"
        }
    }

    // Issues Module
    object Issues : Screen("issues")
    object CreateIssue : Screen("issues/create")
    object IssueTriage : Screen("issues/triage")

    data class IssueDetail(val issueId: String) : Screen("issues/{issueId}") {
        companion object {
            const val route = "issues/{issueId}"
            fun createRoute(issueId: String) = "issues/$issueId"
        }
    }

    // Notes Module
    object Notes : Screen("notes")
    object CreateNote : Screen("notes/create")

    data class NoteDetail(val noteId: String) : Screen("notes/{noteId}") {
        companion object {
            const val route = "notes/{noteId}"
            fun createRoute(noteId: String) = "notes/$noteId"
        }
    }

    // Settings
    object Settings : Screen("settings")

    // Workspace Management (Feature 019 Phase 8)
    object WorkspaceList : Screen("workspace_list")
    object CreateWorkspace : Screen("workspace_create")
    object CreateSpace : Screen("space_create")

    data class WorkspaceSettings(val workspaceId: String) : Screen("workspace/{workspaceId}/settings") {
        companion object {
            const val route = "workspace/{workspaceId}/settings"
            fun createRoute(workspaceId: String) = "workspace/$workspaceId/settings"
        }
    }

    // Workspace Members (Feature 019 Phase 9 - T099)
    data class WorkspaceMembers(val workspaceId: String) : Screen("workspace/{workspaceId}/members") {
        companion object {
            const val route = "workspace/{workspaceId}/members"
            fun createRoute(workspaceId: String) = "workspace/$workspaceId/members"
        }
    }

    // Notification Filters (Advanced Notification Filters - Phase 23)
    data class FilterList(val workspaceId: String) : Screen("notifications/{workspaceId}/filters") {
        companion object {
            const val route = "notifications/{workspaceId}/filters"
            fun createRoute(workspaceId: String) = "notifications/$workspaceId/filters"
        }
    }

    data class FilterCreate(val workspaceId: String) : Screen("notifications/{workspaceId}/filters/create") {
        companion object {
            const val route = "notifications/{workspaceId}/filters/create"
            fun createRoute(workspaceId: String) = "notifications/$workspaceId/filters/create"
        }
    }

    data class FilterEdit(val workspaceId: String, val filterId: String) : Screen("notifications/{workspaceId}/filters/{filterId}/edit") {
        companion object {
            const val route = "notifications/{workspaceId}/filters/{filterId}/edit"
            fun createRoute(workspaceId: String, filterId: String) = "notifications/$workspaceId/filters/$filterId/edit"
        }
    }

    data class FilterView(val workspaceId: String) : Screen("notifications/{workspaceId}/filter-view") {
        companion object {
            const val route = "notifications/{workspaceId}/filter-view"
            fun createRoute(workspaceId: String) = "notifications/$workspaceId/filter-view"
        }
    }
}

/**
 * Deep link routes for Android intent filters.
 * Format: daylink://type/id
 */
object DeepLink {
    const val SCHEME = "daylink"
    const val HOST = "app"

    const val PROJECT = "$SCHEME://$HOST/project/{projectId}"
    const val TASK = "$SCHEME://$HOST/task/{taskId}"
    const val ISSUE = "$SCHEME://$HOST/issue/{issueId}"
    const val NOTE = "$SCHEME://$HOST/note/{noteId}"

    fun projectRoute(projectId: String) = "$SCHEME://$HOST/project/$projectId"
    fun taskRoute(taskId: String) = "$SCHEME://$HOST/task/$taskId"
    fun issueRoute(issueId: String) = "$SCHEME://$HOST/issue/$issueId"
    fun noteRoute(noteId: String) = "$SCHEME://$HOST/note/$noteId"
}
