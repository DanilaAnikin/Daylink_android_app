package com.daylink.app.domain.repository

import com.daylink.app.data.local.enums.NoteColor
import com.daylink.app.domain.models.Note
import com.daylink.app.domain.models.NoteFilterOptions
import com.daylink.app.domain.models.NoteSortOption
import com.daylink.app.util.ApiResult
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for notes data access operations.
 *
 * **Offline-First Pattern**:
 * - Query operations: Read from Room database (always available offline)
 * - Mutation operations: Attempt API call first, queue to outbox on failure
 * - Sync operations: Pull server data and update Room cache
 *
 * **Thread Safety**: All suspend functions are safe to call from any coroutine context.
 * Flow emissions occur on the database query dispatcher.
 */
interface NotesRepository {

    // =========================================================================
    // Reactive queries (UI observes these)
    // =========================================================================

    /**
     * Get all notes in a space (reactive).
     * Sorted: pinned first, then by updated_at DESC.
     */
    fun getNotes(workspaceId: String, spaceId: String): Flow<List<Note>>

    /**
     * Get notes with filtering and sorting (reactive).
     */
    fun getNotesFiltered(
        workspaceId: String,
        spaceId: String,
        options: NoteFilterOptions
    ): Flow<List<Note>>

    /**
     * Get a single note by ID (reactive).
     */
    fun getNoteById(workspaceId: String, noteId: String): Flow<Note?>

    /**
     * Get all unique tags in a space (for autocomplete).
     */
    fun getTags(workspaceId: String, spaceId: String): Flow<List<String>>

    // =========================================================================
    // Mutations (offline-first)
    // =========================================================================

    /**
     * Create a new note.
     *
     * Online: POST to API, save to Room on success
     * Offline: Generate client-side UUID, save to Room, queue to outbox
     */
    suspend fun createNote(
        workspaceId: String,
        spaceId: String,
        title: String,
        content: String,
        color: NoteColor,
        tags: List<String>,
        isPinned: Boolean
    ): ApiResult<Note>

    /**
     * Update an existing note.
     *
     * Online: PUT to API, update Room on success
     * Offline: Update Room, queue to outbox
     */
    suspend fun updateNote(
        workspaceId: String,
        noteId: String,
        title: String? = null,
        content: String? = null,
        color: NoteColor? = null,
        tags: List<String>? = null,
        isPinned: Boolean? = null
    ): ApiResult<Note>

    /**
     * Delete a note.
     *
     * Online: DELETE from API, remove from Room on success
     * Offline: Mark as deleted in Room, queue to outbox
     */
    suspend fun deleteNote(workspaceId: String, noteId: String): ApiResult<Unit>

    /**
     * Toggle pin status of a note.
     */
    suspend fun togglePin(workspaceId: String, noteId: String): ApiResult<Note>

    // =========================================================================
    // Sync operations
    // =========================================================================

    /**
     * Sync notes from server.
     *
     * Fetches all notes from server and updates Room cache.
     * Preserves locally pending operations (not yet synced).
     */
    suspend fun syncNotes(workspaceId: String, spaceId: String): ApiResult<Unit>

    /**
     * Process pending outbox operations for notes.
     *
     * @return Number of successfully processed operations
     */
    suspend fun processPendingOperations(workspaceId: String): ApiResult<Int>
}
