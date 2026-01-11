// domain/chat/usecase/FetchRoomsUseCase.kt
package com.daylink.app.domain.chat.usecase

import com.daylink.app.data.chat.entity.ChatRoomEntity
import com.daylink.app.data.chat.repository.ChatRoomRepository
import com.daylink.app.network.ChatApiService
import timber.log.Timber
import javax.inject.Inject

/**
 * Use case for fetching chat rooms from backend API
 *
 * Fetches rooms from the Daylink backend API and syncs them to local database.
 * This ensures rooms are populated after authentication even if Matrix sync
 * hasn't completed yet.
 *
 * ## Feature 096: Android Chat Frontend - Phase 3
 * Room list fetching and local database synchronization.
 *
 * ## Flow
 * 1. Call backend API GET /api/v1/applications/chat/rooms
 * 2. Map RoomInfo responses to ChatRoomEntity
 * 3. Insert/update rooms in local database
 * 4. Return success/failure result
 *
 * ## Backend API
 * - Endpoint: GET /api/v1/applications/chat/rooms
 * - Headers: X-Workspace-Id
 * - Response: List<RoomInfo> with Matrix room IDs and metadata
 *
 * ## Use Cases
 * - Initial room list load after authentication
 * - Manual refresh when user pulls to refresh
 * - Sync after room creation to ensure room appears in list
 *
 * @see ChatRoomRepository
 * @see ChatApiService
 */
class FetchRoomsUseCase @Inject constructor(
    private val chatApiService: ChatApiService,
    private val chatRoomRepository: ChatRoomRepository
) {

    /**
     * Fetch rooms from backend and sync to local database
     *
     * @param workspaceId Workspace UUID
     * @param spaceId Optional space UUID to filter by
     * @return Result with success/failure
     */
    suspend operator fun invoke(
        workspaceId: String,
        spaceId: String? = null
    ): Result<Unit> {
        return try {
            Timber.d("FetchRoomsUseCase: Fetching rooms for workspace $workspaceId, spaceId=$spaceId")

            // Call backend API to get rooms
            val response = chatApiService.getRooms(
                workspaceId = workspaceId,
                spaceId = spaceId
            )

            if (!response.isSuccessful) {
                val errorBody = response.errorBody()?.string()
                Timber.e("FetchRoomsUseCase: Backend API failed: ${response.code()} - $errorBody")
                return Result.failure(Exception("Failed to fetch rooms: ${response.message()}"))
            }

            val roomInfoList = response.body()
            if (roomInfoList == null) {
                Timber.w("FetchRoomsUseCase: Empty response from server")
                return Result.failure(Exception("Empty response from server"))
            }

            Timber.d("FetchRoomsUseCase: Received ${roomInfoList.size} rooms from backend")

            // Log raw response for debugging
            if (roomInfoList.isNotEmpty()) {
                Timber.d("FetchRoomsUseCase: Sample room data: ${roomInfoList.first()}")
            }

            // Map RoomInfo to ChatRoomEntity and save to database
            val now = System.currentTimeMillis()
            roomInfoList.forEachIndexed { index, roomInfo ->
                try {
                    Timber.d("FetchRoomsUseCase: Processing room $index - id=${roomInfo.id}, room_id=${roomInfo.roomIdSnakeCase}, matrix_room_id=${roomInfo.matrixRoomIdLegacy}, name=${roomInfo.name}")
                    val roomEntity = ChatRoomEntity(
                        id = roomInfo.getOrGenerateId(), // UUID from backend or generated from Matrix room ID
                        matrixRoomId = roomInfo.matrixRoomId, // Matrix room ID (e.g., "!abc:daylink.local")
                        workspaceId = workspaceId,
                        spaceId = roomInfo.spaceId,
                        name = roomInfo.name,
                        topic = roomInfo.topic,
                        roomType = if (roomInfo.spaceId != null) "space" else "workspace",
                        memberCount = roomInfo.memberCount,
                        unreadCount = 0, // Will be updated by sync
                        lastActivity = now,
                        lastMessagePreview = null,
                        createdAt = now,
                        updatedAt = now,
                        lastSyncedAt = now
                    )

                    chatRoomRepository.insertOrUpdateRoom(roomEntity)
                    Timber.d("FetchRoomsUseCase: Saved room ${roomEntity.name} (id=${roomEntity.id}, matrix=${roomEntity.matrixRoomId})")
                } catch (e: Exception) {
                    Timber.e(e, "FetchRoomsUseCase: Failed to process room $index - ${roomInfo.name}")
                    // Continue with next room instead of failing entire sync
                }
            }

            Timber.i("FetchRoomsUseCase: Successfully synced ${roomInfoList.size} rooms to database")
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "FetchRoomsUseCase: Failed to fetch rooms")
            Result.failure(e)
        }
    }
}
