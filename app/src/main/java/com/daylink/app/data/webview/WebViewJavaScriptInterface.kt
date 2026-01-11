package com.daylink.app.data.webview

import android.util.Log
import android.webkit.JavascriptInterface

/**
 * JavaScript bridge interface for Android WebView (T024: WebView integration)
 *
 * Exposed to WebView as `window.AndroidInterface` for bidirectional communication
 * between Next.js frontend and Android native code.
 *
 * Performance target: <50ms call overhead
 */
class WebViewJavaScriptInterface(
    private val onAuthSuccess: (String) -> Unit,
    private val onLogout: () -> Unit,
    private val returnToNative: () -> Unit
) {

    /**
     * Called by frontend after successful authentication
     *
     * JavaScript usage:
     *   window.AndroidInterface.onAuthSuccess(jwtToken)
     *
     * @param token JWT authentication token from backend
     */
    @JavascriptInterface
    fun onAuthSuccess(token: String) {
        Log.i(TAG, "onAuthSuccess called from JavaScript")

        if (token.isBlank()) {
            Log.w(TAG, "Received empty token from JavaScript")
            return
        }

        try {
            onAuthSuccess.invoke(token)
        } catch (e: Exception) {
            Log.e(TAG, "Error in onAuthSuccess callback", e)
        }
    }

    /**
     * Called by frontend when user clicks logout button
     *
     * JavaScript usage:
     *   window.AndroidInterface.onLogout()
     */
    @JavascriptInterface
    fun onLogout() {
        Log.i(TAG, "onLogout called from JavaScript")

        try {
            onLogout.invoke()
        } catch (e: Exception) {
            Log.e(TAG, "Error in onLogout callback", e)
        }
    }

    /**
     * Called by frontend "Return to App" button
     *
     * JavaScript usage:
     *   window.AndroidInterface.returnToNativeApp()
     */
    @JavascriptInterface
    fun returnToNativeApp() {
        Log.i(TAG, "returnToNativeApp called from JavaScript")

        try {
            returnToNative.invoke()
        } catch (e: Exception) {
            Log.e(TAG, "Error in returnToNative callback", e)
        }
    }

    /**
     * Get Android version for frontend compatibility checks
     *
     * JavaScript usage:
     *   const version = window.AndroidInterface.getAndroidVersion()
     */
    @JavascriptInterface
    fun getAndroidVersion(): Int {
        return android.os.Build.VERSION.SDK_INT
    }

    /**
     * Check if running in Android WebView (for frontend detection)
     *
     * JavaScript usage:
     *   const isAndroid = window.AndroidInterface.isAndroid()
     */
    @JavascriptInterface
    fun isAndroid(): Boolean {
        return true
    }

    companion object {
        private const val TAG = "WebViewJSInterface"
    }
}
