package com.daylink.app.data.remote.api

import com.daylink.app.data.remote.models.CreateNoteRequest
import com.daylink.app.data.remote.models.NoteDto
import com.daylink.app.data.remote.models.NoteListResponse
import com.daylink.app.data.remote.models.UpdateNoteRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit API interface for Notes module.
 *
 * Base path: /api/v1/pluggable-modules/notes
 * All endpoints require JWT authentication (handled by AuthInterceptor)
 */
interface NotesApi {

    /**
     * List notes in a space with filtering and pagination
     */
    @GET("api/v1/pluggable-modules/notes/spaces/{spaceId}/notes")
    suspend fun listNotes(
        @Path("spaceId") spaceId: String,
        @Query("search") search: String? = null,
        @Query("tags") tags: List<String>? = null,
        @Query("colors") colors: List<String>? = null,
        @Query("pinned_only") pinnedOnly: Boolean = false,
        @Query("sort_by") sortBy: String = "updated",
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 50
    ): Response<NoteListResponse>

    /**
     * Get a single note by ID
     */
    @GET("api/v1/pluggable-modules/notes/spaces/{spaceId}/notes/{noteId}")
    suspend fun getNote(
        @Path("spaceId") spaceId: String,
        @Path("noteId") noteId: String
    ): Response<NoteDto>

    /**
     * Create a new note
     */
    @POST("api/v1/pluggable-modules/notes/spaces/{spaceId}/notes")
    suspend fun createNote(
        @Path("spaceId") spaceId: String,
        @Body request: CreateNoteRequest
    ): Response<NoteDto>

    /**
     * Update an existing note
     */
    @PUT("api/v1/pluggable-modules/notes/spaces/{spaceId}/notes/{noteId}")
    suspend fun updateNote(
        @Path("spaceId") spaceId: String,
        @Path("noteId") noteId: String,
        @Body request: UpdateNoteRequest
    ): Response<NoteDto>

    /**
     * Delete a note
     */
    @DELETE("api/v1/pluggable-modules/notes/spaces/{spaceId}/notes/{noteId}")
    suspend fun deleteNote(
        @Path("spaceId") spaceId: String,
        @Path("noteId") noteId: String
    ): Response<Unit>

    /**
     * Get all unique tags in a space
     */
    @GET("api/v1/pluggable-modules/notes/spaces/{spaceId}/tags")
    suspend fun getTags(
        @Path("spaceId") spaceId: String
    ): Response<List<String>>
}
