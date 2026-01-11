package com.daylink.app.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * NetworkMonitor - Monitors network connectivity changes
 *
 * Provides reactive Flow<Boolean> for online/offline state
 *
 * Usage in repositories:
 * ```kotlin
 * if (networkMonitor.isOnline) {
 *     // Try API call
 * } else {
 *     // Queue to outbox immediately
 * }
 * ```
 *
 * Usage in ViewModels for UI indication:
 * ```kotlin
 * val isOnline: StateFlow<Boolean> = networkMonitor.isConnectedFlow
 *     .stateIn(viewModelScope, SharingStarted.Eagerly, true)
 * ```
 */
@Singleton
class NetworkMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    /**
     * Current online/offline state (synchronous check)
     *
     * NOTE: We intentionally do NOT check NET_CAPABILITY_VALIDATED because:
     * - VALIDATED requires successful connectivity to Google's captive portal servers
     * - This fails when device can reach custom backend (e.g., your-server-ip:8000)
     *   but cannot reach Google's servers
     * - We only check NET_CAPABILITY_INTERNET which confirms network layer connectivity
     */
    val isOnline: Boolean
        get() {
            val network = connectivityManager.activeNetwork ?: return false
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
            return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }

    /**
     * Reactive Flow of network connectivity state
     * Emits true when online, false when offline
     */
    val isConnectedFlow: Flow<Boolean> = callbackFlow {
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(true)
            }

            override fun onLost(network: Network) {
                trySend(false)
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                // Only check NET_CAPABILITY_INTERNET, not VALIDATED
                // VALIDATED requires connectivity to Google's servers which may fail
                // even when custom backend is reachable
                val isConnected = networkCapabilities.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET
                )
                trySend(isConnected)
            }
        }

        // Send current state immediately
        trySend(isOnline)

        // Register network callback
        val networkRequest = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        connectivityManager.registerNetworkCallback(networkRequest, networkCallback)

        awaitClose {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        }
    }
}
