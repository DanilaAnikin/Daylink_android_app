package com.daylink.app.data.local.enums

/**
 * Note color options matching the backend specification.
 * Each color has a hex value for UI rendering.
 */
enum class NoteColor(val hexValue: String) {
    DEFAULT("#FFFFFF"),
    RED("#FFCDD2"),
    ORANGE("#FFE0B2"),
    YELLOW("#FFF9C4"),
    GREEN("#C8E6C9"),
    BLUE("#BBDEFB"),
    PURPLE("#E1BEE7"),
    PINK("#F8BBD0");

    companion object {
        /**
         * Parse color from string (case-insensitive)
         * Returns DEFAULT if not found
         */
        fun fromString(value: String): NoteColor {
            return entries.find {
                it.name.equals(value, ignoreCase = true)
            } ?: DEFAULT
        }
    }
}
