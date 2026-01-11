package com.daylink.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.local.entities.BlockEntity
import com.daylink.app.data.local.entities.PageEntity
import com.daylink.app.data.local.enums.BlockType
import com.daylink.app.repository.ContentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/**
 * PageContentViewModel - ViewModel for page content editing
 *
 * Features:
 * - Block loading and management
 * - Auto-save with 2s debounce
 * - Block reordering (drag-drop)
 * - Block insertion/deletion
 * - Selected block tracking
 * - Page details loading
 *
 * Part of Feature 020: Phase 5 - User Story 3 (View and Edit Page Content)
 * Task: T065
 *
 * State Management:
 * - blocksState: StateFlow<List<BlockEntity>> - Current blocks
 * - pageState: StateFlow<PageEntity?> - Page details
 * - selectedBlockId: StateFlow<String?> - Currently focused block
 * - isLoading: StateFlow<Boolean> - Loading indicator
 * - errorMessage: StateFlow<String?> - Error messages
 *
 * Auto-Save Pattern:
 * - User types → updateBlockContent() called
 * - Previous auto-save job cancelled
 * - 2s delay starts
 * - After delay → saveToDatabase()
 * - Database update → syncStatus = PENDING_SYNC
 */
@HiltViewModel
class PageContentViewModel @Inject constructor(
    private val contentRepository: ContentRepository
) : ViewModel() {

    // Page ID (set via init or navigation args)
    private val _pageId = MutableStateFlow<String?>(null)

    // Block list state
    private val _blocksState = MutableStateFlow<List<BlockEntity>>(emptyList())
    val blocksState: StateFlow<List<BlockEntity>> = _blocksState.asStateFlow()

    // Page details state
    private val _pageState = MutableStateFlow<PageEntity?>(null)
    val pageState: StateFlow<PageEntity?> = _pageState.asStateFlow()

    // Selected block ID (for editing focus)
    private val _selectedBlockId = MutableStateFlow<String?>(null)
    val selectedBlockId: StateFlow<String?> = _selectedBlockId.asStateFlow()

    // Loading state
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // Error message
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    // Auto-save job (cancellable)
    private var autoSaveJob: Job? = null

    // Pending changes map (blockId -> updated block)
    private val pendingChanges = mutableMapOf<String, BlockEntity>()

    // T129: Scroll position persistence
    private val _scrollPosition = MutableStateFlow(0)
    val scrollPosition: StateFlow<Int> = _scrollPosition.asStateFlow()

    private val _scrollOffset = MutableStateFlow(0)
    val scrollOffset: StateFlow<Int> = _scrollOffset.asStateFlow()

    // T136: Undo stack for block deletion
    private val deletedBlocksStack = mutableListOf<BlockEntity>()

    companion object {
        private const val AUTO_SAVE_DELAY_MS = 2000L // 2 seconds
        private const val MAX_UNDO_STACK_SIZE = 10
    }

    /**
     * Initialize ViewModel with page ID
     *
     * @param pageId Page identifier
     */
    fun initialize(pageId: String) {
        _pageId.value = pageId
        loadPage()
        loadBlocks()
    }

    /**
     * Load page details from repository
     */
    fun loadPage() {
        val pageId = _pageId.value ?: return

        viewModelScope.launch {
            try {
                contentRepository.getPageById(pageId).collect { page ->
                    _pageState.value = page
                }
            } catch (e: Exception) {
                _errorMessage.value = "Failed to load page: ${e.message}"
            }
        }
    }

    /**
     * Load blocks for the current page
     */
    fun loadBlocks() {
        val pageId = _pageId.value ?: return

        viewModelScope.launch {
            try {
                _isLoading.value = true
                contentRepository.getBlocksByPage(pageId).collect { blocks ->
                    _blocksState.value = blocks
                    _isLoading.value = false
                }
            } catch (e: Exception) {
                _errorMessage.value = "Failed to load blocks: ${e.message}"
                _isLoading.value = false
            }
        }
    }

    /**
     * Update block content with auto-save debounce
     *
     * @param blockId Block identifier
     * @param content New content
     */
    fun updateBlockContent(blockId: String, content: String) {
        // Cancel previous auto-save
        autoSaveJob?.cancel()

        // Update local state immediately (optimistic update)
        val updatedBlocks = _blocksState.value.map { block ->
            if (block.id == blockId) {
                block.copy(
                    content = content,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                block
            }
        }
        _blocksState.value = updatedBlocks

        // Store in pending changes
        val updatedBlock = updatedBlocks.find { it.id == blockId }
        if (updatedBlock != null) {
            pendingChanges[blockId] = updatedBlock
        }

        // Start auto-save timer (2s debounce)
        autoSaveJob = viewModelScope.launch {
            delay(AUTO_SAVE_DELAY_MS)
            saveToDatabase()
        }
    }

    /**
     * Update block formatting (bold, italic, link, etc.)
     *
     * @param blockId Block identifier
     * @param formatting Formatting JSON string
     */
    fun updateBlockFormatting(blockId: String, formatting: String?) {
        val updatedBlocks = _blocksState.value.map { block ->
            if (block.id == blockId) {
                block.copy(
                    formatting = formatting,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                block
            }
        }
        _blocksState.value = updatedBlocks

        // Save immediately (formatting changes are intentional)
        val updatedBlock = updatedBlocks.find { it.id == blockId }
        if (updatedBlock != null) {
            viewModelScope.launch {
                contentRepository.updateBlock(updatedBlock)
            }
        }
    }

    /**
     * Update block metadata (toggle state, checkbox state, etc.)
     *
     * @param blockId Block identifier
     * @param metadata Metadata JSON string
     */
    fun updateBlockMetadata(blockId: String, metadata: String?) {
        val updatedBlocks = _blocksState.value.map { block ->
            if (block.id == blockId) {
                block.copy(
                    metadata = metadata,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                block
            }
        }
        _blocksState.value = updatedBlocks

        // Save immediately (state changes are intentional)
        val updatedBlock = updatedBlocks.find { it.id == blockId }
        if (updatedBlock != null) {
            viewModelScope.launch {
                contentRepository.updateBlock(updatedBlock)
            }
        }
    }

    /**
     * Insert a new block at specific position
     *
     * @param block New block
     * @param atIndex Position to insert (0-based)
     */
    fun insertBlock(block: BlockEntity, atIndex: Int) {
        val currentBlocks = _blocksState.value.toMutableList()

        // Adjust sortOrder for existing blocks
        val updatedBlocks = currentBlocks.mapIndexed { index, existingBlock ->
            if (index >= atIndex) {
                existingBlock.copy(sortOrder = existingBlock.sortOrder + 1)
            } else {
                existingBlock
            }
        }

        // Insert new block
        val newBlockWithCorrectSort = block.copy(sortOrder = atIndex)
        val finalBlocks = (updatedBlocks.take(atIndex) + newBlockWithCorrectSort + updatedBlocks.drop(atIndex))
            .mapIndexed { index, b -> b.copy(sortOrder = index) } // Recalculate sortOrder

        _blocksState.value = finalBlocks

        // Save to database
        viewModelScope.launch {
            contentRepository.createBlock(newBlockWithCorrectSort)
            // Update sortOrder for all affected blocks
            updatedBlocks.drop(atIndex).forEach { updatedBlock ->
                contentRepository.updateBlock(updatedBlock)
            }
        }

        // Auto-focus new block
        _selectedBlockId.value = block.id
    }

    /**
     * Insert block at end of page
     *
     * @param blockType Type of block to create
     */
    fun insertBlockAtEnd(blockType: BlockType) {
        val pageId = _pageId.value ?: return
        val currentBlocks = _blocksState.value

        val newBlock = BlockEntity(
            id = UUID.randomUUID().toString(),
            pageId = pageId,
            type = blockType,
            content = "", // Empty initially
            sortOrder = currentBlocks.size,
            formatting = null,
            metadata = getDefaultMetadataForType(blockType),
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        _blocksState.value = currentBlocks + newBlock

        viewModelScope.launch {
            contentRepository.createBlock(newBlock)
        }

        // Auto-focus new block
        _selectedBlockId.value = newBlock.id
    }

    /**
     * Delete a block (T136: with undo support)
     *
     * @param blockId Block identifier
     */
    fun deleteBlock(blockId: String) {
        val currentBlocks = _blocksState.value
        val blockToDelete = currentBlocks.find { it.id == blockId } ?: return

        // Add to undo stack
        deletedBlocksStack.add(0, blockToDelete)
        if (deletedBlocksStack.size > MAX_UNDO_STACK_SIZE) {
            deletedBlocksStack.removeAt(deletedBlocksStack.lastIndex)
        }

        // Remove block and recalculate sortOrder
        val updatedBlocks = currentBlocks
            .filter { it.id != blockId }
            .mapIndexed { index, block -> block.copy(sortOrder = index) }

        _blocksState.value = updatedBlocks

        viewModelScope.launch {
            contentRepository.deleteBlock(blockId)
            // Update sortOrder for remaining blocks
            updatedBlocks.forEach { block ->
                contentRepository.updateBlock(block)
            }
        }
    }

    /**
     * T136: Undo last block deletion
     * @return True if undo was successful, false if no blocks to undo
     */
    fun undoBlockDeletion(): Boolean {
        if (deletedBlocksStack.isEmpty()) return false

        val blockToRestore = deletedBlocksStack.removeAt(0)
        val currentBlocks = _blocksState.value

        // Re-insert at original sortOrder
        val restoredBlocks = (currentBlocks + blockToRestore)
            .sortedBy { it.sortOrder }
            .mapIndexed { index, block -> block.copy(sortOrder = index) }

        _blocksState.value = restoredBlocks

        viewModelScope.launch {
            contentRepository.createBlock(blockToRestore)
        }

        return true
    }

    /**
     * T129: Save scroll position when navigating away
     */
    fun saveScrollPosition(firstVisibleItemIndex: Int, firstVisibleItemScrollOffset: Int) {
        _scrollPosition.value = firstVisibleItemIndex
        _scrollOffset.value = firstVisibleItemScrollOffset
    }

    /**
     * T129: Clear scroll position when navigating to different page
     */
    fun clearScrollPosition() {
        _scrollPosition.value = 0
        _scrollOffset.value = 0
    }

    /**
     * Reorder blocks (drag-drop)
     *
     * @param blockId Block to move
     * @param fromIndex Current position
     * @param toIndex Target position
     */
    fun reorderBlocks(blockId: String, fromIndex: Int, toIndex: Int) {
        val currentBlocks = _blocksState.value.toMutableList()

        // Move block
        val movedBlock = currentBlocks.removeAt(fromIndex)
        currentBlocks.add(toIndex, movedBlock)

        // Recalculate sortOrder
        val reorderedBlocks = currentBlocks.mapIndexed { index, block ->
            block.copy(sortOrder = index)
        }

        _blocksState.value = reorderedBlocks

        // Save to database
        val pageId = _pageId.value ?: return
        viewModelScope.launch {
            contentRepository.reorderBlocks(pageId, reorderedBlocks)
        }
    }

    /**
     * Duplicate a block
     *
     * @param blockId Block to duplicate
     */
    fun duplicateBlock(blockId: String) {
        val currentBlocks = _blocksState.value
        val blockToDuplicate = currentBlocks.find { it.id == blockId } ?: return

        val duplicatedBlock = blockToDuplicate.copy(
            id = UUID.randomUUID().toString(),
            sortOrder = blockToDuplicate.sortOrder + 1,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        // Insert after original block
        val blockIndex = currentBlocks.indexOf(blockToDuplicate)
        insertBlock(duplicatedBlock, blockIndex + 1)
    }

    /**
     * Select a block for editing
     *
     * @param blockId Block identifier
     */
    fun selectBlock(blockId: String) {
        _selectedBlockId.value = blockId
    }

    /**
     * Deselect current block
     */
    fun deselectBlock() {
        _selectedBlockId.value = null
    }

    /**
     * Save pending changes to database
     * Called after auto-save delay
     */
    private suspend fun saveToDatabase() {
        if (pendingChanges.isEmpty()) return

        try {
            // Save all pending changes
            pendingChanges.values.forEach { block ->
                contentRepository.updateBlock(block)
            }
            pendingChanges.clear()
        } catch (e: Exception) {
            _errorMessage.value = "Failed to save changes: ${e.message}"
        }
    }

    /**
     * Force save (for manual save triggers)
     */
    fun forceSave() {
        autoSaveJob?.cancel()
        viewModelScope.launch {
            saveToDatabase()
        }
    }

    /**
     * Clear error message
     */
    fun clearError() {
        _errorMessage.value = null
    }

    /**
     * Get default metadata JSON for block type
     *
     * @param blockType Block type
     * @return JSON string or null
     */
    private fun getDefaultMetadataForType(blockType: BlockType): String? {
        return when (blockType) {
            BlockType.CHECKBOX -> """{"checkedState": false}"""
            BlockType.TOGGLE -> """{"toggleExpanded": false}"""
            BlockType.CALLOUT -> """{"icon": "💡", "backgroundColor": "#E5F0FF"}"""
            BlockType.CODE_BLOCK -> """{"language": "text", "showLineNumbers": false}"""
            else -> null
        }
    }

    /**
     * Cleanup on ViewModel destruction
     */
    override fun onCleared() {
        super.onCleared()
        // Cancel auto-save job
        autoSaveJob?.cancel()
        // Force save pending changes
        viewModelScope.launch {
            saveToDatabase()
        }
    }
}
