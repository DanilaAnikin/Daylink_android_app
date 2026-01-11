package com.daylink.app.ui.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daylink.app.data.local.entities.BlockEntity
import com.daylink.app.data.local.enums.BlockType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * BlockRenderer - Renders different block types with appropriate styling
 *
 * Supports 10 block types:
 * - PARAGRAPH (16sp)
 * - HEADING_1 (28sp bold)
 * - HEADING_2 (24sp bold)
 * - HEADING_3 (20sp bold)
 * - BULLET_LIST (• icon)
 * - NUMBERED_LIST (1. 2. 3...)
 * - CHECKBOX (checkbox + strikethrough)
 * - TOGGLE (▶/▼ + nested)
 * - CALLOUT (icon + colored background)
 * - CODE_BLOCK (monospace + line numbers)
 *
 * Part of Feature 020: Phase 5 - User Story 3
 * Task: T066
 */
@Composable
fun BlockRenderer(
    block: BlockEntity,
    modifier: Modifier = Modifier,
    onBlockClick: ((BlockEntity) -> Unit)? = null,
    onMetadataChange: ((String, String?) -> Unit)? = null,
    listItemNumber: Int? = null // For numbered lists
) {
    when (block.type) {
        BlockType.PARAGRAPH -> ParagraphBlock(
            block = block,
            modifier = modifier,
            onClick = { onBlockClick?.invoke(block) }
        )

        BlockType.HEADING_1 -> HeadingBlock(
            block = block,
            level = 1,
            modifier = modifier,
            onClick = { onBlockClick?.invoke(block) }
        )

        BlockType.HEADING_2 -> HeadingBlock(
            block = block,
            level = 2,
            modifier = modifier,
            onClick = { onBlockClick?.invoke(block) }
        )

        BlockType.HEADING_3 -> HeadingBlock(
            block = block,
            level = 3,
            modifier = modifier,
            onClick = { onBlockClick?.invoke(block) }
        )

        BlockType.BULLET_LIST -> BulletListBlock(
            block = block,
            modifier = modifier,
            onClick = { onBlockClick?.invoke(block) }
        )

        BlockType.NUMBERED_LIST -> NumberedListBlock(
            block = block,
            number = listItemNumber ?: 1,
            modifier = modifier,
            onClick = { onBlockClick?.invoke(block) }
        )

        BlockType.CHECKBOX -> CheckboxBlock(
            block = block,
            modifier = modifier,
            onCheckedChange = { checked ->
                val metadata = """{"checkedState": $checked}"""
                onMetadataChange?.invoke(block.id, metadata)
            }
        )

        BlockType.TOGGLE -> ToggleBlock(
            block = block,
            modifier = modifier,
            onExpandedChange = { expanded ->
                val metadata = """{"toggleExpanded": $expanded}"""
                onMetadataChange?.invoke(block.id, metadata)
            }
        )

        BlockType.CALLOUT -> CalloutBlock(
            block = block,
            modifier = modifier,
            onClick = { onBlockClick?.invoke(block) }
        )

        BlockType.CODE_BLOCK -> CodeBlock(
            block = block,
            modifier = modifier,
            onClick = { onBlockClick?.invoke(block) }
        )
    }
}

/**
 * Paragraph block - 16sp normal text
 */
@Composable
fun ParagraphBlock(
    block: BlockEntity,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    RichTextBlock(
        block = block,
        modifier = modifier.padding(vertical = 4.dp),
        fontSize = 16.sp,
        fontWeight = FontWeight.Normal,
        onClick = onClick
    )
}

/**
 * Heading block - 28sp/24sp/20sp bold
 */
@Composable
fun HeadingBlock(
    block: BlockEntity,
    level: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val fontSize = when (level) {
        1 -> 28.sp
        2 -> 24.sp
        3 -> 20.sp
        else -> 20.sp
    }

    val topPadding = when (level) {
        1 -> 24.dp
        2 -> 20.dp
        3 -> 16.dp
        else -> 16.dp
    }

    val bottomPadding = when (level) {
        1 -> 12.dp
        2 -> 10.dp
        3 -> 8.dp
        else -> 8.dp
    }

    RichTextBlock(
        block = block,
        modifier = modifier.padding(top = topPadding, bottom = bottomPadding),
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        onClick = onClick
    )
}

/**
 * Bullet list block - • icon + text
 */
@Composable
fun BulletListBlock(
    block: BlockEntity,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        // Bullet icon
        Icon(
            imageVector = Icons.Default.Circle,
            contentDescription = "Bullet",
            modifier = Modifier
                .size(8.dp)
                .padding(top = 8.dp),
            tint = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.width(12.dp))

        // Text content
        RichTextBlock(
            block = block,
            modifier = Modifier.weight(1f),
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            onClick = onClick
        )
    }
}

/**
 * Numbered list block - 1. 2. 3... + text
 */
@Composable
fun NumberedListBlock(
    block: BlockEntity,
    number: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        // Number
        Text(
            text = "$number.",
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(end = 8.dp)
        )

        // Text content
        RichTextBlock(
            block = block,
            modifier = Modifier.weight(1f),
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            onClick = onClick
        )
    }
}

/**
 * Parse metadata JSON safely
 */
private fun parseMetadata(metadataJson: String?): Map<String, String> {
    if (metadataJson == null) return emptyMap()

    return try {
        val jsonElement = Json.parseToJsonElement(metadataJson)
        jsonElement.jsonObject.mapValues { it.value.jsonPrimitive.content }
    } catch (e: Exception) {
        emptyMap()
    }
}

/**
 * Get boolean value from metadata
 */
private fun getMetadataBoolean(metadata: Map<String, String>, key: String, default: Boolean = false): Boolean {
    return metadata[key]?.toBoolean() ?: default
}

/**
 * Get string value from metadata
 */
private fun getMetadataString(metadata: Map<String, String>, key: String, default: String = ""): String {
    return metadata[key] ?: default
}
