// domain/chat/usecase/AutoJoinUseCase.kt
package com.daylink.app.domain.chat.usecase

import com.daylink.app.data.chat.remote.MatrixClient
import timber.log.Timber
import javax.inject.Inject

/**
 * Use case for auto-joining Matrix rooms on invite
 *
 * Wraps MatrixClient.joinRoom() with error handling and logging for auto-join scenarios.
 * Called when user receives room invitation to automatically accept and join.
 *
 * ## Feature 096: Android Chat Frontend - Phase 8 (T085)
 * Auto-join on room invite with error recovery.
 *
 * ## Flow
 * 1. Validate roomId format
 * 2. Call Matrix SDK joinRoom()
 * 3. Log success/failure
 * 4. Return Result with success or error details
 *
 * ## Error Handling
 * - Matrix SDK errors: Wrapped in Result.failure
 * - Network errors: Wrapped with descriptive message
 * - 401 Unauthorized: Token expired (handled by caller)
 * - 403 Forbidden: User not invited or banned
 * - 404 Not Found: Room doesn't exist
 *
 * ## Usage
 * ```kotlin
 * val result = autoJoinUseCase(roomId)
 * if (result.isSuccess) {
 *     Timber.d("Auto-joined room: $roomId")
 * } else {
 *     // Show notification or error banner
 * }
 * ```
 *
 * @see MatrixClient
 * @see MatrixSyncManager (caller - T087)
 */
class AutoJoinUseCase @Inject constructor(
    private val matrixClient: MatrixClient
) {

    /**
     * Auto-join a Matrix room
     *
     * Attempts to join the specified room. Called automatically when
     * user receives a room invitation (membership="invite").
     *
     * @param roomId Matrix room ID (e.g., "!abc123:matrix.daylink.ai")
     * @return Result with Unit on success, Exception on failure
     */
    suspend operator fun invoke(roomId: String): Result<Unit> {
        return try {
            Timber.d("AutoJoinUseCase: Attempting to join room: $roomId")

            // Validate roomId format (Matrix room IDs start with '!')
            require(roomId.startsWith("!")) { "Invalid Matrix room ID format: $roomId" }

            // Call Matrix SDK joinRoom
            val result = matrixClient.joinRoom(roomId)

            if (result.isSuccess) {
                Timber.i("AutoJoinUseCase: Successfully joined room: $roomId")
                Result.success(Unit)
            } else {
                val error = result.exceptionOrNull() ?: Exception("Unknown error")
                Timber.e(error, "AutoJoinUseCase: Failed to join room: $roomId")

                // Provide descriptive error messages based on exception type
                val errorMessage = when {
                    error.message?.contains("401") == true -> "Authentication token expired"
                    error.message?.contains("403") == true -> "Not invited or banned from room"
                    error.message?.contains("404") == true -> "Room not found"
                    error.message?.contains("network") == true -> "Network connection error"
                    else -> error.message ?: "Failed to join room"
                }

                Result.failure(Exception(errorMessage, error))
            }
        } catch (e: IllegalArgumentException) {
            Timber.e(e, "AutoJoinUseCase: Invalid roomId: $roomId")
            Result.failure(e)
        } catch (e: Exception) {
            Timber.e(e, "AutoJoinUseCase: Unexpected error joining room: $roomId")
            Result.failure(e)
        }
    }
}
