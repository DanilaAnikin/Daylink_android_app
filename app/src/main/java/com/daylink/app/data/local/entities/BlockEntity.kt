// data/local/entities/BlockEntity.kt
package com.daylink.app.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daylink.app.data.local.enums.BlockType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * Room entity for individual content blocks within pages
 *
 * Individual content unit within page (paragraph, heading, list, etc.).
 * Table: blocks
 * Atomic Unit: Blocks are the smallest editable content piece.
 *
 * ## Feature 020: Notion-Inspired UI Refactoring
 * Core content entity for block-based editing similar to Notion.
 *
 * ## Relationships
 * - Belongs to PageEntity (N:1)
 *
 * ## Block Types
 * - PARAGRAPH: Plain text (16sp)
 * - HEADING_1: Large heading (28sp bold)
 * - HEADING_2: Medium heading (24sp bold)
 * - HEADING_3: Small heading (20sp bold)
 * - BULLET_LIST: Bulleted list item
 * - NUMBERED_LIST: Numbered list item
 * - CHECKBOX: Task checkbox with check state
 * - TOGGLE: Collapsible toggle block
 * - CALLOUT: Highlighted callout box
 * - CODE_BLOCK: Code with syntax highlighting
 *
 * ## Formatting JSON Schema
 * ```json
 * {
 *   "bold": [[0, 5], [10, 15]],          // Character ranges
 *   "italic": [[20, 25]],
 *   "underline": [[30, 35]],
 *   "strikethrough": [[40, 45]],
 *   "link": {
 *     "url": "https://example.com",
 *     "range": [50, 60]
 *   },
 *   "code": [[70, 80]]
 * }
 * ```
 *
 * ## Metadata JSON Schema (block-type specific)
 * ```json
 * // Toggle block
 * {"toggleExpanded": true}
 *
 * // Checkbox block
 * {"checkedState": false}
 *
 * // Code block
 * {"language": "kotlin", "showLineNumbers": true}
 *
 * // Callout block
 * {"backgroundColor": "#E5F0FF", "icon": "💡"}
 * ```
 *
 * ## Constraints
 * - content: Max 10,000 characters per block, required
 * - sortOrder: Non-negative integer, unique per page
 * - formatting: Valid JSON or null
 * - metadata: Valid JSON or null
 *
 * ## Indexes
 * - idx_blocks_page_id: Filter blocks by page
 * - idx_blocks_page_sort: Order blocks within page
 * - idx_blocks_type: Filter by block type
 * - idx_blocks_updated_at: Sort by updated timestamp
 */
@Entity(
    tableName = "blocks",
    foreignKeys = [
        ForeignKey(
            entity = PageEntity::class,
            parentColumns = ["id"],
            childColumns = ["page_id"],
            onDelete = ForeignKey.CASCADE  // Delete blocks when page deleted
        )
    ],
    indices = [
        Index("page_id"),
        Index(value = ["page_id", "sort_order"]),
        Index("type"),
        Index("updated_at")
    ]
)
data class BlockEntity(
    @PrimaryKey
    val id: String,  // UUID

    @ColumnInfo(name = "page_id")
    val pageId: String,  // Parent page

    @ColumnInfo(name = "type")
    val type: BlockType,  // PARAGRAPH, HEADING_1, HEADING_2, etc.

    @ColumnInfo(name = "content")
    val content: String,  // Plain text content (max 10,000 chars)

    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,  // Display order within page (0-based)

    @ColumnInfo(name = "formatting")
    val formatting: String? = null,  // JSON: {"bold": [[0,5]], "italic": [[10,15]], "link": {...}}

    @ColumnInfo(name = "metadata")
    val metadata: String? = null,  // JSON: {"toggleExpanded": true, "checkedState": false, "language": "kotlin"}

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
) {
    init {
        require(content.isNotBlank()) { "Block content cannot be empty" }
        require(content.length <= 10_000) { "Block content max 10,000 characters" }
        require(sortOrder >= 0) { "Sort order must be non-negative" }

        // Validate JSON formatting
        formatting?.let {
            runCatching { Json.parseToJsonElement(it) }
                .onFailure { throw IllegalArgumentException("Invalid formatting JSON: ${it.message}") }
        }

        // Validate JSON metadata
        metadata?.let {
            runCatching { Json.parseToJsonElement(it) }
                .onFailure { throw IllegalArgumentException("Invalid metadata JSON: ${it.message}") }
        }
    }
}
