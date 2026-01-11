package com.daylink.app.repository

import android.content.Context
import android.util.Log
import com.daylink.app.network.RetrofitClient
import com.daylink.app.network.SpaceApiService
import com.daylink.app.network.models.SpaceDto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for space operations.
 * Coordinates between SpaceApiService and local state.
 */
@Singleton
class SpaceRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {

    companion object {
        private const val TAG = "SpaceRepository"
    }

    private val spaceApiService: SpaceApiService by lazy {
        RetrofitClient.getSpaceApiService(context)
    }

    /**
     * Get all spaces for a workspace from backend.
     */
    suspend fun getSpaces(workspaceId: String): Result<List<SpaceDto>> =
        withContext(Dispatchers.IO) {
            try {
                Log.d(TAG, "Fetching spaces for workspace: $workspaceId")
                val response = spaceApiService.getSpaces(workspaceId)

                if (response.isSuccessful) {
                    val spaces = response.body() ?: emptyList()
                    Log.d(TAG, "Fetched ${spaces.size} spaces")
                    Result.success(spaces)
                } else {
                    val errorBody = response.errorBody()?.string()
                    Log.e(TAG, "Failed to fetch spaces: ${response.code()} - $errorBody")
                    Result.failure(Exception("Failed to fetch spaces: ${response.code()}"))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Network error fetching spaces", e)
                Result.failure(e)
            }
        }

    /**
     * Get selected space for current workspace.
     */
    suspend fun getSelectedSpace(workspaceId: String): Result<SpaceDto> =
        withContext(Dispatchers.IO) {
            try {
                Log.d(TAG, "Fetching selected space for workspace: $workspaceId")
                val response = spaceApiService.getSelectedSpace(workspaceId)

                if (response.isSuccessful) {
                    val space = response.body()
                    if (space != null) {
                        Log.d(TAG, "Selected space: ${space.name}")
                        Result.success(space)
                    } else {
                        Result.failure(Exception("No space data returned"))
                    }
                } else {
                    when (response.code()) {
                        404 -> Result.failure(Exception("No spaces found in workspace"))
                        else -> Result.failure(Exception("Failed to fetch selected space: ${response.code()}"))
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Network error fetching selected space", e)
                Result.failure(e)
            }
        }

    /**
     * Select a space on the backend.
     */
    suspend fun selectSpace(spaceId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                Log.d(TAG, "Selecting space: $spaceId")
                val response = spaceApiService.selectSpace(spaceId)

                if (response.isSuccessful) {
                    Log.d(TAG, "Space selected successfully")
                    Result.success(Unit)
                } else {
                    val errorBody = response.errorBody()?.string()
                    Log.e(TAG, "Failed to select space: ${response.code()} - $errorBody")
                    Result.failure(Exception("Failed to select space: ${response.code()}"))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Network error selecting space", e)
                Result.failure(e)
            }
        }
}
