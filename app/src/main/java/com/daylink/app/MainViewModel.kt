// app/src/main/java/com/danila/voiceassistant/MainViewModel.kt
package com.daylink.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.daylink.app.settings.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val _ttsEnabled = MutableStateFlow(AppSettings.isTtsEnabled(application))
    val ttsEnabled: StateFlow<Boolean> = _ttsEnabled

    private val _colorTheme = MutableStateFlow(AppSettings.getMainColor(application))
    val colorTheme: StateFlow<Int> = _colorTheme

    private val _themeMode = MutableStateFlow(AppSettings.getThemeMode(application))
    val themeMode: StateFlow<AppSettings.ThemeMode> = _themeMode

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized

    private val _silentMode = MutableStateFlow(AppSettings.getSilentModePhone(application))
    val silentMode: StateFlow<Boolean> = _silentMode

    // T097: Deep link support
    private val _pendingDeepLink = MutableStateFlow<String?>(null)
    val pendingDeepLink: StateFlow<String?> = _pendingDeepLink

    fun setInitialized(initialized: Boolean) {
        _isInitialized.value = initialized
    }

    fun setPendingDeepLink(deepLink: String?) {
        _pendingDeepLink.value = deepLink
    }

    fun clearPendingDeepLink() {
        _pendingDeepLink.value = null
    }

    fun setTtsEnabled(enabled: Boolean) {
        _ttsEnabled.value = enabled
        AppSettings.setTtsEnabled(getApplication(), enabled)
    }

    fun setColorTheme(color: Int) {
        _colorTheme.value = color
        AppSettings.setMainColor(getApplication(), color)
    }

    fun setThemeMode(mode: AppSettings.ThemeMode) {
        _themeMode.value = mode
        AppSettings.setThemeMode(getApplication(), mode)
    }

    fun toggleSilentMode(): Boolean {
        val newValue = !_silentMode.value
        _silentMode.value = newValue
        AppSettings.setSilentModePhone(getApplication(), newValue)
        AppSettings.setSilentModeHeadphones(getApplication(), newValue)
        return newValue
    }
}
