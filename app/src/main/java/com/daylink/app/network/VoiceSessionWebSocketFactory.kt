/**
 * VoiceSessionWebSocketFactory.kt - Factory for creating VoiceSessionWebSocket instances
 *
 * Part of Feature 070: Voice Assistant Refactor implementing dependency injection
 * for VoiceSessionWebSocket. This factory provides a clean way to create WebSocket
 * instances with proper OkHttp client and AI Gateway URL configuration.
 *
 * Architecture Layer: Network Layer - Factory Pattern
 * Dependencies: OkHttp, ServerConfigDataSource
 *
 * Key Features:
 * - Centralized WebSocket creation
 * - Automatic AI Gateway URL resolution from ServerConfigDataSource
 * - Fallback URL derivation from backend URL pattern
 * - Consistent OkHttp client usage
 * - Dependency injection friendly
 *
 * @since 2025-12-20
 * @see VoiceSessionWebSocket for WebSocket client
 * @see VoiceSessionRepository for high-level session management
 */
package com.daylink.app.network

import android.content.Context
import android.util.Log
import com.daylink.app.BuildConfig
import com.daylink.app.data.config.ServerConfiguration
import com.daylink.app.data.config.ServerConfigDataSource
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Factory for creating VoiceSessionWebSocket instances
 *
 * This factory encapsulates the logic for creating VoiceSessionWebSocket instances
 * with proper configuration from ServerConfigDataSource. It automatically resolves
 * the AI Gateway URL based on instance discovery or legacy mode.
 *
 * Voice sessions connect to the AI Gateway service (port 8086), not the main backend API.
 *
 * **Usage Example**:
 * ```kotlin
 * @Inject lateinit var factory: VoiceSessionWebSocketFactory
 *
 * val ws = factory.create(
 *     token = jwtToken,
 *     onConnected = { },
 *     onAudioReceived = { audioData -> },
 *     onTranscript = { text, role -> },
 *     onUserSpeechStarted = { },
 *     onUserSpeechStopped = { },
 *     onAssistantSpeechStarted = { },
 *     onAssistantSpeechDone = { },
 *     onError = { error -> },
 *     onReconnecting = { attempt, maxAttempts -> },
 *     onReconnectFailed = { }
 * )
 * ```
 *
 * **Thread Safety**: This factory is thread-safe and can be used as a singleton.
 *
 * @property context Application context for reading server configuration
 * @property okHttpClient OkHttp client for WebSocket connections (injected by Hilt)
 */
@Singleton
class VoiceSessionWebSocketFactory @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    companion object {
        private const val TAG = "VoiceSessionWebSocketFactory"
    }

    /**
     * Create a VoiceSessionWebSocket instance
     *
     * Automatically resolves base URL from ServerConfigDataSource based on:
     * - Instance discovery mode: Uses discovered backend URL
     * - Legacy mode: Constructs URL from server IP
     * - Fallback: Uses BuildConfig.DEFAULT_BASE_URL
     *
     * @param token JWT authentication token
     * @param onConnected Callback invoked when WebSocket connection is established
     * @param onAudioReceived Callback invoked when binary audio data is received
     * @param onTranscript Callback invoked when transcript event is received
     * @param onUserSpeechStarted Callback invoked when user starts speaking
     * @param onUserSpeechStopped Callback invoked when user stops speaking
     * @param onAssistantSpeechStarted Callback invoked when assistant starts speaking
     * @param onAssistantSpeechDone Callback invoked when assistant finishes speaking
     * @param onError Callback invoked on connection or protocol errors
     * @param onReconnecting Callback invoked when reconnection attempt starts (attempt, maxAttempts)
     * @param onReconnectFailed Callback invoked when all reconnection attempts have been exhausted
     * @return VoiceSessionWebSocket instance ready to connect
     */
    fun create(
        token: String,
        onConnected: () -> Unit,
        onAudioReceived: (ByteArray) -> Unit,
        onTranscript: (text: String, role: String) -> Unit,
        onUserSpeechStarted: () -> Unit,
        onUserSpeechStopped: () -> Unit,
        onAssistantSpeechStarted: () -> Unit,
        onAssistantSpeechDone: () -> Unit,
        onError: (Throwable) -> Unit,
        onReconnecting: ((attempt: Int, maxAttempts: Int) -> Unit)? = null,
        onReconnectFailed: (() -> Unit)? = null
    ): VoiceSessionWebSocket {
        val baseUrl = resolveBaseUrl()

        Log.d(TAG, "Creating VoiceSessionWebSocket with base URL: $baseUrl")

        return VoiceSessionWebSocket(
            okHttpClient = okHttpClient,
            token = token,
            baseUrl = baseUrl,
            onConnected = onConnected,
            onAudioReceived = onAudioReceived,
            onTranscript = onTranscript,
            onUserSpeechStarted = onUserSpeechStarted,
            onUserSpeechStopped = onUserSpeechStopped,
            onAssistantSpeechStarted = onAssistantSpeechStarted,
            onAssistantSpeechDone = onAssistantSpeechDone,
            onError = onError,
            onReconnecting = onReconnecting,
            onReconnectFailed = onReconnectFailed
        )
    }

    /**
     * Resolve AI Gateway URL from ServerConfigDataSource
     *
     * Resolution logic for voice sessions (uses AI Gateway, not backend API):
     * 1. If aiGatewayUrl is explicitly set: Use it directly
     * 2. If instance discovery enabled: Derive from backend URL pattern
     *    (e.g., api.team.daylink.ai -> ai-gateway.team.daylink.ai)
     * 3. If backend URL contains daylink.ai domain: Derive from backend URL pattern
     *    (handles case where usesInstanceDiscovery flag wasn't set correctly)
     * 4. If legacy mode with server IP: Construct URL from server IP with port 8086
     * 5. Fallback: Use localhost:8086
     *
     * @return Base URL for AI Gateway (e.g., "https://ai-gateway.team.daylink.ai")
     */
    private fun resolveBaseUrl(): String {
        return try {
            val dataSource = ServerConfigDataSource(context)
            val config = dataSource.getConfiguration()

            Log.d(TAG, "Resolving AI Gateway URL from config:")
            Log.d(TAG, "  usesInstanceDiscovery: ${config.usesInstanceDiscovery}")
            Log.d(TAG, "  aiGatewayUrl: '${config.aiGatewayUrl}'")
            Log.d(TAG, "  backendUrl: '${config.backendUrl}'")
            Log.d(TAG, "  serverIp: '${config.serverIp}'")

            val url = when {
                // Priority 1: Use explicitly configured AI Gateway URL
                !config.aiGatewayUrl.isNullOrBlank() -> {
                    Log.d(TAG, "Using discovered AI Gateway URL: ${config.aiGatewayUrl}")
                    config.aiGatewayUrl
                }

                // Priority 2: Instance discovery mode - derive from backend URL
                config.usesInstanceDiscovery -> {
                    val derivedUrl = deriveAiGatewayUrl(config.backendUrl)
                    Log.d(TAG, "Instance discovery mode, derived AI Gateway URL from backend: $derivedUrl")
                    derivedUrl
                }

                // Priority 3: Backend URL looks like a subdomain URL (daylink.ai) - derive from it
                // This handles cases where usesInstanceDiscovery wasn't set but the URL pattern matches
                config.backendUrl.contains("daylink.ai") && config.backendUrl.contains("api.") -> {
                    val derivedUrl = deriveAiGatewayUrl(config.backendUrl)
                    Log.d(TAG, "Backend URL matches subdomain pattern, derived AI Gateway URL: $derivedUrl")
                    derivedUrl
                }

                // Priority 4: Legacy mode with server IP - construct port-based URL
                config.serverIp.isNotBlank() -> {
                    val legacyUrl = "http://${config.serverIp}:8086"
                    Log.d(TAG, "Using legacy mode with server IP, constructed AI Gateway URL: $legacyUrl")
                    legacyUrl
                }

                // Priority 5: Fallback to localhost
                else -> {
                    Log.w(TAG, "No valid configuration found, falling back to localhost:8086")
                    Log.w(TAG, "This may indicate a configuration issue - check instance discovery")
                    "http://localhost:8086"
                }
            }

            url.trimEnd('/')
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read server configuration, using localhost:8086 for AI Gateway", e)
            "http://localhost:8086"
        }
    }

    /**
     * Derive AI Gateway URL from backend URL when not explicitly configured
     *
     * Transforms backend API URL to AI Gateway URL by replacing subdomain:
     * - https://api.team.daylink.ai -> https://ai-gateway.team.daylink.ai
     * - https://api.staging.daylink.ai -> https://ai-gateway.staging.daylink.ai
     *
     * @param backendUrl The backend API URL
     * @return Derived AI Gateway URL
     */
    private fun deriveAiGatewayUrl(backendUrl: String): String {
        return try {
            val url = java.net.URL(backendUrl)
            val host = url.host

            // Replace "api." prefix with "ai-gateway."
            val newHost = if (host.startsWith("api.")) {
                "ai-gateway." + host.removePrefix("api.")
            } else {
                // If no "api." prefix, prepend "ai-gateway."
                "ai-gateway.$host"
            }

            "${url.protocol}://$newHost"
        } catch (e: Exception) {
            Log.e(TAG, "Failed to derive AI Gateway URL from backend URL: $backendUrl", e)
            // Fallback to localhost
            "http://localhost:8086"
        }
    }
}
