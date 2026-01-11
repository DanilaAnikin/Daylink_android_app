package com.daylink.app.ui.auth

import android.os.Bundle
import android.util.Log
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.daylink.app.data.auth.SecureTokenStorage
import com.daylink.app.data.auth.AuthToken
import com.daylink.app.data.config.ServerConfigDataSource
import com.daylink.app.data.config.ServerConfiguration
import com.daylink.app.data.webview.WebViewJavaScriptInterface
import com.daylink.app.ui.theme.AppTheme
import com.google.gson.Gson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.coroutines.launch

/**
 * WebView authentication activity (T023: WebView integration)
 *
 * Displays Next.js frontend for user authentication in embedded WebView.
 * Handles JavaScript bridge for auth callbacks.
 */
class AuthWebViewActivity : ComponentActivity() {

    private lateinit var tokenStorage: SecureTokenStorage
    private var webView: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tokenStorage = SecureTokenStorage(this)

        setContent {
            AppTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AuthWebViewScreen()
                }
            }
        }
    }

    @Composable
    private fun AuthWebViewScreen() {
        var isLoading by remember { mutableStateOf(true) }
        var errorMessage by remember { mutableStateOf<String?>(null) }

        Box(modifier = Modifier.fillMaxSize()) {
            // WebView
            AndroidView(
                factory = { context ->
                    WebView(context).apply {
                        webView = this
                        setupWebView(this)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Loading indicator
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Error message
            errorMessage?.let { error ->
                Card(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Error loading authentication",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { retryLoad() }) {
                            Text("Retry")
                        }
                    }
                }
            }
        }
    }

    private fun setupWebView(webView: WebView) {
        // Enable JavaScript (required for React/Next.js)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

            // Performance optimizations
            setRenderPriority(WebSettings.RenderPriority.HIGH)
            setSupportZoom(false)
        }

        // Inject JavaScript interface for Android bridge
        val jsInterface = WebViewJavaScriptInterface(
            onAuthSuccess = { token -> handleAuthSuccess(token) },
            onLogout = { handleLogout() },
            returnToNative = { handleReturnToNative() }
        )
        webView.addJavascriptInterface(jsInterface, "AndroidInterface")

        // WebViewClient for page loading
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                Log.d(TAG, "Page loaded: $url")
            }

            override fun onReceivedError(
                view: WebView?,
                errorCode: Int,
                description: String?,
                failingUrl: String?
            ) {
                super.onReceivedError(view, errorCode, description, failingUrl)
                Log.e(TAG, "WebView error: $description")
            }
        }

        // Load frontend URL (configurable based on environment)
        val frontendUrl = getFrontendUrl()
        Log.i(TAG, "Loading authentication URL: $frontendUrl")
        webView.loadUrl(frontendUrl)
    }

    /**
     * Handle successful authentication from JavaScript bridge
     */
    private fun handleAuthSuccess(tokenString: String) {
        Log.i(TAG, "Authentication success received from WebView")

        lifecycleScope.launch {
            try {
                // Parse token response from JSON
                val gson = Gson()
                val tokenResponse = gson.fromJson(tokenString, TokenResponse::class.java)

                if (tokenResponse?.accessToken == null) {
                    Log.e(TAG, "Failed to parse token response")
                    return@launch
                }

                // Create AuthToken object
                val token = AuthToken(
                    accessToken = tokenResponse.accessToken,
                    accessTokenExpiresAt = tokenResponse.accessTokenExpiresAt ?: (System.currentTimeMillis() + 30 * 60 * 1000), // 30 min default
                    refreshToken = tokenResponse.refreshToken,
                    refreshTokenExpiresAt = tokenResponse.refreshTokenExpiresAt,
                    tokenType = tokenResponse.tokenType ?: "Bearer",
                    rememberMe = tokenResponse.rememberMe ?: false
                )

                // Store token securely
                tokenStorage.storeToken(token)
                Log.d(TAG, "Token stored successfully")

                // Close WebView and return to MainActivity
                // MainActivity will detect valid token and show native UI
                finish()

            } catch (e: Exception) {
                Log.e(TAG, "Error storing token", e)
            }
        }
    }

    /**
     * Handle logout request from JavaScript bridge
     */
    private fun handleLogout() {
        Log.i(TAG, "Logout request received from WebView")

        lifecycleScope.launch {
            try {
                // Clear stored token
                tokenStorage.clearToken()
                Log.d(TAG, "Token cleared")

                // Reload WebView to show login screen
                webView?.reload()

            } catch (e: Exception) {
                Log.e(TAG, "Error during logout", e)
            }
        }
    }

    /**
     * Handle return to native app from JavaScript bridge
     */
    private fun handleReturnToNative() {
        Log.i(TAG, "Return to native request received from WebView")
        finish() // Close WebView, return to calling activity
    }

    /**
     * Retry loading WebView on error
     */
    private fun retryLoad() {
        webView?.reload()
    }

    /**
     * Get frontend URL from server configuration (T028)
     *
     * Dynamically loads frontend URL from ServerConfigDataSource.
     * Falls back to default if configuration unavailable.
     */
    private fun getFrontendUrl(): String {
        return try {
            val configDataSource = ServerConfigDataSource(this)
            val config = configDataSource.getConfiguration()
            "${config.frontendUrl}/login"
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load server configuration, using default", e)
            // Fallback to default URL
            "http://localhost:3000/login"
        }
    }

    override fun onBackPressed() {
        // Allow back navigation in WebView
        if (webView?.canGoBack() == true) {
            webView?.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        webView?.destroy()
        webView = null
    }

    companion object {
        private const val TAG = "AuthWebViewActivity"
    }
}

/**
 * Token response from WebView frontend
 */
private data class TokenResponse(
    @SerialName("access_token")
    val accessToken: String?,

    @SerialName("access_token_expires_at")
    val accessTokenExpiresAt: Long?,

    @SerialName("refresh_token")
    val refreshToken: String?,

    @SerialName("refresh_token_expires_at")
    val refreshTokenExpiresAt: Long?,

    @SerialName("token_type")
    val tokenType: String?,

    @SerialName("remember_me")
    val rememberMe: Boolean?
)
