// ui/viewmodels/NotificationDetailViewModel.kt
package com.daylink.app.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.local.dao.ForwardingStatusDao
import com.daylink.app.data.repository.NotificationRepository
import com.daylink.app.domain.models.ForwardingChannel
import com.daylink.app.domain.models.ForwardingStatus
import com.daylink.app.domain.models.Notification
import com.daylink.app.domain.usecases.ForwardNotificationUseCase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * ViewModel for notification detail screen
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 3 - User Story 1: View and Search Notification History (T037)
 * **Phase**: 6 - User Story 4: Forwarding status display (T085, T086)
 *
 * Manages notification detail state with:
 * - Single notification loading
 * - Automatic lastAccessedAt update (T044)
 * - Forwarding status display (T085)
 * - Manual retry for failed forwarding (T086)
 * - Error handling
 *
 * **Side Effects**:
 * - Updates lastAccessedAt timestamp when notification is loaded (for LRU cleanup)
 */
@HiltViewModel
class NotificationDetailViewModel @Inject constructor(
    private val repository: NotificationRepository,
    private val forwardingStatusDao: ForwardingStatusDao,
    private val forwardNotificationUseCase: ForwardNotificationUseCase
) : ViewModel() {

    // State flows
    private val _notification = MutableStateFlow<Notification?>(null)
    val notification: StateFlow<Notification?> = _notification.asStateFlow()

    private val _forwardingStatuses = MutableStateFlow<List<ForwardingStatus>>(emptyList())
    val forwardingStatuses: StateFlow<List<ForwardingStatus>> = _forwardingStatuses.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isRetrying = MutableStateFlow(false)
    val isRetrying: StateFlow<Boolean> = _isRetrying.asStateFlow()

    private val _isRetryingAI = MutableStateFlow(false)
    val isRetryingAI: StateFlow<Boolean> = _isRetryingAI.asStateFlow()

    private val _isResending = MutableStateFlow(false)
    val isResending: StateFlow<Boolean> = _isResending.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    /**
     * Load notification by ID
     *
     * Automatically updates lastAccessedAt timestamp.
     *
     * @param id Notification UUID
     * @param workspaceId Workspace UUID (for decryption key)
     */
    fun loadNotification(id: String, workspaceId: String) {
        Timber.d("Loading notification detail (id=$id, workspace=$workspaceId)")

        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null

            try {
                // Get notification (this also updates lastAccessedAt internally)
                val notification = repository.getNotificationById(id, workspaceId)

                if (notification == null) {
                    Timber.w("Notification not found: $id")
                    _errorMessage.value = "Notification not found"
                } else {
                    _notification.value = notification
                    Timber.d("Notification loaded successfully: $id")

                    // Update lastAccessedAt explicitly (T044)
                    updateLastAccessedAt(id)

                    // Load forwarding statuses (T085)
                    loadForwardingStatuses(id)
                }

            } catch (e: Exception) {
                Timber.e(e, "Failed to load notification: $id")
                _errorMessage.value = e.message ?: "Failed to load notification"
                FirebaseCrashlytics.getInstance().recordException(e)

            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Update lastAccessedAt timestamp
     *
     * Called when user views notification detail (T044).
     * Used for LRU cleanup logic.
     *
     * @param id Notification UUID
     */
    fun updateLastAccessedAt(id: String) {
        viewModelScope.launch {
            try {
                repository.updateLastAccessedAt(id)
                Timber.d("Updated lastAccessedAt for notification: $id")

            } catch (e: Exception) {
                Timber.e(e, "Failed to update lastAccessedAt: $id")
                // Non-critical error, don't show to user
                FirebaseCrashlytics.getInstance().recordException(e)
            }
        }
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _errorMessage.value = null
    }

    /**
     * Reload current notification
     */
    fun reload() {
        val currentNotification = _notification.value
        if (currentNotification != null) {
            loadNotification(currentNotification.id, currentNotification.workspaceId)
        } else {
            Timber.w("Cannot reload: No notification loaded")
        }
    }

    // ============================================================
    // Forwarding Status Methods (Phase 6 - T085, T086)
    // ============================================================

    /**
     * Load forwarding statuses for notification (T085)
     *
     * Fetches all forwarding status records from database.
     *
     * @param notificationId Notification UUID
     */
    private fun loadForwardingStatuses(notificationId: String) {
        viewModelScope.launch {
            try {
                val entities = forwardingStatusDao.getByNotificationId(notificationId)

                // Convert entities to domain models
                val statuses = entities.map { entity ->
                    ForwardingStatus(
                        id = entity.id,
                        notificationId = entity.notificationId,
                        channel = ForwardingChannel.valueOf(entity.channel),
                        status = com.daylink.app.domain.models.DeliveryStatus.valueOf(entity.status),
                        errorReason = entity.errorReason,
                        attemptCount = entity.attemptCount,
                        attemptedAt = entity.attemptedAt,
                        succeededAt = entity.succeededAt,
                        nextRetryAt = entity.nextRetryAt
                    )
                }

                _forwardingStatuses.value = statuses
                Timber.d("Loaded ${statuses.size} forwarding statuses for notification $notificationId")
            } catch (e: Exception) {
                Timber.e(e, "Failed to load forwarding statuses for notification $notificationId")
                _forwardingStatuses.value = emptyList()
                FirebaseCrashlytics.getInstance().recordException(e)
            }
        }
    }

    /**
     * Retry forwarding for specific channel (T086)
     *
     * Manually retries failed forwarding attempt.
     *
     * @param channel Forwarding channel to retry
     */
    fun retryForwarding(channel: ForwardingChannel) {
        val currentNotification = _notification.value
        if (currentNotification == null) {
            Timber.w("Cannot retry forwarding: No notification loaded")
            _errorMessage.value = "No notification loaded"
            return
        }

        viewModelScope.launch {
            _isRetrying.value = true
            _errorMessage.value = null

            try {
                Timber.i("Retrying forwarding for channel ${channel.name}")

                // Call use case to retry
                val result = forwardNotificationUseCase.retryChannel(currentNotification.id, channel)

                if (result.isSuccess) {
                    Timber.i("Forwarding retry initiated successfully for channel ${channel.name}")

                    // Reload forwarding statuses to reflect updated state
                    loadForwardingStatuses(currentNotification.id)
                } else {
                    val error = result.exceptionOrNull()?.message ?: "Unknown error"
                    Timber.e("Failed to retry forwarding: $error")
                    _errorMessage.value = "Retry failed: $error"
                }
            } catch (e: Exception) {
                Timber.e(e, "Exception while retrying forwarding")
                _errorMessage.value = "Retry failed: ${e.message}"
                FirebaseCrashlytics.getInstance().recordException(e)
            } finally {
                _isRetrying.value = false
            }
        }
    }

    /**
     * Retry AI processing for notification (T099)
     *
     * Manually retries failed AI processing attempt (TIMEOUT or ERROR status).
     */
    fun retryAIProcessing() {
        val currentNotification = _notification.value
        if (currentNotification == null) {
            Timber.w("Cannot retry AI processing: No notification loaded")
            _errorMessage.value = "No notification loaded"
            return
        }

        if (!currentNotification.aiProcessingStatus.canRetry()) {
            Timber.w("Cannot retry AI processing: Status is ${currentNotification.aiProcessingStatus}")
            _errorMessage.value = "AI processing cannot be retried in current status"
            return
        }

        viewModelScope.launch {
            _isRetryingAI.value = true
            _errorMessage.value = null

            try {
                Timber.i("Retrying AI processing for notification ${currentNotification.id}")

                // Call repository to retry AI processing
                val result = repository.retryAIProcessing(currentNotification.id, currentNotification.workspaceId)

                if (result.isSuccess) {
                    Timber.i("AI processing retry initiated successfully")

                    // Reload notification to reflect updated state
                    loadNotification(currentNotification.id, currentNotification.workspaceId)
                } else {
                    val error = result.exceptionOrNull()?.message ?: "Unknown error"
                    Timber.e("Failed to retry AI processing: $error")
                    _errorMessage.value = "Retry failed: $error"
                }
            } catch (e: Exception) {
                Timber.e(e, "Exception while retrying AI processing")
                _errorMessage.value = "Retry failed: ${e.message}"
                FirebaseCrashlytics.getInstance().recordException(e)
            } finally {
                _isRetryingAI.value = false
            }
        }
    }

    /**
     * Resend notification (for debugging purposes)
     *
     * Creates a new notification with the same content as the current notification.
     * Used for debugging and testing the notification processing pipeline.
     *
     * **IMPORTANT**: After successful resend, triggers a full sync to fetch the new
     * notification from backend and update the local database. This ensures the
     * notification list is refreshed with the resent notification.
     */
    fun resendNotification() {
        val currentNotification = _notification.value
        if (currentNotification == null) {
            Timber.w("Cannot resend notification: No notification loaded")
            _errorMessage.value = "No notification loaded"
            return
        }

        viewModelScope.launch {
            _isResending.value = true
            _errorMessage.value = null

            try {
                Timber.i("Resending notification ${currentNotification.id}")

                // Call repository to resend notification
                val result = repository.resendNotification(currentNotification.workspaceId, currentNotification.id)

                if (result.isSuccess) {
                    val newNotification = result.getOrNull()
                    Timber.i("Notification resent successfully: ${newNotification?.id}")
                    _errorMessage.value = "Notification resent successfully!"

                    // CRITICAL FIX: Trigger sync to fetch the resent notification from backend
                    // The resent notification is created on the backend, so we need to sync
                    // to pull it into the local database. Without this, the notification list
                    // will not show the resent notification until the next manual refresh.
                    Timber.d("Triggering sync after resend to fetch new notification from backend")
                    try {
                        repository.syncNotificationsFromBackend(
                            workspaceId = currentNotification.workspaceId,
                            showFiltered = true  // Include filtered notifications to ensure we get everything
                        )
                        Timber.i("Sync completed after resend - notification list should now be updated")
                    } catch (syncError: Exception) {
                        Timber.e(syncError, "Sync failed after resend (non-fatal, notification was created)")
                        // Don't override success message - resend itself succeeded
                    }
                } else {
                    val error = result.exceptionOrNull()?.message ?: "Unknown error"
                    Timber.e("Failed to resend notification: $error")
                    _errorMessage.value = "Resend failed: $error"
                }
            } catch (e: Exception) {
                Timber.e(e, "Exception while resending notification")
                _errorMessage.value = "Resend failed: ${e.message}"
                FirebaseCrashlytics.getInstance().recordException(e)
            } finally {
                _isResending.value = false
            }
        }
    }
}
