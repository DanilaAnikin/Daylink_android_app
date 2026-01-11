// ui/screens/chat/MatrixSsoActivity.kt
package com.daylink.app.ui.screens.chat

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.browser.customtabs.CustomTabsIntent
import com.daylink.app.data.chat.MatrixCredentialsStorage
import com.daylink.app.settings.AppSettings
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import javax.inject.Inject

/**
 * Matrix SSO Authentication Activity
 *
 * Handles Matrix homeserver authentication via OIDC SSO redirect flow using Chrome Custom Tabs.
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix authentication flow - same as web frontend OIDC SSO.
 *
 * ## Authentication Flow
 * 1. Activity launched with Matrix homeserver URL
 * 2. Opens Chrome Custom Tab with Matrix SSO redirect URL
 * 3. Matrix redirects to Daylink OIDC (user already authenticated → auto-redirects)
 * 4. Matrix redirects back to app with login token in URL
 * 5. Activity extracts token and exchanges it for Matrix credentials
 * 6. Stores credentials in MatrixCredentialsStorage
 * 7. Returns success to calling activity
 *
 * ## Matrix SSO URLs
 * - SSO redirect: `https://matrix.homeserver/_matrix/client/v3/login/sso/redirect?redirectUrl={callback}`
 * - Callback: `daylinkapp://matrix-sso-callback`
 *
 * ## Usage
 * ```kotlin
 * // Start SSO flow
 * val intent = MatrixSsoActivity.createIntent(context, matrixHomeserverUrl)
 * startActivityForResult(intent, REQUEST_CODE_MATRIX_SSO)
 *
 * // Handle result
 * override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
 *     if (requestCode == REQUEST_CODE_MATRIX_SSO && resultCode == RESULT_OK) {
 *         // Matrix authentication successful
 *     }
 * }
 * ```
 *
 * @see MatrixCredentialsStorage
 */
@AndroidEntryPoint
class MatrixSsoActivity : ComponentActivity() {

    @Inject
    lateinit var credentialsStorage: MatrixCredentialsStorage

    // Store Matrix URL as instance variable to survive intent changes
    private var matrixHomeserverUrl: String? = null

    companion object {
        private const val TAG = "MatrixSsoActivity"
        private const val EXTRA_MATRIX_URL = "matrix_url"

        // Matrix SSO callback scheme
        const val SSO_CALLBACK_SCHEME = "daylinkapp"
        const val SSO_CALLBACK_HOST = "matrix-sso-callback"
        const val SSO_CALLBACK_URL = "$SSO_CALLBACK_SCHEME://$SSO_CALLBACK_HOST"

        /**
         * Create intent to start Matrix SSO flow
         *
         * @param context Context
         * @param matrixHomeserverUrl Matrix homeserver URL (e.g., "https://matrix.team.daylink.ai")
         * @return Intent to launch MatrixSsoActivity
         */
        fun createIntent(context: Context, matrixHomeserverUrl: String): Intent {
            return Intent(context, MatrixSsoActivity::class.java).apply {
                putExtra(EXTRA_MATRIX_URL, matrixHomeserverUrl)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Timber.d("$TAG: onCreate called")
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Timber.d("$TAG: onNewIntent called")
        setIntent(intent)  // Update activity's intent
        handleIntent(intent)
    }

    /**
     * Handle intent - check if SSO callback or initial launch
     */
    private fun handleIntent(intent: Intent) {
        val data = intent.data
        Timber.d("$TAG: handleIntent - intent.data = $data")
        Timber.d("$TAG: handleIntent - scheme = ${data?.scheme}, host = ${data?.host}")
        Timber.d("$TAG: handleIntent - expected scheme = $SSO_CALLBACK_SCHEME, expected host = $SSO_CALLBACK_HOST")

        if (data != null && data.scheme == SSO_CALLBACK_SCHEME && data.host == SSO_CALLBACK_HOST) {
            // This is SSO callback - handle login token
            Timber.d("$TAG: Detected SSO callback, processing...")
            handleSsoCallback(data)
        } else {
            // This is initial launch - start SSO flow
            Timber.d("$TAG: Initial launch, starting SSO flow...")
            startSsoFlow()
        }
    }

    /**
     * Start Matrix SSO flow by opening Chrome Custom Tab
     */
    private fun startSsoFlow() {
        val matrixUrl = intent.getStringExtra(EXTRA_MATRIX_URL)
        if (matrixUrl.isNullOrBlank()) {
            Timber.e("$TAG: No Matrix URL provided")
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        // Store Matrix URL as instance variable (survives intent changes)
        matrixHomeserverUrl = matrixUrl
        Timber.d("$TAG: Stored matrixHomeserverUrl: $matrixHomeserverUrl")

        // Build Matrix SSO URL with callback
        val ssoUrl = buildMatrixSsoUrl(matrixUrl, SSO_CALLBACK_URL)
        Timber.d("$TAG: Starting Matrix SSO flow: $ssoUrl")

        try {
            // Launch Chrome Custom Tab with Matrix SSO URL
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()

            customTabsIntent.launchUrl(this, Uri.parse(ssoUrl))

            // Note: Activity stays open, waiting for SSO callback via deep link
        } catch (e: Exception) {
            Timber.e(e, "$TAG: Failed to launch Chrome Custom Tab")
            setResult(RESULT_CANCELED)
            finish()
        }
    }

    /**
     * Handle SSO callback from Matrix homeserver
     *
     * Matrix redirects back with login token in URL parameter.
     * Extract token and exchange for Matrix access token.
     *
     * @param data Callback URI data
     */
    private fun handleSsoCallback(data: Uri) {
        Timber.d("$TAG: Handling SSO callback: $data")
        Timber.d("$TAG: Current intent extras: ${intent.extras?.keySet()?.joinToString()}")

        try {
            // Extract login token from callback URL
            // Matrix SSO callback format: daylinkapp://matrix-sso-callback?loginToken=xxx
            val loginToken = data.getQueryParameter("loginToken")
            Timber.d("$TAG: Extracted loginToken: ${if (loginToken.isNullOrBlank()) "NULL/BLANK" else "present (${loginToken.length} chars)"}")

            if (loginToken.isNullOrBlank()) {
                Timber.e("$TAG: No login token in SSO callback")
                setResult(RESULT_CANCELED)
                finish()
                return
            }

            Timber.d("$TAG: Login token received (length: ${loginToken.length})")

            // Get Matrix homeserver URL from instance variable (set in startSsoFlow)
            val matrixUrl = matrixHomeserverUrl
            Timber.d("$TAG: Retrieved matrixUrl from instance variable: ${if (matrixUrl.isNullOrBlank()) "NULL/BLANK" else matrixUrl}")

            if (matrixUrl.isNullOrBlank()) {
                Timber.e("$TAG: No Matrix URL stored - this should not happen!")
                setResult(RESULT_CANCELED)
                finish()
                return
            }

            // TODO: Exchange login token for Matrix access token
            // This requires calling: POST /_matrix/client/v3/login with type=m.login.token
            // For now, we'll store the login token directly and let MatrixAuthRepository handle exchange

            Timber.i("$TAG: Matrix SSO authentication successful - returning to caller")

            // Store login token for later exchange
            val resultIntent = Intent().apply {
                putExtra("login_token", loginToken)
                putExtra("matrix_url", matrixUrl)
            }
            setResult(RESULT_OK, resultIntent)
            Timber.d("$TAG: Calling finish() to return to caller")
            finish()

        } catch (e: Exception) {
            Timber.e(e, "$TAG: Failed to handle SSO callback")
            setResult(RESULT_CANCELED)
            finish()
        }
    }

    /**
     * Build Matrix SSO redirect URL
     *
     * Constructs the Matrix SSO URL for OIDC authentication.
     *
     * @param matrixHomeserverUrl Matrix homeserver base URL
     * @param callbackUrl App callback URL
     * @return Matrix SSO redirect URL
     */
    private fun buildMatrixSsoUrl(matrixHomeserverUrl: String, callbackUrl: String): String {
        val baseUrl = matrixHomeserverUrl.trimEnd('/')
        val encodedCallback = Uri.encode(callbackUrl)
        return "$baseUrl/_matrix/client/v3/login/sso/redirect?redirectUrl=$encodedCallback"
    }
}
