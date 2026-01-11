package com.daylink.app.auth

import android.content.Context
import com.daylink.app.BuildConfig
import com.daylink.app.data.User
import com.daylink.app.data.UserDao
import com.daylink.app.settings.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AuthenticationManager(
    private val context: Context,
    private val userDao: UserDao
) {
    
    /**
     * Check if user needs to authenticate
     * Returns true if authentication is required
     */
    suspend fun needsAuthentication(): Boolean {
        val currentVersion = BuildConfig.VERSION_NAME
        val lastVersion = AppSettings.getLastAppVersion(context)
        val rememberLogin = AppSettings.getRememberLogin(context)
        val isAuthenticated = AppSettings.isAuthenticated(context)
        
        // If remember login is disabled, always require authentication
        if (!rememberLogin) {
            return true
        }
        
        // If app was updated, require re-authentication
        if (lastVersion != currentVersion) {
            AppSettings.setLastAppVersion(context, currentVersion)
            return true
        }
        
        // Check if user is authenticated
        return !isAuthenticated
    }
    
    /**
     * Attempt to login with username and password
     * Returns true if login successful
     */
    suspend fun login(username: String, password: String, rememberMe: Boolean): Boolean {
        // Check if this is the first time or if user exists
        val existingUser = userDao.getUser()
        
        if (existingUser == null) {
            // First time login - create new user with any valid credentials
            if (username.isNotBlank() && password.isNotBlank()) {
                // Save authentication state
                AppSettings.setAuthenticated(context, true)
                AppSettings.setRememberLogin(context, rememberMe)
                AppSettings.setCurrentUsername(context, username)
                AppSettings.setLastAppVersion(context, BuildConfig.VERSION_NAME)
                
                // Save new user in database
                val user = User(
                    id = 1,
                    username = username,
                    password = password, // In production, this would be hashed
                    isLoggedIn = true,
                    rememberMe = rememberMe,
                    appVersion = BuildConfig.VERSION_NAME
                )
                userDao.insertUser(user)
                
                return true
            }
        } else {
            // Existing user - check credentials
            if (username == existingUser.username && password == existingUser.password) {
                // Update authentication state
                AppSettings.setAuthenticated(context, true)
                AppSettings.setRememberLogin(context, rememberMe)
                AppSettings.setCurrentUsername(context, username)
                AppSettings.setLastAppVersion(context, BuildConfig.VERSION_NAME)
                
                // Update user login status
                userDao.updateLoginStatus(true)
                userDao.updateRememberMe(rememberMe)
                userDao.updateAppVersion(BuildConfig.VERSION_NAME)
                
                return true
            }
        }
        return false
    }
    
    /**
     * Register a new user (for future expansion)
     * Uses the same logic as login for simplicity
     */
    suspend fun register(username: String, password: String, rememberMe: Boolean): Boolean {
        return login(username, password, rememberMe)
    }
    
    /**
     * Logout the current user
     */
    suspend fun logout() {
        AppSettings.clearAuthenticationData(context)
        userDao.updateLoginStatus(false)
    }
    
    /**
     * Get current authenticated user
     */
    suspend fun getCurrentUser(): User? {
        return if (AppSettings.isAuthenticated(context)) {
            userDao.getUser()
        } else {
            null
        }
    }
    
    /**
     * Get current username
     */
    fun getCurrentUsername(): String {
        return AppSettings.getCurrentUsername(context)
    }
    
    /**
     * Update username
     */
    suspend fun updateUsername(newUsername: String): Boolean {
        if (newUsername.isNotBlank()) {
            AppSettings.setCurrentUsername(context, newUsername)
            userDao.updateUsername(newUsername)
            return true
        }
        return false
    }
    
    /**
     * Change password
     */
    suspend fun changePassword(currentPassword: String, newPassword: String): Boolean {
        val existingUser = userDao.getUser()
        if (existingUser != null && currentPassword == existingUser.password && newPassword.isNotBlank()) {
            userDao.updatePassword(newPassword)
            return true
        }
        return false
    }
    
    /**
     * Observe authentication state
     */
    fun isAuthenticatedFlow(): Flow<Boolean> {
        return userDao.getUserFlow().map { user ->
            user?.isLoggedIn == true && AppSettings.isAuthenticated(context)
        }
    }
    
    /**
     * Validate credentials without logging in
     */
    suspend fun validateCredentials(username: String, password: String): Boolean {
        val existingUser = userDao.getUser()
        return if (existingUser != null) {
            username == existingUser.username && password == existingUser.password
        } else {
            // For new users, any non-blank credentials are valid
            username.isNotBlank() && password.isNotBlank()
        }
    }
}