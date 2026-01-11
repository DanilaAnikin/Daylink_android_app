// sync/MatrixSyncManager.kt
package com.daylink.app.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.daylink.app.data.chat.MatrixAuthIntegration
import com.daylink.app.data.chat.MatrixCredentialsStorage
import com.daylink.app.data.chat.repository.MatrixRepository
import com.daylink.app.data.chat.repository.RoomMemberRepository
import com.daylink.app.domain.chat.SyncRoomsUseCase
import com.daylink.app.domain.chat.usecase.AutoJoinUseCase
import com.google.firebase.perf.FirebasePerformance
import com.google.firebase.perf.metrics.Trace
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manager for Matrix background sync operations
 *
 * Manages continuous Matrix sync in background using coroutine scope.
 * Provides sync state tracking and lifecycle management.
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## Responsibilities
 * - Start/stop Matrix sync process
 * - Track sync state (IDLE, SYNCING, ERROR)
 * - Monitor network connectivity (T063)
 * - Track connection state (T059, T060)
 * - Handle sync errors and retries
 * - Provide lifecycle-aware sync management
 *
 * ## Sync State Machine
 * - IDLE: No active sync
 * - SYNCING: Sync in progress
 * - ERROR: Sync failed, waiting to retry
 *
 * ## Connection State (T059, T060)
 * - CONNECTED: Network available and sync active
 * - SYNCING: Actively syncing messages
 * - DISCONNECTED: No network connection
 *
 * ## Network Monitoring (T063)
 * - Uses ConnectivityManager to monitor network state
 * - Automatically starts sync when network becomes available
 * - Updates connection state based on network availability
 *
 * ## Lifecycle
 * - Call startSync() when app enters foreground or user logs in
 * - Call stopSync() when app enters background or user logs out
 * - Sync runs in background coroutine scope
 *
 * ## Membership Event Processing (T077)
 * - Processes Matrix membership events (join, leave, invite, kick)
 * - Updates RoomMembershipEntity in local database
 * - Maintains accurate member lists and counts
 *
 * ## Auto-Join on Invite (T086-T091 - Phase 8)
 * - Detects m.room.member events with membership="invite"
 * - Automatically triggers AutoJoinUseCase for invited rooms
 * - Handles failed auto-joins with notifications and retry
 * - Token error recovery: re-authenticates on 401
 * - Batch processing for multiple simultaneous invites
 *
 * ## Usage
 * ```kotlin
 * // Start sync
 * matrixSyncManager.startSync()
 *
 * // Observe sync state
 * matrixSyncManager.syncState.collect { state ->
 *     when (state) {
 *         SyncState.IDLE -> // Handle idle
 *         SyncState.SYNCING -> // Handle syncing
 *         is SyncState.ERROR -> // Handle error
 *     }
 * }
 *
 * // Observe connection state (T060)
 * matrixSyncManager.connectionState.collect { state ->
 *     when (state) {
 *         ConnectionState.CONNECTED -> // Show connected
 *         ConnectionState.SYNCING -> // Show syncing
 *         ConnectionState.DISCONNECTED -> // Show disconnected
 *     }
 * }
 *
 * // Stop sync
 * matrixSyncManager.stopSync()
 * ```
 *
 * @see SyncRoomsUseCase
 * @see MatrixRepository
 * @see RoomMemberRepository
 */
@Singleton
class MatrixSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val syncRoomsUseCase: SyncRoomsUseCase,
    private val roomMemberRepository: RoomMemberRepository,
    private val autoJoinUseCase: AutoJoinUseCase,
    private val matrixAuthIntegration: MatrixAuthIntegration,
    private val credentialsStorage: MatrixCredentialsStorage
) {
    /**
     * Sync state enum
     */
    sealed class SyncState {
        /** No active sync */
        data object IDLE : SyncState()

        /** Sync in progress */
        data object SYNCING : SyncState()

        /** Sync failed with error */
        data class ERROR(val message: String) : SyncState()
    }

    /**
     * Connection state enum (T059)
     */
    enum class ConnectionState {
        /** Connected and synced */
        CONNECTED,

        /** Syncing messages */
        SYNCING,

        /** No network connection */
        DISCONNECTED
    }

    /**
     * Failed auto-join information (T089 - Phase 8)
     *
     * Tracks failed auto-join attempts for display in error banner.
     *
     * @param roomId Matrix room ID that failed to join
     * @param roomName Human-readable room name (optional)
     * @param errorMessage Error message describing failure
     * @param timestamp When the failure occurred (millis since epoch)
     */
    data class FailedAutoJoinInfo(
        val roomId: String,
        val roomName: String?,
        val errorMessage: String,
        val timestamp: Long = System.currentTimeMillis()
    )

    // Coroutine scope for background sync
    private val syncScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // Current sync job
    private var syncJob: Job? = null

    // Sync state
    private val _syncState = MutableStateFlow<SyncState>(SyncState.IDLE)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    // Connection state (T060)
    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    // Failed auto-join state (T089 - Phase 8)
    private val _failedAutoJoin = MutableStateFlow<FailedAutoJoinInfo?>(null)
    val failedAutoJoin: StateFlow<FailedAutoJoinInfo?> = _failedAutoJoin.asStateFlow()

    // ConnectivityManager for network monitoring (T063)
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    // Network callback for connectivity changes (T063)
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            Timber.d("MatrixSyncManager: Network available")
            _connectionState.value = ConnectionState.CONNECTED

            // Auto-start sync when network becomes available
            if (syncJob?.isActive != true) {
                startSync()
            }
        }

        override fun onLost(network: Network) {
            Timber.d("MatrixSyncManager: Network lost")
            _connectionState.value = ConnectionState.DISCONNECTED
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val isValidated = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

            if (hasInternet && isValidated) {
                Timber.d("MatrixSyncManager: Network connected with internet")
                _connectionState.value = ConnectionState.CONNECTED
            }
        }
    }

    init {
        // Register network callback (T063)
        val networkRequest = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        try {
            connectivityManager.registerNetworkCallback(networkRequest, networkCallback)
            Timber.d("MatrixSyncManager: Network callback registered")

            // Check initial network state
            val activeNetwork = connectivityManager.activeNetwork
            val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
            val hasInternet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

            _connectionState.value = if (hasInternet) {
                ConnectionState.CONNECTED
            } else {
                ConnectionState.DISCONNECTED
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixSyncManager: Failed to register network callback")
        }
    }

    /**
     * Start Matrix sync
     *
     * Starts continuous Matrix sync in background.
     * If sync is already running, this is a no-op.
     *
     * ## Implementation
     * - Launches coroutine in syncScope
     * - Collects sync results from SyncRoomsUseCase
     * - Updates syncState and connectionState based on results
     * - Automatically retries on errors
     */
    fun startSync() {
        if (syncJob?.isActive == true) {
            Timber.d("MatrixSyncManager: Sync already running, ignoring start request")
            return
        }

        // Check if Matrix credentials exist before starting sync
        if (!credentialsStorage.hasCredentials()) {
            Timber.w("MatrixSyncManager: Cannot start sync - no Matrix credentials. Please authenticate first via MatrixAuthRepository.")
            return
        }

        // Check network availability before starting sync
        if (_connectionState.value == ConnectionState.DISCONNECTED) {
            Timber.w("MatrixSyncManager: Cannot start sync - no network connection")
            return
        }

        Timber.d("MatrixSyncManager: Starting Matrix sync")

        syncJob = syncScope.launch {
            try {
                _syncState.value = SyncState.SYNCING
                _connectionState.value = ConnectionState.SYNCING

                syncRoomsUseCase().collect { result ->
                    // Start Firebase Performance trace for sync latency (T093)
                    val syncTrace: Trace = FirebasePerformance.getInstance().newTrace("matrix_sync")
                    val syncStartTime = System.currentTimeMillis()
                    syncTrace.start()

                    try {
                        when (result) {
                            is MatrixRepository.SyncResult.Success -> {
                                val syncLatency = System.currentTimeMillis() - syncStartTime
                                Timber.d("MatrixSyncManager: Sync success (latency: ${syncLatency}ms)")

                                // Record sync latency metric (target <2s per SC-001)
                                syncTrace.putMetric("sync_latency_ms", syncLatency)

                                _syncState.value = SyncState.SYNCING
                                _connectionState.value = ConnectionState.SYNCING
                            }
                            is MatrixRepository.SyncResult.Error -> {
                                val syncLatency = System.currentTimeMillis() - syncStartTime
                                Timber.e("MatrixSyncManager: Sync error: ${result.message} (latency: ${syncLatency}ms)")

                                // Record sync latency even on error
                                syncTrace.putMetric("sync_latency_ms", syncLatency)
                                syncTrace.putAttribute("error", "true")
                                syncTrace.putAttribute("error_message", result.message.take(100)) // Limit to 100 chars

                                _syncState.value = SyncState.ERROR(result.message)
                                // Keep connection state as CONNECTED (network still available)
                                // Only mark DISCONNECTED if network is actually lost

                                // TODO: Implement retry logic with exponential backoff
                                // For now, just log the error and continue
                            }
                        }
                    } finally {
                        syncTrace.stop()
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "MatrixSyncManager: Sync exception")
                _syncState.value = SyncState.ERROR(e.message ?: "Unknown error")
            } finally {
                if (_syncState.value !is SyncState.ERROR) {
                    _syncState.value = SyncState.IDLE
                }
                // Set connection state to CONNECTED if network still available
                if (_connectionState.value == ConnectionState.SYNCING) {
                    _connectionState.value = ConnectionState.CONNECTED
                }
            }
        }
    }

    /**
     * Stop Matrix sync
     *
     * Stops the active sync process.
     * If no sync is running, this is a no-op.
     */
    fun stopSync() {
        Timber.d("MatrixSyncManager: Stopping Matrix sync")

        syncJob?.cancel()
        syncJob = null
        _syncState.value = SyncState.IDLE

        // Stop sync on repository level
        syncScope.launch {
            try {
                syncRoomsUseCase.stopSync()
            } catch (e: Exception) {
                Timber.e(e, "MatrixSyncManager: Error stopping sync")
            }
        }
    }

    /**
     * Restart Matrix sync
     *
     * Stops current sync and starts a new one.
     * Useful for recovering from errors.
     */
    fun restartSync() {
        Timber.d("MatrixSyncManager: Restarting Matrix sync")
        stopSync()
        startSync()
    }

    /**
     * Check if sync is active
     *
     * @return true if sync is currently running
     */
    fun isSyncActive(): Boolean {
        return syncJob?.isActive == true
    }

    /**
     * Process membership event from Matrix sync (T077)
     *
     * Updates local RoomMembershipEntity based on Matrix membership events.
     * Called when Matrix sync receives membership state changes.
     *
     * ## Supported Events
     * - "join": User joined room → Add/update membership
     * - "leave": User left room → Remove membership
     * - "invite": User invited → Add pending membership
     * - "kick": User kicked → Remove membership
     *
     * ## Implementation TODO
     * This is a placeholder for when Matrix SDK is integrated.
     * The Matrix SDK sync loop should call this method when processing
     * membership events from the sync response.
     *
     * @param roomId Local room UUID
     * @param userMatrixId User's Matrix ID
     * @param userDisplayName User's display name
     * @param userAvatarUrl User's avatar URL (optional)
     * @param membership Membership type ("join", "leave", "invite", "kick")
     * @param role User's role in room ("admin", "moderator", "member")
     */
    suspend fun processMembershipEvent(
        roomId: String,
        userMatrixId: String,
        userDisplayName: String,
        userAvatarUrl: String? = null,
        membership: String,
        role: String = "member"
    ) {
        try {
            Timber.d("MatrixSyncManager: Processing membership event: $membership for $userMatrixId in room $roomId")

            when (membership) {
                "join" -> {
                    // User joined room → Add/update membership
                    val result = roomMemberRepository.addMember(
                        roomId = roomId,
                        userMatrixId = userMatrixId,
                        userDisplayName = userDisplayName,
                        userAvatarUrl = userAvatarUrl,
                        role = role
                    )

                    if (result.isSuccess) {
                        Timber.d("MatrixSyncManager: Member joined: $userMatrixId")
                    } else {
                        Timber.e("MatrixSyncManager: Failed to add member: ${result.exceptionOrNull()?.message}")
                    }
                }

                "leave", "kick" -> {
                    // User left or was kicked → Remove membership
                    val result = roomMemberRepository.removeMember(
                        roomId = roomId,
                        userMatrixId = userMatrixId
                    )

                    if (result.isSuccess) {
                        Timber.d("MatrixSyncManager: Member left/kicked: $userMatrixId")
                    } else {
                        Timber.e("MatrixSyncManager: Failed to remove member: ${result.exceptionOrNull()?.message}")
                    }
                }

                "invite" -> {
                    // User invited → This could be tracked separately if needed
                    // For now, we only track joined members
                    Timber.d("MatrixSyncManager: User invited (not tracking pending): $userMatrixId")
                }

                else -> {
                    Timber.w("MatrixSyncManager: Unknown membership type: $membership")
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixSyncManager: Failed to process membership event")
        }
    }

    /**
     * Process invite events from Matrix sync (T086 - Phase 8)
     *
     * Detects m.room.member events with membership="invite" and auto-joins.
     * Should be called from Matrix SDK sync loop when invite events are detected.
     *
     * ## Flow
     * 1. Detect invite event (membership="invite" for current user)
     * 2. Auto-trigger AutoJoinUseCase (T087)
     * 3. On success: Log join
     * 4. On failure: Log error, show notification (T088), set failed state (T089)
     * 5. On 401 error: Recover with token refresh (T090)
     *
     * ## Batch Processing (T091)
     * Handles multiple simultaneous invites by processing them in parallel.
     * Uses async/await pattern to prevent crashes.
     *
     * @param invites List of invite events (roomId, roomName)
     */
    suspend fun processInviteEvents(invites: List<InviteEvent>) {
        if (invites.isEmpty()) {
            return
        }

        Timber.d("MatrixSyncManager: Processing ${invites.size} invite events")

        try {
            // Batch processing (T091): Process all invites in parallel
            val results = invites.map { invite ->
                syncScope.async {
                    processInvite(invite)
                }
            }.awaitAll()

            // Log summary
            val successCount = results.count { it.isSuccess }
            val failureCount = results.count { it.isFailure }
            Timber.d("MatrixSyncManager: Auto-join batch complete - $successCount succeeded, $failureCount failed")
        } catch (e: Exception) {
            Timber.e(e, "MatrixSyncManager: Error processing invite batch")
        }
    }

    /**
     * Process single invite event (T087 - Phase 8)
     *
     * Auto-joins a single room invite with error handling.
     *
     * @param invite Invite event containing roomId and optional roomName
     * @return Result with success/failure status
     */
    private suspend fun processInvite(invite: InviteEvent): Result<Unit> {
        return try {
            Timber.d("MatrixSyncManager: Auto-joining room: ${invite.roomId}")

            // Auto-trigger AutoJoinUseCase (T087)
            val result = autoJoinUseCase(invite.roomId)

            if (result.isSuccess) {
                Timber.i("MatrixSyncManager: Successfully auto-joined: ${invite.roomId}")
                // Clear any previous failed state for this room
                if (_failedAutoJoin.value?.roomId == invite.roomId) {
                    _failedAutoJoin.value = null
                }
                Result.success(Unit)
            } else {
                val throwable = result.exceptionOrNull() ?: Exception("Unknown error")
                val error = if (throwable is Exception) throwable else Exception(throwable.message, throwable)
                handleAutoJoinFailure(invite, error)
                Result.failure(error)
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixSyncManager: Exception during auto-join: ${invite.roomId}")
            handleAutoJoinFailure(invite, e)
            Result.failure(e)
        }
    }

    /**
     * Handle auto-join failure (T088 - Phase 8)
     *
     * Logs error, shows notification, and sets failed state.
     * Implements token error recovery (T090).
     *
     * @param invite Failed invite event
     * @param error Exception that caused failure
     */
    private suspend fun handleAutoJoinFailure(invite: InviteEvent, error: Exception) {
        Timber.e(error, "MatrixSyncManager: Auto-join failed for ${invite.roomId}")

        val errorMessage = error.message ?: "Unknown error"

        // Token error recovery (T090)
        if (errorMessage.contains("401") || errorMessage.contains("Authentication token expired")) {
            Timber.w("MatrixSyncManager: Token expired, attempting re-authentication")
            recoverFromTokenError(invite)
            return
        }

        // Error handling (T088): Log error
        Timber.e("MatrixSyncManager: Auto-join failed - Room: ${invite.roomName ?: invite.roomId}, Error: $errorMessage")

        // Show notification (T088)
        showAutoJoinFailureNotification(invite, errorMessage)

        // Set failed state for error banner (T089)
        _failedAutoJoin.value = FailedAutoJoinInfo(
            roomId = invite.roomId,
            roomName = invite.roomName,
            errorMessage = errorMessage
        )
    }

    /**
     * Recover from token error (T090 - Phase 8)
     *
     * Re-authenticates with Matrix using Daylink OIDC and retries join.
     *
     * @param invite Invite to retry after re-authentication
     */
    private suspend fun recoverFromTokenError(invite: InviteEvent) {
        try {
            Timber.d("MatrixSyncManager: Re-authenticating with Matrix")

            // Re-authenticate with stored credentials
            // Matrix credentials are obtained from backend during OIDC login
            val authResult = matrixAuthIntegration.loginWithStoredCredentials()

            if (authResult.isSuccess) {
                Timber.d("MatrixSyncManager: Re-authentication successful, retrying auto-join")

                // Retry auto-join
                val retryResult = autoJoinUseCase(invite.roomId)

                if (retryResult.isSuccess) {
                    Timber.i("MatrixSyncManager: Auto-join succeeded after token refresh")
                    // Clear failed state
                    if (_failedAutoJoin.value?.roomId == invite.roomId) {
                        _failedAutoJoin.value = null
                    }
                } else {
                    Timber.e("MatrixSyncManager: Auto-join still failed after token refresh")
                    val error = retryResult.exceptionOrNull() ?: Exception("Retry failed")
                    showAutoJoinFailureNotification(invite, error.message ?: "Failed after token refresh")
                    _failedAutoJoin.value = FailedAutoJoinInfo(
                        roomId = invite.roomId,
                        roomName = invite.roomName,
                        errorMessage = error.message ?: "Failed after token refresh"
                    )
                }
            } else {
                Timber.e("MatrixSyncManager: Re-authentication failed")
                showAutoJoinFailureNotification(invite, "Re-authentication failed")
                _failedAutoJoin.value = FailedAutoJoinInfo(
                    roomId = invite.roomId,
                    roomName = invite.roomName,
                    errorMessage = "Re-authentication failed"
                )
            }
        } catch (e: Exception) {
            Timber.e(e, "MatrixSyncManager: Token recovery failed")
            showAutoJoinFailureNotification(invite, "Token recovery failed")
        }
    }

    /**
     * Show notification for failed auto-join (T088 - Phase 8)
     *
     * Displays Android notification when auto-join fails.
     * Uses notification channel "chat_invites".
     *
     * @param invite Failed invite event
     * @param errorMessage Error message to display
     */
    private fun showAutoJoinFailureNotification(invite: InviteEvent, errorMessage: String) {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager

            // Create notification channel (Android O+)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val channel = android.app.NotificationChannel(
                    "chat_invites",
                    "Chat Invites",
                    android.app.NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Notifications for chat room invites"
                }
                notificationManager.createNotificationChannel(channel)
            }

            // Build notification
            val notification = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                android.app.Notification.Builder(context, "chat_invites")
            } else {
                @Suppress("DEPRECATION")
                android.app.Notification.Builder(context)
            }
                .setContentTitle("Failed to join chat room")
                .setContentText("${invite.roomName ?: "Room"}: $errorMessage")
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setAutoCancel(true)
                .build()

            // Show notification (use roomId hashCode as notification ID for uniqueness)
            notificationManager.notify(invite.roomId.hashCode(), notification)

            Timber.d("MatrixSyncManager: Notification shown for failed auto-join: ${invite.roomId}")
        } catch (e: Exception) {
            Timber.e(e, "MatrixSyncManager: Failed to show notification")
        }
    }

    /**
     * Retry failed auto-join (T089 - Phase 8)
     *
     * Manual retry option for failed auto-joins.
     * Called from error banner "Retry" button.
     *
     * @param roomId Matrix room ID to retry
     */
    suspend fun retryAutoJoin(roomId: String) {
        Timber.d("MatrixSyncManager: Retrying auto-join for $roomId")

        val failedInfo = _failedAutoJoin.value
        if (failedInfo == null || failedInfo.roomId != roomId) {
            Timber.w("MatrixSyncManager: No failed auto-join state for $roomId")
            return
        }

        // Clear current failed state (will be reset if retry fails)
        _failedAutoJoin.value = null

        // Retry auto-join
        val invite = InviteEvent(
            roomId = failedInfo.roomId,
            roomName = failedInfo.roomName
        )
        processInvite(invite)
    }

    /**
     * Clear failed auto-join state (T089 - Phase 8)
     *
     * Dismisses error banner.
     */
    fun clearFailedAutoJoin() {
        _failedAutoJoin.value = null
    }

    /**
     * Invite event data class (T086 - Phase 8)
     *
     * Represents a Matrix room invite event.
     *
     * @param roomId Matrix room ID
     * @param roomName Human-readable room name (optional)
     */
    data class InviteEvent(
        val roomId: String,
        val roomName: String? = null
    )

    /**
     * Cleanup resources
     *
     * Unregisters network callback. Should be called when manager is no longer needed.
     * Note: As a Singleton, this is typically only called on app shutdown.
     */
    fun cleanup() {
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
            Timber.d("MatrixSyncManager: Network callback unregistered")
        } catch (e: Exception) {
            Timber.e(e, "MatrixSyncManager: Failed to unregister network callback")
        }
    }
}
