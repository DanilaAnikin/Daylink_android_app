package com.daylink.app.ui.viewmodel

import androidx.compose.ui.graphics.Color

/**
 * Accent color options following Notion's color palette
 * Used for theming interactive elements (buttons, links, selected items)
 */
sealed class AccentColor(
    val displayName: String,
    val colorInt: Int,
    val color: Color,
    val lightSurface: Color,
    val darkSurface: Color
) {
    object Amber : AccentColor(
        displayName = "Amber",
        colorInt = 0xFFD97757.toInt(),
        color = Color(0xFFD97757),
        lightSurface = Color(0xFFFFF5F2),
        darkSurface = Color(0xFF7A4331)
    )

    object Blue : AccentColor(
        displayName = "Blue",
        colorInt = 0xFF2E7DEE.toInt(),
        color = Color(0xFF2E7DEE),
        lightSurface = Color(0xFFEBF3FF),
        darkSurface = Color(0xFF1A4380)
    )

    object Green : AccentColor(
        displayName = "Green",
        colorInt = 0xFF0F7B6C.toInt(),
        color = Color(0xFF0F7B6C),
        lightSurface = Color(0xFFE6F7F4),
        darkSurface = Color(0xFF084A42)
    )

    object Orange : AccentColor(
        displayName = "Orange",
        colorInt = 0xFFFFB340.toInt(),
        color = Color(0xFFFFB340),
        lightSurface = Color(0xFFFFF1EC),
        darkSurface = Color(0xFF996C26)
    )

    object Red : AccentColor(
        displayName = "Red",
        colorInt = 0xFFE03E3E.toInt(),
        color = Color(0xFFE03E3E),
        lightSurface = Color(0xFFFFEAEA),
        darkSurface = Color(0xFF862525)
    )

    object Purple : AccentColor(
        displayName = "Purple",
        colorInt = 0xFF9B59B6.toInt(),
        color = Color(0xFF9B59B6),
        lightSurface = Color(0xFFF7F0FF),
        darkSurface = Color(0xFF5D366D)
    )

    object Teal : AccentColor(
        displayName = "Teal",
        colorInt = 0xFF00B8D4.toInt(),
        color = Color(0xFF00B8D4),
        lightSurface = Color(0xFFE0F7FA),
        darkSurface = Color(0xFF006F80)
    )

    object Pink : AccentColor(
        displayName = "Pink",
        colorInt = 0xFFE91E63.toInt(),
        color = Color(0xFFE91E63),
        lightSurface = Color(0xFFFCE4EC),
        darkSurface = Color(0xFF8C123B)
    )

    object Indigo : AccentColor(
        displayName = "Indigo",
        colorInt = 0xFF3F51B5.toInt(),
        color = Color(0xFF3F51B5),
        lightSurface = Color(0xFFE8EAF6),
        darkSurface = Color(0xFF26316D)
    )

    companion object {
        /**
         * Get all available accent colors
         */
        fun values(): List<AccentColor> = listOf(
            Amber, Blue, Green, Orange, Red, Purple, Teal, Pink, Indigo
        )

        /**
         * Map color int to AccentColor enum, defaults to Amber if not found
         */
        fun fromColorInt(colorInt: Int): AccentColor {
            return values().find { it.colorInt == colorInt } ?: Amber
        }

        /**
         * Map display name to AccentColor, defaults to Amber if not found
         */
        fun fromDisplayName(name: String): AccentColor {
            return values().find { it.displayName.equals(name, ignoreCase = true) } ?: Amber
        }
    }
}
