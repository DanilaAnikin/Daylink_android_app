package com.daylink.app.ui.content

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.daylink.app.data.local.entities.BlockEntity
import com.daylink.app.data.local.enums.BlockType

/**
 * Block editing components: BlockEditor, InlineFormattingToolbar,
 * BlockInsertionSheet, DragHandleBlock
 *
 * Part of Feature 020: Phase 5 - User Story 3
 * Tasks: T069, T070, T071, T072
 */

/**
 * T069: BlockEditor - Editable text field for blocks
 */
@Composable
fun BlockEditor(
    block: BlockEntity,
    onContentChange: (String) -> Unit,
    onBlockTypeChange: (BlockType) -> Unit,
    onFormattingApplied: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Type something...",
    autoFocus: Boolean = false,
    showDragHandle: Boolean = false,
    onDragStart: () -> Unit = {},
    onTextSelected: (String) -> Unit = {},
    onLinkInsert: (String) -> Unit = {}
) {
    var textValue by remember(block.content) { mutableStateOf(block.content) }
    var showFormattingToolbar by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("blockEditor-${block.id}"),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        // Drag handle (if enabled)
        if (showDragHandle) {
            DragHandleBlock(
                onDragStart = onDragStart,
                modifier = Modifier.padding(end = 8.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f)
        ) {
            // Text field
            BasicTextField(
                value = textValue,
                onValueChange = { newValue ->
                    textValue = newValue
                    onContentChange(newValue)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                textStyle = TextStyle(
                    fontSize = 16.sp,
                    color = Color.Black
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (textValue.isEmpty()) {
                            Text(
                                text = placeholder,
                                fontSize = 16.sp,
                                color = Color.Gray
                            )
                        }
                        innerTextField()
                    }
                }
            )

            // Inline formatting toolbar (appears on text selection)
            if (showFormattingToolbar) {
                InlineFormattingToolbar(
                    onBoldClick = { onFormattingApplied("bold") },
                    onItalicClick = { onFormattingApplied("italic") },
                    onLinkClick = { onFormattingApplied("link") },
                    onDismiss = { showFormattingToolbar = false }
                )
            }
        }
    }
}

/**
 * T070: InlineFormattingToolbar - Bold, Italic, Link buttons
 */
@Composable
fun InlineFormattingToolbar(
    onBoldClick: () -> Unit,
    onItalicClick: () -> Unit,
    onLinkClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .padding(vertical = 8.dp),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Bold button
            IconButton(
                onClick = onBoldClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FormatBold,
                    contentDescription = "Bold",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            // Italic button
            IconButton(
                onClick = onItalicClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FormatItalic,
                    contentDescription = "Italic",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            // Link button
            IconButton(
                onClick = onLinkClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Link,
                    contentDescription = "Link",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * T071: BlockInsertionSheet - Bottom sheet with block type grid
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockInsertionSheet(
    onBlockTypeSelected: (BlockType) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .padding(vertical = 12.dp)
                        .width(32.dp)
                        .height(4.dp)
                        .background(
                            Color.Gray.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(2.dp)
                        )
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header
            Text(
                text = "BASIC BLOCKS",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.Gray,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            // Block type grid (4 columns, 64dp squares)
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(blockTypes) { blockTypeInfo ->
                    BlockTypeCard(
                        icon = blockTypeInfo.icon,
                        label = blockTypeInfo.label,
                        onClick = {
                            onBlockTypeSelected(blockTypeInfo.type)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

/**
 * Block type card for insertion sheet
 */
@Composable
private fun BlockTypeCard(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .size(64.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/**
 * T072: DragHandleBlock - Six-dot drag handle icon
 */
@Composable
fun DragHandleBlock(
    onDragStart: () -> Unit,
    modifier: Modifier = Modifier,
    onDragEnd: (Int) -> Unit = {}
) {
    Icon(
        imageVector = Icons.Default.DragHandle,
        contentDescription = "Drag to reorder",
        modifier = modifier
            .size(24.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onDragStart() },
                    onDragEnd = { /* onDragEnd could calculate target index */ }
                ) { _, _ -> }
            },
        tint = Color.Gray
    )
}

/**
 * Block type information for insertion sheet
 */
private data class BlockTypeInfo(
    val type: BlockType,
    val icon: ImageVector,
    val label: String
)

private val blockTypes = listOf(
    BlockTypeInfo(BlockType.PARAGRAPH, Icons.Default.Notes, "Paragraph"),
    BlockTypeInfo(BlockType.HEADING_1, Icons.Default.Title, "Heading 1"),
    BlockTypeInfo(BlockType.HEADING_2, Icons.Default.Title, "Heading 2"),
    BlockTypeInfo(BlockType.HEADING_3, Icons.Default.Title, "Heading 3"),
    BlockTypeInfo(BlockType.BULLET_LIST, Icons.Default.FormatListBulleted, "Bulleted List"),
    BlockTypeInfo(BlockType.NUMBERED_LIST, Icons.Default.FormatListNumbered, "Numbered List"),
    BlockTypeInfo(BlockType.CHECKBOX, Icons.Default.CheckBox, "Checkbox"),
    BlockTypeInfo(BlockType.TOGGLE, Icons.Default.ExpandMore, "Toggle"),
    BlockTypeInfo(BlockType.CALLOUT, Icons.Default.Lightbulb, "Callout"),
    BlockTypeInfo(BlockType.CODE_BLOCK, Icons.Default.Code, "Code")
)
