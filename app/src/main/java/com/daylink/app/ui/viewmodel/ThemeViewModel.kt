package com.daylink.app.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import com.daylink.app.settings.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/**
 * ViewModel for managing theme state (light/dark mode and accent color)
 * Persists theme preferences using AppSettings/SharedPreferences
 *
 * Features:
 * - Theme mode: SYSTEM (follows device), LIGHT, DARK
 * - 8 accent colors: Blue, Green, Orange, Red, Purple, Teal, Pink, Indigo
 * - Instant UI updates via StateFlow
 * - Automatic persistence across app restarts
 */
@HiltViewModel
class ThemeViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _themeMode = MutableStateFlow(AppSettings.getThemeMode(context))
    val themeMode: StateFlow<AppSettings.ThemeMode> = _themeMode.asStateFlow()

    private val _accentColor = MutableStateFlow(
        AccentColor.fromColorInt(AppSettings.getMainColor(context))
    )
    val accentColor: StateFlow<AccentColor> = _accentColor.asStateFlow()

    /**
     * Set theme mode (SYSTEM, LIGHT, or DARK) and persist to SharedPreferences
     */
    fun setThemeMode(mode: AppSettings.ThemeMode) {
        _themeMode.value = mode
        AppSettings.setThemeMode(context, mode)
    }

    /**
     * Toggle between LIGHT and DARK modes
     * If currently SYSTEM, switches to DARK
     */
    fun toggleDarkMode() {
        val newMode = when (_themeMode.value) {
            AppSettings.ThemeMode.LIGHT -> AppSettings.ThemeMode.DARK
            AppSettings.ThemeMode.DARK -> AppSettings.ThemeMode.LIGHT
            AppSettings.ThemeMode.SYSTEM -> AppSettings.ThemeMode.DARK
        }
        setThemeMode(newMode)
    }

    /**
     * Set accent color and persist to SharedPreferences
     */
    fun setAccentColor(color: AccentColor) {
        _accentColor.value = color
        AppSettings.setMainColor(context, color.colorInt)
    }

    /**
     * Determine if dark theme should be used based on current mode and system setting
     *
     * @param isSystemInDarkTheme Current system dark theme state (from isSystemInDarkTheme())
     * @return true if dark theme should be applied
     */
    fun isDarkTheme(isSystemInDarkTheme: Boolean): Boolean {
        return when (_themeMode.value) {
            AppSettings.ThemeMode.DARK -> true
            AppSettings.ThemeMode.LIGHT -> false
            AppSettings.ThemeMode.SYSTEM -> isSystemInDarkTheme
        }
    }

    /**
     * Get current theme mode as display string
     */
    fun getThemeModeDisplayName(): String {
        return _themeMode.value.displayName
    }

    /**
     * Get current accent color display name
     */
    fun getAccentColorDisplayName(): String {
        return _accentColor.value.displayName
    }
}
