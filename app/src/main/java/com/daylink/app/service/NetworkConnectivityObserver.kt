package com.daylink.app.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import androidx.lifecycle.LiveData
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * NetworkConnectivityObserver - Monitors network connectivity state
 *
 * Observes network state changes and provides reactive streams for:
 * - Connection status (connected/disconnected)
 * - Network type (WiFi, Cellular, Ethernet, etc.)
 * - Network capabilities (internet, validated, etc.)
 *
 * ## Usage
 * ```kotlin
 * @Inject lateinit var networkObserver: NetworkConnectivityObserver
 *
 * // In ViewModel or Repository
 * viewModelScope.launch {
 *     networkObserver.isConnected.collect { isConnected ->
 *         if (isConnected) {
 *             // Trigger sync
 *             syncRepository.syncOutboxItems()
 *         }
 *     }
 * }
 * ```
 *
 * ## Integration with Sync
 * - Trigger sync immediately when connection restored
 * - Show offline banner when disconnected
 * - Queue operations when offline
 * - Display network type indicator (WiFi/4G/5G)
 *
 * Part of Feature 020: Phase 8 - User Story 6 (Sync and Offline Access)
 * Task: T123
 */
@Singleton
class NetworkConnectivityObserver @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "NetworkConnectivity"
    }

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    /**
     * Observe network connectivity state as Flow
     *
     * Emits true when connected, false when disconnected.
     * Updates in real-time as network state changes.
     *
     * @return Flow<Boolean> - connectivity state stream
     */
    val isConnected: Flow<Boolean> = callbackFlow {
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            private val networks = mutableSetOf<Network>()

            override fun onAvailable(network: Network) {
                networks.add(network)
                Log.d(TAG, "Network available: $network. Total networks: ${networks.size}")
                trySend(true)
            }

            override fun onLost(network: Network) {
                networks.remove(network)
                Log.d(TAG, "Network lost: $network. Remaining networks: ${networks.size}")
                trySend(networks.isNotEmpty())
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                val hasInternet = networkCapabilities
                    .hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val isValidated = networkCapabilities
                    .hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

                Log.d(TAG, "Network capabilities changed: $network. " +
                        "Internet: $hasInternet, Validated: $isValidated")

                if (hasInternet && isValidated) {
                    networks.add(network)
                    trySend(true)
                }
            }
        }

        val networkRequest = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        connectivityManager.registerNetworkCallback(networkRequest, networkCallback)

        // Send initial state
        trySend(isCurrentlyConnected())

        awaitClose {
            Log.d(TAG, "Unregistering network callback")
            connectivityManager.unregisterNetworkCallback(networkCallback)
        }
    }

    /**
     * Get current network connection state (synchronous)
     *
     * Checks if device currently has internet connectivity.
     *
     * @return true if connected, false otherwise
     */
    fun isCurrentlyConnected(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false

        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /**
     * Get current network type
     *
     * @return NetworkType enum (WIFI, CELLULAR, ETHERNET, UNKNOWN)
     */
    fun getCurrentNetworkType(): NetworkType {
        val network = connectivityManager.activeNetwork ?: return NetworkType.UNKNOWN
        val capabilities = connectivityManager.getNetworkCapabilities(network)
            ?: return NetworkType.UNKNOWN

        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.CELLULAR
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.ETHERNET
            else -> NetworkType.UNKNOWN
        }
    }

    /**
     * Check if connected to WiFi
     *
     * @return true if on WiFi, false otherwise
     */
    fun isConnectedToWiFi(): Boolean {
        return getCurrentNetworkType() == NetworkType.WIFI
    }

    /**
     * Check if connected to cellular
     *
     * @return true if on cellular, false otherwise
     */
    fun isConnectedToCellular(): Boolean {
        return getCurrentNetworkType() == NetworkType.CELLULAR
    }

    /**
     * Check if connection is metered
     *
     * Useful for deciding whether to sync large files.
     *
     * @return true if metered (cellular), false if unmetered (WiFi)
     */
    fun isMeteredConnection(): Boolean {
        val network = connectivityManager.activeNetwork ?: return true
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return true

        return !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}

/**
 * Network type enumeration
 */
enum class NetworkType {
    WIFI,
    CELLULAR,
    ETHERNET,
    UNKNOWN
}
