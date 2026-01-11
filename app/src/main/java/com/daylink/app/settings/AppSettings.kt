package com.daylink.app.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.daylink.app.BuildConfig

object AppSettings {
    private const val PREFS_NAME = "voice_assistant_prefs"
    private const val KEY_SERVER_URL = "server_url"
    private const val KEY_FCM_TOKEN = "fcm_token"
    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_AI_ENABLED = "ai_enabled"
    private const val KEY_TTS_ENGINE = "tts_engine"
    private const val KEY_TTS_ENABLED = "tts_enabled"
    
    // New settings keys
    private const val KEY_VOICE_SPEED = "voice_speed"
    private const val KEY_MAIN_COLOR = "main_color"
    private const val KEY_WAKE_WORD_ENABLED = "wake_word_enabled"
    private const val KEY_CUSTOM_WAKE_WORD = "custom_wake_word"
    private const val KEY_ACTIVATION_METHOD = "activation_method"
    private const val KEY_VOICE_PROFILE = "voice_profile"
    private const val KEY_FONT_SIZE = "font_size"
    private const val KEY_THEME_MODE = "theme_mode"
    
    // Authentication keys
    private const val KEY_IS_AUTHENTICATED = "is_authenticated"
    private const val KEY_REMEMBER_LOGIN = "remember_login"
    private const val KEY_CURRENT_USERNAME = "current_username"
    private const val KEY_CURRENT_USER_ID = "current_user_id"
    private const val KEY_LAST_APP_VERSION = "last_app_version"

    // Workspace settings (Feature 039 - Workspace-Specific Notification App Filtering)
    private const val KEY_CURRENT_WORKSPACE_ID = "current_workspace_id"

    // Setup wizard settings
    private const val KEY_SETUP_WIZARD_COMPLETED = "setup_wizard_completed"
    private const val KEY_SETUP_WIZARD_VERSION = "setup_wizard_version"

    // Notification settings
    private const val KEY_NOTIFICATION_CAPTURE_ENABLED = "notification_capture_enabled"
    private const val KEY_NOTIFICATION_BACKEND_SYNC_ENABLED = "notification_backend_sync_enabled"
    private const val KEY_TTS_NOTIFICATIONS_ENABLED = "tts_notifications_enabled"

    // Default values
    private const val DEFAULT_VOICE_SPEED = 1.0f
    private const val DEFAULT_MAIN_COLOR = 0xFFD97757.toInt() // Amber
    private const val DEFAULT_WAKE_WORD = "hey assistant"
    private const val DEFAULT_VOICE_PROFILE = "Default"
    private const val DEFAULT_FONT_SIZE = 1.0f
    
    enum class VoiceProfile(val displayName: String, val pitch: Float, val rate: Float) {
        DEFAULT("Default", 1.0f, 1.0f),
        FRIENDLY("Friendly", 1.2f, 0.9f),
        PROFESSIONAL("Professional", 0.9f, 1.1f),
        CALM("Calm", 0.8f, 0.8f),
        ENERGETIC("Energetic", 1.3f, 1.2f),
        DEEP("Deep Voice", 0.7f, 0.9f),
        CLEAR("Clear & Slow", 1.0f, 0.7f)
    }
    
    enum class ThemeMode(val displayName: String) {
        SYSTEM("Follow System"),
        LIGHT("Light Mode"),
        DARK("Dark Mode")
    }

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    fun getServerUrl(context: Context): String {
        // Priority 1: Read from ServerConfigDataSource (instance discovery)
        try {
            val configDataSource = com.daylink.app.data.config.ServerConfigDataSource(context)
            val config = configDataSource.getConfiguration()
            if (config != null && config.backendUrl.isNotBlank()) {
                android.util.Log.d("AppSettings", "getServerUrl: Using URL from ServerConfigDataSource: ${config.backendUrl}")
                return config.backendUrl
            }
        } catch (e: Exception) {
            android.util.Log.e("AppSettings", "Failed to read from ServerConfigDataSource", e)
        }

        // Priority 2: Legacy SharedPreferences (deprecated)
        val savedUrl = getPrefs(context).getString(KEY_SERVER_URL, null)
        if (!savedUrl.isNullOrBlank()) {
            android.util.Log.d("AppSettings", "getServerUrl: Using legacy URL from SharedPreferences: $savedUrl")
            return savedUrl
        }

        // Priority 3: BuildConfig fallback
        val buildConfigUrl = BuildConfig.DEFAULT_BASE_URL.takeIf { it.isNotBlank() }
        val fallbackUrl = buildConfigUrl ?: "https://api.staging.daylink.ai/"
        android.util.Log.d("AppSettings", "getServerUrl: Using BuildConfig/fallback: $fallbackUrl")
        return fallbackUrl
    }
    
    fun setServerUrl(context: Context, url: String) {
        getPrefs(context).edit().putString(KEY_SERVER_URL, url).apply()
    }
    
    fun getFcmToken(context: Context): String? {
        return getPrefs(context).getString(KEY_FCM_TOKEN, null)
    }
    
    fun setFcmToken(context: Context, token: String) {
        getPrefs(context).edit().putString(KEY_FCM_TOKEN, token).apply()
    }
    
    fun getDeviceId(context: Context): String {
        var deviceId = getPrefs(context).getString(KEY_DEVICE_ID, null)
        if (deviceId == null) {
            deviceId = "device_${System.currentTimeMillis()}"
            setDeviceId(context, deviceId)
        }
        return deviceId
    }
    
    fun setDeviceId(context: Context, deviceId: String) {
        getPrefs(context).edit().putString(KEY_DEVICE_ID, deviceId).apply()
    }
    
    fun isAiEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_AI_ENABLED, true)
    }
    
    fun setAiEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_AI_ENABLED, enabled).apply()
    }
    
    fun getTtsEngine(context: Context): String {
        return getPrefs(context).getString(KEY_TTS_ENGINE, "default") ?: "default"
    }
    
    fun setTtsEngine(context: Context, engine: String) {
        getPrefs(context).edit().putString(KEY_TTS_ENGINE, engine).apply()
    }
    
    fun isTtsEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_TTS_ENABLED, true)
    }
    
    fun setTtsEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_TTS_ENABLED, enabled).apply()
    }
    
    // Voice speed settings
    fun getVoiceSpeed(context: Context): Float {
        return getPrefs(context).getFloat(KEY_VOICE_SPEED, DEFAULT_VOICE_SPEED)
    }
    
    fun setVoiceSpeed(context: Context, speed: Float) {
        getPrefs(context).edit().putFloat(KEY_VOICE_SPEED, speed).apply()
    }
    
    // Main color settings
    fun getMainColor(context: Context): Int {
        return getPrefs(context).getInt(KEY_MAIN_COLOR, DEFAULT_MAIN_COLOR)
    }
    
    fun setMainColor(context: Context, color: Int) {
        getPrefs(context).edit().putInt(KEY_MAIN_COLOR, color).apply()
    }
    
    // Wake word settings
    fun isWakeWordEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_WAKE_WORD_ENABLED, false)
    }
    
    fun setWakeWordEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_WAKE_WORD_ENABLED, enabled).apply()
    }
    
    fun getCustomWakeWord(context: Context): String {
        return getPrefs(context).getString(KEY_CUSTOM_WAKE_WORD, DEFAULT_WAKE_WORD) ?: DEFAULT_WAKE_WORD
    }
    
    fun setCustomWakeWord(context: Context, wakeWord: String) {
        getPrefs(context).edit().putString(KEY_CUSTOM_WAKE_WORD, wakeWord).apply()
    }
    
    // Activation method settings
    enum class ActivationMethod(val displayName: String) {
        WAKE_WORD("Wake Word"),
        MEDIA_BUTTON("Media Button")
    }
    
    fun getActivationMethod(context: Context): ActivationMethod {
        val methodName = getPrefs(context).getString(KEY_ACTIVATION_METHOD, ActivationMethod.MEDIA_BUTTON.name)
        return try {
            ActivationMethod.valueOf(methodName ?: ActivationMethod.MEDIA_BUTTON.name)
        } catch (e: Exception) {
            ActivationMethod.MEDIA_BUTTON
        }
    }
    
    fun setActivationMethod(context: Context, method: ActivationMethod) {
        getPrefs(context).edit().putString(KEY_ACTIVATION_METHOD, method.name).apply()
    }
    
    // Voice Profile Settings
    fun getVoiceProfile(context: Context): VoiceProfile {
        val profileName = getPrefs(context).getString(KEY_VOICE_PROFILE, DEFAULT_VOICE_PROFILE)
        return try {
            VoiceProfile.valueOf(profileName?.uppercase() ?: "DEFAULT")
        } catch (e: IllegalArgumentException) {
            VoiceProfile.DEFAULT
        }
    }
    
    fun setVoiceProfile(context: Context, profile: VoiceProfile) {
        getPrefs(context).edit().putString(KEY_VOICE_PROFILE, profile.name).apply()
    }
    
    // Font Size Settings
    fun getFontSize(context: Context): Float {
        return getPrefs(context).getFloat(KEY_FONT_SIZE, DEFAULT_FONT_SIZE)
    }
    
    fun setFontSize(context: Context, size: Float) {
        getPrefs(context).edit().putFloat(KEY_FONT_SIZE, size).apply()
    }
    
    // Theme Mode Settings
    fun getThemeMode(context: Context): ThemeMode {
        val modeName = getPrefs(context).getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        return try {
            ThemeMode.valueOf(modeName ?: "SYSTEM")
        } catch (e: IllegalArgumentException) {
            ThemeMode.SYSTEM
        }
    }
    
    fun setThemeMode(context: Context, mode: ThemeMode) {
        getPrefs(context).edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    // TTS engine preference
    fun getPreferNeuralTts(context: Context): Boolean {
        return getPrefs(context).getBoolean("prefer_neural_tts", true)
    }
    
    fun setPreferNeuralTts(context: Context, prefer: Boolean) {
        getPrefs(context).edit().putBoolean("prefer_neural_tts", prefer).apply()
    }
    
    // Predefined color options
    fun getColorOptions(): List<Pair<String, Int>> {
        return listOf(
            "Amber" to 0xFFBD7D09.toInt(),
            "Purple" to 0xFF6200EE.toInt(),
            "Blue" to 0xFF2196F3.toInt(),
            "Green" to 0xFF4CAF50.toInt(),
            "Orange" to 0xFFFF9800.toInt(),
            "Red" to 0xFFF44336.toInt(),
            "Teal" to 0xFF009688.toInt(),
            "Pink" to 0xFFE91E63.toInt(),
            "Indigo" to 0xFF3F51B5.toInt()
        )
    }
    
    // Auto-listening after response settings
    fun setListenResponsePlayback(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("listen_response_playback", enabled).apply()
    }
    
    fun getListenResponsePlayback(context: Context): Boolean {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        return prefs.getBoolean("listen_response_playback", false)
    }
    
    fun setListenTimeoutMs(context: Context, timeoutMs: Int) {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("listen_timeout_ms", timeoutMs).apply()
    }
    
    fun getListenTimeoutMs(context: Context): Int {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        return prefs.getInt("listen_timeout_ms", 8000) // Default 8 seconds for auto-listening
    }
    
    // Wake lock timeout settings
    fun setMediaButtonWakeLockTimeoutSeconds(context: Context, timeoutSeconds: Int) {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("media_button_wake_lock_timeout", timeoutSeconds).apply()
    }
    
    fun getMediaButtonWakeLockTimeoutSeconds(context: Context): Int {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        return prefs.getInt("media_button_wake_lock_timeout", 60) // Default 60 seconds
    }
    
    fun setTtsWakeLockTimeoutSeconds(context: Context, timeoutSeconds: Int) {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("tts_wake_lock_timeout", timeoutSeconds).apply()
    }
    
    fun getTtsWakeLockTimeoutSeconds(context: Context): Int {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        return prefs.getInt("tts_wake_lock_timeout", 30) // Default 30 seconds
    }
    
    // Silent mode settings (split into phone and headphones)
    fun setSilentModePhone(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("silent_mode_phone", enabled).apply()
    }
    
    fun getSilentModePhone(context: Context): Boolean {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        return prefs.getBoolean("silent_mode_phone", false)
    }
    
    fun setSilentModeHeadphones(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("silent_mode_headphones", enabled).apply()
    }
    
    fun getSilentModeHeadphones(context: Context): Boolean {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        return prefs.getBoolean("silent_mode_headphones", false)
    }
    
    // Legacy silent mode getter for backward compatibility - returns true if both are silent
    fun getSilentMode(context: Context): Boolean {
        return getSilentModePhone(context) && getSilentModeHeadphones(context)
    }
    
    // Long press threshold for media button
    fun setLongPressThresholdMs(context: Context, thresholdMs: Int) {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("long_press_threshold_ms", thresholdMs).apply()
    }
    
    fun getLongPressThresholdMs(context: Context): Int {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        return prefs.getInt("long_press_threshold_ms", 800) // Default 800ms for long press
    }
    

    // Notification sounds settings
    fun setPlayStartListeningSound(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("play_start_listening_sound", enabled).apply()
    }
    
    fun getPlayStartListeningSound(context: Context): Boolean {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        return prefs.getBoolean("play_start_listening_sound", false)
    }
    
    fun setPlayStopListeningSound(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("play_stop_listening_sound", enabled).apply()
    }
    
    fun getPlayStopListeningSound(context: Context): Boolean {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        return prefs.getBoolean("play_stop_listening_sound", false)
    }
    
    fun setStartListeningSound(context: Context, soundName: String) {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("start_listening_sound", soundName).apply()
    }
    
    fun getStartListeningSound(context: Context): String {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        return prefs.getString("start_listening_sound", "Default") ?: "Default"
    }
    
    fun setStopListeningSound(context: Context, soundName: String) {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("stop_listening_sound", soundName).apply()
    }
    
    fun getStopListeningSound(context: Context): String {
        val prefs = context.getSharedPreferences("voice_assistant_prefs", Context.MODE_PRIVATE)
        return prefs.getString("stop_listening_sound", "Default") ?: "Default"
    }
    
    // Authentication settings
    fun isAuthenticated(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_IS_AUTHENTICATED, false)
    }
    
    fun setAuthenticated(context: Context, authenticated: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_IS_AUTHENTICATED, authenticated).apply()
    }
    
    fun getRememberLogin(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_REMEMBER_LOGIN, false)
    }
    
    fun setRememberLogin(context: Context, remember: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_REMEMBER_LOGIN, remember).apply()
    }
    
    fun getCurrentUsername(context: Context): String {
        return getPrefs(context).getString(KEY_CURRENT_USERNAME, "") ?: ""
    }
    
    fun setCurrentUsername(context: Context, username: String) {
        getPrefs(context).edit().putString(KEY_CURRENT_USERNAME, username).apply()
    }

    fun getCurrentUserId(context: Context): String? {
        return getPrefs(context).getString(KEY_CURRENT_USER_ID, null)
    }

    fun setCurrentUserId(context: Context, userId: String) {
        getPrefs(context).edit().putString(KEY_CURRENT_USER_ID, userId).apply()
    }

    fun getLastAppVersion(context: Context): String {
        return getPrefs(context).getString(KEY_LAST_APP_VERSION, "") ?: ""
    }
    
    fun setLastAppVersion(context: Context, version: String) {
        getPrefs(context).edit().putString(KEY_LAST_APP_VERSION, version).apply()
    }
    
    fun clearAuthenticationData(context: Context) {
        if (BuildConfig.DEBUG) {
            android.util.Log.d("DAYLINK_DEBUG", "AppSettings.clearAuthenticationData()")
            android.util.Log.d("DAYLINK_DEBUG", "  Before clear workspace ID: ${getPrefs(context).getString(KEY_CURRENT_WORKSPACE_ID, null)}")
        }

        getPrefs(context).edit()
            .remove(KEY_IS_AUTHENTICATED)
            .remove(KEY_CURRENT_USERNAME)
            .remove(KEY_CURRENT_USER_ID)
            .remove(KEY_CURRENT_WORKSPACE_ID)  // Clear cached workspace ID on logout
            .putBoolean(KEY_FORCE_WORKSPACE_SYNC, true)  // Force workspace sync on next login
            .apply()

        if (BuildConfig.DEBUG) {
            android.util.Log.d("DAYLINK_DEBUG", "  After clear workspace ID: ${getPrefs(context).getString(KEY_CURRENT_WORKSPACE_ID, null)}")
            android.util.Log.d("DAYLINK_DEBUG", "  Force sync flag: ${getPrefs(context).getBoolean(KEY_FORCE_WORKSPACE_SYNC, false)}")
        }
    }

    /**
     * Clear ALL app settings data from SharedPreferences.
     *
     * Used during logout to ensure complete data wipe.
     * Clears all keys including authentication, workspace, voice settings, etc.
     *
     * CRITICAL FIX: Uses commit() instead of apply() to ensure synchronous write completes
     * before function returns. This is essential when called from coroutines that may be
     * cancelled immediately after this function returns.
     *
     * @param context Android context
     * @throws RuntimeException if SharedPreferences clear fails
     */
    fun clearAllData(context: Context) {
        android.util.Log.d("AppSettings", "Clearing all app settings")
        if (BuildConfig.DEBUG) {
            android.util.Log.d("DAYLINK_DEBUG", "AppSettings.clearAllData()")
            android.util.Log.d("DAYLINK_DEBUG", "  Before clear workspace ID: ${getPrefs(context).getString(KEY_CURRENT_WORKSPACE_ID, null)}")
        }

        // CRITICAL: Use commit() instead of apply() to ensure synchronous write
        // apply() is async and may not complete if coroutine context is cancelled
        val success = getPrefs(context).edit().clear().commit()
        if (!success) {
            val errorMsg = "Failed to clear SharedPreferences (commit returned false)"
            android.util.Log.e("AppSettings", errorMsg)
            android.util.Log.e("DAYLINK_DEBUG", "AppSettings.clearAllData() FAILED: $errorMsg")
            throw RuntimeException(errorMsg)
        }

        if (BuildConfig.DEBUG) {
            android.util.Log.d("DAYLINK_DEBUG", "  After clear workspace ID: ${getPrefs(context).getString(KEY_CURRENT_WORKSPACE_ID, null)}")
            android.util.Log.d("DAYLINK_DEBUG", "AppSettings.clearAllData() SUCCESS")
        }
    }

    // Workspace management (Feature 039 - Workspace-Specific Notification App Filtering)
    private const val KEY_FORCE_WORKSPACE_SYNC = "force_workspace_sync"

    /**
     * Get current workspace ID for notification filtering
     *
     * **Feature 039**: Workspace-Specific Notification App Filtering (Phase 8 - US1)
     *
     * Used by NotificationListenerService to check workspace-specific app filters.
     * Returns null if no workspace is selected (filter check skipped).
     *
     * @param context Android context
     * @return Current workspace UUID or null if not set
     */
    fun getCurrentWorkspaceId(context: Context): String? {
        val workspaceId = getPrefs(context).getString(KEY_CURRENT_WORKSPACE_ID, null)
        if (BuildConfig.DEBUG) {
            android.util.Log.d("DAYLINK_DEBUG", "AppSettings.getCurrentWorkspaceId() -> $workspaceId (from SharedPreferences)")
        }
        return workspaceId
    }

    /**
     * Check if workspace sync should be forced (after logout/re-login)
     *
     * This flag is set during logout to ensure cached workspaces from the old server
     * are cleared and fresh workspaces are synced from the new server after login.
     *
     * @param context Android context
     * @return true if workspace sync should be forced, false otherwise
     */
    fun shouldForceWorkspaceSync(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_FORCE_WORKSPACE_SYNC, false)
    }

    /**
     * Set flag to force workspace sync on next login
     *
     * Call this during logout to ensure fresh workspace sync after re-login.
     * The flag is automatically cleared after workspace sync completes.
     *
     * @param context Android context
     * @param force true to force sync, false to allow using cached data
     */
    fun setForceWorkspaceSync(context: Context, force: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_FORCE_WORKSPACE_SYNC, force).apply()
    }

    /**
     * Set current workspace ID for notification filtering
     *
     * **Usage**: Call when user switches workspaces to update filter context
     *
     * @param context Android context
     * @param workspaceId Workspace UUID
     */
    fun setCurrentWorkspaceId(context: Context, workspaceId: String?) {
        if (BuildConfig.DEBUG) {
            android.util.Log.d("DAYLINK_DEBUG", "AppSettings.setCurrentWorkspaceId($workspaceId)")
            android.util.Log.d("DAYLINK_DEBUG", "  Previous value: ${getPrefs(context).getString(KEY_CURRENT_WORKSPACE_ID, null)}")
        }

        if (workspaceId != null) {
            getPrefs(context).edit().putString(KEY_CURRENT_WORKSPACE_ID, workspaceId).apply()
        } else {
            getPrefs(context).edit().remove(KEY_CURRENT_WORKSPACE_ID).apply()
        }

        if (BuildConfig.DEBUG) {
            android.util.Log.d("DAYLINK_DEBUG", "  After set: ${getPrefs(context).getString(KEY_CURRENT_WORKSPACE_ID, null)}")
        }
    }

    // Setup wizard settings
    fun isSetupWizardCompleted(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_SETUP_WIZARD_COMPLETED, false)
    }

    fun setSetupWizardCompleted(context: Context, completed: Boolean) {
        // Use commit() for synchronous write when called during logout
        getPrefs(context).edit().putBoolean(KEY_SETUP_WIZARD_COMPLETED, completed).commit()
    }

    fun getSetupWizardVersion(context: Context): Int {
        return getPrefs(context).getInt(KEY_SETUP_WIZARD_VERSION, 0)
    }

    fun setSetupWizardVersion(context: Context, version: Int) {
        getPrefs(context).edit().putInt(KEY_SETUP_WIZARD_VERSION, version).apply()
    }

    // Notification capture settings
    fun isNotificationCaptureEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_NOTIFICATION_CAPTURE_ENABLED, false)
    }

    fun setNotificationCaptureEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_NOTIFICATION_CAPTURE_ENABLED, enabled).apply()
    }

    fun isNotificationBackendSyncEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_NOTIFICATION_BACKEND_SYNC_ENABLED, false)
    }

    fun setNotificationBackendSyncEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_NOTIFICATION_BACKEND_SYNC_ENABLED, enabled).apply()
    }

    fun isTtsNotificationsEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_TTS_NOTIFICATIONS_ENABLED, false)
    }

    fun setTtsNotificationsEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_TTS_NOTIFICATIONS_ENABLED, enabled).apply()
    }
}
