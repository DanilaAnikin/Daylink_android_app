package com.daylink.app.util

/**
 * Constants - Application-wide constants
 *
 * NOTE: Updated for Feature 017 (Android Native Refactoring)
 * Added pagination and sync interval constants
 */
object Constants {
    // ============================================================================
    // Pagination Constants (NEW for Feature 017)
    // ============================================================================

    /**
     * Default page size for paginated lists (projects, tasks, issues)
     * Used by PagingSource and API queries
     */
    const val PAGE_SIZE = 50

    /**
     * Maximum page size allowed by API
     */
    const val MAX_PAGE_SIZE = 100

    // ============================================================================
    // Sync Constants (NEW for Feature 017)
    // ============================================================================

    /**
     * Sync interval for ModuleSyncWorker (in minutes)
     * WorkManager will run every 15 minutes to sync pending outbox items
     */
    const val SYNC_INTERVAL_MINUTES = 15L

    /**
     * Max retry attempts for failed API operations (outbox pattern)
     */
    const val MAX_RETRY_ATTEMPTS = 3

    /**
     * Exponential backoff delays for retries (in seconds)
     * Attempt 1: 1 second
     * Attempt 2: 2 seconds
     * Attempt 3: 4 seconds
     */
    val RETRY_DELAYS = longArrayOf(1000, 2000, 4000)

    // ============================================================================
    // Existing Constants (Preserved from previous features)
    // ============================================================================

    // NOTE: BASE_URL and WEBSOCKET_URL removed - use BuildConfig.DEFAULT_BASE_URL instead
    // This ensures URLs are configured at build time rather than hardcoded placeholders

    // Timeouts
    const val NETWORK_TIMEOUT_SECONDS = 30L
    const val WEBSOCKET_RECONNECT_DELAY_MS = 5000L
    const val WEBSOCKET_MAX_RECONNECT_ATTEMPTS = 5

    // Database
    const val DATABASE_NAME = "voice_assistant.db"
    const val DATABASE_VERSION = 12  // Updated from 11 to 12 for new entities

    // SharedPreferences
    const val PREFS_NAME = "voice_assistant_prefs"
    const val PREFS_AUTH_TOKEN = "auth_token"
    const val PREFS_USER_ID = "user_id"
    const val PREFS_WORKSPACE_ID = "current_workspace_id"

    // Token expiration (7 days)
    const val TOKEN_EXPIRATION_DAYS = 7

    // File Upload
    const val MAX_IMAGE_SIZE_MB = 5
    const val MAX_IMAGE_SIZE_BYTES = MAX_IMAGE_SIZE_MB * 1024 * 1024

    // Notification Channels
    const val CHANNEL_VOICE_SERVICE = "voice_service_channel"
    const val CHANNEL_TASK_ASSIGNMENTS = "task_assignments_channel"
    const val CHANNEL_MENTIONS = "mentions_channel"
    const val CHANNEL_PROJECT_UPDATES = "project_updates_channel"

    // WorkManager Tags
    const val WORK_TAG_SYNC = "sync_work"
    const val WORK_TAG_MESSAGE_SYNC = "message_sync_work"
    const val WORK_TAG_MODULE_SYNC = "module_sync_work"

    // Deep Linking
    const val DEEP_LINK_SCHEME = "daylink"
    const val DEEP_LINK_HOST = "app"

    // Daylink Voice Assistant
    const val WAKE_WORD = "Hey Daylink"
    const val VOICE_COMMAND_TIMEOUT_MS = 10000L

    // UI
    const val ANIMATION_DURATION_MS = 300
    const val DEBOUNCE_DELAY_MS = 500L
    const val SKELETON_LOADER_COUNT = 5
}
