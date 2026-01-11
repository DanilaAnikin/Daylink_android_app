/**
 * Block types for Notion-inspired block-based content editing.
 *
 * Defines the 10 core block types supported in page content editing.
 * Each block type has specific typography, UI elements, and metadata requirements.
 *
 * ## Block Types
 *
 * ### Text Blocks
 * - **PARAGRAPH**: Plain text content (16sp, normal)
 * - **HEADING_1**: Large section heading (28sp, bold)
 * - **HEADING_2**: Medium section heading (24sp, bold)
 * - **HEADING_3**: Small section heading (20sp, bold)
 *
 * ### List Blocks
 * - **BULLET_LIST**: Bulleted list item (• icon, 16sp)
 * - **NUMBERED_LIST**: Numbered list item (1., 2., ..., 16sp)
 *
 * ### Interactive Blocks
 * - **CHECKBOX**: Task checkbox with check state (16sp, strikethrough when checked)
 * - **TOGGLE**: Collapsible section (▶/▼ icon, 16sp)
 *
 * ### Special Blocks
 * - **CALLOUT**: Highlighted info box with icon and colored background
 * - **CODE_BLOCK**: Code snippet with syntax highlighting (14sp, monospace)
 *
 * ## Metadata Requirements
 *
 * ### CHECKBOX
 * ```json
 * {
 *   "checkedState": true,
 *   "completedAt": 1697616000000
 * }
 * ```
 *
 * ### TOGGLE
 * ```json
 * {
 *   "toggleExpanded": false,
 *   "childBlockIds": ["block-uuid-1", "block-uuid-2"]
 * }
 * ```
 *
 * ### CALLOUT
 * ```json
 * {
 *   "icon": "💡",
 *   "backgroundColor": "#E5F0FF",
 *   "borderColor": "#0066FF"
 * }
 * ```
 *
 * ### CODE_BLOCK
 * ```json
 * {
 *   "language": "kotlin",
 *   "showLineNumbers": true,
 *   "highlightLines": [5, 10, 15]
 * }
 * ```
 *
 * ## Usage Example
 * ```kotlin
 * val block = BlockEntity(
 *     id = "block-1",
 *     pageId = "page-123",
 *     type = BlockType.PARAGRAPH,
 *     content = "This is a paragraph",
 *     sortOrder = 0,
 *     // ... other fields
 * )
 * ```
 *
 * @see BlockEntity
 */
package com.daylink.app.data.local.enums

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class BlockType {
    /** Plain text content (16sp, normal) */
    @SerialName("paragraph")
    PARAGRAPH,

    /** Large section heading (28sp, bold) */
    @SerialName("heading_1")
    HEADING_1,

    /** Medium section heading (24sp, bold) */
    @SerialName("heading_2")
    HEADING_2,

    /** Small section heading (20sp, bold) */
    @SerialName("heading_3")
    HEADING_3,

    /** Bulleted list item (• icon, indent) */
    @SerialName("bullet_list")
    BULLET_LIST,

    /** Numbered list item (1., 2., ..., indent) */
    @SerialName("numbered_list")
    NUMBERED_LIST,

    /** Task checkbox with check state */
    @SerialName("checkbox")
    CHECKBOX,

    /** Collapsible toggle block */
    @SerialName("toggle")
    TOGGLE,

    /** Highlighted callout box with icon */
    @SerialName("callout")
    CALLOUT,

    /** Code snippet with syntax highlighting */
    @SerialName("code_block")
    CODE_BLOCK
}
