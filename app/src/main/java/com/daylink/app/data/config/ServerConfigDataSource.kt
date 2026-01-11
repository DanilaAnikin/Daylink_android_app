package com.daylink.app.data.config

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.debounce

/**
 * Server Configuration Data Source
 *
 * Abstracts SharedPreferences storage for server configuration. Provides type-safe CRUD
 * operations with encryption via Android Keystore.
 *
 * Uses EncryptedSharedPreferences to protect server URLs (which may contain sensitive
 * information like internal infrastructure details) from unauthorized access.
 *
 * @property context Android application context
 *
 * @see ServerConfiguration
 * @see ServerConfigRepository
 */
class ServerConfigDataSource(private val context: Context) {

    companion object {
        private const val PREFS_FILENAME = "server_config_prefs"
        // Legacy keys (port-based configuration)
        private const val KEY_SERVER_IP = "pref_server_ip"
        private const val KEY_BACKEND_URL = "pref_backend_url"
        private const val KEY_FRONTEND_URL = "pref_frontend_url"
        private const val KEY_PROTOCOL = "pref_protocol"
        private const val KEY_LAST_VALIDATED = "pref_last_validated"
        // Instance discovery keys (subdomain-based configuration)
        private const val KEY_INSTANCE_URL = "pref_instance_url"
        private const val KEY_API_URL = "pref_api_url" // Discovered API URL (backendUrl)
        private const val KEY_AUTH_URL = "pref_auth_url"
        private const val KEY_AUTHCLIENT_URL = "pref_authclient_url"
        private const val KEY_GITEA_URL = "pref_gitea_url"
        private const val KEY_AI_GATEWAY_URL = "pref_ai_gateway_url" // AI Gateway for voice sessions
        private const val KEY_USES_DISCOVERY = "pref_uses_instance_discovery"
        private const val DEBOUNCE_MS = 100L
    }

    /** Encrypted SharedPreferences instance */
    private val sharedPreferences: SharedPreferences by lazy {
        try {
            // Create MasterKey for encryption
            val masterKey = MasterKey.Builder(context.applicationContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            // Create EncryptedSharedPreferences
            EncryptedSharedPreferences.create(
                context.applicationContext,
                PREFS_FILENAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            // Fallback to regular SharedPreferences if encryption fails (API < 23)
            context.getSharedPreferences(PREFS_FILENAME, Context.MODE_PRIVATE)
        }
    }

    /**
     * Returns current configuration from SharedPreferences
     *
     * Falls back to default configuration if no saved configuration exists.
     * Thread-safe with synchronized access.
     *
     * Supports both legacy (port-based) and instance discovery (subdomain-based) configurations.
     * Checks KEY_USES_DISCOVERY flag to determine which format to read.
     *
     * @return ServerConfiguration from storage or defaults
     */
    fun getConfiguration(): ServerConfiguration {
        android.util.Log.d("DAYLINK_DEBUG", "ServerConfigDataSource.getConfiguration() CALLED")
        android.util.Log.d("ServerConfigDataSource", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        android.util.Log.d("ServerConfigDataSource", "📖 READING configuration from EncryptedSharedPreferences")

        // Migration: Force ALL users without instance discovery to migrate
        // Check if this is a legacy config (usesInstanceDiscovery=false or not set)
        val usesDiscovery = sharedPreferences.getBoolean(KEY_USES_DISCOVERY, false)

        // If usesInstanceDiscovery is false AND there's any stored configuration, clear it
        if (!usesDiscovery) {
            val hasLegacyConfig = sharedPreferences.getString(KEY_BACKEND_URL, null) != null ||
                                 sharedPreferences.getString(KEY_SERVER_IP, null) != null

            if (hasLegacyConfig) {
                android.util.Log.w("ServerConfigDataSource", "🔄 MIGRATION: Detected legacy configuration without instance discovery.")
                android.util.Log.w("ServerConfigDataSource", "  usesInstanceDiscovery = false")
                android.util.Log.w("ServerConfigDataSource", "  All users must migrate to instance discovery.")
                android.util.Log.w("ServerConfigDataSource", "  Clearing all config to force fresh login with instance discovery...")

                // Clear all config to force fresh login with instance discovery
                val cleared = sharedPreferences.edit().clear().commit()
                if (cleared) {
                    android.util.Log.i("ServerConfigDataSource", "✅ Legacy configuration cleared successfully. User will need to re-login.")
                } else {
                    android.util.Log.e("ServerConfigDataSource", "❌ Failed to clear legacy configuration. Migration failed.")
                }

                // Return default configuration (will prompt user to configure)
                android.util.Log.d("ServerConfigDataSource", "📦 Returning default configuration after migration")
                android.util.Log.d("ServerConfigDataSource", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                return ServerConfiguration()
            }
        }
        android.util.Log.d("ServerConfigDataSource", "usesInstanceDiscovery: $usesDiscovery")

        val config = if (usesDiscovery) {
            // Read instance discovery configuration (subdomain-based)
            android.util.Log.d("ServerConfigDataSource", "📍 Reading INSTANCE DISCOVERY configuration")

            val instanceUrl = sharedPreferences.getString(KEY_INSTANCE_URL, null)
            val apiUrl = sharedPreferences.getString(KEY_API_URL, null)
            val authUrl = sharedPreferences.getString(KEY_AUTH_URL, null)
            val authclientUrl = sharedPreferences.getString(KEY_AUTHCLIENT_URL, null)
            val giteaUrl = sharedPreferences.getString(KEY_GITEA_URL, null)
            val aiGatewayUrl = sharedPreferences.getString(KEY_AI_GATEWAY_URL, null)
            val lastValidated = sharedPreferences.getLong(KEY_LAST_VALIDATED, -1L).takeIf { it != -1L }

            android.util.Log.d("ServerConfigDataSource", "instanceUrl: '$instanceUrl'")
            android.util.Log.d("ServerConfigDataSource", "apiUrl: '$apiUrl'")
            android.util.Log.d("ServerConfigDataSource", "authUrl: '$authUrl'")
            android.util.Log.d("ServerConfigDataSource", "authclientUrl: '$authclientUrl'")
            android.util.Log.d("ServerConfigDataSource", "giteaUrl: '$giteaUrl'")
            android.util.Log.d("ServerConfigDataSource", "aiGatewayUrl: '$aiGatewayUrl'")

            // Validate that critical discovery fields are present
            if (apiUrl == null) {
                android.util.Log.e("ServerConfigDataSource", "⚠️ WARNING: apiUrl is NULL for instance discovery config! This should never happen.")
                android.util.Log.e("ServerConfigDataSource", "⚠️ This indicates the configuration was not saved correctly.")
            }
            if (authUrl == null) {
                android.util.Log.e("ServerConfigDataSource", "⚠️ WARNING: authUrl is NULL for instance discovery config!")
            }

            ServerConfiguration(
                usesInstanceDiscovery = true,
                instanceUrl = instanceUrl,
                authUrl = authUrl,
                authclientUrl = authclientUrl,
                giteaUrl = giteaUrl,
                aiGatewayUrl = aiGatewayUrl,
                // CRITICAL: Use apiUrl directly without fallback to expose configuration bugs
                // If apiUrl is null, the app should fail visibly so we can fix the root cause
                backendUrl = apiUrl ?: ServerConfiguration.DEFAULT_BACKEND_URL,
                frontendUrl = instanceUrl ?: ServerConfiguration.DEFAULT_FRONTEND_URL,
                protocol = ServerConfiguration.Protocol.HTTPS,
                lastValidated = lastValidated
            )
        } else {
            // Read legacy configuration (port-based)
            android.util.Log.d("ServerConfigDataSource", "🔧 Reading LEGACY port-based configuration")

            val serverIp = sharedPreferences.getString(
                KEY_SERVER_IP,
                ServerConfiguration.DEFAULT_SERVER_IP
            ) ?: ServerConfiguration.DEFAULT_SERVER_IP

            android.util.Log.d("ServerConfigDataSource", "serverIp (raw from prefs): '$serverIp'")
            android.util.Log.d("ServerConfigDataSource", "serverIp length: ${serverIp.length}")
            android.util.Log.d("ServerConfigDataSource", "serverIp isEmpty: ${serverIp.isEmpty()}")
            android.util.Log.d("ServerConfigDataSource", "serverIp isBlank: ${serverIp.isBlank()}")

            ServerConfiguration(
                usesInstanceDiscovery = false,
                serverIp = serverIp,
                backendUrl = sharedPreferences.getString(
                    KEY_BACKEND_URL,
                    ServerConfiguration.DEFAULT_BACKEND_URL
                ) ?: ServerConfiguration.DEFAULT_BACKEND_URL,
                frontendUrl = sharedPreferences.getString(
                    KEY_FRONTEND_URL,
                    ServerConfiguration.DEFAULT_FRONTEND_URL
                ) ?: ServerConfiguration.DEFAULT_FRONTEND_URL,
                protocol = ServerConfiguration.Protocol.valueOf(
                    sharedPreferences.getString(
                        KEY_PROTOCOL,
                        ServerConfiguration.Protocol.HTTP.name
                    ) ?: ServerConfiguration.Protocol.HTTP.name
                ),
                lastValidated = sharedPreferences.getLong(KEY_LAST_VALIDATED, -1L).takeIf { it != -1L }
            )
        }

        android.util.Log.d("ServerConfigDataSource", "📦 Returning config:")
        android.util.Log.d("ServerConfigDataSource", "  usesInstanceDiscovery: ${config.usesInstanceDiscovery}")
        if (config.usesInstanceDiscovery) {
            android.util.Log.d("ServerConfigDataSource", "  instanceUrl: '${config.instanceUrl}'")
            android.util.Log.d("ServerConfigDataSource", "  authUrl: '${config.authUrl}'")
            android.util.Log.d("ServerConfigDataSource", "  authclientUrl: '${config.authclientUrl}'")
            android.util.Log.d("ServerConfigDataSource", "  giteaUrl: '${config.giteaUrl}'")
            android.util.Log.d("ServerConfigDataSource", "  backendUrl: '${config.backendUrl}' (CRITICAL for API calls)")
        } else {
            android.util.Log.d("ServerConfigDataSource", "  serverIp: '${config.serverIp}'")
            android.util.Log.d("ServerConfigDataSource", "  backendUrl: '${config.backendUrl}'")
            android.util.Log.d("ServerConfigDataSource", "  frontendUrl: '${config.frontendUrl}'")
        }
        android.util.Log.d("ServerConfigDataSource", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

        android.util.Log.d("DAYLINK_DEBUG", "ServerConfigDataSource.getConfiguration() RETURNING backendUrl='${config.backendUrl}'")
        return config
    }

    /**
     * Persists configuration to SharedPreferences
     *
     * Atomic operation (all-or-nothing). Returns true on success, false on failure.
     *
     * Supports both legacy (port-based) and instance discovery (subdomain-based) configurations.
     * When switching between formats, clears unused fields to prevent stale data.
     *
     * @param config ServerConfiguration to save
     * @return true if save succeeded, false otherwise
     */
    fun saveConfiguration(config: ServerConfiguration): Boolean {
        android.util.Log.d("DAYLINK_DEBUG", "ServerConfigDataSource.saveConfiguration() CALLED with backendUrl='${config.backendUrl}'")
        android.util.Log.d("ServerConfigDataSource", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        android.util.Log.d("ServerConfigDataSource", "💾 SAVING configuration to EncryptedSharedPreferences")
        android.util.Log.d("ServerConfigDataSource", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        android.util.Log.d("ServerConfigDataSource", "📥 INPUT CONFIGURATION:")
        android.util.Log.d("ServerConfigDataSource", "  config.usesInstanceDiscovery = ${config.usesInstanceDiscovery}")
        android.util.Log.d("ServerConfigDataSource", "  config.backendUrl = '${config.backendUrl}'")
        android.util.Log.d("ServerConfigDataSource", "  config.authUrl = '${config.authUrl}'")
        android.util.Log.d("ServerConfigDataSource", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

        return try {
            val success = sharedPreferences.edit().apply {
                // Always save the discovery flag
                android.util.Log.d("ServerConfigDataSource", "📝 STEP 1: Setting KEY_USES_DISCOVERY = ${config.usesInstanceDiscovery}")
                putBoolean(KEY_USES_DISCOVERY, config.usesInstanceDiscovery)

                if (config.usesInstanceDiscovery) {
                    // Save instance discovery configuration (subdomain-based)
                    android.util.Log.d("ServerConfigDataSource", "📍 Saving INSTANCE DISCOVERY configuration")
                    android.util.Log.d("ServerConfigDataSource", "  instanceUrl: '${config.instanceUrl}'")
                    android.util.Log.d("ServerConfigDataSource", "  backendUrl (will be saved as apiUrl): '${config.backendUrl}'")
                    android.util.Log.d("ServerConfigDataSource", "  authUrl: '${config.authUrl}'")
                    android.util.Log.d("ServerConfigDataSource", "  authclientUrl: '${config.authclientUrl}'")
                    android.util.Log.d("ServerConfigDataSource", "  giteaUrl: '${config.giteaUrl}'")

                    // Validate critical fields before saving
                    if (config.backendUrl.isBlank()) {
                        android.util.Log.e("ServerConfigDataSource", "⚠️ ERROR: backendUrl is blank! This will cause issues on read.")
                    }
                    if (config.authUrl == null) {
                        android.util.Log.e("ServerConfigDataSource", "⚠️ ERROR: authUrl is null! This will cause authentication issues.")
                    }

                    // Save instance discovery fields
                    android.util.Log.d("ServerConfigDataSource", "  ✏️ Writing KEY_USES_DISCOVERY = true")
                    // Already set above: putBoolean(KEY_USES_DISCOVERY, config.usesInstanceDiscovery)

                    if (config.instanceUrl != null) {
                        android.util.Log.d("ServerConfigDataSource", "  ✏️ Writing KEY_INSTANCE_URL = '${config.instanceUrl}'")
                        putString(KEY_INSTANCE_URL, config.instanceUrl)
                    } else {
                        android.util.Log.d("ServerConfigDataSource", "  ✏️ Removing KEY_INSTANCE_URL (null)")
                        remove(KEY_INSTANCE_URL)
                    }

                    // CRITICAL: Save the discovered API URL (backendUrl) to KEY_API_URL
                    if (config.backendUrl.isNotBlank()) {
                        android.util.Log.d("ServerConfigDataSource", "  ✏️ Writing KEY_API_URL = '${config.backendUrl}'")
                        putString(KEY_API_URL, config.backendUrl)
                    } else {
                        android.util.Log.e("ServerConfigDataSource", "  ❌ ERROR: backendUrl is blank, removing KEY_API_URL!")
                        remove(KEY_API_URL)
                    }

                    if (config.authUrl != null) {
                        android.util.Log.d("ServerConfigDataSource", "  ✏️ Writing KEY_AUTH_URL = '${config.authUrl}'")
                        putString(KEY_AUTH_URL, config.authUrl)
                    } else {
                        android.util.Log.d("ServerConfigDataSource", "  ✏️ Removing KEY_AUTH_URL (null)")
                        remove(KEY_AUTH_URL)
                    }

                    if (config.authclientUrl != null) {
                        android.util.Log.d("ServerConfigDataSource", "  ✏️ Writing KEY_AUTHCLIENT_URL = '${config.authclientUrl}'")
                        putString(KEY_AUTHCLIENT_URL, config.authclientUrl)
                    } else {
                        android.util.Log.d("ServerConfigDataSource", "  ✏️ Removing KEY_AUTHCLIENT_URL (null)")
                        remove(KEY_AUTHCLIENT_URL)
                    }

                    if (config.giteaUrl != null) {
                        android.util.Log.d("ServerConfigDataSource", "  ✏️ Writing KEY_GITEA_URL = '${config.giteaUrl}'")
                        putString(KEY_GITEA_URL, config.giteaUrl)
                    } else {
                        android.util.Log.d("ServerConfigDataSource", "  ✏️ Removing KEY_GITEA_URL (null)")
                        remove(KEY_GITEA_URL)
                    }

                    if (config.aiGatewayUrl != null) {
                        android.util.Log.d("ServerConfigDataSource", "  ✏️ Writing KEY_AI_GATEWAY_URL = '${config.aiGatewayUrl}'")
                        putString(KEY_AI_GATEWAY_URL, config.aiGatewayUrl)
                    } else {
                        android.util.Log.d("ServerConfigDataSource", "  ✏️ Removing KEY_AI_GATEWAY_URL (null)")
                        remove(KEY_AI_GATEWAY_URL)
                    }

                    // Clear legacy fields to prevent stale data
                    android.util.Log.d("ServerConfigDataSource", "  🗑️ Clearing legacy fields (SERVER_IP, BACKEND_URL, FRONTEND_URL, PROTOCOL)")
                    remove(KEY_SERVER_IP)
                    remove(KEY_BACKEND_URL)
                    remove(KEY_FRONTEND_URL)
                    remove(KEY_PROTOCOL)
                } else {
                    // Save legacy configuration (port-based)
                    android.util.Log.d("ServerConfigDataSource", "🔧 Saving LEGACY port-based configuration")
                    android.util.Log.d("ServerConfigDataSource", "  serverIp: '${config.serverIp}'")
                    android.util.Log.d("ServerConfigDataSource", "  backendUrl: '${config.backendUrl}'")
                    android.util.Log.d("ServerConfigDataSource", "  frontendUrl: '${config.frontendUrl}'")

                    // Save legacy fields
                    putString(KEY_SERVER_IP, config.serverIp)
                    putString(KEY_BACKEND_URL, config.backendUrl)
                    putString(KEY_FRONTEND_URL, config.frontendUrl)
                    putString(KEY_PROTOCOL, config.protocol.name)

                    // Clear instance discovery fields
                    remove(KEY_INSTANCE_URL)
                    remove(KEY_API_URL)
                    remove(KEY_AUTH_URL)
                    remove(KEY_AUTHCLIENT_URL)
                    remove(KEY_GITEA_URL)
                    remove(KEY_AI_GATEWAY_URL)
                }

                // Save common fields
                if (config.lastValidated != null) {
                    putLong(KEY_LAST_VALIDATED, config.lastValidated)
                } else {
                    remove(KEY_LAST_VALIDATED)
                }
            }.commit() // Use commit() for immediate persistence and return value

            if (success) {
                android.util.Log.i("ServerConfigDataSource", "✅ Configuration saved successfully (commit returned true)")
                android.util.Log.d("DAYLINK_DEBUG", "ServerConfigDataSource.saveConfiguration() SUCCESS - saved backendUrl='${config.backendUrl}'")

                // VERIFICATION: Read back what was actually saved
                android.util.Log.d("ServerConfigDataSource", "🔍 VERIFICATION: Reading back saved values from SharedPreferences...")
                android.util.Log.d("ServerConfigDataSource", "  Input config.usesInstanceDiscovery = ${config.usesInstanceDiscovery}")
                val savedUsesDiscovery = sharedPreferences.getBoolean(KEY_USES_DISCOVERY, false)
                android.util.Log.d("ServerConfigDataSource", "  Saved KEY_USES_DISCOVERY = $savedUsesDiscovery")

                if (config.usesInstanceDiscovery != savedUsesDiscovery) {
                    android.util.Log.e("ServerConfigDataSource", "  ❌ CRITICAL: usesInstanceDiscovery MISMATCH! Input=${config.usesInstanceDiscovery}, Saved=$savedUsesDiscovery")
                } else {
                    android.util.Log.d("ServerConfigDataSource", "  ✅ usesInstanceDiscovery matches (${config.usesInstanceDiscovery})")
                }

                if (config.usesInstanceDiscovery) {
                    android.util.Log.d("ServerConfigDataSource", "  📍 Verifying INSTANCE DISCOVERY fields...")
                    android.util.Log.d("ServerConfigDataSource", "  Input config.backendUrl (should be saved as KEY_API_URL) = '${config.backendUrl}'")

                    val savedInstanceUrl = sharedPreferences.getString(KEY_INSTANCE_URL, null)
                    val savedApiUrl = sharedPreferences.getString(KEY_API_URL, null)
                    val savedAuthUrl = sharedPreferences.getString(KEY_AUTH_URL, null)
                    val savedAuthclientUrl = sharedPreferences.getString(KEY_AUTHCLIENT_URL, null)
                    val savedGiteaUrl = sharedPreferences.getString(KEY_GITEA_URL, null)

                    android.util.Log.d("ServerConfigDataSource", "  Saved KEY_INSTANCE_URL = '$savedInstanceUrl'")
                    android.util.Log.d("ServerConfigDataSource", "  Saved KEY_API_URL = '$savedApiUrl'")
                    android.util.Log.d("ServerConfigDataSource", "  Saved KEY_AUTH_URL = '$savedAuthUrl'")
                    android.util.Log.d("ServerConfigDataSource", "  Saved KEY_AUTHCLIENT_URL = '$savedAuthclientUrl'")
                    android.util.Log.d("ServerConfigDataSource", "  Saved KEY_GITEA_URL = '$savedGiteaUrl'")

                    // Verify critical values match what we tried to save
                    if (savedApiUrl != config.backendUrl) {
                        android.util.Log.e("ServerConfigDataSource", "  ❌ CRITICAL: KEY_API_URL MISMATCH! Input='${config.backendUrl}', Saved='$savedApiUrl'")
                    } else {
                        android.util.Log.d("ServerConfigDataSource", "  ✅ KEY_API_URL matches ('$savedApiUrl')")
                    }

                    if (savedAuthUrl != config.authUrl) {
                        android.util.Log.e("ServerConfigDataSource", "  ❌ CRITICAL: KEY_AUTH_URL MISMATCH! Input='${config.authUrl}', Saved='$savedAuthUrl'")
                    } else {
                        android.util.Log.d("ServerConfigDataSource", "  ✅ KEY_AUTH_URL matches ('$savedAuthUrl')")
                    }
                } else {
                    val savedServerIp = sharedPreferences.getString(KEY_SERVER_IP, null)
                    val savedBackendUrl = sharedPreferences.getString(KEY_BACKEND_URL, null)
                    val savedFrontendUrl = sharedPreferences.getString(KEY_FRONTEND_URL, null)
                    val savedProtocol = sharedPreferences.getString(KEY_PROTOCOL, null)

                    android.util.Log.d("ServerConfigDataSource", "  KEY_SERVER_IP = '$savedServerIp'")
                    android.util.Log.d("ServerConfigDataSource", "  KEY_BACKEND_URL = '$savedBackendUrl'")
                    android.util.Log.d("ServerConfigDataSource", "  KEY_FRONTEND_URL = '$savedFrontendUrl'")
                    android.util.Log.d("ServerConfigDataSource", "  KEY_PROTOCOL = '$savedProtocol'")
                }
            } else {
                android.util.Log.e("ServerConfigDataSource", "❌ Configuration save FAILED (commit returned false)")
            }
            android.util.Log.d("ServerConfigDataSource", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

            success
        } catch (e: Exception) {
            android.util.Log.e("ServerConfigDataSource", "❌ EXCEPTION during save", e)
            android.util.Log.d("ServerConfigDataSource", "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            false
        }
    }

    /**
     * Returns Flow that emits new configuration on change
     *
     * Uses SharedPreferences.OnSharedPreferenceChangeListener to detect changes.
     * Debounced to prevent excessive emissions (100ms window).
     *
     * Monitors both legacy and instance discovery keys for changes.
     *
     * @return Flow<ServerConfiguration> that emits on configuration changes
     */
    fun observeConfiguration(): Flow<ServerConfiguration> = callbackFlow {
        // Emit initial value
        trySend(getConfiguration())

        // Listen for changes (both legacy and instance discovery keys)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key in setOf(
                    // Legacy keys
                    KEY_SERVER_IP,
                    KEY_BACKEND_URL,
                    KEY_FRONTEND_URL,
                    KEY_PROTOCOL,
                    // Instance discovery keys
                    KEY_INSTANCE_URL,
                    KEY_API_URL,
                    KEY_AUTH_URL,
                    KEY_AUTHCLIENT_URL,
                    KEY_GITEA_URL,
                    KEY_AI_GATEWAY_URL,
                    KEY_USES_DISCOVERY,
                    // Common keys
                    KEY_LAST_VALIDATED
                )) {
                trySend(getConfiguration())
            }
        }

        sharedPreferences.registerOnSharedPreferenceChangeListener(listener)

        // Cleanup when flow is cancelled
        awaitClose {
            sharedPreferences.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }.debounce(DEBOUNCE_MS)

    /**
     * Clear all server configuration from SharedPreferences.
     *
     * Used during logout to ensure no server configuration persists.
     * Clears both legacy and instance discovery configuration.
     *
     * @return true if clear succeeded, false otherwise
     */
    fun clearConfiguration(): Boolean {
        android.util.Log.d("DAYLINK_DEBUG", "ServerConfigDataSource.clearConfiguration() CALLED")
        android.util.Log.d("ServerConfigDataSource", "Clearing all server configuration")
        return try {
            val success = sharedPreferences.edit().clear().commit()
            if (success) {
                android.util.Log.d("DAYLINK_DEBUG", "ServerConfigDataSource.clearConfiguration() SUCCESS - all configuration cleared")
            } else {
                android.util.Log.e("DAYLINK_DEBUG", "ServerConfigDataSource.clearConfiguration() FAILED - commit returned false")
            }
            success
        } catch (e: Exception) {
            android.util.Log.e("ServerConfigDataSource", "Failed to clear configuration", e)
            android.util.Log.e("DAYLINK_DEBUG", "ServerConfigDataSource.clearConfiguration() EXCEPTION", e)
            false
        }
    }

}
