package com.daylink.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.daylink.app.data.local.entities.NoteEntity
import com.daylink.app.data.local.enums.SyncStatus
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for notes.
 *
 * Flow queries: Reactive, emit on database changes
 * Suspend functions: One-time operations
 *
 * All queries are workspace-scoped for multi-tenant isolation.
 */
@Dao
interface NoteDao {

    /**
     * Get all notes in a space (reactive).
     * Sorted: pinned first, then by updated_at DESC
     */
    @Query("""
        SELECT * FROM notes
        WHERE workspace_id = :workspaceId AND space_id = :spaceId
        ORDER BY is_pinned DESC, updated_at DESC
    """)
    fun getBySpace(workspaceId: String, spaceId: String): Flow<List<NoteEntity>>

    /**
     * Get notes filtered by search, pinned status, and sort option.
     * Filtering by colors and tags is done in repository layer.
     */
    @Query("""
        SELECT * FROM notes
        WHERE workspace_id = :workspaceId
        AND space_id = :spaceId
        AND (:search IS NULL OR title LIKE '%' || :search || '%' OR content LIKE '%' || :search || '%')
        AND (:pinnedOnly = 0 OR is_pinned = 1)
        ORDER BY
            CASE WHEN :sortBy = 'updated' THEN updated_at END DESC,
            CASE WHEN :sortBy = 'created' THEN created_at END DESC,
            CASE WHEN :sortBy = 'title' THEN title END ASC
    """)
    fun getBySpaceFiltered(
        workspaceId: String,
        spaceId: String,
        search: String?,
        pinnedOnly: Boolean,
        sortBy: String
    ): Flow<List<NoteEntity>>

    /**
     * Get a single note by ID (reactive)
     */
    @Query("SELECT * FROM notes WHERE workspace_id = :workspaceId AND id = :noteId")
    fun getById(workspaceId: String, noteId: String): Flow<NoteEntity?>

    /**
     * Get a single note by ID (one-time)
     */
    @Query("SELECT * FROM notes WHERE workspace_id = :workspaceId AND id = :noteId")
    suspend fun getByIdOnce(workspaceId: String, noteId: String): NoteEntity?

    /**
     * Get all notes in a space (one-time, for sync)
     */
    @Query("SELECT * FROM notes WHERE workspace_id = :workspaceId AND space_id = :spaceId")
    suspend fun getBySpaceOnce(workspaceId: String, spaceId: String): List<NoteEntity>

    /**
     * Insert a note (replaces on conflict)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: NoteEntity): Long

    /**
     * Insert multiple notes (for sync)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(notes: List<NoteEntity>)

    /**
     * Update a note
     */
    @Update
    suspend fun update(note: NoteEntity)

    /**
     * Update sync status only
     */
    @Query("UPDATE notes SET sync_status = :status WHERE id = :noteId")
    suspend fun updateSyncStatus(noteId: String, status: SyncStatus)

    /**
     * Delete a note by ID
     */
    @Query("DELETE FROM notes WHERE workspace_id = :workspaceId AND id = :noteId")
    suspend fun deleteById(workspaceId: String, noteId: String)

    /**
     * Delete all notes in a space (for workspace cleanup)
     */
    @Query("DELETE FROM notes WHERE workspace_id = :workspaceId AND space_id = :spaceId")
    suspend fun deleteAllBySpace(workspaceId: String, spaceId: String)

    /**
     * Get all notes with pending sync operations
     */
    @Query("""
        SELECT * FROM notes
        WHERE workspace_id = :workspaceId
        AND sync_status != 'SYNCED'
    """)
    suspend fun getPendingSyncItems(workspaceId: String): List<NoteEntity>

    /**
     * Search notes by title or content (for autocomplete)
     */
    @Query("""
        SELECT * FROM notes
        WHERE workspace_id = :workspaceId
        AND space_id = :spaceId
        AND (title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%')
        ORDER BY updated_at DESC
    """)
    fun search(workspaceId: String, spaceId: String, query: String): Flow<List<NoteEntity>>

    /**
     * Get all unique tags JSON strings in a space.
     * Tags are stored as JSON array strings, need to be parsed and deduplicated.
     */
    @Query("""
        SELECT DISTINCT tags FROM notes
        WHERE workspace_id = :workspaceId AND space_id = :spaceId
    """)
    fun getAllTagsRaw(workspaceId: String, spaceId: String): Flow<List<String>>

    /**
     * Count notes in a space
     */
    @Query("SELECT COUNT(*) FROM notes WHERE workspace_id = :workspaceId AND space_id = :spaceId")
    suspend fun countBySpace(workspaceId: String, spaceId: String): Int
}
