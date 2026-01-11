// data/local/dao/BlockDao.kt
package com.daylink.app.data.local.dao

import androidx.room.*
import com.daylink.app.data.local.entities.BlockEntity
import kotlinx.coroutines.flow.Flow

/**
 * BlockDao - Data Access Object for BlockEntity
 *
 * Provides queries for:
 * - Fetching blocks by page with sortOrder (LIMIT 200 for performance)
 * - Block reordering support
 * - CRUD operations
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Core DAO for block-based content editing.
 *
 * ## Performance
 * - Block loading: <100ms for 200 blocks
 * - Virtualized rendering: Only visible + buffer blocks loaded
 * - sortOrder index: Efficient ordered retrieval
 */
@Dao
interface BlockDao {

    /**
     * Get all blocks for a page, ordered by sortOrder
     * LIMIT 200 to prevent performance issues with extremely large pages
     * Uses LIMIT for performance - pages with >200 blocks should be split
     */
    @Query("SELECT * FROM blocks WHERE page_id = :pageId ORDER BY sort_order ASC LIMIT 200")
    fun getBlocksByPage(pageId: String): Flow<List<BlockEntity>>

    /**
     * Get blocks for a page with custom limit, ordered by sortOrder
     * Overload for ContentRepository LRU cache implementation
     */
    @Query("SELECT * FROM blocks WHERE page_id = :pageId ORDER BY sort_order ASC LIMIT :limit")
    fun getBlocksByPage(pageId: String, limit: Int): Flow<List<BlockEntity>>

    /**
     * Get a single block by ID (suspend for one-time fetch)
     */
    @Query("SELECT * FROM blocks WHERE id = :blockId")
    suspend fun getById(blockId: String): BlockEntity?

    /**
     * Get a single block by ID as Flow (reactive updates)
     */
    @Query("SELECT * FROM blocks WHERE id = :blockId")
    fun getByIdFlow(blockId: String): Flow<BlockEntity?>

    /**
     * Get maximum sort order for page (for inserting new blocks)
     * Returns null if no blocks exist
     */
    @Query("SELECT MAX(sort_order) FROM blocks WHERE page_id = :pageId")
    suspend fun getMaxSortOrder(pageId: String): Int?

    /**
     * Get blocks by type within a page
     * Useful for extracting headings for table of contents
     */
    @Query("SELECT * FROM blocks WHERE page_id = :pageId AND type = :type ORDER BY sort_order ASC")
    fun getBlocksByType(pageId: String, type: String): Flow<List<BlockEntity>>

    /**
     * Insert or replace block
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(block: BlockEntity)

    /**
     * Insert multiple blocks (for bulk operations)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(blocks: List<BlockEntity>)

    /**
     * Update existing block
     */
    @Update
    suspend fun update(block: BlockEntity)

    /**
     * Update multiple blocks (for reordering)
     */
    @Update
    suspend fun updateAll(blocks: List<BlockEntity>)

    /**
     * Delete block
     */
    @Delete
    suspend fun delete(block: BlockEntity)

    /**
     * Delete block by ID
     */
    @Query("DELETE FROM blocks WHERE id = :blockId")
    suspend fun deleteById(blockId: String)

    /**
     * Delete all blocks in a page (cascades automatically via foreign key)
     * This is explicit for manual cleanup if needed
     */
    @Query("DELETE FROM blocks WHERE page_id = :pageId")
    suspend fun deleteByPage(pageId: String)

    /**
     * Get count of blocks in page
     */
    @Query("SELECT COUNT(*) FROM blocks WHERE page_id = :pageId")
    suspend fun countByPage(pageId: String): Int

    /**
     * Reorder block within page
     * Updates sortOrder to move block to new position
     */
    @Query("UPDATE blocks SET sort_order = :newSortOrder WHERE id = :blockId")
    suspend fun updateSortOrder(blockId: String, newSortOrder: Int)

    /**
     * Get blocks in sort order range (for efficient reordering)
     */
    @Query("""
        SELECT * FROM blocks
        WHERE page_id = :pageId
            AND sort_order >= :startOrder
            AND sort_order <= :endOrder
        ORDER BY sort_order ASC
    """)
    suspend fun getBlocksInRange(pageId: String, startOrder: Int, endOrder: Int): List<BlockEntity>
}
