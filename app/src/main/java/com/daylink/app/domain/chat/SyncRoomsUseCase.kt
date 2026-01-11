// domain/chat/SyncRoomsUseCase.kt
package com.daylink.app.domain.chat

import com.daylink.app.data.chat.repository.MatrixRepository
import timber.log.Timber
import javax.inject.Inject

/**
 * Use case for syncing chat rooms from Matrix to local database
 *
 * Triggers Matrix sync and updates local Room DB with latest room data.
 *
 * ## Feature 096: Android Chat Frontend
 * Real-time messaging with offline-first architecture.
 *
 * ## Responsibilities
 * - Start Matrix sync process
 * - Coordinate MatrixRepository sync operations
 * - Handle sync errors and retries
 *
 * ## Usage
 * ```kotlin
 * syncRoomsUseCase().collect { result ->
 *     when (result) {
 *         is SyncResult.Success -> // Handle success
 *         is SyncResult.Error -> // Handle error
 *     }
 * }
 * ```
 *
 * @see MatrixRepository
 */
class SyncRoomsUseCase @Inject constructor(
    private val matrixRepository: MatrixRepository
) {
    /**
     * Execute Matrix sync
     *
     * Starts Matrix sync and returns Flow of sync results.
     * Sync runs continuously until cancelled or error occurs.
     *
     * ## Implementation
     * - Delegates to MatrixRepository.startSync()
     * - Returns Flow that emits sync state changes
     * - Errors are propagated as SyncResult.Error
     *
     * @return Flow of sync results
     */
    operator fun invoke() = matrixRepository.startSync().also {
        Timber.d("SyncRoomsUseCase: Starting Matrix sync")
    }

    /**
     * Sync a specific room
     *
     * Fetches room metadata and recent messages from Matrix.
     *
     * @param matrixRoomId Matrix room ID (e.g., "!abc123:daylink.local")
     * @return Result with success/failure
     */
    suspend fun syncRoom(matrixRoomId: String): Result<Unit> {
        Timber.d("SyncRoomsUseCase: Syncing room $matrixRoomId")
        return matrixRepository.syncRoom(matrixRoomId)
    }

    /**
     * Stop Matrix sync
     *
     * Stops the active sync process.
     *
     * @return Result with success/failure
     */
    suspend fun stopSync(): Result<Unit> {
        Timber.d("SyncRoomsUseCase: Stopping Matrix sync")
        return matrixRepository.stopSync()
    }
}
