package com.daylink.app.ui.components.modules

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Maps backend icon names (lucide-react) to Material3 ImageVectors.
 *
 * Backend modules use lucide-react icon naming (e.g., "bot", "box").
 * This utility maps those names to Material Icons equivalents.
 */
object ModuleIconMapper {

    private val iconMap: Map<String, ImageVector> = mapOf(
        // Current backend modules
        "bot" to Icons.Default.SmartToy,          // Agents (robot icon)
        "box" to Icons.Default.Inventory2,        // AgentPod (box/container icon)
        "sticky-note" to Icons.Default.StickyNote2, // Notes
        "bell" to Icons.Default.Notifications,    // Notifications
        "server" to Icons.Default.Dns,            // Server icon

        // Applications Framework modules
        "folder-kanban" to Icons.Default.FolderOpen, // Projects (folder with kanban board)
        "zap" to Icons.Default.FlashOn,              // Workflows (lightning/automation)

        // Common fallbacks (for future modules)
        "settings" to Icons.Default.Settings,
        "user" to Icons.Default.Person,
        "users" to Icons.Default.People,
        "file" to Icons.Default.Description,
        "folder" to Icons.Default.Folder,
        "calendar" to Icons.Default.CalendarToday,
        "chart" to Icons.Default.BarChart,
        "database" to Icons.Default.Storage,
        "cloud" to Icons.Default.Cloud,
        "terminal" to Icons.Default.Terminal,
        "code" to Icons.Default.Code,
        "book" to Icons.Default.MenuBook,
        "message" to Icons.Default.Message,
        "mail" to Icons.Default.Email,
        "phone" to Icons.Default.Phone,
        "image" to Icons.Default.Image,
        "video" to Icons.Default.VideoLibrary,
        "music" to Icons.Default.MusicNote,
        "download" to Icons.Default.Download,
        "upload" to Icons.Default.Upload,
        "search" to Icons.Default.Search,
        "filter" to Icons.Default.FilterList,
        "star" to Icons.Default.Star,
        "heart" to Icons.Default.Favorite,
        "lock" to Icons.Default.Lock,
        "unlock" to Icons.Default.LockOpen,
        "key" to Icons.Default.Key,
        "shield" to Icons.Default.Shield,
        "check" to Icons.Default.Check,
        "x" to Icons.Default.Close,
        "plus" to Icons.Default.Add,
        "minus" to Icons.Default.Remove,
        "edit" to Icons.Default.Edit,
        "delete" to Icons.Default.Delete,
        "trash" to Icons.Default.Delete,
        "refresh" to Icons.Default.Refresh,
        "help" to Icons.Default.HelpOutline,
        "info" to Icons.Default.Info,
        "warning" to Icons.Default.Warning,
        "error" to Icons.Default.Error,
        "success" to Icons.Default.CheckCircle,

        // Additional useful icons
        "home" to Icons.Default.Home,
        "dashboard" to Icons.Default.Dashboard,
        "widgets" to Icons.Default.Widgets,
        "apps" to Icons.Default.Apps,
        "list" to Icons.Default.List,
        "grid" to Icons.Default.GridView,
        "menu" to Icons.Default.Menu,
        "more" to Icons.Default.MoreVert,
        "share" to Icons.Default.Share,
        "link" to Icons.Default.Link,
        "attach" to Icons.Default.AttachFile,
        "copy" to Icons.Default.ContentCopy,
        "paste" to Icons.Default.ContentPaste,
        "cut" to Icons.Default.ContentCut,
        "save" to Icons.Default.Save,
        "print" to Icons.Default.Print,
        "preview" to Icons.Default.Preview,
        "visibility" to Icons.Default.Visibility,
        "visibility-off" to Icons.Default.VisibilityOff
    )

    /**
     * Map backend icon name to Material3 ImageVector.
     *
     * @param iconName Backend icon name (e.g., "bot", "box")
     * @return Material3 ImageVector, defaults to Extension icon if unmapped
     */
    fun getIcon(iconName: String?): ImageVector {
        if (iconName == null) return Icons.Default.Extension

        return iconMap[iconName.lowercase()] ?: Icons.Default.Extension
    }

    /**
     * Icon used for the modules navigation item itself.
     */
    val modulesNavIcon: ImageVector = Icons.Default.Extension
}
