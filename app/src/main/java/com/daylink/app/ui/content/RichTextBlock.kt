package com.daylink.app.ui.content

import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import com.daylink.app.data.local.entities.BlockEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * RichTextBlock - Renders text with inline formatting
 *
 * Supports:
 * - Bold
 * - Italic
 * - Underline
 * - Strikethrough
 * - Links
 * - Inline code
 *
 * Formatting JSON Schema:
 * ```json
 * {
 *   "bold": [[0, 5], [10, 15]],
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
 * Part of Feature 020: Phase 5 - User Story 3
 * Task: T067
 */
@Composable
fun RichTextBlock(
    block: BlockEntity,
    modifier: Modifier = Modifier,
    fontSize: TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    onClick: () -> Unit = {}
) {
    val formattingMap = parseFormatting(block.formatting)

    val annotatedString = buildAnnotatedString {
        append(block.content)

        // Apply bold formatting
        formattingMap["bold"]?.forEach { range ->
            addStyle(
                style = SpanStyle(fontWeight = FontWeight.Bold),
                start = range.first,
                end = range.second
            )
        }

        // Apply italic formatting
        formattingMap["italic"]?.forEach { range ->
            addStyle(
                style = SpanStyle(fontStyle = FontStyle.Italic),
                start = range.first,
                end = range.second
            )
        }

        // Apply underline formatting
        formattingMap["underline"]?.forEach { range ->
            addStyle(
                style = SpanStyle(textDecoration = TextDecoration.Underline),
                start = range.first,
                end = range.second
            )
        }

        // Apply strikethrough formatting
        formattingMap["strikethrough"]?.forEach { range ->
            addStyle(
                style = SpanStyle(textDecoration = TextDecoration.LineThrough),
                start = range.first,
                end = range.second
            )
        }

        // Apply inline code formatting
        formattingMap["code"]?.forEach { range ->
            addStyle(
                style = SpanStyle(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    background = androidx.compose.ui.graphics.Color(0xFFF5F5F5)
                ),
                start = range.first,
                end = range.second
            )
        }

        // Apply link formatting (annotation for click handling)
        formattingMap["link"]?.forEach { range ->
            addStyle(
                style = SpanStyle(
                    color = androidx.compose.ui.graphics.Color.Blue,
                    textDecoration = TextDecoration.Underline
                ),
                start = range.first,
                end = range.second
            )
            addStringAnnotation(
                tag = "URL",
                annotation = "https://example.com", // Extract from metadata
                start = range.first,
                end = range.second
            )
        }
    }

    ClickableText(
        text = annotatedString,
        modifier = modifier,
        style = TextStyle(
            fontSize = fontSize,
            fontWeight = fontWeight,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = fontSize * 1.5
        ),
        onClick = { offset ->
            // Handle link clicks
            annotatedString.getStringAnnotations(tag = "URL", start = offset, end = offset)
                .firstOrNull()?.let { annotation ->
                    // Open URL in browser
                    // TODO: Implement URL opening
                }

            // Default click handler
            onClick()
        }
    )
}

/**
 * Parse formatting JSON into map of ranges
 *
 * @param formattingJson JSON string
 * @return Map of formatting type to list of ranges
 */
private fun parseFormatting(formattingJson: String?): Map<String, List<Pair<Int, Int>>> {
    if (formattingJson == null) return emptyMap()

    return try {
        val result = mutableMapOf<String, List<Pair<Int, Int>>>()
        val jsonElement = Json.parseToJsonElement(formattingJson)
        val jsonObject = jsonElement.jsonObject

        // Parse bold, italic, underline, strikethrough, code
        listOf("bold", "italic", "underline", "strikethrough", "code").forEach { key ->
            val ranges = jsonObject[key]?.jsonArray?.map { rangeArray ->
                val start = rangeArray.jsonArray[0].jsonPrimitive.content.toInt()
                val end = rangeArray.jsonArray[1].jsonPrimitive.content.toInt()
                Pair(start, end)
            } ?: emptyList()
            if (ranges.isNotEmpty()) {
                result[key] = ranges
            }
        }

        // Parse link (special structure)
        jsonObject["link"]?.jsonObject?.let { linkObject ->
            val rangeArray = linkObject["range"]?.jsonArray
            if (rangeArray != null && rangeArray.size == 2) {
                val start = rangeArray[0].jsonPrimitive.content.toInt()
                val end = rangeArray[1].jsonPrimitive.content.toInt()
                result["link"] = listOf(Pair(start, end))
            }
        }

        result
    } catch (e: Exception) {
        emptyMap()
    }
}
