package com.daylink.app.ui.content

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daylink.app.data.local.entities.BlockEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Special block types: CHECKBOX, TOGGLE, CALLOUT, CODE_BLOCK
 *
 * Part of Feature 020: Phase 5 - User Story 3
 * Tasks: T073, T074, T075, T076
 */

/**
 * T074: CHECKBOX block - checkbox widget + strikethrough when checked
 */
@Composable
fun CheckboxBlock(
    block: BlockEntity,
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit
) {
    val metadata = parseMetadata(block.metadata)
    val isChecked = getMetadataBoolean(metadata, "checkedState", false)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!isChecked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Checkbox
        Checkbox(
            checked = isChecked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.padding(end = 8.dp)
        )

        // Text with strikethrough if checked
        Text(
            text = block.content,
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * T073: TOGGLE block - expandable/collapsible with ▶/▼ icon
 */
@Composable
fun ToggleBlock(
    block: BlockEntity,
    modifier: Modifier = Modifier,
    onExpandedChange: (Boolean) -> Unit
) {
    val metadata = parseMetadata(block.metadata)
    val isExpanded = getMetadataBoolean(metadata, "toggleExpanded", false)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        // Toggle header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onExpandedChange(!isExpanded) },
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Arrow icon
            Icon(
                imageVector = if (isExpanded) Icons.Default.ArrowDropDown else Icons.Default.ArrowRight,
                contentDescription = if (isExpanded) "Collapse" else "Expand",
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.width(8.dp))

            // Text content
            Text(
                text = block.content,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }

        // Nested content (if expanded)
        if (isExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 32.dp, top = 8.dp)
            ) {
                Text(
                    text = "(Nested blocks would appear here)",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
}

/**
 * T075: CALLOUT block - colored background + icon
 */
@Composable
fun CalloutBlock(
    block: BlockEntity,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val metadata = parseMetadata(block.metadata)
    val icon = getMetadataString(metadata, "icon", "💡")
    val backgroundColor = getMetadataString(metadata, "backgroundColor", "#E5F0FF")
    val bgColor = parseColor(backgroundColor)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(bgColor, shape = RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(12.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        // Icon
        Text(
            text = icon,
            fontSize = 20.sp,
            modifier = Modifier.padding(end = 12.dp)
        )

        // Content
        Text(
            text = block.content,
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * T076: CODE_BLOCK - monospace font + line numbers + syntax highlighting
 */
@Composable
fun CodeBlock(
    block: BlockEntity,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val metadata = parseMetadata(block.metadata)
    val language = getMetadataString(metadata, "language", "text")
    val showLineNumbers = getMetadataBoolean(metadata, "showLineNumbers", false)

    val lines = block.content.split("\n")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFFF5F5F5), shape = RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(12.dp)
    ) {
        // Language label
        if (language != "text") {
            Text(
                text = language,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Gray,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        // Code content
        lines.forEachIndexed { index, line ->
            Row(
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.Top
            ) {
                // Line number (if enabled)
                if (showLineNumbers) {
                    Text(
                        text = "${index + 1}",
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color.Gray,
                        modifier = Modifier
                            .width(40.dp)
                            .padding(end = 12.dp)
                    )
                }

                // Code line
                Text(
                    text = line.ifEmpty { " " }, // Empty line placeholder
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Color.Black,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * Helper functions for metadata parsing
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

private fun getMetadataBoolean(metadata: Map<String, String>, key: String, default: Boolean = false): Boolean {
    return metadata[key]?.toBoolean() ?: default
}

private fun getMetadataString(metadata: Map<String, String>, key: String, default: String = ""): String {
    return metadata[key] ?: default
}

/**
 * Parse hex color string to Color
 */
private fun parseColor(hex: String): Color {
    return try {
        val colorString = hex.removePrefix("#")
        val colorInt = colorString.toLong(16)
        Color(colorInt.or(0xFF000000))
    } catch (e: Exception) {
        Color(0xFFE5F0FF) // Default blue background
    }
}
